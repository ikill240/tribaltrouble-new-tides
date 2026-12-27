package com.oddlabs.tt.islandwars;

import com.oddlabs.matchmaking.GameModeOption;
import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.gamemode.GameModeRules;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.ExtendedResources;
import com.oddlabs.tt.model.LandBuilding;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.ResearchContainer;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.SupplyContainer;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.AdvancedAI;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.player.PlayerInfo;
import com.oddlabs.tt.viewer.WorldViewer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Island Wars (game mode). Sets each tribe up from its island's upgrades in place of the custom game settings, puts a
 * raided island's buildings back where they stand at home, gives the islander an AI that defends for him until he
 * takes command, runs the raid's clock and measures what it destroyed. Everything here is simulation and the same on
 * every computer; the islands themselves are only touched by IslandWarsClient once the game is over.
 */
public final class IslandWarsRules implements GameModeRules {
    /** The setup and the raid of the game running now (one game at a time per computer). */
    private static @Nullable IslandWarsSetup setup;
    private static @Nullable Raid raid;

    public static @Nullable IslandWarsSetup currentSetup() {
        return setup;
    }

    public static @Nullable Raid currentRaid() {
        return raid;
    }

    @Override
    public @NonNull List<@NonNull GameModeOption> getOptions() {
        return List.of();
    }

    @Override
    public boolean isPlayerAlive(@NonNull Player player) {
        IslandWarsSetup s = setup;
        if (s != null && s.kind == IslandWarsSetup.HOME)
            return true; // a stay at home never ends by itself
        Raid r = raid;
        if (r != null && r.world == player.getWorld()) {
            int slot = r.slotOf(player);
            if (slot == r.defender)
                return !r.over || !r.attackerWon();
            if (slot == r.attacker)
                return r.over ? r.attackerWon() : true;
        }
        int units = player.getUnitCountContainer().getNumSupplies();
        return units > 0 || player.hasActiveChieftain() || player.getQuarters() != null;
    }

    @Override
    public void onGameStart(@NonNull WorldViewer viewer) {
        onWorldStart(viewer.getWorld(), null);
        IslandWarsClient.gameStarted(viewer);
    }

    @Override
    public @NonNull String describe() {
        Raid r = raid;
        return r != null ? r.status : "";
    }

    @Override
    public void onWorldStart(@NonNull World world, @Nullable Consumer<@NonNull String> status) {
        raid = null;
        setup = IslandWarsSetup.decode(world.getIslandWars());
        IslandWarsSetup s = setup;
        if (s == null)
            return;
        Player[] players = world.getPlayers();
        for (int i = 0; i < players.length; i++)
            if (s.hasSlot(i) && players[i].getPlayerInfo().getTeam() != PlayerInfo.TEAM_NEUTRAL)
                applyUpgrades(players[i], s.upgrades(i), s, i);
        if ((s.kind == IslandWarsSetup.RAID || s.kind == IslandWarsSetup.HOME) && s.defender >= 0
                && s.defender < players.length) {
            Player islander = players[s.defender];
            raise(islander, s.buildings, s.upgrades(s.defender)[IslandUpgrades.MASONS]);
            if (s.buildings.length == 0 && islander.getAI() == null) { // a bare island: its quarters and armory at least
                int gx = UnitGrid.toGridCoordinate(islander.getStartX()), gy = UnitGrid.toGridCoordinate(
                        islander.getStartY());
                islander.buildBuilding(Race.BUILDING_QUARTERS, gx, gy);
                islander.buildBuilding(Race.BUILDING_ARMORY, gx, gy);
            }
            if (s.kind == IslandWarsSetup.RAID && islander.getStandbyAI() == null) // a human islander: his AI defends till he takes command
                islander.setAI(new AdvancedAI(islander, null, AdvancedAI.DIFFICULTY_HARD, false, -1));
        }
        if (s.kind == IslandWarsSetup.RAID && s.attacker >= 0 && s.attacker < players.length
                && s.defender < players.length) {
            raid = new Raid(world, s, status);
            world.getAnimationManagerRealTime().registerAnimation(raid); // ten minutes at normal speed
        }
    }

    /** What a tribe's upgrades give it beyond its starting people (those come with its UnitInfo). */
    private static void applyUpgrades(@NonNull Player p, int @NonNull [] up, @NonNull IslandWarsSetup s, int slot) {
        for (int l = 0; l < up[IslandUpgrades.VETERANS]; l++) {
            p.upgrade(ResearchContainer.ARMOR);
            p.upgrade(ResearchContainer.RANGE);
        }
        if (up[IslandUpgrades.CHIEF_HALL] >= 2) // the hall's second level: a hardier chieftain
            p.upgrade(ResearchContainer.VIGOR);
        int gx = UnitGrid.toGridCoordinate(p.getStartX()), gy = UnitGrid.toGridCoordinate(p.getStartY());
        if (s.kind == IslandWarsSetup.MATCH && p.getAI() == null) // a human starts with his towers too (AIs build theirs from UnitInfo)
            for (int t = 0; t < up[IslandUpgrades.WATCHTOWERS]; t++)
                p.buildBuilding(Race.BUILDING_TOWER, gx + 6 * ((t & 1) * 2 - 1), gy + 6 * ((t & 2) - 1));
        if (up[IslandUpgrades.STOREHOUSE] > 0 && slot != s.attacker) {
            int lv = up[IslandUpgrades.STOREHOUSE];
            int[] stock = {20 * lv, 10 * lv, 5 * lv};
            for (Selectable<?> sel : p.getUnits().getSet())
                if (sel instanceof Building b && !b.isDead() && b.getTemplate() == p.getRace().getBuildingTemplate(
                        Race.BUILDING_ARMORY))
                    for (int i = 0; i < stock.length; i++) {
                        SupplyContainer c = b.getSupplyContainer(ExtendedResources.STORES[i]);
                        if (c != null && stock[i] > 0)
                            stock[i] -= c.increaseSupply(stock[i]);
                    }
        }
    }

    /** The island's buildings, back where they stand at home, in their materials (at least what the masons give). */
    private static void raise(@NonNull Player p, int @NonNull [] b, int masons) {
        int gx = UnitGrid.toGridCoordinate(p.getStartX()), gy = UnitGrid.toGridCoordinate(p.getStartY());
        for (int i = 0; i + 3 < b.length; i += 4) {
            int type = b[i];
            if (type < 0 || type >= Race.NUM_BUILDINGS || type == Race.BUILDING_SHIP || type == Race.BUILDING_BRIDGE)
                continue;
            Building built = p.buildBuilding(type, gx + Math.clamp(b[i + 1], -200, 200), gy + Math.clamp(b[i + 2], -200,
                    200));
            int tier = Math.clamp(Math.max(b[i + 3], masons), 0, 3);
            if (built instanceof LandBuilding lb && tier > 0 && p.getWorld().isExtended())
                lb.setTier(tier);
        }
    }

    /** A building's worth to a raid: the quarters, armory and hall most, then towers. */
    static int worth(@NonNull Building b) {
        int id = b.getTemplate().getTemplateID();
        return id == Race.BUILDING_QUARTERS || id == Race.BUILDING_ARMORY
                || id == Race.BUILDING_HALL ? 3 : id == Race.BUILDING_TOWER || id == Race.BUILDING_FORGE ? 2 : 1;
    }

    /** The island's buildings as they stand now, for saving it: {template, dx, dy, tier} each. */
    public static int @NonNull [] layout(@NonNull Player p) {
        int gx = UnitGrid.toGridCoordinate(p.getStartX()), gy = UnitGrid.toGridCoordinate(p.getStartY());
        List<Integer> l = new ArrayList<>();
        for (Selectable<?> s : p.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.isComplete()
                    && b.getTemplate().getTemplateID() != Race.BUILDING_BRIDGE
                    && b.getTemplate().getTemplateID() != Race.BUILDING_SHIP) {
                        l.add(b.getTemplate().getTemplateID());
                        l.add(b.getGridX() - gx);
                        l.add(b.getGridY() - gy);
                        l.add(b.getTier());
                    }
        int[] a = new int[l.size()];
        for (int i = 0; i < a.length; i++)
            a[i] = l.get(i);
        return a;
    }

    /** A raid under way: its clock, and how much of the island lies in ruins. */
    public static final class Raid implements Animated {
        final @NonNull World world;
        public final int attacker, defender;
        private final @NonNull IslandWarsSetup setup;
        private final @Nullable Consumer<@NonNull String> status_out;
        private final List<Building> island = new ArrayList<>();
        private int total_worth;
        private float time;
        private float next_check;
        private boolean over;
        private float damage;
        private @NonNull String status = "";

        Raid(@NonNull World world, @NonNull IslandWarsSetup setup, @Nullable Consumer<@NonNull String> status_out) {
            this.world = world;
            this.setup = setup;
            this.attacker = setup.attacker;
            this.defender = setup.defender;
            this.status_out = status_out;
            Player islander = world.getPlayers()[defender];
            for (Selectable<?> s : islander.getUnits().getSet())
                if (s instanceof Building b && !b.isDead() && b.getTemplate().getTemplateID() != Race.BUILDING_SHIP) {
                    island.add(b);
                    total_worth += worth(b);
                }
        }

        int slotOf(@NonNull Player p) {
            Player[] players = world.getPlayers();
            for (int i = 0; i < players.length; i++)
                if (players[i] == p)
                    return i;
            return -1;
        }

        public boolean isOver() {
            return over;
        }

        /** How much of the island lies in ruins, 0..1. */
        public float getDamage() {
            return damage;
        }

        /** The raid counts as won at half the island destroyed. */
        public boolean attackerWon() {
            return damage >= .5f;
        }

        public float getTimeLeft() {
            return Math.max(0f, IslandWarsSetup.RAID_SECONDS - time);
        }

        /** What the raiders carry off: the island's lootable treasury times the share destroyed. */
        public int @NonNull [] loot() {
            int[] l = new int[3];
            for (int i = 0; i < 3; i++)
                l[i] = (int) (setup.loot[i] * Math.min(1f, damage));
            return l;
        }

        public @NonNull String getStatus() {
            return status;
        }

        public @NonNull IslandWarsSetup getSetup() {
            return setup;
        }

        @Override
        public void animate(float t) {
            if (over)
                return;
            time += t;
            if (time < next_check)
                return;
            next_check = time + 1f;
            int lost = 0;
            for (Building b : island)
                if (b.isDead())
                    lost += worth(b);
            damage = total_worth == 0 ? 0f : lost / (float) total_worth;
            Player raider = world.getPlayers()[attacker];
            boolean raiders_left = false;
            for (Selectable<?> s : raider.getUnits().getSet())
                if (s instanceof Unit u && !u.isDead()) {
                    raiders_left = true;
                    break;
                }
            if (time >= IslandWarsSetup.RAID_SECONDS || !raiders_left || damage >= .999f)
                over = true;
            int secs = (int) getTimeLeft();
            String text = (over ? "Raid over: " : "Raid: ") + Math.round(damage * 100f) + "% of " + setup.name(
                    defender) + "'s island destroyed" + (over ? "" : " - " + secs / 60 + ":" + (secs % 60 < 10 ? "0" : "") + secs % 60 + " left");
            if (!text.equals(status)) {
                status = text;
                if (status_out != null)
                    status_out.accept(text);
            }
        }
    }
}
