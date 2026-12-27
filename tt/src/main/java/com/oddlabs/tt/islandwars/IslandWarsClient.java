package com.oddlabs.tt.islandwars;

import com.oddlabs.matchmaking.GameMode;
import com.oddlabs.matchmaking.Profile;
import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.gui.GUIRoot;
import com.oddlabs.tt.gui.HorizButton;
import com.oddlabs.tt.gui.ObjectiveBanner;
import com.oddlabs.tt.net.Network;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.viewer.WorldViewer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * Island Wars on this computer, in the game: the raid's banner, the islander's "take command" / "let the AI defend"
 * button, the raider's computer asking the AI to take over an islander who has gone quiet (left), saving the island
 * while one builds at home, and settling the game into the local island once it is over (prizes, loot, the shield).
 */
public final class IslandWarsClient {
    private static @Nullable WorldViewer viewer;
    private static boolean settled;
    private static @Nullable HomeIsland home; // HOME: the island being built on

    private IslandWarsClient() {
    }

    /** This computer's profile name (or what the game called this tribe). */
    static @NonNull String localNick(@NonNull IslandWarsSetup s, int slot) {
        Profile p = Network.getMatchmakingClient().getProfile();
        return p != null ? p.getNick() : s.name(slot);
    }

    static int slotOf(@NonNull WorldViewer v, @NonNull Player p) {
        Player[] players = v.getWorld().getPlayers();
        for (int i = 0; i < players.length; i++)
            if (players[i] == p)
                return i;
        return -1;
    }

    public static void gameStarted(@NonNull WorldViewer v) {
        IslandWarsSetup s = IslandWarsRules.currentSetup();
        viewer = v;
        settled = false;
        home = null;
        if (s == null)
            return;
        GUIRoot root = v.getGUIRoot();
        int me = slotOf(v, v.getLocalPlayer());
        if (s.kind == IslandWarsSetup.HOME) {
            home = HomeIsland.load(localNick(s, me), s.race);
            ObjectiveBanner banner = new ObjectiveBanner(root, "Your home island");
            banner.setText(
                    "Build your island as you want raiders to find it: up to " + home.buildingCap() + " buildings. It is saved as you go.");
            root.addChild(banner);
            v.getWorld().getAnimationManagerRealTime().registerAnimation(new HomeSaver(v, home));
            return;
        }
        if (s.kind != IslandWarsSetup.RAID)
            return;
        ObjectiveBanner banner = new ObjectiveBanner(root, "Raid on " + s.name(s.defender) + "'s island");
        root.addChild(banner);
        HorizButton take = new HorizButton("Take command", 160);
        HorizButton hand = new HorizButton("Let the AI defend", 160);
        boolean islander = me == s.defender;
        if (islander) {
            take.setPos(root.getWidth() - 170, root.getHeight() - 120);
            hand.setPos(root.getWidth() - 170, root.getHeight() - 120);
            take.addMouseClickListener((_, _, _, _) -> v.getPeerHub().getPlayerInterface().islandWarsControl(0));
            hand.addMouseClickListener((_, _, _, _) -> v.getPeerHub().getPlayerInterface().islandWarsControl(1));
        }
        v.getWorld().getAnimationManagerRealTime().registerAnimation(new RaidWatch(v, s, banner, islander ? take : null,
                islander ? hand : null));
    }

    /** Called when the game ends for this computer (won or lost). */
    public static void gameEnded(@NonNull WorldViewer v, boolean won) {
        if (v.getWorld().getGameMode() != GameMode.ISLAND_WARS || settled)
            return;
        IslandWarsSetup s = IslandWarsRules.currentSetup();
        if (s == null || s.kind == IslandWarsSetup.HOME)
            return;
        if (s.kind == IslandWarsSetup.RAID) {
            IslandWarsRules.Raid r = IslandWarsRules.currentRaid();
            if (r != null)
                settleRaid(v, s, r);
            return;
        }
        settled = true;
        int me = slotOf(v, v.getLocalPlayer());
        HomeIsland h = HomeIsland.load(localNick(s, me), 0);
        StringBuilder against = new StringBuilder();
        for (int i = 0; i < v.getWorld().getPlayers().length; i++)
            if (i != me && s.hasSlot(i))
                against.append(against.isEmpty() ? "" : ",").append(s.name(i));
        h.earn(won ? 'W' : 'P', won ? new int[]{80, 1, 6} : new int[]{25, 0, 2}, against.toString(),
                System.currentTimeMillis());
        h.save();
    }

    private static void settleRaid(@NonNull WorldViewer v, @NonNull IslandWarsSetup s,
            IslandWarsRules.@NonNull Raid r) {
        if (settled)
            return;
        settled = true;
        int me = slotOf(v, v.getLocalPlayer());
        long now = System.currentTimeMillis();
        int[] loot = r.loot();
        if (me == s.attacker) {
            HomeIsland h = HomeIsland.load(localNick(s, me), 0);
            h.earn('R', loot, s.name(s.defender), now);
            h.save();
        } else if (me == s.defender) {
            HomeIsland h = HomeIsland.load(localNick(s, me), s.race);
            h.lose(loot, s.name(s.attacker), now);
            if (!r.attackerWon())
                h.earn('D', new int[]{40, 0, 2}, s.name(s.attacker), now);
            if (r.getDamage() >= HomeIsland.SHIELD_DAMAGE)
                h.shield_until = now + HomeIsland.SHIELD_MILLIS;
            h.save();
        }
    }

    /** HOME: the island is saved every few seconds while one builds on it. */
    private static final class HomeSaver implements Animated {
        private final @NonNull WorldViewer v;
        private final @NonNull HomeIsland island;
        private float next = 5f, time;
        private final float left_at_start;
        private int trees_at_start = -1;

        HomeSaver(@NonNull WorldViewer v, @NonNull HomeIsland island) {
            this.v = v;
            this.island = island;
            left_at_start = Math.max(.25f, 1f - island.depletion / 100f);
        }

        @Override
        public void animate(float t) {
            time += t;
            if (trees_at_start < 0)
                trees_at_start = countTrees(v);
            if (time < next)
                return;
            next = time + 5f;
            boolean changed = false;
            if (trees_at_start > 0) { // the share of the woods cut so far, added to what was cut before
                float now = countTrees(v) / (float) trees_at_start;
                int used = Math.round(100f * (1f - left_at_start * Math.min(1f, now)));
                if (used != island.depletion) {
                    island.setDepletion(used, System.currentTimeMillis());
                    changed = true;
                }
            }
            int[] b = IslandWarsRules.layout(v.getLocalPlayer());
            if (b.length / 4 > island.buildingCap()) { // over the cap: only the first ones are kept
                int[] k = new int[island.buildingCap() * 4];
                System.arraycopy(b, 0, k, 0, k.length);
                b = k;
            }
            if (!java.util.Arrays.equals(b, island.buildings)) {
                island.buildings = b;
                changed = true;
            }
            if (changed)
                island.save();
        }
    }

    private static int countTrees(@NonNull WorldViewer v) {
        int[] n = {0};
        v.getWorld().getTreeRoot().visit(new com.oddlabs.tt.landscape.TreeNodeVisitor() {
            @Override
            public void visitLeaf(com.oddlabs.tt.landscape.@NonNull TreeLeaf tree_leaf) {
                tree_leaf.visitTrees(this);
            }

            @Override
            public void visitNode(com.oddlabs.tt.landscape.@NonNull TreeGroup tree_group) {
                tree_group.visitChildren(this);
            }

            @Override
            public void visitTree(com.oddlabs.tt.landscape.@NonNull TreeSupply tree_supply) {
                if (!tree_supply.isEmpty() && !tree_supply.isDead())
                    n[0]++;
            }
        });
        return n[0];
    }

    /** RAID: the banner, the islander's button, the raider asking the AI to take over a silent islander. */
    private static final class RaidWatch implements Animated {
        private final @NonNull WorldViewer v;
        private final @NonNull IslandWarsSetup s;
        private final @NonNull ObjectiveBanner banner;
        private final @Nullable HorizButton take, hand;
        private float time, next_ask = 10f;

        RaidWatch(@NonNull WorldViewer v, @NonNull IslandWarsSetup s, @NonNull ObjectiveBanner banner,
                @Nullable HorizButton take, @Nullable HorizButton hand) {
            this.v = v;
            this.s = s;
            this.banner = banner;
            this.take = take;
            this.hand = hand;
        }

        @Override
        public void animate(float t) {
            time += t;
            IslandWarsRules.Raid r = IslandWarsRules.currentRaid();
            if (r == null)
                return;
            Player islander = v.getWorld().getPlayers()[s.defender];
            String who = islander.getStandbyAI() == null ? "" : islander.isAIAsleep() ? "\n" + s.name(
                    s.defender) + " commands the defence" : "\nThe island's AI defends it";
            banner.setText(
                    r.getStatus() + who + "\nLoot so far: " + r.loot()[0] + " gold, " + r.loot()[1] + " diamonds, " + r.loot()[2] + " crystal");
            if (take != null && hand != null) {
                boolean asleep = islander.isAIAsleep();
                GUIRoot root = v.getGUIRoot();
                if (asleep && take.getParent() != null)
                    take.remove();
                if (!asleep && take.getParent() == null && !r.isOver())
                    root.addChild(take);
                if (!asleep && hand.getParent() != null)
                    hand.remove();
                if (asleep && hand.getParent() == null && !r.isOver())
                    root.addChild(hand);
            }
            int me = slotOf(v, v.getLocalPlayer());
            if (me == s.attacker && time >= next_ask && !r.isOver()) { // the islander has left (or stopped): his AI takes over
                next_ask = time + 10f;
                if (islander.isAIAsleep() && islander.secondsSinceOrder() >= Player.TAKE_OVER_SILENCE)
                    v.getPeerHub().getPlayerInterface().islandWarsControl(100 + s.defender);
            }
            if (r.isOver())
                settleRaid(v, s, r);
        }
    }
}
