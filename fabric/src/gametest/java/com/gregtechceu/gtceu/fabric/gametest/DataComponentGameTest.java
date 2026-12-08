package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.item.datacomponents.SimpleEnergyContent;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;

import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class DataComponentGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void productionComponents(GameTestHelper helper) {
        var energy = GTDataComponents.ENERGY_CONTENT;
        helper.assertTrue(energy.holder() == BuiltInRegistries.DATA_COMPONENT_TYPE.getHolderOrThrow(energy.key())
                && energy.holder().isBound() && energy.holder().value() == energy.get(),
                "Energy component was not registered with a bound vanilla holder");

        var stack = new ItemStack(Items.STICK);
        var content = new SimpleEnergyContent(1L << 39, 1004L, false, true);
        stack.set(energy.get(), content);
        stack.set(GTDataComponents.CIRCUIT_CONFIG.get(), 19);
        stack.set(GTDataComponents.DISALLOW_CONTAINER_ITEM.get(), Unit.INSTANCE);

        var registryAccess = helper.getLevel().registryAccess();
        var ops = registryAccess.createSerializationContext(JsonOps.INSTANCE);
        var serialized = ItemStack.CODEC.encodeStart(ops, stack).getOrThrow();
        var restored = ItemStack.CODEC.parse(ops, serialized).getOrThrow();
        helper.assertTrue(ItemStack.matches(stack, restored) && content.equals(restored.get(energy.get())),
                "Native component values did not survive persistent stack serialization");

        var network = new RegistryFriendlyByteBuf(Unpooled.buffer(), registryAccess);
        try {
            ItemStack.STREAM_CODEC.encode(network, stack);
            helper.assertTrue(ItemStack.matches(stack, ItemStack.STREAM_CODEC.decode(network)) && !network.isReadable(),
                    "Native component values did not survive stack packet dispatch");
        } finally {
            network.release();
        }
        helper.succeed();
    }
}
