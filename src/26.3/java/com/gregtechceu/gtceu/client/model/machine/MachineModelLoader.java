package com.gregtechceu.gtceu.client.model.machine;

import com.gregtechceu.gtceu.common.block.ElectricFurnaceBlock;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.port.NeoForgePort;
import com.tterrag.registrate.AbstractRegistrate;
import com.tterrag.registrate.providers.ProviderType;

import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.MultiVariant;
import net.minecraft.client.data.models.blockstates.MultiVariantGenerator;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterBlockStateModels;
import net.neoforged.neoforge.client.model.generators.blockstate.CustomBlockStateModelBuilder;

/** Geometry loader and blockstate codec are distinct registries in NeoForge 26.3. */
@EventBusSubscriber(modid = NeoForgePort.MOD_ID, value = Dist.CLIENT)
public final class MachineModelLoader {

    private MachineModelLoader() {}

    @SubscribeEvent
    public static void registerGeometry(ModelEvent.RegisterLoaders event) {
        event.register(NeoForgePort.id("machine"), (json, context) -> UnbakedMachineModel.read(json));
    }

    @SubscribeEvent
    public static void registerBlockStateModels(RegisterBlockStateModels event) {
        event.registerModel(NeoForgePort.id("machine"), MachineBlockStateModel.Unbaked.CODEC);
    }

    public static void configureDatagen(AbstractRegistrate<?> registrate) {
        registrate.addDataGenerator(ProviderType.BLOCKSTATE, generator -> {
            var block = BuiltInRegistries.BLOCK.getValueOrThrow(ResourceKey.create(Registries.BLOCK, ElectricFurnaceBlock.ID));
            generateMachineModel(generator, block, NeoForgePort.id("block/machine/lv_electric_furnace"));
            var electrolyzer = GTMachines.LV_ELECTROLYZER;
            generateMachineModel(generator, electrolyzer.block().get(), electrolyzer.model());
        });
    }

    private static void generateMachineModel(BlockModelGenerators generator, Block block, Identifier geometry) {
        var model = new CustomBlockStateModelBuilder.Simple(new MachineBlockStateModel.Unbaked(geometry));
        generator.blockStateOutput.accept(MultiVariantGenerator.dispatch(block, MultiVariant.of(model)));
        generator.registerSimpleItemModel(block, geometry);
    }
}
