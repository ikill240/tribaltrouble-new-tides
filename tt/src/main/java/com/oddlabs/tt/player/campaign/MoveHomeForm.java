package com.oddlabs.tt.player.campaign;

import com.oddlabs.tt.gui.GUIRoot;
import org.jspecify.annotations.NonNull;

/** Asks once more before the tribe moves its home. */
final class MoveHomeForm extends SagaForm {

    MoveHomeForm(@NonNull SagaCampaign campaign, @NonNull GUIRoot gui_root, int island) {
        head(
                i18n("move_home_header"),
                i18n("move_home_text", campaign.islandName(island), campaign.islandName(campaign.home()))
        );
        button(i18n("move_home_yes"), () -> {
            remove();
            campaign.makeHome(gui_root, island);
        });
        button(i18n("form_back"), this::remove);
        done();
    }
}
