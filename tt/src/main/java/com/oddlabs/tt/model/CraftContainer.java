package com.oddlabs.tt.model;

import com.oddlabs.tt.model.weapon.CrystalWeapon;
import com.oddlabs.tt.model.weapon.DartWeapon;
import com.oddlabs.tt.model.weapon.DiamondWeapon;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * The arsenal: special weapons crafted at an armory - crystal weapons, diamond weapons (only while a Forge stands)
 * and the race ammo (blowdarts / fire pots). Ordering (deployUnits with a CRAFT_* type, so no new network message)
 * pays each weapon's cost from the armory's stores at once and queues it; cancelling gives back what hasn't been
 * made. Finished weapons go into the armory's store of that kind, where the warriors who use them are trained.
 * Crafting needs no peons and doesn't count against the unit limit. An armory near a finished Forge crafts faster.
 */
public final class CraftContainer extends DeployContainer {
    /** [wood, rock, iron, chicken, gold, crystal, herbs, coal, diamond] per weapon (ExtendedResources.STORES order). */
    public static final int[] CRYSTAL_COST = {3, 1, 1, 0, 1, 3, 0, 0}; // 3 wood, 1 rock, 1 iron, 1 gold, 3 crystal (was 2 wood, 1 rock, 3 crystal)
    public static final int[] DIAMOND_COST = {3, 0, 1, 0, 1, 2, 0, 2, 2}; // 3 wood, 1 iron, 1 gold, 2 crystal, 2 coal, 2 diamond (was 2 wood, 1 coal)
    public static final int[] DARTS_COST_NATIVES = {2, 1, 0, 0, 0, 0, 2, 0}; // blowdarts - 2 wood, 1 rock, 2 herbs (was 1 wood, 1 herbs)
    public static final int[] DARTS_COST_VIKINGS = {2, 0, 1, 0, 0, 0, 0, 2}; // fire pots - 2 wood, 1 iron, 2 coal (was 1 wood, 1 coal)
    public static final float CRYSTAL_SECONDS = 30f;
    public static final float DIAMOND_SECONDS = 50f;
    public static final float DARTS_SECONDS = 12f;
    /** A Forge this close (metres) to the armory speeds its crafting up. */
    public static final float FORGE_REACH = 30f;
    public static final float FORGE_SPEEDUP = 1.35f;
    private static final int MAX_QUEUE = 50;

    private final int @NonNull [] cost;
    private final boolean needs_forge;
    private int queued;

    private CraftContainer(@NonNull Building building, @NonNull DeployType type, @NonNull Class<?> product,
            int @NonNull [] cost, float seconds, boolean needs_forge) {
        super(building, seconds, type, product);
        this.cost = cost;
        this.needs_forge = needs_forge;
    }

    public static @NonNull CraftContainer create(@NonNull Building armory, @NonNull DeployType type) {
        boolean vikings = ExtendedCombat.isVikings(armory.getOwner());
        return switch (type) {
            case CRAFT_CRYSTAL -> new CraftContainer(armory, type, CrystalWeapon.class, CRYSTAL_COST, CRYSTAL_SECONDS,
                    false);
            case CRAFT_DIAMOND -> new CraftContainer(armory, type, DiamondWeapon.class, DIAMOND_COST, DIAMOND_SECONDS,
                    true);
            case CRAFT_DARTS -> new CraftContainer(armory, type, DartWeapon.class,
                    vikings ? DARTS_COST_VIKINGS : DARTS_COST_NATIVES, DARTS_SECONDS, false);
            default -> throw new IllegalArgumentException("not a craft order: " + type);
        };
    }

    /** The weapon this makes (CrystalWeapon / DiamondWeapon / DartWeapon). */
    public @NonNull Class<?> getProduct() {
        return supply_type;
    }

    public int @NonNull [] getCost() {
        return cost;
    }

    public boolean needsForge() {
        return needs_forge;
    }

    /**
     * Whether it can be ordered now: crystal and diamond weapons must have been learned at the Blacksmith (the Forge).
     */
    public boolean isAvailable() {
        var owner = building.getOwner();
        if (supply_type == CrystalWeapon.class)
            return owner.getUpgradeLevel(ResearchContainer.CRYSTAL_CRAFT) > 0;
        if (supply_type == DiamondWeapon.class)
            return owner.getUpgradeLevel(ResearchContainer.DIAMOND_CRAFT) > 0;
        return true;
    }

    /** How many more this armory's stores can pay for. */
    public int affordable() {
        int n = MAX_QUEUE - queued;
        for (int i = 0; i < cost.length; i++) {
            if (cost[i] <= 0)
                continue;
            SupplyContainer c = building.getSupplyContainer(ExtendedResources.STORES[i]);
            n = Math.min(n, c == null ? 0 : c.getNumSupplies() / cost[i]);
        }
        return Math.max(0, n);
    }

    public static boolean hasForge(com.oddlabs.tt.player.@NonNull Player owner) {
        return nearestForge(owner, Float.NaN, Float.NaN) != null;
    }

    /** A finished Forge of the owner's, the nearest to (x, y) (any, when x is NaN). */
    private static @Nullable LandBuilding nearestForge(com.oddlabs.tt.player.@NonNull Player owner, float x, float y) {
        LandBuilding best = null;
        float best_d = Float.MAX_VALUE;
        for (Selectable<?> s : owner.getUnits().getSet())
            if (s instanceof LandBuilding b && !b.isDead() && b.isPlaced() && b.isComplete()
                    && b.getTemplate().getTemplateID() == Race.BUILDING_FORGE) {
                        if (Float.isNaN(x))
                            return b;
                        float dx = b.getPositionX() - x, dy = b.getPositionY() - y;
                        float d = dx * dx + dy * dy;
                        if (d < best_d) {
                            best_d = d;
                            best = b;
                        }
                    }
        return best;
    }

    private float speed() {
        LandBuilding f = nearestForge(building.getOwner(), building.getPositionX(), building.getPositionY());
        if (f == null)
            return 1f;
        float dx = f.getPositionX() - building.getPositionX(), dy = f.getPositionY() - building.getPositionY();
        return dx * dx + dy * dy <= FORGE_REACH * FORGE_REACH ? FORGE_SPEEDUP : 1f;
    }

    @Override
    public void orderSupply(int orders) {
        if (orders > 0) {
            int n = isAvailable() ? Math.min(orders, affordable()) : 0;
            if (n <= 0)
                return;
            ExtendedResources.pay(building, scaled(n), 1);
            queued += n;
            num_orders += orders;
            supply_count += n;
        } else if (orders < 0) {
            int n = Math.min(-orders, queued);
            if (n <= 0)
                return;
            ExtendedResources.pay(building, scaled(n), -1);
            queued -= n;
            num_orders += orders;
            supply_count -= n;
            if (queued == 0)
                time = 0;
        }
    }

    private int @NonNull [] scaled(int n) {
        int[] c = new int[cost.length];
        for (int i = 0; i < c.length; i++)
            c[i] = cost[i] * n;
        return c;
    }

    @Override
    public boolean countsPeople() {
        return false;
    }

    @Override
    public int increaseSupply(int amount) {
        // crafting isn't a unit: no unit limit, no unit count
        supply_count += amount;
        return amount;
    }

    @Override
    public void deploy(float amount) {
        if (queued <= 0)
            return;
        time += amount * speed();
        if (time >= seconds_per_deploy) {
            time = 0;
            queued--;
            supply_count--;
            SupplyContainer store = building.getSupplyContainer(supply_type);
            if (store != null)
                store.increaseSupply(1);
        }
    }

    @Override
    public float getBuildProgress() {
        return queued > 0 ? time / seconds_per_deploy : 0f;
    }
}
