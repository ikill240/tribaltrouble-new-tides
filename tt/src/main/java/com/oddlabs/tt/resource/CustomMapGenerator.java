package com.oddlabs.tt.resource;

import com.oddlabs.procedural.AuthoredTerrain;
import com.oddlabs.tt.form.ProgressForm;
import com.oddlabs.tt.global.Globals;
import com.oddlabs.tt.global.Settings;
import com.oddlabs.tt.landscape.HeightMap;
import com.oddlabs.tt.landscape.LandscapeLayers;
import com.oddlabs.tt.procedural.Landscape;
import com.oddlabs.tt.render.Renderer;
import com.oddlabs.tt.render.Texture;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.StandardCopyOption;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.io.Serial;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.time.Duration;
import java.time.Instant;

/**
 * WorldGenerator implementation for hand-authored (painted) maps, used instead of
 * IslandGenerator when the lobby has a custom map loaded. Mirrors IslandGenerator's generate()
 * line-for-line for everything after Landscape construction - that whole tail (colormap sizing,
 * detail texture creation, LandscapeBaker, WorldInfo assembly) only ever calls public getters on
 * the Landscape result; none of it cares whether those getters were populated by noise or by an
 * editor's painted data, so it's identical between the two generators.
 *
 * <p>hills/vegetation_amount/supplies_amount/seed are deliberately not accepted here (unlike
 * IslandGenerator) since Landscape's authored path (loadAuthoredHeight()/loadAuthoredSupplies())
 * bypasses every noise generator those parameters would otherwise feed.
 *
 * <p>IMPORTANT: carries a map_file_path (a plain String), NOT the AuthoredTerrain object itself.
 * WorldGenerator instances are transmitted whole over Server.setWorldGeneratorAndPlayerSlot's RPC
 * channel (ARMIEvent) to every connecting client - including the host's own client, since even
 * singleplayer games route through loopback networking - and that channel encodes each event's
 * size as a short (ARMIEvent.getEventSize()), a hard ~32KB ceiling per event that has nothing to
 * do with any buffer being too small to grow. A painted heightmap is hundreds of KB of raw floats
 * even for a small map, so embedding the whole AuthoredTerrain directly (as an earlier version of
 * this class did) reliably overflows that limit. Sending only the file path keeps this class as
 * small as IslandGenerator's own handful of primitive fields, and each receiving side loads the
 * actual terrain data from disk independently in generate() below.
 *
 * <p>KNOWN LIMITATION: this only works when every participant has the file at the same path -
 * true today for a local/loopback singleplayer game (server and client are the same machine), but
 * NOT for real multiplayer with remote clients, which would need a genuine file-transfer step
 * this class does not implement.
 */
public final class CustomMapGenerator implements WorldGenerator, TransferableMap {
    @Serial
    private static final long serialVersionUID = 3; // bumped again: added map_file_name and map_fingerprint

    private static final int TEXELS_PER_CHUNK = 512;
    private static final int IDEAL_TEXELS_PER_DETAIL = 256;
    private static final float IDEAL_DETAIL_ALPHA = .15f;

    private final @NonNull String map_file_path;
    // Multiplayer: this object is sent to every player, and map_file_path is the HOST's path, which doesn't
    // exist on anyone else's computer (e.g. a Linux host's /home/... path on a Windows client) - that crashed
    // every client at game start. Each machine now finds its own copy by file name (see resolveMapFile()),
    // and the fingerprint (SHA-256 of the host's file) makes sure every player loads exactly the same map;
    // a different file would desync the game. Null only if the host couldn't read its own file.
    private final @NonNull String map_file_name;
    private final @Nullable String map_fingerprint;
    /** Prefix of every map-loading failure message; Main.fail() recognizes it and shows the rest to the player. */
    public static final String LOAD_FAILURE_PREFIX = "Failed to load custom map: ";
    private final int meters_per_world;
    private final Landscape.@NonNull TerrainType terrain;
    private final int grid_units;

    public CustomMapGenerator(@NonNull String map_file_path, int meters_per_world,
            Landscape.@NonNull TerrainType terrain) {
        this.map_file_path = map_file_path;
        // Runs on the host (the machine that picked the map), so its own path is valid here.
        this.map_file_name = new File(map_file_path).getName();
        String fingerprint;
        try {
            fingerprint = fingerprint(Path.of(map_file_path));
        } catch (IOException | InvalidPathException e) {
            fingerprint = null; // generate() reports the real problem when it tries to load
        }
        this.map_fingerprint = fingerprint;
        this.terrain = terrain;
        // meters_per_world/grid_units are DERIVED FROM THE ACTUAL AUTHORED FILE's saved height
        // channel dimensions, NOT the meters_per_world parameter above (which comes from the
        // lobby's separate, independent "map size" pulldown - IslandGenerator's own procedural
        // size setting, entirely unrelated to what size a hand-painted map was actually saved at).
        // A hand-painted map has a fixed, intrinsic size decided at authoring time. Using the
        // lobby's value instead of the file's real size caused every downstream Channel sized
        // from grid_units (trees/rock/iron/palmtrees, in loadAuthoredSupplies()) to silently
        // disagree with the actual height Channel's real size (sized from the file itself),
        // producing IndexOutOfBoundsException the moment an authored resource coordinate fell
        // within the lobby's size but outside the file's real, smaller-or-larger size.
        int authored_grid_size;
        try {
            authored_grid_size = AuthoredTerrain.load(new java.io.File(map_file_path)).getHeightChannel().getWidth();
        } catch (IOException e) {
            // Falls back to the lobby's value rather than letting the constructor itself throw -
            // generate() will hit and report the same load failure properly (as an
            // UncheckedIOException) when it actually needs the file's contents, so this fallback
            // is only ever "wrong" in the narrow window where the file was readable a moment ago
            // and isn't anymore, not a silent, permanent mis-sizing.
            authored_grid_size = meters_per_world / HeightMap.METERS_PER_UNIT_GRID;
        }
        this.meters_per_world = authored_grid_size * HeightMap.METERS_PER_UNIT_GRID;
        this.grid_units = authored_grid_size;
        // Landscape's constructor only knows how to configure itself for meters_per_world values in
        // Landscape.VALID_METERS_PER_WORLD - anything else falls through to a bare
        // `assert false : "illegal meters_per_world"` deep inside it, with no mention of which map
        // caused it, and which is silently a no-op entirely if assertions happen to be disabled
        // (leaving size_multiplier at 0 and corrupting the landscape instead of failing at all).
        // Validate right here instead, immediately after computing the value above, so a map
        // authored/saved at an unsupported resolution fails loudly and clearly - naming the actual
        // file and its real vs. supported sizes - at the moment the map is chosen, rather than
        // wherever generate() happens to be called from.
        if (java.util.Arrays.stream(Landscape.VALID_METERS_PER_WORLD).noneMatch(v -> v == this.meters_per_world)) {
            throw new IllegalArgumentException(
                    "Custom map '" + map_file_path + "' has a height field " + authored_grid_size + "x" + authored_grid_size + " (" + this.meters_per_world + " meters), which isn't one of the supported world sizes " + java.util.Arrays.toString(
                            Landscape.VALID_METERS_PER_WORLD) + ". Resave the map at one of those sizes.");
        }
    }

    private static @NonNull Texture createDetail(@NonNull GLImage detail_image, int base_level) {
        GLImage[] detail_mipmaps = detail_image.buildMipMaps(base_level, Globals.LANDSCAPE_DETAIL_FADEOUT_FACTOR,
                true, false);
        return new Texture(detail_mipmaps, GL11.GL_RGBA8, GL11.GL_LINEAR_MIPMAP_LINEAR,
                GL11.GL_LINEAR, GL11.GL_REPEAT, GL11.GL_REPEAT);
    }

    private static int getTexelsPerGridUnit() {
        return Globals.TEXELS_PER_GRID_UNIT / (int) Math.pow(2,
                Globals.TEXTURE_MIP_SHIFT[Settings.getSettings().graphic_detail]);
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


    /** Folder every player can put shared custom maps in: <game folder>/maps. */
    public static @NonNull Path sharedMapsDir() {
        Path game_dir = Renderer.getLocalInput().getGameDir();
        return (game_dir != null ? game_dir : Path.of("")).resolve("maps");
    }

    // Finds this machine's copy of the map: the host's own path first (the host itself, or players who keep maps
    // in an identical folder), then <game folder>/maps/<file name>. A copy only counts if its fingerprint matches
    // the host's. Failures carry LOAD_FAILURE_PREFIX so Main.fail() shows the player what to do instead of a raw
    // exception.
    private @NonNull File resolveMapFile() {
        Path shared_dir = sharedMapsDir();
        Path host_path = null;
        try {
            host_path = Path.of(map_file_path);
        } catch (InvalidPathException e) {
            // The host's path isn't even valid on this operating system - skip straight to the maps folder.
        }
        Path mismatched = null;
        for (Path candidate : new Path[]{host_path, shared_dir.resolve(map_file_name), shared_dir.resolve(
                alternateFileName())}) { // the name a download is saved under if map_file_name is taken
            if (candidate == null || !Files.isRegularFile(candidate))
                continue;
            if (map_fingerprint == null)
                return candidate.toFile();
            try {
                if (map_fingerprint.equals(fingerprint(candidate)))
                    return candidate.toFile();
            } catch (IOException e) {
                continue;
            }
            mismatched = candidate;
        }
        if (mismatched != null) {
            throw new UncheckedIOException(
                    LOAD_FAILURE_PREFIX + "Your copy of \"" + map_file_name + "\" (" + mismatched + ") is different from the host's. Every player needs the exact same file - copy the host's" + " version into " + shared_dir + " and join again.",
                    new IOException("map fingerprint mismatch"));
        }
        throw new UncheckedIOException(
                LOAD_FAILURE_PREFIX + "This game uses the custom map \"" + map_file_name + "\", which isn't on this computer. Every player needs their own copy - put " + map_file_name + " in " + shared_dir + " and join again.",
                new FileNotFoundException(map_file_name));
    }

    private static @NonNull String fingerprint(@NonNull Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[1 << 16];
            for (int n; (n = in.read(buffer)) > 0;)
                digest.update(buffer, 0, n);
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e); // SHA-256 is always available in the JDK
        }
    }

    @Override
    public @NonNull WorldInfo generate(int num_players, int initial_unit_count, float random_start_pos,
            boolean team_together, int @Nullable [] player_teams) {
        // Loaded fresh on whichever side (server or client) actually calls generate() - see the
        // class-level note on why this isn't received over the network as part of this object.
        // WorldGenerator.generate() has no checked-exception signature to propagate an IOException
        // through, so this wraps it the same way ARMIEvent's own argument-writing code wraps its
        // IOExceptions - as an unchecked exception, matching this codebase's existing convention
        // for that situation rather than inventing a new one.
        AuthoredTerrain authored_terrain;
        try {
            authored_terrain = AuthoredTerrain.load(resolveMapFile());
        } catch (IOException e) {
            throw new UncheckedIOException(
                    LOAD_FAILURE_PREFIX + "Couldn't read the custom map \"" + map_file_name + "\": " + e.getMessage(),
                    e);
        }

        int colormap_size = grid_units * getTexelsPerGridUnit();
        int chunks_per_colormap = colormap_size / TEXELS_PER_CHUNK;

        Instant time_before = Instant.now();
        int base_level = Globals.LANDSCAPE_DETAIL_FADEOUT_BASE_LEVEL;
        int detail_mip_level = IDEAL_TEXELS_PER_DETAIL / Globals.DETAIL_SIZE - 1;
        int detail_prefade_level = Math.max(detail_mip_level - base_level, 0);
        float detail_prefade = IDEAL_DETAIL_ALPHA * (float) Math.pow(Globals.LANDSCAPE_DETAIL_FADEOUT_FACTOR,
                detail_prefade_level);
        base_level -= detail_mip_level;
        base_level = Math.min(base_level, 1);

        // hills/vegetation_amount/supplies_amount/seed are unused (0f/0): authored_terrain drives
        // height and resource placement directly via Landscape's authored branch, bypassing the
        // noise generators those parameters would otherwise feed. archipelago is always false -
        // authored maps don't support the archipelago sub-island noise path.
        Landscape landscape = new Landscape(num_players, meters_per_world, terrain, detail_prefade, 0f, 0f, 0f, 0,
                initial_unit_count, random_start_pos, false, false, authored_terrain, team_together, player_teams);
        Instant time_after = Instant.now();
        IO.println("Custom map loaded in " + Duration.between(time_before, time_after));

        BlendInfo[] blend_infos = landscape.getBlendInfos();
        Texture detail = createDetail(landscape.getDetail(), base_level);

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
                blend_infos, landscape.getGround(), 0);
    }

    // ---------------- automatic multiplayer transfer (see Server/Client "custom map transfer") ----------------

    public @NonNull String getMapFileName() {
        return map_file_name;
    }

    /** True if this computer already has a copy identical to the host's (so nothing needs downloading). */
    public boolean hasLocalCopy() {
        try {
            resolveMapFile();
            return true;
        } catch (UncheckedIOException e) {
            return false;
        }
    }

    /** Host side: the map file, gzip-compressed, ready to be sent to players who don't have it. */
    public byte @NonNull [] readCompressed() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (InputStream in = Files.newInputStream(resolveMapFile().toPath()); OutputStream out = new GZIPOutputStream(
                bytes, 1 << 16)) {
            in.transferTo(out);
        }
        return bytes.toByteArray();
    }

    /**
     * Player side: unpacks a map received from the host, checks it is byte-for-byte the host's file, and saves it in
     * the shared maps folder so resolveMapFile() finds it. Saved under the original name, or under
     * alternateFileName() if a different file already has that name (it's never overwritten).
     */
    public @NonNull Path installDownloadedMap(byte @NonNull [] compressed) throws IOException {
        Path dir = sharedMapsDir();
        Files.createDirectories(dir);
        Path temp = Files.createTempFile(dir, "download-", ".part");
        try {
            try (InputStream in = new GZIPInputStream(new ByteArrayInputStream(compressed),
                    1 << 16); OutputStream out = Files.newOutputStream(temp)) {
                in.transferTo(out);
            }
            if (map_fingerprint != null && !map_fingerprint.equals(fingerprint(temp)))
                throw new IOException("the received map doesn't match the host's file");
            AuthoredTerrain.load(temp.toFile()); // fail now, in the lobby, if it can't be read
            Path target = dir.resolve(map_file_name);
            if (Files.exists(target))
                target = dir.resolve(alternateFileName());
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            return target;
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    // "<name>-<first 8 fingerprint chars>.ttmap": used when a player already has a different map with the same name.
    private @NonNull String alternateFileName() {
        String tag = map_fingerprint != null ? map_fingerprint.substring(0, 8) : "copy";
        int dot = map_file_name.lastIndexOf('.');
        return dot > 0 ? map_file_name.substring(0, dot) + "-" + tag + map_file_name.substring(
                dot) : map_file_name + "-" + tag;
    }
}
