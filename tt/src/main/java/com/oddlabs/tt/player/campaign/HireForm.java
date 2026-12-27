package com.oddlabs.tt.player.campaign;

import com.oddlabs.tt.gui.Form;
import com.oddlabs.tt.gui.GUIRoot;
import com.oddlabs.tt.gui.HorizButton;
import com.oddlabs.tt.gui.Label;
import com.oddlabs.tt.gui.LabelBox;
import com.oddlabs.tt.gui.Skin;
import com.oddlabs.tt.model.ExtendedResources;
import org.jspecify.annotations.NonNull;

import static com.oddlabs.tt.gui.Placement.BOTTOM_LEFT;

/**
 * Before a battle against more than one tribe: hire the allied tribes to fight beside us, for gold from the home
 * armory. The fee is lower the more the tribes have helped each other (defending each other's islands, earlier hires).
 */
final class HireForm extends Form {
    private static final int BUTTON_WIDTH = 360;

    HireForm(@NonNull SagaCampaign campaign, @NonNull GUIRoot gui_root, @NonNull Runnable next) {
        CampaignState state = campaign.getState();
        int fee = campaign.hireFee();
        int gold = state.getSagaStock()[ExtendedResources.GOLD];
        Label headline = new Label(SagaIsland.i18n("hire_header"), Skin.getSkin().getHeadlineFont());
        addChild(headline);
        LabelBox text = new LabelBox(SagaIsland.i18n("hire_text", fee, gold, state.getSagaFriendship()),
                Skin.getSkin().getEditFont(), BUTTON_WIDTH + 40);
        addChild(text);
        headline.place();
        text.place(headline, BOTTOM_LEFT);
        HorizButton hire = new HorizButton(SagaIsland.i18n("hire_yes", fee), BUTTON_WIDTH);
        hire.setDisabled(gold < fee);
        hire.addMouseClickListener((_, _, _, _) -> {
            if (state.getSagaStock()[ExtendedResources.GOLD] < fee)
                return;
            state.getSagaStock()[ExtendedResources.GOLD] -= fee;
            state.setSagaHired(true);
            state.addSagaFriendship(1);
            remove();
            next.run();
        });
        addChild(hire);
        hire.place(text, BOTTOM_LEFT);
        HorizButton no = new HorizButton(SagaIsland.i18n("hire_no"), BUTTON_WIDTH);
        no.addMouseClickListener((_, _, _, _) -> {
            state.setSagaHired(false);
            remove();
            next.run();
        });
        addChild(no);
        no.place(hire, BOTTOM_LEFT);
        compileCanvas();
        centerPos();
    }
}
