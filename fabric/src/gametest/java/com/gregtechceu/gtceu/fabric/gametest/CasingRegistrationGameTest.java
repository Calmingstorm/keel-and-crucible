package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.common.data.GTCasingBlocks;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.fabric.registry.FabricCasings;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.MapColor;

public final class CasingRegistrationGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void productionCasings(GameTestHelper helper) {
        var wood = GTCasingBlocks.CASING_WOOD_WALL;
        var brick = GTCasingBlocks.CASING_COKE_BRICKS;
        var bronze = GTCasingBlocks.CASING_BRONZE_BRICKS;
        var pump = GTCasingBlocks.CASING_PUMP_DECK;
        for (var entry : new FabricCasings.BlockAndItem[] { wood, brick, bronze, pump }) {
            var block = entry.block().get();
            var item = entry.item().get();
            helper.assertTrue(block.asItem() == item && item.getBlock() == block, "Casing item lost its actual block");
            helper.assertTrue(entry.block().holder() == BuiltInRegistries.BLOCK.getHolderOrThrow(entry.block().key())
                    && entry.item().holder() == BuiltInRegistries.ITEM.getHolderOrThrow(entry.item().key()),
                    "Casing holder was not obtained from the built-in registry");
            var table = helper.getLevel().getServer().reloadableRegistries().getLootTable(block.getLootTable());
            helper.assertTrue(table != net.minecraft.world.level.storage.loot.LootTable.EMPTY,
                    "Missing production loot table for " + entry.block().key());
        }
        helper.assertTrue(BuiltInRegistries.BLOCK.getId(wood.block().get()) <
                        BuiltInRegistries.BLOCK.getId(brick.block().get()) &&
                BuiltInRegistries.ITEM.getId(brick.item().get()) < BuiltInRegistries.ITEM.getId(bronze.item().get()),
                "Casing declaration order changed");

        var pos = new BlockPos(1, 2, 1);
        var placed = bronze.block().get().defaultBlockState();
        helper.setBlock(pos, placed);
        helper.assertBlockPresent(bronze.block().get(), pos);
        var absolute = helper.absolutePos(pos);
        helper.assertTrue(!placed.isValidSpawn(helper.getLevel(), absolute, EntityType.COW) &&
                        placed.getDestroySpeed(helper.getLevel(), absolute) ==
                                Blocks.IRON_BLOCK.defaultBlockState().getDestroySpeed(helper.getLevel(), absolute),
                "Native casing properties changed");
        var pumpState = pump.block().get().defaultBlockState();
        helper.assertTrue(pumpState.getSoundType() == SoundType.WOOD &&
                        pumpState.getMapColor(helper.getLevel(), absolute) == MapColor.WOOD,
                "Pump deck lost its native map color or sound");

        var wrench = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", "mineable/wrench"));
        var configurable = TagKey.create(Registries.BLOCK, FabricRegistryBootstrap.id("mineable/pickaxe_or_wrench"));
        helper.assertTrue(placed.is(wrench) && placed.is(configurable) && !placed.is(BlockTags.MINEABLE_WITH_PICKAXE)
                        && brick.block().get().defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE)
                        && pumpState.is(wrench) && pumpState.is(BlockTags.MINEABLE_WITH_AXE),
                "Native default-config mining tag memberships changed");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void configurablePickaxeAlias(GameTestHelper helper) {
        var settings = ConfigHolder.INSTANCE.machines;
        var resources = helper.getLevel().getServer().getResourceManager();
        var loader = new TagLoader<>(id -> BuiltInRegistries.BLOCK.getHolder(id).map(ref -> ref.value()), "tags/block");
        var casing = GTCasingBlocks.CASING_BRONZE_BRICKS.block().get();
        var tag = BlockTags.MINEABLE_WITH_PICKAXE.location();
        var original = settings.requireGTToolsForBlocks;
        try {
            settings.requireGTToolsForBlocks = false;
            helper.assertTrue(loader.loadAndBuild(resources).get(tag).contains(casing),
                    "An ordinary pickaxe should mine a casing with the native option disabled");
            settings.requireGTToolsForBlocks = true;
            helper.assertTrue(!loader.loadAndBuild(resources).get(tag).contains(casing),
                    "A rebuilt pack stack should not retain the config-false alias");
        } finally {
            settings.requireGTToolsForBlocks = original;
        }
        helper.succeed();
    }
}
