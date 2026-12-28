package com.oddlabs.tt.pathfinder;

import org.jspecify.annotations.NonNull;

final class RegionPathFinder extends AStarAlgorithm {
    private final @NonNull Node dst_region;

    public RegionPathFinder(@NonNull UnitGrid unit_grid, @NonNull Node dst_region) {
        super(unit_grid, dst_region.getGridX(), dst_region.getGridY(), false);
        this.dst_region = dst_region;
        // a big map has thousands of regions: with 600 an order right across it found no way and nobody moved
        if (unit_grid.open_country)
            most_nodes = Integer.MAX_VALUE;
    }

    @Override
    public boolean touchNeighbour(Occupant occ) {
        return false;
    }

    @Override
    protected boolean isPathComplete(int dist_squared, Node node) {
        return node == dst_region;
    }
}
