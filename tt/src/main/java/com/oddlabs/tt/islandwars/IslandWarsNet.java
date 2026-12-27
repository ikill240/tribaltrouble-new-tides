package com.oddlabs.tt.islandwars;

import com.oddlabs.matchmaking.Game;
import com.oddlabs.matchmaking.GameHost;
import com.oddlabs.matchmaking.GameMode;
import com.oddlabs.matchmaking.MatchmakingServerInterface;
import com.oddlabs.matchmaking.Profile;
import com.oddlabs.net.NetworkSelector;
import com.oddlabs.tt.animation.TimerAnimation;
import com.oddlabs.tt.animation.Updatable;
import com.oddlabs.tt.delegate.Menu;
import com.oddlabs.tt.form.GameMenu;
import com.oddlabs.tt.form.SelectGameMenu;
import com.oddlabs.tt.gui.GUIRoot;
import com.oddlabs.tt.landscape.WorldParameters;
import com.oddlabs.tt.net.GameNetwork;
import com.oddlabs.tt.net.Network;
import com.oddlabs.tt.net.PlayerSlot;
import com.oddlabs.tt.procedural.Landscape;
import com.oddlabs.tt.viewer.MultiplayerInGameInfo;
import com.oddlabs.tt.viewer.WorldViewer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Island Wars between computers, over what the matchmaking server already offers (so it works on any server):
 * <ul>
 * <li>private messages starting with {@link #P}, never shown: asking a player about his island ("ping" / "info"),
 * asking to raid it ("raid"), the island sent back in hex pieces ("isl"), its refusal ("shield", "no"), the raid's
 * game name ("go") and "busy";</li>
 * <li>lobby chat starting with {@link #P}, never shown: each tribe's island for an Island Wars match ("u").</li>
 * </ul>
 * Raids: the raider hosts a two-player game on the islander's island; the islander's computer joins it by itself and
 * readies; if it can't (he is in another game) or doesn't within {@link #JOIN_WAIT} seconds, the raid starts with his
 * AI defending. An islander can only be raided while he is online - his own computer is the one that sends his island.
 */
public final class IslandWarsNet {
    public static final String P = "~iw~";
    public static final String ROOM = "IslandWars";
    private static final int CHUNK = 360;
    private static final float JOIN_WAIT = 45f;

    private static @Nullable SelectGameMenu lobby;
    private static @Nullable GUIRoot gui_root;
    private static @Nullable NetworkSelector network;

    /** What other players answered about their islands: nick -> "shield_until size level busy". */
    private static final Map<String, String> infos = new LinkedHashMap<>();
    private static @Nullable Runnable on_change;
    private static @NonNull String notice = "";

    // the raider's side
    private static @Nullable String raid_target;
    private static final Map<String, String[]> inbox = new LinkedHashMap<>();
    private static @Nullable IslandWarsSetup hosting;
    private static @Nullable GameNetwork hosted;
    private static float host_wait;
    private static boolean islander_busy;
    private static @Nullable TimerAnimation timer;

    // the islander's side
    private static @Nullable String join_name;
    private static boolean joining;

    // an Island Wars match: the tribes' islands sent in the lobby, by slot
    private static final Map<Integer, String> match_islands = new LinkedHashMap<>();
    private static @Nullable GameNetwork match_network;

    private IslandWarsNet() {
    }

    public static void setLobby(@NonNull SelectGameMenu menu, @NonNull GUIRoot root, @NonNull NetworkSelector net) {
        lobby = menu;
        gui_root = root;
        network = net;
    }

    public static void setOnChange(@Nullable Runnable r) {
        on_change = r;
    }

    private static @Nullable Runnable on_close;

    /** What closes the Island Wars screen (when a raid's lobby opens over it). */
    public static void setOnClose(@Nullable Runnable r) {
        on_close = r;
    }

    private static void changed() {
        Runnable r = on_change;
        if (r != null)
            r.run();
    }

    public static @NonNull Map<String, String> infos() {
        return infos;
    }

    /** The last thing that happened worth telling the player ("X's island is shielded", "raid starting"...). */
    public static @NonNull String notice() {
        return notice;
    }

    static @Nullable String myNick() {
        Profile p = Network.getMatchmakingClient().getProfile();
        return p == null ? null : p.getNick();
    }

    public static @NonNull HomeIsland myIsland() {
        String nick = myNick();
        return HomeIsland.load(nick != null ? nick : "local", 0);
    }

    private static void send(@NonNull String nick, @NonNull String msg) {
        if (Network.getMatchmakingClient().getInterface() != null)
            Network.getMatchmakingClient().getInterface().sendPrivateMessage(nick, P + msg);
    }

    private static @NonNull String hex(@NonNull String s) {
        return Sha256.hex(Sha256.utf8(s));
    }

    private static @NonNull String unhex(@NonNull String h) {
        byte[] b = new byte[h.length() / 2];
        for (int i = 0; i < b.length; i++)
            b[i] = (byte) Integer.parseInt(h.substring(2 * i, 2 * i + 2), 16);
        return Sha256.fromUtf8(b);
    }

    // ---------------------------------------------------------------- private messages

    public static void ping(@NonNull String nick) {
        send(nick, "ping");
    }

    /** Asks to raid a player's island; the answer comes back as his island (or why not). */
    public static void requestRaid(@NonNull String nick) {
        raid_target = nick;
        inbox.remove(nick.toLowerCase());
        notice = "Asking " + nick + "'s island for a raid...";
        send(nick, "raid");
        changed();
    }

    /** A private message: true when it was Island Wars' own (and is not to be shown). */
    public static boolean privateMessage(@NonNull String nick, @NonNull String msg) {
        if (!msg.startsWith(P))
            return false;
        String me = myNick();
        if (me != null && me.equalsIgnoreCase(nick))
            return true; // the server's copy of what this computer sent
        try {
            handle(nick, msg.substring(P.length()).trim());
        } catch (RuntimeException e) {
            IO.println("Island Wars: bad message from " + nick + ": " + e);
        }
        return true;
    }

    private static boolean busy() {
        return WorldViewer.open_viewers > 0 || lobby == null || lobby.isInGameLobby();
    }

    private static void handle(@NonNull String nick, @NonNull String msg) {
        String[] p = msg.split(" ");
        long now = System.currentTimeMillis();
        switch (p[0]) {
            case "ping" -> {
                HomeIsland h = myIsland();
                int level = 0;
                for (int u : h.upgrades)
                    level += u;
                send(nick, "info " + h.shield_until + " " + h.size + " " + level + " " + (busy() ? 1 : 0));
            }
            case "info" -> {
                infos.put(nick, msg.substring(5));
                changed();
            }
            case "raid" -> {
                HomeIsland h = myIsland();
                if (h.isShielded(now)) {
                    send(nick, "shield " + h.shield_until);
                    return;
                }
                if (h.isTampered()) {
                    send(nick, "no edited");
                    return;
                }
                String text = hex(h.encode());
                int n = (text.length() + CHUNK - 1) / CHUNK;
                for (int i = 0; i < n; i++)
                    send(nick, "isl " + i + " " + n + " " + text.substring(i * CHUNK, Math.min(text.length(),
                            (i + 1) * CHUNK)));
                notice = nick + " is setting out to raid your island!";
                changed();
            }
            case "isl" -> {
                if (raid_target == null || !raid_target.equalsIgnoreCase(nick))
                    return;
                int i = Integer.parseInt(p[1]), n = Integer.parseInt(p[2]);
                if (n <= 0 || n > 400 || i < 0 || i >= n)
                    return;
                String[] parts = inbox.computeIfAbsent(nick.toLowerCase(), k -> new String[n]);
                if (parts.length != n)
                    return;
                parts[i] = p.length > 3 ? p[3] : "";
                for (String s : parts)
                    if (s == null)
                        return;
                inbox.remove(nick.toLowerCase());
                raid_target = null;
                hostRaid(nick, HomeIsland.fromPeer(unhex(String.join("", parts))));
            }
            case "shield" -> {
                long until = Long.parseLong(p[1]);
                notice = nick + "'s island is shielded for another " + Math.max(1, (until - now) / 3600000L) + " h.";
                raid_target = null;
                changed();
            }
            case "no" -> {
                notice = nick + "'s island can't be raided (" + (p.length > 1 ? p[1] : "?") + ").";
                raid_target = null;
                changed();
            }
            case "go" -> {
                String name = msg.substring(3);
                notice = nick + " is raiding your island!";
                if (busy()) {
                    send(nick, "busy");
                } else {
                    join_name = name;
                    joining = false;
                    Network.getMatchmakingClient().requestList(MatchmakingServerInterface.TYPE_GAME);
                }
                changed();
            }
            case "busy" -> islander_busy = true;
            default -> {
            }
        }
    }

    /** The game list came: the raid on this player's island, to join. */
    public static void gamesListed(Object @NonNull [] names) {
        if (join_name == null || lobby == null)
            return;
        for (Object o : names)
            if (o instanceof GameHost h && h.getGame().getName().equals(join_name)) {
                join_name = null;
                joining = true;
                lobby.joinIslandWarsGame(h);
                return;
            }
    }

    // ---------------------------------------------------------------- the raider hosts the raid

    private static void hostRaid(@NonNull String islander, @NonNull HomeIsland island) {
        if (lobby == null || gui_root == null || network == null || busy())
            return;
        String problem = island.audit();
        HomeIsland me = myIsland();
        IslandWarsSetup s = IslandWarsSetup.raid(island, me.upgrades, myNick() != null ? myNick() : "raider",
                problem != null);
        notice = problem == null ? "Raiding " + islander + "'s island!" : "Raiding " + islander + "'s island - it doesn't add up (" + problem + "), so its upgrades don't count.";
        String name = "Raid: " + myNick() + " on " + islander;
        Game game = Game.builder().name(name).size((byte) Math.min(3, island.size)).terrain(
                (byte) island.terrain).hills((byte) 5).trees((byte) 6).supplies((byte) 5).rated(false).gamespeed(
                        (byte) 2).mapcode("island-wars").randomStartPos(0f).maxUnitCount(1000).build();
        WorldParameters params = WorldParameters.builder().initialGameSpeed(game.getGamespeed()).mapcode(
                "island-wars").initialUnitCount(6).maxUnitCount(1000).mapSize(Math.min(3, island.size)).mode(
                        GameMode.ISLAND_WARS).maxBuildingCount(200).extended(true).islandWars(s.encode()).build();
        String[] ai_names = new String[MatchmakingServerInterface.MAX_PLAYERS];
        for (int i = 0; i < ai_names.length; i++)
            ai_names[i] = island.nick;
        Landscape.TerrainType terrain = island.terrain == 1 ? Landscape.TerrainType.VIKING : Landscape.TerrainType.NATIVE;
        Runnable close = on_close;
        on_change = null;
        on_close = null;
        if (close != null)
            close.run();
        hosted = Menu.startNewGame(network, gui_root, lobby, params, new MultiplayerInGameInfo(0f, false),
                new Menu.DefaultWorldInitAction(), game, island.metersPerWorld(), terrain, .5f, .6f, .5f, island.seed,
                false,
                ai_names, 2);
        hosting = s;
        host_wait = 0f;
        islander_busy = false;
        hosted.getClient().getServerInterface().setPlayerSlot(0, PlayerSlot.HUMAN, me.race, 0, false,
                PlayerSlot.AI_NONE);
        send(islander, "go " + name);
        startTimer();
    }

    private static void startTimer() {
        if (timer == null) {
            timer = new TimerAnimation(new Updatable<>() {
                @Override
                public void update(@NonNull TimerAnimation anim) {
                    tick();
                }
            }, 1f);
        }
        timer.start();
    }

    private static void tick() {
        IslandWarsSetup s = hosting;
        GameNetwork gn = hosted;
        if (s == null || gn == null) {
            if (timer != null)
                timer.stop();
            return;
        }
        host_wait += 1f;
        if (islander_busy || host_wait >= JOIN_WAIT)
            startRaid(gn, s, false);
    }

    /** Lobby changes (GameMenu): the raider starts once the islander is in and ready; the islander readies at once. */
    public static void lobby(@NonNull GameMenu menu, @NonNull GameNetwork gn, PlayerSlot @NonNull [] players,
            int local) {
        WorldParameters wp = gn.getClient().getWorldParameters();
        if (wp == null || wp.getGameMode() != GameMode.ISLAND_WARS)
            return;
        IslandWarsSetup setup = IslandWarsSetup.decode(wp.getIslandWars());
        if (setup != null && setup.kind == IslandWarsSetup.RAID) {
            if (local == setup.defender && joining && !players[local].isReady()) {
                joining = false;
                gn.getClient().getServerInterface().setPlayerSlot(local, PlayerSlot.HUMAN, Math.clamp(setup.race, 0, 1),
                        1, true, PlayerSlot.AI_NONE);
            }
            if (local == 0 && hosting != null && hosted == gn && players.length > 1
                    && players[1].getType() == PlayerSlot.HUMAN
                    && players[1].isReady())
                startRaid(gn, hosting, true);
            return;
        }
        // a match: each tribe sends its island once it is in the lobby
        if (match_network != gn) {
            match_network = gn;
            match_islands.clear();
            gn.getClient().getServerInterface().chat(P + "u " + hex(myIsland().encode()));
        }
    }

    private static void startRaid(@NonNull GameNetwork gn, @NonNull IslandWarsSetup s, boolean islander_joined) {
        hosting = null;
        hosted = null;
        if (timer != null)
            timer.stop();
        HomeIsland me = myIsland();
        com.oddlabs.tt.net.GameServerInterface server = gn.getClient().getServerInterface();
        server.setPlayerSlot(0, PlayerSlot.HUMAN, Math.clamp(me.race, 0, 1), 0, true, PlayerSlot.AI_NONE);
        if (!islander_joined)
            server.setPlayerSlot(1, PlayerSlot.AI, Math.clamp(s.race, 0, 1), 1, true, PlayerSlot.AI_HARD);
        server.startServer();
    }

    // ---------------------------------------------------------------- an Island Wars match

    /** Lobby chat: true when it was Island Wars' own (an island for the match). */
    public static boolean lobbyChat(int slot, @NonNull String chat) {
        if (!chat.startsWith(P))
            return false;
        String m = chat.substring(P.length()).trim();
        if (m.startsWith("u "))
            match_islands.put(slot, m.substring(2).trim());
        return true;
    }

    /** The host starts a match: every tribe's upgrades (checked) go into the world parameters first. */
    public static void beforeStart(@NonNull GameNetwork gn) {
        WorldParameters wp = gn.getClient().getWorldParameters();
        if (wp == null || wp.getGameMode() != GameMode.ISLAND_WARS || gn.getServer() == null)
            return;
        IslandWarsSetup cur = IslandWarsSetup.decode(wp.getIslandWars());
        if (cur != null && cur.kind == IslandWarsSetup.RAID)
            return;
        IslandWarsSetup s = new IslandWarsSetup();
        s.kind = IslandWarsSetup.MATCH;
        PlayerSlot[] players = gn.getClient().getPlayers();
        for (int i = 0; i < players.length; i++) {
            if (players[i].getInfo() == null)
                continue;
            if (players[i].getType() == PlayerSlot.HUMAN) {
                String text = match_islands.get(i);
                HomeIsland h = null;
                try {
                    h = text != null ? HomeIsland.fromPeer(unhex(text)) : null;
                } catch (RuntimeException e) {
                    h = null;
                }
                boolean ok = h != null && h.audit() == null;
                s.setUpgrades(i, ok ? h.upgrades : new int[IslandUpgrades.NUM], players[i].getInfo().getName());
            } else
                s.setUpgrades(i, new int[IslandUpgrades.NUM], players[i].getInfo().getName());
        }
        wp.setIslandWars(s.encode());
        gn.getServer().updateWorldParameters(wp);
    }
}
