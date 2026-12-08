package com.gregtechceu.gtceu.fabric.client.render.ber;

import com.gregtechceu.gtceu.fabric.render.ber.MachineDetailSnapshot;
import com.gregtechceu.gtceu.fabric.render.ber.MachineDetailSnapshot.AssemblyLine;
import com.gregtechceu.gtceu.fabric.render.ber.MachineDetailSnapshot.GrowingPlant;
import com.gregtechceu.gtceu.fabric.render.ber.MachineDetailSnapshot.QuantumChest;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Fabric BER passes for main's assembly line, growing plants and quantum chest. */
public final class MachineDetailRenderers {

    private static final RenderType LASER = RenderType.create("gtceu_assembly_line",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, RenderType.TRANSIENT_BUFFER_SIZE,
            false, false, RenderType.CompositeState.builder()
                    .setCullState(RenderType.CULL)
                    .setShaderState(RenderType.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderType.LIGHTNING_TRANSPARENCY)
                    .createCompositeState(false));

    private MachineDetailRenderers() {}

    public static void render(MachineDetailSnapshot detail, Level level, BlockPos pos, float partialTick,
                              PoseStack pose, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        render(detail, level, pos, partialTick, pose, buffers, packedLight, packedOverlay, true);
    }

    public static void render(MachineDetailSnapshot detail, Level level, BlockPos pos, float partialTick,
                              PoseStack pose, MultiBufferSource buffers, int packedLight, int packedOverlay,
                              boolean renderGrowingPlants) {
        switch (detail) {
            case AssemblyLine line -> {
                if (line.working() && line.hasRecipe()) renderAssemblyLine(line, pose, buffers);
            }
            case GrowingPlant plant -> {
                if (renderGrowingPlants && plant.active() && plant.block() != null) {
                    GrowingPlantDetail.render(plant, level, pos, pose, buffers);
                }
            }
            case QuantumChest chest -> {
                ItemStack stack = chest.displayStack();
                if (!stack.isEmpty()) {
                    pose.pushPose();
                    try {
                        StorageReadout.rotate(pose, chest.front(), chest.up());
                        drawChest(pose, buffers, level.getGameTime() + partialTick, level, chest.front(), stack,
                                chest.storedAmount(), chest.creative());
                    } finally {
                        pose.popPose();
                    }
                }
            }
        }
    }

    public static int viewDistance(MachineDetailSnapshot detail) {
        return detail instanceof GrowingPlant ? 32 : 64;
    }

    public static boolean shouldRenderOffScreen(MachineDetailSnapshot detail) {
        return false;
    }

    public static boolean shouldRender(MachineDetailSnapshot detail, BlockPos pos, Vec3 camera) {
        return (!(detail instanceof AssemblyLine line) || line.working()) &&
                Vec3.atCenterOf(pos).closerThan(camera, viewDistance(detail));
    }

    public static AABB bounds(MachineDetailSnapshot detail, BlockPos pos) {
        return switch (detail) {
            case AssemblyLine line -> new AABB(pos)
                    .expandTowards(Vec3.atLowerCornerOf(line.up().getOpposite().getNormal().multiply(2)))
                    .expandTowards(Vec3.atLowerCornerOf(line.up().getNormal()))
                    .expandTowards(Vec3.atLowerCornerOf(line.front().getOpposite().getNormal().multiply(2)))
                    .expandTowards(Vec3.atLowerCornerOf(right(line).getNormal().multiply(17)));
            case GrowingPlant plant -> GrowingPlantDetail.bounds(plant, pos);
            case QuantumChest ignored -> AABB.encapsulatingFullBlocks(pos.offset(-1, -1, -1), pos.offset(1, 1, 1));
        };
    }

    private static Direction right(AssemblyLine line) {
        Vector3f right = line.front().step().cross(line.up().step());
        Direction direction = Direction.getNearest(right.x, right.y, right.z);
        return line.flipped() ? direction.getOpposite() : direction;
    }

    private static void renderAssemblyLine(AssemblyLine line, PoseStack pose, MultiBufferSource buffers) {
        VertexConsumer buffer = buffers.getBuffer(LASER);
        Direction down = line.up().getOpposite();
        Direction back = line.front().getOpposite();
        Direction right = right(line);
        int whole = (int) line.lineCount();
        BlockPos column = BlockPos.ZERO.relative(down);
        for (int i = 0; i <= whole; i++) {
            int alpha = i < whole ? 255 : (int) ((line.lineCount() - whole) * 255f);
            int color = line.laserColor() | alpha << 24;
            laser(buffer, pose, column, down, color);
            laser(buffer, pose, column.relative(back, 2), down, color);
            column = column.relative(right);
        }
    }

    private static void laser(VertexConsumer buffer, PoseStack pose, BlockPos column, Direction down, int color) {
        Vector3f from = Vec3.atBottomCenterOf(column).toVector3f();
        Vector3f to = Vec3.atBottomCenterOf(column.relative(down.getOpposite())).toVector3f();
        Vector3f axis = down.step();
        Vector3f a = new Vector3f(axis).cross(Math.abs(axis.y) < 0.99f ? 0 : 1,
                Math.abs(axis.y) < 0.99f ? 1 : 0, 0).normalize();
        Vector3f b = new Vector3f(axis).cross(a).normalize().mul(0.03f);
        a.mul(0.03f);
        Vector3f fr = from.add(b, new Vector3f());
        Vector3f fl = from.add(a, new Vector3f());
        Vector3f br = from.sub(a, new Vector3f());
        Vector3f bl = from.sub(b, new Vector3f());
        Vector3f fr2 = to.add(b, new Vector3f());
        Vector3f fl2 = to.add(a, new Vector3f());
        Vector3f br2 = to.sub(a, new Vector3f());
        Vector3f bl2 = to.sub(b, new Vector3f());
        quad(buffer, pose.last(), color, fr, br, bl, fl);
        quad(buffer, pose.last(), color, fr2, br2, br, fr);
        quad(buffer, pose.last(), color, fl2, bl2, br2, fr2);
        quad(buffer, pose.last(), color, fl, bl, bl2, fl2);
        quad(buffer, pose.last(), color, fr2, fr, fl, fl2);
        quad(buffer, pose.last(), color, bl2, bl, br, br2);
    }

    private static void quad(VertexConsumer buffer, PoseStack.Pose pose, int color,
                             Vector3f a, Vector3f b, Vector3f c, Vector3f d) {
        buffer.addVertex(pose, a).setColor(color);
        buffer.addVertex(pose, b).setColor(color);
        buffer.addVertex(pose, c).setColor(color);
        buffer.addVertex(pose, d).setColor(color);
    }

    /** Item-layer entry point; input pose is centered, as in main's renderByItem. */
    public static void renderQuantumChestItem(PoseStack pose, MultiBufferSource buffers, float totalTick,
                                             @Nullable Level level, ItemStack stored, long storedAmount,
                                             boolean creative) {
        if (stored.isEmpty()) return;
        pose.pushPose();
        try {
            pose.translate(-0.5, -0.5, -0.5);
            drawChest(pose, buffers, totalTick, level, Direction.NORTH, stored, storedAmount, creative);
        } finally {
            pose.popPose();
        }
    }

    private static void drawChest(PoseStack pose, MultiBufferSource buffers, float totalTick, @Nullable Level level,
                                  Direction front, ItemStack stack, long storedAmount, boolean creative) {
        pose.pushPose();
        try {
            pose.translate(0.5, 0.5, 0.5);
            if (front.getAxis() == Direction.Axis.Y) {
                pose.mulPose(Direction.NORTH.step().rotationTo(front.step(), new Quaternionf()));
            }
            pose.mulPose(new Quaternionf().rotateY(totalTick * Mth.TWO_PI / 80));
            pose.scale(0.6f, 0.6f, 0.6f);
            Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED,
                    LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buffers, level,
                    Item.getId(stack.getItem()) + stack.getDamageValue());
        } finally {
            pose.popPose();
        }
        StorageReadout.draw(pose, buffers, front, storedAmount, creative);
    }
}
