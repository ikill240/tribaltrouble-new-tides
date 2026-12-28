package com.oddlabs.tt.pathfinder;

import com.oddlabs.tt.fog.FogOfWar;
import com.oddlabs.tt.landscape.HeightMap;
import com.oddlabs.tt.model.Shipyard;
import com.oddlabs.tt.util.DebugRender;
import com.oddlabs.tt.util.Target;
import org.joml.Vector4fc;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.List;

public final class UnitGrid {
    private final @NonNull HeightMap heightmap;
    /** New Tides: the way finders count the climb, look as far as the map goes and take the better of two ways. */
    public final boolean open_country;

    public static final int LAND = 0;
    public static final int SEA = 1;
    public static final int NUM_LAYERS = 2;

    static class Layer {
        final @NonNull Region @NonNull [] @NonNull [] regions;
        final @Nullable Occupant @NonNull [] @NonNull [] occupants;

        Layer(int size) {
            occupants = new Occupant[size][size];
            regions = new Region[size][size];
        }
    }

    private final @NonNull Layer[] layers;

    public UnitGrid(@NonNull HeightMap heightmap) {
        this.heightmap = heightmap;
        this.open_country = heightmap.getWorld() != null && heightmap.getWorld().isExtended();
        int unit_grid_size = heightmap.getAccessGrid().length;
        layers = new Layer[2];
        layers[LAND] = new Layer(unit_grid_size);
        layers[SEA] = new Layer(unit_grid_size);
    }

    private boolean filter(@NonNull ScanFilter filter, int x, int y) {
        return filter(filter, x, y, LAND);
    }

    private boolean filter(@NonNull ScanFilter filter, int x, int y, int layer) {
        Occupant[][] occupants = layers[layer].occupants;
        if (x < 0 || y < 0 || x >= occupants.length || y >= occupants.length)
            return false;
        return filter.filter(x, y, FogOfWar.active ? FogOfWar.mask(occupants[y][x]) : occupants[y][x]);
    }

    /**
     * The land nearest to every place (by blocks of two by two cells), for orders to somewhere out at sea: the search
     * for
     * a free place went round and round over the water, and a tribe that dodged a spell there asked for each of its
     * people.
     */
    private int @Nullable [] nearest_land;

    /**
     * Where a dock may stand (New Tides): land close to the water, low, with water near by that is deep enough for
     * ships.
     */
    private boolean @Nullable [] shore;

    public boolean isShore(int x, int y) {
        int n = getGridSize();
        return shore != null && x >= 0 && y >= 0 && x < n && y < n && shore[y * n + x];
    }

    public void findShores() {
        int n = getGridSize();
        byte[][] water = heightmap.getWaterGrid();
        byte[] to_water = cellsTo(water, 1, Shipyard.TO_WATER);
        byte[] to_sea = cellsTo(water, 2, Shipyard.TO_SEA);
        float highest = heightmap.getSeaLevelMeters() + Shipyard.HIGHEST;
        shore = new boolean[n * n];
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int at = y * n + x;
                shore[at] = to_water[at] > 0 && to_sea[at] > 0 && getRegion(x, y) != null && heightmap.getWrappedHeight(
                        x, y) <= highest;
            }
        }
    }

    /** How many cells it is to water of this kind, as far as is asked for; -1 farther off. */
    private static byte[] cellsTo(byte[][] water, int kind, int most) {
        int n = water.length;
        byte[] cells = new byte[n * n];
        int[] queue = new int[n * n];
        int tail = 0;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                boolean wet = water[y][x] >= kind;
                cells[y * n + x] = (byte) (wet ? 0 : -1);
                if (wet) {
                    queue[tail++] = y * n + x;
                }
            }
        }
        for (int head = 0; head < tail; head++) {
            int at = queue[head];
            if (cells[at] >= most) {
                break;
            }
            for (int k = 0; k < 9; k++) {
                int x = at % n + k % 3 - 1;
                int y = at / n + k / 3 - 1;
                if (x >= 0 && y >= 0 && x < n && y < n && cells[y * n + x] < 0) {
                    cells[y * n + x] = (byte) (cells[at] + 1);
                    queue[tail++] = y * n + x;
                }
            }
        }
        return cells;
    }

    public void findNearestLand() {
        int n = getGridSize() / 2;
        nearest_land = new int[n * n];
        int[] queue = new int[n * n];
        int tail = 0;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int found = -1;
                for (int k = 0; k < 4 && found < 0; k++) {
                    if (getRegion(2 * x + (k & 1), 2 * y + (k >> 1)) != null) {
                        found = (2 * y + (k >> 1)) * 2 * n + 2 * x + (k & 1);
                    }
                }
                nearest_land[y * n + x] = found;
                if (found >= 0) {
                    queue[tail++] = y * n + x;
                }
            }
        }
        for (int head = 0; head < tail; head++) {
            int at = queue[head];
            int x = at % n;
            int y = at / n;
            for (int k = 0; k < 4; k++) {
                int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0);
                int ny = y + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (nx >= 0 && ny >= 0 && nx < n && ny < n && nearest_land[ny * n + nx] < 0) {
                    nearest_land[ny * n + nx] = nearest_land[at];
                    queue[tail++] = ny * n + nx;
                }
            }
        }
    }

    public @Nullable Target @NonNull [] findGridTargets(int center_grid_x, int center_grid_y, int num_targets,
            boolean checkerboard_positions_only) {
        return findGridTargets(center_grid_x, center_grid_y, num_targets, checkerboard_positions_only, -1);
    }

    public @Nullable Target @NonNull [] findGridTargets(int center_grid_x, int center_grid_y, int num_targets,
            boolean checkerboard_positions_only, int island) {
        Occupant[][] occupants = layers[LAND].occupants;
        if (nearest_land != null && island == -1 && center_grid_x >= 0 && center_grid_y >= 0
                && center_grid_x < occupants.length && center_grid_y < occupants.length
                && getRegion(center_grid_x, center_grid_y) == null) {
            int shore = nearest_land[center_grid_y / 2 * (occupants.length / 2) + center_grid_x / 2];
            if (shore >= 0) {
                center_grid_x = shore % occupants.length;
                center_grid_y = shore / occupants.length;
            }
        }
        FindTargetsFilter filter = new FindTargetsFilter(this, num_targets, occupants.length,
                checkerboard_positions_only,
                island);
        scan(filter, center_grid_x, center_grid_y, LAND);
        return filter.getTargets();
    }

    public void scan(@NonNull ScanFilter filter, int center_grid_x, int center_grid_y) {
        scan(filter, center_grid_x, center_grid_y, LAND);
    }

    public void scan(@NonNull ScanFilter filter, int center_grid_x, int center_grid_y, int layer) {
        int radius = filter.getMinRadius();
        if (radius == 0) {
            if (filter(filter, center_grid_x, center_grid_y, layer))
                return;
            radius++;
        }
        while (radius <= filter.getMaxRadius()) {
            int x = center_grid_x - radius;
            int x2 = center_grid_x + radius;
            for (int i = 0; i < 2 * radius - 1; i++) {
                int y_i = center_grid_y - radius + 1 + i;
                if (filter(filter, x, y_i, layer))
                    return;
                if (filter(filter, x2, y_i, layer))
                    return;
            }
            int y = center_grid_y - radius;
            int y2 = center_grid_y + radius;
            for (int i = 0; i < 2 * radius + 1; i++) {
                int x_i = center_grid_x - radius + i;
                if (filter(filter, x_i, y, layer))
                    return;
                if (filter(filter, x_i, y2, layer))
                    return;
            }
            radius++;
        }
    }

    public static float coordinateFromGrid(int g) {
        return (g + .5f) * HeightMap.METERS_PER_UNIT_GRID;
    }

    public static int toGridCoordinate(float c) {
        return (int) (c / HeightMap.METERS_PER_UNIT_GRID);
    }

    public int getGridSize() {
        return layers[LAND].occupants.length;
    }

    public Region getRegion(int grid_x, int grid_y) {
        return getRegion(grid_x, grid_y, LAND);
    }

    public Region getRegion(int grid_x, int grid_y, int layer) {
        Region region = layers[layer].regions[grid_y][grid_x];
        return region;
    }

    public void setRegion(int grid_x, int grid_y, Region r) {
        setRegion(grid_x, grid_y, r, LAND);
    }

    public void setRegion(int grid_x, int grid_y, Region r, int layer) {
        assert layers[layer].regions[grid_y][grid_x] == null && !isGridOccupied(grid_x, grid_y, layer);
        layers[layer].regions[grid_y][grid_x] = r;
    }

    public boolean isGridOccupied(int grid_x, int grid_y) {
        return isGridOccupied(grid_x, grid_y, LAND);
    }

    public boolean isGridOccupied(int grid_x, int grid_y, int layer) {
        return layers[layer].occupants[grid_y][grid_x] != null;
    }

    public @Nullable Occupant getOccupant(int grid_x, int grid_y) {
        return getOccupant(grid_x, grid_y, LAND);
    }

    public @Nullable Occupant getOccupant(int grid_x, int grid_y, int layer) {
        Occupant occupant = layers[layer].occupants[grid_y][grid_x];
        return FogOfWar.active ? FogOfWar.mask(occupant) : occupant;
    }

    /** What really stands there on land, whether or not the computer player that is thinking knows of it. */
    public @Nullable Occupant getOccupantRaw(int grid_x, int grid_y) {
        return layers[LAND].occupants[grid_y][grid_x];
    }

    public void occupyGrid(int grid_x, int grid_y, Occupant occupant) {
        occupyGrid(grid_x, grid_y, occupant, LAND);
    }

    public void occupyGrid(int grid_x, int grid_y, Occupant occupant, int layer) {
        Occupant existing = layers[layer].occupants[grid_y][grid_x];
        if (existing != null) {
            throw new IllegalStateException(
                    "Cell (" + grid_x + ", " + grid_y + ") is already occupied by " + existing);
        }
        layers[layer].occupants[grid_y][grid_x] = occupant;
    }

    public final boolean isWater(int grid_x, int grid_y) {
        int max = heightmap.getAccessGrid().length - 1;
        grid_x = Math.max(0, grid_x);
        grid_x = Math.min(max, grid_x);
        grid_y = Math.max(0, grid_y);
        grid_y = Math.min(max, grid_y);
        return heightmap.getWaterGrid()[grid_y][grid_x] != 0;
    }

    public final boolean isDeepWater(int grid_x, int grid_y) {
        return heightmap.getWaterGrid()[grid_y][grid_x] == 2;
    }

    public final boolean isDockable(int grid_x, int grid_y) {
        return heightmap.canDock(grid_x, grid_y);
    }

    public final int getIslandId(int grid_x, int grid_y) {
        return heightmap.getIslandId(grid_x, grid_y);
    }

    public final List<Integer> getIslandIds() {
        return heightmap.getIslandIds();
    }

    public final com.oddlabs.tt.landscape.IslandInfo getIslandInfo(int island_id) {
        return heightmap.getIslandInfo(island_id);
    }

    // Number of tree supplies on the given island.
    public final int getIslandTreeCount(int island_id) {
        return heightmap.getIslandTreeCount(island_id);
    }

    // Number of rock supplies on the given island.
    public final int getIslandRockCount(int island_id) {
        return heightmap.getIslandRockCount(island_id);
    }

    public final int getIslandIronCount(int island_id) {
        return heightmap.getIslandIronCount(island_id);
    }

    public void freeGrid(int grid_x, int grid_y, Occupant occupant) {
        freeGrid(grid_x, grid_y, occupant, LAND);
    }

    public void freeGrid(int grid_x, int grid_y, Occupant occupant, int layer) {
        assert layers[layer].occupants[grid_y][grid_x] == occupant : occupant + " trying to free " + grid_x + " " + grid_y + " where " + layers[layer].occupants[grid_y][grid_x] + " is.";
        layers[layer].occupants[grid_y][grid_x] = null;
    }

    // ---- TT2 bridges (BridgeSpan): water cells a finished bridge has opened to walkers
    private byte @org.jspecify.annotations.Nullable [] @org.jspecify.annotations.Nullable [] bridge_deck;

    private byte @org.jspecify.annotations.Nullable [] @org.jspecify.annotations.Nullable [] span_block;

    /** A bridge span (finished or not) stands over this water: ships cannot pass. */
    public boolean isSpanBlocked(int grid_x, int grid_y) {
        return span_block != null && grid_x >= 0 && grid_y >= 0 && grid_x < span_block.length
                && grid_y < span_block.length
                && span_block[grid_y][grid_x] != 0;
    }

    public void setSpanBlocked(int grid_x, int grid_y, boolean blocked) {
        if (span_block == null) {
            if (!blocked)
                return;
            span_block = new byte[getGridSize()][getGridSize()];
        }
        span_block[grid_y][grid_x] = (byte) (blocked ? 1 : 0);
    }

    /** A finished bridge's deck: walkable ground over water (towers may stand on it). */
    public boolean isBridgeDeck(int grid_x, int grid_y) {
        return bridge_deck != null && grid_x >= 0 && grid_y >= 0 && grid_x < bridge_deck.length
                && grid_y < bridge_deck.length
                && bridge_deck[grid_y][grid_x] != 0;
    }

    public void setBridgeDeck(int grid_x, int grid_y, boolean deck) {
        if (bridge_deck == null) {
            if (!deck)
                return;
            bridge_deck = new byte[getGridSize()][getGridSize()];
        }
        bridge_deck[grid_y][grid_x] = (byte) (deck ? 1 : 0);
    }

    /** Puts an occupant (or none) on a cell regardless of what was there (bridges open and close water cells). */
    public void forceOccupant(int grid_x, int grid_y, @org.jspecify.annotations.Nullable Occupant occupant, int layer) {
        layers[layer].occupants[grid_y][grid_x] = occupant;
    }

    /** Sets a cell's region regardless of what was there (null: none - the cell is water again). */
    public void forceRegion(int grid_x, int grid_y, @org.jspecify.annotations.Nullable Region r, int layer) {
        layers[layer].regions[grid_y][grid_x] = r;
    }

    public void debugRenderRegions(float landscape_x, float landscape_y) {
        int RADIUS = 30;
        int center_x = toGridCoordinate(landscape_x);
        int center_y = toGridCoordinate(landscape_y);
        int start_x = Math.max(0, center_x - RADIUS);
        int end_x = Math.min(layers[LAND].occupants.length - 0, center_x + RADIUS);
        int start_y = Math.max(0, center_y - RADIUS);
        int end_y = Math.min(layers[LAND].occupants.length - 0, center_y + RADIUS);
        Region last_region = null;
        for (int y = start_y; y < end_y; y++) {
            for (int x = start_x; x < end_x; x++) {
                float xf = coordinateFromGrid(x);
                float yf = coordinateFromGrid(y);
                float zf = heightmap.getNearestHeight(xf, yf) + 2f;
                Region region = getRegion(x, y);
                if (region == null) {
                    DebugRender.drawPoint(xf, yf, zf, 3f, 1f, 0f, 0f);
                } else {
                    last_region = region;
                    Vector4fc color = DebugRender.debug_colors[region.hashCode() % DebugRender.debug_colors.length];
                    DebugRender.drawPoint(xf, yf, zf, 3f, color.x(), color.y(), color.z());
                }
            }
        }
        if (last_region != null) {
            last_region.debugRenderConnections(heightmap);
            last_region.debugRenderConnectionsReset();
        }
    }

    private void debugRenderQuad(int x, int y) {
        final float OFFSET = 2f;
        final float RADIUS = .5f;
        int s = HeightMap.METERS_PER_UNIT_GRID;
        float xf = (x + .5f) * s;
        float yf = (y + .5f) * s;
        float z = heightmap.getNearestHeight(xf, yf) + OFFSET;
        DebugRender.drawLine(xf - RADIUS, yf - RADIUS, z, xf + RADIUS, yf + RADIUS, z, 1f, 1f, 0f);
        DebugRender.drawLine(xf + RADIUS, yf - RADIUS, z, xf - RADIUS, yf + RADIUS, z, 1f, 1f, 0f);
    }

    public @NonNull HeightMap getHeightMap() {
        return heightmap;
    }

    public void debugRender(float landscape_x, float landscape_y) {
        int RADIUS = 30;
        int center_x = toGridCoordinate(landscape_x);
        int center_y = toGridCoordinate(landscape_y);
        int start_x = Math.max(0, center_x - RADIUS);
        int end_x = Math.min(layers[LAND].occupants.length - 0, center_x + RADIUS);
        int start_y = Math.max(0, center_y - RADIUS);
        int end_y = Math.min(layers[LAND].occupants.length - 0, center_y + RADIUS);
        for (int y = start_y; y < end_y; y++) {
            for (int x = start_x; x < end_x; x++) {
                if (isGridOccupied(x, y)) {
                    debugRenderQuad(x, y);
                }
            }
        }
    }
}
