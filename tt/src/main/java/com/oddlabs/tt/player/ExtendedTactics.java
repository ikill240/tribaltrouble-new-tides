package com.oddlabs.tt.player;

import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.landscape.TreeSupply;
import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.Action;
import com.oddlabs.tt.model.BuildingTemplate;
import com.oddlabs.tt.model.LandBuilding;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.UnitTemplate;
import com.oddlabs.tt.model.behaviour.GatherController;
import com.oddlabs.tt.model.behaviour.IdleController;
import com.oddlabs.tt.model.behaviour.PatrolController;
import com.oddlabs.tt.model.behaviour.WalkController;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.util.Target;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Extended rules, Expert and Gauntlet AIs only: the field craft the Hard AI has, done better, on top of the AI's own
 * play. Every few seconds of game time it
 * <ul>
 * <li>keeps a <b>patrol</b> of warriors walking a beat in front of the base, on the side the nearest enemy is;</li>
 * <li>raises <b>towers</b> on that side over the game (more for the Gauntlet) and puts a warrior in each;</li>
 * <li><b>splits</b> an attack: when a big band of its warriors is on the march, a third of it peels off to a point
 * beside the target and comes in from the flank once the main band has struck;</li>
 * <li>sends small <b>raids</b> at the enemy's peons out gathering.</li>
 * </ul>
 * The units it uses are held for it ({@link Unit#setObjectiveHold}), so the AI's own orders don't pull them away, and
 * let go again when their job is done. Game time and game state only, in a fixed order: every peer decides the same.
 */
public final class ExtendedTactics implements Animated {
    private static final float PERIOD = 5f;
    private static final float PATROL_TIME = 180f;
    private static final float TOWER_TIME = 240f;
    private static final float RAID_TIME = 420f;

    private final @NonNull Player owner;
    private final @NonNull AI ai;
    private final boolean gauntlet;
    private float time;
    private float next = PERIOD;

    private final List<Unit> patrol = new ArrayList<>();
    private @Nullable LandBuilding tower_site;
    private float next_tower = TOWER_TIME;

    private final List<Unit> flank = new ArrayList<>();
    private int flank_tx, flank_ty, flank_wx, flank_wy;
    private float flank_since;
    private final Map<Integer, Float> flanked = new LinkedHashMap<>();

    private final List<Unit> raid = new ArrayList<>();
    private float raid_since;
    private float next_raid = RAID_TIME;
    /** What it has done (for probes and logs; not part of the game state). */
    public static int stat_patrolled, stat_towers, stat_flanks, stat_raids;

    public ExtendedTactics(@NonNull Player owner, @NonNull AI ai, boolean gauntlet) {
        this.owner = owner;
        this.ai = ai;
        this.gauntlet = gauntlet;
        owner.getWorld().getAnimationManagerGameTime().registerAnimation(this);
    }

    /** Taken up in the middle of a game (an adaptive AI handing its tribe on): its clock set to the game's. */
    public void lateStart(float seconds) {
        time = seconds;
        next = seconds + PERIOD;
        next_tower = Math.max(next_tower, seconds + 30f);
        next_raid = Math.max(next_raid, seconds + 60f);
    }

    public @NonNull Player getOwner() {
        return owner;
    }

    @Override
    public void animate(float t) {
        time += t;
        if (time < next)
            return;
        next = time + PERIOD;
        if (owner.getUnits().getSet().isEmpty())
            return;
        Player enemy = nearestEnemy();
        if (enemy == null)
            return;
        List<Unit> warriors = warriors();
        patrol(enemy, warriors);
        towers(enemy, warriors);
        flank(warriors);
        raid(enemy, warriors);
    }

    // ------------------------------------------------------------------ helpers

    private @Nullable Player nearestEnemy() {
        Player best = null;
        float bd = Float.MAX_VALUE;
        for (Player p : owner.getWorld().getPlayers()) {
            if (p == owner || !owner.isEnemy(p) || p.getUnits().getSet().isEmpty())
                continue;
            float dx = p.getStartX() - owner.getStartX(), dy = p.getStartY() - owner.getStartY();
            float d = dx * dx + dy * dy;
            if (d < bd) {
                bd = d;
                best = p;
            }
        }
        return best;
    }

    private boolean special(@NonNull Unit u) {
        Race r = owner.getRace();
        UnitTemplate t = (UnitTemplate) u.getTemplate();
        return t == r.getUnitTemplate(Race.UNIT_PEON) || t == r.getUnitTemplate(Race.UNIT_CHIEFTAIN)
                || t == r.getUnitTemplate(Race.UNIT_MINOR_GOD) || t == r.getUnitTemplate(Race.UNIT_MAJOR_GOD);
    }

    /** Our fighting units ashore, in the set's (fixed) order. */
    private @NonNull List<Unit> warriors() {
        List<Unit> l = new ArrayList<>();
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof Unit u && !u.isDead() && !u.isMounted() && !special(u)
                    && (u.getAbilities().hasAbilities(Abilities.THROW) || u.getAbilities().hasAbilities(
                            Abilities.MELEE)))
                l.add(u);
        return l;
    }

    private static boolean idle(@NonNull Unit u) {
        return !u.isObjectiveHold() && u.getPrimaryController() instanceof IdleController && !u.isMoving();
    }

    private void release(@NonNull List<Unit> units) {
        for (Unit u : units)
            if (!u.isDead())
                u.setObjectiveHold(false);
        units.clear();
    }

    private @Nullable Target ground(float x, float y) {
        UnitGrid g = owner.getWorld().getUnitGrid();
        int gx = UnitGrid.toGridCoordinate(x), gy = UnitGrid.toGridCoordinate(y), n = g.getGridSize();
        if (gx < 2 || gy < 2 || gx >= n - 2 || gy >= n - 2 || g.getRegion(gx, gy) == null)
            return null;
        Target[] t = g.findGridTargets(gx, gy, 1, false);
        return t.length > 0 ? t[0] : null;
    }

    private void order(@NonNull List<Unit> units, int gx, int gy, boolean attack) {
        owner.setDirecting(true);
        try {
            owner.setLandscapeTarget(units.toArray(new Selectable<?>[0]), gx, gy,
                    attack ? Action.ATTACK : Action.DEFAULT, attack);
        } finally {
            owner.setDirecting(false);
        }
    }

    /** Unit vector from our start towards the enemy's. */
    private float @NonNull [] front(@NonNull Player enemy) {
        float dx = enemy.getStartX() - owner.getStartX(), dy = enemy.getStartY() - owner.getStartY();
        float l = (float) Math.sqrt(dx * dx + dy * dy);
        return l < 1e-3f ? new float[]{1f, 0f} : new float[]{dx / l, dy / l};
    }

    // ------------------------------------------------------------------ the patrol

    private void patrol(@NonNull Player enemy, @NonNull List<Unit> warriors) {
        patrol.removeIf(u -> u.isDead() || u.isMounted() || !u.isObjectiveHold());
        if (time < PATROL_TIME || warriors.size() < 8) {
            release(patrol);
            return;
        }
        int want = Math.min(gauntlet ? 6 : 4, warriors.size() / 6);
        float[] f = front(enemy);
        float cx = owner.getStartX() + f[0] * 34f, cy = owner.getStartY() + f[1] * 34f;
        Target a = ground(cx - f[1] * 22f, cy + f[0] * 22f), b = ground(cx + f[1] * 22f, cy - f[0] * 22f);
        float[] beat = (owner.getVariety() != null ? owner.getVariety().ground().beat(enemy) : null);   // (across the ways in)
        if (beat != null && ground(beat[0], beat[1]) != null && ground(beat[2], beat[3]) != null) {
            a = ground(beat[0], beat[1]);
            b = ground(beat[2], beat[3]);
        }
        if (a == null || b == null)
            return;
        for (Unit u : warriors) {
            if (patrol.size() >= want)
                break;
            if (!AiVariety.patrols(u))
                continue; // (healers and the finest troops stay with the army)
            if (idle(u) && !patrol.contains(u)) {
                u.setObjectiveHold(true);
                patrol.add(u);
                stat_patrolled++;
            }
        }
        // back on the beat after a fight
        for (Unit u : patrol)
            if (!(u.getPrimaryController() instanceof PatrolController)
                    && u.getPrimaryController() instanceof IdleController)
                u.pushController(new PatrolController(u, a, b));
    }

    // ------------------------------------------------------------------ towers

    private int towerCount() {
        int n = 0;
        BuildingTemplate tt = owner.getRace().getBuildingTemplate(Race.BUILDING_TOWER);
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.getTemplate() == tt)
                n++;
        return n;
    }

    private void towers(@NonNull Player enemy, @NonNull List<Unit> warriors) {
        if (time < next_tower)
            return;
        next_tower = time + 30f;
        int want = Math.min(gauntlet ? 6 : 4, 1 + (int) ((time - TOWER_TIME) / (gauntlet ? 200f : 260f)));
        if (owner.getVariety() != null && want > 0) {
            want += owner.getVariety().ground().alarm();
        }
        int have = towerCount();
        if (have > 0)
            ai.manTowers(have);
        if (tower_site != null && (tower_site.isDead() || tower_site.isComplete()))
            tower_site = null;
        if (have >= want || !owner.canBuild(Race.BUILDING_TOWER))
            return;
        BuildingTemplate template = owner.getRace().getBuildingTemplate(Race.BUILDING_TOWER);
        UnitGrid grid = owner.getWorld().getUnitGrid();
        if (tower_site == null) {
            float[] f = front(enemy);
            // spread along the front: centre, then left and right of it, further out each pair
            int k = have;
            float side = (k == 0 ? 0f : (k % 2 == 1 ? 1f : -1f) * (14f + 8f * ((k - 1) / 2)));
            float dist = 30f + 6f * ((k + 1) / 2);
            float x = owner.getStartX() + f[0] * dist - f[1] * side, y = owner.getStartY() + f[1] * dist + f[0] * side;
            int cx = UnitGrid.toGridCoordinate(x), cy = UnitGrid.toGridCoordinate(y), n = grid.getGridSize();
            int[] ground_spot = (owner.getVariety() != null ? owner.getVariety().ground().towerSpot() : null);   // (where the paths are)
            if (ground_spot != null) {
                cx = ground_spot[0];
                cy = ground_spot[1];
                owner.getVariety().ground().taken();
            }
            search:
            for (int r = 0; r <= 8; r++)
                for (int i = 0; i < Math.max(1, 8 * r); i++) {
                    int px, py;
                    if (r == 0) {
                        px = cx;
                        py = cy;
                    } else {
                        int s = i / (2 * r), d = i % (2 * r);
                        px = s == 0 ? cx - r + d : s == 1 ? cx + r : s == 2 ? cx + r - d : cx - r;
                        py = s == 0 ? cy - r : s == 1 ? cy - r + d : s == 2 ? cy + r : cy + r - d;
                    }
                    if (px < 4 || py < 4 || px >= n - 4 || py >= n - 4 || grid.getRegion(px, py) == null
                            || !LandBuilding.isPlacingLegal(grid, template, px, py))
                        continue;
                    tower_site = (LandBuilding) template.create(owner, px, py);
                    stat_towers++;
                    break search;
                }
            if (tower_site == null)
                return;
        }
        // two peons off the wood raise it
        List<Unit> builders = new ArrayList<>();
        for (Selectable<?> s : owner.getUnits().getSet())
            if (builders.size() < 2 && s instanceof Unit u && !u.isDead() && !u.isMounted()
                    && u.getAbilities().hasAbilities(Abilities.BUILD)
                    && u.getPrimaryController() instanceof GatherController<?> g
                    && g.getSupplyType() == TreeSupply.class)
                builders.add(u);
        if (!builders.isEmpty())
            owner.setTarget(builders.toArray(new Selectable<?>[0]), tower_site, Action.DEFAULT, false);
    }

    // ------------------------------------------------------------------ split and flank

    private void flank(@NonNull List<Unit> warriors) {
        flank.removeIf(u -> u.isDead() || u.isMounted() || !u.isObjectiveHold());
        if (!flank.isEmpty()) {
            // at the side point (or tired of waiting): in from the flank
            int at = 0;
            for (Unit u : flank) {
                float dx = u.getPositionX() - UnitGrid.coordinateFromGrid(flank_wx),
                        dy = u.getPositionY() - UnitGrid.coordinateFromGrid(flank_wy);
                if (dx * dx + dy * dy < 14f * 14f)
                    at++;
            }
            if (at * 3 >= flank.size() * 2 || time - flank_since > 45f) {
                List<Unit> go = new ArrayList<>(flank);
                order(go, flank_tx, flank_ty, true);
                release(flank);
            }
            return;
        }
        if (warriors.size() < (gauntlet ? 12 : 14))
            return;
        // bands on the march: warriors on attack moves, grouped by where they go
        Map<Integer, List<Unit>> bands = new LinkedHashMap<>();
        List<Integer> order = new ArrayList<>();
        for (Unit u : warriors) {
            if (u.isObjectiveHold() || !(u.getPrimaryController() instanceof WalkController w) || !w.isAgressive())
                continue;
            Target t = w.getTarget();
            int key = (t.getGridX() / 16) * 4096 + t.getGridY() / 16;
            bands.computeIfAbsent(key, k -> {
                order.add(k);
                return new ArrayList<>();
            }).add(u);
        }
        for (int key : order) {
            List<Unit> band = bands.get(key);
            Float when = flanked.get(key);
            if (band.size() < 10 || when != null && time - when < 120f)
                continue;
            Target t = ((WalkController) band.get(0).getPrimaryController()).getTarget();
            float tx = UnitGrid.coordinateFromGrid(t.getGridX()), ty = UnitGrid.coordinateFromGrid(t.getGridY());
            float mx = 0, my = 0;
            for (Unit u : band) {
                mx += u.getPositionX();
                my += u.getPositionY();
            }
            mx /= band.size();
            my /= band.size();
            float dx = tx - mx, dy = ty - my, l = (float) Math.sqrt(dx * dx + dy * dy);
            if (l < 50f)
                continue; // too close to swing round
            dx /= l;
            dy /= l;
            Target way = null;
            for (int side : gauntlet ? new int[]{1, -1} : new int[]{-1, 1}) {
                way = ground(tx - dx * 18f + side * -dy * 34f, ty - dy * 18f + side * dx * 34f);
                if (way != null)
                    break;
            }
            if (way == null)
                continue;
            // the rear third of the band (furthest from the target)
            band.sort((a, b) -> {
                float da = (a.getPositionX() - tx) * (a.getPositionX() - tx) + (a.getPositionY() - ty) * (a.getPositionY() - ty);
                float db = (b.getPositionX() - tx) * (b.getPositionX() - tx) + (b.getPositionY() - ty) * (b.getPositionY() - ty);
                return Float.compare(db, da);
            });
            int n = Math.max(3, band.size() * (gauntlet ? 2 : 1) / (gauntlet ? 5 : 3));
            for (int i = 0; i < n; i++) {
                band.get(i).setObjectiveHold(true);
                flank.add(band.get(i));
            }
            flank_tx = t.getGridX();
            flank_ty = t.getGridY();
            flank_wx = way.getGridX();
            flank_wy = way.getGridY();
            flank_since = time;
            flanked.put(key, time);
            stat_flanks++;
            order(new ArrayList<>(flank), flank_wx, flank_wy, false);
            return;
        }
    }

    // ------------------------------------------------------------------ raids on the enemy's peons

    private void raid(@NonNull Player enemy, @NonNull List<Unit> warriors) {
        raid.removeIf(u -> u.isDead() || u.isMounted() || !u.isObjectiveHold());
        if (!raid.isEmpty()) {
            boolean busy = false;
            for (Unit u : raid)
                busy |= !(u.getPrimaryController() instanceof IdleController);
            if (!busy || time - raid_since > 70f)
                release(raid);
            return;
        }
        if (time < next_raid || warriors.size() < (gauntlet ? 12 : 16))
            return;
        next_raid = time + (gauntlet ? 110f : 150f);
        // the enemy's peon gathering closest to us
        Unit prey = null;
        float bd = Float.MAX_VALUE;
        UnitTemplate peon = enemy.getRace().getUnitTemplate(Race.UNIT_PEON);
        for (Selectable<?> s : enemy.getUnits().getSet())
            if (s instanceof Unit u && !u.isDead() && !u.isMounted() && u.getTemplate() == peon
                    && u.getPrimaryController() instanceof GatherController<?>) {
                        float dx = u.getPositionX() - owner.getStartX(), dy = u.getPositionY() - owner.getStartY();
                        float d = dx * dx + dy * dy;
                        if (d < bd) {
                            bd = d;
                            prey = u;
                        }
                    }
        if (prey == null)
            return;
        for (Unit u : AiVariety.raiders(warriors)) { // (the quick ones first)
            if (raid.size() >= (gauntlet ? 5 : 4))
                break;
            if (idle(u)) {
                u.setObjectiveHold(true);
                raid.add(u);
            }
        }
        if (raid.size() < 3) {
            release(raid);
            return;
        }
        raid_since = time;
        stat_raids++;
        owner.setDirecting(true);
        try {
            owner.setTarget(raid.toArray(new Selectable<?>[0]), prey, Action.ATTACK, true);
        } finally {
            owner.setDirecting(false);
        }
    }
}
