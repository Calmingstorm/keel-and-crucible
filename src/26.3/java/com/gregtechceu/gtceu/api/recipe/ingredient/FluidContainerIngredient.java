package com.gregtechceu.gtceu.api.recipe.ingredient;

import com.gregtechceu.gtceu.common.data.GTRecipeSerializers;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.item.ItemStacksResourceHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.Optional;
import java.util.stream.Stream;

/** Matches only containers from which one item can supply the entire specified fluid dose. */
public record FluidContainerIngredient(SizedFluidIngredient fluid) implements ICustomIngredient {

    public static final MapCodec<FluidContainerIngredient> MAP_CODEC = SizedFluidIngredient.CODEC.fieldOf("fluid")
            .xmap(FluidContainerIngredient::new, FluidContainerIngredient::fluid);
    public static final StreamCodec<RegistryFriendlyByteBuf, FluidContainerIngredient> STREAM_CODEC =
            SizedFluidIngredient.STREAM_CODEC.map(FluidContainerIngredient::new, FluidContainerIngredient::fluid);

    @Override
    public boolean test(ItemStack stack) {
        return drainedRemainder(stack).isPresent();
    }

    /** A present empty stack is a successful drain with no item left over. */
    @SuppressWarnings("deprecation") // Crafting does not pass the ambient transaction context.
    public Optional<ItemStack> drainedRemainder(ItemStack stack) {
        if (stack.isEmpty()) return Optional.empty();
        // Keep the original slot untouched, and allow handlers to replace the item identity (e.g. buckets).
        var slot = new ItemStacksResourceHandler(NonNullList.of(ItemStack.EMPTY, stack.copyWithCount(1)));
        var access = ItemAccess.forHandlerIndexStrict(slot, 0);
        var handler = access.getCapability(Capabilities.Fluid.ITEM);
        if (handler == null) return Optional.empty();

        int amount = fluid.amount();
        for (int tank = 0; tank < handler.size(); tank++) {
            var resource = handler.getResource(tank);
            if (resource.isEmpty() || handler.getAmountAsLong(tank) < amount || !fluid.test(resource.toStack(amount))) {
                continue;
            }
            try (var tx = Transaction.open(Transaction.getCurrentOpenedTransaction())) {
                if (handler.extract(tank, resource, amount, tx) == amount) {
                    return Optional.of(access.getResource().toStack(access.getAmount()));
                }
            }
        }
        return Optional.empty();
    }

    @Override
    public Stream<Holder<Item>> items() {
        return fluid.ingredient().fluids().stream().map(holder -> holder.value().getBucket())
                .filter(item -> item != Items.AIR).distinct().map(Item::builtInRegistryHolder);
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    @Override
    public IngredientType<?> getType() {
        return GTRecipeSerializers.FLUID_CONTAINER.get();
    }
}
