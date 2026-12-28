package com.oddlabs.tt.gui;

import com.oddlabs.tt.event.LocalEventQueue;
import com.oddlabs.tt.font.Font;
import com.oddlabs.tt.font.TextLayout;
import com.oddlabs.tt.font.TextLineRenderer;
import com.oddlabs.tt.mods.Mod;
import com.oddlabs.tt.mods.ModPictures;
import com.oddlabs.tt.render.GUIRenderer;
import com.oddlabs.util.Color;
import org.joml.Vector4fc;
import org.jspecify.annotations.NonNull;

/** What appears beside a square on the Mods page: pictures of the game, one after the other, and a summary of it. */
public final class ModCard extends GUIObject {
    private static final int WIDTH = 416;
    private static final int PICTURE_HEIGHT = WIDTH * 9 / 16;
    private static final int PADDING = 10;
    private static final int GAP = 6;
    private static final Vector4fc GROUND = Color.argb4v(0xF4_1C_16_10);
    private static final Vector4fc EDGE = Color.argb4v(0xFF_E8_B0_50);
    private static final Vector4fc FAINT = Color.argb4v(0xFF_C0_B0_98);

    private final @NonNull ModPictures pictures;
    private final @NonNull String title;
    private final @NonNull String origin;
    private final @NonNull TextLayout summary;
    private final int picture_height;
    private final float start_time;

    /** @param origin who made the mod, and which version it is */
    public ModCard(@NonNull Mod mod, @NonNull ModPictures pictures, @NonNull String origin, float time) {
        this.pictures = pictures;
        this.title = mod.title();
        this.origin = origin;
        this.start_time = time;
        Font font = Skin.getSkin().getEditFont();
        summary = new TextLayout(font, mod.summary(), WIDTH);
        picture_height = pictures.hasPreviews() ? PICTURE_HEIGHT + PADDING : 0;
        int height = 2 * PADDING + picture_height + Skin.getSkin().getHeadlineFont().getHeight();
        if (!origin.isEmpty())
            height += font.getHeight();
        if (!mod.summary().isEmpty())
            height += GAP + summary.getTextHeight();
        setDim(WIDTH + 2 * PADDING, height);
    }

    @Override
    protected void renderGeometry(@NonNull GUIRenderer renderer) {
        renderer.drawColoredQuad(0, 0, getWidth(), getHeight(), EDGE);
        renderer.drawColoredQuad(1, 1, getWidth() - 2, getHeight() - 2, GROUND);
        float y = getHeight() - PADDING;
        if (picture_height > 0) {
            pictures.renderPreview(renderer, PADDING, y - PICTURE_HEIGHT, WIDTH, PICTURE_HEIGHT,
                    LocalEventQueue.getQueue().getTime() - start_time);
            y -= picture_height;
        }
        Font headline = Skin.getSkin().getHeadlineFont();
        y -= headline.getHeight();
        TextLineRenderer.render(renderer, headline, title, PADDING, y, Float.NEGATIVE_INFINITY, PADDING + WIDTH,
                Color.WHITE);
        Font font = Skin.getSkin().getEditFont();
        if (!origin.isEmpty()) {
            y -= font.getHeight();
            TextLineRenderer.render(renderer, font, origin, PADDING, y, Float.NEGATIVE_INFINITY, PADDING + WIDTH,
                    FAINT);
        }
        y -= GAP + font.getHeight();
        TextLineRenderer.render(renderer, summary, PADDING, y, Color.WHITE);
    }
}
