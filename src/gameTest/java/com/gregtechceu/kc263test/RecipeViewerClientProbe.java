package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.client.recipe.ClientGTRecipeViewer;
import com.gregtechceu.gtceu.port.recipe.GTRecipeViewerSnapshot;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Test-mod only. Never joins a remote address or publishes the integrated server to LAN. */
@EventBusSubscriber(modid = PortGameTests.MOD_ID, value = Dist.CLIENT)
final class RecipeViewerClientProbe {

    private static final String WORLD = "n16-" + UUID.randomUUID();
    private static final String PACK = "n16-probe";
    private static final String ELECTROLYSIS = "gtceu:electrolyzer/bone_meal_electrolysis";
    private static final List<String> BASE = List.of("gtceu:compressor/sandstone", ELECTROLYSIS,
            "gtceu:extractor/snowball_extraction");
    private static final List<String> MASKED = List.of("gtceu:compressor/sandstone", ELECTROLYSIS);
    private static int step;
    private static GTRecipeViewerSnapshot joined;
    private static CompletableFuture<Void> reloading;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("kc263test.recipeViewerClient")) return;
        var mc = Minecraft.getInstance();
        var snapshot = ClientGTRecipeViewer.current();
        switch (step) {
            case 0 -> {
                if (!(mc.gui.screen() instanceof TitleScreen)) return;
                check(snapshot.entries().isEmpty(), "A snapshot existed before joining");
                step = 1;
                openFresh(mc, WORLD);
            }
            case 1 -> {
                if (snapshot.entries().isEmpty() || mc.level == null) return;
                var server = mc.getSingleplayerServer();
                check(server != null && mc.getConnection() != null && mc.getConnection().getConnection().isMemoryConnection(),
                        "The witness requires a real integrated-server memory connection");
                check(ids(snapshot).equals(BASE), "Unexpected join snapshot: " + ids(snapshot));
                checkElectrolysis(mc, snapshot);
                joined = snapshot;
                LogUtils.getLogger().info("N16 client join: {}", ids(snapshot));
                reloading = CompletableFuture.runAsync(() -> maskExtractor(server), server);
                step = 2;
            }
            case 2 -> {
                if (!reloading.isDone()) return;
                reloading.join();
                if (snapshot == joined) return;
                check(ids(snapshot).equals(MASKED) && ids(joined).equals(BASE), "Reload did not replace the snapshot");
                check(snapshot.entries().equals(joined.entries().subList(0, MASKED.size())),
                        "Masking Extractor changed an unrelated viewer row");
                checkElectrolysis(mc, snapshot);
                LogUtils.getLogger().info("N16 client reload: {}", ids(snapshot));
                mc.disconnectFromWorld(Component.literal("N16 logout probe"));
                check(ClientGTRecipeViewer.current().entries().isEmpty(), "Snapshot was not cleared on logout");
                LogUtils.getLogger().info("N16 client logout: snapshot empty");
                step = 3;
            }
            case 3 -> {
                if (!(mc.gui.screen() instanceof TitleScreen)) return;
                step = 4;
                // A new integrated instance starts without the first world's mask pack.
                openFresh(mc, WORLD + "-second");
            }
            case 4 -> {
                if (snapshot.entries().isEmpty() || mc.level == null) return;
                check(ids(snapshot).equals(BASE) && snapshot != joined && mc.getConnection() != null
                        && mc.getConnection().getConnection().isMemoryConnection(), "Second join did not receive a fresh snapshot");
                checkElectrolysis(mc, snapshot);
                mc.disconnectFromWorld(Component.literal("N16 probe completed"));
                check(ClientGTRecipeViewer.current().entries().isEmpty(), "Second snapshot was not cleared");
                LogUtils.getLogger().info("N16 client second join: {}", ids(snapshot));
                step = 5;
                mc.stop();
            }
            default -> {}
        }
    }

    private static void openFresh(Minecraft mc, String world) {
        mc.createWorldOpenFlows().createFreshLevel(world,
                new LevelSettings(world, GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT,
                        true, WorldDataConfiguration.DEFAULT),
                new WorldOptions(16, false, false), WorldPresets::createTestWorldDimensions, mc.gui.screen());
    }

    private static void maskExtractor(MinecraftServer server) {
        var pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(PACK);
        var extractor = pack.resolve("data/gtceu/recipe/extractor/snowball_extraction.json");
        try {
            Files.createDirectories(extractor.getParent());
            Files.writeString(pack.resolve("pack.mcmeta"), """
                    {"pack":{"description":"N16 client probe","min_format":[121,0],"max_format":[121,0]}}
                    """);
            Files.writeString(extractor, """
                    {"type":"gtceu:extractor","duration":32,"neoforge:conditions":[{"type":"neoforge:never"}]}
                    """);
        } catch (IOException e) {
            throw new IllegalStateException("Could not stage the isolated client datapack", e);
        }
        var enabled = new ArrayList<>(server.getPackRepository().getSelectedIds());
        server.getPackRepository().reload();
        enabled.add("file/" + PACK);
        server.reloadResources(enabled).join();
    }

    private static List<String> ids(GTRecipeViewerSnapshot snapshot) {
        return snapshot.entries().stream().map(entry -> entry.id().toString()).toList();
    }

    private static void checkElectrolysis(Minecraft mc, GTRecipeViewerSnapshot snapshot) {
        var entry = snapshot.entries().get(1);
        check(entry.id().equals(GTCEu.id(ELECTROLYSIS)) && entry.type().equals(GTCEu.id("electrolyzer"))
                && entry.category().equals(entry.type()) && entry.duration() == 96
                && entry.inputs().size() == 1 && entry.outputs().size() == 1
                && entry.tickInputs().isEmpty() && entry.tickOutputs().isEmpty()
                && entry.inputEUt().equals(new EnergyStack(26, 1)), "Incorrect client Electrolyzer row: " + entry);
        var context = SlotDisplayContext.fromLevel(mc.level);
        var input = entry.inputs().getFirst();
        var output = entry.outputs().getFirst();
        var calciumDust = BuiltInRegistries.ITEM.get(GTCEu.id("calcium_dust")).orElseThrow().value();
        check(input.capability().equals(ItemRecipeCapability.CAP.id) && input.amount() == 3
                && input.display().resolveForFirstStack(context).is(Items.BONE_MEAL)
                && output.capability().equals(ItemRecipeCapability.CAP.id) && output.amount() == 1
                && output.display().resolveForFirstStack(context).is(calciumDust), "Incorrect client Electrolyzer slots: " + entry);
    }

    private static void check(boolean value, String message) {
        if (!value) throw new IllegalStateException(message);
    }
}
