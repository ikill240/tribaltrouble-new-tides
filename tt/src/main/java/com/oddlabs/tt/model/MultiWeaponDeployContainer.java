package com.oddlabs.tt.model;

/**
 * Extended rules: a deploy order whose unit needs more than one weapon (the Champion needs two iron weapons).
 * Same bookkeeping as DeployContainer, with the weapons reserved and returned in multiples.
 */
public final class MultiWeaponDeployContainer extends DeployContainer {
    private final int weapons_per_unit;

    public MultiWeaponDeployContainer(Building building, float seconds_per_deploy, DeployType deploy_type,
            Class<?> supply_type, int weapons_per_unit) {
        super(building, seconds_per_deploy, deploy_type, supply_type);
        this.weapons_per_unit = weapons_per_unit;
    }

    @Override
    public void orderSupply(int orders) {
        int capped_amount = capAmount(orders);
        int result = -building.getUnitContainer().capAmount(-capped_amount);
        SupplyContainer weapons = building.getSupplyContainer(supply_type);
        if (result > 0) {
            result = Math.min(result, weapons.getNumSupplies() / weapons_per_unit);
            if (result > 0) {
                weapons.prepareDeploy(result * weapons_per_unit);
                building.getUnitContainer().prepareDeploy(result);
            }
            orderSupply(result, orders);
        } else {
            orderSupply(result, orders);
            building.getUnitContainer().prepareDeploy(result);
            // cancelled orders give their weapons back, as far as the store has room
            int give_back = Math.min(-result * weapons_per_unit,
                    weapons.getMaxSupplyCount() - weapons.getNumSupplies());
            if (give_back > 0)
                weapons.prepareDeploy(-give_back);
        }
    }

    public int getWeaponsPerUnit() {
        return weapons_per_unit;
    }
}
