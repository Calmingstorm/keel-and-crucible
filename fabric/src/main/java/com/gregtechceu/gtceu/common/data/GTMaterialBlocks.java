package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.api.block.MaterialBlock;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.item.MaterialBlockItem;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.fabricmc.fabric.api.registry.FuelRegistry;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.predicates.ExplosionCondition;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Runtime projection of the native non-ore material block path, currently for storage blocks only. */
public final class GTMaterialBlocks {
    // Native CustomTags.TOOL_TIERS. The two NeoForge namespace IDs are compatibility data, not a dependency.
    private static final List<ResourceLocation> TIERS = List.of(ResourceLocation.parse("neoforge:needs_wood_tool"),
            BlockTags.NEEDS_STONE_TOOL.location(), BlockTags.NEEDS_IRON_TOOL.location(),
            BlockTags.NEEDS_DIAMOND_TOOL.location(), ResourceLocation.parse("neoforge:needs_netherite_tool"),
            FabricRegistryBootstrap.id("needs_duranium_tool"), FabricRegistryBootstrap.id("needs_neutronium_tool"));
    private static final List<TagKey<Block>> INCORRECT_VANILLA = List.of(BlockTags.INCORRECT_FOR_WOODEN_TOOL,
            BlockTags.INCORRECT_FOR_GOLD_TOOL, BlockTags.INCORRECT_FOR_STONE_TOOL, BlockTags.INCORRECT_FOR_IRON_TOOL,
            BlockTags.INCORRECT_FOR_DIAMOND_TOOL, BlockTags.INCORRECT_FOR_NETHERITE_TOOL);

    private static List<Binding> entries = List.of();
    private static List<Unification> mappings = List.of();
    private static Map<MaterialEntry, List<ItemLike>> byMaterial = Map.of();
    private static Map<Item, MaterialEntry> byItem = Map.of();
    private static boolean initialized;

    private GTMaterialBlocks() {}

    public record Binding(MaterialBlock block, MaterialBlockItem item, int tier) {}
    private record Unification(MaterialEntry material, ItemLike value) {}

    public static void generateMaterialBlocks() {
        if (initialized) throw new IllegalStateException("Material blocks already registered");
        TagPrefix prefix = GTTagPrefixes.block.get();
        var registrations = new LinkedHashMap<String, FabricRegistrations>();
        var pending = new LinkedHashMap<MaterialEntry, Runnable>();
        var bindings = new ArrayList<Binding>();
        var allMappings = new ArrayList<Unification>();
        for (Material material : FabricRegistryBootstrap.MATERIALS) {
            material.requireFinalized();
            var key = new MaterialEntry(prefix, material);
            if (prefix.isIgnored(material)) {
                pending.put(key, () -> prefix.getIgnoredItems(material)
                        .forEach(value -> allMappings.add(new Unification(key, value))));
            } else if (prefix.doGenerateBlock(material)) {
                var registration = registrations.computeIfAbsent(material.getModid(), FabricRegistrations::new);
                var path = prefix.idPattern().formatted(material.getName());
                var dust = material.getDustProperty();
                if (dust == null) throw new IllegalStateException("Storage block has no harvest level: " + material);
                var tier = Math.max(0, dust.harvestLevel() - 1);
                if (tier >= TIERS.size()) throw new IllegalStateException("Unknown storage block harvest tier: " + material);
                var block = registration.defer(BuiltInRegistries.BLOCK, path,
                        () -> new MaterialBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK), prefix, material));
                var item = registration.defer(BuiltInRegistries.ITEM, path,
                        () -> new MaterialBlockItem(block.get(), new Item.Properties()));
                pending.put(key, () -> {
                    var binding = new Binding(block.get(), item.get(), tier);
                    bindings.add(binding);
                    allMappings.add(new Unification(key, binding.block()));
                    var burnTime = binding.item().getItemBurnTime();
                    if (burnTime > 0) FuelRegistry.INSTANCE.add(binding.item(), burnTime);
                });
            }
        }
        registrations.values().forEach(FabricRegistrations::registerAll);
        pending.values().forEach(Runnable::run);
        var forward = new LinkedHashMap<MaterialEntry, List<ItemLike>>();
        var reverse = new LinkedHashMap<Item, MaterialEntry>();
        for (var mapping : allMappings) {
            forward.computeIfAbsent(mapping.material(), ignored -> new ArrayList<>()).add(mapping.value());
            reverse.putIfAbsent(mapping.value().asItem(), mapping.material());
        }
        forward.replaceAll((key, values) -> List.copyOf(values));
        byMaterial = Map.copyOf(forward);
        byItem = Map.copyOf(reverse);
        entries = List.copyOf(bindings);
        mappings = List.copyOf(allMappings);
        LootTableEvents.ALL_LOADED.register((resources, tables) -> {
            // Native dynamic data is bottom-priority. Do not replace pack-provided tables.
            for (var binding : entries) {
                var key = binding.block().getLootTable();
                if (!tables.containsKey(key)) {
                    var table = LootTable.lootTable().setParamSet(LootContextParamSets.BLOCK)
                            .withPool(LootPool.lootPool().when(ExplosionCondition.survivesExplosion())
                                    .add(LootItem.lootTableItem(binding.item()))).build();
                    ((WritableRegistry<LootTable>) tables).register(key, table, RegistrationInfo.BUILT_IN);
                }
            }
        });
        initialized = true;
    }

    public static List<Binding> entries() { return entries; }

    public static Optional<MaterialEntry> getMaterialEntry(Item item) { return Optional.ofNullable(byItem.get(item)); }

    public static Optional<Holder.Reference<Item>> getItem(TagPrefix prefix, Material material) {
        var values = byMaterial.getOrDefault(new MaterialEntry(prefix, material), List.of());
        return values.stream().findFirst().map(value -> value.asItem().builtInRegistryHolder());
    }

    public static Optional<Holder.Reference<Block>> getBlock(TagPrefix prefix, Material material) {
        var values = byMaterial.getOrDefault(new MaterialEntry(prefix, material), List.of());
        return values.stream().map(GTMaterialBlocks::asBlock).flatMap(Optional::stream)
                .findFirst().map(Block::builtInRegistryHolder);
    }

    private static Optional<Block> asBlock(ItemLike value) {
        if (value instanceof Block block) return Optional.of(block);
        if (value.asItem() instanceof BlockItem item) return Optional.of(item.getBlock());
        return Optional.empty();
    }

    public static void appendItemTags(Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags) {
        for (var mapping : mappings) {
            for (var tag : mapping.material().tagPrefix().getAllItemTags(mapping.material().material())) {
                append(tags, tag.location(), BuiltInRegistries.ITEM.getKey(mapping.value().asItem()));
            }
        }
    }

    public static void appendBlockTags(Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags) {
        for (var mapping : mappings) {
            asBlock(mapping.value()).ifPresent(block -> {
                for (var tag : mapping.material().tagPrefix().getAllBlockTags(mapping.material().material())) {
                    append(tags, tag.location(), BuiltInRegistries.BLOCK.getKey(block));
                }
            });
        }
        for (var binding : entries) {
            var id = BuiltInRegistries.BLOCK.getKey(binding.block());
            append(tags, binding.block().tagPrefix.miningToolTag().location(), id);
            append(tags, TIERS.get(binding.tier()), id);
            // Vanilla nests its own needs_* tags in the incorrect-for tags, but not mod-specific tiers.
            if (binding.tier() > 3) {
                for (int i = 0; i < Math.min(binding.tier() + 1, INCORRECT_VANILLA.size()); i++) {
                    append(tags, INCORRECT_VANILLA.get(i).location(), id);
                }
            }
            if (binding.tier() == 6) append(tags, FabricRegistryBootstrap.id("incorrect_for_duranium_tool"), id);
        }
    }

    private static void append(Map<ResourceLocation, List<TagLoader.EntryWithSource>> tags,
                               ResourceLocation tag, ResourceLocation value) {
        tags.computeIfAbsent(tag, ignored -> new ArrayList<>())
                .add(new TagLoader.EntryWithSource(TagEntry.element(value), "GTCEu Custom Tags"));
    }
}
