package com.oddlabs.tt.player.campaign;

import com.oddlabs.tt.gui.GUIRoot;
import com.oddlabs.tt.gui.HorizButton;
import com.oddlabs.tt.model.ExtendedResources;
import org.jspecify.annotations.NonNull;

/** An ally's island: who lives there, sail there, or send a gift. */
final class AllyIsleForm extends SagaForm {

    private static final int GIFT = 25;

    AllyIsleForm(@NonNull SagaCampaign campaign, @NonNull GUIRoot gui_root, int island, @NonNull Runnable sail) {
        CampaignState state = campaign.getState();
        boolean natives = campaign.isNativeTribe();
        int gold = state.getSagaStock()[ExtendedResources.GOLD];
        head(
                i18n("ally_isle_header", campaign.islandName(island)),
                i18n("ally_isle_who", SagaIsland.friendName(natives, island), SagaIsland.friendChief(natives,
                        island)) + " " + i18n("ally_isle_description", state.getFriendship(island), campaign.hireFee(
                                island)) + " " + i18n("ally_isle_visit", SagaIsland.VISIT_GARRISON)
        );
        button(i18n("ally_isle_sail"), () -> {
            remove();
            sail.run();
        });
        HorizButton gift = button(i18n("ally_isle_gift", GIFT, gold), () -> {
            if (state.getSagaStock()[ExtendedResources.GOLD] < GIFT) return;
            state.getSagaStock()[ExtendedResources.GOLD] -= GIFT;
            state.addFriendship(island, 1);
            campaign.save(gui_root);
            remove();
            gui_root.addModalForm(new AllyIsleForm(campaign, gui_root, island, sail));
        });
        gift.setDisabled(gold < GIFT);
        button(i18n("form_back"), this::remove);
        done();
    }
}
