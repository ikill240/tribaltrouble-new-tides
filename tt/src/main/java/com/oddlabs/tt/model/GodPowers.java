package com.oddlabs.tt.model;

import com.oddlabs.tt.landscape.Weather;
import com.oddlabs.tt.landscape.World;
import com.oddlabs.tt.pathfinder.FindOccupantFilter;
import com.oddlabs.tt.player.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The gods (TT2): one minor and one major god per tribe, trained at the armory once the race hall stands.
 * <ul>
 * <li>Every god grows with each kill: more hit points (and as many healed), harder blows, a bigger body (the
 * renderers scale by {@link Unit#getGodKills()}).</li>
 * <li>Natives' Jaguar Spirit (minor): every 12 s pounces on the nearest enemy within 10 m - a blow and a stun.</li>
 * <li>Vikings' Valkyrie (minor): every 14 s her cry heals the tribe's units around her and steels them for a
 * while.</li>
 * <li>Natives' Great Tiki (major): every 18 s hurls fire at the thickest knot of enemies within 14 m, setting them
 * alight.</li>
 * <li>Vikings' Thunder Lord (major): every 15 s strikes the nearest enemy within 16 m with lightning that leaps on
 * from unit to unit.</li>
 * <li>Both major gods call the weather: every 2 minutes or so a storm, a tornado, an earthquake, a hailstorm, a
 * meteor shower, a wildfire or a blizzard - seven times in ten over an enemy base, else over enemy units. Works with
 * or without the match's Weather option (without it, only the gods' events happen).</li>
 * </ul>
 * Deterministic: timers on the unit, the world's random, fixed scan order.
 */
public final class GodPowers {
    public static final int NONE = 0, MINOR = 1, MAJOR = 2;
    private static final int MINOR_HP_PER_KILL = 6;
    private static final int MAJOR_HP_PER_KILL = 10;
    private static final int MAX_DAMAGE_BONUS = 4;
    private static final float POWER_MINOR_JAGUAR = 12f, POWER_MINOR_VALKYRIE = 14f;
    private static final float POWER_MAJOR_TIKI = 18f, POWER_MAJOR_THUNDER = 15f;
    private static final float WEATHER_EVERY = 120f;
    private static final int[] SUMMONED = {Weather.STORM, Weather.TORNADO, Weather.QUAKE, Weather.HAIL, Weather.METEORS, Weather.WILDFIRE, Weather.BLIZZARD};

    private GodPowers() {
    }

    /** MINOR / MAJOR for a god, else NONE. */
    public static int kind(@NonNull Unit u) {
        Race race = u.getOwner().getRace();
        UnitTemplate t = u.getTemplate();
        if (t == race.getUnitTemplate(Race.UNIT_MINOR_GOD))
            return MINOR;
        if (t == race.getUnitTemplate(Race.UNIT_MAJOR_GOD))
            return MAJOR;
        return NONE;
    }

    /** Extra hit points from the kills so far. */
    public static int bonusHitPoints(@NonNull Unit u, int kind) {
        return u.getGodKills() * (kind == MAJOR ? MAJOR_HP_PER_KILL : MINOR_HP_PER_KILL);
    }

    /** Extra damage per blow: one more for every three kills (up to four). */
    public static int bonusDamage(@NonNull Unit u) {
        return Math.min(MAX_DAMAGE_BONUS, u.getGodKills() / 3);
    }

    /** How much bigger the god is drawn: 3 % per kill, up to 60 % (for the renderers). */
    public static float growth(@NonNull Unit u) {
        return 1f + Math.min(.6f, .03f * u.getGodKills());
    }

    /** A god struck the last blow. */
    public static void killed(@NonNull Unit god) {
        if (god.isDead())
            return;
        int before = god.getEffectiveMaxHitPoints();
        god.addGodKill();
        int gained = god.getEffectiveMaxHitPoints() - before;
        if (gained > 0)
            god.heal(gained);
    }

    /** Every tick, for a living god. */
    public static void animate(@NonNull Unit god, int kind, float t) {
        World world = god.getOwner().getWorld();
        boolean vik = ExtendedCombat.isVikings(god.getOwner());
        if (god.tickGodPower(
                t) >= (kind == MAJOR ? (vik ? POWER_MAJOR_THUNDER : POWER_MAJOR_TIKI) : (vik ? POWER_MINOR_VALKYRIE : POWER_MINOR_JAGUAR))) {
            boolean used = kind == MAJOR ? (vik ? thunder(god) : tikiFire(god)) : (vik ? valkyrie(god) : pounce(god));
            if (used)
                god.resetGodPower();
        }
        if (kind == MAJOR && god.tickGodWeather(t) >= WEATHER_EVERY) {
            if (summonWeather(god, world))
                god.resetGodWeather();
        }
    }

    // ---- the powers -------------------------------------------------------------------------------------------

    private static @NonNull List<Unit> enemiesNear(@NonNull Unit god, float radius) {
        FindOccupantFilter<Unit> filter = new FindOccupantFilter<>(god.getPositionX(), god.getPositionY(), radius, god,
                Unit.class);
        god.getOwner().getWorld().getUnitGrid().scan(filter, god.getGridX(), god.getGridY());
        List<Unit> list = new ArrayList<>();
        for (Unit u : filter.getResult())
            if (!u.isDead() && !u.isMounted() && god.getOwner().isEnemy(u.getOwner()))
                list.add(u);
        return list;
    }

    private static @Nullable Unit nearest(@NonNull Unit god, @NonNull List<Unit> units) {
        Unit best = null;
        float best_d = Float.MAX_VALUE;
        for (Unit u : units) {
            float dx = u.getPositionX() - god.getPositionX(), dy = u.getPositionY() - god.getPositionY();
            float d = dx * dx + dy * dy;
            if (d < best_d) {
                best_d = d;
                best = u;
            }
        }
        return best;
    }

    private static void strike(@NonNull Unit god, @NonNull Unit victim, int damage) {
        float dx = victim.getPositionX() - god.getPositionX(), dy = victim.getPositionY() - god.getPositionY();
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        victim.hit(damage, len > 0f ? dx / len : 0f, len > 0f ? dy / len : 1f, god.getOwner());
        if (victim.isDead())
            killed(god);
    }

    /** Jaguar Spirit: a pounce - two damage and a three-second stun on the nearest enemy close by. */
    private static boolean pounce(@NonNull Unit god) {
        Unit v = nearest(god, enemiesNear(god, 10f));
        if (v == null)
            return false;
        strike(god, v, 2 + bonusDamage(god));
        if (!v.isDead())
            v.stun(3f);
        return true;
    }

    /** Valkyrie: a war cry - the tribe's units around her get a hit point back and fight surer and faster for 6 s. */
    private static boolean valkyrie(@NonNull Unit god) {
        if (enemiesNear(god, 16f).isEmpty())
            return false;
        FindOccupantFilter<Unit> filter = new FindOccupantFilter<>(god.getPositionX(), god.getPositionY(), 8f, null,
                Unit.class);
        god.getOwner().getWorld().getUnitGrid().scan(filter, god.getGridX(), god.getGridY());
        for (Unit u : filter.getResult())
            if (!u.isDead() && !god.getOwner().isEnemy(u.getOwner())) {
                u.heal(1);
                u.applyCourageBuff(6f, 1.1f, 0f, 1.2f, 1.2f, 0f);
            }
        return true;
    }

    /** Great Tiki: fire hurled at the thickest knot of enemies - those within 4 m of it burn. */
    private static boolean tikiFire(@NonNull Unit god) {
        List<Unit> near = enemiesNear(god, 14f);
        Unit centre = null;
        int best = 0;
        for (Unit c : near) {
            int n = 0;
            for (Unit u : near) {
                float dx = u.getPositionX() - c.getPositionX(), dy = u.getPositionY() - c.getPositionY();
                if (dx * dx + dy * dy <= 16f)
                    n++;
            }
            if (n > best) {
                best = n;
                centre = c;
            }
        }
        if (centre == null)
            return false;
        for (Unit u : near) {
            float dx = u.getPositionX() - centre.getPositionX(), dy = u.getPositionY() - centre.getPositionY();
            if (dx * dx + dy * dy <= 16f) {
                u.afflictions().burn(6f, 1 + bonusDamage(god) / 2, god.getOwner());
                strike(god, u, 1);
            }
        }
        return true;
    }

    /** Thunder Lord: a bolt at the nearest enemy, leaping on to up to four more. */
    private static boolean thunder(@NonNull Unit god) {
        Unit v = nearest(god, enemiesNear(god, 16f));
        if (v == null)
            return false;
        World world = god.getOwner().getWorld();
        int damage = 3 + bonusDamage(god);
        strike(god, v, damage);
        Unit arc_from = v;
        for (Unit[] arc : ExtendedCombat.chainLightning(world, god.getOwner(), arc_from, damage, 4))
            if (arc[1].isDead())
                killed(god);
        Weather.bolt(world, v.getPositionX(), v.getPositionY());
        return true;
    }

    /** A weather event at the enemy: seven times in ten over a base (a quarters or armory), else over units. */
    private static boolean summonWeather(@NonNull Unit god, @NonNull World world) {
        Player me = god.getOwner();
        List<Selectable<?>> bases = new ArrayList<>();
        List<Selectable<?>> units = new ArrayList<>();
        for (Player p : world.getPlayers()) {
            if (p == me || !me.isEnemy(p) || !p.isAlive())
                continue;
            for (Selectable<?> s : p.getUnits().getSet()) {
                if (s.isDead())
                    continue;
                if (s instanceof Building b && (b.getAbilities().hasAbilities(Abilities.REPRODUCE)
                        || b.getAbilities().hasAbilities(Abilities.BUILD_ARMIES)))
                    bases.add(b);
                else if (s instanceof Unit u && !u.isMounted())
                    units.add(u);
            }
        }
        boolean at_base = !bases.isEmpty() && (units.isEmpty() || world.getRandom().nextFloat() < .7f);
        List<Selectable<?>> pool = at_base ? bases : units;
        if (pool.isEmpty())
            return false;
        // the nearest of the pool to the god, so the weather goes where the god's war is
        Selectable<?> at = null;
        float best = Float.MAX_VALUE;
        for (Selectable<?> s : pool) {
            float dx = s.getPositionX() - god.getPositionX(), dy = s.getPositionY() - god.getPositionY();
            float d = dx * dx + dy * dy;
            if (d < best) {
                best = d;
                at = s;
            }
        }
        int kind = SUMMONED[world.getRandom().nextInt(SUMMONED.length)];
        return world.summonWeather(kind, at.getPositionX(), at.getPositionY());
    }
}
