package com.gregtechceu.gtceu.fabric.client.render.ber;

import com.gregtechceu.gtceu.fabric.render.ber.ComputerMonitorText;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/** Main's fullbright Computer Monitor cover text; compose with the host machine's other effects. */
public final class ComputerMonitorCoverRenderer<T extends BlockEntity> implements BlockEntityRenderer<T> {

    private final Font font;
    private final Function<? super T, List<ComputerMonitorText>> covers;

    public ComputerMonitorCoverRenderer(BlockEntityRendererProvider.Context context,
                                        Function<? super T, List<ComputerMonitorText>> covers) {
        font = context.getFont();
        this.covers = Objects.requireNonNull(covers);
    }

    @Override
    public boolean shouldRender(T entity, Vec3 camera) {
        return !covers.apply(entity).isEmpty() && BlockEntityRenderer.super.shouldRender(entity, camera)
                && GTBlockEntityRenderers.visible(GTBlockEntityRenderers.localBounds(entity.getBlockPos()));
    }

    @Override
    public void render(T entity, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        for (ComputerMonitorText cover : covers.apply(entity)) {
            pose.pushPose();
            try {
                Direction face = cover.face();
                pose.translate(.5 + face.getStepX() * .5, .5 + face.getStepY() * .5, .5 + face.getStepZ() * .5);
                if (face.getAxis().isVertical()) {
                    pose.scale(1, -1, 1);
                    pose.mulPose(new Quaternionf().rotateX(face == Direction.UP ? Mth.HALF_PI : -Mth.HALF_PI)
                            .rotateZ(face == Direction.DOWN ? Mth.PI : 0));
                } else {
                    pose.scale(-1, -1, -1);
                    pose.mulPose(new Quaternionf().rotateY(Mth.HALF_PI * switch (face) {
                        case WEST -> 1;
                        case EAST -> -1;
                        case SOUTH -> 2;
                        default -> 0;
                    }));
                }
                pose.translate(-5f / 16, -5f / 16, .01f);
                pose.scale(1f / 144, 1f / 144, 1f / 144);
                draw(cover, pose, buffers);
            } finally {
                pose.popPose();
            }
        }
    }

    private void draw(ComputerMonitorText cover, PoseStack pose, MultiBufferSource buffers) {
        int y = 0;
        for (var line : cover.lines()) {
            var wrapped = font.split(line, 90);
            for (var part : wrapped) {
                if (y >= 90) return;
                font.drawInBatch(part, 0, y, 0xff72e500, false, pose.last().pose(), buffers,
                        Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                y += font.lineHeight;
            }
            if (wrapped.isEmpty()) y += font.lineHeight;
        }
    }
}
