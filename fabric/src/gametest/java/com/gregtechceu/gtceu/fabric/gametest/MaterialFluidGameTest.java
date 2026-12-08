package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidProperty.Phase;
import com.gregtechceu.gtceu.common.block.MaterialFluidBlock;
import com.gregtechceu.gtceu.common.data.GTMaterialFluids;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleVariantStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluids;

import java.util.List;

public final class MaterialFluidGameTest implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE)
    public void materialFluidBindings(GameTestHelper helper) {
        var expected = List.of(GTMaterials.Oil, GTMaterials.HeavyOil, GTMaterials.RawOil, GTMaterials.LightOil,
                GTMaterials.NaturalGas).stream().map(entry -> entry.get()).toList();
        helper.assertTrue(GTMaterialFluids.sources().stream().map(source -> source.getMaterial()).toList().equals(expected),
                "Material fluid generation changed native order or declaration identity");
        for (var material : expected) {
            var id = material.getResourceLocation();
            var fluid = material.getFluid();
            var flow = fluid.getFlowing();
            var block = fluid.defaultFluidState().createLegacyBlock();
            var bucket = fluid.getBucket();
            var phase = material == GTMaterials.NaturalGas.get() ? Phase.GAS : Phase.LIQUID;
            helper.assertTrue(material.getRegistryHolder() == FabricRegistryBootstrap.MATERIALS.getHolderOrThrow(material.getKey())
                    && material.getDustProperty() == null && material.hasFluid()
                    && material.getMaterialIconSet() == MaterialIconSet.FLUID.get()
                    && material.getFluidProperty().getPrimaryPhase() == phase
                    && material.hasFlag(Material.Flag.FLAMMABLE)
                    && material.hasFlag(Material.Flag.EXPLOSIVE) == (phase == Phase.GAS)
                    && material.hasFlag(Material.Flag.STICKY) == (phase == Phase.LIQUID)
                    && material.getMaterialRGB() == (phase == Phase.GAS ? 0xffffff : 0x0a0a0a), "Wrong declaration: " + id);
            helper.assertTrue(BuiltInRegistries.FLUID.get(id) == fluid && fluid.builtInRegistryHolder().isBound()
                    && BuiltInRegistries.FLUID.get(id.withPrefix("flowing_")) == flow && flow.builtInRegistryHolder().isBound()
                    && fluid.isSame(flow) && flow.getSource() == fluid && flow.getBucket() == bucket
                    && fluid.defaultFluidState().isSource() && fluid.defaultFluidState().getAmount() == 8
                    && !flow.defaultFluidState().isSource() && flow.defaultFluidState().getAmount() == 7,
                    "Fluid pair is not bound correctly: " + id);
            helper.assertTrue(BuiltInRegistries.BLOCK.get(id) == block.getBlock() && block.getBlock() instanceof MaterialFluidBlock
                    && BuiltInRegistries.ITEM.get(id.withSuffix("_bucket")) == bucket
                    && block.getBlock().asItem() == Items.AIR && block.getFluidState().getType() == fluid
                    && flow.getFlowing(4, true).createLegacyBlock().getValue(LiquidBlock.LEVEL) == 12
                    && block.getBlock().getDescriptionId().equals(material.getResourceLocation().toLanguageKey("material"))
                    && bucket.getDefaultInstance().getMaxStackSize() == 1 && bucket.getCraftingRemainingItem() == Items.BUCKET,
                    "Wrong block/bucket linkage or defaults: " + id);
            var variant = FluidVariant.of(fluid);
            helper.assertTrue(FluidVariantAttributes.getName(variant).equals(block.getBlock().getName())
                    && FluidVariantAttributes.getTemperature(variant) == 293
                    && FluidVariantAttributes.getViscosity(variant, helper.getLevel()) == (phase == Phase.GAS ? 200 : 2000)
                    && FluidVariantAttributes.isLighterThanAir(variant) == (phase == Phase.GAS)
                    && FluidVariantAttributes.getEmptySound(variant) == SoundEvents.BUCKET_EMPTY
                    && FluidVariantAttributes.getFillSound(variant) == SoundEvents.BUCKET_FILL,
                    "Wrong native fluid attributes: " + id);
            var tag = TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath("c", id.getPath()));
            helper.assertTrue(fluid.is(tag) && !flow.is(tag) && fluid.is(phase.tag()) && !flow.is(phase.tag())
                    && block.is(BlockTags.REPLACEABLE), "Wrong live fluid/block tag binding: " + id);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void bucketTransfer(GameTestHelper helper) {
        for (var fluid : GTMaterialFluids.sources()) {
            var slot = new SingleVariantStorage<ItemVariant>() {
                @Override protected ItemVariant getBlankVariant() { return ItemVariant.blank(); }
                @Override protected long getCapacity(ItemVariant ignored) { return 1; }
            };
            slot.variant = ItemVariant.of(Items.BUCKET);
            slot.amount = 1;
            var context = ContainerItemContext.ofSingleSlot(slot);
            var empty = context.find(FluidStorage.ITEM);
            var variant = FluidVariant.of(fluid);
            var amount = FluidConstants.BUCKET;
            helper.assertTrue(empty != null, "Missing Fabric empty bucket storage");
            try (var tx = Transaction.openOuter()) {
                helper.assertTrue(empty.insert(variant, amount - 1, tx) == 0
                        && empty.insert(variant, amount, tx) == amount && slot.variant.isOf(fluid.getBucket()),
                        "Bucket did not fill with the correct real material fluid");
            }
            helper.assertTrue(slot.variant.isOf(Items.BUCKET), "Aborted fill did not restore empty bucket");
            try (var tx = Transaction.openOuter()) {
                helper.assertTrue(empty.insert(variant, amount, tx) == amount, "Bucket failed to fill on commit");
                tx.commit();
            }
            var filled = context.find(FluidStorage.ITEM);
            helper.assertTrue(filled != null && slot.variant.isOf(fluid.getBucket()), "Filled bucket has no storage");
            try (var tx = Transaction.openOuter()) {
                helper.assertTrue(filled.extract(FluidVariant.of(Fluids.WATER), amount, tx) == 0
                        && filled.extract(variant, amount - 1, tx) == 0
                        && filled.extract(variant, amount, tx) == amount, "Bucket accepted wrong/partial drain or refused full drain");
                tx.commit();
            }
            helper.assertTrue(slot.variant.isOf(Items.BUCKET), "Drained bucket did not return the real empty item");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 30)
    public void worldFlowAndPickup(GameTestHelper helper) {
        var oil = GTMaterials.Oil.get().getFluid();
        var gas = GTMaterials.NaturalGas.get().getFluid();
        var level = helper.getLevel();
        var oilPos = helper.absolutePos(new BlockPos(2, 3, 2));
        var gasPos = helper.absolutePos(new BlockPos(4, 3, 2));
        level.setBlockAndUpdate(oilPos.below(2), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(gasPos, Blocks.STONE.defaultBlockState());
        helper.assertTrue(!gas.getBucket().emptyContents(null, level, gasPos, null), "Gas accepted a blocked placement");
        helper.assertTrue(gas.getBucket().emptyContents(null, level, gasPos.above(), null)
                && level.isEmptyBlock(gasPos.above()), "Gas bucket must vaporize, not place its well fluid block");

        helper.assertTrue(oil.getBucket().emptyContents(null, level, oilPos, null), "Oil bucket failed to place fluid");
        helper.assertTrue(level.getFluidState(oilPos).getType() == oil, "Bucket did not create the source state");
        helper.runAfterDelay(7, () -> {
            var source = level.getBlockState(oilPos);
            var flowing = level.getBlockState(oilPos.below());
            helper.assertTrue(flowing.getFluidState().getType() == oil.getFlowing()
                    && flowing.getFluidState().getValue(FlowingFluid.FALLING),
                    "No actual falling oil after the scheduled fluid tick");
            var block = (MaterialFluidBlock) source.getBlock();
            helper.assertTrue(block.pickupBlock(null, level, oilPos.below(), flowing).isEmpty(), "Flowing block filled a bucket");
            helper.assertTrue(block.pickupBlock(null, level, oilPos, source).is(oil.getBucket())
                    && level.isEmptyBlock(oilPos), "Source pickup did not return oil bucket and clear the block");
            level.setBlockAndUpdate(gasPos.above(), gas.defaultFluidState().createLegacyBlock());
            var gasBlock = level.getBlockState(gasPos.above());
            helper.assertTrue(((MaterialFluidBlock) gasBlock.getBlock()).pickupBlock(null, level, gasPos.above(), gasBlock)
                    .is(gas.getBucket()), "A real natural gas source must be collectible even though its bucket vaporizes");
            helper.succeed();
        });
    }
}
