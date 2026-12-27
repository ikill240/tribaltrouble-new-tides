package com.oddlabs.tt.viewer;

// Lets the local player close their own slot in a singleplayer-with-AI game and spectate it
// instead of playing. WorldViewer identifies a spectator session purely
// by `ingame_info instanceof SpectatorInGameInfo` (see its own constructor), so extending that
// class is what actually makes spectating take effect - the alternative of implementing
// InGameInfo directly wouldn't satisfy that check. SpectatorInGameInfo itself hardcodes
// isMultiplayer() to true, which is correct for its own original purpose (joining a real online
// match as a spectator), but wrong here - this is still a local, no-network singleplayer session,
// and reporting it as multiplayer would misclassify it for anything that branches on that (the
// stats/game-over UI, PeerHub construction, etc.). Overriding isMultiplayer() back to false is
// the one behavior this subclass needs to change.
public final class SinglePlayerSpectatorInGameInfo extends SpectatorInGameInfo {

    public SinglePlayerSpectatorInGameInfo(float random_start_position) {
        super(random_start_position);
    }

    @Override
    public boolean isMultiplayer() {
        return false;
    }
}
