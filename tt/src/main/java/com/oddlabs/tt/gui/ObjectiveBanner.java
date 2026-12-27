package com.oddlabs.tt.gui;

import com.oddlabs.tt.font.Font;
import com.oddlabs.tt.font.TextLineRenderer;
import com.oddlabs.tt.render.GUIRenderer;
import com.oddlabs.util.Color;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.List;

/**
 * The current task of a story island, at the top of the screen: a small see-through panel with the island's name as
 * a gold title and the task under it, wrapped over as many lines as it needs (it was one headline-font line 520
 * pixels wide, and longer tasks were cut off). It keeps itself centred at the top of the screen.
 */
public final class ObjectiveBanner extends GUIObject {
    private static final Vector4fc PANEL = new Vector4f(.05f, .04f, .03f, .58f);
    private static final Vector4fc RIM = new Vector4f(.86f, .68f, .32f, .6f);
    private static final Vector4fc TITLE = new Vector4f(1f, .84f, .45f, 1f);
    private static final int PAD = 6;
    private static final int MAX_WIDTH = 640;
    private static final int TOP_MARGIN = 10;

    private final @NonNull GUIRoot root;
    private final @NonNull Font font;
    private final @NonNull String title;
    private final List<String> lines = new ArrayList<>();
    private String text = "";

    public ObjectiveBanner(@NonNull GUIRoot root, @NonNull CharSequence title) {
        this.root = root;
        this.font = Skin.getSkin().getEditFont();
        this.title = title.toString();
        layout();
    }

    public void setText(@NonNull CharSequence text) {
        String t = text.toString();
        if (t.equals(this.text))
            return;
        this.text = t;
        layout();
    }

    private void layout() {
        lines.clear();
        int max = Math.min(MAX_WIDTH, Math.max(200, root.getWidth() - 40)) - 2 * PAD;
        for (String para : text.split("\n")) {
            StringBuilder line = new StringBuilder();
            for (String word : para.split(" ")) {
                if (word.isEmpty())
                    continue;
                String next = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty() && font.getWidth(next) > max) {
                    lines.add(line.toString());
                    line.setLength(0);
                    line.append(word);
                } else {
                    line.setLength(0);
                    line.append(next);
                }
            }
            if (!line.isEmpty())
                lines.add(line.toString());
        }
        int w = title.isEmpty() ? 0 : font.getWidth(title);
        for (String l : lines)
            w = Math.max(w, font.getWidth(l));
        int line_h = font.getHeight() + 1;
        int n = lines.size() + (title.isEmpty() ? 0 : 1);
        setDim(w + 2 * PAD, Math.max(1, n) * line_h + 2 * PAD);
        setPos((root.getWidth() - getWidth()) / 2, root.getHeight() - getHeight() - TOP_MARGIN);
    }

    @Override
    public void displayChangedNotify(int width, int height) {
        layout();
    }

    @Override
    protected void renderGeometry(@NonNull GUIRenderer renderer) {
        if (lines.isEmpty())
            return;
        int w = getWidth(), h = getHeight();
        renderer.drawColoredQuad(0, 0, w, h, PANEL);
        renderer.drawColoredQuad(0, h - 2, w, 2, RIM);
        renderer.drawColoredQuad(0, 0, w, 1, RIM);
        int line_h = font.getHeight() + 1;
        float y = h - PAD - line_h;
        if (!title.isEmpty()) {
            TextLineRenderer.render(renderer, font, title, (w - font.getWidth(title)) / 2f, y, Float.NEGATIVE_INFINITY,
                    Float.POSITIVE_INFINITY, TITLE);
            y -= line_h;
        }
        for (String l : lines) {
            TextLineRenderer.render(renderer, font, l, (w - font.getWidth(l)) / 2f, y, Float.NEGATIVE_INFINITY,
                    Float.POSITIVE_INFINITY, Color.WHITE);
            y -= line_h;
        }
    }
}
