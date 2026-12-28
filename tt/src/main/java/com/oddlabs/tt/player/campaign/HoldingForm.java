package com.oddlabs.tt.player.campaign;

import com.oddlabs.tt.gui.GUIRoot;
import org.jspecify.annotations.NonNull;

/** An island of ours that isn't the home: sail there, or make it the home. */
final class HoldingForm extends SagaForm {

    HoldingForm(@NonNull SagaCampaign campaign, @NonNull GUIRoot gui_root, int island, @NonNull Runnable sail) {
        head(SagaIsland.holdingHeader(campaign, island), SagaIsland.holdingDescription(campaign, island));
        button(i18n("holding_sail"), () -> {
            remove();
            sail.run();
        });
        button(i18n("holding_home"), () -> {
            remove();
            gui_root.addModalForm(new MoveHomeForm(campaign, gui_root, island));
        });
        button(i18n("form_back"), this::remove);
        done();
    }
}
