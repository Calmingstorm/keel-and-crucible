package com.gregtechceu.gtceu.port.registrate;

import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.data.BlockFamily;
import net.minecraft.world.level.block.Block;

final class RubberWoodModels {
    private RubberWoodModels() {}

    static void signs(BlockModelGenerators generator, Block planks, Block sign, Block wallSign) {
        // In 26.3 signs use baked block geometry and a separate item definition, not a BER-only model.
        var family = new BlockFamily.Builder(planks).sign(sign, wallSign).getFamily();
        generator.familyWithExistingFullBlock(planks).generateFor(family);
    }
}
