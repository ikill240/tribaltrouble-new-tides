package com.oddlabs.tt.model;

import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.pathfinder.ScanFilter;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Extended rules: the race halls' pull on the land around them, every couple of seconds (fixed scan order, so
 * deterministic).
 * <ul>
 * <li>Spirit Lodge (Natives): a spirit ward - enemy units close by are slowed, and your own are cured of poison and
 * fire.</li>
 * <li>Mead Hall (Vikings): a feast - your units close by get a hit point back and fight faster for a moment.</li>
 * </ul>
 */
final class HallAura implements ScanFilter {
    static final float PERIOD = 2f;
    static final int RADIUS = 8;

    private final @NonNull LandBuilding hall;
    private final boolean vikings;
    private final List<Selectable<?>> found = new ArrayList<>();
    private float time;

    HallAura(@NonNull LandBuilding hall, boolean vikings) {
        this.hall = hall;
        this.vikings = vikings;
    }

    void animate(float t) {
        time += t;
        if (time < PERIOD)
            return;
        time -= PERIOD;
        found.clear();
        hall.getUnitGrid().scan(this, hall.getGridX(), hall.getGridY());
        for (Selectable<?> s : found) {
            if (!(s instanceof Unit u) || u.isDead())
                continue;
            boolean friend = !hall.getOwner().isEnemy(u.getOwner());
            if (vikings) {
                if (friend) {
                    u.heal(1);
                    u.applyCourageBuff(PERIOD * .95f, 1f, 0f, 1.15f, 1f, 0f);
                }
            } else if (friend) {
                if (u.hasAfflictions())
                    u.afflictions().cure();
            } else {
                u.afflictions().slow(PERIOD + .5f);
            }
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
        if (occ instanceof Unit u && !u.isDead() && !found.contains(u))
            found.add(u);
        return false;
    }
}
