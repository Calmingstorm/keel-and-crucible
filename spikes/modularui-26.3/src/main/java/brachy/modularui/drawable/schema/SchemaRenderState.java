package brachy.modularui.drawable.schema;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;

/**
 * A schema to draw in a GUI, through {@link SchemaPictureRenderer}.
 *
 * @param renderer    the schema renderer, which holds the camera and the schema's geometry
 * @param partialTick the partial tick to draw block entities at
 */
public record SchemaRenderState(BaseSchemaRenderer renderer,
                                float partialTick,
                                Matrix4f projection,
                                Matrix4f view,
                                boolean isometric,
                                Vec3 cameraPos,
                                @Nullable BlockHitResult hit,
                                Matrix3x2f pose,
                                int x0,
                                int y0,
                                int x1,
                                int y1,
                                @Nullable ScreenRectangle scissorArea,
                                @Nullable ScreenRectangle bounds)
        implements PictureInPictureRenderState {

    public SchemaRenderState(BaseSchemaRenderer renderer, float partialTick, Matrix3x2f pose,
                             int x0, int y0, int x1, int y1, @Nullable ScreenRectangle scissorArea) {
        this(renderer, partialTick, renderer.copyGpuProjection(), renderer.copyView(), renderer.isIsometric(),
                new Vec3(renderer.camera().pos()), renderer.lastRayTrace(), pose, x0, y0, x1, y1, scissorArea,
                PictureInPictureRenderState.getBounds(x0, y0, x1, y1, pose, scissorArea));
    }

    @Override
    public float scale() {
        return 1.0F;
    }
}
