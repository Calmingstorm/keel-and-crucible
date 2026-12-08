package com.gregtechceu.gtceu.common;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.event.PostMaterialEvent;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.common.block.ElectricFurnaceBlock;
import com.gregtechceu.gtceu.common.data.GTCreativeModeTabs;
import com.gregtechceu.gtceu.common.data.GTElements;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterialBlocks;
import com.gregtechceu.gtceu.common.data.GTMaterialFluids;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.common.data.GTRecipeCapabilities;
import com.gregtechceu.gtceu.common.data.GTRecipeConditions;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.gregtechceu.gtceu.common.data.materials.ElementMaterials;
import com.gregtechceu.gtceu.common.data.materials.FirstDegreeMaterials;
import com.gregtechceu.gtceu.port.persistence.ItemPipeRegistration;
import com.gregtechceu.gtceu.port.recipe.GTRecipeSnapshot;
import com.gregtechceu.gtceu.port.registrate.RubberWood;
import com.gregtechceu.gtceu.port.transfer.TransferTankBlock;
import com.tterrag.registrate.providers.ProviderType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModLoader;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.NewRegistryEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

public final class CommonProxy {

    private CommonProxy() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(CommonProxy::registerRegistries);
        modBus.addListener(ChanceLogic::register);
        modBus.addListener(GTRecipeCapabilities::register);
        modBus.addListener(GTRecipeConditions::register);
        modBus.addListener(GTRecipeTypes::register);
        modBus.addListener(EventPriority.LOW, CommonProxy::registerMaterialContent);
        modBus.addListener(EventPriority.LOWEST, CommonProxy::closeMaterials);
        modBus.addListener(GTMaterialFluids::registerCapabilities);
        REGISTRATE.registerEventListeners(modBus);
        GTRegistries.init();
        GTElements.init();
        MaterialIconSet.init();
        TagPrefix.init();
        ElementMaterials.register();
        FirstDegreeMaterials.register();
        GTDataComponents.init(modBus);
        GTCreativeModeTabs.init();
        GTMachines.register(modBus);
        GTItems.init();

        // Keep the accepted slices active until their original owners migrate.
        RubberWood.register(modBus);
        ItemPipeRegistration.register(modBus);
        TransferTankBlock.register(modBus);
        REGISTRATE.addDataGenerator(ProviderType.BLOCK_TAGS, provider -> provider.tag(BlockTags.MINEABLE_WITH_PICKAXE)
                .add(ResourceKey.create(Registries.BLOCK, ElectricFurnaceBlock.ID))
                .add(ResourceKey.create(Registries.BLOCK, GTMachines.LV_ELECTROLYZER.id())));
        GTRecipeSnapshot.register(NeoForge.EVENT_BUS);
        modBus.addListener(CommonProxy::commonSetup);
    }

    private static void registerRegistries(NewRegistryEvent event) {
        GTRegistries.getRegistries().forEach(event::register);
    }

    private static void closeMaterials(RegisterEvent event) {
        if (event.getRegistryKey() != GTRegistries.Keys.MATERIAL) return;
        GTRegistries.MATERIALS.close();
        GTRegistries.MATERIALS.forEach(Material::verifyMaterialInitial);
        ModLoader.postEventWrapContainerInModOrder(new PostMaterialEvent());
        GTRegistries.MATERIALS.forEach(Material::verifyMaterialFinal);
        GTMaterialFluids.generateMaterialFluids();
    }

    private static void registerMaterialContent(RegisterEvent event) {
        if (event.getRegistryKey() == Registries.BLOCK) {
            GTMaterialBlocks.generateMaterialBlocks();
        }
        if (event.getRegistryKey() == Registries.ITEM) {
            GTMaterialItems.generateMaterialItems();
        }
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        GTCEu.LOGGER.info("K&C 26.3 port bootstrap: {}", GTCEu.id("bootstrap"));
    }
}
