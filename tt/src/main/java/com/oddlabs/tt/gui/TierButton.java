package com.oddlabs.tt.gui;

import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.DeployContainer;
import com.oddlabs.tt.model.DeployType;
import com.oddlabs.tt.model.TierContainer;
import com.oddlabs.tt.player.PlayerInterface;
import com.oddlabs.tt.render.GUIRenderer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Extended rules: rebuilds the selected building in stone or iron, or fits it with chicken barbs (click again to
 * cancel and get the resources back). Shows the watch while the work goes on.
 */
public final class TierButton extends NonFocusIconButton {
    static final String[] RESOURCES = {"research_wood", "research_rock", "research_iron", "research_chicken", "research_gold", "research_crystal", "research_herbs", "research_coal", "research_diamond"}; // diamonds
    private static final String[] NAMES = {"upgrade_stone_tip", "upgrade_iron_tip", "upgrade_chicken_tip", "upgrade_rune_tip"};

    private final @NonNull PlayerInterface player_interface;
    private final @NonNull DeployType type;
    private final int kind;
    private @Nullable Building building;

    public TierButton(@NonNull PlayerInterface player_interface, @NonNull ModeIconQuads icon, @NonNull DeployType type,
            int kind) {
        super(icon, null, () -> "");
        this.player_interface = player_interface;
        this.type = type;
        this.kind = kind;
        setCanFocus(true);
        setIconDisabler(() -> !canClick());
    }

    public void setBuilding(@Nullable Building building) {
        this.building = building;
    }

    private @Nullable TierContainer container() {
        if (building == null || building.isDead())
            return null;
        DeployContainer c = building.getDeployContainer(type);
        return c instanceof TierContainer tc ? tc : null;
    }

    @Override
    protected boolean isHidden() { // the building tiers not learned yet
        TierContainer tc = container();
        return tc != null && (tc.getBuilding().getOwner().isLocked(com.oddlabs.tt.model.Unlocks.TIERS)
                || kind == TierContainer.RUNE && tc.getBuilding().getOwner().isLocked(
                        com.oddlabs.tt.model.Unlocks.RUNE_TIER));
    }

    private boolean canClick() {
        TierContainer tc = container();
        if (tc != null && tc.getBuilding().getOwner().isLocked(com.oddlabs.tt.model.Unlocks.TIERS))
            return false;
        if (tc != null && kind == TierContainer.RUNE && tc.getBuilding().getOwner().isLocked(
                com.oddlabs.tt.model.Unlocks.RUNE_TIER))
            return false;
        return tc != null && (tc.isWorking() || tc.canOrder());
    }

    @Override
    protected void mouseClicked(@NonNull MouseButton button, int x, int y, int clicks) {
        TierContainer tc = container();
        if (tc != null && building != null && canClick())
            player_interface.deployUnits(building, type, tc.isWorking() ? -1 : 1);
    }

    @Override
    public boolean hasToolTip() {
        return true;
    }

    @Override
    public void appendToolTip(@NonNull ToolTipBox tool_tip_box) {
        tool_tip_box.append(toolTip());
    }

    static @NonNull String costText(int @NonNull [] cost) {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < cost.length && i < RESOURCES.length; i++)
            if (cost[i] > 0)
                parts.add(ActionButtonPanel.i18n(RESOURCES[i], cost[i]));
        return String.join(", ", parts);
    }

    private @NonNull String toolTip() {
        String name = ActionButtonPanel.i18n(NAMES[kind]);
        TierContainer tc = container();
        if (tc == null)
            return name;
        if (tc.isWorking())
            return ActionButtonPanel.i18n("tier_busy", name, Math.round(tc.getBuildProgress() * 100));
        if (tc.isDone())
            return ActionButtonPanel.i18n("tier_done", name);
        if (tc.isLocked())
            return ActionButtonPanel.i18n(kind == TierContainer.RUNE ? "tier_locked_rune" : "tier_locked", name);
        return ActionButtonPanel.i18n("tier_next", name, costText(TierContainer.getCost(kind)),
                Math.round(TierContainer.getSeconds(kind)));
    }

    @Override
    protected void postRender(@NonNull GUIRenderer renderer) {
        TierContainer tc = container();
        if (tc != null && tc.isWorking()) {
            var watchQuad = GUIIcons.getIcons().getWatch(tc.getBuildProgress());
            renderer.drawIcon(watchQuad, getWidth() - watchQuad.getWidth(), getHeight() - watchQuad.getHeight());
        }
    }
}
