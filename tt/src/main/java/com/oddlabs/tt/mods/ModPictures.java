package com.oddlabs.tt.mods;

import com.oddlabs.tt.render.GUIRenderer;
import com.oddlabs.tt.render.Texture;
import com.oddlabs.tt.resource.GLIntImage;
import com.oddlabs.util.Color;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The pictures a mod shows of itself. The tile is read right away and the previews when somebody looks at them, but
 * never
 * while a frame is drawn: a new texture takes the place of one that the frame still needs. They are gone once the page
 * is
 * closed.
 */
public final class ModPictures implements AutoCloseable {
    private static final Logger logger = Logger.getLogger(ModPictures.class.getName());
    /** How long each preview stays, and how much of that it takes to turn into the next one. */
    private static final float SECONDS_PER_PREVIEW = 2.6f;
    private static final float FADE_SECONDS = .45f;

    private static final int MAX_TEXTURE_SIZE = 1024;

    /** @param shape how much wider than high it is, which its texture doesn't tell */
    private record Picture(@NonNull Texture texture, float shape) {
    }

    private final @NonNull Mod mod;
    private final @Nullable Picture tile;
    private @Nullable List<@NonNull Picture> previews;

    public ModPictures(@NonNull Mod mod) {
        this.mod = mod;
        this.tile = mod.tile() != null ? load(mod.tile()) : null;
    }

    /** Reads the previews, if that isn't done yet. */
    public void loadPreviews() {
        if (previews != null)
            return;
        previews = new ArrayList<>();
        for (String name : mod.previews()) {
            Picture picture = load(name);
            if (picture != null)
                previews.add(picture);
        }
    }

    public boolean hasPreviews() {
        return previews != null && !previews.isEmpty();
    }

    /** Fills a square with the mod's tile. {@return false if it has none} */
    public boolean renderTile(@NonNull GUIRenderer renderer, float x, float y, float size, @NonNull Vector4fc tint) {
        if (tile == null)
            return false;
        render(renderer, tile, x, y, size, size, tint);
        return true;
    }

    /** Shows the preview whose turn it is. */
    public void renderPreview(@NonNull GUIRenderer renderer, float x, float y, float width, float height,
            float seconds) {
        List<Picture> pictures = previews;
        if (pictures == null || pictures.isEmpty())
            return;
        int turn = (int) (Math.max(seconds, 0f) / SECONDS_PER_PREVIEW);
        render(renderer, pictures.get(turn % pictures.size()), x, y, width, height, Color.WHITE);
        float fade = (seconds - (turn + 1) * SECONDS_PER_PREVIEW + FADE_SECONDS) / FADE_SECONDS;
        if (fade > 0f && pictures.size() > 1)
            render(renderer, pictures.get((turn + 1) % pictures.size()), x, y, width, height, new Vector4f(1f, 1f, 1f,
                    Math.min(fade, 1f)));
    }

    /** Draws a picture so that it fills the frame. What doesn't fit its shape is cut off evenly. */
    private static void render(@NonNull GUIRenderer renderer, @NonNull Picture picture, float x, float y, float width,
            float height, @NonNull Vector4fc tint) {
        float wide = picture.shape * height / width;
        float u = wide > 1f ? (1f - 1f / wide) / 2f : 0f;
        float v = wide < 1f ? (1f - wide) / 2f : 0f;
        // The first row of an image is its top one
        renderer.drawTexture(picture.texture, x, y, width, height, u, 1f - v, 1f - u, v, tint);
    }

    private @Nullable Picture load(@NonNull String name) {
        try {
            GLIntImage image = GLIntImage.loadImage(mod.load(name), name);
            float shape = (float) image.getWidth() / image.getHeight();
            Texture texture = new Texture(resize(image), GL11.GL_RGBA, GL11.GL_LINEAR_MIPMAP_LINEAR, GL11.GL_LINEAR,
                    GL12.GL_CLAMP_TO_EDGE, GL12.GL_CLAMP_TO_EDGE);
            return new Picture(texture, shape);
        } catch (IOException | IllegalArgumentException e) {
            logger.log(Level.WARNING, "No picture " + name + " of " + mod.title(), e);
            return null;
        }
    }

    /** Textures have sides that are powers of two, and a mod's pictures can be of any size. */
    private static @NonNull GLIntImage resize(@NonNull GLIntImage image) {
        int width = getTextureSize(image.getWidth());
        int height = getTextureSize(image.getHeight());
        if (width == image.getWidth() && height == image.getHeight())
            return image;
        GLIntImage result = new GLIntImage(width, height, GL11.GL_RGBA);
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++)
                result.putPixel(x, y, sample(image, (x + .5f) * image.getWidth() / width - .5f,
                        (y + .5f) * image.getHeight() / height - .5f));
        return result;
    }

    private static int getTextureSize(int size) {
        return Math.min(Math.max(Integer.highestOneBit(2 * size - 1), 1), MAX_TEXTURE_SIZE);
    }

    /** {@return the colour between four pixels} */
    private static int sample(@NonNull GLIntImage image, float x, float y) {
        int x1 = Math.clamp((int) Math.floor(x), 0, image.getWidth() - 1);
        int y1 = Math.clamp((int) Math.floor(y), 0, image.getHeight() - 1);
        int x2 = Math.min(x1 + 1, image.getWidth() - 1);
        int y2 = Math.min(y1 + 1, image.getHeight() - 1);
        float u = Math.clamp(x - x1, 0f, 1f);
        float v = Math.clamp(y - y1, 0f, 1f);
        int a = image.getPixel(x1, y1);
        int b = image.getPixel(x2, y1);
        int c = image.getPixel(x1, y2);
        int d = image.getPixel(x2, y2);
        int result = 0;
        for (int shift = 0; shift < Integer.SIZE; shift += Byte.SIZE) {
            float top = (a >>> shift & 0xFF) * (1f - u) + (b >>> shift & 0xFF) * u;
            float bottom = (c >>> shift & 0xFF) * (1f - u) + (d >>> shift & 0xFF) * u;
            result |= Math.round(top * (1f - v) + bottom * v) << shift;
        }
        return result;
    }

    @Override
    public void close() {
        if (tile != null)
            tile.texture.close();
        if (previews != null)
            previews.forEach(picture -> picture.texture.close());
        previews = null;
    }
}
