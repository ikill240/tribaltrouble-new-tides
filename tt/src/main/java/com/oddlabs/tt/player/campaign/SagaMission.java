package com.oddlabs.tt.player.campaign;

import com.oddlabs.matchmaking.GameMode;
import com.oddlabs.tt.model.ElementalTribe;
import com.oddlabs.tt.procedural.Landscape;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.List;

/**
 * One island of the New Tides campaign ("The Rising Tide"), as data: the land, the rules it is played with, who is on
 * it, what the player must do there and which islands open after it. {@link SagaIsland} plays it.
 */
final class SagaMission {
    /** How the island is won (on top of the tasks). */
    enum Goal {
        /** every enemy tribe wiped out */
        CONQUER,
        /** King of the Hill / King of the Island: the player's team wins the hold */
        HOLD,
        /** Survival: the given number of waves weathered */
        SURVIVE_WAVES,
        /** hold out for the given number of seconds (Zombies, storms) */
        SURVIVE_TIME,
        /** Regicide: every enemy chieftain dead */
        REGICIDE,
        /** Capture the Flag: the player's team brings the enemy flag home enough times */
        FLAGS,
        /** only the tasks */
        TASKS
    }

    /** Something to get done on the island; each latches once reached. */
    enum TaskKind {
        BUILD,
        RESEARCH,
        TRAIN,
        GOD_KILLS,
        GOLD,
        CRYSTAL
    }

    record Task(@NonNull TaskKind kind, int what, int count) {
    }

    /**
     * A computer tribe: same or other race than the player's, its team, its strength (1 easy .. 5 gauntlet); an
     * elemental tribe (the third chapter's invaders) wears the other look and has the elemental powers.
     */
    record Rival(boolean other_race, int team, int tier, boolean base, int towers, int peons, int rock, int iron,
                 int rubber, boolean chieftain, boolean elemental, int element, int race) {
        /** Neither an elemental people of its own nor a race of its own (-1: the player's or the other one). */
        Rival(boolean other_race, int team, int tier, boolean base, int towers, int peons, int rock, int iron,
                int rubber,
                boolean elemental) {
            this(other_race, team, tier, base, towers, peons, rock, iron, rubber, true, elemental, ElementalTribe.NONE, -1);
        }

        @NonNull
        Rival with(int element, int race) {
            return new Rival(other_race, team, tier, base, towers, peons, rock, iron, rubber, chieftain, elemental,
                    element, race);
        }
    }

    final int index;
    int size = 512;
    Landscape.@NonNull TerrainType terrain = Landscape.TerrainType.NATIVE;
    float hills = 1f;
    float trees = 1f;
    float supplies = 1f;
    int seed;
    @NonNull
    GameMode mode = GameMode.STANDARD;
    boolean weather;
    // the player's start
    int peons = 10;
    int rock;
    int iron;
    int rubber;
    boolean base;
    int stock; // of each basic resource in the starting armory
    @NonNull
    Goal goal = Goal.CONQUER;
    int goal_amount;
    final @NonNull List<@NonNull Task> tasks = new ArrayList<>();
    final @NonNull List<@NonNull Rival> rivals = new ArrayList<>();
    int @NonNull [] opens = new int[0];
    int @NonNull [] half_opens = new int[0];
    boolean by_sea = true; // the expedition arrives by ship and has to land
    int @NonNull [] unlocks = new int[0]; // model.Unlocks keys this island teaches (learned once it is won)
    int @NonNull [] uses = new int[0]; // keys the story needs on this island before they are learned (only here)
    int chapter; // 0, 1 or 2: the chart page (its sea and terrain follow the tribe, see SagaMissions.terrain)
    int @NonNull [] reward = new int[0]; // resources sent home on winning (wood, rock, iron, chicken, gold, crystal, herbs, coal)
    int @NonNull [] reveals = new int[0]; // hidden islands this one shows on the chart once won
    boolean befriends; // winning it wins over an allied tribe (they can be sent to defend a raided island)
    boolean joins; // a chief met here joins the tribe for good; the island stays its own
    boolean archipelago; // many small islands: crossing to the enemy takes ships
    int rival_god = -1; // a god (Race.UNIT_*_GOD) every rival tribe starts with, or -1
    int @NonNull [] known = new int[0]; // research the tribe brings from earlier islands
    int speaker = SagaCampaign.FACE_ADVISOR;
    int foe = SagaCampaign.FACE_RIVAL;

    SagaMission(int index) {
        this.index = index;
        this.seed = 7001 + 977 * index;
    }

    SagaMission land(int size, Landscape.@NonNull TerrainType terrain, float hills, float trees, float supplies) {
        this.size = size;
        this.terrain = terrain;
        this.hills = hills;
        this.trees = trees;
        this.supplies = supplies;
        return this;
    }

    SagaMission rules(@NonNull GameMode mode, boolean weather) {
        this.mode = mode;
        this.weather = weather;
        return this;
    }

    SagaMission start(int peons, int rock, int iron, int rubber, boolean base, int stock) {
        this.peons = peons;
        this.rock = rock;
        this.iron = iron;
        this.rubber = rubber;
        this.base = base;
        this.stock = stock;
        return this;
    }

    SagaMission goal(@NonNull Goal goal, int amount) {
        this.goal = goal;
        this.goal_amount = amount;
        return this;
    }

    SagaMission task(@NonNull TaskKind kind, int what, int count) {
        tasks.add(new Task(kind, what, count));
        return this;
    }

    SagaMission rival(boolean other_race, int team, int tier, boolean base, int towers, int peons, int rock, int iron,
            int rubber) {
        rivals.add(new Rival(other_race, team, tier, base, towers, peons, rock, iron, rubber, false));
        return this;
    }

    /** An elemental tribe (the third chapter): in the body of the player's (or the other) race, with their powers. */
    SagaMission elemental(boolean other_race, int team, int tier, boolean base, int towers, int peons, int rock,
            int iron,
            int rubber) {
        rivals.add(new Rival(other_race, team, tier, base, towers, peons, rock, iron, rubber, true));
        return this;
    }

    /** Which elemental tribes the mission's elemental rivals are, in their order. */
    SagaMission tribes(int... elements) {
        int n = 0;
        for (int i = 0; i < rivals.size() && n < elements.length; i++)
            if (rivals.get(i).elemental())
                rivals.set(i, rivals.get(i).with(elements[n++], -1));
        return this;
    }

    /** The ally just added is this people, whoever we play. */
    SagaMission whose(int race) {
        rivals.set(rivals.size() - 1, rivals.getLast().with(ElementalTribe.NONE, race));
        return this;
    }

    /** A chief met here joins us for good; the island stays ours. */
    SagaMission joins() {
        this.joins = true;
        return this;
    }

    SagaMission ally(int tier, int peons) {
        rivals.add(new Rival(false, 0, tier, true, 0, peons, 0, 0, 0, false));
        return this;
    }

    /** An allied tribe of the other race (the Vikings and the Natives side by side in the third chapter). */
    SagaMission allyOther(int tier, int peons) {
        rivals.add(new Rival(true, 0, tier, true, 0, peons, 2, 2, 0, false));
        return this;
    }

    SagaMission uses(int... keys) {
        this.uses = keys;
        return this;
    }

    SagaMission chapter(int chapter) {
        this.chapter = chapter;
        return this;
    }

    SagaMission opens(int... islands) {
        this.opens = islands;
        return this;
    }

    SagaMission halfOpens(int... islands) {
        this.half_opens = islands;
        return this;
    }

    SagaMission onLand() {
        this.by_sea = false;
        return this;
    }

    SagaMission unlocks(int... keys) {
        this.unlocks = keys;
        return this;
    }

    SagaMission reward(int... stock) {
        this.reward = stock;
        return this;
    }

    SagaMission reveals(int... islands) {
        this.reveals = islands;
        return this;
    }

    SagaMission archipelago() {
        this.archipelago = true;
        return this;
    }

    SagaMission befriends() {
        this.befriends = true;
        return this;
    }

    SagaMission rivalGod(int unit) {
        this.rival_god = unit;
        return this;
    }

    SagaMission knows(int... upgrades) {
        this.known = upgrades;
        return this;
    }

    SagaMission faces(int speaker, int foe) {
        this.speaker = speaker;
        this.foe = foe;
        return this;
    }
}
