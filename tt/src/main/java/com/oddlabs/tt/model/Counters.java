package com.oddlabs.tt.model;

import com.oddlabs.tt.model.weapon.MeleeFactory;
import org.jspecify.annotations.NonNull;

/**
 * Counter units (TT2, Extended rules): every unit has a battlefield role, and some roles hit others harder (or
 * softer). Heavy infantry stops chargers, light infantry and chicken warriors; fast chargers run down throwers and
 * casters; light infantry cuts into throwers and peons; throwers whittle down heavies; chicken warriors are for light
 * units and hardly scratch a heavy shield; casters are for chieftains, gods and light units; chieftains for heavies and
 * light units. Iron warriors and champions have no special counter, and nobody is a special counter to them.
 * The fraction of a boosted blow becomes a whole extra point of damage by chance (the world's random, so the same on
 * every computer).
 */
public final class Counters {
    public static final int PEON = 0, RANGED = 1, LIGHT = 2, HEAVY = 3, FAST = 4, CASTER = 5, ELITE = 6;
    /** A chieftain; the chicken warriors; those without any special counters; the gods. */
    public static final int CHIEF = 7, BIRD = 8, STEADY = 9, GOD = 10;
    public static final int NUM_ROLES = 11;

    /** [attacker role][target role] damage factor. */
    private static final float[][] FACTOR = new float[NUM_ROLES][NUM_ROLES];

    static {
        for (float[] row : FACTOR)
            java.util.Arrays.fill(row, 1f);
        FACTOR[HEAVY][FAST] = 1.5f;
        FACTOR[HEAVY][LIGHT] = 1.25f;
        FACTOR[HEAVY][BIRD] = 2.2f;
        FACTOR[HEAVY][ELITE] = 1.15f;
        FACTOR[FAST][RANGED] = 1.5f;
        FACTOR[FAST][CASTER] = 1.5f;
        FACTOR[FAST][PEON] = 1.25f;
        FACTOR[FAST][HEAVY] = .75f;
        FACTOR[LIGHT][RANGED] = 1.5f;
        FACTOR[LIGHT][PEON] = 1.25f;
        FACTOR[LIGHT][BIRD] = .85f;
        FACTOR[RANGED][HEAVY] = 1.3f;
        FACTOR[RANGED][FAST] = .85f;
        FACTOR[BIRD][LIGHT] = 1.4f;
        FACTOR[BIRD][RANGED] = 1.25f;
        FACTOR[BIRD][PEON] = 1.4f;
        FACTOR[BIRD][CASTER] = 1.25f;
        FACTOR[BIRD][HEAVY] = .35f;
        FACTOR[BIRD][ELITE] = .75f;
        FACTOR[BIRD][CHIEF] = .8f;
        FACTOR[BIRD][GOD] = .75f;
        FACTOR[CASTER][CHIEF] = 1.6f;
        FACTOR[CASTER][ELITE] = 1.25f;
        FACTOR[CASTER][LIGHT] = 1.25f;
        FACTOR[CASTER][GOD] = 1.25f;
        FACTOR[CASTER][HEAVY] = .85f;
        FACTOR[CHIEF][HEAVY] = 1.3f;
        FACTOR[CHIEF][ELITE] = 1.25f;
        FACTOR[CHIEF][LIGHT] = 1.25f;
        FACTOR[CHIEF][BIRD] = 1.25f;
        FACTOR[ELITE][LIGHT] = 1.15f;
        FACTOR[ELITE][RANGED] = 1.15f;
        FACTOR[ELITE][CHIEF] = 1.15f;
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
            case Race.UNIT_WARRIOR_IRON, Race.UNIT_CHAMPION -> STEADY; // good against everybody, best against nobody
            case Race.UNIT_WARRIOR_RUBBER -> BIRD;
            case Race.UNIT_CHIEFTAIN -> CHIEF;
            case Race.UNIT_SCOUT, Race.UNIT_UNIQUE_2 -> FAST;
            case Race.UNIT_SHAMAN, Race.UNIT_UNIQUE_1 -> CASTER; // healers, singers, throwers of fire, ash, ink or clouds
            case Race.UNIT_MELEE_LIGHT, Race.UNIT_ZOMBIE -> LIGHT;
            case Race.UNIT_MELEE_HEAVY, Race.UNIT_DIAMOND, Race.UNIT_SPINNER -> HEAVY;
            case Race.UNIT_UNIQUE_3 -> vikings ? HEAVY : RANGED; // the Shield Maiden holds the line; the Dart Master throws
            case Race.UNIT_ZOMBIE_BRUTE, Race.UNIT_ELITE_1, Race.UNIT_ELITE_2, Race.UNIT_ELITE_3 -> ELITE;
            case Race.UNIT_MINOR_GOD, Race.UNIT_MAJOR_GOD -> GOD;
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

    /**
     * A blow's damage from src to target (TT2 only): what one role does to another, what the elements do to each other,
     * and home ground, hour and weather. Buildings know no roles.
     */
    public static int apply(@NonNull Unit src, @NonNull Selectable<?> target, int damage) {
        if (damage <= 0 || !src.getOwner().getWorld().isExtended())
            return damage;
        float f = Elements.blow(src, target);
        if (target instanceof Unit t)
            f *= FACTOR[role(src)][role(t)];
        if (f == 1f)
            return damage;
        float d = damage * f;
        int whole = (int) d;
        if (src.getOwner().getWorld().getRandom().nextFloat() < d - whole)
            whole++;
        return Math.max(f < 1f ? 1 : damage, whole);
    }
}
