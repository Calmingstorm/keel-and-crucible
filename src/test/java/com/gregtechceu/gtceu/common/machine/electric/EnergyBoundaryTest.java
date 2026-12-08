package com.gregtechceu.gtceu.common.machine.electric;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.compat.FeCompat;
import com.gregtechceu.gtceu.api.machine.TieredEnergyMachine;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import com.gregtechceu.gtceu.config.ConfigHolder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

@PrefixGameTestTemplate(false)
@GameTestHolder(GTCEu.MOD_ID)
@Mod.EventBusSubscriber(modid = GTCEu.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class EnergyBoundaryTest {

    private static final BlockPos LEFT = new BlockPos(1, 1, 2);
    private static final BlockPos MIDDLE = new BlockPos(2, 1, 2);
    private static final BlockPos RIGHT = new BlockPos(3, 1, 2);
    private static final long LV = GTValues.V[GTValues.LV];

    // Test-only FE equipment. Ordinary barrels are unaffected; only the fixture barrels placed here hold energy.
    // Forge 1.20.1 has no data attachments, so the barrel's capability provider looks its storage up in this map.
    private static final Map<BlockEntity, EnergyStorage> FE_FIXTURES = new WeakHashMap<>();

    @SubscribeEvent
    public static void attachFixtureCapability(AttachCapabilitiesEvent<BlockEntity> event) {
        if (!(event.getObject() instanceof BarrelBlockEntity barrel)) return;
        // The production EU-to-FE bridge (EUToFEProvider, attached to every block entity) asks the block entity for
        // its FE capability on each lookup, so it sees this FE-only fixture too.
        event.addCapability(GTCEu.id("test_fe_fixture"), new ICapabilityProvider() {

            @Override
            public <T> @NotNull LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
                EnergyStorage storage = FE_FIXTURES.get(barrel);
                return storage == null ? LazyOptional.empty() :
                        ForgeCapabilities.ENERGY.orEmpty(cap, LazyOptional.of(() -> storage));
            }
        });
    }

    @GameTest(template = "empty_5x5", batch = "energyBoundary")
    public static void feSourceCannotPowerLvWithoutConverter(GameTestHelper helper) {
        withPackEnergySettings(() -> {
            var settings = ConfigHolder.INSTANCE.compat.energy;
            var east = Direction.EAST; // rotationSteps 0: the template's east is the world's east
            int packet = FeCompat.toFe(LV, FeCompat.ratio(true));
            var source = placeFixture(helper, LEFT, new EnergyStorage(packet, 0, packet, packet));
            var furnace = placeFurnace(helper, MIDDLE);

            pushFe(helper, LEFT, east, packet);
            assertValueEqual(helper, furnace.energyContainer.getEnergyStored(), 0L,
                    "EU in directly adjacent LV furnace");
            assertValueEqual(helper, source.getEnergyStored(), packet, "FE in the adjacent source");

            furnace = placeFurnace(helper, RIGHT);
            helper.setBlock(MIDDLE, GTMachines.ENERGY_CONVERTER_1A[GTValues.LV].getBlock());
            ConverterMachine converter = (ConverterMachine) helper.getBlockEntity(MIDDLE);
            converter.setFrontFacing(east);
            converter.setFeToEu(true);
            var trait = converter.getConverterTrait();

            pushFe(helper, LEFT, east, packet);
            trait.serverTick();
            assertValueEqual(helper, trait.getEnergyStored(), 0L, "EU in the disabled FE-to-EU converter");
            assertValueEqual(helper, furnace.energyContainer.getEnergyStored(), 0L, "EU behind the disabled converter");
            assertValueEqual(helper, source.getEnergyStored(), packet, "FE in the source with the converter disabled");

            settings.enableFEConverters = true;
            pushFe(helper, LEFT, east, packet);
            trait.serverTick();
            assertValueEqual(helper, source.getEnergyStored(), 0, "FE in the source after a successful push");
            assertValueEqual(helper, furnace.energyContainer.getEnergyStored(), LV, "EU delivered to the LV furnace");
        });
        helper.succeed();
    }

    @GameTest(template = "empty_5x5", batch = "energyBoundary")
    public static void gtPowerOnlyFeedsAdjacentFeSinkWithNativeBridge(GameTestHelper helper) {
        withPackEnergySettings(() -> {
            var settings = ConfigHolder.INSTANCE.compat.energy;
            var east = Direction.EAST; // rotationSteps 0: the template's east is the world's east
            int packet = FeCompat.toFe(LV, FeCompat.ratio(false));
            var sink = placeFixture(helper, MIDDLE, new EnergyStorage(packet, packet, 0));
            var hatch = placeDynamo(helper, east);
            hatch.energyContainer.serverTick();
            assertValueEqual(helper, sink.getEnergyStored(), 0, "FE in the sink with both settings off");
            assertValueEqual(helper, hatch.energyContainer.getEnergyStored(), LV,
                    "EU in the dynamo with both settings off");

            settings.nativeEUToFE = true;
            var sinkPos = helper.absolutePos(MIDDLE);
            var side = east.getOpposite();
            var bridge = GTCapabilityHelper.getEnergyContainer(helper.getLevel(), sinkPos, side);
            helper.assertTrue(bridge != null, "Enabled native conversion did not expose an EU bridge on the FE sink");

            // Also exercise a caller that looked up the capability before the setting changed.
            settings.nativeEUToFE = false;
            helper.assertTrue(GTCapabilityHelper.getEnergyContainer(helper.getLevel(), sinkPos, side) == null,
                    "Disabled native conversion still exposes the EU bridge");
            assertValueEqual(helper, bridge.acceptEnergyFromNetwork(side, LV, 1), 0L,
                    "amperage accepted by stale bridge");
            assertValueEqual(helper, bridge.changeEnergy(LV), 0L, "EU accepted by stale bridge changeEnergy");
            assertValueEqual(helper, sink.getEnergyStored(), 0, "FE in the sink after using the stale bridge");

            settings.nativeEUToFE = true;
            hatch.energyContainer.serverTick();
            assertValueEqual(helper, sink.getEnergyStored(), packet, "FE delivered to the adjacent sink");
            assertValueEqual(helper, hatch.energyContainer.getEnergyStored(), 0L, "EU remaining in the dynamo");
        });
        helper.succeed();
    }

    @GameTest(template = "empty_5x5", batch = "energyBoundary")
    public static void explicitConverterCanPowerFeSinkWithoutNativeBridge(GameTestHelper helper) {
        withPackEnergySettings(() -> {
            var settings = ConfigHolder.INSTANCE.compat.energy;
            var east = Direction.EAST; // rotationSteps 0: the template's east is the world's east
            int packet = FeCompat.toFe(LV, FeCompat.ratio(false));
            var sink = placeFixture(helper, RIGHT, new EnergyStorage(packet, packet, 0));
            var hatch = placeDynamo(helper, east);
            helper.setBlock(MIDDLE, GTMachines.ENERGY_CONVERTER_1A[GTValues.LV].getBlock());
            ConverterMachine converter = (ConverterMachine) helper.getBlockEntity(MIDDLE);
            converter.setFrontFacing(east);
            converter.setFeToEu(false);
            var trait = converter.getConverterTrait();

            settings.enableFEConverters = true;
            var euInput = GTCapabilityHelper.getEnergyContainer(helper.getLevel(), helper.absolutePos(MIDDLE),
                    east.getOpposite());
            helper.assertTrue(euInput != null, "Enabled converter did not expose an EU input");
            settings.enableFEConverters = false;
            trait.setEnergyStored(LV); // Model energy saved before the converter was disabled.
            hatch.energyContainer.serverTick();
            assertValueEqual(helper, euInput.changeEnergy(LV), 0L, "EU accepted by stale converter capability");
            trait.serverTick();
            assertValueEqual(helper, sink.getEnergyStored(), 0, "FE in the sink behind the disabled converter");
            assertValueEqual(helper, trait.getEnergyStored(), LV, "EU retained by the disabled converter");
            assertValueEqual(helper, hatch.energyContainer.getEnergyStored(), LV, "EU retained by the dynamo");

            settings.enableFEConverters = true;
            trait.setEnergyStored(0);
            hatch.energyContainer.serverTick();
            assertValueEqual(helper, trait.getEnergyStored(), LV,
                    "EU delivered by the dynamo to the enabled converter");
            trait.serverTick();
            assertValueEqual(helper, sink.getEnergyStored(), packet, "FE delivered by the enabled converter");
            assertValueEqual(helper, trait.getEnergyStored(), 0L, "EU remaining in the enabled converter");
        });
        helper.succeed();
    }

    private static void withPackEnergySettings(Runnable test) {
        var settings = ConfigHolder.INSTANCE.compat.energy;
        boolean converters = settings.enableFEConverters;
        boolean nativeConversion = settings.nativeEUToFE;
        try {
            settings.enableFEConverters = false;
            settings.nativeEUToFE = false;
            // Invoke the actual transfer ticks synchronously; other GameTests never see these global settings.
            test.run();
        } finally {
            settings.enableFEConverters = converters;
            settings.nativeEUToFE = nativeConversion;
        }
    }

    private static EnergyStorage placeFixture(GameTestHelper helper, BlockPos pos, EnergyStorage storage) {
        helper.setBlock(pos, Blocks.BARREL);
        FE_FIXTURES.put(helper.getBlockEntity(pos), storage);
        return storage;
    }

    private static TieredEnergyMachine placeFurnace(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, GTMachines.ELECTRIC_FURNACE[GTValues.LV].getBlock());
        return (TieredEnergyMachine) helper.getBlockEntity(pos);
    }

    private static EnergyHatchPartMachine placeDynamo(GameTestHelper helper, Direction outputSide) {
        helper.setBlock(LEFT, GTMachines.ENERGY_OUTPUT_HATCH[GTValues.LV].getBlock());
        EnergyHatchPartMachine hatch = (EnergyHatchPartMachine) helper.getBlockEntity(LEFT);
        hatch.setFrontFacing(outputSide);
        hatch.energyContainer.setEnergyStored(LV);
        return hatch;
    }

    private static void pushFe(GameTestHelper helper, BlockPos sourcePos, Direction outputSide, int limit) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(sourcePos);
        var source = GTCapabilityHelper.getForgeEnergy(level, pos, outputSide);
        helper.assertTrue(source != null && source.canExtract(), "FE source does not expose an extractable capability");
        var target = GTCapabilityHelper.getForgeEnergy(level, pos.relative(outputSide), outputSide.getOpposite());
        if (target != null) {
            source.extractEnergy(target.receiveEnergy(source.extractEnergy(limit, true), false), false);
        }
    }

    // 1.20.1's GameTestHelper has no assertValueEqual; same check and message as the 1.21 helper.
    private static void assertValueEqual(GameTestHelper helper, Object actual, Object expected, String name) {
        helper.assertTrue(Objects.equals(actual, expected),
                "Expected " + name + " to be " + expected + ", but was " + actual);
    }
}
