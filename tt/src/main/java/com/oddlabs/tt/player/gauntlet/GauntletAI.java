package com.oddlabs.tt.player.gauntlet;

import com.oddlabs.tt.aikit.AiLog;
import com.oddlabs.tt.aikit.AiParams;
import com.oddlabs.tt.aikit.GameTime;
import com.oddlabs.tt.global.Globals;
import com.oddlabs.tt.model.Action;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.behaviour.Controller;
import com.oddlabs.tt.model.behaviour.PlaceBuildingController;
import com.oddlabs.tt.model.behaviour.RepairController;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.AI;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.player.UnitInfo;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Computer player built to beat many allied stock Hard AIs at once. It started as a port of the Expert AI (branch
 * expert-ai of the owner's tribaltrouble checkout, package player/ai): it lays out a base by resource value, balances
 * peons between reproduction, gathering and weapon making, keeps weapons flowing into a clumped army, defends with
 * towers and the chieftain's stun, and attacks when it has the numbers. lab/gauntlet/NOTES.md records what changed
 * since, and why.
 *
 * <p>The AI only iterates insertion-ordered collections, so every peer of a multiplayer game makes the same decisions.
 */
public final class GauntletAI extends AI {
    private static final float INTEL_PERIOD = .5f;
    private static final float ECONOMY_PERIOD = 1f;
    private static final float PLAN_PERIOD = 3f;
    private static final float SCAN_PERIOD = 30f;

    private final @NonNull AiLog log;
    private final @NonNull Strategy strategy;
    private final @NonNull Intel intel;
    private final @NonNull Reflexes reflexes;
    private @Nullable MapAnalysis map;
    private @Nullable SitePlanner planner;
    private @Nullable Economy economy;
    private @Nullable Military military;
    private @Nullable Chieftain chieftain;
    private @Nullable Decoys decoys;
    private @Nullable Shepherd shepherd;
    private @Nullable Lures lures;
    private @Nullable Dodges dodges;
    /** Traffic jams of our units: counters and log lines, and the blocked warriors that unjam acts on. */
    private @Nullable Jams jams;
    private @Nullable Freeze freeze;

    private int ticks;
    private float time;
    private float next_intel;
    private float next_economy = .25f;
    private float next_plan = .5f;
    private float next_scan = SCAN_PERIOD;
    private float next_stat = 30f;
    private boolean initialized;
    /** Whether the decision log is written anywhere, so that describing decisions is worth the work. */
    private boolean logging;

    public GauntletAI(@NonNull Player owner, @NonNull UnitInfo units, @NonNull String spec_params) {
        super(owner, units);
        com.oddlabs.tt.player.NavalCommander.attach(owner); // ships on an archipelago // first: registers this AI and creates the starting units
        log = AiLog.of(owner);
        AiParams params = AiParams.parse(spec_params);
        strategy = Strategy.forGame(owner.getWorld().getMapSize(), countEnemies(owner));
        strategy.apply(params);
        String read = params.done(); // fails on unknown keys, so a typo cannot silently play the defaults
        log.log("PARAM", read);
        log.log("LOG", () -> {
            logging = true;
            return "decision log on";
        });
        intel = new Intel(owner);
        reflexes = new Reflexes(this, strategy.swing_restart, strategy.stun_cancel, strategy.tower_unstun);
        order = openingOrder(owner);
        if (order[0] != PLAY_GAUNTLET) // another play opens this kind of game better
            switchPlay(order[0]);
        else
            tried[PLAY_GAUNTLET] = true;
    }

    // ---- the council (New Tides): the Ultra and the Fable AIs are merged into the Gauntlet as plays of its own, with
    // the Expert's. The rules pick the play it opens with - the one that did best under them in the headless ladder -
    // and the ones it may hand over to (under classic rules none: its own play is the best there). From the fifth minute
    // it judges the game every 20 s: when it has been
    // half as strong as its strongest enemy for two minutes and its play has had five minutes, it hands the tribe to the next
    // play it hasn't tried. Decided from the game alone, so the same on every computer.
    public static final int PLAY_GAUNTLET = 0, PLAY_EXPERT = 1, PLAY_ULTRA = 2, PLAY_FABLE = 3;
    private static final String[] PLAY_NAMES = {"gauntlet", "expert", "ultra", "fable"};
    // (only when the game is plainly going wrong: a play often looks behind for a while and wins all the same - with
    // looser settings the council left a winning Gauntlet play in classic games and did worse)
    private static final float JUDGE_START = 300f, JUDGE_PERIOD = 20f, BEHIND = 2.0f, PLAY_MIN = 300f;
    private static final int BEHIND_JUDGEMENTS = 6;
    /** Headless: the play every Gauntlet opens with (-1: the kind of game decides). */
    public static int forced_opening = -1;
    private final int @NonNull [] order;
    private final AI[] plays = new AI[4];
    private final boolean[] tried = new boolean[4];
    private int play = PLAY_GAUNTLET;
    private float play_since;
    private float next_judge = JUDGE_START;
    private int behind;
    private final StringBuilder play_trail = new StringBuilder();

    /** The plays, best first, for this kind of game. */
    private static int @NonNull [] openingOrder(@NonNull Player owner) {
        if (forced_opening >= 0) {
            int[] o = {forced_opening, PLAY_GAUNTLET, PLAY_EXPERT, PLAY_ULTRA, PLAY_FABLE};
            int[] r = new int[4];
            int n = 0;
            for (int p : o) {
                boolean seen = false;
                for (int i = 0; i < n; i++)
                    seen |= r[i] == p;
                if (!seen)
                    r[n++] = p;
            }
            return r;
        }
        // headless ladder, 1v1, 6 games a pair (b63): classic rules - Gauntlet 5-0 Expert, 3-0 Ultra, 0-1 Fable (5 drawn),
        // Fable 3-0 Expert, 2-0 Ultra, Ultra 3-1 Expert; New Tides rules - the Expert beats all three (Gauntlet 1-5,
        // Ultra 2-4). Under classic rules no other play did better than its own, and handing over only cost it games
        // (5-0 against the Expert alone, 3-1 with the hand-overs), so there it keeps to its own play.
        if (owner.getWorld().isExtended())
            return new int[]{PLAY_EXPERT, PLAY_GAUNTLET, PLAY_FABLE, PLAY_ULTRA};
        return new int[]{PLAY_GAUNTLET};
    }

    private void switchPlay(int n) {
        play_trail.append(' ').append(PLAY_NAMES[n]).append('@').append(String.format("%.1f", time / 60f));
        tried[n] = true;
        play = n;
        play_since = time;
        if (n == PLAY_GAUNTLET) {
            relayTo(null, time);
            return;
        }
        if (plays[n] == null) {
            Player owner = getOwner();
            plays[n] = switch (n) {
                case PLAY_EXPERT -> makeBrain(() -> new com.oddlabs.tt.player.ai.ExpertAI(owner, null));
                case PLAY_ULTRA -> makeBrain(() -> new com.oddlabs.tt.player.ultra.UltraAI(owner, null));
                default -> makeBrain(() -> new com.oddlabs.tt.player.fable.FableAI(owner, null));
            };
        }
        relayTo(plays[n], time);
    }

    private void judge() {
        if (time < next_judge)
            return;
        next_judge = time + JUDGE_PERIOD;
        if (!getOwner().isAlive())
            return;
        float own = tribePower(getOwner());
        float enemy = strongestEnemyPower(getOwner());
        behind = enemy > own * BEHIND ? behind + 1 : 0;
        if (behind < BEHIND_JUDGEMENTS || time - play_since < PLAY_MIN)
            return;
        for (int p : order) {
            if (!tried[p]) {
                behind = 0;
                switchPlay(p);
                return;
            }
        }
    }

    /** The plays it went through this game ("play@minute ..."; for the headless runs, not part of the game state). */
    public @NonNull String getPlayTrail() {
        return ((order[0] == PLAY_GAUNTLET ? "gauntlet@0.0" : "") + play_trail).trim();
    }

    public int getPlay() {
        return play;
    }

    private static int countEnemies(@NonNull Player owner) {
        int n = 0;
        for (Player p : owner.getWorld().getPlayers())
            if (owner.isEnemy(p))
                n++;
        return n;
    }

    @Override
    protected void lateStart(float match_seconds) {
        ticks = Math.round(match_seconds * GameTime.TICKS_PER_SECOND);
        time = ticks / (float) GameTime.TICKS_PER_SECOND;
    }

    @Override
    public void animate(float t) {
        if (!Globals.run_ai)
            return;
        if (!hasFoundIsland()) { // aboard ship at the start of an archipelago game: find an island first
            landFirst();
            if (!hasFoundIsland())
                return;
        }
        ticks++;
        time = ticks / (float) GameTime.TICKS_PER_SECOND;
        try {
            judge();
        } catch (RuntimeException | AssertionError e) {
            log.error("judge", e);
        }
        if (relay() != null) // another of its plays has the tribe now
            return;
        try {
            // weapon_sync looks at the armory before any order of this tick and plans after all of them
            if (initialized && strategy.weapon_sync)
                economy().weaponSyncObserve();
            reflexes.tick();
            if (initialized) {
                military().towerReflex();
                military().armyReflex();
            }
            if (initialized && ticks % 5 == 0) {
                shepherd().guard();
                lures().guard();
                dodges().guard();
            }
            think();
            if (initialized && strategy.weapon_sync)
                economy().weaponSync(t);
        } catch (RuntimeException | AssertionError e) {
            // Engine getters assert on units that just died: count the error (every result row shows it), log the
            // first stack traces, and let the game go on. Every peer hits the same mistake at the same tick, so
            // skipping the rest of this think keeps multiplayer games in step.
            log.error("think", e);
        }
    }

    private void think() {
        if (!initialized) {
            initialize();
            initialized = true;
        }
        if (!getOwner().isAlive())
            return;
        boolean due_intel = time >= next_intel;
        boolean due_economy = time >= next_economy;
        boolean due_plan = time >= next_plan;
        if (due_intel || due_economy || due_plan)
            intel.update();
        if (due_intel) {
            next_intel = time + INTEL_PERIOD;
            military().tick();
            chieftain().tick();
            shepherd().tick();
            if (jams != null)
                jams.tick();
        }
        if (due_economy) {
            next_economy = time + ECONOMY_PERIOD;
            economy().tick();
            decoys().tick();
            freeze().tick();
        }
        if (due_plan) {
            next_plan = time + PLAN_PERIOD;
            economy().plan();
            military().plan();
        }
        if (logging && time >= next_stat) {
            next_stat = time + 30f;
            log.log("STAT", debugStatus());
        }
        if (time >= next_scan) {
            next_scan = time + SCAN_PERIOD;
            map().scanSupplies();
        }
        military().dodgeSpells();
    }

    private void initialize() {
        Player owner = getOwner();
        map = new MapAnalysis(owner.getWorld());
        int sx = UnitGrid.toGridCoordinate(owner.getStartX());
        int sy = UnitGrid.toGridCoordinate(owner.getStartY());
        Player enemy = nearestEnemy(sx, sy);
        int ex = enemy != null ? UnitGrid.toGridCoordinate(enemy.getStartX()) : map.getSize() - sx;
        int ey = enemy != null ? UnitGrid.toGridCoordinate(enemy.getStartY()) : map.getSize() - sy;
        DistanceField start_field = map.computeField(sx, sy, Integer.MAX_VALUE);
        // Danger comes from every enemy start, not just the nearest: with several enemies the middle is no-man's land.
        DistanceField enemy_field = enemyStarts(ex, ey);
        planner = new SitePlanner(map, owner, strategy, sx, sy, ex, ey, start_field, enemy_field);
        log(String.format("map %d cells, start %d,%d, nearest enemy starts %d,%d (%dm walk), %d enemies", map.getSize(),
                sx, sy, ex, ey, start_field.get(ex, ey), countEnemies(owner)));
        intel.update();
        // The freeze squad leaves before the economy hands out the starting peons.
        freeze = new Freeze(this);
        if (freeze.plan(start_field))
            intel.update();
        economy = new Economy(this);
        military = new Military(this);
        chieftain = new Chieftain(this);
        decoys = new Decoys(this);
        shepherd = new Shepherd(this);
        lures = new Lures(this);
        dodges = new Dodges(this);
        jams = new Jams(this);
        intel.decoys = decoys;
    }

    private @NonNull DistanceField enemyStarts(int nearest_x, int nearest_y) {
        List<int[]> starts = new ArrayList<>();
        starts.add(new int[]{nearest_x, nearest_y});
        for (Player p : getOwner().getWorld().getPlayers()) {
            if (!getOwner().isEnemy(p))
                continue;
            int x = UnitGrid.toGridCoordinate(p.getStartX());
            int y = UnitGrid.toGridCoordinate(p.getStartY());
            if (x != nearest_x || y != nearest_y)
                starts.add(new int[]{x, y});
        }
        int[] xs = new int[starts.size()];
        int[] ys = new int[starts.size()];
        for (int i = 0; i < xs.length; i++) {
            xs[i] = starts.get(i)[0];
            ys[i] = starts.get(i)[1];
        }
        return map().computeField(xs, ys, Integer.MAX_VALUE);
    }

    /** Enemy players still in the game. */
    int enemiesAlive() {
        int n = 0;
        for (Player p : getOwner().getWorld().getPlayers())
            if (getOwner().isEnemy(p) && p.isAlive())
                n++;
        return n;
    }

    /** The mean start cell of the enemies still in the game (tower_face_live, tower_face_place), or null. */
    float @Nullable [] liveEnemyCenter() {
        long x = 0;
        long y = 0;
        int n = 0;
        for (Player p : getOwner().getWorld().getPlayers())
            if (getOwner().isEnemy(p) && p.isAlive()) {
                x += UnitGrid.toGridCoordinate(p.getStartX());
                y += UnitGrid.toGridCoordinate(p.getStartY());
                n++;
            }
        return n == 0 ? null : new float[]{x / (float) n, y / (float) n};
    }

    private @Nullable Player nearestEnemy(int sx, int sy) {
        Player best = null;
        int best_d = Integer.MAX_VALUE;
        for (Player p : getOwner().getWorld().getPlayers()) {
            if (!getOwner().isEnemy(p))
                continue;
            int d = MapAnalysis.dist2(sx, sy, UnitGrid.toGridCoordinate(p.getStartX()),
                    UnitGrid.toGridCoordinate(p.getStartY()));
            if (d < best_d) {
                best_d = d;
                best = p;
            }
        }
        return best;
    }

    /**
     * Sends {@code builders} to place a building site of {@code type} at a cell the caller checked, as the UI does,
     * and returns the site they carry (or build, when one already stood on the spot), or null when none took it.
     */
    @Nullable
    Building placeSite(@NonNull List<@NonNull Unit> builders, int type, int gx, int gy) {
        if (builders.isEmpty())
            return null;
        // queue=false: this project's placeBuilding() has an extra flag for its shift-click build queue; false is the
        // normal "start building now" path, which is what the original Gauntlet AI's 4-argument call did.
        getOwner().placeBuilding(builders.toArray(new Selectable<?>[0]), type, gx, gy, false);
        for (Unit u : builders) {
            if (u.isDead())
                continue;
            Controller c = u.getPrimaryController();
            if (c instanceof PlaceBuildingController placing)
                return placing.getBuilding();
            if (c instanceof RepairController repairing)
                return repairing.getBuilding();
        }
        return null;
    }

    /**
     * A landscape order with the target clamped into the map: a unit walking toward a point outside it leaves the
     * height map and crashes the game (ArrayIndexOutOfBoundsException in HeightMap.getLeafFromCoordinates; seen with
     * the Expert AI in base-expert-vs5 s98-0, and by sweep in s62-shcd45-vs4 s77-0).
     */
    void landscapeOrder(Selectable<?> @NonNull [] units, int gx, int gy, @NonNull Action action, boolean aggressive) {
        int size = getOwner().getWorld().getUnitGrid().getGridSize();
        int x = Math.max(3, Math.min(size - 4, gx));
        int y = Math.max(3, Math.min(size - 4, gy));
        getOwner().setLandscapeTarget(units, x, y, action, aggressive);
    }

    @NonNull
    Player owner() {
        return getOwner();
    }

    float time() {
        return time;
    }

    /** World ticks this AI has seen. */
    int ticks() {
        return ticks;
    }

    @NonNull
    Strategy strategy() {
        return strategy;
    }

    @NonNull
    Intel intel() {
        return intel;
    }

    @NonNull
    AiLog aiLog() {
        return log;
    }

    @NonNull
    MapAnalysis map() {
        assert map != null;
        return map;
    }

    @NonNull
    SitePlanner planner() {
        assert planner != null;
        return planner;
    }

    @NonNull
    Economy economy() {
        assert economy != null;
        return economy;
    }

    @NonNull
    Military military() {
        assert military != null;
        return military;
    }

    @NonNull
    Shepherd shepherd() {
        assert shepherd != null;
        return shepherd;
    }

    Lures lures() {
        assert lures != null;
        return lures;
    }

    Dodges dodges() {
        assert dodges != null;
        return dodges;
    }

    @NonNull
    Freeze freeze() {
        assert freeze != null;
        return freeze;
    }

    @NonNull
    Decoys decoys() {
        assert decoys != null;
        return decoys;
    }

    @NonNull
    Chieftain chieftain() {
        assert chieftain != null;
        return chieftain;
    }

    /** Whether decisions are being written anywhere, so that describing them is worth the work. */
    boolean logging() {
        return logging;
    }

    void log(@NonNull String message) {
        if (logging)
            log.log("AI", message);
    }

    /** A one-line summary of the AI's state. */
    @NonNull
    String debugStatus() {
        if (economy == null || military == null)
            return "starting";
        return economy.debugStatus() + " " + military.debugStatus();
    }
}
