package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.fabric.energy.EnergyConverterBlock;
import com.gregtechceu.gtceu.fabric.gameplay.FabricMachineBlockEntity;
import com.gregtechceu.gtceu.fabric.gameplay.FabricMachineGameplay;
import com.gregtechceu.gtceu.fabric.gameplay.GTUseFirstItem;
import com.gregtechceu.gtceu.fabric.registry.FabricEnergyConverters;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class MachineInteractionGameTest implements FabricGameTest, ModInitializer {

    private static final ResourceLocation LV = ResourceLocation.fromNamespaceAndPath("gtceu", "lv_compressor");
    private static final ResourceLocation BRONZE = ResourceLocation.fromNamespaceAndPath("gtceu", "lp_steam_compressor");
    private static final Map<Player, Trace> TRACES = new IdentityHashMap<>();
    private static Item useFirst;

    @Override
    public void onInitialize() {
        useFirst = Registry.register(BuiltInRegistries.ITEM,
                ResourceLocation.fromNamespaceAndPath("gtceu_fabric_gametest", "use_first_fixture"), new FixtureItem());
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            var trace = TRACES.get(player);
            if (trace == null || !trace.pos.equals(hit.getBlockPos())) return InteractionResult.PASS;
            trace.events.add("use callback");
            return trace.vetoUse ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        AttackBlockCallback.EVENT.register((player, level, hand, pos, face) -> {
            var trace = TRACES.get(player);
            if (trace == null || !trace.pos.equals(pos)) return InteractionResult.PASS;
            trace.events.add("attack callback");
            return trace.vetoAttack ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> {
            var trace = TRACES.get(player);
            if (trace != null && trace.pos.equals(pos)) trace.events.add("before break");
            return true;
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void useFirstBeforeBlockAndItem(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(0, 2, 0));
        level.setBlockAndUpdate(pos, FabricEnergyConverters.BLOCK.get().defaultBlockState());
        var machine = (FabricMachineBlockEntity) level.getBlockEntity(pos);
        var player = GameTestPlayers.makeMockSurvivalServerPlayer(test);
        var fixture = new ItemStack(useFirst);
        var trace = new Trace(pos);
        TRACES.put(player, trace);
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, fixture);
            player.setShiftKeyDown(true);
            trace.vetoUse = true;
            test.assertTrue(use(player, pos, InteractionHand.MAIN_HAND) == InteractionResult.FAIL &&
                            trace.events.equals(List.of("use callback")) && fixture.getDamageValue() == 0 &&
                            machine.getOwnerUUID() == null,
                    "Fabric use veto must precede the item and machine hooks");

            trace.events.clear();
            trace.vetoUse = false;
            trace.result = InteractionResult.SUCCESS;
            player.getCooldowns().addCooldown(useFirst, 20);
            var itemUsed = Stats.ITEM_USED.get(useFirst);
            int previousUseCount = player.getStats().getValue(itemUsed);
            test.assertTrue(use(player, pos, InteractionHand.MAIN_HAND) == InteractionResult.SUCCESS &&
                            trace.events.equals(List.of("use callback", "first MAIN_HAND")) && trace.stack == fixture &&
                            fixture.getDamageValue() == 1 && machine.getOwnerUUID() == null && !feMode(test, pos) &&
                            player.getStats().getValue(itemUsed) == previousUseCount + 1,
                    "Use-first must receive the real stack before cooldown/block use and preempt the block");
            player.getCooldowns().removeCooldown(useFirst);

            trace.events.clear();
            trace.result = InteractionResult.FAIL;
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.OFF_HAND, fixture);
            test.assertTrue(use(player, pos, InteractionHand.OFF_HAND) == InteractionResult.FAIL &&
                            trace.events.equals(List.of("use callback", "first OFF_HAND")) &&
                            fixture.getDamageValue() == 1 && machine.getOwnerUUID() == null,
                    "Non-PASS failure must preempt ordinary item use for the actual offhand");

            trace.events.clear();
            trace.result = InteractionResult.PASS;
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
            test.assertTrue(use(player, pos, InteractionHand.MAIN_HAND) == InteractionResult.PASS &&
                            use(player, pos, InteractionHand.OFF_HAND) == InteractionResult.CONSUME &&
                            trace.events.equals(List.of("use callback", "use callback", "first OFF_HAND", "ordinary OFF_HAND")) &&
                            machine.getOwnerUUID() == null && !feMode(test, pos),
                    "One non-bypassing hand must suppress block use, without defeating the other hand's item use");

            trace.events.clear();
            player.setItemInHand(InteractionHand.MAIN_HAND, fixture);
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            test.assertTrue(use(player, pos, InteractionHand.MAIN_HAND) == InteractionResult.CONSUME &&
                            trace.events.equals(List.of("use callback", "first MAIN_HAND")) && feMode(test, pos) &&
                            player.getUUID().equals(machine.getOwnerUUID()),
                    "PASS and the both-hands sneak bypass must give the real converter its default action");

            trace.events.clear();
            player.setGameMode(GameType.SPECTATOR);
            test.assertTrue(use(player, pos, InteractionHand.MAIN_HAND) == InteractionResult.PASS &&
                            trace.events.equals(List.of("use callback")) && feMode(test, pos),
                    "The server spectator branch must not run use-first or normal machine use");
            player.setGameMode(GameType.ADVENTURE);
            trace.events.clear();
            player.setShiftKeyDown(false);
            use(player, pos, InteractionHand.MAIN_HAND);
            test.assertTrue(trace.events.equals(List.of("use callback")),
                    "Adventure without a can-place predicate must not invoke the item");
            test.succeed();
        } finally {
            TRACES.remove(player);
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void machineAttackTraitsConsumeInPriorityOrder(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(0, 2, 0));
        level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(LV).defaultBlockState());
        var machine = (FabricMachineBlockEntity) level.getBlockEntity(pos);
        var player = GameTestPlayers.makeMockSurvivalServerPlayer(test);
        player.moveTo(pos.getX() + 0.5, pos.getY() - 1, pos.getZ() + 1.5, 0, 0);
        player.setGameMode(GameType.CREATIVE);
        var trace = new Trace(pos);
        TRACES.put(player, trace);
        try {
            machine.addAttackTrait(1, (who, hand, face) -> {
                trace.events.add("low");
                return false;
            });
            machine.addAttackTrait(10, (who, hand, face) -> {
                test.assertTrue(who == player && hand == InteractionHand.MAIN_HAND && face == Direction.SOUTH,
                        "Attack trait must see the original player, hand and packet face");
                trace.events.add("high first");
                return false;
            });
            machine.addAttackTrait(10, (who, hand, face) -> {
                trace.events.add("high second");
                return trace.consumeAttack;
            });

            trace.vetoAttack = true;
            trace.consumeAttack = true;
            attack(player, pos, Action.START_DESTROY_BLOCK);
            test.assertTrue(trace.events.equals(List.of("attack callback")) && level.getBlockEntity(pos) == machine,
                    "Fabric START callback must veto before machine traits");
            trace.events.clear();
            trace.vetoAttack = false;
            attack(player, pos, Action.START_DESTROY_BLOCK);
            attack(player, pos, Action.STOP_DESTROY_BLOCK);
            attack(player, pos, Action.ABORT_DESTROY_BLOCK);
            test.assertTrue(trace.events.equals(List.of("attack callback", "high first", "high second",
                            "high first", "high second", "high first", "high second")) &&
                            level.getBlockEntity(pos) == machine,
                    "START/STOP/ABORT must each respect priority, stable ties and consumption; the live machine must remain");

            trace.events.clear();
            trace.consumeAttack = false;
            attack(player, pos, Action.START_DESTROY_BLOCK);
            test.assertTrue(trace.events.equals(List.of("attack callback", "high first", "high second", "low",
                            "before break")) && level.getBlockState(pos).isAir(),
                    "Non-consuming traits must leave normal vanilla/Fabric break handling intact");
            test.succeed();
        } finally {
            TRACES.remove(player);
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void ownerClaimsPersistsAndGuardsActualBreak(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(0, 2, 0));
        var owner = GameTestPlayers.makeMockSurvivalServerPlayer(test);
        var visitor = GameTestPlayers.makeMockSurvivalServerPlayer(test);
        var reg = level.registryAccess();
        var trace = new Trace(pos);
        TRACES.put(visitor, trace);
        var config = ConfigHolder.INSTANCE.machines;
        boolean savedBreak = config.onlyOwnerBreak;
        boolean savedGui = config.onlyOwnerGUI;
        int savedBypass = config.ownerOPBypass;
        try {
            config.onlyOwnerBreak = true;
            config.onlyOwnerGUI = true;
            config.ownerOPBypass = 4;
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            owner.moveTo(pos.getX() + 0.5, pos.getY() - 1, pos.getZ() + 1.5, 0, 0);
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BuiltInRegistries.ITEM.get(BRONZE)));
            test.assertTrue(use(owner, pos.below(), InteractionHand.MAIN_HAND).consumesAction(),
                    "Owner must place the actual bronze compressor item");
            var machine = (FabricMachineBlockEntity) level.getBlockEntity(pos);
            test.assertTrue(playerOwns(owner, machine), "Real BlockItem placement must store the placer's UUID");

            CompoundTag saved = machine.saveWithoutMetadata(reg);
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(BRONZE).defaultBlockState());
            var reloaded = (FabricMachineBlockEntity) level.getBlockEntity(pos);
            test.assertTrue(reloaded.getOwnerUUID() == null && FabricMachineGameplay.canOpen(visitor, reloaded),
                    "Legacy ownership-less data must remain accessible until actual interaction claims it");
            reloaded.loadWithComponents(saved, reg);
            test.assertTrue(playerOwns(owner, reloaded) && FabricMachineGameplay.canOpen(owner, reloaded) &&
                            !FabricMachineGameplay.canOpen(visitor, reloaded),
                    "Owner identity must survive NBT reload and drive the menu-only policy");

            visitor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
            test.assertTrue(!visitor.gameMode.destroyBlock(pos) && trace.events.isEmpty() &&
                            level.getBlockEntity(pos) == reloaded && visitor.getMainHandItem().getDamageValue() == 0,
                    "Non-owner break veto must precede Fabric BEFORE callbacks, tool wear and removal");
            use(visitor, pos, InteractionHand.MAIN_HAND);
            test.assertTrue(playerOwns(owner, reloaded), "Later interactors must not replace the owner");

            config.ownerOPBypass = 0;
            test.assertTrue(FabricMachineGameplay.canOpen(visitor, reloaded) &&
                            FabricMachineGameplay.canBreak(visitor, reloaded), "Configured permission bypass must apply");
            config.ownerOPBypass = 4;
            config.onlyOwnerGUI = false;
            test.assertTrue(FabricMachineGameplay.canOpen(visitor, reloaded) &&
                            !FabricMachineGameplay.canBreak(visitor, reloaded), "Break and GUI toggles must be independent");
            test.assertTrue(owner.gameMode.destroyBlock(pos) && level.getBlockState(pos).isAir(),
                    "The actual destroy hook must still let the owner break a restricted machine");
            level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(BRONZE).defaultBlockState());
            ((FabricMachineBlockEntity) level.getBlockEntity(pos)).loadWithComponents(saved, reg);
            config.onlyOwnerBreak = false;
            trace.events.clear();
            test.assertTrue(visitor.gameMode.destroyBlock(pos) && trace.events.equals(List.of("before break")) &&
                            level.getBlockState(pos).isAir(), "An unrestricted visitor break must still run Fabric's hook");
            test.succeed();
        } finally {
            config.onlyOwnerBreak = savedBreak;
            config.onlyOwnerGUI = savedGui;
            config.ownerOPBypass = savedBypass;
            TRACES.remove(visitor);
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
    }

    private static boolean playerOwns(ServerPlayer player, FabricMachineBlockEntity machine) {
        return player.getUUID().equals(machine.getOwnerUUID());
    }

    private static boolean feMode(GameTestHelper test, BlockPos pos) {
        return test.getLevel().getBlockState(pos).getValue(EnergyConverterBlock.FE_TO_EU);
    }

    private static InteractionResult use(ServerPlayer player, BlockPos pos, InteractionHand hand) {
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
        return player.gameMode.useItemOn(player, player.level(), player.getItemInHand(hand), hand, hit);
    }

    private static void attack(ServerPlayer player, BlockPos pos, Action action) {
        player.gameMode.handleBlockBreakAction(pos, action, Direction.SOUTH, player.level().getMaxBuildHeight(), 0);
    }

    private static final class FixtureItem extends Item implements GTUseFirstItem {

        private FixtureItem() { super(new Properties().durability(16)); }

        @Override
        public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
            var trace = TRACES.get(context.getPlayer());
            if (trace == null) return InteractionResult.PASS;
            trace.events.add("first " + context.getHand());
            trace.stack = stack;
            if (trace.result == InteractionResult.SUCCESS) stack.setDamageValue(stack.getDamageValue() + 1);
            return trace.result;
        }

        @Override
        public boolean doesSneakBypassUse(ItemStack stack, LevelReader level, BlockPos pos, Player player) {
            return stack.getDamageValue() == 1;
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            var trace = TRACES.get(context.getPlayer());
            if (trace == null) return InteractionResult.PASS;
            trace.events.add("ordinary " + context.getHand());
            return InteractionResult.CONSUME;
        }
    }

    private static final class Trace {
        private final BlockPos pos;
        private final List<String> events = new ArrayList<>();
        private InteractionResult result = InteractionResult.PASS;
        private ItemStack stack;
        private boolean vetoUse;
        private boolean vetoAttack;
        private boolean consumeAttack;

        private Trace(BlockPos pos) { this.pos = pos; }
    }
}
