package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.block.MaterialBlock;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKeys;
import com.gregtechceu.gtceu.api.item.MaterialBlockItem;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.common.data.GTElements;
import com.gregtechceu.gtceu.common.data.GTMaterialBlocks;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.common.data.materials.ElementMaterials;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.List;
import java.util.stream.Collectors;

final class MaterialStorageGameTest {

    private static final Identifier TEST_ID = GTCEu.id("kc263test:material_storage");

    private MaterialStorageGameTest() {}

    static void register(IEventBus bus) {
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION,
                entries -> entries.register(TEST_ID, MaterialStorageGameTest::test)));
    }

    private static void test(GameTestHelper test) {
        var bismuth = ElementMaterials.Bismuth.value();
        var phosphorus = ElementMaterials.Phosphorus.value();
        var prefix = TagPrefix.block.value();
        var id = GTCEu.id("bismuth_block");
        test.assertTrue(GTRegistries.MATERIALS.getValue(GTCEu.id("bismuth")) == bismuth
                && bismuth.getElement() == GTElements.Bi.value() && bismuth.getChemicalFormula().equals("Bi")
                && bismuth.getMaterialRGB() == 0x5fdddd && bismuth.getMaterialSecondaryRGB() == 0x517385
                && bismuth.getMaterialIconSet().name.equals("metallic") && bismuth.hasProperty(PropertyKey.INGOT)
                && bismuth.getProperty(PropertyKey.DUST).getHarvestLevel() == 1 && bismuth.getBlockHarvestLevel() == 0,
                "Bismuth must retain the full native elemental declaration");
        var liquid = bismuth.getFluid(FluidStorageKeys.LIQUID);
        test.assertTrue(liquid != null && BuiltInRegistries.FLUID.getValue(GTCEu.id("bismuth")) == liquid
                && liquid.getFluidType().getTemperature() == 545, "Bismuth liquid is absent or lost its 545 K temperature");
        var commonLiquid = TagKey.create(Registries.FLUID, Identifier.fromNamespaceAndPath("c", "liquid"));
        var commonBismuth = TagKey.create(Registries.FLUID, Identifier.fromNamespaceAndPath("c", "bismuth"));
        var flowing = BuiltInRegistries.FLUID.getValue(GTCEu.id("flowing_bismuth"));
        test.assertTrue(liquid.is(commonLiquid) && liquid.is(commonBismuth)
                && !flowing.is(commonLiquid) && !flowing.is(commonBismuth), "native fluid tags must contain the source only");
        test.assertTrue(prefix.doGenerateBlock() && !prefix.doGenerateItem() && prefix.doGenerateBlock(bismuth)
                && prefix.getMaterialAmount(bismuth) == 32_659_200 && prefix.materialIconType().equals("block")
                && phosphorus.hasProperty(PropertyKey.DUST) && !prefix.doGenerateBlock(phosphorus)
                && GTMaterialBlocks.getBlock(prefix, phosphorus) == null
                && !BuiltInRegistries.BLOCK.containsKey(GTCEu.id("phosphorus_block"))
                && !BuiltInRegistries.ITEM.containsKey(GTCEu.id("phosphorus_block")),
                "storage eligibility must use the native ingot/gem/force predicate, not dust presence");
        var ingot = GTMaterialItems.getItem(TagPrefix.ingot.value(), bismuth);
        var dust = GTMaterialItems.getItem(TagPrefix.dust.value(), bismuth);
        test.assertTrue(ingot != null && ingot.get() == BuiltInRegistries.ITEM.getValue(GTCEu.id("bismuth_ingot"))
                && ingot.get().builtInRegistryHolder().is(TagKey.create(Registries.ITEM,
                        Identifier.fromNamespaceAndPath("c", "ingots/bismuth")))
                && dust != null && dust.get() == BuiltInRegistries.ITEM.getValue(GTCEu.id("bismuth_dust")),
                "Bismuth must have real native ingot and dust forms");

        var entry = GTMaterialBlocks.getBlock(prefix, bismuth);
        test.assertTrue(entry != null && entry.get() == BuiltInRegistries.BLOCK.getValue(id),
                "storage lookup must point at the registered native block");
        var block = entry.get();
        var item = BuiltInRegistries.ITEM.getValue(id);
        test.assertTrue(item instanceof MaterialBlockItem form && form.getBlock() == block && block.asItem() == item
                && form.tagPrefix == prefix && form.material == bismuth && block.tagPrefix == prefix && block.material == bismuth,
                "storage block and block item must share the canonical material and prefix");
        var generatedIds = BuiltInRegistries.BLOCK.keySet().stream()
                .filter(key -> BuiltInRegistries.BLOCK.getValue(key) instanceof MaterialBlock materialBlock
                        && materialBlock.tagPrefix == prefix)
                .collect(Collectors.toSet());
        var eligibleIds = GTRegistries.MATERIALS.stream()
                .filter(material -> GTCEu.MOD_ID.equals(material.getModid()) && prefix.doGenerateBlock(material))
                .map(material -> GTCEu.id(prefix.idPattern().formatted(material.getName())))
                .collect(Collectors.toSet());
        test.assertTrue(generatedIds.contains(id) && generatedIds.equals(eligibleIds),
                "storage registration did not match native eligibility: " + generatedIds);

        var state = block.defaultBlockState();
        for (String tag : List.of("storage_blocks", "storage_blocks/bismuth")) {
            var location = Identifier.fromNamespaceAndPath("c", tag);
            test.assertTrue(state.is(TagKey.create(Registries.BLOCK, location))
                    && item.builtInRegistryHolder().is(TagKey.create(Registries.ITEM, location)),
                    "missing common storage block or item tag c:" + tag);
        }
        test.assertTrue(state.is(BlockTags.MINEABLE_WITH_PICKAXE) && state.is(Tags.Blocks.NEEDS_WOOD_TOOL)
                && !state.is(BlockTags.NEEDS_STONE_TOOL) && state.requiresCorrectToolForDrops(),
                "Bismuth must use the native iron-block template with the wood pickaxe harvest tier");
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, block);
        test.assertBlockPresent(block, pos);
        var level = test.getLevel();
        var absolutePos = test.absolutePos(pos);
        test.assertTrue(state.getDestroySpeed(level, absolutePos) == Blocks.IRON_BLOCK.defaultBlockState()
                .getDestroySpeed(level, absolutePos), "storage hardness differs from the native template");
        var drops = Block.getDrops(state, level, absolutePos, null, null, new ItemStack(Items.WOODEN_PICKAXE));
        test.assertTrue(drops.size() == 1 && drops.getFirst().is(item) && drops.getFirst().getCount() == 1,
                "Bismuth storage loot must drop exactly one registered block item: " + drops);
        test.succeed();
    }
}
