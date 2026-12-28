package com.oddlabs.tt.model;

import com.oddlabs.tt.player.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * What a tribe has learned in the New Tides campaign (TT2). A campaign tribe starts with what the original story ends
 * with - the classic buildings, rock, iron and chicken warriors and two chieftain spells - and everything New Tides
 * adds
 * is locked until an island of the story unlocks it. Keys: a building ({@link #building}), a unit ({@link #unit}), an
 * upgrade ({@link #upgrade}), a spell ({@link #spell}), or one of the features below. Skirmish and multiplayer games
 * lock nothing.
 */
public final class Unlocks {
    public static final int TIERS = 100; // stone / iron / chicken building tiers
    public static final int RARE = 101; // gathering gold, crystal, herbs and coal
    public static final int RUNE_TIER = 102; // the rune-carved / crystal-bound tier
    public static final int NUM_KEYS = 150; // room for the upgrades past the 40th (110 + r - 40)

    private Unlocks() {
    }

    public static int building(int b) {
        return b;
    }

    public static int unit(int u) {
        return 20 + u;
    }

    public static int upgrade(int r) {
        // (the 50 + r keys run into the spells' at the 40th upgrade - the rune stone's Might and Ward took the keys of
        // the first two spells, and locked the chieftains' own magic in the New Tides saga. Saved keys stay valid.)
        return r < 40 ? 50 + r : 110 + (r - 40);
    }

    /** The upgrade a key stands for, or -1. */
    public static int upgradeOf(int key) {
        if (key >= 50 && key < 90)
            return key - 50;
        if (key >= 110 && key < 110 + (ResearchContainer.NUM_UPGRADES - 40))
            return key - 110 + 40;
        return -1;
    }

    public static int spell(int m) {
        return 90 + m;
    }

    /** The research a deploy order starts, in upgrade order (ResearchContainer ids). */
    private static final DeployType[] RESEARCH = {DeployType.RESEARCH_ARMOR, DeployType.RESEARCH_SPEED, DeployType.RESEARCH_TOOLS, DeployType.RESEARCH_RANGE, DeployType.RESEARCH_GROWTH, DeployType.RESEARCH_TOWER_RANGE, DeployType.RESEARCH_TOWER_ARMOR, DeployType.RESEARCH_BLESSING, DeployType.RESEARCH_LORE, DeployType.RESEARCH_WALLS, DeployType.RESEARCH_RACE_1, DeployType.RESEARCH_RACE_2, DeployType.RESEARCH_SMITHING, DeployType.RESEARCH_DRILL, DeployType.RESEARCH_STURDY, DeployType.RESEARCH_BASKETS, DeployType.RESEARCH_VOLLEY, DeployType.RESEARCH_STAKES, DeployType.RESEARCH_FOCUS, DeployType.RESEARCH_PROSPECTING, DeployType.RESEARCH_VIGOR, DeployType.RESEARCH_CRYSTAL_CRAFT, DeployType.RESEARCH_DIAMOND_CRAFT, DeployType.RESEARCH_ROCK_EDGE, DeployType.RESEARCH_IRON_TEMPER, DeployType.RESEARCH_CHICKEN_BOUNCE, DeployType.RESEARCH_CRYSTAL_FACET, DeployType.RESEARCH_DIAMOND_EDGE, DeployType.RESEARCH_SHIP_OARS, DeployType.RESEARCH_SHIP_HULL, DeployType.RESEARCH_ARCANE_POWER, DeployType.RESEARCH_COURAGE_MASTERY, DeployType.RESEARCH_FLEET, DeployType.RESEARCH_CARGO, DeployType.RESEARCH_BUILDINGS, DeployType.RESEARCH_ELITE_RANKS, DeployType.RESEARCH_ELITE_TRAINING, DeployType.RESEARCH_GREAT_TRIBE, DeployType.RESEARCH_BRIDGES, DeployType.RESEARCH_RUNE_REACH, DeployType.RESEARCH_RUNE_MIGHT, DeployType.RESEARCH_RUNE_WARD, DeployType.RESEARCH_WALL_LIMIT, DeployType.RESEARCH_FAR_SIGHT};

    public static int researchOf(@NonNull DeployType type) {
        for (int i = 0; i < RESEARCH.length; i++)
            if (RESEARCH[i] == type)
                return i;
        return -1;
    }

    /** The key an order needs, or -1 for one that is always allowed. */
    public static int keyFor(@Nullable DeployType type) {
        if (type == null)
            return -1;
        int r = researchOf(type);
        if (r >= 0)
            return upgrade(r);
        return switch (type) {
            case CHAMPION -> unit(Race.UNIT_CHAMPION);
            case SCOUT -> unit(Race.UNIT_SCOUT);
            case SHAMAN -> unit(Race.UNIT_SHAMAN);
            case SLINGER -> unit(Race.UNIT_SLINGER);
            case MELEE_LIGHT -> unit(Race.UNIT_MELEE_LIGHT);
            case MELEE_HEAVY -> unit(Race.UNIT_MELEE_HEAVY);
            case UNIQUE_1, CRAFT_DARTS -> unit(Race.UNIT_UNIQUE_1);
            case UNIQUE_2 -> unit(Race.UNIT_UNIQUE_2);
            case CRYSTAL_WARRIOR, CRAFT_CRYSTAL -> unit(Race.UNIT_CRYSTAL);
            case DIAMOND_GUARD, CRAFT_DIAMOND -> unit(Race.UNIT_DIAMOND);
            case UNIQUE_3 -> unit(Race.UNIT_UNIQUE_3);
            case MINOR_GOD -> unit(Race.UNIT_MINOR_GOD);
            case MAJOR_GOD -> unit(Race.UNIT_MAJOR_GOD);
            case ELITE_1 -> unit(Race.UNIT_ELITE_1);
            case ELITE_2 -> unit(Race.UNIT_ELITE_2);
            case ELITE_3 -> unit(Race.UNIT_ELITE_3);
            case SPINNER -> unit(Race.UNIT_SPINNER);
            case UPGRADE_STONE, UPGRADE_IRON, UPGRADE_CHICKEN -> TIERS;
            case UPGRADE_RUNE -> RUNE_TIER; // learned on its own
            case PEON_HARVEST_GOLD, PEON_HARVEST_CRYSTAL, PEON_HARVEST_HERBS, PEON_HARVEST_COAL -> RARE;
            case PEON_HARVEST_DIAMOND -> unit(Race.UNIT_DIAMOND); // learned with the Diamond Guards
            default -> -1;
        };
    }

    /** Locks everything New Tides adds (the state the original story ends in). */
    public static void lockNewTides(@NonNull Player p) {
        for (int b = Race.NUM_CLASSIC_BUILDINGS; b < Race.NUM_BUILDINGS; b++)
            p.lock(building(b));
        for (int u = Race.UNIT_CHAMPION; u < Race.UNIT_ZOMBIE; u++)
            p.lock(unit(u));
        for (int u = Race.UNIT_ELITE_1; u <= Race.UNIT_ELITE_3; u++)
            p.lock(unit(u));
        p.lock(unit(Race.UNIT_SPINNER));
        p.lock(RUNE_TIER);
        for (int r = 0; r < ResearchContainer.NUM_UPGRADES; r++)
            p.lock(upgrade(r));
        for (int m = 2; m < RacesResources.NUM_MAGIC; m++)
            p.lock(spell(m));
        p.lock(TIERS);
        p.lock(RARE);
    }

    /** Applies the locks to what the player may do: buildings and spells through their switches. */
    public static void apply(@NonNull Player p) {
        // the two later upgrades come with the walls and with the hall
        if (!p.isLocked(upgrade(ResearchContainer.WALLS)) || !p.isLocked(building(Race.BUILDING_PALISADE))) {
            p.unlock(upgrade(ResearchContainer.WALL_LIMIT));
        }
        if (!p.isLocked(building(Race.BUILDING_HALL))) {
            p.unlock(upgrade(ResearchContainer.FAR_SIGHT));
        }
        // whoever may have ships may have the dock that builds them
        if (!p.isLocked(building(Race.BUILDING_SHIP))) {
            p.unlock(building(Race.BUILDING_DOCK));
        }
        for (int b = 0; b < Race.NUM_BUILDINGS; b++)
            if (p.isLocked(building(b)))
                p.enableBuilding(b, false);
        for (int m = 0; m < RacesResources.NUM_MAGIC; m++)
            if (p.isLocked(spell(m)))
                p.enableMagic(m, false);
    }
}
