package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.fluids.GTFluid;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKey;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKeys;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.common.data.GTElements;
import com.gregtechceu.gtceu.common.item.GTBucketItem;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;

import java.util.List;

final class MaterialFormsGameTest {

    private static final Identifier TEST_ID = GTCEu.id("kc263test:material_forms");

    private MaterialFormsGameTest() {}

    static void register(IEventBus bus) {
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION,
                entries -> entries.register(TEST_ID, MaterialFormsGameTest::test)));
    }

    private static void test(GameTestHelper test) {
        var neonId = GTCEu.id("neon");
        var flowingId = GTCEu.id("flowing_neon");
        var material = GTRegistries.MATERIALS.get(neonId).orElseThrow().value();
        var property = material.getPropertyOrThrow(PropertyKey.FLUID);
        test.assertTrue(material.getElement() == GTElements.Ne.value() && material.getChemicalFormula().equals("Ne")
                && material.getMaterialRGB() == 0xfab4b4, "wrong Neon element, formula or color");
        test.assertTrue(property.getPrimaryKey() == FluidStorageKeys.GAS
                && material.getFluid(new FluidStorageKey(GTCEu.id("liquid"))) == null
                && material.getFluid(new FluidStorageKey(GTCEu.id("plasma"))) == null, "Neon must be GAS-only");

        var nativeFluidIds = BuiltInRegistries.FLUID.keySet().stream()
                .filter(id -> GTCEu.MOD_ID.equals(id.getNamespace())).sorted().toList();
        test.assertTrue(nativeFluidIds.equals(List.of(flowingId, neonId)), "unexpected GT fluid IDs: " + nativeFluidIds);
        var sourceHolder = BuiltInRegistries.FLUID.get(neonId).orElseThrow();
        var flowingHolder = BuiltInRegistries.FLUID.get(flowingId).orElseThrow();
        var source = sourceHolder.value();
        var flowing = flowingHolder.value();
        test.assertTrue(material.getFluid() == source && material.getFluid(FluidStorageKeys.GAS) == source,
                "Neon material lookups did not resolve the registered source");
        test.assertTrue(source instanceof GTFluid && flowing instanceof GTFluid, "Neon variants must be material GTFluid instances");
        test.assertTrue(source instanceof BaseFlowingFluid still && flowing instanceof BaseFlowingFluid moving
                && still.getSource() == source && still.getFlowing() == flowing
                && moving.getSource() == source && moving.getFlowing() == flowing
                && source.defaultFluidState().isSource() && !flowing.defaultFluidState().isSource(),
                "Neon source and flowing variants do not form one NeoForge fluid family");

        var nativeTypeIds = NeoForgeRegistries.FLUID_TYPES.keySet().stream()
                .filter(id -> GTCEu.MOD_ID.equals(id.getNamespace())).sorted().toList();
        test.assertTrue(nativeTypeIds.equals(List.of(neonId)), "unexpected GT fluid type IDs: " + nativeTypeIds);
        var type = NeoForgeRegistries.FLUID_TYPES.get(neonId).orElseThrow().value();
        test.assertTrue(source.getFluidType() == type && flowing.getFluidType() == type,
                "Neon variants must share the registered gtceu:neon fluid type");
        test.assertTrue(type.getTemperature() == 293 && type.getDensity() == -100
                && type.getViscosity() == 200 && type.getLightLevel() == 0, "wrong native gas properties");

        var bucket = BuiltInRegistries.ITEM.get(GTCEu.id("neon_bucket")).orElseThrow().value();
        ItemStack bucketStack = new ItemStack(bucket);
        test.assertTrue(bucket instanceof GTBucketItem gtBucket && gtBucket.getContent() == source
                && source.getBucket() == bucket && flowing.getBucket() == bucket
                && bucketStack.getMaxStackSize() == 1, "wrong Neon bucket or fluid binding");
        var contained = FluidUtil.getFirstStackContained(bucketStack);
        test.assertTrue(contained.getFluid() == source && contained.getAmount() == FluidType.BUCKET_VOLUME,
                "the NeoForge bucket capability must expose one bucket of the Neon source");
        test.assertTrue(!BuiltInRegistries.BLOCK.containsKey(neonId) && !BuiltInRegistries.BLOCK.containsKey(flowingId)
                && source.defaultFluidState().createLegacyBlock().isAir()
                && flowing.defaultFluidState().createLegacyBlock().isAir(), "Neon must not have a fluid block");

        // Upstream's material fluid tag hook adds the registered source, not its flowing variant.
        TagKey<Fluid> neonTag = TagKey.create(Registries.FLUID, GTCEu.id("c:neon"));
        var tagged = BuiltInRegistries.FLUID.get(neonTag).orElseThrow();
        test.assertTrue(tagged.size() == 1 && tagged.get(0).value() == source,
                "c:neon must contain only the gtceu:neon source");
        test.assertTrue(sourceHolder.is(Tags.Fluids.GASEOUS) && !flowingHolder.is(Tags.Fluids.GASEOUS),
                "c:gaseous must have the Neon source but not its flowing variant");
        test.succeed();
    }
}
