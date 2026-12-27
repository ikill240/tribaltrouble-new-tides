package com.oddlabs.tt.mapeditor;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The map's player start positions, in unit grid cells like the editor's heights: one per player, with an optional
 * team. Saved with the map (MapFile version 4) and handed to the game as AuthoredTerrain starts. A map without any
 * keeps the game's own placement (players spread on a circle), exactly as before.
 * Ported from the 2D editor (common/mapeditor/MapEditor's START tool and Auto-Place Spawns).
 */
final class StartLayer {
    /** team -1 = no team. */
    record Start(int player, int x, int y, int team) {
    }

    private final List<@NonNull Start> starts = new ArrayList<>();
    private final int grid_size;

    /** @param saved {player, x, y, team} entries from a saved map, or null for none */
    StartLayer(int grid_size, @Nullable List<int @NonNull []> saved) {
        this.grid_size = grid_size;
        if (saved != null)
            for (int[] s : saved)
                place(s[0], s[1], s[2], s[3]);
    }

    /** Puts a player's start here, moving it if that player already had one. */
    void place(int player, int x, int y, int team) {
        starts.removeIf(s -> s.player() == player);
        starts.add(new Start(player, Math.clamp(x, 0, grid_size - 1), Math.clamp(y, 0, grid_size - 1), team));
    }

    /** Removes the start nearest (gx, gy) within max_distance cells; false if there was none that close. */
    boolean removeNearest(float gx, float gy, float max_distance) {
        Start nearest = null;
        float best = max_distance * max_distance;
        for (Start s : starts) {
            float dx = s.x() - gx;
            float dy = s.y() - gy;
            float d = dx * dx + dy * dy;
            if (d <= best) {
                best = d;
                nearest = s;
            }
        }
        return nearest != null && starts.remove(nearest);
    }

    /**
     * Replaces every start with count players spread on a circle, the same as the 2D editor's Auto-Place Spawns and
     * the game's own placement: radius 0.35 of the island, starting straight up and going round evenly.
     */
    void autoPlace(int count) {
        starts.clear();
        int center = grid_size / 2;
        float radius = 0.35f * grid_size;
        float angle = 0.5f * (float) Math.PI;
        float step = 2f * (float) Math.PI / count;
        for (int i = 0; i < count; i++) {
            int x = (int) (radius * (float) Math.cos(angle) + center + 0.5f);
            int y = (int) (radius * (float) Math.sin(angle) + center + 0.5f);
            place(i, x, y, -1);
            angle += step;
        }
    }

    @NonNull
    List<@NonNull Start> all() {
        return starts;
    }

    /** In MapFile's form: {player, x, y, team} per start. */
    @NonNull
    List<int @NonNull []> toSaved() {
        List<int[]> saved = new ArrayList<>(starts.size());
        for (Start s : starts)
            saved.add(new int[]{s.player(), s.x(), s.y(), s.team()});
        return saved;
    }
}
