package com.oddlabs.tt.model;

import com.oddlabs.tt.model.weapon.MeleeFactory;
import org.jspecify.annotations.NonNull;

/**
 * Counter units (TT2, Extended rules): every unit has a battlefield role, and some roles hit others harder (or
 * softer). Spears and heavy guards stop chargers; fast chargers (Jaguar Warriors, Berserkers, Scouts) run down
 * throwers and spellcasters; throwers whittle down slow heavy infantry; club and axe men cut into throwers and peons.
 * The fraction of a boosted blow becomes a whole extra point of damage by chance (the world's random, so the same on
 * every computer).
 */
public final class Counters {
    public static final int PEON = 0, RANGED = 1, LIGHT = 2, HEAVY = 3, FAST = 4, CASTER = 5, ELITE = 6, NUM_ROLES = 7;

    /** [attacker role][target role] damage factor. */
    private static final float[][] FACTOR = new float[NUM_ROLES][NUM_ROLES];

    static {
        for (float[] row : FACTOR)
            java.util.Arrays.fill(row, 1f);
        FACTOR[HEAVY][FAST] = 1.5f;
        FACTOR[HEAVY][LIGHT] = 1.25f;
        FACTOR[HEAVY][ELITE] = 1.15f;
        FACTOR[FAST][RANGED] = 1.5f;
        FACTOR[FAST][CASTER] = 1.5f;
        FACTOR[FAST][PEON] = 1.25f;
        FACTOR[FAST][HEAVY] = .75f;
        FACTOR[LIGHT][RANGED] = 1.3f;
        FACTOR[LIGHT][PEON] = 1.25f;
        FACTOR[RANGED][HEAVY] = 1.3f;
        FACTOR[RANGED][FAST] = .85f;
        FACTOR[CASTER][ELITE] = 1.25f;
    }

    private Counters() {
    }

    /** The race's unit index of a template, or -1. */
    public static int unitIndex(@NonNull Race race, @NonNull UnitTemplate t) {
        for (int i = 0; i < Race.NUM_UNITS; i++)
            if (race.getUnitTemplate(i) == t)
                return i;
        return -1;
    }

    /** The role of the race's unit of the given index. */
    public static int role(@NonNull Race race, int index, boolean vikings) {
        return switch (index) {
            case Race.UNIT_PEON -> PEON;
            case Race.UNIT_MELEE_LIGHT -> LIGHT;
            case Race.UNIT_MELEE_HEAVY, Race.UNIT_SPINNER -> HEAVY;
            case Race.UNIT_UNIQUE_2, Race.UNIT_SCOUT -> FAST;
            case Race.UNIT_SHAMAN -> CASTER;
            case Race.UNIT_UNIQUE_3 -> vikings ? HEAVY : RANGED; // the Shield Maiden holds the line; the Dart Master throws
            case Race.UNIT_CHAMPION, Race.UNIT_DIAMOND, Race.UNIT_CHIEFTAIN, Race.UNIT_MINOR_GOD, Race.UNIT_MAJOR_GOD,
                    Race.UNIT_ZOMBIE_BRUTE, Race.UNIT_ELITE_1 -> ELITE; // the Eagle Knight / Jarl
            case Race.UNIT_ZOMBIE -> LIGHT;
            default -> index >= 0 && race.getUnitTemplate(
                    index).getWeaponFactory() instanceof MeleeFactory ? LIGHT : RANGED;
        };
    }

    public static int role(@NonNull Unit u) {
        Race race = u.getOwner().getRace();
        return role(race, unitIndex(race, u.getTemplate()), ExtendedCombat.isVikings(u.getOwner()));
    }

    public static float factor(int attacker, int target) {
        return FACTOR[attacker][target];
    }

    /** A blow's damage from src to target, with the counter factor (TT2 only; buildings take the plain damage). */
    public static int apply(@NonNull Unit src, @NonNull Selectable<?> target, int damage) {
        if (damage <= 0 || !(target instanceof Unit t) || !src.getOwner().getWorld().isExtended())
            return damage;
        float f = FACTOR[role(src)][role(t)];
        if (f == 1f)
            return damage;
        float d = damage * f;
        int whole = (int) d;
        if (src.getOwner().getWorld().getRandom().nextFloat() < d - whole)
            whole++;
        return Math.max(f < 1f ? 1 : damage, whole);
    }
}
