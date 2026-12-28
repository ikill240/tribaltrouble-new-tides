package com.oddlabs.tt.model;

import com.oddlabs.tt.pathfinder.FindOccupantFilter;
import org.jspecify.annotations.NonNull;

/**
 * The Dock (TT2): every couple of seconds it mends its owner's (and allies') ships close by. Fixed scan order, so
 * deterministic.
 */
final class DockAura {
    static final float PERIOD = 2f;
    static final float REACH = 30f; // metres: the ships that lie off the dock
    static final int REPAIR = 3;

    private final @NonNull LandBuilding dock;
    private float time;

    DockAura(@NonNull LandBuilding dock) {
        this.dock = dock;
    }

    void animate(float t) {
        time += t;
        if (time < PERIOD)
            return;
        time -= PERIOD;
        FindOccupantFilter<Ship> filter = new FindOccupantFilter<>(dock.getPositionX(), dock.getPositionY(), REACH,
                dock,
                Ship.class);
        dock.getUnitGrid().scan(filter, dock.getGridX(), dock.getGridY());
        for (Ship s : filter.getResult())
            if (!s.isDead() && s.isPlaced() && !dock.getOwner().isEnemy(s.getOwner()) && s.isDamaged())
                s.repair(REPAIR);
    }
}
