package com.oddlabs.tt.gui;

import com.oddlabs.tt.input.GameAction;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.CraftContainer;
import com.oddlabs.tt.model.DeployContainer;
import com.oddlabs.tt.model.DeployType;
import com.oddlabs.tt.player.PlayerInterface;
import com.oddlabs.tt.viewer.WorldViewer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * The arsenal: a spinner that queues crafted weapons at the armory (deployUnits with a CRAFT_* type). Unlike the
 * army spinners it needs no peons inside - only what the stores can pay for, and a Forge for diamond weapons. The
 * count is the weapons still to be made.
 */
public final class CraftSpinner extends IconSpinner {
    private final @NonNull PlayerInterface player_interface;
    private final @NonNull DeployType type;
    private @Nullable Building current_building;
    private int num_orders;
    private int order_size;

    public CraftSpinner(@NonNull WorldViewer viewer, @NonNull PlayerInterface player_interface,
            @NonNull ModeIconQuads icon_quad, @NonNull String tool_tip,
            @Nullable List<@NonNull IconQuad> tool_tip_icons,
            @NonNull GameAction action, @NonNull GameAction dec_action, @NonNull DeployType type) {
        super(viewer, icon_quad, tool_tip, tool_tip_icons, action, dec_action);
        this.player_interface = player_interface;
        this.type = type;
        setIconDisabler(() -> {
            CraftContainer c = container();
            return c == null || !c.isAvailable() || c.affordable() <= 0;
        });
    }

    public void setBuilding(@NonNull Building building) {
        current_building = building;
        DeployContainer c = building.isDead() ? null : building.getDeployContainer(type);
        num_orders = c != null ? c.getNumOrders() : 0;
    }

    private @Nullable CraftContainer container() {
        if (current_building == null || current_building.isDead())
            return null;
        return current_building.getDeployContainer(type) instanceof CraftContainer c ? c : null;
    }

    private int orderDiff() {
        CraftContainer c = container();
        return c != null ? num_orders - c.getNumOrders() : 0;
    }

    @Override
    public int computeCount() {
        CraftContainer c = container();
        return c != null ? Math.max(0, c.getNumSupplies() + orderDiff()) : 0;
    }

    @Override
    protected void increase(int amount) {
        CraftContainer c = container();
        if (c == null || !c.isAvailable())
            return;
        int room = c.affordable() - Math.max(0, order_size);
        amount = Math.min(amount, room);
        if (amount <= 0)
            return;
        order_size += amount;
        num_orders += amount;
    }

    @Override
    protected void decrease(int amount) {
        CraftContainer c = container();
        if (c == null)
            return;
        amount = Math.min(amount, computeCount());
        if (amount <= 0)
            return;
        order_size -= amount;
        num_orders -= amount;
    }

    @Override
    protected void release() {
        if (order_size != 0 && current_building != null && !current_building.isDead())
            player_interface.deployUnits(current_building, type, order_size);
        order_size = 0;
    }

    @Override
    protected int getOrderSize() {
        return order_size;
    }

    @Override
    public boolean renderInfinite() {
        return false;
    }

    @Override
    protected float getProgress() {
        CraftContainer c = container();
        return c != null ? c.getBuildProgress() : 0f;
    }
}
