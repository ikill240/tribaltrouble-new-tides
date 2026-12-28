package com.oddlabs.tt.model;

import com.oddlabs.tt.player.Player;

/**
 * Extended rules: an upgrade researched at an armory. Ordering it (deployUnits with a RESEARCH_* type, so no new
 * network message is needed) pays the cost from the armory's stores and starts the timer; cancelling refunds it.
 * When it finishes the owner's upgrade level goes up (Player.upgrade).
 */
public final class ResearchContainer extends DeployContainer {
    public static final int ARMOR = 0;
    public static final int SPEED = 1;
    public static final int TOOLS = 2;
    public static final int RANGE = 3;
    public static final int GROWTH = 4; // quarters: peons are born faster
    public static final int TOWER_RANGE = 5; // tower: warriors inside throw further
    public static final int TOWER_ARMOR = 6; // tower: shrugs off some hits
    public static final int BLESSING = 7; // shrine: wider, stronger healing
    public static final int LORE = 8; // shrine: the chieftain's magic recharges faster
    public static final int WALLS = 9; // palisade: palisades and shrines shrug off some hits
    public static final int RACE_1 = 10; // hall: Natives' Poison Tips / Vikings' Fire Axes
    public static final int RACE_2 = 11; // hall: Natives' Herbal Remedies / Vikings' Battle Fury
    public static final int SMITHING = 12; // armory: warriors' blows sometimes deal +1 damage
    public static final int DRILL = 13; // armory: warriors are trained faster
    public static final int STURDY = 14; // quarters: peons get more hit points
    public static final int BASKETS = 15; // quarters: peons walk faster
    public static final int VOLLEY = 16; // tower: warriors inside throw faster
    public static final int STAKES = 17; // palisade: palisades sting their attackers
    public static final int FOCUS = 18; // hall: the elemental spell costs fewer crystals and lasts longer
    public static final int PROSPECTING = 19; // hall: peons gather gold, crystal, herbs and coal faster
    public static final int VIGOR = 20; // quarters: the chieftain gets more hit points
    // the Blacksmith (the Forge, TT2): learning the special weapons, and an upgrade for each kind of weapon
    public static final int CRYSTAL_CRAFT = 21; // learn to make crystal weapons
    public static final int DIAMOND_CRAFT = 22; // learn to make diamond weapons (after crystal)
    public static final int ROCK_EDGE = 23; // rock weapons: +1 damage every 2nd blow (every blow at level 2)
    public static final int IRON_TEMPER = 24; // iron weapons: +10 % accuracy per level
    public static final int CHICKEN_BOUNCE = 25; // chicken weapons bounce on more often and further; +1 damage at level 3
    public static final int CRYSTAL_FACET = 26; // crystal splinters strike one more enemy per level
    public static final int DIAMOND_EDGE = 27; // diamond weapons: +1 damage per level, against walls too
    public static final int SHIP_OARS = 28; // ships sail 15 % faster per level
    public static final int SHIP_HULL = 29; // ships ignore every 4th (3rd) hit
    public static final int ARCANE_POWER = 30; // the chieftain's spells hit enemies 15 % harder per level
    public static final int COURAGE_MASTERY = 31; // Chief's Courage stacks 12 / 15 times, lasts 25 % longer per level
    public static final int FLEET = 32; // dock - the fleet may have 5 / 10 / 20 ships (1 without it)
    public static final int CARGO = 33; // dock - the campaign's ships carry more people and supplies from home
    public static final int BUILDINGS = 34; // quarters - the tribe may have 60 / 90 / 120 buildings (40 without it)
    public static final int ELITE_RANKS = 35; // hall - two of each elite at once, one more per level (up to five)
    public static final int ELITE_TRAINING = 36; // hall - elites earn their ranks 50 % / 100 % faster
    public static final int GREAT_TRIBE = 37; // quarters - the campaign tribe's population: 750 / 1000 on the far sea, 1500 / 2000 in the Rift (500 without it)
    public static final int BRIDGES = 38; // dock - peons learn to bridge water, shore to shore
    public static final int RUNE_REACH = 39; // totem / rune stone - its blessing reaches 2 cells further per level
    public static final int RUNE_MIGHT = 40; // a stronger blessing (Vikings: surer and faster blows; Natives: swifter, longer throws)
    public static final int RUNE_WARD = 41; // warriors close by are mended, 1 hit point every 4 s (2 s at level 2)
    // more walls at a time; the map and every enemy shown
    public static final int WALL_LIMIT = 42;
    public static final int FAR_SIGHT = 43;
    public static final int NUM_UPGRADES = 44;
    /** The highest level of any upgrade (see getMaxLevel). */
    public static final int MAX_LEVEL = 5;

    // cost per [upgrade][level][wood, rock, iron, rubber] and research seconds per level
    private static final int[][][] COSTS = {{{10, 0, 10, 0}, {20, 10, 20, 0}, {30, 20, 30, 0, 3}, {40, 30, 40, 0, 6, 0, 0, 3}, {50, 40, 50, 0, 10, 2, 0, 5, 1}}, // armor: +1 hit point for warriors - 5 levels
            {{15, 10, 0, 0}, {25, 20, 0, 0}, {35, 30, 0, 0, 2, 0, 3}, {45, 40, 0, 0, 5, 0, 6}, {55, 50, 0, 0, 8, 2, 8, 0, 1}}, // speed: +10 % movement (+5 % at levels 4 and 5)
            {{10, 10, 0, 0}, {20, 20, 0, 0}, {30, 30, 10, 0, 2}, {40, 40, 20, 0, 5}, {50, 50, 30, 0, 8, 2, 0, 0, 1}}, // tools: +25 % gathering
            {{15, 0, 10, 0}, {25, 0, 20, 2}, {35, 0, 30, 3, 0, 2}, {45, 0, 40, 4, 4, 4}, {55, 0, 50, 5, 8, 6, 0, 0, 1}}, // range: +1 m throwing range (+.5 m at levels 4 and 5)
            {{20, 10, 0, 0}, {30, 20, 0, 0}, {40, 30, 0, 2, 0, 0, 4}, {50, 40, 0, 4, 4, 0, 6}, {60, 50, 0, 6, 8, 2, 8}}, // growth: +30 % peon births
            {{10, 10, 5, 0}, {20, 20, 10, 0}, {30, 30, 20, 0, 4, 0, 0, 3}}, // tower range: +2 m from towers - 3 levels
            {{20, 20, 0, 0}, {30, 30, 10, 0}, {40, 40, 20, 0, 5, 0, 0, 3}}, // tower armor: ignores every 4th / 3rd hit
            {{10, 10, 10, 0}, {20, 20, 20, 0}, {30, 30, 30, 0, 4, 3, 4}}, // blessing: shrine radius +2 cells, +1 heal
            {{0, 10, 10, 2}, {0, 20, 20, 4}, {0, 30, 30, 6, 4, 4}}, // lore: +25 % magic recharge
            {{20, 10, 0, 0}, {30, 20, 0, 0}, {40, 40, 10, 0, 4}}, // walls: palisades / shrines ignore every 4th / 3rd hit
            null, null, // the race upgrades: RACE_COSTS
            {{10, 0, 15, 0}, {20, 0, 25, 0, 2}, {30, 0, 40, 0, 6, 0, 0, 4}}, // smithing: +1 damage every 3rd / 2nd / every blow
            {{15, 10, 0, 0}, {25, 20, 0, 0, 0, 0, 0, 3}, {35, 30, 0, 0, 4, 0, 0, 5}}, // drill: warriors trained 25 % / 50 % / 75 % faster
            {{15, 0, 0, 0, 0, 0, 3}, {25, 10, 0, 0, 0, 0, 5}, {35, 20, 0, 0, 3, 0, 7}}, // sturdy peons: +1 hit point
            {{20, 0, 0, 0}, {30, 10, 0, 0, 0, 0, 2}, {40, 20, 0, 0, 3, 0, 4}}, // baskets: peons +10 % speed
            {{10, 10, 10, 0}, {20, 20, 20, 0, 0, 0, 0, 3}, {30, 30, 30, 0, 4, 0, 0, 5}}, // volley: towers throw 20 % faster
            {{20, 10, 0, 0}, {30, 20, 5, 0}}, // stakes: palisades sting every other / every hit
            {{0, 0, 0, 0, 2, 3}, {0, 0, 0, 0, 4, 5}}, // focus: elemental spell -1 crystal, +30 % duration
            {{15, 10, 0, 0}, {25, 20, 5, 0, 2}, {35, 30, 10, 0, 6, 2}}, // prospecting: +30 % gathering of the new resources
            {{10, 0, 0, 2, 0, 0, 4}, {20, 0, 0, 4, 2, 0, 6}, {30, 0, 0, 6, 6, 2, 8}}, // vigor: chieftain +25 % hit points
            {{20, 10, 0, 0, 2, 4}}, // crystal craft
            {{30, 0, 15, 0, 4, 6, 0, 4, 2}}, // diamond craft (+2 diamonds)
            {{15, 15, 0, 0}, {25, 30, 0, 0, 2}, {35, 45, 0, 0, 5, 0, 0, 3}}, // rock edge - level 3 +1 more every 2nd blow
            {{10, 0, 15, 0}, {20, 0, 30, 0, 2}, {30, 0, 45, 0, 5, 0, 0, 4}}, // iron temper
            {{10, 0, 5, 5}, {20, 0, 10, 10}, {30, 0, 15, 15, 3}}, // chicken bounce
            {{15, 0, 0, 0, 0, 4}, {25, 0, 0, 0, 2, 8}, {35, 0, 0, 0, 5, 12}}, // crystal facet
            {{20, 0, 10, 0, 2, 4, 0, 2, 1}, {30, 0, 20, 0, 4, 6, 0, 4, 2}, {40, 0, 30, 0, 8, 8, 0, 6, 3}}, // diamond edge (+diamonds)
            {{20, 0, 5, 0}, {30, 0, 10, 0, 2}, {40, 0, 20, 0, 5}}, // oars
            {{20, 10, 10, 0}, {30, 20, 20, 0, 2}, {40, 30, 30, 0, 5, 0, 0, 3}}, // hull - every 2nd hit at level 3
            {{10, 10, 0, 0, 2, 4}, {20, 20, 0, 0, 4, 8}, {30, 30, 0, 0, 8, 12}}, // arcane power
            {{15, 10, 5, 0, 4, 2}, {25, 20, 10, 0, 6, 4}}, // courage mastery
            // [wood, rock, iron, chicken, gold, crystal, herbs, coal, diamond]
            {{30, 0, 10, 0, 4}, {40, 0, 20, 0, 8, 4}, {60, 0, 30, 0, 12, 8, 0, 0, 2}}, // fleet
            {{20, 10, 0, 0, 4}, {30, 20, 0, 0, 8, 2}, {40, 30, 10, 0, 12, 4, 0, 0, 2}}, // cargo
            {{30, 30, 0, 0, 6}, {40, 40, 10, 0, 10, 4}, {60, 60, 20, 0, 16, 8, 0, 0, 4}}, // buildings
            {{20, 10, 10, 0, 8, 2}, {30, 20, 20, 0, 14, 4, 0, 0, 1}, {40, 30, 30, 0, 20, 8, 0, 0, 2}}, // elite ranks
            {{20, 0, 10, 0, 6, 2}, {30, 0, 20, 0, 12, 4, 0, 0, 1}}, // elite training
            {{60, 40, 10, 0, 10, 4}, {80, 60, 20, 0, 16, 6, 0, 0, 1}, {100, 80, 30, 0, 24, 10, 0, 0, 2}, {140, 100, 40, 0, 32, 14, 0, 0, 4}}, // great tribe
            {{45, 30, 14, 0, 8, 1}}, // bridges
            {{15, 20, 0, 0, 2, 1}, {25, 35, 5, 0, 4, 2}, {35, 50, 10, 0, 6, 4, 0, 0, 1}}, // rune reach
            {{10, 15, 10, 0, 3, 2}, {20, 25, 20, 0, 6, 4, 0, 2}, {30, 35, 30, 0, 10, 6, 0, 4, 2}}, // rune might
            {{15, 10, 0, 0, 2, 1, 4}, {25, 20, 10, 0, 5, 3, 8, 0, 1}}, // rune ward
            {{40, 20, 0, 0}, {60, 40, 10, 0, 2}, {80, 60, 20, 0, 4, 2}, {120, 90, 30, 0, 8, 4, 0, 0, 1}}, // wall limit
            {{200, 200, 200, 200, 100, 100, 200, 200, 100}}, // far sight
    };
    // the race upgrades, [natives / vikings][upgrade - RACE_1][level][wood, rock, iron, chicken, gold, crystal, herbs, coal]
    private static final int[][][][] RACE_COSTS = {{ // natives
            {{10, 0, 0, 0, 0, 1, 6, 0}, {15, 0, 0, 0, 0, 2, 10, 0}}, // poison tips: throwers' weapons poison
            {{10, 0, 0, 0, 2, 1, 8, 0}, {20, 0, 0, 0, 4, 2, 12, 0}}, // herbal remedies: units heal slowly
    }, { // vikings
            {{10, 0, 0, 0, 0, 1, 0, 6}, {15, 0, 5, 0, 0, 2, 0, 10}}, // fire axes: throwers' weapons set alight
            {{10, 0, 5, 0, 4, 1, 0, 4}, {20, 0, 10, 0, 6, 2, 0, 6}}, // battle fury: +15 % attack speed
    },
    };
    private static final float[] SECONDS = {40f, 70f, 100f, 130f, 160f}; // levels 4 and 5

    private final int upgrade;
    private Building paid_at; // where the cost came from (the armory itself, or an armory of the owner)
    private boolean researching;
    private int researching_level = -1;

    public ResearchContainer(Building building, DeployType type, int upgrade) {
        super(building, SECONDS[0], type, null);
        this.upgrade = upgrade;
    }

    public int getUpgrade() {
        return upgrade;
    }

    public static int[] getCost(int upgrade, int level) {
        return getCost(upgrade, level, false);
    }

    public static int[] getCost(int upgrade, int level, boolean vikings) {
        int l = Math.min(level, getMaxLevel(upgrade) - 1);
        int key = ((upgrade * 8 + l) << 1) | (vikings ? 1 : 0); // up to 8 levels
        int[] have = SCALED.get(key);
        if (have != null)
            return have;
        int[] base = upgrade == RACE_1
                || upgrade == RACE_2 ? RACE_COSTS[vikings ? 1 : 0][upgrade - RACE_1][l] : COSTS[upgrade][l];
        int[] c = new int[base.length];
        for (int i = 0; i < base.length; i++)
            c[i] = (upgrade == FAR_SIGHT ? base[i] : (base[i] * COST_SCALE_PERCENT + 99) / 100);
        SCALED.put(key, c);
        return c;
    }

    /** Upgrades cost half as much again as the tables say (2026-11-02: special research should be dearer). */
    private static final int COST_SCALE_PERCENT = 150;
    private static final java.util.Map<Integer, int[]> SCALED = new java.util.HashMap<>();

    /** Armor, speed, tools, range and growth have five levels, a few two, the rest three. */
    public static int getMaxLevel(int upgrade) {
        if (upgrade == CRYSTAL_CRAFT || upgrade == DIAMOND_CRAFT || upgrade == BRIDGES || upgrade == FAR_SIGHT)
            return 1;
        if (upgrade <= GROWTH) // armor, speed, tools, range and growth have five levels
            return 5;
        if (upgrade == GREAT_TRIBE || upgrade == WALL_LIMIT)
            return 4;
        if (upgrade == RACE_1 || upgrade == RACE_2 || upgrade == STAKES || upgrade == FOCUS
                || upgrade == COURAGE_MASTERY
                || upgrade == ELITE_TRAINING || upgrade == RUNE_WARD) // these keep two levels, every other upgrade has three
            return 2;
        return 3;
    }

    private int[] cost(int level) {
        return getCost(upgrade, level, owner());
    }

    /** What the next level costs this player (the campaign's home island charges more, see Player). */
    public static int[] getCost(int upgrade, int level, Player player) {
        int[] c = getCost(upgrade, level, ExtendedCombat.isVikings(player));
        int pct = player.getResearchCostPercent();
        if (pct == 100)
            return c;
        int[] r = new int[c.length];
        for (int i = 0; i < c.length; i++)
            r[i] = (c[i] * pct + 99) / 100;
        return r;
    }

    public static float getSeconds(int level) {
        return SECONDS[Math.min(level, MAX_LEVEL - 1)];
    }

    public boolean isResearching() {
        return researching;
    }

    private Player owner() {
        return building.getOwner();
    }

    public boolean canAfford() {
        if (upgrade == DIAMOND_CRAFT && owner().getUpgradeLevel(CRYSTAL_CRAFT) == 0) // crystal first
            return false;
        int level = owner().getUpgradeLevel(upgrade);
        if (level >= owner().getResearchCap(upgrade)) // no further than learned at home (campaign)
            return false;
        return findPayer(cost(level)) != null;
    }

    /**
     * This building when it stores resources (an armory), else the owner's first armory that can pay (army order:
     * deterministic).
     */
    private Building findPayer(int[] cost) {
        return ExtendedResources.findPayer(owner(), building, cost);
    }

    private void pay(int level, int sign) {
        int[] cost = cost(level);
        if (sign > 0)
            paid_at = findPayer(cost);
        if (paid_at == null || paid_at.isDead())
            return;
        ExtendedResources.pay(paid_at, cost, sign);
    }

    @Override
    public void orderSupply(int orders) {
        if (orders > 0 && !researching && !owner().isResearching(upgrade) && canAfford()) {
            researching_level = owner().getUpgradeLevel(upgrade);
            pay(researching_level, 1);
            researching = true;
            time = 0;
            supply_count = 1;
            owner().setResearching(upgrade, this);
        } else if (orders < 0 && researching) {
            pay(researching_level, -1);
            stop();
        }
    }

    private void stop() {
        researching = false;
        researching_level = -1;
        time = 0;
        supply_count = 0;
        owner().setResearching(upgrade, null);
    }

    @Override
    public boolean countsPeople() {
        return false;
    }

    @Override
    public int increaseSupply(int amount) {
        // research doesn't count as units
        supply_count += amount;
        return amount;
    }

    @Override
    public void deploy(float amount) {
        if (!researching)
            return;
        time += amount;
        if (time >= getSeconds(researching_level)) {
            stop();
            owner().upgrade(upgrade);
        }
    }

    @Override
    public float getBuildProgress() {
        return researching ? time / getSeconds(researching_level) : 0f;
    }
}
