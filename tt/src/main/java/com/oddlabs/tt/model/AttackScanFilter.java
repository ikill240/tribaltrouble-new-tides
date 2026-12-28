package com.oddlabs.tt.model;

import com.oddlabs.tt.fog.FogOfWar;
import com.oddlabs.tt.pathfinder.Occupant;
import com.oddlabs.tt.player.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

public final class AttackScanFilter implements TargetPickingScanFilter {
    public enum Priority {
        NONE(0),
        QUARTERS(1),
        ARMORY(1),
        TOWER(2),
        PEON(3),
        WARRIOR(4),
        SHIP(5);

        public final int value;

        Priority(int value) {
            this.value = value;
        }
    }

    public static final int UNIT_RANGE = 8;
    public static final int TOWER_RANGE = (int) (RacesResources.THROW_RANGE + MountUnitContainer.ATTACK_RANGE_INCREASE);

    private final int max_range;

    private final @NonNull Player owner;
    private final boolean extended;

    private @Nullable Selectable<?> target = null;
    private @NonNull Priority target_priority = Priority.NONE;

    public AttackScanFilter(@NonNull Player owner, int max_range) {
        this.owner = owner;
        this.max_range = max_range;
        this.extended = owner.getWorld().isExtended();
    }

    public @Nullable Selectable<?> removeTarget() {
        Selectable<?> result = target;
        target = null;
        target_priority = Priority.NONE;
        return result;
    }

    @Override
    public int getMinRadius() {
        return 1;
    }

    @Override
    public int getMaxRadius() {
        return max_range;
    }

    @Override
    public boolean filter(int grid_x, int grid_y, @NonNull Occupant occ) {
        if (occ instanceof Selectable<?> s && !s.isDead() && owner.isEnemy(s.getOwner())
                && !FogOfWar.unnoticed(owner, s)) {
            Priority priority = s.getAttackPriority();
            if (extended && priority == Priority.SHIP) // New Tides: a ship is no better than the workers for people
                priority = max_range > TOWER_RANGE ? Priority.WARRIOR : Priority.PEON; // ashore, as good as a warrior for a crew
            if (target_priority.value < priority.value) {
                target_priority = priority;
                target = s;
            }
        }
        return false;
    }
}
