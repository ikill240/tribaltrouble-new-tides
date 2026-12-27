package com.oddlabs.tt.player.campaign;

import com.oddlabs.net.NetworkSelector;
import com.oddlabs.tt.delegate.CampaignMapForm;
import com.oddlabs.tt.global.Globals;
import com.oddlabs.tt.form.MessageForm;
import com.oddlabs.tt.gui.CampaignIcons;
import com.oddlabs.tt.gui.GUI;
import com.oddlabs.tt.gui.GUIRoot;
import com.oddlabs.tt.gui.LoadCampaignBox;
import com.oddlabs.tt.trigger.GameOverDelayTrigger;
import com.oddlabs.tt.util.Utils;
import com.oddlabs.tt.viewer.WorldViewer;
import com.oddlabs.util.DeterministicSerializerLoopbackInterface;
import org.jspecify.annotations.NonNull;

import java.util.ResourceBundle;

public abstract class Campaign {
    private static final ResourceBundle bundle = ResourceBundle.getBundle(Campaign.class.getName());

    private @NonNull String i18n(@NonNull String key, @NonNull Object @NonNull... args) {
        return Utils.getBundleString(bundle, key, args);
    }

    private final CampaignState state;
    private CampaignState[] campaign_states; // for saving

    public Campaign(CampaignState state) {
        this.state = state;
    }

    public final CampaignState getState() {
        return state;
    }

    public final void pushDelegate(@NonNull NetworkSelector network, @NonNull GUI gui) {
        final GUIRoot gui_root = gui.newFade();
        gui_root.pushDelegate(new CampaignMapForm(network, gui_root, Campaign.this));
    }

    public void defeated(@NonNull WorldViewer viewer, @NonNull String game_over_message) {
        GUIRoot gui_root = viewer.getGUIRoot();
        new GameOverDelayTrigger(viewer, gui_root.getDelegate().getCamera(), game_over_message);
        doDefeated();
        if (state.isSaga()) // (the New Tides campaign keeps what a lost island cost)
            save(gui_root);
    }

    public final void doDefeated() {
        onDefeated();
        state.setCurrentIsland(state.getPrevIsland());
    }

    /** An island was lost or given up (before the current island goes back to the last one). */
    protected void onDefeated() {
    }

    public final void victory(final @NonNull WorldViewer viewer) {
        GUIRoot gui_root = viewer.getGUIRoot();
        new GameOverDelayTrigger(viewer, gui_root.getDelegate().getCamera(), i18n("island_complete"));
        save(gui_root);
    }

    /** Leaves the island without winning or losing it (the New Tides home island), saving the campaign. */
    public final void leave(final @NonNull WorldViewer viewer, @NonNull String message) {
        save(viewer.getGUIRoot());
        viewer.getGUIRoot().pushDelegate(new com.oddlabs.tt.delegate.GameStatsDelegate(viewer,
                viewer.getGUIRoot().getDelegate().getCamera(), message));
    }

    /** Saves the campaign among the others in the savegames file. */
    public final void save(final @NonNull GUIRoot gui_root) {
        LoadCampaignBox.loadSavegames(
                new DeterministicSerializerLoopbackInterface<CampaignState[]>() {
                    @Override
                    public void loadSucceeded(CampaignState[] campaign_states) {
                        Campaign.this.campaign_states = campaign_states;
                        doSave(gui_root);
                    }

                    @Override
                    public void saveSucceeded() {
                    }

                    @Override
                    public void failed(@NonNull Throwable e) {
                        doFailed(e, gui_root);
                    }
                });
    }

    private void doSave(final @NonNull GUIRoot gui_root) {
        for (int i = 0; i < campaign_states.length; i++) {
            if (campaign_states[i].getName().equals(getState().getName())) {
                campaign_states[i] = getState();
            }
        }
        LoadCampaignBox.saveSavegames(campaign_states,
                new DeterministicSerializerLoopbackInterface<CampaignState[]>() {
                    @Override
                    public void loadSucceeded(CampaignState[] object) {
                    }

                    @Override
                    public void saveSucceeded() {
                    }

                    @Override
                    public void failed(@NonNull Throwable e) {
                        doFailed(e, gui_root);
                    }
                });
    }

    private void doFailed(@NonNull Throwable e, @NonNull GUIRoot gui_root) {
        String failed_message = i18n("failed_message", Globals.getSavegamesFileName(), e.getMessage());
        gui_root.addModalForm(new MessageForm(failed_message));
    }

    public abstract CampaignIcons getIcons();

    public abstract void islandChosen(NetworkSelector network, GUIRoot gui_root, int number);

    public abstract CharSequence getCurrentObjective();

    public abstract void startIsland(NetworkSelector network, GUIRoot gui_root, int number);
}
