package com.oddlabs.tt.model.behaviour;

import com.oddlabs.tt.landscape.TreeSupply;
import com.oddlabs.tt.model.Abilities;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.Unit;
import org.jspecify.annotations.NonNull;

public final class RepairController extends Controller {
    private enum State {
        HARVEST,
        REPAIR
    }

    private final Building building;
    private final Unit unit;

    public RepairController(Unit unit, Building building) {
        super(State.values().length);
        this.unit = unit;
        this.building = building;
    }

    public Building getBuilding() {
        return building;
    }

    @Override
    public @NonNull String getKey() {
        return super.getKey() + "@" + building.getGridX() + "," + building.getGridY();
    }

    /**
     * Free-form rule: builders work from a couple of cells off the building, so a crowd of them doesn't queue
     * for the few cells next to it. 0 (next to it) in the classic rules.
     */
    private float reach() {
        return building.getOwner().getWorld().isFreeForm()
                || building.getOwner().getWorld().isExtended() ? building.getSize() + 1f : 0f;
    }

    private boolean inReach() {
        return (building.getOwner().getWorld().isFreeForm() || building.getOwner().getWorld().isExtended())
                && unit.isCloseEnough(reach(), building);
    }

    private static final float NEXT_SITE_RANGE = 40f;

    /**
     * Extended rules: a builder whose building is done and who has nothing else to do (no order queued, no order
     * underneath this one) goes on to the nearest of the tribe's buildings still to be built or repaired, if one is
     * within 40 m. Nearest first, then by grid position: deterministic.
     */
    private boolean nextSite() {
        if (!unit.getOwner().getWorld().isExtended() || unit.getQueuedOrderCount() > 0
                || unit.getPrimaryController() != this)
            return false;
        Building best = null;
        float best_d = NEXT_SITE_RANGE * NEXT_SITE_RANGE;
        for (com.oddlabs.tt.model.Selectable<?> s : unit.getOwner().getUnits().getSet()) {
            if (!(s instanceof com.oddlabs.tt.model.LandBuilding b) || b == building || b.isDead())
                continue;
            if (b.isComplete() && !b.isDamaged())
                continue;
            float dx = b.getPositionX() - unit.getPositionX(), dy = b.getPositionY() - unit.getPositionY();
            float d = dx * dx + dy * dy;
            if (d < best_d || d == best_d && best != null && (b.getGridY() < best.getGridY()
                    || b.getGridY() == best.getGridY() && b.getGridX() < best.getGridX())) {
                best_d = d;
                best = b;
            }
        }
        if (best == null)
            return false;
        unit.swapController(new RepairController(unit, best));
        return true;
    }

    @Override
    public void decide() {
        if (building.isDead()) {
            unit.popController();
        } else if (unit.getSupplyContainer().getSupplyType() == TreeSupply.class
                && unit.getSupplyContainer().getNumSupplies() > 0) {
                    resetGiveUpCounter(State.HARVEST.ordinal());
                    if (unit.isCloseEnough(0f, building) || inReach()) { // builders reach further
                        if (building.isDamaged()) {
                            unit.setBehaviour(new RepairBehaviour(unit, building));
                        } else if (building.isComplete() && nextSite()) { // done here - on to the nearest site
                            return;
                        } else if (building.getAbilities().hasAbilities(Abilities.SUPPLY_CONTAINER)
                                && unit.getOwner() == building.getOwner()) {
                                    unit.swapController(new EnterController(unit, building));
                                } else {
                                    unit.popController();
                                }
                    } else {
                        if (shouldGiveUp(State.REPAIR.ordinal())) {
                            if (WaitRetryController.applies(unit)) { // can't get to the site yet - wait and try again
                                resetGiveUpCounter(State.REPAIR.ordinal());
                                unit.pushController(new WaitRetryController(unit, WaitRetryController.delay(unit)));
                            } else
                                unit.popController();
                        } else {
                            unit.setBehaviour(new WalkBehaviour(unit, building, reach(), false));
                        }
                    }
                } else {
                    resetGiveUpCounter(State.REPAIR.ordinal());
                    if (!shouldGiveUp(State.HARVEST.ordinal())) {
                        unit.pushController(new HarvestController<>(unit, null, TreeSupply.class));
                    } else {
                        unit.popController();
                    }
                }
    }
}
