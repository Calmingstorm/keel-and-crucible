package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.GTCEu;
import com.tterrag.registrate.util.entry.BlockEntry;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.MapColor;

import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

/** Original GT blocks used by the native recipe slice. */
public final class GTBlocks {

    public static final BlockEntry<Block> CASING_STEEL_SOLID = casing("solid_machine_casing", "Solid Machine Casing");
    public static final BlockEntry<Block> BIO_HAZARD_SIGN_BLOCK = casing("bio_hazard_sign_block", "Bio Hazard Sign Block");

    public static final BlockEntry<Block> TREATED_WOOD_PLANK = REGISTRATE
            .block("treated_wood_planks", Block::new)
            .initialProperties(() -> Blocks.OAK_PLANKS)
            .lang("Treated Wood Planks")
            .properties(p -> p.mapColor(MapColor.TERRACOTTA_GRAY))
            .tag(TagKey.create(Registries.BLOCK, GTCEu.id("c:treated_wood")), BlockTags.MINEABLE_WITH_AXE)
            .item()
            .tag(TagKey.create(Registries.ITEM, GTCEu.id("c:treated_wood")))
            .build()
            .register();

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
