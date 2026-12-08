package net.calmingstorm.kcf07test;

import com.gregtechceu.gtceu.fabric.client.model.MaterialTintRegistration;
import com.gregtechceu.gtceu.fabric.client.model.TintFluidRegistration;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;

import java.util.List;
import java.util.Optional;

final class TintContractChecks {

    private TintContractChecks() {}

    static void verify() {
        var material = MaterialTintRegistration.materialItem(layer -> layer == 0 ? 0x66123456 : 0x00765432);
        color("opaque material", 0xFF123456, material.getColor(ItemStack.EMPTY, 0));
        color("emissive primary", 0xFF123456, material.getColor(ItemStack.EMPTY, -101));
        color("emissive secondary", 0xFF765432, material.getColor(ItemStack.EMPTY, -102));
        color("no tint sentinel", -1, material.getColor(ItemStack.EMPTY, -1));
        color("out of bounds tint", -1, material.getColor(ItemStack.EMPTY, -103));
        color("minimum index", -1, material.getColor(ItemStack.EMPTY, Integer.MIN_VALUE));

        var block = MaterialTintRegistration.materialBlock(layer -> layer == 0 ? 0x123456 : 0xFFFFFF);
        color("white secondary falls back without a world", 0xFF123456,
                block.getColor(Blocks.STONE.defaultBlockState(), null, null, 1));

        var stack = new ItemStack(Items.STICK);
        stack.set(DataComponents.DYED_COLOR, new DyedItemColor(0x204060, true));
        var tool = MaterialTintRegistration.toolItem(layer -> layer == 0 ? 0x123456 : -1, item -> item.is(Items.STICK));
        color("dyed crowbar", 0xFF204060, tool.getColor(stack, -101));
        color("tool distinct primary index", 0xFF123456, tool.getColor(stack, -111));
        color("tool fallback secondary", 0xFF123456, tool.getColor(stack, -121));
        var notCrowbar = new ItemStack(Items.BLAZE_ROD);
        notCrowbar.set(DataComponents.DYED_COLOR, new DyedItemColor(0x204060, true));
        color("non-crowbar dye ignored", -1, tool.getColor(notCrowbar, 0));

        color("cable paint replaces insulation", 0xFF012345,
                MaterialTintRegistration.pipeTint(0xABCDEF, true, 0x012345, 0));
        color("cable paint replaces layer one", 0xFF012345,
                MaterialTintRegistration.pipeTint(0xABCDEF, true, 0x012345, 1));
        color("cable layer two stays insulation", 0xFF404040,
                MaterialTintRegistration.pipeTint(0xABCDEF, true, 0x012345, 2));
        color("wire has no layer two", -1, MaterialTintRegistration.pipeTint(0xABCDEF, false, 0x012345, 2));

        color("disabled fluid", -1, TintFluidRegistration.materialColor(0x123456, 0x44112233, false));
        color("material fluid inferred RGB", 0xFF123456, TintFluidRegistration.materialColor(0x123456, -1, true));
        color("explicit fluid alpha", 0x44112233, TintFluidRegistration.materialColor(0x123456, 0x44112233, true));
        color("empty fluid has no registered tint", -1,
                TintFluidRegistration.worldColor(Fluids.EMPTY.defaultFluidState(), null, null));
        var potion = new PotionContents(Optional.empty(), Optional.of(0x345678), List.of());
        var patch = DataComponentPatch.builder().set(DataComponents.POTION_CONTENTS, potion).build();
        color("potion component tint", 0xFF345678,
                TintFluidRegistration.potionColor(FluidVariant.of(Fluids.WATER, patch), null, null));
        color("absent potion component", PotionContents.EMPTY.getColor() | 0xFF000000,
                TintFluidRegistration.potionColor(FluidVariant.of(Fluids.WATER), null, null));
        color("blank cell", -1,
                MaterialTintRegistration.fluidCell(item -> FluidVariant.blank()).getColor(ItemStack.EMPTY, 1));
        color("lava cell", 0xFFFF7000,
                MaterialTintRegistration.fluidCell(item -> FluidVariant.of(Fluids.LAVA)).getColor(ItemStack.EMPTY, 1));
        color("ignore cell shell", -1,
                MaterialTintRegistration.fluidCell(item -> {
                    throw new AssertionError("Shell tint must not query transfer storage");
                }).getColor(ItemStack.EMPTY, 0));
    }

    private static void color(String name, int expected, int actual) {
        if (actual != expected) {
            throw new AssertionError("%s: expected %08x, got %08x".formatted(name, expected, actual));
        }
    }
}
