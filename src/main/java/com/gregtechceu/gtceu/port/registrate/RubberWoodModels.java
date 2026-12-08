package com.gregtechceu.gtceu.port.registrate;

import com.tterrag.registrate.builders.BlockBuilder;
import com.tterrag.registrate.builders.ItemBuilder;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;
import net.minecraft.data.BlockFamily;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;

final class RubberWoodModels {
    private RubberWoodModels() {}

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
}
