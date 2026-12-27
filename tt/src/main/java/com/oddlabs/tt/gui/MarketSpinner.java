package com.oddlabs.tt.gui;

import com.oddlabs.tt.input.GameAction;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.DeployType;
import com.oddlabs.tt.model.MarketContainer;
import com.oddlabs.tt.player.PlayerInterface;
import com.oddlabs.tt.viewer.WorldViewer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * The Market (TT2): a resource's trading spinner. Plus buys a lot with gold, minus sells one for gold (a gift
 * spinner: plus sends a lot to an ally). The number is the gold a lot costs to buy right now, so the prices can be
 * watched rising and falling.
 */
public final class MarketSpinner extends IconSpinner {
    private final @NonNull PlayerInterface player_interface;
    private final @NonNull DeployType type;
    private final @NonNull String base_tip;
    private @Nullable Building market;
    private int order_size;

    public MarketSpinner(@NonNull WorldViewer viewer, @NonNull PlayerInterface player_interface,
            @NonNull ModeIconQuads icon_quad, @NonNull String tool_tip,
            @Nullable List<@NonNull IconQuad> tool_tip_icons,
            @NonNull GameAction action, @NonNull GameAction dec_action, @NonNull DeployType type) {
        super(viewer, icon_quad, tool_tip, tool_tip_icons, action, dec_action);
        this.player_interface = player_interface;
        this.type = type;
        this.base_tip = tool_tip;
    }

    public void setBuilding(@NonNull Building building) {
        market = building;
    }

    private @Nullable MarketContainer container() {
        return market != null && !market.isDead() && market.getDeployContainer(
                type) instanceof MarketContainer m ? m : null;
    }

    @Override
    public int computeCount() {
        MarketContainer m = container();
        if (m == null || m.isGift())
            return 0;
        return MarketContainer.buyPrice(market.getOwner().getWorld(), m.getGood());
    }

    @Override
    protected void increase(int amount) {
        order_size += Math.min(amount, 10);
    }

    @Override
    protected void decrease(int amount) {
        MarketContainer m = container();
        if (m != null && !m.isGift())
            order_size -= Math.min(amount, 10);
    }

    @Override
    protected void release() {
        if (order_size != 0 && market != null && !market.isDead())
            player_interface.deployUnits(market, type, order_size);
        order_size = 0;
    }

    @Override
    protected int getOrderSize() {
        return 0;
    }

    @Override
    public boolean renderInfinite() {
        return false;
    }

    @Override
    protected float getProgress() {
        return 0f;
    }

    @Override
    public void appendToolTip(@NonNull ToolTipBox tool_tip_box) {
        MarketContainer m = container();
        if (m != null && !m.isGift()) {
            var world = market.getOwner().getWorld();
            tool_tip_box.append(ActionButtonPanel.i18n("market_price", base_tip, MarketContainer.LOT,
                    MarketContainer.buyPrice(world, m.getGood()), MarketContainer.sellPrice(world, m.getGood())));
            return;
        }
        super.appendToolTip(tool_tip_box);
    }
}
