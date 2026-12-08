package com.gregtechceu.gtceu.fabric.registry;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import java.util.function.UnaryOperator;

/** Runtime portion of the native plain casing builders. Models, loot and tags are projected separately. */
public final class FabricCasings {

    private FabricCasings() {}

    public static BlockAndItem createCasingBlock(String name) {
        return ironCasing(name, p -> p.isValidSpawn((state, level, pos, entity) -> false));
    }

    public static BlockAndItem createSidedCasingBlock(String name) {
        return createCasingBlock(name);
    }

    public static BlockAndItem createBrickCasingBlock(String name) {
        return createCasingBlock(name);
    }

    public static BlockAndItem createSteamCasing(String name) {
        return ironCasing(name, UnaryOperator.identity());
    }

    public static BlockAndItem pumpDeck(String name) {
        return ironCasing(name, p -> p.sound(SoundType.WOOD).mapColor(MapColor.WOOD));
    }

    private static BlockAndItem ironCasing(String name, UnaryOperator<BlockBehaviour.Properties> properties) {
        var plan = FabricRegistryBootstrap.REGISTRATIONS;
        var block = plan.defer(BuiltInRegistries.BLOCK, name,
                () -> new Block(properties.apply(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK))));
        var item = plan.defer(BuiltInRegistries.ITEM, name, () -> new BlockItem(block.get(), new Item.Properties()));
        return new BlockAndItem(block, item);
    }

    public record BlockAndItem(FabricRegistrations.Entry<Block, Block> block,
                               FabricRegistrations.Entry<Item, BlockItem> item) {}
}
