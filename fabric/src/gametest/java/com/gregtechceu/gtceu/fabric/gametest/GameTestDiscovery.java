package com.gregtechceu.gtceu.fabric.gametest;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.TestFunction;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

/** Read the realized registry, not the generated source or XML's outcome-only test cases. */
public final class GameTestDiscovery implements ModInitializer {
    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            var destination = System.getProperty("kc.fabricGameTestDiscovery");
            if (!(server instanceof GameTestServer) || destination == null) return;

            var tests = GameTestRegistry.getAllTestFunctions().stream()
                    .sorted(Comparator.comparing(TestFunction::testName)).toList();
            try (var writer = Files.newBufferedWriter(Path.of(destination))) {
                for (var test : tests) {
                    writer.write(String.join("\t", test.testName(), Boolean.toString(test.required()),
                            test.structureName(), test.batchName(), Integer.toString(test.maxTicks()),
                            Long.toString(test.setupTicks()), test.rotation().name(), Boolean.toString(test.manualOnly()),
                            Integer.toString(test.maxAttempts()), Integer.toString(test.requiredSuccesses()),
                            Boolean.toString(test.skyAccess())));
                    writer.newLine();
                }
            } catch (IOException e) {
                throw new UncheckedIOException("Cannot write Fabric GameTest discovery", e);
            }
        });
    }
}
