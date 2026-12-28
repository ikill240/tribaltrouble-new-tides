package com.oddlabs.tt.player;

import com.oddlabs.tt.landscape.TreeSupply;
import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.Action;
import com.oddlabs.tt.model.BridgeSpan;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.BuildingTemplate;
import com.oddlabs.tt.model.LandBuilding;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.ResearchContainer;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.Unlocks;
import com.oddlabs.tt.model.behaviour.GatherController;
import com.oddlabs.tt.model.behaviour.IdleController;
import com.oddlabs.tt.model.behaviour.PlaceBuildingController;
import com.oddlabs.tt.model.behaviour.RepairController;
import com.oddlabs.tt.pathfinder.UnitGrid;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

public class AiGround {

    public static final int C = 4; // grid cells to a side of one of the map's squares
    static final float FAR = 1e9f;
    final Player owner;
    final ExtendedAIPlan plan;
    final AiVariety variety;
    final UnitGrid grid;
    final int size, w;
    final AiSurvey survey;
    int wait = 1; // the survey needed before any more plans are made
    byte[] walk; // walkable grid cells in the square (0-16)
    byte[] ore; // iron (2) and rock (1) lying in the square, added up
    final float[] seen, trail, route; // enemy warriors watched there; own goods carried there; ways in
    final int[] way_of; // the enemy (player index + 1) whose first way runs through the square
    float next_watch, next_wall, next_bridge, next_send, next_cross;
    int turn;
    final float[] routed; // per player: when its ways were last worked out
    final List<List<int[]>> ways = new ArrayList<>(); // per player: the ways from it to us, as squares, the best first
    final List<float[]> given = new ArrayList<>(); // tower spots handed out lately: x, y, until
    float pressure; // enemy warriors lately near home

    public AiGround(Player owner, ExtendedAIPlan plan, AiVariety variety) {
        this.owner = owner;
        this.plan = plan;
        this.variety = variety;
        grid = owner.getWorld().getUnitGrid();
        size = grid.getGridSize();
        w = (size + C - 1) / C;
        survey = AiSurvey.of(owner.getWorld());
        walk = new byte[w * w];
        ore = new byte[w * w];
        seen = new float[w * w];
        trail = new float[w * w];
        route = new float[w * w];
        way_of = new int[w * w];
        int n = owner.getWorld().getPlayers().length;
        routed = new float[n];
        for (int i = 0; i < n; i++) {
            routed[i] = -1000f;
            ways.add(new ArrayList<>());
        }
        next_watch = 3f;
        next_wall = 300f;
        next_bridge = 200f;
    }

    // ------------------------------------------------------------------ helpers

    int sq(int gx, int gy) {
        return gx / C + (gy / C) * w;
    }

    static int mid(int c) {
        return c * C + C / 2;
    }

    static int dist2(int ax, int ay, int bx, int by) {
        int dx = ax - bx,
                dy = ay - by;
        return dx * dx + dy * dy;
    }

    boolean land(int x, int y) {
        return x >= 0 && y >= 0 && x < size && y < size && grid.getRegion(x, y) != null;
    }

    static int id(LandBuilding b) {
        return ((BuildingTemplate) b.getTemplate()).getTemplateID();
    }

    /** The tribe's houses (not towers, walls and bridges), finished or not. */
    List<LandBuilding> homes(Player p) {
        var l = new ArrayList<LandBuilding>();
        for (Selectable<?> s : p.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.isPlaced()) {
                int id = id(b);
                if (id != Race.BUILDING_TOWER && id != Race.BUILDING_PALISADE && id != Race.BUILDING_BRIDGE) l.add(b);
            }
        return l;
    }

    /** Its houses on the island where the most of its life is (the armory's): the land its peons can walk to. */
    List<LandBuilding> home(int[] island) {
        var l = homes(owner);
        int[] seat = seat(owner);
        island[0] = grid.getIslandId(seat[0], seat[1]);
        for (int i = l.size() - 1; i >= 0; i--) if (l.get(i).getIslandId() != island[0]) l.remove(i);
        return l;
    }

    static float nearest(List<LandBuilding> l, int x, int y) {
        int best = Integer.MAX_VALUE;
        for (int i = 0; i < l.size(); i++) {
            int d = dist2(l.get(i).getGridX(), l.get(i).getGridY(), x, y);
            if (d < best) best = d;
        }
        return best == Integer.MAX_VALUE ? FAR : (float) Math.sqrt(best);
    }

    /** Where a player lives, as far as this tribe knows: its armory or quarters, else where it started. */
    int[] seat(Player p) {
        LandBuilding best = null;
        for (var b : homes(p)) {
            int id = id(b);
            if (id == Race.BUILDING_ARMORY) {
                best = b;
                break;
            }
            if (best == null && id == Race.BUILDING_QUARTERS) best = b;
        }
        if (best != null) return new int[]{best.getGridX(), best.getGridY()};
        return new int[]{UnitGrid.toGridCoordinate(p.getStartX()), UnitGrid.toGridCoordinate(p.getStartY())};
    }

    /**
     * For the city (AiCity): where a player lives, and the iron (2) and rock (1) lying round one of the map's squares.
     */
    public int[] seatOf(Player p) {
        return seat(p);
    }

    public float ore(int sx, int sy, int r) {
        int n = 0;
        for (int y = Math.max(0, sy - r); y <= sy + r && y < w; y++) for (
                                                                          int x = Math.max(0, sx - r); x <= sx + r
                                                                                  && x < w; x++
        ) n += ore[y * w + x];
        return n;
    }

    // ------------------------------------------------------------------ with the plan, every 4 s

    public void tick(LandBuilding armory, float time, boolean saving) {
        float pace = variety.pace();
        if (survey.version < wait) return;
        if (!searching && ways(armory, time)) return; // (one piece of work at a time, so that no moment costs much)
        if (time >= next_send) {
            next_send = time + 20f;
            send(time);
        }
        if (time >= next_cross && plan.sea) {
            next_cross = time + 40f;
            cross(armory);
        }
        if (saving) return;
        if (!searching && time >= next_bridge) {
            next_bridge = time + 45f;
            bridge(armory, time);
        }
        if (time >= next_wall && time >= 300f * pace) {
            next_wall = time + 30f;
            wall(armory, time);
        }
    }

    HashSet<Integer> decks = new LinkedHashSet<>(); // squares with a bridge in them (only looked up, never walked through in order)

    // the search that is going on: a few squares every tick, for as long as it takes
    boolean searching, crossing;
    int[] job_seat;
    int job_from, job_to, job_n;
    Map<Integer, Float> job_extra;
    List<int[]> job_ways;

    /** Every tick. */
    public void work(float time) {
        survey.tick(owner.getWorld().getAnimationManagerGameTime().getTick());
        if (!searching) {
            if (survey.version > 0 && walk != survey.walk) {
                walk = survey.walk;
                ore = survey.ore;
                decks = survey.decks;
            }
            return;
        }
        int n = survey.share(1500);
        if (n <= 0) return;
        if (crossing) {
            seek(time, n);
            return;
        }
        if (!go(n)) return;
        int[] path = route(job_to);
        if (path != null) {
            job_ways.add(path);
            // the next way keeps off this one, except near the two ends
            for (int i = 6; i < path.length - 5; i++) {
                int cx = path[i] % w,
                        cy = path[i] / w;
                for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) {
                    int x = cx + dx,
                            y = cy + dy;
                    if (x < 0 || y < 0 || x >= w || y >= w) continue;
                    job_extra.put(x + y * w, 3f);
                }
            }
            if (++job_n < 3) {
                spread(job_from, job_to, job_extra);
                return;
            }
        }
        searching = false;
        ways.set(turn, job_ways);
        paint();
    }

    /** Looks where everybody walks (called about twice a second). */
    public void watch(float time) {
        if (time < next_watch) return;
        next_watch = time + 2f;
        float keep = 0.996f; // (half gone after about six minutes)
        for (int i = 0; i < seen.length; i++) {
            seen[i] *= keep;
            trail[i] *= keep;
        }
        pressure *= 0.97f;
        var homes = homes(owner);
        var players = owner.getWorld().getPlayers();
        for (int p = 0; p < players.length; p++) {
            if (!owner.isEnemy(players[p])) continue;
            int[] seat = seat(players[p]);
            for (Selectable<?> s : players[p].getUnits().getSet())
                if (s instanceof Unit u && !u.isDead() && !u.isMounted() && u.isWarrior()) {
                    int x = u.getGridX(),
                            y = u.getGridY();
                    if (x < 0 || y < 0 || x >= size || y >= size || dist2(x, y, seat[0], seat[1]) < 28 * 28) continue; // (at home)
                    seen[sq(x, y)] += 0.12f;
                    if (nearest(homes, x, y) < 30f) pressure += 0.05f;
                }
        }
        for (Selectable<?> s : owner.getUnits().getSet())
            if (
                s instanceof Unit u &&
                        !u.isDead() &&
                        !u.isMounted() &&
                        u.getPrimaryController() instanceof GatherController
            ) trail[sq(u.getGridX(), u.getGridY())] += 0.03f;
    }

    // ------------------------------------------------------------------ the ways in

    boolean ways(LandBuilding armory, float time) {
        var players = owner.getWorld().getPlayers();
        for (int k = 0; k < players.length; k++) {
            turn = (turn + 1) % players.length;
            var p = players[turn];
            boolean foe = owner.isEnemy(p) && p.isAlive();
            if (!foe) {
                if (ways.get(turn).size() > 0) {
                    ways.get(turn).clear();
                    paint();
                }
                continue;
            }
            if (time - routed[turn] < 90f) continue;
            routed[turn] = time;
            int[] seat = seat(p);
            job_from = open(seat[0], seat[1]);
            job_to = open(armory.getGridX(), armory.getGridY());
            if (job_from < 0 || job_to < 0) {
                if (ways.get(turn).size() > 0) {
                    ways.get(turn).clear();
                    paint();
                }
                return true;
            }
            job_extra = new LinkedHashMap<>();
            job_ways = new ArrayList<>();
            job_n = 0;
            searching = true;
            crossing = false;
            spread(job_from, job_to, job_extra);
            return true;
        }
        return false;
    }

    void paint() {
        for (int i = 0; i < route.length; i++) {
            route[i] = 0f;
            way_of[i] = 0;
        }
        for (int p = 0; p < ways.size(); p++) for (int n = 0; n < ways.get(p).size(); n++) {
            float v = n == 0 ? 1f : n == 1 ? 0.55f : 0.35f;
            for (int c : ways.get(p).get(n)) {
                if (route[c] < v) route[c] = v;
                else route[c] += v * 0.4f;
                if (n == 0) way_of[c] = p + 1;
            }
        }
    }

    /** The nearest square to a grid cell that can be walked through, or -1. */
    int open(int gx, int gy) {
        int cx = Math.max(0, Math.min(w - 1, gx / C)),
                cy = Math.max(0, Math.min(w - 1, gy / C));
        for (int r = 0; r <= 4; r++) for (int y = cy - r; y <= cy + r; y++) for (int x = cx - r; x <= cx + r; x++) if (
            x >= 0 &&
                    y >= 0 &&
                    x < w &&
                    y < w &&
                    (Math.abs(x - cx) == r || Math.abs(y - cy) == r) &&
                    walk[x + y * w] >= 5
        ) return x + y * w;
        return -1;
    }

    // a small binary heap of (cost, square)
    float[] hk = new float[1024];
    int[] hv = new int[1024];
    int hn;

    void push(float k, int v) {
        if (hn == hk.length) {
            hk = Arrays.copyOf(hk, hn * 2);
            hv = Arrays.copyOf(hv, hn * 2);
        }
        int i = hn++;
        while (i > 0) {
            int p = (i - 1) / 2;
            if (hk[p] <= k) break;
            hk[i] = hk[p];
            hv[i] = hv[p];
            i = p;
        }
        hk[i] = k;
        hv[i] = v;
    }

    int pop() {
        int v = hv[0];
        float k = hk[--hn];
        int lv = hv[hn];
        int i = 0;
        while (true) {
            int c = 2 * i + 1;
            if (c >= hn) break;
            if (c + 1 < hn && hk[c + 1] < hk[c]) c++;
            if (hk[c] >= k) break;
            hk[i] = hk[c];
            hv[i] = hv[c];
            i = c;
        }
        hk[i] = k;
        hv[i] = lv;
        return v;
    }

    float[] dist;
    int[] prev;
    byte[] run;

    boolean[] go_done;
    int go_until, go_wet;
    Map<Integer, Float> go_extra;

    /**
     * Starts on the walking distances (in grid cells) from a square to everywhere, or as far as another square. With
     * wet, over stretches of water up to that many squares wide too, at what bridging them is worth.
     */
    void spread(int from, int until, Map<Integer, Float> extra) {
        spread(from, until, extra, 0);
    }

    void spread(int from, int until, Map<Integer, Float> extra, int wet) {
        go_until = until;
        go_wet = wet;
        go_extra = extra;
        if (wet > 0 && run == null) run = new byte[w * w];
        if (wet > 0) for (int i = 0; i < run.length; i++) run[i] = 0;
        if (dist == null) {
            dist = new float[w * w];
            prev = new int[w * w];
        }
        if (go_done == null) go_done = new boolean[w * w];
        for (int i = 0; i < dist.length; i++) {
            dist[i] = FAR;
            prev[i] = -1;
            go_done[i] = false;
        }
        hn = 0;
        dist[from] = 0f;
        push(rest(from), from);
    }

    /** At least this far still to the square it is looking for (so that it looks that way first). */
    float rest(int c) {
        if (go_until < 0) return 0f;
        int dx = Math.abs((c % w) - (go_until % w)),
                dy = Math.abs(c / w - go_until / w);
        return dx > dy ? 4f * dx + 1.65f * dy : 4f * dy + 1.65f * dx;
    }

    /** Goes on with it for so many squares. True: done. */
    boolean go(int squares) {
        int until = go_until,
                wet = go_wet;
        var extra = go_extra;
        while (hn > 0) {
            if (squares-- <= 0) return false;
            int c = pop();
            if (go_done[c]) continue;
            go_done[c] = true;
            if (c == until) return true;
            float d = dist[c];
            int cx = c % w,
                    cy = c / w;
            for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dy == 0) continue;
                int x = cx + dx,
                        y = cy + dy;
                if (x < 0 || y < 0 || x >= w || y >= w) continue;
                int e = x + y * w;
                if (go_done[e]) continue;
                boolean water = walk[e] < 5;
                if (
                    water &&
                            (wet == 0 || run[c] >= wet || !grid.isWater(Math.min(size - 1, mid(x)), Math.min(size - 1,
                                    mid(y))))
                ) continue;
                if (
                    wet == 0 &&
                            dx != 0 &&
                            dy != 0 &&
                            walk[cx + y * w] < 5 &&
                            walk[x + cy * w] < 5 &&
                            !decks.contains(c) &&
                            !decks.contains(e)
                ) continue;
                float step = (dx != 0 && dy != 0 ? 5.7f : 4f) * (water ? 3f : walk[e] >= 14 ? 1f : 1.25f);
                Float more = extra != null ? extra.get(e) : null;
                if (more != null) step *= more;
                float nd = d + step;
                if (nd < dist[e]) {
                    dist[e] = nd;
                    prev[e] = c;
                    if (wet > 0) run[e] = water ? (byte) (run[c] + 1) : (byte) 0;
                    push(nd + rest(e), e);
                }
            }
        }
        return true;
    }

    int[] route(int to) {
        if (dist[to] >= FAR) return null;
        var l = new ArrayList<Integer>();
        for (int c = to; c >= 0; c = prev[c]) l.add(c);
        java.util.Collections.reverse(l);
        return l.stream().mapToInt(Integer::intValue).toArray(); // (from the enemy's door to ours)
    }

    // ------------------------------------------------------------------ what a place is worth

    /** How much this square's path matters: a way in, a place enemies were seen, a road for goods. */
    float worth(int c) {
        return route[c] + (1.8f * seen[c]) / (seen[c] + 3f) + (0.4f * trail[c]) / (trail[c] + 3f);
    }

    /** Extra towers to want while enemies keep coming. */
    public int alarm() {
        return pressure > 14f ? 2 : pressure > 5f ? 1 : 0;
    }

    /** How wide the open ground is at a grid cell, across its narrowest direction; dir: 0-3 that direction. */
    int width(int gx, int gy, int[] dir) {
        int best = 99;
        dir[0] = 0;
        for (int a = 0; a < 4; a++) {
            int dx = a == 0 ? 1 : a == 1 ? 1 : a == 2 ? 0 : -1,
                    dy = a == 0 ? 0 : 1;
            int n = 1;
            for (int k = 1; k <= 14 && land(gx + dx * k, gy + dy * k); k++) n++;
            for (int k = 1; k <= 14 && land(gx - dx * k, gy - dy * k); k++) n++;
            if (dx != 0 && dy != 0) n = (n * 7) / 5;
            if (n < best) {
                best = n;
                dir[0] = a;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ towers

    /** The best place for the tribe's next tower (grid x, y), or null when nothing is known yet. */
    public int[] towerSpot() {
        float time = plan.time;
        if (time < spot_until) return spot; // (asked again before the last answer was used)
        spot_until = time + 4f;
        spot = hopeless() ? null : find(time);
        return spot;
    }

    int[] spot;
    float spot_until = -1f;

    /** A tower is going up at the last spot given: the next one goes elsewhere. */
    public void taken() {
        if (spot != null) {
            given.add(new float[]{spot[0], spot[1], plan.time + 120f});
            posts.add(new float[]{spot[0], spot[1], plan.time + 120f});
        }
        spot = null;
        spot_until = -1f;
    }

    final List<float[]> posts = new ArrayList<>(); // where it put towers on the paths: x, y, by when one should stand

    final List<float[]> lost = new ArrayList<>(); // where one fell or never got built: not again for a while

    /** One tower after another fell or never got up: the hands are better used elsewhere for a while. */
    boolean hopeless() {
        for (int i = lost.size() - 1; i >= 0; i--) if (lost.get(i)[2] < plan.time) lost.remove(i);
        return lost.size() >= 4;
    }

    /** How many towers stand (or are going up) on the paths. */
    public int posts() {
        for (int i = posts.size() - 1; i >= 0; i--) {
            if (plan.time < posts.get(i)[2]) continue;
            boolean there = false;
            for (Selectable<?> s : owner.getUnits().getSet())
                if (
                    s instanceof LandBuilding b &&
                            !b.isDead() &&
                            b.isPlaced() &&
                            id(b) == Race.BUILDING_TOWER &&
                            dist2(b.getGridX(), b.getGridY(), (int) posts.get(i)[0], (int) posts.get(i)[1]) <= 100
                ) {
                    there = true;
                    break;
                }
            if (!there) {
                lost.add(new float[]{posts.get(i)[0], posts.get(i)[1], plan.time + 300f});
                posts.remove(i);
            }
        }
        return posts.size();
    }

    /** How many towers to want on the paths, out of what the AI would build at most. */
    public int postsWanted(int most) {
        if (hopeless()) return 0;
        float pace = variety.pace();
        int n = 1 + (int) (plan.time / (170f * pace));
        return Math.min(Math.min(n, pace > 1.5f ? 3 : pace > 1.1f ? 4 : 6), most) + alarm();
    }

    /**
     * The iron or rock most worth a tower: on our side of the map, near home or near a path that matters, and
     * away from the places in the list. Null when there is none.
     */
    public int[] deposit(List<int[]> taken) {
        int[] isle = new int[1];
        var homes = home(isle);
        int island = isle[0];
        if (homes.size() == 0) return null;
        var foes = new ArrayList<int[]>();
        for (var p : owner.getWorld().getPlayers()) if (owner.isEnemy(p) && p.isAlive()) foes.add(seat(p));
        float best = -1f;
        int bx = -1,
                by = -1;
        for (int cy = 1; cy < w - 1; cy++) for (int cx = 1; cx < w - 1; cx++) {
            int c = cx + cy * w;
            if (ore[c] == 0) continue;
            int gx = mid(cx),
                    gy = mid(cy);
            float home = nearest(homes, gx, gy);
            if (home > 75f || grid.getIslandId(gx, gy) != island) continue;
            float v = 1f - home * 0.03f;
            for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++)
                v += 0.05f * ore[c + dx + dy * w] + 0.35f * worth(c + dx + dy * w);
            if (v <= best) continue;
            boolean no = false;
            for (var f : foes) if (dist2(gx, gy, f[0], f[1]) < home * home * 1.5f) no = true;
            for (int[] z : taken) if (dist2(gx, gy, z[0], z[1]) < 20 * 20) no = true;
            for (var z : posts) if (dist2(gx, gy, (int) z[0], (int) z[1]) < 14 * 14) no = true;
            if (no) continue;
            best = v;
            bx = gx;
            by = gy;
        }
        return bx < 0 ? null : new int[]{bx, by};
    }

    int[] find(float time) {
        int[] isle = new int[1];
        var homes = home(isle);
        int island = isle[0];
        if (homes.size() == 0) return null;
        var towers = new ArrayList<int[]>();
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.isPlaced() && id(b) == Race.BUILDING_TOWER) towers.add(
                    new int[]{b.getGridX(), b.getGridY()}
            );
        for (int i = given.size() - 1; i >= 0; i--) if (given.get(i)[2] < time) given.remove(i);
        else towers.add(new int[]{(int) given.get(i)[0], (int) given.get(i)[1]});
        for (int i = lost.size() - 1; i >= 0; i--) if (lost.get(i)[2] < time) lost.remove(i);
        var foes = new ArrayList<int[]>();
        for (var p : owner.getWorld().getPlayers()) if (owner.isEnemy(p) && p.isAlive()) foes.add(seat(p));
        int x0 = w,
                y0 = w,
                x1 = 0,
                y1 = 0;
        for (var b : homes) {
            int cx = b.getGridX() / C,
                    cy = b.getGridY() / C;
            x0 = Math.min(x0, cx);
            y0 = Math.min(y0, cy);
            x1 = Math.max(x1, cx);
            y1 = Math.max(y1, cy);
        }
        final int R = 11; // (squares round the houses: 88 m)
        x0 = Math.max(1, x0 - R);
        y0 = Math.max(1, y0 - R);
        x1 = Math.min(w - 2, x1 + R);
        y1 = Math.min(w - 2, y1 + R);
        var map = owner.getWorld().getHeightMap();
        float best = 1.1f;
        int bx = -1,
                by = -1;
        for (int cy = y0; cy <= y1; cy++) for (int cx = x0; cx <= x1; cx++) {
            int c = cx + cy * w;
            if (walk[c] < 13) continue;
            // what it covers: the square and those round it, less further out
            float v = 0f;
            for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) {
                int x = cx + dx,
                        y = cy + dy,
                        d = dx * dx + dy * dy;
                if (d > 5 || x < 0 || y < 0 || x >= w || y >= w) continue;
                v += worth(x + y * w) * (d <= 1 ? 1f : d <= 2 ? 0.8f : 0.45f);
            }
            if (v < 0.8f) continue;
            int gx = mid(cx),
                    gy = mid(cy);
            float home = nearest(homes, gx, gy);
            if (home < 5f || home > 40f || grid.getIslandId(gx, gy) != island) continue;
            boolean theirs = false;
            for (var f : foes)
                if (dist2(gx, gy, f[0], f[1]) < 38 * 38 || dist2(gx, gy, f[0], f[1]) < home * home * 1.2f)
                    theirs = true;
            if (theirs) continue;
            v -= (home > 20f ? home - 20f : 12f > home ? 12f - home : 0f) * 0.07f; // (close enough to help each other, not among the houses)
            int[] way = new int[1];
            int wide = width(gx, gy, way),
                    dir = way[0];
            if (wide < 18) v += (18 - wide) * 0.09f;
            for (var t : towers) {
                int d = dist2(gx, gy, t[0], t[1]);
                if (d < 9 * 9) v -= 6f;
                else if (d < 15 * 15) v -= 1.6f;
                else if (d < 22 * 22) v -= 0.5f;
            }
            for (var l : lost) if (dist2(gx, gy, (int) l[0], (int) l[1]) < 9 * 9) v -= 1.2f;
            if (v <= best - 1f) continue;
            // throwing down is worth more: how far it stands above the ground round it
            float here = map.getNearestHeight(UnitGrid.coordinateFromGrid(gx), UnitGrid.coordinateFromGrid(gy)),
                    round = 0f;
            for (int a = 0; a < 4; a++) round += map.getNearestHeight(
                    UnitGrid.coordinateFromGrid(gx + (a == 0 ? 7 : a == 1 ? -7 : 0)),
                    UnitGrid.coordinateFromGrid(gy + (a == 2 ? 7 : a == 3 ? -7 : 0))
            );
            v += Math.max(-1f, Math.min(1f, (here - round * 0.25f) * 0.2f));
            if (v > best) {
                best = v;
                bx = gx;
                by = gy;
            }
        }
        if (bx < 0) return null;
        return new int[]{bx, by};
    }

    /** The two ends of the watch the tribe walks across the main way in (world x, y, x, y), or null. */
    public float[] beat(Player enemy) {
        var players = owner.getWorld().getPlayers();
        for (int p = 0; p < players.length; p++) {
            if (players[p] != enemy || ways.get(p).size() == 0) continue;
            int[] a = ways.get(p).get(0),
                    b = ways.get(p).size() > 1 ? ways.get(p).get(1) : a;
            int ia = at(a, 20f),
                    ib = at(b, 20f);
            if (ia < 0 || ib < 0) return null;
            if (a[ia] == b[ib]) ib = Math.max(0, ib - 4);
            return new float[]{UnitGrid.coordinateFromGrid(mid(a[ia] % w)), UnitGrid.coordinateFromGrid(mid(
                    a[ia] / w)), UnitGrid.coordinateFromGrid(mid(b[ib] % w)), UnitGrid.coordinateFromGrid(mid(
                            b[ib] / w)),
            };
        }
        return null;
    }

    /** The place on a way in, counted from our end, where it first is this far (grid cells) from the houses. */
    int at(int[] path, float far) {
        var homes = homes(owner);
        for (int i = path.length - 1; i >= 0; i--) if (
            nearest(homes, mid(path[i] % w), mid(path[i] / w)) >= far
        ) return i;
        return -1;
    }

    // ------------------------------------------------------------------ building sites of its own (walls, bridges)

    static final class Works {

        final List<LandBuilding> parts = new ArrayList<>();
        final int hands;
        final float until;
        final boolean bridge;

        Works(int hands, float until, boolean bridge) {
            this.hands = hands;
            this.until = until;
            this.bridge = bridge;
        }
    }

    final List<Works> works = new ArrayList<>();

    /** Keeps some woodcutters at each of the sites until it is finished. */
    void send(float time) {
        for (int i = works.size() - 1; i >= 0; i--) {
            var job = works.get(i);
            var left = new ArrayList<LandBuilding>();
            for (var b : job.parts) if (!b.isDead() && !(b.isPlaced() && b.isComplete())) left.add(b);
            if (left.size() == 0 || time > job.until) {
                works.remove(i);
                if (job.bridge) {
                    wait = survey.again();
                    next_bridge = Math.max(next_bridge, time + 9f);
                    for (int k = 0; k < routed.length; k++) routed[k] = -1000f;
                }
                continue;
            }
            if (job.bridge) {
                escort(left.get(0));
                left.subList(1, left.size()).clear(); // (one span after the other: who waits for the next one stands in the way)
                next_send = time + 8f;
            }
            int at = 0;
            for (Selectable<?> s : owner.getUnits().getSet())
                if (s instanceof Unit u && !u.isDead()) {
                    Building on = u.getPrimaryController() instanceof RepairController rc ? rc.getBuilding() : u.getPrimaryController() instanceof PlaceBuildingController pc ? pc.getBuilding() : null;
                    if (on != null) for (var b : left)
                        if (b == on) {
                            at++;
                            break;
                        }
                }
            if (at >= job.hands) continue;
            // the nearest woodcutters
            var hands = new ArrayList<Unit>();
            int bx = left.get(0).getGridX(),
                    by = left.get(0).getGridY();
            for (Selectable<?> s : owner.getUnits().getSet())
                if (
                    s instanceof Unit u &&
                            !u.isDead() &&
                            !u.isMounted() &&
                            u.getAbilities().hasAbilities(Abilities.BUILD) &&
                            ((u.getPrimaryController() instanceof GatherController<?> g &&
                                    g.getSupplyType() == TreeSupply.class) ||
                                    (job.bridge && u.getPrimaryController() instanceof IdleController))
                ) {
                    int d = dist2(u.getGridX(), u.getGridY(), bx, by),
                            k = hands.size();
                    while (k > 0 && dist2(hands.get(k - 1).getGridX(), hands.get(k - 1).getGridY(), bx, by) > d) k--;
                    hands.add(k, u);
                    if (hands.size() > job.hands - at) hands.remove(hands.size() - 1);
                }
            for (var u : hands)
                for (int k = 0; k < left.size(); k++) if (k == 0) u.initTarget(left.get(k), Action.DEFAULT, false);
                else u.enqueueTarget(left.get(k), Action.DEFAULT, false);
        }
    }

    /** Some warriors with nothing to do stand by the builders at the water: the far shore may be held. */
    void escort(LandBuilding at) {
        var go = new ArrayList<Selectable<?>>();
        int there = 0,
                island = owner.getArmory() != null ? owner.getArmory().getIslandId() : -1;
        for (Selectable<?> s : owner.getUnits().getSet())
            if (
                s instanceof Unit u &&
                        !u.isDead() &&
                        !u.isMounted() &&
                        u.isWarrior() &&
                        !u.isObjectiveHold() &&
                        u.getPrimaryController() instanceof IdleController
            ) {
                int d = dist2(u.getGridX(), u.getGridY(), at.getGridX(), at.getGridY());
                if (d < 12 * 12) there++;
                else if (d < 90 * 90 && u.getIslandId() == island) go.add(u);
            }
        int want = 10 - there;
        if (want <= 0 || go.size() < 3) return;
        if (go.size() > want) go.subList(want, go.size()).clear();
        // to the nearest land by the site
        for (int r = 1; r <= 10; r++) for (int y = at.getGridY() - r; y <= at.getGridY() + r; y++) for (
                                                                                                        int x = at.getGridX() - r; x <= at.getGridX() + r; x++
        ) if (
            (Math.abs(x - at.getGridX()) == r || Math.abs(y - at.getGridY()) == r) &&
                    land(x, y) &&
                    grid.getIslandId(x, y) == island
        ) {
            owner.setLandscapeTarget(go.toArray(new Selectable<?>[0]), x, y, Action.ATTACK, true);
            return;
        }
    }

    boolean busy(boolean bridge) {
        for (var j : works) if (j.bridge == bridge) return true;
        return false;
    }

    // ------------------------------------------------------------------ walls

    final List<int[]> walled = new ArrayList<>();

    /**
     * A wall across the best way in, where it is narrow (or in front of a tower on open ground), with a gate in it
     * that the tribe's own warriors use and that the enemy has to come through.
     */
    void wall(LandBuilding armory, float time) {
        if (
            busy(false) ||
                    owner.isLocked(Unlocks.building(Race.BUILDING_PALISADE)) ||
                    !owner.canBuild(Race.BUILDING_PALISADE)
        ) return;
        float pace = variety.pace();
        int most = 1 + (int) ((time - 300f * pace) / (300f * pace)) + (variety.rushers() ? 1 : 0);
        if (walled.size() >= Math.min(pace > 1.5f ? 1 : pace > 1.1f ? 3 : 8, most)) return;
        int cutters = 0;
        for (Selectable<?> s : owner.getUnits().getSet())
            if (
                s instanceof Unit u &&
                        !u.isDead() &&
                        u.getPrimaryController() instanceof GatherController<?> g &&
                        g.getSupplyType() == TreeSupply.class
            ) cutters++;
        if (cutters < 8) return;
        int[] isle = new int[1];
        var homes = home(isle);
        int island = isle[0];
        var towers = new ArrayList<LandBuilding>();
        for (Selectable<?> s : owner.getUnits().getSet())
            if (
                s instanceof LandBuilding b && !b.isDead() && b.isComplete() && id(b) == Race.BUILDING_TOWER
            ) towers.add(b);
        float best = 0f;
        int bx = 0,
                by = 0,
                bdir = 0,
                bwide = 0;
        boolean open = false;
        for (int p = 0; p < ways.size(); p++) for (int n = 0; n < ways.get(p).size(); n++) {
            int[] path = ways.get(p).get(n);
            for (int i = 1; i < path.length - 1; i++) {
                int gx = mid(path[i] % w),
                        gy = mid(path[i] / w);
                float home = nearest(homes, gx, gy);
                if (home < 13f || home > 38f || !land(gx, gy) || grid.getIslandId(gx, gy) != island) continue;
                boolean near_old = false;
                for (var o : walled) if (dist2(o[0], o[1], gx, gy) < 14 * 14) near_old = true;
                if (near_old) continue;
                int[] way = new int[1];
                int wide = width(gx, gy, way),
                        dir = way[0];
                float tower = nearest(towers, gx, gy);
                boolean shield = wide > 16;
                if (shield && tower > 9f) continue; // (on open ground only as a shield for a tower)
                float v = worth(
                        path[i]) + (shield ? 0f : (17 - wide) * 0.12f) + (tower < 11f ? 0.8f : 0f) - home * 0.015f;
                if (v <= best) continue;
                if (shield) {
                    // across the way: turned to where it comes from
                    int px = (path[i + 1] % w) - (path[i - 1] % w),
                            py = path[i + 1] / w - path[i - 1] / w;
                    dir = px == 0 ? 0 : py == 0 ? 2 : px > 0 == py > 0 ? 3 : 1;
                }
                best = v;
                bx = gx;
                by = gy;
                bdir = dir;
                bwide = wide;
                open = shield;
            }
        }
        if (best < 0.9f) return;
        int ddx = bdir == 0 ? 1 : bdir == 1 ? 1 : bdir == 2 ? 0 : -1,
                ddy = bdir == 0 ? 0 : 1;
        int logs = pace > 1.5f ? 5 : pace > 1.1f ? 7 : 10;
        var template = owner.getRace().getBuildingTemplate(Race.BUILDING_PALISADE);
        var job = new Works(pace > 1.1f ? 3 : 5, time + 300f, false);
        // from the gate outwards on both sides
        for (int k = 2; k <= 15 && job.parts.size() < logs; k++) for (
                                                                      int side = -1; side <= 1
                                                                              && job.parts.size() < logs; side += 2
        ) {
            int x = bx + ddx * k * side,
                    y = by + ddy * k * side;
            boolean cut = false;
            for (int q = 1; q <= k && !cut; q++) cut = !land(bx + ddx * q * side, by + ddy * q * side);
            if (cut || !LandBuilding.isPlacingLegal(grid, template, x, y)) continue;
            job.parts.add((LandBuilding) template.create(owner, x, y));
        }
        walled.add(new int[]{bx, by});
        if (job.parts.size() < 2) return;
        works.add(job);
        next_send = 0f;
    }

    // ------------------------------------------------------------------ bridges

    /** The tribe has found a place where a bridge shortens (or opens) the way to an enemy: it wants to learn how. */
    public boolean wants_bridge;
    int[][] spans;

    void bridge(LandBuilding armory, float time) {
        if (
            owner.isLocked(Unlocks.building(Race.BUILDING_BRIDGE)) || busy(true) || time < 240f * variety.pace()
        ) return;
        if (line != null && mend(time)) return;
        if (begun >= 5) {
            wants_bridge = false;
            next_bridge = time + 600f;
            return;
        } // (enough tried)
        if (spans == null || !legal(spans)) {
            spans = null;
            if (!crossing(armory)) {
                wants_bridge = false;
                next_bridge = time + 120f;
            }
            return;
        }
        if (owner.getUpgradeLevel(ResearchContainer.BRIDGES) == 0 || !owner.canBuild(Race.BUILDING_BRIDGE)) return;
        var template = owner.getRace().getBuildingTemplate(Race.BUILDING_BRIDGE);
        var job = new Works(6, time + 420f, true);
        for (var s : spans) job.parts.add((LandBuilding) template.create(owner, s[0], s[1]));
        works.add(job);
        begun++;
        line = spans;
        mends = 4;
        spans = null;
        next_send = 0f;
        next_bridge = time + 200f;
    }

    int[][] line; // the bridge last begun
    int mends, begun;

    /** Puts back the spans that were knocked out of the last bridge, or never finished. False: nothing to do there. */
    boolean mend(float time) {
        var there = new LandBuilding[line.length];
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.isPlaced() && id(b) == Race.BUILDING_BRIDGE) for (
                                                                                                                  int i = 0; i < line.length; i++
            ) if (b.getGridX() == line[i][0] && b.getGridY() == line[i][1]) there[i] = b;
        var job = new Works(6, time + 240f, true);
        var template = owner.getRace().getBuildingTemplate(Race.BUILDING_BRIDGE);
        for (int i = 0; i < line.length; i++) {
            if (there[i] != null) {
                if (!there[i].isComplete() || there[i].getHitPoints() < 45) job.parts.add(there[i]);
                continue;
            }
            if (!BridgeSpan.isPlacingLegal(grid, line[i][0], line[i][1])) {
                if (mends <= 0) {
                    line = null;
                    return false;
                }
                mends--;
                return true;
            }
            job.parts.add((LandBuilding) template.create(owner, line[i][0], line[i][1]));
        }
        if (job.parts.size() == 0) return false;
        if (mends-- <= 0) {
            line = null;
            next_bridge = time + 240f;
            return true;
        }
        if (!owner.canBuild(Race.BUILDING_BRIDGE)) return true;
        works.add(job);
        next_send = 0f;
        return true;
    }

    /**
     * The AIs' own play goes by the islands the map was made with, and sails. Where a bridge has joined two of
     * them, the warriors who stand idle march over it as soon as there are enough of them.
     */
    void cross(LandBuilding armory) {
        var players = owner.getWorld().getPlayers();
        int island = armory.getIslandId();
        for (int p = 0; p < players.length; p++) {
            if (ways.get(p).size() == 0) continue;
            int[] seat = seat(players[p]);
            int goal = ways.get(p).get(0)[0];
            if (grid.getIslandId(mid(goal % w), mid(goal / w)) == island) continue;
            var go = new ArrayList<Selectable<?>>();
            int home = 0;
            for (Selectable<?> s : owner.getUnits().getSet())
                if (
                    s instanceof Unit u &&
                            !u.isDead() &&
                            !u.isMounted() &&
                            u.isWarrior() &&
                            !u.isObjectiveHold() &&
                            u.getPrimaryController() instanceof IdleController
                ) {
                    if (u.getIslandId() == island && home < 5) {
                        home++;
                        continue;
                    } // (some stay)
                    go.add(u);
                }
            if (go.size() < 12) return;
            owner.setLandscapeTarget(go.toArray(new Selectable<?>[0]), seat[0], seat[1], Action.ATTACK, true);
            return;
        }
    }

    /** A place for a dock on the shore where the bridge is to begin, or null. */
    public LandBuilding dockSite(LandBuilding armory) {
        if (spans == null) return null;
        var template = owner.getRace().getBuildingTemplate(Race.BUILDING_DOCK);
        for (int r = 2; r <= 18; r++) for (int y = spans[0][1] - r; y <= spans[0][1] + r; y++) for (
                                                                                                    int x = spans[0][0] - r; x <= spans[0][0] + r; x++
        ) if (
            (Math.abs(x - spans[0][0]) == r || Math.abs(y - spans[0][1]) == r) &&
                    x >= 4 &&
                    y >= 4 &&
                    x < size - 4 &&
                    y < size - 4 &&
                    land(x, y) &&
                    onOurs(x, y, armory) &&
                    LandBuilding.isPlacingLegal(grid, template, x, y)
        ) return (LandBuilding) template.create(owner, x, y);
        return null;
    }

    boolean onOurs(int x, int y, LandBuilding armory) {
        return grid.getIslandId(x, y) == armory.getIslandId();
    }

    boolean legal(int[][] l) {
        for (var s : l) if (!BridgeSpan.isPlacingLegal(grid, s[0], s[1])) return false;
        return true;
    }

    static final int[] DX = {1, 2, 1, 1, 0, -1, -1, -2, -1, -2, -1, -1, 0, 1, 1, 2},
            DY = {0, 1, 1, 2, 1, 2, 1, 1, 0, -1, -1, -2, -1, -2, -1, -1};

    // the crossing that is being looked for: first how far everything is from us, then from each enemy, then row by row
    float[] ours;
    int cross_stage, cross_at, cross_row, reach;
    float cross_best, cross_limit, cross_now;
    int[][] cross_found;

    /**
     * Starts looking for the shortest crossing that makes the way to some enemy a good deal shorter, as a row of spans
     * from our side. False: there is no way to.
     */
    boolean crossing(LandBuilding armory) {
        int home = open(armory.getGridX(), armory.getGridY());
        if (home < 0) return false;
        spread(home, -1, null);
        reach = variety.pace() > 1.1f ? 26 : 38; // (the harder AIs span wider water)
        cross_best = FAR;
        cross_found = null;
        cross_stage = 0;
        cross_at = -1;
        searching = crossing = true;
        return true;
    }

    void seek(float time, int n) {
        var players = owner.getWorld().getPlayers();
        if (cross_stage < 2) {
            if (!go(n)) return;
            if (cross_stage == 0) ours = (float[]) dist.clone();
            else {
                cross_stage = 2;
                cross_row = 1;
                return;
            }
        } else {
            rows(players[cross_at], Math.max(1, n / 250));
            if (cross_row < w - 1) return;
        }
        // the next enemy
        while (++cross_at < players.length) {
            var p = players[cross_at];
            if (!owner.isEnemy(p) || !p.isAlive()) continue;
            job_seat = seat(p);
            int goal = open(job_seat[0], job_seat[1]);
            if (goal < 0) continue;
            cross_now = ours[goal];
            cross_limit = Math.min(cross_best, cross_now >= FAR ? FAR : cross_now * 0.62f);
            spread(goal, -1, null, cross_now >= FAR ? reach / C + 1 : 0); // (cut off: perhaps over several bridges, one after the other)
            cross_stage = 1;
            return;
        }
        searching = crossing = false;
        spans = cross_found;
        cross_found = null;
        wants_bridge = spans != null;
        next_bridge = spans == null ? time + 120f : time;
    }

    void rows(Player p, int rows) {
        int[] seat = job_seat;
        int end = Math.min(w - 1, cross_row + rows);
        for (int cy = cross_row; cy < end; cy++) for (int cx = 1; cx < w - 1; cx++) {
            int c = cx + cy * w;
            if (
                ours[c] >= cross_limit ||
                        walk[c] < 5 ||
                        (walk[c] == 16 && walk[c + 1] == 16 && walk[c - 1] == 16 && walk[c + w] == 16
                                && walk[c - w] == 16)
            ) continue; // (only by the water)
            for (int a = 0; a < 16; a++) {
                // from the last land cell on this side to the first on the other
                int x = mid(cx),
                        y = mid(cy);
                if (!land(x, y)) continue;
                float len = (float) Math.sqrt(DX[a] * DX[a] + DY[a] * DY[a]);
                int sx = -1,
                        sy = -1,
                        ex = -1,
                        ey = -1;
                for (int k = 1; k <= reach; k++) {
                    int qx = mid(cx) + Math.round((DX[a] * k) / len),
                            qy = mid(cy) + Math.round((DY[a] * k) / len);
                    if (qx < 2 || qy < 2 || qx >= size - 2 || qy >= size - 2) break;
                    if (sx < 0) {
                        if (land(qx, qy)) {
                            x = qx;
                            y = qy;
                            if (k > 5) break;
                            continue;
                        }
                        if (!grid.isWater(qx, qy)) break;
                        sx = x;
                        sy = y;
                    } else if (land(qx, qy)) {
                        ex = qx;
                        ey = qy;
                        break;
                    } else if (!grid.isWater(qx, qy)) break;
                }
                if (ex < 0) continue;
                int e = sq(ex, ey);
                if (cross_now >= FAR && ours[e] < FAR) continue; // (back to our own land)
                if (dist[e] >= FAR) {
                    int near = open(ex, ey);
                    if (near < 0) continue;
                    e = near;
                }
                float cost = ours[c] + (float) Math.sqrt(dist2(sx, sy, ex, ey)) * 2.5f + dist[e];
                int close = dist2(ex, ey, seat[0], seat[1]);
                if (close < 30 * 30) cost += 60f; // (not onto their doorstep, if there is another place)
                if (cost >= cross_limit) continue;
                var l = BridgeSpan.layout(grid, sx, sy, ex, ey);
                if (l.length == 0 || l.length > (reach > 30 ? 9 : 6)) continue;
                boolean ok = true;
                for (var s : l) ok &= s[2] == 1;
                if (!ok) continue;
                cross_limit = cost;
                cross_best = cost;
                cross_found = l;
            }
        }
        cross_row = end;
    }
}
