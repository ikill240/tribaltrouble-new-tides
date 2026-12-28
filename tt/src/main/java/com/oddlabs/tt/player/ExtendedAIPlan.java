package com.oddlabs.tt.player;

import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.landscape.TreeSupply;
import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.Action;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.BuildingTemplate;
import com.oddlabs.tt.model.CraftContainer;
import com.oddlabs.tt.model.DeployContainer;
import com.oddlabs.tt.model.DeployType;
import com.oddlabs.tt.model.ExtendedCombat;
import com.oddlabs.tt.model.ExtendedResources;
import com.oddlabs.tt.model.LandBuilding;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.RareDeployContainer;
import com.oddlabs.tt.model.ResearchContainer;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.SupplyContainer;
import com.oddlabs.tt.model.TierContainer;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.UnitTemplate;
import com.oddlabs.tt.model.behaviour.GatherController;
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
    private static final float RARE_TIME = 150f;
    private static final float HALL_TIME = 540f;
    private static final float TIER_TIME = 420f;
    private static final float IRON_TIME = 840f;
    private static final float UNIT_TIME = 600f;
    private static final int SCAN_RADIUS = 45;

    private final @NonNull Player owner;
    private final boolean vikings;
    private final boolean sea; // islands - the AI needs the Dock's Fleet to sail more than one ship
    private final int[] near = new int[ExtendedResources.RARE.length];
    private float time;
    private float next_tick = PERIOD;
    private float next_scan;
    private float next_hall = HALL_TIME;
    private @Nullable LandBuilding hall_site;

    public ExtendedAIPlan(@NonNull Player owner) {
        this.owner = owner;
        this.vikings = ExtendedCombat.isVikings(owner);
        this.sea = owner.getWorld().isArchipelago();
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
        if (armory == null)
            return;
        if (time >= RARE_TIME)
            gatherRare(armory);
        if (time >= next_hall)
            buildHall(armory);
        if (time >= TIER_TIME)
            upgradeBuildings();
        if (time >= UNIT_TIME)
            trainRaceUnits(armory);
        if (time >= FORGE_TIME && hasHall() && time >= next_site[Race.BUILDING_FORGE]) // the Blacksmith
            buildNear(armory, Race.BUILDING_FORGE);
        if (time >= TOTEM_TIME && time >= next_site[Race.BUILDING_TOTEM]) // a war totem / rune stone
            buildNear(armory, Race.BUILDING_TOTEM);
        if (time >= FORGE_TIME)
            arsenal(armory); // craft and train the special weapons' warriors, and the gods
        if (sea && time >= DOCK_TIME && time >= next_site[Race.BUILDING_DOCK]) // without a Dock's Fleet the tribe has one ship
            buildNear(armory, Race.BUILDING_DOCK);
        research();
    }

    // the arsenal and the gods
    private static final float FORGE_TIME = 660f;
    private static final float TOTEM_TIME = 780f;
    private static final float MINOR_GOD_TIME = 900f;
    private static final float MAJOR_GOD_TIME = 1200f;
    private static final float ELITE_TIME = 960f;
    private static final float RUNE_TIME = 1500f;
    private static final float DOCK_TIME = 360f;
    private static final DeployType[] DOCK_RESEARCH = {DeployType.RESEARCH_FLEET, DeployType.RESEARCH_SHIP_HULL, DeployType.RESEARCH_SHIP_OARS};
    private final float[] next_site = new float[Race.NUM_BUILDINGS];
    private final @Nullable LandBuilding[] sites = new LandBuilding[Race.NUM_BUILDINGS];

    private boolean has(int id) {
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof Building b && !b.isDead() && b.getTemplate().getTemplateID() == id)
                return true;
        return false;
    }

    /** Raises one building of a kind by the armory (as the hall), if there is none yet. */
    private void buildNear(@NonNull LandBuilding armory, int id) {
        next_site[id] = time + 30f;
        LandBuilding site = sites[id];
        if (site != null && !site.isDead() && site.isPlaced())
            return;
        if (has(id) && (site == null || site.isDead() || site.isPlaced()))
            return;
        if (!owner.canBuild(id))
            return;
        BuildingTemplate template = owner.getRace().getBuildingTemplate(id);
        UnitGrid grid = owner.getWorld().getUnitGrid();
        if (site == null || site.isDead()) {
            site = null;
            int ax = armory.getGridX(), ay = armory.getGridY();
            search:
            for (int r = 7; r <= 24; r++)
                for (int i = 0; i < 8 * r; i++) {
                    int side = i / (2 * r), d = i % (2 * r);
                    int x = side == 0 ? ax - r + d : side == 1 ? ax + r : side == 2 ? ax + r - d : ax - r;
                    int y = side == 0 ? ay - r : side == 1 ? ay - r + d : side == 2 ? ay + r : ay + r - d;
                    if (x < 4 || y < 4 || x >= grid.getGridSize() - 4 || y >= grid.getGridSize() - 4)
                        continue;
                    if (grid.getRegion(x, y) == null || !LandBuilding.isPlacingLegal(grid, template, x, y))
                        continue;
                    site = (LandBuilding) template.create(owner, x, y);
                    break search;
                }
            sites[id] = site;
            if (site == null)
                return;
        }
        List<Unit> builders = new ArrayList<>();
        for (Selectable<?> s : owner.getUnits().getSet())
            if (builders.size() < 3 && s instanceof Unit u && !u.isDead() && !u.isMounted()
                    && u.getAbilities().hasAbilities(Abilities.BUILD)
                    && u.getPrimaryController() instanceof GatherController<?> g
                    && g.getSupplyType() == TreeSupply.class)
                builders.add(u);
        if (!builders.isEmpty())
            owner.setTarget(builders.toArray(new Selectable<?>[0]), site, Action.DEFAULT, false);
    }

    private int stock(@NonNull LandBuilding armory, @NonNull Class<?> type) {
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
        owner.deployUnits(armory, type, 1);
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
        craft(armory, DeployType.CRAFT_CRYSTAL, 3, com.oddlabs.tt.model.weapon.CrystalWeapon.class);
        craft(armory, DeployType.CRAFT_DIAMOND, time >= MAJOR_GOD_TIME ? 3 : 2,
                com.oddlabs.tt.model.weapon.DiamondWeapon.class);
        if (stock(armory, com.oddlabs.tt.model.weapon.CrystalWeapon.class) > 0)
            train(armory, DeployType.CRYSTAL_WARRIOR);
        if (time >= MINOR_GOD_TIME) // called up at the race hall
            callGod(DeployType.MINOR_GOD);
        if (time >= MAJOR_GOD_TIME)
            callGod(DeployType.MAJOR_GOD);
        if (stock(armory, com.oddlabs.tt.model.weapon.DiamondWeapon.class) > (time >= MAJOR_GOD_TIME ? 2 : 1))
            train(armory, DeployType.DIAMOND_GUARD);
        if (time >= ELITE_TIME) // as many as the limit allows, one kind after the other
            for (DeployType t : new DeployType[]{DeployType.ELITE_1, DeployType.ELITE_2, DeployType.ELITE_3})
                train(armory, t);
    }

    private @Nullable LandBuilding armory() {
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
        return switch (rare) {
            case 0 -> 2; // gold
            case 1 -> 1; // crystal
            case 2 -> vikings ? 0 : 2; // herbs
            case 3 -> vikings ? 2 : 1; // coal
            default -> 1; // diamond
        };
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
            search:
            for (int r = 7; r <= 22; r++)
                for (int i = 0; i < 8 * r; i++) {
                    int side = i / (2 * r), d = i % (2 * r);
                    int x = side == 0 ? ax - r + d : side == 1 ? ax + r : side == 2 ? ax + r - d : ax - r;
                    int y = side == 0 ? ay - r : side == 1 ? ay - r + d : side == 2 ? ay + r : ay + r - d;
                    if (x < 4 || y < 4 || x >= grid.getGridSize() - 4 || y >= grid.getGridSize() - 4)
                        continue;
                    if (grid.getRegion(x, y) == null || !LandBuilding.isPlacingLegal(grid, template, x, y))
                        continue;
                    hall_site = (LandBuilding) template.create(owner, x, y);
                    break search;
                }
            if (hall_site == null)
                return;
        }
        // three peons off the wood (or anything gathering) go and raise it
        List<Unit> builders = new ArrayList<>();
        for (Selectable<?> s : owner.getUnits().getSet())
            if (builders.size() < 3 && s instanceof Unit u && !u.isDead() && !u.isMounted()
                    && u.getAbilities().hasAbilities(Abilities.BUILD)
                    && u.getPrimaryController() instanceof GatherController<?> g
                    && g.getSupplyType() == TreeSupply.class)
                builders.add(u);
        if (!builders.isEmpty())
            owner.setTarget(builders.toArray(new Selectable<?>[0]), hall_site, Action.DEFAULT, false);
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
        if (sc != null && rubber != null && sc.getNumSupplies() == 0 && rubber.getNumSupplies() >= 4
                && spinners < Math.max(2, warriors / 6) && armory.getUnitContainer().getNumSupplies() >= 2
                && !owner.isLocked(com.oddlabs.tt.model.Unlocks.unit(Race.UNIT_SPINNER)))
            owner.deployUnits(armory, DeployType.SPINNER, 1);
        if (race_units >= Math.max(4, warriors / 4))
            return;
        for (DeployType t : new DeployType[]{DeployType.UNIQUE_1, DeployType.UNIQUE_2, DeployType.UNIQUE_3}) {
            if (armory.getDeployContainer(t) instanceof RareDeployContainer c && c.hallReady()
                    && c.getNumSupplies() == 0
                    && c.affordable() > 0 && armory.getUnitContainer().getNumSupplies() >= 2)
                owner.deployUnits(armory, t, 1);
        }
    }

    private static final float GENERAL_RESEARCH_TIME = 480f;
    // what the AI researches, by building, most useful first
    private static final DeployType[] HALL_RESEARCH = {DeployType.RESEARCH_RACE_1, DeployType.RESEARCH_RACE_2, DeployType.RESEARCH_PROSPECTING, DeployType.RESEARCH_FOCUS, DeployType.RESEARCH_ELITE_RANKS, DeployType.RESEARCH_ELITE_TRAINING, DeployType.RESEARCH_FAR_SIGHT};
    private static final DeployType[] SHRINE_RESEARCH = {DeployType.RESEARCH_LORE, DeployType.RESEARCH_ARCANE_POWER, DeployType.RESEARCH_BLESSING, DeployType.RESEARCH_COURAGE_MASTERY};
    private static final DeployType[] ARMORY_RESEARCH = {DeployType.RESEARCH_ARMOR, DeployType.RESEARCH_SMITHING, DeployType.RESEARCH_TOOLS, DeployType.RESEARCH_DRILL, DeployType.RESEARCH_RANGE, DeployType.RESEARCH_SPEED};
    private static final DeployType[] QUARTERS_RESEARCH = {DeployType.RESEARCH_GROWTH, DeployType.RESEARCH_STURDY, DeployType.RESEARCH_VIGOR, DeployType.RESEARCH_BASKETS};
    private static final DeployType[] FORGE_RESEARCH = {DeployType.RESEARCH_CRYSTAL_CRAFT, DeployType.RESEARCH_DIAMOND_CRAFT, DeployType.RESEARCH_CHICKEN_BOUNCE, DeployType.RESEARCH_IRON_TEMPER, DeployType.RESEARCH_ROCK_EDGE, DeployType.RESEARCH_CRYSTAL_FACET, DeployType.RESEARCH_DIAMOND_EDGE};
    private static final DeployType[] TOTEM_RESEARCH = {DeployType.RESEARCH_RUNE_MIGHT, DeployType.RESEARCH_RUNE_REACH, DeployType.RESEARCH_RUNE_WARD};
    private static final DeployType[] TOWER_RESEARCH = {DeployType.RESEARCH_TOWER_ARMOR, DeployType.RESEARCH_VOLLEY, DeployType.RESEARCH_TOWER_RANGE};

    /** The race upgrades at the hall first; later, one other upgrade at a time at the armory, quarters or a tower. */
    private void research() {
        if (sea && owner.getUpgradeLevel(ResearchContainer.FLEET) == 0 && !owner.isResearching(ResearchContainer.FLEET)) // the Fleet first - one ship carries too few
            for (Selectable<?> s : owner.getUnits().getSet())
                if (s instanceof LandBuilding b && !b.isDead() && b.isComplete()
                        && b.getTemplate().getTemplateID() == Race.BUILDING_DOCK
                        && b.getDeployContainer(DeployType.RESEARCH_FLEET) instanceof ResearchContainer rc
                        && rc.canAfford()) {
                            owner.deployUnits(b, DeployType.RESEARCH_FLEET, 1);
                            return;
                        }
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
            DeployType[] list = id == Race.BUILDING_HALL ? HALL_RESEARCH : id == Race.BUILDING_FORGE ? FORGE_RESEARCH : id == Race.BUILDING_DOCK ? (sea ? DOCK_RESEARCH : null) : !general ? null : id == Race.BUILDING_ARMORY ? ARMORY_RESEARCH : id == Race.BUILDING_QUARTERS ? QUARTERS_RESEARCH : id == Race.BUILDING_TOWER ? TOWER_RESEARCH : id == Race.BUILDING_TOTEM ? TOTEM_RESEARCH : null;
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
