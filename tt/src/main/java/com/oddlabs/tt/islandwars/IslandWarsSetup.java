package com.oddlabs.tt.islandwars;

import com.oddlabs.tt.player.UnitInfo;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Island Wars: what one game is - a stay on one's own island to build it up (HOME), a raid on another player's island
 * (RAID), or a match started from every tribe's upgrades (MATCH) - as one line of text that travels with the world
 * parameters to every player, so every computer sets the world up alike.
 */
public final class IslandWarsSetup {
    public static final int HOME = 0, RAID = 1, MATCH = 2;
    /** How long a raid lasts (seconds). */
    public static final float RAID_SECONDS = 600f;
    /** The war band a raid lands with before upgrades. */
    public static final int RAID_BASE_BAND = 10;

    public int kind;
    public int defender = -1; // the islander's slot (HOME: the player's own)
    public int attacker = -1;
    public int race; // the island's tribe
    public int @NonNull [] buildings = new int[0];
    public final int @NonNull [] loot = new int[3];
    private final Map<Integer, int[]> upgrades = new LinkedHashMap<>();
    private final Map<Integer, String> names = new LinkedHashMap<>();

    public int @NonNull [] upgrades(int slot) {
        int[] u = upgrades.get(slot);
        return u != null ? u : new int[IslandUpgrades.NUM];
    }

    public void setUpgrades(int slot, int @NonNull [] levels, @NonNull String name) {
        int[] u = new int[IslandUpgrades.NUM];
        for (int i = 0; i < u.length && i < levels.length; i++)
            u[i] = Math.clamp(levels[i], 0, IslandUpgrades.maxLevel(i));
        upgrades.put(slot, u);
        names.put(slot, name.replace('|', '_').replace('=', '_'));
    }

    public @NonNull String name(int slot) {
        return names.getOrDefault(slot, "?");
    }

    public boolean hasSlot(int slot) {
        return upgrades.containsKey(slot);
    }

    public static @NonNull IslandWarsSetup home(@NonNull HomeIsland island) {
        IslandWarsSetup s = new IslandWarsSetup();
        s.kind = HOME;
        s.defender = 0;
        s.race = island.race;
        s.buildings = island.buildings.clone();
        s.setUpgrades(0, island.upgrades, island.nick);
        return s;
    }

    /** A raid by the attacker (slot 0) on the island (slot 1). */
    public static @NonNull IslandWarsSetup raid(@NonNull HomeIsland island, int @NonNull [] attacker_upgrades,
            @NonNull String attacker, boolean island_suspicious) {
        IslandWarsSetup s = new IslandWarsSetup();
        s.kind = RAID;
        s.attacker = 0;
        s.defender = 1;
        s.race = island.race;
        s.buildings = island.buildings.clone();
        s.setUpgrades(0, attacker_upgrades, attacker);
        s.setUpgrades(1, island_suspicious ? new int[IslandUpgrades.NUM] : island.upgrades, island.nick);
        int[] l = island.lootable();
        System.arraycopy(l, 0, s.loot, 0, 3);
        return s;
    }

    /** How a tribe starts: {peons, rock, iron, chicken warriors, towers} and whether it has its base. */
    public @NonNull UnitInfo unitInfo(int slot) {
        int[] up = upgrades(slot);
        int[] st = IslandUpgrades.start(up);
        boolean chief = up[IslandUpgrades.CHIEF_HALL] > 0;
        return switch (kind) {
            case RAID -> slot == attacker ? new UnitInfo(false, false, 0, 0, chief, 0,
                    RAID_BASE_BAND + 4 * up[IslandUpgrades.RAIDING_FLEET] + st[1],
                    st[2] + up[IslandUpgrades.RAIDING_FLEET], st[3]) : new UnitInfo(buildings.length == 0,
                            buildings.length == 0, 0, 0, chief, st[0], st[1], st[2], st[3]);
            case HOME -> new UnitInfo(buildings.length == 0, buildings.length == 0, 0, 0, true, st[0] + 4, 0, 0, 0);
            default -> new UnitInfo(true, true, 0, st[4], chief, st[0], st[1], st[2], st[3]);
        };
    }

    public @NonNull String encode() {
        StringBuilder sb = new StringBuilder("iw1");
        sb.append("|k=").append(kind).append("|d=").append(defender).append("|a=").append(attacker).append(
                "|r=").append(race);
        sb.append("|b=").append(HomeIsland.ints(buildings)).append("|l=").append(HomeIsland.ints(loot));
        for (Map.Entry<Integer, int[]> e : upgrades.entrySet())
            sb.append("|u").append(e.getKey()).append('=').append(HomeIsland.ints(e.getValue()));
        for (Map.Entry<Integer, String> e : names.entrySet())
            sb.append("|n").append(e.getKey()).append('=').append(e.getValue());
        return sb.toString();
    }

    public static @Nullable IslandWarsSetup decode(@NonNull String text) {
        if (!text.startsWith("iw1"))
            return null;
        IslandWarsSetup s = new IslandWarsSetup();
        for (String part : text.split("\\|")) {
            int eq = part.indexOf('=');
            if (eq <= 0)
                continue;
            String k = part.substring(0, eq), v = part.substring(eq + 1);
            try {
                switch (k) {
                    case "k" -> s.kind = Integer.parseInt(v);
                    case "d" -> s.defender = Integer.parseInt(v);
                    case "a" -> s.attacker = Integer.parseInt(v);
                    case "r" -> s.race = Integer.parseInt(v);
                    case "b" -> {
                        int[] b = HomeIsland.ints(v);
                        s.buildings = b.length % 4 == 0 ? b : new int[0];
                    }
                    case "l" -> {
                        int[] l = HomeIsland.ints(v);
                        for (int i = 0; i < 3 && i < l.length; i++)
                            s.loot[i] = Math.max(0, l[i]);
                    }
                    default -> {
                        if (k.charAt(0) == 'u')
                            s.upgrades.put(Integer.parseInt(k.substring(1)), HomeIsland.ints(v));
                        else if (k.charAt(0) == 'n')
                            s.names.put(Integer.parseInt(k.substring(1)), v);
                    }
                }
            } catch (RuntimeException e) {
                // a bad part is left out
            }
        }
        for (Map.Entry<Integer, int[]> e : s.upgrades.entrySet()) { // within bounds, whatever was sent
            int[] u = new int[IslandUpgrades.NUM];
            for (int i = 0; i < u.length && i < e.getValue().length; i++)
                u[i] = Math.clamp(e.getValue()[i], 0, IslandUpgrades.maxLevel(i));
            e.setValue(u);
        }
        return s;
    }
}
