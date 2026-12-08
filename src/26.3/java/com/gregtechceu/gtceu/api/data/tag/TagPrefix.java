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

/** The normal dust prefix, the first admitted material form in the 26.3 port. */
public final class TagPrefix {

    public static final RegistryEntry<TagPrefix, TagPrefix> dust = REGISTRATE.simple("dust", GTRegistries.Keys.TAG_PREFIX,
            () -> new TagPrefix(GTCEu.id("dust")));

    // One material unit, GTValues.M in main.
    private static final long MATERIAL_UNIT = 3_628_800;
    private static final TagKey<Item> DUSTS = commonItemTag("dusts");

    private final Identifier id;

    private TagPrefix(Identifier id) {
        this.id = id;
    }

    public static void init() {
        REGISTRATE.addLang("tag_prefix", dust.getId(), "%s Dust");
    }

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
        return "%s_" + id.getPath();
    }

    public boolean doGenerateItem() {
        return true;
    }

    public boolean doGenerateItem(Material material) {
        return material.hasProperty(PropertyKey.DUST);
    }

    public long getMaterialAmount(Material material) {
        return MATERIAL_UNIT;
    }

    public int maxStackSize() {
        return Item.DEFAULT_MAX_STACK_SIZE;
    }

    public String materialIconType() {
        return id.getPath();
    }

    public List<TagKey<Item>> getItemTags(Material material) {
        return List.of(materialTag(material));
    }

    public List<TagKey<Item>> getItemParentTags() {
        return List.of(DUSTS);
    }

    public List<TagKey<Item>> getAllItemTags(Material material) {
        return List.of(materialTag(material), DUSTS);
    }

    private static TagKey<Item> materialTag(Material material) {
        return commonItemTag(DUSTS.location().getPath() + "/" + material.getName());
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
