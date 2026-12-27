package com.oddlabs.tt.model.behaviour;

import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
import org.jspecify.annotations.NonNull;

public final class HuntController extends Controller {
    private final @NonNull Selectable<?> target;
    private final @NonNull Unit unit;
    private boolean ordered; // the player's own order to attack this building

    public HuntController(@NonNull Unit unit, @NonNull Selectable<?> target) {
        super(1);
        this.unit = unit;
        this.target = target;
    }

    private boolean canAttack() {
        return unit.isCloseEnough(unit.getRange(target), target);
    }

    // Needed by the fable/ultra AI packages (Military.java, Micro.java, MilitaryManager.java,
    // CorpsManager.java) to check what a unit is currently hunting.
    public @NonNull Selectable<?> getTarget() {
        return target;
    }

    /**
     * Marks a hunt the player ordered on a building: the warrior keeps at it and isn't drawn off by the warriors
     * round it (CounterTargeting leaves it alone).
     */
    public @NonNull HuntController ordered() {
        ordered = true;
        return this;
    }

    public boolean isOrdered() {
        return ordered;
    }

    @Override
    public void decide() {
        if (target.isDead()) {
            unit.popController();
        } else if (canAttack()) {
            unit.setBehaviour(new AttackBehaviour(unit, target));
            resetGiveUpCounter(0);
        } else if (!shouldGiveUp(0)) {
            unit.setBehaviour(new WalkBehaviour(unit, target, unit.getRange(target), false));
        } else
            unit.popController();
    }
}
