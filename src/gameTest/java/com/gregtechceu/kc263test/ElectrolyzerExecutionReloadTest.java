package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.machine.MachineRecipeStatus;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.port.recipe.GTRecipeSnapshot;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

import static com.gregtechceu.kc263test.ElectrolyzerExecutionGameTests.COST;
import static com.gregtechceu.kc263test.ElectrolyzerExecutionGameTests.DURATION;
import static com.gregtechceu.kc263test.ElectrolyzerExecutionGameTests.FULL;
import static com.gregtechceu.kc263test.ElectrolyzerExecutionGameTests.RATE;
import static com.gregtechceu.kc263test.ElectrolyzerExecutionGameTests.RECIPE;
import static com.gregtechceu.kc263test.ElectrolyzerExecutionGameTests.calcium;
import static com.gregtechceu.kc263test.ElectrolyzerExecutionGameTests.chargedBattery;
import static com.gregtechceu.kc263test.ElectrolyzerExecutionGameTests.meal;
import static com.gregtechceu.kc263test.ElectrolyzerExecutionGameTests.nativeHolder;

final class ElectrolyzerExecutionReloadTest {

    private static final String PACK = "n15-execution";
    private static final String UNSUPPORTED = "electrolyzer/00_unsupported";
    private static final String FIRST = "electrolyzer/10_ordered";
    private static final String SECOND = "electrolyzer/20_ordered";
    private static final int NEW_DURATION = 8;
    private static final int NEW_RATE = 17;

    private ElectrolyzerExecutionReloadTest() {}

    static void reload(GameTestHelper test) {
        var server = test.getLevel().getServer();
        var original = nativeHolder(test, RECIPE);
        var initial = GTRecipeSnapshot.current(server).orElseThrow();
        var run = new ElectrolyzerExecutionGameTests.Machine(test);
        run.insert(6);
        run.install(chargedBattery(test, FULL));
        test.startSequence().thenWaitUntil(() -> test.assertTrue(run.entity().hasRecipe(), "Native setup did not start"))
                .thenExecute(() -> {
                    run.job(true, 0, MachineRecipeStatus.WORKING);
                    test.runAfterDelay(11, () -> {
                        installProbePack(test);
                        var replacement = nativeHolder(test, RECIPE);
                        var current = GTRecipeSnapshot.current(server).orElseThrow();
                        test.assertTrue(current.generation() == initial.generation() + 1 && replacement != original
                                && replacement.value().duration == NEW_DURATION
                                && replacement.value().getInputEUt().getTotalEU() == NEW_RATE,
                                "Reload must publish a different native holder at the same recipe ID");
                        run.job(true, 11, MachineRecipeStatus.WORKING);
                        run.slots(meal(3), ItemStack.EMPTY);
                        run.energy(FULL, 11 * RATE);

                        // A fresh machine cannot use the other machine's previous recipe.
                        orderedCandidates(test, new ElectrolyzerExecutionGameTests.Machine(test, new BlockPos(3, 2, 1)));
                    });
                    test.runAfterDelay(DURATION - 1, () -> {
                        run.job(true, DURATION - 1, MachineRecipeStatus.WORKING);
                        run.slots(meal(3), ItemStack.EMPTY);
                        run.energy(FULL, (DURATION - 1) * RATE);
                    });
                    test.runAfterDelay(DURATION, () -> {
                        run.job(false, 0, MachineRecipeStatus.IDLE);
                        run.slots(meal(3), calcium(1));
                        run.energy(FULL, COST);
                        // The new result is coal, so calcium blocks its start even with enough input.
                        run.extract(calcium(1));
                        test.startSequence()
                                .thenWaitUntil(() -> test.assertTrue(run.entity().hasRecipe(), "Replacement never started"))
                                .thenExecute(() -> checkReplacement(test, run));
                    });
                });
    }

    private static void checkReplacement(GameTestHelper test, ElectrolyzerExecutionGameTests.Machine run) {
        run.job(true, 0, MachineRecipeStatus.WORKING);
        run.slots(ItemStack.EMPTY, ItemStack.EMPTY);
        run.energy(FULL, COST);
        for (int i = 1; i < NEW_DURATION; i++) {
            int tick = i;
            test.runAfterDelay(i, () -> {
                run.job(true, tick, MachineRecipeStatus.WORKING);
                run.slots(ItemStack.EMPTY, ItemStack.EMPTY);
                run.energy(FULL, COST + (long) NEW_RATE * tick);
            });
        }
        test.runAfterDelay(NEW_DURATION, () -> {
            run.job(false, 0, MachineRecipeStatus.IDLE);
            run.slots(ItemStack.EMPTY, new ItemStack(Items.COAL, 2));
            run.energy(FULL, COST + (long) NEW_RATE * NEW_DURATION);
            test.succeed();
        });
    }

    private static void orderedCandidates(GameTestHelper test, ElectrolyzerExecutionGameTests.Machine run) {
        var server = test.getLevel().getServer();
        var candidates = GTRecipeSnapshot.current(server).orElseThrow().lookup()
                .matchingItemInput(GTMachines.LV_ELECTROLYZER.recipeType(), new ItemStack(Items.SUGAR, 1));
        var unsupported = nativeHolder(test, GTCEu.id(UNSUPPORTED));
        var first = nativeHolder(test, GTCEu.id(FIRST));
        var second = nativeHolder(test, GTCEu.id(SECOND));
        test.assertTrue(candidates.size() == 3 && candidates.getFirst() == unsupported
                && candidates.contains(first) && candidates.contains(second),
                "Fixture must present an unsupported matching holder before both deterministic candidates");

        boolean emeraldFirst = candidates.get(1) == first;
        var expected = new ItemStack(emeraldFirst ? Items.EMERALD : Items.DIAMOND);
        int duration = emeraldFirst ? 4 : 7;
        int rate = emeraldFirst ? 19 : 23;
        run.insert(new ItemStack(Items.SUGAR, 1));
        run.install(chargedBattery(test, FULL));
        test.startSequence().thenWaitUntil(() -> test.assertTrue(run.entity().hasRecipe(), "All ordered candidates were declined"))
                .thenExecute(() -> {
                    run.job(true, 0, MachineRecipeStatus.WORKING);
                    run.slots(ItemStack.EMPTY, ItemStack.EMPTY);
                    run.energy(FULL, 0);
                    test.runAfterDelay(duration, () -> {
                        run.job(false, 0, MachineRecipeStatus.IDLE);
                        run.slots(ItemStack.EMPTY, expected);
                        run.energy(FULL, (long) duration * rate);
                    });
                });
    }

    private static void installProbePack(GameTestHelper test) {
        var server = test.getLevel().getServer();
        var pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve(PACK);
        var enabled = new ArrayList<>(server.getPackRepository().getSelectedIds());
        enabled.add("file/" + PACK);
        try {
            Files.createDirectories(pack.resolve("data/gtceu/recipe/electrolyzer"));
            Files.writeString(pack.resolve("pack.mcmeta"), """
                    {"pack":{"description":"N15 native Electrolyzer reload probe","min_format":[121,0],"max_format":[121,0]}}
                    """);
            write(pack, RECIPE.getPath(), "bone_meal", 3, "coal", 2, NEW_DURATION, NEW_RATE, "");
            write(pack, UNSUPPORTED, "sugar", 1, "gold_ingot", 1, 2, 13, ",\"chance\":5,\"maxChance\":10");
            write(pack, FIRST, "sugar", 1, "emerald", 1, 4, 19, "");
            write(pack, SECOND, "sugar", 1, "diamond", 1, 7, 23, "");
            server.getPackRepository().reload();
            test.assertTrue(server.getPackRepository().isAvailable("file/" + PACK), "Disposable reload pack was not discovered");
            server.reloadResources(enabled).join();
        } catch (IOException e) {
            throw new IllegalStateException("Could not stage the disposable Electrolyzer recipe pack", e);
        }
    }

    private static void write(Path pack, String id, String input, int inputCount, String output, int outputCount,
                              int duration, int rate, String outputExtra) throws IOException {
        Files.writeString(pack.resolve("data/gtceu/recipe/" + id + ".json"), """
                {"type":"gtceu:electrolyzer","duration":%d,
                 "inputs":{"gtceu:item":[{"content":{"ingredient":"minecraft:%s","count":%d}}]},
                 "outputs":{"gtceu:item":[{"content":{"ingredient":"minecraft:%s","count":%d}%s}]},
                 "tickInputs":{"gtceu:eu":[{"content":%d}]}}
                """.formatted(duration, input, inputCount, output, outputCount, outputExtra, rate));
    }
}
