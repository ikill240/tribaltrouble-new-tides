package com.oddlabs.tt.mapeditor;

import com.oddlabs.tt.procedural.LandscapeOverride;
import org.jspecify.annotations.NonNull;

import java.io.IOException;
import java.io.Serial;
import java.nio.file.Path;

/**
 * Builds an island from a saved map's heights and resources. Only the file's path travels with the generator, so
 * this works where the client can read the file, as in a single player game on this computer.
 */
final class SavedMapSource implements LandscapeOverride.Source, com.oddlabs.tt.resource.TransferableMap {
    @Serial
    private static final long serialVersionUID = 2; // holds a SharedMapLocator instead of a bare path

    private final com.oddlabs.tt.resource.@NonNull SharedMapLocator map_file;

    SavedMapSource(@NonNull Path path) {
        // Name + fingerprint, so the map is found on every player's computer (multiplayer), not just by the host's
        // path; the class comment below still describes the original, path-only behaviour.
        this.map_file = new com.oddlabs.tt.resource.SharedMapLocator(path);
    }

    @Override
    public @NonNull LandscapeOverride load() throws IOException {
        MapFile map = MapFile.load(map_file.resolve());
        MapFile.Resources resources = map.resources();
        return new LandscapeOverride(map.heights(), resources == null ? null : new LandscapeOverride.Resources(
                resources.of(Resource.TREE), resources.of(Resource.PALM), resources.of(Resource.ROCK),
                resources.of(Resource.IRON)), map.starts());
    }

    @Override
    public @NonNull String getMapFileName() {
        return map_file.getFileName();
    }

    @Override
    public boolean hasLocalCopy() {
        return map_file.hasLocalCopy();
    }

    @Override
    public byte @NonNull [] readCompressed() throws IOException {
        return map_file.readCompressed();
    }

    @Override
    public @NonNull Path installDownloadedMap(byte @NonNull [] compressed) throws IOException {
        return map_file.install(compressed, MapFile::load); // only keep it if the editor can read it
    }
}
