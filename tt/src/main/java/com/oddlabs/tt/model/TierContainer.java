package com.oddlabs.tt.model;

/**
 * Extended rules: rebuilding one building in better materials, ordered at that building (deployUnits with an
 * UPGRADE_* type, so no new network message is needed). Ordering pays from the armory stores and starts the work;
 * ordering again cancels and gives the resources back.
 * <ul>
 * <li>Stone (from wood): +50 % hit points, ignores some hits, towers throw 1.5 m further.</li>
 * <li>Iron (from stone): double hit points, ignores more hits, towers +3 m.</li>
 * <li>Chicken barbs (any tier): spiked with chicken-bone barbs - every other hit taken stings the attacker back.</li>
 * <li>Rune-carved (Vikings) / crystal-bound (Natives), from iron: 2.5 times the hit points, ignores every 2nd hit,
 * towers +4.5 m. </li>
 * </ul>
 */
public final class TierContainer extends DeployContainer {
    public static final int STONE = 0;
    public static final int IRON = 1;
    public static final int CHICKEN = 2;
    public static final int RUNE = 3;

    // [kind][wood, rock, iron, chicken, gold, crystal, herbs, coal]
    private static final int[][] COSTS = {{10, 20, 0, 0, 0, 0, 0, 0}, {10, 10, 15, 0, 5, 0, 0, 5}, {5, 0, 0, 4, 0, 0, 0, 0}, {20, 20, 20, 0, 8, 6, 0, 4, 1}, // rune-carved / crystal-bound
    };
    private static final float[] SECONDS = {30f, 45f, 20f, 60f};

    private final int kind;
    private Building paid_at;
    private boolean working;

    public TierContainer(LandBuilding building, DeployType type, int kind) {
        super(building, SECONDS[kind], type, null);
        this.kind = kind;
    }

    public int getKind() {
        return kind;
    }

    public static int[] getCost(int kind) {
        return COSTS[kind];
    }

    public static float getSeconds(int kind) {
        return SECONDS[kind];
    }

    private LandBuilding land() {
        return (LandBuilding) building;
    }

    public boolean isWorking() {
        return working;
    }

    /** Already done (or not the next step), so there is nothing to order. */
    public boolean isDone() {
        LandBuilding b = land();
        return switch (kind) {
            case STONE -> b.getTier() >= 1;
            case IRON -> b.getTier() >= 2;
            case RUNE -> b.getTier() >= 3;
            default -> b.hasChickenBarbs();
        };
    }

    /** The step before it is missing (iron needs stone first). */
    public boolean isLocked() {
        return kind == IRON && land().getTier() < 1 || kind == RUNE && land().getTier() < 2;
    }

    /** One rebuild at a time per building (chicken barbs can go on alongside). */
    private boolean otherTierWorking() {
        if (kind == CHICKEN)
            return false;
        for (DeployType other : new DeployType[]{DeployType.UPGRADE_STONE, DeployType.UPGRADE_IRON, DeployType.UPGRADE_RUNE})
            if (other != deploy_type && building.getDeployContainer(other) instanceof TierContainer t && t.isWorking())
                return true;
        return false;
    }

    public boolean canAfford() {
        return ExtendedResources.findPayer(building.getOwner(), building, COSTS[kind]) != null;
    }

    public boolean canOrder() {
        return !working && !isDone() && !isLocked() && !otherTierWorking() && canAfford();
    }

    @Override
    public void orderSupply(int orders) {
        if (orders > 0 && canOrder()) {
            paid_at = ExtendedResources.findPayer(building.getOwner(), building, COSTS[kind]);
            if (paid_at == null)
                return;
            ExtendedResources.pay(paid_at, COSTS[kind], 1);
            working = true;
            time = 0;
            supply_count = 1;
        } else if (orders < 0 && working) {
            if (paid_at != null && !paid_at.isDead())
                ExtendedResources.pay(paid_at, COSTS[kind], -1);
            stop();
        }
    }

    private void stop() {
        working = false;
        time = 0;
        supply_count = 0;
    }

    @Override
    public boolean countsPeople() {
        return false;
    }

    @Override
    public int increaseSupply(int amount) {
        // an upgrade doesn't count as units
        supply_count += amount;
        return amount;
    }

    @Override
    public void deploy(float amount) {
        if (!working)
            return;
        time += amount;
        if (time >= SECONDS[kind]) {
            stop();
            switch (kind) {
                case STONE -> land().setTier(1);
                case IRON -> land().setTier(2);
                case RUNE -> land().setTier(3);
                default -> land().setChickenBarbs();
            }
        }
    }

    @Override
    public float getBuildProgress() {
        return working ? time / SECONDS[kind] : 0f;
    }
}
