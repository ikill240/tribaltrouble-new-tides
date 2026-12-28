package com.oddlabs.tt.fog;

import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.landscape.HeightMap;
import com.oddlabs.tt.landscape.TreeSupply;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.landscape.WorldParameters;
import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.Action;
import com.oddlabs.tt.model.Army;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.Elements;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.SupplyContainer;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.behaviour.AttackBehaviour;
import com.oddlabs.tt.model.behaviour.HarvestBehaviour;
import com.oddlabs.tt.model.behaviour.MagicBehaviour;
import com.oddlabs.tt.pathfinder.Movable;
import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.AI;
import com.oddlabs.tt.player.ExtendedAIPlan;
import com.oddlabs.tt.player.ExtendedTactics;
import com.oddlabs.tt.player.NavalCommander;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.player.PlayerInfo;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

//
// WorldParameters.getFogOfWar() picks the mode for every player of a game (the host's choice in multiplayer):
// ALL_VISIBLE (0) no fog: the original game, nothing here runs and nothing is created (the goldens are unchanged)
// NORMAL (1) unexplored ground is black, explored ground out of sight is greyed, enemies are seen only in sight
// EXPLORED (2) the island starts explored (grey); enemies are still seen only in sight
//
// Sight is shared by a team. Every 10 ticks each team's sight is stamped into a grid of 4 m cells: a cell is in sight
// when it holds the latest stamp, and explored when it holds any stamp. Enemy units are known while they are in sight;
// enemy buildings once they have been in sight (their remains stay on the map, as in AoE II).
//
// The AIs obey it. While an AI (or one of its helpers) thinks, that AI's player is the "observer", and for it:
// - an enemy's getUnits() holds only what its team knows; the unit and building counts are the known ones;
// - unit-grid scans don't see enemies out of sight;
// - an enemy's start position is a guess until the team has seen that spot or one of that enemy's buildings.
// So an AI has to find you first. Each AI team sends one scout (a warrior, or a peon at the start) towards its guesses
// until it has found every enemy; its own AI doesn't see that unit while it scouts.
//
// Everything here only reads the simulation and gives the AIs' orders through the usual Player calls, in tick order, so
// every computer of a game computes the same thing (lockstep stays in step).
public final class FogOfWar {

    public static final int ALL_VISIBLE = 0,
            NORMAL = 1,
            EXPLORED = 2;
    /** Unit-grid cells (2 m) per fog cell. */
    public static final int CELL = 2;
    static final float METERS_PER_CELL = CELL * HeightMap.METERS_PER_UNIT_GRID;
    /** Ticks between two sight updates (0.2 s). */
    static final int INTERVAL = 10;
    /** Ticks between two looks at the scouts (5 s), and before a dead scout is replaced (40 s). */
    static final int SCOUT_INTERVAL = 250,
            SCOUT_REPLACE = 2000;
    /** Fog cells around an enemy's start that give its camp away once looked at (12 m). */
    static final int START_RADIUS = 3;

    /** True once any world with fog exists (a cheap first test on the hot paths). */
    public static volatile boolean active;
    /** The player whose AI is thinking on this thread (null: no filtering). */
    private static Player s_observer;
    private static int s_epoch;
    /** The local player (who the screen shows the island to), set by the renderer. */
    private static @Nullable Player viewer;

    public static void setViewer(@Nullable Player player) {
        viewer = player;
    }

    public final World world;
    public final int mode;
    public final int size; // fog cells per side
    final int map_meters;
    int countdown = 1;
    int scout_countdown = 50;
    int ticks;
    char gen; // the latest stamp
    final List<Team> teams = new ArrayList<>();
    final Map<Integer, Team> by_team = new LinkedHashMap<>();

    static final class Team {

        Team(int team, int slot, char[] seen, char[] near) {
            this.team = team;
            this.slot = slot;
            this.seen = seen;
            this.near = near;
        }

        public final int team, slot;
        public final char[] seen;
        public final char[] near; // New Tides: ground looked at from close by (who hides among trees is found there)
        public final List<Player> members = new ArrayList<>();
        public HashSet<Object> known_extra; // known buildings, for slots beyond the Selectable's bit mask
        public final HashSet<Object> found = new LinkedHashSet<>(); // enemies whose base it knows
        public final List<float[]> guesses = new ArrayList<>();
        // the scout
        public Unit scout;
        public int scout_gx = -1,
                scout_gy = -1,
                next_scout;
        public float[] goal; // where the scout is going
        public final HashSet<Integer> blocked = new LinkedHashSet<>(); // fog cells it couldn't reach
        // filtered views, rebuilt for each think
        public int epoch = -1;
        public final Map<Object, Army> armies = new LinkedHashMap<>();
        public final Map<Object, int[]> counts = new LinkedHashMap<>();
    }

    FogOfWar(World world, int mode) {
        this.world = world;
        this.mode = mode;
        int grid = world.getUnitGrid().getGridSize();
        size = (grid + CELL - 1) / CELL;
        map_meters = grid * HeightMap.METERS_PER_UNIT_GRID;
        hiding = world.isExtended();
        trees = hiding ? new byte[size * size] : new byte[0];
        if (hiding) {
            for (int y = 0; y < size; y++) countTrees(y);
        }
        for (var p : world.getPlayers()) if (p != null) teamOf(p);
    }

    /** The fog of a new world (null when its parameters say All Visible). */
    public static FogOfWar create(World world, WorldParameters p) {
        int mode = p == null ? ALL_VISIBLE : p.getFogOfWar();
        if (mode != NORMAL && mode != EXPLORED) return null;
        active = true;
        var fog = new FogOfWar(world, mode);
        fog.update();
        return fog;
    }

    public static FogOfWar of(World w) {
        return w == null ? null : w.getFogOfWar();
    }

    // ------------------------------------------------------------------ hiding among trees (New Tides)
    //
    // Units that stand in a cluster of trees and neither fight, cast nor fell trees are not noticed by an enemy that
    // merely has the place in sight: someone of his has to come within SPOT_RADIUS cells (towers: TOWER_SPOT_RADIUS).

    static final int SPOT_RADIUS = 2,
            TOWER_SPOT_RADIUS = 3; // fog cells (4 m)
    /** Trees in the 3 x 3 fog cells (12 m) around a unit that hide it. */
    static final int COVER = 4;
    final boolean hiding;
    final byte[] trees; // trees per fog cell, counted again a few rows at a time
    int tree_row;

    void countTrees(int cy) {
        var grid = world.getUnitGrid();
        int n = grid.getGridSize();
        for (int cx = 0; cx < size; cx++) {
            int c = 0;
            for (int y = cy * CELL; y < (cy + 1) * CELL && y < n; y++) for (
                                                                            int x = cx * CELL; x < (cx + 1) * CELL
                                                                                    && x < n; x++
            ) if (grid.getOccupantRaw(x, y) instanceof TreeSupply) c++;
            trees[cy * size + cx] = (byte) c;
        }
    }

    boolean covered(int cx, int cy) {
        int c = 0;
        for (int y = cy > 0 ? cy - 1 : 0; y <= cy + 1 && y < size; y++) for (
                                                                             int x = cx > 0 ? cx - 1 : 0; x <= cx + 1
                                                                                     && x < size; x++
        ) c += trees[y * size + x];
        return c >= COVER;
    }

    /** Does s stand hidden among trees (for whoever isn't close)? */
    boolean hides(Selectable<?> s) {
        if (!hiding || !(s instanceof Unit u) || u.isMounted()) return false;
        var b = u.getCurrentBehaviour();
        if (b instanceof AttackBehaviour || b instanceof HarvestBehaviour || b instanceof MagicBehaviour) return false;
        return covered(cellOf(u.getPositionX()), cellOf(u.getPositionY()));
    }

    /** Is a unit hidden among trees at the moment (for its own player's information)? */
    public static boolean hides(Unit u) {
        var fog = active ? of(u.getOwner().getWorld()) : null;
        return fog != null && fog.hides(u);
    }

    /** An enemy p's people don't notice although he is in reach, hidden among trees: nobody aims at him. */
    public static boolean unnoticed(Player p, Selectable<?> s) {
        if (!active || !(s instanceof Unit)) return false;
        var fog = of(p.getWorld());
        if (fog == null || !fog.hiding || !p.isEnemy(s.getOwner()) || !fog.hides(s)) return false;
        var team = fog.teamOf(p);
        return team != null && !fog.close(team, s.getPositionX(), s.getPositionY());
    }

    boolean close(Team team, float x, float y) {
        return team.near[cellOf(y) * size + cellOf(x)] == gen;
    }

    // ------------------------------------------------------------------ teams and sight

    Team teamOf(Player p) {
        int t = p.getPlayerInfo().getTeam();
        if (t == PlayerInfo.TEAM_NEUTRAL) return null;
        Team team = by_team.get(t);
        if (team == null) {
            team = new Team(t, teams.size(), new char[size * size], hiding ? new char[size * size] : null);
            if (team.slot >= 31) team.known_extra = new LinkedHashSet<>();
            by_team.put(t, team);
            teams.add(team);
        }
        if (!team.members.contains(p)) team.members.add(p);
        return team;
    }

    /** Sight radius in fog cells. */
    static int sightOf(Selectable<?> s) {
        var ab = s.getAbilities();
        int grid; // in unit-grid cells (2 m)
        if (s instanceof Unit u) {
            if (ab.hasAbilities(Abilities.MAGIC)) grid = 14;
            // chieftains, gods
            else if (ab.hasAbilities(Abilities.HARVEST)) grid = 10;
            // peons
            else grid = 12; // warriors
        } else if (s instanceof Movable) grid = 16;
        // ships
        else if (s instanceof Building) {
            if (ab.hasAbilities(Abilities.ATTACK)) grid = 26;
            // towers see a little past their range
            else if (ab.hasAbilities(Abilities.REPRODUCE) || ab.hasAbilities(Abilities.BUILD_ARMIES)) grid = 14;
            else grid = 12;
        } else grid = 8;
        return (grid + CELL / 2) / CELL;
    }

    static final List<int[]> s_discs = new ArrayList<>();

    static int[] disc(int r) {
        synchronized (s_discs) {
            while (s_discs.size() <= r) {
                int rr = s_discs.size();
                var l = new ArrayList<Integer>();
                for (int dy = -rr; dy <= rr; dy++) for (int dx = -rr; dx <= rr; dx++) if (
                    dx * dx + dy * dy <= rr * rr + rr
                ) {
                    l.add(dx);
                    l.add(dy);
                }
                s_discs.add(l.stream().mapToInt(Integer::intValue).toArray());
            }
            return s_discs.get(r);
        }
    }

    int cellOf(float meters) {
        int c = (int) (meters / METERS_PER_CELL);
        return c < 0 ? 0 : c >= size ? size - 1 : c;
    }

    /** Called by World.tick once per tick. */
    public void tick() {
        ticks++;
        if (--countdown <= 0) {
            countdown = INTERVAL;
            update();
        }
        if (--scout_countdown <= 0) {
            scout_countdown = SCOUT_INTERVAL;
            directScouts();
        }
    }

    void update() {
        if (++gen == 0) {
            // the stamps ran out (after hours): keep what's explored, start again
            for (var t : teams) for (int i = 0; i < t.seen.length; i++) if (t.seen[i] != 0) t.seen[i] = 1;
            if (hiding) for (var t : teams) Arrays.fill(t.near, (char) 0);
            gen = 2;
        }
        if (hiding) for (int k = 0; k < 4; k++) {
            countTrees(tree_row);
            if (++tree_row >= size) tree_row = 0;
        }
        var players = world.getPlayers();
        for (var p : players) {
            if (p == null) continue;
            var team = teamOf(p);
            if (team == null) continue;
            var seen = team.seen;
            // the Far Sight upgrade shows the tribe and its allies everything
            if (p.hasFarSight()) {
                for (int i = 0; i < seen.length; i++) seen[i] = gen;
                if (hiding) for (int i = 0; i < team.near.length; i++) team.near[i] = gen;
                continue;
            }
            float far = Elements.sight(p); // (an Elemental tribe sees further where it is at home)
            var it = p.realUnits().getSet().iterator();
            while (it.hasNext()) {
                if (!(it.next() instanceof Selectable<?> s) || s.isDead()) continue;
                int cx = cellOf(s.getPositionX()),
                        cy = cellOf(s.getPositionY());
                var disc = disc(Math.round(sightOf(s) * far));
                for (int k = 0; k < disc.length; k += 2) {
                    int x = cx + disc[k],
                            y = cy + disc[k + 1];
                    if (x >= 0 && x < size && y >= 0 && y < size) seen[y * size + x] = gen;
                }
                if (hiding) {
                    disc = disc(
                            isStatic(s) && s.getAbilities().hasAbilities(
                                    Abilities.ATTACK) ? TOWER_SPOT_RADIUS : SPOT_RADIUS
                    );
                    for (int k = 0; k < disc.length; k += 2) {
                        int x = cx + disc[k],
                                y = cy + disc[k + 1];
                        if (x >= 0 && x < size && y >= 0 && y < size) team.near[y * size + x] = gen;
                    }
                }
            }
        }
        if (hiding) {
            beaten.clear();
            for (var p : players) if (p != null && p.nearlyGone()) beaten.add(p);
        }
        // what each team learns: enemy buildings in sight, and enemy bases
        for (var team : teams) {
            if (team.members.size() == 0) continue;
            var me = team.members.get(0);
            for (var e : players) {
                if (e == null || !me.isEnemy(e)) continue;
                boolean found = team.found.contains(e);
                var it = e.realUnits().getSet().iterator();
                while (it.hasNext()) {
                    if (!(it.next() instanceof Selectable<?> s) || s.isDead() || !isStatic(s)) continue;
                    if (team.seen[cellOf(s.getPositionY()) * size + cellOf(s.getPositionX())] != gen) continue;
                    markKnown(team, s);
                    found = true;
                }
                if (found || seenNear(team, e.realStartX(), e.realStartY())) team.found.add(e);
            }
            guesses(team);
        }
    }

    /** Has the team looked at the ground around (x, y) (where an enemy started: its camp is there)? */
    boolean seenNear(Team team, float x, float y) {
        int cx = cellOf(x),
                cy = cellOf(y);
        var disc = disc(START_RADIUS);
        for (int k = 0; k < disc.length; k += 2) {
            int gx = cx + disc[k],
                    gy = cy + disc[k + 1];
            if (gx >= 0 && gx < size && gy >= 0 && gy < size && team.seen[gy * size + gx] != 0) return true;
        }
        return false;
    }

    static boolean isStatic(Selectable<?> s) {
        return s instanceof Building && !(s instanceof Movable);
    }

    static void markKnown(Team team, Selectable<?> s) {
        if (team.slot < 31) s.setFogKnown(team.slot);
        else team.known_extra.add(s);
    }

    static boolean isKnownBuilding(Team team, Selectable<?> s) {
        if (team.slot < 31) return s.isFogKnown(team.slot);
        return team.known_extra.contains(s);
    }

    boolean inSight(Team team, float x, float y) {
        return team.seen[cellOf(y) * size + cellOf(x)] == gen;
    }

    /** New Tides: tribes with next to nothing left can't hide any more (they are marked on the map as well). */
    final HashSet<Object> beaten = new LinkedHashSet<>();

    /** Does this team know about s (an enemy's unit or building)? */
    boolean knows(Team team, Selectable<?> s) {
        if (isStatic(s) && isKnownBuilding(team, s)) return true;
        if (hiding && beaten.contains(s.getOwnerNoCheck())) return true;
        return (inSight(team, s.getPositionX(), s.getPositionY()) &&
                (!hides(s) || close(team, s.getPositionX(), s.getPositionY())));
    }

    // ------------------------------------------------------------------ guesses at the enemy bases

    /**
     * Points the team hasn't seen yet, on the circle its home lies on (other tribes usually start there
     * too), the far side first.
     */
    void guesses(Team team) {
        team.guesses.clear();
        float c = map_meters * 0.5f,
                hx = 0,
                hy = 0;
        int n = 0;
        for (var m : team.members) {
            hx += m.realStartX();
            hy += m.realStartY();
            n++;
        }
        if (n == 0) return;
        hx /= n;
        hy /= n;
        float dx = hx - c,
                dy = hy - c;
        float r = (float) Math.sqrt(dx * dx + dy * dy);
        if (r < map_meters * 0.2f) r = map_meters * 0.3f;
        double a0 = StrictMath.atan2(dy, dx) + Math.PI;
        final int N = 16;
        float margin = 12f;
        for (int i = 0; i < N; i++) {
            int k = ((i + 1) / 2) * (i % 2 == 0 ? -1 : 1);
            double a = a0 + k * ((2 * Math.PI) / N);
            for (float f = 1f; f >= 0.45f; f -= 0.25f) {
                // and nearer the middle, where the circle leaves the map
                float x = c + (float) StrictMath.cos(a) * r * f,
                        y = c + (float) StrictMath.sin(a) * r * f;
                x = x < margin ? margin : x > map_meters - margin ? map_meters - margin : x;
                y = y < margin ? margin : y > map_meters - margin ? map_meters - margin : y;
                int cell = cellOf(y) * size + cellOf(x);
                if (team.seen[cell] == 0 && !team.blocked.contains(cell) && !nearFound(team, x, y)) {
                    team.guesses.add(new float[]{x, y});
                    break;
                }
            }
        }
    }

    /** is (x, y) in the home of an enemy the team has already found? (no one else lives there) */
    boolean nearFound(Team team, float x, float y) {
        float r = map_meters * 0.12f;
        for (var e : world.getPlayers()) {
            if (e == null || !team.found.contains(e)) continue;
            float dx = x - e.realStartX(),
                    dy = y - e.realStartY();
            if (dx * dx + dy * dy < r * r) return true;
        }
        return false;
    }

    /** Where the team thinks enemy e started. */
    float[] believed(Team team, Player e) {
        if (team.found.contains(e) || team.guesses.size() == 0) return new float[]{e.realStartX(), e.realStartY()};
        // the k-th enemy not found yet gets the k-th guess
        int k = 0;
        for (var p : world.getPlayers()) {
            if (p == e) break;
            if (p != null && team.members.size() > 0 && team.members.get(0).isEnemy(p) && !team.found.contains(p)) k++;
        }
        return team.guesses.get(k % team.guesses.size());
    }

    // ------------------------------------------------------------------ the scouts

    void directScouts() {
        for (var team : teams) {
            Player boss = null;
            for (var m : team.members)
                if (m.getAI() != null && m.realUnits().getSet().size() > 0) {
                    boss = m;
                    break;
                }
            if (boss == null) {
                team.scout = null;
                continue;
            }
            Player target = null;
            for (var e : world.getPlayers())
                if (e != null && boss.isEnemy(e) && e.realUnits().getSet().size() > 0 && !team.found.contains(e)) {
                    target = e;
                    break;
                }
            if (target == null) {
                team.scout = null;
                continue;
            } // everyone found: the scout goes back to its AI
            var sc = team.scout;
            if (sc == null || sc.isDead() || sc.getOwner() != boss || !boss.realUnits().contains(sc)) {
                if (sc != null) {
                    team.next_scout = ticks + SCOUT_REPLACE;
                    if (team.goal != null) team.blocked.add(cellOf(team.goal[1]) * size + cellOf(team.goal[0])); // lost on the way: try elsewhere
                }
                team.scout = sc = null;
                team.scout_gx = -1;
                team.goal = null;
                if (ticks < team.next_scout) continue;
                sc = team.scout = pickScout(boss);
                if (sc == null) continue;
            }
            sc.setHumanOverrideUntilTick(world.getTick() + SCOUT_INTERVAL + 50); // the AIs that honour it leave it be
            // keep going to the same place until it's been looked at (or the scout can't get there)
            float[] g = team.goal;
            if (g != null) {
                int gc = cellOf(g[1]) * size + cellOf(g[0]);
                if (team.seen[gc] != 0) g = null;
                else if (!sc.isMoving() && team.scout_gx >= 0) {
                    team.blocked.add(gc);
                    g = null;
                }
            }
            if (g == null) {
                g = scoutGoal(team, sc);
                if (g == null) g = believed(team, target);
                team.goal = g;
            }
            int gx = UnitGrid.toGridCoordinate(g[0]),
                    gy = UnitGrid.toGridCoordinate(g[1]);
            if (gx != team.scout_gx || gy != team.scout_gy) {
                team.scout_gx = gx;
                team.scout_gy = gy;
                boss.setLandscapeTarget(new Selectable<?>[]{sc}, gx, gy, Action.MOVE, false);
            }
        }
    }

    /**
     * Where the scout looks next: the unexplored guess near it and far from home (so it crosses to the
     * far side first, then sweeps round the circle instead of zigzagging across it).
     */
    static float[] scoutGoal(Team team, Unit sc) {
        if (team.guesses.size() == 0 || team.members.size() == 0) return null;
        float hx = 0,
                hy = 0;
        for (var m : team.members) {
            hx += m.realStartX();
            hy += m.realStartY();
        }
        hx /= team.members.size();
        hy /= team.members.size();
        float sx = sc.getPositionX(),
                sy = sc.getPositionY();
        float[] best = null;
        double best_score = Double.MAX_VALUE;
        for (var g : team.guesses) {
            double ds = Math.sqrt((g[0] - sx) * (g[0] - sx) + (g[1] - sy) * (g[1] - sy));
            double dh = Math.sqrt((g[0] - hx) * (g[0] - hx) + (g[1] - hy) * (g[1] - hy));
            double score = ds - 1.25 * dh;
            if (score < best_score) {
                best_score = score;
                best = g;
            }
        }
        return best;
    }

    /** A warrior if there is one, else a peon (never the chieftain), out on the island. */
    static Unit pickScout(Player p) {
        Unit best = null;
        int best_score = 0;
        boolean nt = p.getWorld().isExtended(); // (New Tides: a real Scout goes before any other warrior)
        var scout = p.getRace().getUnitTemplate(Race.UNIT_SCOUT);
        var it = p.realUnits().getSet().iterator();
        while (it.hasNext()) {
            if (!(it.next() instanceof Unit u) || u.isDead() || !u.isEnabled()) continue;
            var ab = u.getAbilities();
            if (ab.hasAbilities(Abilities.MAGIC)) continue;
            int score = u.isWarrior() ? 2 : ab.hasAbilities(Abilities.HARVEST) ? 1 : 0;
            if (nt && score == 2 && u.getTemplate() == scout) score = 3;
            if (score > best_score) {
                best = u;
                best_score = score;
                if (score == (nt ? 3 : 2)) break;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ the AIs' view

    /** Whose eyes an animated Object thinks with (an AI and its helpers), or null. */
    public static Player observerFor(Animated a) {
        Player p = a instanceof AI ai ? ai.getOwner() : a instanceof ExtendedAIPlan plan ? plan.getOwner() : a instanceof ExtendedTactics tac ? tac.getOwner() : a instanceof NavalCommander nav ? nav.getOwner() : null;
        return p != null && p.getWorld() != null && p.getWorld().getFogOfWar() != null ? p : null;
    }

    public static @Nullable Player current() {
        return s_observer;
    }

    /** Thinks with p's eyes until leave(). Returns what to give leave(). */
    public static Player enter(Player p) {
        var prev = s_observer;
        s_observer = p;
        s_epoch++;
        return prev;
    }

    /** enter(p) when p's world has fog, else nothing (null). */
    public static Object enterIfFog(Player p) {
        if (!active || p == null || p.getWorld() == null || p.getWorld().getFogOfWar() == null) return null;
        return new Saved(enter(p));
    }

    private record Saved(@Nullable Player prev) {
    }

    /** Ends enterIfFog (null: it did nothing). */
    public static void leave(Object saved) {
        if (saved instanceof Saved s) {
            s_observer = s.prev();
            s_epoch++;
        }
    }

    /** Ends enter(). */
    public static void leavePlayer(Player prev) {
        s_observer = prev;
        s_epoch++;
    }

    private @Nullable Team observerTeam() {
        Player obs = s_observer;
        if (obs == null || obs.getWorld() != world) return null;
        var team = teamOf(obs);
        if (team != null && team.epoch != s_epoch) {
            team.epoch = s_epoch;
            team.armies.clear();
            team.counts.clear();
        }
        return team;
    }

    /**
     * Player.getUnits() for the observer: an enemy's known units and buildings; its own army without the
     * scout. Null: the real set.
     */
    public static Army unitsFor(Player p) {
        var obs = s_observer;
        if (obs == null) return null;
        var fog = obs.getWorld() != null ? obs.getWorld().getFogOfWar() : null;
        return fog != null ? fog.knownUnits(p) : null;
    }

    private @Nullable Army knownUnits(@NonNull Player p) {
        Player obs = s_observer;
        var team = observerTeam();
        if (team == null) return null;
        boolean enemy = obs.isEnemy(p);
        boolean hide_scout = !enemy && team.scout != null && team.scout.getOwner() == p;
        if (!enemy && !hide_scout) return null;
        Army army = team.armies.get(p);
        if (army != null) return army;
        army = new Army();
        int units = 0,
                buildings = 0;
        for (Selectable<?> s : p.realUnits().getSet()) {
            if (hide_scout ? s == team.scout : !knows(team, s)) continue;
            army.add(s);
            if (s instanceof Unit) units++;
            else buildings++;
        }
        team.armies.put(p, army);
        if (enemy) team.counts.put(p, new int[]{units, buildings});
        return army;
    }

    private static final class KnownCount extends SupplyContainer {

        final int n;

        KnownCount(int n) {
            super(Integer.MAX_VALUE);
            this.n = n;
        }

        @Override
        public int getNumSupplies() {
            return n;
        }
    }

    /**
     * Player.getUnitCountContainer() / getBuildingCountContainer() for the observer looking at an enemy:
     * how many it knows of. Null: the real counter.
     */
    public static SupplyContainer countFor(Player p, boolean units) {
        var obs = s_observer;
        if (obs == null || !obs.isEnemy(p)) return null;
        var fog = obs.getWorld() != null ? obs.getWorld().getFogOfWar() : null;
        if (fog == null) return null;
        var team = fog.observerTeam();
        if (team == null) return null;
        int[] c = team.counts.get(p);
        if (c == null) {
            fog.knownUnits(p);
            c = team.counts.get(p);
        }
        return c == null ? null : new KnownCount(units ? c[0] : c[1]);
    }

    /** Player.getStartX/Y() for the observer looking at an enemy: where it thinks the enemy's base is. */
    public static float believedStart(Player p, int axis) {
        Player obs = s_observer;
        if (obs == null || obs == p || !obs.isEnemy(p)) return Float.NaN;
        var fog = obs.getWorld() != null ? obs.getWorld().getFogOfWar() : null;
        var team = fog != null ? fog.observerTeam() : null;
        return team == null ? Float.NaN : fog.believed(team, p)[axis];
    }

    /** Unit-grid scans for the observer: an enemy out of sight is not there. */
    public static Occupant mask(Occupant o) {
        if (o == null || !(o instanceof Selectable<?> s)) return o;
        var obs = s_observer;
        if (obs == null) return o;
        var owner = s.getOwnerNoCheck();
        if (owner == null || !obs.isEnemy(owner)) return o;
        var fog = obs.getWorld() != null ? obs.getWorld().getFogOfWar() : null;
        if (fog == null) return o;
        var team = fog.observerTeam();
        return team == null || fog.knows(team, s) ? o : null;
    }

    // ------------------------------------------------------------------ the screen

    Team viewerTeam() {
        var v = viewer;
        if (v == null || v.getWorld() != world) return null;
        int t = v.getPlayerInfo().getTeam();
        return by_team.get(t);
    }

    /** Hide s from the local player? (an enemy unit out of sight, or an enemy building never seen) */
    public static boolean hiddenFromViewer(Selectable<?> s) {
        if (!active || s == null) return false;
        var v = viewer;
        if (v == null) return false;
        var fog = v.getWorld() != null ? v.getWorld().getFogOfWar() : null;
        if (fog == null) return false;
        var owner = s.getOwnerNoCheck();
        if (owner == null || !v.isEnemy(owner)) return false;
        var team = fog.viewerTeam();
        if (team == null) return false;
        if (isStatic(s)) return team.slot < 31 ? !s.isFogKnown(team.slot) && !fog.inSight(team, s.getPositionX(),
                s.getPositionY()) : false;
        return (!fog.inSight(team, s.getPositionX(), s.getPositionY()) ||
                (fog.hides(s) && !fog.close(team, s.getPositionX(), s.getPositionY())));
    }

    /** Is a point out of the local player's sight? (thrown weapons there are not drawn) */
    public static boolean pointHiddenFromViewer(World w, float x, float y) {
        if (!active) return false;
        var fog = of(w);
        var team = fog != null ? fog.viewerTeam() : null;
        return team != null && !fog.inSight(team, x, y);
    }

    /**
     * The local player's view of the island, one byte per fog cell (row 0 = the south edge):
     * 0 unexplored, 128 explored, 255 in sight. False when there's nothing to show (no fog, or no local team).
     */
    public boolean fillView(byte[] dst) {
        var team = viewerTeam();
        if (team == null || dst == null || dst.length < size * size) return false;
        var seen = team.seen;
        char g = gen;
        byte explored = (byte) 128,
                unexplored = mode == EXPLORED ? explored : 0;
        for (int i = 0; i < size * size; i++) {
            char s = seen[i];
            dst[i] = s == g ? (byte) 255 : s != 0 ? explored : unexplored;
        }
        return true;
    }

    /** Fog cells per side. */
    public int getSize() {
        return size;
    }

    public float metersPerCell() {
        return METERS_PER_CELL;
    }
}
