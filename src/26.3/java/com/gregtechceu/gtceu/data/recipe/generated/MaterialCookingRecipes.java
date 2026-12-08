package com.gregtechceu.gtceu.data.recipe.generated;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.port.recipe.GTRecipePack;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.SmeltingRecipe;

import java.util.Comparator;
import java.util.function.BiConsumer;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** Native dust and raw-ore cooking paths; machine and ore-block processing are still separate. */
@EventBusSubscriber(modid = GTCEu.MOD_ID)
public final class MaterialCookingRecipes {

    private static final Recipe.CommonInfo INFO = new Recipe.CommonInfo(true);
    private static final AbstractCookingRecipe.CookingBookInfo BOOK =
            new AbstractCookingRecipe.CookingBookInfo(CookingBookCategory.MISC, "");
    private static final int COOKING_TIME = 200;

    private MaterialCookingRecipes() {}

    @SubscribeEvent
    public static void generate(GTRecipePack.Generate event) {
        BiConsumer<Identifier, Recipe<?>> output = event::add;
        GTRegistries.MATERIALS.stream().sorted(Comparator.comparing(Material::getResourceLocation))
                .filter(material -> !material.hasFlag(MaterialFlags.DISABLE_MATERIAL_RECIPES))
                .forEach(material -> {
                    dustToIngot(output, material);
                    rawToIngot(output, material);
                });
    }

    private static void dustToIngot(BiConsumer<Identifier, Recipe<?>> output, Material material) {
        // The EBF/hot-ingot property family is not admitted in this slice.
        if (!material.hasProperty(PropertyKey.INGOT) || material.hasProperty(PropertyKey.GEM)
                || material.hasAnyOfFlags(MaterialFlags.FLAMMABLE, MaterialFlags.NO_SMELTING, MaterialFlags.IS_MAGNETIC)) {
            return;
        }
        var input = GTMaterialItems.getItem(TagPrefix.dust.value(), material);
        var result = GTMaterialItems.getItem(TagPrefix.ingot.value(), material);
        if (input == null || result == null) return;
        var name = "smelt_dust_" + material.getName() + "_to_ingot";
        add(output, material, "smelting", name,
                new SmeltingRecipe(INFO, BOOK, Ingredient.of(input.asItem()), new ItemStackTemplate(result.asItem()),
                        0.0f, COOKING_TIME));
    }

    private static void rawToIngot(BiConsumer<Identifier, Recipe<?>> output, Material material) {
        var ore = material.getProperty(PropertyKey.ORE);
        if (ore == null) return;
        var smeltingMaterial = ore.getDirectSmeltResult() == null ? material : ore.getDirectSmeltResult().value();
        if (!smeltingMaterial.hasProperty(PropertyKey.INGOT)
                || smeltingMaterial.hasFlag(MaterialFlags.NO_ORE_SMELTING)) {
            return;
        }

        // The actual material/prefix registration is the boundary. A tag member, preferred unification
        // stack, or guessed namespace could capture another mod's item in the furnace's last-match cache.
        var input = GTMaterialItems.getItem(TagPrefix.rawOre.value(), material);
        var result = GTMaterialItems.getItem(TagPrefix.ingot.value(), smeltingMaterial);
        if (input == null || result == null) return;
        var ingredient = Ingredient.of(input.asItem());
        var ingot = new ItemStackTemplate(result.asItem(), ore.getOreMultiplier());
        var name = "smelt_raw_" + material.getName() + "_ore_to_ingot";
        var experience = 0.7f; // Same fixed raw-ore XP as OreRecipeHandler.processRawOre.
        add(output, material, "smelting", name, new SmeltingRecipe(INFO, BOOK, ingredient, ingot,
                experience, COOKING_TIME));
        add(output, material, "blasting", name, new BlastingRecipe(INFO, BOOK, ingredient, ingot,
                experience, COOKING_TIME));
    }

    private static void add(BiConsumer<Identifier, Recipe<?>> output, Material material,
                            String kind, String name, AbstractCookingRecipe recipe) {
        // kc.5 kept GT's IDs stable and disambiguated same-path addon materials under the GT recipe namespace.
        String namespace = material.getModid();
        String path = kind + "/" + (GTCEu.MOD_ID.equals(namespace) ? name : namespace + "/" + name);
        output.accept(GTCEu.id(path), recipe);
    }
}
