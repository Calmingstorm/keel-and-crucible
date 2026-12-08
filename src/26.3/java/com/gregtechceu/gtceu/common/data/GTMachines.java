package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.common.block.ElectrolyzerBlock;
import com.gregtechceu.gtceu.common.blockentity.ElectrolyzerBlockEntity;

import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.RegisterEvent;

import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

public final class GTMachines {

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(GTCEu.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(GTCEu.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, GTCEu.MOD_ID);

    private static final String ELECTROLYZER = "lv_electrolyzer";
    private static final SoundEvent ELECTROLYZER_SOUND = SoundEvent.createVariableRangeEvent(GTCEu.id("electrolyzer"));

    public static final DeferredBlock<ElectrolyzerBlock> LV_ELECTROLYZER_BLOCK = BLOCKS.registerBlock(ELECTROLYZER,
            ElectrolyzerBlock::new, () -> Block.Properties.of().strength(3.5F).requiresCorrectToolForDrops());
    public static final DeferredItem<BlockItem> LV_ELECTROLYZER_ITEM =
            ITEMS.registerSimpleBlockItem(LV_ELECTROLYZER_BLOCK);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ElectrolyzerBlockEntity>> LV_ELECTROLYZER_ENTITY =
            BLOCK_ENTITIES.register(ELECTROLYZER,
                    () -> new BlockEntityType<>(ElectrolyzerBlockEntity::new, LV_ELECTROLYZER_BLOCK.get()));

    // Main's LV tier (1) uses the large tank function: 32 buckets per input or output tank.
    public static final MachineDefinition LV_ELECTROLYZER = new MachineDefinition(GTCEu.id(ELECTROLYZER), 1,
            GTRecipeTypes.ELECTROLYZER_RECIPES, 32 * FluidType.BUCKET_VOLUME, ELECTROLYZER_SOUND,
            GTCEu.id("block/machine/" + ELECTROLYZER), GTCEu.id("block/casings/voltage/lv"),
            LV_ELECTROLYZER_BLOCK, LV_ELECTROLYZER_ITEM, LV_ELECTROLYZER_ENTITY);

    private GTMachines() {}

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        bus.addListener(GTMachines::registerMetadata);
        bus.addListener(GTMachines::registerCapabilities);
        REGISTRATE.addLang("block", LV_ELECTROLYZER.id(), "Basic Electrolyzer §r");
        REGISTRATE.addRawLang("gtceu.subtitle.electrolyzer", "Electrolyzer sparking");
    }

    private static void registerMetadata(RegisterEvent event) {
        event.register(GTRegistries.Keys.MACHINE, LV_ELECTROLYZER.id(), () -> LV_ELECTROLYZER);
        event.register(Registries.SOUND_EVENT, GTCEu.id("electrolyzer"), () -> ELECTROLYZER_SOUND);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Item.BLOCK, LV_ELECTROLYZER_ENTITY.get(),
                ElectrolyzerBlockEntity::recipeItems);
    }
}
