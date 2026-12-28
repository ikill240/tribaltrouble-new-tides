package com.oddlabs.tt.model.behaviour;

import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.Supply;
import com.oddlabs.tt.model.SupplyContainer;
import com.oddlabs.tt.model.Unit;
import com.oddlabs.tt.pathfinder.TargetTrackerAlgorithm;

/**
 * A peon with a load on its way from one store to another (Transfer without a rally point): to the nearest armory or
 * ship, to the next one when that is lost, full or out of reach. It goes in there when there is room for it.
 */
public class HaulController extends Controller {

    public Unit unit;
    public Building from;
    public Building store;
    public int changes;

    public Building getStore() {
        return store;
    }

    boolean next(Building except) {
        resetGiveUpCounters();
        if (++changes > 6) return false; // (nothing takes it: it keeps its load and stands by)
        store = StoreFinder.nearest(
                unit.getOwner(),
                unit.getSupplyContainer().getSupplyType(),
                except,
                unit.getGridX(),
                unit.getGridY()
        );
        return store != null;
    }

    public void decide() {
        if (unit.getSupplyContainer().getNumSupplies() == 0) {
            unit.popController();
            return;
        }
        if ((store == null || store.isDead()) && !next(from != null && !from.isDead() ? from : null)) {
            unit.popController();
            return;
        }
        Building door = store.getEntrance();
        if (
            unit.isCloseEnough(0f, door) ||
                    (door.getInteractDistance() > 0f && unit.isCloseEnough(door.getInteractDistance(), door))
        ) {
            Class<? extends Supply> type = unit.getSupplyContainer().getSupplyType();
            SupplyContainer c = store.getSupplyContainer(type);
            if (c != null) {
                int put = c.increaseSupply(unit.getSupplyContainer().getNumSupplies());
                unit.getSupplyContainer().increaseSupply(-put, type);
            }
            if (unit.getSupplyContainer().getNumSupplies() == 0) {
                if (door.getUnitContainer() != null && door.getUnitContainer().canEnter(unit)) unit.swapController(
                        new EnterController(unit, door)
                );
                else unit.popController();
                return;
            }
            Building full = store;
            if (!next(full)) {
                unit.popController();
                return;
            }
            door = store.getEntrance();
        } else if (shouldGiveUp(0)) {
            Building lost = store;
            if (!next(lost)) {
                unit.popController();
                return;
            }
            door = store.getEntrance();
        }
        unit.setBehaviour(
                new WalkBehaviour(
                        unit,
                        new TargetTrackerAlgorithm(unit.getUnitGrid(), door.getInteractDistance(), door),
                        false
                )
        );
    }

    public HaulController(Unit unit, Building from) {
        super(1);
        this.unit = unit;
        this.from = from;
    }
}
