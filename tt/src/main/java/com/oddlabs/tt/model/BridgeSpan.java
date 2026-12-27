package com.oddlabs.tt.model;

import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.pathfinder.Region;
import com.oddlabs.tt.pathfinder.RegionBuilder;
import com.oddlabs.tt.pathfinder.UnitGrid;
import org.jspecify.annotations.NonNull;

/**
 * TT2 bridges (the Dock's Bridge Building upgrade): a bridge is a chain of spans, each 3 x 3 cells of water, placed
 * from one shore to the other like a wall. A span under construction blocks ships but nobody walks on it; finished, its
 * cells become walkable ground (a region of their own, linked to the land and spans around it) - peons walk out on it
 * to build the next span, armies cross, towers may stand on it. Ships cannot sail through a span: they have to destroy
 * it (anyone may attack it). A span that falls drops whatever stands on it into the water. Deterministic: fixed cell
 * order.
 */
public final class BridgeSpan {
    public static final int HALF = 1; // a span is 2 * HALF + 1 cells across
    public static final float SIZE = 5f; // its reach (metres): builders work from the shore or the last span

    private BridgeSpan() {
    }

    public static boolean isBridge(@NonNull Building b) {
        return b.getTemplate() instanceof BuildingTemplate t && t.getType() == BuildingTemplate.TYPE_BRIDGE;
    }

    /** A span may go here: every cell of it water, not a bridge yet, nothing on it (a ship, another span). */
    public static boolean isPlacingLegal(@NonNull UnitGrid grid, int gx, int gy) {
        if (!grid.getHeightMap().getWorld().isExtended())
            return false;
        int size = grid.getGridSize();
        Occupant unreachable = RegionBuilder.unreachable();
        int water = 0;
        for (int dy = -HALF; dy <= HALF; dy++)
            for (int dx = -HALF; dx <= HALF; dx++) {
                int x = gx + dx, y = gy + dy;
                if (x < 1 || y < 1 || x >= size - 1 || y >= size - 1)
                    return false;
                Occupant land = grid.getOccupant(x, y, UnitGrid.LAND), sea = grid.getOccupant(x, y, UnitGrid.SEA);
                if (grid.getRegion(x, y, UnitGrid.LAND) != null) { // the shore end of a span: ground a walker may stand on
                    if (land != null && !(land instanceof Unit))
                        return false;
                    continue;
                }
                if (grid.isBridgeDeck(x, y) || !grid.isWater(x, y)) // (water only: no bridging cliffs)
                    return false;
                if (land != null && land != unreachable || sea != null && sea != unreachable)
                    return false;
                water++;
            }
        return water > 0;
    }

    /** Whether the cell is land a walker can stand on (for the placing tool: a bridge goes from shore to shore). */
    public static boolean isShore(@NonNull UnitGrid grid, int gx, int gy) {
        return gx >= 0 && gy >= 0 && gx < grid.getGridSize() && gy < grid.getGridSize() && !grid.isWater(gx, gy)
                && grid.getRegion(gx, gy) != null;
    }

    /**
     * The spans of a bridge dragged from (x0, y0) to (x1, y1), each {grid x, grid y, 1 if it may go there}: spread
     * evenly over the water between the two shores, at most one cell of water left between two spans or a span and a
     * shore (a finished span bridges that cell itself). Every span is marked illegal unless the drag goes from shore to
     * shore over one stretch of water and every span may go: half a bridge leads nowhere.
     */
    public static int @NonNull [] @NonNull [] layout(@NonNull UnitGrid grid, int x0, int y0, int x1, int y1) {
        int dx = x1 - x0, dy = y1 - y0;
        int n = Math.max(Math.abs(dx), Math.abs(dy));
        if (n == 0)
            return new int[0][];
        int size = grid.getGridSize();
        int[] cx = new int[n + 1], cy = new int[n + 1];
        int first = -1, last = -1;
        boolean ok = isShore(grid, x0, y0) && isShore(grid, x1, y1);
        for (int k = 0; k <= n; k++) {
            cx[k] = Math.round(x0 + dx * (float) k / n);
            cy[k] = Math.round(y0 + dy * (float) k / n);
            if (cx[k] < 0 || cy[k] < 0 || cx[k] >= size || cy[k] >= size) {
                ok = false;
                continue;
            }
            if (!grid.isWater(cx[k], cy[k]) || grid.getRegion(cx[k], cy[k]) != null)
                continue;
            if (last >= 0 && last != k - 1)
                ok = false; // water again after the far shore: two bridges in one drag
            if (first < 0)
                first = k;
            last = k;
        }
        if (first < 0)
            return new int[0][];
        int len = last - first + 1;
        int m = Math.max(1, (len + 2) / 4);
        int slack = len - 3 * m;
        int[][] spans = new int[m][];
        boolean all = ok;
        for (int i = 0; i < m; i++) {
            int k = Math.max(0, Math.min(n, first + 1 + 3 * i + Math.floorDiv((i + 1) * slack, m + 1)));
            boolean legal = isPlacingLegal(grid, cx[k], cy[k]);
            all &= legal;
            spans[i] = new int[]{cx[k], cy[k], legal ? 1 : 0};
        }
        if (!all)
            for (int[] sp : spans)
                sp[2] = 0;
        return spans;
    }

    /**
     * The nearest enemy span a warrior aboard a ship can reach from where it is (nearest, then grid order): a crew
     * with nothing else to fight throws at the bridge in its way.
     */
    public static @org.jspecify.annotations.Nullable Building enemySpanInReach(@NonNull Unit unit) {
        UnitGrid grid = unit.getUnitGrid();
        int size = grid.getGridSize(), ux = unit.getGridX(), uy = unit.getGridY();
        Building best = null;
        int best_d = Integer.MAX_VALUE;
        for (int dy = -SCAN; dy <= SCAN; dy++)
            for (int dx = -SCAN; dx <= SCAN; dx++) {
                int x = ux + dx, y = uy + dy, d = dx * dx + dy * dy;
                if (x < 0 || y < 0 || x >= size || y >= size || d >= best_d)
                    continue;
                if (grid.getOccupant(x, y, UnitGrid.SEA) instanceof LandBuilding b && isBridge(b) && !b.isDead()
                        && unit.getOwner().isEnemy(b.getOwner()) && unit.isCloseEnough(unit.getRange(b), b,
                                UnitGrid.SEA)) {
                    best = b;
                    best_d = d;
                }
            }
        return best;
    }

    private static final int SCAN = 9; // cells around a crewman looked through for a span

    /** Placed (under construction): its water cells are closed to ships. */
    static void occupy(@NonNull LandBuilding span) {
        UnitGrid grid = span.getUnitGrid();
        Occupant unreachable = RegionBuilder.unreachable();
        int mask = 0, i = 0;
        for (int dy = -HALF; dy <= HALF; dy++)
            for (int dx = -HALF; dx <= HALF; dx++, i++) {
                int x = span.getGridX() + dx, y = span.getGridY() + dy;
                Occupant sea = grid.getOccupant(x, y, UnitGrid.SEA);
                if (sea == unreachable)
                    mask |= 1 << i; // (shallows: given back as they were)
                if (sea == null || sea == unreachable)
                    grid.forceOccupant(x, y, span, UnitGrid.SEA);
                if (grid.isWater(x, y))
                    grid.setSpanBlocked(x, y, true);
            }
        span.setBridgeSeaMask(mask);
    }

    /** Gone: ships may sail there again. */
    static void free(@NonNull LandBuilding span) {
        UnitGrid grid = span.getUnitGrid();
        Occupant unreachable = RegionBuilder.unreachable();
        int mask = span.bridgeSeaMask(), i = 0;
        for (int dy = -HALF; dy <= HALF; dy++)
            for (int dx = -HALF; dx <= HALF; dx++, i++) {
                int x = span.getGridX() + dx, y = span.getGridY() + dy;
                if (grid.getOccupant(x, y, UnitGrid.SEA) == span)
                    grid.forceOccupant(x, y, (mask & 1 << i) != 0 ? unreachable : null, UnitGrid.SEA);
                grid.setSpanBlocked(x, y, false);
            }
    }

    /** Finished: its cells become ground, one region linked to every walkable cell around it. */
    static void open(@NonNull LandBuilding span) {
        if (span.bridgeRegion() != null)
            return;
        UnitGrid grid = span.getUnitGrid();
        Occupant unreachable = RegionBuilder.unreachable();
        Region region = new Region();
        region.setPosition(span.getGridX(), span.getGridY());
        for (int dy = -HALF; dy <= HALF; dy++)
            for (int dx = -HALF; dx <= HALF; dx++) {
                int x = span.getGridX() + dx, y = span.getGridY() + dy;
                if (grid.getRegion(x, y, UnitGrid.LAND) != null || !grid.isWater(x, y))
                    continue; // (its shore end is ground already)
                if (grid.getOccupant(x, y, UnitGrid.LAND) == unreachable)
                    grid.forceOccupant(x, y, null, UnitGrid.LAND);
                grid.forceRegion(x, y, region, UnitGrid.LAND);
                grid.setBridgeDeck(x, y, true);
            }
        int size = grid.getGridSize();
        // a cell of water left between it and the shore (or a finished span): bridged too
        for (int dy = -HALF - 1; dy <= HALF + 1; dy++)
            for (int dx = -HALF - 1; dx <= HALF + 1; dx++) {
                if (Math.max(Math.abs(dx), Math.abs(dy)) != HALF + 1)
                    continue;
                int x = span.getGridX() + dx, y = span.getGridY() + dy;
                int bx = x + Integer.signum(Math.abs(dx) == HALF + 1 ? dx : 0), by = y + Integer.signum(Math.abs(
                        dy) == HALF + 1 ? dy : 0);
                if (x < 1 || y < 1 || x >= size - 1 || y >= size - 1 || bx < 0 || by < 0 || bx >= size || by >= size)
                    continue;
                if (!grid.isWater(x, y) || grid.getRegion(x, y, UnitGrid.LAND) != null || grid.isBridgeDeck(x, y))
                    continue;
                Occupant land = grid.getOccupant(x, y, UnitGrid.LAND), sea = grid.getOccupant(x, y, UnitGrid.SEA);
                if (land != null && land != unreachable || sea != null && sea != unreachable)
                    continue; // (a ship, another span still being built)
                Region beyond = grid.getRegion(bx, by, UnitGrid.LAND);
                if (beyond == null || beyond == region)
                    continue;
                if (land == unreachable)
                    grid.forceOccupant(x, y, null, UnitGrid.LAND);
                grid.forceRegion(x, y, region, UnitGrid.LAND);
                grid.setBridgeDeck(x, y, true);
                grid.setSpanBlocked(x, y, true);
            }
        for (int dy = -HALF - 2; dy <= HALF + 2; dy++)
            for (int dx = -HALF - 2; dx <= HALF + 2; dx++) {
                int x = span.getGridX() + dx, y = span.getGridY() + dy;
                if (x < 0 || y < 0 || x >= size || y >= size)
                    continue;
                Region r = grid.getRegion(x, y, UnitGrid.LAND);
                if (r == region)
                    continue;
                // linked to what touches its deck (its own shore cells belong to the land already)
                if (touchesDeck(grid, x, y, region))
                    Region.link(region, r);
            }
        span.setBridgeRegion(region);
    }

    private static boolean touchesDeck(@NonNull UnitGrid grid, int x, int y, @NonNull Region region) {
        int size = grid.getGridSize();
        for (int ny = y - 1; ny <= y + 1; ny++)
            for (int nx = x - 1; nx <= x + 1; nx++)
                if (nx >= 0 && ny >= 0 && nx < size && ny < size && grid.getRegion(nx, ny, UnitGrid.LAND) == region)
                    return true;
        return false;
    }

    /** Fallen: whatever stood on it drowns, its cells are water again. */
    static void close(@NonNull LandBuilding span) {
        Region region = span.bridgeRegion();
        if (region == null)
            return;
        span.setBridgeRegion(null);
        UnitGrid grid = span.getUnitGrid();
        Occupant unreachable = RegionBuilder.unreachable();
        java.util.List<Selectable<?>> drowned = new java.util.ArrayList<>();
        for (int dy = -HALF - 1; dy <= HALF + 1; dy++)
            for (int dx = -HALF - 1; dx <= HALF + 1; dx++) {
                int x = span.getGridX() + dx, y = span.getGridY() + dy;
                if (!grid.isBridgeDeck(x, y) || grid.getRegion(x, y, UnitGrid.LAND) != region)
                    continue;
                Occupant occ = grid.getOccupant(x, y, UnitGrid.LAND);
                if (occ instanceof Selectable<?> s && !s.isDead() && !drowned.contains(s))
                    drowned.add(s);
            }
        for (Selectable<?> s : drowned)
            if (!s.isDead())
                s.hit(100000, 0f, 1f, span.getOwner());
        for (int dy = -HALF - 1; dy <= HALF + 1; dy++)
            for (int dx = -HALF - 1; dx <= HALF + 1; dx++) {
                int x = span.getGridX() + dx, y = span.getGridY() + dy;
                if (!grid.isBridgeDeck(x, y) || grid.getRegion(x, y, UnitGrid.LAND) != region)
                    continue;
                if (grid.getOccupant(x, y, UnitGrid.LAND) == null)
                    grid.forceOccupant(x, y, unreachable, UnitGrid.LAND);
                if (grid.getRegion(x, y, UnitGrid.LAND) == region)
                    grid.forceRegion(x, y, null, UnitGrid.LAND);
                grid.setBridgeDeck(x, y, false);
                if (grid.getOccupant(x, y, UnitGrid.SEA) != span)
                    grid.setSpanBlocked(x, y, false); // (a cell it bridged beyond its own)
            }
        region.unlinkAll();
    }
}
