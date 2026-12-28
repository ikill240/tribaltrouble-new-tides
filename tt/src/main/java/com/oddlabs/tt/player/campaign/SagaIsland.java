package com.oddlabs.tt.player.campaign;

import com.oddlabs.matchmaking.Game;
import com.oddlabs.matchmaking.GameMode;
import com.oddlabs.net.NetworkSelector;
import com.oddlabs.tt.animation.Animated;
import com.oddlabs.tt.form.InGameCampaignDialogForm;
import com.oddlabs.tt.gamemode.GameModeRegistry;
import com.oddlabs.tt.gamemode.GameModeRules;
import com.oddlabs.tt.gamemode.ctf.CaptureTheFlagModeRules;
import com.oddlabs.tt.gamemode.koth.KingOfTheHillModeRules;
import com.oddlabs.tt.gamemode.koth.KingOfTheIslandModeRules;
import com.oddlabs.tt.gamemode.survival.SurvivalModeRules;
import com.oddlabs.tt.gui.GUIRoot;
import com.oddlabs.tt.gui.Origin;
import com.oddlabs.tt.landscape.WeatherConditions;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.landscape.WorldParameters;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.BuildingTemplate;
import com.oddlabs.tt.model.ElementalTribe;
import com.oddlabs.tt.model.ExtendedResources;
import com.oddlabs.tt.model.GodPowers;
import com.oddlabs.tt.model.LandBuilding;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.RacesResources;
import com.oddlabs.tt.model.ResearchContainer;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Ship;
import com.oddlabs.tt.model.ShipUnitContainer;
import com.oddlabs.tt.model.SupplyContainer;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.model.UnitTemplate;
import com.oddlabs.tt.model.Unlocks;
import com.oddlabs.tt.net.GameNetwork;
import com.oddlabs.tt.net.PlayerSlot;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.player.PlayerInfo;
import com.oddlabs.tt.player.UnitInfo;
import com.oddlabs.tt.procedural.Landscape;
import com.oddlabs.tt.trigger.campaign.GameStartedTrigger;
import com.oddlabs.tt.util.Utils;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.ResourceBundle;
import java.util.Set;

/**
 * Plays one island of the New Tides campaign from its {@link SagaMission}: sets up the land, the rules and the tribes,
 * gives the player a start, then watches the tasks (each ticks off once done, with a word from the advisor) and the
 * island's goal, and ends in victory - opening the next islands - or defeat. The objective in the game menu and a line
 * at the top of the screen show what is still to do.
 * <p>
 * The tribe only has what it has learned ({@link Unlocks}: the state's keys and the island's own). Most islands are
 * reached by ship: the expedition starts afloat offshore and must find a landing; the supplies it brought are unloaded
 * into its first armory. Winning sends the survivors (up to {@link SagaCampaign#HOME_POPULATION}), the island's prize
 * and half its armory's stock home. The first island, once won, is the home: replaying it rebuilds what the tribe
 * left there, with no enemy, until it sets sail again.
 */
public final class SagaIsland extends Island {
    private static final ResourceBundle bundle = ResourceBundle.getBundle(SagaIsland.class.getName());
    private static final int[] AI_TIERS = {PlayerSlot.AI_EASY, PlayerSlot.AI_NORMAL, PlayerSlot.AI_HARD, PlayerSlot.AI_EXPERT, PlayerSlot.AI_GAUNTLET};

    static @NonNull String i18n(@NonNull String key, @NonNull Object @NonNull... args) {
        return Utils.getBundleString(bundle, key, args);
    }

    /** Units that can sail as warriors (everything but peons, the chieftain and the dead). */
    static boolean isWarrior(int unit) {
        return unit != Race.UNIT_PEON && unit != Race.UNIT_CHIEFTAIN && unit != Race.UNIT_ZOMBIE
                && unit != Race.UNIT_ZOMBIE_BRUTE && unit < Race.NUM_UNITS; // the elites too
    }

    static @NonNull String holdingHeader(@NonNull SagaCampaign campaign, int island) {
        return (island == campaign.home() ? i18n("home_name", campaign.island(island).missionHeader()) : i18n(
                "isle_header", campaign.islandName(island)));
    }

    /** A claimed island's card on the sea chart: who lives there and what it holds. */
    static @NonNull String holdingDescription(@NonNull SagaCampaign campaign, int island) {
        CampaignState state = campaign.getState();
        int[] u = state.getIsleUnits(island), st = state.getIsleStock(island);
        int warriors = 0;
        for (int i = 0; i < u.length; i++)
            if (isWarrior(i))
                warriors += u[i];
        int cap = campaign.isleCap(island);
        String raid = campaign.claims() >= SagaCampaign.RAIDS_AFTER ? " " + i18n("raids_warning") : "";
        return (i18n((island == campaign.home() ? "home_description" : "isle_description"), u[Race.UNIT_PEON], warriors,
                cap, st[0], st[1], st[2], st[3], st[4], st[5], st[6], st[7], st[8])) + raid;
    }

    private final @NonNull SagaMission mission;
    private @Nullable Player defended; // whose buildings the raiders go for (the tribe's, or the allies' when helping)

    @NonNull
    SagaMission mission() {
        return mission;
    }

    private final boolean @NonNull [] done;
    private boolean finished;
    private float elapsed;
    private static final int MISSION = 0, HOLD = 1, DEFEND = 2, HELP = 3; // HELP: defending an allied tribe's island
    private static final int VISIT = 4; // staying on an allied tribe's island, building beside them
    /** The most of the tribe that stays at its outpost on an allied island (the island is the allies' own). */
    static final int VISIT_GARRISON = 120;
    private int mode = MISSION; // the island's mission; a stay on a claimed island; defending one from raiders
    private boolean home; // a stay on a claimed island (HOLD or DEFEND)
    private int defense; // SagaCampaign.DEFEND_* when defending
    private boolean raids; // raiders come while the tribe is here
    private int raid_strength;
    private int raids_sent;
    private float next_raid;
    private float next_camp_work; // the raiders' camp sends its warriors out
    private int camp_rounds;
    private boolean settled; // the island's fate is already decided (won, lost or left)
    private int trees_at_start;
    private float next_autosave;
    private int @NonNull [] base_home_units = new int[0]; // the home's people and stock when this game began
    private int @NonNull [] base_home_stock = new int[0];
    private boolean supplies_told;
    private int @Nullable [] shipment; // supplies on their way from home (the Market's order)
    private float shipment_at;
    private float next_shipment;
    private int @NonNull [] expedition = new int[0]; // what came from home (units by index, then the stock)
    private int @Nullable [] pending; // stock still in the ships' holds, unloaded into the first armory
    private final @NonNull List<@NonNull Ship> fleet = new ArrayList<>(); // the ships the expedition came in, until it lands
    private final @NonNull List<float @NonNull []> fleet_from = new ArrayList<>(); // where each of them started
    private final @NonNull List<@NonNull Ship> raid_fleet = new ArrayList<>(); // raiders' ships on their way in
    private final @NonNull List<float @NonNull []> raid_from = new ArrayList<>();
    // (reinforcements) the rivals' reinforcements on their way by sea, and whose they are
    private final @NonNull List<@NonNull Ship> reinf_fleet = new ArrayList<>();
    private final @NonNull List<float @NonNull []> reinf_from = new ArrayList<>();
    private final @NonNull List<@NonNull Player> reinf_owner = new ArrayList<>();
    private float next_reinforcement;
    private int reinforcements_sent;
    // (allies) what the allied tribes can still send from their own islands this battle, and when each may next call
    // for help: an allied tribe's war band at the start, and its reserve
    private final java.util.Map<@NonNull Player, int @NonNull []> ally_call = new java.util.LinkedHashMap<>();
    private float next_ally_check;
    /** Saved island buildings of the allied tribes are kept under the island's number plus this. */
    static final int ALLY_BUILDINGS = 1000;
    private float next_guard; // the island's own chief orders the defence (DEFEND_AUTO)
    private float next_establish_note; // home: when the last "ready to use everywhere" note was shown

    /** Seconds a shipment from home takes, and before the next can be ordered. */
    private static final float SHIPMENT_TRIP = 45f, SHIPMENT_WAIT = 180f;

    /**
     * On a voyage with a Market of its own, the tribe can send home for supplies: the Dock's cargo share of the home
     * armory's stock sets sail at once and arrives a little later (what the armories can't hold is lost).
     */
    boolean canSendForSupplies() {
        if (mode != MISSION || settled || shipment != null || elapsed < next_shipment || getViewer() == null)
            return false;
        if (!saga().hasHome())
            return false;
        int any = 0;
        for (int v : getCampaign().getState().getSagaStock())
            any += v;
        if (any == 0)
            return false;
        Player me = getViewer().getLocalPlayer();
        for (Selectable<?> s : me.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.isComplete()
                    && b.getTemplate() == me.getRace().getBuildingTemplate(Race.BUILDING_MARKET))
                return true;
        return false;
    }

    void sendForSupplies() {
        if (!canSendForSupplies())
            return;
        CampaignState state = getCampaign().getState();
        int cargo = Math.min(3, state.getSagaResearch()[ResearchContainer.CARGO]);
        int[] home_stock = state.getSagaStock();
        shipment = new int[home_stock.length];
        for (int i = 0; i < home_stock.length; i++) {
            shipment[i] = home_stock[i] * ExpeditionForm.STOCK_PERCENT[Math.clamp(mission.chapter, 0, 2)][cargo] / 100;
            home_stock[i] -= shipment[i];
        }
        shipment_at = elapsed + SHIPMENT_TRIP;
        next_shipment = elapsed + SHIPMENT_WAIT;
    }

    /** A stay on a claimed island, which can be left with Set sail. */
    boolean isHolding() {
        return (mode == HOLD || mode == VISIT) && !settled; // an outpost on an allied island too
    }

    private @NonNull SagaCampaign saga() {
        return (SagaCampaign) getCampaign();
    }

    SagaIsland(@NonNull SagaCampaign campaign, @NonNull SagaMission mission) {
        super(campaign);
        this.mission = mission;
        this.done = new boolean[mission.tasks.size()];
    }

    private @NonNull String key(@NonNull String what) {
        return "m" + mission.index + "." + what;
    }

    private boolean nativeTribe() {
        return getCampaign().getState().getRace() == CampaignState.RACE_NATIVES;
    }

    /** The strength of a rival on this campaign's difficulty: one step down on easy, one up on hard. */
    private int tier(int base) {
        int t = base + switch (getCampaign().getState().getDifficulty()) {
            case CampaignState.DIFFICULTY_EASY -> -1;
            case CampaignState.DIFFICULTY_HARD -> 1;
            default -> 0;
        };
        return AI_TIERS[Math.clamp(t, 1, AI_TIERS.length) - 1];
    }

    @Override
    protected void init(@NonNull NetworkSelector network, @NonNull GUIRoot gui_root) {
        java.util.Arrays.fill(done, false);
        finished = false;
        elapsed = 0f;
        pending = null;
        fleet.clear();
        fleet_from.clear();
        settled = false;
        supplies_told = false;
        shipment = null;
        next_shipment = 0f;
        raids_sent = 0;
        CampaignState state = getCampaign().getState();
        defense = saga().takeDefense(mission.index);
        boolean claimed = saga().isClaimed(mission.index);
        mode = saga().takeVisit(
                mission.index) ? VISIT : defense == SagaCampaign.DEFEND_HELP ? HELP : defense != SagaCampaign.DEFEND_NONE
                        && claimed ? DEFEND : claimed ? HOLD : MISSION;
        home = mode == HOLD || mode == DEFEND;
        int[] raid = state.getSagaRaid();
        raid_strength = (mode == DEFEND || mode == HELP) && raid != null ? raid[1] : 1 + saga().claims() / 3;
        raids = mode == DEFEND || mode == HELP || mode == HOLD && saga().claims() >= SagaCampaign.RAIDS_AFTER;
        base_home_units = state.getSagaUnits().clone();
        base_home_stock = state.getSagaStock().clone();
        boolean at_home_island = mission.index == saga().home();
        expedition = home
                && at_home_island ? new int[CampaignState.SAGA_UNITS + CampaignState.SAGA_STOCKS] : state.getSagaExpedition().clone();
        int[] at_home = state.getSagaUnits(), stock = state.getSagaStock();
        for (int i = 0; i < expedition.length; i++) // (never more than the home has)
            expedition[i] = Math.max(0, Math.min(expedition[i],
                    i < CampaignState.SAGA_UNITS ? at_home[i] : stock[i - CampaignState.SAGA_UNITS]));
        int cap = home ? population() + 10 : Player.NEW_TIDES_MAX_UNIT_COUNT;
        // a claimed island's woods and quarries come back only very slowly
        float left = home ? Math.max(.25f, 1f - state.getIsleDepletion(mission.index) / 100f) : 1f;
        String[] ai_names = clanNames(state); // many clans, and an ally is never met as an enemy
        guests.clear();
        for (int a : mode == MISSION ? state.getHiredBy() : saga().getDefenders()) {
            guests.add(PlayerInfo.clean(friendName(nativeTribe(), a)));
            guests.add(friendName(nativeTribe(), a));
        }
        // the camp stands where it stood, however many tribes there are on the island this time
        next_start = new int[34];
        Arrays.fill(next_start, -1);
        next_start[0] = mission.index;
        int[] origin = state.getOrigin(mission.index);
        int[] ally_origin = state.getOrigin(mission.index + ALLY_BUILDINGS);
        if (mode != MISSION && origin != null) {
            next_start[1] = origin[0];
            next_start[2] = origin[1];
        }
        int ally_slot = (mode == VISIT ? 1 : (mode == HELP || raids ? 2 : 1));
        boolean ally_camp = mode != MISSION && keepsAllyCamp(state);
        if (ally_camp && ally_origin != null) {
            next_start[1 + 2 * ally_slot] = ally_origin[0];
            next_start[2 + 2 * ally_slot] = ally_origin[1];
        }
        int others = Math.max(Player.NEW_TIDES_MAX_UNIT_COUNT, cap);
        // the nights of the dead and the long nights are nights (Elements)
        boolean night = mission.index == 10 || mission.index == 27 || mission.index == 32;
        WorldParameters params = WorldParameters.builder().initialGameSpeed(Game.GAMESPEED_NORMAL).mapcode(
                "Saga" + mission.index).initialUnitCount(home
                        && origin == null ? oldCap() : SagaCampaign.MAX_UNITS).maxUnitCount(others).maxBuildingCount(
                                40).mode(home ? GameMode.STANDARD : mission.mode).extended(true).weatherEvents(!home
                                        && mission.weather).weather(new WeatherConditions(night,
                                                WeatherConditions.Precip.NONE)).build();
        Landscape.TerrainType terrain = SagaMissions.terrain(mission.chapter, nativeTribe()); // by chapter
        GameNetwork game_network = startNewGame(network, gui_root, mission.size, terrain, mission.hills,
                mission.trees * left, mission.supplies * left, mission.seed, ai_names, params, mission.archipelago);
        int own_race = nativeTribe() ? RacesResources.RACE_NATIVES : RacesResources.RACE_VIKINGS;
        int other_race = nativeTribe() ? RacesResources.RACE_VIKINGS : RacesResources.RACE_NATIVES;
        game_network.getClient().getServerInterface().setPlayerSlot(0, PlayerSlot.HUMAN, own_race, 0, true,
                PlayerSlot.AI_NONE);
        if (home) { // the tribe is rebuilt from what it left there (in start())
            game_network.getClient().setUnitInfo(0, new UnitInfo(false, false, 0, 0, true, 0, 0, 0, 0));
            int slot = 1;
            if (raids) { // the raiders: the other tribe, landing by ship; their peons set up a camp the AI then runs
                game_network.getClient().getServerInterface().setPlayerSlot(slot, PlayerSlot.AI, other_race, 1, true,
                        tier(Math.min(3, 1 + raid_strength / 2)));
                game_network.getClient().setUnitInfo(slot++, new UnitInfo(false, false, 0, 0, false, 0, 0, 0, 0));
            }
            if (ally_camp) {
                game_network.getClient().getServerInterface().setPlayerSlot(slot, PlayerSlot.AI, own_race, 0, true,
                        PlayerSlot.AI_HARD);
                game_network.getClient().setUnitInfo(slot++, new UnitInfo(false, false, 0, 0, false, 4, 2, 2, 0));
            }
            if (defense == SagaCampaign.DEFEND_ALLY) { // the allied war band - a bigger one
                slot = callAllies(game_network, slot, own_race, saga().getDefenders(), state);
            }
            game_network.getClient().getServerInterface().startServer();
            return;
        }
        if (mode == VISIT) { // the allies' island in peace - their camp, the tribe's people beside it
            game_network.getClient().setUnitInfo(0, new UnitInfo(false, false, 0, 0, true,
                    4 + expedition[Race.UNIT_PEON], expedition[Race.UNIT_WARRIOR_ROCK],
                    expedition[Race.UNIT_WARRIOR_IRON], expedition[Race.UNIT_WARRIOR_RUBBER]));
            boolean other = false;
            for (SagaMission.Rival r : mission.rivals)
                if (r.team() == 0) {
                    other = r.other_race();
                    break;
                }
            game_network.getClient().getServerInterface().setPlayerSlot(1, PlayerSlot.AI, other ? other_race : own_race,
                    0,
                    true, PlayerSlot.AI_HARD);
            game_network.getClient().setUnitInfo(1, new UnitInfo(!ally_camp, !ally_camp, 0, (ally_camp ? 0 : 2), true,
                    16, 4, 4, 2));
            game_network.getClient().getServerInterface().startServer();
            return;
        }
        if (mode == HELP) { // the allies' island: their camp, the raiders (by sea), and the tribe's war band offshore
            game_network.getClient().setUnitInfo(0, new UnitInfo(false, false, 0, 0, true,
                    6 + expedition[Race.UNIT_PEON], 4 + expedition[Race.UNIT_WARRIOR_ROCK],
                    2 + expedition[Race.UNIT_WARRIOR_IRON], expedition[Race.UNIT_WARRIOR_RUBBER]));
            game_network.getClient().getServerInterface().setPlayerSlot(1, PlayerSlot.AI, other_race, 1, true,
                    tier(Math.min(3, 1 + raid_strength / 2)));
            game_network.getClient().setUnitInfo(1, new UnitInfo(false, false, 0, 0, false, 0, 0, 0, 0));
            int allies_2 = 1 + state.getFriendship(mission.index) / 6;
            game_network.getClient().getServerInterface().setPlayerSlot(2, PlayerSlot.AI, own_race, 0, true,
                    PlayerSlot.AI_HARD);
            game_network.getClient().setUnitInfo(2, new UnitInfo(!ally_camp, !ally_camp, 0, (ally_camp ? 0 : 2), true,
                    10, 4 + allies_2, 6, 2));
            callAllies(game_network, 3, own_race, saga().getDefenders(), state);
            game_network.getClient().getServerInterface().startServer();
            return;
        }
        game_network.getClient().setUnitInfo(0, new UnitInfo(false, false, 0, 0, true,
                mission.peons + expedition[Race.UNIT_PEON], mission.rock + expedition[Race.UNIT_WARRIOR_ROCK],
                mission.iron + expedition[Race.UNIT_WARRIOR_IRON],
                mission.rubber + expedition[Race.UNIT_WARRIOR_RUBBER]));
        int slot = 1;
        int step = difficultyStep(), ch = Math.clamp(mission.chapter, 0, 2);
        for (SagaMission.Rival r : mission.rivals) {
            int peons = r.peons();
            int rock = r.rock(), iron = r.iron(), rubber = r.rubber(), towers = r.towers();
            if (r.team() != 0) {
                peons += switch (getCampaign().getState().getDifficulty()) {
                    case CampaignState.DIFFICULTY_EASY -> -peons / 3;
                    case CampaignState.DIFFICULTY_HARD -> peons / 2;
                    default -> 0;
                };
                // a standing village and a war band of its own, more on later and harder islands
                rock += Math.max(0, 2 + ch + step);
                iron += Math.max(0, 1 + 2 * ch + step);
                rubber += ch >= 1 ? ch + Math.max(0, step) : 0;
                towers += ch + Math.max(0, step);
            } else { // the allies come with a real war band
                rock += 4 + ch;
                iron += 3 + 2 * ch;
                rubber += 1 + ch;
            }
            game_network.getClient().getServerInterface().setPlayerSlot(slot, PlayerSlot.AI,
                    (r.element() != ElementalTribe.NONE ? ElementalTribe.choiceOf(
                            r.element()) : (r.race() >= 0 ? r.race() : (r.other_race() ? other_race : own_race))),
                    r.team(), true, tier(r.tier()));
            game_network.getClient().setUnitInfo(slot, new UnitInfo(r.base(), r.base(), 0, towers, r.chieftain(),
                    peons, rock, iron, rubber));
            slot++;
        }
        for (int hired : state.getHiredBy()) {
            int good = Math.min(6, state.getFriendship(hired) / 3);
            game_network.getClient().getServerInterface().setPlayerSlot(slot, PlayerSlot.AI, friendRace(hired,
                    own_race), 0, true, tier(4));
            game_network.getClient().setUnitInfo(slot, new UnitInfo(true, true, 0, 1, true, 14, 6 + ch + good,
                    5 + 2 * ch + good, 3 + ch));
            slot++;
        }
        game_network.getClient().getServerInterface().startServer();
    }

    /** Slot, x, y ... of the camps that have to stand where they stood (WorldViewer hands it to the island's maker). */
    private static int @Nullable [] next_start;

    /** Where the camps of the island about to be made have to stand (null: anywhere, or another island). */
    public static int @Nullable [] takeStarts(@NonNull String mapcode) {
        int[] starts = next_start;
        next_start = null;
        return starts != null && mapcode.equals("Saga" + starts[0]) ? starts : null;
    }

    int callAllies(GameNetwork game_network, int slot, int own_race, int[] who, CampaignState state) {
        for (int a : who) {
            int good = Math.min(8, state.getFriendship(a) / 2);
            game_network.getClient().getServerInterface().setPlayerSlot(slot, PlayerSlot.AI, friendRace(a, own_race), 0,
                    true, PlayerSlot.AI_HARD);
            game_network.getClient().setUnitInfo(slot, new UnitInfo(false, false, 0, 0, true, 4, 5 + good,
                    5 + 2 * raid_strength + good / 2, 2 + good / 2));
            slot++;
        }
        return slot;
    }

    /**
     * What the population limit was before (it decided where the camp stood: for a campaign that hasn't noted that
     * down).
     */
    int oldCap() {
        if (mission.index == saga().home()) {
            return saga().tribeMax() * SagaCampaign.HOME_SHARE_PERCENT / 100 + expeditionSize() + 10;
        }
        int total = saga().weight(mission.index);
        for (int i = 1; i < SagaMissions.COUNT; i++) {
            if (i != mission.index && saga().isClaimed(i)) {
                total += saga().weight(i);
            }
        }
        return saga().tribeMax() * (100 - SagaCampaign.HOME_SHARE_PERCENT) / 100 * saga().weight(
                mission.index) / total + expeditionSize() + 10;
    }

    @Override
    protected void start() {
        Player me = getViewer().getLocalPlayer();
        CampaignState state = getCampaign().getState();
        // what the tribe knows: at home everything it has learned; elsewhere only what it has put to use at home, and
        // what the island's story lends it (what an island teaches is only learned once it is won)
        Unlocks.lockNewTides(me);
        boolean at_home_island = home && mission.index == saga().home();
        for (int k : state.getSagaUnlocked())
            if (at_home_island || state.isSagaEstablished(k))
                me.unlock(k);
        if (mode == MISSION)
            for (int k : storyKeys(mission))
                me.unlock(k);
        Unlocks.apply(me);
        me.setOwnUnitCap((home ? population() + 10 : Math.max(Player.NEW_TIDES_MAX_UNIT_COUNT, saga().tribeMax())));
        int[] research = state.getSagaResearch();
        if (at_home_island) {
            // the home is where the tribe's research is done for the whole campaign: it costs far more there
            me.setResearchCostPercent(HOME_RESEARCH_COST_PERCENT);
            me.setCampaignTribe(true); // Great Tribe, as far as the open chart pages allow
            int[] cap = new int[ResearchContainer.NUM_UPGRADES];
            for (int u = 0; u < cap.length; u++)
                cap[u] = ResearchContainer.getMaxLevel(u);
            cap[ResearchContainer.GREAT_TRIBE] = saga().greatTribeLimit();
            me.setResearchCap(cap);
        } else if (mode == MISSION) {
            // a voyage starts from scratch: what was researched at home must be done again here, and only up to the
            // level reached at home
            int[] cap = new int[ResearchContainer.NUM_UPGRADES];
            for (int u = 0; u < cap.length; u++)
                cap[u] = Math.max(research[u], storyLevel(u));
            me.setResearchCap(cap);
            research = new int[research.length];
        }
        for (int u = 0; u < ResearchContainer.NUM_UPGRADES; u++)
            for (int l = 0; l < ResearchContainer.MAX_LEVEL && me.getUpgradeLevel(u) < research[u]; l++)
                me.upgrade(u);
        int gx = UnitGrid.toGridCoordinate(me.getStartX()), gy = UnitGrid.toGridCoordinate(me.getStartY());
        int[] stock = new int[CampaignState.SAGA_STOCKS];
        if (home) {
            rebuildHolding(me, state, gx, gy);
        } else {
            if (mode == VISIT && state.getIsleBuildings(mission.index).length > 0)
                rebuildHolding(me, state, gx, gy);
        }
        if (mode == HELP) {
            // what we built there on a visit still stands
            int[] ours = state.getIsleBuildings(mission.index);
            restore(me, ours, gx, gy, new Building[ours.length / 3]);
            for (int u = 0; u < CampaignState.SAGA_UNITS; u++) // the rest of the expedition (UnitInfo placed the basics)
                if (u != Race.UNIT_PEON && u != Race.UNIT_WARRIOR_ROCK && u != Race.UNIT_WARRIOR_IRON
                        && u != Race.UNIT_WARRIOR_RUBBER)
                    for (int n = 0; n < expedition[u]; n++)
                        spawn(me, u, n);
            for (int i = 0; i < stock.length; i++)
                stock[i] = (i <= ExtendedResources.CHICKEN ? mission.stock : 0) + expedition[CampaignState.SAGA_UNITS + i];
        }
        if (mode == MISSION && mission.base) {
            me.buildBuilding(Race.BUILDING_QUARTERS, gx, gy);
            me.buildBuilding(Race.BUILDING_ARMORY, gx, gy);
            deposit(me, stock);
        } else if (!home) {
            pending = stock;
        }
        trees_at_start = countTrees(getViewer().getWorld());
        int claims_now = saga().claims(); // the more islands held, the sooner they come
        next_raid = mode == DEFEND || mode == HELP ? 60f : Math.max(60f,
                150f - 8f * claims_now) + getViewer().getWorld().getRandom().nextInt(60);
        next_camp_work = next_raid + 90f;
        camp_rounds = 0;
        next_autosave = 120f;
        if (!home && mission.by_sea)
            embark(me);
        if (mode == MISSION && mission.archipelago) // among islands every tribe starts with ships
            for (Player p : getViewer().getWorld().getPlayers())
                if (p != me && p.getPlayerInfo().getTeam() != World.ZOMBIE_TEAM)
                    harbour(p, p.getPlayerInfo().getTeam() == me.getPlayerInfo().getTeam() ? 1 : 2);
        if (mode != MISSION)
            rebuildAllies(me, state, gx, gy);
        if (mode == MISSION) { // the rivals' villages, and their reinforcements by sea
            for (Player p : getViewer().getWorld().getPlayers())
                if (p != me && me.isEnemy(p) && p.getPlayerInfo().getTeam() != World.ZOMBIE_TEAM && hasBuildings(p))
                    village(p);
            reinforcements_sent = 0;
            next_reinforcement = reinforcementInterval() + 60f;
        }
        if (mission.rival_god >= 0 && mode == MISSION) // the rivals' god is already awake
            for (Player p : getViewer().getWorld().getPlayers())
                if (me.isEnemy(p) && p.getPlayerInfo().getTeam() != World.ZOMBIE_TEAM)
                    new Unit(p, p.getStartX() + 4f, p.getStartY() + 4f, null, p.getRace().getUnitTemplate(
                            mission.rival_god));
        for (int u : mission.known)
            if (me.getUpgradeLevel(u) == 0)
                me.upgrade(u);
        if (me.getChieftain() != null) {
            me.getChieftain().increaseMagicEnergy(0, 1000);
            me.getChieftain().increaseMagicEnergy(1, 1000);
        }
        // the task, at the top of the screen: wrapped, under the island's name
        com.oddlabs.tt.gui.ObjectiveBanner status = new com.oddlabs.tt.gui.ObjectiveBanner(getViewer().getGUIRoot(),
                mode == MISSION ? missionHeader() : "");
        getViewer().getGUIRoot().addChild(status);

        defended = mode == HELP
                && getViewer().getWorld().getPlayers().length > 2 ? getViewer().getWorld().getPlayers()[2] : me;
        String isle = saga().islandName(mission.index);
        String intro = switch (mode) {
            case VISIT -> i18n("visit_intro", isle, VISIT_GARRISON);
            case HELP -> i18n("help_intro", isle);
            case DEFEND -> i18n(defense == SagaCampaign.DEFEND_ALLY ? "defend_intro_allies" : "defend_intro", isle);
            case HOLD -> (mission.index != saga().home() ? i18n("isle_intro", isle, population()) : i18n("home_intro",
                    population()) + (unestablished(state) > 0 ? " " + i18n("learn_at_home",
                            unestablished(state)) : "")) + (raids ? " " + i18n("raids_warning") : "");
            default -> i18n(key("intro")) + (mission.by_sea ? " " + i18n("by_sea") : "");
        };
        String text = intro + answers(getCampaign().getState());
        new GameStartedTrigger(getViewer().getWorld(), () -> addModalForm(new InGameCampaignDialogForm(getViewer(),
                getHeader(),
                text, face(mission.speaker), Origin.AT_START)));
        getViewer().getWorld().getAnimationManagerGameTime().registerAnimation(new Watch(status));
    }

    /**
     * What the island's story lends the tribe while it is played: the island's own list, and whatever its tasks need
     * (a building to build, research to do, warriors to train, with what those need in turn).
     */
    static int @NonNull [] storyKeys(@NonNull SagaMission mission) {
        java.util.LinkedHashSet<Integer> keys = new java.util.LinkedHashSet<>();
        for (int k : mission.uses)
            keys.add(k);
        for (SagaMission.Task t : mission.tasks)
            switch (t.kind()) {
            case BUILD -> keys.add(Unlocks.building(t.what()));
            case RESEARCH -> {
                keys.add(Unlocks.upgrade(t.what()));
                if (t.what() == ResearchContainer.CRYSTAL_CRAFT || t.what() == ResearchContainer.DIAMOND_CRAFT
                        || t.what() == ResearchContainer.CRYSTAL_FACET || t.what() == ResearchContainer.DIAMOND_EDGE) {
                    keys.add(Unlocks.building(Race.BUILDING_FORGE));
                    keys.add(Unlocks.RARE);
                }
            }
            case TRAIN -> {
                keys.add(Unlocks.unit(t.what()));
                switch (t.what()) {
                    case Race.UNIT_CRYSTAL -> {
                        keys.add(Unlocks.building(Race.BUILDING_FORGE));
                        keys.add(Unlocks.upgrade(ResearchContainer.CRYSTAL_CRAFT));
                        keys.add(Unlocks.RARE);
                    }
                    case Race.UNIT_DIAMOND, Race.UNIT_MINOR_GOD, Race.UNIT_MAJOR_GOD -> {
                        if (t.what() != Race.UNIT_DIAMOND) // called up at the race hall
                            keys.add(Unlocks.building(Race.BUILDING_HALL));
                        keys.add(Unlocks.building(Race.BUILDING_FORGE));
                        keys.add(Unlocks.upgrade(ResearchContainer.DIAMOND_CRAFT));
                        keys.add(Unlocks.unit(Race.UNIT_DIAMOND));
                        keys.add(Unlocks.RARE);
                        if (t.what() != Race.UNIT_DIAMOND)
                            keys.add(Unlocks.building(Race.BUILDING_HALL));
                    }
                    case Race.UNIT_ELITE_1, Race.UNIT_ELITE_2, Race.UNIT_ELITE_3 -> {
                        keys.add(Unlocks.building(Race.BUILDING_TOTEM));
                        keys.add(Unlocks.RARE);
                    }
                    case Race.UNIT_UNIQUE_1, Race.UNIT_UNIQUE_2, Race.UNIT_UNIQUE_3, Race.UNIT_SHAMAN -> {
                        keys.add(Unlocks.building(Race.BUILDING_HALL));
                        keys.add(Unlocks.RARE);
                    }
                    default -> {
                    }
                }
            }
            case GOLD, CRYSTAL -> keys.add(Unlocks.RARE);
            default -> {
            }
            }
        int[] a = new int[keys.size()];
        int i = 0;
        for (int k : keys)
            a[i++] = k;
        return a;
    }

    /** Research at home costs this many per cent of the tables (it unlocks the level for the whole campaign). */
    static final int HOME_RESEARCH_COST_PERCENT = 300;

    /** The level of an upgrade the island's story needs (its research tasks; one level of what it lends). */
    private int storyLevel(int upgrade) {
        int n = 0;
        for (SagaMission.Task t : mission.tasks)
            if (t.kind() == SagaMission.TaskKind.RESEARCH && t.what() == upgrade)
                n = Math.max(n, t.count());
        for (int k : storyKeys(mission))
            if (k == Unlocks.upgrade(upgrade))
                n = Math.max(n, 1);
        return n;
    }

    /** Things learned on voyages and not yet put to use at home. */
    private static int unestablished(@NonNull CampaignState state) {
        int n = 0;
        for (int k : state.getSagaUnlocked())
            if (!state.isSagaEstablished(k))
                n++;
        return n;
    }

    /**
     * At home: what the tribe has learned becomes usable everywhere once it has been put to use here - a building
     * built, a warrior trained, research done, a rare resource gathered, a building raised a tier; spells as soon as
     * the tribe is home. Returns the names of what became usable just now (empty if nothing).
     */
    private @NonNull List<@NonNull String> establish(@NonNull Player me) {
        CampaignState state = getCampaign().getState();
        List<String> now = new ArrayList<>();
        if (state.getSagaEstablished() == null)
            return now;
        Race race = me.getRace();
        for (int k : state.getSagaUnlocked()) {
            if (state.isSagaEstablished(k))
                continue;
            boolean ok = false;
            String name = null;
            if (k >= 0 && k < Race.NUM_BUILDINGS) {
                for (Selectable<?> s : me.getUnits().getSet())
                    if (s instanceof LandBuilding b && !b.isDead() && b.isComplete()
                            && b.getTemplate() == race.getBuildingTemplate(k))
                        ok = true;
                name = race.getBuildingTemplate(k).getName();
            } else if (k >= Unlocks.unit(0) && k < Unlocks.unit(Race.NUM_UNITS)) {
                int u = k - Unlocks.unit(0);
                ok = census(me)[u] > 0;
                if (u == Race.UNIT_DIAMOND && !ok) // (diamond weapons crafted count too)
                    ok = me.getUpgradeLevel(ResearchContainer.DIAMOND_CRAFT) > 0 && me.getRareHarvested(4) > 0;
                name = race.getUnitTemplate(u).getName();
            } else if (Unlocks.upgradeOf(k) >= 0) {
                ok = me.getUpgradeLevel(Unlocks.upgradeOf(k)) > 0;
                name = i18n("upgrade_word");
            } else if (k >= Unlocks.spell(0) && k < Unlocks.spell(10)) {
                ok = true;
                name = i18n("spell_word");
            } else if (k == Unlocks.TIERS) {
                for (Selectable<?> s : me.getUnits().getSet())
                    if (s instanceof LandBuilding b && !b.isDead() && b.getTier() > 0)
                        ok = true;
                name = i18n("tiers_word");
            } else if (k == Unlocks.RUNE_TIER) {
                for (Selectable<?> s : me.getUnits().getSet())
                    if (s instanceof LandBuilding b && !b.isDead() && b.getTier() >= 3)
                        ok = true;
                name = i18n("rune_tier_word");
            } else if (k == Unlocks.RARE) {
                for (int r = 0; r < 4; r++)
                    ok |= me.getRareHarvested(r) > 0;
                name = i18n("rare_word");
            } else
                ok = true;
            if (ok) {
                state.sagaEstablish(k);
                if (name != null && !now.contains(name))
                    now.add(name);
            }
        }
        return now;
    }

    /**
     * Puts stock into the tribe's armories, filling each up to what it can hold before the next. Returns what no
     * armory had room for (null when everything went in); what doesn't fit in all of them together is lost.
     */
    private static int @Nullable [] deposit(@NonNull Player me, int @NonNull [] stock) {
        int[] left = stock.clone();
        Race race = me.getRace();
        for (Selectable<?> s : me.getUnits().getSet())
            if (s instanceof Building b && !b.isDead() && b.isComplete()
                    && b.getTemplate() == race.getBuildingTemplate(Race.BUILDING_ARMORY))
                for (int i = 0; i < left.length && i < ExtendedResources.NUM_STORES; i++) {
                    SupplyContainer c = b.getSupplyContainer(ExtendedResources.STORES[i]);
                    if (c != null && left[i] > 0)
                        left[i] -= c.increaseSupply(left[i]);
                }
        for (int v : left)
            if (v > 0)
                return left;
        return null;
    }

    /** Trees still standing on the island. */
    private static int countTrees(@NonNull World world) {
        int[] n = {0};
        world.getTreeRoot().visit(new com.oddlabs.tt.landscape.TreeNodeVisitor() {
            @Override
            public void visitLeaf(com.oddlabs.tt.landscape.@NonNull TreeLeaf tree_leaf) {
                tree_leaf.visitTrees(this);
            }

            @Override
            public void visitNode(com.oddlabs.tt.landscape.@NonNull TreeGroup tree_group) {
                tree_group.visitChildren(this);
            }

            @Override
            public void visitTree(com.oddlabs.tt.landscape.@NonNull TreeSupply tree_supply) {
                if (!tree_supply.isEmpty() && !tree_supply.isDead())
                    n[0]++;
            }
        });
        return n[0];
    }

    /** The share of the island's woods cut since the game began, added to what was already used up. */
    private void keepDepletion(@NonNull CampaignState state) {
        if (trees_at_start <= 0)
            return;
        float now = countTrees(getViewer().getWorld()) / (float) trees_at_start;
        float before = 1f - state.getIsleDepletion(mission.index) / 100f;
        state.setIsleDepletion(mission.index, Math.round(100f * (1f - Math.max(.25f, before) * Math.min(1f, now))));
    }

    private static void spawn(@NonNull Player me, int unit, int n) {
        float a = n * 2.4f;
        float r = 6f + n * .6f;
        new Unit(me, me.getStartX() + r * (float) StrictMath.cos(a), me.getStartY() + r * (float) StrictMath.sin(a),
                null,
                me.getRace().getUnitTemplate(unit));
    }

    // ------------------------------------------------------------------ the clans
    static final int CLANS = 16; // per race in the strings (clan_v0.., clan_n0..), the first FRIEND_CLANS of each are allies only
    static final int FRIEND_CLANS = 4;
    public static final int ELEMENTAL_CLANS = 12;
    // which element each of the clans clan_e0 .. clan_e11 is of
    static final int[] CLAN_ELEMENT = {ElementalTribe.EMBER, ElementalTribe.STONE, ElementalTribe.TIDE, ElementalTribe.EMBER, ElementalTribe.STONE, ElementalTribe.TIDE, ElementalTribe.EMBER, ElementalTribe.EMBER, ElementalTribe.FROST, ElementalTribe.FROST, ElementalTribe.STORM, ElementalTribe.STORM};

    private static @NonNull String clan(boolean vikings, int k) {
        // (with the clan's own chief: "clan|chief", taken apart by the server)
        return i18n((vikings ? "clan_v" : "clan_n") + k) + "|" + i18n((vikings ? "chief_v" : "chief_n") + k);
    }

    // ---- every ally tribe has a name and a chief of its own, for good. A tribe is known by the island it
    // lives on (or fought for with us); -1 is the old friend of the first missions.
    // JOINED + island: a chief who joined us there and has no island of his own (SagaMission.joins).
    static final int JOINED = 100;
    private static final int GUNNAR = 26, FJORLEIF = 32, NGUMBA = 33; // clans

    /** Fjorleif is a Viking and Ngumba a Native, whoever we play. */
    public static int friendRace(int ally, int own) {
        int c = friendClan(ally);
        return c == FJORLEIF ? RacesResources.RACE_VIKINGS : c == NGUMBA ? RacesResources.RACE_NATIVES : own;
    }

    /** What a chief of his own mind says ("join", "call"), or null. */
    public static String says(boolean natives, int ally, String when) {
        int c = friendClan(ally);
        if (c < GUNNAR) return null;
        String who = i18n((natives ? "chief_n" : "chief_v") + c);
        return who + ": \"" + i18n(when + (natives && c < FJORLEIF ? "_n" : "_v") + c) + "\"";
    }

    public static int friendClan(int ally) {
        return switch (ally) {
            case -1 -> 0;
            case 21 -> 1;
            case 28 -> 2;
            case 18 -> 3;
            case 26 -> 16;
            case 38 -> 17;
            case 54 -> 18;
            case 47 -> 19;
            case 27 -> 20;
            case 49 -> 21;
            case JOINED + 2 -> 26; // Gunnar the Gullible, Nufungu the Not-so-fierce
            case JOINED + 34 -> 27; // Egill Egghead, Zimfubo the Zealous
            case JOINED + 7 -> 28; // Steingrim Skullsmasher, Lumzumba Lazybones
            case JOINED + 8 -> 29; // Ulfr the Unwashed, Ngolongo Nimblefeet
            case JOINED + 14 -> 30; // Thorfinn Toothpick, Fufubi Feeblewit
            case JOINED + 39 -> 31; // Bergfinn Bilgekeel, Mozumba
            case JOINED + 41 -> FJORLEIF;
            case JOINED + 42 -> NGUMBA;
            default -> 22 + ally % 4;
        };
    }

    public static String friendFull(boolean natives, int ally) {
        return clan(!natives, friendClan(ally));
    }

    public static String friendName(boolean natives, int ally) {
        String n = friendFull(natives, ally);
        return n.substring(0, n.indexOf('|'));
    }

    public static String friendChief(boolean natives, int ally) {
        String n = friendFull(natives, ally);
        return n.substring(n.indexOf('|') + 1);
    }

    /** The mission's last words, and those of the chief who joins us now. */
    String outro() {
        String text = i18n(key("outro"));
        String s = mission.joins && !getCampaign().getState().isAllyIsle(JOINED + mission.index) ? says(nativeTribe(),
                JOINED + mission.index, "join") : null;
        return s == null ? text : text + "\n\n" + s;
    }

    /** What the allies we called say as they land beside us (two of them at most). */
    String answers(CampaignState state) {
        StringBuilder text = new StringBuilder();
        int n = 0;
        int[] who = (mode == MISSION ? state.getHiredBy() : (mode == HOLD
                || mode == VISIT ? new int[0] : saga().getDefenders()));
        for (int a : who) {
            String s = says(nativeTribe(), a, "call");
            if (s != null && n++ < 2) {
                text.append("\n\n").append(s);
            }
        }
        return text.toString();
    }

    /** The friend who fought beside us on this island (its camp may still stand there). */
    public int campFriend() {
        return mission.befriends ? mission.index : -1;
    }

    boolean keepsAllyCamp(CampaignState state) {
        return state.getIsleBuildings(mission.index + ALLY_BUILDINGS).length > 0;
    }

    /**
     * The name of each player slot, set the way init() fills the slots: allies are always friendly clans (the tribe's
     * own allies the first of them, an allied island's people one of the next three), enemies come from the other
     * twelve of their race - a different few on every island and every raid - and the Rift's invaders from the
     * elemental clans.
     */
    private @NonNull String @NonNull [] clanNames(@NonNull CampaignState state) {
        String[] names = new String[16];
        java.util.Arrays.fill(names, "");
        boolean own_vik = !nativeTribe();
        java.util.Random rnd = new java.util.Random(
                mission.index * 7919L + 17 + (home ? state.getSagaVoyages() * 31L : 0));
        List<Integer> enemy_v = new ArrayList<>(), enemy_n = new ArrayList<>();
        List<List<Integer>> elemental = new ArrayList<>();
        for (int e = 0; e < ElementalTribe.NUM; e++)
            elemental.add(new ArrayList<>());
        for (int k = FRIEND_CLANS; k < CLANS; k++) {
            enemy_v.add(k);
            enemy_n.add(k);
        }
        for (int k = 0; k < CLAN_ELEMENT.length; k++)
            elemental.get(CLAN_ELEMENT[k]).add(k);
        Collections.shuffle(enemy_v, rnd);
        Collections.shuffle(enemy_n, rnd);
        for (List<Integer> clans : elemental)
            Collections.shuffle(clans, rnd);
        int isle_friend = mission.index;
        int slot = 1;
        boolean natives = !own_vik;
        if (mode == HOLD || mode == DEFEND || mode == HELP) {
            if (raids || mode == HELP)
                names[slot++] = clan(!own_vik, (own_vik ? enemy_n : enemy_v).removeFirst());
            if (mode == HELP) {
                names[slot++] = friendFull(natives, isle_friend);
            } else if (keepsAllyCamp(state)) {
                int whose = state.getIsleFriend(mission.index);
                names[slot++] = friendFull(natives, whose >= -1 ? whose : campFriend());
            }
            for (int a : saga().getDefenders())
                if (slot < names.length && defense != SagaCampaign.DEFEND_NONE)
                    names[slot++] = friendFull(natives, a);
            return names;
        }
        if (mode == VISIT) {
            names[1] = friendFull(natives, isle_friend);
            return names;
        }
        for (SagaMission.Rival r : mission.rivals) {
            if (slot >= names.length)
                break;
            boolean vik = r.other_race() != own_vik;
            if (r.elemental()) {
                int e = elemental.get(r.element()).removeFirst();
                names[slot] = i18n("clan_e" + e) + "|" + i18n("chief_e" + e);
            } else if (r.team() == 0) {
                if (r.race() >= 0) // (Gunnar, Fjorleif and Ngumba on the islands they were too quick to grab)
                    names[slot] = clan(r.race() == RacesResources.RACE_VIKINGS,
                            isle_friend == 41 ? FJORLEIF : isle_friend == 42 ? NGUMBA : GUNNAR);
                else
                    names[slot] = friendFull(!vik, mission.befriends ? isle_friend : r.other_race()
                            || slot == 1 ? -1 : isle_friend);
            } else
                names[slot] = clan(vik, (vik ? enemy_v : enemy_n).removeFirst());
            slot++;
        }
        for (int a : state.getHiredBy())
            if (slot < names.length)
                names[slot++] = friendFull(natives, a);
        return names;
    }

    /** The people a claimed island holds: the home all of its population, any other its own. */
    private int population() {
        return mission.index == saga().home() ? saga().homeCap() : (mode == VISIT ? VISIT_GARRISON : saga().isleCap(
                mission.index)) + expeditionSize();
    }

    private int expeditionSize() {
        int n = 0;
        for (int u = 0; u < CampaignState.SAGA_UNITS && u < expedition.length; u++)
            n += expedition[u];
        return n;
    }

    /**
     * Puts kept buildings back exactly where they stood (type + 100 x its armour + 1000 for barbs, x, y from the
     * camp's middle): what grew or lies there in the meantime gives way. Spans of a bridge go after the land, shore by
     * shore.
     */
    public static void restore(Player me, int[] b, int gx, int gy, Building[] built) {
        List<Unit> moved = new ArrayList<>();
        for (int pass = 0; pass < 12; pass++) {
            boolean any = false;
            for (int i = 0; i + 2 < b.length; i += 3) {
                int type = b[i] % 100;
                if (built[i / 3] != null || b[i] < 0 || type == Race.BUILDING_SHIP || type >= Race.NUM_BUILDINGS
                        || (type == Race.BUILDING_BRIDGE) != (pass > 0)) {
                    continue;
                }
                built[i / 3] = me.putBack(type, gx + b[i + 1], gy + b[i + 2]);
                any |= built[i / 3] != null;
            }
            if (pass > 0 && !any) {
                break;
            }
        }
        for (int i = 0; i + 2 < b.length; i += 3) {
            int type = b[i] % 100;
            if (built[i / 3] == null && b[i] >= 0 && type != Race.BUILDING_SHIP && type != Race.BUILDING_BRIDGE
                    && type < Race.NUM_BUILDINGS) {
                built[i / 3] = me.buildBuilding(type, gx + b[i + 1], gy + b[i + 2]);
            }
            if (built[i / 3] instanceof LandBuilding lb) {
                lb.restoreTier(b[i] / 100 % 10, b[i] >= 1000);
            }
        }
    }

    /**
     * A claimed island as the tribe left it: its buildings (always a quarters and an armory), its people - at home
     * all of them, elsewhere its garrison and whoever sailed with this voyage - and its stock.
     */
    private void rebuildHolding(@NonNull Player me, @NonNull CampaignState state, int gx, int gy) {
        int[] b = state.getIsleBuildings(mission.index);
        boolean quarters = false, armory_built = false;
        Building[] built = new Building[b.length / 3];
        restore(me, b, gx, gy, built);
        for (int i = 0; i < built.length; i++) {
            quarters |= built[i] != null && b[3 * i] % 100 == Race.BUILDING_QUARTERS;
            armory_built |= built[i] != null && b[3 * i] % 100 == Race.BUILDING_ARMORY;
        }
        if (!quarters)
            me.buildBuilding(Race.BUILDING_QUARTERS, gx, gy);
        if (!armory_built)
            me.buildBuilding(Race.BUILDING_ARMORY, gx, gy);
        int[] units = state.getIsleUnits(mission.index).clone();
        int cap = population();
        int n = 0;
        // everyone where they were left: outside where they stood, the archers back in their towers, workers inside
        int[] people = state.getIslePeople(mission.index);
        int grid = me.getWorld().getUnitGrid().getGridSize();
        for (int i = 0; i + 3 < people.length && n < cap; i += 4) {
            int u = people[i];
            if (u < 0 || u >= units.length || units[u] <= 0)
                continue;
            units[u]--;
            Building in = people[i + 3] >= 0 && people[i + 3] < built.length ? built[people[i + 3]] : null;
            int x = Math.clamp(gx + people[i + 1], 1, grid - 2), y = Math.clamp(gy + people[i + 2], 1, grid - 2);
            float wx = in != null ? in.getPositionX() : people[i + 3] == -2 ? me.getStartX() : UnitGrid.coordinateFromGrid(
                    x);
            float wy = in != null ? in.getPositionY() : people[i + 3] == -2 ? me.getStartY() : UnitGrid.coordinateFromGrid(
                    y);
            Unit unit = new Unit(me, wx, wy, null, me.getRace().getUnitTemplate(u));
            n++;
            if (in != null && !in.isDead() && in.isComplete() && in.getUnitContainer() != null
                    && in.getUnitContainer().canEnter(unit))
                in.getUnitContainer().enter(unit);
        }
        // the rest (no place recorded: an older save, or people the island gained while the tribe was away), and
        // whoever sailed with this voyage
        for (int u = 0; u < units.length; u++)
            for (int k = 0; k < units[u] + (u < expedition.length && mission.index != saga().home() ? expedition[u] : 0)
                    && n < cap; k++)
                spawn(me, u, n++);
        int[] stock = state.getIsleStock(mission.index).clone();
        if (mission.index != saga().home())
            for (int i = 0; i < stock.length; i++)
                stock[i] += expedition[CampaignState.SAGA_UNITS + i];
        deposit(me, stock); // (what no armory has room for is lost)
        depositWeapons(me, state.getIsleWeapons(mission.index)); // the weapons made here before
    }

    /**
     * Puts the tribe aboard ships in open water off its island (as many ships as it takes, up to four): the island is
     * reached by sea, and the expedition has to sail in and land. Leaves them ashore if there is no open water.
     */
    private void embark(@NonNull Player me) {
        UnitGrid grid = me.getWorld().getUnitGrid();
        int[] sea = openSea(grid, UnitGrid.toGridCoordinate(me.getStartX()), UnitGrid.toGridCoordinate(me.getStartY()));
        if (sea == null)
            return;
        List<Unit> crew = new ArrayList<>();
        for (Selectable<?> s : me.getUnits().getSet())
            if (s instanceof Unit u && !u.isDead() && !u.isMounted())
                crew.add(u);
        UnitTemplate peon = me.getRace().getUnitTemplate(Race.UNIT_PEON);
        crew.sort((a, b) -> Integer.compare(a.getTemplate() == peon ? 0 : a.isWarrior() ? 1 : 2,
                b.getTemplate() == peon ? 0 : b.isWarrior() ? 1 : 2)); // peons row, warriors fight, the chief rides
        List<Ship> ships = new ArrayList<>();
        Ship ship = null;
        for (Unit u : crew) {
            if (ship == null || !((ShipUnitContainer) ship.getUnitContainer()).canEnter(u)) {
                if (ships.size() >= Math.max(mission.archipelago ? 2 : 1, Math.min(4, me.getFleetCap()))) // (one ship, more with the Fleet upgrade; two among islands)
                    break;
                int k = ships.size();
                int sx = sea[0] + (k % 2 == 0 ? 1 : -1) * 7 * ((k + 1) / 2),
                        sy = sea[1] + (k % 2 == 0 ? -1 : 1) * 3 * ((k + 1) / 2);
                if (!clearWater(grid, sx, sy, 4)) {
                    sx = sea[0];
                    sy = sea[1];
                    if (k > 0)
                        break;
                }
                Building b = me.getRace().getBuildingTemplate(Race.BUILDING_SHIP).create(me, sx, sy);
                if (!(b instanceof Ship s))
                    break;
                s.instantBuild();
                ships.add(s);
                ship = s;
                if (!((ShipUnitContainer) ship.getUnitContainer()).canEnter(u))
                    continue;
            }
            ((ShipUnitContainer) ship.getUnitContainer()).enter(u);
        }
        fleet.addAll(ships);
        for (Ship s : ships)
            fleet_from.add(new float[]{s.getPositionX(), s.getPositionY()});
        if (!ships.isEmpty())
            getViewer().getCamera().reset(ships.getFirst().getPositionX(), ships.getFirst().getPositionY());
    }

    /**
     * The expedition's ships put everyone ashore as soon as one lies still by a beach (sail it to the coast and the
     * tribe lands - chieftain, peons and every kind of warrior, which a ship's own unload buttons don't all cover).
     */
    private void land(@NonNull Player me) {
        if (fleet.isEmpty())
            return;
        for (int i = fleet.size() - 1; i >= 0; i--) {
            Ship ship = fleet.get(i);
            if (ship.isDead() || ship.getShipHR() == null) {
                fleet.remove(i);
                fleet_from.remove(i);
                continue;
            }
            float dx = ship.getPositionX() - fleet_from.get(i)[0], dy = ship.getPositionY() - fleet_from.get(i)[1];
            // at rest, sailed in from where it started, and the ship has a landing place ahead of its bow
            if (ship.isMoving() || dx * dx + dy * dy < 100f || ship.getEntrance() == ship)
                continue;
            for (Unit u : ship.getShipHR().crew())
                if (!u.isDead())
                    ship.getShipHR().disembark(u);
            fleet.remove(i);
            fleet_from.remove(i);
            if (fleet.isEmpty())
                addModalForm(new InGameCampaignDialogForm(getViewer(), getHeader(), i18n("landed"),
                        face(SagaCampaign.FACE_ADVISOR), Origin.AT_START));
        }
    }

    /** A tribe's ships moored off its own shore at the start (empty: its AI crews them when it sails). */
    private static void harbour(@NonNull Player p, int n) {
        UnitGrid grid = p.getWorld().getUnitGrid();
        int[] sea = openSea(grid, UnitGrid.toGridCoordinate(p.getStartX()), UnitGrid.toGridCoordinate(p.getStartY()));
        if (sea == null)
            return;
        for (int k = 0; k < n; k++) {
            int sx = sea[0] + (k % 2 == 0 ? 1 : -1) * 6 * ((k + 1) / 2), sy = sea[1];
            if (!clearWater(grid, sx, sy, 4)) {
                if (k > 0)
                    return;
                sx = sea[0];
                sy = sea[1];
            }
            if (p.getRace().getBuildingTemplate(Race.BUILDING_SHIP).create(p, sx, sy) instanceof Ship s)
                s.instantBuild();
        }
    }

    /** Open water a sail away from (gx, gy): the nearest spot 18+ cells out with clear sea all around it. */
    private static int @Nullable [] openSea(@NonNull UnitGrid grid, int gx, int gy) {
        int size = grid.getGridSize();
        for (int r = 18; r < size / 2; r += 2)
            for (int i = -r; i <= r; i += 2)
                for (int[] c : new int[][]{{gx + i, gy - r}, {gx + i, gy + r}, {gx - r, gy + i}, {gx + r, gy + i}})
                    if (c[0] > 12 && c[1] > 12 && c[0] < size - 12 && c[1] < size - 12 && clearWater(grid, c[0], c[1],
                            6))
                        return c;
        return null;
    }

    private static boolean clearWater(@NonNull UnitGrid grid, int x, int y, int radius) {
        int size = grid.getGridSize();
        for (int dy = -radius; dy <= radius; dy++)
            for (int dx = -radius; dx <= radius; dx++) {
                int cx = x + dx, cy = y + dy;
                if (cx < 0 || cy < 0 || cx >= size || cy >= size || !grid.isWater(cx, cy)
                        || grid.isGridOccupied(cx, cy, UnitGrid.SEA))
                    return false;
            }
        return true;
    }

    /**
     * Keeps a stay on a claimed island as it is now (Set sail, quitting, and every couple of minutes): what was built,
     * who lives there, the armories' stock, what was learned, how much wood is left. Computed from the state as it was
     * when the game began, so it can be done any number of times. Elsewhere than home, the island keeps up to its own
     * population; the rest sail home.
     */
    void keepHolding() {
        if (getViewer() == null || mode == MISSION || mode == HELP || settled)
            return;
        Player me = getViewer().getLocalPlayer();
        CampaignState state = getCampaign().getState();
        int island = mission.index;
        List<LandBuilding> kept = keptBuildings(me);
        state.setIsleBuildings(island, buildings(me, kept));
        keepPlaces(me, state);
        state.setIsleBuildings(island + ALLY_BUILDINGS, allyBuildings(me)); // theirs stay too
        state.setIsleWeapons(island, armoryWeapons(me));
        int[] people = census(me);
        int[] stock = armoryStock(me);
        for (int i = 0; i < stock.length; i++)
            stock[i] += (pending != null ? pending[i] : 0);
        if (island == saga().home()) {
            int[] staying = capped(people, saga().homeCap());
            state.setIsleUnits(island, staying);
            state.setIslePeople(island, places(me, kept, staying));
            state.setIsleStock(island, stock);
        } else {
            int[] home_units = base_home_units.clone(), home_stock = base_home_stock.clone();
            for (int u = 0; u < home_units.length && u < expedition.length; u++)
                home_units[u] = Math.max(0, home_units[u] - expedition[u]);
            for (int i = 0; i < home_stock.length; i++)
                home_stock[i] = Math.max(0, home_stock[i] - expedition[CampaignState.SAGA_UNITS + i]);
            int[] garrison = capped(people, mode == VISIT ? VISIT_GARRISON : saga().isleCap(island));
            int room = saga().homeCap() - sum(home_units);
            for (int u = 0; u < people.length; u++) {
                int k = Math.max(0, Math.min(room, people[u] - garrison[u]));
                home_units[u] += k;
                room -= k;
            }
            state.setIsleUnits(island, garrison);
            state.setIslePeople(island, places(me, kept, garrison));
            state.setIsleStock(island, stock);
            state.setIsleUnits(saga().home(), home_units);
            state.setIsleStock(saga().home(), home_stock);
        }
        keepResearch(me, state);
        keepDepletion(state);
    }

    /** Notes where the camps stand (ours, and the ally's whose buildings are kept with ours). */
    public void keepPlaces(Player me, CampaignState state) {
        state.setOrigin(mission.index, UnitGrid.toGridCoordinate(me.getStartX()), UnitGrid.toGridCoordinate(
                me.getStartY()));
        Player p = campAlly(me);
        if (p != null) {
            state.setOrigin(mission.index + ALLY_BUILDINGS, UnitGrid.toGridCoordinate(p.getStartX()),
                    UnitGrid.toGridCoordinate(p.getStartY()));
            if (state.getIsleFriend(mission.index) == (-2)) {
                state.setIsleFriend(mission.index, campFriend());
            }
        }
    }

    /** The ally who lives here with us: not those hired or called for the day. */
    private static final Set<String> guests = new LinkedHashSet<>(); // (the tribes hired or called for this voyage)

    public static Player campAlly(Player me) {
        for (Player p : me.getWorld().getPlayers()) {
            if ((p != me) && !me.isEnemy(p) && p.getAI() != null && p.getPlayerInfo().getTeam() != World.ZOMBIE_TEAM
                    && !guests.contains(p.getPlayerInfo().getName())) {
                return p;
            }
        }
        return null;
    }

    static int sum(int @NonNull [] a) {
        int n = 0;
        for (int v : a)
            n += v;
        return n;
    }

    /** At most cap of the people, taking each kind in turn (so a garrison keeps some of everything). */
    static int @NonNull [] capped(int @NonNull [] people, int cap) {
        int[] a = new int[people.length];
        int left = cap;
        boolean any = true;
        while (left > 0 && any) {
            any = false;
            for (int u = 0; u < people.length && left > 0; u++)
                if (a[u] < people[u]) {
                    a[u]++;
                    left--;
                    any = true;
                }
        }
        return a;
    }

    /**
     * The living tribe by unit index (the chieftain and the walking dead aside): ashore, aboard, in the towers, and
     * the peons at work inside the armories and quarters.
     */
    private static int @NonNull [] census(@NonNull Player me) {
        int[] counts = new int[CampaignState.SAGA_UNITS];
        for (Unit unit : people(me)) {
            int u = unitIndex(me, unit);
            if (u >= 0)
                counts[u]++;
        }
        for (Selectable<?> s : me.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead())
                counts[Race.UNIT_PEON] += insidePeons(b);
        return counts;
    }

    private static int unitIndex(@NonNull Player me, @NonNull Unit unit) {
        Race race = me.getRace();
        for (int u = 0; u < CampaignState.SAGA_UNITS; u++)
            if ((u == Race.UNIT_PEON || isWarrior(u)) && unit.getTemplate() == race.getUnitTemplate(u))
                return u;
        return -1;
    }

    /** Peons inside a building (working in an armory, in the quarters); a tower's archer is counted as a unit. */
    private static int insidePeons(@NonNull LandBuilding b) {
        var c = b.getUnitContainer();
        if (c == null || c instanceof com.oddlabs.tt.model.MountUnitContainer)
            return 0;
        return Math.max(0, c.getNumSupplies());
    }

    /** The finished buildings that are kept (in the order they are saved). */
    private static @NonNull List<@NonNull LandBuilding> keptBuildings(@NonNull Player me) {
        List<LandBuilding> l = new ArrayList<>();
        for (Selectable<?> s : me.getUnits().getSet())
            if ((s instanceof LandBuilding b) && !b.isDead() && b.isComplete())
                l.add(b);
        return l;
    }

    /**
     * Where the people who stay were left (unit, x, y, where): at most {@code staying} of each kind, archers in their
     * towers first, then those inside buildings, then those outside where they stand.
     */
    private static int @NonNull [] places(@NonNull Player me, @NonNull List<@NonNull LandBuilding> kept,
            int @NonNull [] staying) {
        int gx = UnitGrid.toGridCoordinate(me.getStartX()), gy = UnitGrid.toGridCoordinate(me.getStartY());
        int[] left = staying.clone();
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < kept.size(); i++) {
            LandBuilding b = kept.get(i);
            if (b.getUnitContainer() instanceof com.oddlabs.tt.model.MountUnitContainer m && m.getUnit() != null) {
                int u = unitIndex(me, m.getUnit());
                if (u >= 0 && left[u] > 0) {
                    left[u]--;
                    l.add(u);
                    l.add(b.getGridX() - gx);
                    l.add(b.getGridY() - gy);
                    l.add(i);
                }
            }
            for (int k = insidePeons(b); k > 0 && left[Race.UNIT_PEON] > 0; k--) {
                left[Race.UNIT_PEON]--;
                l.add(Race.UNIT_PEON);
                l.add(b.getGridX() - gx);
                l.add(b.getGridY() - gy);
                l.add(i);
            }
        }
        java.util.Set<Unit> aboard = new java.util.LinkedHashSet<>();
        for (Selectable<?> s : me.getUnits().getSet())
            if (s instanceof Ship ship && !ship.isDead() && ship.getShipHR() != null)
                aboard.addAll(ship.getShipHR().crew());
        for (Unit unit : people(me)) {
            int u = unitIndex(me, unit);
            if (u < 0 || left[u] <= 0)
                continue;
            left[u]--;
            l.add(u);
            l.add(unit.getGridX() - gx);
            l.add(unit.getGridY() - gy);
            l.add(aboard.contains(unit) ? -2 : -1);
        }
        int[] a = new int[l.size()];
        for (int i = 0; i < a.length; i++)
            a[i] = l.get(i);
        return a;
    }

    /** The weapon kinds kept in the armories (CampaignState.SAGA_WEAPONS). */
    private static final Class<?> @NonNull [] WEAPONS = {com.oddlabs.tt.model.weapon.RockAxeWeapon.class, com.oddlabs.tt.model.weapon.IronAxeWeapon.class, com.oddlabs.tt.model.weapon.RubberAxeWeapon.class, com.oddlabs.tt.model.weapon.CrystalWeapon.class, com.oddlabs.tt.model.weapon.DiamondWeapon.class, com.oddlabs.tt.model.weapon.DartWeapon.class};

    /** The weapons ready in the tribe's armories. */
    private static int @NonNull [] armoryWeapons(@NonNull Player me) {
        int[] w = new int[CampaignState.SAGA_WEAPONS];
        Race race = me.getRace();
        for (Selectable<?> s : me.getUnits().getSet())
            if (s instanceof Building b && !b.isDead() && b.getTemplate() == race.getBuildingTemplate(
                    Race.BUILDING_ARMORY))
                for (int i = 0; i < w.length; i++) {
                    SupplyContainer c = b.getSupplyContainer(WEAPONS[i]);
                    if (c != null)
                        w[i] += c.getNumSupplies();
                }
        return w;
    }

    /** Puts weapons back into the armories (what none has room for is lost). */
    private static void depositWeapons(@NonNull Player me, int @NonNull [] weapons) {
        int[] left = weapons.clone();
        Race race = me.getRace();
        for (Selectable<?> s : me.getUnits().getSet())
            if (s instanceof Building b && !b.isDead() && b.isComplete()
                    && b.getTemplate() == race.getBuildingTemplate(Race.BUILDING_ARMORY))
                for (int i = 0; i < left.length && i < WEAPONS.length; i++) {
                    SupplyContainer c = b.getSupplyContainer(WEAPONS[i]);
                    if (c != null && left[i] > 0)
                        left[i] -= c.increaseSupply(left[i]);
                }
    }

    private static int @NonNull [] armoryStock(@NonNull Player me) {
        int[] stock = new int[CampaignState.SAGA_STOCKS];
        Race race = me.getRace();
        for (Selectable<?> s : me.getUnits().getSet())
            if (s instanceof Building b && !b.isDead() && b.getTemplate() == race.getBuildingTemplate(
                    Race.BUILDING_ARMORY))
                for (int i = 0; i < stock.length && i < ExtendedResources.NUM_STORES; i++) {
                    SupplyContainer c = b.getSupplyContainer(ExtendedResources.STORES[i]);
                    if (c != null)
                        stock[i] += c.getNumSupplies();
                }
        return stock;
    }

    /**
     * The island's battle was lost or given up (Campaign.onDefeated). A voyage loses the people and supplies that
     * sailed with it; a raided island lost is open to win back (a third of its people get away by boat).
     */
    void lost() {
        if (settled)
            return;
        settled = true;
        CampaignState state = getCampaign().getState();
        if ((mode == HOLD || mode == VISIT) && getViewer() != null) { // quitting a stay keeps it as it is
            mode_keep();
            return;
        }
        int[] home_units = state.getSagaUnits(), home_stock = state.getSagaStock();
        for (int u = 0; u < home_units.length && u < expedition.length; u++)
            home_units[u] = Math.max(0, home_units[u] - expedition[u]);
        for (int i = 0; i < home_stock.length; i++)
            home_stock[i] = Math.max(0, home_stock[i] - expedition[CampaignState.SAGA_UNITS + i]);
        state.clearSagaExpedition();
        if (mode == DEFEND) {
            saga().loseIsland(mission.index, .3f);
            state.setSagaRaid(null);
        }
        if (mode == HELP) { // the allies' island has fallen: they are gone from it (and from our side)
            state.setAllyIsle(mission.index, false);
            state.forceIslandState(mission.index, CampaignState.ISLAND_AVAILABLE);
            state.loseSagaAlly();
            state.forgetFriend(mission.index);
            state.setIsleBuildings(mission.index + ALLY_BUILDINGS, new int[0]);
            state.setSagaRaid(null);
        }
    }

    private void mode_keep() {
        settled = false;
        keepHolding();
        settled = true;
    }

    private static int @NonNull [] buildings(@NonNull Player me, @NonNull List<@NonNull LandBuilding> kept) {
        int gx = UnitGrid.toGridCoordinate(me.getStartX()), gy = UnitGrid.toGridCoordinate(me.getStartY());
        List<Integer> l = new ArrayList<>();
        for (LandBuilding b : kept) {
            l.add(((BuildingTemplate) b.getTemplate()).getTemplateID() + 100 * b.getTier() + ((b.hasChickenBarbs() ? 1000 : 0)));
            l.add(b.getGridX() - gx);
            l.add(b.getGridY() - gy);
        }
        int[] a = new int[l.size()];
        for (int i = 0; i < a.length; i++)
            a[i] = l.get(i);
        return a;
    }

    /** The living tribe, ashore and aboard its ships (the chieftain aside). */
    private static @NonNull List<@NonNull Unit> people(@NonNull Player me) {
        java.util.Set<Unit> seen = new java.util.LinkedHashSet<>();
        List<Unit> l = new ArrayList<>();
        UnitTemplate chief = me.getRace().getUnitTemplate(Race.UNIT_CHIEFTAIN);
        for (Selectable<?> s : me.getUnits().getSet()) {
            if (s instanceof Unit u && !u.isDead() && u.getTemplate() != chief && seen.add(u))
                l.add(u);
            if (s instanceof Ship ship && !ship.isDead() && ship.getShipHR() != null)
                for (Unit u : ship.getShipHR().crew())
                    if (!u.isDead() && u.getTemplate() != chief && seen.add(u))
                        l.add(u);
            if (s instanceof LandBuilding b && !b.isDead() // a tower's archer (taken off the map while up there)
                    && b.getUnitContainer() instanceof com.oddlabs.tt.model.MountUnitContainer m && m.getUnit() != null
                    && !m.getUnit().isDead() && seen.add(m.getUnit()))
                l.add(m.getUnit());
        }
        return l;
    }

    /** The campaign's research levels: only what is researched at home raises them (voyages redo it, capped). */
    private void keepResearch(@NonNull Player me, @NonNull CampaignState state) {
        if (mission.index != saga().home())
            return;
        int[] research = state.getSagaResearch();
        for (int u = 0; u < ResearchContainer.NUM_UPGRADES; u++)
            research[u] = Math.max(research[u], me.getUpgradeLevel(u));
    }

    /** The raiders' camp on the island (the other tribe's slot), or null. */
    private static @Nullable Player raider(@NonNull World world, @NonNull Player me) {
        for (Player p : world.getPlayers())
            if (p != me && me.isEnemy(p) && p.getPlayerInfo().getTeam() != World.ZOMBIE_TEAM)
                return p;
        return null;
    }

    /** A tribe still standing: any unit, a chieftain, or any building (a camp counts until its last hut burns). */
    private static boolean standing(@NonNull Player p) {
        return p.getUnitCountContainer().getNumSupplies() > 0 || p.hasActiveChieftain() || hasBuildings(p);
    }

    /** The raiders' buildings still up on the island. */
    private static int buildingsOf(@NonNull Player p) {
        int n = 0;
        for (Selectable<?> s : p.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead())
                n++;
        return n;
    }

    private static boolean hasBuildings(@NonNull Player me) {
        for (Selectable<?> s : me.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead())
                return true;
        return false;
    }

    /** -1 easy, 0 normal, 1 hard. */
    private int difficultyStep() {
        return switch (getCampaign().getState().getDifficulty()) {
            case CampaignState.DIFFICULTY_EASY -> -1;
            case CampaignState.DIFFICULTY_HARD -> 1;
            default -> 0;
        };
    }

    /** Seconds between the rivals' reinforcements: sooner on later and harder islands. */
    private float reinforcementInterval() {
        return Math.max(130f, 300f - 45f * Math.clamp(mission.chapter, 0, 2) - 50f * difficultyStep());
    }

    /**
     * A rival's village grows beyond its quarters and armory: a second quarters from the second chapter on, a race
     * hall in the third, and its watch towers out towards the middle of the island.
     */
    private void village(@NonNull Player p) {
        int ch = Math.clamp(mission.chapter, 0, 2);
        int gx = UnitGrid.toGridCoordinate(p.getStartX()), gy = UnitGrid.toGridCoordinate(p.getStartY());
        int center = p.getWorld().getHeightMap().getGridUnitsPerWorld() / 2;
        float dx = center - gx, dy = center - gy, l = (float) Math.sqrt(dx * dx + dy * dy);
        if (l < 1f) {
            dx = 1f;
            l = 1f;
        }
        dx /= l;
        dy /= l;
        if (ch >= 1)
            p.buildBuilding(Race.BUILDING_QUARTERS, (int) (gx - dy * 12f), (int) (gy + dx * 12f));
        if (ch >= 2 || difficultyStep() > 0 && ch >= 1)
            p.buildBuilding(Race.BUILDING_HALL, (int) (gx + dy * 12f), (int) (gy - dx * 12f));
        if (ch >= 1)
            p.buildBuilding(Race.BUILDING_PALISADE, (int) (gx + dx * 9f), (int) (gy + dy * 9f));
    }

    /**
     * The rivals' reinforcements: every while a ship comes in from the open sea off each standing rival with a band of
     * warriors (more on later and harder islands, and with every one sent), puts them ashore at the rival's camp,
     * and half of them march on the tribe at once.
     */
    private void reinforce(@NonNull Player me) {
        if (elapsed < next_reinforcement)
            return;
        next_reinforcement = elapsed + reinforcementInterval();
        int ch = Math.clamp(mission.chapter, 0, 2), step = difficultyStep();
        for (Player p : getViewer().getWorld().getPlayers()) {
            if (p == me || !me.isEnemy(p) || p.getPlayerInfo().getTeam() == World.ZOMBIE_TEAM || !hasBuildings(p))
                continue;
            int size = Math.min(24, Math.max(2, 3 + 2 * ch + 2 * step + reinforcements_sent));
            Race race = p.getRace();
            List<Unit> band = new ArrayList<>();
            for (int k = 0; k < size; k++) {
                float a = k * 2.4f, r = 3f + k * .5f;
                band.add(new Unit(p, p.getStartX() + r * (float) StrictMath.cos(a),
                        p.getStartY() + r * (float) StrictMath.sin(a),
                        null, race.getUnitTemplate(raidWarrior(k, 1 + ch * 2 + step + reinforcements_sent / 2))));
            }
            UnitGrid grid = p.getWorld().getUnitGrid();
            int lx = UnitGrid.toGridCoordinate(p.getStartX()), ly = UnitGrid.toGridCoordinate(p.getStartY());
            int[] sea = openSea(grid, lx, ly);
            if (sea == null) { // no open water near: they walk in from the edge of the camp
                sendHalf(me, p, band);
                continue;
            }
            Ship ship = null;
            for (Unit u : band) {
                if (ship == null || !((ShipUnitContainer) ship.getUnitContainer()).canEnter(u)) {
                    Building s = race.getBuildingTemplate(Race.BUILDING_SHIP).create(p, sea[0], sea[1]);
                    if (!(s instanceof Ship sh))
                        continue;
                    sh.instantBuild();
                    ship = sh;
                    reinf_fleet.add(sh);
                    reinf_from.add(new float[]{sh.getPositionX(), sh.getPositionY()});
                    reinf_owner.add(p);
                    p.setLandscapeTarget(Selectable.newArray(sh), lx, ly, com.oddlabs.tt.model.Action.MOVE, false);
                }
                if (((ShipUnitContainer) ship.getUnitContainer()).canEnter(u))
                    ((ShipUnitContainer) ship.getUnitContainer()).enter(u);
            }
        }
        reinforcements_sent++;
    }

    /**
     * An allied tribe calls for help from its own island: when it has lost close to half the warriors it started with,
     * a ship comes in from the open sea with as many as it can spare. It needs an island to send them from (the island
     * being fought for when it is theirs, or one the allies hold) and men there to send: a reserve that grows with the
     * islands the allies hold and how close the tribes are, used up as they come. Each tribe calls at most every two
     * minutes.
     */
    private void allyReinforce(@NonNull Player me) {
        if (elapsed < next_ally_check)
            return;
        next_ally_check = elapsed + 10f;
        CampaignState state = getCampaign().getState();
        int isles = state.getAllyIsleCount();
        for (Player p : getViewer().getWorld().getPlayers()) {
            if (p == me || me.isEnemy(p) || p.getAI() == null || p.getPlayerInfo().getTeam() == World.ZOMBIE_TEAM
                    || !hasBuildings(p))
                continue;
            boolean own_isle = mode == HELP && p == defended;
            int warriors = warriors(p);
            int[] call = ally_call.get(p);
            if (call == null) { // {war band at the start, reserve, next call (s)}
                if (elapsed < 8f)
                    continue;
                int reserve = (own_isle || isles > 0 ? 6 + 6 * isles + 2 * state.getFriendship(
                        mission.index) + ((own_isle ? 8 : 0)) : 0);
                ally_call.put(p, call = new int[]{Math.max(6, warriors), Math.min(60, reserve), 0});
            }
            if (call[1] <= 0 || elapsed < call[2] || warriors * 5 > call[0] * 3)
                continue;
            int size = Math.min(call[1], Math.min(16, Math.max(4, call[0] - warriors)));
            if (sendBand(p, size, 1 + Math.clamp(mission.chapter, 0, 2) * 2 + isles))
                call[1] -= size;
            call[2] = (int) elapsed + 120;
        }
    }

    private static int warriors(@NonNull Player p) {
        int n = 0;
        for (Selectable<?> s : p.getUnits().getSet())
            if (s instanceof Unit u && !u.isDead() && u.isWarrior())
                n++;
        return n;
    }

    /** A band of warriors for a tribe, coming by ship from the open sea to its camp (on foot when there is no sea). */
    private boolean sendBand(@NonNull Player p, int size, int threat) {
        Race race = p.getRace();
        UnitGrid grid = p.getWorld().getUnitGrid();
        int lx = UnitGrid.toGridCoordinate(p.getStartX()), ly = UnitGrid.toGridCoordinate(p.getStartY());
        int[] sea = openSea(grid, lx, ly);
        List<Unit> band = new ArrayList<>();
        for (int k = 0; k < size; k++) {
            float a = k * 2.4f, r = 3f + k * .5f;
            band.add(new Unit(p, p.getStartX() + r * (float) StrictMath.cos(a),
                    p.getStartY() + r * (float) StrictMath.sin(a),
                    null, race.getUnitTemplate(raidWarrior(k, threat))));
        }
        if (sea == null)
            return true;
        Ship ship = null;
        for (Unit u : band) {
            if (ship == null || !((ShipUnitContainer) ship.getUnitContainer()).canEnter(u)) {
                Building s = race.getBuildingTemplate(Race.BUILDING_SHIP).create(p, sea[0], sea[1]);
                if (!(s instanceof Ship sh))
                    continue;
                sh.instantBuild();
                ship = sh;
                reinf_fleet.add(sh);
                reinf_from.add(new float[]{sh.getPositionX(), sh.getPositionY()});
                reinf_owner.add(p);
                p.setLandscapeTarget(Selectable.newArray(sh), lx, ly, com.oddlabs.tt.model.Action.MOVE, false);
            }
            if (((ShipUnitContainer) ship.getUnitContainer()).canEnter(u))
                ((ShipUnitContainer) ship.getUnitContainer()).enter(u);
        }
        return true;
    }

    /** Half of a band marches on the tribe; the rest stay with their tribe for its AI. */
    private static void sendHalf(@NonNull Player me, @NonNull Player p, @NonNull List<@NonNull Unit> band) {
        List<Unit> go = new ArrayList<>();
        for (int i = 0; i < band.size(); i += 2)
            if (!band.get(i).isDead() && !band.get(i).isMounted())
                go.add(band.get(i));
        if (!go.isEmpty())
            march(me, p, go);
    }

    /** The reinforcements' ships put their bands ashore once they lie still by the camp's beach. */
    private void landReinforcements(@NonNull Player me) {
        for (int i = reinf_fleet.size() - 1; i >= 0; i--) {
            Ship ship = reinf_fleet.get(i);
            if (ship.isDead() || ship.getShipHR() == null) {
                reinf_fleet.remove(i);
                reinf_from.remove(i);
                reinf_owner.remove(i);
                continue;
            }
            float dx = ship.getPositionX() - reinf_from.get(i)[0], dy = ship.getPositionY() - reinf_from.get(i)[1];
            if (ship.isMoving() || dx * dx + dy * dy < 100f || ship.getEntrance() == ship)
                continue;
            List<Unit> crew = new ArrayList<>(ship.getShipHR().crew());
            for (Unit u : crew)
                if (!u.isDead())
                    ship.getShipHR().disembark(u);
            Player p = reinf_owner.get(i);
            reinf_fleet.remove(i);
            reinf_from.remove(i);
            reinf_owner.remove(i);
            if (me.isEnemy(p)) // an ally's band stays with its tribe (its AI leads it)
                sendHalf(me, p, crew);
        }
    }

    /** The allied tribes' kept buildings on this island (triples relative to the tribe's start). */
    private static int @NonNull [] allyBuildings(@NonNull Player me) {
        int gx = UnitGrid.toGridCoordinate(me.getStartX()), gy = UnitGrid.toGridCoordinate(me.getStartY());
        List<Integer> l = new ArrayList<>();
        Player p = campAlly(me);
        if (p != null) {
            for (LandBuilding b : keptBuildings(p)) {
                if (b.getTemplate().getTemplateID() == Race.BUILDING_SHIP)
                    continue;
                l.add(((BuildingTemplate) b.getTemplate()).getTemplateID() + 100 * b.getTier() + ((b.hasChickenBarbs() ? 1000 : 0)));
                l.add(b.getGridX() - gx);
                l.add(b.getGridY() - gy);
            }
        }
        int[] a = new int[l.size()];
        for (int i = 0; i < a.length; i++)
            a[i] = l.get(i);
        return a;
    }

    /** The allies' buildings back where they stood, for the first allied tribe here. */
    private void rebuildAllies(@NonNull Player me, @NonNull CampaignState state, int gx, int gy) {
        int[] b = state.getIsleBuildings(mission.index + ALLY_BUILDINGS);
        if (b.length == 0)
            return;
        Player ally = campAlly(me);
        if (ally == null)
            return;
        restore(ally, b, gx, gy, new Building[b.length / 3]);
    }

    /**
     * A band of raiders sails in: a ship comes from the open sea off their landing beach with warriors and a few
     * peons, puts them ashore, the warriors march on the tribe's nearest building and the peons set up a camp (their AI
     * runs it from then on). The first two bands are small. Where there is no open water they simply land.
     */
    private void sendRaid(@NonNull Player me, @NonNull Player raider) {
        // bigger with every wave, with the raid's strength and with every island the tribe holds; later waves bring
        // heavier warriors, more peons for their camp and a war chief
        int claims = saga().claims();
        int size = mode == DEFEND
                || mode == HELP ? 5 + 3 * raid_strength + 3 * raids_sent : raids_sent == 0 ? 4 + claims / 2 : raids_sent == 1 ? 6 + claims / 2 : 8 + 3 * (raids_sent - 1) + 2 * raid_strength + claims;
        size = Math.min(size, 60);
        int peons = Math.min(12, 3 + raids_sent + raid_strength);
        Race race = raider.getRace();
        List<Unit> band = new ArrayList<>();
        for (int k = 0; k < size + peons; k++) {
            int type = k >= size ? Race.UNIT_PEON : raidWarrior(k, raids_sent + raid_strength + claims / 3);
            float a = k * 2.4f, r = 3f + k * .5f;
            band.add(new Unit(raider, raider.getStartX() + r * (float) StrictMath.cos(a),
                    raider.getStartY() + r * (float) StrictMath.sin(a), null, race.getUnitTemplate(type)));
        }
        if (raids_sent >= 2 && (raids_sent % 3 == 2 || mode == DEFEND || mode == HELP)
                && !raider.hasActiveChieftain()) {
            Unit chief = new Unit(raider, raider.getStartX() + 2f, raider.getStartY() + 2f, null, // a war chief leads them
                    race.getUnitTemplate(Race.UNIT_CHIEFTAIN), i18n("raid_chief"), false);
            chief.increaseMagicEnergy(0, 1000);
            chief.increaseMagicEnergy(1, 1000);
            raider.setActiveChieftain(chief);
            band.add(0, chief);
        }
        UnitGrid grid = raider.getWorld().getUnitGrid();
        int lx = UnitGrid.toGridCoordinate(raider.getStartX()), ly = UnitGrid.toGridCoordinate(raider.getStartY());
        int[] sea = openSea(grid, lx, ly);
        if (sea != null) {
            Ship ship = null;
            List<Unit> ashore = new ArrayList<>();
            for (Unit u : band) {
                if (ship == null || !((ShipUnitContainer) ship.getUnitContainer()).canEnter(u)) {
                    int k = raid_fleet.size();
                    int sx = sea[0] + (k % 2 == 0 ? 1 : -1) * 6 * ((k + 1) / 2), sy = sea[1];
                    if (!clearWater(grid, sx, sy, 4)) {
                        sx = sea[0];
                        sy = sea[1];
                    }
                    Building s = race.getBuildingTemplate(Race.BUILDING_SHIP).create(raider, sx, sy);
                    if (!(s instanceof Ship sh)) {
                        ashore.add(u);
                        continue;
                    }
                    sh.instantBuild();
                    ship = sh;
                    raid_fleet.add(sh);
                    raid_from.add(new float[]{sh.getPositionX(), sh.getPositionY()});
                    raider.setLandscapeTarget(Selectable.newArray(sh), lx, ly, com.oddlabs.tt.model.Action.MOVE, false);
                    if (!((ShipUnitContainer) ship.getUnitContainer()).canEnter(u)) {
                        ashore.add(u);
                        continue;
                    }
                }
                ((ShipUnitContainer) ship.getUnitContainer()).enter(u);
            }
            march(me, raider, ashore);
            return;
        }
        march(me, raider, band);
        camp(raider, band);
    }

    /** The k-th warrior of a raid band at this threat: rock at first, then iron, chicken, heavies and champions. */
    private static int raidWarrior(int k, int threat) {
        if (threat <= 1)
            return Race.UNIT_WARRIOR_ROCK;
        if (threat >= 6 && k % 7 == 3)
            return Race.UNIT_CHAMPION;
        if (threat >= 4 && k % 5 == 2)
            return Race.UNIT_MELEE_HEAVY;
        if (threat >= 3 && k % 4 == 1)
            return Race.UNIT_WARRIOR_RUBBER;
        if (threat >= 3 && k % 6 == 5)
            return Race.UNIT_SLINGER;
        return k % 3 == 0 || threat >= 5 && k % 2 == 0 ? Race.UNIT_WARRIOR_IRON : Race.UNIT_WARRIOR_ROCK;
    }

    /**
     * The raiders' camp at work: once it has an armory, a few warriors come out of it every while and, with whoever of
     * theirs stands idle, go for the tribe's buildings; its quarters keep a few peons building (towers too).
     */
    private void campWork(@NonNull Player target, @NonNull Player raider) {
        LandBuilding armory = null, quarters = null;
        for (Selectable<?> s : raider.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.isComplete()) {
                int id = b.getTemplate().getTemplateID();
                if (id == Race.BUILDING_ARMORY && armory == null)
                    armory = b;
                else if (id == Race.BUILDING_QUARTERS && quarters == null)
                    quarters = b;
            }
        if (armory == null && quarters == null)
            return;
        Race race = raider.getRace();
        int threat = raids_sent + raid_strength + saga().claims() / 3;
        List<Unit> out = new ArrayList<>();
        if (armory != null) {
            int n = Math.min(10, 2 + raids_sent / 2 + raid_strength / 2 + saga().claims() / 4);
            for (int k = 0; k < n; k++) {
                float a = k * 2.1f;
                out.add(new Unit(raider, armory.getPositionX() + 4f * (float) StrictMath.cos(a),
                        armory.getPositionY() + 4f * (float) StrictMath.sin(a), null,
                        race.getUnitTemplate(raidWarrior(k + camp_rounds, threat))));
            }
        }
        int peons = 0;
        Unit any_peon = null;
        for (Selectable<?> s : raider.getUnits().getSet())
            if (s instanceof Unit u && !u.isDead()) {
                if (u.getTemplate() == race.getUnitTemplate(Race.UNIT_PEON)) {
                    peons++;
                    any_peon = u;
                } else if (u.isWarrior() && !u.isMounted()
                        && u.getCurrentController() instanceof com.oddlabs.tt.model.behaviour.IdleController)
                    out.add(u);
            }
        if (quarters != null && peons < 6) {
            Unit p = new Unit(raider, quarters.getPositionX() + 3f, quarters.getPositionY() + 3f, null,
                    race.getUnitTemplate(Race.UNIT_PEON));
            List<Unit> crew = new ArrayList<>();
            crew.add(p);
            if (camp_rounds % 2 == 1) // every other round a tower goes up by the camp
                tower(raider, p);
            else
                camp(raider, crew);
        } else if (any_peon != null && camp_rounds % 3 == 2)
            tower(raider, any_peon);
        camp_rounds++;
        march(target, raider, out);
    }

    private static void tower(@NonNull Player raider, @NonNull Unit peon) {
        var filter = new com.oddlabs.tt.player.BuildingSiteScanFilter(raider.getWorld().getUnitGrid(),
                raider.getRace().getBuildingTemplate(Race.BUILDING_TOWER), 20, true);
        raider.getWorld().getUnitGrid().scan(filter, peon.getGridX(), peon.getGridY());
        var sites = filter.getResult();
        if (!sites.isEmpty())
            raider.placeBuilding(Selectable.newArray(peon), Race.BUILDING_TOWER, sites.getFirst().getGridX(),
                    sites.getFirst().getGridY(), false);
    }

    /** Raiders ashore march on the tribe's nearest building. */
    private static void march(@NonNull Player me, @NonNull Player raider, @NonNull List<@NonNull Unit> units) {
        List<Selectable<?>> warriors = new ArrayList<>();
        for (Unit u : units)
            if (!u.isDead() && u.getTemplate() != raider.getRace().getUnitTemplate(Race.UNIT_PEON))
                warriors.add(u);
        if (warriors.isEmpty())
            return;
        Unit lead = (Unit) warriors.getFirst();
        LandBuilding target = null;
        float best = Float.MAX_VALUE;
        for (Selectable<?> s : me.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead()) {
                float dx = b.getPositionX() - lead.getPositionX(), dy = b.getPositionY() - lead.getPositionY();
                if (dx * dx + dy * dy < best) {
                    best = dx * dx + dy * dy;
                    target = b;
                }
            }
        int tx = UnitGrid.toGridCoordinate(target != null ? target.getPositionX() : me.getStartX());
        int ty = UnitGrid.toGridCoordinate(target != null ? target.getPositionY() : me.getStartY());
        raider.setLandscapeTarget(warriors.toArray(new Selectable<?>[0]), tx, ty, com.oddlabs.tt.model.Action.ATTACK,
                true);
    }

    /** The raiders' peons set up a camp where they landed: quarters, then an armory (their AI takes it from there). */
    private static void camp(@NonNull Player raider, @NonNull List<@NonNull Unit> units) {
        List<Selectable<?>> peons = new ArrayList<>();
        for (Unit u : units)
            if (!u.isDead() && u.getTemplate() == raider.getRace().getUnitTemplate(Race.UNIT_PEON))
                peons.add(u);
        if (peons.isEmpty())
            return;
        Unit p = (Unit) peons.getFirst();
        Selectable<?>[] sel = peons.toArray(new Selectable<?>[0]);
        boolean first = true;
        for (int type : new int[]{Race.BUILDING_QUARTERS, Race.BUILDING_ARMORY}) {
            var filter = new com.oddlabs.tt.player.BuildingSiteScanFilter(raider.getWorld().getUnitGrid(),
                    raider.getRace().getBuildingTemplate(type), 30, true);
            raider.getWorld().getUnitGrid().scan(filter, p.getGridX(), p.getGridY());
            var sites = filter.getResult();
            if (sites.isEmpty())
                continue;
            raider.placeBuilding(sel, type, sites.getFirst().getGridX(), sites.getFirst().getGridY(), !first);
            first = false;
        }
    }

    /** The raiders' ships put their bands ashore once they lie still by the beach. */
    private void landRaiders(@NonNull Player me, @Nullable Player raider) {
        if (raider == null)
            return;
        for (int i = raid_fleet.size() - 1; i >= 0; i--) {
            Ship ship = raid_fleet.get(i);
            if (ship.isDead() || ship.getShipHR() == null) {
                raid_fleet.remove(i);
                raid_from.remove(i);
                continue;
            }
            float dx = ship.getPositionX() - raid_from.get(i)[0], dy = ship.getPositionY() - raid_from.get(i)[1];
            if (ship.isMoving() || dx * dx + dy * dy < 100f || ship.getEntrance() == ship)
                continue;
            List<Unit> crew = new ArrayList<>(ship.getShipHR().crew());
            for (Unit u : crew)
                if (!u.isDead())
                    ship.getShipHR().disembark(u);
            raid_fleet.remove(i);
            raid_from.remove(i);
            march(me, raider, crew);
            camp(raider, crew);
            if (mode == HOLD)
                addModalForm(new InGameCampaignDialogForm(getViewer(), getHeader(), i18n("raid_landed"),
                        face(SagaCampaign.FACE_WARRIOR), Origin.AT_START));
        }
    }

    /**
     * The island's own chief defends it (the player chose so on the sea chart): idle warriors go for raiders near
     * the tribe's buildings, empty towers are manned.
     */
    private void guard(@NonNull Player me, @Nullable Player raider) {
        if (raider == null || elapsed < next_guard)
            return;
        next_guard = elapsed + 3f;
        List<Selectable<?>> idle = new ArrayList<>();
        for (Selectable<?> s : me.getUnits().getSet())
            if (s instanceof Unit u && !u.isDead() && u.isWarrior() && !u.isMounted()
                    && u.getCurrentController() instanceof com.oddlabs.tt.model.behaviour.IdleController)
                idle.add(u);
        if (idle.isEmpty())
            return;
        for (Selectable<?> s : me.getUnits().getSet()) // man the empty towers
            if (s instanceof LandBuilding b && !b.isDead() && b.isComplete() && !idle.isEmpty()
                    && b.getUnitContainer() instanceof com.oddlabs.tt.model.MountUnitContainer m
                    && m.getUnit() == null) {
                        me.setTarget(Selectable.newArray(idle.removeLast()), b, com.oddlabs.tt.model.Action.DEFAULT,
                                false);
                    }
        Selectable<?> foe = null;
        float best = 45f * 45f;
        for (Selectable<?> s : raider.getUnits().getSet())
            if (s instanceof Unit u && !u.isDead())
                for (Selectable<?> o : me.getUnits().getSet())
                    if (o instanceof LandBuilding b && !b.isDead()) {
                        float dx = u.getPositionX() - b.getPositionX(), dy = u.getPositionY() - b.getPositionY();
                        if (dx * dx + dy * dy < best) {
                            best = dx * dx + dy * dy;
                            foe = u;
                        }
                    }
        if (foe != null && !idle.isEmpty())
            me.setLandscapeTarget(idle.toArray(new Selectable<?>[0]), foe.getGridX(), foe.getGridY(),
                    com.oddlabs.tt.model.Action.ATTACK, true);
    }

    /** The war band that helped the allies sails home: the survivors back, the rest of what sailed is lost. */
    private void returnHome(@NonNull Player me) {
        CampaignState state = getCampaign().getState();
        int[] home_units = state.getSagaUnits();
        for (int u = 0; u < home_units.length && u < expedition.length; u++)
            home_units[u] = Math.max(0, home_units[u] - expedition[u]);
        int[] back = census(me);
        int room = saga().homeCap() - sum(home_units);
        for (int u = 0; u < back.length && room > 0; u++) {
            int k = Math.min(room, Math.min(back[u], u < expedition.length ? expedition[u] + 50 : back[u]));
            home_units[u] += k;
            room -= k;
        }
        int[] home_stock = state.getSagaStock();
        for (int i = 0; i < home_stock.length; i++)
            home_stock[i] = Math.max(0, home_stock[i] - expedition[CampaignState.SAGA_UNITS + i]);
        state.clearSagaExpedition();
    }

    /**
     * Every building on the island is gone: it is lost to the raiders and has to be won back. Whoever is still alive
     * gets home if the tribe has a ship here.
     */
    private void islandLost(@NonNull Player me) {
        settled = true;
        finished = true;
        CampaignState state = getCampaign().getState();
        boolean ship = false;
        for (Selectable<?> s : me.getUnits().getSet())
            if (s instanceof Ship sh && !sh.isDead())
                ship = true;
        int[] survivors = ship ? capped(census(me), 16) : new int[CampaignState.SAGA_UNITS];
        int[] home_units = base_home_units.clone();
        for (int u = 0; u < home_units.length && u < expedition.length; u++)
            home_units[u] = Math.max(0, home_units[u] - expedition[u]);
        state.setIsleUnits(saga().home(), home_units);
        saga().loseIsland(mission.index, 0f);
        int[] home_now = state.getSagaUnits();
        int room = saga().homeCap() - sum(home_now);
        int fled = 0;
        for (int u = 0; u < survivors.length && room > 0; u++) {
            int k = Math.min(room, survivors[u]);
            home_now[u] += k;
            room -= k;
            fled += k;
        }
        state.clearSagaExpedition();
        state.setSagaRaid(null);
        getCampaign().defeated(getViewer(), i18n(ship && fled > 0 ? "isle_lost_fled" : "isle_lost",
                saga().islandName(mission.index), fled));
    }

    private com.oddlabs.tt.gui.@NonNull IconQuad face(int which) {
        return getCampaign().getIcons().getFaces()[which];
    }

    private final class Watch implements Animated {
        private final com.oddlabs.tt.gui.@NonNull ObjectiveBanner status;
        private float next;
        private @NonNull String shown = "";

        Watch(com.oddlabs.tt.gui.@NonNull ObjectiveBanner status) {
            this.status = status;
        }

        @Override
        public void animate(float t) {
            elapsed += t;
            if (finished || elapsed < next)
                return;
            next = elapsed + .5f;
            World world = getViewer().getWorld();
            Player me = getViewer().getLocalPlayer();
            land(me);
            if (shipment != null && elapsed >= shipment_at && me.getArmory() != null) {
                deposit(me, shipment); // (what the armories can't hold is lost)
                shipment = null;
                addModalForm(new InGameCampaignDialogForm(getViewer(), getHeader(), i18n("shipment_arrived"),
                        face(SagaCampaign.FACE_ADVISOR), Origin.AT_START));
            }
            if (pending != null && me.getArmory() != null && me.getArmory().isComplete()) {
                deposit(me, pending); // (what the armory has no room for is lost)
                pending = null;
                if (!supplies_told) {
                    supplies_told = true;
                    boolean any = false;
                    for (int i = 0; i < CampaignState.SAGA_STOCKS; i++)
                        any |= expedition.length > CampaignState.SAGA_UNITS + i
                                && expedition[CampaignState.SAGA_UNITS + i] > 0;
                    if (any || mission.stock > 0)
                        addModalForm(new InGameCampaignDialogForm(getViewer(), getHeader(), i18n("supplies_landed"),
                                face(SagaCampaign.FACE_ADVISOR), Origin.AT_START));
                }
            }
            if (!settled && mode != VISIT) { // allies call in help from their islands
                landReinforcements(me);
                allyReinforce(me);
            }
            if (home || mode == HELP || mode == VISIT) {
                holding(world, me);
                return;
            }
            if (mode == MISSION && !settled)
                reinforce(me);
            for (int i = 0; i < done.length; i++) {
                if (!done[i] && taskDone(me, mission.tasks.get(i))) {
                    done[i] = true;
                    boolean all = allTasksDone();
                    if (all && mission.goal != SagaMission.Goal.TASKS)
                        addModalForm(new InGameCampaignDialogForm(getViewer(), getHeader(),
                                i18n(key("ready")), face(mission.speaker), Origin.AT_START));
                }
            }
            int verdict = verdict(world, me);
            String text = statusText(world, me);
            if (!text.equals(shown)) {
                shown = text;
                status.setText(text);
            }
            if (verdict > 0 && allTasksDone()) {
                finished = true;
                addModalForm(new InGameCampaignDialogForm(getViewer(), getHeader(), outro(), face(winFace()),
                        Origin.AT_END, () -> {
                            this.prize();
                        }));
            } else if (verdict < 0) {
                finished = true;
                getCampaign().defeated(getViewer(), i18n("lost_" + mission.goal.name().toLowerCase()));
            }
        }

        /** A stay on a claimed island, or its defence: raids, the island lost or the raid beaten, autosaves. */
        private void holding(@NonNull World world, @NonNull Player me) {
            if (settled)
                return;
            Player raider = raider(world, me);
            Player target = defended != null ? defended : me;
            landRaiders(target, raider);
            if (raids && raider != null && raids_sent > 0 && elapsed >= next_camp_work) { // their camp fights too
                next_camp_work = elapsed + Math.max(35f, 75f - 4f * saga().claims());
                campWork(target, raider);
            }
            if (defense == SagaCampaign.DEFEND_AUTO || defense == SagaCampaign.DEFEND_ALLY)
                guard(me, raider);
            if (mission.index == saga().home() && mode == HOLD) {
                List<String> ready = establish(me);
                if (!ready.isEmpty() && elapsed >= next_establish_note) {
                    next_establish_note = elapsed + 20f;
                    addModalForm(new InGameCampaignDialogForm(getViewer(), getHeader(),
                            i18n("established", String.join(", ", ready), unestablished(getCampaign().getState())),
                            face(SagaCampaign.FACE_ADVISOR), Origin.AT_START));
                }
            }
            int alive = raider == null ? 0 : raider.getUnitCountContainer().getNumSupplies();
            int camp = raider == null ? 0 : buildingsOf(raider);
            // the raid is beaten only when every raider and every hut of their camp is gone (and no ship is still coming)
            boolean beaten = raider == null || alive == 0 && camp == 0 && raid_fleet.isEmpty()
                    && !raider.hasActiveChieftain();
            int waves = mode == DEFEND || mode == HELP ? 3 : Integer.MAX_VALUE;
            if (raids && raider != null && elapsed >= next_raid && raids_sent < waves) {
                if (raids_sent == 0 && mode == HOLD)
                    addModalForm(new InGameCampaignDialogForm(getViewer(), getHeader(), i18n("raid_coming"),
                            face(SagaCampaign.FACE_WARRIOR), Origin.AT_START));
                sendRaid(target, raider);
                raids_sent++;
                next_raid = elapsed + (mode == DEFEND || mode == HELP ? 70f // more often the more islands held
                        : Math.max(90f, 240f - 15f * saga().claims()) + world.getRandom().nextInt(60));
            }
            String text = mode == DEFEND || mode == HELP ? i18n("defend_status", Math.max(0, waves - raids_sent),
                    alive) + (camp > 0 ? " " + i18n("raid_camp", camp) : "") : i18n("home_status", sum(census(me)),
                            population()) + (raids && raids_sent > 0 && alive > 0 ? " " + i18n("raiders_here",
                                    alive) : "") + (raids && raids_sent > 0 && camp > 0 ? " " + i18n("raid_camp",
                                            camp) : "");
            if (!text.equals(shown)) {
                shown = text;
                status.setText(text);
            }
            if (mode == HELP) { // the allies' island: lost with their last building, saved after the third wave
                if (raids_sent > 0 && !hasBuildings(target)) {
                    finished = true;
                    getCampaign().defeated(getViewer(), i18n("help_lost", saga().islandName(mission.index)));
                    return;
                }
                if (raids_sent >= waves && beaten) {
                    finished = true;
                    settled = true;
                    returnHome(me);
                    CampaignState st = getCampaign().getState();
                    st.setSagaRaid(null);
                    st.addFriendship(mission.index, 2);
                    for (int a : saga().getDefenders()) {
                        st.addFriendship(a, 1);
                    }
                    st.setIsleBuildings(mission.index + ALLY_BUILDINGS, allyBuildings(me));
                    keepPlaces(me, st);
                    st.addSagaVoyage();
                    getCampaign().leave(getViewer(), i18n("help_won", saga().islandName(mission.index)));
                }
                return;
            }
            if (raids_sent > 0 && !hasBuildings(me)) {
                islandLost(me);
                return;
            }
            if (mode == DEFEND && raids_sent >= waves && beaten) {
                settled = false;
                keepHolding();
                settled = true;
                finished = true;
                getCampaign().getState().setSagaRaid(null);
                getCampaign().getState().addSagaVoyage();
                getCampaign().leave(getViewer(), i18n("raid_repelled", saga().islandName(mission.index)));
                return;
            }
            if ((mode == HOLD || mode == VISIT) && elapsed >= next_autosave) { // (a stay is kept even if the game is quit)
                next_autosave = elapsed + 120f;
                keepHolding();
                getCampaign().save(getViewer().getGUIRoot());
            }
        }

        private int winFace() {
            return mission.index == SagaCampaign.FINAL_ISLAND ? SagaCampaign.FACE_ORACLE : SagaCampaign.FACE_CHIEF;
        }

        private void prize() {
            CampaignState state = getCampaign().getState();
            Player me = getViewer().getLocalPlayer();
            int island = mission.index;
            boolean founding = island == saga().home();
            settled = true;
            keepPlaces(me, state);
            for (int k : mission.unlocks)
                state.sagaUnlock(k);
            keepResearch(me, state);
            int[] home_units = state.getSagaUnits(), home_stock = state.getSagaStock();
            if (founding && state.getSagaVoyages() == 0)
                java.util.Arrays.fill(home_units, 0);
            for (int u = 0; u < home_units.length && u < expedition.length; u++)
                home_units[u] = Math.max(0, home_units[u] - expedition[u]); // (the survivors come back below)
            for (int i = 0; i < home_stock.length; i++)
                home_stock[i] = Math.max(0, home_stock[i] - expedition[CampaignState.SAGA_UNITS + i]);
            state.setIslandState(island, CampaignState.ISLAND_COMPLETED); // claimed
            int[] people = census(me);
            int[] stock = armoryStock(me);
            for (int i = 0; i < stock.length; i++)
                stock[i] += (pending != null ? pending[i] : 0);
            state.setIsleWeapons(island, armoryWeapons(me)); // (the weapons made here stay in its armories)
            if (founding) {
                state.setSagaBuildings(buildings(me, keptBuildings(me)));
                for (int i = 0; i < home_stock.length; i++)
                    home_stock[i] += stock[i];
            } else if (mission.befriends) {
                // won together with the tribe that lives here: the island is theirs to keep, everyone sails home
                state.setAllyIsle(island, true);
                // their camp is kept as it stands
                state.setIsleBuildings(island + ALLY_BUILDINGS, allyBuildings(me));
                state.addFriendship(island, 2);
                for (int i = 0; i < stock.length; i++)
                    home_stock[i] += stock[i] / 2;
            } else {
                // the island adds 15-30 to the tribe's population; a few stay behind to hold it
                state.setIsleCap(island, 15 + new java.util.Random(island * 131L + state.getSagaVoyages()).nextInt(16));
                int[] garrison = capped(people, Math.min(saga().isleCap(island) / 2, sum(people) / 3));
                for (int u = 0; u < people.length; u++)
                    people[u] -= garrison[u];
                List<LandBuilding> kept_buildings = keptBuildings(me);
                state.setIsleUnits(island, garrison);
                state.setIslePeople(island, places(me, kept_buildings, garrison));
                state.setIsleBuildings(island, buildings(me, kept_buildings));
                state.setIsleBuildings(island + ALLY_BUILDINGS, allyBuildings(me)); // what they built here stays
                int[] kept = new int[stock.length];
                for (int i = 0; i < stock.length; i++) {
                    kept[i] = stock[i] - stock[i] / 2;
                    home_stock[i] += stock[i] / 2;
                }
                state.setIsleStock(island, kept);
            }
            int room = saga().homeCap() - sum(home_units);
            for (int u = 0; u < people.length && room > 0; u++) {
                int k = Math.min(room, people[u]);
                home_units[u] += k;
                room -= k;
            }
            for (int i = 0; i < home_stock.length && i < mission.reward.length; i++)
                home_stock[i] += mission.reward[i];
            keepDepletion(state);
            if (mission.befriends)
                state.addSagaAlly();
            if (mission.joins && !state.isAllyIsle(JOINED + island)) {
                state.setAllyIsle(JOINED + island, true);
                state.addFriendship(JOINED + island, 1);
                state.addSagaAlly();
            }
            state.clearSagaExpedition();
            for (int i : mission.opens)
                state.setIslandState(i, CampaignState.ISLAND_AVAILABLE);
            for (int i : mission.half_opens) // (never back to half-open once it is open: a third path won used to shut it)
                if (state.getIslandState(i) != CampaignState.ISLAND_AVAILABLE)
                    state.setIslandState(i, CampaignState.ISLAND_SEMI_AVAILABLE);
            for (int i : mission.reveals)
                if (state.getIslandState(i) == CampaignState.ISLAND_HIDDEN)
                    state.setIslandState(i, CampaignState.ISLAND_AVAILABLE);
            saga().afterVoyage(island);
            getCampaign().victory(getViewer());
        }
    }

    private boolean allTasksDone() {
        for (boolean d : done)
            if (!d)
                return false;
        return true;
    }

    /** 1 won, -1 lost, 0 still going (the tasks aside). */
    private int verdict(@NonNull World world, @NonNull Player me) {
        GameModeRules rules = GameModeRegistry.get(world.getGameMode());
        switch (mission.goal) {
            case CONQUER -> {
                return conquered(world, me) ? 1 : 0;
            }
            case HOLD -> {
                int winner = rules instanceof KingOfTheHillModeRules k ? k.getWinningTeam() : rules instanceof KingOfTheIslandModeRules k ? k.getWinningTeam() : PlayerInfo.TEAM_NEUTRAL;
                if (winner == PlayerInfo.TEAM_NEUTRAL)
                    return conquered(world, me) ? 1 : 0; // (wiping them all out settles it too)
                return winner == me.getPlayerInfo().getTeam() ? 1 : -1;
            }
            case SURVIVE_WAVES -> {
                int wave = rules instanceof SurvivalModeRules s ? s.getWaveNumber() : 0;
                return wave >= mission.goal_amount ? 1 : 0;
            }
            case FLAGS -> {
                int winner = rules instanceof CaptureTheFlagModeRules c ? c.getWinningTeam() : PlayerInfo.TEAM_NEUTRAL;
                if (winner == PlayerInfo.TEAM_NEUTRAL)
                    return conquered(world, me) ? 1 : 0;
                return winner == me.getPlayerInfo().getTeam() ? 1 : -1;
            }
            case SURVIVE_TIME -> {
                return elapsed >= mission.goal_amount ? 1 : 0;
            }
            case REGICIDE -> {
                if (!me.hasActiveChieftain())
                    return -1;
                for (Player p : world.getPlayers())
                    if (rival(world, me, p) && p.hasActiveChieftain())
                        return 0;
                return 1;
            }
            default -> {
                return 1;
            }
        }
    }

    /** Every rival tribe wiped out. */
    private static boolean conquered(@NonNull World world, @NonNull Player me) {
        for (Player p : world.getPlayers())
            if (rival(world, me, p) && standing(p))
                return false;
        return true;
    }

    /** An enemy tribe that counts for the goal (the dead of a Zombies island never do). */
    private static boolean rival(@NonNull World world, @NonNull Player me, @NonNull Player p) {
        return me.isEnemy(p) && p.getPlayerInfo().getTeam() != World.ZOMBIE_TEAM;
    }

    private boolean taskDone(@NonNull Player me, SagaMission.@NonNull Task task) {
        Race race = me.getRace();
        switch (task.kind()) {
            case BUILD -> {
                for (Selectable<?> s : me.getUnits().getSet())
                    if (s instanceof LandBuilding b && !b.isDead() && b.isComplete()
                            && b.getTemplate() == race.getBuildingTemplate(task.what()))
                        return true;
                return false;
            }
            case RESEARCH -> {
                return me.getUpgradeLevel(task.what()) >= task.count();
            }
            case TRAIN -> {
                int n = 0;
                UnitTemplate t = race.getUnitTemplate(task.what());
                for (Selectable<?> s : me.getUnits().getSet())
                    if (s instanceof Unit u && !u.isDead() && u.getTemplate() == t)
                        n++;
                return n >= task.count();
            }
            case GOD_KILLS -> {
                for (Selectable<?> s : me.getUnits().getSet())
                    if (s instanceof Unit u && !u.isDead() && u.getGodKind() != GodPowers.NONE
                            && u.getGodKills() >= task.count())
                        return true;
                return false;
            }
            case GOLD, CRYSTAL -> {
                Class<?> type = ExtendedResources.STORES[task.kind() == SagaMission.TaskKind.GOLD ? ExtendedResources.GOLD : ExtendedResources.CRYSTAL];
                int n = 0;
                for (Selectable<?> s : me.getUnits().getSet())
                    if (s instanceof Building b && !b.isDead() && b.getSupplyContainer(type) != null
                            && b.getTemplate() == race.getBuildingTemplate(Race.BUILDING_ARMORY))
                        n += b.getSupplyContainer(type).getNumSupplies();
                return n >= task.count();
            }
            default -> {
                return false;
            }
        }
    }

    private @NonNull String statusText(@NonNull World world, @NonNull Player me) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < done.length; i++)
            if (!done[i]) {
                sb.append(i18n(key("task" + i)));
                break; // one thing at a time
            }
        if (sb.isEmpty()) {
            switch (mission.goal) {
                case SURVIVE_TIME -> {
                    int left = Math.max(0, (int) (mission.goal_amount - elapsed));
                    sb.append(i18n("hold_out", left / 60, (left % 60 < 10 ? "0" : "") + left % 60));
                }
                case SURVIVE_WAVES -> {
                    GameModeRules rules = GameModeRegistry.get(world.getGameMode());
                    int wave = rules instanceof SurvivalModeRules s ? s.getWaveNumber() : 0;
                    sb.append(i18n("waves", Math.min(wave, mission.goal_amount), mission.goal_amount));
                }
                case CONQUER -> {
                    int left = 0;
                    for (Player p : world.getPlayers())
                        if (rival(world, me, p) && standing(p))
                            left++;
                    sb.append(i18n("tribes_left", left));
                }
                default -> sb.append(i18n(key("goal")));
            }
        }
        return sb.toString();
    }

    /** The island's own name (its mission's title), whoever holds it. */
    @NonNull
    String missionHeader() {
        return i18n(key("header"));
    }

    @Override
    protected @NonNull CharSequence getHeader() {
        if (home)
            return holdingHeader(saga(), mission.index);
        return i18n(key("header"));
    }

    @Override
    protected @NonNull CharSequence getDescription() {
        return i18n(key("description"));
    }

    @Override
    protected @NonNull CharSequence getCurrentObjective() {
        if (mode == DEFEND)
            return i18n("defend_objective", saga().islandName(mission.index));
        if (mode == HELP)
            return i18n("help_objective", saga().islandName(mission.index));
        if (mode == VISIT)
            return i18n("visit_objective", saga().islandName(mission.index), VISIT_GARRISON);
        if (home)
            return i18n("home_objective", population());
        StringBuilder sb = new StringBuilder(i18n(key("objective")));
        for (int i = 0; i < done.length; i++)
            sb.append('\n').append(done[i] ? "[x] " : "[ ] ").append(i18n(key("task" + i)));
        return sb.toString();
    }
}
