package com.oddlabs.tt.landscape;

import com.oddlabs.matchmaking.Game;
import com.oddlabs.matchmaking.GameMode;
import com.oddlabs.tt.model.RacesResources;
import org.jspecify.annotations.NonNull;

import java.io.Serial;
import java.io.Serializable;

public final class WorldParameters implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    // Default resource-tower count, matching the TerrainMenu pulldown default.
    public static final int DEFAULT_NUM_RESOURCE_TOWERS = 7;
    // Sentinel: let World pick the tower count with a match-seeded roll that is identical on every
    // client. Never use java.util.Random/ThreadLocalRandom directly for simulation-visible values -
    // each peer would roll a different number and the lockstep simulation would desync.
    public static final int NUM_RESOURCE_TOWERS_RANDOM = -1;
    // Roll bounds used when NUM_RESOURCE_TOWERS_RANDOM is requested.
    public static final int MIN_RANDOM_RESOURCE_TOWERS = 1;
    public static final int MAX_RANDOM_RESOURCE_TOWERS = 50;
    public static final int MIN_KOTH_STATUE_COUNT = 3;
    public static final int MAX_KOTH_STATUE_COUNT = 10;
    public static final int DEFAULT_KOTH_STATUE_COUNT = 5;
    private final @NonNull String map_code;
    private final int initial_unit_count;
    private final int max_unit_count;
    private final int initial_game_speed;
    private final int map_size;
    private final @NonNull GameMode mode;
    // Maximum total chieftains a player can have alive at once.
    private final int max_chieftains;
    // Maximum chieftains a single quarters building can produce.
    private final int max_chieftains_per_quarters;
    // Maximum buildings a player can have alive at once.
    private final int max_building_count;
    // How many statues King of the Island's capture objective uses (3-10, see
    // KingOfTheIslandModeRules for how this is actually applied).
    private final int koth_statue_count;
    // Seconds a chieftain must be idle+undamaged before the AI auto-heals it.
    private final float chieftain_heal_idle_seconds;
    // HP restored per heal tick when an idle chieftain auto-heals.
    private final int chieftain_heal_amount;
    // How many Quarters the AI aims to build.
    private final int target_num_quarters;
    // How many Armories the AI aims to build.
    private final int target_num_armories;
    // Max Quarters the AI builds concurrently.
    private final int max_concurrent_quarters;
    // Max Armories the AI builds concurrently.
    private final int max_concurrent_armories;
    // How many resource-outpost towers the AI builds.
    private final int num_resource_towers;
    // Max towers the AI builds concurrently.
    private final int max_concurrent_towers;
    // Starting warriors by weapon tier, spawned alongside the initial peons at game start. The
    // original game never spawned any starting warriors at all (every UnitInfo construction site for
    // a regular game hardcoded these to 0), so 0 is the genuine original default, not a guess.
    private final int starting_rock_warriors;
    private final int starting_iron_warriors;
    private final int starting_rubber_warriors;
    // Per-magic enable toggles, applied to every player in the match at World construction time (see
    // World.java's player-creation loop). All default to true, matching the game's normal
    // all-enabled state. Index 2 is Convert; Chiefs Courage isn't a magic slot (it's the automatic
    // buff triggered by casting any magic - see Unit.triggerChiefsCourage()), so it gets its own flag
    // rather than a 4th "magic index".
    private final boolean magic1_enabled;
    private final boolean magic2_enabled;
    private final boolean magic3_enabled;
    private final boolean chiefs_courage_enabled;
    // Global switch: when true, every AI player in the match ignores its manually-chosen
    // Easy/Normal/Hard tier and instead seeds its starting difficulty from the player's persisted
    // historical skill rating (AdaptiveAIProfile) and rebalances itself live during the match (see
    // AdvancedAI.nodeAdaptiveDifficulty()). Kept as a single global toggle rather than a new
    // per-slot pulldown entry, since the per-slot difficulty index also feeds the legacy mapcode
    // encoding and the multiplayer RosterTemplate.Fill enum - a new tier there risks breaking
    // mapcode/network compatibility.
    private final boolean adaptive_ai_enabled;
    // Multiplayer: Adaptive AI seeds its starting difficulty from AdaptiveAIProfile, a file of the player's past
    // results in each computer's own game folder - so every machine seeded the same AI differently and the lockstep
    // simulation diverged (checksum mismatch). The host now reads its seed once and it travels here to every player.
    // -1 = not set (older saved settings): each machine falls back to its own profile, as before.
    private final int adaptive_ai_seed_difficulty;
    // When true, player start positions are grouped so that teammates spawn adjacent to one
    // another instead of the normal fully-random/procedural placement - see Landscape.java's
    // generateUnitLocations() for where this is actually consulted.
    private final boolean team_together;
    // Magic energy cost (how much must accumulate before casting) per slot. Defaults match Unit.java's
    // original hardcoded MAX_MAGIC_ENERGY values exactly.
    private final float magic1_cost;
    private final float magic2_cost;
    private final float magic3_cost;
    // the extended chieftain magics (index 3..5): their cost (0: the game's own) and whether they are off
    private final float magic4_cost, magic5_cost, magic6_cost;
    private final boolean magic4_disabled, magic5_disabled, magic6_disabled; // absent in older presets = on
    // Building max HP multiplier, applied on top of each building's base template HP.
    private final float building_health_multiplier;
    // Chieftain max HP multiplier, applied per the chieftain's own effective race (the converted
    // unit's original race if it has a magic race override - see Unit.setMagicRaceOverride() - or
    // its owner's race otherwise), not a single blanket value.
    private final float viking_chief_health_multiplier;
    private final float native_chief_health_multiplier;
    // Applies uniformly to every unit's attack/interaction range via Unit.getRange() - covers melee,
    // ranged, and tower-mounted warriors alike, since they all go through that one centralized method.
    private final float unit_range_multiplier;
    // Per-resource-type armory storage caps, mirroring WorldConfig's fields of the same name so a
    // started game actually carries the values chosen on TerrainMenu's resource-cap sliders.
    private final int armory_resource_cap;
    private final int rock_resource_cap;
    private final int iron_resource_cap;
    private final int rubber_resource_cap;
    // Free-form rule: round building footprints and any-angle (string-pulled) unit paths instead of the
    // square, 8-direction grid look. Off by default; old clients simply don't see the field (serialVersionUID
    // is fixed, so Java serialization ignores unknown fields).
    private final boolean free_form;
    private final boolean weather_events; // natural disasters (New Tides)
    private final int fog_of_war; // FogOfWar.ALL_VISIBLE, NORMAL or EXPLORED
    // Extended rules: new units (Champion, Scout) and buildings (Palisade, Shrine). Off by default.
    private final boolean extended;
    // Island Wars: the game's islands and upgrades, as IslandWarsSetup text ("" when not an Island Wars game).
    private @NonNull String island_wars; // set again in the lobby for an Island Wars match
    private final boolean ships;
    private final boolean night;
    private final byte precip;

    public WorldParameters(int initial_game_speed, @NonNull String map_code, int initial_unit_count,
            int max_unit_count) {
        this(initial_game_speed, map_code, initial_unit_count, max_unit_count, Game.SIZE_NONE, GameMode.STANDARD);
    }

    public WorldParameters(int initial_game_speed, @NonNull String map_code, int initial_unit_count, int max_unit_count,
            int map_size) {
        this(initial_game_speed, map_code, initial_unit_count, max_unit_count, map_size, GameMode.STANDARD);
    }

    public WorldParameters(int initial_game_speed, @NonNull String map_code, int initial_unit_count, int max_unit_count,
            int map_size, @NonNull GameMode mode) {
        this(builder().initialGameSpeed(initial_game_speed).mapcode(map_code).initialUnitCount(
                initial_unit_count).maxUnitCount(max_unit_count).mapSize(map_size).mode(mode));
    }

    private WorldParameters(@NonNull Builder b) {
        this.map_code = b.mapcode;
        this.initial_unit_count = b.initial_unit_count;
        this.max_unit_count = b.max_unit_count;
        this.initial_game_speed = b.initial_game_speed;
        this.map_size = b.map_size;
        this.mode = b.mode;
        this.max_chieftains = b.max_chieftains;
        this.max_chieftains_per_quarters = b.max_chieftains_per_quarters;
        this.max_building_count = b.max_building_count;
        this.koth_statue_count = b.koth_statue_count;
        this.chieftain_heal_idle_seconds = b.chieftain_heal_idle_seconds;
        this.chieftain_heal_amount = b.chieftain_heal_amount;
        this.target_num_quarters = b.target_num_quarters;
        this.target_num_armories = b.target_num_armories;
        this.max_concurrent_quarters = b.max_concurrent_quarters;
        this.max_concurrent_armories = b.max_concurrent_armories;
        this.num_resource_towers = b.num_resource_towers;
        this.max_concurrent_towers = b.max_concurrent_towers;
        this.starting_rock_warriors = b.starting_rock_warriors;
        this.starting_iron_warriors = b.starting_iron_warriors;
        this.starting_rubber_warriors = b.starting_rubber_warriors;
        this.magic1_enabled = b.magic1_enabled;
        this.magic2_enabled = b.magic2_enabled;
        this.magic3_enabled = b.magic3_enabled;
        this.chiefs_courage_enabled = b.chiefs_courage_enabled;
        this.adaptive_ai_enabled = b.adaptive_ai_enabled;
        this.adaptive_ai_seed_difficulty = b.adaptive_ai_seed_difficulty;
        this.team_together = b.team_together;
        this.magic1_cost = b.magic1_cost;
        this.magic2_cost = b.magic2_cost;
        this.magic3_cost = b.magic3_cost;
        this.magic4_cost = b.magic4_cost;
        this.magic5_cost = b.magic5_cost;
        this.magic6_cost = b.magic6_cost;
        this.magic4_disabled = b.magic4_disabled;
        this.magic5_disabled = b.magic5_disabled;
        this.magic6_disabled = b.magic6_disabled;
        this.building_health_multiplier = b.building_health_multiplier;
        this.viking_chief_health_multiplier = b.viking_chief_health_multiplier;
        this.native_chief_health_multiplier = b.native_chief_health_multiplier;
        this.unit_range_multiplier = b.unit_range_multiplier;
        this.armory_resource_cap = b.armory_resource_cap;
        this.rock_resource_cap = b.rock_resource_cap;
        this.iron_resource_cap = b.iron_resource_cap;
        this.rubber_resource_cap = b.rubber_resource_cap;
        this.free_form = b.free_form;
        this.weather_events = b.weather_events;
        this.fog_of_war = b.fog_of_war;
        this.extended = b.extended;
        this.island_wars = b.island_wars;
        this.ships = b.ships;
        this.night = b.weather.isNight();
        this.precip = (byte) b.weather.getPrecip().ordinal();
    }

    public static @NonNull Builder builder() {
        return new Builder();
    }

    public @NonNull String getMapcode() {
        return map_code;
    }

    public int getInitialUnitCount() {
        return initial_unit_count;
    }

    public int getMaxUnitCount() {
        return max_unit_count;
    }

    public int getInitialGameSpeed() {
        return initial_game_speed;
    }

    public int getMapSize() {
        return map_size;
    }

    public @NonNull GameMode getGameMode() {
        return mode;
    }

    // Returns the maximum total chieftains a player can have alive at once.
    public int getMaxChieftains() {
        return max_chieftains;
    }

    // Returns the maximum chieftains a single quarters building can produce.
    public int getMaxChieftainsPerQuarters() {
        return max_chieftains_per_quarters;
    }

    // Returns the maximum buildings a player can have alive at once.
    public int getMaxBuildingCount() {
        return max_building_count;
    }

    // Returns how many statues King of the Island's capture objective uses.
    public int getKothStatueCount() {
        return koth_statue_count;
    }

    // Seconds a chieftain must be idle+undamaged before the AI auto-heals it.
    public float getChieftainHealIdleSeconds() {
        return chieftain_heal_idle_seconds;
    }

    // HP restored per heal tick when an idle chieftain auto-heals.
    public int getChieftainHealAmount() {
        return chieftain_heal_amount;
    }

    // How many Quarters the AI aims to build.
    public int getTargetNumQuarters() {
        return target_num_quarters;
    }

    // How many Armories the AI aims to build.
    public int getTargetNumArmories() {
        return target_num_armories;
    }

    // Max Quarters the AI builds concurrently.
    public int getMaxConcurrentQuarters() {
        return max_concurrent_quarters;
    }

    // Max Armories the AI builds concurrently.
    public int getMaxConcurrentArmories() {
        return max_concurrent_armories;
    }

    // How many resource-outpost towers the AI builds.
    public int getNumResourceTowers() {
        return num_resource_towers;
    }

    // Max towers the AI builds concurrently.
    public int getMaxConcurrentTowers() {
        return max_concurrent_towers;
    }

    public int getStartingRockWarriors() {
        return starting_rock_warriors;
    }

    public int getStartingIronWarriors() {
        return starting_iron_warriors;
    }

    public int getStartingRubberWarriors() {
        return starting_rubber_warriors;
    }

    public boolean isMagic1Enabled() {
        return magic1_enabled;
    }

    public boolean isMagic2Enabled() {
        return magic2_enabled;
    }

    public boolean isMagic3Enabled() {
        return magic3_enabled;
    }

    public boolean isChiefsCourageEnabled() {
        return chiefs_courage_enabled;
    }

    public boolean isAdaptiveAiEnabled() {
        return adaptive_ai_enabled;
    }

    public int getAdaptiveAiSeedDifficulty() {
        return adaptive_ai_seed_difficulty;
    }

    public boolean isTeamTogether() {
        return team_together;
    }

    public boolean isWeather() {
        return weather_events;
    }

    public int getFogOfWar() {
        return fog_of_war;
    }

    public boolean isFreeForm() {
        return free_form;
    }

    public @NonNull String getIslandWars() {
        return island_wars == null ? "" : island_wars;
    }

    public void setIslandWars(@NonNull String setup) {
        this.island_wars = setup;
    }

    public boolean isExtended() {
        return extended;
    }

    public float getMagic1Cost() {
        return magic1_cost;
    }

    public float getMagic2Cost() {
        return magic2_cost;
    }

    public float getMagic3Cost() {
        return magic3_cost;
    }

    // the extended chieftain magics (index 3..5: Spirit Dance / War Cry, Ancestor Shield / Berserk, Healing Rain /
    // Fire Storm): their cost (0: the game's own) and whether they are on
    public float getExtraMagicCost(int index) {
        return switch (index) {
            case 3 -> magic4_cost;
            case 4 -> magic5_cost;
            case 5 -> magic6_cost;
            default -> 0f;
        };
    }

    public boolean isExtraMagicEnabled(int index) {
        return !switch (index) {
            case 3 -> magic4_disabled;
            case 4 -> magic5_disabled;
            case 5 -> magic6_disabled;
            default -> false;
        };
    }

    public float getBuildingHealthMultiplier() {
        return building_health_multiplier;
    }

    // Looks up the chief health multiplier for a given race index, rather than making every caller
    // branch on RACE_VIKINGS/RACE_NATIVES themselves. Returns 1.0 (no change) for any race index this
    // game doesn't recognize, rather than throwing - defensive since race indices are plain ints, not
    // an enum the compiler can exhaustively check.
    public float getChiefHealthMultiplier(int race_index) {
        if (race_index == RacesResources.RACE_VIKINGS)
            return viking_chief_health_multiplier;
        if (race_index == RacesResources.RACE_NATIVES)
            return native_chief_health_multiplier;
        return 1f;
    }

    public float getUnitRangeMultiplier() {
        return unit_range_multiplier;
    }

    public int getArmoryResourceCap() {
        return armory_resource_cap;
    }

    public int getRockResourceCap() {
        return rock_resource_cap;
    }

    public int getIronResourceCap() {
        return iron_resource_cap;
    }

    public int getRubberResourceCap() {
        return rubber_resource_cap;
    }

    public boolean isShipsEnabled() {
        return ships;
    }

    public @NonNull WeatherConditions getWeather() {
        return new WeatherConditions(night, WeatherConditions.Precip.fromIndex(precip));
    }

    public static final class Builder {
        private @NonNull String mapcode = "";
        private int initial_unit_count;
        private int max_unit_count;
        private int initial_game_speed;
        private int map_size = Game.SIZE_NONE;
        private @NonNull GameMode mode = GameMode.STANDARD;
        // Default chieftain limits, matching the original hardcoded values.
        private int max_chieftains = 3;
        private int max_chieftains_per_quarters = 1;
        // Default building limit, matching Player.MAX_BUILDING_COUNT (1200).
        private int max_building_count = 20;
        private int koth_statue_count = DEFAULT_KOTH_STATUE_COUNT;
        // Defaults below match the original hardcoded AdvancedAI constants.
        private float chieftain_heal_idle_seconds = 10f;
        private int chieftain_heal_amount = 50;
        private int target_num_quarters = 3;
        private int target_num_armories = 1;
        private int max_concurrent_quarters = 2;
        private int max_concurrent_armories = 1;
        // Was a ThreadLocalRandom roll, which gave every client a different value and desynced
        // multiplayer. Fixed default now; pass NUM_RESOURCE_TOWERS_RANDOM for a deterministic roll.
        private int num_resource_towers = DEFAULT_NUM_RESOURCE_TOWERS;
        private int max_concurrent_towers = 6;
        // See the field comment on WorldParameters.starting_rock_warriors for why 0 is the genuine
        // original default.
        private int starting_rock_warriors = 0;
        private int starting_iron_warriors = 0;
        private int starting_rubber_warriors = 0;
        private boolean magic1_enabled = true;
        private boolean magic2_enabled = true;
        private boolean magic3_enabled = true;
        private boolean chiefs_courage_enabled = true;
        // Off by default - opt-in experimental feature.
        private boolean adaptive_ai_enabled = false;
        private int adaptive_ai_seed_difficulty = -1;
        private boolean team_together = false;
        private boolean free_form = false;
        private boolean weather_events = false;
        private int fog_of_war = 0;
        private boolean extended = false;
        private @NonNull String island_wars = "";
        // Defaults match Unit.java's original hardcoded MAX_MAGIC_ENERGY values exactly.
        private float magic1_cost = 40f;
        private float magic2_cost = 70f;
        private float magic3_cost = 120f;
        private float magic4_cost, magic5_cost, magic6_cost;
        private boolean magic4_disabled, magic5_disabled, magic6_disabled;
        private float building_health_multiplier = 1f;
        private float viking_chief_health_multiplier = 1f;
        private float native_chief_health_multiplier = 1f;
        private float unit_range_multiplier = 1f;
        private int armory_resource_cap = 50000;
        private int rock_resource_cap = 50000;
        private int iron_resource_cap = 50000;
        private int rubber_resource_cap = 50000;
        private boolean ships;
        private @NonNull WeatherConditions weather = WeatherConditions.DEFAULT;

        private Builder() {
        }

        public @NonNull Builder mapcode(@NonNull String mapcode) {
            this.mapcode = mapcode;
            return this;
        }

        public @NonNull Builder initialUnitCount(int v) {
            this.initial_unit_count = v;
            return this;
        }

        // Alias used by the custom-options UI (TerrainMenu) for the "Initial units" setting.
        public @NonNull Builder initialUnitCountSetting(int v) {
            this.initial_unit_count = v;
            return this;
        }

        public @NonNull Builder maxUnitCount(int v) {
            this.max_unit_count = v;
            return this;
        }

        public @NonNull Builder initialGameSpeed(int v) {
            this.initial_game_speed = v;
            return this;
        }

        public @NonNull Builder mapSize(int v) {
            this.map_size = v;
            return this;
        }

        public @NonNull Builder mode(@NonNull GameMode mode) {
            this.mode = mode;
            return this;
        }

        // Set the maximum total chieftains a player can have alive at once.
        public @NonNull Builder maxChieftains(int v) {
            this.max_chieftains = v;
            return this;
        }

        // Set the maximum chieftains a single quarters building can produce.
        public @NonNull Builder maxChieftainsPerQuarters(int v) {
            this.max_chieftains_per_quarters = v;
            return this;
        }

        // Set the maximum buildings a player can have alive at once.
        public @NonNull Builder maxBuildingCount(int v) {
            this.max_building_count = v;
            return this;
        }

        // Set how many statues King of the Island's capture objective uses. Clamped to
        // MIN_KOTH_STATUE_COUNT..MAX_KOTH_STATUE_COUNT here rather than trusting the caller, since
        // this value ends up driving a fixed-size scan/placement loop in
        // KingOfTheIslandModeRules - an out-of-range value there wouldn't fail loudly, it would
        // just place too many or too few statues.
        public @NonNull Builder kothStatueCount(int v) {
            this.koth_statue_count = Math.clamp(v, MIN_KOTH_STATUE_COUNT, MAX_KOTH_STATUE_COUNT);
            return this;
        }

        // Seconds a chieftain must be idle+undamaged before the AI auto-heals it.
        public @NonNull Builder chieftainHealIdleSeconds(float v) {
            this.chieftain_heal_idle_seconds = v;
            return this;
        }

        // HP restored per heal tick when an idle chieftain auto-heals.
        public @NonNull Builder chieftainHealAmount(int v) {
            this.chieftain_heal_amount = v;
            return this;
        }

        // How many Quarters the AI aims to build.
        public @NonNull Builder targetNumQuarters(int v) {
            this.target_num_quarters = v;
            return this;
        }

        // How many Armories the AI aims to build.
        public @NonNull Builder targetNumArmories(int v) {
            this.target_num_armories = v;
            return this;
        }

        // Max Quarters the AI builds concurrently.
        public @NonNull Builder maxConcurrentQuarters(int v) {
            this.max_concurrent_quarters = v;
            return this;
        }

        // Max Armories the AI builds concurrently.
        public @NonNull Builder maxConcurrentArmories(int v) {
            this.max_concurrent_armories = v;
            return this;
        }

        // How many resource-outpost towers the AI builds.
        public @NonNull Builder numResourceTowers(int v) {
            this.num_resource_towers = v;
            return this;
        }

        // Max towers the AI builds concurrently.
        public @NonNull Builder maxConcurrentTowers(int v) {
            this.max_concurrent_towers = v;
            return this;
        }

        public @NonNull Builder startingRockWarriors(int v) {
            this.starting_rock_warriors = v;
            return this;
        }

        public @NonNull Builder startingIronWarriors(int v) {
            this.starting_iron_warriors = v;
            return this;
        }

        public @NonNull Builder startingRubberWarriors(int v) {
            this.starting_rubber_warriors = v;
            return this;
        }

        public @NonNull Builder magic1Enabled(boolean v) {
            this.magic1_enabled = v;
            return this;
        }

        public @NonNull Builder magic2Enabled(boolean v) {
            this.magic2_enabled = v;
            return this;
        }

        public @NonNull Builder magic3Enabled(boolean v) {
            this.magic3_enabled = v;
            return this;
        }

        public @NonNull Builder chiefsCourageEnabled(boolean v) {
            this.chiefs_courage_enabled = v;
            return this;
        }

        public @NonNull Builder adaptiveAiEnabled(boolean v) {
            this.adaptive_ai_enabled = v;
            return this;
        }

        public @NonNull Builder adaptiveAiSeedDifficulty(int v) {
            this.adaptive_ai_seed_difficulty = v;
            return this;
        }

        public @NonNull Builder fogOfWar(int v) {
            this.fog_of_war = v;
            return this;
        }

        public @NonNull Builder weatherEvents(boolean v) {
            this.weather_events = v;
            return this;
        }

        public @NonNull Builder freeForm(boolean v) {
            this.free_form = v;
            return this;
        }

        public @NonNull Builder islandWars(@NonNull String v) {
            this.island_wars = v;
            return this;
        }

        public @NonNull Builder extended(boolean v) {
            this.extended = v;
            return this;
        }

        public @NonNull Builder teamTogether(boolean v) {
            this.team_together = v;
            return this;
        }

        public @NonNull Builder magic1Cost(float v) {
            this.magic1_cost = v;
            return this;
        }

        public @NonNull Builder magic2Cost(float v) {
            this.magic2_cost = v;
            return this;
        }

        public @NonNull Builder magic3Cost(float v) {
            this.magic3_cost = v;
            return this;
        }

        public @NonNull Builder extraMagicCost(int index, float v) {
            if (index == 3) this.magic4_cost = v;
            else if (index == 4) this.magic5_cost = v;
            else if (index == 5) this.magic6_cost = v;
            return this;
        }

        public @NonNull Builder extraMagicEnabled(int index, boolean on) {
            if (index == 3) this.magic4_disabled = !on;
            else if (index == 4) this.magic5_disabled = !on;
            else if (index == 5) this.magic6_disabled = !on;
            return this;
        }

        public @NonNull Builder buildingHealthMultiplier(float v) {
            this.building_health_multiplier = v;
            return this;
        }

        public @NonNull Builder vikingChiefHealthMultiplier(float v) {
            this.viking_chief_health_multiplier = v;
            return this;
        }

        public @NonNull Builder nativeChiefHealthMultiplier(float v) {
            this.native_chief_health_multiplier = v;
            return this;
        }

        public @NonNull Builder unitRangeMultiplier(float v) {
            this.unit_range_multiplier = v;
            return this;
        }

        public @NonNull Builder armoryResourceCap(int v) {
            this.armory_resource_cap = v;
            return this;
        }

        public @NonNull Builder rockResourceCap(int v) {
            this.rock_resource_cap = v;
            return this;
        }

        public @NonNull Builder ironResourceCap(int v) {
            this.iron_resource_cap = v;
            return this;
        }

        public @NonNull Builder rubberResourceCap(int v) {
            this.rubber_resource_cap = v;
            return this;
        }

        public @NonNull Builder ships(boolean v) {
            this.ships = v;
            return this;
        }

        public @NonNull Builder weather(@NonNull WeatherConditions v) {
            this.weather = v;
            return this;
        }

        public @NonNull WorldParameters build() {
            return new WorldParameters(this);
        }
    }
}
