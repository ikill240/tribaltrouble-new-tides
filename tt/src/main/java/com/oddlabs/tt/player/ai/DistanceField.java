package com.oddlabs.tt.player.ai;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;

/**
 * Walking distances in meters from a source cell to every reachable cell of the unit grid, as computed by
 * {@link MapAnalysis#computeField}. Straight grid steps cost 2 and diagonal steps 3, so the values are close to meters.
 */
final class DistanceField {
    static final int UNREACHABLE = Integer.MAX_VALUE;
    /** UNREACHABLE in the compact (16-bit) form. */
    private static final char FAR = '\uffff';

    private final int size;
    private final int source_x;
    private final int source_y;
    // Only the window the search can reach is stored: a field limited to max_cost meters covers a small square
    // around its sources instead of the whole map (one int per cell of a 2048 map is 16 MB).
    private final int x0;
    private final int y0;
    private final int w;
    private final int h;
    private int @Nullable [] cost;
    private char @Nullable [] compact;

    DistanceField(int size, int source_x, int source_y) {
        this(size, source_x, source_y, 0, 0, size, size);
    }

    DistanceField(int size, int source_x, int source_y, int x0, int y0, int w, int h) {
        this.size = size;
        this.source_x = source_x;
        this.source_y = source_y;
        this.x0 = x0;
        this.y0 = y0;
        this.w = w;
        this.h = h;
        this.cost = new int[w * h];
        Arrays.fill(cost, UNREACHABLE);
    }

    int getSize() {
        return size;
    }

    int getSourceX() {
        return source_x;
    }

    int getSourceY() {
        return source_y;
    }

    /** The window's costs, row by row (computeField fills them). */
    int[] raw() {
        return java.util.Objects.requireNonNull(cost);
    }

    int windowX() {
        return x0;
    }

    int windowY() {
        return y0;
    }

    int windowWidth() {
        return w;
    }

    int windowHeight() {
        return h;
    }

    /**
     * Stores the costs in 16 bits when they all fit (they do on every real map: 65 km of walking), halving the
     * memory of the whole-map fields every Expert AI keeps. Values are unchanged.
     */
    void compact() {
        int[] c = cost;
        if (c == null)
            return;
        for (int v : c)
            if (v != UNREACHABLE && (v < 0 || v >= FAR))
                return;
        char[] small = new char[c.length];
        for (int i = 0; i < c.length; i++)
            small[i] = c[i] == UNREACHABLE ? FAR : (char) c[i];
        compact = small;
        cost = null;
    }

    int get(int x, int y) {
        if (x < 0 || y < 0 || x >= size || y >= size)
            return UNREACHABLE;
        int lx = x - x0;
        int ly = y - y0;
        if (lx < 0 || ly < 0 || lx >= w || ly >= h)
            return UNREACHABLE;
        char[] small = compact;
        if (small != null) {
            char v = small[ly * w + lx];
            return v == FAR ? UNREACHABLE : v;
        }
        return java.util.Objects.requireNonNull(cost)[ly * w + lx];
    }

    boolean reachable(int x, int y) {
        return get(x, y) != UNREACHABLE;
    }

    /**
     * Distance to a blocked cell such as a supply or building: the cheapest of the cells around it.
     */
    int getAround(int x, int y, int radius) {
        int best = get(x, y);
        for (int dy = -radius; dy <= radius; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                if (dx == 0 && dy == 0)
                    continue;
                int c = get(x + dx, y + dy);
                if (c < best)
                    best = c;
            }
        }
        return best;
    }

    /**
     * Follows the steepest descent from (x, y) towards the source for up to max_meters, returning the grid cell
     * reached as {x, y}. Used to walk an army along the real path instead of a straight line.
     */
    int @NonNull [] stepTowardsSource(int x, int y, int max_meters) {
        int cx = x;
        int cy = y;
        int start = get(cx, cy);
        if (start == UNREACHABLE) {
            int[] near = nearestReachable(cx, cy, 12);
            if (near == null)
                return new int[]{x, y};
            cx = near[0];
            cy = near[1];
            start = get(cx, cy);
        }
        int target = Math.max(0, start - max_meters);
        while (get(cx, cy) > target) {
            int best = get(cx, cy);
            int bx = cx;
            int by = cy;
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int c = get(cx + dx, cy + dy);
                    if (c < best) {
                        best = c;
                        bx = cx + dx;
                        by = cy + dy;
                    }
                }
            }
            if (bx == cx && by == cy)
                break;
            cx = bx;
            cy = by;
        }
        return new int[]{cx, cy};
    }

    int @Nullable [] nearestReachable(int x, int y, int max_radius) {
        if (reachable(x, y))
            return new int[]{x, y};
        for (int r = 1; r <= max_radius; r++) {
            int best = UNREACHABLE;
            int[] result = null;
            for (int dy = -r; dy <= r; dy++) {
                for (int dx = -r; dx <= r; dx++) {
                    if (Math.abs(dx) != r && Math.abs(dy) != r)
                        continue;
                    int c = get(x + dx, y + dy);
                    if (c < best) {
                        best = c;
                        result = new int[]{x + dx, y + dy};
                    }
                }
            }
            if (result != null)
                return result;
        }
        return null;
    }
}
