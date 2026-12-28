package com.oddlabs.tt.landscape;

import com.oddlabs.tt.model.RacesResources;
import com.oddlabs.tt.pathfinder.RegionBuilder;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Under the New Tides rules nothing ashore is out of bounds: people walk up every hill, only the climb slows them, by
 * up
 * to 70 % on the steepest slopes. Buildings still need level ground. The way finders know what a climb costs, so a long
 * way
 * round on the flat beats a short one over the top. The classic rules keep their closed cliffs.
 */
public final class Hills {

    /** The most a climb takes off somebody's speed. */
    public static final float MOST = 0.7f;
    /** Metres up for a metre ahead: from here on it is felt, and here it is as hard as it gets. */
    public static final float FELT = 0.1f;
    public static final float STEEPEST = 1.2f;
    private static final int STEPS = 32;
    private static final float PER_STEP = 16f; // steps for a slope of 1
    /** What a step up costs the way finder on top of its length, by slope; straight and diagonal. */
    private static final int[] straight = new int[STEPS];
    private static final int[] diagonal = new int[STEPS];

    static {
        for (int i = 0; i < STEPS; i++) {
            float slower = 1f / pace(i / PER_STEP) - 1f;
            straight[i] = (int) (RegionBuilder.STRAIGHT * slower + 0.5f);
            diagonal[i] = (int) (RegionBuilder.DIAGONAL * slower + 0.5f);
        }
    }

    /** The share of somebody's speed that is left on this slope (metres up per metre ahead). */
    public static float pace(float slope) {
        if (slope <= FELT) {
            return 1f;
        }
        if (slope >= STEEPEST) {
            return 1f - MOST;
        }
        return 1f - (MOST * (slope - FELT)) / (STEEPEST - FELT);
    }

    /** The share of his speed that somebody here has left, walking this way. */
    public static float pace(HeightMap map, float x, float y, float dir_x, float dir_y) {
        float reach = HeightMap.METERS_PER_UNIT_GRID;
        float rise = map.getNearestHeight(x + dir_x * reach, y + dir_y * reach) - map.getNearestHeight(x, y);
        return pace(rise / reach);
    }

    /** What a step to the neighbouring cell costs the way finder on top of its length. */
    public static int climb(float rise, boolean diagonal_step) {
        if (rise <= 0f) {
            return 0;
        }
        float slope = rise / (diagonal_step ? 2.828427f : 2f);
        int i = Math.min(STEPS - 1, (int) (slope * PER_STEP));
        return diagonal_step ? diagonal[i] : straight[i];
    }

    /**
     * Opens every hill that hangs together with walkable land: the grids that say where people may go, where they may
     * build and which island a place belongs to. Islands that only a cliff kept apart become one. Answers the grid as
     * it was, for whoever looks for easy ground.
     */
    public static List<IslandInfo> open(
            float[][] heights,
            float sea_level,
            boolean[][] access,
            byte[][] build,
            byte[][] water,
            int[][] ids,
            List<IslandInfo> infos
    ) {
        int n = access.length;
        int[] queue = new int[n * n];
        boolean[][] seen = new boolean[n][n];
        Map<Integer, IslandInfo> by_id = new LinkedHashMap<>();
        for (IslandInfo info : infos) {
            by_id.put(info.id(), info);
        }
        List<IslandInfo> islands = new ArrayList<>();
        for (IslandInfo info : infos) {
            int sx = info.startX();
            int sy = info.startY();
            if (seen[sy][sx] || !access[sy][sx]) {
                continue;
            }
            int id = info.id();
            int trees = 0;
            int rocks = 0;
            int iron = 0;
            List<int[]> contour = new ArrayList<>();
            int min_x = sx;
            int max_x = sx;
            int min_y = sy;
            int max_y = sy;
            int head = 0;
            int tail = 0;
            queue[tail++] = sy * n + sx;
            seen[sy][sx] = true;
            while (head < tail) {
                int at = queue[head++];
                int x = at % n;
                int y = at / n;
                int old = ids[y][x];
                if (old != 0) {
                    IslandInfo part = by_id.remove(old);
                    if (part != null) {
                        trees += part.trees();
                        rocks += part.rocks();
                        iron += part.iron();
                        contour.addAll(part.contourPoints());
                    }
                }
                min_x = Math.min(min_x, x);
                max_x = Math.max(max_x, x);
                min_y = Math.min(min_y, y);
                max_y = Math.max(max_y, y);
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int cx = x + dx;
                        int cy = y + dy;
                        if (cx < 1 || cy < 1 || cx >= n - 1 || cy >= n - 1 || seen[cy][cx]) {
                            continue;
                        }
                        if (!access[cy][cx] && (heights[cy][cx] <= sea_level || water[cy][cx] == 2)) {
                            continue;
                        }
                        seen[cy][cx] = true;
                        queue[tail++] = cy * n + cx;
                    }
                }
            }
            for (int i = 0; i < tail; i++) {
                access[queue[i] / n][queue[i] % n] = true;
                ids[queue[i] / n][queue[i] % n] = id;
            }
            IslandInfo whole = new IslandInfo(id, tail, min_x, min_y, max_x, max_y, sx, sy, contour);
            whole.setTrees(trees);
            whole.setRocks(rocks);
            whole.setIron(iron);
            islands.add(whole);
        }
        roomToBuild(access, build);
        return islands;
    }

    /**
     * How big a building fits round every cell (as Landscape.generateBuildMap): the distance to what is closed.
     */
    static void roomToBuild(boolean[][] access, byte[][] build) {
        int n = access.length;
        int most = RacesResources.MAX_BUILDING_SIZE;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                if (!access[y][x]) {
                    build[y][x] = 0;
                    continue;
                }
                int room = 1;
                while (room < most && ringOpen(access, x, y, room)) {
                    room++;
                }
                if (room > build[y][x]) {
                    build[y][x] = (byte) room;
                }
            }
        }
    }

    static boolean ringOpen(boolean[][] access, int x, int y, int r) {
        int n = access.length;
        if (x - r < 0 || y - r < 0 || x + r >= n || y + r >= n) {
            return false;
        }
        for (int i = -r; i <= r; i++) {
            if (!access[y - r][x + i] || !access[y + r][x + i] || !access[y + i][x - r] || !access[y + i][x + r]) {
                return false;
            }
        }
        return true;
    }
}
