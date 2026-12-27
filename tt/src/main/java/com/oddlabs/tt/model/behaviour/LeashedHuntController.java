package com.oddlabs.tt.model.behaviour;

import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.util.Target;
import org.jspecify.annotations.NonNull;

/**
 * Like HuntController, but also gives up - popping back to whatever pushed it, rather than
 * continuing to chase - once the target strays more than max_leash_distance from a fixed anchor
 * point. Used by WalkBehaviour's own mid-walk enemy scan (see its hunt_controller_factory field)
 * for controllers like GuardController that need chases triggered by that scan to still respect a
 * leash, rather than the plain HuntController WalkBehaviour otherwise always pushes, which has no
 * leash concept at all and would happily chase a fleeing target indefinitely far from wherever the
 * unit was actually supposed to be watching.
 */
public final class LeashedHuntController extends Controller {
    private final @NonNull Unit unit;
    private final @NonNull Selectable<?> target;
    private final @NonNull Target anchor;
    private final float max_leash_distance;

    public LeashedHuntController(@NonNull Unit unit, @NonNull Selectable<?> target, @NonNull Target anchor,
            float max_leash_distance) {
        super(1);
        this.unit = unit;
        this.target = target;
        this.anchor = anchor;
        this.max_leash_distance = max_leash_distance;
    }

    private boolean canAttack() {
        return unit.isCloseEnough(unit.getRange(target), target);
    }

    private boolean withinLeash() {
        float dx = target.getPositionX() - anchor.getPositionX();
        float dy = target.getPositionY() - anchor.getPositionY();
        return dx * dx + dy * dy <= max_leash_distance * max_leash_distance;
    }

    @Override
    public void decide() {
        if (target.isDead() || !withinLeash()) {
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
