package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.config.BloomType;
import com.gregtechceu.gtceu.config.ConfigHolder;

import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

import brachy.modularui.screen.RichTooltip;
import dev.toma.configuration.Configuration;
import dev.toma.configuration.config.format.ConfigFormats;
import dev.toma.configuration.config.io.ConfigIO;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ConfigurationGameTest implements FabricGameTest {

    // These are @Configurable paths in the source-pinned K&C ConfigHolder, not a second schema.
    private static final String FE_CONVERTERS = "compat.energy.enableFEConverters";
    private static final String FE_RATIO = "compat.energy.feToEuRatio";
    private static final String BLOOM = "client.bloom.type";
    private static final String TOOLTIP = "client.ui.tooltipPos";
    private static final String TEST_DIR = "kc.f06.configTestRunDir";

    @GameTest(template = EMPTY_STRUCTURE)
    public void configurationDefaultsAndReload(GameTestHelper helper) throws IOException {
        var loader = FabricLoader.getInstance();
        helper.assertTrue(loader.getEnvironmentType() == EnvType.SERVER, "Expected a dedicated server");
        var mod = loader.getModContainer("configuration").orElseThrow();
        helper.assertTrue(mod.getMetadata().getVersion().getFriendlyString().equals("3.1.1"),
                "Expected external Toma Configuration 3.1.1");

        // Do not call getInstance() before these checks; that would mask a missing bootstrap hook.
        var holder = Configuration.<ConfigHolder>getConfig("gtceu").orElseThrow();
        ConfigHolder live = ConfigHolder.INSTANCE;
        helper.assertTrue(live != null && holder == ConfigHolder.INTERNAL_INSTANCE && holder.getConfigInstance() == live,
                "GTFabric did not initialize the real K&C config singleton");
        helper.assertTrue(holder.getConfigClass() == ConfigHolder.class && holder.getFormat() == ConfigFormats.YAML,
                "Expected K&C's Configuration registration and YAML format");
        helper.assertTrue(ConfigHolder.getInstance() == live &&
                Configuration.<ConfigHolder>getConfig("gtceu").orElseThrow() == holder,
                "Config init was not idempotent");

        Path file = testFile(loader, holder);
        synchronized (holder.getLock()) {
            assertValues(helper, holder, live, 4, BloomType.UNREAL, RichTooltip.Pos.NEXT_TO_MOUSE);
            byte[] original = Files.readAllBytes(file);
            String edited = new String(original, StandardCharsets.UTF_8);
            edited = replaceYamlScalar(edited, FE_RATIO, "4", "5");
            edited = replaceYamlScalar(edited, BLOOM, "UNREAL", "DISABLED");
            edited = replaceYamlScalar(edited, TOOLTIP, "NEXT_TO_MOUSE", "ABOVE");
            try {
                Files.writeString(file, edited, StandardCharsets.UTF_8);
                // 3.1.1 has no reload command. This is the disk reload API called by its file watcher.
                ConfigIO.reloadClientValues(holder);
                assertValues(helper, holder, live, 5, BloomType.DISABLED, RichTooltip.Pos.ABOVE);
            } finally {
                Files.write(file, original);
                ConfigIO.reloadClientValues(holder);
                assertValues(helper, holder, live, 4, BloomType.UNREAL, RichTooltip.Pos.NEXT_TO_MOUSE);
                helper.assertTrue(Arrays.equals(original, Files.readAllBytes(file)), "Config file was not restored");
            }
        }
        helper.succeed();
    }

    private static void assertValues(GameTestHelper helper, dev.toma.configuration.config.ConfigHolder<ConfigHolder> holder,
                                     ConfigHolder live, int ratio, BloomType bloom, RichTooltip.Pos tooltip) {
        helper.assertTrue(!live.compat.energy.enableFEConverters &&
                holder.getConfigValue(FE_CONVERTERS, Boolean.class).orElseThrow().get().equals(false),
                "FE converters must default off and remain off during reload");
        helper.assertTrue(live.compat.energy.feToEuRatio == ratio &&
                holder.getConfigValue(FE_RATIO, Integer.class).orElseThrow().get() == ratio,
                "Unexpected " + FE_RATIO + ", wanted " + ratio);
        helper.assertTrue(live.client.bloom.type == bloom &&
                holder.getConfigValue(BLOOM, BloomType.class).orElseThrow().get() == bloom,
                "Unexpected " + BLOOM + ", wanted " + bloom);
        helper.assertTrue(live.client.ui.tooltipPos == tooltip &&
                holder.getConfigValue(TOOLTIP, RichTooltip.Pos.class).orElseThrow().get() == tooltip,
                "Unexpected " + TOOLTIP + ", wanted " + tooltip);
    }

    private static Path testFile(FabricLoader loader, dev.toma.configuration.config.ConfigHolder<?> holder)
            throws IOException {
        String configured = System.getProperty(TEST_DIR);
        if (configured == null || !Path.of(configured).isAbsolute()) {
            throw new IllegalStateException("Missing absolute disposable GameTest directory property: " + TEST_DIR);
        }
        Path run = Path.of(configured).normalize();
        Path config = run.resolve("config");
        Path file = config.resolve("gtceu.yaml");
        if (!run.equals(run.toRealPath()) || !run.equals(loader.getGameDir().toRealPath()) ||
                !run.equals(Path.of("").toRealPath()) || !config.equals(config.toRealPath()) ||
                !file.equals(ConfigIO.getConfigFile(holder).toPath().toAbsolutePath().normalize()) ||
                !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new IllegalStateException("Refusing to edit a config outside the disposable GameTest directory: " + file);
        }
        return file;
    }

    // Replace a scalar only under the exact dotted path; Toma's YAML writer uses two-space nested maps.
    // Keeping the generated document otherwise intact also exercises its real parser against the full schema.
    private static String replaceYamlScalar(String yaml, String path, String previous, String replacement) {
        String[] segments = path.split("\\.");
        String[] lines = yaml.split("\n", -1);
        int start = 0;
        int end = lines.length;
        for (int depth = 0; depth < segments.length; depth++) {
            boolean leaf = depth == segments.length - 1;
            String indent = "  ".repeat(depth);
            Pattern key = Pattern.compile("^(" + indent + Pattern.quote(segments[depth]) + ":[ \\t]*)" +
                    (leaf ? Pattern.quote(previous) : "") + "([ \\t\\r]*)$");
            int hit = -1;
            for (int i = start; i < end; i++) {
                Matcher match = key.matcher(lines[i]);
                if (match.matches()) {
                    if (hit >= 0) throw new IllegalStateException("Ambiguous generated YAML path: " + path);
                    hit = i;
                    if (leaf) lines[i] = match.group(1) + replacement + match.group(2);
                }
            }
            if (hit < 0) throw new IllegalStateException("Missing expected generated YAML path/value: " + path);
            if (leaf) break;
            start = hit + 1;
            int limit = end;
            end = start;
            while (end < limit && (lines[end].isBlank() || lines[end].startsWith(indent + "  "))) end++;
        }
        return String.join("\n", lines);
    }
}
