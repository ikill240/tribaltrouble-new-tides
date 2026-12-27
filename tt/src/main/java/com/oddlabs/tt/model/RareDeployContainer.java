package com.oddlabs.tt.model;

/**
 * Extended rules: a race's unique unit, trained at the armory from a peon, a weapon and some of the new resources,
 * and only while the owner has a finished race hall (Spirit Lodge / Mead Hall). The resources are taken when the
 * order is placed and given back when it is cancelled, the same way the weapons are.
 */
public final class RareDeployContainer extends DeployContainer {
    private final int @org.jspecify.annotations.NonNull [] cost; // ExtendedResources.STORES order, per unit
    private final int required; // the building that must stand (the race hall, or a Forge)
    private final int weapons_per_unit;
    private int max_alive = Integer.MAX_VALUE; // one of each god per tribe

    /** At most this many of the unit alive or on order at once (the owner's, over all armories). */
    public RareDeployContainer limit(int max) {
        max_alive = max;
        return this;
    }

    /** The limit now: the elites' grows by one per level of Elite Ranks. */
    public int getLimit() {
        if (max_alive == Integer.MAX_VALUE)
            return max_alive;
        boolean elite = deploy_type == DeployType.ELITE_1 || deploy_type == DeployType.ELITE_2
                || deploy_type == DeployType.ELITE_3;
        return elite ? max_alive + building.getOwner().getUpgradeLevel(ResearchContainer.ELITE_RANKS) : max_alive;
    }

    /** How many more the limit allows. */
    public int room() {
        if (max_alive == Integer.MAX_VALUE)
            return Integer.MAX_VALUE;
        var owner = building.getOwner();
        int unit = switch (deploy_type) {
            case MINOR_GOD -> Race.UNIT_MINOR_GOD;
            case MAJOR_GOD -> Race.UNIT_MAJOR_GOD;
            case ELITE_1 -> Race.UNIT_ELITE_1;
            case ELITE_2 -> Race.UNIT_ELITE_2;
            case ELITE_3 -> Race.UNIT_ELITE_3;
            default -> -1;
        };
        int limit = getLimit(); // the elites' limit grows with Elite Ranks
        int n = 0;
        UnitTemplate t = unit >= 0 ? owner.getRace().getUnitTemplate(unit) : null;
        for (Selectable<?> s : owner.getUnits().getSet()) {
            if (t != null && s instanceof Unit u && !u.isDead() && u.getTemplate() == t)
                n++;
            else if (s instanceof Building b && !b.isDead() && b.getDeployContainer(deploy_type) != null)
                n += b.getDeployContainer(deploy_type).getNumSupplies();
        }
        return Math.max(0, limit - n);
    }

    public RareDeployContainer(Building building, float seconds_per_deploy, DeployType deploy_type,
            Class<?> weapon_type, int[] cost) {
        this(building, seconds_per_deploy, deploy_type, weapon_type, 1, cost, Race.BUILDING_HALL);
    }

    /** weapons weapons of weapon_type and cost per unit, while a finished required building stands. */
    public RareDeployContainer(Building building, float seconds_per_deploy, DeployType deploy_type,
            Class<?> weapon_type, int weapons, int[] cost, int required) {
        super(building, seconds_per_deploy, deploy_type, weapon_type);
        this.cost = cost;
        this.required = required;
        this.weapons_per_unit = Math.max(1, weapons);
    }

    public int getWeaponsPerUnit() {
        return weapons_per_unit;
    }

    public int getRequiredBuilding() {
        return required;
    }

    public int[] getCost() {
        return cost;
    }

    /** How many more could be paid for from this armory's stores right now. */
    public int affordable() {
        int n = Integer.MAX_VALUE;
        for (int i = 0; i < cost.length; i++) {
            if (cost[i] <= 0)
                continue;
            SupplyContainer c = building.getSupplyContainer(ExtendedResources.STORES[i]);
            n = Math.min(n, c == null ? 0 : c.getNumSupplies() / cost[i]);
        }
        return n;
    }

    public boolean hallReady() {
        return has(building.getOwner(), required); // the hall or a Forge
    }

    public static boolean hasHall(com.oddlabs.tt.player.Player owner) {
        return has(owner, Race.BUILDING_HALL);
    }

    /** A finished building of the given kind stands. */
    public static boolean has(com.oddlabs.tt.player.Player owner, int template_id) {
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.isPlaced() && b.isComplete()
                    && b.getTemplate().getTemplateID() == template_id)
                return true;
        return false;
    }

    @Override
    public void orderSupply(int orders) {
        int capped_amount = capAmount(orders);
        int result = -building.getUnitContainer().capAmount(-capped_amount);
        SupplyContainer weapons = building.getSupplyContainer(supply_type);
        if (result > 0) {
            result = hallReady() ? Math.min(Math.min(result, room()), Math.min(
                    weapons.getNumSupplies() / weapons_per_unit, affordable())) : 0;
            if (result > 0) {
                weapons.prepareDeploy(result * weapons_per_unit);
                building.getUnitContainer().prepareDeploy(result);
                for (int i = 0; i < cost.length; i++)
                    if (cost[i] > 0)
                        building.getSupplyContainer(ExtendedResources.STORES[i]).increaseSupply(-cost[i] * result);
            }
            orderSupply(result, orders);
        } else {
            orderSupply(result, orders);
            building.getUnitContainer().prepareDeploy(result);
            int give_back = Math.min(-result * weapons_per_unit,
                    weapons.getMaxSupplyCount() - weapons.getNumSupplies());
            if (give_back > 0)
                weapons.prepareDeploy(-give_back);
            for (int i = 0; i < cost.length; i++)
                if (cost[i] > 0)
                    building.getSupplyContainer(ExtendedResources.STORES[i]).increaseSupply(cost[i] * -result);
        }
    }
}
