package com.oddlabs.matchmaking;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonPOJOBuilder;
import org.jspecify.annotations.NonNull;

import java.io.Serial;
import java.io.Serializable;

/**
 * World-level options a preset captures: the terrain and pacing that exist in every mode. Mode-specific options live in
 * {@link GameModeOptions} instead. Stored as raw UI indices/values so {@code TerrainMenu} can stamp them straight back
 * onto its pulldowns and sliders.
 */
@JsonDeserialize(builder = WorldConfig.Builder.class)
public final class WorldConfig implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private final int gamespeed;
    private final int island_size;
    private final int terrain_type;
    private final int hills;
    private final int vegetation;
    private final int supplies;
    // The following mirror WorldParameters' own settings so a preset can actually round-trip them -
    // previously this class only ever carried the original 6 terrain/pacing fields above, so applying
    // a preset (or even just re-saving one) silently reset every custom AI/population setting back to
    // its default, since there was nowhere to persist the value the player had actually chosen.
    private final int initial_unit_count;
    private final int max_unit_count;
    private final int max_chieftains;
    private final int max_chieftains_per_quarters;
    private final int max_building_count;
    private final float chieftain_heal_idle_seconds;
    private final int chieftain_heal_amount;
    private final int target_num_quarters;
    private final int target_num_armories;
    private final int max_concurrent_quarters;
    private final int max_concurrent_armories;
    private final int num_resource_towers;
    private final int max_concurrent_towers;
    // Mirrors WorldParameters.koth_statue_count so presets can round-trip it too - added
    // alongside King of the Island's statue-count setting, following this class's own established
    // "every WorldParameters field needs a WorldConfig mirror" rule (see class comment above).
    private final int koth_statue_count;
    private final int starting_rock_warriors;
    private final int starting_iron_warriors;
    private final int starting_rubber_warriors;
    private final boolean magic1_enabled;
    private final boolean magic2_enabled;
    private final boolean magic3_enabled;
    private final boolean chiefs_courage_enabled;
    // Mirrors WorldParameters.adaptive_ai_enabled so presets can round-trip it too.
    private final boolean adaptive_ai_enabled;
    // Mirrors WorldParameters.team_together so presets can round-trip it too.
    private final boolean team_together;
    // Mirrors WorldParameters.free_form (round footprints, any-angle paths).
    // Mirrors WorldParameters.extended (new units and buildings).
    private final boolean free_form;
    private final boolean extended;
    private final boolean weather;
    private final int fog_of_war;
    private final float magic1_cost;
    private final float magic2_cost;
    private final float magic3_cost;
    // the extended chieftain magics (index 3..5): their cost (0: the game's own) and whether they are off
    private final float magic4_cost, magic5_cost, magic6_cost;
    private final boolean magic4_disabled, magic5_disabled, magic6_disabled; // absent in older presets = on
    private final float building_health_multiplier;
    private final float viking_chief_health_multiplier;
    private final float native_chief_health_multiplier;
    private final float unit_range_multiplier;
    // Per-resource-type armory storage caps used by the resource-cap sliders on TerrainMenu -
    // missing from this WorldConfig, which caused compile failures against the main module (Builder
    // methods/getters referenced but not defined here).
    private final int armory_resource_cap;
    private final int rock_resource_cap;
    private final int iron_resource_cap;
    private final int rubber_resource_cap;
    private final boolean ships;
    private final boolean night;
    private final int precip;

    private WorldConfig(@NonNull Builder b) {
        this.gamespeed = b.gamespeed;
        this.island_size = b.island_size;
        this.terrain_type = b.terrain_type;
        this.hills = b.hills;
        this.vegetation = b.vegetation;
        this.supplies = b.supplies;
        this.initial_unit_count = b.initial_unit_count;
        this.max_unit_count = b.max_unit_count;
        this.max_chieftains = b.max_chieftains;
        this.max_chieftains_per_quarters = b.max_chieftains_per_quarters;
        this.max_building_count = b.max_building_count;
        this.chieftain_heal_idle_seconds = b.chieftain_heal_idle_seconds;
        this.chieftain_heal_amount = b.chieftain_heal_amount;
        this.target_num_quarters = b.target_num_quarters;
        this.target_num_armories = b.target_num_armories;
        this.max_concurrent_quarters = b.max_concurrent_quarters;
        this.max_concurrent_armories = b.max_concurrent_armories;
        this.num_resource_towers = b.num_resource_towers;
        this.max_concurrent_towers = b.max_concurrent_towers;
        this.koth_statue_count = b.koth_statue_count;
        this.starting_rock_warriors = b.starting_rock_warriors;
        this.starting_iron_warriors = b.starting_iron_warriors;
        this.starting_rubber_warriors = b.starting_rubber_warriors;
        this.magic1_enabled = b.magic1_enabled;
        this.magic2_enabled = b.magic2_enabled;
        this.magic3_enabled = b.magic3_enabled;
        this.chiefs_courage_enabled = b.chiefs_courage_enabled;
        this.adaptive_ai_enabled = b.adaptive_ai_enabled;
        this.team_together = b.team_together;
        this.free_form = b.free_form;
        this.extended = b.extended;
        this.weather = b.weather;
        this.fog_of_war = b.fog_of_war;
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
        this.ships = b.ships;
        this.night = b.night;
        this.precip = b.precip;
    }

    public static @NonNull Builder builder() {
        return new Builder();
    }

    public static @NonNull WorldConfig defaults() {
        return new Builder().build();
    }

    public int getGamespeed() {
        return gamespeed;
    }

    public int getIslandSize() {
        return island_size;
    }

    public int getTerrainType() {
        return terrain_type;
    }

    public int getHills() {
        return hills;
    }

    public int getVegetation() {
        return vegetation;
    }

    public int getSupplies() {
        return supplies;
    }

    public int getInitialUnitCount() {
        return initial_unit_count;
    }

    public int getMaxUnitCount() {
        return max_unit_count;
    }

    public int getMaxChieftains() {
        return max_chieftains;
    }

    public int getMaxChieftainsPerQuarters() {
        return max_chieftains_per_quarters;
    }

    public int getMaxBuildingCount() {
        return max_building_count;
    }

    public float getChieftainHealIdleSeconds() {
        return chieftain_heal_idle_seconds;
    }

    public int getChieftainHealAmount() {
        return chieftain_heal_amount;
    }

    public int getTargetNumQuarters() {
        return target_num_quarters;
    }

    public int getTargetNumArmories() {
        return target_num_armories;
    }

    public int getMaxConcurrentQuarters() {
        return max_concurrent_quarters;
    }

    public int getMaxConcurrentArmories() {
        return max_concurrent_armories;
    }

    public int getNumResourceTowers() {
        return num_resource_towers;
    }

    public int getMaxConcurrentTowers() {
        return max_concurrent_towers;
    }

    public int getKothStatueCount() {
        return koth_statue_count;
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

    public boolean isTeamTogether() {
        return team_together;
    }

    public boolean isFreeForm() {
        return free_form;
    }

    public boolean isWeather() {
        return weather;
    }

    /** 0 everything is visible, 1 fog of war, 2 fog of war over an island that is already explored. */
    public int getFogOfWar() {
        return fog_of_war;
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

    public float getVikingChiefHealthMultiplier() {
        return viking_chief_health_multiplier;
    }

    public float getNativeChiefHealthMultiplier() {
        return native_chief_health_multiplier;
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

    // the official presets' names for the same settings
    public int getMaxUnits() {
        return max_unit_count;
    }

    public int getStartingUnits() {
        return initial_unit_count;
    }

    public int getMaxBuildings() {
        return max_building_count;
    }

    public boolean isShips() {
        return ships;
    }

    public boolean isNight() {
        return night;
    }

    public int getPrecip() {
        return precip;
    }

    @JsonPOJOBuilder(buildMethodName = "build", withPrefix = "")
    public static final class Builder {
        private int gamespeed;
        private int island_size;
        private int terrain_type;
        private int hills;
        private int vegetation;
        private int supplies;
        // Defaults mirror WorldParameters.Builder's own defaults exactly, so a WorldConfig.defaults()
        // preset behaves identically to never having applied a preset at all.
        private int initial_unit_count;
        private int max_unit_count;
        private int max_chieftains = 3;
        private int max_chieftains_per_quarters = 1;
        private int max_building_count = 20;
        private float chieftain_heal_idle_seconds = 10f;
        private int chieftain_heal_amount = 50;
        private int target_num_quarters = 3;
        private int target_num_armories = 1;
        private int max_concurrent_quarters = 2;
        private int max_concurrent_armories = 1;
        private int num_resource_towers = 6;
        private int max_concurrent_towers = 6;
        private int koth_statue_count = 5; // matches WorldParameters.DEFAULT_KOTH_STATUE_COUNT; not referenced directly since WorldConfig (in the common/matchmaking module) doesn't depend on WorldParameters (in the tt module) - see this class's own package for why it mirrors fields as plain values instead
        private int starting_rock_warriors = 0;
        private int starting_iron_warriors = 0;
        private int starting_rubber_warriors = 0;
        private boolean magic1_enabled = true;
        private boolean magic2_enabled = true;
        private boolean magic3_enabled = true;
        private boolean chiefs_courage_enabled = true;
        private boolean adaptive_ai_enabled = false;
        private boolean team_together = false;
        private boolean free_form = false;
        private boolean extended = false;
        private boolean weather = false;
        private int fog_of_war = 0;
        private float magic1_cost = 40f;
        private float magic2_cost = 70f;
        private float magic3_cost = 120f;
        private float magic4_cost, magic5_cost, magic6_cost;
        private boolean magic4_disabled, magic5_disabled, magic6_disabled;
        private float building_health_multiplier = 1f;
        private float viking_chief_health_multiplier = 1f;
        private float native_chief_health_multiplier = 1f;
        private float unit_range_multiplier = 1f;
        // Defaults match TerrainMenu's DEFAULT_RESOURCE_CAP so an unmodified preset behaves like
        // never having applied one.
        private int armory_resource_cap = 50000;
        private int rock_resource_cap = 50000;
        private int iron_resource_cap = 50000;
        private int rubber_resource_cap = 50000;
        private boolean ships;
        private boolean night;
        private int precip;

        private Builder() {
        }

        public @NonNull Builder gamespeed(int gamespeed) {
            this.gamespeed = gamespeed;
            return this;
        }

        public @NonNull Builder islandSize(int island_size) {
            this.island_size = island_size;
            return this;
        }

        public @NonNull Builder terrainType(int terrain_type) {
            this.terrain_type = terrain_type;
            return this;
        }

        public @NonNull Builder hills(int hills) {
            this.hills = hills;
            return this;
        }

        public @NonNull Builder vegetation(int vegetation) {
            this.vegetation = vegetation;
            return this;
        }

        public @NonNull Builder supplies(int supplies) {
            this.supplies = supplies;
            return this;
        }

        public @NonNull Builder initialUnitCount(int v) {
            this.initial_unit_count = v;
            return this;
        }

        public @NonNull Builder maxUnitCount(int v) {
            this.max_unit_count = v;
            return this;
        }

        public @NonNull Builder maxChieftains(int v) {
            this.max_chieftains = v;
            return this;
        }

        public @NonNull Builder maxChieftainsPerQuarters(int v) {
            this.max_chieftains_per_quarters = v;
            return this;
        }

        public @NonNull Builder maxBuildingCount(int v) {
            this.max_building_count = v;
            return this;
        }

        public @NonNull Builder chieftainHealIdleSeconds(float v) {
            this.chieftain_heal_idle_seconds = v;
            return this;
        }

        public @NonNull Builder chieftainHealAmount(int v) {
            this.chieftain_heal_amount = v;
            return this;
        }

        public @NonNull Builder targetNumQuarters(int v) {
            this.target_num_quarters = v;
            return this;
        }

        public @NonNull Builder targetNumArmories(int v) {
            this.target_num_armories = v;
            return this;
        }

        public @NonNull Builder maxConcurrentQuarters(int v) {
            this.max_concurrent_quarters = v;
            return this;
        }

        public @NonNull Builder maxConcurrentArmories(int v) {
            this.max_concurrent_armories = v;
            return this;
        }

        public @NonNull Builder numResourceTowers(int v) {
            this.num_resource_towers = v;
            return this;
        }

        public @NonNull Builder maxConcurrentTowers(int v) {
            this.max_concurrent_towers = v;
            return this;
        }

        public @NonNull Builder kothStatueCount(int v) {
            this.koth_statue_count = v;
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

        public @NonNull Builder freeForm(boolean v) {
            this.free_form = v;
            return this;
        }

        public @NonNull Builder fogOfWar(int v) {
            this.fog_of_war = v;
            return this;
        }

        public @NonNull Builder weather(boolean v) {
            this.weather = v;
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

        public @NonNull Builder maxUnits(int max_units) {
            this.max_unit_count = max_units;
            return this;
        }

        public @NonNull Builder startingUnits(int starting_units) {
            this.initial_unit_count = starting_units;
            return this;
        }

        public @NonNull Builder maxBuildings(int max_buildings) {
            this.max_building_count = max_buildings;
            return this;
        }

        public @NonNull Builder ships(boolean ships) {
            this.ships = ships;
            return this;
        }

        public @NonNull Builder night(boolean night) {
            this.night = night;
            return this;
        }

        public @NonNull Builder precip(int precip) {
            this.precip = precip;
            return this;
        }

        public @NonNull WorldConfig build() {
            return new WorldConfig(this);
        }
    }
}
