package com.oddlabs.tt.gamemode;

import com.oddlabs.matchmaking.GameModeOption;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.viewer.WorldViewer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * Per-mode rule bundle. Each mode supplies one implementation. Add a method here when a new rule needs to vary by
 * mode; each mode's implementation provides it.
 */
public interface GameModeRules {
    @NonNull
    List<@NonNull GameModeOption> getOptions();

    /**
     * Is this player still in the game? Standard mode: has units OR an active chieftain OR a Quarters. Other modes
     * override (e.g. Protect the Chief: chief is alive).
     */
    boolean isPlayerAlive(@NonNull Player player);

    /**
     * Called once at game start after the {@link WorldViewer} is constructed. Standard mode is a no-op. Other modes
     * register triggers, spawn mode-specific objects, and add HUD elements here.
     */
    void onGameStart(@NonNull WorldViewer viewer);

    /**
     * The simulation half of {@link #onGameStart}: the mode's objects and tickers and the AI players' objective
     * play, without any GUI, so headless AI matches can play the mode. {@code status}, when given, receives the
     * mode's status line (the HUD label's text) as it changes. onGameStart calls this.
     */
    default void onWorldStart(@NonNull World world, @Nullable Consumer<@NonNull String> status) {
    }

    /** A status line for logs and headless runs ("Team 2 leads the Hill - 40s to win"). */
    default @NonNull String describe() {
        return "";
    }
}
