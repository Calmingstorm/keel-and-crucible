package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.MaterialBuilder;
import com.gregtechceu.gtceu.api.data.chemical.material.MaterialRegistration;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedItemIngredient;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.common.data.GTTagPrefixes;
import com.gregtechceu.gtceu.fabric.registry.FabricRecipeRegistries;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.storage.LevelResource;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/** Ports the native furnace regressions and exercises the Fabric addon registration path on a reload. */
public final class FurnaceRecipeGameTest implements FabricGameTest, MaterialRegistration {

    private static final String ADDON = "gtceu_fabric_gametest";
    private static final ResourceLocation RAW_LEAD = id("smelting/smelt_raw_lead_ore_to_ingot");
    private static final ResourceLocation DUST_LEAD = id("smelting/smelt_dust_lead_to_ingot");
    private static Material addonLead;

    @Override
    public void registerMaterials(Consumer<Material> registry) {
        // Keep the production-parity snapshot clean; its separate local/CI test runs cover the fixture.
        if (System.getProperty("kc.f08.snapshotDir") != null || System.getProperty("kc.fabricRecipeSnapshotFile") != null) return;
        addonLead = new MaterialBuilder(ResourceLocation.fromNamespaceAndPath(ADDON, "lead")).ingot(1).createMaterial();
        registry.accept(addonLead);
    }

    @GameTest(template = "gtceu:empty_5x5", timeoutTicks = 500)
    public void furnaceCacheDoesNotCaptureOtherRawOre(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipes = level.getRecipeManager();
        var lead = GTMaterials.Lead.get();
        var result = GTMaterialItems.getItem(GTTagPrefixes.ingot.get(), lead).orElseThrow().value().getDefaultInstance();
        var raw = GTMaterialItems.getItem(GTTagPrefixes.rawOre.get(), lead).orElseThrow().value().getDefaultInstance();
        var flint = new ItemStack(Items.FLINT);
        var tag = TagKey.create(Registries.ITEM, ResourceLocation.parse("c:raw_materials/lead"));
        helper.assertTrue(raw.is(tag) && flint.is(tag), "Raw lead and flint must both be in the raw lead tag");
        var matches = recipes.getRecipesFor(RecipeType.SMELTING, new SingleRecipeInput(raw), level);
        helper.assertTrue(matches.size() == 1 && matches.getFirst().id().equals(RAW_LEAD), "Wrong raw-lead matches: " + matches);
        var flintId = ResourceLocation.parse("kc_gametest:flint_to_prismarine_shard");
        helper.assertTrue(recipes.getRecipesFor(RecipeType.SMELTING, new SingleRecipeInput(flint), level)
                .stream().noneMatch(it -> it.id().equals(RAW_LEAD)), "GT captured flint's cooking recipe");
        helper.assertTrue(recipes.byKey(flintId).isPresent(), "Missing flint recipe fixture");
        var pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, Blocks.FURNACE);
        FurnaceBlockEntity furnace = helper.getBlockEntity(pos);
        furnace.setItem(1, new ItemStack(Items.COAL));
        furnace.setItem(0, raw);
        helper.startSequence().thenWaitUntil(() -> helper.assertFalse(furnace.getItem(2).isEmpty(), "Raw lead did not cook"))
                .thenExecute(() -> {
                    helper.assertTrue(ItemStack.matches(furnace.removeItem(2, 64), result), "Unexpected raw lead output");
                    furnace.setItem(0, flint);
                }).thenWaitUntil(() -> helper.assertFalse(furnace.getItem(2).isEmpty(), "Flint did not cook after raw lead"))
                .thenExecute(() -> helper.assertTrue(furnace.getItem(2).is(Items.PRISMARINE_SHARD), "Furnace captured flint"))
                .thenSucceed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void gtIngotAndDustCookingIngredientsHaveNoTags(GameTestHelper helper) {
        var level = helper.getLevel();
        var ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var ingots = TagKey.create(Registries.ITEM, ResourceLocation.parse("c:ingots"));
        var dusts = TagKey.create(Registries.ITEM, ResourceLocation.parse("c:dusts"));
        var counts = new int[2];
        for (var holder : level.getRecipeManager().getRecipes()) {
            if (!"gtceu".equals(holder.id().getNamespace())) continue;
            var recipe = holder.value();
            int slot = recipe.getType() == RecipeType.SMELTING ? 0 : recipe.getType() == RecipeType.BLASTING ? 1 : -1;
            if (slot == -1) continue;
            var result = recipe.getResultItem(level.registryAccess());
            if (!result.is(ingots) && !result.is(dusts)) continue;
            var input = Recipe.CODEC.encodeStart(ops, recipe).getOrThrow().getAsJsonObject().get("ingredient");
            helper.assertTrue(input != null && !input.isJsonNull() && !containsTag(input), "Tagged input in " + holder.id());
            counts[slot]++;
        }
        helper.assertTrue(counts[0] > 0 && counts[1] > 0, "Expected both smelting and blasting witnesses");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void addonMaterialAndPackOverrideSurviveReload(GameTestHelper helper) throws IOException {
        var server = helper.getLevel().getServer();
        var original = List.copyOf(server.getPackRepository().getSelectedIds());
        var path = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("kc-f11-cooking");
        Files.createDirectories(path.getParent());
        Files.createDirectory(path);
        try {
            var format = SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA);
            Files.writeString(path.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":" + format +
                    ",\"description\":\"F11 test\"}}", StandardOpenOption.CREATE_NEW);
            var file = path.resolve("data/gtceu/recipe/smelting/smelt_dust_lead_to_ingot.json");
            Files.createDirectories(file.getParent());
            Files.writeString(file, """
                    {"type":"minecraft:smelting","ingredient":{"item":"gtceu:lead_dust"},
                     "result":{"id":"minecraft:gold_ingot"},"cookingtime":20}
                    """, StandardOpenOption.CREATE_NEW);
            server.getPackRepository().reload();
            assertDustRecipes(helper, false);
            var enabled = new ArrayList<>(original);
            enabled.add("file/kc-f11-cooking");
            server.reloadResources(enabled).join();
            assertDustRecipes(helper, true);
        } finally {
            try {
                server.reloadResources(original).join();
            } finally {
                try (var files = Files.walk(path)) {
                    for (var file : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(file);
                }
            }
        }
        assertDustRecipes(helper, false);
        helper.succeed();
    }

    private static void assertDustRecipes(GameTestHelper helper, boolean overridden) {
        var level = helper.getLevel();
        var canonical = level.getRecipeManager().byKey(DUST_LEAD).orElseThrow().value();
        var nativeIngot = GTMaterialItems.getItem(GTTagPrefixes.ingot.get(), GTMaterials.Lead.get()).orElseThrow().value();
        helper.assertTrue(canonical.getResultItem(level.registryAccess()).is(overridden ? Items.GOLD_INGOT : nativeIngot),
                "Pack override did not apply or restore the native ID");
        if (addonLead == null) return;
        var dust = GTMaterialItems.getItem(GTTagPrefixes.dust.get(), addonLead).orElseThrow();
        var ingot = GTMaterialItems.getItem(GTTagPrefixes.ingot.get(), addonLead).orElseThrow();
        var addonId = id("smelting/" + ADDON + "/smelt_dust_lead_to_ingot");
        var matches = level.getRecipeManager().getRecipesFor(RecipeType.SMELTING,
                new SingleRecipeInput(dust.value().getDefaultInstance()), level);
        helper.assertTrue(dust.key().location().getNamespace().equals(ADDON) && matches.size() == 1 &&
                matches.getFirst().id().equals(addonId) && matches.getFirst().value().getResultItem(level.registryAccess()).is(ingot.value()),
                "Addon lead collided with GT lead or did not use its actual registered items");
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void dustUnificationProducesNativeCounts(GameTestHelper helper) {
        var level = helper.getLevel();
        var barium = GTMaterials.Barium.get();
        var dust = GTMaterialItems.getItem(GTTagPrefixes.dust.get(), barium).orElseThrow().value();
        var tiny = GTMaterialItems.getItem(GTTagPrefixes.dustTiny.get(), barium).orElseThrow().value();
        var small = GTMaterialItems.getItem(GTTagPrefixes.dustSmall.get(), barium).orElseThrow().value();
        var split = (ShapedRecipe) level.getRecipeManager().byKey(id("shaped/tiny_dust_disassembling_3x3_barium"))
                .orElseThrow().value();
        var input = CraftingInput.of(1, 1, List.of(dust.getDefaultInstance()));
        helper.assertTrue(split.matches(input, level) && ItemStack.matches(split.assemble(input, level.registryAccess()),
                new ItemStack(tiny, 9)), "Incorrect native tiny-dust split");
        var join = (ShapedRecipe) level.getRecipeManager().byKey(id("shaped/small_dust_assembling_barium"))
                .orElseThrow().value();
        var grid = CraftingInput.of(2, 2, List.of(small.getDefaultInstance(), small.getDefaultInstance(),
                small.getDefaultInstance(), small.getDefaultInstance()));
        var wrongGrid = CraftingInput.of(2, 2, List.of(tiny.getDefaultInstance(), small.getDefaultInstance(),
                small.getDefaultInstance(), small.getDefaultInstance()));
        helper.assertTrue(join.matches(grid, level) && !join.matches(wrongGrid, level) &&
                ItemStack.matches(join.assemble(grid, level.registryAccess()), dust.getDefaultInstance()),
                "Incorrect native small-dust assembly");
        helper.succeed();
    }

    private static boolean containsTag(JsonElement json) {
        return json instanceof JsonObject object && (object.has("tag") || object.asMap().values().stream().anyMatch(FurnaceRecipeGameTest::containsTag))
                || json instanceof JsonArray array && array.asList().stream().anyMatch(FurnaceRecipeGameTest::containsTag);
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void projectedCompressorDataUsesLiveSizedIngredients(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        var type = GTRecipeTypes.COMPRESSOR_RECIPES.get();
        var ids = manager.getAllRecipesFor(type).stream().map(holder -> holder.id().getPath()).toList();
        for (var name : List.of("blue_ice", "bricks", "clay", "dripstone_block_from_pointed_dripstone", "glowstone",
                "ice_from_snow", "magma_block", "mud_to_clay", "nether_bricks", "packed_ice", "purpur_block",
                "red_sandstone", "sandstone", "slime_block", "snowballs_to_snow")) {
            helper.assertTrue(ids.contains("compressor/" + name), "Missing compressor datapack recipe: " + name);
        }
        var mud = manager.getAllRecipesFor(type).stream().filter(holder -> holder.id().equals(id("compressor/mud_to_clay")))
                .findFirst().orElseThrow().value();
        var purpur = manager.getAllRecipesFor(type).stream().filter(holder -> holder.id().equals(id("compressor/purpur_block")))
                .findFirst().orElseThrow().value();
        var cap = FabricRecipeRegistries.ITEM.get();
        var output = (SizedItemIngredient) purpur.getOutputContents(cap).getFirst().content();
        helper.assertTrue(mud.duration == 40 && mud.getInputEUt().equals(new EnergyStack(30)) &&
                output.count() == 4 && output.ingredient().test(Items.PURPUR_BLOCK.getDefaultInstance()),
                "Projected non-default EU or sized output changed");
        helper.succeed();
    }

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("gtceu", path); }
}
