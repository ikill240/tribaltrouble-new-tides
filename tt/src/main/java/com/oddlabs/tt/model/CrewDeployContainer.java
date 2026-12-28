package com.oddlabs.tt.model;

import java.util.ArrayList;

/** Lets the New Tides warriors of a ship's crew ashore, one kind each. */
public class CrewDeployContainer extends ShipDeployContainer {

    public static final DeployType[] TYPES = new DeployType[]{DeployType.CHAMPION, DeployType.SCOUT, DeployType.SHAMAN, DeployType.SLINGER, DeployType.MELEE_LIGHT, DeployType.MELEE_HEAVY, DeployType.UNIQUE_1, DeployType.UNIQUE_2, DeployType.UNIQUE_3, DeployType.CRYSTAL_WARRIOR, DeployType.DIAMOND_GUARD, DeployType.ELITE_1, DeployType.ELITE_2, DeployType.ELITE_3, DeployType.SPINNER,
    };
    public static final int[] UNITS = new int[]{Race.UNIT_CHAMPION, Race.UNIT_SCOUT, Race.UNIT_SHAMAN, Race.UNIT_SLINGER, Race.UNIT_MELEE_LIGHT, Race.UNIT_MELEE_HEAVY, Race.UNIT_UNIQUE_1, Race.UNIT_UNIQUE_2, Race.UNIT_UNIQUE_3, Race.UNIT_CRYSTAL, Race.UNIT_DIAMOND, Race.UNIT_ELITE_1, Race.UNIT_ELITE_2, Race.UNIT_ELITE_3, Race.UNIT_SPINNER,
    };
    public final int unit;

    public CrewDeployContainer(Ship ship, DeployType type, int unit) {
        super(ship, 0.75f, type, null, false);
        this.unit = unit;
    }

    /** How many of the kind are aboard. */
    public int aboard() {
        UnitTemplate t = ship.getOwner().getRace().getUnitTemplate(unit);
        int n = 0;
        for (Unit u : ship.getShipHR().crew()) {
            if (!u.isDead() && u.getTemplate() == t) {
                n++;
            }
        }
        return n;
    }

    public void orderSupply(int orders) {
        int n = orders > 0 ? Math.min(orders, aboard() - getNumSupplies()) : Math.max(orders, -getNumSupplies());
        orderSupply(n, orders);
    }

    public void doDeploy() {
        UnitTemplate t = ship.getOwner().getRace().getUnitTemplate(unit);
        for (Unit u : new ArrayList<>(ship.getShipHR().crew())) {
            if (!u.isDead() && u.getTemplate() == t) {
                ship.landUnit(u);
                return;
            }
        }
    }
}
