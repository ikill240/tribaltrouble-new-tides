package com.oddlabs.tt.player;

import com.oddlabs.tt.model.behaviour.EnterController;
import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.landscape.LandscapeTarget;
import com.oddlabs.tt.landscape.TreeSupply;
import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.Action;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.DeployType;
import com.oddlabs.tt.model.LandBuilding;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Ship;
import com.oddlabs.tt.model.Shipyard;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.behaviour.GatherController;
import com.oddlabs.tt.model.behaviour.IdleController;
import com.oddlabs.tt.model.weapon.IronAxeWeapon;
import com.oddlabs.tt.model.weapon.RockAxeWeapon;
import com.oddlabs.tt.model.weapon.RubberAxeWeapon;
import com.oddlabs.tt.pathfinder.UnitGrid;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ships for the computer players that have none of their own (Expert, Ultra, Fable, Gauntlet). On an archipelago their
 * armies used to stand at home for the whole game with the enemy "unreachable". This runs beside the AI, on the game
 * clock and from the game state only (so every peer decides the same), and does what the Normal / Hard AI's fleet does:
 * lays down a ship or two on the home shore with a few woodcutters, puts rowers and the idle army aboard, sails to the
 * nearest island with an enemy base, lands every warrior beside it, and goes back for more. It takes only peons off the
 * wood and warriors standing idle, so it doesn't fight the AI over its plans.
 */
public final class NavalCommander implements Animated {
    private static final float PERIOD = 2f;
    private static final float START_TIME = 180f;
    private static final int ROWERS = 16;
    private static final int LAUNCH_WARRIORS = 20;
    private static final int LAUNCH_WARRIORS_MIN = 8;
    private static final float LAUNCH_WAIT = 120f;
    private static final float UNLOAD_SECONDS = 30f;
    private static final float LOAD_PERIOD = 25f;
    private static final float JAM_SECONDS = 18f;
    private static final int SHIP_BUILDERS = 8;
    private static final int HOME_RANGE = 50;
    private static final int ENGAGE_RANGE = 45;
    private static final int ARRIVAL_RANGE = 60;

    private final @NonNull Player owner;
    private float time;
    private float next_tick = PERIOD;
    private final Map<Ship, Integer> voyage = new LinkedHashMap<>(); // ship -> island it is sailing to
    private final Map<Ship, int[]> aim = new LinkedHashMap<>();
    private final Map<Ship, Float> unloading = new LinkedHashMap<>();
    private final Map<Ship, Float> loaded_at = new LinkedHashMap<>();
    private final Map<Ship, Float> ready_since = new LinkedHashMap<>();
    private final Map<Ship, float[]> last_pos = new LinkedHashMap<>(); // {x, y, time}
    private final Map<Ship, Integer> fails = new LinkedHashMap<>();
    private final Map<Ship, float[]> moved = new LinkedHashMap<>(); // {x, y, time it last got somewhere}
    private final Map<Ship, Integer> nudges = new LinkedHashMap<>();
    private final Map<Ship, Integer> landings = new LinkedHashMap<>(); // tries at putting this lot ashore
    private final Map<Ship, Integer> landing_island = new LinkedHashMap<>();
    private final Map<Ship, Float> mending = new LinkedHashMap<>();
    private float restless;
    private int marches;

    /** Adds the fleet to an AI's player on an archipelago (nothing on other maps). */
    public static void attach(@NonNull Player owner) {
        if ((owner.getWorld().isArchipelago() || owner.getWorld().isExtended()) && !owner.hasNavalCommander()) {
            owner.setNavalCommander(); // per tribe, however many AIs take turns at it
            new NavalCommander(owner);
        }
    }

    private NavalCommander(@NonNull Player owner) {
        this.owner = owner;
        this.one_land = !owner.getWorld().isArchipelago();
        owner.getWorld().getAnimationManagerGameTime().registerAnimation(this);
    }

    public @NonNull Player getOwner() {
        return owner;
    }

    @Override
    public void animate(float t) {
        time += t;
        if (time < next_tick)
            return;
        next_tick = time + PERIOD;
        if (!owner.isAlive()) {
            owner.getWorld().getAnimationManagerGameTime().removeAnimation(this);
            return;
        }
        if (time < START_TIME)
            return;
        try {
            tick();
        } catch (RuntimeException e) {
            // never let the add-on take the game down; every peer skips the same tick
        }
    }

    // ---- every island has a sea round it. Where all tribes live on one piece of land (New Tides) the fleet is
    // smaller and comes later, keeps the shores and lands warbands behind the enemies' towers.
    private final boolean one_land;
    private float next_site;
    private int no_site;
    private int raids;

    int fleetWanted() {
        if (!one_land && owner.getWorld().isExtended()) {
            int guards = 0;
            for (Selectable<?> s : owner.getUnits().getSet())
                if (s instanceof Unit u && !u.isDead() && !u.isMounted() && u.isWarrior())
                    guards++;
            // (an army that stands on the beach needs ships, not more warriors)
            return Math.min(Math.min(owner.getFleetCap(), 9), 3 + (int) (time / 600f) + guards / 70);
        }
        if (!one_land) {
            return Math.min(4, enemies() + 2);
        }
        float pace = (owner.getVariety() != null ? owner.getVariety().pace() : 1f);
        if (time < (400f * pace)) {
            return 0;
        }
        if (!AiCity.grown(owner, 0.75f)) {
            return 0;   // (every hand is still needed on land)
        }
        return Math.min(owner.getFleetCap(), 1 + (int) ((time - 400f * pace) / (300f * pace)));
    }

    /**
     * The camp is lost: whoever is aboard looks for a quiet shore and goes ashore to begin again (they used to drift
     * about for the rest of the match).
     */
    void flee(Ship ship) {
        if (ship.getShipHR().countUnits() == 0 || ship.isMoving()) {
            return;
        }
        int[] a = aim.get(ship);
        if (a != null && ship.atShore()) {
            aim.remove(ship);
            UnitGrid g = owner.getWorld().getUnitGrid();
            boolean found = false;
            for (int r = 2; r <= 16 && !found; r++) {
                for (int k = 0; k < 16 && !found; k++) {
                    int x = ship.getGridX() + (int) (StrictMath.cos(k * 0.3927) * r);
                    int y = ship.getGridY() + (int) (StrictMath.sin(k * 0.3927) * r);
                    if (x > 2 && y > 2 && x < g.getGridSize() - 2 && y < g.getGridSize() - 2 && g.getRegion(x,
                            y) != null) {
                        ship.setRallyPoint(new LandscapeTarget(x, y));
                        found = true;
                    }
                }
            }
            ship.landCrew(true);
            return;
        }
        UnitGrid grid = owner.getWorld().getUnitGrid();
        int size = grid.getGridSize();
        int tries = fails.merge(ship, 1, Integer::sum);
        int[] best = null;
        float best_v = -1f;
        for (int k = 0; k < 16; k++) {
            double w = 2 * Math.PI * (k + 0.13 * tries) / 16;
            for (int r = 30; r <= 150; r += 40) {
                int x = ship.getGridX() + (int) (StrictMath.cos(w) * r);
                int y = ship.getGridY() + (int) (StrictMath.sin(w) * r);
                if (x < 10 || y < 10 || x >= size - 10 || y >= size - 10 || grid.getRegion(x, y) == null) {
                    continue;
                }
                float v = 100f - 0.2f * r;
                Selectable<?> foe = owner.findNearestEnemy(x, y);
                if (foe != null) {
                    float dx = foe.getGridX() - x;
                    float dy = foe.getGridY() - y;
                    v = (v + Math.min(120f, (float) Math.sqrt(dx * dx + dy * dy)));
                }
                if (v > best_v) {
                    int[] beach = beachNear(grid.getIslandId(x, y), x, y, 0);
                    if (beach != null) {
                        best_v = v;
                        best = beach;
                    }
                }
            }
        }
        if (best != null) {
            aim.put(ship, best);
            owner.setLandscapeTarget(Selectable.newArray(ship), best[0], best[1], Action.MOVE, false);
        }
    }

    /** An enemy ship worth sailing at from home: one near our shore, or the last ones of a tribe without a house. */
    Selectable<?> seaTarget(Building home_v) {
        Selectable<?> best = null;
        int best_d = Integer.MAX_VALUE;
        for (Player p : owner.getWorld().getPlayers()) {
            if (!owner.isEnemy(p) || !p.isAlive()) {
                continue;
            }
            boolean homeless = true;
            for (Selectable<?> s : p.getUnits().getSet()) {
                if ((s instanceof LandBuilding) && !s.isDead()) {
                    homeless = false;
                    break;
                }
            }
            for (Selectable<?> s : p.getUnits().getSet()) {
                if (!(s instanceof Ship) || s.isDead()) {
                    continue;
                }
                int dx = s.getGridX() - home_v.getGridX();
                int dy = s.getGridY() - home_v.getGridY();
                int d = dx * dx + dy * dy;
                if (d < best_d && (homeless || d < 110 * 110)) {
                    best_d = d;
                    best = s;
                }
            }
        }
        return best;
    }

    /** The landed warriors go for the houses at once instead of waiting for an order on the beach. */
    void storm(Ship ship, int island) {
        List<Unit> men = new ArrayList<>();
        for (Selectable<?> s : owner.getUnits().getSet()) {
            if ((s instanceof Unit u) && !u.isDead() && !u.isMounted() && u.isWarrior() && within(u, ship, 28)) {
                men.add(u);
            }
        }
        Selectable<?> foe = enemyOn(island, ship);
        if (men.isEmpty() || foe == null) {
            return;
        }
        owner.setLandscapeTarget(men.toArray(new Selectable<?>[0]), foe.getGridX(), foe.getGridY(), Action.ATTACK,
                true);
    }

    /** On one piece of land: a beach by the houses of an enemy, not in front of our own. */
    int[] raidBeach(Building home_v) {
        int[] best = null;
        float best_v = Float.MAX_VALUE;
        for (Player p : owner.getWorld().getPlayers()) {
            if (!owner.isEnemy(p) || !p.isAlive()) {
                continue;
            }
            int px = UnitGrid.toGridCoordinate(p.getStartX());
            int py = UnitGrid.toGridCoordinate(p.getStartY());
            for (Selectable<?> s : p.getUnits().getSet()) {
                if ((s instanceof LandBuilding b) && !b.isDead() && (b.getAbilities().hasAbilities(Abilities.REPRODUCE)
                        || b.getAbilities().hasAbilities(Abilities.BUILD_ARMIES))) {
                    px = b.getGridX();
                    py = b.getGridY();
                    break;
                }
            }
            int[] beach = beachNear(home_v.getIslandId(), px, py, raids % 3);
            if (beach == null) {
                continue;
            }
            float dx = beach[0] - px;
            float dy = beach[1] - py;
            float hx = beach[0] - home_v.getGridX();
            float hy = beach[1] - home_v.getGridY();
            float inland = (float) Math.sqrt(dx * dx + dy * dy);
            float away = (float) Math.sqrt(hx * hx + hy * hy);
            if (inland > 90f || away < 40f) {
                continue;
            }
            float v = inland * 2f + away;
            if (v < best_v) {
                best_v = v;
                best = beach;
            }
        }
        return best;
    }

    // ---- the state of things ------------------------------------------------------------------------------------

    private @NonNull List<Ship> ships() {
        List<Ship> r = new ArrayList<>();
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof Ship ship && !ship.isDead())
                r.add(ship);
        return r;
    }

    private @Nullable LandBuilding building(int template) {
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.isComplete()
                    && b.getTemplate().getTemplateID() == template)
                return b;
        return null;
    }

    private @Nullable LandBuilding home() {
        LandBuilding q = building(Race.BUILDING_QUARTERS);
        return q != null ? q : building(Race.BUILDING_ARMORY);
    }

    private int enemies() {
        int n = 0;
        for (Player p : owner.getWorld().getPlayers())
            if (p != owner && owner.isEnemy(p) && p.isAlive())
                n++;
        return n;
    }

    private @NonNull List<Unit> woodcutters() {
        List<Unit> r = new ArrayList<>();
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof Unit u && !u.isDead() && !u.isMounted() && u.getAbilities().hasAbilities(Abilities.BUILD)
                    && u.getPrimaryController() instanceof GatherController<?> g
                    && g.getSupplyType() == TreeSupply.class)
                r.add(u);
        return r;
    }

    private @NonNull List<Unit> idle(boolean warriors, @NonNull Building near, int range) {
        // (when no enemy has set foot on the home island, every warrior there is free to sail - the AI's own orders
        // kept most of them "busy" walking at an enemy they could never reach, and the throwers alone went aboard; the
        // melee warriors never did)
        // New Tides: who is on his way to one ship isn't called to the next, and one lost gatherer keeps nobody at home
        boolean extended = owner.getWorld().isExtended();
        boolean free = warriors && (extended && !one_land ? raiders(near.getIslandId()) <= 10 : !enemyOnIsland(
                near.getIslandId()));
        List<Unit> r = new ArrayList<>();
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof Unit u && !u.isDead() && !u.isMounted()
                    && (u.getPrimaryController() instanceof IdleController
                            || free && !(extended && u.getPrimaryController() instanceof EnterController))
                    && (warriors ? u.isWarrior() && !u.getAbilities().hasAbilities(Abilities.MAGIC)
                            && (u.getAbilities().hasAbilities(Abilities.THROW) || u.getAbilities().hasAbilities(
                                    Abilities.MELEE)) : u.getAbilities().hasAbilities(Abilities.BUILD)
                                            && !u.getAbilities().hasAbilities(Abilities.MAGIC))
                    && (within(u, near, range) || owner.getWorld().getUnitGrid().getIslandId(u.getGridX(),
                            u.getGridY()) == near.getIslandId()))
                r.add(u);
        return r;
    }

    private boolean enemyOnIsland(int island) {
        var grid = owner.getWorld().getUnitGrid();
        for (Player p : owner.getWorld().getPlayers()) {
            if (!owner.isEnemy(p) || !p.isAlive())
                continue;
            for (Selectable<?> s : p.getUnits().getSet())
                if (!s.isDead() && !(s instanceof Unit u && u.isMounted()) && grid.getIslandId(s.getGridX(),
                        s.getGridY()) == island)
                    return true;
        }
        return false;
    }

    static boolean within(@NonNull Selectable<?> a, @NonNull Selectable<?> b, int cells) {
        int dx = a.getGridX() - b.getGridX(), dy = a.getGridY() - b.getGridY();
        return dx * dx + dy * dy <= cells * cells;
    }

    /** Where ships come home to: the dock mends them there and new crews find them. */
    private LandBuilding haven(LandBuilding home_v) {
        if (owner.getWorld().isExtended()) {
            for (Selectable<?> s : owner.getUnits().getSet()) {
                if (Shipyard.of(s) != null && ((LandBuilding) s).getIslandId() == home_v.getIslandId()) {
                    return (LandBuilding) s;
                }
            }
        }
        return home_v;
    }

    private boolean atHome(@NonNull Ship ship) {
        LandBuilding h = home();
        if (h != null && owner.getWorld().isExtended()) {
            LandBuilding dock = haven(h);
            if (dock != h && within(ship, dock, 40))
                return true;
        }
        if (h != null && !one_land && owner.getWorld().isExtended() && ship.atShore()
                && ship.landedAt() == h.getIslandId()) {
            // (a camp may lie further inland than HOME_RANGE: such a ship went home again and again and never took
            // anybody aboard)
            return within(ship, h, 130);
        }
        return h != null && within(ship, h, HOME_RANGE);
    }

    private int warriors(@NonNull Ship ship) {
        return ship.getShipHR().countUnits() - ship.getShipHR().countPeons();
    }

    private boolean tooDamaged(@NonNull Ship ship) {
        return ship.getHitPoints() < .35f * ship.getBuildingTemplate().getMaxHitPoints();
    }

    // ---- every couple of seconds --------------------------------------------------------------------------------

    private void tick() {
        LandBuilding home = home();
        if (home == null && enemies() > 0 && owner.getWorld().isExtended()) {
            for (Ship refuge : ships()) {
                if (refuge.isComplete()) {
                    flee(refuge);
                }
            }
        }
        if (home == null || enemies() == 0)
            return;
        if (owner.getWorld().isExtended())
            march(home);
        List<Ship> fleet = ships();
        buildShip(fleet, home);
        for (Ship ship : fleet)
            if (ship.isComplete())
                sail(ship, home);
    }

    /** New Tides: a dock builds the ship; without one the tribe looks for a place for it. */
    static void orderShip(Player owner) {
        owner.wants_dock = !Shipyard.any(owner);
        owner.saves_wood = false;
        if (!owner.wants_dock && Shipyard.order(owner)) {
            owner.saves_wood = true;
            moreWood(owner);
        }
    }

    /** A ship out of the dock has nobody aboard, as one built by hand had: people come out of the houses for it. */
    private void callRowers(int n) {
        LandBuilding from = null;
        for (Selectable<?> s : owner.getUnits().getSet()) {
            if (s instanceof LandBuilding b && !b.isDead() && b.isComplete() && b.getDeployContainer(
                    DeployType.PEON) != null && b.getDeployContainer(DeployType.PEON).getNumSupplies() == 0
                    && (from == null
                            || b.getUnitContainer().getNumSupplies() > from.getUnitContainer().getNumSupplies())) {
                from = b;
            }
        }
        if (from != null && from.getUnitContainer().getNumSupplies() > 8) {
            owner.deployUnits(from, DeployType.PEON, Math.min(n, from.getUnitContainer().getNumSupplies() - 8));
        }
    }

    /** The hands that used to build the ship go for the wood. */
    private static void moreWood(Player owner) {
        int cutters = 0;
        LandBuilding armory = null;
        for (Selectable<?> s : owner.getUnits().getSet()) {
            if (s instanceof Unit u && !u.isDead() && u.getPrimaryController() instanceof GatherController g
                    && (g.getSupplyType() == TreeSupply.class)) {
                cutters++;
            } else if (s instanceof LandBuilding b && !b.isDead() && b.isComplete() && b.getAbilities().hasAbilities(
                    Abilities.BUILD_ARMIES) && (armory == null
                            || b.getUnitContainer().getNumSupplies() > armory.getUnitContainer().getNumSupplies())) {
                                armory = b;
                            }
        }
        if (cutters < 3 * SHIP_BUILDERS && armory != null && armory.getUnitContainer().getNumSupplies() > 4
                && armory.getDeployContainer(DeployType.PEON_HARVEST_TREE).getNumSupplies() == 0) {
            owner.deployUnits(armory, DeployType.PEON_HARVEST_TREE, 2);
        }
    }

    private void buildShip(@NonNull List<Ship> fleet, @NonNull LandBuilding home) {
        Ship building = null;
        for (Ship s : fleet)
            if (!s.isComplete())
                building = s;
        int complete = 0;
        for (Ship s : fleet)
            if (s.isComplete() && !tooDamaged(s)) // a wreck doesn't count
                complete++;
        if (owner.getWorld().isExtended()) {
            int coming = Shipyard.ordered(owner);
            for (Ship s : fleet)
                if (!s.isComplete())
                    coming++;
            if (complete + coming < fleetWanted())
                orderShip(owner);
            return;
        }
        if (building == null && complete >= fleetWanted())
            return;
        List<Unit> wood = woodcutters();
        if (wood.size() <= 2) { // (some AIs keep very few peons out: Expert has 8) - then any gatherer
            wood = new ArrayList<>(wood);
            for (Selectable<?> s : owner.getUnits().getSet())
                if (s instanceof Unit u && !u.isDead() && !u.isMounted() && u.getAbilities().hasAbilities(
                        Abilities.BUILD)
                        && !u.getAbilities().hasAbilities(Abilities.MAGIC) && !wood.contains(u)
                        && (u.getPrimaryController() instanceof GatherController<?>
                                || u.getPrimaryController() instanceof IdleController))
                    wood.add(u);
            if (wood.size() <= 4)
                return;
        }
        int take = Math.min(SHIP_BUILDERS, wood.size() - 2);
        Selectable<?>[] builders = wood.subList(0, take).toArray(new Selectable<?>[0]);
        if (building != null) {
            // keep a few on it until it's done
            int on = 0;
            for (Selectable<?> s : owner.getUnits().getSet())
                if (s instanceof Unit u && !u.isDead() && u.getPrimaryController() != null
                        && !(u.getPrimaryController() instanceof GatherController)
                        && !(u.getPrimaryController() instanceof IdleController)
                        && within(u, building, 12))
                    on++;
            if (on < 4)
                owner.setTarget(builders, building, Action.DEFAULT, false);
            return;
        }
        if (one_land && (time < next_site || no_site >= 4)) {
            return;
        }
        next_site = (time + 45f);
        int[] site = seaShipSite(owner, home.getGridX(), home.getGridY());
        if (site == null) {
            no_site++;
        }
        if (site != null)
            owner.placeBuilding(builders, Race.BUILDING_SHIP, site[0], site[1], false);
    }

    /**
     * Where to lay down a ship near (ox, oy): the nearest legal slipway whose water reaches an enemy's coast. The
     * nearest
     * one alone was sometimes on a lake or a closed bay, and the ship never got out of it. Shared with the Normal /
     * Hard
     * AI. Null when there is none.
     */
    public static int @Nullable [] seaShipSite(@NonNull Player owner, int ox, int oy) {
        UnitGrid grid = owner.getWorld().getUnitGrid();
        com.oddlabs.tt.pathfinder.Region enemy_sea = null;
        for (Player p : owner.getWorld().getPlayers()) {
            if (!owner.isEnemy(p))
                continue;
            for (Selectable<?> s : p.getUnits().getSet())
                if (s instanceof LandBuilding b && !b.isDead()) {
                    enemy_sea = seaRegionNear(owner, b.getGridX(), b.getGridY(), 80);
                    if (enemy_sea != null)
                        break;
                }
            if (enemy_sea != null)
                break;
        }
        int[] fallback = null;
        int[] fallback_wet = null;
        for (int range : new int[]{40, 90, 160}) {
            BuildingSiteScanFilter filter = new BuildingSiteScanFilter(grid,
                    owner.getRace().getBuildingTemplate(Race.BUILDING_SHIP), range, false);
            grid.scan(filter, ox, oy);
            int checked = 0;
            for (var site : filter.getResult()) {
                if (fallback == null)
                    fallback = new int[]{site.getGridX(), site.getGridY()};
                if (checked++ > 40)
                    break;
                var here = seaRegionNear(owner, site.getGridX(), site.getGridY(), 10);
                if (here == null)
                    continue; // no deep water by it: a slipway on dry land (the ship never slid off it)
                if (fallback_wet == null)
                    fallback_wet = new int[]{site.getGridX(), site.getGridY()};
                if ((here == enemy_sea
                        || (grid.open_country ? enemy_sea != null : com.oddlabs.tt.pathfinder.PathFinder.findPathRegion(
                                grid, here, enemy_sea) != null)))
                    return new int[]{site.getGridX(), site.getGridY()};
                if (enemy_sea == null)
                    return fallback_wet;
            }
        }
        return fallback_wet;
    }

    /** The sea region of the nearest deep water around (gx, gy), within max cells. */
    private static com.oddlabs.tt.pathfinder.@Nullable Region seaRegionNear(@NonNull Player owner, int gx, int gy,
            int max) {
        UnitGrid grid = owner.getWorld().getUnitGrid();
        var hm = owner.getWorld().getHeightMap();
        float deep = hm.getSeaLevelMeters() - 1.5f;
        int size = grid.getGridSize();
        for (int r = 0; r <= max; r += 2)
            for (int i = -r; i <= r; i += 2)
                for (int[] c : new int[][]{{gx + i, gy - r}, {gx + i, gy + r}, {gx - r, gy + i}, {gx + r, gy + i}}) {
                    if (c[0] < 0 || c[1] < 0 || c[0] >= size || c[1] >= size)
                        continue;
                    if (hm.getNearestHeight(UnitGrid.coordinateFromGrid(c[0]), UnitGrid.coordinateFromGrid(
                            c[1])) >= deep)
                        continue;
                    var reg = grid.getRegion(c[0], c[1], UnitGrid.SEA);
                    if (reg != null)
                        return reg;
                }
        return null;
    }

    private void load(@NonNull Ship ship, @NonNull LandBuilding home) {
        Float last = loaded_at.get(ship);
        if (last != null && time - last < LOAD_PERIOD)
            return;
        loaded_at.put(ship, time);
        int peons = ship.getShipHR().countPeons();
        if (peons > ROWERS + 6) {
            ship.setRallyPoint(home);
            owner.deployUnits(ship, DeployType.PEON, peons - ROWERS);
            return;
        }
        if (peons < ROWERS) {
            List<Unit> idle = idle(false, home, 70);
            List<Unit> wood = woodcutters();
            List<Unit> send = new ArrayList<>(idle.subList(0, Math.min(idle.size(), ROWERS - peons)));
            for (int i = 0; send.size() < ROWERS - peons && i < wood.size() - 4; i++)
                send.add(wood.get(i));
            if (!send.isEmpty())
                owner.setTarget(send.toArray(new Selectable<?>[0]), ship, Action.DEFAULT, false);
            if (owner.getWorld().isExtended() && send.size() < ROWERS - peons)
                callRowers(ROWERS - peons - send.size());
        }
        int w = warriors(ship);
        if (w < LAUNCH_WARRIORS + 6) {
            List<Unit> idle = idle(true, home, 90);
            if (one_land) {
                // (thirty stay to guard the camp; the ones that go are more than that)
                idle = idle.subList(0, Math.max(0, idle.size() - 30));
            } else if (owner.getWorld().isExtended()) {
                // a guard stays, a bigger one while the enemy is ashore here: the whole army used to leave
                int stay = 25 + idle.size() / 5 + 2 * raiders(home.getIslandId());
                idle = idle.subList(0, Math.max(0, idle.size() - stay));
            }
            if (!idle.isEmpty())
                owner.setTarget(idle.subList(0, Math.min(idle.size(), LAUNCH_WARRIORS + 6 - w)).toArray(
                        new Selectable<?>[0]),
                        ship, Action.DEFAULT, false);
        }
    }

    /**
     * Hands for a battered ship at our own shore: it goes out again when it is sound. (They used to lie there for
     * good.)
     */
    private boolean mend(Ship ship) {
        int full = ship.getBuildingTemplate().getMaxHitPoints();
        if (ship.getHitPoints() >= (mending.containsKey(ship) ? 0.9f * full : 0.6f * full)) {
            mending.remove(ship);
            return false;
        }
        Float last = mending.get(ship);
        if (last != null && (time - last) < 20f) {
            return true;
        }
        mending.put(ship, time);
        List<Unit> hands = new ArrayList<>();
        for (Selectable<?> s : (owner.getUnits().getSet())) {
            if ((s instanceof Unit u) && !u.isDead() && !u.isMounted() && u.getAbilities().hasAbilities(Abilities.BUILD)
                    && !u.getAbilities().hasAbilities(Abilities.MAGIC)
                    && ((u.getPrimaryController() instanceof IdleController)
                            || (u.getPrimaryController() instanceof GatherController))
                    && u.getIslandId() == home().getIslandId() && within(u, ship, 110)) {
                hands.add(u);
                if (hands.size() >= 5) {
                    break;
                }
            }
        }
        if (!hands.isEmpty()) {
            owner.setTarget(hands.toArray(new Selectable<?>[0]), ship, Action.GATHER_REPAIR, false);
        }
        return true;
    }

    /** Islands: the ships at home go out together. The first to be ready waits for the ones that are still loading. */
    private boolean fleetReady(Ship ship) {
        Float since = ready_since.putIfAbsent(ship, time);
        if (since == null || (time - since) >= 60f) {
            return since != null;
        }
        for (Ship other : (ships())) {
            if ((other != ship) && other.isComplete() && !other.isMoving() && atHome(other) && !mending.containsKey(
                    other) && !unloading.containsKey(other) && other.getShipHR().countUnits() > 0 && !launchReady(
                            other)) {
                return false;
            }
        }
        return true;
    }

    /** There are more warriors at home to take aboard. */
    private boolean moreToCome() {
        LandBuilding h = home();
        return h != null && raiders(h.getIslandId()) <= 10 && idle(true, h, 90).size() > 45;
    }

    /**
     * Enemy warriors ashore on this island and near our camp. (One lost gatherer of theirs is no reason to stay at
     * home, nor is a neighbour.)
     */
    private int raiders(int island) {
        int count = 0;
        LandBuilding h = home();
        for (Player p : owner.getWorld().getPlayers()) {
            if (!owner.isEnemy(p) || !p.isAlive()) {
                continue;
            }
            for (Selectable<?> s : (p.getUnits().getSet())) {
                if ((s instanceof Unit u) && !u.isDead() && !u.isMounted() && u.isWarrior() && u.getIslandId() == island
                        && (h == null || within(u, h, 90))) {
                    count++;
                }
            }
        }
        return count;
    }

    /**
     * A tribe that is as big as it may get and whose army stands about at home marches on the nearest enemy it can
     * walk to. Two such tribes on one island used to look at each other for the rest of the match, each waiting to be
     * stronger than the other.
     */
    private void march(LandBuilding home_v) {
        List<Unit> men = new ArrayList<>();
        for (Selectable<?> s : (owner.getUnits().getSet())) {
            if ((s instanceof Unit u) && !u.isDead() && !u.isMounted() && u.isWarrior()
                    && !u.getAbilities().hasAbilities(Abilities.MAGIC)
                    && (u.getPrimaryController() instanceof IdleController)) {
                men.add(u);
            }
        }
        int most = owner.getUnitCountContainer().getMaxSupplyCount();
        if (men.size() < Math.max(60, most / 5)
                || owner.getUnitCountContainer().getNumSupplies() < (int) (0.85f * most)) {
            restless = 0f;
            return;
        }
        restless += PERIOD;
        float pace = (owner.getVariety() != null ? owner.getVariety().pace() : 1f);
        if (restless < (100f * pace)) {
            return;
        }
        Selectable<?> foe = null;
        int near = Integer.MAX_VALUE;
        for (Player p : owner.getWorld().getPlayers()) {
            if (!owner.isEnemy(p) || !p.isAlive()) {
                continue;
            }
            for (Selectable<?> s : (p.getUnits().getSet())) {
                if (!(s instanceof LandBuilding) || s.isDead() || s.getIslandId() != home_v.getIslandId()) {
                    continue;
                }
                int dx = s.getGridX() - home_v.getGridX();
                int dy = s.getGridY() - home_v.getGridY();
                if (dx * dx + dy * dy < near) {
                    near = dx * dx + dy * dy;
                    foe = s;
                }
            }
        }
        if (foe == null) {
            return;     // (nobody here: that is for the ships)
        }
        restless = 0f;
        marches++;
        // every other time nearly everybody goes
        int go = men.size() * (marches % 2 == 0 ? 85 : 65) / 100;
        owner.setLandscapeTarget(men.subList(0, go).toArray(new Selectable<?>[0]), foe.getGridX(), foe.getGridY(),
                Action.ATTACK, true);
    }

    private boolean launchReady(@NonNull Ship ship) {
        int w = warriors(ship);
        if (w >= LAUNCH_WARRIORS)
            return true;
        if (w < LAUNCH_WARRIORS_MIN) {
            ready_since.remove(ship);
            return false;
        }
        Float since = ready_since.putIfAbsent(ship, time);
        return owner.getUnitCountContainer().isSupplyFull() && !(owner.getWorld().isExtended() && moreToCome())
                || since != null && time - since >= LAUNCH_WAIT;
    }

    /** A "sailing" ship that hasn't moved is jammed: back it off and re-plan. */
    private boolean unjam(@NonNull Ship ship) {
        float[] last = last_pos.get(ship);
        int x = ship.getGridX(), y = ship.getGridY();
        if (last == null || Math.abs(last[0] - x) > 4 || Math.abs(last[1] - y) > 4 || !ship.isMoving()) {
            last_pos.put(ship, new float[]{x, y, time});
            return false;
        }
        if (time - last[2] < JAM_SECONDS)
            return false;
        last_pos.put(ship, new float[]{x, y, time});
        int[] w = openWater(x + 20, y + 12);
        if (w != null)
            owner.setLandscapeTarget(Selectable.newArray(ship), w[0], w[1], Action.MOVE, false);
        voyage.remove(ship);
        aim.remove(ship);
        return true;
    }

    /**
     * Away from home (or meant to be under way) and not having got anywhere for a while: it's stuck in a corner -
     * nudge it out to open water, a different way each time.
     */
    private boolean unstick(@NonNull Ship ship) {
        float[] m = moved.get(ship);
        int x = ship.getGridX(), y = ship.getGridY();
        if (m == null || Math.abs(m[0] - x) > 4 || Math.abs(m[1] - y) > 4) {
            moved.put(ship, new float[]{x, y, time});
            return false;
        }
        boolean wants_to_move = voyage.containsKey(ship) || !atHome(ship);
        if (!wants_to_move || unloading.containsKey(ship) || time - m[2] < 40f)
            return false;
        moved.put(ship, new float[]{x, y, time});
        int n = nudges.merge(ship, 1, Integer::sum);
        int[][] dirs = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}, {1, 1}, {-1, 1}, {-1, -1}, {1, -1}};
        int[] d = dirs[n % dirs.length];
        int[] w = openWater(x + d[0] * 30, y + d[1] * 30);
        if (w != null)
            owner.setLandscapeTarget(Selectable.newArray(ship), w[0], w[1], Action.MOVE, false);
        voyage.remove(ship);
        aim.remove(ship);
        return true;
    }

    private void sail(@NonNull Ship ship, @NonNull LandBuilding home) {
        if (unjam(ship) || unstick(ship))
            return;
        Float unload = unloading.get(ship);
        if (unload != null) {
            if (warriors(ship) > 0 && time - unload < UNLOAD_SECONDS)
                return;
            unloading.remove(ship);
            Integer isl = landing_island.get(ship);
            if (owner.getWorld().isExtended() && isl != null) {
                storm(ship, ((int) isl));
            }
            int tries = landings.getOrDefault(ship, 0);
            if (warriors(ship) > 0 && isl != null && tries < 3) {
                // nobody got off (no beach where it stopped): close in on the enemy and try again
                landings.put(ship, tries + 1);
                Selectable<?> foe = enemyOn(isl, ship);
                if (foe != null) {
                    int[] beach = beachNear(isl, foe.getGridX(), foe.getGridY(), tries);
                    if (beach != null)
                        owner.setLandscapeTarget(Selectable.newArray(ship), beach[0], beach[1], Action.MOVE, false);
                    else
                        owner.setTarget(Selectable.newArray(ship), foe, Action.MOVE, true);
                    voyage.put(ship, isl);
                    aim.put(ship, beach != null ? beach : new int[]{foe.getGridX(), foe.getGridY()});
                    return;
                }
            }
            landings.remove(ship);
            landing_island.remove(ship);
        }
        Integer island = voyage.get(ship);
        if (island != null) {
            if (ship.isMoving())
                return;
            voyage.remove(ship);
            int[] a = aim.remove(ship);
            int reach = (one_land ? 14 : 40);
            boolean arrived = a != null
                    && (ship.getGridX() - a[0]) * (ship.getGridX() - a[0]) + (ship.getGridY() - a[1]) * (ship.getGridY() - a[1]) <= reach * reach
                    || !one_land
                            && closeToIsland(ship, ((int) island));
            if (arrived) {
                land(ship, island);
                return;
            }
            // never got there: hop part of the way over open water and go on from there
            int n = fails.merge(ship, 1, Integer::sum);
            if (n < 8 && a != null) {
                int[] hop = openWater(ship.getGridX() + (a[0] - ship.getGridX()) / 3,
                        ship.getGridY() + (a[1] - ship.getGridY()) / 3);
                if (hop != null) {
                    owner.setLandscapeTarget(Selectable.newArray(ship), hop[0], hop[1], Action.MOVE, false);
                    voyage.put(ship, island);
                    aim.put(ship, a);
                    return;
                }
            }
        }
        if (ship.isMoving())
            return;
        boolean at_home = atHome(ship);
        if (tooDamaged(ship)) {
            if (!at_home) {
                owner.setTarget(Selectable.newArray(ship), haven(home), Action.MOVE, false);
            } else if (ship.getShipHR().countUnits() > 0) {
                // a wreck: everyone ashore
                ship.setRallyPoint(home);
                unloadWarriors(ship);
                owner.deployUnits(ship, DeployType.PEON, ship.getShipHR().countPeons());
                unloading.put(ship, time);
            } else if (owner.getWorld().isExtended()) {
                mend(ship); // (an empty wreck used to lie at home for good)
            }
            return;
        }
        if (!at_home) {
            // fight what is close, then go home
            Selectable<?> foe = owner.findNearestEnemyShip(ship.getGridX(), ship.getGridY());
            if (foe == null || foe.isDead() || !within(ship, foe, ENGAGE_RANGE))
                foe = owner.findNearestEnemyOnBeach(ship.getGridX(), ship.getGridY());
            if (warriors(ship) > 0 && foe != null && !foe.isDead() && within(ship, foe, ENGAGE_RANGE)) {
                owner.setTarget(Selectable.newArray(ship), foe, Action.MOVE, true);
                return;
            }
            owner.setTarget(Selectable.newArray(ship), haven(home), Action.MOVE, false);
            return;
        }
        if (owner.getWorld().isExtended() && !one_land && warriors(ship) > 0 && raiders(home.getIslandId()) > 10) {
            // the enemy is ashore at home: everybody out
            Selectable<?> raider = enemyOn(home.getIslandId(), home);
            if (raider != null)
                ship.setRallyPoint(new LandscapeTarget(raider.getGridX(), raider.getGridY()));
            unloadWarriors(ship);
            ready_since.remove(ship);
            return;
        }
        if (owner.getWorld().isExtended() && ship.getShipHR().countUnits() < 12 && mend(ship))
            return;
        load(ship, home);
        if (!launchReady(ship))
            return;
        if (owner.getWorld().isExtended()) {
            Selectable<?> at_sea = seaTarget(home);
            if (at_sea != null) {
                owner.setTarget(Selectable.newArray(ship), at_sea, Action.MOVE, true);
                ready_since.remove(ship);
                return;
            }
        }
        if (one_land) {
            int[] shore = raidBeach(home);
            raids++;
            if (shore != null) {
                owner.setLandscapeTarget(Selectable.newArray(ship), shore[0], shore[1], Action.MOVE, false);
                voyage.put(ship, home.getIslandId());
                aim.put(ship, shore);
                fails.remove(ship);
            }
            ready_since.remove(ship);
            return;
        }
        int target = hostileIsland(home);
        if (target < 0)
            return;
        Selectable<?> foe = enemyOn(target, home);
        int tx, ty;
        if (owner.getWorld().isExtended() && !fleetReady(ship))
            return;
        int[] strand = owner.getWorld().isExtended() && foe != null ? beachNear(target, foe.getGridX(), foe.getGridY(),
                raids % 2) : null;
        if (strand != null) {
            owner.setLandscapeTarget(Selectable.newArray(ship), strand[0], strand[1], Action.MOVE, false);
            tx = strand[0];
            ty = strand[1];
        } else if (foe != null) {
            owner.setTarget(Selectable.newArray(ship), foe, Action.MOVE, true);
            tx = foe.getGridX();
            ty = foe.getGridY();
        } else {
            var info = owner.getWorld().getUnitGrid().getIslandInfo(target);
            if (info == null)
                return;
            owner.setLandscapeTarget(Selectable.newArray(ship), info.startX(), info.startY(), Action.MOVE, false);
            tx = info.startX();
            ty = info.startY();
        }
        voyage.put(ship, target);
        aim.put(ship, new int[]{tx, ty});
        fails.remove(ship);
        ready_since.remove(ship);
    }

    private void land(@NonNull Ship ship, int island) {
        LandBuilding home = home();
        Selectable<?> foe = enemyOn(island, home != null && !one_land ? home : ship);
        if (foe != null)
            ship.setRallyPoint(new LandscapeTarget(foe.getGridX(), foe.getGridY()));
        unloadWarriors(ship);
        unloading.put(ship, time);
        landing_island.put(ship, island);
    }

    private void unloadWarriors(@NonNull Ship ship) {
        var hr = ship.getShipHR();
        if (owner.getWorld().isExtended() && ship.atShore()) {
            // (the New Tides kinds, elites and chiefs as well; the peons stay at the oars)
            for (Unit u : new ArrayList<>(hr.crew())) {
                if (!u.isDead() && !u.getAbilities().hasAbilities(Abilities.BUILD)) {
                    ship.landUnit(u);
                }
            }
            return;
        }
        int rock = hr.countUnitsOfType(RockAxeWeapon.class);
        int iron = hr.countUnitsOfType(IronAxeWeapon.class);
        int rubber = hr.countUnitsOfType(RubberAxeWeapon.class);
        if (rock > 0) owner.deployUnits(ship, DeployType.ROCK_WARRIOR, rock);
        if (iron > 0) owner.deployUnits(ship, DeployType.IRON_WARRIOR, iron);
        if (rubber > 0) owner.deployUnits(ship, DeployType.RUBBER_WARRIOR, rubber);
    }

    // ---- where to go --------------------------------------------------------------------------------------------

    private int hostileIsland(@NonNull Building home) {
        int home_island = home.getIslandId();
        int best = -1;
        int best_d = Integer.MAX_VALUE;
        for (Player p : owner.getWorld().getPlayers()) {
            if (!owner.isEnemy(p))
                continue;
            for (Selectable<?> s : p.getUnits().getSet()) {
                if (!(s instanceof LandBuilding) || s.isDead() || s.getIslandId() == home_island)
                    continue;
                int dx = s.getGridX() - home.getGridX(), dy = s.getGridY() - home.getGridY();
                int d = dx * dx + dy * dy;
                if (d < best_d) {
                    best_d = d;
                    best = s.getIslandId();
                }
            }
        }
        return best;
    }

    private @Nullable Selectable<?> enemyOn(int island, @NonNull Selectable<?> from) {
        Selectable<?> best = null;
        int best_d = Integer.MAX_VALUE;
        for (Player p : owner.getWorld().getPlayers()) {
            if (!owner.isEnemy(p))
                continue;
            for (Selectable<?> s : p.getUnits().getSet()) {
                if (s.isDead() || s instanceof Ship || s.getIslandId() != island)
                    continue;
                int dx = s.getGridX() - from.getGridX(), dy = s.getGridY() - from.getGridY();
                int d = dx * dx + dy * dy + (s instanceof LandBuilding ? 0 : 200 * 200);
                if (d < best_d) {
                    best_d = d;
                    best = s;
                }
            }
        }
        return best;
    }

    private boolean closeToIsland(@NonNull Ship ship, int island) {
        var info = owner.getWorld().getUnitGrid().getIslandInfo(island);
        if (info == null)
            return false;
        int dx = ship.getGridX() - info.startX(), dy = ship.getGridY() - info.startY();
        return dx * dx + dy * dy <= ARRIVAL_RANGE * ARRIVAL_RANGE;
    }

    /**
     * Water right off a beach of the island, as near (gx, gy) as there is one; a different stretch of coast for each
     * try (the cliffs below a base can't be landed on).
     */
    private int @Nullable [] beachNear(int island, int gx, int gy, int attempt) {
        var hm = owner.getWorld().getHeightMap();
        var grid = owner.getWorld().getUnitGrid();
        int size = grid.getGridSize();
        float sea = hm.getSeaLevelMeters();
        int found = 0;
        for (int r = 6; r <= 120; r += 3) {
            int steps = Math.max(8, r);
            for (int k = 0; k < steps; k++) {
                double a = 2 * Math.PI * k / steps;
                int x = gx + (int) Math.round(Math.cos(a) * r), y = gy + (int) Math.round(Math.sin(a) * r);
                if (x < 8 || y < 8 || x >= size - 8 || y >= size - 8 || grid.getIslandId(x, y) != island)
                    continue;
                float h = hm.getNearestHeight(UnitGrid.coordinateFromGrid(x), UnitGrid.coordinateFromGrid(y));
                if (h < sea + .3f || h > sea + 3f) // a beach is low and dry
                    continue;
                int wx = x + (int) Math.round(Math.cos(a) * 6), wy = y + (int) Math.round(Math.sin(a) * 6);
                if (wx < 6 || wy < 6 || wx >= size - 6 || wy >= size - 6)
                    continue;
                if (hm.getNearestHeight(UnitGrid.coordinateFromGrid(wx), UnitGrid.coordinateFromGrid(wy)) < sea - 1.5f
                        && found++ >= attempt * 3)
                    return new int[]{wx, wy};
            }
        }
        return null;
    }

    private int @Nullable [] openWater(int gx, int gy) {
        var hm = owner.getWorld().getHeightMap();
        int size = owner.getWorld().getUnitGrid().getGridSize();
        float deep = hm.getSeaLevelMeters() - 2f;
        for (int r = 0; r <= 40; r += 2)
            for (int i = -r; i <= r; i += 2)
                for (int[] c : new int[][]{{gx + i, gy - r}, {gx + i, gy + r}, {gx - r, gy + i}, {gx + r, gy + i}}) {
                    if (c[0] < 6 || c[1] < 6 || c[0] >= size - 6 || c[1] >= size - 6)
                        continue;
                    if (hm.getNearestHeight(UnitGrid.coordinateFromGrid(c[0]), UnitGrid.coordinateFromGrid(
                            c[1])) < deep)
                        return c;
                }
        return null;
    }
}
