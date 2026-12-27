package com.oddlabs.tt.net;

import com.oddlabs.matchmaking.Game;
import com.oddlabs.tt.landscape.WorldParameters; // host's game settings reach the joiners
import com.oddlabs.tt.resource.WorldGenerator;

public interface GameClientInterface {
    void setWorldGeneratorAndPlayerSlot(Game game, WorldGenerator generator, short player_slot, int player_count);

    // The host's full game settings (mode, rules, starting units, ...), sent before setWorldGeneratorAndPlayerSlot.
    // Joiners used to build their WorldParameters from the Game listing alone (speed, map code, max units, size), so
    // any other setting the host chose never reached them and the game desynced. host's game settings reach the joiners
    void setWorldParameters(WorldParameters world_params); // host's game settings reach the joiners

    void setPlayers(PlayerSlot[] players);

    void startGame(int session_id);

    void chat(int player_slot, String chat);

    // Custom map transfer (server -> player): one piece of the gzip-compressed map, in order. total_bytes is the
    // full compressed size, or -1 if the host couldn't send the map at all.
    void receiveCustomMapChunk(int total_bytes, byte[] data);

    // A line for the lobby chat about the transfer (e.g. who is still downloading when the host tries to start).
    void customMapNotice(String text);

    // A line for the lobby chat from the host's game itself (e.g. the build check), shown under the given label.
    void lobbyNotice(String label, String text);
}
