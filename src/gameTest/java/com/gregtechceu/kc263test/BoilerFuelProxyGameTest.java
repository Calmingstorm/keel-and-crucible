package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.BoilerFuelProxy;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CookingFuel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.providers.number.floats.ResolvableFloat;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.loot.NeoForgeLootContextParams;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Optional;

final class BoilerFuelProxyGameTest {

    private static final BlockPos PROCESSOR = new BlockPos(0, 1, 0);
    private static final GTRecipeType SMALL = GTRecipeTypes.STEAM_BOILER_RECIPES;
    private static final GTRecipeType LARGE = GTRecipeTypes.LARGE_BOILER_RECIPES;

    static void register(IEventBus bus) {
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION, entries -> entries.register(
                Identifier.fromNamespaceAndPath(PortGameTests.MOD_ID, "boiler_fuel_proxy"), BoilerFuelProxyGameTest::testFuel)));
    }

    private static void testFuel(GameTestHelper test) {
        test.setBlock(PROCESSOR, Blocks.FURNACE);
        var coal = new ItemStack(Items.COAL, 12);
        checkFuel(test, SMALL, coal, "minecraft_coal", 1600);
        checkFuel(test, LARGE, coal, "minecraft_coal", 400);

        test.setBlock(PROCESSOR, Blocks.BLAST_FURNACE);
        checkFuel(test, SMALL, coal, "minecraft_coal", 800);
        checkFuel(test, LARGE, coal, "minecraft_coal", 200);
        test.setBlock(PROCESSOR, Blocks.FURNACE);

        var custom = new ItemStack(Items.PAPER, 5);
        custom.set(DataComponents.COOKING_FUEL, new CookingFuel(new ResolvableInt.Constant(239), new ResolvableFloat.Constant(3)));
        checkFuel(test, SMALL, custom, "minecraft_paper", 239);
        checkFuel(test, LARGE, custom, "minecraft_paper", 59);
        custom.set(DataComponents.COOKING_FUEL, new CookingFuel(new ResolvableInt.Constant(401), new ResolvableFloat.Constant(1)));
        checkFuel(test, LARGE, custom, "minecraft_paper", 100);
        test.assertTrue(coal.getCount() == 12 && custom.getCount() == 5, "Proxy consumed a stack");

        var lavaBucket = new ItemStack(Items.LAVA_BUCKET);
        test.assertTrue(lavaBucket.has(DataComponents.COOKING_FUEL), "Lava must be furnace fuel for this rejection witness");
        for (var rejected : new ItemStack[] { lavaBucket, new ItemStack(Items.PAPER), ItemStack.EMPTY }) {
            test.assertTrue(BoilerFuelProxy.createRecipe(SMALL, rejected, context(test, rejected)) == null &&
                    BoilerFuelProxy.createRecipe(LARGE, rejected, context(test, rejected)) == null,
                    "Filled fluid container or nonfuel accepted: " + rejected);
        }

        var server = test.getLevel().getServer();
        var enabled = new ArrayList<>(server.getPackRepository().getSelectedIds());
        var pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("boiler-fuel-probe");
        var provider = pack.resolve("data/minecraft/context_int_provider/cooking/time_coal.json");
        try {
            Files.createDirectories(provider.getParent());
            Files.writeString(pack.resolve("pack.mcmeta"), """
                    {"pack":{"description":"Boiler fuel provider probe","min_format":[121,0],"max_format":[121,0]}}
                    """);
            Files.writeString(provider, "1237");
        } catch (IOException error) {
            throw new IllegalStateException("Could not write isolated GameTest pack", error);
        }
        var withOverride = new ArrayList<>(enabled);
        withOverride.add("file/boiler-fuel-probe");
        server.getPackRepository().reload();
        server.reloadResources(withOverride).join();
        checkFuel(test, SMALL, coal, "minecraft_coal", 1237);
        checkFuel(test, LARGE, coal, "minecraft_coal", 309);
        server.reloadResources(enabled).join();
        checkFuel(test, SMALL, coal, "minecraft_coal", 1600);
        checkFuel(test, LARGE, coal, "minecraft_coal", 400);
        test.succeed();
    }

    private static LootContext context(GameTestHelper test, ItemStack input) {
        var furnace = test.getBlockEntity(PROCESSOR, AbstractFurnaceBlockEntity.class);
        // Same processing parameters as the native furnace, using a real block in the test world.
        return new LootContext.Builder(new LootParams.Builder(test.getLevel())
                .withParameter(LootContextParams.BLOCK_ENTITY, furnace)
                .withParameter(LootContextParams.BLOCK_STATE, furnace.getBlockState())
                .withParameter(LootContextParams.CONTAINER, furnace)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(furnace.getBlockPos()))
                .withOptionalParameter(NeoForgeLootContextParams.QUERIED_STACK, input.isEmpty() ? null : input)
                .create(LootContextParamSets.CONTAINER_PROCESS)).create(Optional.empty());
    }

    private static void checkFuel(GameTestHelper test, GTRecipeType type, ItemStack input, String suffix, int ticks) {
        var recipe = BoilerFuelProxy.createRecipe(type, input, context(test, input));
        var id = GTCEu.id("/" + type.id.getPath() + "/" + suffix);
        test.assertTrue(recipe != null && id.equals(recipe.getId()) && recipe.getType() == type &&
                recipe.getSerializer() == type.getSerializer() && recipe.recipeCategory == type.getCategory() &&
                recipe.duration == ticks, "Wrong proxy identity or duration for " + id + ": " +
                (recipe == null ? "absent" : recipe.duration) + " (expected " + ticks + ")");
        var items = recipe.inputs.get(ItemRecipeCapability.CAP);
        test.assertTrue(recipe.inputs.size() == 1 && items != null && items.size() == 1 && recipe.outputs.isEmpty() &&
                recipe.tickInputs.isEmpty() && recipe.tickOutputs.isEmpty(), "Proxy has non-fuel IO: " + id);
        var ingredient = ItemRecipeCapability.CAP.of(items.getFirst().content());
        test.assertTrue(ingredient.count() == 1 && ingredient.test(input), "Proxy must match one item: " + id);
        if (!input.isComponentsPatchEmpty()) {
            test.assertTrue(!ingredient.test(input.getItem().getDefaultInstance()), "Proxy lost the strict component check: " + id);
        }
        GTCEu.LOGGER.info("KC263_N14_PROXY {} {} ticks", id, recipe.duration);
    }
}
