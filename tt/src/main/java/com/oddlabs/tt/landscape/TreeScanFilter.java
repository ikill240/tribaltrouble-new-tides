package com.oddlabs.tt.landscape;

import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.pathfinder.ScanFilter;
import com.oddlabs.tt.pathfinder.UnitGrid;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.List;

/** The standing trees within a radius of a point, for the weather's fires, storms and funnels. */
final class TreeScanFilter implements ScanFilter {
    private final float x;
    private final float y;
    private final float radius;
    private final @NonNull List<@NonNull TreeSupply> result = new ArrayList<>();

    TreeScanFilter(float x, float y, float radius) {
        this.x = x;
        this.y = y;
        this.radius = radius;
    }

    @Override
    public int getMinRadius() {
        return 0;
    }

    @Override
    public int getMaxRadius() {
        return UnitGrid.toGridCoordinate(radius);
    }

    @Override
    public boolean filter(int grid_x, int grid_y, Occupant occ) {
        if (occ instanceof TreeSupply tree && !tree.isDead()) {
            float dx = tree.getPositionX() - x;
            float dy = tree.getPositionY() - y;
            if (dx * dx + dy * dy < radius * radius && !result.contains(tree))
                result.add(tree);
        }
        return false;
    }

    @NonNull
    List<@NonNull TreeSupply> getResult() {
        return result;
    }
}
