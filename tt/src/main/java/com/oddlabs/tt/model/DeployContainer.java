package com.oddlabs.tt.model;

public class DeployContainer extends SupplyContainer {
    protected final Building building;
    protected final DeployType deploy_type;
    protected final Class<?> supply_type;
    protected final float seconds_per_deploy;

    protected float time = 0;
    protected int num_orders = 0;


    /** How long one takes, and what each one uses (the reference). */
    public final float getSecondsPerDeploy() {
        return seconds_per_deploy;
    }

    public final Class<?> getDeploySupplyType() {
        return supply_type;
    }

    public DeployContainer(Building building, float seconds_per_deploy, DeployType deploy_type, Class<?> supply_type) {
        super(Integer.MAX_VALUE);
        this.building = building;
        this.seconds_per_deploy = seconds_per_deploy;
        this.deploy_type = deploy_type;
        this.supply_type = supply_type;
    }

    public void orderSupply(int orders) {
        int capped_amount = capAmount(orders);
        int result = -building.getUnitContainer().capAmount(-capped_amount);
        if (supply_type != null)
            result = -building.getSupplyContainer(supply_type).capAmount(-result);
        if (result > 0) {
            if (supply_type != null)
                building.getSupplyContainer(supply_type).prepareDeploy(result);
            building.getUnitContainer().prepareDeploy(result);
            orderSupply(result, orders);
        } else {
            orderSupply(result, orders);
            building.getUnitContainer().prepareDeploy(result);
            if (supply_type != null) {
                SupplyContainer supply_container = building.getSupplyContainer(supply_type);
                if (!supply_container.isSupplyFull())
                    supply_container.prepareDeploy(result);
            }
        }
    }

    protected void orderSupply(int amount, int orders) {
        increaseSupply(amount);
        num_orders += orders;
    }

    public Building getBuilding() {
        return building;
    }

    public int getNumOrders() {
        return num_orders;
    }

    public void deploy(float amount) {
        time += amount * drillMultiplier(); // Drill Yard (x1 without it)
        if (time >= seconds_per_deploy) {
            time = 0;
            increaseSupply(-1);
            doDeploy();
        }
    }

    /** Extended rules: warriors are trained faster with the Drill Yard upgrade. */
    protected final float drillMultiplier() {
        if (!building.getOwner().getWorld().isExtended())
            return 1f;
        int level = building.getOwner().getUpgradeLevel(ResearchContainer.DRILL);
        if (level == 0)
            return 1f;
        DeployType d = deploy_type;
        boolean warrior = d == DeployType.ROCK_WARRIOR || d == DeployType.IRON_WARRIOR || d == DeployType.RUBBER_WARRIOR
                || d == DeployType.CHAMPION || d == DeployType.SCOUT || d == DeployType.SHAMAN
                || d == DeployType.SLINGER
                || d == DeployType.MELEE_LIGHT || d == DeployType.MELEE_HEAVY || d == DeployType.UNIQUE_1
                || d == DeployType.UNIQUE_2 || d == DeployType.CRYSTAL_WARRIOR || d == DeployType.DIAMOND_GUARD
                || d == DeployType.UNIQUE_3 || d == DeployType.ELITE_1 || d == DeployType.ELITE_2
                || d == DeployType.ELITE_3
                || d == DeployType.SPINNER;
        return warrior ? 1f + .25f * level : 1f;
    }

    protected void doDeploy() {
        switch (deploy_type) {
            case ROCK_WARRIOR:
                building.createArmy(0, 1, 0, 0);
                break;
            case IRON_WARRIOR:
                building.createArmy(0, 0, 1, 0);
                break;
            case RUBBER_WARRIOR:
                building.createArmy(0, 0, 0, 1);
                break;
            case PEON:
                building.createArmy(1, 0, 0, 0);
                break;
            case PEON_HARVEST_TREE:
                building.createHarvesters(1, 0, 0, 0);
                break;
            case PEON_TRANSPORT_TREE:
                building.createTransporters(1, 0, 0, 0);
                break;
            case PEON_HARVEST_ROCK:
                building.createHarvesters(0, 1, 0, 0);
                break;
            case PEON_TRANSPORT_ROCK:
                building.createTransporters(0, 1, 0, 0);
                break;
            case PEON_HARVEST_IRON:
                building.createHarvesters(0, 0, 1, 0);
                break;
            case PEON_TRANSPORT_IRON:
                building.createTransporters(0, 0, 1, 0);
                break;
            case PEON_HARVEST_RUBBER:
                building.createHarvesters(0, 0, 0, 1);
                break;
            case PEON_TRANSPORT_RUBBER:
                building.createTransporters(0, 0, 0, 1);
                break;
            case CHAMPION:
                building.createUnits(Race.UNIT_CHAMPION, 1);
                break;
            case SCOUT:
                building.createUnits(Race.UNIT_SCOUT, 1);
                break;
            case SHAMAN:
                building.createUnits(Race.UNIT_SHAMAN, 1);
                break;
            case SLINGER:
                building.createUnits(Race.UNIT_SLINGER, 1);
                break;
            case MELEE_LIGHT:
                building.createUnits(Race.UNIT_MELEE_LIGHT, 1);
                break;
            case MELEE_HEAVY:
                building.createUnits(Race.UNIT_MELEE_HEAVY, 1);
                break;
            case UNIQUE_1:
                building.createUnits(Race.UNIT_UNIQUE_1, 1);
                break;
            case UNIQUE_2:
                building.createUnits(Race.UNIT_UNIQUE_2, 1);
                break;
            case CRYSTAL_WARRIOR:
                building.createUnits(Race.UNIT_CRYSTAL, 1);
                break;
            case DIAMOND_GUARD:
                building.createUnits(Race.UNIT_DIAMOND, 1);
                break;
            case UNIQUE_3:
                building.createUnits(Race.UNIT_UNIQUE_3, 1);
                break;
            case MINOR_GOD:
                building.createUnits(Race.UNIT_MINOR_GOD, 1);
                break;
            case MAJOR_GOD:
                building.createUnits(Race.UNIT_MAJOR_GOD, 1);
                break;
            case ELITE_1:
                building.createUnits(Race.UNIT_ELITE_1, 1);
                break;
            case ELITE_2:
                building.createUnits(Race.UNIT_ELITE_2, 1);
                break;
            case ELITE_3:
                building.createUnits(Race.UNIT_ELITE_3, 1);
                break;
            case SPINNER:
                building.createUnits(Race.UNIT_SPINNER, 1);
                break;
            case PEON_HARVEST_GOLD:
            case PEON_HARVEST_CRYSTAL:
            case PEON_HARVEST_HERBS:
            case PEON_HARVEST_COAL:
                if (building instanceof LandBuilding land)
                    land.createRareHarvesters(
                            ExtendedResources.RARE[deploy_type.ordinal() - DeployType.PEON_HARVEST_GOLD.ordinal()], 1);
                break;
            case PEON_HARVEST_DIAMOND:
                if (building instanceof LandBuilding land)
                    land.createRareHarvesters(DiamondSupply.class, 1);
                break;
            default: // upgrades and research do their own work
                break;
        }
    }

    /** Whether what is ordered here are people, who count towards the tribe's limit. */
    public boolean countsPeople() {
        return true;
    }

    @Override
    public int increaseSupply(int amount) {
        int result = building.getOwner().getUnitCountContainer().increaseSupply(amount);
        assert result == amount;
        return super.increaseSupply(amount);
    }

    public float getBuildProgress() {
        return time / seconds_per_deploy;
    }
}
