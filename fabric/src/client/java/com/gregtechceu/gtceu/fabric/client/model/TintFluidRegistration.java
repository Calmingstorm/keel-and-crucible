package com.gregtechceu.gtceu.fabric.client.model;

import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.fabricmc.fabric.api.client.render.fluid.v1.SimpleFluidRenderHandler;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRenderHandler;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/** Fabric client counterpart of GT's fluid client extension, without owning any fluid registry entries. */
public final class TintFluidRegistration {

    public static final int NO_TINT = -1;
    private static final int OPAQUE = 0xFF000000;

    private TintFluidRegistration() {}

    public static void register(Fluid source, Fluid flowing, ResourceLocation still, ResourceLocation flow, int argb) {
        register(source, flowing, still, flow, argb, (variant, level, pos) -> argb);
    }

    /**
     * Call on the client during initialization, after fluid registration and before the first atlas reload.
     * For a fluid without a flowing companion, pass the same fluid twice. Texture IDs are block-atlas sprite IDs,
     * not file names. They must already be part of that atlas (the vanilla block directory sprite source covers
     * GT's {@code textures/block/} assets). Fabric rebinds the sprites on each atlas reload.
     *
     * <p>Placed fluids have no variant components. The world handler returns the base tint; vanilla fluid
     * tessellation ignores its alpha, so translucency there needs texture alpha and the appropriate render layer.
     * The variant handler returns full ARGB for tanks, cells and other transfer displays.</p>
     */
    public static void register(Fluid source, Fluid flowing, ResourceLocation still, ResourceLocation flow, int argb,
                                VariantColor variantColor) {
        Objects.requireNonNull(variantColor, "variantColor");
        checkAvailable(source);
        if (flowing != source) checkAvailable(flowing);

        var worldHandler = new SimpleFluidRenderHandler(still, flow, argb);
        var variantHandler = new FluidVariantRenderHandler() {

            @Override
            public int getColor(FluidVariant variant, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos) {
                // Fabric's default variant handler would OR in opaque alpha, losing GT's configured ARGB.
                return variantColor.getColor(variant, level, pos);
            }
        };

        FluidRenderHandlerRegistry.INSTANCE.register(source, worldHandler);
        FluidVariantRendering.register(source, variantHandler);
        if (flowing != source) {
            FluidRenderHandlerRegistry.INSTANCE.register(flowing, worldHandler);
            // FluidVariant.of normally aliases flowing to source; also support direct handler lookup by Fluid.
            FluidVariantRendering.register(flowing, variantHandler);
        }
    }

    private static void checkAvailable(Fluid fluid) {
        Objects.requireNonNull(fluid, "fluid");
        var id = BuiltInRegistries.FLUID.getResourceKey(fluid)
                .orElseThrow(() -> new IllegalArgumentException("Register the fluid before binding its client tint"));
        if (FluidRenderHandlerRegistry.INSTANCE.getOverride(fluid) != null ||
                FluidVariantRendering.getHandler(fluid) != null) {
            throw new IllegalArgumentException("Client render handler already bound for " + id.location());
        }
    }

    /** Native placed-fluid tint, or white if no handler is registered. Vanilla handlers can return RGB instead. */
    public static int worldColor(FluidState state, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos) {
        var handler = FluidRenderHandlerRegistry.INSTANCE.get(state.getType());
        return handler == null ? NO_TINT : handler.getFluidColor(level, pos, state);
    }

    /** FluidBuilder color contract: disabled is white, otherwise infer from the material or use the override. */
    public static int materialColor(int materialRgb, int configuredColor, boolean colorEnabled) {
        if (!colorEnabled) return NO_TINT;
        int color = configuredColor == NO_TINT ? materialRgb : configuredColor;
        return (color & OPAQUE) == 0 ? color | OPAQUE : color;
    }

    /** Register as a variant callback for GT potion fluid; placed fluid keeps its separate base color. */
    public static int potionColor(FluidVariant variant, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos) {
        var potion = variant.getComponentMap().get(DataComponents.POTION_CONTENTS);
        return (potion == null ? PotionContents.EMPTY : potion).getColor() | OPAQUE;
    }

    @FunctionalInterface
    public interface VariantColor {

        int getColor(FluidVariant variant, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos);
    }
}
