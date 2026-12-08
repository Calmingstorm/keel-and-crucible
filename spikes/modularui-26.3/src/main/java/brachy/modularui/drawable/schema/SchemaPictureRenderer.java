package brachy.modularui.drawable.schema;

import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;

import com.mojang.blaze3d.vertex.PoseStack;
import org.jetbrains.annotations.Nullable;

/**
 * Draws schemas into a texture that the GUI then blits. The schema renderer sets up its own projection and camera,
 * so the pose stack given to {@link #renderToTexture} is not used.
 */
public class SchemaPictureRenderer extends PictureInPictureRenderer<SchemaRenderState> {

    private final ProjectionMatrixBuffer projectionBuffer = new ProjectionMatrixBuffer("ModularUI schema");
    private @Nullable BaseSchemaRenderer lastRenderer;

    public SchemaPictureRenderer(MultiBufferSource.BufferSource bufferSource) {
        super(bufferSource);
    }

    @Override
    public Class<SchemaRenderState> getRenderStateClass() {
        return SchemaRenderState.class;
    }

    @Override
    protected void renderToTexture(SchemaRenderState state, PoseStack poseStack) {
        this.lastRenderer = state.renderer();
        state.renderer().renderToTexture(this.bufferSource, this.projectionBuffer, state.partialTick());
    }

    @Override
    public boolean canBeReusedFor(SchemaRenderState state, int textureWidth, int textureHeight) {
        // each schema keeps its own texture, so two schemas of the same size don't draw over each other
        return super.canBeReusedFor(state, textureWidth, textureHeight) &&
                (this.lastRenderer == null || this.lastRenderer == state.renderer());
    }

    @Override
    protected String getTextureLabel() {
        return "modularui_schema";
    }

    @Override
    public void close() {
        super.close();
        this.projectionBuffer.close();
    }
}
