package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.machine.MachineRecipeStatus;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType.ItemFluidLimits;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.common.block.ElectrolyzerBlock;
import com.gregtechceu.gtceu.common.blockentity.ElectrolyzerBlockEntity;
import com.gregtechceu.gtceu.common.data.GTCreativeModeTabs;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.port.recipe.GTRecipeSnapshot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

@EventBusSubscriber(modid = PortGameTests.MOD_ID)
public final class ElectrolyzerGameTest {

    private ElectrolyzerGameTest() {}

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(PortGameTests.MOD_ID, "electrolyzer"),
                () -> ElectrolyzerGameTest::machine);
    }

    private static void machine(GameTestHelper test) {
        var id = GTCEu.id("lv_electrolyzer");
        var recipeId = GTCEu.id("electrolyzer");
        var definition = GTRegistries.MACHINES.get(id).orElseThrow().value();
        var recipeType = GTRecipeTypes.ELECTROLYZER_RECIPES;
        test.assertTrue(definition == GTMachines.LV_ELECTROLYZER && definition.id().equals(id)
                && definition.tier() == 1 && definition.tankCapacity() == 32_000
                && definition.recipeType() == recipeType && recipeType.getItemFluidLimits().equals(new ItemFluidLimits(2, 6, 1, 6)),
                "LV definition must preserve pinned tier, per-tank volume and exact I/O");
        test.assertTrue(BuiltInRegistries.RECIPE_TYPE.get(recipeId).orElseThrow().value() == recipeType
                && BuiltInRegistries.RECIPE_SERIALIZER.get(recipeId).orElseThrow().value() == recipeType.getSerializer()
                && BuiltInRegistries.SOUND_EVENT.get(recipeId).orElseThrow().value() == definition.workingSound(),
                "Electrolyzer recipe type, serializer and native sound must be registered by their real IDs");
        test.assertTrue(definition.model().equals(GTCEu.id("block/machine/lv_electrolyzer"))
                && definition.casingModel().equals(GTCEu.id("block/casings/voltage/lv")), "Wrong LV model or casing");

        var block = BuiltInRegistries.BLOCK.get(id).orElseThrow().value();
        var item = BuiltInRegistries.ITEM.get(id).orElseThrow().value();
        var entityType = BuiltInRegistries.BLOCK_ENTITY_TYPE.get(id).orElseThrow().value();
        test.assertTrue(block == definition.block().get() && item == definition.item().get()
                && entityType == definition.blockEntityType().get()
                && item instanceof BlockItem blockItem && blockItem.getBlock() == block && block.asItem() == item,
                "Definition must resolve the registered block, block item and block entity type");
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(1, 2, 1));
        var state = block.defaultBlockState();
        test.assertTrue(state.getValue(ElectrolyzerBlock.FACING) == Direction.NORTH
                && ElectrolyzerBlock.FACING.getPossibleValues().size() == 4
                && state.getValue(MachineRecipeStatus.PROPERTY) == MachineRecipeStatus.IDLE,
                "Default must be north and idle with horizontal-only rotation");
        test.assertTrue(state.rotate(Rotation.CLOCKWISE_90).getValue(ElectrolyzerBlock.FACING) == Direction.EAST
                && state.mirror(Mirror.LEFT_RIGHT).getValue(ElectrolyzerBlock.FACING) == Direction.SOUTH,
                "Vanilla placement transforms must rotate the machine front");
        level.setBlock(pos, state.rotate(Rotation.CLOCKWISE_90), Block.UPDATE_ALL);
        var placed = level.getBlockEntity(pos);
        test.assertTrue(placed instanceof ElectrolyzerBlockEntity machine && machine.getDefinition() == definition
                && machine.getType() == entityType, "Placing the block must create the real machine BE");
        checkRecipe(test, (ElectrolyzerBlockEntity) placed);
        var saved = placed.saveWithFullMetadata(level.registryAccess());
        var restored = BlockEntity.loadStatic(pos, level.getBlockState(pos), saved, level.registryAccess());
        test.assertTrue(restored instanceof ElectrolyzerBlockEntity machine && machine.getDefinition() == definition
                && machine.getBlockState().getValue(ElectrolyzerBlock.FACING) == Direction.EAST,
                "Vanilla reload must preserve machine identity and facing");

        var access = level.getServer().registryAccess();
        var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(GTCEu.id("machine")).orElseThrow().value();
        test.assertTrue(tab == GTCreativeModeTabs.MACHINE.get() && tab.getIconItem().is(item),
                "Machine tab's icon must be the canonical LV Electrolyzer stack");
        for (boolean permissions : new boolean[] {false, true}) {
            CreativeModeTabs.tryRebuildTabContents(FeatureFlags.VANILLA_SET, permissions, access);
            var stack = definition.asStack();
            test.assertTrue(tab.getDisplayItems().size() == 1
                    && tab.getDisplayItems().stream().anyMatch(entry -> ItemStack.isSameItemSameComponents(entry, stack))
                    && tab.getSearchTabDisplayItems().stream().anyMatch(entry -> ItemStack.isSameItemSameComponents(entry, stack))
                    && GTCreativeModeTabs.ITEM.get().getDisplayItems().stream().noneMatch(entry -> entry.is(item)),
                    "The machine must appear once in Machines, be searchable, and not appear in the Items tab");
        }
        test.succeed();
    }

    private static void checkRecipe(GameTestHelper test, ElectrolyzerBlockEntity machine) {
        var server = test.getLevel().getServer();
        var id = GTCEu.id("electrolyzer/bone_meal_electrolysis");
        var key = ResourceKey.create(Registries.RECIPE, id);
        var holder = server.getRecipeManager().byKey(key).orElseThrow();
        var nativeEntry = server.reloadableRegistries().lookup().lookupOrThrow(Registries.RECIPE).getOrThrow(key);
        var snapshot = GTRecipeSnapshot.current(server).orElseThrow();
        var type = machine.getDefinition().recipeType();
        var lookup = snapshot.lookup();
        var matches = lookup.matchingItemInput(type, new ItemStack(Items.BONE_MEAL, 3));
        test.assertTrue(matches.size() == 1 && matches.getFirst() == holder && snapshot.byId().get(id) == holder
                && nativeEntry.value() == holder.value(), "Placed machine definition must resolve the native holder");
        test.assertTrue(lookup.matchingItemInput(type, new ItemStack(Items.BONE_MEAL, 2)).isEmpty()
                && lookup.matchingItemInput(type, new ItemStack(Items.BONE, 3)).isEmpty(),
                "Candidate lookup must enforce sized bone meal input");

        var recipe = matches.getFirst().value();
        var calciumDust = BuiltInRegistries.ITEM.get(GTCEu.id("calcium_dust")).orElseThrow().value();
        var items = ItemRecipeCapability.CAP;
        var input = items.of(recipe.inputs.get(items).getFirst().content());
        var output = items.of(recipe.outputs.get(items).getFirst().content());
        test.assertTrue(recipe.getId().equals(id) && recipe.getType() == type
                && recipe.recipeCategory.getRecipeType() == type && input.count() == 3
                && recipe.outputs.size() == 1 && recipe.outputs.get(items).size() == 1
                && output.count() == 1 && output.test(new ItemStack(calciumDust))
                && recipe.duration == 96 && recipe.getInputEUt().equals(new EnergyStack(26))
                && recipe.tickInputs.size() == 1 && recipe.tickOutputs.isEmpty() && recipe.conditions.isEmpty(),
                "Electrolyzer recipe differs from the pinned native bone meal declaration");
    }
}
