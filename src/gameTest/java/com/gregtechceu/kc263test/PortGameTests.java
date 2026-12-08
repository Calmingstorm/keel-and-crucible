package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.api.registry.registrate.GTRegistrate;
import com.gregtechceu.gtceu.common.data.GTElements;
import com.gregtechceu.gtceu.core.mixins.BlockStateAccessor;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.ArrayList;
import java.util.List;

@Mod(PortGameTests.MOD_ID)
public final class PortGameTests {

    public static final String MOD_ID = "kc263test";
    private static final List<Identifier> REGISTRY_EVENTS = new ArrayList<>();

    public PortGameTests(IEventBus bus) {
        // This is a distinct mod ordered after gtceu, not a GT-bus stand-in.
        var addon = GTRegistrate.create(MOD_ID, false);
        addon.registerEventListeners(bus);
        addon.element("sodium", 11, 12, "Addon Sodium", "Na", true);
        MaterialFoundationGameTest.register(bus, addon);
        FurnaceRecipeGameTests.register(bus, addon);
        RecyclingRecipeGameTest.register(bus);
        MaterialCatalogGameTest.register(bus);
        MaterialFormsGameTest.register(bus);
        MaterialStorageGameTest.register(bus);
        RegistrateGameTests.register(bus);
        RecipeCodecGameTests.register(bus);
        RecipeReloadGameTests.register(bus);
        RecipeLookupGameTests.register(bus);
        PersistenceGameTests.register(bus);
        TransferGameTests.register(bus);
        ConfigurationGameTests.register(bus);
        bus.addListener(PortGameTests::register);
    }

    private static void register(RegisterEvent event) {
        REGISTRY_EVENTS.add(event.getRegistryKey().identifier());
        event.register(Registries.TEST_FUNCTION, entries -> entries.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "bootstrap"), PortGameTests::bootstrap));
    }

    private static void bootstrap(GameTestHelper test) {
        test.assertTrue(GTCEu.id("bootstrap").toString().equals("gtceu:bootstrap"),
                "K&C must keep the gtceu registry namespace");
        var addonId = GTCEu.id("kc263test:sodium");
        test.assertTrue(addonId.toString().equals("kc263test:sodium") && GTCEu.id(":sodium").equals(GTCEu.id("sodium")),
                "qualified addon IDs must retain their namespace; a leading separator uses gtceu");
        test.assertTrue(GTCEu.id("maragingSteel300").toString().equals("gtceu:maraging_steel_300"),
                "legacy ID normalization changed");
        test.assertTrue(GTCEu.GTCEU_ID.encodeStart(JsonOps.INSTANCE, addonId).getOrThrow()
                .equals(new JsonPrimitive("kc263test:sodium")) &&
                GTCEu.GTCEU_ID.parse(JsonOps.INSTANCE, new JsonPrimitive("sodium")).getOrThrow().equals(GTCEu.id("sodium")),
                "the GT identifier codec changed qualified or short GT IDs");
        var expected = List.of(GTRegistries.Keys.ELEMENT.identifier(), GTRegistries.Keys.TAG_PREFIX.identifier(),
                GTRegistries.Keys.MATERIAL_ICON_SET.identifier(), GTRegistries.Keys.MATERIAL.identifier(),
                Registries.ATTRIBUTE.identifier(), Registries.DATA_COMPONENT_TYPE.identifier(),
                Registries.PARTICLE_TYPE.identifier(), Registries.FLUID.identifier(), Registries.BLOCK.identifier(),
                Registries.ITEM.identifier(), NeoForgeRegistries.Keys.FLUID_TYPES.identifier());
        var observed = REGISTRY_EVENTS.stream().filter(expected::contains).toList();
        test.assertTrue(observed.equals(expected), "registration events missing, duplicated or out of order: " + observed);
        test.assertTrue(BuiltInRegistries.REGISTRY.getValue(GTRegistries.Keys.ELEMENT.identifier()) == GTRegistries.ELEMENTS
                && BuiltInRegistries.REGISTRY.getValue(GTRegistries.Keys.MATERIAL_ICON_SET.identifier()) == GTRegistries.MATERIAL_ICON_SETS,
                "actual GT registries were not installed in the loader root");
        test.assertTrue(GTElements.Na.isBound() && GTElements.Na.value().symbol().equals("Na")
                && GTRegistries.ELEMENTS.getValue(GTCEu.id("sodium")) == GTElements.Na.value(),
                "the original sodium element is not a canonical bound entry");
        var addonElement = GTRegistries.ELEMENTS.get(addonId).orElseThrow();
        test.assertTrue(addonElement.isBound() && addonElement.value().isIsotope()
                && addonElement.value() != GTElements.Na.value(), "separate addon element lost its canonical namespace or identity");
        test.assertTrue(MaterialIconSet.METALLIC.isBound() && MaterialIconSet.METALLIC.value().parentIconset == MaterialIconSet.DULL
                && MaterialIconSet.DULL.isBound() && MaterialIconSet.DULL.value().isRootIconset,
                "the native metallic/dull icon-set holder chain is not bound");
        var materials = BuiltInRegistries.REGISTRY.getValue(GTCEu.id("material"));
        GTCEu.LOGGER.info("KC263_REGISTRY_COUNTS blocks={} items={} fluids={} materials={} components={} tabs={} elements={} icon_sets={}",
                gtCount(BuiltInRegistries.BLOCK), gtCount(BuiltInRegistries.ITEM), gtCount(BuiltInRegistries.FLUID),
                materials == null ? 0 : gtCount(materials), gtCount(BuiltInRegistries.DATA_COMPONENT_TYPE),
                gtCount(BuiltInRegistries.CREATIVE_MODE_TAB), gtCount(GTRegistries.ELEMENTS), gtCount(GTRegistries.MATERIAL_ICON_SETS));
        GTCEu.LOGGER.info("KC263_REGISTRY_ORDER {}", observed);
        for (var registry : List.<Registry<?>>of(GTRegistries.ELEMENTS, GTRegistries.MATERIAL_ICON_SETS)) {
            GTCEu.LOGGER.info("KC263_NATIVE_IDS {} {}", registry.key().identifier(), registry.keySet().stream()
                    .filter(id -> id.getNamespace().equals(GTCEu.MOD_ID)).sorted().map(Identifier::toString).toList());
        }
        var state = Blocks.STONE.defaultBlockState();
        test.assertTrue(((BlockStateAccessor) state).gtceu$getDefaultMapColor() == MapColor.STONE,
                "the required K&C accessor did not read the named mapColor field");
        var entity = new ItemEntity(test.getLevel(), 0, 0, 0, new ItemStack(Items.STICK));
        entity.setPickUpDelay(37);
        test.assertTrue(entity.pickupDelay == 37, "the named K&C access transformer was not applied at runtime");
        test.succeed();
    }

    private static long gtCount(Registry<?> registry) {
        return registry.keySet().stream().filter(id -> id.getNamespace().equals(GTCEu.MOD_ID)).count();
    }
}
