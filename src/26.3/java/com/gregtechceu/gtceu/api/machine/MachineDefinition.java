package com.gregtechceu.gtceu.api.machine;

import com.gregtechceu.gtceu.api.recipe.GTRecipeType;

import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.util.function.Supplier;

/** Native definition metadata independent of recipe execution or a placed block entity. */
public record MachineDefinition(Identifier id, int tier, GTRecipeType recipeType, int tankCapacity,
                                SoundEvent workingSound, Identifier model, Identifier casingModel,
                                Supplier<? extends Block> block, Supplier<? extends BlockItem> item,
                                Supplier<? extends BlockEntityType<?>> blockEntityType) {

    public ItemStack asStack() {
        return item.get().getDefaultInstance();
    }
}
