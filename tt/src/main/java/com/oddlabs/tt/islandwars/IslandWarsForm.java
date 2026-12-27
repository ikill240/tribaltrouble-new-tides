package com.oddlabs.tt.islandwars;

import com.oddlabs.matchmaking.ChatRoomUser;
import com.oddlabs.matchmaking.GameMode;
import com.oddlabs.matchmaking.MatchmakingServerInterface;
import com.oddlabs.net.NetworkSelector;
import com.oddlabs.tt.delegate.Menu;
import com.oddlabs.tt.form.MessageForm;
import com.oddlabs.tt.form.SelectGameMenu;
import com.oddlabs.tt.gui.ChatRoomInfo;
import com.oddlabs.tt.gui.ColumnInfo;
import com.oddlabs.tt.gui.Form;
import com.oddlabs.tt.gui.GUIObject;
import com.oddlabs.tt.gui.GUIRoot;
import com.oddlabs.tt.gui.HorizButton;
import com.oddlabs.tt.gui.Label;
import com.oddlabs.tt.gui.MultiColumnComboBox;
import com.oddlabs.tt.gui.Row;
import com.oddlabs.tt.gui.Skin;
import com.oddlabs.tt.landscape.WorldParameters;
import com.oddlabs.tt.net.GameNetwork;
import com.oddlabs.tt.net.MatchmakingClient;
import com.oddlabs.tt.net.Network;
import com.oddlabs.tt.net.PlayerSlot;
import com.oddlabs.tt.player.UnitInfo;
import com.oddlabs.tt.procedural.Landscape;
import com.oddlabs.tt.viewer.DefaultInGameInfo;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.oddlabs.tt.gui.Placement.BOTTOM_LEFT;
import static com.oddlabs.tt.gui.Placement.RIGHT_MID;

/**
 * Island Wars: the home island screen, from the multiplayer menu. The island (treasury, size, shield, whether it adds
 * up), its upgrades to buy, building on it, and the players in the Island Wars room to raid.
 */
public final class IslandWarsForm extends Form {
    private static final String[] NAMES = {"Settlers", "War Band", "Storehouse", "Veterans", "Watchtowers", "Chief's Hall", "Raiding Fleet", "Masons"};
    private static final String[] WHAT = {"+2 peons at the start", "+2 warriors at the start (iron from level 3)", "+20 wood, 10 rock, 5 iron in store at the start", "armor and range research start a level higher", "a tower more at the start", "start with your chieftain (level 2: a hardier one)", "raids land 4 more warriors", "raided buildings stand in stone, iron, then runes"};
    private static final int NICK = 160;

    private final @NonNull GUIRoot gui_root;
    private final @NonNull SelectGameMenu lobby;
    private final @NonNull NetworkSelector network;
    private final @NonNull MultiColumnComboBox<String> players;

    public static @NonNull String title() {
        return "Island Wars";
    }

    public IslandWarsForm(@NonNull GUIRoot gui_root, @NonNull SelectGameMenu lobby, @NonNull NetworkSelector network) {
        super(title());
        this.gui_root = gui_root;
        this.lobby = lobby;
        this.network = network;
        IslandWarsNet.setLobby(lobby, gui_root, network);
        HomeIsland h = IslandWarsNet.myIsland();
        long now = System.currentTimeMillis();
        var font = Skin.getSkin().getEditFont();

        Label head = new Label(h.nick + "'s island", Skin.getSkin().getHeadlineFont());
        addChild(head);
        String problem = h.audit();
        List<GUIObject> col = new ArrayList<>();
        col.add(label(
                "Treasury: " + h.treasury[0] + " gold, " + h.treasury[1] + " diamonds, " + h.treasury[2] + " crystal",
                font));
        col.add(label(
                "Island: " + h.metersPerWorld() + " m across, holds " + h.buildingCap() + " buildings (" + h.buildings.length / 4 + " standing) - " + (h.race == 1 ? "Vikings" : "Natives") + ", " + (h.terrain == 1 ? "northern" : "tropical"),
                font));
        col.add(label(h.isShielded(now) ? "Shield: " + Math.max(1,
                (h.shield_until - now) / 3600000L) + " h left - no one can raid it" : "Shield: none - anyone online can raid it while you are online",
                font));
        col.add(label(
                problem == null ? "Check: everything adds up" : "Check: " + problem + " - raids and matches ignore its upgrades",
                font));
        GUIObject prev = head;
        for (GUIObject g : col) {
            addChild(g);
            g.place(prev, BOTTOM_LEFT);
            prev = g;
        }
        // the upgrades
        for (int u = 0; u < IslandUpgrades.NUM; u++) {
            int level = h.upgrades[u];
            boolean top = level >= IslandUpgrades.maxLevel(u);
            int[] c = top ? new int[3] : IslandUpgrades.cost(u, level);
            Label l = label(NAMES[u] + " " + level + "/" + IslandUpgrades.maxLevel(u) + ": " + WHAT[u], font, 430);
            addChild(l);
            l.place(prev, BOTTOM_LEFT);
            HorizButton b = new HorizButton(top ? "Done" : c[0] + "g " + c[1] + "d " + c[2] + "c", 150);
            b.setDisabled(top || !h.canAfford(c));
            final int up = u;
            b.addMouseClickListener((_, _, _, _) -> {
                HomeIsland me = IslandWarsNet.myIsland();
                if (me.buyUpgrade(up, System.currentTimeMillis()))
                    me.save();
                reopen();
            });
            addChild(b);
            b.place(l, RIGHT_MID);
            prev = l;
        }
        boolean big = h.size >= IslandUpgrades.maxSize();
        int[] sc = big ? new int[3] : IslandUpgrades.sizeCost(h.size + 1);
        Label grow = label(
                big ? "The island is as big as it gets" : "Grow the island to " + IslandUpgrades.SIZE_METERS[h.size + 1] + " m (" + IslandUpgrades.SIZE_BUILDINGS[h.size + 1] + " buildings)",
                font, 430);
        addChild(grow);
        grow.place(prev, BOTTOM_LEFT);
        HorizButton grow_b = new HorizButton(big ? "Done" : sc[0] + "g " + sc[1] + "d " + sc[2] + "c", 150);
        grow_b.setDisabled(big || !h.canAfford(sc));
        grow_b.addMouseClickListener((_, _, _, _) -> {
            HomeIsland me = IslandWarsNet.myIsland();
            if (me.growIsland(System.currentTimeMillis()))
                me.save();
            reopen();
        });
        addChild(grow_b);
        grow_b.place(grow, RIGHT_MID);
        prev = grow;

        // the island's tribe and look, while nothing stands on it
        if (h.buildings.length == 0) {
            HorizButton tribe = new HorizButton(h.race == 1 ? "Tribe: Vikings" : "Tribe: Natives", 150);
            tribe.addMouseClickListener((_, _, _, _) -> {
                HomeIsland me = IslandWarsNet.myIsland();
                me.race = 1 - me.race;
                me.save();
                reopen();
            });
            HorizButton look = new HorizButton(h.terrain == 1 ? "Northern" : "Tropical", 150);
            look.addMouseClickListener((_, _, _, _) -> {
                HomeIsland me = IslandWarsNet.myIsland();
                me.terrain = 1 - me.terrain;
                me.save();
                reopen();
            });
            addChild(tribe);
            addChild(look);
            tribe.place(prev, BOTTOM_LEFT);
            look.place(tribe, RIGHT_MID);
            prev = tribe;
        }

        // players to raid
        Label raid_head = new Label("Raid an island (players in the " + IslandWarsNet.ROOM + " chat room, online now)",
                Skin.getSkin().getHeadlineFont());
        addChild(raid_head);
        raid_head.place(prev, BOTTOM_LEFT);
        players = new MultiColumnComboBox<>(gui_root, new ColumnInfo[]{new ColumnInfo("Player", NICK), new ColumnInfo(
                "Island", 220), new ColumnInfo("", 120)}, 140);
        addChild(players);
        players.place(raid_head, BOTTOM_LEFT);
        fillPlayers();

        HorizButton build = new HorizButton("Build on my island", 170);
        build.addMouseClickListener((_, _, _, _) -> buildHome());
        HorizButton room = new HorizButton("Join " + IslandWarsNet.ROOM, 150);
        room.addMouseClickListener((_, _, _, _) -> {
            joinIslandWarsRoom(gui_root);
            reopen();
        });
        HorizButton refresh = new HorizButton("Look again", 120);
        refresh.addMouseClickListener((_, _, _, _) -> {
            pingAll();
            reopen();
        });
        HorizButton raid = new HorizButton("Raid!", 100);
        raid.addMouseClickListener((_, _, _, _) -> {
            String nick = players.getSelected();
            if (nick != null && !h.isTampered()) {
                IslandWarsNet.requestRaid(nick);
                reopen();
            }
        });
        HorizButton close = new HorizButton("Close", 100);
        close.addMouseClickListener((_, _, _, _) -> cancel());
        addChild(build);
        addChild(room);
        addChild(refresh);
        addChild(raid);
        addChild(close);
        build.place(players, BOTTOM_LEFT);
        room.place(build, RIGHT_MID);
        refresh.place(room, RIGHT_MID);
        raid.place(refresh, RIGHT_MID);
        close.place(raid, RIGHT_MID);
        Label notice = label(IslandWarsNet.notice(), font, 600);
        addChild(notice);
        notice.place(build, BOTTOM_LEFT);
        compileCanvas();
        IslandWarsNet.setOnChange(this::reopen);
        IslandWarsNet.setOnClose(() -> {
            IslandWarsNet.setOnChange(null);
            remove();
        });
        if (IslandWarsNet.infos().isEmpty())
            pingAll();
    }

    private static @NonNull Label label(@NonNull String text, com.oddlabs.tt.font.@NonNull Font font) {
        return new Label(text, font);
    }

    private static @NonNull Label label(@NonNull String text, com.oddlabs.tt.font.@NonNull Font font, int width) {
        return new Label(text, font, width);
    }

    private static @NonNull List<String> roomNicks() {
        List<String> l = new ArrayList<>();
        ChatRoomInfo info = Network.getMatchmakingClient().getChatRoomInfo();
        String me = IslandWarsNet.myNick();
        if (info != null && info.users() != null)
            for (ChatRoomUser u : info.users())
                if (me == null || !u.getNick().equalsIgnoreCase(me))
                    l.add(u.getNick());
        return l;
    }

    /**
     * The server lets a player be in one chat room at a time and answers any other join with "invalid name": leave the
     * room one is in first (nothing to do when it is already the Island Wars room).
     */
    static void joinIslandWarsRoom(@NonNull GUIRoot gui_root) {
        MatchmakingClient mc = Network.getMatchmakingClient();
        if (!mc.isConnected() || mc.getProfile() == null) {
            gui_root.addModalForm(new MessageForm(
                    "Log in to multiplayer (and pick a profile) to join the " + IslandWarsNet.ROOM + " room."));
            return;
        }
        ChatRoomInfo info = mc.getChatRoomInfo();
        if (info != null && IslandWarsNet.ROOM.equals(info.name()))
            return;
        mc.leaveChatRoom(); // (the server may still have us in a room the client has forgotten)
        mc.joinRoom(gui_root, IslandWarsNet.ROOM);
    }

    private static void pingAll() {
        for (String n : roomNicks())
            IslandWarsNet.ping(n);
    }

    private void fillPlayers() {
        Map<String, String> infos = IslandWarsNet.infos();
        long now = System.currentTimeMillis();
        var f = Skin.getSkin().getMultiColumnComboBoxData().font();
        for (String n : roomNicks()) {
            String info = infos.get(n);
            String island, state;
            if (info == null) {
                island = "(no answer yet)";
                state = "";
            } else {
                String[] p = info.split(" ");
                long shield = p.length > 0 ? Long.parseLong(p[0]) : 0;
                int size = p.length > 1 ? Integer.parseInt(p[1]) : 0;
                island = IslandUpgrades.SIZE_METERS[Math.clamp(size, 0,
                        IslandUpgrades.maxSize())] + " m, upgrades " + (p.length > 2 ? p[2] : "?");
                state = shield > now ? "shielded" : p.length > 3 && p[3].equals("1") ? "in a game" : "can be raided";
            }
            players.addRow(new Row<>(List.of(new Label(n, f, NICK), new Label(island, f, 220), new Label(state, f,
                    120)), n));
        }
    }

    private void reopen() {
        IslandWarsNet.setOnChange(null);
        IslandWarsNet.setOnClose(null);
        remove();
        gui_root.addModalForm(new IslandWarsForm(gui_root, lobby, network));
    }

    @Override
    protected void doCancel() {
        IslandWarsNet.setOnChange(null);
        IslandWarsNet.setOnClose(null);
    }

    /** A stay on one's own island to build it: single player, the island's tribe and the island as it stands. */
    private void buildHome() {
        HomeIsland h = IslandWarsNet.myIsland();
        IslandWarsSetup s = IslandWarsSetup.home(h);
        WorldParameters params = WorldParameters.builder().initialGameSpeed(2).mapcode("island-wars").initialUnitCount(
                6).maxUnitCount(1000).mapSize(Math.min(3, h.size)).mode(GameMode.ISLAND_WARS).maxBuildingCount(
                        h.buildingCap()).extended(true).islandWars(s.encode()).build();
        String[] ai_names = new String[MatchmakingServerInterface.MAX_PLAYERS];
        for (int i = 0; i < ai_names.length; i++)
            ai_names[i] = "Driftwood";
        Landscape.TerrainType terrain = h.terrain == 1 ? Landscape.TerrainType.VIKING : Landscape.TerrainType.NATIVE;
        // the woods and quarries one has cut are still cut, till they grow back (HomeIsland.REGROW_MILLIS)
        float left = h.resourcesLeft(System.currentTimeMillis());
        h.save();
        IslandWarsNet.setOnChange(null);
        remove();
        GameNetwork gn = Menu.startNewGame(network, gui_root, null, params, new DefaultInGameInfo(),
                new Menu.DefaultWorldInitAction(), null, h.metersPerWorld(), terrain, .5f, .6f * left, .5f * left,
                h.seed, false, ai_names, 2);
        gn.getClient().setUnitInfo(1, new UnitInfo());
        gn.getClient().getServerInterface().setPlayerSlot(0, PlayerSlot.HUMAN, Math.clamp(h.race, 0, 1), 0, true,
                PlayerSlot.AI_NONE);
        gn.getClient().getServerInterface().setPlayerSlot(1, PlayerSlot.AI, Math.clamp(h.race, 0, 1), 0, true,
                PlayerSlot.AI_NEUTRAL_CAMPAIGN);
        gn.getClient().getServerInterface().startServer();
    }
}
