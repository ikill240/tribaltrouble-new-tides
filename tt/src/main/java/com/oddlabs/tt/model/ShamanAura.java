package com.oddlabs.tt.model;

import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.pathfinder.ScanFilter;
import com.oddlabs.tt.pathfinder.UnitGrid;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.NonNull;

/**
 * Extended rules: the magic of the Natives' Shaman and the Vikings' Skald, around them every few seconds. The Shaman
 * heals the tribe's units nearby; the Skald's battle song makes them a little faster, quicker to throw and harder to
 * hit (the same stackable buff as the Chief's Courage). Fixed grid scan order: deterministic.
 */
final class ShamanAura implements ScanFilter {
    static final float PERIOD = 3f; // seconds between pulses
    static final int RADIUS = 5; // grid cells
    static final int HEAL = 1;

    private final @NonNull Unit caster;
    private final boolean skald;
    private final List<Unit> found = new ArrayList<>();
    private float time;

    ShamanAura(@NonNull Unit caster, boolean skald) {
        this.caster = caster;
        this.skald = skald;
    }

    void animate(float t) {
        time += t;
        if (time < PERIOD)
            return;
        time -= PERIOD;
        found.clear();
        caster.getUnitGrid().scan(this, UnitGrid.toGridCoordinate(caster.getPositionX()),
                UnitGrid.toGridCoordinate(caster.getPositionY()));
        for (Unit u : found) {
            if (u.isDead())
                continue;
            if (skald)
                u.applyCourageBuff(PERIOD, 1.15f, 0f, 1.2f, 1.1f, 0f);
            else
                u.heal(HEAL);
        }
        found.clear();
    }

    @Override
    public int getMinRadius() {
        return 0;
    }

    @Override
    public int getMaxRadius() {
        return RADIUS;
    }

    @Override
    public boolean filter(int grid_x, int grid_y, Occupant occ) {
        if (occ instanceof Unit u && u != caster && !u.isDead() && u.getOwnerNoCheck() == caster.getOwnerNoCheck()
                && !found.contains(u))
            found.add(u);
        return false;
    }
}
