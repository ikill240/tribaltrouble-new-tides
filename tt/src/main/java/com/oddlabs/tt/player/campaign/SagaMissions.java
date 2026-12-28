package com.oddlabs.tt.player.campaign;

import com.oddlabs.matchmaking.GameMode;
import com.oddlabs.tt.model.ElementalTribe;
import com.oddlabs.tt.model.Race;
import com.oddlabs.tt.model.RacesResources;
import com.oddlabs.tt.model.ResearchContainer;
import com.oddlabs.tt.model.Unlocks;
import com.oddlabs.tt.procedural.Landscape;
import org.jspecify.annotations.NonNull;

import static com.oddlabs.tt.player.campaign.SagaCampaign.FACE_ADVISOR;
import static com.oddlabs.tt.player.campaign.SagaCampaign.FACE_CHIEF;
import static com.oddlabs.tt.player.campaign.SagaCampaign.FACE_KIN;
import static com.oddlabs.tt.player.campaign.SagaCampaign.FACE_ORACLE;
import static com.oddlabs.tt.player.campaign.SagaCampaign.FACE_RIVAL;
import static com.oddlabs.tt.player.campaign.SagaCampaign.FACE_WARRIOR;
import static com.oddlabs.tt.player.campaign.SagaMission.Goal;
import static com.oddlabs.tt.player.campaign.SagaMission.TaskKind;

/**
 * "The Rising Tide": the home island and twenty islands on the campaign's own sea chart (gen_saga_chart.py lays out the
 * same routes). The tribe starts with what the original story ends with and learns everything New Tides adds island by
 * island; most islands are reached by ship and the expedition must find a landing.
 * <pre>
 * Act I 0 Landfall (becomes Home) -> 1 Driftwood Shallows, 2 Gullwing Rocks -> 3 Hill of Bones
 * Act II 3 -> three paths: 4 Storm Season -> 7 Banner Raiders | 5 Hollow Bay -> 8 Shipwrights | 6 Smith's Fire -> 9
 * Crystal Caves; any two of 7, 8, 9 open 10
 * Act III 10 Night of the Dead -> 11 Crown Feud | 12 Wild Magic -> 14 Isle of Kings -> 17 Ash and Ember -> 18 The
 * Drowned Fleet -> 19 Gates of the Deep -> 20 The Drowned King
 * Chapter 2 (the far sea): 29 Far Landing -> 30 Shield Wall | 31 Glass Fjord -> 32 The Long Night -> 33 Howling Pass |
 * 15 Diamond Mines -> 34 Cutters' Isle | 13 The Spirit Walks -> 35 Frost Giants' Hold -> 16 Wrath of the Gods
 * -> 36 Storm Crown -> 37 The Sundering (hidden: 38 Whale Road, 39 Frozen Hoard)
 * Chapter 3 (the Elemental Rift, beside the other tribe): 40 The Rift Opens -> 41 Ashfall | 42 Glass Desert -> 43
 * Mirewood -> 44 Storm Eye | 45 Ember Tide -> 46 Heart of Fire -> 48 The Elemental Throne -> 49 The Last Tide
 * (hidden: 47 Obsidian Hoard)
 * </pre>
 * What an island teaches runs from the weakest things to the strongest over the three chapters, and is only learned
 * once the island is won (the story may lend something for the island itself, see {@link SagaMission#uses}).
 * Rival strength 1..5 = Easy, Normal, Hard, Expert, Gauntlet on a Normal campaign (one step down on Easy, up on Hard).
 */
final class SagaMissions {
    static final int COUNT = 56; // six more islands on the far sea (50-55)
    /** The first hidden island (21-26 are found from the islands next to them). */
    static final int FIRST_HIDDEN = 21;
    /** The islands hidden at the start (found from the islands next to them). */
    static final int @NonNull [] HIDDEN = {21, 22, 23, 24, 25, 26, 27, 28, 38, 39, 47};
    /** The first island of each chapter (opened when the chapter before it is finished). */
    static final int @NonNull [] CHAPTER_START = {0, 29, 40};
    /** The last island of each chapter (winning it finishes the chapter). */
    static final int @NonNull [] CHAPTER_END = {20, 37, 49};
    static final int HOME = 0;
    private static final Landscape.TerrainType GREEN = Landscape.TerrainType.NATIVE;
    private static final Landscape.TerrainType SNOW = Landscape.TerrainType.VIKING;

    private SagaMissions() {
    }

    /**
     * The land of a chapter for the tribe: the Vikings sail the tropical sea first and the northern one second, the
     * Natives the other way round; the third chapter is the Elemental Rift.
     */
    static Landscape.@NonNull TerrainType terrain(int chapter, boolean natives) {
        if (chapter >= 2)
            return Landscape.TerrainType.ELEMENTAL;
        return (chapter == 0) != natives ? GREEN : SNOW;
    }

    private static int u(int unit) {
        return Unlocks.unit(unit);
    }

    private static int b(int building) {
        return Unlocks.building(building);
    }

    private static int r(int upgrade) {
        return Unlocks.upgrade(upgrade);
    }

    static @NonNull SagaMission @NonNull [] all() {
        SagaMission[] m = new SagaMission[COUNT];
        // ------------------------------------------------------------------ Act I: the Broken Shore
        m[0] = new SagaMission(0).land(256, GREEN, .8f, 1f, 1f).start(8, 2, 0, 0, false, 0).goal(Goal.CONQUER, 0).rival(
                true, 1, 1, true, 0, 4, 2, 0, 0).reward(40, 20, 10, 5, 0, 0, 0, 0).opens(1, 2).faces(FACE_ADVISOR,
                        FACE_RIVAL);
        m[1] = new SagaMission(1).land(512, GREEN, 1f, 1f, 1f).start(8, 2, 2, 0, false, 30).goal(Goal.CONQUER, 0).rival(
                false, 1, 2, true, 1, 6, 2, 2, 0).task(TaskKind.BUILD, Race.BUILDING_PALISADE, 1).task(TaskKind.BUILD,
                        Race.BUILDING_SHRINE, 1).uses(b(Race.BUILDING_PALISADE), b(Race.BUILDING_SHRINE)).unlocks(b(
                                Race.BUILDING_PALISADE), b(Race.BUILDING_SHRINE), r(ResearchContainer.WALLS), r(
                                        ResearchContainer.ARMOR)).reward(40, 30, 10, 5, 5, 0, 0, 0).opens(3).reveals(
                                                22).faces(FACE_WARRIOR, FACE_KIN);
        m[2] = new SagaMission(2).land(512, SNOW, 1.2f, 0.8f, 1.5f).start(10, 2, 2, 0, false,
                30).goal(SagaMission.Goal.CONQUER, 0).rival(true, 1, 2, true, 1, 6, 2, 2,
                        0).task(SagaMission.TaskKind.GOLD, 0, 30).unlocks(u(Race.UNIT_SLINGER), u(Race.UNIT_SCOUT),
                                u(Race.UNIT_MELEE_LIGHT), r(ResearchContainer.SPEED), r(
                                        ResearchContainer.TOOLS)).reward(30, 30, 20, 5,
                                                20, 5, 5, 5).opens(3).faces(SagaCampaign.FACE_ADVISOR,
                                                        SagaCampaign.FACE_RIVAL).joins();
        m[3] = new SagaMission(3).land(512, GREEN, 1.4f, .9f, 1f).rules(GameMode.KING_OF_THE_HILL, false).start(10, 3,
                3, 0, false, 30).goal(Goal.HOLD, 0).rival(false, 1, 2, true, 0, 8, 2, 2, 0).rival(true, 2, 2, true, 0,
                        8, 2, 2, 0).unlocks(r(ResearchContainer.GROWTH), r(ResearchContainer.STURDY), r(
                                ResearchContainer.BASKETS),
                                r(ResearchContainer.BLESSING), r(ResearchContainer.BUILDINGS), Unlocks.TIERS).reward(50,
                                        40, 20, 10, 10, 0, 0, 0).opens(4, 5, 6).reveals(22).faces(FACE_CHIEF, FACE_KIN);
        // ------------------------------------------------------------------ Act II: three paths
        m[4] = new SagaMission(4).land(512, SNOW, 1f, 1f, 1f).rules(GameMode.SURVIVAL, true).onLand().start(12, 4, 4, 0,
                true, 40).goal(Goal.SURVIVE_WAVES, 6).rival(true, 1, 2, true, 1, 8, 0, 2, 0).unlocks(u(
                        Race.UNIT_MELEE_HEAVY), r(ResearchContainer.RANGE), r(ResearchContainer.TOWER_RANGE),
                        r(ResearchContainer.TOWER_ARMOR), r(ResearchContainer.VOLLEY)).reward(40, 30, 30, 10, 10, 10,
                                10, 10).opens(7).reveals(23).faces(FACE_ORACLE, FACE_RIVAL);
        m[5] = new SagaMission(5).land(512, GREEN, .9f, 1f, 1.3f).start(12, 2, 2, 0, false, 40).goal(Goal.CONQUER,
                0).task(TaskKind.BUILD, Race.BUILDING_MARKET, 1).task(TaskKind.GOLD, 0, 120).ally(2, 8).rival(true, 1,
                        3, true, 2, 10, 3, 3, 0).unlocks(b(Race.BUILDING_MARKET), Unlocks.RARE, r(
                                ResearchContainer.PROSPECTING), r(ResearchContainer.LORE)).reward(30, 30, 30, 10, 60,
                                        10, 10, 10).opens(8).reveals(23).befriends().faces(FACE_ADVISOR, FACE_RIVAL);
        m[6] = new SagaMission(6).land(512, GREEN, 1f, 1f, 1.2f).start(10, 2, 2, 0, false, 40).goal(Goal.CONQUER,
                0).task(TaskKind.BUILD, Race.BUILDING_FORGE, 1).task(TaskKind.RESEARCH, ResearchContainer.CRYSTAL_CRAFT,
                        1).rival(false, 1, 2, true, 1, 8, 2, 2, 0).unlocks(u(Race.UNIT_CHAMPION), r(
                                ResearchContainer.SMITHING), r(ResearchContainer.DRILL), r(ResearchContainer.STAKES),
                                b(Race.BUILDING_FORGE), r(ResearchContainer.CRYSTAL_CRAFT), r(
                                        ResearchContainer.ROCK_EDGE),
                                r(ResearchContainer.IRON_TEMPER), r(ResearchContainer.CHICKEN_BOUNCE)).reward(40, 30,
                                        30, 10, 10, 20, 0, 10).opens(9).faces(FACE_WARRIOR, FACE_KIN);
        m[7] = new SagaMission(7).land(512, GREEN, 1.1f, 1f, 1f).rules(GameMode.CAPTURE_THE_FLAG, false).start(12, 4, 4,
                2, false, 40).goal(SagaMission.Goal.FLAGS, 0).rival(true, 1, 3, true, 1, 10, 3, 3,
                        0).unlocks(Unlocks.spell(2), r(ResearchContainer.VIGOR)).reward(40, 40, 20, 10, 20, 10, 10,
                                10).halfOpens(10).reveals(21).faces(SagaCampaign.FACE_WARRIOR,
                                        SagaCampaign.FACE_RIVAL).joins();
        m[8] = new SagaMission(8).land(1024, GREEN, 0.6f, 0.8f, 1f).archipelago().start(12, 2, 4, 0, false,
                40).goal(SagaMission.Goal.CONQUER, 0).task(SagaMission.TaskKind.BUILD, Race.BUILDING_DOCK,
                        1).task(SagaMission.TaskKind.RESEARCH, ResearchContainer.SHIP_OARS, 1).rival(false, 1, 3, true,
                                2, 10,
                                2, 4, 0).rival(true, 1, 2, true, 1, 8, 2, 2, 0).unlocks(b(Race.BUILDING_DOCK),
                                        r(ResearchContainer.SHIP_OARS), r(ResearchContainer.SHIP_HULL), r(
                                                ResearchContainer.FLEET),
                                        r(ResearchContainer.CARGO)).reward(60, 30, 30, 10, 20, 10, 10,
                                                10).halfOpens(10).reveals(21).faces(SagaCampaign.FACE_WARRIOR,
                                                        SagaCampaign.FACE_KIN).joins();
        m[9] = new SagaMission(9).land(512, SNOW, 1.2f, .7f, 1.6f).start(12, 0, 3, 0, false, 40).goal(Goal.TASKS,
                0).task(TaskKind.BUILD, Race.BUILDING_FORGE, 1).task(TaskKind.CRYSTAL, 0, 25).task(TaskKind.TRAIN,
                        Race.UNIT_CRYSTAL, 4).rival(true, 1, 2, true, 2, 8, 2, 2, 0).unlocks(u(
                                Race.UNIT_CRYSTAL)).reward(30, 30, 30, 10, 20, 30, 10, 10).halfOpens(10).faces(
                                        FACE_ADVISOR, FACE_RIVAL);
        // ------------------------------------------------------------------ Act III: the Drowned Court
        m[10] = new SagaMission(10).land(512, SNOW, 1f, 1.2f, 1f).rules(GameMode.ZOMBIES, false).start(14, 4, 4, 2,
                false, 40).goal(Goal.SURVIVE_TIME, 600).rival(true, 1, 2, true, 1, 8, 2, 2, 0).unlocks(b(
                        Race.BUILDING_HALL), r(ResearchContainer.RACE_1), r(ResearchContainer.RACE_2), Unlocks.spell(
                                3)).reward(40, 40, 40, 10, 20, 10, 20, 10).opens(11, 12).reveals(24).faces(FACE_ORACLE,
                                        FACE_RIVAL);
        m[11] = new SagaMission(11).land(512, GREEN, 1.1f, 1f, 1f).rules(GameMode.REGICIDE, false).start(12, 4, 4, 2,
                false, 40).goal(Goal.REGICIDE, 0).rival(false, 1, 3, true, 1, 10, 3, 3, 0).rival(true, 2, 3, true, 1,
                        10, 3, 3, 0).unlocks(u(Race.UNIT_UNIQUE_1), r(ResearchContainer.FOCUS)).reward(40, 40, 40, 10,
                                30, 10, 10, 10).opens(14).faces(FACE_CHIEF, FACE_KIN);
        m[12] = new SagaMission(12).land(512, GREEN, 1f, 1f, 1f).rules(GameMode.MAGIC_RAMPAGE, false).start(12, 4, 4, 2,
                false, 40).goal(Goal.CONQUER, 0).rival(true, 1, 3, true, 1, 10, 3, 3, 0).unlocks(u(Race.UNIT_SHAMAN), u(
                        Race.UNIT_UNIQUE_2), u(Race.UNIT_SPINNER)).reward(40, 40, 40, 10, 30, 20, 10, 10).opens(
                                14).reveals(24, 25).faces(FACE_ORACLE, FACE_RIVAL);
        m[13] = new SagaMission(13).land(512, GREEN, 1f, 1f, 1.2f).start(14, 4, 4, 2, false, 60).goal(Goal.CONQUER,
                0).task(TaskKind.BUILD, Race.BUILDING_FORGE, 1).task(TaskKind.RESEARCH, ResearchContainer.DIAMOND_CRAFT,
                        1).task(TaskKind.TRAIN, Race.UNIT_MINOR_GOD, 1).task(TaskKind.GOD_KILLS, 0, 8).rival(true, 1, 3,
                                true, 2, 12, 4, 4, 0).unlocks(u(Race.UNIT_MINOR_GOD)).reward(40, 40, 40, 10, 30, 20, 10,
                                        10).opens(35).chapter(1).faces(FACE_ORACLE, FACE_RIVAL);
        m[14] = new SagaMission(14).land(1024, GREEN, 1.2f, 1f, 1f).rules(GameMode.KING_OF_THE_ISLAND, false).start(14,
                4, 4, 4, false, 60).goal(SagaMission.Goal.HOLD, 0).rival(false, 1, 3, true, 1, 10, 3, 3, 0).rival(true,
                        2, 3, true, 1, 10, 3, 3, 0).rival(true, 3, 3, true, 1, 12, 3, 3, 0).unlocks(b(
                                Race.BUILDING_TOTEM),
                                r(ResearchContainer.RUNE_REACH), r(ResearchContainer.RUNE_MIGHT),
                                r(ResearchContainer.RUNE_WARD)).reward(50, 50, 40, 20, 40, 20, 10,
                                        10).opens(17).reveals(28).faces(SagaCampaign.FACE_CHIEF,
                                                SagaCampaign.FACE_KIN).joins();
        m[15] = new SagaMission(15).land(512, SNOW, 1.3f, .8f, 1.5f).start(14, 4, 6, 2, false, 60).goal(Goal.CONQUER,
                0).task(TaskKind.BUILD, Race.BUILDING_FORGE, 1).task(TaskKind.TRAIN, Race.UNIT_DIAMOND, 3).rival(false,
                        1, 3, true, 4, 14, 4, 6, 0).uses(r(ResearchContainer.DIAMOND_CRAFT), u(
                                Race.UNIT_DIAMOND)).unlocks(r(ResearchContainer.DIAMOND_CRAFT), u(
                                        Race.UNIT_DIAMOND)).reward(40, 60, 40, 10, 30, 20, 10, 20).opens(34,
                                                52).halfOpens(13).chapter(1).faces(FACE_WARRIOR, FACE_KIN);
        m[16] = new SagaMission(16).land(1024, GREEN, 1f, 1f, 1.3f).rules(GameMode.STANDARD, true).start(16, 4, 6, 4,
                false, 80).goal(Goal.CONQUER, 0).task(TaskKind.TRAIN, Race.UNIT_MAJOR_GOD, 1).task(TaskKind.GOD_KILLS,
                        0, 12).rival(true, 1, 3, true, 3, 16, 4, 6, 2).rivalGod(Race.UNIT_MAJOR_GOD).unlocks(u(
                                Race.UNIT_MAJOR_GOD)).reward(50, 50, 50, 20, 40, 30, 20, 20).opens(36, 55).chapter(
                                        1).faces(FACE_ORACLE, FACE_RIVAL);
        m[17] = new SagaMission(17).land(512, SNOW, 1.2f, .8f, 1f).rules(GameMode.SURVIVAL, true).onLand().start(16, 6,
                6, 4, true, 80).goal(Goal.SURVIVE_WAVES, 8).rival(true, 1, 3, true, 2, 12, 4, 6, 2).reward(50, 50, 50,
                        20, 40, 30, 20, 20).opens(18).faces(FACE_ORACLE, FACE_RIVAL);
        m[18] = new SagaMission(18).land(1024, SNOW, 1f, 1f, 1f).rules(GameMode.SURVIVAL, true).onLand().start(16, 6, 6,
                4, true, 80).goal(Goal.SURVIVE_WAVES, 10).ally(3, 10).rival(true, 1, 3, true, 2, 14, 4, 6, 2).reward(60,
                        60, 60, 20, 40, 30, 20, 20).opens(19).befriends().faces(FACE_ADVISOR, FACE_RIVAL);
        m[19] = new SagaMission(19).land(1024, GREEN, 1.1f, 1f, 1f).rules(GameMode.REGICIDE, true).start(16, 6, 6, 4,
                false, 80).goal(Goal.REGICIDE, 0).rival(true, 1, 3, true, 2, 14, 4, 6, 2).rival(false, 1, 3, true, 2,
                        14, 4, 6, 2).reward(60, 60, 60, 20, 50, 30, 20, 20).opens(20).reveals(27).faces(FACE_CHIEF,
                                FACE_KIN);
        m[20] = new SagaMission(20).land(1024, GREEN, 1.2f, 1f, 1.2f).rules(GameMode.ZOMBIES, true).start(18, 6, 6, 6,
                false, 100).goal(Goal.CONQUER, 0).ally(4, 12).rival(true, 1, 4, true, 4, 16, 6, 6, 4).rival(false, 1, 3,
                        true, 3, 14, 4, 6, 2).reward(80, 80, 60, 20, 60, 30, 20, 20).reveals(26).faces(FACE_CHIEF,
                                FACE_ORACLE);
        // ------------------------------------------------------------------ the hidden islands (side voyages)
        m[21] = new SagaMission(21).land(1024, GREEN, .8f, .8f, 1.6f).archipelago().start(12, 4, 4, 2, false, 40).goal(
                Goal.CONQUER, 0).task(TaskKind.GOLD, 0, 60).rival(true, 1, 3, true, 4, 10, 3, 4, 0).rival(false, 1, 3,
                        true, 2, 10, 3, 3, 0).reward(30, 30, 30, 10, 150, 40, 10, 10).befriends().faces(FACE_WARRIOR,
                                FACE_RIVAL);
        m[22] = new SagaMission(22).land(256, GREEN, 1.3f, 1.2f, 1f).start(10, 2, 2, 0, false, 40).goal(Goal.TASKS,
                0).task(TaskKind.BUILD, Race.BUILDING_SHRINE, 1).task(TaskKind.RESEARCH, ResearchContainer.BLESSING,
                        1).task(TaskKind.GOLD, 0, 40).rival(false, 1, 1, true, 0, 4, 2, 0, 0).unlocks(b(
                                Race.BUILDING_SHRINE), Unlocks.RARE, r(ResearchContainer.BLESSING), r(
                                        ResearchContainer.GROWTH),
                                r(ResearchContainer.STURDY)).reward(60, 40, 30, 10, 40, 20, 30, 10).faces(FACE_ORACLE,
                                        FACE_RIVAL);
        m[23] = new SagaMission(23).land(512, GREEN, 1f, 1.4f, 1f).rules(GameMode.STANDARD, true).onLand().start(12, 4,
                4, 0, true, 40).goal(Goal.SURVIVE_TIME, 480).rival(true, 1, 2, true, 1, 8, 2, 2, 0).reward(40, 30, 30,
                        10, 30, 40, 40, 10).faces(FACE_ORACLE, FACE_RIVAL);
        m[24] = new SagaMission(24).land(512, SNOW, 1.4f, .7f, 1.2f).rules(GameMode.KING_OF_THE_HILL, true).start(14, 4,
                6, 2, false, 60).goal(Goal.HOLD, 0).rival(false, 1, 3, true, 1, 10, 3, 3, 0).rival(true, 2, 3, true, 1,
                        10, 3, 3, 0).reward(50, 50, 50, 20, 60, 30, 20, 30).faces(FACE_CHIEF, FACE_KIN);
        m[25] = new SagaMission(25).land(512, SNOW, 1f, .9f, 1f).rules(GameMode.ZOMBIES, true).start(14, 4, 6, 4, false,
                60).goal(Goal.SURVIVE_TIME, 720).rival(true, 1, 3, true, 1, 10, 3, 3, 0).reward(50, 50, 50, 20, 60, 40,
                        40, 20).faces(FACE_ORACLE, FACE_RIVAL);
        m[26] = new SagaMission(26).land(512, GREEN, 1f, 1f, 1.3f).rules(GameMode.CAPTURE_THE_FLAG, false).start(14, 4,
                6, 2, false, 60).goal(Goal.FLAGS, 0).rival(true, 1, 3, true, 2, 12, 3, 4, 0).reward(40, 40, 40, 10, 150,
                        30, 20, 20).befriends().faces(FACE_WARRIOR, FACE_RIVAL);
        // ------------------------------------------------------------------ the two great islands (the biggest in the
        // campaign, Enormous: as big as the game's islands get while still running smoothly)
        m[27] = new SagaMission(27).land(2048, SNOW, 1f, 1f, 1.2f).rules(GameMode.ZOMBIES, true).onLand().start(20, 8,
                8, 4, true, 120).goal(Goal.SURVIVE_TIME, 1200).ally(4, 12).ally(3, 10).rival(true, 1, 3, true, 3, 14, 4,
                        6, 2).rival(false, 2, 3, true, 3, 14, 4, 6, 2).reward(80, 80, 80, 30, 120, 60, 40, 40).faces(
                                FACE_ORACLE, FACE_RIVAL);
        m[28] = new SagaMission(28).land(2048, GREEN, 1.1f, 1.2f, 1.2f).rules(GameMode.SURVIVAL, true).onLand().start(
                20, 8, 8, 4, true, 120).goal(Goal.SURVIVE_WAVES, 15).ally(4, 12).rival(true, 1, 3, true, 2, 14, 4, 6,
                        2).reward(80, 80, 80, 30, 120, 60, 40, 40).befriends().faces(FACE_CHIEF, FACE_RIVAL);
        // ------------------------------------------------------------------ chapter 2: the far sea (diamonds, the gods)
        m[29] = new SagaMission(29).land(1024, GREEN, 1.1f, 1f, 1.1f).start(14, 4, 4, 2, false, 60).goal(Goal.CONQUER,
                0).rival(true, 1, 3, true, 2, 12, 4, 4, 0).unlocks(Unlocks.spell(4)).reward(60, 50, 40, 10, 30, 20, 10,
                        20).opens(30, 31).reveals(38).chapter(1).faces(FACE_ADVISOR, FACE_RIVAL);
        m[30] = new SagaMission(30).land(512, GREEN, 1.2f, 1f, 1f).start(14, 4, 4, 2, false, 60).goal(Goal.CONQUER,
                0).task(TaskKind.TRAIN, Race.UNIT_UNIQUE_3, 4).rival(false, 1, 3, true, 2, 12, 4, 4, 0).uses(b(
                        Race.BUILDING_HALL), u(Race.UNIT_UNIQUE_3)).unlocks(u(Race.UNIT_UNIQUE_3)).reward(50, 50, 40,
                                10, 30, 20, 10, 20).opens(32).chapter(1).faces(FACE_WARRIOR, FACE_KIN);
        m[31] = new SagaMission(31).land(512, GREEN, 1.3f, .8f, 1.5f).start(12, 2, 4, 2, false, 60).goal(Goal.TASKS,
                0).task(TaskKind.CRYSTAL, 0, 40).task(TaskKind.RESEARCH, ResearchContainer.CRYSTAL_FACET, 1).rival(true,
                        1, 3, true, 2, 10, 3, 4, 0).uses(r(ResearchContainer.CRYSTAL_FACET)).unlocks(r(
                                ResearchContainer.CRYSTAL_FACET)).reward(40, 40, 40, 10, 30, 60, 10, 20).opens(32,
                                        51).reveals(38).chapter(1).faces(FACE_ORACLE, FACE_RIVAL);
        m[32] = new SagaMission(32).land(1024, GREEN, 1f, 1.2f, 1f).rules(GameMode.ZOMBIES, true).start(16, 4, 6, 2,
                false, 60).goal(Goal.SURVIVE_TIME, 600).rival(true, 1, 3, true, 2, 12, 4, 4, 0).unlocks(r(
                        ResearchContainer.COURAGE_MASTERY)).reward(50, 50, 50, 20, 40, 30, 30, 20).opens(33,
                                15).chapter(1).faces(FACE_ORACLE, FACE_RIVAL);
        m[33] = new SagaMission(33).land(512, GREEN, 1.5f, .9f, 1f).rules(GameMode.REGICIDE, true).start(16, 4, 6, 4,
                false, 60).goal(Goal.REGICIDE, 0).rival(false, 1, 3, true, 2, 12, 4, 4, 2).rival(true, 2, 3, true, 2,
                        12, 4, 4, 2).unlocks(r(ResearchContainer.ARCANE_POWER), Unlocks.spell(5)).reward(50, 50, 50, 20,
                                40, 30, 20, 20).opens(50).halfOpens(13).chapter(1).faces(FACE_CHIEF, FACE_KIN);
        m[34] = new SagaMission(34).land(512, GREEN, 1.4f, 0.8f, 1.4f).rules(GameMode.KING_OF_THE_HILL, false).start(16,
                4, 6, 4, false, 80).goal(SagaMission.Goal.HOLD, 0).rival(false, 1, 3, true, 2, 12, 4, 6, 2).rival(true,
                        2, 3, true, 2, 12, 4, 6, 2).unlocks(r(ResearchContainer.DIAMOND_EDGE)).reward(50, 60, 50, 20,
                                40, 30,
                                20, 20).opens(35).reveals(39).chapter(1).faces(SagaCampaign.FACE_WARRIOR,
                                        SagaCampaign.FACE_RIVAL).joins();
        m[35] = new SagaMission(35).land(1024, GREEN, 1.1f, 1f, 1f).rules(GameMode.CAPTURE_THE_FLAG, true).start(16, 6,
                6, 4, false, 80).goal(Goal.FLAGS, 0).rival(true, 1, 4, true, 3, 14, 4, 6, 2).unlocks(u(
                        Race.UNIT_ELITE_1), r(ResearchContainer.ELITE_RANKS)).reward(60, 60, 50, 20, 50, 30, 20,
                                30).opens(16, 53).chapter(1).faces(FACE_CHIEF, FACE_RIVAL);
        m[36] = new SagaMission(36).land(1024, GREEN, 1.2f, 1f, 1.2f).rules(GameMode.STANDARD, true).start(18, 6, 8, 4,
                false, 100).goal(Goal.CONQUER, 0).ally(4, 12).rival(true, 1, 4, true, 4, 16, 6, 6, 4).rival(false, 1, 4,
                        true, 3, 14, 4, 6, 2).rivalGod(Race.UNIT_MINOR_GOD).unlocks(u(Race.UNIT_ELITE_2), u(
                                Race.UNIT_ELITE_3), r(ResearchContainer.ELITE_TRAINING)).reward(80, 80, 60, 20, 60, 40,
                                        20, 30).opens(37).reveals(39).chapter(1).faces(FACE_CHIEF, FACE_KIN);
        m[37] = new SagaMission(37).land(1024, GREEN, 1.1f, 1f, 1.2f).rules(GameMode.STANDARD, true).start(20, 6, 8, 6,
                false, 100).goal(SagaMission.Goal.CONQUER, 0).ally(4, 12).rival(true, 1, 4, true, 4, 16, 6, 6,
                        4).elemental(false, 2, 4, true, 3, 14, 4, 6,
                                4).rivalGod(Race.UNIT_MAJOR_GOD).unlocks(Unlocks.RUNE_TIER).reward(100, 100, 80, 30, 80,
                                        50, 30,
                                        40).chapter(1).faces(SagaCampaign.FACE_ORACLE, SagaCampaign.FACE_RIVAL).tribes(
                                                ElementalTribe.EMBER);
        m[38] = new SagaMission(38).land(1024, GREEN, .7f, .8f, 1.4f).archipelago().start(14, 4, 6, 2, false, 60).goal(
                Goal.CONQUER, 0).rival(true, 1, 3, true, 3, 12, 4, 4, 0).rival(false, 1, 3, true, 2, 10, 3, 4, 0).rival(
                        true, 1, 2, true, 1, 8, 2, 2, 0) // more bases
                .reward(80, 40, 40, 10, 60, 40, 20, 20).befriends().chapter(1).faces(FACE_WARRIOR, FACE_RIVAL);
        m[39] = new SagaMission(39).land(512, GREEN, 1.3f, 0.8f, 1.6f).start(14, 4, 6, 2, false,
                60).goal(SagaMission.Goal.CONQUER, 0).task(SagaMission.TaskKind.GOLD, 0, 80).rival(false, 1, 4, true, 4,
                        12, 4, 6, 2).reward(40, 40, 40, 10, 200, 60, 20, 20).chapter(1).faces(SagaCampaign.FACE_ADVISOR,
                                SagaCampaign.FACE_RIVAL).joins();
        // ------------------------------------------------------------------ chapter 2, more of the far sea
        m[50] = new SagaMission(50).land(1024, GREEN, 1.5f, .9f, 1.1f).start(16, 4, 6, 4, false, 70).goal(Goal.CONQUER,
                0).task(TaskKind.TRAIN, Race.UNIT_ELITE_2, 2).rival(true, 1, 4, true, 3, 14, 4, 6, 2).rival(true, 1, 3,
                        true, 2, 12, 4, 4, 0).uses(b(Race.BUILDING_TOTEM), u(Race.UNIT_ELITE_2)).reward(60, 60, 60, 20,
                                60, 40, 20, 30).halfOpens(13).chapter(1).faces(FACE_WARRIOR, FACE_RIVAL);
        m[51] = new SagaMission(51).land(1024, GREEN, 1.2f, 1.1f, 1f).start(16, 4, 4, 2, false, 70).goal(Goal.CONQUER,
                0).task(TaskKind.BUILD, Race.BUILDING_QUARTERS, 3).ally(3, 10).rival(true, 1, 3, true, 3, 14, 4, 4,
                        2).rival(false, 1, 3, true, 2, 12, 4, 4, 0).unlocks(r(ResearchContainer.GREAT_TRIBE)).reward(80,
                                80, 40, 20, 40, 20, 20, 20).opens(54).chapter(1).faces(FACE_ADVISOR, FACE_KIN);
        m[52] = new SagaMission(52).land(1024, GREEN, 1f, 1f, 1.2f).rules(GameMode.KING_OF_THE_HILL, true).start(18, 6,
                6, 4, false, 80).goal(Goal.HOLD, 0).rival(false, 1, 4, true, 3, 14, 4, 6, 2).rival(true, 2, 4, true, 3,
                        14, 4, 6, 2).reward(60, 60, 60, 20, 60, 30, 20, 30).opens(36).chapter(1).faces(FACE_CHIEF,
                                FACE_RIVAL);
        m[53] = new SagaMission(53).land(1024, GREEN, 1.3f, .8f, 1.3f).rules(GameMode.SURVIVAL, true).onLand().start(18,
                6, 8, 4, false, 90).goal(Goal.SURVIVE_WAVES, 10).reward(60, 60, 80, 30, 80, 40, 20, 40).chapter(
                        1).faces(FACE_ORACLE, FACE_RIVAL);
        m[54] = new SagaMission(54).land(1024, GREEN, .7f, .8f, 1.5f).archipelago().start(16, 4, 6, 2, false, 70).goal(
                Goal.CONQUER, 0).ally(3, 10).rival(true, 1, 4, true, 3, 14, 4, 6, 2).rival(false, 1, 3, true, 2, 12, 4,
                        4, 0).rival(true, 1, 3, true, 2, 10, 3, 3, 0) // more bases
                .unlocks(b(Race.BUILDING_BRIDGE), r(ResearchContainer.BRIDGES)) // the islanders show us
                .reward(60, 40, 40, 10, 150, 60, 20, 20).befriends().chapter(1).faces(FACE_KIN, FACE_RIVAL);
        m[55] = new SagaMission(55).land(2048, GREEN, 1.2f, 1.1f, 1.2f).rules(GameMode.STANDARD, true).start(22, 8, 8,
                6, false, 120).goal(Goal.CONQUER, 0).ally(4, 14).rival(true, 1, 5, true, 5, 18, 6, 8, 4).rival(false, 1,
                        4, true, 4, 16, 6, 6, 4).rivalGod(Race.UNIT_MAJOR_GOD).reward(120, 120, 100, 40, 120, 60, 40,
                                50).chapter(1).faces(FACE_CHIEF, FACE_RIVAL);
        // ------------------------------------------------------------------ chapter 3: the Elemental Rift (the
        // Vikings and the Natives side by side against the elemental tribe)
        m[40] = new SagaMission(40).land(1024, GREEN, 1.1f, 1f, 1f).start(16, 6, 6, 4, false,
                80).goal(SagaMission.Goal.CONQUER, 0).allyOther(4,
                        12).whose(RacesResources.RACE_VIKINGS).elemental(false, 1, 3, true, 3, 14, 4, 6, 2).reward(60,
                                60, 60,
                                20, 50, 40, 20, 30).opens(41, 42).chapter(2).faces(SagaCampaign.FACE_ORACLE,
                                        SagaCampaign.FACE_RIVAL).tribes(ElementalTribe.FROST);
        m[41] = new SagaMission(41).land(512, GREEN, 1.5f, 0.6f, 1.2f).rules(GameMode.SURVIVAL, true).onLand().start(16,
                6, 6, 4, true, 100).goal(SagaMission.Goal.SURVIVE_WAVES, 8).allyOther(4,
                        10).whose(RacesResources.RACE_VIKINGS).elemental(true, 1, 3, true, 2, 12, 4, 6, 2).reward(60,
                                60, 60,
                                20, 50, 40, 20, 40).opens(43).chapter(2).faces(SagaCampaign.FACE_CHIEF,
                                        SagaCampaign.FACE_RIVAL).tribes(ElementalTribe.EMBER).joins();
        m[42] = new SagaMission(42).land(1024, GREEN, 0.9f, 0.5f, 1.3f).rules(GameMode.STANDARD, true).start(16, 6, 6,
                4, false, 80).goal(SagaMission.Goal.CONQUER, 0).allyOther(4,
                        10).whose(RacesResources.RACE_NATIVES).elemental(false, 1, 4, true, 3, 14, 4, 6, 2).reward(60,
                                70, 60,
                                20, 60, 40, 20, 30).opens(43).reveals(47).chapter(2).faces(SagaCampaign.FACE_ADVISOR,
                                        SagaCampaign.FACE_RIVAL).tribes(ElementalTribe.STONE).joins();
        m[43] = new SagaMission(43).land(1024, GREEN, 0.8f, 1.4f, 1f).rules(GameMode.REGICIDE, false).start(16, 6, 6, 4,
                false, 80).goal(SagaMission.Goal.REGICIDE, 0).allyOther(4, 10).elemental(true, 1, 4, true, 3, 14, 4, 6,
                        2).elemental(false, 1, 3, true, 2, 12, 4, 4, 2).reward(70, 70, 60, 20, 60, 40, 30, 30).opens(44,
                                45).chapter(2).faces(SagaCampaign.FACE_CHIEF, SagaCampaign.FACE_KIN).tribes(
                                        ElementalTribe.TIDE, ElementalTribe.TIDE);
        m[44] = new SagaMission(44).land(1024, GREEN, 1.3f, 1f, 1f).rules(GameMode.KING_OF_THE_HILL, true).start(18, 6,
                8, 4, false, 100).goal(SagaMission.Goal.HOLD, 0).allyOther(4, 10).elemental(false, 1, 4, true, 3, 14, 4,
                        6, 4).reward(70, 70, 60, 20, 60, 50, 30,
                                30).opens(46).reveals(47).chapter(2).faces(SagaCampaign.FACE_WARRIOR,
                                        SagaCampaign.FACE_RIVAL).tribes(ElementalTribe.STORM);
        m[45] = new SagaMission(45).land(1024, GREEN, 1f, 1f, 1f).rules(GameMode.ZOMBIES, true).onLand().start(18, 6, 8,
                4, true, 100).goal(SagaMission.Goal.SURVIVE_TIME, 720).allyOther(4, 10).elemental(true, 1, 4, true, 3,
                        14, 4, 6, 4).reward(70, 70, 70, 20, 60, 50, 40, 30).opens(46).chapter(2).faces(
                                SagaCampaign.FACE_ORACLE,
                                SagaCampaign.FACE_RIVAL).tribes(ElementalTribe.EMBER);
        m[46] = new SagaMission(46).land(1024, GREEN, 1.2f, 1f, 1.2f).rules(GameMode.STANDARD, true).start(20, 8, 8, 6,
                false, 120).goal(SagaMission.Goal.CONQUER, 0).allyOther(5, 12).elemental(false, 1, 4, true, 4, 16, 6, 6,
                        4).elemental(true, 1, 4, true, 3, 14, 4, 6, 4).rivalGod(Race.UNIT_MINOR_GOD).reward(80, 80, 80,
                                30, 80,
                                60, 40, 40).opens(48).chapter(2).faces(SagaCampaign.FACE_CHIEF,
                                        SagaCampaign.FACE_RIVAL).tribes(ElementalTribe.EMBER, ElementalTribe.FROST);
        m[47] = new SagaMission(47).land(512, GREEN, 1.4f, 0.6f, 1.8f).start(16, 6, 6, 4, false,
                80).goal(SagaMission.Goal.CONQUER, 0).task(SagaMission.TaskKind.GOLD, 0, 100).elemental(false, 1, 4,
                        true, 4, 12, 4, 6, 2).reward(60, 60, 60, 20, 250, 80, 30,
                                30).befriends().chapter(2).faces(SagaCampaign.FACE_ADVISOR,
                                        SagaCampaign.FACE_RIVAL).tribes(ElementalTribe.STONE);
        m[48] = new SagaMission(48).land(1024, GREEN, 1.3f, 1f, 1.2f).rules(GameMode.KING_OF_THE_ISLAND, true).start(20,
                8, 8, 6, false, 120).goal(SagaMission.Goal.HOLD, 0).allyOther(5, 12).elemental(false, 1, 5, true, 4, 16,
                        6, 6, 4).elemental(true, 2, 4, true, 4, 16, 6, 6, 4).rivalGod(Race.UNIT_MAJOR_GOD).reward(100,
                                100, 80,
                                30, 100, 60, 40, 40).opens(49).chapter(2).faces(SagaCampaign.FACE_ORACLE,
                                        SagaCampaign.FACE_KIN).tribes(ElementalTribe.STORM, ElementalTribe.TIDE);
        m[49] = new SagaMission(49).land(1024, GREEN, 1.2f, 1f, 1.3f).rules(GameMode.STANDARD, true).start(22, 8, 10, 8,
                false, 150).goal(SagaMission.Goal.CONQUER, 0).allyOther(5, 14).ally(4, 12).elemental(false, 1, 5, true,
                        5, 18, 6, 8, 6).elemental(true, 1, 5, true, 4, 16, 6, 8, 4).rivalGod(
                                Race.UNIT_MAJOR_GOD).reward(150,
                                        150, 120, 40, 150, 80, 60, 60).chapter(2).faces(SagaCampaign.FACE_CHIEF,
                                                SagaCampaign.FACE_ORACLE).elemental(false, 1, 3, true, 2, 12, 4, 4,
                                                        2).elemental(true, 1, 3, true, 2,
                                                                12, 4, 4, 2).elemental(false, 1, 3, true, 2, 12, 4, 4,
                                                                        2).tribes(ElementalTribe.EMBER,
                                                                                ElementalTribe.FROST,
                                                                                ElementalTribe.STORM,
                                                                                ElementalTribe.TIDE,
                                                                                ElementalTribe.STONE);
        // the islands an allied tribe keeps are large: room for all of their people (500) and an outpost of ours
        for (SagaMission x : m)
            if (x != null && x.befriends && x.size < 1024)
                x.size = 1024;
        return m;
    }
}
