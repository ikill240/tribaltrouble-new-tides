package com.oddlabs.tt.pathfinder;

import com.oddlabs.tt.model.Ship;
import com.oddlabs.tt.player.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A ship's way over the deep water itself, cell by cell, and then pulled straight. The old way went from the middle
 * of one sea region to the next: where a middle lay ashore the regions weren't linked and the ship had no way at all,
 * and on a big map the straightening looked at the whole sea for every leg.
 */
public final class SeaRoute {

    /** So far apart (in cells) ships lie at the end of their trips. */
    public static final int BERTH = 8;
    private static final int LAST = 32767;
    private static final int MOST_AROUND = 24;
    private final UnitGrid grid;
    final byte[][] water;
    private final int size;
    private final int unit; // cells to a step: big maps are looked at in blocks of four
    private final int n;
    int[] around; // ships to keep clear of: x, y ...
    int around_count;
    private static int[] stamp = new int[0];
    private static int[] cost;
    private static int[] parent;
    private static int[] settled;
    private static int search;
    private static final int[][] pocket = new int[LAST + 1][];
    private static final int[] count = new int[LAST + 1];
    private static final int[] DX = new int[]{0, -1, 1, 0, -1, 1, -1, 1};
    private static final int[] DY = new int[]{-1, 0, 0, 1, -1, -1, 1, 1};

    public SeaRoute(UnitGrid grid) {
        super();
        this.grid = grid;
        this.water = grid.getHeightMap().getWaterGrid();
        this.size = grid.getGridSize();
        this.unit = size > 1024 ? 2 : 1;
        this.n = size / unit;
    }

    /** Open sea: every such cell can be reached from every other, unless a bridge is in the way. */
    public boolean isOpen(int x, int y) {
        return (x >= 0 &&
                y >= 0 &&
                x < size &&
                y < size &&
                water[y][x] == 2 &&
                grid.getRegion(x, y, UnitGrid.SEA) != null &&
                !grid.isSpanBlocked(x, y));
    }

    boolean isBlockOpen(int x, int y) {
        if (unit == 1) {
            return isOpen(x, y);
        }
        return (isOpen(2 * x, 2 * y) && isOpen(2 * x + 1, 2 * y) && isOpen(2 * x, 2 * y + 1) && isOpen(2 * x + 1,
                2 * y + 1));
    }

    boolean isClear(int x, int y) {
        for (int i = 0; i < around_count; i += 2) {
            int dx = x * unit - around[i];
            int dy = y * unit - around[i + 1];
            if (dx * dx + dy * dy < 49) {
                return false;
            }
        }
        return true;
    }

    /**
     * The ship's way to the open water nearest to the target, or null when it lies there already.
     *
     * @param avoid_ships also round the ships that lie near by (somebody is in the way)
     */
    public List<ShipTrajectoryPoint> plan(Ship ship, int target_x, int target_y, boolean avoid_ships) {
        around_count = 0;
        int[] goal = berth(ship, target_x, target_y);
        if (goal == null || (goal[0] == ship.getGridX() && goal[1] == ship.getGridY())) {
            return null;
        }
        ship.berth_x = goal[0];
        ship.berth_y = goal[1];
        List<ShipTrajectoryPoint> path = new ArrayList<>();
        path.add(new ShipTrajectoryPoint(ship));
        if (
            !avoid_ships &&
                    isOpen(ship.getGridX(), ship.getGridY()) &&
                    isStraight(ship.getGridX(), ship.getGridY(), goal[0], goal[1])
        ) {
            path.add(new ShipTrajectoryPoint(goal[0], goal[1]));
            return path;
        }
        if (avoid_ships) {
            shipsAround(ship, goal);
        }
        int from = nearestBlock(ship.getGridX(), ship.getGridY());
        int to = nearestBlock(goal[0], goal[1]);
        if (from < 0 || to < 0) {
            return null;
        }
        int end = find(from, to);
        if (end != to && avoid_ships) {
            return null; // no way round: the ship keeps to its course
        }
        // back from the end, pulled straight
        int steps = 1;
        for (int at = end; parent[at] >= 0; at = parent[at]) {
            steps++;
        }
        int[] way = new int[steps];
        for (int at = end, i = steps - 1; i >= 0; i--) {
            way[i] = at;
            at = parent[at];
        }
        int here = 0;
        int last_x = ship.getGridX();
        int last_y = ship.getGridY();
        if (!isOpen(last_x, last_y)) {
            // out of the shallows first
            last_x = cellX(way[0]);
            last_y = cellY(way[0]);
            path.add(new ShipTrajectoryPoint(last_x, last_y));
        }
        while (here < steps - 1) {
            int good = here + 1;
            int reach = 2;
            while (
                here + reach < steps && isStraight(last_x, last_y, cellX(way[here + reach]), cellY(way[here + reach]))
            ) {
                good = here + reach;
                reach *= 2;
            }
            int bad = Math.min(steps, here + reach);
            while (bad - good > 1) {
                int mid = (good + bad) / 2;
                if (isStraight(last_x, last_y, cellX(way[mid]), cellY(way[mid]))) {
                    good = mid;
                } else {
                    bad = mid;
                }
            }
            here = good;
            int x = cellX(way[here]);
            int y = cellY(way[here]);
            if (x != last_x || y != last_y) {
                path.add(new ShipTrajectoryPoint(x, y));
            }
            last_x = x;
            last_y = y;
        }
        if (end == to && (last_x != goal[0] || last_y != goal[1])) {
            if (
                path.size() > 2 &&
                        isStraight(path.get(path.size() - 2).gridX, path.get(path.size() - 2).gridY, goal[0], goal[1])
            ) {
                path.remove(path.size() - 1);
            }
            path.add(new ShipTrajectoryPoint(goal[0], goal[1]));
        }
        return path.size() > 1 ? path : null;
    }

    int cellX(int at) {
        return (at % n) * unit;
    }

    int cellY(int at) {
        return (at / n) * unit;
    }

    /** The open water nearest to the target where no other ship lies or is bound for. */
    int[] berth(Ship ship, int tx, int ty) {
        int[] taken = new int[64];
        int k = 0;
        Player[] players = grid.getHeightMap().getWorld().getPlayers();
        for (int p = 0; p < players.length; p++) {
            if (players[p] == null) {
                continue;
            }
            List<Ship> ships = players[p].getShips();
            for (int i = 0; i < ships.size(); i++) {
                Ship other = ships.get(i);
                if (other == ship || other.isDead()) {
                    continue;
                }
                boolean bound = other.isMoving() && other.berth_x >= 0;
                if (k + 2 > taken.length) {
                    taken = Arrays.copyOf(taken, taken.length * 2);
                }
                taken[k++] = bound ? other.berth_x : other.getGridX();
                taken[k++] = bound ? other.berth_y : other.getGridY();
            }
        }
        int[] any = null;
        int any_ring = 0;
        for (int ring = 0; ring < size; ring++) {
            int[] best = null;
            int best_d = Integer.MAX_VALUE;
            for (int dy = -ring; dy <= ring; dy++) {
                int wide = dy == -ring || dy == ring ? 1 : 2 * ring;
                for (int dx = -ring; dx <= ring; dx += wide) {
                    int x = tx + dx;
                    int y = ty + dy;
                    if (!isOpen(x, y)) {
                        continue;
                    }
                    if (any == null) {
                        any = new int[]{x, y};
                        any_ring = ring;
                    }
                    boolean free = true;
                    for (int i = 0; i < k && free; i += 2) {
                        int ox = x - taken[i];
                        int oy = y - taken[i + 1];
                        free = ox * ox + oy * oy >= BERTH * BERTH;
                    }
                    int d = dx * dx + dy * dy;
                    if (free && d < best_d) {
                        best_d = d;
                        best = new int[]{x, y};
                    }
                }
            }
            if (best != null) {
                return best;
            }
            if (any != null && ring > any_ring + MOST_AROUND) {
                break; // (a full harbour)
            }
        }
        return any;
    }

    void shipsAround(Ship ship, int[] goal) {
        around = new int[32];
        Player[] players = grid.getHeightMap().getWorld().getPlayers();
        for (int p = 0; p < players.length; p++) {
            if (players[p] == null) {
                continue;
            }
            List<Ship> ships = players[p].getShips();
            for (int i = 0; i < ships.size() && around_count < around.length; i++) {
                Ship other = ships.get(i);
                if (other == ship || other.isDead()) {
                    continue;
                }
                int dx = other.getGridX() - ship.getGridX();
                int dy = other.getGridY() - ship.getGridY();
                int gx = other.getGridX() - goal[0];
                int gy = other.getGridY() - goal[1];
                if (dx * dx + dy * dy < 900 && gx * gx + gy * gy >= 49) {
                    around[around_count++] = other.getGridX();
                    around[around_count++] = other.getGridY();
                }
            }
        }
    }

    int nearestBlock(int gx, int gy) {
        int cx = gx / unit;
        int cy = gy / unit;
        for (int ring = 0; ring < 40; ring++) {
            int best = -1;
            int best_d = Integer.MAX_VALUE;
            for (int dy = -ring; dy <= ring; dy++) {
                int wide = dy == -ring || dy == ring ? 1 : 2 * ring;
                for (int dx = -ring; dx <= ring; dx += wide) {
                    int d = dx * dx + dy * dy;
                    if (d < best_d && isBlockOpen(cx + dx, cy + dy)) {
                        best_d = d;
                        best = (cy + dy) * n + cx + dx;
                    }
                }
            }
            if (best >= 0) {
                return best;
            }
        }
        return -1;
    }

    /** Only deep water on the straight line between two cells. */
    public boolean isStraight(int x0, int y0, int x1, int y1) {
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;
        while (true) {
            if (!isOpen(x0, y0) || (around_count > 0 && !isClear(x0 / unit, y0 / unit))) {
                return false;
            }
            if (x0 == x1 && y0 == y1) {
                return true;
            }
            int e2 = 2 * err;
            if (e2 > -dy) {
                err -= dy;
                x0 += sx;
            }
            if (e2 < dx) {
                err += dx;
                y0 += sy;
            }
        }
    }

    int estimate(int dx, int dy) {
        dx = Math.abs(dx);
        dy = Math.abs(dy);
        int far = RegionBuilder.STRAIGHT * Math.abs(dx - dy) + RegionBuilder.DIAGONAL * Math.min(dx, dy);
        return far + far / 4; // (a little greedy: the open sea has many ways that are as good)
    }

    private static void push(int total, int node) {
        int[] p = pocket[total];
        int k = count[total]++;
        if (p == null) {
            pocket[total] = p = new int[16];
        } else if (k == p.length) {
            pocket[total] = p = Arrays.copyOf(p, k * 2);
        }
        p[k] = node;
    }

    /** The way from block to block; ends at the goal or, when a bridge shuts it off, as near to it as can be. */
    int find(int from, int to) {
        if (stamp.length < n * n) {
            stamp = new int[n * n];
            cost = new int[n * n];
            parent = new int[n * n];
            settled = new int[n * n];
            search = 0;
        }
        int now = ++search;
        int tx = to % n;
        int ty = to / n;
        int near = from;
        int near_d = Integer.MAX_VALUE;
        stamp[from] = now;
        cost[from] = 0;
        parent[from] = -1;
        int min = Math.min(LAST, estimate(tx - (from % n), ty - from / n));
        int max = min;
        int open = 1;
        push(min, from);
        while (open > 0) {
            while (count[min] == 0) {
                min++;
            }
            int at = pocket[min][--count[min]];
            open--;
            if (settled[at] == now) {
                continue;
            }
            settled[at] = now;
            if (at == to) {
                near = at;
                break;
            }
            int x = at % n;
            int y = at / n;
            int left = (x - tx) * (x - tx) + (y - ty) * (y - ty);
            if (left < near_d) {
                near_d = left;
                near = at;
            }
            for (int k = 0; k < 8; k++) {
                int nx = x + DX[k];
                int ny = y + DY[k];
                if (nx < 0 || ny < 0 || nx >= n || ny >= n) {
                    continue;
                }
                int next = ny * n + nx;
                if (settled[next] == now) {
                    continue;
                }
                int c = cost[at] + (k < 4 ? RegionBuilder.STRAIGHT : RegionBuilder.DIAGONAL);
                if (
                    stamp[next] == now ? c >= cost[next] : !isBlockOpen(nx, ny) || (around_count > 0 && next != to
                            && !isClear(nx, ny) && isClear(x, y))
                ) {
                    continue;
                }
                stamp[next] = now;
                cost[next] = c;
                parent[next] = at;
                int total = Math.min(LAST, c + estimate(tx - nx, ty - ny));
                push(total, next);
                open++;
                min = Math.min(min, total);
                max = Math.max(max, total);
            }
        }
        for (int i = min; i <= max; i++) {
            count[i] = 0;
        }
        return near;
    }
}
