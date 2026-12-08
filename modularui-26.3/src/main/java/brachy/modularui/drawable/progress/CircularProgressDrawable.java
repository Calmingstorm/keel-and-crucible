package brachy.modularui.drawable.progress;

import brachy.modularui.drawable.ColorType;
import brachy.modularui.drawable.GuiDraw;
import brachy.modularui.drawable.UITexture;
import brachy.modularui.drawable.render.MuiPipelines;
import brachy.modularui.screen.viewport.GuiContext;
import brachy.modularui.theme.WidgetTheme;
import brachy.modularui.utils.RectangleF;

import net.minecraft.util.Mth;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import lombok.Getter;

/**
 * A progress texture which translates the progress into a circular angle. This works with any
 * {@link brachy.modularui.api.drawable.IDrawable}.
 */
public class CircularProgressDrawable extends AbstractProgressDrawable<CircularProgressDrawable> {

    @Getter
    private Direction direction = Direction.CW;

    /**
     * Minecraft 26.1 GUIs cannot clip to a shape, so a plain {@link UITexture} is drawn as a textured fan that covers
     * exactly the swept area. Other drawables are clipped to the bounding box of the area.
     */
    @Override
    protected void drawPartialFill(float progress, GuiContext context, int x, int y, int width, int height,
                                   WidgetTheme widgetTheme) {
        if (getFilledTexture() instanceof UITexture texture && texture.getClass() == UITexture.class) {
            FloatArrayList points = sweepPoints(progress, x, y, width, height);
            texture.applyColor(texture.colorType != null ? texture.colorType.getColor(widgetTheme) :
                    ColorType.DEFAULT.getColor(widgetTheme));
            RectangleF uv = GuiDraw.setupTexture(texture.location, texture.u0, texture.v0, texture.u1, texture.v1);
            int color = GuiDraw.getShaderColor();
            float[] pts = points.toFloatArray();
            GuiDraw.submit(context.getGraphics(), MuiPipelines.GUI_TEXTURED_TRIANGLE_FAN,
                    GuiDraw.textureSetup(GuiDraw.getTexture()), x, y, x + width, y + height, (buffer, pose) -> {
                        for (int i = 0; i < pts.length; i += 2) {
                            float u = uv.u0() + (uv.u1() - uv.u0()) * (pts[i] - x) / width;
                            float v = uv.v0() + (uv.v1() - uv.v0()) * (pts[i + 1] - y) / height;
                            buffer.addVertexWith2DPose(pose, pts[i], pts[i + 1]).setUv(u, v).setColor(color);
                        }
                    });
            return;
        }
        super.drawPartialFill(progress, context, x, y, width, height, widgetTheme);
    }

    @Override
    protected void pushProgressStencil(float progress, GuiContext context, int x, int y, int width, int height,
                                       WidgetTheme widgetTheme) {
        FloatArrayList points = sweepPoints(progress, x, y, width, height);
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int i = 0; i < points.size(); i += 2) {
            minX = Math.min(minX, points.getFloat(i));
            maxX = Math.max(maxX, points.getFloat(i));
            minY = Math.min(minY, points.getFloat(i + 1));
            maxY = Math.max(maxY, points.getFloat(i + 1));
        }
        context.getStencil().push(minX, minY, maxX - minX, maxY - minY);
    }

    /**
     * @return the corners of the swept area as a triangle fan around the center, as x and y pairs
     */
    protected FloatArrayList sweepPoints(float progress, int x, int y, int width, int height) {
        final float p = progress;
        float angle = p * Mth.TWO_PI;
        FloatArrayList points = new FloatArrayList();
        float wHalf = width / 2f, hHalf = height / 2f;
        float xc = x + wHalf, yc = y + hHalf;
        pt(points, xc, yc); // center

        if (this.direction == Direction.CW) {
            if (p > 7 / 8f) {
                float tan = (float) Math.tan(angle - Mth.TWO_PI);
                pt(points, x + wHalf + tan * wHalf, y);
                pt(points, x, y); // top left
            }
            if (p > 5 / 8f) {
                if (p < 7 / 8f) {
                    float tan = (float) Math.tan(angle - Mth.PI - Mth.HALF_PI);
                    pt(points, x, y + hHalf - tan * hHalf);
                }
                pt(points, x, y + height); // bottom left
            }
            if (p > 3 / 8f) {
                if (p < 5 / 8f) {
                    float tan = (float) Math.tan(angle - Mth.PI);
                    pt(points, x + wHalf - tan * wHalf, y + width);
                }
                pt(points, x + width, y + height); // bottom right
            }
            if (p > 1 / 8f) {
                if (p < 3 / 8f) {
                    float tan = (float) Math.tan(angle - Mth.HALF_PI);
                    pt(points, x + width, y + hHalf + tan * hHalf);
                }
                pt(points, x + width, y); // top right
            } else {
                float tan = (float) Math.tan(angle);
                pt(points, x + wHalf + tan * wHalf, y);
            }
            pt(points, xc, y); // top center, starting angle
        } else {
            pt(points, xc, y); // top center, starting angle
            if (p < 1 / 8f) {
                float tan = (float) Math.tan(angle);
                pt(points, x + wHalf - tan * wHalf, y);
            }
            if (p > 1 / 8f) {
                pt(points, x, y); // top left
                if (p < 3 / 8f) {
                    float tan = (float) Math.tan(angle - Mth.PI - Mth.HALF_PI);
                    pt(points, x, y + hHalf + tan * hHalf);
                }
            }
            if (p > 3 / 8f) {
                pt(points, x, y + height); // bottom left
                if (p < 5 / 8f) {
                    float tan = (float) Math.tan(angle - Mth.PI);
                    pt(points, x + wHalf + tan * wHalf, y + width);
                }
            }
            if (p > 5 / 8f) {
                pt(points, x + width, y + height); // bottom right
                if (p < 7 / 8f) {
                    float tan = (float) Math.tan(angle - Mth.HALF_PI);
                    pt(points, x + width, y + hHalf - tan * hHalf);
                }
            }
            if (p > 7 / 8f) {
                pt(points, x + width, y); // top right
                float tan = (float) Math.tan(angle);
                pt(points, x + wHalf - tan * wHalf, y);
            }
        }

        return points;
    }

    private static void pt(FloatArrayList points, float x, float y) {
        points.add(x);
        points.add(y);
    }

    public CircularProgressDrawable direction(Direction direction) {
        this.direction = direction == null ? Direction.CW : direction;
        return this;
    }

    public CircularProgressDrawable clockwise() {
        return direction(Direction.CW);
    }

    public CircularProgressDrawable counterClockwise() {
        return direction(Direction.CCW);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof CircularProgressDrawable that)) return false;
        if (!super.equals(o)) return false;

        return direction == that.direction;
    }

    @Override
    public int hashCode() {
        int result = super.hashCode();
        result = 31 * result + direction.hashCode();
        return result;
    }

    public enum Direction {
        CW,
        CCW
    }
}
