package com.gregtechceu.gtceu.fabric.client.render.ber;

import com.gregtechceu.gtceu.fabric.render.ber.FluidAreaRenderState;

import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;

/** Fabric adaptation of GT's FluidAreaRender and FluidBlockRenderer plane path; not a tank fill renderer. */
public final class FluidAreaBlockEntityRenderer<T extends BlockEntity> implements BlockEntityRenderer<T> {

    // Main's quad convention. Each row is four successive XYZ tuples in UV/winding order.
    private static final int[] UP = { 0, 1, 1, 1, 1, 1, 1, 1, 0, 0, 1, 0 };
    private static final int[] DOWN = { 1, 0, 1, 0, 0, 1, 0, 0, 0, 1, 0, 0 };
    private static final int[] SOUTH = { 1, 1, 0, 1, 0, 0, 0, 0, 0, 0, 1, 0 };
    private static final int[] NORTH = { 0, 1, 1, 0, 0, 1, 1, 0, 1, 1, 1, 1 };
    private static final int[] EAST = { 0, 1, 0, 0, 0, 0, 0, 0, 1, 0, 1, 1 };
    private static final int[] WEST = { 1, 1, 1, 1, 0, 1, 1, 0, 0, 1, 1, 0 };

    private final Function<? super T, FluidAreaRenderState> stateOf;
    private final BooleanSupplier renderFluids;
    private final Predicate<? super T> globalEligible;
    private final Map<T, Long> lastFrame = new WeakHashMap<>(); // Render thread only.

    public FluidAreaBlockEntityRenderer(Function<? super T, FluidAreaRenderState> stateOf,
                                        BooleanSupplier renderFluids) {
        this(stateOf, renderFluids, controller -> true);
    }

    /** Eligibility must be stable for the block, independent of active, formed and fluid state. */
    public FluidAreaBlockEntityRenderer(Function<? super T, FluidAreaRenderState> stateOf,
                                        BooleanSupplier renderFluids, Predicate<? super T> globalEligible) {
        this.stateOf = Objects.requireNonNull(stateOf);
        this.renderFluids = Objects.requireNonNull(renderFluids);
        this.globalEligible = Objects.requireNonNull(globalEligible);
    }

    @Override
    public int getViewDistance() {
        return FluidAreaRenderState.VIEW_DISTANCE;
    }

    @Override
    public boolean shouldRenderOffScreen(T controller) {
        // Keep global membership across state transitions; vanilla updates it on chunk mesh rebuild, not BER sync.
        return globalEligible.test(controller);
    }

    public Optional<AABB> worldBounds(T controller) {
        var state = visibleState(controller);
        return state == null ? Optional.empty() : state.worldBounds(controller.getBlockPos());
    }

    @Override
    public boolean shouldRender(T controller, Vec3 cameraPos) {
        return BlockEntityRenderer.super.shouldRender(controller, cameraPos) &&
                worldBounds(controller).filter(GTBlockEntityRenderers::visible).isPresent();
    }

    @Override
    public void render(T controller, float partialTick, PoseStack poses, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        var state = visibleState(controller);
        var level = controller.getLevel();
        if (state == null || level == null) return;
        var variant = state.fluid();
        // Resolve through the live atlas, not a cached sprite that survives a resource reload.
        var sprite = FluidVariantRendering.getSprite(variant);
        if (sprite == null || !GTBlockEntityRenderers.firstDraw(controller, lastFrame)) return;
        var fluidState = variant.getFluid().defaultFluidState();
        var fluidBlock = fluidState.createLegacyBlock();
        var layer = ItemBlockRenderTypes.getRenderLayer(fluidState);
        // Same entity-layer mapping as NeoForge RenderTypeHelper#getEntityRenderType(layer, false).
        var renderType = layer != RenderType.translucent() ? Sheets.cutoutBlockSheet() :
                Minecraft.useShaderTransparency() ? Sheets.translucentItemSheet() : Sheets.translucentCullBlockSheet();
        var consumer = buffers.getBuffer(renderType);
        int color = FluidVariantRendering.getColor(variant);
        var style = state.style();
        int forcedLight = LightTexture.pack(style.blockLight(), style.skyLight());
        var origin = controller.getBlockPos();

        for (Direction face : state.faces()) {
            var shift = style.translation(face);
            for (var offset : state.offsets()) {
                int light = style.overwriteLight() ? forcedLight :
                        LevelRenderer.getLightColor(level, fluidBlock, origin.offset(offset));
                poses.pushPose();
                poses.translate(offset.getX() + shift.x, offset.getY() + shift.y, offset.getZ() + shift.z);
                emitPlane(poses.last(), consumer, face, sprite, color, packedOverlay, light);
                poses.popPose();
            }
        }
    }

    private @Nullable FluidAreaRenderState visibleState(T controller) {
        if (!renderFluids.getAsBoolean()) return null;
        var state = stateOf.apply(controller);
        return state != null && state.visible() ? state : null;
    }

    // Main's winding, UVs and positive-axis shading normals. The horizontal facing was already reversed above.
    private static void emitPlane(PoseStack.Pose pose, VertexConsumer consumer, Direction face,
                                  TextureAtlasSprite sprite, int color, int overlay, int light) {
        float u0 = sprite.getU0(), u1 = sprite.getU1(), v0 = sprite.getV0(), v1 = sprite.getV1();
        int normalX = face.getAxis() == Direction.Axis.X ? 1 : 0;
        int normalY = face.getAxis() == Direction.Axis.Y ? 1 : 0;
        int normalZ = face.getAxis() == Direction.Axis.Z ? 1 : 0;
        int[] vertices = switch (face) {
            case UP -> UP;
            case DOWN -> DOWN;
            case SOUTH -> SOUTH;
            case NORTH -> NORTH;
            case EAST -> EAST;
            case WEST -> WEST;
        };
        for (int i = 0; i < 4; i++) {
            int base = i * 3;
            consumer.addVertex(pose, vertices[base], vertices[base + 1], vertices[base + 2])
                    .setColor(color)
                    .setUv(i < 2 ? u0 : u1, i == 0 || i == 3 ? v1 : v0)
                    .setOverlay(overlay)
                    .setLight(light)
                    .setNormal(pose, normalX, normalY, normalZ);
        }
    }
}
