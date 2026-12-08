package brachy.modularui.drawable;

import brachy.modularui.api.drawable.IRichTextBuilder;
import brachy.modularui.drawable.render.MuiPipelines;
import brachy.modularui.drawable.render.MuiRenderState;
import brachy.modularui.drawable.text.TextRenderer;
import brachy.modularui.screen.event.RichTooltipEvent;
import brachy.modularui.screen.viewport.GuiContext;
import brachy.modularui.screen.viewport.ModularGuiContext;
import brachy.modularui.utils.Alignment;
import brachy.modularui.utils.Color;
import brachy.modularui.utils.RectangleF;
import brachy.modularui.utils.math.NumberFormat;
import brachy.modularui.widget.sizer.Area;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.fluid.FluidTintSource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2f;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.List;
import java.util.function.BiConsumer;

import static brachy.modularui.drawable.UITexture.GUI_TEXTURE_ID_CONVERTER;
import static net.minecraft.util.Mth.HALF_PI;
import static net.minecraft.util.Mth.TWO_PI;

/**
 * Low level drawing helpers.
 * <p>
 * Minecraft 26.1 records GUI elements during screen extraction and draws them later, so every helper submits a
 * {@link MuiRenderState} with the pose and scissor area that are current when it is called. There is no global
 * shader state any more. The tint that used to come from {@code RenderSystem.setShaderColor} is kept here as
 * {@link #setShaderColor(float, float, float, float)} and is multiplied into textured vertices, and the texture that
 * used to be bound with {@code RenderSystem.setShaderTexture} is kept as {@link #setTexture(Identifier)}.
 */
public class GuiDraw {

    private static final TextRenderer textRenderer = new TextRenderer();

    private static int shaderColor = 0xFFFFFFFF;
    private static Identifier currentTexture = MissingTextureAtlasSprite.getLocation();

    /* ------------------------------------------------------------------ */
    /* State and submission */
    /* ------------------------------------------------------------------ */

    /**
     * Sets the tint applied to textured draws. Replaces {@code RenderSystem.setShaderColor}.
     */
    public static void setShaderColor(float r, float g, float b, float a) {
        shaderColor = ARGB.colorFromFloat(a, r, g, b);
    }

    /**
     * Sets the tint applied to textured draws as an ARGB color.
     */
    public static void setShaderColor(int argb) {
        shaderColor = argb;
    }

    public static void resetShaderColor() {
        shaderColor = 0xFFFFFFFF;
    }

    public static int getShaderColor() {
        return shaderColor;
    }

    /**
     * Sets the texture used by the texture helpers that do not take one. Replaces
     * {@code GuiDraw.setTexture(location)}.
     */
    public static void setTexture(Identifier location) {
        currentTexture = location;
    }

    public static Identifier getTexture() {
        return currentTexture;
    }

    public static TextureSetup textureSetup(Identifier location) {
        AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(location);
        return TextureSetup.singleTexture(texture.getTextureView(), texture.getSampler());
    }

    /**
     * Submits a GUI element. The bounds are the untransformed extent of the vertices and are only used for culling
     * and layering, so they may be larger than the shape.
     */
    public static void submit(GuiGraphicsExtractor graphics, RenderPipeline pipeline, TextureSetup textureSetup,
                              float minX, float minY, float maxX, float maxY, MuiRenderState.VertexWriter writer) {
        Matrix3x2f pose = new Matrix3x2f(graphics.pose());
        ScreenRectangle scissor = graphics.peekScissorStack();
        int x0 = Mth.floor(Math.min(minX, maxX)), y0 = Mth.floor(Math.min(minY, maxY));
        int x1 = Mth.ceil(Math.max(minX, maxX)), y1 = Mth.ceil(Math.max(minY, maxY));
        ScreenRectangle bounds = new ScreenRectangle(x0, y0, Math.max(1, x1 - x0), Math.max(1, y1 - y0))
                .transformMaxBounds(pose);
        if (scissor != null) {
            bounds = scissor.intersection(bounds);
            if (bounds == null) return;
        }
        graphics.submitGuiElementRenderState(new MuiRenderState(pipeline, textureSetup, pose, writer, scissor, bounds));
    }

    private static void submitColored(GuiGraphicsExtractor graphics, RenderPipeline pipeline,
                                      float minX, float minY, float maxX, float maxY,
                                      MuiRenderState.VertexWriter writer) {
        submit(graphics, pipeline, TextureSetup.noTexture(), minX, minY, maxX, maxY, writer);
    }

    private static VertexConsumer vertex(VertexConsumer buffer, Matrix3x2f pose, float x, float y) {
        return buffer.addVertexWith2DPose(pose, x, y);
    }

    /* ------------------------------------------------------------------ */
    /* Rectangles */
    /* ------------------------------------------------------------------ */

    public static void drawRect(GuiGraphicsExtractor graphics, float x0, float y0, float w, float h, int color) {
        float x1 = x0 + w, y1 = y0 + h;
        submitColored(graphics, RenderPipelines.GUI, x0, y0, x1, y1,
                (buffer, pose) -> drawRectRaw(buffer, pose, x0, y0, x1, y1, color));
    }

    public static void drawHorizontalGradientRect(GuiGraphicsExtractor graphics, float x0, float y0, float w, float h,
                                                  int colorLeft, int colorRight) {
        drawRect(graphics, x0, y0, w, h, colorLeft, colorRight, colorLeft, colorRight);
    }

    public static void drawVerticalGradientRect(GuiGraphicsExtractor graphics, float x0, float y0, float w, float h,
                                                int colorTop, int colorBottom) {
        drawRect(graphics, x0, y0, w, h, colorTop, colorTop, colorBottom, colorBottom);
    }

    public static void drawRect(GuiGraphicsExtractor graphics, float x0, float y0, float w, float h,
                                int colorTL, int colorTR, int colorBL, int colorBR) {
        float x1 = x0 + w, y1 = y0 + h;
        submitColored(graphics, RenderPipelines.GUI, x0, y0, x1, y1, (buffer, pose) -> {
            vertex(buffer, pose, x0, y0).setColor(colorTL);
            vertex(buffer, pose, x0, y1).setColor(colorBL);
            vertex(buffer, pose, x1, y1).setColor(colorBR);
            vertex(buffer, pose, x1, y0).setColor(colorTR);
        });
    }

    public static void drawRectRaw(VertexConsumer buffer, Matrix3x2f pose, float x0, float y0, float x1, float y1,
                                   int color) {
        vertex(buffer, pose, x0, y0).setColor(color);
        vertex(buffer, pose, x0, y1).setColor(color);
        vertex(buffer, pose, x1, y1).setColor(color);
        vertex(buffer, pose, x1, y0).setColor(color);
    }

    public static void drawRectRaw(VertexConsumer buffer, Matrix3x2f pose, float x0, float y0, float x1, float y1,
                                   int r, int g, int b, int a) {
        drawRectRaw(buffer, pose, x0, y0, x1, y1, ARGB.color(a, r, g, b));
    }

    /* ------------------------------------------------------------------ */
    /* Circles and rounded rectangles */
    /* ------------------------------------------------------------------ */

    public static void drawCircle(GuiGraphicsExtractor graphics, float x0, float y0, float diameter, int color,
                                  int segments) {
        drawEllipse(graphics, x0, y0, diameter, diameter, color, color, segments);
    }

    public static void drawCircle(GuiGraphicsExtractor graphics, float x0, float y0, float diameter,
                                  int centerColor, int outerColor, int segments) {
        drawEllipse(graphics, x0, y0, diameter, diameter, centerColor, outerColor, segments);
    }

    public static void drawEllipse(GuiGraphicsExtractor graphics, float x0, float y0, float w, float h,
                                   int color, int segments) {
        drawEllipse(graphics, x0, y0, w, h, color, color, segments);
    }

    public static void drawEllipse(GuiGraphicsExtractor graphics, float x0, float y0, float w, float h,
                                   int centerColor, int outerColor, int segments) {
        submitColored(graphics, MuiPipelines.GUI_TRIANGLE_FAN, x0, y0, x0 + w, y0 + h, (buffer, pose) -> {
            float cx = x0 + w / 2f, cy = y0 + h / 2f;
            vertex(buffer, pose, cx, cy).setColor(centerColor);
            float incr = TWO_PI / segments;
            for (int i = 0; i <= segments; i++) {
                float angle = incr * i;
                vertex(buffer, pose, Mth.sin(angle) * (w / 2) + cx, Mth.cos(angle) * (h / 2) + cy)
                        .setColor(outerColor);
            }
        });
    }

    public static void drawRoundedRect(GuiGraphicsExtractor graphics, float x0, float y0, float w, float h, int color,
                                       int cornerRadius, int segments) {
        drawRoundedRect(graphics, x0, y0, w, h, color, color, color, color, cornerRadius, segments);
    }

    public static void drawVerticalGradientRoundedRect(GuiGraphicsExtractor graphics, float x0, float y0, float w,
                                                       float h, int colorTop, int colorBottom, int cornerRadius,
                                                       int segments) {
        drawRoundedRect(graphics, x0, y0, w, h, colorTop, colorTop, colorBottom, colorBottom, cornerRadius, segments);
    }

    public static void drawHorizontalGradientRoundedRect(GuiGraphicsExtractor graphics, float x0, float y0, float w,
                                                         float h, int colorLeft, int colorRight, int cornerRadius,
                                                         int segments) {
        drawRoundedRect(graphics, x0, y0, w, h, colorLeft, colorRight, colorLeft, colorRight, cornerRadius, segments);
    }

    public static void drawRoundedRect(GuiGraphicsExtractor graphics, float x0, float y0, float w, float h,
                                       int colorTL, int colorTR, int colorBL, int colorBR,
                                       int cornerRadius, int segments) {
        float x1 = x0 + w, y1 = y0 + h;
        int center = Color.average(colorBL, colorBR, colorTR, colorTL);
        float step = HALF_PI / segments;
        submitColored(graphics, MuiPipelines.GUI_TRIANGLE_FAN, x0, y0, x1, y1, (buffer, pose) -> {
            vertex(buffer, pose, x0 + w / 2f, y0 + h / 2f).setColor(center);
            // left side
            vertex(buffer, pose, x0, y0 + cornerRadius).setColor(colorTL);
            vertex(buffer, pose, x0, y1 - cornerRadius).setColor(colorBL);
            // bottom left corner
            for (int i = 1; i <= segments; i++) {
                vertex(buffer, pose, x0 + cornerRadius - Mth.cos(step * i) * cornerRadius,
                        y1 - cornerRadius + Mth.sin(step * i) * cornerRadius).setColor(colorBL);
            }
            // bottom side
            vertex(buffer, pose, x1 - cornerRadius, y1).setColor(colorBR);
            // bottom right corner
            for (int i = 1; i <= segments; i++) {
                vertex(buffer, pose, x1 - cornerRadius + Mth.sin(step * i) * cornerRadius,
                        y1 - cornerRadius + Mth.cos(step * i) * cornerRadius).setColor(colorBR);
            }
            // right side
            vertex(buffer, pose, x1, y0 + cornerRadius).setColor(colorTR);
            // top right corner
            for (int i = 1; i <= segments; i++) {
                vertex(buffer, pose, x1 - cornerRadius + Mth.cos(step * i) * cornerRadius,
                        y0 + cornerRadius - Mth.sin(step * i) * cornerRadius).setColor(colorTR);
            }
            // top side
            vertex(buffer, pose, x0 + cornerRadius, y0).setColor(colorTL);
            // top left corner
            for (int i = 1; i <= segments; i++) {
                vertex(buffer, pose, x0 + cornerRadius - Mth.sin(step * i) * cornerRadius,
                        y0 + cornerRadius - Mth.cos(step * i) * cornerRadius).setColor(colorTL);
            }
            vertex(buffer, pose, x0, y0 + cornerRadius).setColor(colorTL);
        });
    }

    /* ------------------------------------------------------------------ */
    /* Textures */
    /* ------------------------------------------------------------------ */

    /**
     * Resolves a texture for drawing. If the texture is part of the ModularUI GUI atlas, the atlas becomes the
     * current texture and the UV coordinates are scaled to the atlas. Otherwise the texture itself becomes the current
     * texture and the coordinates are returned unchanged.
     *
     * @param location the texture <i>file's</i> location, e.g. {@code "modularui:textures/gui/slot/item.png"}
     */
    public static RectangleF setupTexture(Identifier location, float u0, float v0, float u1, float v1) {
        TextureAtlasSprite sprite = GuiSpriteManager.getSprite(GUI_TEXTURE_ID_CONVERTER.fileToId(location));
        if (sprite != null) {
            setTexture(sprite.atlasLocation());
            return new RectangleF(sprite.getU(u0), sprite.getV(v0), sprite.getU(u1), sprite.getV(v1));
        }
        setTexture(location);
        return new RectangleF(u0, v0, u1, v1);
    }

    public static boolean isGuiAtlasSprite(Identifier location) {
        return GuiSpriteManager.getSprite(GUI_TEXTURE_ID_CONVERTER.fileToId(location)) != null;
    }

    public static void drawTexture(GuiGraphicsExtractor graphics, Identifier location, float x, float y, float w,
                                   float h, int u, int v, int textureWidth, int textureHeight) {
        float tw = 1F / textureWidth;
        float th = 1F / textureHeight;
        RectangleF uv = setupTexture(location, u * tw, v * th, (u + w) * tw, (v + h) * th);
        drawTexture(graphics, x, y, x + w, y + h, uv.u0(), uv.v0(), uv.u1(), uv.v1());
    }

    /**
     * Draws the current texture with given UV, dimensions and custom texture size.
     */
    public static void drawTexture(GuiGraphicsExtractor graphics, float x, float y, int u, int v, float w, float h,
                                   int textureW, int textureH) {
        float tw = 1F / textureW;
        float th = 1F / textureH;
        drawTexture(graphics, x, y, x + w, y + h, u * tw, v * th, (u + w) * tw, (v + h) * th);
    }

    /**
     * Draws the current texture with given UV, dimensions and custom texture size. The UV end point is given
     * separately from the drawn size.
     */
    public static void drawTexture(GuiGraphicsExtractor graphics, float x, float y, int u, int v, float w, float h,
                                   int textureW, int textureH, int tu, int tv) {
        float tw = 1F / textureW;
        float th = 1F / textureH;
        drawTexture(graphics, x, y, x + w, y + h, u * tw, v * th, tu * tw, tv * th);
    }

    public static void drawTexture(GuiGraphicsExtractor graphics, Identifier location, float x0, float y0, float x1,
                                   float y1, float u0, float v0, float u1, float v1) {
        RectangleF uv = setupTexture(location, u0, v0, u1, v1);
        drawTexture(graphics, x0, y0, x1, y1, uv.u0(), uv.v0(), uv.u1(), uv.v1());
    }

    /**
     * Draws the current texture between the given corners and UV coordinates.
     */
    public static void drawTexture(GuiGraphicsExtractor graphics, float x0, float y0, float x1, float y1,
                                   float u0, float v0, float u1, float v1) {
        int color = shaderColor;
        submit(graphics, RenderPipelines.GUI_TEXTURED, textureSetup(currentTexture), x0, y0, x1, y1,
                (buffer, pose) -> drawTextureRaw(buffer, pose, x0, y0, x1, y1, u0, v0, u1, v1, color));
    }

    public static void drawTextureRaw(VertexConsumer buffer, Matrix3x2f pose, float x0, float y0, float x1, float y1,
                                      float u0, float v0, float u1, float v1, int color) {
        vertex(buffer, pose, x0, y0).setUv(u0, v0).setColor(color);
        vertex(buffer, pose, x0, y1).setUv(u0, v1).setColor(color);
        vertex(buffer, pose, x1, y1).setUv(u1, v1).setColor(color);
        vertex(buffer, pose, x1, y0).setUv(u1, v0).setColor(color);
    }

    public static void drawTiledTexture(GuiGraphicsExtractor graphics, Identifier location, float x, float y, float w,
                                        float h, int u, int v, int tileWidth, int tileHeight, int textureWidth,
                                        int textureHeight) {
        float wRatio = 1f / textureWidth;
        float hRatio = 1f / textureHeight;
        RectangleF uv = setupTexture(location, u * wRatio, v * hRatio, (u + tileWidth) * wRatio,
                (v + tileHeight) * hRatio);
        drawTiledTexture(graphics, x, y, w, h, uv.u0(), uv.v0(), uv.u1(), uv.v1(), tileWidth, tileHeight);
    }

    public static void drawTiledTexture(GuiGraphicsExtractor graphics, Identifier location, float x, float y, float w,
                                        float h, float u0, float v0, float u1, float v1,
                                        int tileWidth, int tileHeight) {
        RectangleF uv = setupTexture(location, u0, v0, u1, v1);
        drawTiledTexture(graphics, x, y, w, h, uv.u0(), uv.v0(), uv.u1(), uv.v1(), tileWidth, tileHeight);
    }

    /**
     * Tiles the region {@code u0, v0, u1, v1} of the current texture over the area. Partial tiles at the right and
     * bottom edges are cut, not scaled.
     */
    public static void drawTiledTexture(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                        float u0, float v0, float u1, float v1,
                                        int tileWidth, int tileHeight) {
        int countX = (((int) w - 1) / tileWidth) + 1;
        int countY = (((int) h - 1) / tileHeight) + 1;
        float fillerX = w - (countX - 1) * tileWidth;
        float fillerY = h - (countY - 1) * tileHeight;
        float fillerU = u0 + (u1 - u0) * fillerX / tileWidth;
        float fillerV = v0 + (v1 - v0) * fillerY / tileHeight;
        int color = shaderColor;

        submit(graphics, RenderPipelines.GUI_TEXTURED, textureSetup(currentTexture), x, y, x + w, y + h,
                (buffer, pose) -> {
                    for (int i = 0, c = countX * countY; i < c; i++) {
                        int ix = i % countX;
                        int iy = i / countX;
                        float xx = x + ix * tileWidth;
                        float yy = y + iy * tileHeight;
                        float xw = tileWidth, yh = tileHeight, uEnd = u1, vEnd = v1;
                        if (ix == countX - 1) {
                            xw = fillerX;
                            uEnd = fillerU;
                        }
                        if (iy == countY - 1) {
                            yh = fillerY;
                            vEnd = fillerV;
                        }
                        drawTextureRaw(buffer, pose, xx, yy, xx + xw, yy + yh, u0, v0, uEnd, vEnd, color);
                    }
                });
    }

    public static void drawSprite(GuiGraphicsExtractor graphics, TextureAtlasSprite sprite, float x0, float y0,
                                  float w, float h) {
        setTexture(sprite.atlasLocation());
        drawTexture(graphics, x0, y0, x0 + w, y0 + h, sprite.getU0(), sprite.getV0(), sprite.getU1(), sprite.getV1());
    }

    public static void drawTiledSprite(GuiGraphicsExtractor graphics, TextureAtlasSprite sprite, float x0, float y0,
                                       float w, float h) {
        setTexture(sprite.atlasLocation());
        drawTiledTexture(graphics, x0, y0, w, h, sprite.getU0(), sprite.getV0(), sprite.getU1(), sprite.getV1(),
                sprite.contents().width(), sprite.contents().height());
    }

    /* ------------------------------------------------------------------ */
    /* Entities, items and fluids */
    /* ------------------------------------------------------------------ */

    /**
     * Draws an entity in the given area. Minecraft 26.1 renders GUI entities into a separate texture, so the
     * entity is drawn upright in the screen-space rectangle that contains the area after the current pose. The
     * consumers run before the entity's render state is extracted, so changes to the entity apply. Changes to the
     * graphics pose do not affect the entity.
     *
     * @param graphics the current {@link GuiGraphicsExtractor} instance.
     * @param entity   entity to draw
     * @param x        x pos
     * @param y        y pos
     * @param w        the width of the area where the entity should be drawn
     * @param h        the height of the area where the entity should be drawn
     * @param z        unused; kept for API compatibility
     * @param preDraw  a function to call before extracting the entity. Modify the entity here.
     * @param postDraw a function to call after extracting the entity. Restore old entity state here if needed.
     * @param <T>      type of the entity to render
     */
    public static <T extends Entity> void drawEntity(GuiGraphicsExtractor graphics, T entity,
                                                     float x, float y, float w, float h, float z,
                                                     @Nullable BiConsumer<GuiGraphicsExtractor, T> preDraw,
                                                     @Nullable BiConsumer<GuiGraphicsExtractor, T> postDraw) {
        drawEntityLookingAtAngle(graphics, entity, x, y, w, h, z, 0, 0, preDraw, postDraw);
    }

    /**
     * Draws an entity which looks in the direction of the mouse like the player render in the player inventory does.
     */
    public static <T extends Entity> void drawEntityLookingAtMouse(GuiGraphicsExtractor graphics, T entity,
                                                                   float x, float y, float w, float h, float z,
                                                                   int mouseX, int mouseY,
                                                                   @Nullable BiConsumer<GuiGraphicsExtractor, T> preDraw,
                                                                   @Nullable BiConsumer<GuiGraphicsExtractor, T> postDraw) {
        float xAngle = (float) Math.atan((x + w / 2 - mouseX) / 40.0F);
        float yAngle = (float) Math.atan((y + h / 2 - mouseY) / 40.0F);
        drawEntityLookingAtAngle(graphics, entity, x, y, w, h, z, xAngle, yAngle, preDraw, postDraw);
    }

    /**
     * Draws an entity which looks toward a specific angle. Based on
     * {@link net.minecraft.client.gui.screens.inventory.InventoryScreen#renderEntityInInventoryFollowsAngle}.
     */
    public static <T extends Entity> void drawEntityLookingAtAngle(GuiGraphicsExtractor graphics, T entity,
                                                                   float x, float y, float w, float h, float z,
                                                                   float xAngle, float yAngle,
                                                                   @Nullable BiConsumer<GuiGraphicsExtractor, T> preDraw,
                                                                   @Nullable BiConsumer<GuiGraphicsExtractor, T> postDraw) {
        if (preDraw != null) preDraw.accept(graphics, entity);
        EntityRenderState renderState = extractEntityRenderState(entity);
        if (postDraw != null) postDraw.accept(graphics, entity);

        Quaternionf xRotation = new Quaternionf().rotateX(yAngle * 20.0F * Mth.DEG_TO_RAD);
        Quaternionf rotation = new Quaternionf().rotateZ(Mth.PI).mul(xRotation);
        if (renderState instanceof LivingEntityRenderState living) {
            living.bodyRot = 180.0F + xAngle * 20.0F;
            living.yRot = xAngle * 20.0F;
            living.xRot = living.pose != Pose.FALL_FLYING ? -yAngle * 20.0F : 0.0F;
            living.boundingBoxWidth = living.boundingBoxWidth / living.scale;
            living.boundingBoxHeight = living.boundingBoxHeight / living.scale;
            living.scale = 1.0F;
        }

        ScreenRectangle area = new ScreenRectangle(Mth.floor(x), Mth.floor(y), Mth.ceil(w), Mth.ceil(h))
                .transformMaxBounds(graphics.pose());
        float bbWidth = Math.max(renderState.boundingBoxWidth, 0.01f);
        float bbHeight = Math.max(renderState.boundingBoxHeight, 0.01f);
        float scale = Math.min(area.width() / bbWidth, area.height() / bbHeight);
        Vector3f translation = new Vector3f(0.0F, bbHeight / 2.0F, 0.0F);
        graphics.entity(renderState, scale, translation, rotation, xRotation,
                area.left(), area.top(), area.right(), area.bottom());
    }

    public static EntityRenderState extractEntityRenderState(Entity entity) {
        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        EntityRenderer<? super Entity, ?> renderer = dispatcher.getRenderer(entity);
        EntityRenderState renderState = renderer.createRenderState(entity, 1.0F);
        renderState.shadowPieces.clear();
        renderState.outlineColor = 0;
        return renderState;
    }

    /**
     * Draws an item scaled to the given size. The z value is unused; items are layered by submission order.
     */
    public static void drawItem(GuiGraphicsExtractor graphics, ItemStack item, int x, int y, float width, float height,
                                int z) {
        if (item.isEmpty()) return;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(width / 16f, height / 16f);
        graphics.item(item, 0, 0);
        graphics.itemDecorations(Minecraft.getInstance().font, item, 0, 0);
        graphics.pose().popMatrix();
    }

    public static void drawFluidTexture(GuiGraphicsExtractor graphics, FluidStack content,
                                        float x0, float y0, float width, float height, float z) {
        if (content == null || content.isEmpty()) {
            return;
        }
        FluidModel model = Minecraft.getInstance().getModelManager().getFluidStateModelSet()
                .get(content.getFluid().defaultFluidState());
        TextureAtlasSprite sprite = model.stillMaterial().sprite();
        FluidTintSource tint = model.fluidTintSource();
        int fluidColor = tint != null ? tint.colorAsStack(content) : 0xFFFFFFFF;
        if (ARGB.alpha(fluidColor) == 0) fluidColor = ARGB.opaque(fluidColor);
        int oldColor = shaderColor;
        setShaderColor(ARGB.multiply(oldColor, fluidColor));
        drawTiledSprite(graphics, sprite, x0, y0, width, height);
        setShaderColor(oldColor);
    }

    /* ------------------------------------------------------------------ */
    /* Text */
    /* ------------------------------------------------------------------ */

    public static void drawStandardSlotAmountText(GuiContext context, int amount, String format, Area area,
                                                  float z) {
        drawAmountText(context.getMuiContext(), amount, format, 0, 0, area.width, area.height, Alignment.BottomRight,
                z);
    }

    public static void drawAmountText(ModularGuiContext context, int amount, String format,
                                      int x, int y, int width, int height, Alignment alignment, float z) {
        if (amount <= 1) return;
        String amountText = NumberFormat.AMOUNT_TEXT.format(amount);
        if (format != null) {
            amountText = format + amountText;
        }
        drawScaledAlignedTextInBox(context, amountText, x, y, width, height, alignment, 1f, z);
    }

    public static void drawScaledAlignedTextInBox(ModularGuiContext context, String amountText,
                                                  int x, int y, int width, int height, Alignment alignment) {
        drawScaledAlignedTextInBox(context, amountText, x, y, width, height, alignment, 1f, 0.0f);
    }

    public static void drawScaledAlignedTextInBox(ModularGuiContext context, String amountText,
                                                  int x, int y, int width, int height,
                                                  Alignment alignment, float maxScale, float z) {
        if (amountText == null || amountText.isEmpty()) return;
        textRenderer.setShadow(true);
        textRenderer.setScale(1f);
        textRenderer.setColor(Color.WHITE.main);
        textRenderer.setAlignment(alignment, width, height);
        textRenderer.setPos(x, y);
        textRenderer.setHardWrapOnBorder(false);
        if (amountText.length() > 2 && width > 16) { // numbers below 100 always fit in standard slots
            // simulate and calculate scale with width
            textRenderer.setSimulate(true);
            textRenderer.draw(context.getGraphics(), amountText);
            textRenderer.setSimulate(false);
            textRenderer.setScale(Math.min(maxScale, width / textRenderer.getLastWidth()));
        }
        // item decorations are drawn in a later stratum, so the amount must be as well to appear on top
        context.getGraphics().nextStratum();
        textRenderer.draw(context.getGraphics(), amountText);
        textRenderer.setHardWrapOnBorder(true);
    }

    /**
     * Draws text at a position that may lie between pixels. {@link GuiGraphicsExtractor#text} only takes whole pixels.
     */
    public static void drawText(GuiGraphicsExtractor graphics, net.minecraft.client.gui.Font font,
                                FormattedCharSequence text, float x, float y, int color, boolean shadow) {
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.text(font, text, 0, 0, color, shadow);
        graphics.pose().popMatrix();
    }

    public static void drawText(GuiGraphicsExtractor graphics, String text, float x, float y,
                                float scale, int color, boolean shadow) {
        // as Font.drawInBatch(String) did before 26.1: legacy formatting codes apply
        drawText(graphics, net.minecraft.locale.Language.getInstance()
                .getVisualOrder(net.minecraft.network.chat.FormattedText.of(text)), x, y, scale, color, shadow);
    }

    public static void drawText(GuiGraphicsExtractor graphics, Component text, float x, float y, float scale,
                                int color, boolean shadow) {
        drawText(graphics, text.getVisualOrderText(), x, y, scale, color, shadow);
    }

    public static void drawText(GuiGraphicsExtractor graphics, FormattedCharSequence text, float x, float y,
                                float scale, int color, boolean shadow) {
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(scale, scale);
        graphics.text(Minecraft.getInstance().font, text, 0, 0, color, shadow);
        graphics.pose().popMatrix();
    }

    /* ------------------------------------------------------------------ */
    /* Outlines, borders and shadows */
    /* ------------------------------------------------------------------ */

    public static void drawOutlineCenter(GuiGraphicsExtractor graphics, int x, int y, int offset, int color) {
        drawOutlineCenter(graphics, x, y, offset, color, 1);
    }

    public static void drawOutlineCenter(GuiGraphicsExtractor graphics, int x, int y, int offset, int color,
                                         int border) {
        drawOutline(graphics, x - offset, y - offset, x + offset, y + offset, color, border);
    }

    public static void drawOutline(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom,
                                   int color) {
        drawOutline(graphics, left, top, right, bottom, color, 1);
    }

    /**
     * Draw rectangle outline with given border
     */
    public static void drawOutline(GuiGraphicsExtractor graphics, int left, int top, int right, int bottom,
                                   int color, int border) {
        graphics.fill(left, top, left + border, bottom, color);
        graphics.fill(right - border, top, right, bottom, color);
        graphics.fill(left + border, top, right - border, top + border, color);
        graphics.fill(left + border, bottom - border, right - border, bottom, color);
    }

    private static void drawBorderLTRB(GuiGraphicsExtractor graphics, float left, float top, float right,
                                       float bottom, float border, int color, boolean outside) {
        if (outside) {
            left -= border;
            top -= border;
            right += border;
            bottom += border;
        }
        float x0 = left, y0 = top, x1 = right, y1 = bottom, d = border;
        submitColored(graphics, MuiPipelines.GUI_TRIANGLE_STRIP, x0, y0, x1, y1, (buffer, pose) -> {
            vertex(buffer, pose, x0, y0).setColor(color);
            vertex(buffer, pose, x1 - d, y0 + d).setColor(color);
            vertex(buffer, pose, x1, y0).setColor(color);
            vertex(buffer, pose, x1 - d, y1 - d).setColor(color);
            vertex(buffer, pose, x1, y1).setColor(color);
            vertex(buffer, pose, x0 + d, y1 - d).setColor(color);
            vertex(buffer, pose, x0, y1).setColor(color);
            vertex(buffer, pose, x0 + d, y0 + d).setColor(color);
            vertex(buffer, pose, x0, y0).setColor(color);
            vertex(buffer, pose, x1 - d, y0 + d).setColor(color);
        });
    }

    public static void drawBorderOutsideLTRB(GuiGraphicsExtractor graphics, float left, float top, float right,
                                             float bottom, int color) {
        drawBorderLTRB(graphics, left, top, right, bottom, 1, color, true);
    }

    public static void drawBorderOutsideLTRB(GuiGraphicsExtractor graphics, float left, float top, float right,
                                             float bottom, float border, int color) {
        drawBorderLTRB(graphics, left, top, right, bottom, border, color, true);
    }

    public static void drawBorderInsideLTRB(GuiGraphicsExtractor graphics, float left, float top, float right,
                                            float bottom, int color) {
        drawBorderLTRB(graphics, left, top, right, bottom, 1, color, false);
    }

    public static void drawBorderInsideLTRB(GuiGraphicsExtractor graphics, float left, float top, float right,
                                            float bottom, float border, int color) {
        drawBorderLTRB(graphics, left, top, right, bottom, border, color, false);
    }

    public static void drawBorderOutsideXYWH(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                             float border, int color) {
        drawBorderLTRB(graphics, x, y, x + w, y + h, border, color, true);
    }

    public static void drawBorderOutsideXYWH(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                             int color) {
        drawBorderLTRB(graphics, x, y, x + w, y + h, 1, color, true);
    }

    public static void drawBorderInsideXYWH(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                            float border, int color) {
        drawBorderLTRB(graphics, x, y, x + w, y + h, border, color, false);
    }

    public static void drawBorderInsideXYWH(GuiGraphicsExtractor graphics, float x, float y, float w, float h,
                                            int color) {
        drawBorderLTRB(graphics, x, y, x + w, y + h, 1, color, false);
    }

    public static void drawBorder(GuiGraphicsExtractor graphics, float x, float y, float width, float height,
                                  int color, float border) {
        drawBorderLTRB(graphics, x, y, x + width, y + height, border, color, false);
    }

    /**
     * Draws a rectangular shadow
     *
     * @param x      left of solid shadow part
     * @param y      top of solid shadow part
     * @param w      width of solid shadow part
     * @param h      height of solid shadow part
     * @param oX     shadow gradient size in x
     * @param oY     shadow gradient size in y
     * @param opaque solid shadow color
     * @param shadow gradient end color
     */
    public static void drawDropShadow(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int oX, int oY,
                                      int opaque, int shadow) {
        float x1 = x + w, y1 = y + h;
        submitColored(graphics, RenderPipelines.GUI, x - oX, y - oY, x1 + oX, y1 + oY, (buffer, pose) -> {
            /* opaque part */
            vertex(buffer, pose, x1, y).setColor(opaque);
            vertex(buffer, pose, x, y).setColor(opaque);
            vertex(buffer, pose, x, y1).setColor(opaque);
            vertex(buffer, pose, x1, y1).setColor(opaque);
            /* top shadow */
            vertex(buffer, pose, x1 + oX, y - oY).setColor(shadow);
            vertex(buffer, pose, x - oX, y - oY).setColor(shadow);
            vertex(buffer, pose, x, y).setColor(opaque);
            vertex(buffer, pose, x1, y).setColor(opaque);
            /* bottom shadow */
            vertex(buffer, pose, x1, y1).setColor(opaque);
            vertex(buffer, pose, x, y1).setColor(opaque);
            vertex(buffer, pose, x - oX, y1 + oY).setColor(shadow);
            vertex(buffer, pose, x1 + oX, y1 + oY).setColor(shadow);
            /* left shadow */
            vertex(buffer, pose, x, y).setColor(opaque);
            vertex(buffer, pose, x - oX, y - oY).setColor(shadow);
            vertex(buffer, pose, x - oX, y1 + oY).setColor(shadow);
            vertex(buffer, pose, x, y1).setColor(opaque);
            /* right shadow */
            vertex(buffer, pose, x1 + oX, y - oY).setColor(shadow);
            vertex(buffer, pose, x1, y).setColor(opaque);
            vertex(buffer, pose, x1, y1).setColor(opaque);
            vertex(buffer, pose, x1 + oX, y1 + oY).setColor(shadow);
        });
    }

    public static void drawDropCircleShadow(GuiGraphicsExtractor graphics, int x, int y, int radius, int segments,
                                            int opaque, int shadow) {
        submitColored(graphics, MuiPipelines.GUI_TRIANGLE_FAN, x - radius, y - radius, x + radius, y + radius,
                (buffer, pose) -> {
                    vertex(buffer, pose, x, y).setColor(opaque);
                    Vector2f pos = new Vector2f();
                    for (int i = 0; i <= segments; i++) {
                        float a = i / (float) segments * TWO_PI - HALF_PI;
                        circleVertex(buffer, pose, pos, x, Mth.cos(a), y, Mth.sin(a), radius).setColor(shadow);
                    }
                });
    }

    public static void drawDropCircleShadow(GuiGraphicsExtractor graphics, int x, int y, int radius, int offset,
                                            int segments, int opaque, int shadow) {
        if (offset >= radius) {
            drawDropCircleShadow(graphics, x, y, radius, segments, opaque, shadow);
            return;
        }
        /* opaque base */
        submitColored(graphics, MuiPipelines.GUI_TRIANGLE_FAN, x - offset, y - offset, x + offset, y + offset,
                (buffer, pose) -> {
                    vertex(buffer, pose, x, y).setColor(opaque);
                    Vector2f pos = new Vector2f();
                    for (int i = 0; i <= segments; i++) {
                        float a = i / (float) segments * TWO_PI - HALF_PI;
                        circleVertex(buffer, pose, pos, x, Mth.cos(a), y, Mth.sin(a), offset).setColor(opaque);
                    }
                });
        /* outer shadow */
        submitColored(graphics, RenderPipelines.GUI, x - radius, y - radius, x + radius, y + radius,
                (buffer, pose) -> {
                    Vector2f pos = new Vector2f();
                    for (int i = 0; i < segments; i++) {
                        float alpha1 = i / (float) segments * TWO_PI - HALF_PI;
                        float alpha2 = (i + 1) / (float) segments * TWO_PI - HALF_PI;
                        float cosA1 = Mth.cos(alpha1), cosA2 = Mth.cos(alpha2);
                        float sinA1 = Mth.sin(alpha1), sinA2 = Mth.sin(alpha2);
                        circleVertex(buffer, pose, pos, x, cosA2, y, sinA2, offset).setColor(opaque);
                        circleVertex(buffer, pose, pos, x, cosA1, y, sinA1, offset).setColor(opaque);
                        circleVertex(buffer, pose, pos, x, cosA1, y, sinA1, radius).setColor(shadow);
                        circleVertex(buffer, pose, pos, x, cosA2, y, sinA2, radius).setColor(shadow);
                    }
                });
    }

    private static VertexConsumer circleVertex(VertexConsumer buffer, Matrix3x2f pose, Vector2f pos,
                                               float x, float xOffset, float y, float yOffset, float mul) {
        pos.set(x - xOffset * mul, y + yOffset * mul);
        pose.transformPosition(pos);
        return buffer.addVertex(pos.x, pos.y, 0);
    }

    /* ------------------------------------------------------------------ */
    /* Tooltips */
    /* ------------------------------------------------------------------ */

    /**
     * Draws the vanilla tooltip background. The NeoForge texture event can replace the background sprite. Rich
     * tooltips post {@link RichTooltipEvent.Texture} so listeners can identify them.
     */
    public static void drawTooltipBackground(GuiContext context, ItemStack stack, List<ClientTooltipComponent> lines,
                                             int x, int y, int textWidth, int height,
                                             @Nullable IRichTextBuilder<?> tooltip) {
        GuiGraphicsExtractor graphics = context.getGraphics();
        Identifier style = stack.get(net.minecraft.core.component.DataComponents.TOOLTIP_STYLE);
        var event = tooltip != null ?
                new RichTooltipEvent.Texture(stack, graphics, x, y, context.getFont(), lines, style, tooltip) :
                new net.neoforged.neoforge.client.event.RenderTooltipEvent.Texture(stack, graphics, x, y,
                        context.getFont(), lines, style);
        NeoForge.EVENT_BUS.post(event);
        TooltipRenderUtil.extractTooltipBackground(graphics, x, y, textWidth, height, event.getTexture());
    }
}
