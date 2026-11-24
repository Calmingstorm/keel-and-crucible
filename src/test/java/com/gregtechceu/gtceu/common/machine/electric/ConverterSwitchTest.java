package com.gregtechceu.gtceu.common.machine.electric;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapability;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.machine.trait.ConverterTrait;
import com.gregtechceu.gtceu.config.ConfigHolder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.testframework.annotation.TestHolder;
import net.neoforged.testframework.gametest.EmptyTemplate;

/**
 * Keel & Crucible: with {@code compat.energy.enableFEConverters} off, an energy converter that exists anyway takes no
 * Forge Energy in and offers no energy capability (what a cable checks before attaching), in either mode; switched on,
 * the same converter offers both and takes energy again.
 */
@PrefixGameTestTemplate(false)
@GameTestHolder(GTCEu.MOD_ID)
public class ConverterSwitchTest {

    @TestHolder()
    @EmptyTemplate("5")
    @GameTest(template = "empty_5x5", batch = "converterSwitch")
    public static void switchedOffConverterMovesNoEnergy(GameTestHelper helper) {
        boolean was = ConfigHolder.INSTANCE.compat.energy.enableFEConverters;
        try {
            BlockPos pos = new BlockPos(2, 1, 2);
            helper.setBlock(pos, GTMachines.ENERGY_CONVERTER_1A[GTValues.LV].getBlock());
            ConverterTrait trait = ((ConverterMachine) helper.getBlockEntity(pos)).getConverterTrait();
            BlockPos at = helper.absolutePos(pos);
            ConfigHolder.INSTANCE.compat.energy.enableFEConverters = false;
            for (boolean feToEu : new boolean[] { true, false }) {
                trait.setFeToEu(feToEu);
                helper.assertTrue(trait.getFeContainer().receiveEnergy(1000, false) == 0,
                        "switched off, it took FE in (feToEu " + feToEu + ")");
                helper.assertFalse(trait.getFeContainer().canReceive(), "switched off, it accepts FE");
                for (Direction side : Direction.values()) {
                    helper.assertFalse(trait.inputsEnergy(side) || trait.outputsEnergy(side),
                            "switched off, it moves energy on " + side + " (feToEu " + feToEu + ")");
                    helper.assertTrue(helper.getLevel().getCapability(GTCapability.CAPABILITY_ENERGY_CONTAINER, at,
                            side) == null, "switched off, it offers EU on " + side);
                    helper.assertTrue(
                            helper.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, at, side) == null,
                            "switched off, it offers FE on " + side);
                }
            }
            ConfigHolder.INSTANCE.compat.energy.enableFEConverters = true;
            trait.setFeToEu(true);
            helper.assertTrue(trait.getFeContainer().receiveEnergy(1000, false) > 0, "switched on, it took no FE in");
            helper.assertTrue(helper.getLevel().getCapability(GTCapability.CAPABILITY_ENERGY_CONTAINER, at,
                    Direction.NORTH) != null, "switched on, it offers no EU");
            helper.assertTrue(
                    helper.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, at, Direction.NORTH) != null,
                    "switched on, it offers no FE");
            helper.succeed();
        } finally {
            ConfigHolder.INSTANCE.compat.energy.enableFEConverters = was;
        }
    }
}
