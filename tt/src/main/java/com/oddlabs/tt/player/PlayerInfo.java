package com.oddlabs.tt.player;

import com.oddlabs.tt.model.ElementalTribe;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.io.Serial;
import java.io.Serializable;

public final class PlayerInfo implements Serializable {
    @Serial
    private static final long serialVersionUID = 3;

    public static final int TEAM_NEUTRAL = -1;

    private final int race;
    private final @NonNull String name;
    private final int team;
    // Chosen by the player (TT2): their chieftain's name and their tribe's; empty = the game's own.
    private final @NonNull String chief_name;
    private final @NonNull String tribe_name;

    public PlayerInfo(int team, int race, @NonNull String name) {
        this(team, race, name, "", "");
    }

    public PlayerInfo(int team, int race, @NonNull String name, @NonNull String chief_name,
            @NonNull String tribe_name) {
        this.team = team;
        this.race = race;
        this.name = name;
        this.chief_name = clean(chief_name);
        this.tribe_name = clean(tribe_name);
    }

    /** At most 20 letters, digits, spaces and a little punctuation. */
    public static @NonNull String clean(@Nullable String s) {
        if (s == null)
            return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length() && sb.length() < 20; i++) {
            char c = s.charAt(i);
            if (Character.isLetterOrDigit(c) || c == ' ' || c == '-' || c == '\'' || c == '.')
                sb.append(c);
        }
        return sb.toString().trim();
    }

    public @NonNull String getChiefName() {
        return chief_name == null ? "" : chief_name;
    }

    public @NonNull String getTribeName() {
        return tribe_name == null ? "" : tribe_name;
    }

    /** "Tribe (player)" when a tribe name is chosen, else the player's name. */
    public @NonNull String getDisplayName() {
        return getTribeName().isEmpty() ? name : getTribeName() + " (" + name + ")";
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return other instanceof PlayerInfo player &&
                team == player.team &&
                race == player.race;
    }

    // the race field also says whether the tribe is one of the Elemental ones

    // the race field also says whether the tribe is an Elemental one (the third saga's): base race + RACE_ELEMENTAL
    public int getRace() {
        return ElementalTribe.choiceRace(race);
    }

    public boolean isElementalRace() {
        return race >= com.oddlabs.tt.model.RacesResources.RACE_ELEMENTAL;
    }

    public int getElement() {
        return ElementalTribe.choiceElement(race);
    }

    // the race as chosen in a menu (0..NUM_RACE_CHOICES-1)
    public int getRaceChoice() {
        return race;
    }

    public @NonNull String getName() {
        return name;
    }

    public int getTeam() {
        return team;
    }

    @Override
    public @NonNull String toString() {
        return name;
    }
}
