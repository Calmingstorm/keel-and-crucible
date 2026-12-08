package com.gregtechceu.gtceu.api.data.tag;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.common.data.GTTagPrefixes;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import com.mojang.serialization.Codec;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.locale.Language;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/** Native prefix semantics for the admitted item and storage-block families. */
public final class TagPrefix {
    public static final Codec<TagPrefix> CODEC = FabricRegistryBootstrap.TAG_PREFIXES.byNameCodec();
    public static final StreamCodec<RegistryFriendlyByteBuf, TagPrefix> STREAM_CODEC =
            ByteBufCodecs.registry(FabricRegistryBootstrap.TAG_PREFIX);

    private final ResourceLocation id;
    private final String idPattern;
    private final String materialTagPattern;
    private final TagKey<Item> parentTag;
    private final long amount;
    private final int maxStackSize;
    private final String iconType;
    private final boolean unificationEnabled;
    private final boolean generateRecycling;
    private final boolean generateItem;
    private final boolean generateBlock;
    private final TagKey<Block> miningToolTag;
    private final Map<Material, Float> materialAmounts = new HashMap<>();
    private final Predicate<Material> generationCondition;
    private final Map<Material, List<Item>> ignoredMaterials = new LinkedHashMap<>();
    private boolean frozen;

    private TagPrefix(Builder builder) {
        this.id = builder.id;
        this.idPattern = builder.idPattern;
        this.materialTagPattern = Objects.requireNonNull(builder.materialTagPattern);
        this.parentTag = itemTag(Objects.requireNonNull(builder.parentTagPath));
        this.amount = builder.amount;
        this.maxStackSize = builder.maxStackSize;
        this.iconType = Objects.requireNonNull(builder.iconType);
        this.unificationEnabled = builder.unificationEnabled;
        this.generateRecycling = builder.generateRecycling;
        this.generateItem = builder.generateItem;
        this.generateBlock = builder.generateBlock;
        this.miningToolTag = builder.miningToolTag;
        this.generationCondition = Objects.requireNonNull(builder.generationCondition);
    }

    public ResourceKey<TagPrefix> getKey() { return ResourceKey.create(FabricRegistryBootstrap.TAG_PREFIX, id); }
    public Holder.Reference<TagPrefix> getRegistryHolder() {
        return FabricRegistryBootstrap.TAG_PREFIXES.getHolderOrThrow(getKey());
    }
    public String idPattern() { return idPattern; }
    public int maxStackSize() { return maxStackSize; }
    public String materialIconType() { return iconType; }
    public boolean unificationEnabled() { return unificationEnabled; }
    public boolean generateRecycling() { return generateRecycling; }
    public long getMaterialAmount(Material material) {
        Float override = materialAmounts.get(material);
        return override == null ? amount : (long) (GTTagPrefixes.M * override);
    }
    public void modifyMaterialAmount(FabricRegistrations.Entry<Material, Material> material, float amount) {
        if (frozen) throw new IllegalStateException("Prefix already finalized: " + id);
        materialAmounts.put(material.get(), amount);
    }
    public boolean doGenerateItem() { return generateItem && !generateBlock; }
    public boolean doGenerateItem(Material material) {
        return doGenerateItem() && !isIgnored(material) && generationCondition.test(material);
    }
    public boolean isIgnored(Material material) { return ignoredMaterials.containsKey(material); }
    public List<Item> getIgnoredItems(Material material) {
        return List.copyOf(ignoredMaterials.getOrDefault(material, List.of()));
    }
    public void setIgnored(FabricRegistrations.Entry<Material, Material> material, ItemLike... replacements) {
        setIgnored(material.get(), replacements);
    }
    public void setIgnored(Material material, ItemLike... replacements) {
        if (frozen) throw new IllegalStateException("Prefix already finalized: " + id);
        var items = ignoredMaterials.computeIfAbsent(material, ignored -> new ArrayList<>());
        for (ItemLike replacement : replacements) {
            Item item = replacement.asItem();
            if (!items.contains(item)) items.add(item);
        }
    }
    public void freezeDefinition() { frozen = true; }
    public List<TagKey<Item>> getItemParentTags() { return List.of(parentTag); }
    public List<TagKey<Item>> getItemTags(Material material) {
        return List.of(itemTag(materialTagPattern.formatted(material.getName())));
    }
    public List<TagKey<Item>> getAllItemTags(Material material) {
        return List.of(getItemTags(material).getFirst(), parentTag);
    }
    public boolean doGenerateBlock() { return generateBlock; }
    public boolean doGenerateBlock(Material material) {
        return generateBlock && !isIgnored(material) && generationCondition.test(material);
    }
    public TagKey<Block> miningToolTag() { return miningToolTag; }
    public List<TagKey<Block>> getAllBlockTags(Material material) {
        return getAllItemTags(material).stream().map(tag -> TagKey.create(Registries.BLOCK, tag.location())).toList();
    }
    private static TagKey<Item> itemTag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", path));
    }
    public String getUnlocalizedName() { return id.toLanguageKey("tag_prefix"); }
    public String getUnlocalizedName(Material material) {
        String specific = "item." + material.getModid() + "." + idPattern.formatted(material.getName());
        return Language.getInstance().has(specific) ? specific : getUnlocalizedName();
    }
    public MutableComponent getLocalizedName(Material material) {
        return Component.translatable(getUnlocalizedName(material), material.getLocalizedName());
    }

    @Override
    public boolean equals(Object other) { return other instanceof TagPrefix prefix && id.getPath().equals(prefix.id.getPath()); }
    @Override
    public int hashCode() { return id.getPath().hashCode(); }
    @Override
    public String toString() { return id.getPath(); }

    public static final class Builder {
        private final ResourceLocation id;
        private String idPattern;
        private String materialTagPattern;
        private String parentTagPath;
        private String iconType;
        private long amount = -1;
        private int maxStackSize = Item.DEFAULT_MAX_STACK_SIZE;
        private boolean unificationEnabled = true;
        private boolean generateRecycling;
        private boolean generateItem;
        private boolean generateBlock;
        private TagKey<Block> miningToolTag;
        private Predicate<Material> generationCondition;

        public Builder(ResourceLocation id) {
            this.id = id;
            this.idPattern = "%s_" + id.getPath();
        }
        public Builder idPattern(String value) { idPattern = value; return this; }
        public Builder defaultTagPath(String value) { materialTagPattern = value; return this; }
        public Builder unformattedTagPath(String value) { parentTagPath = value; return this; }
        public Builder materialAmount(long value) { amount = value; return this; }
        public Builder maxStackSize(int value) { maxStackSize = value; return this; }
        public Builder materialIconType(String value) { iconType = value; return this; }
        public Builder unificationEnabled(boolean value) { unificationEnabled = value; return this; }
        public Builder enableRecycling() { generateRecycling = true; return this; }
        public Builder generateItem(boolean value) { generateItem = value; return this; }
        public Builder generateBlock(boolean value) { generateBlock = value; return this; }
        public Builder miningToolTag(TagKey<Block> value) { miningToolTag = Objects.requireNonNull(value); return this; }
        public Builder generationCondition(Predicate<Material> value) { generationCondition = value; return this; }
        public TagPrefix build() { return new TagPrefix(this); }
    }
}
