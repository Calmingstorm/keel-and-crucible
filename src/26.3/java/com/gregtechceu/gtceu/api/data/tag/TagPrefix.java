package com.gregtechceu.gtceu.api.data.tag;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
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
import net.minecraft.tags.TagKey;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;

import java.util.List;

import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

/** The admitted dust forms, with the native prefix metadata. */
public final class TagPrefix {

    // One material unit, GTValues.M in main.
    private static final long MATERIAL_UNIT = 3_628_800;

    public static final RegistryEntry<TagPrefix, TagPrefix> dustSmall = registerDust("small_dust", "small_%s_dust",
            "small_dusts", "Small Pile of %s Dust", MATERIAL_UNIT / 4, "dust_small");
    public static final RegistryEntry<TagPrefix, TagPrefix> dustTiny = registerDust("tiny_dust", "tiny_%s_dust",
            "tiny_dusts", "Tiny Pile of %s Dust", MATERIAL_UNIT / 9, "dust_tiny");
    public static final RegistryEntry<TagPrefix, TagPrefix> dust = registerDust("dust", "%s_dust",
            "dusts", "%s Dust", MATERIAL_UNIT, "dust");

    private final Identifier id;
    private final String idPattern;
    private final TagKey<Item> parentTag;
    private final long materialAmount;
    private final String materialIconType;

    private TagPrefix(Identifier id, String idPattern, TagKey<Item> parentTag, long materialAmount,
                      String materialIconType) {
        this.id = id;
        this.idPattern = idPattern;
        this.parentTag = parentTag;
        this.materialAmount = materialAmount;
        this.materialIconType = materialIconType;
    }

    private static RegistryEntry<TagPrefix, TagPrefix> registerDust(String name, String idPattern, String tagPath,
                                                                   String lang, long materialAmount, String icon) {
        Identifier id = GTCEu.id(name);
        REGISTRATE.addLang("tag_prefix", id, lang);
        return REGISTRATE.simple(name, GTRegistries.Keys.TAG_PREFIX,
                () -> new TagPrefix(id, idPattern, commonItemTag(tagPath), materialAmount, icon));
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
        return true;
    }

    public boolean doGenerateItem(Material material) {
        return material.hasProperty(PropertyKey.DUST);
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
