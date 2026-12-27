package com.oddlabs.tt.player.campaign;

import com.oddlabs.tt.delegate.GameStatsDelegate;
import com.oddlabs.tt.delegate.InGameMainMenu;
import com.oddlabs.tt.delegate.Menu;
import com.oddlabs.tt.gui.Group;
import com.oddlabs.tt.gui.HorizButton;
import com.oddlabs.tt.gui.LabelBox;
import com.oddlabs.tt.gui.OKButton;
import com.oddlabs.tt.gui.Skin;
import com.oddlabs.tt.net.PlayerSlot;
import com.oddlabs.tt.render.Renderer;
import com.oddlabs.tt.viewer.InGameInfo;
import com.oddlabs.tt.viewer.WorldViewer;
import org.jspecify.annotations.NonNull;

import static com.oddlabs.tt.gui.Placement.BOTTOM_LEFT;

final class CampaignInGameInfo implements InGameInfo {
    private final Campaign campaign;

    public CampaignInGameInfo(Campaign campaign) {
        this.campaign = campaign;
    }

    // Islands ask for Easy/Normal/Hard AIs (AdvancedAI) for their real opponents and allies, and special scripted
    // types (AI_NEUTRAL_CAMPAIGN, AI_PASSIVE_CAMPAIGN) for story characters. With an enemy AI chosen for this
    // campaign, the Easy/Normal/Hard slots get that AI instead; story characters and the campaign difficulty
    // setting (unit counts, reinforcements) are untouched.
    @Override
    public int resolveAIDifficulty(int ai_difficulty) {
        int enemy_ai = campaign.getState().getEnemyAI();
        if (enemy_ai <= 0) // and the Adaptive choice, -1: the islands' own tiers, adapting
            return ai_difficulty;
        if (enemy_ai == PlayerSlot.AI_ULTRA || enemy_ai == PlayerSlot.AI_FABLE) // merged into the Gauntlet
            enemy_ai = PlayerSlot.AI_GAUNTLET;
        return switch (ai_difficulty) {
            case PlayerSlot.AI_EASY, PlayerSlot.AI_NORMAL, PlayerSlot.AI_HARD -> enemy_ai;
            default -> ai_difficulty;
        };
    }

    @Override
    public boolean adaptiveAI() {
        return campaign.getState().getEnemyAI() == CampaignState.ENEMY_AI_ADAPTIVE;
    }

    @Override
    public boolean isRated() {
        return false;
    }

    @Override
    public boolean isMultiplayer() {
        return false;
    }

    @Override
    public float getRandomStartPosition() {
        return 0f;
    }

    @Override
    public void addGUI(@NonNull WorldViewer viewer, @NonNull InGameMainMenu menu, @NonNull Group game_infos) {
        if (campaign instanceof SagaCampaign saga && saga.canSetSail()) // back to the sea chart from a claimed island
            menu.addButton(saga.setSailText(), () -> saga.setSail(viewer));
        if (campaign instanceof SagaCampaign saga && saga.canSendForSupplies()) // the Market sends home
            menu.addButton(SagaIsland.i18n("market_send"), () -> {
                saga.sendForSupplies();
                viewer.getGUIRoot().getDelegate().pop();
            });
        menu.addAbortButton(Menu.i18n("end_game"));
        int screen_width = viewer.getGUIRoot().getWidth();
        LabelBox label_objective = new LabelBox(Menu.i18n("objective"), Skin.getSkin().getEditFont(), screen_width / 2);
        LabelBox label_description = new LabelBox(campaign.getCurrentObjective(), Skin.getSkin().getEditFont(),
                screen_width / 2);
        game_infos.addChild(label_objective);
        game_infos.addChild(label_description);
        label_objective.place();
        label_description.place(label_objective, BOTTOM_LEFT);
        game_infos.compileCanvas();
    }

    @Override
    public void addGameOverGUI(WorldViewer viewer, final @NonNull GameStatsDelegate delegate, int header_y,
            @NonNull Group group) {
        HorizButton button_ok = new OKButton(150);
        button_ok.addMouseClickListener((_, _, _, _) -> delegate.startMenu());

        group.addChild(button_ok);
        button_ok.place();
    }

    @Override
    public void close(@NonNull WorldViewer viewer) {
        if (campaign.getState().getIslandState(0) != CampaignState.ISLAND_COMPLETED && !campaign.getState().isSaga()) {
            Renderer.startMenu(viewer.getNetwork(), viewer.getGUIRoot().getGUI());
        } else {
            campaign.pushDelegate(viewer.getNetwork(), viewer.getGUIRoot().getGUI());
        }

    }

    @Override
    public void abort(@NonNull WorldViewer viewer) {
        viewer.getGUIRoot().pushDelegate(new GameStatsDelegate(viewer, viewer.getGUIRoot().getDelegate().getCamera(),
                Menu.i18n("game_aborted")));
        campaign.doDefeated();
        if (campaign.getState().isSaga()) // what was given up stays given up
            campaign.save(viewer.getGUIRoot());
    }

    @Override
    public boolean isCampaign() {
        return true;
    }
}
