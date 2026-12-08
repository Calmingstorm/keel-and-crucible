package com.gregtechceu.gtceu.common.machine.steam;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.machine.steam.SimpleSteamMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.concurrent.atomic.AtomicLong;

@GameTestHolder("k15_native")
@PrefixGameTestTemplate(false)
public class BronzeSteamCompressorTest {

    private static final BlockPos POS = new BlockPos(2, 1, 2);

    @GameTest(template = "empty_5x5", batch = "bronzeSteamCompressor", timeoutTicks = 1350)
    public static void bronzeCompressorRunsAndVents(GameTestHelper helper) {
        var c = place(helper);
        var raw = (GTRecipe) helper.getLevel().getRecipeManager().byKey(GTCEu.id("compressor/sandstone"))
                .orElseThrow().value();
        helper.assertTrue(raw.duration == 300 && raw.getInputEUt().getTotalEU() == 2,
                "Native sandstone recipe must be 300 ticks at 2 EU/t");
        var rear = c.machine.getFrontFacing().getOpposite();
        helper.assertTrue(rear == c.machine.getOutputFacing(), "Default vent is rear-facing");
        var vent = POS.relative(rear);
        helper.setBlock(vent, Blocks.STONE);
        c.input(8);
        c.fill(2400);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    int progress = c.machine.getRecipeLogic().getProgress();
                    helper.assertTrue(progress >= 40, "First cycle must start even with the vent blocked");
                    helper.assertTrue(c.machine.getRecipeLogic().getMaxProgress() == 600,
                            "LP progress duration must be double the recipe duration");
                    helper.assertTrue(c.machine.getRecipeLogic().getLastRecipe().getId().equals(raw.getId()),
                            "Wrong native recipe selected");
                    c.check(4, 2400 - progress * 2, 0);
                })
                .thenWaitUntil(() -> c.check(4, 1200, 1))
                .thenExecuteAfter(30, () -> {
                    c.check(4, 1200, 1);
                    helper.assertFalse(c.machine.getRecipeLogic().isActive(), "Pending blocked vent started a second cycle");
                    helper.setBlock(vent, Blocks.AIR);
                })
                .thenWaitUntil(() -> c.check(0, 0, 2))
                .thenExecute(() -> {
                    helper.assertTrue(c.items(rear).extractItem(1, 2, false).getCount() == 2,
                            "Could not actually extract output through the rear capability");
                    c.check(0, 0, 0);
                    GTCEu.LOGGER.info("K15 native vent: 8 sand + 2400 mB steam -> 2 sandstone; full rear block permits first cycle and gates second");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty_5x5", batch = "bronzeSteamCompressor", timeoutTicks = 810)
    public static void bronzeCompressorChecksResourcesAndSides(GameTestHelper helper) {
        var c = place(helper);
        for (var side : Direction.values()) {
            var item = c.items(side);
            var fluid = c.fluid(side);
            helper.assertTrue(item.getSlots() == 2 && item.insertItem(0, new ItemStack(Items.SAND, 4), true).isEmpty(),
                    "Expected accessible item import on " + side);
            helper.assertTrue(item.insertItem(1, new ItemStack(Items.SANDSTONE), false).is(Items.SANDSTONE),
                    "Empty export must reject insertion on " + side);
            helper.assertTrue(fluid.getTanks() == 1 && fluid.getTankCapacity(0) == 16000 &&
                    fluid.fill(new FluidStack(Fluids.WATER, 10), IFluidHandler.FluidAction.EXECUTE) == 0 &&
                    fluid.fill(GTMaterials.Steam.getFluid(10), IFluidHandler.FluidAction.SIMULATE) == 10,
                    "Expected 16 B steam-only tank on " + side);
        }
        c.input(4);
        helper.startSequence()
                .thenExecuteAfter(30, () -> {
                    c.check(4, 0, 0);
                    helper.assertFalse(c.machine.getRecipeLogic().isActive(), "No steam must prevent starting");
                    // Only fixture injection: automation cannot seed this full export.
                    c.machine.exportItems.setStackInSlot(0, new ItemStack(Items.SANDSTONE, 64));
                    c.fill(1200);
                    for (var side : Direction.values()) {
                        helper.assertTrue(c.items(side).extractItem(0, 1, false).isEmpty(),
                                "Import must not be extractable on " + side);
                        helper.assertTrue(c.items(side).extractItem(1, 1, true).is(Items.SANDSTONE),
                                "Export must be extractable on " + side);
                        helper.assertTrue(c.fluid(side).drain(1, IFluidHandler.FluidAction.EXECUTE).isEmpty(),
                                "Steam input must not drain on " + side);
                    }
                })
                .thenExecuteAfter(30, () -> {
                    c.check(4, 1200, 64);
                    helper.assertFalse(c.machine.getRecipeLogic().isActive(), "Full output must prevent starting");
                    helper.assertTrue(c.items(Direction.UP).extractItem(1, 1, false).is(Items.SANDSTONE),
                            "Could not make one slot of output room");
                })
                .thenWaitUntil(() -> c.check(0, 0, 64))
                .thenExecute(() -> GTCEu.LOGGER.info("K15 native blockers: no steam and full output preserve inputs; removing one output unlocks one cycle; all six capability faces checked"))
                .thenSucceed();
    }

    @GameTest(template = "empty_5x5", batch = "bronzeSteamCompressor", timeoutTicks = 850)
    public static void bronzeCompressorRegressesWhenStarved(GameTestHelper helper) {
        var c = place(helper);
        c.input(4);
        c.fill(6);
        var logic = c.machine.getRecipeLogic();
        var starvedAt = new AtomicLong();
        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertTrue(logic.getProgress() == 3 && logic.isWorking(), "Expected three paid progress ticks");
                    c.check(0, 0, 0);
                })
                .thenWaitUntil(() -> helper.assertTrue(logic.isWaiting(), "Run must wait when steam runs out"))
                .thenExecute(() -> {
                    starvedAt.set(helper.getLevel().getGameTime());
                    helper.assertTrue(logic.getProgress() == 1, "Starvation must regress to one progress immediately");
                })
                .thenExecuteAfter(30, () -> {
                    helper.assertTrue(logic.isWaiting() && logic.getProgress() == 1,
                            "Starvation must still be waiting at one progress");
                    c.check(0, 0, 0);
                    c.fill(1198);
                })
                .thenWaitUntil(() -> helper.assertTrue(logic.getProgress() == 2, "First retry has not paid a tick"))
                .thenExecute(() -> {
                    long elapsed = helper.getLevel().getGameTime() - starvedAt.get();
                    helper.assertTrue(elapsed == 61, "Expected retry after 61 ticks, got " + elapsed);
                })
                .thenWaitUntil(() -> c.check(0, 0, 1))
                .thenExecute(() -> GTCEu.LOGGER.info("K15 native starvation: 6 mB buys 3 ticks; regresses to one in WAITING; first retry at +61 ticks; remaining 1198 mB completes same input"))
                .thenSucceed();
    }

    private static Rig place(GameTestHelper helper) {
        helper.setBlock(POS, GTMachines.STEAM_COMPRESSOR.left().getBlock());
        var machine = (SimpleSteamMachine) helper.getBlockEntity(POS);
        helper.assertFalse(machine.isHighPressure(), "Fixture is not the bronze LP compressor");
        return new Rig(helper, machine);
    }

    // NeoForge seams. Scenario bodies above can retain sequence/assertion logic through F17.
    private record Rig(GameTestHelper helper, SimpleSteamMachine machine) {

        IItemHandler items(Direction side) {
            var result = helper.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(POS), side);
            helper.assertTrue(result != null, "Missing item capability on " + side);
            return result;
        }

        IFluidHandler fluid(Direction side) {
            var result = helper.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, helper.absolutePos(POS), side);
            helper.assertTrue(result != null, "Missing fluid capability on " + side);
            return result;
        }

        void input(int amount) {
            helper.assertTrue(items(Direction.UP).insertItem(0, new ItemStack(Items.SAND, amount), false).isEmpty(),
                    "Failed to insert sand through world item capability");
        }

        void fill(int amount) {
            helper.assertTrue(fluid(Direction.DOWN).fill(GTMaterials.Steam.getFluid(amount), IFluidHandler.FluidAction.EXECUTE) == amount,
                    "Failed to fill steam through world fluid capability");
        }

        void check(int sand, int steam, int sandstone) {
            var item = items(Direction.UP);
            var in = item.getStackInSlot(0);
            var out = item.getStackInSlot(1);
            int tank = fluid(Direction.UP).getFluidInTank(0).getAmount();
            helper.assertTrue(in.getCount() == sand && (sand == 0 || in.is(Items.SAND)) && tank == steam &&
                    out.getCount() == sandstone && (sandstone == 0 || out.is(Items.SANDSTONE)),
                    "Expected sand/steam/sandstone %d/%d/%d, got %s/%d/%s".formatted(sand, steam, sandstone, in, tank, out));
        }
    }
}
