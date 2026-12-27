package com.oddlabs.tt.player.ai;

import com.oddlabs.tt.landscape.HeightMap;
import com.oddlabs.tt.landscape.TreeSupply;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.BuildingTemplate;
import com.oddlabs.tt.model.IronSupply;
import com.oddlabs.tt.model.RockSupply;
import com.oddlabs.tt.model.Supply;
import com.oddlabs.tt.pathfinder.Movable;
import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.pathfinder.UnitGrid;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Terrain and resource knowledge of the map: which cells can be walked, walking distance fields, the supplies still
 * standing and quick density lookups used when choosing where to build.
 */
final class MapAnalysis {
    private final @NonNull World world;
    private final @NonNull UnitGrid grid;
    private final @NonNull HeightMap heightmap;
    private final boolean @NonNull [] @NonNull [] access;
    private final int size;

    static final int TREE_BUCKET = 8;
    /** Iron and rock are sparse: bigger buckets. */
    static final int ORE_BUCKET = 32;
    private final int tree_buckets_side;
    private @NonNull Scan scan;

    /**
     * The standing supplies as of one scan: lists in grid order, trees bucketed by 8x8 cells, and a summed-area
     * table of standing trees, (size + 1)^2 entries. Never changed once made, so every Expert AI scanning at the
     * same tick shares one (80 AIs on a 2048 map would otherwise each walk 4 million cells and keep a 16 MB table).
     */
    private static final class Scan {
        final @NonNull SupplyList<@NonNull IronSupply> iron;
        final @NonNull SupplyList<@NonNull RockSupply> rocks;
        final @NonNull SupplyList<@NonNull TreeSupply> trees;
        final int @NonNull [] tree_sums;

        Scan(@NonNull SupplyList<@NonNull IronSupply> iron, @NonNull SupplyList<@NonNull RockSupply> rocks,
                @NonNull SupplyList<@NonNull TreeSupply> trees, int @NonNull [] tree_sums) {
            this.iron = iron;
            this.rocks = rocks;
            this.trees = trees;
            this.tree_sums = tree_sums;
        }
    }

    /**
     * A scan's supplies in grid order, and the same supplies bucketed by 8x8 cells, so searches around a cell look
     * at the buckets nearby instead of every supply of the map.
     */
    static final class SupplyList<T extends Supply> extends ArrayList<T> {
        private final int cell;
        private final int side;
        private final @NonNull List<@NonNull List<T>> buckets;

        /** Buckets of cell x cell grid cells over a map of grid_size cells. */
        SupplyList(int cell, int grid_size) {
            this.cell = cell;
            this.side = (grid_size + cell - 1) / cell;
            this.buckets = new ArrayList<>(side * side);
            for (int i = 0; i < side * side; i++)
                buckets.add(new ArrayList<>());
        }

        void put(@NonNull T supply) {
            add(supply);
            buckets.get((supply.getGridY() / cell) * side + supply.getGridX() / cell).add(supply);
        }

        int side() {
            return side;
        }

        int cell() {
            return cell;
        }

        /** Lower bound, in cells along one axis, from a cell to any cell `ring` buckets (Chebyshev) from its own. */
        int ringDistance(int ring) {
            return Math.max(0, ring * cell - (cell - 1));
        }

        @NonNull
        List<T> bucket(int bx, int by) {
            return buckets.get(by * side + bx);
        }
    }

    /**
     * The supplies of a list that may lie within radius cells of (x, y): for a scan's list, those in the buckets
     * around it (a few farther ones too); any other list as it is. Callers still test the distance themselves.
     */
    static @NonNull List<? extends Supply> near(@NonNull List<? extends Supply> supplies, int x, int y, int radius) {
        if (!(supplies instanceof SupplyList<?> list))
            return supplies;
        int side = list.side();
        int cell = list.cell();
        int bx0 = Math.max(0, (x - radius) / cell);
        int by0 = Math.max(0, (y - radius) / cell);
        int bx1 = Math.min(side - 1, (x + radius) / cell);
        int by1 = Math.min(side - 1, (y + radius) / cell);
        List<Supply> out = new ArrayList<>();
        for (int by = by0; by <= by1; by++)
            for (int bx = bx0; bx <= bx1; bx++)
                out.addAll(list.bucket(bx, by));
        return out;
    }

    // The last scan, for the AIs scanning after it in the same tick. Weak, so a finished game is not kept alive.
    private static @NonNull WeakReference<World> last_world = new WeakReference<>(null);
    private static int last_tick = -1;
    private static @NonNull WeakReference<Scan> last_scan = new WeakReference<>(null);

    MapAnalysis(@NonNull World world) {
        this.world = world;
        this.grid = world.getUnitGrid();
        this.heightmap = world.getHeightMap();
        this.access = heightmap.getAccessGrid();
        this.size = grid.getGridSize();
        this.tree_buckets_side = (size + TREE_BUCKET - 1) / TREE_BUCKET;
        this.scan = scan();
    }

    int getSize() {
        return size;
    }

    @NonNull
    World getWorld() {
        return world;
    }

    @NonNull
    UnitGrid getGrid() {
        return grid;
    }

    List<@NonNull IronSupply> getIron() {
        return scan.iron;
    }

    List<@NonNull RockSupply> getRocks() {
        return scan.rocks;
    }

    List<@NonNull TreeSupply> getTrees() {
        return scan.trees;
    }

    boolean inside(int x, int y) {
        return x >= 0 && y >= 0 && x < size && y < size;
    }

    float height(int x, int y) {
        return heightmap.getHeight(Math.clamp(x, 0, size - 1), Math.clamp(y, 0, size - 1));
    }

    /**
     * Rebuilds the supply lists and the tree density table from the unit grid.
     */
    void scanSupplies() {
        scan = scan();
    }

    /**
     * The supplies standing now. Another AI's scan from this same tick is reused: within a tick supplies can only
     * run out (none appear), so that scan minus the ones emptied since is exactly what walking the grid again gives.
     */
    private @NonNull Scan scan() {
        int tick = world.getTick();
        Scan last = last_scan.get();
        if (last == null || last_world.get() != world || last_tick != tick) {
            last = walkGrid();
        } else if (anyEmptied(last)) {
            last = withoutEmptied(last);
        } else {
            return last;
        }
        last_world = new WeakReference<>(world);
        last_tick = tick;
        last_scan = new WeakReference<>(last);
        return last;
    }

    private @NonNull Scan walkGrid() {
        SupplyList<IronSupply> iron = new SupplyList<>(ORE_BUCKET, size);
        SupplyList<RockSupply> rocks = new SupplyList<>(ORE_BUCKET, size);
        SupplyList<TreeSupply> trees = new SupplyList<>(TREE_BUCKET, size);
        int stride = size + 1;
        int[] sums = new int[stride * stride];
        for (int y = 0; y < size; y++) {
            int row = 0;
            for (int x = 0; x < size; x++) {
                Occupant occ = grid.getOccupant(x, y);
                if (occ instanceof TreeSupply tree) {
                    if (!tree.isEmpty() && tree.getGridX() == x && tree.getGridY() == y) {
                        trees.put(tree);
                        row++;
                    }
                } else if (occ instanceof IronSupply supply) {
                    if (!supply.isEmpty() && supply.getGridX() == x && supply.getGridY() == y)
                        iron.put(supply);
                } else if (occ instanceof RockSupply supply) {
                    if (!supply.isEmpty() && supply.getGridX() == x && supply.getGridY() == y)
                        rocks.put(supply);
                }
                sums[(y + 1) * stride + x + 1] = sums[y * stride + x + 1] + row;
            }
        }
        return new Scan(iron, rocks, trees, sums);
    }

    private static boolean anyEmptied(@NonNull Scan scan) {
        for (TreeSupply t : scan.trees)
            if (t.isEmpty())
                return true;
        for (IronSupply s : scan.iron)
            if (s.isEmpty())
                return true;
        for (RockSupply s : scan.rocks)
            if (s.isEmpty())
                return true;
        return false;
    }

    private @NonNull Scan withoutEmptied(@NonNull Scan from) {
        SupplyList<IronSupply> iron = new SupplyList<>(ORE_BUCKET, size);
        for (IronSupply s : from.iron)
            if (!s.isEmpty())
                iron.put(s);
        SupplyList<RockSupply> rocks = new SupplyList<>(ORE_BUCKET, size);
        for (RockSupply s : from.rocks)
            if (!s.isEmpty())
                rocks.put(s);
        SupplyList<TreeSupply> trees = new SupplyList<>(TREE_BUCKET, size);
        for (TreeSupply t : from.trees)
            if (!t.isEmpty())
                trees.put(t);
        // the same summed-area table as walkGrid: the tree list is in grid order (row by row)
        int stride = size + 1;
        int[] sums = new int[stride * stride];
        int next = 0;
        for (int y = 0; y < size; y++) {
            int row = 0;
            for (int x = 0; x < size; x++) {
                while (next < trees.size() && trees.get(next).getGridY() == y && trees.get(next).getGridX() == x) {
                    row++;
                    next++;
                }
                sums[(y + 1) * stride + x + 1] = sums[y * stride + x + 1] + row;
            }
        }
        return new Scan(iron, rocks, trees, sums);
    }

    /**
     * Meters to the nearest `count` standing trees around a cell, as the crow flies, looking at most `radius` cells
     * away. Trees missing within the radius count as `missing` meters. Returns the average.
     */
    float averageTreeDistance(int x, int y, int count, int radius, float missing) {
        return averageTreeDistance(x, y, count, radius, missing, null);
    }

    /**
     * Like {@link #averageTreeDistance(int, int, int, int, float)}, but with a walking distance field (from anywhere)
     * to tell trees across a cliff: walking between two cells takes at least the difference of their distances from
     * the field's source.
     */
    float averageTreeDistance(int x, int y, int count, int radius, float missing, @Nullable DistanceField field) {
        int site = field != null ? field.getAround(x, y, 1) : DistanceField.UNREACHABLE;
        if (site == DistanceField.UNREACHABLE)
            field = null;
        float[] best = new float[count];
        java.util.Arrays.fill(best, Float.MAX_VALUE);
        int bx0 = Math.max(0, (x - radius) / TREE_BUCKET);
        int by0 = Math.max(0, (y - radius) / TREE_BUCKET);
        int bx1 = Math.min(tree_buckets_side - 1, (x + radius) / TREE_BUCKET);
        int by1 = Math.min(tree_buckets_side - 1, (y + radius) / TREE_BUCKET);
        int r2 = radius * radius;
        if (!inside(x, y)) {
            for (int by = by0; by <= by1; by++)
                for (int bx = bx0; bx <= bx1; bx++)
                    nearestTrees(scan.trees.bucket(bx, by), x, y, r2, field, site, best);
        } else {
            // Bucket rings outwards from the cell's own bucket, stopping once no tree further out could make the
            // list: the same nearest trees, so the same average, as looking at every bucket.
            int cbx = x / TREE_BUCKET;
            int cby = y / TREE_BUCKET;
            int rings = Math.max(Math.max(cbx - bx0, bx1 - cbx), Math.max(cby - by0, by1 - cby));
            List<List<TreeSupply>> ring = new ArrayList<>();
            for (int r = 0; r <= rings; r++) {
                int l = scan.trees.ringDistance(r);
                if ((float) Math.sqrt(l * l) * HeightMap.METERS_PER_UNIT_GRID >= best[count - 1])
                    break;
                ringBuckets(scan.trees, cbx, cby, r, bx0, by0, bx1, by1, ring);
                for (List<TreeSupply> bucket : ring)
                    nearestTrees(bucket, x, y, r2, field, site, best);
            }
        }
        float sum = 0f;
        for (float d : best)
            sum += d == Float.MAX_VALUE ? missing : d;
        return sum / count;
    }

    private static void nearestTrees(@NonNull List<@NonNull TreeSupply> bucket, int x, int y, int r2,
            @Nullable DistanceField field, int site, float @NonNull [] best) {
        int count = best.length;
        for (TreeSupply t : bucket) {
            if (t.isEmpty())
                continue;
            int d2 = dist2(x, y, t.getGridX(), t.getGridY());
            if (d2 > r2)
                continue;
            float d = (float) Math.sqrt(d2) * HeightMap.METERS_PER_UNIT_GRID;
            if (field != null && d < best[count - 1]) {
                int walk = field.getAround(t.getGridX(), t.getGridY(), 1);
                d = walk == DistanceField.UNREACHABLE ? Float.MAX_VALUE : Math.max(d, Math.abs(walk - site));
            }
            if (d < best[count - 1]) {
                int i = count - 1;
                while (i > 0 && best[i - 1] > d) {
                    best[i] = best[i - 1];
                    i--;
                }
                best[i] = d;
            }
        }
    }

    /** The buckets exactly `r` buckets (Chebyshev) from (cbx, cby), inside the given bucket rectangle. */
    static <T extends Supply> void ringBuckets(@NonNull SupplyList<T> list, int cbx, int cby, int r, int bx0, int by0,
            int bx1, int by1, @NonNull List<List<T>> out) {
        out.clear();
        if (r == 0) {
            if (cbx >= bx0 && cbx <= bx1 && cby >= by0 && cby <= by1)
                out.add(list.bucket(cbx, cby));
            return;
        }
        int x0 = Math.max(bx0, cbx - r);
        int x1 = Math.min(bx1, cbx + r);
        for (int side = -1; side <= 1; side += 2) {
            int by = cby + side * r;
            if (by < by0 || by > by1)
                continue;
            for (int bx = x0; bx <= x1; bx++)
                out.add(list.bucket(bx, by));
        }
        int y0 = Math.max(by0, cby - r + 1);
        int y1 = Math.min(by1, cby + r - 1);
        for (int side = -1; side <= 1; side += 2) {
            int bx = cbx + side * r;
            if (bx < bx0 || bx > bx1)
                continue;
            for (int by = y0; by <= y1; by++)
                out.add(list.bucket(bx, by));
        }
    }

    /**
     * Number of trees (as of the last scan) in the square of the given radius around a cell.
     */
    int treesAround(int x, int y, int radius) {
        int stride = size + 1;
        int x0 = Math.clamp(x - radius, 0, size);
        int y0 = Math.clamp(y - radius, 0, size);
        int x1 = Math.clamp(x + radius + 1, 0, size);
        int y1 = Math.clamp(y + radius + 1, 0, size);
        int[] tree_sums = scan.tree_sums;
        return tree_sums[y1 * stride + x1] - tree_sums[y0 * stride + x1] - tree_sums[y1 * stride + x0] + tree_sums[y0 * stride + x0];
    }

    static int countStanding(List<? extends Supply> supplies) {
        int n = 0;
        for (Supply s : supplies)
            if (!s.isEmpty())
                n++;
        return n;
    }

    /**
     * Whether units can walk through the cell. Trees, supplies and buildings block it; units do not.
     */
    boolean passable(int x, int y) {
        return passable(x, y, null);
    }

    /** Units and chickens move out of the way (an idle unit counts as a static occupant, but not for long). */
    private boolean passable(int x, int y, Occupant ignore) {
        if (!inside(x, y) || !access[y][x])
            return false;
        Occupant occ = grid.getOccupant(x, y);
        return occ == null || occ == ignore || occ instanceof Movable || occ.getPenalty() != Occupant.STATIC;
    }

    /** The highest walkable cell within radius of (x, y), or (x, y) itself when nothing is noticeably higher. */
    int @NonNull [] highGround(int x, int y, int radius) {
        int bx = x;
        int by = y;
        float best = height(x, y) + 1f;
        for (int dy = -radius; dy <= radius; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                if (dx * dx + dy * dy > radius * radius || !passable(x + dx, y + dy))
                    continue;
                float h = height(x + dx, y + dy);
                if (h > best) {
                    best = h;
                    bx = x + dx;
                    by = y + dy;
                }
            }
        }
        return new int[]{bx, by};
    }

    boolean canPlace(@NonNull BuildingTemplate template, int x, int y) {
        return inside(x, y) && template.isPlacingLegal(grid, x, y);
    }

    /**
     * Dijkstra over the walkable cells from (sx, sy), stopping at max_cost meters. The source itself may be blocked
     * (a building or supply), in which case the search starts from the cells around it.
     */
    @NonNull
    DistanceField computeField(int sx, int sy, int max_cost) {
        return computeField(new int[]{sx}, new int[]{sy}, max_cost);
    }

    /**
     * Distances to the nearest of several sources, such as every enemy start. A single source may be blocked, as in
     * {@link #computeField(int, int, int)}; several sources must stand on open ground.
     */
    @NonNull
    DistanceField computeField(int @NonNull [] xs, int @NonNull [] ys, int max_cost) {
        // The search never assigns more than max_cost + 3 and every step costs at least 2, so nothing farther than
        // (max_cost + 3) / 2 cells from a source is ever reached: the field only stores that window, and walkability
        // is looked up once per window cell. Same values as searching the whole map.
        int reach = max_cost >= 4 * size ? size : (max_cost + 3) / 2 + 1;
        int wx0 = size;
        int wy0 = size;
        int wx1 = -1;
        int wy1 = -1;
        for (int i = 0; i < xs.length; i++) {
            if (!inside(xs[i], ys[i]))
                continue;
            wx0 = Math.min(wx0, xs[i]);
            wy0 = Math.min(wy0, ys[i]);
            wx1 = Math.max(wx1, xs[i]);
            wy1 = Math.max(wy1, ys[i]);
        }
        if (wx1 < 0)
            return new DistanceField(size, xs[0], ys[0], 0, 0, 0, 0);
        wx0 = Math.max(0, wx0 - reach);
        wy0 = Math.max(0, wy0 - reach);
        wx1 = Math.min(size - 1, wx1 + reach);
        wy1 = Math.min(size - 1, wy1 + reach);
        int w = wx1 - wx0 + 1;
        int h = wy1 - wy0 + 1;
        DistanceField field = new DistanceField(size, xs[0], ys[0], wx0, wy0, w, h);
        int[] cost = field.raw();
        // Dial's algorithm: costs grow in steps of 2 or 3, so four rotating buckets suffice.
        int[][] buckets = new int[4][];
        int[] counts = new int[4];
        for (int i = 0; i < 4; i++)
            buckets[i] = new int[Math.max(256, xs.length)];
        // A building's own footprint may be crossed, so fields can start from the middle of a building.
        Occupant source_occupant = xs.length == 1 && inside(xs[0], ys[0]) ? grid.getOccupant(xs[0], ys[0]) : null;
        if (source_occupant != null && source_occupant.getPenalty() != Occupant.STATIC)
            source_occupant = null;
        boolean[] open = new boolean[w * h];
        for (int ly = 0; ly < h; ly++)
            for (int lx = 0; lx < w; lx++)
                open[ly * w + lx] = passable(wx0 + lx, wy0 + ly, source_occupant);
        for (int i = 0; i < xs.length; i++) {
            if (!inside(xs[i], ys[i]))
                continue;
            int index = (ys[i] - wy0) * w + xs[i] - wx0;
            if (cost[index] == 0)
                continue;
            cost[index] = 0;
            buckets[0][counts[0]++] = index;
        }
        if (counts[0] == 0)
            return field;
        int current = 0;
        int empty_rounds = 0;
        int[] work = new int[256];
        while (empty_rounds < 4) {
            int b = current & 3;
            if (counts[b] == 0) {
                empty_rounds++;
                current++;
                continue;
            }
            empty_rounds = 0;
            if (current > max_cost)
                break;
            int[] bucket = buckets[b];
            // Entries appended to this bucket during the loop belong to later costs (current + 4 or more).
            int n = counts[b];
            counts[b] = 0;
            if (work.length < n)
                work = new int[Math.max(n, work.length * 2)];
            System.arraycopy(bucket, 0, work, 0, n);
            for (int i = 0; i < n; i++) {
                int index = work[i];
                if (cost[index] != current)
                    continue;
                int lx = index % w;
                int ly = index / w;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        if (dx == 0 && dy == 0)
                            continue;
                        int nx = lx + dx;
                        int ny = ly + dy;
                        // outside the window = beyond max_cost + 3, which the search never assigns
                        if (nx < 0 || ny < 0 || nx >= w || ny >= h || !open[ny * w + nx])
                            continue;
                        if (dx != 0 && dy != 0 && (!open[ly * w + nx] || !open[ny * w + lx]))
                            continue;
                        int step = (dx != 0 && dy != 0) ? 3 : 2;
                        int next = current + step;
                        int nindex = ny * w + nx;
                        if (next < cost[nindex]) {
                            cost[nindex] = next;
                            int nb = next & 3;
                            if (counts[nb] == buckets[nb].length) {
                                int[] grown = new int[buckets[nb].length * 2];
                                System.arraycopy(buckets[nb], 0, grown, 0, counts[nb]);
                                buckets[nb] = grown;
                            }
                            buckets[nb][counts[nb]++] = nindex;
                        }
                    }
                }
            }
            current++;
        }
        if (reach == size)
            field.compact(); // whole-map fields are kept for the whole game
        return field;
    }

    static int dist2(int x0, int y0, int x1, int y1) {
        int dx = x1 - x0;
        int dy = y1 - y0;
        return dx * dx + dy * dy;
    }

    /** Euclidean distance in meters between two grid cells. */
    static float meters(int x0, int y0, int x1, int y1) {
        return (float) Math.sqrt(dist2(x0, y0, x1, y1)) * HeightMap.METERS_PER_UNIT_GRID;
    }
}
