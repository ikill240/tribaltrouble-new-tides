package com.oddlabs.tt.model;

import com.oddlabs.tt.model.weapon.MeleeFactory;
import com.oddlabs.tt.model.weapon.WeaponFactory;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * THE PLACE TO EDIT NEW TIDES UNIT STATS. One row per unit, per tribe, in the order of the Race.UNIT_* numbers
 * (the comment at the end of each row names the unit). Classic games never read this file: they keep the values in
 * RacesResources, so the original game stays as it was.
 * <ul>
 * <li>health: as the game shows it (a warrior's tooltip "Health"). Armor / Sturdy Peons and the elites' and gods'
 * growth add to it. The chieftain's row is shown for reference only: a chieftain's health comes from the game's
 * chief-health setting and the Vigor upgrade.</li>
 * <li>damage: per hit, before upgrades, counters and the elites' / gods' bonuses.</li>
 * <li>reach: in metres for throwers (Long Throw and towers add to it); 0 = a melee unit.</li>
 * <li>speed: metres per second, before upgrades and weather.</li>
 * <li>dodge: the chance (0 to 1) a thrown weapon misses this unit.</li>
 * <li>train s: seconds to train at the armory (gods: at the Mead Hall / Spirit Lodge). 0 = not trained there.</li>
 * <li>weapons: weapons it takes from the armory to train one. Rows 0-4 (the classic units) are trained by the
 * classic armory and peon rules; their train s and weapons columns are for reference only.</li>
 * </ul>
 * After editing, rebuild (the field guide's Units sheet is read from here too).
 */
public final class NewTidesStats {
    public static final int HEALTH = 0, DAMAGE = 1, REACH = 2, SPEED = 3, DODGE = 4, TRAIN_SECONDS = 5, WEAPONS = 6;

    private static final float[][] VIKINGS = {
            //  health  damage  reach   speed   dodge   train s weapons
            {4, 1, 7, 3.9f, 0.3f, 1, 1}, // 0 Rock warrior
            {6, 2, 8, 3.5f, 0.5f, 1.5f, 1}, // 1 Iron warrior
            {5, 3, 9, 4, 0.7f, 2, 1}, // 2 Chicken warrior
            {2, 1, 0, 5, 0.05f, 0.5f, 0}, // 3 Peon
            {300, 4, 0, 4, 0.4f, 0, 0}, // 4 Chieftain
            {12, 3, 9, 3.4f, 0.8f, 3, 2}, // 5 Champion
            {3, 1, 6, 6, 0.35f, 0.75f, 1}, // 6 Scout
            {7, 1, 8, 3.6f, 0.5f, 4, 2}, // 7 Skald
            {3, 1, 13, 4.2f, 0.3f, 1, 1}, // 8 Slinger
            {3, 1, 0, 3.9f, 0.45f, 0.75f, 1}, // 9 Axeman
            {5, 2, 0, 3.5f, 0.65f, 1.5f, 1}, // 10 Huscarl
            {8, 4, 8, 4.6f, 0.35f, 1.25f, 1}, // 11 Fire Thrower
            {24, 2, 0, 5.2f, 0.3f, 2, 3}, // 12 Berserker
            {8, 3, 10, 4, 0.72f, 1.75f, 1}, // 13 Crystal Raider
            {24, 4, 0, 3.6f, 0.8f, 2.5f, 1}, // 14 Diamond Guard
            {20, 1, 0, 4.2f, 0.5f, 2, 2}, // 15 Shield Maiden
            {180, 4, 11, 5.4f, 0.55f, 40, 2}, // 16 Valkyrie
            {320, 5, 0, 4.2f, 0.6f, 70, 4}, // 17 Thunder Lord
            null,                                                 // 18 (the Rift's walking dead: not trained)
            null,                                                 // 19 (the Rift's walking dead: not trained)
            {32, 4, 0, 4.8f, 0.65f, 3, 5}, // 20 Jarl
            {16, 3, 11, 5, 0.5f, 2.5f, 2}, // 21 Huntress
            {16, 2, 8, 5.2f, 0.5f, 2.5f, 3}, // 22 Horn Bearer
            {32, 4, 0, 4.2f, 0.55f, 2.5f, 4}, // 23 Whirlwind
    };
    private static final float[][] NATIVES = {
            //  health  damage  reach   speed   dodge   train s weapons
            {3, 1, 8, 4, 0.5f, 1, 1}, // 0 Rock warrior
            {5, 2, 8, 4, 0.6f, 1.5f, 1}, // 1 Iron warrior
            {4, 4, 9, 4, 0.7f, 2, 1}, // 2 Chicken warrior
            {1, 2, 0, 5, 0.1f, 0.5f, 0}, // 3 Peon
            {260, 5, 0, 4, 0.5f, 0, 0}, // 4 Chieftain
            {12, 3, 9, 3.4f, 0.8f, 3, 2}, // 5 Champion
            {3, 1, 7, 6, 0.45f, 0.75f, 1}, // 6 Scout
            {7, 2, 9, 3.6f, 0.5f, 4, 2}, // 7 Shaman
            {3, 2, 13, 4.2f, 0.3f, 1, 1}, // 8 Slinger
            {3, 2, 0, 5, 0.45f, 0.75f, 1}, // 9 Club Warrior
            {5, 3, 0, 3.8f, 0.65f, 1.5f, 1}, // 10 Spear Guard
            {8, 4, 10, 5.2f, 0.4f, 1.25f, 1}, // 11 Blowgunner
            {24, 3, 0, 6.2f, 0.7f, 2, 3}, // 12 Jaguar Warrior
            {8, 2, 10, 4, 0.72f, 1.75f, 1}, // 13 Crystal Thrower
            {24, 3, 0, 3.6f, 0.8f, 2.5f, 1}, // 14 Diamond Guard
            {20, 2, 12, 4.8f, 0.4f, 1.75f, 2}, // 15 Dart Master
            {180, 2, 0, 6.4f, 0.65f, 40, 2}, // 16 Jaguar Spirit
            {320, 5, 0, 4.2f, 0.6f, 70, 4}, // 17 Great Tiki
            null,                                                 // 18 (the Rift's walking dead: not trained)
            null,                                                 // 19 (the Rift's walking dead: not trained)
            {32, 3, 0, 5.2f, 0.65f, 3, 5}, // 20 Eagle Knight
            {16, 2, 12, 5.2f, 0.5f, 2.5f, 2}, // 21 Hawk Eye
            {16, 2, 8, 5.4f, 0.5f, 2.5f, 3}, // 22 War Drummer
            {32, 5, 0, 4.4f, 0.55f, 2.5f, 4}, // 23 Feather Whirler
    };

    private NewTidesStats() {
    }

    /** The row for a tribe's unit (Race.UNIT_*), or null when it has none. */
    public static float @Nullable [] row(boolean vikings, int kind) {
        float[][] t = vikings ? VIKINGS : NATIVES;
        return kind >= 0 && kind < t.length ? t[kind] : null;
    }

    public static float trainSeconds(boolean vikings, int kind, float fallback) {
        float[] r = row(vikings, kind);
        return r != null && r[TRAIN_SECONDS] > 0f ? r[TRAIN_SECONDS] : fallback;
    }

    public static int weapons(boolean vikings, int kind, int fallback) {
        float[] r = row(vikings, kind);
        return r != null && r[WEAPONS] > 0f ? Math.round(r[WEAPONS]) : fallback;
    }

    /** The row of the unit made from template t (whichever tribe it belongs to), or null. */
    public static float @Nullable [] lookup(@NonNull RacesResources rr, @NonNull UnitTemplate t) {
        for (int r = 0; r < 2; r++) {
            Race race = rr.getRace(r);
            for (int k = 0; k < Race.NUM_UNITS; k++)
                if (race.getUnitTemplate(k) == t)
                    return row(race == rr.getRace(RacesResources.RACE_VIKINGS), k);
        }
        return null;
    }

    /** The damage a unit's weapon deals as it stands in RacesResources (a melee blow, or its thrown weapon's). */
    public static int baseDamage(@NonNull WeaponFactory f) {
        if (f instanceof MeleeFactory m)
            return m.getDamage();
        Class<?> t = f.getType();
        String n = t == null ? "" : t.getSimpleName();
        return n.startsWith("Rock") ? 1 : n.startsWith("Diamond") ? 4 : n.startsWith("Crystal") ? 3 : 2;
    }

    /** How much this row changes the unit's damage per hit (0 without a row). */
    public static int damageDelta(float @Nullable [] row, @NonNull UnitTemplate t) {
        return row == null ? 0 : Math.round(row[DAMAGE]) - baseDamage(t.getWeaponFactory());
    }
}
