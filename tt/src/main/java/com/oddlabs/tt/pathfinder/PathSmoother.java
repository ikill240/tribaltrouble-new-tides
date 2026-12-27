package com.oddlabs.tt.pathfinder;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * Free-form rule: turns an 8-direction grid path into an any-angle one. From each corner it looks for the farthest
 * later path cell that is reachable along a straight (Bresenham, 8-connected) line over passable cells, and walks
 * that line instead: diagonal and straight steps interleave evenly, so with the Bezier movement the unit heads
 * straight for its goal at any angle instead of the classic "diagonal first, then straight" dog-leg. Endpoints of
 * every segment are cells of the original path, so the goal and the regions passed are the same. Pure integer
 * work, deterministic on every client.
 */
final class PathSmoother {
    private static final int MAX_LOOKAHEAD = 40;
    private static final int MAX_CELLS = 512;
    private static final int[] XS = new int[MAX_CELLS + 1], YS = new int[MAX_CELLS + 1];
    private static final int[] SDX = new int[MAX_CELLS * 2], SDY = new int[MAX_CELLS * 2];

    private PathSmoother() {
    }

    static @Nullable GridPathNode smooth(@NonNull UnitGrid grid, int src_x, int src_y, @Nullable GridPathNode path) {
        if (path == null)
            return null;
        int[] xs = XS; // scratch arrays (the simulation is single-threaded; only written cells are read)
        int[] ys = YS;
        int n = 0;
        xs[0] = src_x;
        ys[0] = src_y;
        GridPathNode node = path;
        while (node != null) {
            if (n >= MAX_CELLS)
                return path; // very long partial path: leave it as it is
            DirectionNode d = node.getDirection();
            xs[n + 1] = xs[n] + d.getDirectionX();
            ys[n + 1] = ys[n] + d.getDirectionY();
            n++;
            node = (GridPathNode) node.getParent();
        }
        if (n < 3)
            return path;
        int[] sdx = SDX;
        int[] sdy = SDY;
        int steps = 0;
        int i = 0;
        while (i < n) {
            int best = i + 1;
            int max_j = Math.min(n, i + MAX_LOOKAHEAD);
            for (int j = max_j; j > i + 1; j--) {
                if (lineClear(grid, xs[i], ys[i], xs[j], ys[j])) {
                    best = j;
                    break;
                }
            }
            if (best == i + 1) {
                // keep the original step
                if (steps >= sdx.length)
                    return path;
                sdx[steps] = xs[i + 1] - xs[i];
                sdy[steps] = ys[i + 1] - ys[i];
                steps++;
            } else {
                int added = lineSteps(xs[i], ys[i], xs[best], ys[best], sdx, sdy, steps);
                if (added < 0)
                    return path;
                steps += added;
            }
            i = best;
        }
        GridPathNode result = null;
        for (int k = steps - 1; k >= 0; k--) {
            DirectionNode dir = GridNode.lookupDirectionNode(sdx[k], sdy[k]);
            if (dir == null)
                return path;
            result = new GridPathNode(result, dir);
        }
        return result;
    }

    private static boolean passable(@NonNull UnitGrid grid, int x, int y) {
        int size = grid.getGridSize();
        if (x < 0 || y < 0 || x >= size || y >= size)
            return false;
        if (grid.getRegion(x, y) == null)
            return false;
        Occupant occ = grid.getOccupant(x, y);
        return occ == null || occ.getPenalty() < Occupant.STATIC;
    }

    /** Walks the 8-connected Bresenham line from (x0, y0) to (x1, y1); diagonal steps must not cut corners. */
    private static boolean lineClear(@NonNull UnitGrid grid, int x0, int y0, int x1, int y1) {
        int dx = Math.abs(x1 - x0), dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;
        int x = x0, y = y0;
        while (x != x1 || y != y1) {
            int e2 = 2 * err;
            int nx = x, ny = y;
            if (e2 > -dy) {
                err -= dy;
                nx += sx;
            }
            if (e2 < dx) {
                err += dx;
                ny += sy;
            }
            if (nx != x && ny != y && (!passable(grid, nx, y) || !passable(grid, x, ny)))
                return false;
            if (!passable(grid, nx, ny))
                return false;
            x = nx;
            y = ny;
        }
        return true;
    }

    private static int lineSteps(int x0, int y0, int x1, int y1, int @NonNull [] sdx, int @NonNull [] sdy, int at) {
        int dx = Math.abs(x1 - x0), dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;
        int x = x0, y = y0;
        int count = 0;
        while (x != x1 || y != y1) {
            int e2 = 2 * err;
            int nx = x, ny = y;
            if (e2 > -dy) {
                err -= dy;
                nx += sx;
            }
            if (e2 < dx) {
                err += dx;
                ny += sy;
            }
            if (at + count >= sdx.length)
                return -1;
            sdx[at + count] = nx - x;
            sdy[at + count] = ny - y;
            count++;
            x = nx;
            y = ny;
        }
        return count;
    }
}
