package com.oddlabs.tt.render;

import com.oddlabs.tt.fog.FogOfWar;
import com.oddlabs.tt.landscape.LandscapeLeaf;
import com.oddlabs.tt.render.shader.FogShader;
import com.oddlabs.tt.render.shader.ShaderProgram;
import com.oddlabs.tt.render.state.BlendMode;
import com.oddlabs.tt.render.state.CullMode;
import com.oddlabs.tt.render.state.DepthMode;
import com.oddlabs.tt.render.state.RenderContext;
import com.oddlabs.tt.render.state.ScopedState;
import com.oddlabs.tt.vbo.FloatVBO;
import org.jspecify.annotations.NonNull;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL33;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.List;

/**
 * Darkens the ground the local team doesn't see (see {@link FogOfWar}): what it has never seen the most, what it has
 * seen
 * before a little. The landscape's own patch mesh is drawn again over the patches the landscape drew this frame, as the
 * map editor's overlay does. Purely visual.
 */
final class FogOverlay implements AutoCloseable {

    private static final float UNEXPLORED = .88f,
            OUT_OF_SIGHT = .45f; // how dark
    private static final int STEP = 12; // of 255, how much a cell changes per frame: it fades in and out

    private static final String VERTEX_SHADER = """
            #version 410 core
            """ + ShaderProgram.GLOBAL_STATE_BLOCK + """
            layout(location = 0) in vec2 in_Position;
            layout(location = 4) in vec2 in_InstancePatchOffset;

            uniform float u_WorldSize;
            uniform float u_FogSize;
            uniform sampler2D u_HeightMap;

            out vec2 v_uv;
            out float v_fogDist;

            void main() {
                // As LandscapeShader: one height texel per grid unit, sampled at its centre.
                vec2 worldPos = in_InstancePatchOffset + in_Position;
                float h = texture(u_HeightMap, (worldPos + 1.0) / u_WorldSize).r;
                vec4 viewPosition = u_viewMatrix * vec4(worldPos, h, 1.0);
                gl_Position = u_projectionMatrix * viewPosition;
                v_uv = worldPos / u_FogSize;
                v_fogDist = length(viewPosition.xyz);
            }
            """;

    private static final String FRAGMENT_SHADER = """
            #version 410 core
            """ + ShaderProgram.GLOBAL_STATE_BLOCK + FogShader.FOG_FUNCTION + """
            uniform sampler2D u_Dark;

            in vec2 v_uv;
            in float v_fogDist;

            layout(location = 0) out vec4 out_FragColor;

            void main() {
                out_FragColor = vec4(0.0, 0.0, 0.0, texture(u_Dark, v_uv).r * calculateFogFactor(v_fogDist, gl_FragCoord.xy));
            }
            """;

    private static final class OverlayShader extends ShaderProgram {

        OverlayShader() {
            super(VERTEX_SHADER, FRAGMENT_SHADER);
            link();
        }
    }

    private final @NonNull FogOfWar fog;
    private final @NonNull OverlayShader shader = new OverlayShader();
    private final @NonNull PatchMesh patch_mesh = new PatchMesh();
    private final @NonNull Texture dark;
    private final byte @NonNull [] view;
    private final int @NonNull [] shown;
    private final @NonNull ByteBuffer upload;
    private boolean first = true;
    private @NonNull FloatVBO instances = new FloatVBO(GL15.GL_STREAM_DRAW, 1024 * 2);
    private @NonNull FloatBuffer instance_buffer = BufferUtils.createFloatBuffer(1024 * 2);

    FogOverlay(@NonNull FogOfWar fog) {
        this.fog = fog;
        int size = fog.getSize();
        this.dark = new Texture(size, size, GL11.GL_RGBA8, GL11.GL_LINEAR, GL11.GL_LINEAR, GL12.GL_CLAMP_TO_EDGE);
        this.view = new byte[size * size];
        this.shown = new int[size * size];
        this.upload = BufferUtils.createByteBuffer(size * size * 4);
    }

    /** Brings the texture a step closer to what the team sees now; false when there is nothing to show. */
    private boolean update(@NonNull RenderContext context) {
        if (!fog.fillView(view)) return false;
        boolean changed = first;
        for (int i = 0; i < view.length; i++) {
            int seen = view[i] & 0xff;
            int target = Math.round(255 * (seen == 255 ? 0f : seen > 0 ? OUT_OF_SIGHT : UNEXPLORED));
            int now = first ? target : shown[i] + Math.clamp(target - shown[i], -STEP, STEP);
            changed |= now != shown[i];
            shown[i] = now;
        }
        first = false;
        if (!changed) return true;
        upload.clear();
        for (int v : shown)
            upload.put((byte) v).put((byte) v).put((byte) v).put((byte) 255);
        upload.flip();
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
        context.setTexture(0, dark);
        GL11.glTexSubImage2D(
                GL11.GL_TEXTURE_2D,
                0,
                0,
                0,
                fog.getSize(),
                fog.getSize(),
                GL11.GL_RGBA,
                GL11.GL_UNSIGNED_BYTE,
                upload
        );
        return true;
    }

    /** Darkens the ground the landscape just drew. */
    void render(@NonNull RenderContext context, @NonNull LandscapeRenderer landscape) {
        List<LandscapeLeaf> patches = landscape.getVisiblePatches();
        if (patches.isEmpty() || !update(context)) return;
        fillInstances(patches, landscape.getHeightMap().getMetersPerPatch());

        try (
             ScopedState _ = shader.use(); ScopedState _ = context.withBlendMode(
                     BlendMode.PREMULTIPLIED); ScopedState _ = context.withDepthMode(
                             DepthMode.READ_ONLY); ScopedState _ = context.withCullMode(CullMode.NONE)
        ) {
            shader.setUniform("u_WorldSize", (float) landscape.getHeightMap().getMetersPerWorld());
            shader.setUniform("u_FogSize", fog.getSize() * fog.metersPerCell());
            context.setTexture(0, dark);
            shader.setUniform("u_Dark", 0);
            context.setTexture(1, landscape.getHeightMap().getHeightTexture());
            shader.setUniform("u_HeightMap", 1);
            // Pulled towards the camera to win against the ground it lies on, as decals are.
            GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
            GL11.glPolygonOffset(-16f, -32f);

            // Patch offsets per instance, set up the way LandscapeRenderer does it.
            patch_mesh.bind();
            instances.makeCurrent();
            GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, 0, instance_buffer);
            GL20.glEnableVertexAttribArray(4);
            GL20.glVertexAttribPointer(4, 2, GL11.GL_FLOAT, false, 0, 0);
            GL33.glVertexAttribDivisor(4, 1);
            patch_mesh.drawInstanced(patches.size());
            GL33.glVertexAttribDivisor(4, 0);
            GL20.glDisableVertexAttribArray(4);
            patch_mesh.unbind();
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
            GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        }
    }

    private void fillInstances(@NonNull List<LandscapeLeaf> patches, float patch_size) {
        int floats = patches.size() * 2;
        if (instance_buffer.capacity() < floats) {
            int capacity = Math.max(instance_buffer.capacity() * 2, floats);
            instance_buffer = BufferUtils.createFloatBuffer(capacity);
            instances.close();
            instances = new FloatVBO(GL15.GL_STREAM_DRAW, capacity);
        }
        instance_buffer.clear();
        for (LandscapeLeaf patch : patches) {
            instance_buffer.put(patch.getPatchX() * patch_size);
            instance_buffer.put(patch.getPatchY() * patch_size);
        }
        instance_buffer.flip();
    }

    @Override
    public void close() {
        shader.close();
        patch_mesh.delete();
        dark.close();
        instances.close();
    }
}
