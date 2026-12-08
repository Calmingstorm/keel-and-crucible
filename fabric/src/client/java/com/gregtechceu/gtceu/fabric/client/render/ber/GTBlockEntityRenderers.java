package com.gregtechceu.gtceu.fabric.client.render.ber;

import com.gregtechceu.gtceu.fabric.render.ber.MachineDetailSnapshot;
import com.gregtechceu.gtceu.fabric.render.ber.TankRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/** Fabric BER registration helpers. The owner of a block entity type chooses its projections after registration. */
public final class GTBlockEntityRenderers {

    private static Frustum frameFrustum;
    private static long frameSerial;
    private static long frameId;
    private static boolean installed;

    private GTBlockEntityRenderers() {}

    /** 1.21.1 vanilla has no per-BER bounding box hook. Cull extended/global effects using the current world frustum. */
    public static void install() {
        if (installed) return;
        installed = true;
        WorldRenderEvents.START.register(context -> {
            frameFrustum = null;
            frameId = ++frameSerial;
        });
        WorldRenderEvents.AFTER_SETUP.register(context -> frameFrustum = context.frustum());
        WorldRenderEvents.END.register(context -> {
            frameFrustum = null;
            frameId = 0;
        });
    }

    public static boolean visible(AABB bounds) {
        return frameFrustum == null || frameFrustum.isVisible(bounds);
    }

    /** Vanilla 1.21.1 can dispatch a global BER from both the local and global lists on the same frame. */
    public static <T extends BlockEntity> boolean firstDraw(T entity, Map<T, Long> frames) {
        if (frameId == 0) return true;
        Long last = frames.put(entity, frameId);
        return last == null || last != frameId;
    }

    public static AABB localBounds(BlockPos pos) {
        return AABB.encapsulatingFullBlocks(pos.offset(-1, -1, -1), pos.offset(1, 1, 1));
    }

    public static <T extends BlockEntity> BlockEntityRendererProvider<T> tank(Function<? super T, TankRenderState> state) {
        return context -> new BlockEntityRenderer<>() {
            @Override public boolean shouldRender(T entity, Vec3 camera) {
                TankRenderState data = state.apply(entity);
                return data != null && !data.displayedFluid().isBlank()
                        && BlockEntityRenderer.super.shouldRender(entity, camera) && visible(localBounds(entity.getBlockPos()));
            }

            @Override public void render(T entity, float partialTick, PoseStack pose, MultiBufferSource buffers,
                                         int light, int overlay) {
                TankRenderState data = state.apply(entity);
                if (data != null) TankFluidRenderer.render(data, entity.getLevel(), entity.getBlockPos(), pose, buffers);
            }
        };
    }

    /** Install the native machine detail effect selected by this type's synchronized render projection. */
    public static <T extends BlockEntity> BlockEntityRendererProvider<T> machinery(
            Function<? super T, MachineDetailSnapshot> state, BooleanSupplier renderPlants) {
        return context -> new BlockEntityRenderer<>() {
            private final Map<T, Long> frames = new WeakHashMap<>();

            @Override public boolean shouldRenderOffScreen(T entity) {
                MachineDetailSnapshot data = state.apply(entity);
                return data != null && MachineDetailRenderers.shouldRenderOffScreen(data);
            }

            @Override public boolean shouldRender(T entity, Vec3 camera) {
                MachineDetailSnapshot data = state.apply(entity);
                return data != null && MachineDetailRenderers.shouldRender(data, entity.getBlockPos(), camera)
                        && visible(MachineDetailRenderers.bounds(data, entity.getBlockPos()));
            }

            @Override public void render(T entity, float partialTick, PoseStack pose, MultiBufferSource buffers,
                                         int light, int overlay) {
                MachineDetailSnapshot data = state.apply(entity);
                if (data != null && entity.getLevel() != null && firstDraw(entity, frames)) {
                    MachineDetailRenderers.render(data, entity.getLevel(), entity.getBlockPos(),
                            partialTick, pose, buffers, light, overlay, renderPlants.getAsBoolean());
                }
            }
        };
    }

    /** Compose a type's features without double-drawing a renderer rejected by its own cull predicate. */
    public static <T extends BlockEntity> BlockEntityRenderer<T> combine(List<BlockEntityRenderer<T>> renderers) {
        List<BlockEntityRenderer<T>> entries = List.copyOf(renderers);
        return new BlockEntityRenderer<>() {
            private final Map<T, Long> frames = new WeakHashMap<>();
            @Override public boolean shouldRenderOffScreen(T entity) {
                for (var entry : entries) if (entry.shouldRenderOffScreen(entity)) return true;
                return false;
            }

            @Override public int getViewDistance() {
                int max = 0;
                for (var entry : entries) max = Math.max(max, entry.getViewDistance());
                return max;
            }

            @Override public boolean shouldRender(T entity, Vec3 camera) {
                for (var entry : entries) if (entry.shouldRender(entity, camera)) return true;
                return false;
            }

            @Override public void render(T entity, float partialTick, PoseStack pose, MultiBufferSource buffers,
                                         int light, int overlay) {
                if (!firstDraw(entity, frames)) return;
                Vec3 camera = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
                for (var entry : entries) {
                    if (entry.shouldRender(entity, camera)) entry.render(entity, partialTick, pose, buffers, light, overlay);
                }
            }
        };
    }
}
