package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.common.blockentity.ElectrolyzerBlockEntity;
import com.gregtechceu.gtceu.common.data.GTCreativeModeTabs;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.item.LvSodiumBatteryItem;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.registries.RegisterEvent;
import net.neoforged.neoforge.transfer.access.ItemAccess;

import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;

@EventBusSubscriber(modid = PortGameTests.MOD_ID)
public final class SodiumBatteryGameTest {

    private static final long FULL_CHARGE = 80_000;
    private static final long PACKET = 32;
    private static final long BUFFER_CAPACITY = 2048;
    private static final long IDLE_PLATEAU = 704;
    private static final int WARMUP_TICKS = 26;

    private SodiumBatteryGameTest() {}

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(PortGameTests.MOD_ID, "sodium_battery"),
                () -> SodiumBatteryGameTest::batteryPrerequisite);
    }

    private static void batteryPrerequisite(GameTestHelper test) {
        ItemStack charged = checkItem(test);
        ItemStack wrong = charged.transmuteCopy(Items.STICK);
        var level = test.getLevel();
        var pos = new BlockPos(1, 2, 1);
        test.setBlock(pos, GTMachines.LV_ELECTROLYZER.block().get());
        var machine = test.getBlockEntity(pos, ElectrolyzerBlockEntity.class);
        test.assertTrue(ElectrolyzerBlockEntity.EU_CAPACITY == BUFFER_CAPACITY && machine.getStoredEu() == 0
                && machine.getBattery().isEmpty() && !machine.consumeEu(1), "Fresh receiver must have no EU or battery");
        for (Direction side : Direction.values()) {
            test.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, machine.getBlockPos(), side) == null,
                    "Electrolyzer must not expose FE on " + side);
        }
        test.assertTrue(level.getCapability(Capabilities.Energy.BLOCK, machine.getBlockPos(), null) == null,
                "Electrolyzer must not expose unsided FE");

        var player = test.makeMockPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, wrong);
        test.useBlock(pos, player);
        test.assertTrue(machine.getBattery().isEmpty() && player.getMainHandItem().is(Items.STICK),
                "Ordinary use must reject a held non-battery even with copied charge components");
        install(test, pos, machine, player, charged);

        var spare = GTItems.BATTERY_LV_SODIUM.asStack();
        player.setItemInHand(InteractionHand.MAIN_HAND, spare);
        test.useBlock(pos, player);
        test.assertTrue(player.getMainHandItem().is(GTItems.BATTERY_LV_SODIUM.get())
                && player.getMainHandItem().getCount() == 1 && LvSodiumBatteryItem.getCharge(player.getMainHandItem()) == 0
                && machine.getStoredEu() == 0 && LvSodiumBatteryItem.getCharge(machine.getBattery()) == FULL_CHARGE,
                "An occupied slot must refuse a second battery without replacing the first or depositing EU");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        var recipeKey = ResourceKey.create(Registries.RECIPE, GTCEu.id("electrolyzer/bone_meal_electrolysis"));
        var holder = level.getServer().getRecipeManager().byKey(recipeKey).orElseThrow();
        test.assertTrue(holder.value() instanceof GTRecipe recipe && recipe.getType() == machine.getDefinition().recipeType(),
                "Placed Electrolyzer must have the real bone meal recipe type");
        var recipe = (GTRecipe) holder.value();
        long euPerTick = recipe.getInputEUt().getTotalEU();
        int duration = recipe.duration;
        test.assertTrue(euPerTick == 26 && duration == 96 && euPerTick * duration == 2496
                && euPerTick * duration > BUFFER_CAPACITY, "Native recipe cost must exceed even a full receiver buffer");

        // The GameTest scheduler runs after the levels tick. Nothing directly calls the ticker or credits the buffer.
        for (int tick = 1; tick <= WARMUP_TICKS; tick++) {
            long expectedEu = Math.min(tick * PACKET, IDLE_PLATEAU);
            boolean last = tick == WARMUP_TICKS;
            test.runAfterDelay(tick, () -> {
                checkEnergy(test, machine, expectedEu, 0);
                if (last) checkMachineRoundTrip(test, machine);
            });
        }

        // Stand in only for the recipe's EU demand. There are no ingredients, outputs, or execution assertions.
        long stored = IDLE_PLATEAU;
        for (int tick = 1; tick <= duration; tick++) {
            long before = stored * 100 <= BUFFER_CAPACITY * 33 ? stored + PACKET : stored;
            long paidBefore = (tick - 1) * euPerTick;
            boolean last = tick == duration;
            test.runAfterDelay(WARMUP_TICKS + tick, () -> {
                checkEnergy(test, machine, before, paidBefore);
                test.assertTrue(machine.consumeEu(euPerTick), "Receiver must pay every full recipe-sized tick");
                checkEnergy(test, machine, before - euPerTick, paidBefore + euPerTick);
                if (last) eject(test, pos, machine, player);
            });
            stored = before - euPerTick;
        }

        long remainingEu = stored;
        long remainingCharge = FULL_CHARGE - remainingEu - euPerTick * duration;
        test.runAfterDelay(WARMUP_TICKS + duration + 3, () -> {
            var ejected = player.getMainHandItem();
            test.assertTrue(machine.getStoredEu() == remainingEu && machine.getBattery().isEmpty()
                    && LvSodiumBatteryItem.getCharge(ejected) == remainingCharge,
                    "Ejection must stop transfer, retain buffered EU and return exactly the remaining charge");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            install(test, pos, machine, test.makeMockPlayer(GameType.CREATIVE), ejected);
            var installed = machine.getBattery();
            test.assertTrue(level.destroyBlock(machine.getBlockPos(), true), "Could not break the loaded Electrolyzer");
            var drops = test.getEntities(EntityTypes.ITEM, pos, 1).stream().map(ItemEntity::getItem)
                    .filter(stack -> stack.is(GTItems.BATTERY_LV_SODIUM.get())).toList();
            test.assertTrue(drops.size() == 1 && ItemStack.matches(drops.getFirst(), installed),
                    "Breaking must drop exactly the installed battery with its remaining charge");
            test.succeed();
        });
    }

    private static ItemStack checkItem(GameTestHelper test) {
        var battery = GTItems.BATTERY_LV_SODIUM.get();
        var empty = GTItems.BATTERY_LV_SODIUM.asStack();
        test.assertTrue(BuiltInRegistries.ITEM.getValue(GTCEu.id("lv_sodium_battery")) == battery
                && empty.is(TagKey.create(Registries.ITEM, GTCEu.id("batteries/lv"))),
                "Small Sodium Battery must keep its native item ID and loaded LV battery tag");
        test.assertTrue(LvSodiumBatteryItem.CAPACITY == FULL_CHARGE && LvSodiumBatteryItem.VOLTAGE == PACKET
                && LvSodiumBatteryItem.isBattery(empty) && empty.getMaxStackSize() == 1
                && LvSodiumBatteryItem.getCharge(empty) == 0 && LvSodiumBatteryItem.discharge(empty, PACKET, false) == 0,
                "Small Sodium Battery must be a single, initially empty 80,000 EU LV item");

        var access = test.getLevel().registryAccess();
        var tab = GTCreativeModeTabs.ITEM.get();
        for (boolean permissions : new boolean[] {true, false}) {
            CreativeModeTabs.tryRebuildTabContents(FeatureFlags.VANILLA_SET, permissions, access);
            var entries = tab.getDisplayItems().stream().filter(stack -> stack.is(battery)).toList();
            test.assertTrue(entries.size() == 2 && entries.stream().anyMatch(stack -> LvSodiumBatteryItem.getCharge(stack) == 0)
                    && entries.stream().anyMatch(stack -> LvSodiumBatteryItem.getCharge(stack) == FULL_CHARGE),
                    "GT Items tab must show exactly the empty and fully charged variants with permissions=" + permissions);
        }
        var full = tab.getDisplayItems().stream().filter(stack -> LvSodiumBatteryItem.getCharge(stack) == FULL_CHARGE)
                .findFirst().orElseThrow();
        test.assertTrue(ItemAccess.forStack(empty).getCapability(Capabilities.Energy.ITEM) == null
                && ItemAccess.forStack(full).getCapability(Capabilities.Energy.ITEM) == null,
                "Neither battery variant may expose FE");

        var probe = full.copy();
        test.assertTrue(LvSodiumBatteryItem.discharge(probe, 0, false) == 0
                && LvSodiumBatteryItem.discharge(probe, -1, false) == 0
                && LvSodiumBatteryItem.discharge(probe, Long.MAX_VALUE, true) == PACKET
                && LvSodiumBatteryItem.getCharge(probe) == FULL_CHARGE, "A simulated LV packet must not mutate charge");
        test.assertTrue(LvSodiumBatteryItem.discharge(probe, Long.MAX_VALUE, false) == PACKET
                && LvSodiumBatteryItem.discharge(probe, 7, false) == 7
                && LvSodiumBatteryItem.getCharge(probe) == FULL_CHARGE - PACKET - 7,
                "A discharge must debit the lesser of the request and one LV packet");
        for (var wrong : new ItemStack[] {ItemStack.EMPTY, full.transmuteCopy(Items.STICK), full.copyWithCount(2)}) {
            var original = wrong.copy();
            test.assertTrue(!LvSodiumBatteryItem.isBattery(wrong) && LvSodiumBatteryItem.getCharge(wrong) == 0
                    && LvSodiumBatteryItem.discharge(wrong, PACKET, false) == 0 && ItemStack.matches(original, wrong),
                    "Wrong, empty or oversized stacks cannot supply EU or be mutated");
        }

        var ops = RegistryOps.create(JsonOps.INSTANCE, access);
        var serialized = ItemStack.CODEC.encodeStart(ops, probe).getOrThrow();
        var persisted = ItemStack.CODEC.parse(ops, serialized).getOrThrow();
        test.assertTrue(ItemStack.matches(probe, persisted), "Partial battery charge failed the persistent ItemStack codec");
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), access, ConnectionType.NEOFORGE);
        try {
            ItemStack.STREAM_CODEC.encode(buffer, probe);
            var decoded = ItemStack.STREAM_CODEC.decode(buffer);
            test.assertTrue(ItemStack.matches(probe, decoded) && !buffer.isReadable(),
                    "Partial battery charge failed the ItemStack stream codec");
        } finally {
            buffer.release();
        }
        return full.copy();
    }

    private static void install(GameTestHelper test, BlockPos pos, ElectrolyzerBlockEntity machine, Player player,
                                ItemStack battery) {
        var expected = battery.copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, battery);
        test.useBlock(pos, player);
        test.assertTrue(player.getMainHandItem().isEmpty() && ItemStack.matches(machine.getBattery(), expected),
                "Ordinary use must move exactly the held battery into the machine");
    }

    private static void checkEnergy(GameTestHelper test, ElectrolyzerBlockEntity machine, long expectedEu, long paid) {
        long actualEu = machine.getStoredEu();
        long actualCharge = LvSodiumBatteryItem.getCharge(machine.getBattery());
        test.assertTrue(actualEu == expectedEu && actualCharge + actualEu + paid == FULL_CHARGE,
                "Incorrect battery transfer or energy balance: expected " + expectedEu + " EU, found " + actualEu
                        + ", charge " + actualCharge + ", paid " + paid);
    }

    private static void checkMachineRoundTrip(GameTestHelper test, ElectrolyzerBlockEntity machine) {
        long stored = machine.getStoredEu();
        var battery = machine.getBattery();
        var copy = machine.getBattery();
        LvSodiumBatteryItem.discharge(copy, PACKET, false);
        test.assertTrue(ItemStack.matches(machine.getBattery(), battery), "Battery getter must expose only a copy");
        test.assertTrue(!machine.consumeEu(stored + 1) && !machine.consumeEu(0) && !machine.consumeEu(-1)
                && machine.getStoredEu() == stored && ItemStack.matches(machine.getBattery(), battery),
                "Unaffordable and invalid debits must leave both stores untouched");

        var access = test.getLevel().registryAccess();
        var saved = machine.saveWithFullMetadata(access);
        var loaded = BlockEntity.loadStatic(machine.getBlockPos(), machine.getBlockState(), saved, access);
        test.assertTrue(loaded instanceof ElectrolyzerBlockEntity replica && replica.getStoredEu() == stored
                && ItemStack.matches(replica.getBattery(), battery) && !replica.consumeEu(1) && replica.getStoredEu() == stored,
                "Block entity reload must preserve both stores, and a detached entity cannot debit EU");
    }

    private static void eject(GameTestHelper test, BlockPos pos, ElectrolyzerBlockEntity machine, Player player) {
        var installed = machine.getBattery();
        test.useBlock(pos, player);
        test.assertTrue(player.getMainHandItem().isEmpty() && ItemStack.matches(machine.getBattery(), installed),
                "Ordinary empty-hand use must not eject the battery");
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.STICK));
        test.useBlock(pos, player);
        test.assertTrue(player.getMainHandItem().isEmpty() && ItemStack.matches(machine.getBattery(), installed),
                "An occupied offhand must prevent sneak ejection");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        test.useBlock(pos, player);
        player.setShiftKeyDown(false);
        test.assertTrue(machine.getBattery().isEmpty() && ItemStack.matches(player.getMainHandItem(), installed),
                "Sneak-use with both hands empty must return the same battery");
    }
}
