package com.gregtechceu.gtceu.port.registrate;

import com.gregtechceu.gtceu.port.assemblyline.AssemblyLineRegistration;
import com.gregtechceu.gtceu.port.persistence.ItemPipeRegistration;
import com.gregtechceu.gtceu.port.transfer.TransferTankBlock;
import com.tterrag.registrate.AbstractRegistrate;
import com.tterrag.registrate.providers.ProviderType;
import com.tterrag.registrate.builders.BlockBuilder;
import com.tterrag.registrate.builders.ItemBuilder;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;
import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.model.ModelLocationUtils;
import net.minecraft.data.BlockFamily;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;

final class RubberWoodModels {
    private RubberWoodModels() {}

    static void configureAssemblyLine(AbstractRegistrate<?> registrate) {
        registrate.addDataGenerator(ProviderType.BLOCKSTATE, generator -> {
            var controller = AssemblyLineRegistration.CONTROLLER.get();
            var model = ModelLocationUtils.getModelLocation(controller);
            generator.blockStateOutput.accept(BlockModelGenerators.createSimpleBlock(controller,
                    BlockModelGenerators.plainVariant(model)).with(BlockModelGenerators.ROTATION_HORIZONTAL_FACING));
            generator.registerSimpleItemModel(controller, model);
        });
    }

    // One provider validates all gtceu blocks. Emit static core-only definitions for the N04 save slice;
    // connection geometry, materials and painting are outside this port.
    static void configurePipeCores(AbstractRegistrate<?> registrate) {
        registrate.addDataGenerator(ProviderType.BLOCKSTATE, generator -> {
            for (var pipe : java.util.List.of(ItemPipeRegistration.TIN_SMALL_ITEM_PIPE, ItemPipeRegistration.TIN_NORMAL_ITEM_PIPE)) {
                generator.createNonTemplateModelBlock(pipe.get());
            }
        });
    }

    static void configure(BlockEntry<Block> planks, BlockEntry<WallSignBlock> wallSign,
                          BlockBuilder<WallSignBlock, ?> wall, BlockBuilder<StandingSignBlock, ?> standing,
                          ItemBuilder<StandingAndWallBlockItem, ?> item) {
        // In 26.3 signs use baked block geometry and a separate item definition, not a BER-only model.
        wall.blockstate(() -> NonNullBiConsumer.noop());
        standing.blockstate(() -> (ctx, generator) -> {
            var base = planks.get();
            var family = new BlockFamily.Builder(base).sign(ctx.get(), wallSign.get()).getFamily();
            generator.familyWithExistingFullBlock(base).generateFor(family);
        });
        item.model(() -> NonNullBiConsumer.noop()); // the family generator emits this definition
    }

    static void configureTransferTank(AbstractRegistrate<?> registrate) {
        registrate.addDataGenerator(ProviderType.BLOCKSTATE,
                generator -> generator.createNonTemplateModelBlock(TransferTankBlock.BLOCK.get()));
    }
}
