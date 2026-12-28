package com.oddlabs.tt.model;

import com.oddlabs.tt.landscape.TreeSupply;
import com.oddlabs.tt.model.behaviour.RepairBehaviour;
import com.oddlabs.tt.pathfinder.SeaRoute;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.util.Target;

import java.util.List;

/**
 * The ships on order at a dock. A ship takes the wood and the hammering it always took - a log for every five strokes -
 * but the wood comes out of an armory and the dock's own five shipwrights do the work. The hull lies in the water off
 * the
 * dock while it grows; an enemy can sink it there.
 */
public final class Shipyard extends CraftContainer {

    /** The most docks a tribe may have. */
    public static final int MOST_DOCKS = 3;
    private static final int WRIGHTS = 5;

    public static final int WOOD = RacesResources.SHIP_HIT_POINTS / RepairBehaviour.REPAIRS_PER_SUPPLY;
    private static final float SECONDS = (float) RacesResources.SHIP_HIT_POINTS / WRIGHTS;
    /**
     * A dock stands so near to the water, and to water deep enough for a ship (in cells), and no higher above it.
     */
    public static final int TO_WATER = 4;
    public static final int TO_SEA = 10;
    public static final float HIGHEST = 8f;
    /** A dock's ground is cut down to this above the sea. */
    public static final float PIER = 1.2f;
    private static final int BERTH_REACH = 34;

    private static final int SNAP = 14;
    private static final int[] SHIP_COST = {WOOD};

    /** The hull in the water that is being worked on. */
    private Ship hull;

    /** Strokes not yet struck. */
    private float strokes;

    private float look_again;

    Shipyard(Building dock) {
        super(dock, DeployType.BUILD_SHIP, null, SHIP_COST, SECONDS, false);
    }

    @Override
    public boolean isAvailable() {
        return !building.getOwner().isLocked(Unlocks.building(Race.BUILDING_SHIP));
    }

    @Override
    public int affordable() {
        Player owner = building.getOwner();
        int room = owner.getFleetCap() - owner.countOwn(true) - ordered(owner);
        int n = 0;
        while (n < room && ExtendedResources.findPayer(owner, building, scaled(n + 1)) != null) {
            n++;
        }
        return n;
    }

    /** The ships on order at the tribe's docks whose hulls are not in the water yet. */
    public static int ordered(Player owner) {
        int n = 0;
        for (Selectable<?> s : owner.getUnits().getSet()) {
            Shipyard yard = of(s);
            if (yard != null) {
                n += yard.queued - (yard.hull != null && !yard.hull.isDead() ? 1 : 0);
            }
        }
        return n;
    }

    /** The yard of a finished dock, or null. */
    public static Shipyard of(Selectable s) {
        if (s instanceof LandBuilding b && !b.isDead() && b.isComplete() && isDock(b)) {
            return (Shipyard) b.getDeployContainer(DeployType.BUILD_SHIP);
        }
        return null;
    }

    public static boolean isDock(LandBuilding b) {
        return ((BuildingTemplate) b.getTemplate()).getTemplateID() == Race.BUILDING_DOCK;
    }

    /** Has the tribe a finished dock? */
    public static boolean any(Player owner) {
        for (Selectable<?> s : owner.getUnits().getSet()) {
            if (of(s) != null) {
                return true;
            }
        }
        return false;
    }

    public static int countDocks(Player owner) {
        int n = 0;
        for (Selectable<?> s : owner.getUnits().getSet()) {
            if (s instanceof LandBuilding b && !b.isDead() && isDock(b)) {
                n++;
            }
        }
        return n;
    }

    @Override
    public void orderSupply(int orders) {
        if (orders > 0) {
            for (int i = 0; i < orders && isAvailable() && affordable() > 0; i++) {
                ExtendedResources.pay(ExtendedResources.findPayer(building.getOwner(), building, cost), cost, 1);
                queued++;
                supply_count++;
            }
            num_orders += orders;
        } else if (orders < 0) {
            num_orders += orders;
            for (int i = 0; i < -orders && queued > 0; i++) {
                Building store = ExtendedResources.findPayer(building.getOwner(), building, NOTHING);
                if (store != null) {
                    ExtendedResources.pay(store, cost, -1);
                }
                queued--;
                supply_count--;
                if (queued == 0) {
                    scrap();
                }
            }
        }
    }

    private static final int[] NOTHING = new int[0];

    /** The dock is gone, or the order was taken back: a hull that isn't finished goes under. */
    void scrap() {
        Ship left = hull;
        hull = null;
        strokes = 0;
        if (left != null && !left.isDead() && !left.isComplete()) {
            left.removeDying();
        }
    }

    @Override
    public void deploy(float amount) {
        if (queued <= 0) {
            return;
        }
        if (hull != null && hull.isDead()) {
            hull = null; // sunk on the stocks, and the wood with it
            finished();
            return;
        }
        if (hull == null) {
            look_again -= amount;
            if (look_again > 0) {
                return;
            }
            int[] at = berth(building);
            if (at == null) {
                look_again = 1f; // ships lie everywhere: wait until one leaves
                return;
            }
            hull = (Ship) building.getOwner().getRace().getBuildingTemplate(Race.BUILDING_SHIP).create(
                    building.getOwner(), at[0], at[1]);
            hull.layDown();
            strokes = 0;
        }
        strokes += amount * WRIGHTS;
        int n = (int) strokes;
        if (n > 0) {
            strokes -= n;
            hull.repair(n);
        }
        if (hull.isComplete()) {
            Ship ship = hull;
            hull = null;
            finished();
            Target to = building.getRallyPoint();
            if (building.hasRallyPoint() && to != null && !to.isDead()) {
                ship.setTarget(to, Action.MOVE, false);
            }
        }
    }

    void finished() {
        strokes = 0;
        queued--;
        supply_count--;
    }

    @Override
    public float getBuildProgress() {
        return hull != null && !hull.isDead() ? Math.min(1f,
                (float) hull.getBuildPoints() / hull.getBuildingTemplate().getMaxHitPoints()) : 0f;
    }

    /** The open water nearest to the dock with room for a hull, or null. */
    public static int[] berth(Building dock) {
        UnitGrid grid = dock.getUnitGrid();
        SeaRoute sea = new SeaRoute(grid);
        for (int clear = 3; clear >= 1; clear--) {
            for (int r = 3; r <= BERTH_REACH; r++) {
                int best_d = Integer.MAX_VALUE;
                int[] best = null;
                for (int i = 0; i < 8 * r; i++) {
                    int side = i / (2 * r);
                    int d = i % (2 * r);
                    int dx = side == 0 ? d - r : side == 1 ? r : side == 2 ? r - d : -r;
                    int dy = side == 0 ? -r : side == 1 ? d - r : side == 2 ? r : r - d;
                    int dist = dx * dx + dy * dy;
                    if (dist < best_d && isFree(grid, sea, dock.getGridX() + dx, dock.getGridY() + dy, clear)) {
                        best_d = dist;
                        best = new int[]{dock.getGridX() + dx, dock.getGridY() + dy};
                    }
                }
                if (best != null) {
                    return best;
                }
            }
        }
        return null;
    }

    static boolean isFree(UnitGrid grid, SeaRoute sea, int x, int y, int clear) {
        if (
            !sea.isOpen(x, y) ||
                    !sea.isOpen(x - clear, y) ||
                    !sea.isOpen(x + clear, y) ||
                    !sea.isOpen(x, y - clear) ||
                    !sea.isOpen(x, y + clear)
        ) {
            return false;
        }
        Player[] players = grid.getHeightMap().getWorld().getPlayers();
        for (int p = 0; p < players.length; p++) {
            if (players[p] == null) {
                continue;
            }
            List ships = players[p].getShips();
            for (int i = 0; i < ships.size(); i++) {
                Ship s = (Ship) ships.get(i);
                int dx = s.getGridX() - x;
                int dy = s.getGridY() - y;
                if (!s.isDead() && dx * dx + dy * dy < SeaRoute.BERTH * SeaRoute.BERTH) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Where a dock goes when the player points here: this very place, or the nearest fitting piece of shore. Null:
     * none near.
     */
    public static int[] snap(UnitGrid grid, BuildingTemplate template, int x, int y) {
        if (
            template.getTemplateID() != Race.BUILDING_DOCK || !grid.open_country || template.isPlacingLegal(grid, x, y)
        ) {
            return new int[]{x, y};
        }
        return nearestSite(grid, template, x, y, SNAP, null);
    }

    /** The fitting piece of shore nearest to a place, on the land of the building given; or null. */
    public static int[] nearestSite(
            UnitGrid grid,
            BuildingTemplate template,
            int gx,
            int gy,
            int reach,
            Building home
    ) {
        int size = grid.getGridSize();
        int best_d = Integer.MAX_VALUE;
        int[] best = null;
        for (int r = 1; r <= reach; r++) {
            if (best != null && r * r > best_d) {
                break;
            }
            for (int i = 0; i < 8 * r; i++) {
                int side = i / (2 * r);
                int d = i % (2 * r);
                int dx = side == 0 ? d - r : side == 1 ? r : side == 2 ? r - d : -r;
                int dy = side == 0 ? -r : side == 1 ? d - r : side == 2 ? r : r - d;
                int x = gx + dx;
                int y = gy + dy;
                if (
                    dx * dx + dy * dy >= best_d ||
                            x < 4 ||
                            y < 4 ||
                            x >= size - 4 ||
                            y >= size - 4 ||
                            !grid.isShore(x, y)
                ) {
                    continue;
                }
                if (
                    grid.getRegion(x, y) == null ||
                            (home != null && grid.getIslandId(x, y) != home.getIslandId()) ||
                            !template.isPlacingLegal(grid, x, y)
                ) {
                    continue;
                }
                best_d = dx * dx + dy * dy;
                best = new int[]{x, y};
            }
        }
        return best;
    }

    /** The way from a dock to the open sea, a unit vector. */
    public static float[] seaward(UnitGrid grid, int gx, int gy) {
        float sx = 0;
        float sy = 0;
        int size = grid.getGridSize();
        for (int dy = -TO_SEA; dy <= TO_SEA; dy++) {
            for (int dx = -TO_SEA; dx <= TO_SEA; dx++) {
                int x = gx + dx;
                int y = gy + dy;
                int d = dx * dx + dy * dy;
                if (d > 0 && d <= TO_SEA * TO_SEA && x >= 0 && y >= 0 && x < size && y < size && grid.isWater(x, y)) {
                    sx += (float) dx / d;
                    sy += (float) dy / d;
                }
            }
        }
        float l = (float) java.lang.StrictMath.sqrt(sx * sx + sy * sy);
        return l < 0.001f ? new float[]{1f, 0f} : new float[]{sx / l, sy / l};
    }

    /** Wood that a computer tribe has laid by here for its next ship. */
    private int laid_by;

    /**
     * For the computer tribes, who never have seventy logs lying about: the dock gathers them bit by bit out of the
     * armories and begins when it has them all. Answers whether more hands are needed in the woods.
     */
    public static boolean order(Player owner) {
        Shipyard best = null;
        for (Selectable<?> s : owner.getUnits().getSet()) {
            Shipyard yard = of(s);
            if (
                yard != null &&
                        yard.queued == 0 &&
                        (best == null ||
                                yard.laid_by > best.laid_by ||
                                (yard.laid_by == best.laid_by &&
                                        (yard.building.getGridY() < best.building.getGridY() ||
                                                (yard.building.getGridY() == best.building.getGridY() &&
                                                        yard.building.getGridX() < best.building.getGridX()))))
            ) {
                best = yard;
            }
        }
        if (best == null || !best.isAvailable() || !owner.withinLimits(Race.BUILDING_SHIP)) {
            return false;
        }
        boolean islands = owner.getWorld().isArchipelago(); // (an army that can't leave its island is no use)
        for (Selectable<?> s_2 : owner.getUnits().getSet()) {
            if (s_2 instanceof LandBuilding b && !b.isDead() && b.getAbilities().hasAbilities(Abilities.BUILD_ARMIES)) {
                SupplyContainer wood = b.getSupplyContainer(TreeSupply.class);
                int n = wood == null ? 0 : Math.min(
                        WOOD - best.laid_by,
                        islands ? wood.getNumSupplies() - 4 : (wood.getNumSupplies() + 1) / 2
                );
                if (n > 0) {
                    wood.increaseSupply(-n);
                    best.laid_by += n;
                }
            }
        }
        if (best.laid_by < WOOD) {
            return true;
        }
        best.laid_by = 0;
        best.queued++;
        best.supply_count++;
        return false;
    }
}
