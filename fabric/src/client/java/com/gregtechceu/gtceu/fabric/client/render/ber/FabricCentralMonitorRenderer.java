package com.gregtechceu.gtceu.fabric.client.render.ber;

import com.gregtechceu.gtceu.fabric.render.ber.CentralMonitorProjection;
import com.gregtechceu.gtceu.fabric.render.ber.CentralMonitorProjection.Group;
import com.gregtechceu.gtceu.fabric.render.ber.CentralMonitorProjection.Text;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/** Fabric adaptation of main's CentralMonitorRender, MonitorTextRenderer and MonitorImageRenderer. */
public final class FabricCentralMonitorRenderer<T extends BlockEntity & CentralMonitorProjection.Provider>
        implements BlockEntityRenderer<T> {

    private static final float SCREEN_OFFSET_Z = 0.01f;
    private static final float TEXT_SCALE = 1 / 144f;
    private final Font font;
    private final Predicate<? super T> membership;
    private final Map<T, Long> lastDraw = new WeakHashMap<>();

    public FabricCentralMonitorRenderer(BlockEntityRendererProvider.Context context) {
        this(context, ignored -> true);
    }

    /** Membership must be stable and safe to read from a chunk worker when a type is shared. */
    public FabricCentralMonitorRenderer(BlockEntityRendererProvider.Context context, Predicate<? super T> membership) {
        font = context.getFont();
        this.membership = membership;
    }

    @Override
    public boolean shouldRenderOffScreen(T be) {
        return membership.test(be);
    }

    @Override
    public boolean shouldRender(T be, Vec3 cameraPosition) {
        if (!membership.test(be)) return false;
        CentralMonitorProjection state = be.centralMonitorProjection();
        return state.formed() && GTBlockEntityRenderers.visible(state.renderBounds(be.getBlockPos()));
    }

    public AABB getRenderBoundingBox(T be) {
        return be.centralMonitorProjection().renderBounds(be.getBlockPos());
    }

    @Override
    public void render(T be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!membership.test(be)) return;
        CentralMonitorProjection state = be.centralMonitorProjection();
        if (!state.displaysContent() || !GTBlockEntityRenderers.firstDraw(be, lastDraw)) return;

        pose.pushPose();
        try {
            applyScreenTransform(pose, state);
            for (Group group : state.groups()) {
                if (group.relativeCells().isEmpty()) continue;
                for (var module : group.modules()) {
                    pose.pushPose();
                    try {
                        if (module instanceof Text text) {
                            drawText(text, group, pose, buffers);
                        } else if (module instanceof CentralMonitorProjection.Image image) {
                            BlockPos start = group.relativeCells().getFirst();
                            BlockPos end = group.relativeCells().getLast();
                            pose.translate(start.getX(), start.getY(), start.getZ());
                            drawImage(image.texture(), end.getX() - start.getX() + 1,
                                    end.getY() - start.getY() + 1, pose, buffers);
                        }
                    } finally {
                        pose.popPose();
                    }
                }
            }
        } finally {
            pose.popPose();
        }
    }

    private static void applyScreenTransform(PoseStack pose, CentralMonitorProjection state) {
        Direction face = state.front();
        pose.translate(0.5f + face.getStepX() * 0.5f, 0.5f + face.getStepY() * 0.5f,
                0.5f + face.getStepZ() * 0.5f);
        // Main uses rotateToFace(front, NORTH), which also reverses the DOWN face's spin.
        if (face.getAxis().isVertical()) {
            pose.scale(1, -1, 1);
            pose.mulPose(Axis.XP.rotationDegrees(face == Direction.UP ? 90 : -90));
            if (face == Direction.DOWN) pose.mulPose(Axis.ZP.rotationDegrees(180));
        } else {
            pose.scale(-1, -1, -1);
            pose.mulPose(Axis.YP.rotationDegrees(switch (face) {
                case WEST -> 90;
                case EAST -> -90;
                case SOUTH -> 180;
                default -> 0;
            }));
        }
        pose.translate(-state.rightDist() - 0.5f, -state.upDist() - 0.5f, SCREEN_OFFSET_Z);
    }

    private void drawText(Text text, Group group, PoseStack pose, MultiBufferSource buffers) {
        List<Row> rows = rows(group.relativeCells());
        BlockPos origin = rows.getFirst().start();
        pose.translate(origin.getX(), origin.getY(), origin.getZ());

        int layer = 0;
        for (var graphic : text.graphics()) {
            if (!graphic.fits(group, origin)) continue;
            pose.pushPose();
            try {
                pose.translate(graphic.x(), graphic.y(), layer * 0.001f);
                drawImage(graphic.texture(), graphic.x2() - graphic.x(), graphic.y2() - graphic.y(), pose, buffers);
            } finally {
                pose.popPose();
            }
            layer++;
        }

        float scale = (float) text.scale();
        float textScale = TEXT_SCALE * scale;
        pose.translate(0, 0, layer * 0.001f);
        pose.scale(textScale, textScale, textScale);
        int rowIndex = 0;
        float y = 9;
        for (var component : text.lines()) {
            // As on main, one input component is wrapped to the width of the row where it starts.
            var lines = font.split(component, Math.max(1, Math.round(rows.get(rowIndex).columns() * 135 / scale)));
            for (FormattedCharSequence line : lines) {
                if (y >= 144) {
                    if (++rowIndex >= rows.size()) return;
                    BlockPos next = rows.get(rowIndex).start();
                    pose.translate((next.getX() - origin.getX()) / textScale,
                            (next.getY() - origin.getY()) / textScale, (next.getZ() - origin.getZ()) / textScale);
                    origin = next;
                    y -= 144;
                }
                font.drawInBatch(line, 9, y, 0xFFFFFF, false, pose.last().pose(), buffers,
                        Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
                y += font.lineHeight * scale;
            }
            if (lines.isEmpty()) y += font.lineHeight * scale;
        }
    }

    private static List<Row> rows(List<BlockPos> cells) {
        List<Row> rows = new ArrayList<>();
        BlockPos first = cells.getFirst();
        int columns = 0;
        for (BlockPos cell : cells) {
            if (cell.getY() != first.getY()) {
                rows.add(new Row(first, columns));
                first = cell;
                columns = 0;
            }
            columns++;
        }
        rows.add(new Row(first, columns));
        return rows;
    }

    private static void drawImage(ResourceLocation texture, float width, float height,
                                  PoseStack pose, MultiBufferSource buffers) {
        var vertices = buffers.getBuffer(RenderType.text(texture));
        var matrix = pose.last().pose();
        vertices.addVertex(matrix, 0, height, 0).setColor(-1).setUv(0, 1).setLight(LightTexture.FULL_BRIGHT);
        vertices.addVertex(matrix, width, height, 0).setColor(-1).setUv(1, 1).setLight(LightTexture.FULL_BRIGHT);
        vertices.addVertex(matrix, width, 0, 0).setColor(-1).setUv(1, 0).setLight(LightTexture.FULL_BRIGHT);
        vertices.addVertex(matrix, 0, 0, 0).setColor(-1).setUv(0, 0).setLight(LightTexture.FULL_BRIGHT);
    }

    private record Row(BlockPos start, int columns) {}
}
