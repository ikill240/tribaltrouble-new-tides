package com.oddlabs.tt.gui;

import com.oddlabs.tt.input.GameAction;
import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.DeployType;
import com.oddlabs.tt.model.GodContainer;
import com.oddlabs.tt.player.PlayerInterface;
import com.oddlabs.tt.render.GUIRenderer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * Extended rules: calls up a god at the selected race hall, the way the quarters train a chieftain - one at a time,
 * the watch shows how far it has come; click again to call it off and get the offering back.
 */
public final class GodButton extends NonFocusIconButton {
    private final @NonNull PlayerInterface player_interface;
    private final @NonNull DeployType type;
    private final @NonNull String tip_key;
    private @Nullable Building building;

    public GodButton(@NonNull PlayerInterface player_interface, @NonNull ModeIconQuads icon, @NonNull DeployType type,
            @NonNull String tip_key, @Nullable GameAction action) {
        super(icon, action, () -> "");
        this.player_interface = player_interface;
        this.type = type;
        this.tip_key = tip_key;
        setCanFocus(true);
        setIconDisabler(() -> !canClick());
    }

    public void setBuilding(@Nullable Building building) {
        this.building = building;
    }

    private @Nullable GodContainer container() {
        if (building == null || building.isDead())
            return null;
        return building.getDeployContainer(type) instanceof GodContainer g ? g : null;
    }

    @Override
    protected boolean isHidden() { // not learned yet in the campaign
        GodContainer g = container();
        return g != null && g.isLocked();
    }

    private boolean canClick() {
        GodContainer g = container();
        return g != null && (g.isWorking() || g.canOrder());
    }

    @Override
    protected void mouseClicked(@NonNull MouseButton button, int x, int y, int clicks) {
        GodContainer g = container();
        if (g != null && building != null && canClick())
            player_interface.deployUnits(building, type, g.isWorking() ? -1 : 1);
    }

    @Override
    public boolean hasToolTip() {
        return true;
    }

    @Override
    public void appendToolTip(@NonNull ToolTipBox tool_tip_box) {
        tool_tip_box.append(toolTip());
    }

    private @NonNull String toolTip() {
        String name = ActionButtonPanel.i18n(tip_key);
        GodContainer g = container();
        if (g == null)
            return name;
        String what = ActionButtonPanel.i18n("god_cost", g.getWeapons(), TierButton.costText(g.getCost()), Math.round(
                g.getSeconds()));
        if (g.isWorking())
            return name + "\n" + ActionButtonPanel.i18n("god_busy", Math.round(g.getBuildProgress() * 100));
        if (g.isTaken())
            return name + "\n" + ActionButtonPanel.i18n("god_taken");
        if (g.findPayer() == null)
            return name + "\n" + what + "\n" + ActionButtonPanel.i18n("god_need");
        return name + "\n" + what;
    }

    @Override
    protected void postRender(@NonNull GUIRenderer renderer) {
        GodContainer g = container();
        if (g != null && g.isWorking()) {
            var watchQuad = GUIIcons.getIcons().getWatch(g.getBuildProgress());
            renderer.drawIcon(watchQuad, getWidth() - watchQuad.getWidth(), getHeight() - watchQuad.getHeight());
        }
    }
}
