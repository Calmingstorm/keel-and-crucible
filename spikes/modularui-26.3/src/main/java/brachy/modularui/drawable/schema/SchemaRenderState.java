package brachy.modularui.drawable.schema;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2f;

/**
 * A schema to draw in a GUI, through {@link SchemaPictureRenderer}.
 *
 * @param renderer    the schema renderer, which holds the camera and the schema's geometry
 * @param partialTick the partial tick to draw block entities at
 */
public record SchemaRenderState(BaseSchemaRenderer renderer,
                                float partialTick,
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
        this(renderer, partialTick, pose, x0, y0, x1, y1, scissorArea,
                transformedBounds(pose, x0, y0, x1, y1, scissorArea));
    }

    private static @Nullable ScreenRectangle transformedBounds(Matrix3x2f pose, int x0, int y0, int x1, int y1,
                                                               @Nullable ScreenRectangle scissorArea) {
        ScreenRectangle bounds = new ScreenRectangle(x0, y0, x1 - x0, y1 - y0).transformMaxBounds(pose);
        return scissorArea != null ? scissorArea.intersection(bounds) : bounds;
    }

    @Override
    public float scale() {
        return 1.0F;
    }
}
