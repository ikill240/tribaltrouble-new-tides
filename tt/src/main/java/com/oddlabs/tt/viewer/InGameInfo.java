package com.oddlabs.tt.viewer;

import com.oddlabs.tt.delegate.GameStatsDelegate;
import com.oddlabs.tt.delegate.InGameMainMenu;
import com.oddlabs.tt.gui.Group;

public interface InGameInfo {
    void addGUI(WorldViewer viewer, InGameMainMenu menu, Group game_infos);

    void addGameOverGUI(WorldViewer viewer, GameStatsDelegate delegate, int header_y, Group buttons);

    void abort(WorldViewer viewer);

    void close(WorldViewer viewer);

    boolean isMultiplayer();

    boolean isRated();

    float getRandomStartPosition();

    // Lets a game mode swap which AI plays a slot when the world is created. Default: unchanged (skirmish,
    // multiplayer, replays). The campaign overrides it to apply the player's chosen enemy AI.
    default int resolveAIDifficulty(int ai_difficulty) {
        return ai_difficulty;
    }

    /** The Easy/Normal/Hard AIs adapt to the player (the campaign's Adaptive choice). */
    default boolean adaptiveAI() {
        return false;
    }

    /** A campaign island (game modes that set up differently there, e.g. Zombies' start). */
    default boolean isCampaign() {
        return false;
    }
}
