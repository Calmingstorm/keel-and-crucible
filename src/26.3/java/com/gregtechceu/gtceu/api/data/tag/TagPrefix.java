package com.gregtechceu.gtceu.api.data.tag;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.tterrag.registrate.util.entry.RegistryEntry;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import java.util.List;
import java.util.function.Predicate;

import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

/** The admitted material forms, with the native prefix metadata. */
public final class TagPrefix {

    // One material unit, GTValues.M in main.
    private static final long MATERIAL_UNIT = 3_628_800;

    public static final RegistryEntry<TagPrefix, TagPrefix> dustSmall = registerDust("small_dust", "small_%s_dust",
            "small_dusts", "Small Pile of %s Dust", MATERIAL_UNIT / 4, "dust_small");
    public static final RegistryEntry<TagPrefix, TagPrefix> dustTiny = registerDust("tiny_dust", "tiny_%s_dust",
            "tiny_dusts", "Tiny Pile of %s Dust", MATERIAL_UNIT / 9, "dust_tiny");
    public static final RegistryEntry<TagPrefix, TagPrefix> dust = registerDust("dust", "%s_dust",
            "dusts", "%s Dust", MATERIAL_UNIT, "dust");
    public static final RegistryEntry<TagPrefix, TagPrefix> ingot = register("ingot", "%s_ingot",
            "ingots", "%s Ingot", MATERIAL_UNIT, "ingot", false, material -> material.hasProperty(PropertyKey.INGOT));
    public static final RegistryEntry<TagPrefix, TagPrefix> block = register("block", "%s_block",
            "storage_blocks", "Block of %s", MATERIAL_UNIT * 9, "block", true,
            material -> material.hasProperty(PropertyKey.INGOT) || material.hasProperty(PropertyKey.GEM) ||
                    material.hasFlag(MaterialFlags.FORCE_GENERATE_BLOCK));
    public static final RegistryEntry<TagPrefix, TagPrefix> rawOre = register("raw", "raw_%s",
            "raw_materials", "Raw %s", -1, "raw_ore", false, material -> material.hasProperty(PropertyKey.ORE));

    private final Identifier id;
    private final String idPattern;
    private final TagKey<Item> parentTag;
    private final long materialAmount;
    private final String materialIconType;
    private final boolean generateBlock;
    private final Predicate<Material> generationCondition;

    private TagPrefix(Identifier id, String idPattern, TagKey<Item> parentTag, long materialAmount,
                      String materialIconType, boolean generateBlock, Predicate<Material> generationCondition) {
        this.id = id;
        this.idPattern = idPattern;
        this.parentTag = parentTag;
        this.materialAmount = materialAmount;
        this.materialIconType = materialIconType;
        this.generateBlock = generateBlock;
        this.generationCondition = generationCondition;
    }

    private static RegistryEntry<TagPrefix, TagPrefix> registerDust(String name, String idPattern, String tagPath,
                                                                   String lang, long materialAmount, String icon) {
        return register(name, idPattern, tagPath, lang, materialAmount, icon, false,
                material -> material.hasProperty(PropertyKey.DUST));
    }

    private static RegistryEntry<TagPrefix, TagPrefix> register(String name, String idPattern, String tagPath,
                                                               String lang, long materialAmount, String icon,
                                                               boolean generateBlock, Predicate<Material> generationCondition) {
        Identifier id = GTCEu.id(name);
        REGISTRATE.addLang("tag_prefix", id, lang);
        return REGISTRATE.simple(name, GTRegistries.Keys.TAG_PREFIX,
                () -> new TagPrefix(id, idPattern, commonItemTag(tagPath), materialAmount, icon, generateBlock,
                        generationCondition));
    }

    public static void init() {}

    public Identifier id() {
        return id;
    }

    public ResourceKey<TagPrefix> getKey() {
        return ResourceKey.create(GTRegistries.Keys.TAG_PREFIX, id);
    }

    public Holder<TagPrefix> getRegistryHolder() {
        return GTRegistries.TAG_PREFIXES.getOrThrow(getKey());
    }

    public String idPattern() {
        return idPattern;
    }

    public boolean doGenerateItem() {
        return !generateBlock;
    }

    public boolean doGenerateItem(Material material) {
        return doGenerateItem() && generationCondition.test(material);
    }

    public boolean doGenerateBlock() {
        return generateBlock;
    }

    public boolean doGenerateBlock(Material material) {
        return doGenerateBlock() && generationCondition.test(material);
    }

    public long getMaterialAmount(Material material) {
        return materialAmount;
    }

    public int maxStackSize() {
        return Item.DEFAULT_MAX_STACK_SIZE;
    }

    public String materialIconType() {
        return materialIconType;
    }

    public List<TagKey<Item>> getItemTags(Material material) {
        return List.of(materialTag(material));
    }

    public List<TagKey<Item>> getItemParentTags() {
        return List.of(parentTag);
    }

    public List<TagKey<Item>> getAllItemTags(Material material) {
        return List.of(materialTag(material), parentTag);
    }

    public List<TagKey<Block>> getAllBlockTags(Material material) {
        if (!generateBlock) return List.of();
        return List.of(TagKey.create(Registries.BLOCK, materialTag(material).location()),
                TagKey.create(Registries.BLOCK, parentTag.location()));
    }

    public List<TagKey<Block>> miningToolTag() {
        return generateBlock ? List.of(BlockTags.MINEABLE_WITH_PICKAXE) : List.of();
    }

    private TagKey<Item> materialTag(Material material) {
        return commonItemTag(parentTag.location().getPath() + "/" + material.getName());
    }

    private static TagKey<Item> commonItemTag(String path) {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", path));
    }

    public String getUnlocalizedName() {
        return Util.makeDescriptionId("tag_prefix", id);
    }

    public String getUnlocalizedName(Material material) {
        String itemKey = "item.%s.%s".formatted(material.getModid(), idPattern().formatted(material.getName()));
        return Language.getInstance().has(itemKey) ? itemKey : getUnlocalizedName();
    }

    public MutableComponent getLocalizedName(Material material) {
        return Component.translatable(getUnlocalizedName(material), material.getLocalizedName());
    }
}
