package brachy.modularui.drawable.render;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2f;

/**
 * A GUI element made of arbitrary vertices. Minecraft 26.1 builds GUI geometry after the screen has been
 * extracted, so the vertices are written by a callback that receives the pose captured at submission time.
 */
public record MuiRenderState(RenderPipeline pipeline,
                             TextureSetup textureSetup,
                             Matrix3x2f pose,
                             VertexWriter writer,
                             @Nullable ScreenRectangle scissorArea,
                             @Nullable ScreenRectangle bounds)
        implements GuiElementRenderState {

    @Override
    public void buildVertices(VertexConsumer vertexConsumer) {
        this.writer.write(vertexConsumer, this.pose);
    }

    @FunctionalInterface
    public interface VertexWriter {

        void write(VertexConsumer buffer, Matrix3x2f pose);
    }
}
