package com.gregtechceu.gtceu.api.data.tag;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import com.mojang.serialization.Codec;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.locale.Language;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/** Native item-prefix semantics for the admitted non-block generation family. */
public final class TagPrefix {
    public static final Codec<TagPrefix> CODEC = FabricRegistryBootstrap.TAG_PREFIXES.byNameCodec();
    public static final StreamCodec<RegistryFriendlyByteBuf, TagPrefix> STREAM_CODEC =
            ByteBufCodecs.registry(FabricRegistryBootstrap.TAG_PREFIX);

    private final ResourceLocation id;
    private final String idPattern;
    private final String materialTagPattern;
    private final TagKey<Item> parentTag;
    private final long amount;
    private final String iconType;
    private final boolean unificationEnabled;
    private final boolean generateRecycling;
    private final boolean generateItem;
    private final Predicate<Material> generationCondition;

    private TagPrefix(Builder builder) {
        this.id = builder.id;
        this.idPattern = builder.idPattern;
        this.materialTagPattern = Objects.requireNonNull(builder.materialTagPattern);
        this.parentTag = itemTag(Objects.requireNonNull(builder.parentTagPath));
        this.amount = builder.amount;
        this.iconType = Objects.requireNonNull(builder.iconType);
        this.unificationEnabled = builder.unificationEnabled;
        this.generateRecycling = builder.generateRecycling;
        this.generateItem = builder.generateItem;
        this.generationCondition = Objects.requireNonNull(builder.generationCondition);
    }

    public ResourceKey<TagPrefix> getKey() { return ResourceKey.create(FabricRegistryBootstrap.TAG_PREFIX, id); }
    public Holder.Reference<TagPrefix> getRegistryHolder() {
        return FabricRegistryBootstrap.TAG_PREFIXES.getHolderOrThrow(getKey());
    }
    public String idPattern() { return idPattern; }
    public int maxStackSize() { return Item.DEFAULT_MAX_STACK_SIZE; }
    public String materialIconType() { return iconType; }
    public boolean unificationEnabled() { return unificationEnabled; }
    public boolean generateRecycling() { return generateRecycling; }
    public long getMaterialAmount(Material material) { return amount; }
    public boolean doGenerateItem() { return generateItem; }
    public boolean doGenerateItem(Material material) { return generateItem && generationCondition.test(material); }
    public List<TagKey<Item>> getItemParentTags() { return List.of(parentTag); }
    public List<TagKey<Item>> getItemTags(Material material) {
        return List.of(itemTag(materialTagPattern.formatted(material.getName())));
    }
    public List<TagKey<Item>> getAllItemTags(Material material) {
        return List.of(getItemTags(material).getFirst(), parentTag);
    }
    private static TagKey<Item> itemTag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", path));
    }
    public String getUnlocalizedName() { return id.toLanguageKey("tag_prefix"); }
    public String getUnlocalizedName(Material material) {
        String specific = "item." + material.getModid() + "." + idPattern.formatted(material.getName());
        return Language.getInstance().has(specific) ? specific : getUnlocalizedName();
    }
    public Component getLocalizedName(Material material) {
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
        private boolean unificationEnabled = true;
        private boolean generateRecycling;
        private boolean generateItem;
        private Predicate<Material> generationCondition;

        public Builder(ResourceLocation id) {
            this.id = id;
            this.idPattern = "%s_" + id.getPath();
        }
        public Builder idPattern(String value) { idPattern = value; return this; }
        public Builder defaultTagPath(String value) { materialTagPattern = value; return this; }
        public Builder unformattedTagPath(String value) { parentTagPath = value; return this; }
        public Builder materialAmount(long value) { amount = value; return this; }
        public Builder materialIconType(String value) { iconType = value; return this; }
        public Builder unificationEnabled(boolean value) { unificationEnabled = value; return this; }
        public Builder enableRecycling() { generateRecycling = true; return this; }
        public Builder generateItem(boolean value) { generateItem = value; return this; }
        public Builder generationCondition(Predicate<Material> value) { generationCondition = value; return this; }
        public TagPrefix build() { return new TagPrefix(this); }
    }
}
