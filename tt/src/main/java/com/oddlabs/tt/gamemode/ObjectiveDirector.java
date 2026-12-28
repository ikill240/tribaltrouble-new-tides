package com.oddlabs.tt.gamemode;

import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.Action;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.player.PlayerInfo;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;

/**
 * Makes every computer player play the game mode's objective, whatever AI it runs (Normal, Hard, Expert, Ultra,
 * Fable, Gauntlet): none of them knew about King of the Hill, King of the Island or Survival, so they fought a
 * standard game and the objective was left to chance.
 * <p>
 * Each AI player gives up a share of its warriors to the director, which holds them on the objective - the hill,
 * the statues its team needs, or (Survival) its own base - and sends them back whenever they drift off. Held units
 * take orders only from the director ({@link Unit#isObjectiveHold}), so the AI can't pull them away again; the
 * rest of the army is the AI's to use as before. When an enemy team is on its way to winning, the share goes up
 * to almost everything. In Survival the attackers' wave warriors march on the defenders instead of idling at home.
 * <p>
 * Part of the simulation (game time, no randomness, a fixed order), so every computer in a multiplayer game does
 * the same.
 */
public final class ObjectiveDirector implements Animated {
    private static final float PERIOD = 3f;
    private static final int MAX_HELD = 40;

    private final @NonNull World world;
    private final float @NonNull [] xs;
    private final float @NonNull [] ys;
    private final float radius;
    private final int needed;
    private final @NonNull IntUnaryOperator controller;
    private final @NonNull IntSupplier leader;
    /** Survival: who defends (null for the hold modes). */
    private final @Nullable Predicate<@NonNull Player> defender;
    private final @NonNull List<@NonNull List<@NonNull Unit>> held = new ArrayList<>();
    private final @NonNull List<@NonNull Unit> marching = new ArrayList<>();
    private float time;
    private float next;

    private ObjectiveDirector(@NonNull World world, float @NonNull [] xs, float @NonNull [] ys, float radius,
            int needed, @NonNull IntUnaryOperator controller, @NonNull IntSupplier leader,
            @Nullable Predicate<@NonNull Player> defender) {
        this.world = world;
        this.xs = xs;
        this.ys = ys;
        this.radius = radius;
        this.needed = Math.max(1, Math.min(needed, xs.length));
        this.controller = controller;
        this.leader = leader;
        this.defender = defender;
        for (int i = 0; i < world.getPlayers().length; i++)
            held.add(new ArrayList<>());
    }

    /**
     * Hold points (King of the Hill: one, King of the Island: the statues). {@code controller} gives the team holding
     * point i (or TEAM_NEUTRAL), {@code leader} the team on its way to winning (or TEAM_NEUTRAL).
     */
    public static void hold(@NonNull World world, float @NonNull [] xs, float @NonNull [] ys, float radius, int needed,
            @NonNull IntUnaryOperator controller, @NonNull IntSupplier leader) {
        if (hasAI(world))
            world.getAnimationManagerGameTime().registerAnimation(
                    new ObjectiveDirector(world, xs, ys, radius, needed, controller, leader, null));
    }

    /** Survival: defenders guard their bases; the attackers' wave warriors (see {@link #march}) attack them. */
    public static @Nullable ObjectiveDirector survival(@NonNull World world,
            @NonNull Predicate<@NonNull Player> defender) {
        if (!hasAI(world))
            return null;
        ObjectiveDirector d = new ObjectiveDirector(world, new float[0], new float[0], 14f, 1,
                i -> PlayerInfo.TEAM_NEUTRAL,
                () -> PlayerInfo.TEAM_NEUTRAL, defender);
        world.getAnimationManagerGameTime().registerAnimation(d);
        return d;
    }

    /** A Survival wave warrior: the director takes it to the nearest defender. */
    public void march(@NonNull Unit u) {
        if (u.getOwner().getAI() == null)
            return;
        u.setObjectiveHold(true);
        marching.add(u);
    }

    /** How many of a player's units are on the march for an objective. */
    public int marchingOf(@NonNull Player p) {
        int n = 0;
        for (Unit u : marching) {
            if (u.getOwner() == p) {
                n++;
            }
        }
        return n;
    }

    private static boolean hasAI(@NonNull World world) {
        for (Player p : world.getPlayers())
            if (p.getAI() != null)
                return true;
        return false;
    }

    @Override
    public void animate(float t) {
        time += t;
        if (time < next)
            return;
        next = time + PERIOD;
        Player[] players = world.getPlayers();
        for (int i = 0; i < players.length; i++) {
            Player p = players[i];
            List<Unit> mine = held.get(i);
            if (p.getAI() == null || !p.isAlive()) {
                release(mine);
                continue;
            }
            if (defender != null) {
                if (defender.test(p))
                    guardHome(p, mine);
                else
                    release(mine);
            } else
                holdPoints(p, mine);
        }
        if (defender != null)
            marchOnDefenders();
    }

    // ---- King of the Hill / King of the Island ----------------------------------------------------------------

    private void holdPoints(@NonNull Player p, @NonNull List<@NonNull Unit> mine) {
        int team = p.getPlayerInfo().getTeam();
        if (team == PlayerInfo.TEAM_NEUTRAL) {
            release(mine);
            return;
        }
        // the points to hold: the ones our team holds, then the nearest to our start, up to what a win needs
        Integer[] order = new Integer[xs.length];
        for (int k = 0; k < order.length; k++)
            order[k] = k;
        float sx = p.getStartX();
        float sy = p.getStartY();
        java.util.Arrays.sort(order, Comparator.<Integer>comparingInt(k -> controller.applyAsInt(
                k) == team ? 0 : 1).thenComparingDouble(k -> dist2(xs[k], ys[k], sx, sy)).thenComparingInt(k -> k));
        int[] targets = new int[needed];
        for (int k = 0; k < needed; k++)
            targets[k] = order[k];
        int lead = leader.getAsInt();
        boolean urgent = lead != PlayerInfo.TEAM_NEUTRAL && lead != team;
        List<Unit> warriors = warriors(p);
        // nobody winning for a long while: commit more and more of the army, so a stalemate breaks
        float share = urgent ? .85f : .45f + .35f * Math.min(1f, time / 900f);
        int quota = (int) (warriors.size() * share);
        quota = Math.min((world.isExtended() ? Math.max(MAX_HELD, warriors.size() * 3 / 5) : MAX_HELD),
                Math.max(Math.min(4 * needed, warriors.size()), quota));
        fill(mine, warriors, quota, targets);
        if (world.isExtended() && targets.length > 1) {
            march(p, mine, targets, team);
            return;
        }
        // send the ones away from their point back to it
        for (int k = 0; k < targets.length; k++) {
            int point = targets[k];
            List<Unit> go = new ArrayList<>();
            for (int j = k; j < mine.size(); j += targets.length) {
                Unit u = mine.get(j);
                if (!u.isMoving() && dist2(u.getPositionX(), u.getPositionY(), xs[point], ys[point]) > sq(radius * .7f))
                    go.add(u);
            }
            order(p, go, xs[point], ys[point]);
        }
    }

    /**
     * New Tides: a few stay on each point that is held, and all the others go for the next one together; evenly spread
     * they were too few everywhere.
     */
    private void march(@NonNull Player p, @NonNull List<Unit> mine, int @NonNull [] targets, int team) {
        int owned = 0;
        while (owned < targets.length && controller.applyAsInt(targets[owned]) == team)
            owned++;
        int watch = owned == 0 ? 0 : owned == targets.length ? (mine.size() + owned - 1) / owned : Math.max(3,
                mine.size() * 2 / 5 / owned);
        List<Unit> left = new ArrayList<>(mine);
        for (int k = 0; k <= owned && k < targets.length; k++) {
            float x = xs[targets[k]];
            float y = ys[targets[k]];
            List<Unit> go = new ArrayList<>();
            int n = k == owned ? left.size() : Math.min(watch, left.size());
            left.sort(Comparator.<Unit>comparingDouble(u -> dist2(u.getPositionX(), u.getPositionY(), x,
                    y)).thenComparing(ObjectiveDirector::tieBreak));
            for (int j = 0; j < n; j++) {
                Unit u = left.get(j);
                if (!u.isMoving() && dist2(u.getPositionX(), u.getPositionY(), x, y) > sq(radius * .7f))
                    go.add(u);
            }
            order(p, go, x, y);
            left = new ArrayList<>(left.subList(n, left.size()));
        }
    }

    // ---- Survival ---------------------------------------------------------------------------------------------

    private void guardHome(@NonNull Player p, @NonNull List<@NonNull Unit> mine) {
        Building q = p.getQuarters();
        float hx = q != null && !q.isDead() ? q.getPositionX() : p.getStartX();
        float hy = q != null && !q.isDead() ? q.getPositionY() : p.getStartY();
        List<Unit> warriors = warriors(p);
        fill(mine, warriors, Math.min(MAX_HELD, warriors.size() / 2), null);
        List<Unit> go = new ArrayList<>();
        for (Unit u : mine)
            if (!u.isMoving() && dist2(u.getPositionX(), u.getPositionY(), hx, hy) > sq(radius))
                go.add(u);
        order(p, go, hx, hy);
    }

    private void marchOnDefenders() {
        marching.removeIf(u -> {
            if (u.isDead())
                return true;
            if (u.isMounted()) {
                u.setObjectiveHold(false);
                return true;
            }
            return false;
        });
        Player[] players = world.getPlayers();
        for (Player p : players) {
            List<Unit> go = new ArrayList<>();
            float cx = 0f;
            float cy = 0f;
            for (Unit u : marching)
                if (u.getOwner() == p && !u.isMoving()) {
                    go.add(u);
                    cx += u.getPositionX();
                    cy += u.getPositionY();
                }
            if (go.isEmpty())
                continue;
            cx /= go.size();
            cy /= go.size();
            Selectable<?> target = nearestDefender(p, cx, cy);
            if (target == null) {
                for (Unit u : go)
                    u.setObjectiveHold(false);
                marching.removeAll(go);
                continue;
            }
            // close enough: they fight on their own from here
            float tx = target.getPositionX();
            float ty = target.getPositionY();
            go.removeIf(u -> dist2(u.getPositionX(), u.getPositionY(), tx, ty) < sq(6f));
            order(p, go, tx, ty);
        }
    }

    private @Nullable Selectable<?> nearestDefender(@NonNull Player attacker, float x, float y) {
        Selectable<?> best = null;
        float best_d = Float.MAX_VALUE;
        boolean best_building = false;
        for (Player d : world.getPlayers()) {
            if (d == attacker || !attacker.isEnemy(d) || defender == null || !defender.test(d))
                continue;
            for (Selectable<?> s : d.getUnits().getSet()) {
                if (s.isDead() || s instanceof Unit u && u.isMounted())
                    continue;
                boolean building = s instanceof Building;
                float dd = dist2(s.getPositionX(), s.getPositionY(), x, y);
                // buildings first: the base is what the wave is after
                if (building && !best_building || building == best_building && (dd < best_d
                        || dd == best_d && best != null && tieBreak(s, best) < 0)) {
                    best = s;
                    best_d = dd;
                    best_building = building;
                }
            }
        }
        return best;
    }

    // ---- shared -----------------------------------------------------------------------------------------------

    private static @NonNull List<@NonNull Unit> warriors(@NonNull Player p) {
        List<Unit> list = new ArrayList<>();
        for (Selectable<?> s : p.getUnits().getSet())
            if (s instanceof Unit u && !u.isDead() && !u.isMounted() && u.isWarrior())
                list.add(u);
        return list;
    }

    /** Drops dead and garrisoned units, then grows or shrinks the held list to the quota (nearest first). */
    private void fill(@NonNull List<@NonNull Unit> mine, @NonNull List<@NonNull Unit> warriors, int quota,
            int @Nullable [] targets) {
        mine.removeIf(u -> {
            if (u.isDead())
                return true;
            if (u.isMounted()) {
                u.setObjectiveHold(false);
                return true;
            }
            return false;
        });
        while (mine.size() > quota)
            mine.removeLast().setObjectiveHold(false);
        if (mine.size() >= quota)
            return;
        List<Unit> free = new ArrayList<>();
        for (Unit u : warriors)
            if (!u.isObjectiveHold())
                free.add(u);
        Player owner = warriors.isEmpty() ? null : warriors.getFirst().getOwner();
        float ox = owner != null ? owner.getStartX() : 0f;
        float oy = owner != null ? owner.getStartY() : 0f;
        free.sort(Comparator.<Unit>comparingDouble(u -> nearestPoint(u, targets, ox, oy)).thenComparing(
                ObjectiveDirector::tieBreak));
        for (int k = 0; k < free.size() && mine.size() < quota; k++) {
            Unit u = free.get(k);
            u.setObjectiveHold(true);
            mine.add(u);
        }
    }

    private float nearestPoint(@NonNull Unit u, int @Nullable [] targets, float ox, float oy) {
        if (targets == null)
            return dist2(u.getPositionX(), u.getPositionY(), ox, oy);
        float best = Float.MAX_VALUE;
        for (int k : targets)
            best = Math.min(best, dist2(u.getPositionX(), u.getPositionY(), xs[k], ys[k]));
        return best;
    }

    private static int tieBreak(@NonNull Selectable<?> a, @NonNull Selectable<?> b) {
        int c = Integer.compare(a.getGridY(), b.getGridY());
        return c != 0 ? c : Integer.compare(a.getGridX(), b.getGridX());
    }

    private static void release(@NonNull List<@NonNull Unit> mine) {
        for (Unit u : mine)
            u.setObjectiveHold(false);
        mine.clear();
    }

    private void order(@NonNull Player p, @NonNull List<@NonNull Unit> units, float x, float y) {
        if (units.isEmpty())
            return;
        p.setDirecting(true);
        try {
            p.setLandscapeTarget(units.toArray(new Selectable<?>[0]), UnitGrid.toGridCoordinate(x),
                    UnitGrid.toGridCoordinate(y), Action.ATTACK, true);
        } finally {
            p.setDirecting(false);
        }
    }

    private static float dist2(float ax, float ay, float bx, float by) {
        float dx = ax - bx;
        float dy = ay - by;
        return dx * dx + dy * dy;
    }

    private static float sq(float v) {
        return v * v;
    }

    /** How many units are held for the objective, for logs. */
    public int heldCount() {
        int n = 0;
        for (List<Unit> l : held)
            n += l.size();
        return n + marching.size();
    }
}
