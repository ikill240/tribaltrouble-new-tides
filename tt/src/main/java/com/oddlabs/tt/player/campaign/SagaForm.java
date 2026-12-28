package com.oddlabs.tt.player.campaign;

import com.oddlabs.tt.gui.Form;
import com.oddlabs.tt.gui.GUIObject;
import com.oddlabs.tt.gui.HorizButton;
import com.oddlabs.tt.gui.Label;
import com.oddlabs.tt.gui.LabelBox;
import com.oddlabs.tt.gui.Skin;
import org.jspecify.annotations.NonNull;

import static com.oddlabs.tt.gui.Placement.BOTTOM_LEFT;

/** A New Tides campaign question: a headline, a text, and what can be chosen one below the other. */
abstract class SagaForm extends Form {

    private static final int WIDTH = 420;

    private GUIObject last;

    final void head(@NonNull String title, @NonNull String text) {
        Label headline = new Label(title, Skin.getSkin().getHeadlineFont());
        addChild(headline);
        headline.place();
        LabelBox box = new LabelBox(text, Skin.getSkin().getEditFont(), WIDTH);
        addChild(box);
        box.place(headline, BOTTOM_LEFT);
        last = box;
    }

    final void add(@NonNull GUIObject o) {
        addChild(o);
        o.place(last, BOTTOM_LEFT);
        last = o;
    }

    final @NonNull HorizButton button(@NonNull String caption, @NonNull Runnable action) {
        HorizButton b = new HorizButton(caption, WIDTH);
        b.addMouseClickListener((_, _, _, _) -> action.run());
        add(b);
        return b;
    }

    final void done() {
        compileCanvas();
        centerPos();
    }

    static @NonNull String i18n(@NonNull String key, Object @NonNull... args) {
        return SagaIsland.i18n(key, args);
    }
}
