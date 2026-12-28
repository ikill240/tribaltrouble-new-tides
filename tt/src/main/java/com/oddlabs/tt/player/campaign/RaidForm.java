package com.oddlabs.tt.player.campaign;

import com.oddlabs.net.NetworkSelector;
import com.oddlabs.tt.gui.Form;
import com.oddlabs.tt.gui.GUIRoot;
import com.oddlabs.tt.gui.HorizButton;
import com.oddlabs.tt.gui.Label;
import com.oddlabs.tt.gui.LabelBox;
import com.oddlabs.tt.gui.Skin;
import org.jspecify.annotations.NonNull;

import java.util.function.Consumer;

import static com.oddlabs.tt.gui.Placement.BOTTOM_LEFT;

/**
 * On the sea chart: raiders are attacking one of the tribe's islands. Sail there and defend it; let the island's own
 * chief defend it and watch; send the allied tribes too (and watch); let the allies settle it; or leave it to the
 * island's chief without watching.
 */
final class RaidForm extends Form {
    private static final int BUTTON_WIDTH = 360;

    RaidForm(@NonNull SagaCampaign campaign, @NonNull NetworkSelector network, @NonNull GUIRoot gui_root, int island,
            int strength, boolean ally_isle) {
        if (ally_isle) { // an allied tribe's island: help them, or let them handle it
            Label headline = new Label(SagaIsland.i18n("raid_header"), Skin.getSkin().getHeadlineFont());
            addChild(headline);
            LabelBox text = new LabelBox(SagaIsland.i18n("ally_raid_text", campaign.islandName(island), strength,
                    SagaIsland.friendName(campaign.isNativeTribe(), island), campaign.getState().getFriendship(island)),
                    Skin.getSkin().getEditFont(), BUTTON_WIDTH + 40);
            addChild(text);
            headline.place();
            text.place(headline, BOTTOM_LEFT);
            HorizButton help = button(SagaIsland.i18n("ally_raid_help"), () -> {
                remove();
                campaign.defend(network, gui_root, island, SagaCampaign.DEFEND_HELP);
            });
            help.place(text, BOTTOM_LEFT);
            HorizButton before = help;
            if (campaign.allies(island).length > 0) {
                // sail there with other allies of ours
                HorizButton together = button(SagaIsland.i18n("ally_raid_together"), () -> {
                    remove();
                    choose(campaign, gui_root, island,
                            _ -> campaign.defend(network, gui_root, island, SagaCampaign.DEFEND_HELP),
                            () -> gui_root.addModalForm(new RaidForm(campaign, network, gui_root, island, strength,
                                    true)));
                });
                together.place(help, BOTTOM_LEFT);
                before = together;
            }
            HorizButton leave = button(SagaIsland.i18n("ally_raid_leave"), () -> {
                remove();
                campaign.resolve(gui_root, island, strength, false);
            });
            leave.place(before, BOTTOM_LEFT);
            compileCanvas();
            centerPos();
            return;
        }
        int allies = campaign.allies(island).length;
        Label headline = new Label(SagaIsland.i18n("raid_header"), Skin.getSkin().getHeadlineFont());
        addChild(headline);
        LabelBox text = new LabelBox(SagaIsland.i18n("raid_text", campaign.islandName(island), strength,
                SagaIsland.i18n("raid_allies", allies)), Skin.getSkin().getEditFont(), BUTTON_WIDTH + 40);
        addChild(text);
        headline.place();
        text.place(headline, BOTTOM_LEFT);
        HorizButton defend = button(SagaIsland.i18n("raid_defend"), () -> {
            remove();
            campaign.defend(network, gui_root, island, SagaCampaign.DEFEND_SELF);
        });
        defend.place(text, BOTTOM_LEFT);
        // the island's own chief: the tribe there is commanded for the player (watch it, or just hear how it went)
        HorizButton chief = button(SagaIsland.i18n("raid_chief_watch"), () -> {
            remove();
            campaign.defend(network, gui_root, island, SagaCampaign.DEFEND_AUTO);
        });
        chief.place(defend, BOTTOM_LEFT);
        HorizButton last = chief;
        if (allies > 0) {
            HorizButton watch = button(SagaIsland.i18n("raid_ally_watch"), () -> {
                remove();
                choose(campaign, gui_root, island,
                        _ -> campaign.defend(network, gui_root, island, SagaCampaign.DEFEND_ALLY),
                        () -> gui_root.addModalForm(new RaidForm(campaign, network, gui_root, island, strength,
                                false)));
            });
            watch.place(last, BOTTOM_LEFT);
            HorizButton auto = button(SagaIsland.i18n("raid_ally_auto"), () -> {
                remove();
                choose(campaign, gui_root, island,
                        _ -> campaign.resolve(gui_root, island, strength, true),
                        () -> gui_root.addModalForm(new RaidForm(campaign, network, gui_root, island, strength,
                                false)));
            });
            auto.place(watch, BOTTOM_LEFT);
            last = auto;
        }
        HorizButton leave = button(SagaIsland.i18n("raid_leave"), () -> {
            remove();
            campaign.resolve(gui_root, island, strength, false);
        });
        leave.place(last, BOTTOM_LEFT);
        compileCanvas();
        centerPos();
    }

    private @NonNull HorizButton button(@NonNull String caption, @NonNull Runnable action) {
        HorizButton b = new HorizButton(caption, BUTTON_WIDTH);
        b.addMouseClickListener((_, _, _, _) -> action.run());
        addChild(b);
        return b;
    }

    @Override
    protected void doCancel() {
        // (a raid has to be answered)
    }

    /** Which of the allies to call. */
    private static void choose(@NonNull SagaCampaign campaign, @NonNull GUIRoot gui_root, int island,
            @NonNull Consumer<int[]> then,
            @NonNull Runnable back) {
        gui_root.addModalForm(new ChooseAlliesForm(campaign, SagaIsland.i18n("call_header"), SagaIsland.i18n(
                "call_text"),
                campaign.allies(island), false, SagaIsland.i18n("call_yes"), SagaIsland.i18n("form_back"), who -> {
                    campaign.setDefenders(who);
                    then.accept(who);
                }, back));
    }
}
