package com.oddlabs.tt.mapeditor;

import com.oddlabs.tt.landscape.LandscapeLayers;
import com.oddlabs.tt.render.Texture;
import com.oddlabs.tt.render.state.RenderContext;
import com.oddlabs.tt.resource.GLByteImage;
import com.oddlabs.tt.resource.WorldInfo;
import org.jspecify.annotations.NonNull;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Keeps the island's ground texture in step with the edited heights.
 *
 * <p>The landscape shader layers the ground textures through the alpha maps of {@link LandscapeLayers}. Here the alphas
 * of an edited area are worked out again ({@link GroundAlphas}) and written straight into those maps.
 */
final class GroundTextures implements AutoCloseable {
    // Texture bindings go through the render context so its binding cache stays true.
    private final @NonNull RenderContext context;
    private final @NonNull GroundAlphas alphas;
    private final @NonNull LandscapeLayers layers;
    private final int size;
    private final @NonNull ByteBuffer upload_low;
    private final @NonNull ByteBuffer upload_high;
    private final @NonNull ByteBuffer upload_overlay;
    private final @NonNull ByteBuffer upload_shadow;
    private final @NonNull ByteBuffer no_shadow;

    private boolean closed;
    // Generated rocks and iron the generator left without a shadow, by cell.
    private final boolean @NonNull [] unshaded;

    // Heights changed since the last update (inclusive), in cells.
    private int dirty_x0 = Integer.MAX_VALUE;
    private int dirty_y0 = Integer.MAX_VALUE;
    private int dirty_x1 = Integer.MIN_VALUE;
    private int dirty_y1 = Integer.MIN_VALUE;

    /**
     * @param generated_supplies whether the trees, rocks and iron are the ones the generator placed, rather than
     *                           saved ones put in their place
     */
    static @NonNull GroundTextures create(@NonNull WorldInfo world_info, @NonNull MapSettings settings,
            @NonNull RenderContext context, boolean generated_supplies) {
        return new GroundTextures(world_info, settings, context, generated_supplies);
    }

    private GroundTextures(@NonNull WorldInfo world_info, @NonNull MapSettings settings,
            @NonNull RenderContext context, boolean generated_supplies) {
        this.context = context;
        this.layers = world_info.layers();
        int grid_size = world_info.heightmap().length;
        this.unshaded = new boolean[grid_size * grid_size];
        List<int[]> shaded = new ArrayList<>();
        for (List<int[]> supplies : List.of(world_info.rocks(), world_info.iron())) {
            for (int[] supply : supplies) {
                if (!generated_supplies || castsShadow(supply))
                    shaded.add(supply);
                else
                    unshaded[supply[1] * grid_size + supply[0]] = true;
            }
        }
        this.alphas = new GroundAlphas(world_info.heightmap(), settings, world_info.trees(), world_info.palm_trees(),
                shaded);
        this.size = alphas.getSize();
        this.upload_low = BufferUtils.createByteBuffer(size * size * 4);
        this.upload_high = BufferUtils.createByteBuffer(size * size * 4);
        this.upload_overlay = BufferUtils.createByteBuffer(size * size * 4);
        this.upload_shadow = BufferUtils.createByteBuffer(size * size);
        this.no_shadow = BufferUtils.createByteBuffer(size * size);
    }

    /**
     * Whether a generated rock or iron shades its cell. The generator adds a few near the start position after
     * drawing supply shadows, so those have none; a shaded cell reads at least half in the generated shadow map.
     */
    private boolean castsShadow(int @NonNull [] supply) {
        GLByteImage generated_shadow = layers.supplyShadows().getSourceImage();
        return generated_shadow.getPixel(supply[0], supply[1]) >= 128;
    }

    /** Notes changed heights (inclusive rectangle, in cells); the texture follows on the next {@link #update}. */
    void heightsChanged(int x0, int y0, int x1, int y1) {
        alphas.heightsChanged(x0, y0, x1, y1);
        markDirty(x0, y0, x1, y1);
    }

    /**
     * Notes resources that came or went (inclusive rectangle, in cells): trees shade the ground around them, and
     * rocks and iron their own cell. The texture follows on the next {@link #update}.
     */
    void resourcesChanged(@NonNull ResourceLayer layer, int x0, int y0, int x1, int y1) {
        int reach = alphas.getSupplyShadowReach();
        int sx0 = x0 - reach;
        int sy0 = y0 - reach;
        int sx1 = x1 + reach;
        int sy1 = y1 + reach;
        List<int[]> shaded = new ArrayList<>();
        for (Resource kind : new Resource[]{Resource.ROCK, Resource.IRON})
            shaded.addAll(layer.positionsIn(kind, sx0, sy0, sx1, sy1));
        // Only generated rocks still where they were keep going without a shadow.
        shaded.removeIf(supply -> unshaded[supply[1] * size + supply[0]]);
        for (int y = Math.max(0, y0); y <= Math.min(size - 1, y1); y++)
            for (int x = Math.max(0, x0); x <= Math.min(size - 1, x1); x++)
                if (layer.get(x, y) != Resource.ROCK && layer.get(x, y) != Resource.IRON)
                    unshaded[y * size + x] = false;
        alphas.restampSupplies(layer.positionsIn(Resource.TREE, sx0 - reach, sy0 - reach, sx1 + reach, sy1 + reach),
                layer.positionsIn(Resource.PALM, sx0 - reach, sy0 - reach, sx1 + reach, sy1 + reach), shaded, sx0,
                sy0, sx1, sy1);
        markDirty(sx0, sy0, sx1, sy1);
    }

    private void markDirty(int x0, int y0, int x1, int y1) {
        dirty_x0 = Math.min(dirty_x0, x0);
        dirty_y0 = Math.min(dirty_y0, y0);
        dirty_x1 = Math.max(dirty_x1, x1);
        dirty_y1 = Math.max(dirty_y1, y1);
    }

    boolean hasChanges() {
        return !closed && dirty_x0 <= dirty_x1;
    }

    /** Redoes the texture where heights changed, keeping the island wide ranges as they were. */
    void update() {
        if (!hasChanges())
            return;
        int[] reach = alphas.reach(dirty_x0, dirty_y0, dirty_x1, dirty_y1);
        dirty_x0 = Integer.MAX_VALUE;
        dirty_y0 = Integer.MAX_VALUE;
        dirty_x1 = Integer.MIN_VALUE;
        dirty_y1 = Integer.MIN_VALUE;
        rebuild(reach[0], reach[1], reach[2], reach[3]);
    }

    /** Brings everything up to date once an edit is finished, rebuilding the whole island if its ranges moved. */
    void settle() {
        if (closed)
            return;
        update();
        if (alphas.rangesMoved())
            rebuild(0, 0, size - 1, size - 1);
    }

    /** Rebuilds the whole island's ground texture from the current heights. */
    void rebuildAll() {
        alphas.rangesMoved();
        rebuild(0, 0, size - 1, size - 1);
    }

    private void rebuild(int x0, int y0, int x1, int y1) {
        int width = x1 - x0 + 1;
        int height = y1 - y0 + 1;
        upload_low.clear();
        upload_high.clear();
        alphas.compute(x0, y0, x1, y1, upload_low, upload_high);
        upload_low.flip();
        upload_high.flip();
        // The second buffer holds the highlight, the shadow and the sea bed; the shader wants the shadow by itself.
        upload_overlay.clear();
        upload_shadow.clear();
        for (int i = 0; i < width * height; i++) {
            upload_overlay.put(upload_high.get(i * 4)).put(upload_high.get(i * 4 + 2)).put((byte) 0).put((byte) 0);
            upload_shadow.put(upload_high.get(i * 4 + 1));
        }
        upload_overlay.flip();
        upload_shadow.flip();
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
        write(layers.getLayerAlphas(), GL11.GL_RGBA, upload_low, x0, y0, width, height);
        write(layers.getOverlayAlphas(), GL11.GL_RGBA, upload_overlay, x0, y0, width, height);
        // GroundAlphas adds the supplies' shadows to the ground's, so the supplies' own map is emptied here.
        write(layers.terrainShadows().getAlphaMap(), GL11.GL_RED, upload_shadow, x0, y0, width, height);
        no_shadow.clear().limit(width * height);
        write(layers.supplyShadows().getAlphaMap(), GL11.GL_RED, no_shadow, x0, y0, width, height);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
    }

    private void write(@NonNull Texture target, int format, @NonNull ByteBuffer pixels, int x, int y, int width,
            int height) {
        context.setTexture(0, target);
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, x, y, width, height, format, GL11.GL_UNSIGNED_BYTE, pixels);
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
    }

    @Override
    public void close() {
        // The editor keeps ticking while the screen fades out, so later calls must do nothing.
        closed = true;
    }
}
