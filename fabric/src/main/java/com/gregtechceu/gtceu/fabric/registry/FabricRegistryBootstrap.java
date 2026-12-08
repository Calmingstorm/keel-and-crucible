package com.gregtechceu.gtceu.fabric.registry;

import com.gregtechceu.gtceu.api.data.chemical.Element;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.MaterialLifecycle;
import com.gregtechceu.gtceu.api.data.chemical.material.MaterialRegistration;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.common.data.GTCasingBlocks;
import com.gregtechceu.gtceu.common.data.GTDimensionMarkers;
import com.gregtechceu.gtceu.common.data.GTElements;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterialFluids;
import com.gregtechceu.gtceu.common.data.GTMaterialBlocks;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTParticleTypes;
import com.gregtechceu.gtceu.common.data.GTRecipeConditions;
import com.gregtechceu.gtceu.common.data.GTRecipeSerializers;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.common.data.GTSoundEntries;
import com.gregtechceu.gtceu.common.data.GTTagPrefixes;
import com.gregtechceu.gtceu.common.data.GTValueProviderTypes;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.gregtechceu.gtceu.common.data.loot.GTLootConditions;
import com.gregtechceu.gtceu.common.data.worldgen.GTFeatures;
import com.gregtechceu.gtceu.common.data.worldgen.GTPlacementModifiers;
import com.gregtechceu.gtceu.common.fluid.potion.PotionFluid;
import com.gregtechceu.gtceu.common.item.ProgrammedCircuitItem;
import com.gregtechceu.gtceu.common.item.armor.GTArmorMaterials;
import com.gregtechceu.gtceu.data.recipe.GTIngredientTypes;
import com.gregtechceu.gtceu.fabric.GTFabric;

import net.fabricmc.fabric.api.event.registry.FabricRegistryBuilder;
import net.fabricmc.fabric.api.event.registry.RegistryAttribute;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;

/** Owns the registration lifecycle for the projected production slice. Called before registry freeze. */
public final class FabricRegistryBootstrap {

    public static final ResourceKey<Registry<Element>> ELEMENT = key("element");
    public static final ResourceKey<Registry<TagPrefix>> TAG_PREFIX = key("tag_prefix");
    public static final ResourceKey<Registry<MaterialIconSet>> MATERIAL_ICON_SET = key("material_icon_set");
    public static final ResourceKey<Registry<Material>> MATERIAL = key("material");
    public static final ResourceKey<Registry<MachineDefinition>> MACHINE = key("machine");

    // Create the real registries in native relative order. Unported registries must not exist as empty stand-ins.
    public static final Registry<Element> ELEMENTS = synced(ELEMENT);
    public static final Registry<TagPrefix> TAG_PREFIXES = synced(TAG_PREFIX);
    public static final Registry<MaterialIconSet> MATERIAL_ICON_SETS = synced(MATERIAL_ICON_SET);
    public static final Registry<Material> MATERIALS = synced(MATERIAL);
    public static final Registry<MachineDefinition> MACHINES = synced(MACHINE);
    public static final FabricRegistrations REGISTRATIONS = new FabricRegistrations(GTFabric.MOD_ID);
    public static final FabricMachineRegistrate MACHINE_REGISTRATE = new FabricMachineRegistrate(REGISTRATIONS, MACHINES);

    private FabricRegistryBootstrap() {}

    public static void initialize() {
        // Force declaration before sealing. Later content must declare in dependency order here.
        GTElements.init();
        GTTagPrefixes.init();
        MaterialIconSet.init();
        GTMaterials.init();
        GTSoundEntries.init();
        GTCasingBlocks.init();
        GTDimensionMarkers.init();
        PotionFluid.init();
        GTArmorMaterials.init();
        GTParticleTypes.init();
        GTValueProviderTypes.init();
        GTDataComponents.init();
        GTLootConditions.init();
        GTFeatures.init();
        GTPlacementModifiers.init();
        GTIngredientTypes.init();
        GTRecipeSerializers.init();
        GTRecipeConditions.init();
        GTRecipeTypes.init();
        FabricLaserPipes.init();
        GTMachines.init();
        FabricEnergyConverters.init();
        FabricEnergyRouting.init();
        ProgrammedCircuitItem.init();
        REGISTRATIONS.registerAll();
        MaterialRegistration.registerAddons();
        var materialDeclarations = new ArrayList<Material>();
        MATERIALS.forEach(materialDeclarations::add);
        MaterialLifecycle.finalizeMaterials(materialDeclarations, ignored -> GTMaterials.modifyMaterials());
        TAG_PREFIXES.forEach(TagPrefix::freezeDefinition);
        FabricLaserPipes.bindLookup();
        MACHINE_REGISTRATE.bindLookups();
        FabricEnergyConverters.bindLookup();
        FabricEnergyRouting.bindLookup();
        GTMaterialFluids.registerMaterialFluids();
        GTMaterialItems.generateMaterialItems();
        GTMaterialBlocks.generateMaterialBlocks();
        PotionFluid.registerTransfer();
        GTDimensionMarkers.registerVanillaMarkers();
        FabricBiomeFeatures.initialize();
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(GTFabric.MOD_ID, path);
    }

    private static <T> ResourceKey<Registry<T>> key(String path) {
        return ResourceKey.createRegistryKey(id(path));
    }

    private static <T> Registry<T> synced(ResourceKey<Registry<T>> key) {
        return FabricRegistryBuilder.createSimple(key).attribute(RegistryAttribute.SYNCED).buildAndRegister();
    }

    public static FabricRegistrations.Entry<Element, Element> element(String name, long protons, long neutrons,
                                                                      double halfLifeSeconds, @Nullable String decayTo,
                                                                      String displayName, String symbol, boolean isotope) {
        // Native GTRegistrate takes a display name but stores the registry path in Element.name().
        return REGISTRATIONS.defer(ELEMENTS, name,
                () -> new Element(protons, neutrons, halfLifeSeconds, decayTo, name, symbol, isotope));
    }

    public static FabricRegistrations.Entry<Element, Element> element(String name, long protons, long neutrons,
                                                                      double halfLifeSeconds, String displayName,
                                                                      String symbol, boolean isotope) {
        return element(name, protons, neutrons, halfLifeSeconds, null, displayName, symbol, isotope);
    }

    public static FabricRegistrations.Entry<Element, Element> element(String name, long protons, long neutrons,
                                                                      String displayName, String symbol, boolean isotope) {
        return element(name, protons, neutrons, -1, null, displayName, symbol, isotope);
    }

    public static FabricRegistrations.Entry<Element, Element> element(String name, long protons, long neutrons,
                                                                      String displayName, String symbol) {
        return element(name, protons, neutrons, -1, null, displayName, symbol, false);
    }

    public static FabricRegistrations.Entry<MaterialIconSet, MaterialIconSet> materialIconSet(String name) {
        return REGISTRATIONS.defer(MATERIAL_ICON_SETS, name, () -> new MaterialIconSet(id(name)));
    }

    public static FabricRegistrations.Entry<MaterialIconSet, MaterialIconSet> materialIconSet(String name,
            @Nullable FabricRegistrations.Entry<MaterialIconSet, MaterialIconSet> parent) {
        return REGISTRATIONS.defer(MATERIAL_ICON_SETS, name,
                () -> new MaterialIconSet(id(name), parent == null ? null : parent.holder(), parent == null));
    }
}
