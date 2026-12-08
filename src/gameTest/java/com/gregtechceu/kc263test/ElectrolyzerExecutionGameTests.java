package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.machine.MachineRecipeStatus;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.common.blockentity.ElectrolyzerBlockEntity;
import com.gregtechceu.gtceu.common.data.GTCreativeModeTabs;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.item.LvSodiumBatteryItem;
import com.gregtechceu.gtceu.port.recipe.GTRecipeSnapshot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@EventBusSubscriber(modid = PortGameTests.MOD_ID)
public final class ElectrolyzerExecutionGameTests {

    static final Identifier RECIPE = GTCEu.id("electrolyzer/bone_meal_electrolysis");
    static final int DURATION = 96;
    static final long RATE = 26;
    static final long COST = RATE * DURATION;
    static final long FULL = 80_000;
    private static final int IN = 0;
    private static final int OUT = 1;

    private ElectrolyzerExecutionGameTests() {}

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        register(event, "electrolyzer_execution", ElectrolyzerExecutionGameTests::execution);
        register(event, "electrolyzer_execution_persistence", ElectrolyzerExecutionGameTests::persistence);
        register(event, "electrolyzer_execution_starvation", ElectrolyzerExecutionGameTests::starvation);
        register(event, "electrolyzer_execution_reload", ElectrolyzerExecutionReloadTest::reload);
    }

    private static void register(RegisterEvent event, String name, Consumer<GameTestHelper> function) {
        event.register(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(PortGameTests.MOD_ID, name),
                () -> function);
    }

    private static void execution(GameTestHelper test) {
        var run = new Machine(test);
        checkRepeatAndHopper(test);
        var holder = nativeHolder(test, RECIPE);
        test.assertTrue(holder.value().getType() == run.entity().getDefinition().recipeType()
                && holder.value().duration == DURATION && holder.value().getInputEUt().getTotalEU() == RATE,
                "Execution witness must use the native 96-tick, 26 EU/t GT recipe");

        for (Direction side : Direction.values()) {
            test.assertTrue(test.getLevel().getCapability(Capabilities.Item.BLOCK, run.entity().getBlockPos(), side) != null
                    && test.getLevel().getCapability(Capabilities.Energy.BLOCK, run.entity().getBlockPos(), side) == null,
                    "Item access must be native Transfer, not FE power, on " + side);
        }
        var items = run.handler();
        var boneMeal = ItemResource.of(Items.BONE_MEAL);
        try (var tx = Transaction.openRoot()) {
            test.assertTrue(items.insert(OUT, boneMeal, 1, tx) == 0 && items.insert(IN, boneMeal, 5, tx) == 5,
                    "Input must accept bone meal but output must reject insertion");
            test.assertTrue(items.extract(IN, boneMeal, 1, tx) == 0, "Automation must not extract from the input slot");
        }
        run.slots(ItemStack.EMPTY, ItemStack.EMPTY);
        run.insert(5);

        test.runAfterDelay(5, () -> {
            run.job(false, 0, MachineRecipeStatus.IDLE);
            run.slots(meal(5), ItemStack.EMPTY);
            test.assertTrue(run.entity().getStoredEu() == 0 && run.entity().getBattery().isEmpty(),
                    "A valid input alone must not start the machine or conjure power");
            run.install(chargedBattery(test, FULL));
        });
        test.startSequence().thenWaitUntil(() -> test.assertTrue(run.entity().hasRecipe(), "Powered setup never started"))
                .thenExecute(() -> {
                    run.job(true, 0, MachineRecipeStatus.WORKING);
                    run.slots(meal(2), ItemStack.EMPTY);
                    run.energy(FULL, 0);
                    for (int i = 1; i < DURATION; i++) {
                        int progress = i;
                        test.runAfterDelay(i, () -> {
                            run.job(true, progress, MachineRecipeStatus.WORKING);
                            run.slots(meal(2), ItemStack.EMPTY);
                            run.energy(FULL, RATE * progress);
                        });
                    }
                    test.runAfterDelay(DURATION, () -> {
                        run.job(false, 0, MachineRecipeStatus.IDLE);
                        run.slots(meal(2), calcium(1));
                        run.energy(FULL, COST);
                    });
                    test.runAfterDelay(DURATION + 10, () -> {
                        // The remaining two ingredients and ample energy cannot start a second cycle.
                        run.job(false, 0, MachineRecipeStatus.IDLE);
                        run.slots(meal(2), calcium(1));
                        run.energy(FULL, COST);
                        run.breakWithDrops(List.of(GTMachines.LV_ELECTROLYZER.asStack(), meal(2), calcium(1),
                                run.entity().getBattery()));
                        test.succeed();
                    });
                });
    }

    private static void checkRepeatAndHopper(GameTestHelper test) {
        var run = new Machine(test, new BlockPos(4, 2, 1));
        var below = run.pos.below();
        test.setBlock(below, Blocks.HOPPER);
        var hopper = test.getBlockEntity(below, HopperBlockEntity.class);
        run.insert(8);
        run.install(chargedBattery(test, FULL));
        test.startSequence().thenWaitUntil(() -> test.assertTrue(run.entity().hasRecipe(), "Repeat witness did not start"))
                .thenExecute(() -> {
                    run.job(true, 0, MachineRecipeStatus.WORKING);
                    run.slots(meal(5), ItemStack.EMPTY);
                    test.runAfterDelay(DURATION - 1, () -> {
                        run.job(true, DURATION - 1, MachineRecipeStatus.WORKING);
                        run.slots(meal(5), ItemStack.EMPTY);
                        test.assertTrue(hopper.isEmpty(), "A hopper must not pull setup inputs or an early result");
                    });
                    test.runAfterDelay(DURATION, () -> {
                        run.job(true, 0, MachineRecipeStatus.WORKING);
                        run.slots(meal(2), hopper.isEmpty() ? calcium(1) : ItemStack.EMPTY);
                        run.energy(FULL, COST);
                    });
                    test.runAfterDelay(DURATION + 10, () -> {
                        run.job(true, 10, MachineRecipeStatus.WORKING);
                        run.slots(meal(2), ItemStack.EMPTY);
                        run.energy(FULL, COST + 10 * RATE);
                        for (int slot = 0; slot < hopper.getContainerSize(); slot++) {
                            var expected = slot == 0 ? calcium(1) : ItemStack.EMPTY;
                            test.assertTrue(ItemStack.matches(hopper.getItem(slot), expected),
                                    "The vanilla hopper must extract exactly one calcium dust and no setup inputs");
                        }
                        run.breakWithDrops(List.of(GTMachines.LV_ELECTROLYZER.asStack(), meal(2), run.entity().getBattery()));
                    });
                });
    }

    private static void persistence(GameTestHelper test) {
        var run = new Machine(test);
        checkPaidPendingBreak(test);
        var obstruction = new ItemStack(Items.COBBLESTONE, 64);
        // The output cannot be filled through Transfer. Stage only the blocker via vanilla NBT;
        // ingredients and energy always enter the placed machine through their normal interfaces.
        run.rehydrate(obstruction);
        run.insert(5);
        run.install(chargedBattery(test, FULL));
        test.runAfterDelay(8, () -> {
            run.job(false, 0, MachineRecipeStatus.IDLE);
            run.slots(meal(5), obstruction);
            run.energy(FULL, 0);
            run.extract(obstruction);
            test.startSequence().thenWaitUntil(() -> test.assertTrue(run.entity().hasRecipe(), "Removing blocker did not allow setup"))
                    .thenExecute(() -> {
                        run.job(true, 0, MachineRecipeStatus.WORKING);
                        run.slots(meal(2), ItemStack.EMPTY);
                        run.energy(FULL, 0);
                        test.runAfterDelay(17, () -> {
                            run.job(true, 17, MachineRecipeStatus.WORKING);
                            run.energy(FULL, 17 * RATE);
                            run.rehydrate(null);
                            run.job(true, 17, MachineRecipeStatus.WORKING);
                            run.slots(meal(2), ItemStack.EMPTY);
                            run.energy(FULL, 17 * RATE);
                            run.rehydrate(obstruction);
                            run.slots(meal(2), obstruction);
                        });
                        test.runAfterDelay(18, () -> {
                            run.job(true, 18, MachineRecipeStatus.WORKING);
                            run.slots(meal(2), obstruction);
                            run.energy(FULL, 18 * RATE);
                        });
                        test.runAfterDelay(DURATION, () -> {
                            run.job(true, DURATION, MachineRecipeStatus.WAITING);
                            run.slots(meal(2), obstruction);
                            run.energy(FULL, COST);
                            run.rehydrate(null);
                            run.job(true, DURATION, MachineRecipeStatus.WAITING);
                            run.slots(meal(2), obstruction);
                        });
                        test.runAfterDelay(DURATION + 6, () -> {
                            run.job(true, DURATION, MachineRecipeStatus.WAITING);
                            run.slots(meal(2), obstruction);
                            run.energy(FULL, COST);
                            run.extract(obstruction);
                        });
                        test.runAfterDelay(DURATION + 7, () -> {
                            run.job(false, 0, MachineRecipeStatus.IDLE);
                            run.slots(meal(2), calcium(1));
                            run.energy(FULL, COST);
                            run.rehydrate(null);
                            run.slots(meal(2), calcium(1));
                            run.extract(calcium(1));
                            run.rehydrate(null);
                        });
                        test.runAfterDelay(DURATION + 15, () -> {
                            run.job(false, 0, MachineRecipeStatus.IDLE);
                            run.slots(meal(2), ItemStack.EMPTY);
                            run.energy(FULL, COST);
                            test.succeed();
                        });
                    });
        });
    }

    private static void checkPaidPendingBreak(GameTestHelper test) {
        var run = new Machine(test, new BlockPos(4, 2, 1));
        var obstruction = new ItemStack(Items.COBBLESTONE);
        run.insert(5);
        run.install(chargedBattery(test, FULL));
        test.startSequence().thenWaitUntil(() -> test.assertTrue(run.entity().hasRecipe(), "Pending-break witness did not start"))
                .thenExecute(() -> {
                    test.runAfterDelay(1, () -> run.rehydrate(obstruction));
                    test.runAfterDelay(DURATION + 3, () -> {
                        run.job(true, DURATION, MachineRecipeStatus.WAITING);
                        run.slots(meal(2), obstruction);
                        run.energy(FULL, COST);
                        run.breakWithDrops(List.of(GTMachines.LV_ELECTROLYZER.asStack(), meal(2), obstruction,
                                calcium(1), run.entity().getBattery()));
                    });
                });
    }

    private static void starvation(GameTestHelper test) {
        var run = new Machine(test);
        long partial = 4 * RATE + 3;
        run.insert(5);
        run.install(chargedBattery(test, partial));
        test.startSequence().thenWaitUntil(() -> test.assertTrue(run.entity().hasRecipe(), "Finite sodium battery never started work"))
                .thenExecute(() -> {
                    run.job(true, 0, MachineRecipeStatus.WORKING);
                    run.energy(partial, 0);
                    test.runAfterDelay(4, () -> {
                        run.job(true, 4, MachineRecipeStatus.WORKING);
                        run.slots(meal(2), ItemStack.EMPTY);
                        run.energy(partial, 4 * RATE);
                    });
                    test.runAfterDelay(5, () -> {
                        run.job(true, 1, MachineRecipeStatus.WAITING);
                        run.slots(meal(2), ItemStack.EMPTY);
                        run.energy(partial, 4 * RATE);
                        test.assertTrue(run.entity().getStoredEu() == 3 && LvSodiumBatteryItem.getCharge(run.entity().getBattery()) == 0,
                                "The failed work tick must leave all 3 EU untouched");
                        run.ejectDepletedBattery();
                        run.install(chargedBattery(test, FULL));
                    });
                    for (int tick = 6; tick <= 65; tick++) {
                        test.runAfterDelay(tick, () -> {
                            run.job(true, 1, MachineRecipeStatus.WAITING);
                            run.slots(meal(2), ItemStack.EMPTY);
                            run.energy(partial + FULL, 4 * RATE);
                        });
                    }
                    test.runAfterDelay(66, () -> {
                        run.job(true, 2, MachineRecipeStatus.WORKING);
                        run.slots(meal(2), ItemStack.EMPTY);
                        run.energy(partial + FULL, 5 * RATE);
                        run.entity().interruptRecipe();
                    });
                    test.runAfterDelay(DURATION + 70, () -> {
                        run.job(false, 0, MachineRecipeStatus.IDLE);
                        run.slots(meal(2), ItemStack.EMPTY);
                        run.energy(partial + FULL, 5 * RATE);
                        test.succeed();
                    });
                });
    }

    static RecipeHolder<GTRecipe> nativeHolder(GameTestHelper test, Identifier id) {
        var server = test.getLevel().getServer();
        var key = ResourceKey.create(Registries.RECIPE, id);
        var holder = server.getRecipeManager().byKey(key).orElseThrow();
        var loaded = server.reloadableRegistries().lookup().lookupOrThrow(Registries.RECIPE).getOrThrow(key);
        var snapshot = GTRecipeSnapshot.current(server).orElseThrow();
        var candidates = snapshot.lookup().registered(GTMachines.LV_ELECTROLYZER.recipeType());
        test.assertTrue(loaded.value() == holder.value() && snapshot.byId().get(id) == holder,
                "Expected the registry and committed snapshot to share the native manager holder: " + id);
        return candidates.stream().filter(candidate -> candidate == holder).findFirst().orElseThrow();
    }

    static ItemStack chargedBattery(GameTestHelper test, long charge) {
        CreativeModeTabs.tryRebuildTabContents(FeatureFlags.VANILLA_SET, false, test.getLevel().registryAccess());
        var battery = GTCreativeModeTabs.ITEM.get().getDisplayItems().stream()
                .filter(stack -> stack.is(GTItems.BATTERY_LV_SODIUM.get()) && LvSodiumBatteryItem.getCharge(stack) == FULL)
                .findFirst().orElseThrow().copy();
        for (long remainder = FULL - charge; remainder > 0;) {
            long discharged = LvSodiumBatteryItem.discharge(battery, remainder, false);
            test.assertTrue(discharged > 0, "Could not prepare the partially depleted native battery");
            remainder -= discharged;
        }
        test.assertTrue(LvSodiumBatteryItem.getCharge(battery) == charge, "Unexpected starting battery charge");
        return battery;
    }

    static ItemStack meal(int count) {
        return new ItemStack(Items.BONE_MEAL, count);
    }

    static ItemStack calcium(int count) {
        return new ItemStack(BuiltInRegistries.ITEM.get(GTCEu.id("calcium_dust")).orElseThrow().value(), count);
    }

    static final class Machine {

        private final GameTestHelper test;
        private final BlockPos pos;
        private final Player player;

        Machine(GameTestHelper test) {
            this(test, new BlockPos(1, 2, 1));
        }

        Machine(GameTestHelper test, BlockPos pos) {
            this.test = test;
            this.pos = pos;
            this.player = test.makeMockPlayer(GameType.SURVIVAL);
            test.setBlock(pos, GTMachines.LV_ELECTROLYZER.block().get());
            test.assertTrue(entity().getDefinition() == GTMachines.LV_ELECTROLYZER,
                    "Must exercise the placed, registered LV Electrolyzer");
        }

        ElectrolyzerBlockEntity entity() {
            return test.getBlockEntity(pos, ElectrolyzerBlockEntity.class);
        }

        ResourceHandler<ItemResource> handler() {
            var handler = test.getLevel().getCapability(Capabilities.Item.BLOCK, test.absolutePos(pos), Direction.UP);
            if (handler == null) throw test.assertionException("Missing the Electrolyzer item capability");
            test.assertTrue(handler.size() == 2, "Battery, ingredient and result storage must be distinct");
            return handler;
        }

        void insert(int count) {
            insert(meal(count));
        }

        void insert(ItemStack stack) {
            try (var tx = Transaction.openRoot()) {
                test.assertTrue(handler().insert(IN, ItemResource.of(stack), stack.getCount(), tx) == stack.getCount(),
                        "Could not commit " + stack + " through Transfer");
                tx.commit();
            }
        }

        void extract(ItemStack stack) {
            try (var tx = Transaction.openRoot()) {
                test.assertTrue(handler().extract(OUT, ItemResource.of(stack), stack.getCount(), tx) == stack.getCount(),
                        "Could not extract " + stack + " through Transfer");
                tx.commit();
            }
        }

        void slots(ItemStack expectedInput, ItemStack expectedOutput) {
            var handler = handler();
            var input = handler.getResource(IN).toStack(handler.getAmountAsInt(IN));
            var output = handler.getResource(OUT).toStack(handler.getAmountAsInt(OUT));
            test.assertTrue(ItemStack.matches(input, expectedInput) && ItemStack.matches(output, expectedOutput),
                    "Expected inventory [" + expectedInput + ", " + expectedOutput + "], found [" + input + ", " + output + "]");
        }

        void install(ItemStack battery) {
            var expected = battery.copy();
            player.setItemInHand(InteractionHand.MAIN_HAND, battery);
            test.useBlock(pos, player);
            test.assertTrue(player.getMainHandItem().isEmpty() && ItemStack.matches(entity().getBattery(), expected),
                    "Block use must move the actual sodium battery to the machine");
        }

        void ejectDepletedBattery() {
            player.setShiftKeyDown(true);
            test.useBlock(pos, player);
            player.setShiftKeyDown(false);
            var ejected = player.getMainHandItem();
            test.assertTrue(entity().getBattery().isEmpty() && ejected.is(GTItems.BATTERY_LV_SODIUM.get())
                    && LvSodiumBatteryItem.getCharge(ejected) == 0, "Sneak-use must return the actual depleted battery");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }

        void energy(long supplied, long paid) {
            long charge = LvSodiumBatteryItem.getCharge(entity().getBattery());
            long buffer = entity().getStoredEu();
            test.assertTrue(charge + buffer + paid == supplied,
                    "Expected " + paid + " EU spent; found battery=" + charge + ", buffer=" + buffer + ", supply=" + supplied);
        }

        void job(boolean active, int progress, MachineRecipeStatus status) {
            var machine = entity();
            var actualStatus = test.getLevel().getBlockState(machine.getBlockPos()).getValue(MachineRecipeStatus.PROPERTY);
            test.assertTrue(machine.hasRecipe() == active && machine.getProgress() == progress && actualStatus == status,
                    "Expected job active=" + active + ", progress=" + progress + ", status=" + status
                            + "; found active=" + machine.hasRecipe() + ", progress=" + machine.getProgress() + ", status=" + actualStatus);
        }

        void rehydrate(ItemStack outputBlocker) {
            var level = test.getLevel();
            var old = entity();
            var absolute = old.getBlockPos();
            var state = level.getBlockState(absolute);
            var saved = old.saveWithFullMetadata(level.registryAccess());
            if (outputBlocker != null) {
                var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
                saved.put("recipe_output", ItemStack.CODEC.encodeStart(ops, outputBlocker).getOrThrow());
            }
            var loaded = BlockEntity.loadStatic(absolute, state, saved, level.registryAccess());
            if (!(loaded instanceof ElectrolyzerBlockEntity restored)) {
                throw test.assertionException("Vanilla NBT did not load the real machine BE");
            }
            level.removeBlockEntity(absolute);
            level.setBlockEntity(restored);
            test.assertTrue(old.isRemoved() && entity() == restored && restored.getStoredEu() == old.getStoredEu()
                    && ItemStack.matches(restored.getBattery(), old.getBattery()),
                    "Vanilla reattachment must restore one live BE with both energy stores intact");
        }

        void breakWithDrops(List<ItemStack> expected) {
            var absolute = entity().getBlockPos();
            test.assertTrue(test.getLevel().destroyBlock(absolute, true) && test.getLevel().getBlockEntity(absolute) == null,
                    "Could not destroy the placed machine");
            var drops = new ArrayList<>(test.getEntities(EntityTypes.ITEM, pos, 1).stream().map(ItemEntity::getItem).toList());
            for (var stack : expected) {
                int match = -1;
                for (int i = 0; i < drops.size(); i++) {
                    if (ItemStack.matches(stack, drops.get(i))) {
                        match = i;
                        break;
                    }
                }
                test.assertTrue(match >= 0, "Missing exact drop " + stack + " from " + drops);
                drops.remove(match);
            }
            test.assertTrue(drops.isEmpty(), "Unexpected additional machine drops: " + drops);
        }
    }
}
