package com.oddlabs.tt.model;

import com.oddlabs.tt.player.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * Extended rules: what is wearing a unit or building down over time - poison (herbs: the Natives' Blowgunner and
 * Poison Tips), fire (coal: the Vikings' Fire Thrower, Fire Axes and Fire Storm) and the Spirit Lodge's slowing ward.
 * Each burning or poisoned holder takes {@code damage} every {@link #PERIOD} seconds while it lasts; damage is put
 * down to the player who caused it. Created on first use, so the classic rules never see one.
 */
public final class Afflictions {
    public static final float PERIOD = 1.5f;
    // spreading (TT2): each tick a fire / poison may catch the nearest enemy (of whoever set it) close by, with a
    // part of what is left of it, so a chain dies out; a burning or poisoned building chokes the units inside
    private static final float FIRE_SPREAD = .4f;
    private static final float POISON_SPREAD = .3f;
    private static final float SPREAD_KEEP = .6f;
    private static final float SPREAD_REACH = 2.5f; // metres beyond the holder's own size
    private static final float OCCUPANT_CHOKE = .3f;

    private float poison_time;
    private float burn_time;
    private float slow_time;
    private float poison_tick;
    private float burn_tick;
    private int burn_damage = 1;
    private @Nullable Player poison_by;
    private @Nullable Player burn_by;

    public void poison(float seconds, @NonNull Player by) {
        if (seconds > poison_time)
            poison_time = seconds;
        poison_by = by;
    }

    public void burn(float seconds, int damage_per_tick, @NonNull Player by) {
        if (seconds > burn_time)
            burn_time = seconds;
        burn_damage = Math.max(1, damage_per_tick);
        burn_by = by;
    }

    /**
     * Only for buildings: iced over. The harder the weapon, the more of the brittle walls it takes
     * (ExtendedCombat.brittle); fire eats the ice twice as fast, but bites deeper while it lasts.
     */
    public float freeze_time;

    public void freeze(float seconds) {
        if (seconds > freeze_time) {
            freeze_time = seconds;
        }
    }

    public boolean isFrozen() {
        return freeze_time > 0f;
    }

    public void slow(float seconds) {
        if (seconds > slow_time)
            slow_time = seconds;
    }

    public boolean isPoisoned() {
        return poison_time > 0f;
    }

    public boolean isBurning() {
        return burn_time > 0f;
    }

    public boolean isSlowed() {
        return slow_time > 0f;
    }

    public float speedMultiplier() {
        return slow_time > 0f ? .7f : 1f;
    }

    /** Water puts a fire out. */
    public void douse() {
        burn_time = 0f;
    }

    public void cure() {
        poison_time = 0f;
        burn_time = 0f;
    }

    /** Advances the clocks and hits target for each tick of poison / fire that came due. */
    public void animate(float t, @NonNull Selectable<?> target) {
        if (slow_time > 0f)
            slow_time -= t;
        if (freeze_time > 0f)
            freeze_time -= burn_time > 0f ? 2f * t : t;
        if (poison_time > 0f) {
            poison_time -= t;
            poison_tick += t;
            if (poison_tick >= PERIOD) {
                poison_tick -= PERIOD;
                if (!target.isDead() && poison_by != null) {
                    target.hit(1, 0f, 0f, poison_by);
                    spread(target, false);
                }
            }
        } else
            poison_tick = 0f;
        if (burn_time > 0f && !target.isDead()) {
            burn_time -= t;
            burn_tick += t;
            if (burn_tick >= PERIOD) {
                burn_tick -= PERIOD;
                if (!target.isDead() && burn_by != null) {
                    target.hit((freeze_time > 0f && (target instanceof LandBuilding ice) ? ExtendedCombat.brittle(ice,
                            burn_damage, 1.1f) : burn_damage), 0f, 0f, burn_by);
                    spread(target, true);
                }
            }
        } else
            burn_tick = 0f;
    }

    /** One tick of fire / poison on target may catch a neighbour, and chokes the units inside a building. */
    private void spread(@NonNull Selectable<?> target, boolean fire) {
        Player by = fire ? burn_by : poison_by;
        if (by == null || target.isDead())
            return;
        var world = by.getWorld();
        if (target instanceof LandBuilding b && world.getRandom().nextFloat() < OCCUPANT_CHOKE)
            ExtendedCombat.killOccupants(b, by.isEnemy(b.getOwner()) ? by : null, 1f, 1);
        float left = (fire ? burn_time : poison_time) * SPREAD_KEEP;
        if (left < PERIOD || world.getRandom().nextFloat() >= (fire ? FIRE_SPREAD : POISON_SPREAD))
            return;
        float reach = target.getSize() + SPREAD_REACH;
        com.oddlabs.tt.pathfinder.FindOccupantFilter<Unit> units = new com.oddlabs.tt.pathfinder.FindOccupantFilter<>(
                target.getPositionX(), target.getPositionY(), reach, target, Unit.class);
        world.getUnitGrid().scan(units, target.getGridX(), target.getGridY());
        com.oddlabs.tt.pathfinder.FindOccupantFilter<LandBuilding> buildings = new com.oddlabs.tt.pathfinder.FindOccupantFilter<>(
                target.getPositionX(), target.getPositionY(), reach + 3f, target, LandBuilding.class);
        world.getUnitGrid().scan(buildings, target.getGridX(), target.getGridY());
        java.util.List<Selectable<?>> near = new java.util.ArrayList<>();
        for (Unit u : units.getResult())
            near.add(u);
        for (LandBuilding lb : buildings.getResult())
            near.add(lb);
        Selectable<?> best = null;
        float best_d = Float.MAX_VALUE;
        for (Selectable<?> s : near) {
            if (s == target || s.isDead() || !by.isEnemy(s.getOwner()))
                continue;
            if (s instanceof Unit u && (u.isMounted() || (fire ? u.isBurning() : u.isPoisoned())))
                continue;
            if (s instanceof LandBuilding lb && (fire ? lb.afflictions().isBurning() : lb.afflictions().isPoisoned()))
                continue;
            if (!(s instanceof Unit) && !(s instanceof LandBuilding))
                continue;
            float dx = s.getPositionX() - target.getPositionX(), dy = s.getPositionY() - target.getPositionY();
            float d = dx * dx + dy * dy;
            if (d < best_d) {
                best_d = d;
                best = s;
            }
        }
        if (best == null)
            return;
        Afflictions a = best instanceof Unit u ? u.afflictions() : ((LandBuilding) best).afflictions();
        if (fire)
            a.burn(left, burn_damage, by);
        else
            a.poison(left, by);
    }
}
