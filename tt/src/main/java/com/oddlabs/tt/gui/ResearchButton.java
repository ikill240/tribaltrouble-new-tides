package com.oddlabs.tt.gui;

import com.oddlabs.tt.model.Building;
import com.oddlabs.tt.model.DeployContainer;
import com.oddlabs.tt.model.DeployType;
import com.oddlabs.tt.model.ResearchContainer;
import com.oddlabs.tt.player.Player;
import com.oddlabs.tt.player.PlayerInterface;
import com.oddlabs.tt.render.GUIRenderer;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Extended rules: a button that researches one upgrade at the selected building (click again to cancel and get the
 * resources back). Shows the level reached, and the watch while researching.
 */
public final class ResearchButton extends NonFocusIconButton {
    private static final String[] RESOURCES = TierButton.RESOURCES; // all eight stores

    private final @NonNull PlayerInterface player_interface;
    private final @NonNull Player player;
    private final @NonNull DeployType type;
    private final int upgrade;
    private final @NonNull Label level_label;
    private @Nullable Building building;
    private int shown_level;

    public ResearchButton(@NonNull PlayerInterface player_interface, @NonNull Player player,
            @NonNull ModeIconQuads icon, @NonNull DeployType type, int upgrade) {
        super(icon, null, () -> "");
        this.player_interface = player_interface;
        this.player = player;
        this.type = type;
        this.upgrade = upgrade;
        setCanFocus(true);
        level_label = new Label("", Skin.getSkin().getEditFont(), getWidth() - 4, Origin.AT_END);
        level_label.setPos(0, 2);
        addChild(level_label);
        setIconDisabler(() -> !canClick());
    }

    public void setBuilding(@Nullable Building building) {
        this.building = building;
    }

    private @Nullable ResearchContainer container() {
        if (building == null || building.isDead())
            return null;
        DeployContainer c = building.getDeployContainer(type);
        return c instanceof ResearchContainer rc ? rc : null;
    }

    @Override
    protected boolean isHidden() { // not learned yet
        if (upgrade == ResearchContainer.GREAT_TRIBE && !player.isCampaignTribe()) // only means something in the campaign
            return true;
        return player.isLocked(com.oddlabs.tt.model.Unlocks.upgrade(upgrade));
    }

    private boolean canClick() {
        ResearchContainer rc = container();
        if (rc == null || player.isLocked(com.oddlabs.tt.model.Unlocks.upgrade(upgrade))) // not learned yet
            return false;
        int level = player.getUpgradeLevel(upgrade);
        return rc.isResearching() || (level < player.getResearchCap(upgrade) && !player.isResearching(upgrade)
                && rc.canAfford());
    }

    @Override
    protected void mouseClicked(@NonNull MouseButton button, int x, int y, int clicks) {
        ResearchContainer rc = container();
        if (rc != null && building != null && canClick())
            player_interface.deployUnits(building, type, rc.isResearching() ? -1 : 1);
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
        if (player.isLocked(com.oddlabs.tt.model.Unlocks.upgrade(upgrade)))
            return ActionButtonPanel.i18n("research_" + upgrade + (upgrade == ResearchContainer.RACE_1
                    || upgrade == ResearchContainer.RACE_2 ? (com.oddlabs.tt.model.ExtendedCombat.isVikings(
                            player) ? "_viking" : "_native") : "") + "_tip") + " - " + UnitInfoText.locked();
        boolean vikings = com.oddlabs.tt.model.ExtendedCombat.isVikings(player);
        String name = ActionButtonPanel.i18n("research_" + upgrade + (upgrade == ResearchContainer.RACE_1
                || upgrade == ResearchContainer.RACE_2 // race upgrades
                        ? (vikings ? "_viking" : "_native") : "") + "_tip");
        int level = player.getUpgradeLevel(upgrade);
        ResearchContainer rc = container();
        if (rc != null && rc.isResearching())
            return ActionButtonPanel.i18n("research_busy", name, Math.round(rc.getBuildProgress() * 100));
        if (level >= ResearchContainer.getMaxLevel(upgrade))
            return ActionButtonPanel.i18n("research_max", name, level);
        if (level >= player.getResearchCap(upgrade))
            return ActionButtonPanel.i18n("research_home_cap", name, level);
        int[] cost = ResearchContainer.getCost(upgrade, level, player); // what it costs this player
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < cost.length && i < RESOURCES.length; i++)
            if (cost[i] > 0)
                parts.add(ActionButtonPanel.i18n(RESOURCES[i], cost[i]));
        return ActionButtonPanel.i18n("research_next", name, level, ResearchContainer.getMaxLevel(upgrade),
                String.join(", ", parts), Math.round(ResearchContainer.getSeconds(level)));
    }

    @Override
    protected void postRender(@NonNull GUIRenderer renderer) {
        int level = player.getUpgradeLevel(upgrade);
        if (level != shown_level) {
            shown_level = level;
            level_label.clear();
            if (level > 0)
                level_label.append(Integer.toString(level));
        }
        ResearchContainer rc = container();
        if (rc != null && rc.isResearching()) {
            var watchQuad = GUIIcons.getIcons().getWatch(rc.getBuildProgress());
            renderer.drawIcon(watchQuad, getWidth() - watchQuad.getWidth(), getHeight() - watchQuad.getHeight());
        }
    }
}
