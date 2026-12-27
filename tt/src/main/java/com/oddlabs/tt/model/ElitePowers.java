package com.oddlabs.tt.model;

import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.pathfinder.ScanFilter;
import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.Player;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.List;

/**
 * The elites (TT2): three units per tribe, only a few at a time (two of each, one more per level of Elite Ranks), that
 * learn passive abilities as they fight. Every blow that lands is worth a point of experience, a kill four more; the
 * drummer also earns a point for every beat he drums with enemies near. Elite Training makes them learn 50 % / 100 %
 * faster. At 12, 35 and 70 points an elite reaches the next rank and learns its passive:
 * <ul>
 * <li>Eagle Knight / Jarl: Hardened (+25 % hit points), Cleave (every blow also strikes the nearest other enemy for
 * half), Last Stand (at a third of his hit points or less: +1 damage and a hit point back every 2 s).</li>
 * <li>Hawk Eye / Huntress: Keen Eye (+20 % accuracy), Long Shot (+2 m range), Piercing (+1 damage).</li>
 * <li>War Drummer / Horn Bearer: drums every 2 s - the tribe's warriors within 8 m attack 15 % faster for 3 s. Mending
 * (every other beat heals them a hit point), Fury (their every other blow deals one more), Thunder (12 m, and 25 %
 * faster).</li>
 * </ul>
 * Deterministic: timers and counters on the units, fixed grid scan order.
 */
public final class ElitePowers {
    public static final int NONE = 0, KNIGHT = 1, MARKSMAN = 2, DRUMMER = 3;
    public static final int MAX_RANK = 3;
    private static final int[] RANK_XP = {12, 35, 70};
    private static final int XP_UNIT = 4; // experience is kept in quarter points (Elite Training adds halves)
    private static final int XP_HIT = 1, XP_KILL = 4;
    private static final float CLEAVE_RADIUS = 2.5f;
    private static final float LAST_STAND_EVERY = 2f;
    static final float BEAT_EVERY = 2f, BEAT_LASTS = 3f;
    private static final int BEAT_RADIUS = 4, BEAT_RADIUS_WIDE = 6; // grid cells (2 m each)
    private static final float LONG_SHOT = 2f;

    private ElitePowers() {
    }

    /** Which elite u is, or NONE. */
    public static int kind(@NonNull Unit u) {
        Race race = u.getOwner().getRace();
        UnitTemplate t = u.getTemplate();
        if (t == race.getUnitTemplate(Race.UNIT_ELITE_1))
            return KNIGHT;
        if (t == race.getUnitTemplate(Race.UNIT_ELITE_2))
            return MARKSMAN;
        if (t == race.getUnitTemplate(Race.UNIT_ELITE_3))
            return DRUMMER;
        return NONE;
    }

    /** The rank reached (0 .. MAX_RANK): how many passives the elite has learned. */
    public static int rank(@NonNull Unit u) {
        int xp = u.getEliteXp();
        int r = 0;
        while (r < MAX_RANK && xp >= RANK_XP[r] * XP_UNIT)
            r++;
        return r;
    }

    /** Experience points so far (whole points), and the points the next rank needs (0 at the top). */
    public static int points(@NonNull Unit u) {
        return u.getEliteXp() / XP_UNIT;
    }

    public static int nextRankPoints(@NonNull Unit u) {
        int r = rank(u);
        return r >= MAX_RANK ? 0 : RANK_XP[r];
    }

    /**
     * The passive learned at rank r (1 .. 3) by this kind: the key of its name in the strings ("elite_hardened" ..).
     */
    public static @NonNull String passiveKey(int kind, int r) {
        return switch (kind) {
            case KNIGHT -> r == 1 ? "elite_hardened" : r == 2 ? "elite_cleave" : "elite_last_stand";
            case MARKSMAN -> r == 1 ? "elite_keen_eye" : r == 2 ? "elite_long_shot" : "elite_piercing";
            default -> r == 1 ? "elite_mending" : r == 2 ? "elite_fury" : "elite_thunder";
        };
    }

    private static boolean has(@NonNull Unit u, int kind, int r) {
        return u.getEliteKind() == kind && rank(u) >= r;
    }

    /** Experience earned: points * (1 + half a point per level of Elite Training). */
    static void gain(@NonNull Unit u, int points) {
        if (u.isDead() || u.getEliteKind() == NONE)
            return;
        int before = rank(u);
        int training = u.getOwner().getUpgradeLevel(ResearchContainer.ELITE_TRAINING);
        u.addEliteXp(points * (XP_UNIT + 2 * training));
        if (rank(u) > before && has(u, KNIGHT, 1) && before < 1)
            u.heal(u.getEffectiveMaxHitPoints()); // Hardened: the new hit points come full
    }

    // ------------------------------------------------------------------ the passives' effects

    /** Hit points with Hardened (from the warrior's usual ones). */
    static int hitPoints(@NonNull Unit u, int hp) {
        return has(u, KNIGHT, 1) ? hp + (hp + 3) / 4 : hp;
    }

    /** Extra damage of src's blow or throw: Last Stand, Piercing, and a drummer's Fury on it. */
    static int bonusDamage(@NonNull Unit src) {
        int bonus = 0;
        if (has(src, KNIGHT, 3) && src.getHitPoints() * 3 <= src.getEffectiveMaxHitPoints())
            bonus++;
        if (has(src, MARKSMAN, 3))
            bonus++;
        if (src.isDrummed() && src.getDrumRank() >= 2 && src.nextFuryHit() % 2 == 0)
            bonus++;
        return bonus;
    }

    /** Accuracy factor: Keen Eye. */
    static float accuracy(@NonNull Unit src) {
        return has(src, MARKSMAN, 1) ? 1.2f : 1f;
    }

    /** Extra range: Long Shot. */
    public static float rangeBonus(@NonNull Unit u) {
        return has(u, MARKSMAN, 2) ? LONG_SHOT : 0f;
    }

    /** Attack speed factor from a drummer's beat. */
    public static float attackSpeed(@NonNull Unit u) {
        if (!u.isDrummed())
            return 1f;
        return u.getDrumRank() >= 3 ? 1.25f : 1.15f;
    }

    /** After src's blow of damage landed on target: experience, and the Knight's Cleave. */
    static void afterHit(@NonNull Unit src, @NonNull Selectable<?> target, int damage) {
        int kind = src.getEliteKind();
        if (kind == NONE || src.isDead() || !(target instanceof Unit) && !(target instanceof Building))
            return;
        if (!src.getOwner().isEnemy(target.getOwnerNoCheck()))
            return;
        gain(src, target.isDead() && target instanceof Unit ? XP_HIT + XP_KILL : XP_HIT);
        if (kind == KNIGHT && rank(src) >= 2 && target instanceof Unit && !src.getAbilities().hasAbilities(
                Abilities.THROW))
            cleave(src, target, Math.max(1, damage / 2));
    }

    private static void cleave(@NonNull Unit src, @NonNull Selectable<?> target, int damage) {
        com.oddlabs.tt.pathfinder.FindOccupantFilter<Unit> filter = new com.oddlabs.tt.pathfinder.FindOccupantFilter<>(
                target.getPositionX(), target.getPositionY(), CLEAVE_RADIUS, target, Unit.class);
        src.getOwner().getWorld().getUnitGrid().scan(filter, target.getGridX(), target.getGridY());
        Unit best = null;
        float best_d = Float.MAX_VALUE;
        for (Unit u : filter.getResult()) {
            if (u == target || u.isDead() || u.isMounted() || !src.getOwner().isEnemy(u.getOwner()))
                continue;
            float dx = u.getPositionX() - target.getPositionX(), dy = u.getPositionY() - target.getPositionY();
            float d = dx * dx + dy * dy;
            if (d < best_d) {
                best_d = d;
                best = u;
            }
        }
        if (best == null)
            return;
        float len = (float) Math.sqrt(best_d);
        best.hit(damage, len > 0f ? (best.getPositionX() - target.getPositionX()) / len : 0f,
                len > 0f ? (best.getPositionY() - target.getPositionY()) / len : 1f, src.getOwner());
        if (best.isDead())
            gain(src, XP_KILL);
    }

    // ------------------------------------------------------------------ every frame

    /** The elite's own timers: the Knight's Last Stand, the drummer's beat. */
    static void animate(@NonNull Unit u, float t) {
        int kind = u.getEliteKind();
        if (kind == KNIGHT && rank(u) >= 3 && u.getHitPoints() * 3 <= u.getEffectiveMaxHitPoints()) {
            if (u.tickEliteTimer(t, LAST_STAND_EVERY))
                u.heal(1);
        } else if (kind == DRUMMER && u.tickEliteTimer(t, BEAT_EVERY)) {
            beat(u);
        }
    }

    private static void beat(@NonNull Unit drummer) {
        int r = rank(drummer);
        Beat scan = new Beat(drummer, r >= 3 ? BEAT_RADIUS_WIDE : BEAT_RADIUS);
        drummer.getUnitGrid().scan(scan, UnitGrid.toGridCoordinate(drummer.getPositionX()),
                UnitGrid.toGridCoordinate(drummer.getPositionY()));
        boolean mend = r >= 1 && drummer.nextBeat() % 2 == 0;
        for (Unit u : scan.friends) {
            if (u.isDead())
                continue;
            u.drum(BEAT_LASTS, r);
            if (mend)
                u.heal(1);
        }
        if (scan.enemies > 0)
            gain(drummer, XP_HIT);
    }

    /** The drummer's scan: his tribe's warriors around him, and whether enemies are near. */
    private static final class Beat implements ScanFilter {
        final @NonNull Unit drummer;
        final int radius;
        final List<Unit> friends = new ArrayList<>();
        int enemies;

        Beat(@NonNull Unit drummer, int radius) {
            this.drummer = drummer;
            this.radius = radius;
        }

        @Override
        public int getMinRadius() {
            return 0;
        }

        @Override
        public int getMaxRadius() {
            return radius;
        }

        @Override
        public boolean filter(int grid_x, int grid_y, Occupant occ) {
            if (!(occ instanceof Unit u) || u.isDead())
                return false;
            Player me = drummer.getOwnerNoCheck();
            if (u.getOwnerNoCheck() == me) {
                if (u != drummer && u.isWarrior() && !friends.contains(u))
                    friends.add(u);
            } else if (me.isEnemy(u.getOwnerNoCheck()))
                enemies++;
            return false;
        }
    }
}
