package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.common.block.CompressorBlock;
import com.gregtechceu.gtceu.common.blockentity.ElectricCompressorBlockEntity;
import com.gregtechceu.gtceu.common.blockentity.SteamCompressorBlockEntity;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.fabric.energy.FabricEuStorage;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

import java.util.Set;

public final class MachineProjectionGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void nativeDefinitionsBindTheLiveBlockEntityItemAndLookups(GameTestHelper test) {
        var lp = GTMachines.STEAM_COMPRESSOR;
        var lv = GTMachines.COMPRESSOR;
        test.assertValueEqual(FabricRegistryBootstrap.MACHINES.keySet(), Set.of(lp.key().location(), lv.key().location()),
                "only the two supported definitions; no HP or higher electric tiers");
        test.assertTrue(lp.holder() == FabricRegistryBootstrap.MACHINES.getHolder(lp.key()).orElseThrow() &&
                lv.holder() == FabricRegistryBootstrap.MACHINES.getHolder(lv.key()).orElseThrow(), "canonical holders");

        BlockPos lpPos = new BlockPos(1, 2, 1);
        BlockPos lvPos = new BlockPos(2, 2, 1);
        var steam = lp.get();
        var electric = lv.get();
        verifyBindings(test, steam, lpPos);
        verifyBindings(test, electric, lvPos);
        test.assertValueEqual(steam.tier(), 0, "LP definition tier");
        test.assertValueEqual(electric.tier(), GTValues.LV, "LV definition tier");
        test.assertValueEqual(steam.themeId(), "gtceu:bronze", "LP definition theme");
        test.assertTrue(electric.themeId() == null, "LV uses the default theme");
        test.assertValueEqual(steam.rotationState(), RotationState.ALL, "LP native all-axis rotation");
        test.assertValueEqual(electric.rotationState(), RotationState.NON_Y_AXIS, "LV native horizontal rotation");
        test.assertTrue(test.getBlockEntity(lpPos) instanceof SteamCompressorBlockEntity lpMachine &&
                lpMachine.definition() == steam, "placed steam entity must resolve the same definition");
        test.assertTrue(test.getBlockEntity(lvPos) instanceof ElectricCompressorBlockEntity lvMachine &&
                lvMachine.definition() == electric, "placed LV entity must resolve the same definition");

        var level = test.getLevel();
        test.assertTrue(FluidStorage.SIDED.find(level, test.absolutePos(lpPos), Direction.NORTH) != null &&
                FabricEuStorage.SIDED.find(level, test.absolutePos(lpPos), Direction.NORTH) == null,
                "LP must expose its live tank and not EU");
        test.assertTrue(FluidStorage.SIDED.find(level, test.absolutePos(lvPos), Direction.NORTH) == null &&
                FabricEuStorage.SIDED.find(level, test.absolutePos(lvPos), Direction.NORTH) != null,
                "LV must expose its live EU bus and not steam");
        test.succeed();
    }

    private static void verifyBindings(GameTestHelper test, MachineDefinition def, BlockPos pos) {
        test.assertTrue(def.getBlock() == BuiltInRegistries.BLOCK.get(def.id()) &&
                def.getItem() == BuiltInRegistries.ITEM.get(def.id()) && def.getItem().getBlock() == def.getBlock() &&
                def.getBlockEntityType() == BuiltInRegistries.BLOCK_ENTITY_TYPE.get(def.id()), "vanilla bindings agree");
        test.assertTrue(def.recipeType() == GTRecipeTypes.COMPRESSOR_RECIPES.get(), "live recipe type, not an ID alias");
        test.assertValueEqual(def.panelKind(), MachineDefinition.PanelKind.GENERAL_MACHINE, "declared panel");
        var state = def.getBlock().defaultBlockState();
        var facing = def.rotationState().property;
        test.assertTrue(state.hasProperty(facing) && state.getValue(facing) == Direction.NORTH, "rotation applied");
        test.setBlock(pos, state.setValue(facing, def.rotationState() == RotationState.ALL ? Direction.UP : Direction.EAST));
        test.assertTrue(test.getBlockEntity(pos).getType() == def.getBlockEntityType(), "bound type creates the entity");
        test.assertTrue(ItemStorage.SIDED.find(test.getLevel(), test.absolutePos(pos), Direction.NORTH) != null,
                "bound item lookup");
        test.assertValueEqual(def.render().properties(state).get("recipe_logic_status"), "idle", "idle model selector");
        test.assertValueEqual(def.render().properties(state.setValue(CompressorBlock.ACTIVE, true))
                .get("recipe_logic_status"), "working", "synced active state drives native selector");
        if (def.render().vent() != null) {
            test.assertValueEqual(def.render().vent().resolve(Direction.UP), Direction.DOWN, "rear exhaust for UP");
            test.assertValueEqual(def.render().properties(state).get("steam_vent"), "back", "native rear vent selector");
        }
    }
}
