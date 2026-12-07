package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.concurrent.atomic.AtomicInteger;

public final class RegistrationGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void keyedVanillaEntries(GameTestHelper helper) {
        var id = ResourceLocation.fromNamespaceAndPath(RegistrationFixtures.NAMESPACE, RegistrationFixtures.PATH);
        var blockKey = ResourceKey.create(Registries.BLOCK, id);
        var itemKey = ResourceKey.create(Registries.ITEM, id);
        var block = RegistrationFixtures.BLOCK.get();
        var item = RegistrationFixtures.ITEM.get();
        helper.assertTrue(RegistrationFixtures.BLOCK.key().equals(blockKey), "Unexpected deferred block key");
        helper.assertTrue(RegistrationFixtures.ITEM.key().equals(itemKey), "Unexpected deferred item key");
        helper.assertTrue(BuiltInRegistries.BLOCK.getHolder(blockKey).orElseThrow().value() == block,
                "Vanilla block holder did not resolve to the deferred block");
        helper.assertTrue(BuiltInRegistries.ITEM.getHolder(itemKey).orElseThrow().value() == item,
                "Vanilla item holder did not resolve to the deferred item");
        helper.assertTrue(item.getBlock() == block && block.asItem() == item, "Block item was not bound to its block");
        var pos = new BlockPos(0, 1, 0);
        helper.setBlock(pos, block);
        helper.assertBlockPresent(block, pos);
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void rejectsInvalidPlan(GameTestHelper helper) {
        var calls = new AtomicInteger();
        var plan = new FabricRegistrations(RegistrationFixtures.NAMESPACE);
        var deferred = plan.defer(BuiltInRegistries.ITEM, "f06_unregistered", () -> {
            calls.incrementAndGet();
            return Items.STICK;
        });
        expect(helper, IllegalStateException.class, "not bound", deferred::get);
        expect(helper, IllegalArgumentException.class, "Duplicate declaration",
                () -> plan.defer(BuiltInRegistries.ITEM, "f06_unregistered", () -> Items.STICK));
        plan.defer(BuiltInRegistries.BLOCK, RegistrationFixtures.PATH, () -> Blocks.STONE);
        expect(helper, IllegalStateException.class, "already registered", plan::registerAll);
        helper.assertTrue(calls.get() == 0, "Preflight collision invoked an earlier factory");
        helper.assertTrue(!BuiltInRegistries.ITEM.containsKey(deferred.key().location()), "Invalid plan mutated registry");
        expect(helper, IllegalStateException.class, "already sealed", plan::registerAll);
        expect(helper, IllegalStateException.class, "already sealed", RegistrationFixtures.REGISTRATIONS::registerAll);
        expect(helper, IllegalStateException.class, "already sealed", () -> RegistrationFixtures.REGISTRATIONS.defer(
                BuiltInRegistries.BLOCK, "f06_late_declaration", () -> Blocks.STONE));
        helper.succeed();
    }

    private static void expect(GameTestHelper helper, Class<? extends RuntimeException> type, String message,
                               Runnable action) {
        try {
            action.run();
        } catch (RuntimeException exception) {
            helper.assertTrue(type.isInstance(exception) && exception.getMessage() != null &&
                    exception.getMessage().contains(message), "Unexpected rejection: " + exception);
            return;
        }
        helper.fail("Expected " + type.getSimpleName() + " containing: " + message);
    }
}
