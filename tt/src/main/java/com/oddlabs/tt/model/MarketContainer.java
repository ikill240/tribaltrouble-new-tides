package com.oddlabs.tt.model;

import com.oddlabs.tt.player.Player;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * The Market (TT2): trading for gold, and gifts to allies. Ordered with deployUnits (no new network message):
 * <ul>
 * <li>MARKET_x with a positive count buys {@link #LOT} of resource x per count with gold; a negative count sells as
 * many lots for gold (less than they would cost to buy). The gold and goods come from and go to the owner's armory
 * nearest the market.</li>
 * <li>Prices are the world's, one for everyone (see {@link #price}): every lot bought makes that resource dearer for
 * all, every lot sold cheaper - inflation and deflation - and prices drift back towards their base by themselves.</li>
 * <li>GIFT_x sends a lot of x (wood, rock, iron, gold) from that armory to an ally's armory (the nearest ally's armory
 * to the market); a tenth goes to the traders on the way.</li>
 * </ul>
 * Deterministic: no randomness, fixed order.
 */
public final class MarketContainer extends DeployContainer {
    public static final int LOT = 5;
    public static final int GIFT_LOT = 10;
    /** The goods traded, in ExtendedResources.STORES indices (gold is the money). */
    public static final int[] GOODS = {ExtendedResources.WOOD, ExtendedResources.ROCK, ExtendedResources.IRON, ExtendedResources.CHICKEN, ExtendedResources.CRYSTAL, ExtendedResources.HERBS, ExtendedResources.COAL};
    /** Base price of one unit, in gold, STORES order. */
    private static final float[] BASE = {.25f, .35f, .5f, .8f, 1f, 1.5f, .6f, .6f};
    private static final float SWING = .04f; // per lot, up when bought, down when sold
    private static final float SELL_SHARE = .8f;
    private static final float DRIFT = .02f; // per second, towards the base

    private final int good; // STORES index, or -1 for a gift
    private final int gift; // STORES index for a gift, or -1

    public MarketContainer(@NonNull Building market, @NonNull DeployType type) {
        super(market, 1f, type, null);
        int k = type.ordinal() - DeployType.MARKET_WOOD.ordinal();
        int g = type.ordinal() - DeployType.GIFT_WOOD.ordinal();
        good = k >= 0 && k < GOODS.length ? GOODS[k] : -1;
        gift = g >= 0
                && g < 4 ? new int[]{ExtendedResources.WOOD, ExtendedResources.ROCK, ExtendedResources.IRON, ExtendedResources.GOLD}[g] : -1;
    }

    /** The resource traded or given (STORES index). */
    public int getGood() {
        return good >= 0 ? good : gift;
    }

    public boolean isGift() {
        return gift >= 0;
    }

    // ---- the world's prices -----------------------------------------------------------------------------------

    /** Price factors per STORES index, shared by every player in the world (1 = the base price). */
    public static final class Prices {
        private final float[] factor = new float[ExtendedResources.NUM_STORES];

        public Prices() {
            java.util.Arrays.fill(factor, 1f);
        }

        /** Prices drift back to their base. Called every tick. */
        public void animate(float t) {
            for (int i = 0; i < factor.length; i++)
                factor[i] += (1f - factor[i]) * Math.min(1f, DRIFT * t);
        }
    }

    /** Gold for one unit of the good now. */
    public static float price(com.oddlabs.tt.landscape.@NonNull World world, int good) {
        return BASE[good] * world.getMarketPrices().factor[good];
    }

    /** Gold a lot costs to buy now (at least one). */
    public static int buyPrice(com.oddlabs.tt.landscape.@NonNull World world, int good) {
        return Math.max(1, Math.round(price(world, good) * LOT));
    }

    /** Gold a lot fetches when sold now. */
    public static int sellPrice(com.oddlabs.tt.landscape.@NonNull World world, int good) {
        return Math.max(1, Math.round(price(world, good) * LOT * SELL_SHARE));
    }

    // ---- orders -----------------------------------------------------------------------------------------------

    private @Nullable Building armory(@NonNull Player p) {
        Building best = null;
        float best_d = Float.MAX_VALUE;
        for (Selectable<?> s : p.getUnits().getSet())
            if (s instanceof Building b && !b.isDead() && b.isPlaced() && b.getSupplyContainer(
                    com.oddlabs.tt.landscape.TreeSupply.class) != null
                    && b.getAbilities().hasAbilities(Abilities.BUILD_ARMIES)) {
                        float dx = b.getPositionX() - building.getPositionX(),
                                dy = b.getPositionY() - building.getPositionY();
                        float d = dx * dx + dy * dy;
                        if (d < best_d) {
                            best_d = d;
                            best = b;
                        }
                    }
        return best;
    }

    private static @Nullable SupplyContainer store(@Nullable Building b, int index) {
        return b == null ? null : b.getSupplyContainer(ExtendedResources.STORES[index]);
    }

    @Override
    public void orderSupply(int orders) {
        if (orders == 0 || building.isDead())
            return;
        num_orders += orders; // (the spinner's bookkeeping; trades happen at once)
        if (gift >= 0) {
            if (orders > 0)
                give(orders);
            return;
        }
        var world = building.getOwner().getWorld();
        var prices = world.getMarketPrices();
        Building at = armory(building.getOwner());
        SupplyContainer gold = store(at, ExtendedResources.GOLD), goods = store(at, good);
        if (gold == null || goods == null)
            return;
        for (int n = 0; n < Math.abs(orders); n++) {
            if (orders > 0) {
                int cost = buyPrice(world, good);
                if (gold.getNumSupplies() < cost || goods.getMaxSupplyCount() - goods.getNumSupplies() < LOT)
                    break;
                gold.increaseSupply(-cost);
                goods.increaseSupply(LOT);
                prices.factor[good] *= 1f + SWING;
            } else {
                if (goods.getNumSupplies() < LOT)
                    break;
                int fetch = sellPrice(world, good);
                goods.increaseSupply(-LOT);
                gold.increaseSupply(Math.min(fetch, gold.getMaxSupplyCount() - gold.getNumSupplies()));
                prices.factor[good] = Math.max(.25f, prices.factor[good] * (1f - SWING));
            }
        }
    }

    /** The nearest ally's armory gets lots of the gift, less a tenth. */
    private void give(int lots) {
        Player me = building.getOwner();
        Building from = armory(me);
        SupplyContainer src = store(from, gift);
        if (src == null)
            return;
        Building to = null;
        float best_d = Float.MAX_VALUE;
        for (Player p : me.getWorld().getPlayers()) {
            if (p == me || me.isEnemy(p) || !p.isAlive())
                continue;
            Building b = armory(p);
            if (b == null)
                continue;
            float dx = b.getPositionX() - building.getPositionX(), dy = b.getPositionY() - building.getPositionY();
            if (dx * dx + dy * dy < best_d) {
                best_d = dx * dx + dy * dy;
                to = b;
            }
        }
        SupplyContainer dst = store(to, gift);
        if (dst == null)
            return;
        int n = Math.min(lots * GIFT_LOT, src.getNumSupplies());
        if (n <= 0)
            return;
        src.increaseSupply(-n);
        int arrive = n - n / 10;
        dst.increaseSupply(Math.min(arrive, dst.getMaxSupplyCount() - dst.getNumSupplies()));
    }

    @Override
    public boolean countsPeople() {
        return false;
    }

    @Override
    public int increaseSupply(int amount) {
        supply_count += amount; // not units
        return amount;
    }

    @Override
    public void deploy(float amount) {
    }

    @Override
    public float getBuildProgress() {
        return 0f;
    }
}
