package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.block.property.GTBlockStateProperties;
import com.gregtechceu.gtceu.fabric.GTFabric;
import com.gregtechceu.gtceu.fabric.render.BlockRenderSnapshot;
import com.gregtechceu.gtceu.fabric.render.RenderSnapshotBlockEntity;
import com.gregtechceu.gtceu.fabric.render.ber.MachineDetailSnapshot;

import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class BootstrapGameTest implements FabricGameTest {

    private static final String RECIPE_LIFECYCLE_BATCH = "bootstrapRecipeLifecycle";
    private static MinecraftServer serverWithLoadedRecipes;
    private static boolean sawLoadedRecipesBeforeBatch;

    static {
        RecipeSnapshotLifecycle.register(server -> {
            if (server instanceof GameTestServer && server.overworld() != null &&
                    server.getRecipeManager().byKey(ResourceLocation.withDefaultNamespace("stick")).isPresent()) {
                serverWithLoadedRecipes = server;
            }
        });
    }

    @BeforeBatch(batch = RECIPE_LIFECYCLE_BATCH)
    public static void observeRecipeLifecycleBeforeBatch(ServerLevel level) {
        sawLoadedRecipesBeforeBatch = serverWithLoadedRecipes == level.getServer();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void machineDetailSnapshotIsolation(GameTestHelper helper) {
        var stored = new ItemStack(Items.DIAMOND, 2);
        var locked = new ItemStack(Items.IRON_INGOT);
        var chest = new MachineDetailSnapshot.QuantumChest(Direction.NORTH, Direction.UP, stored, 10_000L, locked,
                false);
        stored.setCount(0);
        locked.setCount(0);
        chest.stored().setCount(0);
        chest.locked().setCount(0);
        chest.displayStack().setCount(0);
        helper.assertTrue(chest.displayStack().is(Items.DIAMOND) && chest.displayStack().getCount() == 2 &&
                chest.locked().is(Items.IRON_INGOT) && chest.storedAmount() == 10_000L,
                "Quantum chest render publication aliases gameplay or renderer stacks");
        var empty = new MachineDetailSnapshot.QuantumChest(Direction.DOWN, Direction.NORTH, ItemStack.EMPTY, 0,
                new ItemStack(Items.GOLD_INGOT), false);
        helper.assertTrue(empty.displayStack().is(Items.GOLD_INGOT), "Empty chest did not fall back to locked item");

        var offsets = new ArrayList<>(List.of(new Vec3(1, 2, 3)));
        var plant = new MachineDetailSnapshot.GrowingPlant(Direction.WEST, true, 0.5, Blocks.WHEAT, null, offsets);
        offsets.clear();
        helper.assertTrue(plant.offsets().equals(List.of(new Vec3(1, 2, 3))),
                "Plant render publication aliases gameplay offsets");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void commonInit(GameTestHelper helper) {
        helper.assertTrue(FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER,
                "Expected a dedicated server");
        helper.assertTrue(GTFabric.isInitialized(), "Common mod initializer did not execute");
        helper.assertTrue("active".equals(GTBlockStateProperties.ACTIVE.getName()) &&
                "natural".equals(GTBlockStateProperties.NATURAL.getName()) &&
                Set.copyOf(GTBlockStateProperties.VERTICAL_FACING.getPossibleValues())
                        .equals(Set.of(Direction.UP, Direction.DOWN)), "Projected block properties changed");
        checkDetachedPlayer(helper);
        helper.succeed();
    }

    private static void checkDetachedPlayer(GameTestHelper helper) {
        var player = GameTestPlayers.makeMockSurvivalServerPlayer(helper);
        helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL && !player.isCreative(),
                "The detached player must actually be in survival mode");
        helper.assertTrue(helper.getLevel().getEntity(player.getUUID()) == null &&
                helper.getLevel().getServer().getPlayerList().getPlayer(player.getUUID()) == null,
                "The detached player must not join the world or the player list");
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20));
        player.tick();
        var effect = player.getEffect(MobEffects.MOVEMENT_SPEED);
        helper.assertTrue(effect != null && effect.getDuration() == 19,
                "The detached player must run vanilla effect ticking once per tick");
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = RECIPE_LIFECYCLE_BATCH)
    public void requiredResourceInjection(GameTestHelper helper) {
        helper.assertTrue(GTFabric.resourceLoads() > 0, "Required server resource hook did not execute");
        helper.assertTrue(sawLoadedRecipesBeforeBatch,
                "Recipe snapshot lifecycle did not observe a loaded GameTestServer before the batch");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void widenedCraftingInput(GameTestHelper helper) {
        var input = new CraftingInput(1, 1, List.of(new ItemStack(Items.STICK)));
        helper.assertTrue(input.getItem(0).is(Items.STICK), "Widened vanilla constructor did not work");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void renderSnapshotIsolation(GameTestHelper helper) {
        var properties = new HashMap<>(Map.of("recipe_logic_status", "working"));
        var facade = Blocks.STONE.defaultBlockState();
        var cover = new BlockRenderSnapshot.Cover(null, facade,
                ResourceLocation.fromNamespaceAndPath("gtceu", "block/cover/pump"), null, false);
        var covers = new HashMap<>(Map.of(Direction.NORTH, cover));
        int north = 1 << Direction.NORTH.get3DDataValue();
        var snapshot = new BlockRenderSnapshot(properties, 0xff7700, north, north, covers, facade);
        RenderSnapshotBlockEntity publisher = () -> snapshot;
        properties.put("recipe_logic_status", "idle");
        covers.clear();
        helper.assertTrue(publisher.getRenderData() == snapshot && snapshot.connections() == north &&
                        snapshot.blockedConnections() == north && snapshot.paintColor() == 0xff7700 &&
                        snapshot.covers().get(Direction.NORTH).facade() == facade &&
                        "working".equals(snapshot.properties().get("recipe_logic_status")),
                "Render data changed after publication or required client classes");
        helper.succeed();
    }
}
