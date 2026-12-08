package brachy.modularui.drawable.schema;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4fStack;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Draws schemas into a texture that the GUI then blits. Vanilla fixes the projection to GUI pixel coordinates and
 * keeps its target private, so this renderer owns the pass as well as the projection. The PIP pool still handles
 * lifetime and reuse, and the GUI renderer places the blit in the appropriate stratum.
 */
public class SchemaPictureRenderer extends PictureInPictureRenderer<SchemaRenderState> {

    private final ProjectionMatrixBuffer projectionBuffer = new ProjectionMatrixBuffer("ModularUI schema");
    private final SubmitNodeStorage submitNodes = new SubmitNodeStorage();
    private @Nullable BaseSchemaRenderer lastRenderer;
    private @Nullable TextureTarget target;

    @Override
    public Class<SchemaRenderState> getRenderStateClass() {
        return SchemaRenderState.class;
    }

    @Override
    public void prepare(SchemaRenderState state, GuiRenderState guiState, FeatureRenderDispatcher features,
                        int guiScale) {
        int width = (state.x1() - state.x0()) * guiScale;
        int height = (state.y1() - state.y0()) * guiScale;
        if (width <= 0 || height <= 0) return;

        Minecraft minecraft = Minecraft.getInstance();
        if (this.target == null) {
            var mainDepth = Objects.requireNonNull(minecraft.gameRenderer.mainRenderTarget().getDepthTexture());
            this.target = new TextureTarget(getTextureLabel(), width, height, GpuFormat.RGBA8_UNORM, mainDepth.getFormat());
        } else if (this.target.width != width || this.target.height != height) {
            this.target.resize(width, height);
        }
        var color = Objects.requireNonNull(this.target.getColorTexture());
        var depth = Objects.requireNonNull(this.target.getDepthTexture());
        var colorView = Objects.requireNonNull(this.target.getColorTextureView());
        var depthView = Objects.requireNonNull(this.target.getDepthTextureView());

        var device = RenderSystem.getDevice();
        device.createCommandEncoder().clearColorAndDepthTextures(color, GuiRenderer.CLEAR_COLOR, depth,
                RenderSystem.DEFAULT_DEPTH_CLEAR_VALUE);
        var oldProjection = RenderSystem.getProjectionMatrixBuffer();
        var oldProjectionType = RenderSystem.getProjectionType();
        var oldLighting = RenderSystem.getShaderLights();
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        try {
            modelView.set(state.view());
            RenderSystem.setProjectionMatrix(this.projectionBuffer.getBuffer(state.projection()),
                    state.isometric() ? ProjectionType.ORTHOGRAPHIC : ProjectionType.PERSPECTIVE);
            minecraft.gameRenderer.lighting().setupFor(Lighting.Entry.LEVEL);
            renderToTexture(state, new PoseStack(), this.submitNodes);
            try (FeatureRenderDispatcher.PreparedFrame frame = features.prepareFrame(this.submitNodes)) {
                if (!frame.isEmpty()) {
                    try (RenderPass pass = device.createCommandEncoder().createRenderPass(() -> "ModularUI schema",
                            colorView, Optional.empty(), depthView, OptionalDouble.empty())) {
                        RenderSystem.bindDefaultUniforms(pass);
                        FeatureRenderDispatcher.renderAllFeatures(pass, frame);
                    }
                }
            }
        } finally {
            modelView.popMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, oldProjectionType);
            RenderSystem.setShaderLights(oldLighting);
        }

        this.lastRenderer = state.renderer();
        // Like vanilla PiP, the state reserves the clipped bounds and the blit is added directly to that layer.
        // V=1 is the top of the rendered target; keep the same UV orientation as vanilla PiP.
        guiState.addBlitToCurrentLayer(new BlitRenderState(RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA,
                TextureSetup.singleTexture(colorView, RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST)),
                state.pose(), state.x0(), state.y0(), state.x1(), state.y1(), 0.0f, 1.0f, 1.0f, 0.0f, -1,
                state.scissorArea(), null));
    }

    @Override
    protected void renderToTexture(SchemaRenderState state, PoseStack unused, SubmitNodeCollector submitNodes) {
        state.renderer().submitScene(submitNodes, state);
    }

    @Override
    public boolean canBeReusedFor(SchemaRenderState state, int textureWidth, int textureHeight) {
        // each schema keeps its own texture, so two schemas of the same size don't draw over each other
        return (this.target == null || this.target.width == textureWidth && this.target.height == textureHeight) &&
                (this.lastRenderer == null || this.lastRenderer == state.renderer());
    }

    @Override
    protected String getTextureLabel() {
        return "modularui_schema";
    }

    @Override
    public void close() {
        if (this.target != null) {
            this.target.destroyBuffers();
            this.target = null;
        }
        this.projectionBuffer.close();
        super.close();
    }
}
