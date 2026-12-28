package com.oddlabs.tt.model;

import com.oddlabs.tt.pathfinder.UnitGrid;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.util.Target;
import org.jspecify.annotations.Nullable;

/**
 * Extended rules: a god is called up at the race hall (Spirit Lodge / Mead Hall), the way a chieftain is trained at
 * the quarters - one at a time, over a long while, and one of each god per tribe. The diamond weapons and the
 * offering are taken from an armory's stores when the calling starts (and given back if it's called off); no peon
 * is used up. When the time is done the god steps out beside the hall (towards its rally point when it has one).
 * Ordered with deployUnits(hall, MINOR_GOD / MAJOR_GOD, +1 / -1), so no new network message is needed.
 */
public final class GodContainer extends DeployContainer {
    private final int unit;
    private final int weapons;
    private final int[] cost;
    private @Nullable Building paid_at;
    private boolean working;

    public GodContainer(Building hall, DeployType type, int unit, int weapons, int[] cost, float seconds) {
        super(hall, seconds, type, null);
        this.unit = unit;
        this.weapons = weapons;
        this.cost = cost;
    }

    public int getUnit() {
        return unit;
    }

    public int getWeapons() {
        return weapons;
    }

    public int[] getCost() {
        return cost;
    }

    public float getSeconds() {
        return seconds_per_deploy;
    }

    public boolean isWorking() {
        return working;
    }

    /** No room: this god walks the island already, or is being called up at another hall. */
    public boolean isTaken() {
        Player owner = building.getOwner();
        UnitTemplate t = owner.getRace().getUnitTemplate(unit);
        for (Selectable<?> s : owner.getUnits().getSet()) {
            if (s instanceof Unit u && !u.isDead() && u.getTemplate() == t)
                return true;
            if (s != building && s instanceof Building b && !b.isDead() && b.getDeployContainer(
                    deploy_type) instanceof GodContainer g
                    && g.isWorking())
                return true;
        }
        return false;
    }

    public boolean isLocked() {
        return building.getOwner().isLocked(Unlocks.unit(unit));
    }

    /** The armory that has the diamond weapons and the offering, or null. */
    public @Nullable Building findPayer() {
        for (Selectable<?> s : building.getOwner().getUnits().getSet())
            if (s instanceof Building b && !b.isDead() && b.getAbilities().hasAbilities(Abilities.BUILD_ARMIES)
                    && b.getSupplyContainer(com.oddlabs.tt.model.weapon.DiamondWeapon.class) != null
                    && b.getSupplyContainer(com.oddlabs.tt.model.weapon.DiamondWeapon.class).getNumSupplies() >= weapons
                    && ExtendedResources.hasStores(b, cost))
                return b;
        return null;
    }

    public boolean canOrder() {
        return !working && building.isComplete() && !isLocked() && !isTaken() && findPayer() != null;
    }

    @Override
    public void orderSupply(int orders) {
        if (orders > 0 && canOrder()) {
            paid_at = findPayer();
            if (paid_at == null)
                return;
            ExtendedResources.pay(paid_at, cost, 1);
            paid_at.getSupplyContainer(com.oddlabs.tt.model.weapon.DiamondWeapon.class).increaseSupply(-weapons);
            working = true;
            time = 0;
            supply_count = 1;
        } else if (orders < 0 && working) {
            if (paid_at != null && !paid_at.isDead()) {
                ExtendedResources.pay(paid_at, cost, -1);
                SupplyContainer w = paid_at.getSupplyContainer(com.oddlabs.tt.model.weapon.DiamondWeapon.class);
                w.increaseSupply(Math.min(weapons, w.getMaxSupplyCount() - w.getNumSupplies()));
            }
            stop();
        }
    }

    private void stop() {
        working = false;
        time = 0;
        supply_count = 0;
        paid_at = null;
    }

    @Override
    public boolean countsPeople() {
        return false;
    }

    @Override
    public int increaseSupply(int amount) {
        supply_count += amount;
        return amount;
    }

    @Override
    public void deploy(float amount) {
        if (!working)
            return;
        time += amount;
        if (time >= seconds_per_deploy) {
            stop();
            spawn();
        }
    }

    private void spawn() {
        Player owner = building.getOwner();
        UnitGrid grid = owner.getWorld().getUnitGrid();
        int gx = building.getGridX(), gy = building.getGridY();
        int reach = building instanceof LandBuilding lb ? ((BuildingTemplate) lb.getTemplate()).getPlacingSize() + 2 : 4;
        Target[] free = grid.findGridTargets(gx, gy + reach, 1, true);
        if (free.length == 0 || free[0] == null)
            free = grid.findGridTargets(gx, gy, 1, true);
        if (free.length == 0 || free[0] == null)
            return;
        Target rally = building.hasRallyPoint() ? building.getRallyPoint() : null;
        new Unit(owner, UnitGrid.coordinateFromGrid(free[0].getGridX()), UnitGrid.coordinateFromGrid(
                free[0].getGridY()), rally,
                owner.getRace().getUnitTemplate(unit));
    }

    @Override
    public float getBuildProgress() {
        return working ? time / seconds_per_deploy : 0f;
    }
}
