package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeCondition;
import com.gregtechceu.gtceu.api.recipe.content.ContentModifier;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.IntProviderFluidIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedFluidIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedItemIngredient;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.common.data.GTSoundEntries;
import com.gregtechceu.gtceu.fabric.registry.FabricRecipeRegistries;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class MachineFluidRecipeGameTest implements FabricGameTest {

    private static final String PACK_DIR = "kc-machine-fluid-test";
    private static final String PACK_ID = "file/" + PACK_DIR;
    private static final String SNOWBALL = "extractor/snowball_extraction";

    @GameTest(template = EMPTY_STRUCTURE)
    public void canonicalMachineRecipes(GameTestHelper helper) {
        var extractor = GTRecipeTypes.EXTRACTOR_RECIPES.get();
        var macerator = GTRecipeTypes.MACERATOR_RECIPES.get();
        var recycling = GTRecipeTypes.MACERATOR_RECYCLING.get();
        var item = FabricRecipeRegistries.ITEM.get();
        var fluid = FabricRecipeRegistries.FLUID.get();
        for (var type : List.of(extractor, macerator)) {
            helper.assertTrue(BuiltInRegistries.RECIPE_TYPE.getHolderOrThrow(type.getKey()).value() == type
                            && BuiltInRegistries.RECIPE_SERIALIZER.get(type.id) == type.getSerializer()
                            && FabricRecipeRegistries.RECIPE_CATEGORIES.get(type.id) == type.getCategory()
                            && type.getMaxInputs(item) == 1 && type.getDefaultEUt().equals(new EnergyStack(2)),
                    "Native recipe registry identities or metadata lost: " + type);
        }
        helper.assertTrue(extractor.getSound() == null && extractor.getDefaultDuration() == 400
                        && extractor.getMaxOutputs(item) == 1 && extractor.getMaxOutputs(fluid) == 1
                        && macerator.getSound() == GTSoundEntries.MACERATOR.holder()
                        && macerator.getDefaultDuration() == 150 && macerator.getMaxOutputs(item) == 4
                        && macerator.getMaxOutputs(fluid) == 0 && recycling.getRecipeType() == macerator
                        && !recycling.isDefault() && recycling.isXEIVisible(), "Machine type or category metadata differs");

        var manager = helper.getLevel().getRecipeManager();
        var snowball = recipe(helper, SNOWBALL);
        var snowBlock = recipe(helper, "extractor/snow_block_extraction");
        var bone = recipe(helper, "macerator/macerate_bone");
        var melon = recipe(helper, "macerator/macerate_melon_block");
        helper.assertTrue(snowball.getType() == extractor && snowBlock.recipeCategory == extractor.getCategory()
                        && snowball.duration == 32 && snowball.getInputEUt().voltage() == 4
                        && snowBlock.duration == 128 && fluidOutput(snowBlock).droplets() == FluidConstants.BUCKET
                        && itemInput(snowball).test(new ItemStack(Items.SNOWBALL)), "Canonical snow extraction changed");
        var water = fluidOutput(snowball);
        helper.assertTrue(water.amount() == 250 && water.droplets() == FluidConstants.BUCKET / 4
                        && water.test(FluidVariant.of(Fluids.WATER), water.droplets())
                        && !water.test(FluidVariant.of(Fluids.WATER), water.droplets() - 1)
                        && !water.test(FluidVariant.of(Fluids.LAVA), water.droplets()), "Fluid identity/amount lost");
        var boneMeal = (SizedItemIngredient) bone.getOutputContents(item).getFirst().content();
        helper.assertTrue(bone.duration == 200 && bone.getInputEUt().voltage() == 2
                        && bone.recipeCategory == recycling && itemInput(bone).test(new ItemStack(Items.BONE))
                        && boneMeal.test(new ItemStack(Items.BONE_MEAL, 5))
                        && !boneMeal.test(new ItemStack(Items.BONE_MEAL, 4))
                        && recycling.getRecipes(manager).stream().anyMatch(holder -> holder.value() == bone)
                        && macerator.getCategory().getRecipes(manager).stream().anyMatch(holder -> holder.value() == melon)
                        && melon.getOutputContents(item).get(1).chance() == 8500,
                "Canonical recycling or macerator byproduct changed");
        for (var live : List.of(snowball, bone, melon)) assertRoundTrip(helper, live);
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void fluidIngredientDispatch(GameTestHelper helper) {
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        for (String json : List.of("[]", "{\"fluid\":\"minecraft:empty\"}",
                "{\"type\":\"test:unknown\",\"fluid\":\"minecraft:water\"}",
                "{\"fluid\":\"minecraft:water\",\"tag\":\"minecraft:lava\"}")) {
            helper.assertTrue(FluidIngredient.CODEC.parse(ops, JsonParser.parseString(json)).error().isPresent(),
                    "Malformed or unsupported ingredient decoded: " + json);
        }
        var simple = SizedFluidIngredient.NESTED_CODEC.parse(ops, JsonParser.parseString("""
                {"ingredient":[{"fluid":"minecraft:water"},{"tag":"minecraft:lava"}]}
                """)).getOrThrow();
        helper.assertTrue(simple.droplets() == FluidConstants.BUCKET
                        && simple.test(FluidVariant.of(Fluids.WATER), simple.droplets())
                        && simple.test(FluidVariant.of(Fluids.LAVA), simple.droplets())
                        && !simple.test(FluidVariant.blank(), simple.droplets()), "Default amount or compound matching changed");
        var exact = FluidVariant.of(Fluids.WATER, namePatch(false));
        var extra = FluidVariant.of(Fluids.WATER, namePatch(true));
        for (boolean strict : List.of(false, true)) {
            var ingredient = SizedFluidIngredient.NESTED_CODEC.parse(ops, JsonParser.parseString("""
                    {"amount":250,"ingredient":{"type":"gtceu:components","fluids":["minecraft:water"],
                    "components":{"minecraft:custom_name":"Tuned"},"strict":%s}}
                    """.formatted(strict))).getOrThrow();
            helper.assertTrue(ingredient.test(exact, ingredient.droplets())
                            && ingredient.test(extra, ingredient.droplets()) != strict
                            && !ingredient.test(FluidVariant.of(Fluids.WATER), ingredient.droplets())
                            && !ingredient.test(FluidVariant.of(Fluids.LAVA, namePatch(false)), ingredient.droplets())
                            && ingredient.ingredient().variants().toList().equals(List.of(exact)),
                    "Strict/subset fluid components or representatives differ");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void packReloadBindsLiveFluidTagAndRestoresCanonicalRecipe(GameTestHelper helper) throws IOException {
        var server = helper.getLevel().getServer();
        var before = recipe(helper, SNOWBALL);
        var original = List.copyOf(server.getPackRepository().getSelectedIds());
        var pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(PACK_DIR);
        Files.createDirectories(pack.getParent());
        Files.createDirectory(pack); // Fail instead of overwriting a pre-existing pack.
        try {
            int format = SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA);
            write(pack.resolve("pack.mcmeta"), """
                    {"pack":{"pack_format":%d,"description":"K23 fluid recipe reload test"}}
                    """.formatted(format));
            var tag = pack.resolve("data/gtceu/tags/fluid/k23_recipe_test.json");
            write(tag, """
                    {"replace":true,"values":["minecraft:water"]}
                    """);
            write(pack.resolve("data/gtceu/recipe/" + SNOWBALL + ".json"), """
                    {"type":"gtceu:extractor","duration":37,
                     "inputs":{"gtceu:item":[{"content":{"ingredient":{"item":"minecraft:snowball"}}}]},
                     "outputs":{"gtceu:fluid":[{"content":{"amount":275,"ingredient":{"type":"gtceu:int_provider",
                       "count_provider":{"type":"minecraft:uniform","min_inclusive":225,"max_inclusive":275},
                       "inner":{"type":"gtceu:components","fluids":"#gtceu:k23_recipe_test",
                         "components":{"minecraft:custom_name":"Tuned"},"strict":true}}}}]},
                     "recipeConditions":[{"type":"gtceu:dimension","dimension":"minecraft:overworld"},
                                         {"type":"gtceu:dimension","dimension":"minecraft:the_nether"}],
                     "tickInputs":{"gtceu:eu":[{"content":4}]}}
                    """);
            server.getPackRepository().reload();
            helper.assertTrue(server.getPackRepository().isAvailable(PACK_ID), "Fixture pack was not discovered");
            var enabled = new ArrayList<>(original);
            enabled.add(PACK_ID);
            server.reloadResources(enabled).join();
            var modified = recipe(helper, SNOWBALL);
            var content = fluidOutput(modified);
            var candidate = FluidVariant.of(Fluids.WATER, namePatch(false));
            var namedLava = FluidVariant.of(Fluids.LAVA, namePatch(false));
            helper.assertTrue(modified != before && modified.duration == 37
                            && content.test(candidate, content.droplets()) && !content.test(namedLava, content.droplets()),
                    "Live recipe manager did not apply the pack recipe and fluid tag");
            var context = new RecipeCondition.Context(helper.getLevel(), helper.absolutePos(net.minecraft.core.BlockPos.ZERO));
            helper.assertTrue(modified.conditions.get(0).check(context) && !modified.conditions.get(1).check(context),
                    "Reloaded machine recipe did not preserve true and false dimension predicates");

            var ranged = (IntProviderFluidIngredient) content.ingredient();
            var copy = (IntProviderFluidIngredient) FabricRecipeRegistries.FLUID.get().copyContent(content).ingredient();
            int roll = copy.rollSampledCount(RandomSource.create(17));
            helper.assertTrue(roll >= 225 && roll <= 275 && copy.collapse(RandomSource.create(6)).amount() == roll
                            && ranged.sampledCount() == -1, "Ranged fluid copy or stable sampling mutated its recipe template");
            var scaled = FabricRecipeRegistries.FLUID.get().copyContent(content, ContentModifier.multiplier(2));
            helper.assertTrue(scaled.amount() == 550 && ((IntProviderFluidIngredient) scaled.ingredient())
                    .countProvider().getMinValue() == 450, "Fluid modifier scaled the wrong value");
            copy.reset();
            helper.assertTrue(copy.sampledCount() == -1, "Ranged fluid reset failed");
            assertRoundTrip(helper, modified);

            write(tag, """
                    {"replace":true,"values":["minecraft:lava"]}
                    """);
            server.reloadResources(enabled).join();
            helper.assertTrue(!content.test(candidate, content.droplets()) && content.test(namedLava, content.droplets())
                            && content.ingredient().variants().toList().equals(List.of(namedLava))
                            && recipe(helper, SNOWBALL) != modified,
                    "Fluid predicate retained stale tag matches or representatives on second reload");
        } finally {
            try {
                server.reloadResources(original).join();
            } finally {
                try (var files = Files.walk(pack)) {
                    for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
                }
                server.getPackRepository().reload();
            }
        }
        var restored = recipe(helper, SNOWBALL);
        helper.assertTrue(restored != before && restored.duration == before.duration && fluidOutput(restored).amount() == 250,
                "Canonical recipe did not return after disabling the probe pack");
        helper.succeed();
    }

    private static void write(Path path, String text) {
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, text);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static DataComponentPatch namePatch(boolean extra) {
        var builder = DataComponentPatch.builder().set(DataComponents.CUSTOM_NAME, Component.literal("Tuned"));
        if (extra) builder.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return builder.build();
    }

    private static GTRecipe recipe(GameTestHelper helper, String path) {
        return (GTRecipe) helper.getLevel().getRecipeManager().byKey(FabricRegistryBootstrap.id(path)).orElseThrow().value();
    }

    private static SizedFluidIngredient fluidOutput(GTRecipe recipe) {
        return (SizedFluidIngredient) recipe.getOutputContents(FabricRecipeRegistries.FLUID.get()).getFirst().content();
    }

    private static SizedItemIngredient itemInput(GTRecipe recipe) {
        return (SizedItemIngredient) recipe.getInputContents(FabricRecipeRegistries.ITEM.get()).getFirst().content();
    }

    private static void assertRoundTrip(GameTestHelper helper, GTRecipe live) {
        var access = helper.getLevel().registryAccess();
        var ops = access.createSerializationContext(JsonOps.INSTANCE);
        var packet = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        try {
            var json = Recipe.CODEC.encodeStart(ops, live).getOrThrow();
            var decoded = (GTRecipe) Recipe.CODEC.parse(ops, json).getOrThrow();
            RecipeHolder.STREAM_CODEC.encode(packet, new RecipeHolder<>(live.getId(), live));
            var synced = (GTRecipe) RecipeHolder.STREAM_CODEC.decode(packet).value();
            helper.assertTrue(!packet.isReadable() && live.getId().equals(synced.getId())
                            && decoded.getType() == live.getType() && synced.getType() == live.getType()
                            && decoded.recipeCategory == live.recipeCategory && synced.recipeCategory == live.recipeCategory
                            && Recipe.CODEC.encodeStart(ops, decoded).getOrThrow().equals(json)
                            && Recipe.CODEC.encodeStart(ops, synced).getOrThrow().equals(json),
                    "Recipe JSON or vanilla holder sync changed " + live.getId());
        } finally {
            packet.release();
        }
    }
}
