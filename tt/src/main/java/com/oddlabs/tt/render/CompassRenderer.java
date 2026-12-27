package com.oddlabs.tt.render;

import com.oddlabs.tt.font.Font;
import com.oddlabs.tt.font.TextLineRenderer;
import com.oddlabs.util.Quad;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.NonNull;

/**
 * Renders a compass indicator in the bottom-right corner of the screen
 * showing cardinal directions relative to the camera's horizontal angle.
 * <p>
 * Uses the GUIRenderer's matrix stack for rotation so that tick marks,
 * the north needle, and labels are properly oriented along radial directions.
 */
public final class CompassRenderer {

    // Small, top-left (TT2 look): a dark disc with a gold rim, a tapered two-tone needle, N in red.
    private static final float RADIUS = 18f;
    private static final float MARGIN = 14f;
    private static final float BG_RADIUS = 20f;
    private static final int BG_SEGMENTS = 40;
    private static final float OUTLINE_RADIUS = 19f;
    private static final float OUTLINE_THICKNESS = 1.6f;
    private static final int OUTLINE_SEGMENTS = 40;
    private static final float TICK_LENGTH = 4f;
    private static final float NORTH_TICK_WIDTH = 2f;
    private static final float TICK_WIDTH = 1.2f;
    private static final float NEEDLE_LENGTH = 13f;
    private static final float NEEDLE_WIDTH = 5f;
    private static final float NEEDLE_START = 0f;
    private static final float LABEL_OFFSET = 9f;
    private static final float CENTER_DOT_SIZE = 3f;

    private static final Vector4fc BG_COLOR = new Vector4f(.06f, .05f, .04f, 0.62f);
    private static final Vector4fc OUTLINE_COLOR = new Vector4f(.86f, .68f, .32f, 0.9f);
    private static final Vector4fc NORTH_COLOR = new Vector4f(0.92f, 0.22f, 0.18f, 0.95f);
    private static final Vector4fc SOUTH_COLOR = new Vector4f(0.92f, 0.9f, 0.85f, 0.85f);
    private static final Vector4fc TICK_COLOR = new Vector4f(.86f, .68f, .32f, 0.7f);
    private static final Vector4fc CENTER_COLOR = new Vector4f(.86f, .68f, .32f, 1f);
    private static final Vector4fc LABEL_COLOR = new Vector4f(0.9f, 0.9f, 0.9f, 0f); // (only N is labelled)
    private static final Vector4fc NORTH_LABEL_COLOR = new Vector4f(1f, 0.35f, 0.3f, 1f);

    // Cardinal direction angles in world space (North = +Y = PI/2)
    private static final float NORTH_ANGLE = (float) (Math.PI / 2);
    private static final float EAST_ANGLE = 0f;
    private static final float SOUTH_ANGLE = (float) (-Math.PI / 2);
    private static final float WEST_ANGLE = (float) Math.PI;

    private CompassRenderer() {
    }

    public static void render(@NonNull GUIRenderer renderer, @NonNull Font font,
            float horizAngle, int screenWidth, int screenHeight) {
        float cx = BG_RADIUS + MARGIN; // top left
        float cy = screenHeight - BG_RADIUS - MARGIN - LABEL_OFFSET;

        drawCircle(renderer, cx, cy, BG_RADIUS, BG_SEGMENTS, BG_COLOR);
        drawRing(renderer, cx, cy, OUTLINE_RADIUS, OUTLINE_THICKNESS, OUTLINE_SEGMENTS, OUTLINE_COLOR);

        drawTick(renderer, cx, cy, horizAngle, EAST_ANGLE, TICK_WIDTH, TICK_COLOR);
        drawTick(renderer, cx, cy, horizAngle, SOUTH_ANGLE, TICK_WIDTH, TICK_COLOR);
        drawTick(renderer, cx, cy, horizAngle, WEST_ANGLE, TICK_WIDTH, TICK_COLOR);

        drawNeedle(renderer, cx, cy, horizAngle);
        renderer.drawColoredQuad(cx - CENTER_DOT_SIZE / 2, cy - CENTER_DOT_SIZE / 2,
                CENTER_DOT_SIZE, CENTER_DOT_SIZE, CENTER_COLOR);

        drawLabel(renderer, font, cx, cy, horizAngle, NORTH_ANGLE, "N", NORTH_LABEL_COLOR);
    }

    /**
     * Approximate a filled circle using wedge-shaped quads radiating from center.
     */
    private static void drawCircle(@NonNull GUIRenderer renderer, float cx, float cy,
            float radius, int segments, @NonNull Vector4fc color) {
        MatrixStack stack = renderer.getMatrixStack();
        float angleStep = 360f / segments;
        for (int i = 0; i < segments; i++) {
            stack.push();
            stack.translate(cx, cy, 0);
            stack.rotate(i * angleStep, 0, 0, 1);
            // Draw a tall thin quad that covers one wedge segment
            float halfWidth = radius * (float) Math.sin(Math.toRadians(angleStep / 2));
            renderer.drawColoredQuad(-halfWidth, 0, halfWidth * 2, radius, color);
            stack.pop();
        }
    }

    /**
     * Draw a circle outline as a ring of small rotated quads.
     */
    private static void drawRing(@NonNull GUIRenderer renderer, float cx, float cy,
            float radius, float thickness, int segments, @NonNull Vector4fc color) {
        MatrixStack stack = renderer.getMatrixStack();
        float angleStep = 360f / segments;
        float segmentLength = 2f * radius * (float) Math.sin(Math.toRadians(angleStep / 2));
        for (int i = 0; i < segments; i++) {
            stack.push();
            stack.translate(cx, cy, 0);
            stack.rotate(i * angleStep, 0, 0, 1);
            // Place a small quad at the rim, oriented tangentially
            renderer.drawColoredQuad(-segmentLength / 2, radius - thickness / 2,
                    segmentLength, thickness, color);
            stack.pop();
        }
    }

    /**
     * Draw a tick mark at the rim, properly rotated to point radially inward.
     */
    private static void drawTick(@NonNull GUIRenderer renderer, float cx, float cy,
            float horizAngle, float cardinalAngle, float width,
            @NonNull Vector4fc color) {
        float delta = cardinalAngle - horizAngle;
        float angleDeg = (float) Math.toDegrees(delta);

        MatrixStack stack = renderer.getMatrixStack();
        stack.push();
        stack.translate(cx, cy, 0);
        stack.rotate(angleDeg, 0, 0, 1);
        // Draw tick along the +Y axis (radially outward from center)
        float innerEdge = RADIUS - TICK_LENGTH;
        renderer.drawColoredQuad(-width / 2, innerEdge, width, TICK_LENGTH, color);
        stack.pop();
    }

    /**
     * Draw the north needle from near center outward toward north.
     */
    private static void drawNeedle(@NonNull GUIRenderer renderer, float cx, float cy,
            float horizAngle) {
        float delta = NORTH_ANGLE - horizAngle;
        float angleDeg = (float) Math.toDegrees(delta);

        MatrixStack stack = renderer.getMatrixStack();
        stack.push();
        stack.translate(cx, cy, 0);
        stack.rotate(angleDeg, 0, 0, 1);
        // a tapered blade: wide at the middle, a point at each end (red to the north, pale to the south)
        int slices = 8;
        float step = NEEDLE_LENGTH / slices;
        for (int i = 0; i < slices; i++) {
            float w = NEEDLE_WIDTH * (1f - (i + .5f) / slices);
            renderer.drawColoredQuad(-w / 2, NEEDLE_START + i * step, w, step + .3f, NORTH_COLOR);
            renderer.drawColoredQuad(-w / 2, -NEEDLE_START - (i + 1) * step, w, step + .3f, SOUTH_COLOR);
        }
        stack.pop();
    }

    /**
     * Draw a cardinal label at the correct position outside the compass circle.
     */
    private static void drawLabel(@NonNull GUIRenderer renderer, @NonNull Font font,
            float cx, float cy, float horizAngle,
            float cardinalAngle, @NonNull String label,
            @NonNull Vector4fc color) {
        float delta = cardinalAngle - horizAngle;
        float dx = -(float) Math.sin(delta);
        float dy = (float) Math.cos(delta);

        float labelDist = RADIUS + LABEL_OFFSET;
        float labelX = cx + dx * labelDist;
        float labelY = cy + dy * labelDist;

        Quad glyph = font.getQuad(label.charAt(0));
        if (glyph != null) {
            float charWidth = glyph.getWidth();
            float charHeight = glyph.getHeight();
            TextLineRenderer.render(renderer, font, label,
                    labelX - charWidth / 2, labelY - charHeight / 2,
                    Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, color);
        }
    }
}
