package com.oddlabs.tt.gui;

import com.oddlabs.tt.font.TextLineRenderer;
import com.oddlabs.tt.render.GUIRenderer;
import com.oddlabs.util.Color;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.util.List;

public final class ToolTipBox extends TextField {
    static final float MAX_DELAY_SECONDS = 1.5f;

    private @Nullable List<@NonNull IconQuad> icons;

    public ToolTipBox() {
        super(Skin.getSkin().getEditFont(), 200);
    }

    @Override
    protected void renderGeometry(@NonNull GUIRenderer renderer) {
        throw new UnsupportedOperationException(
                "ToolTipBox.renderGeometry should not be called directly. Use render(GUIRenderer, ...)");
    }

    public void append(@Nullable List<@NonNull IconQuad> icons) {
        this.icons = icons;
    }

    @Override
    public void clear() {
        super.clear();
        icons = null;
    }

    public void render(@NonNull GUIRenderer renderer, int center_x, int top_y, int width, int height) {
        if (getText().isEmpty())
            return;
        // a small dark see-through panel, one line or several (the first of several as a title)
        String all = getText().toString();
        renderLines(renderer, all.split("\n"), center_x, top_y, width, height);
    }

    private static final org.joml.Vector4fc PANEL = new org.joml.Vector4f(.05f, .04f, .03f, .62f); // see-through
    private static final org.joml.Vector4fc RIM = new org.joml.Vector4f(.86f, .68f, .32f, .55f);
    private static final float ICON_SCALE = 0.75f; // cost icons a little smaller
    private static final org.joml.Vector4fc TITLE = new org.joml.Vector4f(1f, .84f, .45f, 1f);

    /**
     * A tooltip of several lines (a unit's stats, its counters): a dark panel with a gold rim, the first line as the
     * title.
     */
    private void renderLines(@NonNull GUIRenderer renderer, String @NonNull [] lines, int center_x, int top_y,
            int width, int height) {
        int pad = 4;
        int line_h = getFont().getHeight() + 1;
        int icons_w = 0;
        if (icons != null && !icons.isEmpty()) {
            for (IconQuad icon : icons)
                icons_w += (int) (icon.getWidth() * ICON_SCALE) / 3;
            icons_w += (int) (icons.getLast().getWidth() * ICON_SCALE) * 2 / 3 + pad;
            line_h = Math.max(line_h, (int) (icons.getLast().getHeight() * ICON_SCALE)); // the title line holds the icons
        }
        int w = 0;
        for (int i = 0; i < lines.length; i++)
            w = Math.max(w, getFont().getWidth(lines[i]) + (i == 0 ? icons_w : 0));
        int box_w = w + 2 * pad;
        int text_h = getFont().getHeight() + 1;
        int box_h = line_h + (lines.length - 1) * text_h + 2 * pad;
        float x = Math.clamp(center_x - box_w / 2f, 0, Math.max(0, width - box_w));
        float y = Math.clamp(top_y - box_h, 0, Math.max(0, height - box_h));
        renderer.drawColoredQuad(x, y, box_w, box_h, PANEL);
        renderer.drawColoredQuad(x, y + box_h - 2, box_w, 2, RIM);
        renderer.drawColoredQuad(x, y, box_w, 1, RIM);
        for (int i = 0; i < lines.length; i++) {
            float ly = i == 0 ? y + box_h - pad - line_h + (line_h - text_h) / 2f : y + box_h - pad - line_h - i * text_h;
            TextLineRenderer.render(renderer, getFont(), lines[i], x + pad, ly, Float.NEGATIVE_INFINITY,
                    Float.POSITIVE_INFINITY, i == 0 && lines.length > 1 ? TITLE : Color.WHITE);
        }
        if (icons_w > 0) { // the costs, at the end of the title line (a little smaller)
            float iw = icons.getLast().getWidth() * ICON_SCALE;
            float render_x = x + box_w - pad - iw;
            float title_mid = y + box_h - pad - line_h / 2f;
            for (IconQuad icon : icons) {
                float icw = icon.getWidth() * ICON_SCALE, ich = icon.getHeight() * ICON_SCALE;
                renderer.drawIcon(icon, render_x, title_mid - ich / 2f, icw, ich);
                render_x -= icw / 3f;
            }
        }
    }
}
