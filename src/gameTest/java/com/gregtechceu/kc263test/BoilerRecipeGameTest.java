package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SimpleFluidIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class BoilerRecipeGameTest {

    private static final Identifier TEST_ID = GTCEu.id("kc263test:boiler_recipes");
    private static final String SMALL = "steam_boiler";
    private static final String LARGE = "large_boiler";

    // Pinned main 35b1af9b5: FuelRecipes plus the small boiler's /4 build hook.
    // The explicit large Creosote entry replaces the 87-tick child at the same ID.
    private static final Map<String, Fuel> EXPECTED = Map.of(
            "gtceu:steam_boiler/minecraft_lava", new Fuel(SMALL, "minecraft:lava", 100, 900),
            "gtceu:steam_boiler/gtceu_creosote", new Fuel(SMALL, "gtceu:creosote", 250, 350),
            "gtceu:large_boiler/minecraft_lava", new Fuel(LARGE, "minecraft:lava", 100, 225),
            "gtceu:large_boiler/gtceu_creosote", new Fuel(LARGE, "gtceu:creosote", 250, 35),
            "gtceu:large_boiler/gtceu_biomass", new Fuel(LARGE, "gtceu:biomass", 40, 85),
            "gtceu:large_boiler/gtceu_oil", new Fuel(LARGE, "gtceu:oil", 200, 50),
            "gtceu:large_boiler/gtceu_heavy_oil", new Fuel(LARGE, "gtceu:heavy_oil", 32, 50),
            "gtceu:large_boiler/gtceu_sulfuric_heavy_fuel", new Fuel(LARGE, "gtceu:sulfuric_heavy_fuel", 32, 50),
            "gtceu:large_boiler/gtceu_heavy_fuel", new Fuel(LARGE, "gtceu:heavy_fuel", 16, 90),
            "gtceu:large_boiler/gtceu_fish_oil", new Fuel(LARGE, "gtceu:fish_oil", 160, 50));

    private BoilerRecipeGameTest() {}

    static void register(IEventBus bus) {
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION,
                entries -> entries.register(TEST_ID, BoilerRecipeGameTest::test)));
    }

    private static void test(GameTestHelper test) {
        var server = test.getLevel().getServer();
        var manager = server.getRecipeManager();
        var registry = server.reloadableRegistries().lookup().lookupOrThrow(Registries.RECIPE);
        var small = GTRecipeTypes.STEAM_BOILER_RECIPES;
        var large = GTRecipeTypes.LARGE_BOILER_RECIPES;
        var scoped = new TreeMap<String, RecipeHolder<?>>();
        for (var holder : manager.getRecipes()) {
            var id = holder.id().identifier().toString();
            var type = holder.value().getType();
            if (type == small || type == large || id.startsWith("gtceu:steam_boiler/")
                    || id.startsWith("gtceu:large_boiler/")) {
                test.assertTrue(scoped.putIfAbsent(id, holder) == null, "Duplicate boiler holder " + id);
            }
        }
        test.assertTrue(scoped.keySet().equals(EXPECTED.keySet()),
                "Expected boiler IDs " + new TreeMap<>(EXPECTED).keySet() + "; live IDs " + scoped.keySet());

        var snapshot = new ArrayList<String>();
        for (var entry : scoped.entrySet()) {
            var id = entry.getKey();
            var holder = entry.getValue();
            var expected = EXPECTED.get(id);
            var key = ResourceKey.create(Registries.RECIPE, GTCEu.id(id));
            test.assertTrue(holder.id().equals(key) && manager.byKey(key).orElseThrow() == holder
                    && registry.getOrThrow(key).value() == holder.value(), "Wrong live holder for " + id);
            if (!(holder.value() instanceof GTRecipe recipe)) {
                throw test.assertionException("Not a native GT recipe: " + id);
            }
            var type = expected.type().equals(SMALL) ? small : large;
            var typeId = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
            test.assertTrue(recipe.getType() == type && GTCEu.id(expected.type()).equals(typeId)
                    && recipe.getSerializer() == type.getSerializer() && recipe.recipeCategory == type.getCategory(),
                    "Wrong boiler type, serializer or category for " + id);

            var inputs = recipe.inputs.get(FluidRecipeCapability.CAP);
            test.assertTrue(recipe.inputs.size() == 1 && inputs != null && inputs.size() == 1
                    && recipe.tickInputs.isEmpty() && recipe.outputs.isEmpty() && recipe.tickOutputs.isEmpty()
                    && recipe.conditions.isEmpty(), "Expected exactly one unconditional fluid input for " + id);
            var content = inputs.getFirst();
            int guaranteed = ChanceLogic.getMaxChancedValue();
            test.assertTrue(content.chance() == guaranteed && content.maxChance() == guaranteed,
                    "Unexpected fuel input chance for " + id);
            if (!(content.content() instanceof SizedFluidIngredient ingredient)) {
                throw test.assertionException("Not a native sized fluid ingredient: " + id);
            }
            if (!(ingredient.ingredient() instanceof SimpleFluidIngredient simple)) {
                throw test.assertionException("Not a native simple fluid ingredient: " + id);
            }
            var expectedTag = TagKey.create(Registries.FLUID, GTCEu.id("c:" + GTCEu.id(expected.fluid()).getPath()));
            var observedTag = simple.fluidSet().unwrapKey()
                    .orElseThrow(() -> test.assertionException("Expected a fluid tag for " + id));
            test.assertTrue(observedTag.equals(expectedTag),
                    "Wrong fluid tag for " + id + ": expected " + expectedTag + ", got " + observedTag);
            // K25's cold main snapshot resolves c:lava to both variants and GT tags to source only.
            var expectedFluids = expected.fluid().equals("minecraft:lava")
                    ? List.of("minecraft:flowing_lava", "minecraft:lava") : List.of(expected.fluid());
            var observedFluids = simple.fluids().stream()
                    .map(fluid -> BuiltInRegistries.FLUID.getKey(fluid.value()).toString()).sorted().toList();
            test.assertTrue(observedFluids.equals(expectedFluids),
                    "Wrong fluid tag membership for " + id + ": expected " + expectedFluids + ", got " + observedFluids);
            test.assertTrue(ingredient.amount() == expected.amount(),
                    "Wrong fluid amount for " + id + ": expected " + expected.amount() + ", got " + ingredient.amount());
            for (var fluidId : expectedFluids) {
                var fluid = BuiltInRegistries.FLUID.get(GTCEu.id(fluidId)).orElseThrow().value();
                test.assertTrue(ingredient.test(new FluidStack(fluid, expected.amount()))
                        && !ingredient.test(new FluidStack(fluid, expected.amount() - 1)),
                        "Wrong ingredient matching at the mB threshold for " + id + " with " + fluidId);
            }
            test.assertTrue(recipe.duration == expected.duration(),
                    "Wrong duration for " + id + ": expected " + expected.duration() + ", got " + recipe.duration);

            snapshot.add(typeId + "\t" + holder.id().identifier() + "\t" + observedTag.location() + "\t"
                    + String.join(",", observedFluids) + "\t" + ingredient.amount() + "\t" + recipe.duration);
        }

        // Strip the log prefix and compare the BOILER_RECIPE rows across clean runs.
        // Columns: recipe type, holder ID, fluid tag, sorted fluid IDs, mB, ticks. Rows sorted by holder ID.
        for (var line : snapshot) {
            GTCEu.LOGGER.info("BOILER_RECIPE\t{}", line);
        }
        test.succeed();
    }

    private record Fuel(String type, String fluid, int amount, int duration) {}
}
