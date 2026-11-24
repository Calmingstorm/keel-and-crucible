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
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.testframework.annotation.TestHolder;

@PrefixGameTestTemplate(false)
@GameTestHolder(GTCEu.MOD_ID)
@EventBusSubscriber(modid = GTCEu.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public class EnergyBoundaryTest {

    private static final BlockPos LEFT = new BlockPos(1, 1, 2);
    private static final BlockPos MIDDLE = new BlockPos(2, 1, 2);
    private static final BlockPos RIGHT = new BlockPos(3, 1, 2);
    private static final long LV = GTValues.V[GTValues.LV];

    // Test-only FE equipment. Ordinary barrels are unaffected; only the fixture barrels get the attachment.
    private static final AttachmentType<EnergyStorage> FE_FIXTURE = AttachmentType.builder(() -> new EnergyStorage(0))
            .build();

    @SubscribeEvent
    public static void registerFixtureAttachment(RegisterEvent event) {
        event.register(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, GTCEu.id("test_fe_fixture"), () -> FE_FIXTURE);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void registerFixtureCapability(RegisterCapabilitiesEvent event) {
        // Register before CommonProxy so its production EU-to-FE bridge sees this FE-only block type.
        event.registerBlock(Capabilities.EnergyStorage.BLOCK,
                (level, pos, state, entity, side) -> entity == null ? null : entity.getExistingDataOrNull(FE_FIXTURE),
                Blocks.BARREL);
    }

    @TestHolder
    @GameTest(template = "empty_5x5", batch = "energyBoundary")
    public static void feSourceCannotPowerLvWithoutConverter(GameTestHelper helper) {
        withPackEnergySettings(() -> {
            var settings = ConfigHolder.INSTANCE.compat.energy;
            var east = helper.getTestRotation().rotate(Direction.EAST);
            int packet = FeCompat.toFe(LV, FeCompat.ratio(true));
            var source = placeFixture(helper, LEFT, new EnergyStorage(packet, 0, packet, packet));
            var furnace = placeFurnace(helper, MIDDLE);

            pushFe(helper, LEFT, east, packet);
            helper.assertValueEqual(furnace.energyContainer.getEnergyStored(), 0L,
                    "EU in directly adjacent LV furnace");
            helper.assertValueEqual(source.getEnergyStored(), packet, "FE in the adjacent source");

            furnace = placeFurnace(helper, RIGHT);
            helper.setBlock(MIDDLE, GTMachines.ENERGY_CONVERTER_1A[GTValues.LV].getBlock());
            ConverterMachine converter = helper.getBlockEntity(MIDDLE);
            converter.setFrontFacing(east);
            converter.setFeToEu(true);
            var trait = converter.getConverterTrait();

            pushFe(helper, LEFT, east, packet);
            trait.serverTick();
            helper.assertValueEqual(trait.getEnergyStored(), 0L, "EU in the disabled FE-to-EU converter");
            helper.assertValueEqual(furnace.energyContainer.getEnergyStored(), 0L, "EU behind the disabled converter");
            helper.assertValueEqual(source.getEnergyStored(), packet, "FE in the source with the converter disabled");

            settings.enableFEConverters = true;
            pushFe(helper, LEFT, east, packet);
            trait.serverTick();
            helper.assertValueEqual(source.getEnergyStored(), 0, "FE in the source after a successful push");
            helper.assertValueEqual(furnace.energyContainer.getEnergyStored(), LV, "EU delivered to the LV furnace");
        });
        helper.succeed();
    }

    @TestHolder
    @GameTest(template = "empty_5x5", batch = "energyBoundary")
    public static void gtPowerOnlyFeedsAdjacentFeSinkWithNativeBridge(GameTestHelper helper) {
        withPackEnergySettings(() -> {
            var settings = ConfigHolder.INSTANCE.compat.energy;
            var east = helper.getTestRotation().rotate(Direction.EAST);
            int packet = FeCompat.toFe(LV, FeCompat.ratio(false));
            var sink = placeFixture(helper, MIDDLE, new EnergyStorage(packet, packet, 0));
            var hatch = placeDynamo(helper, east);
            hatch.energyContainer.serverTick();
            helper.assertValueEqual(sink.getEnergyStored(), 0, "FE in the sink with both settings off");
            helper.assertValueEqual(hatch.energyContainer.getEnergyStored(), LV,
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
            helper.assertValueEqual(bridge.acceptEnergyFromNetwork(side, LV, 1), 0L,
                    "amperage accepted by stale bridge");
            helper.assertValueEqual(bridge.changeEnergy(LV), 0L, "EU accepted by stale bridge changeEnergy");
            helper.assertValueEqual(sink.getEnergyStored(), 0, "FE in the sink after using the stale bridge");

            settings.nativeEUToFE = true;
            hatch.energyContainer.serverTick();
            helper.assertValueEqual(sink.getEnergyStored(), packet, "FE delivered to the adjacent sink");
            helper.assertValueEqual(hatch.energyContainer.getEnergyStored(), 0L, "EU remaining in the dynamo");
        });
        helper.succeed();
    }

    @TestHolder
    @GameTest(template = "empty_5x5", batch = "energyBoundary")
    public static void explicitConverterCanPowerFeSinkWithoutNativeBridge(GameTestHelper helper) {
        withPackEnergySettings(() -> {
            var settings = ConfigHolder.INSTANCE.compat.energy;
            var east = helper.getTestRotation().rotate(Direction.EAST);
            int packet = FeCompat.toFe(LV, FeCompat.ratio(false));
            var sink = placeFixture(helper, RIGHT, new EnergyStorage(packet, packet, 0));
            var hatch = placeDynamo(helper, east);
            helper.setBlock(MIDDLE, GTMachines.ENERGY_CONVERTER_1A[GTValues.LV].getBlock());
            ConverterMachine converter = helper.getBlockEntity(MIDDLE);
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
            helper.assertValueEqual(euInput.changeEnergy(LV), 0L, "EU accepted by stale converter capability");
            trait.serverTick();
            helper.assertValueEqual(sink.getEnergyStored(), 0, "FE in the sink behind the disabled converter");
            helper.assertValueEqual(trait.getEnergyStored(), LV, "EU retained by the disabled converter");
            helper.assertValueEqual(hatch.energyContainer.getEnergyStored(), LV, "EU retained by the dynamo");

            settings.enableFEConverters = true;
            trait.setEnergyStored(0);
            hatch.energyContainer.serverTick();
            helper.assertValueEqual(trait.getEnergyStored(), LV, "EU delivered by the dynamo to the enabled converter");
            trait.serverTick();
            helper.assertValueEqual(sink.getEnergyStored(), packet, "FE delivered by the enabled converter");
            helper.assertValueEqual(trait.getEnergyStored(), 0L, "EU remaining in the enabled converter");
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
        helper.getBlockEntity(pos).setData(FE_FIXTURE, storage);
        return storage;
    }

    private static TieredEnergyMachine placeFurnace(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, GTMachines.ELECTRIC_FURNACE[GTValues.LV].getBlock());
        return helper.getBlockEntity(pos);
    }

    private static EnergyHatchPartMachine placeDynamo(GameTestHelper helper, Direction outputSide) {
        helper.setBlock(LEFT, GTMachines.ENERGY_OUTPUT_HATCH[GTValues.LV].getBlock());
        EnergyHatchPartMachine hatch = helper.getBlockEntity(LEFT);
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
}
