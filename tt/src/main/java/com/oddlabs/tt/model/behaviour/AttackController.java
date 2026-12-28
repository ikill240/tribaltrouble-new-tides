package com.oddlabs.tt.model.behaviour;

import com.oddlabs.tt.model.AttackScanFilter;
import com.oddlabs.tt.model.Selectable;
import com.oddlabs.tt.model.Ship;
import com.oddlabs.tt.model.ShipAllocation;
import com.oddlabs.tt.model.ShipProxy;
import com.oddlabs.tt.model.TowerAttackScanFilter;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.pathfinder.UnitGrid;
import org.jspecify.annotations.NonNull;

public final class AttackController extends Controller {

    private final Selectable<?> target;
    private final Unit unit;
    private boolean ordered;
    private final Ship ship;
    private final ShipAllocation allocation;

    public AttackController(Unit unit, Selectable<?> target) {
        super(0);
        this.unit = unit;
        this.target = target;
        this.ship = null;
        this.allocation = null;
    }

    public AttackController(Unit unit, Selectable<?> target, ShipAllocation allocation, Ship ship) {
        super(0);
        this.unit = unit;
        this.target = target;
        this.ship = ship;
        this.allocation = allocation;
    }

    /** Attacks the target its player named: a tower doesn't look for a better one between its throws. */
    public @NonNull AttackController ordered() {
        ordered = true;
        return this;
    }

    private boolean canAttack() {
        return unit.isCloseEnough(unit.getRange(target), target, UnitGrid.LAND) || unit.isCloseEnough(unit.getRange(
                target), target, UnitGrid.SEA);
    }

    // Needed by the ultra AI package (TowerManager.java) to check what a unit is currently
    // attacking.
    public Selectable<?> getTarget() {
        return target;
    }

    @Override
    public void decide() {
        if (target.isDead() || !canAttack()) {
            unit.popController();
        } else {
            // New Tides: a tower that found a ship first looks about after each throw - warriors that came up since go
            // before it
            if (!ordered && ship == null && unit.isMounted() && (target instanceof Ship || target instanceof ShipProxy)
                    && unit.getOwner().getWorld().isExtended()) {
                TowerAttackScanFilter look = new TowerAttackScanFilter(unit.getOwner(), AttackScanFilter.TOWER_RANGE);
                unit.scanVicinity(look);
                if (look.removeTarget() instanceof Unit better) {
                    unit.popController();
                    unit.pushController(new AttackController(unit, better));
                    return;
                }
            }
            unit.setBehaviour(new AttackBehaviour(unit, target, allocation, ship));
        }
    }
}
