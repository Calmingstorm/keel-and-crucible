package com.gregtechceu.gtceu.fabric.client.model;

import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;

/** Client registration seam for real items and blocks supplied by the GT registry port. */
public final class MaterialTintRegistration {

    public static final int NO_TINT = -1;
    private static final int OPAQUE = 0xFF000000;
    private static final int INSULATION_COLOR = 0xFF404040;

    private MaterialTintRegistration() {}

    public static void registerItem(ItemColor provider, ItemLike... items) {
        ColorProviderRegistry.ITEM.register(provider, items);
    }

    public static void registerBlock(BlockColor provider, Block... blocks) {
        ColorProviderRegistry.BLOCK.register(provider, blocks);
    }

    /** Tag-prefix items and material block items. Supply raw, unduplicated primary and secondary colors. */
    public static ItemColor materialItem(IntUnaryOperator rawLayerColor) {
        return materialItem(2, rawLayerColor);
    }

    public static ItemColor materialItem(int layerCount, IntUnaryOperator rawLayerColor) {
        IntUnaryOperator color = materialColors(layerCount, rawLayerColor);
        return (stack, index) -> color.applyAsInt(index);
    }

    /** Placed material blocks (ores, frames, etc.). Also usable with no level or position. */
    public static BlockColor materialBlock(IntUnaryOperator rawLayerColor) {
        return materialBlock(2, rawLayerColor);
    }

    public static BlockColor materialBlock(int layerCount, IntUnaryOperator rawLayerColor) {
        IntUnaryOperator color = materialColors(layerCount, rawLayerColor);
        return (state, level, pos, index) -> color.applyAsInt(index);
    }

    private static IntUnaryOperator materialColors(int layerCount, IntUnaryOperator rawLayerColor) {
        Objects.requireNonNull(rawLayerColor, "rawLayerColor");
        if (layerCount < 1) throw new IllegalArgumentException("A material needs a primary color layer");
        return index -> {
            // Material.getLayerARGB: emissive tint indices are encoded as -(layer + 101).
            int layer = index < -100 ? -(index + 101) : index;
            if (layer < 0 || layer >= layerCount) return NO_TINT;
            int color = rawLayerColor.applyAsInt(layer) | OPAQUE;
            // Canonical material code also treats an opaque white secondary as unset.
            return layer != 0 && color == NO_TINT ? rawLayerColor.applyAsInt(0) | OPAQUE : color;
        };
    }

    /** IGTTool layer contract: crowbar dye, primary, then secondary or primary. */
    public static ItemColor toolItem(IntUnaryOperator rawLayerColor, Predicate<ItemStack> isCrowbar) {
        IntUnaryOperator color = materialColors(2, rawLayerColor);
        Objects.requireNonNull(isCrowbar, "isCrowbar");
        return (stack, index) -> switch (index) {
            case 0, -101 -> {
                var dye = isCrowbar.test(stack) ? stack.get(DataComponents.DYED_COLOR) : null;
                yield dye == null ? NO_TINT : dye.rgb() | OPAQUE;
            }
            case 1, -111 -> color.applyAsInt(0);
            case 2, -121 -> color.applyAsInt(1);
            default -> NO_TINT;
        };
    }

    public static ItemColor wireItem(int materialRgb) {
        return pipeItem(materialRgb, false);
    }

    public static BlockColor wireBlock(int materialRgb) {
        return pipeBlock(materialRgb, false, (level, pos) -> NO_TINT);
    }

    public static ItemColor pipeItem(int materialRgb, boolean insulated) {
        return (stack, index) -> pipeTint(materialRgb, insulated, NO_TINT, index);
    }

    public static BlockColor pipeBlock(int materialRgb, boolean insulated, PaintColor paintColor) {
        Objects.requireNonNull(paintColor, "paintColor");
        return (state, level, pos, index) -> {
            int paint = level != null && pos != null && (index == 0 || index == 1) ?
                    paintColor.getColor(level, pos) : NO_TINT;
            return pipeTint(materialRgb, insulated, paint, index);
        };
    }

    /** Shared MaterialPipeBlock/CableBlock palette, also usable with an immutable render snapshot. */
    public static int pipeTint(int materialRgb, boolean insulated, int paintRgb, int tintIndex) {
        if ((tintIndex == 0 || tintIndex == 1) && paintRgb != NO_TINT) return paintRgb | OPAQUE;
        if (insulated && (tintIndex == 0 || tintIndex == 2)) return INSULATION_COLOR;
        return tintIndex == 0 || tintIndex == 1 ? materialRgb | OPAQUE : NO_TINT;
    }

    /** A bound GT bucket colors only its contents layer with the context-free base fluid tint. */
    public static ItemColor fluidBucket(Fluid fluid) {
        Objects.requireNonNull(fluid, "fluid");
        return (stack, index) -> index == 1 ? TintFluidRegistration.worldColor(fluid.defaultFluidState(), null, null) :
                NO_TINT;
    }

    /** GT cells use the contained variant (including components), not the placed-fluid color. */
    public static ItemColor fluidCell(Function<ItemStack, @Nullable FluidVariant> containedFluid) {
        Objects.requireNonNull(containedFluid, "containedFluid");
        return (stack, index) -> {
            if (index != 1) return NO_TINT;
            FluidVariant variant = containedFluid.apply(stack);
            if (variant == null || variant.isBlank()) return NO_TINT;
            // Preserve the canonical cell's special tint for the naturally colored lava texture.
            return variant.isOf(Fluids.LAVA) ? 0xFFFF7000 : FluidVariantRendering.getColor(variant);
        };
    }

    /** The canonical material-fluid block forwards all tint indices to the placed-fluid handler. */
    public static BlockColor fluidBlock() {
        return (state, level, pos, index) -> TintFluidRegistration.worldColor(state.getFluidState(), level, pos);
    }

    @FunctionalInterface
    public interface PaintColor {

        /** Returns RGB, or {@link #NO_TINT} when the pipe is not painted. */
        int getColor(BlockAndTintGetter level, BlockPos pos);
    }
}
