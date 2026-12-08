package com.gregtechceu.gtceu.fabric.client.render.ber;

import com.gregtechceu.gtceu.fabric.render.ber.FusionRingProjection;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.joml.Matrix4f;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/** Fabric adaptation of main's FusionRingRender and RenderBufferHelper.renderRing, without bloom. */
public final class FabricFusionRingRenderer<T extends BlockEntity & FusionRingProjection.Provider>
        implements BlockEntityRenderer<T> {

    private static final RenderType LIGHT_RING = new OrdinaryRingLayer();
    private static final float RADIUS = 6;
    private static final float TUBE_RADIUS = 0.2f;
    private static final int SIDES = 10;
    private static final int SEGMENTS = 20;

    // One vanilla renderer per BE type. Retain each loaded reactor's own fade state without retaining removed BEs.
    private final Map<T, Fade> fades = new WeakHashMap<>();
    private final Map<T, Long> lastDraw = new WeakHashMap<>();
    private final Predicate<? super T> membership;

    public FabricFusionRingRenderer(BlockEntityRendererProvider.Context context) {
        this(context, ignored -> true);
    }

    /** Membership must be stable and safe to read from a chunk worker when a type is shared. */
    public FabricFusionRingRenderer(BlockEntityRendererProvider.Context context, Predicate<? super T> membership) {
        this.membership = membership;
    }

    @Override
    public int getViewDistance() {
        return FusionRingProjection.VIEW_DISTANCE;
    }

    @Override
    public boolean shouldRenderOffScreen(T be) {
        // Vanilla records this at section compile time. The effect may start without a chunk rebuild.
        return membership.test(be);
    }

    @Override
    public boolean shouldRender(T be, Vec3 cameraPosition) {
        return membership.test(be) && (be.fusionRingProjection().working() || fades.containsKey(be)) &&
                BlockEntityRenderer.super.shouldRender(be, cameraPosition) &&
                GTBlockEntityRenderers.visible(getRenderBoundingBox(be));
    }

    public AABB getRenderBoundingBox(T be) {
        return FusionRingProjection.renderBounds(be.getBlockPos());
    }

    @Override
    public void render(T be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!membership.test(be)) return;
        FusionRingProjection state = be.fusionRingProjection();
        Fade fade = fades.get(be);
        if ((!state.working() && fade == null) || !GTBlockEntityRenderers.firstDraw(be, lastDraw)) return;
        float alpha = 1;
        if (state.working()) {
            if (fade == null) {
                fade = new Fade();
                fades.put(be, fade);
            }
            fade.lastColor = state.argb();
            fade.remaining = FusionRingProjection.FADEOUT;
        } else if (fade != null) {
            alpha = fade.remaining / FusionRingProjection.FADEOUT;
            // Deliberately follows main's per-visible-draw decrement, not a server timer. No bloom draw advances it.
            fade.remaining -= Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
            if (fade.remaining <= 0) fades.remove(be);
        } else {
            return;
        }

        float whiteness = state.whiteness(partialTick);
        int color = fade.lastColor;
        float red = Mth.lerp(whiteness, FastColor.ARGB32.red(color), 255) / 255f;
        float green = Mth.lerp(whiteness, FastColor.ARGB32.green(color), 255) / 255f;
        float blue = Mth.lerp(whiteness, FastColor.ARGB32.blue(color), 255) / 255f;
        emitTorus(pose.last().pose(), buffers.getBuffer(LIGHT_RING), state, red, green, blue, alpha);
    }

    private static void emitTorus(Matrix4f pose, VertexConsumer out, FusionRingProjection state,
                                  float red, float green, float blue, float alpha) {
        Vec3 center = state.ringCenter();
        float sideDelta = (float) (2 * Math.PI / SIDES);
        float ringDelta = (float) (2 * Math.PI / SEGMENTS);
        float theta = 0;
        float sinTheta = 0;
        float cosTheta = 1;
        for (int segment = 0; segment < SEGMENTS; segment++) {
            float nextTheta = theta + ringDelta;
            float nextSin = Mth.sin(nextTheta);
            float nextCos = Mth.cos(nextTheta);
            float phi = 0;
            for (int side = 0; side <= SIDES; side++) {
                phi += sideDelta;
                float tubeHeight = TUBE_RADIUS * Mth.sin(phi);
                float radiusAtPhi = RADIUS + TUBE_RADIUS * Mth.cos(phi);
                vertex(pose, out, state.upAxis(), center, sinTheta * radiusAtPhi, cosTheta * radiusAtPhi, tubeHeight)
                        .setColor(red, green, blue, alpha);
                vertex(pose, out, state.upAxis(), center, nextSin * radiusAtPhi, nextCos * radiusAtPhi, tubeHeight)
                        .setColor(red, green, blue, alpha);
            }
            theta = nextTheta;
            sinTheta = nextSin;
            cosTheta = nextCos;
        }
    }

    private static VertexConsumer vertex(Matrix4f pose, VertexConsumer out, Direction.Axis axis, Vec3 center,
                                         float sin, float cos, float height) {
        float x = (float) center.x;
        float y = (float) center.y;
        float z = (float) center.z;
        return switch (axis) {
            case X -> out.addVertex(pose, x + height, y + sin, z + cos);
            case Y -> out.addVertex(pose, x + sin, y + height, z + cos);
            case Z -> out.addVertex(pose, x + cos, y + sin, z + height);
        };
    }

    private static final class Fade {

        private int lastColor;
        private float remaining;
    }

    private static final class OrdinaryRingLayer extends RenderType {

        private OrdinaryRingLayer() {
            super("gtceu_fusion_ring", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLE_STRIP,
                    SMALL_BUFFER_SIZE, false, false, OrdinaryRingLayer::setup, OrdinaryRingLayer::clear);
        }

        private static void setup() {
            POSITION_COLOR_SHADER.setupRenderState();
            TRANSLUCENT_TRANSPARENCY.setupRenderState();
            NO_CULL.setupRenderState();
            LEQUAL_DEPTH_TEST.setupRenderState();
        }

        private static void clear() {
            LEQUAL_DEPTH_TEST.clearRenderState();
            NO_CULL.clearRenderState();
            TRANSLUCENT_TRANSPARENCY.clearRenderState();
            POSITION_COLOR_SHADER.clearRenderState();
        }
    }
}
