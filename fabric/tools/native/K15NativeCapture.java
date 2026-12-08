package com.gregtechceu.gtceu.gametest;

import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.GlobalTestReporter;
import net.minecraft.gametest.framework.JUnitLikeTestReporter;
import net.minecraft.gametest.framework.TestFunction;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

/** Copy only into src/test/java in a disposable native checkout. */
@EventBusSubscriber(modid = "gtceu")
public final class K15NativeCapture {
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) throws IOException, ParserConfigurationException {
        if (!(event.getServer() instanceof GameTestServer)) {
            throw new IllegalStateException("K15 capture requires a GameTest server");
        }
        var tests = GameTestRegistry.getAllTestFunctions().stream()
                .sorted(Comparator.comparing(TestFunction::testName)).toList();
        try (var writer = Files.newBufferedWriter(Path.of("k15-discovered.tsv"))) {
            for (var test : tests) {
                writer.write(String.join("\t", test.testName(), Boolean.toString(test.required()), test.structureName(),
                        test.batchName(), Integer.toString(test.maxTicks()), Long.toString(test.setupTicks()),
                        test.rotation().name(), Boolean.toString(test.manualOnly()), Integer.toString(test.maxAttempts()),
                        Integer.toString(test.requiredSuccesses()), Boolean.toString(test.skyAccess())));
                writer.newLine();
            }
        }
        GlobalTestReporter.replaceWith(new JUnitLikeTestReporter(Path.of("k15-native.xml").toFile()));
    }
}
