package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.common.data.GTMaterialBlocks;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTTagPrefixes;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

public final class StorageBlockGameTest implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE)
    public void storageBlocksBindMineAndDrop(GameTestHelper helper) {
        var prefix = GTTagPrefixes.block.get();
        helper.assertTrue(prefix.doGenerateBlock() && !prefix.doGenerateItem() && prefix.generateRecycling()
                && prefix.unificationEnabled(), "Native storage prefix body was not applied");
        var pos = new BlockPos(1, 1, 1);
        var woodTier = TagKey.create(Registries.BLOCK, ResourceLocation.parse("neoforge:needs_wood_tool"));
        for (var material : List.of(GTMaterials.Bismuth.get(), GTMaterials.Antimony.get(), GTMaterials.Indium.get())) {
            var blockHolder = GTMaterialBlocks.getBlock(prefix, material).orElseThrow();
            var itemHolder = GTMaterialBlocks.getItem(prefix, material).orElseThrow();
            var block = blockHolder.value();
            var item = itemHolder.value();
            var id = ResourceLocation.fromNamespaceAndPath(material.getModid(), material.getName() + "_block");
            helper.assertTrue(blockHolder.key().location().equals(id) && itemHolder.key().location().equals(id)
                    && block.asItem() == item && Block.byItem(item) == block
                    && GTMaterialItems.getItem(prefix, material).orElseThrow() == itemHolder
                    && GTMaterialItems.getMaterialEntry(item).orElseThrow().material() == material,
                    "Storage block/item or reverse unification not bound: " + material);
            helper.assertTrue(prefix.getMaterialAmount(material) == 9 * GTTagPrefixes.M,
                    "Wrong default storage quantity: " + material);
            helper.assertTrue(prefix.getAllBlockTags(material).stream().allMatch(blockHolder::is)
                    && prefix.getAllItemTags(material).stream().allMatch(itemHolder::is), "Storage tags missing: " + material);

            helper.setBlock(pos, block);
            var state = helper.getBlockState(pos);
            var origin = helper.absolutePos(pos);
            boolean wood = material == GTMaterials.Bismuth.get();
            helper.assertTrue(state.requiresCorrectToolForDrops() && state.is(BlockTags.MINEABLE_WITH_PICKAXE)
                    && state.is(wood ? woodTier : BlockTags.NEEDS_STONE_TOOL), "Wrong mining tags: " + material);
            helper.assertTrue(Items.WOODEN_PICKAXE.getDefaultInstance().isCorrectToolForDrops(state) == wood
                    && !Items.WOODEN_AXE.getDefaultInstance().isCorrectToolForDrops(state)
                    && Items.STONE_PICKAXE.getDefaultInstance().isCorrectToolForDrops(state), "Wrong required tool: " + material);
            helper.assertTrue(state.getDestroySpeed(helper.getLevel(), origin) == Blocks.IRON_BLOCK.defaultDestroyTime()
                    && block.getExplosionResistance() == Blocks.IRON_BLOCK.getExplosionResistance()
                    && state.getSoundType() == Blocks.IRON_BLOCK.defaultBlockState().getSoundType(),
                    "Expected native iron-block properties: " + material);
            var drops = Block.getDrops(state, helper.getLevel(), origin, null, null, Items.IRON_PICKAXE.getDefaultInstance());
            helper.assertTrue(drops.size() == 1 && drops.getFirst().is(item) && drops.getFirst().getCount() == 1,
                    "Native single self-drop did not load: " + material);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void ignoredStorageBlocksAndAmounts(GameTestHelper helper) {
        var prefix = GTTagPrefixes.block.get();
        var glowstone = GTMaterials.Glowstone.get();
        var bone = GTMaterials.Bone.get();
        assertReplacement(helper, glowstone, Blocks.GLOWSTONE, 4);
        assertReplacement(helper, bone, Blocks.BONE_BLOCK, 9);
        assertReplacement(helper, GTMaterials.Ice.get(), Blocks.ICE, 1);
        assertReplacement(helper, GTMaterials.Sculk.get(), Blocks.SCULK, 1);
        var barium = GTMaterials.Barium.get();
        var notSolid = ResourceLocation.fromNamespaceAndPath("gtceu", "barium_block");
        helper.assertTrue(!prefix.doGenerateBlock(barium) && !BuiltInRegistries.BLOCK.containsKey(notSolid)
                && !BuiltInRegistries.ITEM.containsKey(notSolid), "A dust-only material got a dummy block");
        helper.succeed();
    }

    private static void assertReplacement(GameTestHelper helper, Material material, Block replacement, int amount) {
        var prefix = GTTagPrefixes.block.get();
        var blockHolder = GTMaterialBlocks.getBlock(prefix, material).orElseThrow();
        var itemHolder = GTMaterialBlocks.getItem(prefix, material).orElseThrow();
        helper.assertTrue(prefix.isIgnored(material) && !prefix.doGenerateBlock(material)
                && prefix.getMaterialAmount(material) == amount * GTTagPrefixes.M
                && blockHolder.value() == replacement && itemHolder.value() == replacement.asItem()
                && prefix.getAllBlockTags(material).stream().allMatch(blockHolder::is)
                && prefix.getAllItemTags(material).stream().allMatch(itemHolder::is)
                && GTMaterialBlocks.getMaterialEntry(replacement.asItem()).orElseThrow().material() == material,
                "Missing native storage replacement or quantity: " + material);
        var fake = ResourceLocation.fromNamespaceAndPath("gtceu", material.getName() + "_block");
        helper.assertTrue(!BuiltInRegistries.BLOCK.containsKey(fake) && !BuiltInRegistries.ITEM.containsKey(fake),
                "Ignored material generated a duplicate: " + material);
    }
}
