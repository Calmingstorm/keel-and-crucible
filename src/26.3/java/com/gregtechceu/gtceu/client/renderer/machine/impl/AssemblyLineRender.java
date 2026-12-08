package com.gregtechceu.gtceu.client.renderer.machine.impl;

import com.gregtechceu.gtceu.common.block.AssemblyLineBlock;
import com.gregtechceu.gtceu.common.blockentity.AssemblyLineBlockEntity;
import com.gregtechceu.gtceu.port.NeoForgePort;
import com.gregtechceu.gtceu.port.assemblyline.AssemblyLineLayout;
import com.gregtechceu.gtceu.port.assemblyline.AssemblyLineRegistration;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.jspecify.annotations.Nullable;

/** Port of the progressive paired laser columns, using vanilla's additive, depth-tested pass. */
@EventBusSubscriber(modid = NeoForgePort.MOD_ID, value = Dist.CLIENT)
public final class AssemblyLineRender implements BlockEntityRenderer<AssemblyLineBlockEntity, AssemblyLineRender.State> {

    private static final int LASER_RGB = 0x1FA1FC;

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(AssemblyLineRegistration.CONTROLLER_ENTITY.get(), context -> new AssemblyLineRender());
    }

    public record LaserFrame(Direction front, float progress) {}

    public static final class State extends BlockEntityRenderState {

        private @Nullable LaserFrame laserFrame;

        public @Nullable LaserFrame laserFrame() {
            return laserFrame;
        }
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(AssemblyLineBlockEntity entity, State state, float partialTick,
                                   Vec3 cameraPosition, ModelFeatureRenderer.@Nullable CrumblingOverlay breaking) {
        BlockEntityRenderer.super.extractRenderState(entity, state, partialTick, cameraPosition, breaking);
        float progress = entity.renderProgress(partialTick);
        state.laserFrame = progress > 0 ? new LaserFrame(entity.getBlockState().getValue(AssemblyLineBlock.FACING), progress) : null;
    }

    @Override
    public boolean shouldRenderOffScreen() {
        // Discover the renderer even when the controller section is absent from the visible set.
        // NeoForge still tests the expanded AABB against the current frustum in the global path.
        return true;
    }

    @Override
    public AABB getRenderBoundingBox(AssemblyLineBlockEntity entity) {
        return AssemblyLineLayout.bounds(entity.getBlockPos(), entity.getBlockState().getValue(AssemblyLineBlock.FACING));
    }

    @Override
    public boolean shouldRender(AssemblyLineBlockEntity entity, Vec3 cameraPosition) {
        return !entity.isRemoved() && entity.isAnimating() &&
                getRenderBoundingBox(entity).distanceToSqr(cameraPosition) < (double) getViewDistance() * getViewDistance();
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        LaserFrame frame = state.laserFrame();
        if (frame != null) {
            // The deferred draw captures only the immutable values extracted for this frame.
            collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vertices) -> draw(frame, pose, vertices));
        }
    }

    private static void draw(LaserFrame frame, PoseStack.Pose pose, VertexConsumer vertices) {
        Direction back = frame.front().getOpposite();
        Direction right = AssemblyLineLayout.right(frame.front());
        for (int pair = 0; pair < AssemblyLineLayout.PAIRS && pair < frame.progress(); pair++) {
            int alpha = (int) (Math.min(1.0f, frame.progress() - pair) * 255.0f);
            if (alpha == 0) break;
            int color = alpha << 24 | LASER_RGB;
            float x = 0.5f + pair * right.getStepX();
            float z = 0.5f + pair * right.getStepZ();
            column(pose, vertices, x, z, color);
            column(pose, vertices, x + AssemblyLineLayout.ROW_OFFSET * back.getStepX(),
                    z + AssemblyLineLayout.ROW_OFFSET * back.getStepZ(), color);
        }
    }

    private static void column(PoseStack.Pose pose, VertexConsumer vertices, float x, float z, int color) {
        // Same narrow diamond-section column as the old RenderBufferHelper.renderLine path.
        float radius = AssemblyLineLayout.BEAM_RADIUS;
        float low = AssemblyLineLayout.BEAM_BOTTOM, high = AssemblyLineLayout.BEAM_TOP;
        wall(pose, vertices, x + radius, z, x, z - radius, low, high, color);
        wall(pose, vertices, x, z - radius, x - radius, z, low, high, color);
        wall(pose, vertices, x - radius, z, x, z + radius, low, high, color);
        wall(pose, vertices, x, z + radius, x + radius, z, low, high, color);
        vertex(pose, vertices, x + radius, high, z, color);
        vertex(pose, vertices, x, high, z - radius, color);
        vertex(pose, vertices, x - radius, high, z, color);
        vertex(pose, vertices, x, high, z + radius, color);
        vertex(pose, vertices, x + radius, low, z, color);
        vertex(pose, vertices, x, low, z + radius, color);
        vertex(pose, vertices, x - radius, low, z, color);
        vertex(pose, vertices, x, low, z - radius, color);
    }

    private static void wall(PoseStack.Pose pose, VertexConsumer vertices, float x0, float z0, float x1, float z1,
                             float low, float high, int color) {
        vertex(pose, vertices, x0, low, z0, color);
        vertex(pose, vertices, x1, low, z1, color);
        vertex(pose, vertices, x1, high, z1, color);
        vertex(pose, vertices, x0, high, z0, color);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer vertices, float x, float y, float z, int color) {
        vertices.addVertex(pose, x, y, z).setColor(color);
    }
}
