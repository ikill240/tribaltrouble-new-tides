package com.oddlabs.tt.model;

public enum DeployType {
    ROCK_WARRIOR,
    IRON_WARRIOR,
    RUBBER_WARRIOR,
    PEON,
    PEON_HARVEST_TREE,
    PEON_TRANSPORT_TREE,
    PEON_HARVEST_ROCK,
    PEON_TRANSPORT_ROCK,
    PEON_HARVEST_IRON,
    PEON_TRANSPORT_IRON,
    PEON_HARVEST_RUBBER,
    PEON_TRANSPORT_RUBBER,
    // Extended rules only (armory)
    CHAMPION,
    SCOUT,
    RESEARCH_ARMOR,
    RESEARCH_SPEED,
    RESEARCH_TOOLS,
    RESEARCH_RANGE,
    SHAMAN,
    SLINGER,
    RESEARCH_GROWTH, // quarters
    RESEARCH_TOWER_RANGE, // tower
    RESEARCH_TOWER_ARMOR, // tower
    RESEARCH_BLESSING, // shrine
    RESEARCH_LORE, // shrine
    RESEARCH_WALLS, // palisade
    MELEE_LIGHT, // Club Warrior / Axeman
    MELEE_HEAVY, // Spear Guard / Huscarl
    PEON_HARVEST_GOLD,
    PEON_HARVEST_CRYSTAL,
    PEON_HARVEST_HERBS,
    PEON_HARVEST_COAL,
    UPGRADE_STONE, // building tier wood -> stone
    UPGRADE_IRON, // building tier stone -> iron
    UPGRADE_CHICKEN, // chicken barbs, buildings hit back
    UNIQUE_1, // Blowgunner / Fire Thrower
    UNIQUE_2, // Jaguar Warrior / Berserker
    RESEARCH_RACE_1, // Poison Tips / Fire Axes
    RESEARCH_RACE_2, // Herbal Remedies / Battle Fury
    RESEARCH_SMITHING, // armory
    RESEARCH_DRILL, // armory
    RESEARCH_STURDY, // quarters
    RESEARCH_BASKETS, // quarters
    RESEARCH_VOLLEY, // tower
    RESEARCH_STAKES, // palisade
    RESEARCH_FOCUS, // hall
    RESEARCH_PROSPECTING, // hall
    RESEARCH_VIGOR, // quarters
    // the arsenal: special weapons crafted at the armory, and the units that use them
    CRAFT_CRYSTAL, // crystal weapons
    CRAFT_DIAMOND, // diamond weapons (needs a Forge)
    CRAFT_DARTS, // Natives' blowdarts / Vikings' fire pots
    CRYSTAL_WARRIOR,
    DIAMOND_GUARD,
    UNIQUE_3, // Dart Master / Shield Maiden
    MINOR_GOD,
    MAJOR_GOD,
    RESEARCH_CRYSTAL_CRAFT,
    RESEARCH_DIAMOND_CRAFT,
    RESEARCH_ROCK_EDGE,
    RESEARCH_IRON_TEMPER,
    RESEARCH_CHICKEN_BOUNCE,
    RESEARCH_CRYSTAL_FACET,
    RESEARCH_DIAMOND_EDGE,
    RESEARCH_SHIP_OARS,
    RESEARCH_SHIP_HULL,
    MARKET_WOOD, // + buys with gold, - sells for gold
    MARKET_ROCK,
    MARKET_IRON,
    MARKET_CHICKEN,
    MARKET_CRYSTAL,
    MARKET_HERBS,
    MARKET_COAL,
    GIFT_WOOD, // sends to an ally
    GIFT_ROCK,
    GIFT_IRON,
    GIFT_GOLD,
    RESEARCH_ARCANE_POWER, // shrine
    RESEARCH_COURAGE_MASTERY, // shrine
    RESEARCH_FLEET, // dock
    RESEARCH_CARGO, // dock
    RESEARCH_BUILDINGS, // quarters
    PEON_HARVEST_DIAMOND,
    ELITE_1, // Eagle Knight / Jarl
    ELITE_2, // Hawk Eye / Huntress
    ELITE_3, // War Drummer / Horn Bearer
    RESEARCH_ELITE_RANKS, // hall: more elites at once
    RESEARCH_ELITE_TRAINING, // hall: elites learn faster
    UPGRADE_RUNE, // building tier iron -> rune-carved / crystal-bound
    RESEARCH_GREAT_TRIBE, // quarters: the campaign tribe's population
    RESEARCH_BRIDGES, // dock
    RESEARCH_RUNE_REACH, // the War Totem / Rune Stone reaches further
    RESEARCH_RUNE_MIGHT, // its blessing is stronger
    RESEARCH_RUNE_WARD, // it mends the warriors round it
    SPINNER, // Feather Whirler / Whirlwind
    RESEARCH_WALL_LIMIT, // the tribe may have more palisades
    RESEARCH_FAR_SIGHT, // the tribe sees every enemy on the map
    CREW_CHIEF, // a ship on a shore lets its chief out
    CREW_ALL, // a ship on a shore lets everybody out
    BUILD_SHIP // a dock builds a ship
}
