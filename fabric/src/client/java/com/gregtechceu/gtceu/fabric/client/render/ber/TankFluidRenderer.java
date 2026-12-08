package com.gregtechceu.gtceu.fabric.client.render.ber;

import com.gregtechceu.gtceu.fabric.render.ber.TankRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import org.jetbrains.annotations.Nullable;

/** Native quantum/creative/super tank two-face display, using the Fabric variant's current still sprite. */
public final class TankFluidRenderer {

    private TankFluidRenderer() {}

    public static void render(TankRenderState state, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos,
                              PoseStack pose, MultiBufferSource buffers) {
        var fluid = state.displayedFluid();
        if (fluid.isBlank()) return;
        pose.pushPose();
        try {
            StorageReadout.rotate(pose, state.front(), state.up());
            TextureAtlasSprite sprite = FluidVariantRendering.getSprite(fluid);
            if (sprite != null) {
                int color = FluidVariantRendering.getColor(fluid, level, pos) | 0xff000000;
                VertexConsumer vertices = buffers.getBuffer(Sheets.translucentCullBlockSheet());
                var window = state.window();
                face(vertices, pose.last(), sprite, color, state.front(), window);
                if (window.surface() != state.front()) face(vertices, pose.last(), sprite, color, window.surface(), window);
            }
            StorageReadout.draw(pose, buffers, state.front(), state.displayedAmount(), state.creative());
        } finally {
            pose.popPose();
        }
    }

    private static void face(VertexConsumer out, PoseStack.Pose pose, TextureAtlasSprite s, int color,
                             Direction face, TankRenderState.Window window) {
        float x = TankRenderState.MIN, X = TankRenderState.MAX;
        float y = window.minY(), Y = window.maxY(), z = window.minZ(), Z = window.maxZ();
        float u = s.getU0(), U = s.getU1(), v = s.getV0(), V = s.getV1();
        switch (face) {
            case UP -> quad(out, pose, color, face, u, U, v, V, x,Y,z, x,Y,Z, X,Y,Z, X,Y,z);
            case DOWN -> quad(out, pose, color, face, u, U, v, V, x,y,z, X,y,z, X,y,Z, x,y,Z);
            case NORTH -> quad(out, pose, color, face, u, U, v, V, x,y,z, x,Y,z, X,Y,z, X,y,z);
            case SOUTH -> quad(out, pose, color, face, u, U, v, V, x,y,Z, X,y,Z, X,Y,Z, x,Y,Z);
            case WEST -> quad(out, pose, color, face, u, U, v, V, x,y,z, x,y,Z, x,Y,Z, x,Y,z);
            case EAST -> quad(out, pose, color, face, u, U, v, V, X,y,z, X,Y,z, X,Y,Z, X,y,Z);
        }
    }

    private static void quad(VertexConsumer out, PoseStack.Pose pose, int color, Direction face,
                             float u, float U, float v, float V,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3) {
        vertex(out, pose, color, face, x0, y0, z0, u, V);
        vertex(out, pose, color, face, x1, y1, z1, U, V);
        vertex(out, pose, color, face, x2, y2, z2, U, v);
        vertex(out, pose, color, face, x3, y3, z3, u, v);
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, int color, Direction face,
                               float x, float y, float z, float u, float v) {
        out.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, face.getStepX(), face.getStepY(), face.getStepZ());
    }
}
