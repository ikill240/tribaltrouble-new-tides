package com.oddlabs.tt.landscape;

import com.oddlabs.matchmaking.GameMode;
import com.oddlabs.tt.animation.AnimationManager;
import com.oddlabs.tt.event.LocalEventQueue;
import com.oddlabs.tt.fog.FogOfWar;
import com.oddlabs.tt.form.ProgressForm;
import com.oddlabs.tt.global.Settings;
import com.oddlabs.tt.model.AbstractElementNode;
import com.oddlabs.tt.model.RacesResources;
import com.oddlabs.tt.model.Supply;
import com.oddlabs.tt.model.SupplyManager;
import com.oddlabs.tt.model.SupplyManagers;
import com.oddlabs.tt.pathfinder.RegionBuilder;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.AiSurvey;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.player.PlayerInfo;
import com.oddlabs.tt.procedural.Landscape;
import com.oddlabs.tt.render.RenderQueues;
import com.oddlabs.tt.resource.FogInfo;
import com.oddlabs.tt.resource.WorldInfo;
import org.joml.Vector4fc;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

public final class World {
    public static final int GAMESPEED_DONTCARE = -2;

    private static final float[] GAMESPEEDS = new float[]{0.0f, AnimationManager.ANIMATION_SECONDS_PER_TICK / 2, AnimationManager.ANIMATION_SECONDS_PER_TICK * 2f, AnimationManager.ANIMATION_SECONDS_PER_TICK * 3f, AnimationManager.ANIMATION_SECONDS_PER_TICK * 6f //0f /2 * 1.75 * 4
    };

    private final @NonNull HeightMap world;
    private final @NonNull Random random;
    private final @NonNull AnimationManager animation_manager_game_time;
    private final @NonNull AnimationManager animation_manager_real_time;
    private final @NonNull AudioImplementation audio_impl;

    private final int max_unit_count;
    // Mapcode is identical on every peer, so it is a safe seed for match-wide rolls.
    private final @NonNull String map_code;

    public @NonNull String getMapCode() {
        return map_code;
    }

    // Maximum buildings a player can have.
    private final int max_building_count;
    private final int koth_statue_count;
    // Number of units each player starts with.
    private final int initial_unit_count;
    // Maximum total chieftains a player can have.
    private final int max_chieftains;
    // Maximum chieftains a single quarters can produce.
    private final int max_chieftains_per_quarters;
    // AI tuning parameters, sourced from WorldParameters so they stay in sync across clients.
    private final float chieftain_heal_idle_seconds;
    private final int chieftain_heal_amount;
    private final int target_num_quarters;
    private final int target_num_armories;
    private final int max_concurrent_quarters;
    private final int max_concurrent_armories;
    private final int num_resource_towers;
    private final int max_concurrent_towers;
    private final float magic1_cost;
    private final float magic2_cost;
    private final float magic3_cost;
    private final float @NonNull [] extra_magic_cost = new float[RacesResources.NUM_MAGIC];
    private final float building_health_multiplier;
    private final float viking_chief_health_multiplier;
    private final float native_chief_health_multiplier;
    private final float unit_range_multiplier;
    private final boolean free_form;
    private final boolean weather_enabled;
    private final Landscape.@org.jspecify.annotations.NonNull TerrainType terrain_type;

    public Landscape.@org.jspecify.annotations.NonNull TerrainType getTerrainType() {
        return terrain_type;
    }

    private @org.jspecify.annotations.Nullable Weather events;
    private final boolean extended;
    public AiSurvey ai_survey;
    private final @NonNull String island_wars;
    private final boolean ships;
    private @NonNull WeatherConditions weather;
    private final boolean night_match;
    private final @NonNull NotificationListener notification_listener;

    private final @NonNull Player @NonNull [] players;
    private final @NonNull SupplyManagers supply_managers;
    private final @NonNull UnitGrid unit_grid;
    private final @NonNull PatchGroup patch_root;
    private final @NonNull AbstractTreeGroup tree_root;
    private final @NonNull List<int[]> treePositions;
    private final @NonNull AbstractElementNode<?> element_root;
    private final @Nullable RacesResources races_resources;
    private final @NonNull LandscapeResources landscape_resources;
    private final @NonNull FogInfo fog;

    private int global_checksum;
    private int gamespeed;
    private int map_size;
    private final @NonNull GameMode mode;

    public static @NonNull LandscapeResources loadCommon(@NonNull RenderQueues queues) {
        LandscapeResources landscape_resources = new LandscapeResources(queues);
        ProgressForm.progress();
        return landscape_resources;
    }

    public static @NonNull RacesResources loadInGame(@NonNull RenderQueues queues) {
        return new RacesResources(queues);
    }

    public static @NonNull World newWorld(@NonNull AudioImplementation audio_implementation,
            @NonNull LandscapeResources landscape_resources, @Nullable RacesResources races_resources,
            @NonNull NotificationListener notification_listener, @NonNull WorldParameters world_params,
            @NonNull WorldInfo world_info, Landscape.@NonNull TerrainType terrain,
            @NonNull PlayerInfo @NonNull [] player_infos, @NonNull FogInfo fog) {
        Vector4fc[] colors = Arrays.copyOf(Settings.getSettings().team_colours, player_infos.length);
        return newWorld(audio_implementation, landscape_resources, races_resources, notification_listener,
                world_params, world_info, terrain, player_infos, fog, colors);
    }

    public static @NonNull World newWorld(@NonNull AudioImplementation audio_implementation,
            @NonNull LandscapeResources landscape_resources, @Nullable RacesResources races_resources,
            @NonNull NotificationListener notification_listener, @NonNull WorldParameters world_params,
            @NonNull WorldInfo world_info, Landscape.@NonNull TerrainType terrain,
            @NonNull PlayerInfo @NonNull [] player_infos, @NonNull FogInfo fog,
            @NonNull Vector4fc @NonNull [] colors) {
        ProgressForm.progress();
        World world = new World(audio_implementation, landscape_resources, races_resources, notification_listener,
                world_params, world_info, terrain, player_infos, fog, colors);
        ProgressForm.progress();
        ProgressForm.progress(1 / 5f);
        ProgressForm.progress();
        Player[] players = world.getPlayers();
        for (short i = 0; i < players.length; i++) {
            Player player = players[i];
            assert player != null;
            if (i < world_info.starting_locations().length)
                player.init(world_info.starting_locations()[i]);
            else { // the Zombies mode's dead start in the middle of the map
                float c = world.getHeightMap().getMetersPerWorld() * .5f;
                player.init(new float[]{c, c});
            }
        }
        world.fog_of_war = FogOfWar.create(world, world_params);
        return world;
    }

    public com.oddlabs.tt.resource.@NonNull FogInfo getFog() {
        return fog;
    }

    public @NonNull LandscapeResources getLandscapeResources() {
        return landscape_resources;
    }

    public @Nullable RacesResources getRacesResources() {
        return races_resources;
    }

    public @NonNull AudioImplementation getAudio() {
        return audio_impl;
    }

    public int getChecksum() {
        return global_checksum;
    }

    public void updateGlobalChecksum(int value) {
        global_checksum += value;
    }

    public int getGamespeed() {
        return gamespeed;
    }

    public int getMapSize() {
        return map_size;
    }

    private boolean many_islands;

    /**
     * Whether the tribes may need ships: an archipelago game, or (New Tides) any island split into several by the sea -
     * the saga's island maps were made that way without the archipelago size, and the computer players never put to
     * sea there.
     */
    public boolean isArchipelago() {
        return map_size == com.oddlabs.matchmaking.Game.SIZE_ARCHIPELAGO || extended && many_islands;
    }

    public @NonNull GameMode getGameMode() {
        return mode;
    }

    public float getSecondsPerTick() {
        return GAMESPEEDS[gamespeed];
    }

    public static boolean isValidPreferredGamespeed(int speed) {
        return speed == GAMESPEED_DONTCARE || isValidGamespeed(speed);
    }

    public static boolean isValidGamespeed(int speed) {
        return speed >= 0 && speed < GAMESPEEDS.length;
    }

    public void gamespeedChanged() {
        int new_gamespeed = GAMESPEED_DONTCARE;
        for (Player player : players) {
            int gamespeed = player.getPreferredGamespeed();
            if (gamespeed != GAMESPEED_DONTCARE) {
                if (new_gamespeed != GAMESPEED_DONTCARE && gamespeed != new_gamespeed)
                    return;
                new_gamespeed = gamespeed;
            }
        }
        if (new_gamespeed != GAMESPEED_DONTCARE && new_gamespeed != gamespeed) {
            gamespeed = new_gamespeed;
            getNotificationListener().gamespeedChanged(gamespeed);
        }
    }

    private @Nullable FogOfWar fog_of_war; // null: everything is visible

    public @Nullable FogOfWar getFogOfWar() {
        return fog_of_war;
    }

    public void tick(float t) {
        // Speed-scaled simulated game-seconds for this tick - identical to what's passed into
        // runAnimations() below (and from there into every Unit's doAnimate(), which is what decays
        // Chiefs Courage buff durations). Reusing this same value for the cooldown tick keeps the
        // cooldown and the buff's own duration consistent with each other under game-speed changes.
        float game_time_t = getSecondsPerTick() * t / AnimationManager.ANIMATION_SECONDS_PER_TICK;
        if (fog_of_war != null)
            fog_of_war.tick();
        for (Player player : getPlayers()) { // advance each player's Chiefs Courage cooldown exactly once per world tick
            player.tickChiefsCourageCooldown(game_time_t); // NOT done from Unit.doAnimate(), which runs once per unit per tick and would over-decrement a per-player resource
            if (getTick() % 40 == 7) {
                player.measureStrength();
            }
        }
        getAnimationManagerGameTime().runAnimations(game_time_t); // reuses game_time_t computed above instead of recomputing the same expression
        if (weather_enabled && players != null && players.length > 0) {
            if (events == null)
                events = new Weather(this);
            events.animate(game_time_t);
        } else if (events != null) // the gods' weather without the Weather option
            events.animate(game_time_t);
        if (market_prices != null) // prices drift back
            market_prices.animate(game_time_t);
        getAnimationManagerRealTime().runAnimations(t/*AnimationManager.ANIMATION_SECONDS_PER_TICK*/);
    }

    public int getTick() {
        return getAnimationManagerRealTime().getTick();
    }

    private World(@NonNull AudioImplementation audio_implementation, @NonNull LandscapeResources landscape_resources,
            @Nullable RacesResources races_resources, @NonNull NotificationListener notification_listener,
            @NonNull WorldParameters world_params, @NonNull WorldInfo world_info,
            Landscape.@NonNull TerrainType terrain, @NonNull PlayerInfo @NonNull [] player_infos,
            @NonNull FogInfo fog, @NonNull Vector4fc @NonNull [] colors) {
        IO.println(
                "****************** Generating landscape at tick " + LocalEventQueue.getQueue().getHighPrecisionManager().getTick() + " ********************");
        this.fog = fog;
        this.landscape_resources = landscape_resources;
        this.races_resources = races_resources;
        this.audio_impl = audio_implementation;
        // Never let the unit cap sit below the starting unit count, otherwise the initial
        // spawn would overflow the player's supply container.
        this.max_unit_count = Math.max(world_params.getMaxUnitCount(),
                world_params.getInitialUnitCount());
        this.map_code = world_params.getMapcode();
        this.max_building_count = world_params.getMaxBuildingCount();
        this.koth_statue_count = world_params.getKothStatueCount();
        this.initial_unit_count = world_params.getInitialUnitCount();
        // TT2: one chieftain per tribe - many chieftains is what Magic Rampage is for
        this.max_chieftains = !world_params.isExtended() ? world_params.getMaxChieftains() : world_params.getGameMode() == com.oddlabs.matchmaking.GameMode.MAGIC_RAMPAGE ? Math.max(
                world_params.getMaxChieftains(), com.oddlabs.tt.gamemode.rampage.MagicRampageModeRules.CHIEFTAINS) : 1;
        this.max_chieftains_per_quarters = world_params.getMaxChieftainsPerQuarters();
        this.chieftain_heal_idle_seconds = world_params.getChieftainHealIdleSeconds();
        this.chieftain_heal_amount = world_params.getChieftainHealAmount();
        this.target_num_quarters = world_params.getTargetNumQuarters();
        this.target_num_armories = world_params.getTargetNumArmories();
        this.max_concurrent_quarters = world_params.getMaxConcurrentQuarters();
        this.max_concurrent_armories = world_params.getMaxConcurrentArmories();
        // Resolve the "random" sentinel with a match-seeded roll so every client gets the same
        // number; a plain Random here would desync the lockstep simulation.
        int requested_towers = world_params.getNumResourceTowers();
        this.num_resource_towers = requested_towers >= 0 ? requested_towers : rollMatchValue(SALT_NUM_RESOURCE_TOWERS,
                WorldParameters.MIN_RANDOM_RESOURCE_TOWERS,
                WorldParameters.MAX_RANDOM_RESOURCE_TOWERS);
        this.max_concurrent_towers = world_params.getMaxConcurrentTowers();
        this.magic1_cost = world_params.getMagic1Cost();
        this.magic2_cost = world_params.getMagic2Cost();
        this.magic3_cost = world_params.getMagic3Cost();
        for (int m = RacesResources.NUM_CLASSIC_MAGIC; m < RacesResources.NUM_MAGIC; m++)
            this.extra_magic_cost[m] = world_params.getExtraMagicCost(m);
        this.building_health_multiplier = world_params.getBuildingHealthMultiplier();
        this.viking_chief_health_multiplier = world_params.getChiefHealthMultiplier(RacesResources.RACE_VIKINGS);
        this.native_chief_health_multiplier = world_params.getChiefHealthMultiplier(RacesResources.RACE_NATIVES);
        this.unit_range_multiplier = world_params.getUnitRangeMultiplier();
        this.free_form = world_params.isFreeForm();
        this.weather_enabled = world_params.isWeather();
        this.terrain_type = terrain;
        this.extended = world_params.isExtended();
        this.island_wars = world_params.getIslandWars();
        this.ships = world_params.isShipsEnabled();
        this.weather = world_params.getWeather();
        this.night_match = weather.isNight();
        this.notification_listener = notification_listener;
        this.gamespeed = world_params.getInitialGameSpeed();
        this.map_size = world_params.getMapSize();
        this.mode = world_params.getGameMode();
        long time_start = System.currentTimeMillis();

        world = new HeightMap(this, world_info.meters_per_world(), world_info.sea_level_meters(),
                world_info.texels_per_colormap(), world_info.chunks_per_colormap(), world_info.heightmap(),
                world_info.trees(), world_info.access_grid(), world_info.dock_grid(),
                world_info.water_grid(), world_info.build_grid(), world_info.island_ids(),
                world_info.island_infos());

        animation_manager_game_time = new AnimationManager();
        animation_manager_real_time = new AnimationManager();
        if (world_params.isExtended()) // one unit's error no longer stops every unit after it
            animation_manager_game_time.containErrors();
        random = new Random(42);

        // Was `Iterator<Vector4fc> eachColor = ...team_colours...iterator(); ... eachColor.next()` -
        // assigned colors purely by POSITION in player_infos. WorldStarter/ReplayWorldStarter compact
        // out closed slots before player_infos ever reaches here, which shifts every later player's
        // position - so closing one slot could silently reassign a completely different color to every
        // player after it (e.g. "AI supposed to be red turns blue when the slot before it is closed").
        // colors is now built by the caller using each PlayerSlot's ORIGINAL (pre-compaction)
        // index, so it stays correct regardless of which slots are closed.
        if (world_params.getGameMode() == com.oddlabs.matchmaking.GameMode.ZOMBIES && world_params.isExtended()) { // the dead play too
            player_infos = java.util.Arrays.copyOf(player_infos, player_infos.length + 1);
            player_infos[player_infos.length - 1] = new PlayerInfo(ZOMBIE_TEAM, RacesResources.RACE_NATIVES,
                    "The Dead");
            colors = java.util.Arrays.copyOf(colors, colors.length + 1);
            colors[colors.length - 1] = new org.joml.Vector4f(.42f, .55f, .36f, 1f);
        }
        players = new Player[player_infos.length];
        for (int i = 0; i < player_infos.length; i++) {
            players[i] = new Player(this, player_infos[i], colors[i]);
            // Per-magic enable toggles, applied uniformly to every player in the match.
            players[i].enableMagic(0, world_params.isMagic1Enabled());
            players[i].enableMagic(1, world_params.isMagic2Enabled());
            players[i].enableMagic(RacesResources.INDEX_MAGIC_CONVERT, world_params.isMagic3Enabled());
            for (int m = RacesResources.NUM_CLASSIC_MAGIC; m < RacesResources.NUM_MAGIC; m++)
                players[i].enableMagic(m, world_params.isExtended() && world_params.isExtraMagicEnabled(m)); // War Cry / Spirit Dance, Berserk / Ancestor Shield; (s11) each can be off
            players[i].enableChiefsCourage(world_params.isChiefsCourageEnabled());
            if (player_infos[i].isElementalRace()) // an Elemental tribe chosen in the setup
                players[i].makeElemental(player_infos[i].getElement());
        }

        long time_stop = System.currentTimeMillis();
        IO.println(
                "****************** Finished landscape in " + ((time_stop - time_start) / 1000f) + " sec ********************");
        this.supply_managers = new SupplyManagers(this);
        this.unit_grid = new UnitGrid(world);
        boolean archipelago = world_info.island_infos().size() > 1;
        this.many_islands = archipelago;
        if (archipelago) {
            RegionBuilder.buildRegions(unit_grid);
        } else {
            RegionBuilder.buildRegions(unit_grid, world_info.starting_locations()[0][0],
                    world_info.starting_locations()[0][1]);
        }
        this.patch_root = new PatchGroup(this);
        this.treePositions = world_info.trees();
        this.tree_root = AbstractTreeGroup.newRoot(this, world_info.trees(), world_info.palm_trees(), terrain);
        this.element_root = AbstractElementNode.newRoot(world);
        AbstractElementNode.buildSupplies(this, world_info.iron(), world_info.rocks(), world_info.plants(), terrain);
        if (extended) // gold, crystal, herbs and coal by the rock and iron fields
            com.oddlabs.tt.model.ExtendedResources.placeDeposits(this, world_info.rocks(), world_info.iron(),
                    world_info.starting_locations());
        landscape_resources.getDecorations().place(this, world_info.ground(), world_info.seed());
    }

    public @NonNull AbstractElementNode getElementRoot() {
        return element_root;
    }

    public @NonNull AbstractTreeGroup getTreeRoot() {
        return tree_root;
    }

    public @NonNull List<int[]> getTreePositions() {
        return treePositions;
    }

    public @NonNull AbstractPatchGroup getPatchRoot() {
        return patch_root;
    }

    public @NonNull UnitGrid getUnitGrid() {
        return unit_grid;
    }

    public @Nullable SupplyManager getSupplyManager(@NonNull Class<? extends Supply> cl) {
        return supply_managers.getSupplyManager(cl);
    }

    public @NonNull Player @NonNull [] getPlayers() {
        return players;
    }

    public int getMaxUnitCount() {
        return max_unit_count;
    }

    // Returns the maximum buildings a single player can own.
    public int getMaxBuildingCount() {
        return max_building_count;
    }

    // Returns how many statues King of the Island's capture objective uses this game.
    public int getKothStatueCount() {
        return koth_statue_count;
    }

    // Returns the number of units each player starts the match with.
    public int getInitialUnitCount() {
        return initial_unit_count;
    }

    // Returns the maximum total chieftains a player can have alive at once.
    public int getMaxChieftains() {
        return max_chieftains;
    }

    // Returns the maximum chieftains a single quarters building can produce.
    public int getMaxChieftainsPerQuarters() {
        return max_chieftains_per_quarters;
    }

    // Salts keep independent rolls from correlating with each other.
    public static final int SALT_NUM_RESOURCE_TOWERS = 0x52545731;
    public static final int SALT_ESCORTS_PER_GATHER_GROUP = 0x45534332;
    public static final int SALT_PATROL_FORCE_SIZE = 0x50415433;

    // Deterministic per-match roll, seeded only from the mapcode (identical on every peer) plus a
    // caller-supplied salt. Returns the same value on every client and in replays, and never touches
    // the simulation RNG. Use this instead of Math.random/ThreadLocalRandom for anything the
    // simulation can observe.
    public int rollMatchValue(int salt, int min, int max_inclusive) {
        if (max_inclusive <= min)
            return min;
        long seed = (map_code.hashCode() * 0x9E3779B97F4A7C15L) ^ salt;
        return min + new Random(seed).nextInt(max_inclusive - min + 1);
    }

    // Seconds a chieftain must be idle and undamaged before the AI auto-heals it.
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

    public float getMagic1Cost() {
        return magic1_cost;
    }

    public float getMagic2Cost() {
        return magic2_cost;
    }

    public float getMagic3Cost() {
        return magic3_cost;
    }

    // the extended magics' cost: the game's own unless the setup changed it
    public float getExtraMagicCost(int index) {
        float c = index >= 0 && index < extra_magic_cost.length ? extra_magic_cost[index] : 0f;
        return c > 0f ? c : com.oddlabs.tt.model.Unit.MAX_MAGIC_ENERGY[index];
    }

    public float getBuildingHealthMultiplier() {
        return building_health_multiplier;
    }

    // Both race multipliers were already resolved once at construction time (see the constructor),
    // so this just picks between the two stored results rather than re-branching on WorldParameters
    // each call.
    public float getChiefHealthMultiplier(int race_index) {
        if (race_index == RacesResources.RACE_VIKINGS)
            return viking_chief_health_multiplier;
        if (race_index == RacesResources.RACE_NATIVES)
            return native_chief_health_multiplier;
        return 1f;
    }

    /** Free-form rule: round building footprints and any-angle unit paths. */
    public boolean isWeather() {
        return weather_enabled;
    }

    /** The weather of a match with the Weather option, once it has started; null otherwise. */
    private com.oddlabs.tt.model.MarketContainer.@org.jspecify.annotations.Nullable Prices market_prices;

    /** The world's market prices (TT2), shared by every player; made on first use. */
    public com.oddlabs.tt.model.MarketContainer.@org.jspecify.annotations.NonNull Prices getMarketPrices() {
        if (market_prices == null)
            market_prices = new com.oddlabs.tt.model.MarketContainer.Prices();
        return market_prices;
    }

    /** The team of the Zombies mode's dead (no player picks it). */
    public static final int ZOMBIE_TEAM = 13;

    /** Told of every unit that falls (the Zombies mode raises them). */
    public interface FallListener {
        void fell(com.oddlabs.tt.model.@org.jspecify.annotations.NonNull Unit unit);
    }

    private @org.jspecify.annotations.Nullable FallListener fall_listener;

    public void setFallListener(@org.jspecify.annotations.Nullable FallListener listener) {
        fall_listener = listener;
    }

    public @org.jspecify.annotations.Nullable FallListener getFallListener() {
        return fall_listener;
    }

    public void unitFell(com.oddlabs.tt.model.@org.jspecify.annotations.NonNull Unit unit) {
        if (fall_listener != null)
            fall_listener.fell(unit);
    }

    /** The Zombies mode's player of the dead, or null. */
    public @org.jspecify.annotations.Nullable Player getZombiePlayer() {
        for (Player p : players)
            if (p.getPlayerInfo().getTeam() == ZOMBIE_TEAM)
                return p;
        return null;
    }

    /** A god calls up a weather event aimed at (x, y) (TT2); false when there is no weather to be had. */
    public boolean summonWeather(int kind, float x, float y) {
        if (!extended || players == null || players.length == 0)
            return false;
        if (events == null)
            events = weather_enabled ? new Weather(this) : Weather.summonedOnly(this);
        events.summon(kind, x, y);
        return true;
    }

    public @org.jspecify.annotations.Nullable Weather getWeatherEvents() {
        return events;
    }

    public boolean isFreeForm() {
        return free_form || isExtended(); // New Tides games have no grid at all - always free-form
    }

    /** Island Wars: the game's islands and upgrades (IslandWarsSetup text), "" otherwise. */
    public @NonNull String getIslandWars() {
        return island_wars;
    }

    /** Extended rules: new units (Champion, Scout) and buildings (Palisade, Shrine). */
    public boolean isExtended() {
        return extended;
    }

    public float getUnitRangeMultiplier() {
        return unit_range_multiplier;
    }

    public boolean isShipsEnabled() {
        return ships;
    }

    public @NonNull WeatherConditions getWeather() {
        return weather;
    }

    /** Whether the match was set to be at night: part of the simulation, whatever the view is switched to. */
    public boolean isNightMatch() {
        return night_match;
    }

    public void toggleNight() {
        weather = weather.withNight(!weather.isNight());
    }

    public @NonNull NotificationListener getNotificationListener() {
        return notification_listener;
    }

    public @NonNull HeightMap getHeightMap() {
        return world;
    }

    public @NonNull AnimationManager getAnimationManagerGameTime() {
        return animation_manager_game_time;
    }

    public @NonNull AnimationManager getAnimationManagerRealTime() {
        return animation_manager_real_time;
    }

    public @NonNull Random getRandom() {
        return random;
    }
}
