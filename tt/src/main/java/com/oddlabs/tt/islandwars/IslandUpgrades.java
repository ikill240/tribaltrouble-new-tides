package com.oddlabs.tt.islandwars;

import org.jspecify.annotations.NonNull;

/**
 * Island Wars: what a home island's upgrades are, what they cost and what they do. In an Island Wars game they take
 * the place of the custom game settings - each tribe starts the way its own island's upgrades say. They are bought
 * with the island's gold, diamonds and crystal (won in Island Wars games and raids) and cost far more than the
 * campaign's home research.
 */
public final class IslandUpgrades {
    public static final int SETTLERS = 0;   // +2 peons at the start per level
    public static final int WAR_BAND = 1;   // +2 warriors at the start per level (iron from level 3)
    public static final int STOREHOUSE = 2; // +20 wood, +10 rock, +5 iron in the armory at the start per level
    public static final int VETERANS = 3;   // the armor and range research start one level higher per level
    public static final int WATCHTOWERS = 4; // a tower more at the start per level (and on the island in raids)
    public static final int CHIEF_HALL = 5; // the chieftain is there from the start (level 2: with his magic ready)
    public static final int RAIDING_FLEET = 6; // a raid lands 4 more warriors per level
    public static final int MASONS = 7;     // the island's buildings stand in stone (level 1), then iron (2), then runes (3) in raids
    public static final int NUM = 8;

    private static final int[] MAX = {5, 5, 5, 3, 3, 2, 5, 3};
    private static final String[] KEYS = {"settlers", "war_band", "storehouse", "veterans", "watchtowers", "chief_hall", "raiding_fleet", "masons"};
    // the first level's {gold, diamonds, crystal}; each further level costs as much again plus half (rounded up)
    private static final int[][] BASE = {{120, 0, 4}, {160, 1, 4}, {140, 0, 6}, {240, 2, 8}, {200, 1, 6}, {300, 3, 10}, {180, 1, 6}, {260, 3, 8}};

    /** The island's size: 256 m, 512 m, 1 km, 2 km. */
    public static final int[] SIZE_METERS = {256, 512, 1024, 2048};
    /** How many buildings the island holds at each size. */
    public static final int[] SIZE_BUILDINGS = {14, 26, 42, 64};
    private static final int[][] SIZE_COST = {{0, 0, 0}, {400, 4, 12}, {1200, 12, 30}, {3000, 30, 80}};

    private IslandUpgrades() {
    }

    public static int maxLevel(int upgrade) {
        return MAX[upgrade];
    }

    public static @NonNull String key(int upgrade) {
        return KEYS[upgrade];
    }

    /** {gold, diamonds, crystal} for the given next level (0 = the first). */
    public static int @NonNull [] cost(int upgrade, int level) {
        int[] c = BASE[upgrade].clone();
        for (int l = 0; l < level; l++)
            for (int i = 0; i < 3; i++)
                c[i] = c[i] + (c[i] + 1) / 2;
        return c;
    }

    /** {gold, diamonds, crystal} to grow the island to the given size level (1..3). */
    public static int @NonNull [] sizeCost(int size_level) {
        return SIZE_COST[size_level].clone();
    }

    public static int maxSize() {
        return SIZE_METERS.length - 1;
    }

    /** The start a tribe gets from its upgrades: {peons, rock, iron, chicken warriors, towers}. */
    public static int @NonNull [] start(int @NonNull [] levels) {
        int peons = 6 + 2 * levels[SETTLERS];
        int band = 2 * levels[WAR_BAND];
        int iron = levels[WAR_BAND] >= 3 ? band / 2 : 0;
        int chicken = levels[WAR_BAND] >= 5 ? 2 : 0;
        return new int[]{peons, band - iron, iron - chicken, chicken, levels[WATCHTOWERS]};
    }
}
