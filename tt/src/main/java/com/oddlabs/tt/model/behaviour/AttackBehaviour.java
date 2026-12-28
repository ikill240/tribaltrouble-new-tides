package com.oddlabs.tt.model.behaviour;

import com.oddlabs.tt.model.weapon.CourageAttacks;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.Ship;
import com.oddlabs.tt.model.ShipAllocation;
import com.oddlabs.tt.model.Unit;

import org.jspecify.annotations.NonNull;

public final class AttackBehaviour implements Behaviour {
    private static final float BASE_SECONDS_PER_ATTACK = 2f;

    enum AttackState {
        THROWING,
        RELEASED
    }

    private final @NonNull Selectable<?> target;
    private final @NonNull Unit unit;
    private final ShipAllocation allocation;
    private final Ship ship;
    private final float seconds_per_attack;
    private final boolean courage; // the Chief's Courage was on him when he drew back his arm
    private float anim_time;
    private @NonNull AttackState state = AttackState.THROWING;

    public AttackBehaviour(@NonNull Unit unit, @NonNull Selectable<?> target) {
        this.unit = unit;
        if (target instanceof Building t) {
            this.target = t.getBase();
        } else {
            this.target = target;
        }
        this.allocation = null;
        this.ship = null;
        this.courage = unit.isUnderChiefsCourage();
        this.seconds_per_attack = BASE_SECONDS_PER_ATTACK / unit.getCourageAttackSpeedMultiplier();
        anim_time = unit.getWeaponFactory().getSecondsPerRelease(1f / seconds_per_attack);
        unit.switchAnimation(1f / seconds_per_attack, Unit.Animation.THROWING);
    }

    public AttackBehaviour(@NonNull Unit unit, @NonNull Selectable target, ShipAllocation allocation, Ship ship) {
        this.unit = unit;
        if (target instanceof Building t) {
            this.target = t.getBase();
        } else {
            this.target = target;
        }
        this.ship = ship;
        this.allocation = allocation;
        this.courage = unit.isUnderChiefsCourage();
        this.seconds_per_attack = BASE_SECONDS_PER_ATTACK / unit.getCourageAttackSpeedMultiplier();
        anim_time = unit.getWeaponFactory().getSecondsPerRelease(1f / seconds_per_attack);
        unit.switchAnimation(1f / seconds_per_attack, Unit.Animation.THROWING);
    }

    @Override
    public boolean isBlocking() {
        return true;
    }

    @Override
    public @NonNull State animate(float t) {

        if (ship != null && unit.isMounted()) {
            allocation.updateFinal(unit, ship);
        }

        return switch (state) {
            case THROWING -> {
                updateAttack(t);
                if (anim_time <= 0) {
                    float factor = (unit.isMounted() ? 3f : 1f) * unit.getCourageCombatMultiplier();
                    if (!courage || !CourageAttacks.strike(unit, target, factor))
                        unit.getWeaponFactory().attack(unit, target, factor);
                    if (unit.isDead())
                        yield State.DONE; // struck down by its own blow (the target's thorns, say)

                    anim_time += seconds_per_attack - unit.getWeaponFactory().getSecondsPerRelease(
                            1f / seconds_per_attack);
                    state = AttackState.RELEASED;
                }
                yield State.UNINTERRUPTIBLE;
            }
            case RELEASED -> {
                updateAttack(t);
                yield anim_time > 0 ? State.UNINTERRUPTIBLE : State.DONE;
            }
        };
    }

    private void updateAttack(float t) {
        anim_time -= t;
        unit.aimAtTarget(target);
    }

    /** What is being attacked (for the view: strike effects). */
    public @NonNull Selectable<?> getTarget() {
        return target;
    }

    @Override
    public void forceInterrupted() {
    }
}
