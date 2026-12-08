package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.GTCEu;
import com.tterrag.registrate.util.entry.BlockEntry;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

/** The two original casing blocks needed by the first native strict recipe. */
public final class GTBlocks {

    public static final BlockEntry<Block> CASING_STEEL_SOLID = casing("solid_machine_casing", "Solid Machine Casing");
    public static final BlockEntry<Block> BIO_HAZARD_SIGN_BLOCK = casing("bio_hazard_sign_block", "Bio Hazard Sign Block");

    private GTBlocks() {}

    private static BlockEntry<Block> casing(String id, String name) {
        return REGISTRATE.block(id, Block::new)
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(properties -> properties.isValidSpawn((state, level, pos, entity) -> false))
                .blockstate(() -> (ctx, generator) -> generator.createNonTemplateModelBlock(ctx.get()))
                .lang(name)
                .tag(TagKey.create(Registries.BLOCK, GTCEu.id("mineable/pickaxe_or_wrench")))
                .simpleItem()
                .register();
    }

    public static void init() {}
}
