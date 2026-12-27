package com.oddlabs.tt.player.campaign;

import com.oddlabs.tt.gui.ButtonObject;
import com.oddlabs.tt.gui.CancelButton;
import com.oddlabs.tt.gui.Form;
import com.oddlabs.tt.gui.GUIRoot;
import com.oddlabs.tt.gui.Group;
import com.oddlabs.tt.gui.Label;
import com.oddlabs.tt.gui.OKButton;
import com.oddlabs.tt.gui.Origin;
import com.oddlabs.tt.gui.Skin;
import com.oddlabs.tt.gui.Slider;
import com.oddlabs.tt.model.Race;
import org.jspecify.annotations.NonNull;

import static com.oddlabs.tt.gui.Placement.BOTTOM_LEFT;
import static com.oddlabs.tt.gui.Placement.LEFT_MID;
import static com.oddlabs.tt.gui.Placement.RIGHT_MID;

/**
 * Before sailing from the home island in The Rising Tide: how many of the home's peons and warriors go along, and
 * how much of the home armory's stock is loaded. Writes the choice into the campaign state's expedition (taken from
 * the home only if the island is won - the expedition's survivors come back then).
 */
final class ExpeditionForm extends Form {
    /**
     * What the ships may carry from home, by the Dock's Cargo Holds level: the share of the home's warriors, of its
     * peons and of the armory's stock (on top of the people every island gives the tribe to start with).
     */
    // [chart page][Cargo Holds level] - the far sea and the Rift let more sail
    static final int[][] WARRIOR_PERCENT = {{6, 9, 12, 15}, {8, 12, 16, 20}, {8, 12, 16, 20}};
    static final int[][] PEON_PERCENT = {{10, 15, 20, 25}, {15, 20, 25, 30}, {15, 20, 25, 30}};
    static final int[][] STOCK_PERCENT = {{12, 18, 24, 30}, {16, 24, 32, 40}, {20, 30, 40, 50}};
    private static final int SLIDER_WIDTH = 220;

    private final @NonNull CampaignState state;
    private final @NonNull Slider peons;
    private final @NonNull Slider warriors;
    private final @NonNull Slider supplies;

    ExpeditionForm(@NonNull GUIRoot gui_root, @NonNull CampaignState state, int page, @NonNull Runnable sail) {
        int pg = Math.clamp(page, 0, 2);
        this.state = state;
        int[] home = state.getSagaUnits();
        int home_warriors = 0;
        for (int u = 0; u < home.length; u++)
            if (SagaIsland.isWarrior(u))
                home_warriors += home[u];
        int cargo = Math.min(3, state.getSagaResearch()[com.oddlabs.tt.model.ResearchContainer.CARGO]);
        int max_peons = share(home[Race.UNIT_PEON], PEON_PERCENT[pg][cargo]);
        int max_warriors = share(home_warriors, WARRIOR_PERCENT[pg][cargo]);
        int stock_cap = STOCK_PERCENT[pg][cargo];

        Label headline = new Label(SagaIsland.i18n("exp_caption"), Skin.getSkin().getHeadlineFont());
        addChild(headline);
        Label info = new Label(SagaIsland.i18n("exp_info", home[Race.UNIT_PEON], home_warriors, max_peons, max_warriors,
                stock_cap), Skin.getSkin().getEditFont());
        addChild(info);

        Group group = new Group();
        peons = new Slider(SLIDER_WIDTH, 0, Math.max(1, max_peons), max_peons);
        warriors = new Slider(SLIDER_WIDTH, 0, Math.max(1, max_warriors), max_warriors);
        supplies = new Slider(SLIDER_WIDTH, 0, Math.max(1, stock_cap), stock_cap);
        peons.setDisabled(max_peons == 0);
        warriors.setDisabled(max_warriors == 0);
        Label peons_label = new Label(SagaIsland.i18n("exp_peons"), Skin.getSkin().getEditFont(), 100);
        Label warriors_label = new Label(SagaIsland.i18n("exp_warriors"), Skin.getSkin().getEditFont(), 100);
        Label supplies_label = new Label(SagaIsland.i18n("exp_supplies"), Skin.getSkin().getEditFont(), 100);
        Label peons_value = new Label(String.valueOf(max_peons), Skin.getSkin().getEditFont(), 60);
        Label warriors_value = new Label(String.valueOf(max_warriors), Skin.getSkin().getEditFont(), 60);
        Label supplies_value = new Label(SagaIsland.i18n("exp_percent", stock_cap), Skin.getSkin().getEditFont(), 60);
        peons.addValueListener(v -> peons_value.setText(String.valueOf(Math.min(v, max_peons))));
        warriors.addValueListener(v -> warriors_value.setText(String.valueOf(Math.min(v, max_warriors))));
        supplies.addValueListener(v -> supplies_value.setText(SagaIsland.i18n("exp_percent", Math.min(v, stock_cap))));
        for (var o : new com.oddlabs.tt.gui.GUIObject[]{peons_label, peons, peons_value, warriors_label, warriors, warriors_value, supplies_label, supplies, supplies_value})
            group.addChild(o);
        peons_label.place();
        peons.place(peons_label, RIGHT_MID);
        peons_value.place(peons, RIGHT_MID);
        warriors_label.place(peons_label, BOTTOM_LEFT);
        warriors.place(warriors_label, RIGHT_MID);
        warriors_value.place(warriors, RIGHT_MID);
        supplies_label.place(warriors_label, BOTTOM_LEFT);
        supplies.place(supplies_label, RIGHT_MID);
        supplies_value.place(supplies, RIGHT_MID);
        group.compileCanvas();
        addChild(group);
        final int peon_cap = max_peons, warrior_cap = max_warriors, stock_max = stock_cap;

        ButtonObject ok = new OKButton(100);
        ok.addMouseClickListener((_, _, _, _) -> {
            choose(Math.min(peons.getValue(), peon_cap), Math.min(warriors.getValue(), warrior_cap),
                    Math.min(supplies.getValue(), stock_max));
            remove();
            sail.run();
        });
        addChild(ok);
        ButtonObject cancel = new CancelButton(100);
        cancel.addMouseClickListener((_, _, _, _) -> cancel());
        addChild(cancel);

        headline.place();
        info.place(headline, BOTTOM_LEFT);
        group.place(info, BOTTOM_LEFT);
        cancel.place(Origin.AT_END);
        ok.place(cancel, LEFT_MID);
        compileCanvas();
        centerPos();
    }

    /** A share of n (rounded up, so a share of a few is still one). */
    private static int share(int n, int percent) {
        return n <= 0 ? 0 : (n * percent + 99) / 100;
    }

    private void choose(int peon_count, int warrior_count, int pct) {
        int[] home = state.getSagaUnits();
        int[] stock = state.getSagaStock();
        state.clearSagaExpedition();
        int[] exp = state.getSagaExpedition();
        exp[Race.UNIT_PEON] = Math.min(peon_count, home[Race.UNIT_PEON]);
        int left = warrior_count;
        for (int u = home.length - 1; u >= 0 && left > 0; u--) // the strongest first
            if (SagaIsland.isWarrior(u)) {
                int n = Math.min(left, home[u]);
                exp[u] = n;
                left -= n;
            }
        for (int i = 0; i < CampaignState.SAGA_STOCKS; i++)
            exp[CampaignState.SAGA_UNITS + i] = stock[i] * pct / 100;
    }
}
