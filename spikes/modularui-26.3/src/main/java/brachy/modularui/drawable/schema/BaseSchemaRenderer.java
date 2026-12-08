package brachy.modularui.drawable.schema;

import brachy.modularui.api.drawable.IDrawable;
import brachy.modularui.drawable.GuiDraw;
import brachy.modularui.drawable.Icon;
import brachy.modularui.screen.viewport.GuiContext;
import brachy.modularui.theme.WidgetTheme;
import brachy.modularui.utils.MatrixUtils;
import brachy.modularui.utils.Color;
import brachy.modularui.widget.sizer.Area;
import brachy.modularui.widgets.SchemaWidget;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.ShapeRenderer;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Draws a schema in a GUI, from a camera that looks at it, and ray traces the block under the mouse.
 * <p>
 * The schema is drawn into its own texture by {@link SchemaPictureRenderer}, with a perspective (or isometric)
 * projection. Its block models are tessellated when the schema or the render filter changes, and replayed each
 * frame; fluids and block entities are drawn each frame.
 * <p>
 * World rendering is based on Applied energistics 2's <a href=
 * "https://github.com/AppliedEnergistics/Applied-Energistics-2/blob/643dfe2e7e16dac48192d85305d35e2e74a64fb0/src/main/java/appeng/client/guidebook/scene/GuidebookLevelRenderer.java">GuidebookLevelRenderer</a>
 * (LGPLv3)
 */
@Accessors(fluent = true)
public class BaseSchemaRenderer implements IDrawable {

    private static final float NEAR = 0.05f;
    private static final float FAR = 10000.0f;
    private static final float FOV_Y = 60.0f * Mth.DEG_TO_RAD;

    @Getter
    private final ISchema schema;
    private final RenderLevel renderLevel;
    private final Viewport viewport = new Viewport();
    @Getter
    private final Camera camera = new Camera();
    @Getter
    private BlockHitResult lastRayTrace = null;
    @Getter
    private RenderFilter renderFilter = RenderFilter.ALL;

    private @Nullable SchemaGeometry geometry;
    private boolean dirty = true;
    private boolean disposed;

    // projection * model view matrix, with OpenGL's depth range, for ray tracing
    @Getter
    private final Matrix4f projection = new Matrix4f();
    // the matrices the schema is drawn with
    private final Matrix4f gpuProjection = new Matrix4f();
    private final Matrix4f view = new Matrix4f();
    @Getter
    @Setter
    private boolean captureDebugInfo;
    @Getter
    private final Vector3f openGLMousePos = new Vector3f();
    private final List<Vector3f> pos = new ArrayList<>();

    public BaseSchemaRenderer(ISchema schema) {
        this.schema = schema;
        this.renderLevel = new RenderLevel(schema, (pos, state) -> this.renderFilter.shouldRender(pos, state));
    }

    public void notifyRecompile() {
        this.dirty = true;
    }

    /**
     * The schema's geometry is built on the render thread, when it is drawn, so it is never being compiled.
     */
    public boolean isCompiling() {
        return false;
    }

    public boolean isCompleted() {
        return this.geometry != null;
    }

    public boolean isCanceled() {
        return this.disposed;
    }

    public void dispose() {
        this.geometry = null;
        this.disposed = true;
    }

    @Override
    public SchemaWidget asWidget() {
        return new SchemaWidget(this);
    }

    @Override
    public Icon asIcon() {
        return IDrawable.super.asIcon().size(50);
    }

    @Override
    public void draw(GuiContext context, int x, int y, int width, int height, WidgetTheme widgetTheme) {
        if (width <= 0 || height <= 0) return;
        GuiGraphicsExtractor graphics = context.getGraphics();
        int mouseX = context.getMouseX();
        int mouseY = context.getMouseY();

        this.viewport.set(0, 0, width, height);
        onSetupCamera();
        setupCamera(width, height);
        checkRebuild();

        if (doRayTrace() || captureDebugInfo()) {
            BlockHitResult result = null;
            if (Area.isInside(x, y, width, height, mouseX, mouseY)) {
                result = rayTrace(mouseX - x, mouseY - y, width, height);
            }
            if (result == null || result.getType() != HitResult.Type.BLOCK) {
                if (this.lastRayTrace != null) {
                    onRayTraceFailed();
                }
            }
            this.lastRayTrace = result;
        }

        int clearColor = getClearColor();
        if (Color.getAlpha(clearColor) > 0) {
            GuiDraw.drawRect(graphics, x, y, width, height, clearColor);
        }
        graphics.submitPictureInPictureRenderState(new SchemaRenderState(this, context.getRenderPartialTicks(),
                new Matrix3x2f(graphics.pose()), x, y, x + width, y + height, graphics.peekScissorStack()));

        if (this.captureDebugInfo) {
            drawProjectedBlockPos(graphics, x, y, width, height);
        }
    }

    public void drawProjectedBlockPos(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        for (Vector3f s : this.pos) {
            float x0 = x + this.viewport.unscaleXFromViewport(s.x, width);
            float y0 = y + this.viewport.unscaleYFromViewport(s.y, height);
            GuiDraw.drawRect(graphics, x0 - 1, y0 - 1, 2, 2, Color.withAlpha(Color.BLUE.main, 1f));
        }
    }

    public void drawBlockOutlines(PoseStack poseStack, MultiBufferSource bufferSource) {
        VertexConsumer vc = bufferSource.getBuffer(RenderTypes.lines());
        for (var e : this.schema) {
            if (!e.getValue().isAir()) {
                var p = e.getKey();
                ShapeRenderer.renderShape(poseStack, vc, Shapes.block(), p.getX(), p.getY(), p.getZ(),
                        0xFFFF0000, 1.0f);
            }
        }
    }

    /**
     * @return a pose stack in the schema's world space, as the schema is drawn
     */
    public PoseStack createWorldRenderPose() {
        return new PoseStack();
    }

    /// called each draw
    private void checkRebuild() {
        if (this.disposed) return;
        if (this.geometry == null || this.dirty) {
            this.dirty = false;
            this.geometry = SchemaGeometry.build(this.renderLevel, this.schema, this.renderFilter);
            onRendered();
        }
    }

    /**
     * Draws the schema with the camera of the last {@link #draw}. Called by {@link SchemaPictureRenderer}, with the
     * schema's texture bound as the render target.
     */
    @ApiStatus.Internal
    public void renderToTexture(MultiBufferSource.BufferSource bufferSource, ProjectionMatrixBuffer projectionBuffer,
                                float partialTick) {
        SchemaGeometry geometry = this.geometry;
        if (geometry == null) return;

        LevelLightEngine lightEngine = this.renderLevel.getLightEngine();
        while (lightEngine.hasLightWork()) {
            lightEngine.runLightUpdates();
        }

        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(projectionBuffer.getBuffer(this.gpuProjection),
                isIsometric() ? ProjectionType.ORTHOGRAPHIC : ProjectionType.PERSPECTIVE);
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushMatrix();
        modelViewStack.set(this.view);
        Minecraft.getInstance().gameRenderer.getLighting().setupFor(Lighting.Entry.LEVEL);
        try {
            PoseStack poseStack = createWorldRenderPose();

            // the order comes from LevelRenderer: opaque blocks, block entities, then translucent blocks
            geometry.renderBlocks(poseStack, bufferSource, false);
            bufferSource.endBatch();

            if (isBEREnabled()) {
                renderBlockEntities(geometry, poseStack, partialTick);
            }

            renderFluids(geometry, bufferSource);
            geometry.renderBlocks(poseStack, bufferSource, true);
            bufferSource.endBatch();

            if (this.captureDebugInfo) {
                drawBlockOutlines(poseStack, bufferSource);
            }
            if (this.lastRayTrace != null && this.lastRayTrace.getType() == HitResult.Type.BLOCK) {
                onSuccessfulRayTrace(poseStack, bufferSource, this.lastRayTrace);
            }
            bufferSource.endBatch();
        } finally {
            modelViewStack.popMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }

    protected void renderFluids(SchemaGeometry geometry, MultiBufferSource bufferSource) {
        if (geometry.fluids.isEmpty()) return;
        FluidRenderer fluidRenderer = new FluidRenderer(
                Minecraft.getInstance().getModelManager().getFluidStateModelSet());
        for (BlockPos pos : geometry.fluids) {
            BlockState blockState = this.renderLevel.getBlockState(pos);
            FluidState fluidState = blockState.getFluidState();
            if (fluidState.isEmpty()) continue;
            SectionPos sectionPos = SectionPos.of(pos);
            fluidRenderer.tesselate(this.renderLevel, pos, layer -> new LiquidVertexConsumer(
                    bufferSource.getBuffer(SchemaGeometry.renderType(layer)), sectionPos), blockState, fluidState);
        }
    }

    protected void renderBlockEntities(SchemaGeometry geometry, PoseStack poseStack, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        BlockEntityRenderDispatcher dispatcher = mc.getBlockEntityRenderDispatcher();
        FeatureRenderDispatcher featureRenderDispatcher = mc.gameRenderer.getFeatureRenderDispatcher();
        CameraRenderState cameraState = new CameraRenderState();
        cameraState.pos = new Vec3(this.camera.pos());
        cameraState.orientation = this.view.getNormalizedRotation(new Quaternionf()).conjugate();
        cameraState.initialized = true;

        boolean submitted = false;
        for (BlockEntity blockEntity : geometry.blockEntities) {
            if (blockEntity.isRemoved()) continue;
            BlockEntityRenderState state = extractBlockEntity(dispatcher, blockEntity, cameraState.pos, partialTick);
            if (state == null) continue;
            BlockPos pos = blockEntity.getBlockPos();
            poseStack.pushPose();
            poseStack.translate(pos.getX(), pos.getY(), pos.getZ());
            dispatcher.submit(state, poseStack, featureRenderDispatcher.getSubmitNodeStorage(), cameraState);
            poseStack.popPose();
            submitted = true;
        }
        if (submitted) {
            featureRenderDispatcher.renderAllFeatures();
        }
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static @Nullable BlockEntityRenderState extractBlockEntity(BlockEntityRenderDispatcher dispatcher,
                                                                       BlockEntity blockEntity, Vec3 cameraPos,
                                                                       float partialTick) {
        BlockEntityRenderer renderer = dispatcher.getRenderer(blockEntity);
        if (renderer == null) return null;
        BlockEntityRenderState state = renderer.createRenderState();
        renderer.extractRenderState(blockEntity, state, partialTick, cameraPos, null);
        // the schema is fully lit
        state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
        return state;
    }

    protected void setupCamera(int width, int height) {
        float aspect = (float) width / height;
        boolean zZeroToOne = RenderSystem.getDevice().isZZeroToOne();
        if (isIsometric()) {
            float top = -NEAR * (float) Math.tan(FOV_Y * 0.5);
            float bottom = -top;
            float left = aspect * bottom;
            float right = aspect * top;
            this.projection.setOrtho(left, right, bottom, top, NEAR, FAR);
            this.gpuProjection.setOrtho(left, right, bottom, top, NEAR, FAR, zZeroToOne);
        } else {
            this.projection.setPerspective(FOV_Y, aspect, NEAR, FAR);
            this.gpuProjection.setPerspective(FOV_Y, aspect, NEAR, FAR, zZeroToOne);
        }

        this.view.identity();
        if (isIsometric()) {
            // Vanilla uses a -2000 z translation for isometric rendering
            this.view.translate(0.0f, 0.0f, -2000.0f);
        }
        MatrixUtils.lookAt(this.view, this.camera.pos(), this.camera.lookAt());

        // projection * model view, for ray tracing
        this.projection.mul(this.view);
    }

    /**
     * Traces a ray from the given mouse pos into the rendered scene.
     *
     * @param mouseX A mouse x pos from 0 to width
     * @param mouseY A mouse y pos from 0 to height
     * @param width  Width of the drawn area
     * @param height Height of the drawn area
     * @return raytrace result
     */
    protected BlockHitResult rayTrace(int mouseX, int mouseY, int width, int height) {
        var m = projection();
        if (this.captureDebugInfo) {
            int i = 0;
            for (var e : this.schema) {
                if (!e.getValue().isAir()) {
                    var p = e.getKey();
                    boolean reuseVec = this.pos.size() > i;
                    var vec = reuseVec ? this.pos.get(i) : new Vector3f();
                    vec = m.project(p.getX() + 0.5f, p.getY() + 0.5f, p.getZ() + 0.5f, this.viewport.getViewport(),
                            vec);
                    if (reuseVec) this.pos.set(i, vec);
                    else this.pos.add(vec);
                    i++;
                }
            }
            while (i < this.pos.size()) this.pos.remove(i);
        }
        screenToOpenGLPos(mouseX, mouseY, width, height, 1, this.openGLMousePos);
        float d = openGLMousePos.z;

        this.openGLMousePos.z = 0;
        Vector3f worldPos = screenToWorldPos(m, this.openGLMousePos);
        this.openGLMousePos.z = 1;
        Vector3f target = screenToWorldPos(m, this.openGLMousePos);
        this.openGLMousePos.z = d;

        Vec3 from = new Vec3(worldPos);
        Vec3 to = new Vec3(target);

        SchemaGeometry geometry = this.geometry;
        AABB bounds = geometry != null ? geometry.bounds : null;
        if (bounds != null) {
            bounds = bounds.inflate(1);
            Optional<Vec3> entry = bounds.contains(from) ? Optional.of(from) : bounds.clip(from, to);
            Optional<Vec3> exit = bounds.contains(to) ? Optional.of(to) : bounds.clip(to, from);
            if (entry.isEmpty() || exit.isEmpty()) {
                Vec3 dir = to.subtract(from);
                return BlockHitResult.miss(to, Direction.getApproximateNearest(dir.x, dir.y, dir.z), BlockPos.containing(to));
            }
            from = entry.get();
            to = exit.get();
        }

        ClipContext context = new ClipContext(from, to,
                ClipContext.Block.OUTLINE,
                ClipContext.Fluid.ANY, CollisionContext.empty());
        return this.renderLevel.clip(context);
    }

    /**
     * Maps a position in the drawn area to the viewport, at depth 0. The schema is drawn into its own texture, so
     * the depth under the mouse cannot be read back.
     */
    public Vector3f screenToOpenGLPos(int x, int y, int width, int height, Vector3f dest) {
        return screenToOpenGLPos(x, y, width, height, 0, dest);
    }

    public Vector3f screenToOpenGLPos(int x, int y, int width, int height, float depth, Vector3f dest) {
        this.viewport.rescaleToViewport(x, y, width, height, dest);
        dest.z = depth;
        return dest;
    }

    public Vector3f screenToWorldPos(int x, int y, int screenWidth, int screenHeight) {
        return screenToWorldPos(projection(), screenToOpenGLPos(x, y, screenWidth, screenHeight, new Vector3f()),
                new Vector3f());
    }

    private Vector3f screenToWorldPos(Matrix4f projection, Vector3f openGLPos) {
        return screenToWorldPos(projection, openGLPos, new Vector3f());
    }

    private Vector3f screenToWorldPos(Matrix4f projection, Vector3f openGLPos, Vector3f dest) {
        return projection.unproject(openGLPos, this.viewport.getViewport(), dest);
    }

    @ApiStatus.OverrideOnly
    protected void onSetupCamera() {}

    /**
     * Called when the schema's geometry was rebuilt.
     */
    @ApiStatus.OverrideOnly
    protected void onRendered() {}

    /**
     * Called while the schema is drawn, when the mouse is over a block.
     *
     * @param poseStack    a pose stack in the schema's world space
     * @param bufferSource the buffers to draw into; they are drawn after this returns
     */
    @ApiStatus.OverrideOnly
    protected void onSuccessfulRayTrace(PoseStack poseStack, MultiBufferSource bufferSource,
                                        @NotNull BlockHitResult result) {}

    @ApiStatus.OverrideOnly
    protected void onRayTraceFailed() {}

    public boolean doRayTrace() {
        return false;
    }

    public int getClearColor() {
        return Color.withAlpha(Color.WHITE.main, 0.5f);
    }

    public boolean isIsometric() {
        return false;
    }

    public boolean isBEREnabled() {
        return true;
    }

    /**
     * Sets a render filter for the block to be rendered. This also causes the world to rerender.
     * This method or {@link #notifyRecompile()} needs to be called everytime the render filter changes.
     */
    public void updateRenderFilter(RenderFilter renderFilter) {
        notifyRecompile();
        this.renderFilter = renderFilter != null ? renderFilter : RenderFilter.ALL;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof BaseSchemaRenderer that)) return false;

        return this.schema.equals(that.schema) && this.renderLevel.equals(that.renderLevel) &&
                this.camera.equals(that.camera) &&
                Objects.equals(this.viewport, that.viewport) && Objects.equals(this.renderFilter, that.renderFilter);
    }

    @Override
    public int hashCode() {
        int result = this.schema.hashCode();
        result = 31 * result + this.renderLevel.hashCode();
        result = 31 * result + this.camera.hashCode();
        result = 31 * result + this.viewport.hashCode();
        result = 31 * result + Objects.hashCode(this.renderFilter);
        return result;
    }

    /**
     * The tessellated block models of a schema, the positions of its fluids and its block entities.
     */
    protected static final class SchemaGeometry {

        private final List<SchemaQuad> quads = new ArrayList<>();
        private final List<BlockPos> fluids = new ArrayList<>();
        private final List<BlockEntity> blockEntities = new ArrayList<>();
        private @Nullable AABB bounds;
        private final QuadInstance quadInstance = new QuadInstance();

        static SchemaGeometry build(RenderLevel level, ISchema schema, RenderFilter renderFilter) {
            SchemaGeometry geometry = new SchemaGeometry();
            Minecraft mc = Minecraft.getInstance();
            var models = mc.getModelManager().getBlockStateModelSet();
            ModelBlockRenderer blockRenderer = new ModelBlockRenderer(mc.options.ambientOcclusion().get(), true,
                    mc.getBlockColors());

            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
            for (var blockEntry : schema) {
                BlockPos pos = blockEntry.getKey();
                BlockState blockState = blockEntry.getValue();
                if (!renderFilter.shouldRender(pos, blockState)) continue;

                if (!blockState.isAir()) {
                    minX = Math.min(minX, pos.getX());
                    minY = Math.min(minY, pos.getY());
                    minZ = Math.min(minZ, pos.getZ());
                    maxX = Math.max(maxX, pos.getX());
                    maxY = Math.max(maxY, pos.getY());
                    maxZ = Math.max(maxZ, pos.getZ());
                }
                if (blockState.hasBlockEntity()) {
                    BlockEntity blockEntity = level.getBlockEntity(pos);
                    if (blockEntity != null) {
                        geometry.blockEntities.add(blockEntity);
                    }
                }
                if (!blockState.getFluidState().isEmpty()) {
                    geometry.fluids.add(pos.immutable());
                }
                if (blockState.getRenderShape() != RenderShape.INVISIBLE) {
                    BlockStateModel model = models.get(blockState);
                    BlockPos immutablePos = pos.immutable();
                    blockRenderer.tesselateBlock((x, y, z, quad, instance) -> geometry.quads
                            .add(SchemaQuad.of(x, y, z, quad, instance)),
                            pos.getX(), pos.getY(), pos.getZ(), level, immutablePos, blockState, model,
                            blockState.getSeed(immutablePos));
                }
            }
            if (minX <= maxX) {
                geometry.bounds = new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
            }
            return geometry;
        }

        static RenderType renderType(ChunkSectionLayer layer) {
            return switch (layer) {
                case SOLID -> RenderTypes.solidMovingBlock();
                case CUTOUT -> RenderTypes.cutoutMovingBlock();
                case TRANSLUCENT -> RenderTypes.translucentMovingBlock();
            };
        }

        void renderBlocks(PoseStack poseStack, MultiBufferSource bufferSource, boolean translucent) {
            for (SchemaQuad quad : this.quads) {
                ChunkSectionLayer layer = quad.quad.materialInfo().layer();
                if ((layer == ChunkSectionLayer.TRANSLUCENT) != translucent) continue;
                poseStack.pushPose();
                poseStack.translate(quad.x, quad.y, quad.z);
                quad.applyTo(this.quadInstance);
                bufferSource.getBuffer(renderType(layer)).putBakedQuad(poseStack.last(), quad.quad,
                        this.quadInstance);
                poseStack.popPose();
            }
        }
    }

    /**
     * A tessellated quad: its offset, its colors (tint and ambient occlusion) and its overlay. The schema is fully
     * lit, so its light is not kept.
     */
    private record SchemaQuad(float x, float y, float z, BakedQuad quad, int color0, int color1, int color2,
                              int color3, int overlay) {

        static SchemaQuad of(float x, float y, float z, BakedQuad quad, QuadInstance instance) {
            return new SchemaQuad(x, y, z, quad, instance.getColor(0), instance.getColor(1), instance.getColor(2),
                    instance.getColor(3), instance.overlayCoords());
        }

        void applyTo(QuadInstance instance) {
            instance.setColor(0, this.color0);
            instance.setColor(1, this.color1);
            instance.setColor(2, this.color2);
            instance.setColor(3, this.color3);
            instance.setLightCoords(LightCoordsUtil.FULL_BRIGHT);
            instance.setOverlayCoords(this.overlay);
        }
    }
}
