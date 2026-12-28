package com.oddlabs.tt.model;

import com.oddlabs.tt.landscape.Weather;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.model.weapon.MagicFactory;
import com.oddlabs.tt.model.weapon.MeleeFactory;
import com.oddlabs.tt.model.weapon.RallyMagicFactory;
import com.oddlabs.tt.pathfinder.FindOccupantFilter;
import com.oddlabs.tt.player.Player;
import org.joml.Vector4f;

import java.util.Map;
import java.util.function.Consumer;

// The five Elemental tribes (New Tides), each a people of its own on top of the two races the engine has:
// Frostborn (Vikings' bodies) - ice; crystal, diamond and iron. Their blows chill and freeze.
// Emberkin (Natives' bodies) - fire; coal, gold and herbs. Their blows burn and choke.
// Stormkin (Vikings' bodies) - lightning; crystal, iron and gold. Their blows leap on and jolt.
// Tidefolk (Natives' bodies) - water; herbs, gold (their pearls) and crystal. Their blows soak, slow and wash away.
// Stoneborn (Vikings' bodies) - earth and air; rock, iron and coal. Their blows stagger, and throw sand in the eyes.
// Fire beats ice, ice beats earth, earth beats lightning, lightning beats water, water beats fire (Elements).
// Their own unit stats, names, costs, blows and chieftain's spells live here; the classic tribes and games without the
public final class ElementalTribe {

    public static final int NONE = 0,
            FROST = 1,
            EMBER = 2,
            STORM = 3,
            TIDE = 4,
            STONE = 5,
            NUM = 6;
    static final String[] NAMES = {null, "Frostborn", "Emberkin", "Stormkin", "Tidefolk", "Stoneborn"};

    public static String name(int e) {
        return NAMES[e];
    }

    // the race menus' choices: Natives, Vikings, then the tribes
    static final int[] CHOICE_RACE = {0, 1, 0, 1, 1, 0, 1},
            CHOICE_ELEMENT = {NONE, NONE, EMBER, FROST, STORM, TIDE, STONE};
    public static final int NUM_CHOICES = 7;

    public static int choiceRace(int choice) {
        return choice >= 0 && choice < NUM_CHOICES ? CHOICE_RACE[choice] : choice;
    }

    public static int choiceElement(int choice) {
        return choice >= 0 && choice < NUM_CHOICES ? CHOICE_ELEMENT[choice] : NONE;
    }

    public static int choiceOf(int element) {
        for (int i = 2; i < NUM_CHOICES; i++) if (CHOICE_ELEMENT[i] == element) return i;
        return 1;
    }

    /** Does this player lead an Elemental tribe with its own rules? */
    public static boolean of(Player p) {
        return p != null && p.isElemental() && p.getWorld() != null && p.getWorld().isExtended();
    }

    /** The element of a player's tribe (NONE for the classic tribes and rules). */
    public static int element(Player p) {
        return of(p) ? p.getElement() : NONE;
    }

    public static boolean frost(Player p) {
        return element(p) == FROST;
    }

    // ------------------------------------------------------------------ stats
    //   health damage reach speed dodge train-s weapons   (reach counts for throwers only, as in NewTidesStats)
    static final float[][] FROST_ROWS = {new float[]{5, 2, 8, 3.9f, 0.4f, 1, 1}, // 0 Ice Flinger
            new float[]{8, 2, 9, 3.6f, 0.55f, 1.5f, 1}, // 1 Icicle Lancer
            new float[]{6, 3, 9, 4.2f, 0.7f, 2, 1}, // 2 Snowball Hurler
            new float[]{2, 1, 0, 4.9f, 0.08f, 0.5f, 0}, // 3 Rime Thrall
            new float[]{300, 4, 0, 4, 0.4f, 0, 0}, // 4 Winter King
            new float[]{14, 3, 8, 3.2f, 0.8f, 3, 2}, // 5 Glacier Champion
            new float[]{3, 1, 7, 6.3f, 0.4f, 0.75f, 1}, // 6 Snow Runner
            new float[]{8, 1, 9, 3.6f, 0.5f, 4, 2}, // 7 Aurora Singer
            new float[]{4, 2, 13, 4.1f, 0.3f, 1, 1}, // 8 Hail Slinger
            new float[]{5, 2, 0, 4.4f, 0.45f, 0.75f, 1}, // 9 Ice Cutter
            new float[]{9, 3, 0, 3.5f, 0.65f, 1.5f, 1}, // 10 Rime Guard
            new float[]{9, 4, 10, 4.5f, 0.45f, 1.25f, 1}, // 11 Blizzard Caller
            new float[]{22, 3, 0, 6, 0.55f, 2, 3}, // 12 Winterfang
            new float[]{8, 3, 11, 4, 0.72f, 1.75f, 1}, // 13 Prism Raider
            new float[]{30, 4, 0, 3.2f, 0.8f, 2.5f, 1}, // 14 Glacier Guard
            new float[]{26, 1, 0, 3.8f, 0.55f, 2, 2}, // 15 Icewall Maiden
            new float[]{180, 4, 12, 5.8f, 0.55f, 40, 2}, // 16 North Wind
            new float[]{360, 5, 0, 3.8f, 0.6f, 70, 4}, // 17 Frost Giant
            null, null, new float[]{32, 4, 0, 4.8f, 0.65f, 3, 5}, // 20 Winter Jarl
            new float[]{16, 3, 12, 5, 0.5f, 2.5f, 2}, // 21 Winter Eye
            new float[]{16, 2, 8, 5.2f, 0.5f, 2.5f, 3}, // 22 Gale Horn
            new float[]{30, 4, 0, 4.6f, 0.6f, 2.5f, 4}, // 23 Snow Devil
    };
    static final float[][] EMBER_ROWS = {new float[]{3, 2, 7, 4.1f, 0.45f, 1, 1}, // 0 Cinder Thrower
            new float[]{5, 2, 7, 4, 0.55f, 1.5f, 1}, // 1 Magma Spear
            new float[]{4, 4, 8, 4, 0.65f, 2, 1}, // 2 Bomb Hen Handler
            new float[]{1, 2, 0, 5.1f, 0.1f, 0.5f, 0}, // 3 Ash Digger
            new float[]{270, 5, 0, 4, 0.45f, 0, 0}, // 4 Volcano Chief
            new float[]{13, 3, 8, 3.4f, 0.75f, 3, 2}, // 5 Obsidian Champion
            new float[]{3, 1, 7, 6.2f, 0.45f, 0.75f, 1}, // 6 Spark Runner
            new float[]{8, 2, 9, 3.6f, 0.5f, 4, 2}, // 7 Smoke Shaman
            new float[]{3, 2, 12, 4.2f, 0.3f, 1, 1}, // 8 Lava Slinger
            new float[]{4, 2, 0, 4.8f, 0.45f, 0.75f, 1}, // 9 Coal Fist
            new float[]{7, 3, 0, 3.5f, 0.6f, 1.5f, 1}, // 10 Basalt Guard
            new float[]{8, 4, 10, 4.8f, 0.4f, 1.25f, 1}, // 11 Ash Blower
            new float[]{22, 4, 0, 5.8f, 0.6f, 2, 3}, // 12 Lava Hound
            new float[]{8, 3, 10, 4, 0.7f, 1.75f, 1}, // 13 Emberglass Thrower
            new float[]{28, 4, 0, 3.3f, 0.78f, 2.5f, 1}, // 14 Obsidian Guard
            new float[]{18, 3, 12, 4.6f, 0.4f, 1.75f, 2}, // 15 Fume Master
            new float[]{180, 3, 0, 6.2f, 0.65f, 40, 2}, // 16 Fire Spirit
            new float[]{340, 6, 0, 3.9f, 0.55f, 70, 4}, // 17 Volcano Heart
            null, null, new float[]{32, 4, 0, 5, 0.6f, 3, 5}, // 20 Magma Knight
            new float[]{16, 3, 12, 5.2f, 0.5f, 2.5f, 2}, // 21 Cinder Eye
            new float[]{16, 2, 8, 5.4f, 0.5f, 2.5f, 3}, // 22 Magma Drummer
            new float[]{30, 5, 0, 4.4f, 0.55f, 2.5f, 4}, // 23 Fire Whirler
    };

    static final float[][] STORM_ROWS = {
            // quick and sharp, thinner skins
            new float[]{4, 2, 8, 4.4f, 0.45f, 1, 1}, // 0 Spark Thrower
            new float[]{6, 2, 9, 4.1f, 0.6f, 1.5f, 1}, // 1 Bolt Lancer
            new float[]{5, 4, 9, 4.5f, 0.7f, 2, 1}, // 2 Thunder Hurler
            new float[]{2, 1, 0, 5.4f, 0.12f, 0.5f, 0}, // 3 Copper Thrall
            new float[]{280, 5, 0, 4.3f, 0.45f, 0, 0}, // 4 Storm King
            new float[]{12, 3, 9, 3.8f, 0.8f, 3, 2}, // 5 Thunder Champion
            new float[]{3, 1, 7, 6.8f, 0.5f, 0.75f, 1}, // 6 Flash Runner
            new float[]{7, 2, 9, 4, 0.5f, 4, 2}, // 7 Storm Singer
            new float[]{3, 2, 14, 4.4f, 0.35f, 1, 1}, // 8 Static Slinger
            new float[]{4, 2, 0, 5, 0.5f, 0.75f, 1}, // 9 Bolt Cutter
            new float[]{7, 3, 0, 4, 0.65f, 1.5f, 1}, // 10 Thunder Guard
            new float[]{8, 4, 11, 4.8f, 0.45f, 1.25f, 1}, // 11 Cloud Caller
            new float[]{20, 3, 0, 6.6f, 0.6f, 2, 3}, // 12 Storm Fang
            new float[]{7, 3, 11, 4.4f, 0.75f, 1.75f, 1}, // 13 Prism Bolter
            new float[]{24, 4, 0, 3.7f, 0.8f, 2.5f, 1}, // 14 Anvil Guard
            new float[]{20, 2, 0, 4.4f, 0.6f, 2, 2}, // 15 Sky Maiden
            new float[]{170, 5, 12, 6.2f, 0.6f, 40, 2}, // 16 Thunderbird
            new float[]{320, 6, 0, 4.4f, 0.6f, 70, 4}, // 17 Storm Titan
            null, null, new float[]{28, 5, 0, 5.2f, 0.65f, 3, 5}, // 20 Lightning Jarl
            new float[]{14, 3, 13, 5.3f, 0.55f, 2.5f, 2}, // 21 Sky Eye
            new float[]{15, 2, 8, 5.6f, 0.5f, 2.5f, 3}, // 22 Thunder Horn
            new float[]{26, 4, 0, 5.2f, 0.6f, 2.5f, 4}, // 23 Cyclone
    };
    static final float[][] TIDE_ROWS = {
            // hardy and patient, soft blows that wear down
            new float[]{4, 1, 8, 4, 0.55f, 1, 1}, // 0 Shell Thrower
            new float[]{7, 2, 8, 3.9f, 0.6f, 1.5f, 1}, // 1 Coral Spear
            new float[]{5, 3, 8, 4, 0.7f, 2, 1}, // 2 Pufferfish Handler
            new float[]{2, 2, 0, 5, 0.12f, 0.5f, 0}, // 3 Kelp Picker
            new float[]{300, 4, 0, 4, 0.5f, 0, 0}, // 4 Tide Chief
            new float[]{15, 3, 8, 3.4f, 0.8f, 3, 2}, // 5 Reef Champion
            new float[]{4, 1, 7, 6, 0.5f, 0.75f, 1}, // 6 Wave Runner
            new float[]{9, 2, 9, 3.6f, 0.5f, 4, 2}, // 7 Deep Shaman
            new float[]{4, 2, 13, 4.1f, 0.35f, 1, 1}, // 8 Pearl Slinger
            new float[]{5, 2, 0, 4.7f, 0.5f, 0.75f, 1}, // 9 Driftwood Club
            new float[]{9, 2, 0, 3.5f, 0.7f, 1.5f, 1}, // 10 Turtle Guard
            new float[]{9, 3, 10, 4.8f, 0.45f, 1.25f, 1}, // 11 Ink Blower
            new float[]{26, 3, 0, 5.8f, 0.6f, 2, 3}, // 12 Shark Warrior
            new float[]{9, 3, 10, 4, 0.72f, 1.75f, 1}, // 13 Pearl Thrower
            new float[]{32, 3, 0, 3.2f, 0.8f, 2.5f, 1}, // 14 Abyss Guard
            new float[]{20, 2, 12, 4.6f, 0.45f, 1.75f, 2}, // 15 Stingray Master
            new float[]{200, 3, 0, 6, 0.65f, 40, 2}, // 16 Water Spirit
            new float[]{380, 5, 0, 3.8f, 0.6f, 70, 4}, // 17 Old Man Ocean
            null, null, new float[]{34, 3, 0, 5, 0.65f, 3, 5}, // 20 Whale Knight
            new float[]{18, 2, 12, 5.1f, 0.5f, 2.5f, 2}, // 21 Gull Eye
            new float[]{18, 2, 8, 5.2f, 0.5f, 2.5f, 3}, // 22 Surf Drummer
            new float[]{34, 4, 0, 4.3f, 0.55f, 2.5f, 4}, // 23 Whirlpool
    };
    static final float[][] STONE_ROWS = {
            // the slowest and the toughest
            new float[]{6, 2, 7, 3.6f, 0.35f, 1, 1}, // 0 Stone Flinger
            new float[]{9, 2, 8, 3.4f, 0.5f, 1.5f, 1}, // 1 Flint Lancer
            new float[]{7, 3, 8, 3.9f, 0.6f, 2, 1}, // 2 Sandstorm Hurler
            new float[]{3, 1, 0, 4.7f, 0.05f, 0.5f, 0}, // 3 Clay Thrall
            new float[]{340, 4, 0, 3.7f, 0.4f, 0, 0}, // 4 Mountain King
            new float[]{17, 3, 8, 3.1f, 0.75f, 3, 2}, // 5 Granite Champion
            new float[]{4, 1, 7, 6.1f, 0.4f, 0.75f, 1}, // 6 Dust Runner
            new float[]{9, 1, 10, 3.6f, 0.45f, 4, 2}, // 7 Wind Singer
            new float[]{4, 3, 12, 3.9f, 0.25f, 1, 1}, // 8 Gravel Slinger
            new float[]{6, 2, 0, 4.2f, 0.4f, 0.75f, 1}, // 9 Flint Cutter
            new float[]{11, 3, 0, 3.2f, 0.6f, 1.5f, 1}, // 10 Boulder Guard
            new float[]{10, 4, 10, 4.4f, 0.4f, 1.25f, 1}, // 11 Dust Caller
            new float[]{26, 4, 0, 5.4f, 0.5f, 2, 3}, // 12 Badger Fang
            new float[]{9, 3, 10, 3.8f, 0.7f, 1.75f, 1}, // 13 Quartz Raider
            new float[]{36, 4, 0, 2.9f, 0.75f, 2.5f, 1}, // 14 Bedrock Guard
            new float[]{30, 1, 0, 3.6f, 0.5f, 2, 2}, // 15 Cliff Maiden
            new float[]{190, 4, 12, 6.2f, 0.6f, 40, 2}, // 16 Zephyr
            new float[]{420, 6, 0, 3.4f, 0.5f, 70, 4}, // 17 Earth Titan
            null, null, new float[]{38, 4, 0, 4.4f, 0.6f, 3, 5}, // 20 Stone Jarl
            new float[]{18, 3, 12, 4.8f, 0.5f, 2.5f, 2}, // 21 Eagle Eye
            new float[]{18, 2, 8, 5, 0.45f, 2.5f, 3}, // 22 Wind Horn
            new float[]{34, 4, 0, 4.4f, 0.55f, 2.5f, 4}, // 23 Dust Devil
    };
    static final float[][][] ROWS = {null, FROST_ROWS, EMBER_ROWS, STORM_ROWS, TIDE_ROWS, STONE_ROWS};

    /** The stats of a unit kind of this player's Elemental tribe, or null (then the race's own apply). */
    public static float[] row(Player p, int kind) {
        if (!of(p) || kind < 0) return null;
        var t = ROWS[element(p)];
        return kind < t.length ? t[kind] : null;
    }

    public static float[] rowOf(Unit u) {
        return of(u.getOwner()) ? row(u.getOwner(), kindOf(u)) : null;
    }

    /** Which of its owner's race's unit kinds this is, or -1 (a convert keeps the ways of its birth tribe). */
    public static int kindOf(Unit u) {
        var race = u.getOwner().getRace();
        var t = u.getTemplate();
        for (int k = 0; k < Race.NUM_UNITS; k++) if (race.getUnitTemplate(k) == t) return k;
        return -1;
    }

    // ------------------------------------------------------------------ names

    static final String[][] UNITS = {null, {"Ice Flinger", "Icicle Lancer", "Snowball Hurler", "Rime Thrall", "Winter King", "Glacier Champion", "Snow Runner", "Aurora Singer", "Hail Slinger", "Ice Cutter", "Rime Guard", "Blizzard Caller", "Winterfang", "Prism Raider", "Glacier Guard", "Icewall Maiden", "North Wind", "Frost Giant", null, null, "Winter Jarl", "Winter Eye", "Gale Horn", "Snow Devil",
    }, {"Cinder Thrower", "Magma Spear", "Bomb Hen Handler", "Ash Digger", "Volcano Chief", "Obsidian Champion", "Spark Runner", "Smoke Shaman", "Lava Slinger", "Coal Fist", "Basalt Guard", "Ash Blower", "Lava Hound", "Emberglass Thrower", "Obsidian Guard", "Fume Master", "Fire Spirit", "Volcano Heart", null, null, "Magma Knight", "Cinder Eye", "Magma Drummer", "Fire Whirler",
    }, {"Spark Thrower", "Bolt Lancer", "Thunder Hurler", "Copper Thrall", "Storm King", "Thunder Champion", "Flash Runner", "Storm Singer", "Static Slinger", "Bolt Cutter", "Thunder Guard", "Cloud Caller", "Storm Fang", "Prism Bolter", "Anvil Guard", "Sky Maiden", "Thunderbird", "Storm Titan", null, null, "Lightning Jarl", "Sky Eye", "Thunder Horn", "Cyclone",
    }, {"Shell Thrower", "Coral Spear", "Pufferfish Handler", "Kelp Picker", "Tide Chief", "Reef Champion", "Wave Runner", "Deep Shaman", "Pearl Slinger", "Driftwood Club", "Turtle Guard", "Ink Blower", "Shark Warrior", "Pearl Thrower", "Abyss Guard", "Stingray Master", "Water Spirit", "Old Man Ocean", null, null, "Whale Knight", "Gull Eye", "Surf Drummer", "Whirlpool",
    }, {"Stone Flinger", "Flint Lancer", "Sandstorm Hurler", "Clay Thrall", "Mountain King", "Granite Champion", "Dust Runner", "Wind Singer", "Gravel Slinger", "Flint Cutter", "Boulder Guard", "Dust Caller", "Badger Fang", "Quartz Raider", "Bedrock Guard", "Cliff Maiden", "Zephyr", "Earth Titan", null, null, "Stone Jarl", "Eagle Eye", "Wind Horn", "Dust Devil",
    },
    };
    // by Race.BUILDING_*
    static final String[][] BUILDINGS = {null, {"Ice Hall", "Frost Smithy", "Icicle Tower", "Icebreaker", "Ice Wall", "Aurora Shrine", "Hall of Winter", "Crystal Anvil", "Rime Stone", "Ice Dock", "Fur Market", "Ice Bridge",
    }, {"Ember Lodge", "Magma Smithy", "Cinder Tower", "Fire Barge", "Basalt Wall", "Hearth Shrine", "Volcano Temple", "Lava Forge", "Cinder Totem", "Basalt Dock", "Coal Market", "Basalt Bridge",
    }, {"Thunder Hall", "Copper Smithy", "Lightning Tower", "Stormrider", "Copper Fence", "Rain Shrine", "Hall of Thunder", "Sky Anvil", "Lightning Rod", "Storm Dock", "Amber Market", "Copper Bridge",
    }, {"Shell Lodge", "Coral Smithy", "Lighthouse", "Whaleback", "Coral Wall", "Spring Shrine", "Temple of the Deep", "Pearl Forge", "Tide Totem", "Reef Dock", "Fish Market", "Driftwood Bridge",
    }, {"Stone Hall", "Quarry Smithy", "Watch Rock", "Stone Barge", "Boulder Wall", "Moss Shrine", "Hall of the Mountain", "Bedrock Anvil", "Standing Stone", "Stone Dock", "Quarry Market", "Stone Bridge",
    },
    };

    public static String unitName(Unit u) {
        int k = of(u.getOwner()) ? kindOf(u) : -1;
        String n = k < 0 ? null : unitName(element(u.getOwner()), k);
        return n != null ? n : ((UnitTemplate) u.getTemplate()).getName();
    }

    public static String unitName(int e, int k) {
        var t = UNITS[e];
        return k < t.length ? t[k] : null;
    }

    public static String buildingName(Building b) {
        var t = (BuildingTemplate) b.getTemplate();
        int id = t.getTemplateID();
        if (!of(b.getOwner()) || id < 0 || id >= BUILDINGS[FROST].length) return t.getName();
        return BUILDINGS[element(b.getOwner())][id];
    }

    /** The Elemental text for one of the action panel's tips, or null; {0} is the key binding, as in the originals. */
    public static String tip(int e, String key) {
        if (e == NONE) return null;
        String own = ownTip(e, key);
        if (own != null || e > EMBER) return own;
        boolean frost = e == FROST;
        switch (key) {
            case "quarters_tip":
                return B(e, 0);
            case "armory_tip":
                return B(e, 1);
            case "tower_tip":
                return B(e, 2);
            case "ship_tip":
                return B(e, 3);
            case "dock_tip":
                return B(e, 9);
            case "build_ship_tip":
                return BUILDINGS[e][3] + ": {0} wood from an armory. The hull lies in the water off the dock until it is done ({1})";
            case "bridge_tip":
                return B(e, 11);
            case "palisade_tip":
                return ((frost ? "Ice Wall: whoever strikes it is chilled" : "Basalt Wall: whoever strikes it is burned") + ". Drag from end to end ({0})");
            case "shrine_tip":
                return (frost ? "Aurora Shrine" : "Hearth Shrine") + ": heals your units nearby ({0})";
            case "mead_hall_tip":
                return "Hall of Winter: your units nearby heal and fight faster, unlocks Blizzard Callers, Winterfangs and Icewall Maidens ({0})";
            case "spirit_lodge_tip":
                return "Volcano Temple: slows enemies nearby, cures your units, unlocks Ash Blowers, Lava Hounds and Fume masters ({0})";
            case "rune_forge_tip":
                return "Crystal Anvil: learn crystal and diamond weapons, upgrade every kind of weapon; armories nearby craft faster ({0})";
            case "crystal_forge_tip":
                return "Lava Forge: learn crystal and diamond weapons, upgrade every kind of weapon; armories nearby craft faster ({0})";
            case "rune_stone_tip":
                return "Rime Stone: your warriors nearby aim and strike surer ({0})";
            case "war_totem_tip":
                return "Cinder Totem: your warriors nearby move faster and throw further ({0})";
            case "deploy_peon_tip":
                return unitName(e, 3);
            case "train_chieftain_tip":
                return ((frost ? "Winter King: commands ice and snow" : "Volcano Chief: commands fire and smoke") + " ({0})");
            case "deploy_rock_tip":
                return frost ? "Ice Flinger: ice shards chill whoever they hit" : "Cinder Thrower: hot cinders set enemies alight";
            case "deploy_iron_tip":
                return frost ? "Icicle Lancer: bites deeper into chilled enemies" : "Magma Spear: burns longer, and burns buildings";
            case "deploy_chicken_tip":
                return frost ? "Snowball Hurler: bursts into snow that chills everyone around the target" : "Bomb Hen Handler: bursts and burns everyone around the target";
            case "deploy_champion_tip":
                return frost ? "Glacier Champion: tough; his blows may freeze" : "Obsidian Champion: tough; his blows burn and shake";
            case "deploy_scout_tip":
                return frost ? "Snow Runner: the fastest feet on the ice, chills" : "Spark Runner: fast, leaves enemies burning";
            case "deploy_skald_tip":
                return "Aurora Singer: songs of light for nearby warriors";
            case "deploy_shaman_tip":
                return "Smoke Shaman: heals nearby units; his smoke slows";
            case "deploy_slinger_tip":
                return frost ? "Hail Slinger: throws further, chills, frail" : "Lava Slinger: throws further, burns, frail";
            case "deploy_axeman_tip":
                return "Ice Cutter: fights up close, chills";
            case "deploy_club_warrior_tip":
                return "Coal Fist: fights up close with a fist of glowing coal";
            case "deploy_huscarl_tip":
                return "Rime Guard: tough and slow; bites deeper into chilled enemies";
            case "deploy_spear_guard_tip":
                return "Basalt Guard: tough; may knock an enemy off his feet";
            case "deploy_fire_thrower_tip":
                return "Blizzard Caller: every throw chills a whole group (needs a Hall of Winter)";
            case "deploy_blowgunner_tip":
                return "Ash Blower: choking ash that poisons and slows (needs a Volcano Temple)";
            case "deploy_berserker_tip":
                return "Winterfang: fast, two ice blades, hits harder the more he bleeds (needs a Hall of Winter)";
            case "deploy_jaguar_tip":
                return "Lava Hound: very fast, everything he bites burns (needs a Volcano Temple)";
            case "deploy_shield_maiden_tip":
                return "Icewall Maiden: turns aside thrown weapons; whoever strikes her is chilled (needs a Hall of Winter)";
            case "deploy_dart_master_tip":
                return "Fume Master: the longest reach, volcanic fumes poison and slow (needs a Volcano Temple)";
            case "deploy_crystal_raider_tip":
                return "Prism Raider: crystal ice splinters onto more enemies and chills";
            case "deploy_crystal_thrower_tip":
                return "Emberglass Thrower: molten glass splinters onto more enemies and burns";
            case "deploy_diamond_guard_tip":
                return frost ? "Glacier Guard: slow, nearly unbreakable, may freeze his enemy solid (needs a Crystal Anvil)" : "Obsidian Guard: slow, nearly unbreakable, his blows shake the ground (needs a Lava Forge)";
            case "deploy_valkyrie_tip":
                return "North Wind (minor god): a freezing spear and a war cry that heals and steels the tribe; grows with every kill. One per tribe (called up at a Hall of Winter, one at a time like a chieftain)";
            case "deploy_jaguar_spirit_tip":
                return "Fire Spirit (minor god): faster than any warrior, pounces, burns and stuns; grows with every kill. One per tribe (called up at a Volcano Temple, one at a time like a chieftain)";
            case "deploy_thunder_lord_tip":
                return "Frost Giant (major god): towering, freezes what he strikes, shakes the snow from the sky and calls the weather down; grows with every kill. One per tribe (called up at a Hall of Winter, one at a time like a chieftain)";
            case "deploy_great_tiki_tip":
                return "Volcano Heart (major god): a walking volcano, hurls fire into the thick of the enemy and calls the weather down; grows with every kill. One per tribe (called up at a Volcano Temple, one at a time like a chieftain)";
            case "deploy_jarl_tip":
                return "Winter Jarl (elite): his blows freeze; learns Hardened, Cleave and Last Stand as he fights (needs a Rime Stone). Two at a time, one more per level of Elite Ranks.";
            case "deploy_eagle_knight_tip":
                return "Magma Knight (elite): his obsidian blade burns; learns Hardened, Cleave and Last Stand as he fights (needs a Cinder Totem). Two at a time, one more per level of Elite Ranks.";
            case "deploy_huntress_tip":
                return "Winter Eye (elite): the longest throw, chills; learns Keen Eye, Long Shot and Piercing (needs a Rime Stone). Two at a time, one more per level of Elite Ranks.";
            case "deploy_hawk_eye_tip":
                return "Cinder Eye (elite): the longest throw, burns; learns Keen Eye, Long Shot and Piercing (needs a Cinder Totem). Two at a time, one more per level of Elite Ranks.";
            case "deploy_horn_bearer_tip":
                return "Gale Horn (elite): the warriors around him attack faster; learns Mending, Fury and Thunder (needs a Rime Stone). Two at a time, one more per level of Elite Ranks.";
            case "deploy_war_drummer_tip":
                return "Magma Drummer (elite): the warriors around him attack faster; learns Mending, Fury and Thunder (needs a Cinder Totem). Two at a time, one more per level of Elite Ranks.";
            case "deploy_whirlwind_tip":
                return "Snow Devil: spins two ice blades - every blow also strikes and chills up to 5 enemies around him. Tough; slow to train";
            case "deploy_feather_whirler_tip":
                return "Fire Whirler: spins burning blades - every blow also strikes and burns up to 5 enemies around him. Tough; slow to train";
            case "rock_weapons_tip":
                return frost ? "Ice shards" : "Cinders";
            case "iron_weapons_tip":
                return frost ? "Icicle lances" : "Magma spears";
            case "chicken_weapons_tip":
                return frost ? "Snowballs" : "Bomb hens";
            case "crystal_weapons_tip":
                return frost ? "Prism weapons" : "Emberglass weapons";
            case "diamond_weapons_tip":
                return frost ? "Glacier weapons" : "Obsidian weapons";
            case "firepots_weapons_tip":
                return "Blizzard orbs";
            case "darts_weapons_tip":
                return "Ash darts";
            case "build_rock_tip":
                return frost ? "Ice shard" : "Cinder";
            case "build_iron_tip":
                return frost ? "Icicle lance" : "Magma spear";
            case "build_chicken_tip":
                return frost ? "Snowball" : "Bomb hen";
            case "magic1_tip":
                return frost ? "Deep Freeze: enemies around the king freeze solid, then stay chilled" : "Ash Cloud: choking ash poisons and slows enemies around the chief";
            case "magic2_tip":
                return frost ? "Ice Lances: lances of ice burst out of the ground" : "Eruption: the ground bursts, wounding and burning units and buildings";
            case "magic3_tip":
                return frost ? "Whiteout: a blizzard bites and slows every enemy around for a while" : "Firestorm: a wall of fire throws enemies off their feet and burns buildings";
            case "magic4_viking_tip":
                return "Aurora: nearby units heal, run, throw and dodge better ({0})";
            case "magic5_viking_tip":
                return "Glacier Armour: nearby units are very hard to hit ({0})";
            case "magic6_viking_tip":
                return "Deep Winter: a killing frost bites everyone around the king and freezes them where they stand - costs 2 crystal ({0})";
            case "magic4_native_tip":
                return "Kindle: nearby units run and fight much faster ({0})";
            case "magic5_native_tip":
                return "Smoke Screen: nearby units are very hard to hit, but slower ({0})";
            case "magic6_native_tip":
                return "Lava Field: lava wells up, burns units and buildings and warms your own - costs 2 crystal ({0})";
        }
        return null;
    }

    static String B(int e, int id) {
        return BUILDINGS[e][id] + " ({0})";
    }

    // what each kind of the three younger tribes is told to do on its button
    static final String[][] KINDS = {{"sparks jump at whoever they hit", "his copper point may jolt an enemy off his guard", "lightning leaps on to more enemies", null, "commands thunder and wind", "tough; lightning leaps from his blows", "the fastest feet of all", "songs of thunder for nearby warriors", "throws furthest of all slingers, frail", "fights up close, quick", "tough; may stun with a clap of thunder", "brings a cloud down on a whole group (needs a Hall of Thunder)", "very fast, two bolts for blades, hits harder the more he bleeds (needs a Hall of Thunder)", "crystal bolts splinter onto more enemies and leap", "slow for his tribe, nearly unbreakable, may stun (needs a Sky Anvil)", "turns aside thrown weapons; whoever strikes her is jolted (needs a Hall of Thunder)",
    }, {"wet shells slow whoever they hit", "a barbed point; soaked enemies can't be set alight", "bursts and soaks everyone around the target", null, "commands the tide", "tough; may wash an enemy off his feet", "fast, soaks", "heals nearby units; his bolts drag at feet", "throws further, soaks, frail", "fights up close, hits like a wave", "very tough, slow", "squids: ink that blinds, poisons and slows (needs a Temple of the Deep)", "fast; every bite heals him (needs a Temple of the Deep)", "pearls of crystal splinter onto more enemies and soak", "slow, nearly unbreakable, may wash an enemy off his feet (needs a Pearl Forge)", "the longest reach, stings that poison and slow (needs a Temple of the Deep)",
    }, {"stones that stagger", "flint bites deeper into buildings", "sand in the eyes of everyone around the target", null, "commands stone and wind", "the toughest champion; his blows stagger", "fast on the wind", "songs of the wind for nearby warriors", "throws gravel that hurts, frail", "fights up close, hard to bring down", "the toughest guard; may knock an enemy off his feet", "throws sand over a whole group (needs a Hall of the Mountain)", "strong, two flint claws, hits harder the more he bleeds (needs a Hall of the Mountain)", "quartz splinters onto more enemies", "the slowest and hardest of all, may knock an enemy off his feet (needs a Bedrock Anvil)", "turns aside thrown weapons; whoever strikes her is staggered (needs a Hall of the Mountain)",
    },
    };
    static final Map<String, Integer> KIND_KEYS = Map.ofEntries(
            Map.entry("deploy_peon_tip", 3),
            Map.entry("deploy_rock_tip", 0),
            Map.entry("deploy_iron_tip", 1),
            Map.entry("deploy_chicken_tip", 2),
            Map.entry("deploy_champion_tip", 5),
            Map.entry("deploy_scout_tip", 6),
            Map.entry("deploy_skald_tip", 7),
            Map.entry("deploy_shaman_tip", 7),
            Map.entry("deploy_slinger_tip", 8),
            Map.entry("deploy_axeman_tip", 9),
            Map.entry("deploy_club_warrior_tip", 9),
            Map.entry("deploy_huscarl_tip", 10),
            Map.entry("deploy_spear_guard_tip", 10),
            Map.entry("deploy_fire_thrower_tip", 11),
            Map.entry("deploy_blowgunner_tip", 11),
            Map.entry("deploy_berserker_tip", 12),
            Map.entry("deploy_jaguar_tip", 12),
            Map.entry("deploy_crystal_raider_tip", 13),
            Map.entry("deploy_crystal_thrower_tip", 13),
            Map.entry("deploy_diamond_guard_tip", 14),
            Map.entry("deploy_shield_maiden_tip", 15),
            Map.entry("deploy_dart_master_tip", 15),
            Map.entry("deploy_valkyrie_tip", 16),
            Map.entry("deploy_jaguar_spirit_tip", 16),
            Map.entry("deploy_thunder_lord_tip", 17),
            Map.entry("deploy_great_tiki_tip", 17),
            Map.entry("deploy_jarl_tip", 20),
            Map.entry("deploy_eagle_knight_tip", 20),
            Map.entry("deploy_huntress_tip", 21),
            Map.entry("deploy_hawk_eye_tip", 21),
            Map.entry("deploy_horn_bearer_tip", 22),
            Map.entry("deploy_war_drummer_tip", 22),
            Map.entry("deploy_whirlwind_tip", 23),
            Map.entry("deploy_feather_whirler_tip", 23)
    );
    static final String[][] SPELLS = {{"Thunderclap: a clap of thunder stuns enemies around the king", "Sky Spears: lightning strikes many enemies at once and leaps on", "Thunderstorm: lightning strikes enemy after enemy around the king for a while", "Tailwind: nearby units run and fight much faster ({0})", "Static Skin: nearby units are very hard to hit ({0})", "Wrath of the Sky: the whole sky comes down on the enemy - costs 2 crystal ({0})",
    }, {"Undertow: drags at the feet of enemies around the chief and wears them down", "Geysers: water bursts out of the ground, wounds, and throws enemies about", "Cloudburst: heals your units, puts out their fires, slows enemies", "High Tide: nearby units heal, run and fight better ({0})", "Shell Skin: nearby units are very hard to hit, but slower ({0})", "Tidal Wave: a wall of water sweeps everyone around off their feet - costs 2 crystal ({0})",
    }, {"Sandstorm: blinds and slows enemies around the king", "Stone Spikes: spikes of rock burst out of the ground, worst for buildings", "Earthquake: throws enemies off their feet and cracks buildings", "Tailwind: nearby units run and throw further ({0})", "Stone Skin: nearby units are very hard to hit ({0})", "Rockslide: boulders rain down on the enemy - costs 2 crystal ({0})",
    },
    };
    static final String[][] ARMS = {{"Sparks", "Bolt lances", "Thunder hammers", "Prism weapons", "Anvil weapons", "Cloud orbs", "Spark", "Bolt lance", "Thunder hammer",
    }, {"Shells", "Coral spears", "Pufferfish", "Pearl weapons", "Abyss weapons", "Ink darts", "Shell", "Coral spear", "Pufferfish",
    }, {"Stones", "Flint lances", "Sand jars", "Quartz weapons", "Bedrock weapons", "Dust jars", "Stone", "Flint lance", "Sand jar",
    },
    };

    /** The Stormkin's, Tidefolk's and Stoneborn's words for the action panel. */
    static String ownTip(int e, String key) {
        if (e <= EMBER || key == null) return null;
        int t = e - STORM;
        Integer kind = KIND_KEYS.get(key);
        if (kind != null) {
            int k = kind;
            String n = unitName(e, k);
            switch (k) {
                case 3:
                    return n;
                case 16:
                    return (n + " (minor god): faster than any warrior; grows with every kill. One per tribe (called up at the " + BUILDINGS[e][6] + ", one at a time)");
                case 17:
                    return (n + " (major god): towering, calls the weather down; grows with every kill. One per tribe (called up at the " + BUILDINGS[e][6] + ", one at a time)");
                case 20:
                    return (n + " (elite): " + (t == 0 ? "lightning leaps from his blows" : t == 1 ? "his blows wash enemies away" : "his blows stagger") + "; learns Hardened, Cleave and Last Stand as he fights (needs a " + BUILDINGS[e][8] + "). Two at a time, one more per level of Elite Ranks.");
                case 21:
                    return (n + " (elite): the longest throw; learns Keen Eye, Long Shot and Piercing (needs a " + BUILDINGS[e][8] + "). Two at a time, one more per level of Elite Ranks.");
                case 22:
                    return (n + " (elite): the warriors around him attack faster; learns Mending, Fury and Thunder (needs a " + BUILDINGS[e][8] + "). Two at a time, one more per level of Elite Ranks.");
                case 23:
                    return (n + ": spins two blades - every blow also strikes up to 5 enemies around him. Tough; slow to train");
            }
            return n + ": " + KINDS[t][k];
        }
        switch (key) {
            case "quarters_tip":
                return B(e, 0);
            case "armory_tip":
                return B(e, 1);
            case "tower_tip":
                return B(e, 2);
            case "ship_tip":
                return B(e, 3);
            case "dock_tip":
                return B(e, 9);
            case "build_ship_tip":
                return BUILDINGS[e][3] + ": {0} wood from an armory. The hull lies in the water off the dock until it is done ({1})";
            case "bridge_tip":
                return B(e, 11);
            case "palisade_tip":
                return (BUILDINGS[e][4] + ": whoever strikes it is " + (t == 0 ? "jolted" : t == 1 ? "soaked" : "staggered") + ". Drag from end to end ({0})");
            case "shrine_tip":
                return BUILDINGS[e][5] + ": heals your units nearby ({0})";
            case "mead_hall_tip":
            case "spirit_lodge_tip":
                return BUILDINGS[e][6] + ": helps your units nearby, unlocks the tribe's own warriors and gods ({0})";
            case "rune_forge_tip":
            case "crystal_forge_tip":
                return (BUILDINGS[e][7] + ": learn crystal and diamond weapons, upgrade every kind of weapon; armories nearby craft faster ({0})");
            case "rune_stone_tip":
            case "war_totem_tip":
                return BUILDINGS[e][8] + ": your warriors nearby fight better, unlocks the elites ({0})";
            case "train_chieftain_tip":
                return unitName(e, 4) + ": " + KINDS[t][4] + " ({0})";
            case "rock_weapons_tip":
                return ARMS[t][0];
            case "iron_weapons_tip":
                return ARMS[t][1];
            case "chicken_weapons_tip":
                return ARMS[t][2];
            case "crystal_weapons_tip":
                return ARMS[t][3];
            case "diamond_weapons_tip":
                return ARMS[t][4];
            case "firepots_weapons_tip":
            case "darts_weapons_tip":
                return ARMS[t][5];
            case "build_rock_tip":
                return ARMS[t][6];
            case "build_iron_tip":
                return ARMS[t][7];
            case "build_chicken_tip":
                return ARMS[t][8];
            case "magic1_tip":
                return SPELLS[t][0];
            case "magic2_tip":
                return SPELLS[t][1];
            case "magic3_tip":
                return SPELLS[t][2];
            case "magic4_viking_tip":
            case "magic4_native_tip":
                return SPELLS[t][3];
            case "magic5_viking_tip":
            case "magic5_native_tip":
                return SPELLS[t][4];
            case "magic6_viking_tip":
            case "magic6_native_tip":
                return SPELLS[t][5];
        }
        return null;
    }

    // ------------------------------------------------------------------ costs (wood rock iron chicken gold crystal herbs coal diamond)

    static final int[] F_UNIQUE_2 = {0, 0, 2, 0, 0, 3, 0, 0, 0},
            E_UNIQUE_2 = {0, 0, 0, 0, 2, 0, 0, 3, 0};
    static final int[] F_UNIQUE_3 = {0, 0, 2, 0, 0, 2, 0, 0, 0},
            E_UNIQUE_3 = {0, 0, 0, 0, 0, 0, 2, 1, 0};
    static final int[] F_ELITE_1 = {0, 0, 4, 0, 0, 3, 0, 0, 1},
            E_ELITE_1 = {0, 0, 0, 0, 4, 0, 0, 5, 0};
    static final int[] F_ELITE_2 = {0, 0, 3, 0, 0, 4, 0, 0, 0},
            E_ELITE_2 = {0, 0, 0, 0, 4, 0, 0, 3, 0};
    static final int[] F_ELITE_3 = {0, 0, 2, 0, 0, 5, 0, 0, 0},
            E_ELITE_3 = {0, 4, 0, 0, 0, 0, 3, 3, 0};
    static final int[] F_MINOR = {0, 0, 6, 0, 0, 8, 0, 0, 1},
            E_MINOR = {0, 0, 0, 0, 6, 0, 3, 6, 1};
    static final int[] F_MAJOR = {0, 0, 10, 0, 0, 16, 0, 0, 4},
            E_MAJOR = {0, 8, 0, 0, 14, 0, 6, 14, 2};

    static final int[][][] COSTS = {{{0, 0, 2, 0, 1, 2, 0, 0, 0}, {0, 0, 2, 0, 2, 0, 0, 0, 0}, {0, 0, 4, 0, 2, 3, 0, 0, 0}, {0, 0, 3, 0, 2, 2, 0, 0, 0}, {0, 0, 3, 0, 3, 1, 0, 0, 0}, {0, 0, 6, 0, 4, 6, 0, 0, 1}, {0, 0, 12, 0, 8, 12, 0, 0, 3},
    }, {{0, 0, 0, 0, 2, 0, 3, 0, 0}, {0, 0, 0, 0, 1, 0, 2, 0, 0}, {0, 0, 0, 0, 4, 1, 4, 0, 0}, {0, 0, 0, 0, 3, 0, 4, 0, 0}, {3, 0, 0, 0, 2, 0, 4, 0, 0}, {0, 0, 0, 0, 5, 3, 7, 0, 1}, {0, 0, 0, 0, 12, 6, 14, 0, 2},
    }, {{0, 3, 2, 0, 0, 0, 0, 2, 0}, {0, 4, 1, 0, 0, 0, 0, 0, 0}, {0, 5, 4, 0, 0, 0, 0, 2, 0}, {0, 3, 3, 0, 0, 0, 0, 2, 0}, {0, 4, 2, 0, 0, 0, 0, 3, 0}, {0, 8, 5, 0, 0, 0, 0, 5, 1}, {0, 16, 10, 0, 0, 0, 0, 10, 4},
    },
    };

    /** What a unit kind costs beside its weapons: the tribe's own resources, or the race's cost. */
    public static int[] cost(Player p, int kind, int[] base_cost) {
        if (!of(p)) return base_cost;
        int e = element(p);
        boolean f = e == FROST;
        if (e > EMBER) {
            int c = kind == Race.UNIT_UNIQUE_2 ? 0 : kind == Race.UNIT_UNIQUE_3 ? 1 : kind == Race.UNIT_ELITE_1 ? 2 : kind == Race.UNIT_ELITE_2 ? 3 : kind == Race.UNIT_ELITE_3 ? 4 : kind == Race.UNIT_MINOR_GOD ? 5 : kind == Race.UNIT_MAJOR_GOD ? 6 : -1;
            return c < 0 ? base_cost : COSTS[e - STORM][c];
        }
        switch (kind) {
            case Race.UNIT_UNIQUE_2:
                return f ? F_UNIQUE_2 : E_UNIQUE_2;
            case Race.UNIT_UNIQUE_3:
                return f ? F_UNIQUE_3 : E_UNIQUE_3;
            case Race.UNIT_ELITE_1:
                return f ? F_ELITE_1 : E_ELITE_1;
            case Race.UNIT_ELITE_2:
                return f ? F_ELITE_2 : E_ELITE_2;
            case Race.UNIT_ELITE_3:
                return f ? F_ELITE_3 : E_ELITE_3;
            case Race.UNIT_MINOR_GOD:
                return f ? F_MINOR : E_MINOR;
            case Race.UNIT_MAJOR_GOD:
                return f ? F_MAJOR : E_MAJOR;
        }
        return base_cost;
    }

    // ------------------------------------------------------------------ blows

    static boolean slowed(Selectable<?> s) {
        return s instanceof Unit u && u.hasAfflictions() && u.afflictions().isSlowed();
    }

    static boolean frostProof(Selectable<?> s) {
        return element(s.getOwner()) == FROST;
    }

    static boolean fireProof(Selectable<?> s) {
        int e = element(s.getOwner());
        return e == EMBER || e == TIDE;
    } // (nothing wet burns)

    public static boolean shockProof(Selectable<?> s) {
        int e = element(s.getOwner());
        return e == STORM || e == STONE;
    } // (the earth grounds it)

    static void soak(Selectable<?> s, float seconds) {
        if (s.isDead() || element(s.getOwner()) == TIDE) return;
        if (s instanceof Unit u) {
            u.afflictions().slow(seconds);
            u.afflictions().douse();
        } else if (s instanceof LandBuilding b) b.afflictions().douse();
    }

    static void jolt(World w, Selectable<?> s, float chance, float seconds) {
        if (!shockProof(s) && chance(w, chance)) stun(s, seconds);
    }

    static void chill(Selectable<?> s, float seconds) {
        if (s.isDead() || frostProof(s)) return;
        if (s instanceof Unit u) u.afflictions().slow(seconds);
        else if (s instanceof LandBuilding b) b.afflictions().freeze(seconds * 2f); // iced over: brittle (ExtendedCombat.brittle)
    }

    static void tangle(Selectable<?> s, float seconds) {
        if (s instanceof Unit u && !u.isDead()) u.afflictions().slow(seconds);
    }

    static void burn(Selectable<?> s, float seconds, int damage, Player by) {
        if (s.isDead() || fireProof(s)) return;
        if (s instanceof Unit u) u.afflictions().burn(seconds, damage, by);
        else if (s instanceof LandBuilding b) b.afflictions().burn(seconds * 2f, damage + 1, by);
    }

    static void stun(Selectable<?> s, float seconds) {
        if (
            s instanceof Unit u &&
                    !u.isDead() &&
                    !u.isMounted() &&
                    !u.getAbilities().hasAbilities(Abilities.MAGIC) &&
                    u.getGodKind() == GodPowers.NONE
        ) u.stun(seconds);
    }

    static boolean chance(World w, float c) {
        return w.getRandom().nextFloat() < c;
    }

    /** Damage after the tribe's own edge: the heavier Frostborn weapons bite deeper into chilled enemies. */
    public static int bonus(Unit src, Selectable<?> target, int damage) {
        if (damage <= 0) return damage;
        int e = element(src.getOwner());
        if (e == NONE) return damage;
        int k = kindOf(src);
        if (e == STONE && target instanceof Building) return k == Race.UNIT_WARRIOR_IRON ||
                k == Race.UNIT_MELEE_HEAVY ||
                k == Race.UNIT_UNIQUE_2 ||
                k == Race.UNIT_DIAMOND ? damage + 1 : damage; // (flint and mauls crack walls)
        if (e != FROST || !slowed(target)) return damage;
        return k == Race.UNIT_WARRIOR_IRON ||
                k == Race.UNIT_MELEE_HEAVY ||
                k == Race.UNIT_CHAMPION ||
                k == Race.UNIT_UNIQUE_2 ||
                k == Race.UNIT_ELITE_1 ? damage + 1 : damage;
    }

    /**
     * After any blow in an Extended game: what instanceof Elemental about the one struck (walls and Icewall Maidens
     * chill or burn who hits them up close).
     */
    public static void struck(Unit src, Selectable<?> target) {
        var o = target.getOwner();
        if (
            !of(o) || src.isDead() || !o.isEnemy(src.getOwner()) || !(src.getWeaponFactory() instanceof MeleeFactory)
        ) return;
        boolean wards = target instanceof LandBuilding ||
                (target instanceof Unit tu && kindOf(tu) == Race.UNIT_UNIQUE_3 && ExtendedCombat.isVikings(o));
        if (!wards) return;
        switch (element(o)) {
            case FROST:
                chill(src, 2.5f);
                break;
            case EMBER:
                burn(src, 2f, 1, o);
                break;
            case STORM:
                jolt(o.getWorld(), src, 0.3f, 0.7f);
                break;
            case TIDE:
                soak(src, 2.5f);
                break;
            case STONE:
                tangle(src, 2f);
                break;
        }
    }

    /** After an Elemental unit's blow has landed: its element's effect. True when this replaces the race's own. */
    public static boolean afterHit(Unit src, Selectable<?> target, int damage) {
        var p = src.getOwner();
        if (!of(p)) return false;
        var world = p.getWorld();
        int k = kindOf(src);
        if (k < 0 || k == Race.UNIT_PEON || target.isDead()) return k >= 0;
        int lvl = p.getUpgradeLevel(ResearchContainer.RACE_1);
        int e = element(p);
        if (e == STORM) {
            switch (k) {
                case Race.UNIT_WARRIOR_RUBBER:
                case Race.UNIT_ELITE_1:
                case Race.UNIT_ELITE_2:
                case Race.UNIT_ELITE_3:
                case Race.UNIT_UNIQUE_1:
                case Race.UNIT_UNIQUE_2:
                case Race.UNIT_CHAMPION:
                case Race.UNIT_CHIEFTAIN:
                case Race.UNIT_MINOR_GOD:
                case Race.UNIT_MAJOR_GOD:
                    if (target instanceof Unit cu) ExtendedCombat.chainLightning(
                            world,
                            p,
                            cu,
                            damage,
                            k == Race.UNIT_UNIQUE_1 || k == Race.UNIT_CHIEFTAIN || k >= Race.UNIT_MINOR_GOD ? 3 : 2
                    );
                    break;
                case Race.UNIT_CRYSTAL:
                    if (target instanceof Unit su) {
                        ExtendedCombat.shatter(src, target);
                        ExtendedCombat.chainLightning(world, p, su, damage, 1);
                    }
                    break;
                case Race.UNIT_MELEE_HEAVY:
                case Race.UNIT_DIAMOND:
                    jolt(world, target, 0.16f + 0.03f * lvl, 1.2f);
                    break;
                default:
                    jolt(world, target, 0.06f + 0.03f * lvl, 0.7f);
                    break;
            }
        } else if (e == TIDE) {
            float wet = 1.5f + 0.5f * lvl;
            switch (k) {
                case Race.UNIT_WARRIOR_RUBBER:
                    soak(target, wet + 1f);
                    around(p, target, 2.6f, 5, u -> {
                        u.hit(1, 0f, 1f, p);
                        soak(u, wet);
                    });
                    break;
                case Race.UNIT_UNIQUE_1:
                case Race.UNIT_UNIQUE_3:
                    soak(target, 2.5f);
                    if (target instanceof Unit pu) pu.afflictions().poison(5f, p);
                    break;
                case Race.UNIT_UNIQUE_2: // the Shark Warrior: every bite does him good
                    src.heal(1);
                    soak(target, wet);
                    break;
                case Race.UNIT_CRYSTAL:
                    soak(target, wet + 1f);
                    if (target instanceof Unit) ExtendedCombat.shatter(src, target);
                    break;
                case Race.UNIT_CHAMPION:
                case Race.UNIT_DIAMOND:
                case Race.UNIT_ELITE_1:
                case Race.UNIT_CHIEFTAIN:
                case Race.UNIT_MINOR_GOD:
                case Race.UNIT_MAJOR_GOD:
                    soak(target, 3f);
                    if (element(target.getOwner()) != TIDE && chance(world, 0.16f)) stun(target, 1.4f); // (washed off his feet)
                    break;
                default:
                    soak(target, wet);
                    break;
            }
        } else if (e == STONE) {
            switch (k) {
                case Race.UNIT_WARRIOR_RUBBER:
                case Race.UNIT_UNIQUE_1:
                    tangle(target, 3f);
                    around(p, target, k == Race.UNIT_UNIQUE_1 ? 3.2f : 2.4f, 5, u -> tangle(u, 2.5f + 0.5f * lvl)); // (sand in the eyes)
                    break;
                case Race.UNIT_CRYSTAL:
                    tangle(target, 2f);
                    if (target instanceof Unit) ExtendedCombat.shatter(src, target);
                    break;
                case Race.UNIT_WARRIOR_ROCK:
                case Race.UNIT_WARRIOR_IRON:
                case Race.UNIT_SCOUT:
                case Race.UNIT_SLINGER:
                case Race.UNIT_ELITE_2:
                    tangle(target, 0.8f + 0.4f * lvl);
                    break;
                default:
                    tangle(target, 1.5f);
                    if (chance(world, k == Race.UNIT_DIAMOND || k >= Race.UNIT_MINOR_GOD ? 0.24f : 0.12f)) stun(
                            target,
                            1.3f
                    );
                    break;
            }
        } else if (e == FROST) {
            float chill = 1.5f + 0.5f * lvl;
            switch (k) {
                case Race.UNIT_WARRIOR_RUBBER:
                    chill(target, chill + 1f);
                    around(p, target, 2.4f, 5, u -> chill(u, 2f + 0.5f * lvl));
                    break;
                case Race.UNIT_ELITE_1:
                case Race.UNIT_ELITE_3:
                case Race.UNIT_CHIEFTAIN:
                    chill(target, 3f);
                    if (!frostProof(target) && chance(world, 0.18f)) stun(target, 1.5f);
                    break;
                case Race.UNIT_UNIQUE_1:
                    around(p, target, 3f, 5, u -> chill(u, 3f + 0.5f * lvl));
                    break;
                case Race.UNIT_CRYSTAL:
                    chill(target, chill + 1f);
                    if (target instanceof Unit) ExtendedCombat.shatter(src, target);
                    break;
                case Race.UNIT_DIAMOND:
                case Race.UNIT_CHAMPION:
                case Race.UNIT_MAJOR_GOD:
                case Race.UNIT_MINOR_GOD:
                    chill(target, 3f);
                    if (!frostProof(target) && chance(world, k == Race.UNIT_CHAMPION ? 0.12f : 0.22f)) stun(
                            target,
                            1.5f
                    );
                    break;
                default:
                    chill(target, chill);
                    break;
            }
        } else {
            float burn = 1.2f + 0.8f * lvl;
            switch (k) {
                case Race.UNIT_WARRIOR_RUBBER:
                    burn(target, burn + 1.5f, 1, p);
                    around(p, target, 2.2f, 4, u -> {
                        u.hit(1, 0f, 1f, p);
                        burn(u, burn, 1, p);
                    });
                    break;
                case Race.UNIT_WARRIOR_IRON:
                case Race.UNIT_ELITE_1:
                case Race.UNIT_UNIQUE_2:
                case Race.UNIT_CHIEFTAIN:
                    burn(
                            target,
                            k == Race.UNIT_WARRIOR_IRON ? burn + 1f : burn + 2f,
                            k == Race.UNIT_WARRIOR_IRON ? 1 : 2,
                            p
                    );
                    break;
                case Race.UNIT_UNIQUE_1:
                case Race.UNIT_UNIQUE_3:
                    if (target instanceof Unit pu) {
                        pu.afflictions().poison(k == Race.UNIT_UNIQUE_1 ? 5f : 6f, p);
                        tangle(pu, 2.5f);
                    } else burn(target, 2f, 1, p);
                    break;
                case Race.UNIT_CRYSTAL:
                    burn(target, burn + 1f, 1, p);
                    if (target instanceof Unit) ExtendedCombat.shatter(src, target);
                    break;
                case Race.UNIT_MELEE_LIGHT:
                case Race.UNIT_SHAMAN:
                    tangle(target, 2f + 0.5f * lvl);
                    break;
                case Race.UNIT_MELEE_HEAVY:
                case Race.UNIT_DIAMOND:
                case Race.UNIT_ELITE_3:
                    tangle(target, 1.5f);
                    if (chance(world, k == Race.UNIT_DIAMOND ? 0.22f : 0.1f)) stun(target, 1.2f);
                    break;
                case Race.UNIT_CHAMPION:
                case Race.UNIT_MAJOR_GOD:
                case Race.UNIT_MINOR_GOD:
                    burn(target, 4f, 2, p);
                    if (chance(world, 0.15f)) stun(target, 1.2f);
                    break;
                default:
                    burn(target, burn, 1, p);
                    break;
            }
        }
        return true;
    }

    /** Enemies of p near a target (not the target itself), nearest rows first, at most max. */
    static void around(Player p, Selectable<?> target, float radius, int max, Consumer<Unit> what) {
        var filter = new FindOccupantFilter<>(target.getPositionX(), target.getPositionY(), radius, target, Unit.class);
        p.getWorld().getUnitGrid().scan(filter, target.getGridX(), target.getGridY());
        int n = 0;
        for (Unit u : filter.getResult()) {
            if (n >= max) break;
            if (u == target || u.isDead() || u.isMounted() || !p.isEnemy(u.getOwner())) continue;
            what.accept(u);
            n++;
        }
    }

    // ------------------------------------------------------------------ the chieftain's spells

    static final MagicFactory[][] s_spells = {null, spells(FROST), spells(EMBER), spells(STORM), spells(TIDE), spells(
            STONE),
    };

    static MagicFactory[] spells(int e) {
        boolean vik = e != EMBER && e != TIDE; // (whose body, and so whose casting movement)
        float anim = vik ? 6f : 5f,
                init = vik ? 57f / 159f : 80f / 224f,
                rel = vik ? 100f / 159f : 163f / 224f;
        var r = new MagicFactory[RacesResources.NUM_MAGIC];
        for (int i = 0; i < r.length; i++) r[i] = null;
        switch (e) {
            case FROST:
                r[0] = new ElementalSpellFactory(ElementalSpell.DEEP_FREEZE, 28f, 2f, anim, init, rel);
                r[1] = new ElementalSpellFactory(ElementalSpell.ICE_LANCES, 26f, 2f, anim, init, rel);
                r[2] = new ElementalSpellFactory(ElementalSpell.WHITEOUT, 22f, 12f, anim, init, rel);
                r[3] = new RallyMagicFactory(
                        24f,
                        9f,
                        1.25f,
                        2f,
                        1.15f,
                        1.35f,
                        30,
                        false,
                        anim,
                        init,
                        rel,
                        new Vector4f(0.5f, 1f, 0.85f, 1f)
                );
                r[4] = new RallyMagicFactory(
                        20f,
                        8f,
                        0.95f,
                        0f,
                        1f,
                        2.3f,
                        1,
                        false,
                        anim,
                        init,
                        rel,
                        new Vector4f(0.65f, 0.9f, 1f, 1f)
                );
                r[5] = new ElementalSpellFactory(ElementalSpell.DEEP_WINTER, 20f, 8f, anim, init, rel);
                break;
            case EMBER:
                r[0] = new ElementalSpellFactory(ElementalSpell.ASH_CLOUD, 22f, 12f, anim, init, rel);
                r[1] = new ElementalSpellFactory(ElementalSpell.ERUPTION, 22f, 2.5f, anim, init, rel);
                r[2] = new ElementalSpellFactory(ElementalSpell.FIRESTORM, 26f, 2f, anim, init, rel);
                r[3] = new RallyMagicFactory(
                        24f,
                        9f,
                        1.3f,
                        0f,
                        1.6f,
                        0.95f,
                        0,
                        false,
                        anim,
                        init,
                        rel,
                        new Vector4f(1f, 0.5f, 0.12f, 1f)
                );
                r[4] = new RallyMagicFactory(
                        20f,
                        9f,
                        0.85f,
                        0f,
                        1.1f,
                        2.5f,
                        1,
                        false,
                        anim,
                        init,
                        rel,
                        new Vector4f(0.5f, 0.42f, 0.38f, 1f)
                );
                r[5] = new ElementalSpellFactory(ElementalSpell.LAVA_FIELD, 14f, 9f, anim, init, rel);
                break;
            case STORM:
                r[0] = new ElementalSpellFactory(ElementalSpell.THUNDERCLAP, 26f, 2f, anim, init, rel);
                r[1] = new ElementalSpellFactory(ElementalSpell.SKY_SPEARS, 24f, 2f, anim, init, rel);
                r[2] = new ElementalSpellFactory(ElementalSpell.THUNDERSTORM, 22f, 10f, anim, init, rel);
                r[3] = new RallyMagicFactory(
                        26f,
                        9f,
                        1.45f,
                        1f,
                        1.35f,
                        1.1f,
                        0,
                        false,
                        anim,
                        init,
                        rel,
                        new Vector4f(0.85f, 0.9f, 1f, 1f)
                );
                r[4] = new RallyMagicFactory(
                        20f,
                        8f,
                        1.05f,
                        0f,
                        1f,
                        2.2f,
                        1,
                        false,
                        anim,
                        init,
                        rel,
                        new Vector4f(1f, 0.92f, 0.4f, 1f)
                );
                r[5] = new ElementalSpellFactory(ElementalSpell.SKY_WRATH, 26f, 7f, anim, init, rel);
                break;
            case TIDE:
                r[0] = new ElementalSpellFactory(ElementalSpell.UNDERTOW, 24f, 12f, anim, init, rel);
                r[1] = new ElementalSpellFactory(ElementalSpell.GEYSERS, 22f, 2.5f, anim, init, rel);
                r[2] = new ElementalSpellFactory(ElementalSpell.CLOUDBURST, 24f, 12f, anim, init, rel);
                r[3] = new RallyMagicFactory(
                        24f,
                        9f,
                        1.2f,
                        1f,
                        1.2f,
                        1.2f,
                        40,
                        false,
                        anim,
                        init,
                        rel,
                        new Vector4f(0.2f, 0.75f, 0.95f, 1f)
                );
                r[4] = new RallyMagicFactory(
                        20f,
                        9f,
                        0.85f,
                        0f,
                        1f,
                        2.6f,
                        1,
                        false,
                        anim,
                        init,
                        rel,
                        new Vector4f(0.35f, 0.8f, 0.7f, 1f)
                );
                r[5] = new ElementalSpellFactory(ElementalSpell.TIDAL_WAVE, 26f, 3f, anim, init, rel);
                break;
            case STONE:
                r[0] = new ElementalSpellFactory(ElementalSpell.SANDSTORM, 24f, 12f, anim, init, rel);
                r[1] = new ElementalSpellFactory(ElementalSpell.STONE_SPIKES, 24f, 2f, anim, init, rel);
                r[2] = new ElementalSpellFactory(ElementalSpell.EARTHQUAKE, 28f, 2f, anim, init, rel);
                r[3] = new RallyMagicFactory(
                        26f,
                        9f,
                        1.35f,
                        3f,
                        1.05f,
                        1.15f,
                        0,
                        false,
                        anim,
                        init,
                        rel,
                        new Vector4f(0.9f, 0.82f, 0.6f, 1f)
                );
                r[4] = new RallyMagicFactory(
                        20f,
                        9f,
                        0.9f,
                        0f,
                        1f,
                        2.8f,
                        1,
                        false,
                        anim,
                        init,
                        rel,
                        new Vector4f(0.6f, 0.52f, 0.4f, 1f)
                );
                r[5] = new ElementalSpellFactory(ElementalSpell.ROCKSLIDE, 22f, 7f, anim, init, rel);
                break;
        }
        return r;
    }

    /** The spell a player's chieftain casts with this index; race is the one it casts as. */
    public static MagicFactory magic(Player p, Race race, int index) {
        if (!of(p) || race != p.getRace()) return race.getMagicFactory(index);
        var m = s_spells[element(p)][index];
        return m != null ? m : race.getMagicFactory(index);
    }

    // (used by the spells)
    static void spellHit(int kind, Player owner, Selectable<?> s, float dx, float dy) {
        boolean unit = s instanceof Unit;
        switch (kind) {
            case ElementalSpell.DEEP_FREEZE:
                if (!frostProof(s)) {
                    chill(s, 14f);
                    stun(s, 7f);
                }
                break;
            case ElementalSpell.ICE_LANCES:
                s.hit(ExtendedCombat.magicDamage(owner, s, unit ? 14 : 40), dx, dy, owner);
                chill(s, 6f);
                break;
            case ElementalSpell.WHITEOUT:
                if (unit) s.hit(ExtendedCombat.magicDamage(owner, s, 1), dx, dy, owner);
                chill(s, 3f);
                break;
            case ElementalSpell.ASH_CLOUD:
                if (s instanceof Unit au) {
                    au.afflictions().poison(3f, owner);
                    tangle(au, 2f);
                }
                break;
            case ElementalSpell.ERUPTION:
                s.hit(ExtendedCombat.magicDamage(owner, s, unit ? 12 : 45), dx, dy, owner);
                burn(s, 5f, 2, owner);
                break;
            case ElementalSpell.EARTHQUAKE:
                if (unit) stun(s, 6f);
                else s.hit(ExtendedCombat.magicDamage(owner, s, 60), dx, dy, owner);
                break;
            case ElementalSpell.LAVA_FIELD:
                burn(s, 3f, 2, owner);
                break;
            case ElementalSpell.DEEP_WINTER:
                if (unit) s.hit(ExtendedCombat.magicDamage(owner, s, 2), dx, dy, owner);
                chill(s, 4f);
                if (!frostProof(s) && chance(owner.getWorld(), 0.25f)) stun(s, 2f);
                break;
            case ElementalSpell.FIRESTORM:
                if (unit) {
                    stun(s, 3f);
                    s.hit(ExtendedCombat.magicDamage(owner, s, 4), dx, dy, owner);
                } else s.hit(ExtendedCombat.magicDamage(owner, s, 25), dx, dy, owner);
                burn(s, 6f, 2, owner);
                break;
            case ElementalSpell.THUNDERCLAP:
                if (unit) {
                    if (!shockProof(s)) stun(s, 6f);
                    s.hit(ExtendedCombat.magicDamage(owner, s, 2), dx, dy, owner);
                }
                break;
            case ElementalSpell.UNDERTOW:
                if (unit) s.hit(ExtendedCombat.magicDamage(owner, s, 1), -dx, -dy, owner);
                soak(s, 3f);
                break;
            case ElementalSpell.GEYSERS:
                s.hit(ExtendedCombat.magicDamage(owner, s, unit ? 11 : 30), dx, dy, owner);
                soak(s, 5f);
                stun(s, 1.5f);
                break;
            case ElementalSpell.CLOUDBURST:
                soak(s, 3f);
                break;
            case ElementalSpell.TIDAL_WAVE:
                s.hit(ExtendedCombat.magicDamage(owner, s, unit ? 16 : 70), dx, dy, owner);
                soak(s, 6f);
                if (element(s.getOwner()) != TIDE) stun(s, 4f);
                break;
            case ElementalSpell.SANDSTORM:
                if (unit && chance(owner.getWorld(), 0.5f)) s.hit(
                        ExtendedCombat.magicDamage(owner, s, 1),
                        dx,
                        dy,
                        owner
                );
                tangle(s, 3f);
                break;
            case ElementalSpell.STONE_SPIKES:
                s.hit(ExtendedCombat.magicDamage(owner, s, unit ? 12 : 60), dx, dy, owner);
                tangle(s, 3f);
                break;
            case ElementalSpell.ROCKSLIDE:
                s.hit(ExtendedCombat.magicDamage(owner, s, unit ? 9 : 25), dx, dy, owner);
                stun(s, 1.2f);
                break;
        }
    }

    static void spellBolt(Player owner, Unit u) {
        float x = u.getPositionX(),
                y = u.getPositionY();
        u.hit(ExtendedCombat.magicDamage(owner, u, 8), 0f, 1f, owner);
        ExtendedCombat.chainLightning(owner.getWorld(), owner, u, 6, 3);
        Weather.bolt(owner.getWorld(), x, y);
    }
}
