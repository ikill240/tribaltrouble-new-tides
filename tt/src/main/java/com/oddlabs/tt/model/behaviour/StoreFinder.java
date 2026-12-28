package com.oddlabs.tt.model.behaviour;

import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.SupplyContainer;
import com.oddlabs.tt.pathfinder.FinderFilter;
import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.pathfinder.PathFinder;
import com.oddlabs.tt.pathfinder.Region;
import com.oddlabs.tt.pathfinder.TargetRegionFinder;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.Player;

/** The nearest building or ship of a tribe that takes a kind of supply, by the way a peon would walk. */
public final class StoreFinder implements FinderFilter {

    final Player owner;
    final Class<?> supply;
    final Building except;
    final boolean with_room;
    final int from_x, from_y;

    StoreFinder(Player owner, Class<?> supply, Building except, boolean with_room, int from_x, int from_y) {
        this.owner = owner;
        this.supply = supply;
        this.except = except;
        this.with_room = with_room;
        this.from_x = from_x;
        this.from_y = from_y;
    }

    boolean accept(Building b) {
        if (
            b.getOwner() != owner || b.isDead() || !b.getAbilities().hasAbilities(Abilities.SUPPLY_CONTAINER)
        ) return false;
        if (except != null && b.getBase() == except.getBase()) return false;
        SupplyContainer c = b.getSupplyContainer(supply);
        return c != null && !(with_room && c.isSupplyFull());
    }

    public Occupant getOccupantFromRegion(Region region, boolean one_region) {
        Building best = null;
        int best_d = Integer.MAX_VALUE;
        for (Building b : region.getObjects(Building.class)) {
            if (!accept(b)) continue;
            int dx = b.getGridX() - from_x,
                    dy = b.getGridY() - from_y,
                    d = dx * dx + dy * dy;
            if (d < best_d) {
                best_d = d;
                best = b;
            }
        }
        return best;
    }

    public Occupant getBest() {
        return null;
    }

    public boolean acceptOccupant(Occupant occ) {
        return occ instanceof Building b && accept(b);
    }

    /** One with room first, a full one if there is no other; null when there is none to walk to. */
    public static Building nearest(Player owner, Class<?> supply, Building except, int grid_x, int grid_y) {
        UnitGrid grid = owner.getWorld().getUnitGrid();
        Region start = grid.getRegion(grid_x, grid_y);
        if (start == null || supply == null) return null;
        for (int pass = 0; pass < 2; pass++) {
            StoreFinder finder = new StoreFinder(owner, supply, except, pass == 0, grid_x, grid_y);
            Region region = PathFinder.findPathRegion(grid, new TargetRegionFinder(grid, finder), start);
            Building b = region != null ? (Building) finder.getOccupantFromRegion(region, true) : null;
            if (b != null) return b.getBase();
        }
        return null;
    }
}
