package com.gregtechceu.gtceu.data.recipe.generated;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeSerializer.RecipeParallels;
import com.gregtechceu.gtceu.api.recipe.RecipeIO;
import com.gregtechceu.gtceu.api.recipe.category.GTRecipeCategory;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.common.data.GTMaterialBlocks;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.port.recipe.GTRecipePack;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static com.gregtechceu.gtceu.api.data.tag.TagPrefix.MATERIAL_UNIT;

/** Main's prefix recycling for the admitted native, single-material forms. */
@EventBusSubscriber(modid = GTCEu.MOD_ID)
public final class RecyclingRecipeHandler {

    private static final int MILLIBUCKETS_PER_INGOT = 144; // GTValues.L
    private static final int LV_AMPS_ONE = 30; // GTValues.VA[LV]

    private RecyclingRecipeHandler() {}

    @SubscribeEvent
    public static void generate(GTRecipePack.Generate generation) {
        // Only these admitted prefixes enable recycling on main. Arc, blast properties and
        // composite ItemMaterialInfo are separate paths, not inferred from tags or item names.
        var prefixes = List.of(TagPrefix.block.value(), TagPrefix.dust.value(), TagPrefix.ingot.value());
        var inputs = new ArrayList<Form>();
        for (var material : GTRegistries.MATERIALS) {
            if (!GTCEu.MOD_ID.equals(material.getModid()) || !material.hasProperty(PropertyKey.DUST)
                    || material.hasAnyOfFlags(MaterialFlags.DISABLE_MATERIAL_RECIPES, MaterialFlags.IS_MAGNETIC)) continue;
            for (var prefix : prefixes) {
                var item = nativeForm(prefix, material);
                if (item != null && prefix.getMaterialAmount(material) >= MATERIAL_UNIT / 9) {
                    inputs.add(new Form(item, prefix, material));
                }
            }
        }
        // kc.4 orders material-info inputs by registry ID. Apply the same rule to native inputs.
        inputs.sort(Comparator.comparing(form -> BuiltInRegistries.ITEM.getKey(form.item())));
        for (var input : inputs) {
            if (input.prefix() != TagPrefix.dust.value()) macerate(generation, input);
            extract(generation, input);
        }
    }

    private static @Nullable Item nativeForm(TagPrefix prefix, Material material) {
        var item = GTMaterialItems.getItem(prefix, material);
        if (item != null) return item.asItem();
        var block = GTMaterialBlocks.getBlock(prefix, material);
        return block == null ? null : block.asItem();
    }

    private static void macerate(GTRecipePack.Generate generation, Form form) {
        // Ingot and storage block amounts are whole dust units. There is exactly one candidate,
        // so kc.4's multi-output ordering/deduplication cannot change this allocation.
        var dust = nativeForm(TagPrefix.dust.value(), form.material());
        long amount = form.amount();
        if (dust == null || amount % MATERIAL_UNIT != 0) return;
        int count = Math.toIntExact(amount / MATERIAL_UNIT);
        var category = form.prefix() == TagPrefix.ingot.value() ? GTRecipeTypes.MACERATOR_RECIPES.getCategory()
                : GTRecipeTypes.MACERATOR_RECYCLING;
        add(generation, "macerate_", form, category, SizedIngredient.of(form.item(), 1),
                ItemRecipeCapability.CAP, SizedIngredient.of(dust, count),
                duration((long) count * MATERIAL_UNIT, form.material()), 2);
    }

    private static void extract(GTRecipePack.Generate generation, Form form) {
        var ingot = form.material().getProperty(PropertyKey.INGOT);
        var target = ingot != null && ingot.getMacerateInto() != null
                ? ingot.getMacerateInto().value() : form.material();
        var fluid = target.getFluid();
        if (fluid == null) return;

        // Main uses the first specific unification tag, not the parent tag. Resolve it from
        // the incoming load, so replacing that tag on reload cannot read stale membership.
        var input = SizedIngredient.of(form.item(), 1);
        var tags = form.prefix().getItemTags(form.material());
        if (!tags.isEmpty() && generation.hasItems(tags.getFirst())) {
            var tag = generation.registries().lookupOrThrow(Registries.ITEM).getOrThrow(tags.getFirst());
            input = new SizedIngredient(Ingredient.of(tag), 1);
        }
        int volume = Math.toIntExact(form.amount() * MILLIBUCKETS_PER_INGOT / MATERIAL_UNIT);
        add(generation, "extract_", form, GTRecipeTypes.EXTRACTOR_RECYCLING, input,
                FluidRecipeCapability.CAP, SizedFluidIngredient.of(fluid, volume),
                duration(form.amount(), form.material()), LV_AMPS_ONE);
    }

    private static int duration(long amount, Material material) {
        return Math.toIntExact(Math.max(1, amount * material.getMass() / MATERIAL_UNIT));
    }

    private static void add(GTRecipePack.Generate generation, String operation, Form form, GTRecipeCategory category,
                            SizedIngredient input, RecipeCapability<?> outputCapability, Object output,
                            int duration, int eut) {
        var type = category.getRecipeType();
        var io = new RecipeIO(Map.of(ItemRecipeCapability.CAP, guaranteed(input)),
                Map.of(outputCapability, guaranteed(output)),
                Map.of(EURecipeCapability.CAP, guaranteed(new EnergyStack(eut, 1))),
                Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
        var id = type.id.withSuffix("/" + operation + BuiltInRegistries.ITEM.getKey(form.item()).getPath());
        generation.add(id, new GTRecipe(type, io, List.of(), new CompoundTag(), duration,
                new RecipeParallels(1, 1, 1), category, -1, true));
    }

    private static List<Content> guaranteed(Object value) {
        int max = ChanceLogic.getMaxChancedValue();
        return List.of(new Content(value, max, max));
    }

    private record Form(Item item, TagPrefix prefix, Material material) {
        long amount() {
            return prefix.getMaterialAmount(material);
        }
    }
}
