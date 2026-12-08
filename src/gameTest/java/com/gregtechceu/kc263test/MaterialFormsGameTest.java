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
import java.util.Map;
import java.util.TreeSet;

final class MaterialFormsGameTest {

    private static final Identifier TEST_ID = GTCEu.id("kc263test:material_forms");
    private static final TagKey<Fluid> LIQUIDS = TagKey.create(Registries.FLUID, GTCEu.id("c:liquid"));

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
        verifyBatch(test);
        test.succeed();
    }

    private static void verifyBatch(GameTestHelper test) {
        var variants = new TreeSet<Identifier>();
        var types = new TreeSet<Identifier>();
        var buckets = new TreeSet<Identifier>();
        var gases = new TreeSet<Identifier>();
        for (var material : GTRegistries.MATERIALS) {
            if (!GTCEu.MOD_ID.equals(material.getModid()) || !material.hasProperty(PropertyKey.FLUID)) continue;
            var id = material.getResourceLocation();
            var movingId = GTCEu.id("flowing_" + id.getPath());
            var bucketId = GTCEu.id(id.getPath() + "_bucket");
            var still = BuiltInRegistries.FLUID.get(id).orElseThrow();
            var moving = BuiltInRegistries.FLUID.get(movingId).orElseThrow();
            var bucket = BuiltInRegistries.ITEM.getValue(bucketId);
            var type = NeoForgeRegistries.FLUID_TYPES.getValue(id);
            var property = material.getPropertyOrThrow(PropertyKey.FLUID);
            var key = property.getPrimaryKey();
            boolean gas = key == FluidStorageKeys.GAS;
            test.assertTrue(gas || key == FluidStorageKeys.LIQUID, "wrong phase for " + id);
            test.assertTrue(still.value() instanceof GTFluid s && moving.value() instanceof GTFluid m
                    && s.getStorageKey() == key && m.getStorageKey() == key
                    && s == material.getFluid() && s == material.getFluid(key)
                    && material.getFluid(gas ? FluidStorageKeys.LIQUID : FluidStorageKeys.GAS) == null
                    && s.getSource() == s && s.getFlowing() == m && m.getSource() == s && m.getFlowing() == m
                    && s.getFluidType() == type && m.getFluidType() == type
                    && s.defaultFluidState().isSource() && !m.defaultFluidState().isSource()
                    && s.defaultFluidState().createLegacyBlock().isAir() && m.defaultFluidState().createLegacyBlock().isAir()
                    && s.getBucket() == bucket && m.getBucket() == bucket && type.getDensity() == (gas ? -100 : 1000),
                    "wrong family, phase, type, placement or bucket for " + id);
            var contained = FluidUtil.getFirstStackContained(new ItemStack(bucket));
            test.assertTrue(bucket instanceof GTBucketItem b && b.getContent() == still.value()
                    && contained.getFluid() == still.value() && contained.getAmount() == FluidType.BUCKET_VOLUME,
                    "wrong bucket capability for " + id);
            var common = TagKey.create(Registries.FLUID, GTCEu.id("c:" + id.getPath()));
            var tagged = BuiltInRegistries.FLUID.get(common).orElseThrow();
            test.assertTrue(tagged.size() == 1 && tagged.get(0).value() == still.value()
                    && still.is(Tags.Fluids.GASEOUS) == gas && !moving.is(Tags.Fluids.GASEOUS)
                    && still.is(LIQUIDS) != gas && !moving.is(LIQUIDS), "wrong tags for " + id);
            variants.add(id);
            variants.add(movingId);
            buckets.add(bucketId);
            types.add(id);
            if (gas) gases.add(id);
        }
        test.assertTrue(gtIds(BuiltInRegistries.FLUID).equals(variants)
                && gtIds(NeoForgeRegistries.FLUID_TYPES).equals(types), "unbound GT fluid or type");
        var nativeBuckets = gtIds(BuiltInRegistries.ITEM);
        nativeBuckets.removeIf(id -> !(BuiltInRegistries.ITEM.getValue(id) instanceof GTBucketItem));
        test.assertTrue(nativeBuckets.equals(buckets), "unbound GT bucket");
        var carbon = NeoForgeRegistries.FLUID_TYPES.getValue(GTCEu.id("carbon"));
        test.assertTrue(carbon != null && carbon.getTemperature() == 4600 && carbon.getDensity() == 1000
                && carbon.getLightLevel() == 10 && carbon.getViscosity() == 1000, "pinned Carbon liquid defaults");
        var glue = NeoForgeRegistries.FLUID_TYPES.getValue(GTCEu.id("glue"));
        test.assertTrue(glue != null && glue.getTemperature() == 293 && glue.getLightLevel() == 0
                && glue.getViscosity() == 2000, "pinned Glue sticky liquid defaults");
        var bismuth = GTCEu.id("bismuth");
        test.assertTrue(types.contains(bismuth) && !gases.contains(bismuth)
                && NeoForgeRegistries.FLUID_TYPES.getValue(bismuth).getTemperature() == 545,
                "Bismuth storage addition must expose the pinned 545 K liquid family");
        Map.of("antimony", 904, "gallium", 303, "indium", 430, "tantalum", 3290, "zinc", 693,
                "indium_gallium_phosphide", 350).forEach((id, kelvin) -> {
                    var key = GTCEu.id(id);
                    test.assertTrue(types.contains(key) && !gases.contains(key)
                            && NeoForgeRegistries.FLUID_TYPES.getValue(key).getTemperature() == kelvin,
                            "Wrong liquid temperature for " + key);
                });
        GTCEu.LOGGER.info("KC263_FLUID_BATCH gas={} liquid={} variants={} types={} buckets={}", gases.size(),
                types.size() - gases.size(), variants.size(), types.size(), buckets.size());
        GTCEu.LOGGER.info("KC263_FLUID_BATCH_IDS sources={} gases={}", types, gases);
    }

    private static TreeSet<Identifier> gtIds(net.minecraft.core.Registry<?> registry) {
        var ids = new TreeSet<>(registry.keySet());
        ids.removeIf(id -> !GTCEu.MOD_ID.equals(id.getNamespace()));
        return ids;
    }
}
