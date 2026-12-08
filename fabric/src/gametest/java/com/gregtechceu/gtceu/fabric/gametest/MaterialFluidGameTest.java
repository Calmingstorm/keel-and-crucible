package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidProperty;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidProperty.Phase;
import com.gregtechceu.gtceu.api.fluids.FluidBuilder;
import com.gregtechceu.gtceu.api.fluids.FluidState;
import com.gregtechceu.gtceu.api.fluids.GTFluid;
import com.gregtechceu.gtceu.api.fluids.attribute.FluidAttributes;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKeys;
import com.gregtechceu.gtceu.common.block.MaterialFluidBlock;
import com.gregtechceu.gtceu.common.data.GTMaterialFluids;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.registry.FuelRegistry;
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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayList;
import java.util.List;

public final class MaterialFluidGameTest implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE)
    public void materialFluidBindings(GameTestHelper helper) {
        var expected = List.of(GTMaterials.Oil, GTMaterials.HeavyOil, GTMaterials.RawOil, GTMaterials.LightOil,
                GTMaterials.NaturalGas).stream().map(entry -> entry.get()).toList();
        helper.assertTrue(GTMaterialFluids.sources().stream().map(source -> source.getMaterial())
                        .filter(expected::contains).toList().equals(expected),
                "Material fluid generation changed native order or declaration identity");
        for (var material : expected) {
            var id = material.getResourceLocation();
            var fluid = gtFluid(material);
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
    public void expandedFluidCatalog(GameTestHelper helper) {
        var sources = GTMaterialFluids.sources();
        var creosote = gtFluid(GTMaterials.Creosote.get());
        var worldBlocks = List.of(creosote, gtFluid(GTMaterials.Oil.get()), gtFluid(GTMaterials.HeavyOil.get()),
                gtFluid(GTMaterials.RawOil.get()), gtFluid(GTMaterials.LightOil.get()), gtFluid(GTMaterials.NaturalGas.get()));
        helper.assertTrue(sources.size() > 74 && sources.contains(gtFluid(GTMaterials.Steam.get()))
                && sources.contains(gtFluid(GTMaterials.WoodGas.get())) && sources.contains(gtFluid(GTMaterials.CoalTar.get()))
                && sources.stream().filter(GTFluid::hasBlock).toList().containsAll(worldBlocks),
                "An existing material fluid or world block is missing");
        for (var source : sources) {
            var material = source.getMaterial();
            var id = source.builtInRegistryHolder().key().location();
            var flowing = source.getFlowing();
            var bucket = source.getBucket();
            var tag = TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath("c", id.getPath()));
            helper.assertTrue(material.getRegistryHolder().isBound() && material.getFluid(source.getStorageKey()) == source
                    && BuiltInRegistries.FLUID.get(id) == source && source.builtInRegistryHolder().isBound()
                    && BuiltInRegistries.FLUID.get(id.withPrefix("flowing_")) == flowing && flowing.builtInRegistryHolder().isBound()
                    && source.defaultFluidState().isSource() && source.defaultFluidState().getAmount() == 8
                    && !flowing.defaultFluidState().isSource() && flowing.defaultFluidState().getAmount() == 7
                    && flowing.getSource() == source && flowing.getBucket() == bucket
                    && BuiltInRegistries.ITEM.get(id.withSuffix("_bucket")) == bucket
                    && source.is(tag) && !flowing.is(tag) && source.is(source.getPhase().tag())
                    && !flowing.is(source.getPhase().tag()), "Wrong material, paired fluids, bucket or tags: " + id);
            var blockState = source.defaultFluidState().createLegacyBlock();
            if (source.hasBlock()) {
                helper.assertTrue(blockState.getBlock() instanceof MaterialFluidBlock
                        && BuiltInRegistries.BLOCK.get(id) == blockState.getBlock()
                        && blockState.getFluidState().getType() == source
                        && (!worldBlocks.contains(source) || blockState.is(BlockTags.REPLACEABLE) == (source != creosote)),
                        "Wrong world block: " + id);
            } else {
                helper.assertTrue(blockState.isAir() && flowing.defaultFluidState().createLegacyBlock().isAir()
                        && !BuiltInRegistries.BLOCK.containsKey(id), "Invented a world block: " + id);
            }
        }
        var woodGas = gtFluid(GTMaterials.WoodGas.get());
        var coalTar = gtFluid(GTMaterials.CoalTar.get());
        var biomass = gtFluid(GTMaterials.Biomass.get());
        var hotGas = gtFluid(GTMaterials.HydroCrackedEthane.get());
        var hotLiquid = gtFluid(GTMaterials.LightlyHydroCrackedHeavyFuel.get());
        helper.assertTrue(woodGas.getStillTexture().getPath().equals("block/material_sets/dull/gas")
                && woodGas.getTintColor() == 0xffdecd87 && woodGas.getMaterial().getLayerARGB(1) == 0xffdeb287
                && coalTar.getStillTexture().getPath().equals("block/material_sets/fluid/liquid")
                && coalTar.getTintColor() == 0xff1a1a1a && coalTar.getViscosity() == 2000
                && biomass.getStillTexture().getPath().equals("block/fluids/fluid.biomass") && biomass.getTintColor() == -1
                && FluidVariantAttributes.getTemperature(FluidVariant.of(GTMaterials.FermentedBiomass.get().getFluid())) == 300
                && FluidVariantAttributes.getTemperature(FluidVariant.of(hotGas.getFlowing())) == 775
                && FluidVariantAttributes.getTemperature(FluidVariant.of(hotLiquid)) == 775
                && FluidVariantAttributes.isLighterThanAir(FluidVariant.of(hotGas))
                && !FluidVariantAttributes.isLighterThanAir(FluidVariant.of(hotLiquid))
                && hotLiquid.getMaterial().hasFlag(Material.Flag.FLAMMABLE), "Native builder metadata was lost");
        var acid = gtFluid(GTMaterials.IndiumConcentrate.get());
        List<Component> lines = new ArrayList<>();
        acid.getBucket().appendHoverText(acid.getBucket().getDefaultInstance(), Item.TooltipContext.EMPTY,
                lines, TooltipFlag.NORMAL);
        helper.assertTrue(acid.getAttributes().equals(List.of(FluidAttributes.ACID))
                && acid.getFlowing().getAttributes().equals(acid.getAttributes()) && coalTar.getAttributes().isEmpty()
                && lines.contains(Component.translatable("gtceu.fluid.type_acid.tooltip")), "Native acid attribute was lost");
        helper.assertTrue(creosote.getBurnTime() == 6400 && creosote.getFlowing().getBurnTime() == 6400
                && Integer.valueOf(6400).equals(FuelRegistry.INSTANCE.get(creosote.getBucket()))
                && coalTar.getBurnTime() == 0, "Only the declared creosote bucket is fuel");

        var level = helper.getLevel();
        var air = helper.absolutePos(new BlockPos(2, 3, 2));
        level.setBlockAndUpdate(air, Blocks.AIR.defaultBlockState());
        helper.assertTrue(!woodGas.getBucket().emptyContents(null, level, air, null)
                && !coalTar.getBucket().emptyContents(null, level, air, null) && level.isEmptyBlock(air),
                "A blockless fluid should not create a block or vaporize in air");
        helper.assertTrue(creosote.getBucket().emptyContents(null, level, air, null)
                && level.getFluidState(air).getType() == creosote, "Creosote failed to place its native block");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    @SuppressWarnings("deprecation") // Verify the native MOLTEN lookup alias.
    public void elementalFluidPhases(GameTestHelper helper) {
        var oxygen = GTMaterials.Oxygen.get();
        var gas = gtFluid(oxygen);
        var liquid = (GTFluid) oxygen.getFluid(FluidStorageKeys.LIQUID);
        var plasma = (GTFluid) oxygen.getFluid(FluidStorageKeys.PLASMA);
        helper.assertTrue(oxygen.getFluidProperty().getPrimaryKey() == FluidStorageKeys.GAS
                && oxygen.getFluid(FluidStorageKeys.GAS) == gas && oxygen.getFluid(FluidStorageKeys.MOLTEN) == liquid
                && !gas.isSame(liquid) && !gas.isSame(plasma) && !liquid.isSame(plasma), "Wrong Oxygen phase identity or primary selection");
        helper.assertTrue(gas.getState() == FluidState.GAS && gas.getTemperature() == 293 && gas.getDensity() == -100
                && gas.getViscosity() == 200 && gas.getTintColor() == 0xff4cc3ff && gas.getLuminosity() == 0
                && gas.getTranslationKey().equals("gtceu.fluid.gas_generic"), "Wrong Oxygen gas metadata");
        helper.assertTrue(liquid.getState() == FluidState.LIQUID && liquid.getTemperature() == 85 && liquid.getDensity() == 1000
                && liquid.getViscosity() == 1000 && liquid.getTintColor() == 0xff6688dd && liquid.getLuminosity() == 0
                && liquid.getTranslationKey().equals("gtceu.fluid.liquid_generic")
                && liquid.is(FluidStorageKeys.MOLTEN.getExtraTag()), "Wrong liquid oxygen metadata or molten tag");
        helper.assertTrue(plasma.getState() == FluidState.PLASMA && plasma.getTemperature() == 10293 && plasma.getDensity() == -100000
                && plasma.getViscosity() == 10 && plasma.getTintColor() == 0xff4cc3ff && plasma.getLuminosity() == 15
                && plasma.getTranslationKey().equals("gtceu.fluid.plasma")
                && plasma.getStillTexture().getPath().equals("block/material_sets/dull/plasma"), "Wrong Oxygen plasma metadata");
        var admitted = List.of(GTMaterials.Argon.get(), GTMaterials.Helium.get(), GTMaterials.Helium3.get(),
                GTMaterials.Nitrogen.get(), oxygen);
        var expected = List.of("argon", "argon_plasma", "helium", "liquid_helium", "helium_plasma", "helium_3",
                "nitrogen", "nitrogen_plasma", "oxygen", "liquid_oxygen", "oxygen_plasma");
        var ordered = GTMaterialFluids.sources().stream().filter(fluid -> admitted.contains(fluid.getMaterial())).toList();
        helper.assertTrue(ordered.stream().map(fluid -> BuiltInRegistries.FLUID.getKey(fluid).getPath()).toList().equals(expected),
                "Elemental phases are not in native registration order");
        int priorFluid = -1;
        int priorBucket = -1;
        for (var source : ordered) {
            int sourceId = BuiltInRegistries.FLUID.getId(source);
            int bucketId = BuiltInRegistries.ITEM.getId(source.getBucket());
            helper.assertTrue(sourceId > priorFluid && BuiltInRegistries.FLUID.getId(source.getFlowing()) == sourceId + 1
                    && bucketId > priorBucket, "A real elemental fluid pair or bucket is out of native relative order");
            priorFluid = sourceId;
            priorBucket = bucketId;
        }
        var helium = GTMaterials.Helium.get();
        var liquidHelium = (GTFluid) helium.getFluid(FluidStorageKeys.LIQUID);
        helper.assertTrue(liquidHelium.getTemperature() == 4 && liquidHelium.getTintColor() == 0xfffcff90
                && gtFluid(helium).getTintColor() == -1 && gtFluid(helium).getStillTexture().getPath().equals("block/fluids/fluid.helium"),
                "Wrong Helium custom still or cryogenic metadata");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void vanillaFluidAliases(GameTestHelper helper) {
        assertVanillaAlias(helper, GTMaterials.Water.get(), Fluids.WATER, Items.WATER_BUCKET);
        assertVanillaAlias(helper, GTMaterials.Lava.get(), Fluids.LAVA, Items.LAVA_BUCKET);
        helper.succeed();
    }

    @SuppressWarnings("deprecation")
    private static void assertVanillaAlias(GameTestHelper helper, Material material, FlowingFluid source, Item bucket) {
        var id = material.getResourceLocation();
        helper.assertTrue(material.getFluid() == source && material.getFluid(FluidStorageKeys.LIQUID) == source
                && material.getFluid(FluidStorageKeys.MOLTEN) == source && source.getBucket() == bucket
                && FluidVariant.of(source.getFlowing()).isOf(source) && source.is(FluidState.LIQUID.getTagKey())
                && source.is(FluidStorageKeys.MOLTEN.getExtraTag()) && !BuiltInRegistries.FLUID.containsKey(id)
                && !BuiltInRegistries.FLUID.containsKey(id.withPrefix("flowing_"))
                && !BuiltInRegistries.ITEM.containsKey(id.withSuffix("_bucket")) && !BuiltInRegistries.BLOCK.containsKey(id),
                "Vanilla alias was not bound in place: " + id);
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void phaseDefinitionsAreSealed(GameTestHelper helper) {
        var builder = new FluidBuilder().temperature(85);
        var property = new FluidProperty();
        property.enqueueRegistration(FluidStorageKeys.LIQUID, builder);
        builder.temperature(1234).name("unexpected");
        property.freezeDefinition();
        var definition = property.getDefinition(FluidStorageKeys.LIQUID);
        helper.assertTrue(definition.temperature() == 85 && definition.name() == null
                && property.getPrimaryKey() == FluidStorageKeys.LIQUID && property.get(FluidStorageKeys.LIQUID) == null,
                "A retained builder changed the declaration or a source was bound prematurely");
        try {
            property.enqueueRegistration(FluidStorageKeys.PLASMA, new FluidBuilder());
        } catch (IllegalStateException expected) {
            helper.succeed();
            return;
        }
        helper.fail("Frozen fluid definitions accepted another phase");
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
            var variant = FluidVariant.of(fluid.getFlowing());
            helper.assertTrue(variant.equals(FluidVariant.of(fluid)), "Transfer did not normalize the flowing fluid to its source");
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
        var oil = gtFluid(GTMaterials.Oil.get());
        var gas = gtFluid(GTMaterials.NaturalGas.get());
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

    private static GTFluid gtFluid(Material material) { return (GTFluid) material.getFluid(); }
}
