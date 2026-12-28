package com.oddlabs.tt.player;

import com.oddlabs.tt.model.behaviour.IdleController;
import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.landscape.TreeSupply;
import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.Action;
import com.oddlabs.tt.model.BuildProductionContainer;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.BuildingTemplate;
import com.oddlabs.tt.model.CraftContainer;
import com.oddlabs.tt.model.DeployContainer;
import com.oddlabs.tt.model.DeployType;
import com.oddlabs.tt.model.ExtendedCombat;
import com.oddlabs.tt.model.ExtendedResources;
import com.oddlabs.tt.model.IronSupply;
import com.oddlabs.tt.model.LandBuilding;
import com.oddlabs.tt.model.MultiWeaponDeployContainer;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.RareDeployContainer;
import com.oddlabs.tt.model.ResearchContainer;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Shipyard;
import com.oddlabs.tt.model.SupplyContainer;
import com.oddlabs.tt.model.TierContainer;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.UnitTemplate;
import com.oddlabs.tt.model.behaviour.GatherController;
import com.oddlabs.tt.model.behaviour.PlaceBuildingController;
import com.oddlabs.tt.model.behaviour.RepairController;
import com.oddlabs.tt.model.weapon.IronAxeWeapon;
import com.oddlabs.tt.model.weapon.RockAxeWeapon;
import com.oddlabs.tt.model.weapon.RubberAxeWeapon;
import com.oddlabs.tt.pathfinder.UnitGrid;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Extended rules only: what every computer player (Normal / Hard / Expert / Ultra / Fable / Gauntlet) does with the
 * second batch of Extended content, on top of its own play. Every few seconds of game time it:
 * <ul>
 * <li>keeps a few peons on the gold, crystal, herbs and coal near its base (what its race uses most);</li>
 * <li>builds its race hall (Spirit Lodge / Mead Hall) by its armory once the base stands;</li>
 * <li>rebuilds its buildings in stone, later iron, one at a time, towers first, and barbs its towers;</li>
 * <li>researches the race upgrades at the hall and trains the race's own units.</li>
 * </ul>
 * It runs on the game clock and reads only the game state, so every peer makes the same decisions.
 */
public final class ExtendedAIPlan implements Animated {
    private static final float PERIOD = 4f;
    public static final float RARE_TIME = 75f;   // (was 150: most games were over by then)
    public static final float HALL_TIME = 210f;   // (was 540: most games were over by then)
    public static final float TIER_TIME = 330f;   // (was 420: most games were over by then)
    public static final float IRON_TIME = 660f;   // (was 840: most games were over by then)
    public static final float UNIT_TIME = 240f;   // (was 600: most games were over by then)
    public static final int SCAN_RADIUS = 60;   // (was 45: often no deposit in it)

    private final @NonNull Player owner;
    private final @NonNull AiVariety variety;
    private final boolean vikings;
    final boolean sea; // islands - the AI needs the Dock's Fleet to sail more than one ship
    final int[] near = new int[ExtendedResources.RARE.length];
    float time;
    private float next_tick = PERIOD;
    private float next_scan;
    private float next_hall = HALL_TIME;
    private @Nullable LandBuilding hall_site;

    public ExtendedAIPlan(@NonNull Player owner) {
        this.owner = owner;
        this.vikings = ExtendedCombat.isVikings(owner);
        this.sea = owner.getWorld().isArchipelago();
        this.variety = new AiVariety(owner, this);
        owner.setVariety(variety);
        if (!sea) // one island for everybody: it has a sea round it all the same
            NavalCommander.attach(owner);
        owner.getWorld().getAnimationManagerGameTime().registerAnimation(this);
    }

    public @NonNull Player getOwner() {
        return owner;
    }

    @Override
    public void animate(float t) {
        time += t;
        variety.animate(time);
        if (time < next_tick)
            return;
        next_tick = time + PERIOD;
        if (!owner.isAlive()) {
            owner.getWorld().getAnimationManagerGameTime().removeAnimation(this);
            return;
        }
        try {
            tick();
        } catch (RuntimeException e) {
            // never let the add-on take the game down; every peer skips the same tick
        }
    }

    private void tick() {
        if (time >= next_scan) {
            next_scan = time + 120f;
            scanDeposits();
        }
        LandBuilding armory = armory();
        if (armory == null) {
            variety.city().refuge(time);
            return;
        }
        float now = time;
        boolean saving = variety.tick(armory, now, sea && saveForFleet(armory));
        time = now / variety.pace(); // (the easier AIs reach each step later)
        try {
            steps(armory, saving);
        } finally {
            time = now;
        }
    }

    private void steps(@NonNull LandBuilding armory, boolean saving) {
        if (time >= RARE_TIME)
            gatherRare(armory);
        if (time >= next_hall)
            buildHall(armory);
        if (!saving && time >= TIER_TIME)
            upgradeBuildings();
        if (time >= UNIT_TIME)
            trainRaceUnits(armory);
        if (!saving && time >= FORGE_TIME && hasHall() && time >= next_site[Race.BUILDING_FORGE]) // the Blacksmith
            buildNear(armory, Race.BUILDING_FORGE);
        if (!saving && time >= TOTEM_TIME && time >= next_site[Race.BUILDING_TOTEM]) // a war totem / rune stone
            buildNear(armory, Race.BUILDING_TOTEM);
        if (!saving && time >= FORGE_TIME)
            arsenal(armory); // craft and train the special weapons' warriors, and the gods
        if ((sea || owner.wants_dock)
                && time >= (owner.wants_dock ? 0f : owner.getWorld().isArchipelago() ? DOCK_TIME_ISLANDS : DOCK_TIME)
                && time >= next_site[Race.BUILDING_DOCK]) // without a Dock's Fleet the tribe has one ship
            buildNear(armory, Race.BUILDING_DOCK);
        research(saving || variety.saves());
    }

    // the arsenal and the gods
    public static final float FORGE_TIME = 390f;   // (was 660: most games were over by then)
    public static final float TOTEM_TIME = 300f;   // (was 780: most games were over by then)
    public static final float MINOR_GOD_TIME = 600f;   // (was 900: most games were over by then)
    public static final float MAJOR_GOD_TIME = 900f;   // (was 1200: most games were over by then)
    public static final float ELITE_TIME = 480f;   // (was 960: most games were over by then)
    public static final float RUNE_TIME = 1200f;   // (was 1500: most games were over by then)
    /** So far from the armory (in cells) the plan looks for a piece of shore. */
    private static final int DOCK_REACH = 120;
    private static final float DOCK_TIME = 360f;
    /**
     * Among islands the dock comes before the towers that use up the number of buildings: without it a tribe has one
     * ship.
     */
    private static final float DOCK_TIME_ISLANDS = 150f;
    private static final DeployType[] DOCK_RESEARCH = {DeployType.RESEARCH_FLEET, DeployType.RESEARCH_SHIP_HULL, DeployType.RESEARCH_SHIP_OARS};
    final float[] next_site = new float[Race.NUM_BUILDINGS];
    final @Nullable LandBuilding[] sites = new LandBuilding[Race.NUM_BUILDINGS];

    boolean has(int id) {
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof Building b && !b.isDead() && b.getTemplate().getTemplateID() == id)
                return true;
        return false;
    }

    /** Raises one building of a kind by the armory (as the hall), if there is none yet. */
    void buildNear(@NonNull LandBuilding armory, int id) {
        next_site[id] = time + 30f;
        LandBuilding site = sites[id];
        if (site != null && !site.isDead() && !site.isPlaced() && (!NavalCommander.within(site, armory,
                id == Race.BUILDING_DOCK ? 2 * DOCK_REACH : 60)
                || owner.canBuild(id) && !site.isPlacingLegal())) {
            site = null; // chosen beside an armory that is gone, or something else stands there by now
            sites[id] = null;
        }
        if (site != null && !site.isDead() && site.isPlaced()) {
            if (!site.isComplete())
                sendBuilders(site);
            return;
        }
        if (has(id) && (site == null || site.isDead() || site.isPlaced()))
            return;
        if (!owner.canBuild(id))
            return;
        BuildingTemplate template = owner.getRace().getBuildingTemplate(id);
        UnitGrid grid = owner.getWorld().getUnitGrid();
        if (site == null || site.isDead()) {
            site = null;
            int ax = armory.getGridX(), ay = armory.getGridY();
            if (id == Race.BUILDING_DOCK) {
                int[] at = Shipyard.nearestSite(grid, template, ax, ay, DOCK_REACH, armory);
                if (at != null)
                    site = (LandBuilding) template.create(owner, at[0], at[1]);
            }
            // (twice round: first only where a lane stays free to the other buildings, else the workers jam between them)
            search:
            for (int round = 7; round <= 42 && id != Race.BUILDING_DOCK; round++) {
                int r = (round <= 24 ? round : round - 18);
                boolean lane = round <= 24;
                for (int i = 0; i < 8 * r; i++) {
                    int side = i / (2 * r), d = i % (2 * r);
                    int x = side == 0 ? ax - r + d : side == 1 ? ax + r : side == 2 ? ax + r - d : ax - r;
                    int y = side == 0 ? ay - r : side == 1 ? ay - r + d : side == 2 ? ay + r : ay + r - d;
                    if (x < 4 || y < 4 || x >= grid.getGridSize() - 4 || y >= grid.getGridSize() - 4)
                        continue;
                    if (grid.getRegion(x, y) == null || !LandBuilding.isPlacingLegal(grid, template, x, y) || (lane
                            && !AiVariety.roomy(grid, template, x, y)))
                        continue;
                    site = (LandBuilding) template.create(owner, x, y);
                    break search;
                }
            }
            sites[id] = site;
            if (site == null)
                return;
        }
        sendBuilders(site);
    }

    /** Three workers at the site: whoever is missing comes off the wood. */
    private void sendBuilders(@NonNull LandBuilding site) {
        int at = 0;
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof Unit u && !u.isDead()
                    && (u.getPrimaryController() instanceof RepairController rc && rc.getBuilding() == site
                            || u.getPrimaryController() instanceof PlaceBuildingController pc
                                    && pc.getBuilding() == site))
                at++;
        List<Unit> builders = new ArrayList<>();
        for (Selectable<?> s : owner.getUnits().getSet())
            if (at + builders.size() < (owner.wants_dock && Shipyard.isDock(site) ? 7 : 3) && s instanceof Unit u
                    && !u.isDead() && !u.isMounted()
                    && u.getAbilities().hasAbilities(Abilities.BUILD)
                    && u.getPrimaryController() instanceof GatherController<?> g
                    && g.getSupplyType() == TreeSupply.class)
                builders.add(u);
        if (!builders.isEmpty())
            owner.setTarget(builders.toArray(new Selectable<?>[0]), site, Action.DEFAULT, false);
    }

    int stock(@NonNull LandBuilding armory, @NonNull Class<?> type) {
        var c = armory.getSupplyContainer(type);
        return c == null ? 0 : c.getNumSupplies();
    }

    private void craft(@NonNull LandBuilding armory, @NonNull DeployType type, int keep, @NonNull Class<?> product) {
        if (armory.getDeployContainer(type) instanceof CraftContainer c && c.isAvailable() && c.getNumSupplies() == 0
                && stock(armory, product) < keep && c.affordable() > 0)
            owner.deployUnits(armory, type, 1);
    }

    private void train(@NonNull LandBuilding armory, @NonNull DeployType type) {
        DeployContainer c = armory.getDeployContainer(type);
        if (c == null || c.getNumSupplies() > 0 || armory.getUnitContainer().getNumSupplies() < 2)
            return;
        if (c instanceof RareDeployContainer r && (!r.hallReady() || r.affordable() == 0 || r.room() == 0))
            return;
        if (enoughWeapons(armory, c))
            owner.deployUnits(armory, type, 1);
    }

    private float hold_since = -1f, hold_rest; // saving for the Fleet: since when, and not again before
    private int hold_iron;

    /**
     * Without the Fleet the tribe has one ship: once there is a Dock, no iron goes into weapons until it is paid for.
     */
    private boolean saveForFleet(@NonNull LandBuilding armory) {
        boolean want = owner.getUpgradeLevel(ResearchContainer.FLEET) == 0 && !owner.isResearching(
                ResearchContainer.FLEET)
                && owner.getResearchCap(ResearchContainer.FLEET) > 0 && time >= hold_rest;
        int iron = stock(armory, IronSupply.class);
        if (want) {
            boolean dock = false;
            for (Selectable<?> s : owner.getUnits().getSet())
                dock |= s instanceof LandBuilding b && !b.isDead() && b.isComplete()
                        && b.getTemplate().getTemplateID() == Race.BUILDING_DOCK;
            int[] cost = ResearchContainer.getCost(ResearchContainer.FLEET, 0);
            boolean short_of = false;
            for (int i = 0; i < cost.length; i++)
                short_of |= cost[i] > 0 && stock(armory, ExtendedResources.STORES[i]) < cost[i];
            want = dock && short_of;
        }
        if (!want && owner.saves_wood && time >= hold_rest) {
            // an army that stands about on its island needs a ship, and no more spears
            int warriors = 0;
            for (Selectable<?> s : owner.getUnits().getSet())
                if (s instanceof Unit u && !u.isDead() && !u.isMounted() && u.isWarrior()
                        && u.getPrimaryController() instanceof IdleController)
                    warriors++;
            want = warriors >= 60;
        }
        if (want && hold_since < 0) {
            hold_since = time;
            hold_iron = iron;
        }
        if (want && time - hold_since > 180f) { // it doesn't come together: arm for a while first
            want = false;
            hold_rest = time + (iron > hold_iron ? 60f : 300f);
        }
        owner.setHoldWeapons(want);
        if (!want) {
            hold_since = -1f;
            return false;
        }
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.isComplete() && b.getAbilities().hasAbilities(
                    Abilities.BUILD_ARMIES))
                for (Class<?> w : new Class<?>[]{RockAxeWeapon.class, IronAxeWeapon.class, RubberAxeWeapon.class})
                    if (b.getBuildSupplyContainer(w) instanceof BuildProductionContainer bp && bp.getNumSupplies() > 0)
                        bp.orderSupply(-bp.getNumSupplies(), false);
        return true;
    }

    private static boolean enoughWeapons(@NonNull LandBuilding armory, @NonNull DeployContainer c) {
        Class<?> weapon = c.getDeploySupplyType();
        if (weapon == null)
            return true;
        int per = c instanceof MultiWeaponDeployContainer m ? m.getWeaponsPerUnit() : c instanceof RareDeployContainer r ? r.getWeaponsPerUnit() : 1;
        SupplyContainer store = armory.getSupplyContainer(weapon);
        return store != null && store.getNumSupplies() >= per;
    }

    /** The diamond weapons a god that can still be called takes. */
    private int godWeapons(@NonNull DeployType type) {
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.isComplete()
                    && b.getDeployContainer(type) instanceof com.oddlabs.tt.model.GodContainer g)
                return g.isLocked() || g.isTaken() ? 0 : g.getWeapons();
        return 0;
    }

    /** Calls up a god at a finished race hall when one can be (one at a time). */
    private void callGod(@NonNull DeployType type) {
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.isComplete()
                    && b.getDeployContainer(type) instanceof com.oddlabs.tt.model.GodContainer g) {
                        if (g.canOrder())
                            owner.deployUnits(b, type, 1);
                        return;
                    }
    }

    /** Keeps a little of each crafted weapon in store, trains the warriors who use them, and summons the gods. */
    private void arsenal(@NonNull LandBuilding armory) {
        craft(armory, DeployType.CRAFT_DARTS, 3, com.oddlabs.tt.model.weapon.DartWeapon.class);
        craft(armory, DeployType.CRAFT_CRYSTAL, variety.saves() ? 0 : 3,
                com.oddlabs.tt.model.weapon.CrystalWeapon.class);
        int god_need = Math.max(time >= MINOR_GOD_TIME ? godWeapons(DeployType.MINOR_GOD) : 0,
                time >= MAJOR_GOD_TIME ? godWeapons(DeployType.MAJOR_GOD) : 0);
        craft(armory, DeployType.CRAFT_DIAMOND, Math.max(time >= MAJOR_GOD_TIME ? 3 : 2, god_need + 1),
                com.oddlabs.tt.model.weapon.DiamondWeapon.class);
        if (stock(armory, com.oddlabs.tt.model.weapon.CrystalWeapon.class) > 0)
            train(armory, DeployType.CRYSTAL_WARRIOR);
        if (time >= MINOR_GOD_TIME) // called up at the race hall
            callGod(DeployType.MINOR_GOD);
        if (time >= MAJOR_GOD_TIME)
            callGod(DeployType.MAJOR_GOD);
        if (stock(armory, com.oddlabs.tt.model.weapon.DiamondWeapon.class) > Math.max(time >= MAJOR_GOD_TIME ? 2 : 1,
                god_need))
            train(armory, DeployType.DIAMOND_GUARD);
        if (time >= ELITE_TIME && !variety.saves())
            for (DeployType t : new DeployType[]{DeployType.ELITE_1, DeployType.ELITE_2, DeployType.ELITE_3})
                train(armory, t);
    }

    @Nullable
    LandBuilding armory() {
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.isComplete()
                    && b.getAbilities().hasAbilities(Abilities.BUILD_ARMIES)
                    && b.getDeployContainer(DeployType.PEON_HARVEST_GOLD) != null)
                return b;
        return null;
    }

    private void scanDeposits() {
        UnitGrid grid = owner.getWorld().getUnitGrid();
        int sx = UnitGrid.toGridCoordinate(owner.getStartX()), sy = UnitGrid.toGridCoordinate(owner.getStartY());
        java.util.Arrays.fill(near, 0);
        int size = grid.getGridSize();
        for (int y = Math.max(0, sy - SCAN_RADIUS); y < Math.min(size, sy + SCAN_RADIUS); y++)
            for (int x = Math.max(0, sx - SCAN_RADIUS); x < Math.min(size, sx + SCAN_RADIUS); x++) {
                var o = grid.getOccupant(x, y);
                int k = o == null ? -1 : ExtendedResources.rareIndex(o.getClass());
                if (k >= 0)
                    near[k]++;
            }
    }

    private int want(int rare) {
        if (near[rare] == 0)
            return 0;
        return variety.diggers(rare);
    }

    private void gatherRare(@NonNull LandBuilding armory) {
        int[] have = new int[ExtendedResources.RARE.length];
        List<Unit> tree_gatherers = new ArrayList<>();
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof Unit u && !u.isDead() && u.getPrimaryController() instanceof GatherController<?> g) {
                int k = ExtendedResources.rareIndex(g.getSupplyType());
                if (k >= 0)
                    have[k]++;
                else if (g.getSupplyType() == TreeSupply.class && u.getSupplyContainer().getNumSupplies() == 0)
                    tree_gatherers.add(u);
            }
        DeployType[] types = {DeployType.PEON_HARVEST_GOLD, DeployType.PEON_HARVEST_CRYSTAL, DeployType.PEON_HARVEST_HERBS, DeployType.PEON_HARVEST_COAL, DeployType.PEON_HARVEST_DIAMOND};
        for (int k = 0; k < types.length; k++) {
            if (have[k] >= want(k))
                continue;
            if (armory.getUnitContainer().getNumSupplies() >= 3)
                owner.deployUnits(armory, types[k], 1);
            else if (tree_gatherers.size() > 4) // take one off the wood
                tree_gatherers.removeLast().initGather(ExtendedResources.RARE[k], armory);
        }
    }

    private boolean hasHall() {
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof Building b && !b.isDead() && b.getTemplate().getTemplateID() == Race.BUILDING_HALL)
                return true;
        return false;
    }

    private void buildHall(@NonNull LandBuilding armory) {
        next_hall = time + 30f;
        if (hall_site != null && !hall_site.isDead() && hall_site.isPlaced())
            return;
        if (hasHall() && (hall_site == null || hall_site.isDead() || hall_site.isPlaced()))
            return;
        if (!owner.canBuild(Race.BUILDING_HALL))
            return;
        BuildingTemplate template = owner.getRace().getBuildingTemplate(Race.BUILDING_HALL);
        UnitGrid grid = owner.getWorld().getUnitGrid();
        if (hall_site == null || hall_site.isDead()) {
            hall_site = null;
            int ax = armory.getGridX(), ay = armory.getGridY();
            // (twice round: first only where a lane stays free to the other buildings, else the workers jam between them)
            search:
            for (int round = 7; round <= 38; round++) {
                int r = (round <= 22 ? round : round - 16);
                boolean lane = round <= 22;
                for (int i = 0; i < 8 * r; i++) {
                    int side = i / (2 * r), d = i % (2 * r);
                    int x = side == 0 ? ax - r + d : side == 1 ? ax + r : side == 2 ? ax + r - d : ax - r;
                    int y = side == 0 ? ay - r : side == 1 ? ay - r + d : side == 2 ? ay + r : ay + r - d;
                    if (x < 4 || y < 4 || x >= grid.getGridSize() - 4 || y >= grid.getGridSize() - 4)
                        continue;
                    if (grid.getRegion(x, y) == null || !LandBuilding.isPlacingLegal(grid, template, x, y) || (lane
                            && !AiVariety.roomy(grid, template, x, y)))
                        continue;
                    hall_site = (LandBuilding) template.create(owner, x, y);
                    break search;
                }
            }
            if (hall_site == null)
                return;
        }
        sendBuilders(hall_site);
    }

    /** One rebuild at a time: towers first, then armories, then the rest; iron later; barbs on towers. */
    private void upgradeBuildings() {
        LandBuilding pick = null;
        DeployType pick_type = null;
        int best = Integer.MAX_VALUE;
        for (Selectable<?> s : owner.getUnits().getSet()) {
            if (!(s instanceof LandBuilding b) || b.isDead() || !b.isComplete())
                continue;
            int id = b.getTemplate().getTemplateID();
            for (DeployType t : new DeployType[]{DeployType.UPGRADE_STONE, DeployType.UPGRADE_IRON, DeployType.UPGRADE_CHICKEN, DeployType.UPGRADE_RUNE}) {
                DeployContainer c = b.getDeployContainer(t);
                if (!(c instanceof TierContainer tc))
                    continue;
                if (tc.isWorking())
                    return;
                if (t == DeployType.UPGRADE_IRON && time < IRON_TIME)
                    continue;
                if (t == DeployType.UPGRADE_CHICKEN && id != Race.BUILDING_TOWER)
                    continue;
                if (t == DeployType.UPGRADE_RUNE && (time < RUNE_TIME || id != Race.BUILDING_TOWER
                        && id != Race.BUILDING_ARMORY))
                    continue;
                if (id == Race.BUILDING_PALISADE || !tc.canOrder())
                    continue;
                int rank = (id == Race.BUILDING_TOWER ? 0 : id == Race.BUILDING_ARMORY ? 1 : 2) * 10 + tc.getKind();
                if (rank < best) {
                    best = rank;
                    pick = b;
                    pick_type = t;
                }
            }
        }
        if (pick != null)
            owner.deployUnits(pick, pick_type, 1);
    }

    /** Race units are kept to about a quarter of the army, so the AI's own army mix stays what it plays. */
    private void trainRaceUnits(@NonNull LandBuilding armory) {
        int warriors = 0, race_units = 0, spinners = 0;
        UnitTemplate spinner = owner.getRace().getUnitTemplate(Race.UNIT_SPINNER);
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof Unit u && !u.isDead() && u.isWarrior()) {
                warriors++;
                if (ExtendedCombat.uniqueKind(u) != ExtendedCombat.NONE)
                    race_units++;
                if (u.getTemplate() == spinner)
                    spinners++;
            }
        // the chicken whirlers (two chicken weapons each): a few in the line once the armory has chicken weapons to
        // spare, about one in six of the army
        DeployContainer sc = armory.getDeployContainer(DeployType.SPINNER);
        SupplyContainer rubber = armory.getSupplyContainer(com.oddlabs.tt.model.weapon.RubberAxeWeapon.class);
        if (sc != null && rubber != null && sc.getNumSupplies() == 0 && enoughWeapons(armory, sc)
                && rubber.getNumSupplies() >= (sc instanceof MultiWeaponDeployContainer m ? m.getWeaponsPerUnit() : 1) + 2
                && spinners < Math.max(2, warriors / 6) && armory.getUnitContainer().getNumSupplies() >= 2
                && !owner.isLocked(com.oddlabs.tt.model.Unlocks.unit(Race.UNIT_SPINNER)))
            owner.deployUnits(armory, DeployType.SPINNER, 1);
        if (variety.saves() || race_units >= Math.max(4, warriors / 4))
            return;
        for (DeployType t : new DeployType[]{DeployType.UNIQUE_1, DeployType.UNIQUE_2, DeployType.UNIQUE_3}) {
            if (armory.getDeployContainer(t) instanceof RareDeployContainer c && c.hallReady()
                    && c.getNumSupplies() == 0
                    && c.affordable() > 0 && armory.getUnitContainer().getNumSupplies() >= 2 && enoughWeapons(armory,
                            c))
                owner.deployUnits(armory, t, 1);
        }
    }

    public static final float GENERAL_RESEARCH_TIME = 300f;   // (was 480: most games were over by then)
    // what the AI researches, by building, most useful first
    private static final DeployType[] HALL_RESEARCH = {DeployType.RESEARCH_RACE_1, DeployType.RESEARCH_RACE_2, DeployType.RESEARCH_PROSPECTING, DeployType.RESEARCH_FOCUS, DeployType.RESEARCH_ELITE_RANKS, DeployType.RESEARCH_ELITE_TRAINING, DeployType.RESEARCH_FAR_SIGHT};
    private static final DeployType[] SHRINE_RESEARCH = {DeployType.RESEARCH_LORE, DeployType.RESEARCH_ARCANE_POWER, DeployType.RESEARCH_BLESSING, DeployType.RESEARCH_COURAGE_MASTERY};
    private static final DeployType[] ARMORY_RESEARCH = {DeployType.RESEARCH_ARMOR, DeployType.RESEARCH_SMITHING, DeployType.RESEARCH_TOOLS, DeployType.RESEARCH_DRILL, DeployType.RESEARCH_RANGE, DeployType.RESEARCH_SPEED};
    private static final DeployType[] QUARTERS_RESEARCH = {DeployType.RESEARCH_GROWTH, DeployType.RESEARCH_STURDY, DeployType.RESEARCH_BUILDINGS, DeployType.RESEARCH_VIGOR, DeployType.RESEARCH_GREAT_TRIBE, DeployType.RESEARCH_BASKETS};
    private static final DeployType[] FORGE_RESEARCH = {DeployType.RESEARCH_CRYSTAL_CRAFT, DeployType.RESEARCH_DIAMOND_CRAFT, DeployType.RESEARCH_CHICKEN_BOUNCE, DeployType.RESEARCH_IRON_TEMPER, DeployType.RESEARCH_ROCK_EDGE, DeployType.RESEARCH_CRYSTAL_FACET, DeployType.RESEARCH_DIAMOND_EDGE};
    private static final DeployType[] TOTEM_RESEARCH = {DeployType.RESEARCH_RUNE_MIGHT, DeployType.RESEARCH_RUNE_REACH, DeployType.RESEARCH_RUNE_WARD};
    private static final DeployType[] TOWER_RESEARCH = {DeployType.RESEARCH_TOWER_ARMOR, DeployType.RESEARCH_VOLLEY, DeployType.RESEARCH_TOWER_RANGE};

    /** The race upgrades at the hall first; later, one other upgrade at a time at the armory, quarters or a tower. */
    private void research(boolean saving) {
        if (sea && owner.getUpgradeLevel(ResearchContainer.FLEET) == 0 && !owner.isResearching(ResearchContainer.FLEET)) // the Fleet first - one ship carries too few
            for (Selectable<?> s : owner.getUnits().getSet())
                if (s instanceof LandBuilding b && !b.isDead() && b.isComplete()
                        && b.getTemplate().getTemplateID() == Race.BUILDING_DOCK
                        && b.getDeployContainer(DeployType.RESEARCH_FLEET) instanceof ResearchContainer rc
                        && rc.canAfford()) {
                            owner.deployUnits(b, DeployType.RESEARCH_FLEET, 1);
                            owner.setHoldWeapons(false);
                            return;
                        }
        if (saving)
            return;
        int busy = 0;
        for (int u = 0; u < ResearchContainer.NUM_UPGRADES; u++)
            if (owner.isResearching(u))
                busy++;
        if (busy >= 2)
            return;
        boolean general = time >= GENERAL_RESEARCH_TIME && busy == 0;
        for (Selectable<?> s : owner.getUnits().getSet()) {
            if (!(s instanceof LandBuilding b) || b.isDead() || !b.isComplete())
                continue;
            int id = b.getTemplate().getTemplateID();
            DeployType[] list = switch (id) {
                case Race.BUILDING_SHRINE -> SHRINE_RESEARCH;
                case Race.BUILDING_HALL -> HALL_RESEARCH;
                case Race.BUILDING_FORGE -> FORGE_RESEARCH;
                case Race.BUILDING_DOCK -> sea ? DOCK_RESEARCH : null;
                case Race.BUILDING_ARMORY -> general ? ARMORY_RESEARCH : null;
                case Race.BUILDING_QUARTERS -> general ? QUARTERS_RESEARCH : null;
                case Race.BUILDING_TOWER -> general ? TOWER_RESEARCH : null;
                case Race.BUILDING_TOTEM -> general ? TOTEM_RESEARCH : null;
                default -> null;
            };
            if (list == null)
                continue;
            for (DeployType t : list) {
                if (b.getDeployContainer(t) instanceof ResearchContainer rc && !rc.isResearching()
                        && (rc.getUpgrade() != ResearchContainer.FAR_SIGHT || owner.getWorld().getFogOfWar() != null)
                        && !owner.isResearching(rc.getUpgrade()) && rc.canAfford()) {
                    owner.deployUnits(b, t, 1);
                    return;
                }
            }
        }
    }
}
