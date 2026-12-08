package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.client.bloom.BloomType;
import com.gregtechceu.gtceu.config.ConfigHolder;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;

import brachy.modularui.screen.RichTooltip;
import brachy.modularui.utils.math.MathUtils;
import dev.toma.configuration.Configuration;
import dev.toma.configuration.config.io.ConfigurationFileManager;
import dev.toma.configuration.config.value.BooleanValue;
import dev.toma.configuration.config.value.IConfigValueReadable.Mode;
import dev.toma.configuration.config.value.IntValue;
import dev.toma.configuration.network.message.S2C_SendConfigDataMessage;
import io.netty.buffer.Unpooled;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

final class ConfigurationGameTests {

    // Payload keys are dotted. Configuration 4.1.5's public typed value lookup instead uses slash paths.
    private static final Set<String> LEGACY_SYNC = Set.of(
            "machines.shouldWeatherOrTerrainExplosion", "machines.energyUsageMultiplier",
            "machines.prospectorEnergyUseMultiplier", "machines.doesExplosionDamagesTerrain",
            "machines.harmlessActiveTransformers", "machines.gt6StylePipesCables", "machines.ghostCircuit",
            "machines.onlyOwnerGUI", "machines.onlyOwnerBreak", "machines.ownerOPBypass",
            "gameplay.hazardsEnabled", "gameplay.universalHazards", "gameplay.environmentalHazards");

    static void register(IEventBus bus) {
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION, entries -> {
            entries.register(id("config_defaults"), ConfigurationGameTests::defaults);
            entries.register(id("config_legacy"), ConfigurationGameTests::legacy);
            entries.register(id("config_sync"), ConfigurationGameTests::sync);
        }));
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(PortGameTests.MOD_ID, path);
    }

    private static void defaults(GameTestHelper test) {
        var holder = registered(test);
        var config = holder.getConfigInstance();
        test.assertFalse(config.recipes.generateLowQualityGems, "Low quality gems default must stay off");
        test.assertFalse(config.compat.energy.enableFEConverters, "FE converters default must stay off");
        test.assertValueEqual(config.compat.energy.feToEuRatio, 4, "FE to EU ratio");
        test.assertValueEqual(config.compat.energy.euToFeRatio, 4, "EU to FE ratio");
        test.assertValueEqual(config.recipes.casingsPerCraft, 2, "Default casings per craft");
        test.assertValueEqual(config.machines.ownerOPBypass, 2, "Default owner bypass level");
        test.assertValueEqual(config.client.bloom.type, BloomType.UNREAL, "Default bloom type");
        test.assertValueEqual(config.client.ui.tooltipPos, RichTooltip.Pos.NEXT_TO_MOUSE, "Default tooltip position");
        test.assertValueEqual(config.client.ui.defaultUIColor, "#FFFFFF", "Default UI color");
        var converters = holder.getConfigValue("compat/energy/enableFEConverters", Boolean.class).orElseThrow();
        test.assertFalse(converters.get(Mode.SAVED), "Typed lookup must read the same persisted converter toggle");

        var expression = MathUtils.parseExpression("2 + 3 * 4", false);
        test.assertTrue(expression.isSuccess(), "ModularUI could not evaluate an arithmetic expression: " + expression.getErrorMessage());
        test.assertValueEqual(expression.getResult().getNumberValue().intValueExact(), 14, "ModularUI EvalEx result");
        assertWritten(test, "  ghostCircuit: true", "    enableFEConverters: false");
        test.succeed();
    }

    private static void legacy(GameTestHelper test) {
        var holder = registered(test);
        var config = holder.getConfigInstance();
        test.assertTrue(config.recipes.generateLowQualityGems, "Legacy startup fixture did not set the restart-only gem flag");
        test.assertTrue(config.compat.energy.enableFEConverters, "Legacy startup fixture did not enable converters");
        test.assertValueEqual(config.compat.energy.feToEuRatio, 7, "Legacy FE to EU ratio");
        test.assertValueEqual(config.compat.energy.euToFeRatio, 4, "Default for missing legacy EU to FE ratio");
        test.assertValueEqual(config.recipes.casingsPerCraft, 3, "Clamped legacy casings per craft");
        test.assertValueEqual(config.machines.ownerOPBypass, 4, "Clamped legacy bypass level");
        test.assertTrue(config.machines.onlyOwnerGUI, "Legacy startup fixture did not set the synced ownership flag");
        test.assertValueEqual(config.client.bloom.type, BloomType.DISABLED, "Legacy bloom type");
        test.assertValueEqual(config.client.ui.tooltipPos, RichTooltip.Pos.VERTICAL, "Legacy tooltip position");
        test.assertValueEqual(config.client.ui.defaultUIColor, "#D2DCFF", "Legacy UI color");

        var converters = holder.getConfigValue("compat/energy/enableFEConverters", Boolean.class).orElseThrow();
        test.assertFalse(converters.isEditable(), "FE converter flag must be restart-only during play");

        // The library rewrites the existing file on registration; the repaired and defaulted keys must persist.
        assertWritten(test, "  casingsPerCraft: 3", "    euToFeRatio: 4", "    enableFEConverters: true");
        test.succeed();
    }

    private static void sync(GameTestHelper test) {
        var holder = registered(test);
        var config = holder.getConfigInstance();
        var fields = holder.getNetworkSerializedFields();
        test.assertValueEqual(fields.keySet(), LEGACY_SYNC, "Exact legacy sync scope");
        var energy = (IntValue) fields.get("machines.energyUsageMultiplier");
        var hazards = (BooleanValue) fields.get("gameplay.hazardsEnabled");

        synchronized (holder.getLock()) {
            var payload = new FriendlyByteBuf(Unpooled.buffer());
            var file = ConfigurationFileManager.getConfigFile(holder).toPath();
            try {
                byte[] before = Files.readAllBytes(file);
                int localEnergy = config.machines.energyUsageMultiplier;
                boolean localHazards = config.gameplay.hazardsEnabled;
                boolean localConverters = config.compat.energy.enableFEConverters;
                int remoteEnergy = localEnergy == 175 ? 176 : 175;
                boolean remoteHazards = !localHazards;

                // Stage remote effective values in the real holder for encoding, then restore local state
                // before decoding and applying the actual Configuration 4.1.5 client-bound packet.
                energy.setFromNetwork(remoteEnergy);
                hazards.setFromNetwork(remoteHazards);
                S2C_SendConfigDataMessage.CODEC.encode(payload, new S2C_SendConfigDataMessage(GTCEu.MOD_ID));
                holder.restoreClientStoredValues();

                var packet = S2C_SendConfigDataMessage.CODEC.decode(payload);
                test.assertValueEqual(packet.values().keySet(), LEGACY_SYNC, "Serialized legacy sync scope");
                test.assertFalse(payload.isReadable(), "Reader must consume the whole Configuration payload");
                packet.receive();
                test.assertValueEqual(config.machines.energyUsageMultiplier, remoteEnergy, "Synced machine integer");
                test.assertValueEqual(config.gameplay.hazardsEnabled, remoteHazards, "Synced gameplay boolean");
                test.assertValueEqual(energy.get(Mode.SAVED), localEnergy, "Saved integer during sync");
                test.assertValueEqual(hazards.get(Mode.SAVED), localHazards, "Saved boolean during sync");
                test.assertValueEqual(config.compat.energy.enableFEConverters, localConverters, "Converter toggle is not synchronized");

                holder.restoreClientStoredValues();
                test.assertValueEqual(config.machines.energyUsageMultiplier, localEnergy, "Restored local integer");
                test.assertValueEqual(config.gameplay.hazardsEnabled, localHazards, "Restored local boolean");
                test.assertTrue(Arrays.equals(before, Files.readAllBytes(file)), "Config sync must not rewrite local YAML");
            } catch (IOException e) {
                throw new IllegalStateException("Could not check that network sync left gtceu.yaml alone", e);
            } finally {
                holder.restoreClientStoredValues();
                payload.release();
            }
        }
        test.succeed();
    }

    private static dev.toma.configuration.config.ConfigHolder<ConfigHolder> registered(GameTestHelper test) {
        var holder = Configuration.<ConfigHolder>getConfig(GTCEu.MOD_ID).orElseThrow();
        test.assertTrue(holder == ConfigHolder.INTERNAL_INSTANCE && ConfigHolder.getInstance() == holder.getConfigInstance(),
                "K&C must expose the real holder and instance registered before common setup");
        var path = ConfigurationFileManager.getConfigFile(holder).toPath();
        test.assertValueEqual(path, Path.of("config", "gtceu.yaml"), "Legacy config file path");
        test.assertTrue(Files.isRegularFile(path), "Configuration did not write gtceu.yaml");
        test.assertFalse(Files.exists(Path.of("config", "gtceu.yml")), "Migration must not fork the config to .yml");
        return holder;
    }

    private static void assertWritten(GameTestHelper test, String... expected) {
        try {
            var path = ConfigurationFileManager.getConfigFile(ConfigHolder.INTERNAL_INSTANCE).toPath();
            var lines = Files.readAllLines(path);
            test.assertTrue(lines.containsAll(List.of(expected)), "Expected lines in generated gtceu.yaml: " + List.of(expected));
        } catch (IOException e) {
            throw new IllegalStateException("Could not read generated gtceu.yaml", e);
        }
    }
}
