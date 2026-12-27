package com.oddlabs.tt.model;

import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.pathfinder.ScanFilter;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.NonNull;

/**
 * Extended rules: a finished Shrine heals its owner's units and repairs its owner's finished buildings around it,
 * every few seconds. The grid scan order is fixed, so the effect is deterministic.
 */
final class ShrineAura implements ScanFilter {
    static final float PERIOD = 2f; // seconds between pulses
    static final int RADIUS = 7; // grid cells
    static final int UNIT_HEAL = 1;
    static final int BUILDING_REPAIR = 3;

    private final @NonNull LandBuilding shrine;
    private final List<Selectable<?>> found = new ArrayList<>();
    private float time;

    ShrineAura(@NonNull LandBuilding shrine) {
        this.shrine = shrine;
    }

    void animate(float t) {
        time += t;
        if (time < PERIOD)
            return;
        time -= PERIOD;
        found.clear();
        shrine.getUnitGrid().scan(this, shrine.getGridX(), shrine.getGridY());
        int blessing = shrine.getOwner().getUpgradeLevel(ResearchContainer.BLESSING);
        for (Selectable<?> s : found) {
            if (s.isDead())
                continue;
            if (s instanceof Unit u) {
                u.heal(UNIT_HEAL + blessing);
            } else if (s instanceof LandBuilding b) {
                if (b.isPlaced() && b.isComplete() && b.isDamaged())
                    b.repair(BUILDING_REPAIR);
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
        return RADIUS + 2 * shrine.getOwner().getUpgradeLevel(ResearchContainer.BLESSING);
    }

    @Override
    public boolean filter(int grid_x, int grid_y, Occupant occ) {
        if (occ instanceof Selectable<?> s && !s.isDead() && s.getOwnerNoCheck() == shrine.getOwnerNoCheck()
                && !found.contains(s))
            found.add(s);
        return false;
    }
}
