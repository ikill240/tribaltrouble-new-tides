package com.oddlabs.tt.resource;

import com.oddlabs.tt.procedural.LandscapeOverride;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Path;

/**
 * A custom map file a multiplayer game needs on every player's computer: what the lobby's map transfer works with
 * (Server/Client "custom map transfer"). Implemented by CustomMapGenerator (this game's own .ttmap maps) and by the
 * 3D map editor's saved maps (mapeditor.SavedMapSource, carried inside an IslandGenerator).
 */
public interface TransferableMap {
    /** The map's file name, for messages and for finding it by name in the shared maps folder. */
    @NonNull
    String getMapFileName();

    /** True if this computer already has a copy identical to the host's. */
    boolean hasLocalCopy();

    /** Host side: the map file, gzip-compressed, ready to send to players who don't have it. */
    byte @NonNull [] readCompressed() throws IOException;

    /** Player side: unpacks, verifies and saves a map received from the host; returns where it was saved. */
    @NonNull
    Path installDownloadedMap(byte @NonNull [] compressed) throws IOException;

    /** The transferable map a game's generator depends on, or null if it builds its island without one. */
    static @Nullable TransferableMap of(@Nullable WorldGenerator generator) {
        if (generator instanceof TransferableMap map)
            return map;
        if (generator instanceof IslandGenerator island) {
            LandscapeOverride.Source source = island.getOverride();
            if (source instanceof TransferableMap map)
                return map;
        }
        return null;
    }
}
