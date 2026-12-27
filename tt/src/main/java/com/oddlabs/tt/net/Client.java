package com.oddlabs.tt.net;

import com.oddlabs.matchmaking.Game;
import com.oddlabs.matchmaking.MatchmakingServerInterface;
import com.oddlabs.net.ARMIEvent;
import com.oddlabs.net.ARMIEventBroker;
import com.oddlabs.net.ARMIInterfaceMethods;
import com.oddlabs.net.AbstractConnection;
import com.oddlabs.net.Connection;
import com.oddlabs.net.ConnectionInterface;
import com.oddlabs.net.IllegalARMIEventException;
import com.oddlabs.net.NetworkSelector;
import com.oddlabs.tt.form.ProgressForm;
import com.oddlabs.tt.global.Globals;
import com.oddlabs.tt.gui.GUI;
import com.oddlabs.tt.landscape.WorldParameters;
import com.oddlabs.tt.player.UnitInfo;
import com.oddlabs.tt.resource.CustomMapGenerator;
import com.oddlabs.tt.resource.TransferableMap;
import com.oddlabs.tt.resource.WorldGenerator;
import com.oddlabs.tt.viewer.InGameInfo;
import com.oddlabs.util.Utils;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;

public final class Client implements ARMIEventBroker, GameClientInterface, ConnectionInterface {
    private static final int CONNECTING = 1;
    private static final int NEGOTIATING = 2;
    private static final int CLOSED = 5;

    private final @NonNull AbstractConnection connection;

    private final ARMIInterfaceMethods interface_methods = new ARMIInterfaceMethods(GameClientInterface.class);
    private WorldParameters world_params; // host's game settings reach the joiners - was final; the host's settings replace the joiner's own
    private final @NonNull GameServerInterface gameserver_interface;
    private final UnitInfo @NonNull [] unit_infos;
    private final boolean @NonNull [] unit_info_set; // host's game settings reach the joiners
    private final WorldInitAction initial_action;
    private final InGameInfo ingame_info;
    private final GUI gui;
    private final @NonNull NetworkSelector network;
    private final Runnable cleanup_action;
    private int state = CONNECTING;
    private int session_id;

    private @Nullable WorldGenerator generator = null;
    // Custom map download in progress (null when none) and the last progress step shown in the chat.
    private @Nullable ByteArrayOutputStream custom_map_download;
    private int custom_map_progress_shown;

    private PlayerSlot[] player_slots;
    private short player_slot = -1;
    private boolean error_while_fading;
    private ConfigurationListener configuration_listener;

    //    public Client(int host_id, int gametype, boolean rated, int start_speed, String map_code, int initial_unit_count, Runnable initial_action, float random_start_pos, int max_unit_count) {
    public Client(Runnable cleanup_action, @NonNull NetworkSelector network, GUI gui, int host_id,
            WorldParameters world_params, InGameInfo ingame_info, WorldInitAction initial_action) {
        this.cleanup_action = cleanup_action;
        this.network = network;
        this.gui = gui;
        this.ingame_info = ingame_info;
        this.world_params = world_params;
        this.initial_action = initial_action;
        if (host_id != -1)
            this.connection = new TunnelledConnection(host_id, this);
        else
            this.connection = new Connection(network, new InetSocketAddress(Utils.getLoopbackAddress(),
                    Globals.NET_PORT), this);
        gameserver_interface = (GameServerInterface) ARMIEvent.createProxy(connection, GameServerInterface.class);

        this.unit_infos = new UnitInfo[MatchmakingServerInterface.MAX_PLAYERS];
        this.unit_info_set = new boolean[unit_infos.length]; // host's game settings reach the joiners
        initUnitInfos(); // host's game settings reach the joiners
    }

    // Starting units for every slot from the world settings (unless a slot's units were set explicitly with setUnitInfo,
    // as the campaign and tutorials do). host's game settings reach the joiners
    private void initUnitInfos() { // host's game settings reach the joiners
        for (int i = 0; i < unit_infos.length; i++) {
            if (unit_info_set[i]) // host's game settings reach the joiners
                continue; // host's game settings reach the joiners
            // Starting peons AND warriors-by-type come from the world settings, so the "starting
            // units"/"starting warriors" sliders actually change what a player spawns with. Was
            // hardcoded to 0 for all three warrior counts - the original game never spawned any
            // starting warriors at all, so 0 remains the correct default; this just makes it an
            // actual, changeable setting instead of an unconditional constant.
            int peons = world_params.getInitialUnitCount();
            int rock_warriors = world_params.getStartingRockWarriors();
            int iron_warriors = world_params.getStartingIronWarriors();
            int rubber_warriors = world_params.getStartingRubberWarriors();
            // These four counts come from independent TerrainMenu sliders with nothing enforcing
            // that they fit within Max Unit Count (also its own independent slider) - a player could
            // pick a low Max Unit Count together with high starting-warrior counts and their own
            // starting spawn wouldn't fit in their own unit container, hitting
            // `assert increaseSupply(1) == 1` ("No room for new unit in player unit container") in
            // Unit's constructor before any real gameplay even started. Clamp the total down to fit,
            // trimming the newer/more-optional warrior counts first (rubber, then iron, then rock)
            // and leaving peons - the one setting a base can't function without - alone unless even
            // peons alone would overflow an even smaller Max Unit Count, in which case they get
            // clamped too as a last resort rather than crash regardless.
            int max_units = world_params.getMaxUnitCount();
            int over = peons + rock_warriors + iron_warriors + rubber_warriors - max_units;
            if (over > 0) {
                int rubber_trim = Math.min(rubber_warriors, over);
                rubber_warriors -= rubber_trim;
                over -= rubber_trim;
                int iron_trim = Math.min(iron_warriors, over);
                iron_warriors -= iron_trim;
                over -= iron_trim;
                int rock_trim = Math.min(rock_warriors, over);
                rock_warriors -= rock_trim;
                over -= rock_trim;
                peons = Math.max(0, peons - over);
            }
            unit_infos[i] = new UnitInfo(false, false, 0, 0, false, peons,
                    rock_warriors, iron_warriors, rubber_warriors);
        }
        // Island Wars: every tribe starts as its island's upgrades say, in place of the custom settings (the same on
        // every computer: the setup travels with the world parameters)
        if (world_params.getGameMode() == com.oddlabs.matchmaking.GameMode.ISLAND_WARS) {
            com.oddlabs.tt.islandwars.IslandWarsSetup iw = com.oddlabs.tt.islandwars.IslandWarsSetup.decode(
                    world_params.getIslandWars());
            if (iw != null)
                for (int i = 0; i < unit_infos.length; i++)
                    if (iw.hasSlot(i) && !unit_info_set[i])
                        unit_infos[i] = iw.unitInfo(i);
        }
    }

    private ConfigurationListener getConfigurationListener() {
        return configuration_listener;
    }

    public void setConfigurationListener(ConfigurationListener listener) {
        configuration_listener = listener;
    }

    public void setUnitInfo(int slot, UnitInfo unit_info) {
        this.unit_infos[slot] = unit_info;
        this.unit_info_set[slot] = true; // host's game settings reach the joiners
    }

    @Override
    public void setWorldParameters(WorldParameters world_params) { // host's game settings reach the joiners
        if (world_params == null || (state != CONNECTING && state != NEGOTIATING)) // host's game settings reach the joiners
            return; // host's game settings reach the joiners
        this.world_params = world_params; // host's game settings reach the joiners
        initUnitInfos(); // host's game settings reach the joiners
    } // host's game settings reach the joiners

    /** The game's settings as this computer has them. */
    public WorldParameters getWorldParameters() {
        return world_params;
    }

    public @NonNull GameServerInterface getServerInterface() {
        return gameserver_interface;
    }

    @Override
    public void chat(int player_slot, @Nullable String chat) {
        if (chat != null && player_slot >= 0 && player_slot < player_slots.length
                && com.oddlabs.tt.islandwars.IslandWarsNet.lobbyChat(player_slot, chat)) // its own messages, unseen
            return;
        if (chat != null && player_slot >= 0 && player_slot < player_slots.length)
            Network.getChatHub().chat(new ChatMessage(player_slots[player_slot].getInfo().getName(), chat,
                    ChatMessage.Type.GAME_MENU));
    }

    @Override
    public void setWorldGeneratorAndPlayerSlot(Game game, WorldGenerator generator, short player_slot,
            int player_count) {
        if (state != CONNECTING)
            return;
        state = NEGOTIATING;
        this.generator = generator;
        this.player_slot = player_slot;
        getConfigurationListener().connected(this, game, generator, player_slot, player_count);
        gameserver_interface.reportBuild(BuildFingerprint.get()); // lets the host warn about mismatched builds
        // Custom map game: report that we already have the host's map, or ask the host to send it.
        TransferableMap map = TransferableMap.of(generator); // this game's .ttmap maps and 3D editor maps alike
        if (map != null) {
            if (map.hasLocalCopy()) {
                gameserver_interface.customMapReady();
            } else {
                custom_map_download = new ByteArrayOutputStream();
                custom_map_progress_shown = 0;
                customMapNotice("Downloading the custom map \"" + map.getMapFileName() + "\" from the host...");
                gameserver_interface.requestCustomMap();
            }
        }
    }

    @Override
    public void writeBufferDrained(AbstractConnection conn) {
    }

    public void close() {
        connection.close();
        state = CLOSED;
        if (cleanup_action != null)
            cleanup_action.run();
    }

    public PlayerSlot[] getPlayers() {
        return player_slots;
    }

    @Override
    public void startGame(int session_id) {
        if (state != NEGOTIATING)
            return;
        close();
        this.session_id = session_id;
        getConfigurationListener().gameStarted();
        ProgressForm.setProgressForm(network, gui, new WorldStarter(network, session_id, generator, world_params,
                player_slots, unit_infos, player_slot, ingame_info, initial_action));
    }

    @Override
    public void setPlayers(PlayerSlot @NonNull [] player_slots) {
        this.player_slots = player_slots;
        for (PlayerSlot playerSlot : player_slots) {
            if (playerSlot == null) {
                error();
                return;
            }
        }
        getConfigurationListener().setPlayers(player_slots);
    }

    @Override
    public void handle(Object sender, @NonNull ARMIEvent armi_event) {
        try {
            armi_event.execute(interface_methods, this);
        } catch (IllegalARMIEventException _) {
            error();
        }
    }

    @Override
    public void connected(AbstractConnection conn) {
    }

    @Override
    public void error(AbstractConnection conn, IOException e) {
        error();
    }

    private void error() {
        getConfigurationListener().connectionLost();
        close();
    }

    @Override
    public void receiveCustomMapChunk(int total_bytes, byte @Nullable [] data) {
        TransferableMap map = TransferableMap.of(generator);
        if (state != NEGOTIATING || custom_map_download == null || map == null)
            return;
        if (total_bytes < 0 || data == null) {
            custom_map_download = null;
            customMapNotice(
                    "The host couldn't send the custom map. Ask them for " + map.getMapFileName() + " and put it in " + CustomMapGenerator.sharedMapsDir() + ", then join again.");
            return;
        }
        custom_map_download.write(data, 0, data.length);
        int received = custom_map_download.size();
        int percent = total_bytes == 0 ? 100 : (int) (100L * received / total_bytes);
        if (received < total_bytes) {
            gameserver_interface.customMapChunkReceived(); // lets the host send the next piece
            if (percent >= custom_map_progress_shown + 25) {
                custom_map_progress_shown = percent - percent % 25;
                customMapNotice("Downloading the custom map... " + custom_map_progress_shown + "%");
            }
            return;
        }
        byte[] compressed = custom_map_download.toByteArray();
        custom_map_download = null;
        try {
            java.nio.file.Path saved = map.installDownloadedMap(compressed);
            customMapNotice("Custom map received and saved to " + saved);
            gameserver_interface.customMapReady();
        } catch (IOException | RuntimeException e) {
            customMapNotice("Couldn't save the custom map: " + e.getMessage());
        }
    }

    @Override
    public void customMapNotice(@Nullable String text) {
        if (text != null)
            Network.getChatHub().chat(new ChatMessage("Custom map", text, ChatMessage.Type.GAME_MENU));
    }

    @Override
    public void lobbyNotice(@Nullable String label, @Nullable String text) {
        if (label != null && text != null)
            Network.getChatHub().chat(new ChatMessage(label, text, ChatMessage.Type.GAME_MENU));
    }
}
