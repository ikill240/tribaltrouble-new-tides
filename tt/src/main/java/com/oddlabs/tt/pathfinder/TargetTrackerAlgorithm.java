package com.oddlabs.tt.pathfinder;

import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.util.Target;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

public final class TargetTrackerAlgorithm implements TrackerAlgorithm {
    private final UnitGrid unit_grid;
    private final Target target;
    private final float max_dist;

    public TargetTrackerAlgorithm(UnitGrid unit_grid, float max_dist, Target target) {
        this.unit_grid = unit_grid;
        this.max_dist = max_dist;
        this.target = target;
    }

    @Override
    public boolean isDone(int x, int y) {
        return target.isDead() || Selectable.isCloseEnough(unit_grid, max_dist, x, y, target);
    }

    @Override
    public boolean acceptRegion(@NonNull Region region) {
        return !target.isDead() && targetRegion() == region;
    }

    @Override
    public @Nullable Region findPathRegion(int src_x, int src_y) {
        return target.isDead() ? null : PathFinder.findPathRegion(unit_grid,
                unit_grid.getRegion(src_x, src_y),
                targetRegion());
    }

    /**
     * The region to walk for: the target's own cell's. A bridge span stands on water (no region): builders walk for
     * the nearest ground around it instead - the shore, or the deck of the span before it (rings outward, fixed cell
     * order: deterministic).
     */
    private @Nullable Region targetRegion() {
        int tx = target.getGridX(), ty = target.getGridY();
        Region r = unit_grid.getRegion(tx, ty);
        if (r != null || !(target instanceof com.oddlabs.tt.model.Building b)
                || !com.oddlabs.tt.model.BridgeSpan.isBridge(b))
            return r;
        int size = unit_grid.getGridSize();
        for (int ring = 1; ring <= 4; ring++)
            for (int dy = -ring; dy <= ring; dy++)
                for (int dx = -ring; dx <= ring; dx++) {
                    if (Math.max(Math.abs(dx), Math.abs(dy)) != ring)
                        continue;
                    int x = tx + dx, y = ty + dy;
                    if (x < 0 || y < 0 || x >= size || y >= size)
                        continue;
                    Region n = unit_grid.getRegion(x, y);
                    if (n != null)
                        return n;
                }
        return null;
    }

    @Override
    public @Nullable GridPathNode findPathGrid(@NonNull Region target_region, @NonNull Region next_region, int src_x,
            int src_y, boolean allow_secondary_targets) {
        return target.isDead() ? null : PathFinder.findPathGrid(unit_grid, next_region, null,
                src_x, src_y,
                target.getGridX(), target.getGridY(),
                target, max_dist, allow_secondary_targets);
    }
}
