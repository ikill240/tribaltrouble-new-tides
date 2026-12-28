package com.oddlabs.tt.pathfinder;

import com.oddlabs.tt.model.BridgeSpan;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Ship;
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
        if (!target.isDead() && picked != null && overWater()) {
            if (huntedShip()) {
                int away = Math.max(Math.abs(picked_x - target.getGridX()), Math.abs(picked_y - target.getGridY()));
                if (away > picked_ring + 3) {
                    return false;
                }
            }
            return (picked == region) && (unit_grid.getRegion(picked_x, picked_y) == picked);
        }
        return !target.isDead() && targetRegion() == region;
    }

    @Override
    public @Nullable Region findPathRegion(int src_x, int src_y) {
        if (!target.isDead() && overWater()) {
            return findPathToSite(unit_grid.getRegion(src_x, src_y));
        }
        return target.isDead() ? null : PathFinder.findPathRegion(unit_grid,
                unit_grid.getRegion(src_x, src_y),
                targetRegion());
    }

    // the nearest land to a bridge site may be the far shore, which nobody can walk to yet: then the last
    // span was never begun. This takes the nearest land that there is a way to.
    public Region picked;
    public int picked_x;
    public int picked_y;
    public int picked_ring;

    public boolean overWater() {
        return (target instanceof Building b) && (BridgeSpan.isBridge(b) || huntedShip())
                && unit_grid.getRegion(target.getGridX(), target.getGridY()) == null;
    }

    // a ship that people ashore go for: the land it can be reached from with their throw, or the nearest to it
    public boolean huntedShip() {
        return (target instanceof Ship s) && max_dist > 0f && s.getOwner().getWorld().isExtended();
    }

    public Region findPathToSite(Region from) {
        picked = null;
        if (from == null) {
            return null;
        }
        int size = unit_grid.getGridSize();
        Region tried = null;
        Region tried_2 = null;
        int far = (huntedShip() ? 26 : 4);
        for (int ring = 1; ring <= far; ring++) {
            for (int dy = -ring; dy <= ring; dy++) {
                for (int dx = -ring; dx <= ring; dx++) {
                    int x = target.getGridX() + dx;
                    int y = target.getGridY() + dy;
                    if (Math.max(Math.abs(dx), Math.abs(dy)) != ring || x < 0 || y < 0 || x >= size || y >= size) {
                        continue;
                    }
                    Region n = unit_grid.getRegion(x, y);
                    if (n == null || (n == tried) || (n == tried_2)) {
                        continue;
                    }
                    Region end = PathFinder.findPathRegion(unit_grid, from, n);
                    if (end != null) {
                        picked = n;
                        picked_x = x;
                        picked_y = y;
                        picked_ring = ring;
                        return end;
                    }
                    tried_2 = tried;
                    tried = n;
                }
            }
        }
        return null;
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
