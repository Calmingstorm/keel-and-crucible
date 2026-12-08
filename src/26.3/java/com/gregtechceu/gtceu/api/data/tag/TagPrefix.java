package com.gregtechceu.gtceu.api.data.tag;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlag;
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
import net.neoforged.fml.loading.FMLLoader;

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
    public static final RegistryEntry<TagPrefix, TagPrefix> nugget = register("nugget", "%s_nugget",
            "nuggets", "%s Nugget", MATERIAL_UNIT / 9, "nugget", false, material -> material.hasProperty(PropertyKey.INGOT));
    public static final RegistryEntry<TagPrefix, TagPrefix> plateDouble = register("double_plate", "double_%s_plate",
            "double_plates", "Double %s Plate", MATERIAL_UNIT * 2, "plate_double", false, 32,
            material -> material.hasProperty(PropertyKey.INGOT) && material.hasFlag(MaterialFlags.GENERATE_PLATE) &&
                    !material.hasFlag(MaterialFlags.NO_SMASHING));
    public static final RegistryEntry<TagPrefix, TagPrefix> plate = registerFlag("plate", "%s_plate", "plates",
            "%s Plate", MATERIAL_UNIT, "plate", MaterialFlags.GENERATE_PLATE);
    public static final RegistryEntry<TagPrefix, TagPrefix> foil = registerFlag("foil", "%s_foil", "foils",
            "%s Foil", MATERIAL_UNIT / 4, "foil", MaterialFlags.GENERATE_FOIL);
    public static final RegistryEntry<TagPrefix, TagPrefix> rod = registerFlag("rod", "%s_rod", "rods",
            "%s Rod", MATERIAL_UNIT / 2, "rod", MaterialFlags.GENERATE_ROD);
    public static final RegistryEntry<TagPrefix, TagPrefix> ring = registerFlag("ring", "%s_ring", "rings",
            "%s Ring", MATERIAL_UNIT / 4, "ring", MaterialFlags.GENERATE_RING);
    public static final RegistryEntry<TagPrefix, TagPrefix> wireFine = registerFlag("fine_wire", "fine_%s_wire", "fine_wires",
            "Fine %s Wire", MATERIAL_UNIT / 8, "wire_fine", MaterialFlags.GENERATE_FINE_WIRE);
    public static final RegistryEntry<TagPrefix, TagPrefix> gem = register("gem", "%s_gem", "gems", "%s",
            MATERIAL_UNIT, "gem", false, material -> material.hasProperty(PropertyKey.GEM));
    // Pinned defaults: off in production, on in development (including datagen).
    public static final RegistryEntry<TagPrefix, TagPrefix> gemChipped = register("chipped_gem", "chipped_%s_gem",
            "chipped_gems", "Chipped %s", MATERIAL_UNIT / 4, "gem_chipped", false, TagPrefix::generateLowQualityGem);
    public static final RegistryEntry<TagPrefix, TagPrefix> gemFlawed = register("flawed_gem", "flawed_%s_gem",
            "flawed_gems", "Flawed %s", MATERIAL_UNIT / 2, "gem_flawed", false, TagPrefix::generateLowQualityGem);
    public static final RegistryEntry<TagPrefix, TagPrefix> gemFlawless = register("flawless_gem", "flawless_%s_gem",
            "flawless_gems", "Flawless %s", MATERIAL_UNIT * 2, "gem_flawless", false, 32,
            material -> material.hasProperty(PropertyKey.GEM));
    public static final RegistryEntry<TagPrefix, TagPrefix> gemExquisite = register("exquisite_gem", "exquisite_%s_gem",
            "exquisite_gems", "Exquisite %s", MATERIAL_UNIT * 4, "gem_exquisite", false, 16,
            material -> material.hasProperty(PropertyKey.GEM));
    public static final RegistryEntry<TagPrefix, TagPrefix> block = register("block", "%s_block",
            "storage_blocks", "Block of %s", MATERIAL_UNIT * 9, "block", true,
            material -> material.hasProperty(PropertyKey.INGOT) || material.hasProperty(PropertyKey.GEM) ||
                    material.hasFlag(MaterialFlags.FORCE_GENERATE_BLOCK));

    private final Identifier id;
    private final String idPattern;
    private final TagKey<Item> parentTag;
    private final long materialAmount;
    private final String materialIconType;
    private final boolean generateBlock;
    private final int maxStackSize;
    private final Predicate<Material> generationCondition;

    private TagPrefix(Identifier id, String idPattern, TagKey<Item> parentTag, long materialAmount,
                      String materialIconType, boolean generateBlock, int maxStackSize, Predicate<Material> generationCondition) {
        this.id = id;
        this.idPattern = idPattern;
        this.parentTag = parentTag;
        this.materialAmount = materialAmount;
        this.materialIconType = materialIconType;
        this.generateBlock = generateBlock;
        this.maxStackSize = maxStackSize;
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
        return register(name, idPattern, tagPath, lang, materialAmount, icon, generateBlock, Item.DEFAULT_MAX_STACK_SIZE,
                generationCondition);
    }

    private static RegistryEntry<TagPrefix, TagPrefix> registerFlag(String name, String idPattern, String tagPath,
                                                                   String lang, long materialAmount, String icon,
                                                                   MaterialFlag flag) {
        return register(name, idPattern, tagPath, lang, materialAmount, icon, false, material -> material.hasFlag(flag));
    }

    private static RegistryEntry<TagPrefix, TagPrefix> register(String name, String idPattern, String tagPath,
                                                               String lang, long materialAmount, String icon,
                                                               boolean generateBlock, int maxStackSize,
                                                               Predicate<Material> generationCondition) {
        Identifier id = GTCEu.id(name);
        REGISTRATE.addLang("tag_prefix", id, lang);
        return REGISTRATE.simple(name, GTRegistries.Keys.TAG_PREFIX,
                () -> new TagPrefix(id, idPattern, commonItemTag(tagPath), materialAmount, icon, generateBlock, maxStackSize,
                        generationCondition));
    }

    private static boolean generateLowQualityGem(Material material) {
        return material.hasProperty(PropertyKey.GEM) && !FMLLoader.getCurrent().isProduction();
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
        return maxStackSize;
    }

    public int getBurnTime(Material material) {
        var dust = material.getProperty(PropertyKey.DUST);
        return dust == null ? 0 : (int) (dust.getBurnTime() * getMaterialAmount(material) / MATERIAL_UNIT);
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
