package com.gregtechceu.gtceu.fabric.client.render.ber;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.text.DecimalFormat;
import java.util.Locale;

/** Shared quantum storage readout and native front-axis roll. */
public final class StorageReadout {

    private static final ThreadLocal<DecimalFormat> DECIMAL = ThreadLocal.withInitial(() ->
            new DecimalFormat("#,##0.#", java.text.DecimalFormatSymbols.getInstance(Locale.getDefault(Locale.Category.FORMAT))));

    private StorageReadout() {}

    public static void rotate(PoseStack pose, Direction front, Direction up) {
        Vector3f axis = front.step();
        float roll;
        if (front.getAxis().isHorizontal()) {
            Vector3f ref = Direction.UP.step();
            roll = (float) Math.atan2(ref.cross(up.step(), new Vector3f()).dot(axis), ref.dot(up.step()));
        } else {
            roll = Mth.HALF_PI * switch (up) {
                case NORTH -> 0;
                case EAST -> 3;
                case SOUTH -> 2;
                case WEST -> 5;
                default -> throw new IllegalArgumentException("Vertical front requires horizontal up");
            };
        }
        pose.translate(.5, .5, .5);
        pose.mulPose(new Quaternionf().rotationAxis(roll, axis));
        pose.translate(-.5, -.5, -.5);
    }

    public static String label(long amount, boolean creative) {
        if (creative) return "∞";
        if (amount <= 0) return "*";
        int exp = Math.min(7, (int) Math.log10(amount) / 3);
        String text = DECIMAL.get().format(amount / Math.pow(1000, exp));
        return exp == 0 ? text : text + "kMGTPEZ".charAt(exp - 1);
    }

    public static void draw(PoseStack pose, MultiBufferSource buffers, Direction front,
                            long amount, boolean creative) {
        pose.pushPose();
        try {
            pose.translate(.5f + front.getStepX() * 7f / 16f,
                    .5f + front.getStepY() * 7f / 16f, .5f + front.getStepZ() * 7f / 16f);
            float angle = Mth.HALF_PI * switch (front) {
                case UP, WEST -> 1;
                case DOWN, EAST -> -1;
                case SOUTH -> 2;
                case NORTH -> 0;
            };
            if (front.getAxis().isVertical()) {
                pose.scale(1, -1, 1);
                pose.mulPose(new Quaternionf().rotateX(angle).rotateZ(front == Direction.UP ? Mth.PI : 0));
            } else {
                pose.scale(-1, -1, -1);
                pose.mulPose(new Quaternionf().rotateY(angle));
            }
            pose.scale(1f / 64, 1f / 64, 1f / 64);
            pose.translate(0, 6, 0); // Native centered readout (32, 38) on a 64px canvas.
            if (creative) pose.scale(3, 3, 1);
            Font font = Minecraft.getInstance().font;
            String text = label(amount, creative);
            // Normal depth-tested text, not a global GL depth toggle (buffers are drawn later).
            font.drawInBatch(text, -font.getSplitter().stringWidth(text) / 2f, -font.lineHeight / 2f,
                    0xffffffff, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0,
                    LightTexture.FULL_BRIGHT);
        } finally {
            pose.popPose();
        }
    }
}
