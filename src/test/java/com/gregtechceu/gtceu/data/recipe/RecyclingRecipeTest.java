package com.gregtechceu.gtceu.data.recipe;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.common.data.GTBlocks;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

@PrefixGameTestTemplate(false)
@GameTestHolder(GTCEu.MOD_ID)
public class RecyclingRecipeTest {

    private static GTRecipe recipe(GameTestHelper helper, String path) {
        var id = GTCEu.id(path);
        return (GTRecipe) helper.getLevel().getRecipeManager().byKey(id)
                .orElseThrow(() -> new GameTestAssertException("Missing " + id)).value();
    }

    @GameTest(template = "empty")
    public static void castConcreteFeedsLightToDarkBath(GameTestHelper helper) {
        var outputs = recipe(helper, "fluid_solidifier/solidify_concrete_block")
                .getOutputContents(ItemRecipeCapability.CAP);
        helper.assertTrue(outputs.size() == 1, "Expected one item output from solidifying concrete");
        var stacks = ItemRecipeCapability.CAP.of(outputs.getFirst().content()).getItems();
        helper.assertTrue(stacks.length == 1 && stacks[0].is(GTBlocks.LIGHT_CONCRETE.asItem()),
                "Expected the solidifier to make the light concrete used by the chemical bath");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void advancedCoverRecyclesItsBaseCoverOnlyOnce(GameTestHelper helper) {
        var recipe = recipe(helper, "macerator/macerate_advanced_item_voiding_cover");

        // The advanced cover contains one ordinary voiding cover, not two. Pin the actual machine
        // outputs as well as comparing boots: two JVMs can agree on the same wrong result.
        Map<String, Integer> outputs = new LinkedHashMap<>();
        for (var output : recipe.getOutputContents(ItemRecipeCapability.CAP)) {
            var stacks = ItemRecipeCapability.CAP.of(output.content()).getItems();
            helper.assertTrue(stacks.length == 1 && output.chance() == output.maxChance(),
                    "Expected a single guaranteed stack per cover recycling output");
            outputs.merge(BuiltInRegistries.ITEM.getKey(stacks[0].getItem()).toString(), stacks[0].getCount(),
                    Integer::sum);
        }
        helper.assertTrue(outputs.equals(Map.of("gtceu:brass_dust", 3, "gtceu:gold_dust", 2,
                "gtceu:iron_dust", 1, "gtceu:tiny_steel_dust", 2)), "Unexpected cover recycling yields: " + outputs);
        helper.assertTrue(recipe.duration == 649, "Unexpected cover recycling duration: " + recipe.duration);
        helper.succeed();
    }
}
