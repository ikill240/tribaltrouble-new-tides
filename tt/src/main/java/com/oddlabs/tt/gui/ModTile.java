package com.oddlabs.tt.gui;

import com.oddlabs.tt.font.Font;
import com.oddlabs.tt.font.TextLayout;
import com.oddlabs.tt.font.TextLineRenderer;
import com.oddlabs.tt.input.GameAction;
import com.oddlabs.tt.input.InputEvent;
import com.oddlabs.tt.input.InputPhase;
import com.oddlabs.tt.mods.Mod;
import com.oddlabs.tt.mods.ModPictures;
import com.oddlabs.tt.render.GUIRenderer;
import com.oddlabs.util.Color;
import org.joml.Vector4fc;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * A square on the Mods page: the picture of a game with its title across the bottom. The one without a mod is the empty
 * square that asks for a file.
 */
public final class ModTile extends RadioButtonGroupElement {
    public static final int SIZE = 190;
    private static final int STRIP = 34;
    private static final int PADDING = 8;
    private static final int PLUS_LENGTH = 56;
    private static final int PLUS_WIDTH = 8;
    private static final Vector4fc SHADE = Color.argb4v(0xC0_10_0C_08);
    private static final Vector4fc GROUND = Color.argb4v(0x90_10_0C_08);
    private static final Vector4fc DIMMED = Color.argb4v(0xFF_C8_C8_C8);
    private static final Vector4fc EDGE = Color.argb4v(0xFF_4A_3A_28);
    private static final Vector4fc EDGE_MARKED = Color.argb4v(0xFF_E8_B0_50);
    private static final Vector4fc EDGE_HOVERED = Color.argb4v(0xFF_FF_E8_B8);
    private static final Vector4fc FAINT = Color.argb4v(0xFF_C0_B0_98);

    private final @Nullable Mod mod;
    private final @Nullable ModPictures pictures;
    private final @NonNull TextLayout title;
    private final @NonNull String badge;
    private final @NonNull Runnable clicked;
    private final @NonNull Runnable double_clicked;
    private boolean touched;

    /**
     * @param badge          what to say in the corner, or an empty text
     * @param clicked        called when the square is picked
     * @param double_clicked called when it is picked in a hurry
     */
    public ModTile(@NonNull Mod mod, @NonNull ModPictures pictures, @NonNull String badge, boolean marked,
            @NonNull RadioButtonGroup group, @NonNull Runnable clicked, @NonNull Runnable double_clicked) {
        this(mod, pictures, mod.title(), badge, marked, group, clicked, double_clicked);
    }

    /** The empty square. */
    public ModTile(@NonNull String text, @NonNull RadioButtonGroup group, @NonNull Runnable clicked) {
        this(null, null, text, "", false, group, clicked, () -> {
        });
    }

    private ModTile(@Nullable Mod mod, @Nullable ModPictures pictures, @NonNull String title, @NonNull String badge,
            boolean marked, @NonNull RadioButtonGroup group, @NonNull Runnable clicked,
            @NonNull Runnable double_clicked) {
        super(marked, group);
        this.mod = mod;
        this.pictures = pictures;
        this.title = new TextLayout(Skin.getSkin().getEditFont(), title, SIZE - 2 * PADDING);
        this.badge = badge;
        this.clicked = clicked;
        this.double_clicked = double_clicked;
        setDim(SIZE, SIZE);
        setCanFocus(true);
    }

    public @Nullable Mod getMod() {
        return mod;
    }

    public @Nullable ModPictures getPictures() {
        return pictures;
    }

    /** {@return whether to tell more about this one: the mouse rests on it, or the keyboard got here} */
    public boolean isLookedAt() {
        return isHovered() || (isActive() && !touched);
    }

    /** Takes the focus without telling more about the game, for when the page opens. */
    public void setFocusQuietly() {
        setFocus();
        touched = true;
    }

    @Override
    protected void focusNotify(boolean focus) {
        if (!focus)
            touched = false;
        else if (pictures != null)
            pictures.loadPreviews();
    }

    @Override
    protected void mouseEntered() {
        if (pictures != null)
            pictures.loadPreviews();
    }

    @Override
    protected void mousePressed(@NonNull MouseButton button, int x, int y) {
        touched = true;
    }

    @Override
    protected void mouseClicked(@NonNull MouseButton button, int x, int y, int clicks) {
        if (mod != null)
            super.mouseClicked(button, x, y, clicks);
        clicked.run();
        if (clicks > 1)
            double_clicked.run();
    }

    @Override
    protected void handleInput(@NonNull InputEvent event) {
        if (event.getPhase() == InputPhase.PRESSED || event.getPhase() == InputPhase.REPEAT) {
            FocusDirection direction = event.consumeAction(
                    GameAction.UI_NAV_LEFT) ? FocusDirection.LEFT : event.consumeAction(
                            GameAction.UI_NAV_RIGHT) ? FocusDirection.RIGHT : event.consumeAction(
                                    GameAction.UI_NAV_UP) ? FocusDirection.UP : event.consumeAction(
                                            GameAction.UI_NAV_DOWN) ? FocusDirection.DOWN : null;
            if (direction != null) {
                getParent().switchFocus(direction, false);
                if (getParent() instanceof ScrollableGroup group)
                    group.scrollToFocus();
                event.consume();
                return;
            }
        }
        super.handleInput(event);
    }

    @Override
    protected void renderGeometry(@NonNull GUIRenderer renderer) {
        boolean lit = isHovered() || isActive();
        renderer.drawColoredQuad(0, 0, SIZE, SIZE, lit ? EDGE_HOVERED : isMarked() ? EDGE_MARKED : EDGE);
        int edge = lit || isMarked() ? 3 : 2;
        int inner = SIZE - 2 * edge;
        renderer.drawColoredQuad(edge, edge, inner, inner, Color.BLACK);
        if (pictures == null || !pictures.renderTile(renderer, edge, edge, inner, lit
                || isMarked() ? Color.WHITE : DIMMED))
            renderer.drawColoredQuad(edge, edge, inner, inner, GROUND);

        Font font = Skin.getSkin().getEditFont();
        if (mod == null) {
            Vector4fc color = lit ? EDGE_HOVERED : FAINT;
            float middle = SIZE / 2f + 16;
            renderer.drawColoredQuad(SIZE / 2f - PLUS_LENGTH / 2f, middle - PLUS_WIDTH / 2f, PLUS_LENGTH, PLUS_WIDTH,
                    color);
            renderer.drawColoredQuad(SIZE / 2f - PLUS_WIDTH / 2f, middle - PLUS_LENGTH / 2f, PLUS_WIDTH, PLUS_LENGTH,
                    color);
            float y = 36;
            for (TextLayout.Line line : title.getLines()) {
                renderCentered(renderer, font, line.content(), y, color);
                y -= font.getHeight();
            }
            return;
        }
        renderer.drawColoredQuad(edge, edge, inner, STRIP, SHADE);
        renderCentered(renderer, font, title.getLines().getFirst().content(), edge + (STRIP - font.getHeight()) / 2f,
                lit || isMarked() ? EDGE_HOVERED : Color.WHITE);
        if (!badge.isEmpty()) {
            int width = font.getWidth(badge) + 2 * PADDING;
            int height = font.getHeight() + 4;
            renderer.drawColoredQuad(SIZE - edge - width, SIZE - edge - height, width, height, SHADE);
            TextLineRenderer.render(renderer, font, badge, SIZE - edge - width + PADDING, SIZE - edge - height + 2,
                    Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, EDGE_MARKED);
        }
    }

    private static void renderCentered(@NonNull GUIRenderer renderer, @NonNull Font font, @NonNull CharSequence text,
            float y, @NonNull Vector4fc color) {
        TextLineRenderer.render(renderer, font, text, (SIZE - font.getWidth(text)) / 2f, y, Float.NEGATIVE_INFINITY,
                Float.POSITIVE_INFINITY, color);
    }
}
