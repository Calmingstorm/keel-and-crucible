// Fabric port of src/main/java/com/gregtechceu/gtceu/common/data/GTDimensionMarkers.java; LGPL-3.0, see LICENSE.
package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.api.data.DimensionMarker;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations.Entry;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.fabricmc.fabric.api.event.registry.FabricRegistryBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

public final class GTDimensionMarkers {

    public static final ResourceKey<Registry<DimensionMarker>> KEY = ResourceKey.createRegistryKey(
            FabricRegistryBootstrap.id("dimension_marker"));
    // Like native, not a synced registry. The marker entries use the vanilla namespace; the icons do not.
    public static final Registry<DimensionMarker> REGISTRY = FabricRegistryBuilder.createSimple(KEY).buildAndRegister();
    private static final FabricRegistrations VANILLA_MARKERS = new FabricRegistrations("minecraft");

    public static final Entry<Block, Block> OVERWORLD_MARKER = createMarker("overworld");
    public static final Entry<Block, Block> NETHER_MARKER = createMarker("the_nether");
    public static final Entry<Block, Block> END_MARKER = createMarker("the_end");

    public static final Entry<DimensionMarker, DimensionMarker> OVERWORLD = createVanillaMarker("overworld",
            OVERWORLD_MARKER);
    public static final Entry<DimensionMarker, DimensionMarker> NETHER = createVanillaMarker("nether", NETHER_MARKER);
    public static final Entry<DimensionMarker, DimensionMarker> END = createVanillaMarker("end", END_MARKER);

    private GTDimensionMarkers() {}

    private static Entry<Block, Block> createMarker(String dimension) {
        String name = dimension + "_marker";
        var plan = FabricRegistryBootstrap.REGISTRATIONS;
        var block = plan.defer(BuiltInRegistries.BLOCK, name, () -> new Block(BlockBehaviour.Properties.of()));
        plan.defer(BuiltInRegistries.ITEM, name, () -> new BlockItem(block.get(), new Item.Properties()));
        return block;
    }

    private static Entry<DimensionMarker, DimensionMarker> createVanillaMarker(String name, Entry<Block, Block> icon) {
        return VANILLA_MARKERS.defer(REGISTRY, name, () -> new DimensionMarker(0, icon, null));
    }

    /** Declare the icon blocks/items after the main GT blocks. */
    public static void init() {}

    /** Bind the vanilla-namespaced markers after the shared plan has bound their icon items. */
    public static void registerVanillaMarkers() {
        VANILLA_MARKERS.registerAll();
    }
}
