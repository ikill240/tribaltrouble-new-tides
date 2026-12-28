package com.oddlabs.tt.player.campaign;

import com.oddlabs.tt.gui.CheckBox;
import com.oddlabs.tt.gui.HorizButton;
import com.oddlabs.tt.model.ExtendedResources;
import org.jspecify.annotations.NonNull;

import java.util.function.Consumer;
import java.util.stream.IntStream;

/** One or more of the allies, ticked: to hire for gold, or to call to a defence. */
final class ChooseAlliesForm extends SagaForm {

    private final @NonNull SagaCampaign campaign;
    private final CheckBox @NonNull [] boxes;
    private final int @NonNull [] allies;
    private final boolean pay;
    private final @NonNull HorizButton ok;

    ChooseAlliesForm(
            @NonNull SagaCampaign campaign,
            @NonNull String title,
            @NonNull String text,
            int @NonNull [] allies,
            boolean pay,
            @NonNull String yes,
            @NonNull String no,
            @NonNull Consumer<int[]> chosen,
            @NonNull Runnable none
    ) {
        this.campaign = campaign;
        this.allies = allies;
        this.pay = pay;
        CampaignState state = campaign.getState();
        head(title, text);
        boxes = new CheckBox[allies.length];
        for (int i = 0; i < allies.length; i++) {
            String who = SagaIsland.friendName(campaign.isNativeTribe(), allies[i]);
            boxes[i] = new CheckBox(
                    false,
                    i18n(
                            pay ? "ally_line_fee" : "ally_line",
                            who,
                            campaign.islandName(allies[i]),
                            state.getFriendship(allies[i]),
                            campaign.hireFee(allies[i])
                    )
            );
            boxes[i].addCheckBoxListener(_ -> count());
            add(boxes[i]);
        }
        ok = button(yes, () -> {
            int[] who = ticked();
            if (who.length == 0 || fee(who) > gold()) return;
            state.getSagaStock()[ExtendedResources.GOLD] -= fee(who);
            remove();
            chosen.accept(who);
        });
        button(no, () -> {
            remove();
            none.run();
        });
        count();
        done();
    }

    private int @NonNull [] ticked() {
        return IntStream.range(0, allies.length).filter(i -> boxes[i].isMarked()).map(i -> allies[i]).toArray();
    }

    private int fee(int @NonNull [] who) {
        return pay ? IntStream.of(who).map(campaign::hireFee).sum() : 0;
    }

    private int gold() {
        return campaign.getState().getSagaStock()[ExtendedResources.GOLD];
    }

    private void count() {
        int[] who = ticked();
        ok.setDisabled(who.length == 0 || fee(who) > gold());
    }
}
