package com.oddlabs.tt.resource;

import com.oddlabs.tt.form.ProgressForm;
import com.oddlabs.tt.global.Globals;
import com.oddlabs.tt.global.Settings;
import com.oddlabs.tt.landscape.HeightMap;
import com.oddlabs.tt.landscape.LandscapeLayers;
import com.oddlabs.tt.procedural.Landscape;
import com.oddlabs.tt.render.Texture;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import java.io.Serial;
import java.time.Duration;
import java.time.Instant;

public final class IslandGenerator implements WorldGenerator {
    @Serial
    private static final long serialVersionUID = 1;

    private static final int TEXELS_PER_CHUNK = 512;
    private static final int IDEAL_TEXELS_PER_DETAIL = 256;
    private static final float IDEAL_DETAIL_ALPHA = .15f;

    private final com.oddlabs.tt.procedural.LandscapeOverride.@org.jspecify.annotations.Nullable Source override;
    private final int meters_per_world;
    private final Landscape.@NonNull TerrainType terrain;
    private final int grid_units;

    private final float hills;
    private final float vegetation_amount;
    private final float supplies_amount;
    private final int seed;
    private final boolean archipelago;
    private final boolean ship_starts;

    public IslandGenerator(int meters_per_world, Landscape.@NonNull TerrainType terrain, float hills,
            float vegetation_amount, float supplies_amount, int seed, boolean archipelago) {
        this(meters_per_world, terrain, hills, vegetation_amount, supplies_amount, seed, archipelago, null);
    }

    // The 3D map editor's saved maps: heights and/or resources to build the island with (see MapSettings).
    // What the map didn't edit is generated from the other parameters as usual.
    public IslandGenerator(int meters_per_world, Landscape.@NonNull TerrainType terrain, float hills,
            float vegetation_amount, float supplies_amount, int seed, boolean archipelago,
            com.oddlabs.tt.procedural.LandscapeOverride.@org.jspecify.annotations.Nullable Source override) {
        this(meters_per_world, terrain, hills, vegetation_amount, supplies_amount, seed, archipelago, archipelago, override);
    }

    private IslandGenerator(int meters_per_world, Landscape.@NonNull TerrainType terrain, float hills,
            float vegetation_amount, float supplies_amount, int seed, boolean archipelago, boolean ship_starts,
            com.oddlabs.tt.procedural.LandscapeOverride.@org.jspecify.annotations.Nullable Source override) {
        this.override = override;
        this.hills = hills;
        this.vegetation_amount = vegetation_amount;
        this.supplies_amount = supplies_amount;
        this.seed = seed;
        this.archipelago = archipelago;
        this.ship_starts = ship_starts;
        this.grid_units = meters_per_world / HeightMap.METERS_PER_UNIT_GRID;
        this.meters_per_world = meters_per_world;
        this.terrain = terrain;
    }

    /** The same island; in an archipelago the tribes start aboard their ships, or ashore on islands of their own. */
    public @NonNull IslandGenerator withShipStarts(boolean aboard) {
        return new IslandGenerator(meters_per_world, terrain, hills, vegetation_amount, supplies_amount, seed,
                archipelago,
                archipelago && aboard, override);
    }

    private static @NonNull Texture createDetail(@NonNull GLImage detail_image, int base_level) {
        GLImage[] detail_mipmaps = detail_image.buildMipMaps(base_level, Globals.LANDSCAPE_DETAIL_FADEOUT_FACTOR, true,
                false);
        return new Texture(detail_mipmaps, GL11.GL_RGBA8, GL11.GL_LINEAR_MIPMAP_LINEAR,
                GL11.GL_LINEAR, GL11.GL_REPEAT, GL11.GL_REPEAT);
    }

    private static int getTexelsPerGridUnit() {
        int texels_per_grid_unit = Globals.TEXELS_PER_GRID_UNIT / (int) Math.pow(2,
                Globals.TEXTURE_MIP_SHIFT[Settings.getSettings().graphic_detail]);
        return texels_per_grid_unit;
    }

    @Override
    public Landscape.@NonNull TerrainType getTerrainType() {
        return terrain;
    }

    @Override
    public int getMetersPerWorld() {
        return meters_per_world;
    }

    @Override
    public @NonNull FogInfo getFogInfo() {
        return Landscape.getFogInfo(terrain, meters_per_world);
    }

    @Override
    public @NonNull WorldInfo generate(int num_players, int initial_unit_count, float random_start_pos,
            boolean team_together, int @Nullable [] player_teams) {
        int colormap_size = grid_units * getTexelsPerGridUnit();
        int chunks_per_colormap = colormap_size / TEXELS_PER_CHUNK;

        // Build landscape
        Instant time_before = Instant.now();
        int base_level = Globals.LANDSCAPE_DETAIL_FADEOUT_BASE_LEVEL;
        int detail_mip_level = IDEAL_TEXELS_PER_DETAIL / Globals.DETAIL_SIZE - 1;
        int detail_prefade_level = Math.max(detail_mip_level - base_level, 0);
        float detail_prefade = IDEAL_DETAIL_ALPHA * (float) Math.pow(Globals.LANDSCAPE_DETAIL_FADEOUT_FACTOR,
                detail_prefade_level);
        base_level -= detail_mip_level;
        base_level = Math.min(base_level, 1);
        Landscape landscape = new Landscape(num_players, meters_per_world, terrain, detail_prefade, hills,
                vegetation_amount, supplies_amount, seed, initial_unit_count, random_start_pos, archipelago,
                ship_starts,
                loadOverride(), team_together, player_teams); // null (no editor map) is the procedural path, unchanged
        Instant time_after = Instant.now();
        IO.println("Landscape created in " + Duration.between(time_before, time_after));
        BlendInfo[] blend_infos = landscape.getBlendInfos();
        Texture detail = createDetail(landscape.getDetail(), base_level);
        // int alpha_size = grid_units;
        // Texture[][] chunk_maps = blendTextures(chunks_per_colormap, blend_infos, alpha_size, Globals.STRUCTURE_SIZE, colormap_size/alpha_size);

        var layers = new LandscapeLayers(blend_infos, landscape.getTerrainShadows(), landscape.getSupplyShadows());

        ProgressForm.progress();
        return new WorldInfo(meters_per_world, landscape.getSeaLevelMeters(),
                colormap_size, chunks_per_colormap, null, layers, detail,
                landscape.getHeight(),
                landscape.getTrees(), landscape.getPalmtrees(), landscape.getRock(), landscape.getIron(),
                landscape.getPlants(),
                landscape.getAccessGrid(), landscape.getDockGrid(), landscape.getWaterGrid(),
                landscape.getBuildGrid(), landscape.getIslandIds(), landscape.getIslandInfos(),
                landscape.getStartingLocations(),
                blend_infos, landscape.getGround(), seed);
    }

    // Converts the editor's saved map (meters, [y][x]) into this game's AuthoredTerrain, so it's built by the same
    // code as every other custom map. Same conversion as the editor's own Landscape: meters / height_scale; the
    // border is forced to sea floor by loadAuthoredHeight().
    /** The editor map this island is built from, or null; the lobby's map transfer looks through it. */
    public com.oddlabs.tt.procedural.LandscapeOverride.@org.jspecify.annotations.Nullable Source getOverride() {
        return override;
    }

    private com.oddlabs.procedural.@org.jspecify.annotations.Nullable AuthoredTerrain loadOverride() {
        if (override == null)
            return null;
        com.oddlabs.tt.procedural.LandscapeOverride map;
        try {
            map = override.load();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(
                    com.oddlabs.tt.resource.CustomMapGenerator.LOAD_FAILURE_PREFIX + "Couldn't read the editor map: " + e.getMessage(),
                    e);
        }
        com.oddlabs.procedural.Channel height = null;
        if (map.heights() != null) {
            float scale = com.oddlabs.tt.procedural.Landscape.heightScaleFor(meters_per_world);
            float[][] meters = map.heights();
            height = new com.oddlabs.procedural.Channel(meters[0].length, meters.length);
            float[][] pixels = height.getPixels();
            for (int y = 0; y < meters.length; y++)
                for (int x = 0; x < meters[y].length; x++)
                    pixels[y][x] = meters[y][x] / scale;
        }
        var resources = map.resources();
        var terrain_map = new com.oddlabs.procedural.AuthoredTerrain(height, resources != null);
        if (resources != null) {
            for (int[] p : resources.trees())
                terrain_map.addResource(com.oddlabs.procedural.AuthoredTerrain.ResourceType.TREE, p[0], p[1]);
            for (int[] p : resources.palm_trees())
                terrain_map.addResource(com.oddlabs.procedural.AuthoredTerrain.ResourceType.PALM_TREE, p[0], p[1]);
            for (int[] p : resources.rocks())
                terrain_map.addResource(com.oddlabs.procedural.AuthoredTerrain.ResourceType.ROCK, p[0], p[1]);
            for (int[] p : resources.iron())
                terrain_map.addResource(com.oddlabs.procedural.AuthoredTerrain.ResourceType.IRON, p[0], p[1]);
        }
        if (map.starts() != null)
            for (int[] start : map.starts())
                terrain_map.addStart(start[0], start[1], start[2], start[3]);
        return terrain_map;
    }
}
