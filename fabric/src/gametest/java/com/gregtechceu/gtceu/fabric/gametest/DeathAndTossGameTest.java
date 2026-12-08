package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.gregtechceu.gtceu.fabric.gameplay.InventoryMagnet;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Objects;

public final class DeathAndTossGameTest implements FabricGameTest, ModInitializer {

    private static final BlockPos POS = new BlockPos(1, 2, 1);
    private static final ResourceLocation PROBE_ID = ResourceLocation.fromNamespaceAndPath(
            "gtceu_fabric_gametest", "f13_death_and_toss");
    private static Item magnet;
    private static Pig vetoedVictim;

    @Override
    public void onInitialize() {
        magnet = Registry.register(BuiltInRegistries.ITEM, PROBE_ID, new MagnetProbe());
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (entity != vetoedVictim) return true;
            entity.setHealth(1);
            return false;
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void magnetDelaysNativeTossPathsOnly(GameTestHelper test) {
        var player = player(test);
        var inventory = player.getInventory();
        var offhand = new ItemStack(magnet);
        inventory.setItem(Inventory.SLOT_OFFHAND, offhand);

        // Inactive, then active in offhand while crouching. Activation must not depend on crouching.
        assertToss(test, player, player.drop(new ItemStack(Items.APPLE), true), 40, true);
        offhand.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        player.setShiftKeyDown(true);
        var other = player(test);
        assertToss(test, other, other.drop(new ItemStack(Items.APPLE), true), 40, true);
        test.assertTrue(player.drop(ItemStack.EMPTY, true) == null && !player.drop(false), "empty toss must be a no-op");
        assertToss(test, player, player.drop(new ItemStack(Items.APPLE), false), 60, false);

        inventory.setItem(inventory.selected, new ItemStack(Items.APPLE, 2));
        test.assertTrue(player.drop(false), "selected-item toss failed");
        assertOnlyToss(test, player, Items.APPLE, 60, true);
        test.assertTrue(inventory.getSelected().getCount() == 1, "single toss removed the wrong count");

        var menu = player.inventoryMenu;
        int selectedSlot = menu.findSlot(inventory, inventory.selected).orElseThrow();
        menu.clicked(selectedSlot, 0, ClickType.THROW, player);
        assertOnlyToss(test, player, Items.APPLE, 60, true);
        menu.setCarried(new ItemStack(Items.APPLE));
        menu.clicked(-999, 0, ClickType.PICKUP, player);
        assertOnlyToss(test, player, Items.APPLE, 60, true);

        // A raw three-argument drop is not a patched toss event, even if it records the thrower.
        assertToss(test, player, player.drop(new ItemStack(Items.APPLE), false, true), 40, true);
        assertToss(test, player, player.drop(new ItemStack(Items.APPLE), true, false), 40, false);

        // The held magnet is removed before evaluating the owner, just like the patched selected drop.
        inventory.setItem(Inventory.SLOT_OFFHAND, ItemStack.EMPTY);
        inventory.setItem(inventory.selected, offhand);
        test.assertTrue(player.drop(true), "selected magnet toss failed");
        assertOnlyToss(test, player, magnet, 40, true);
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void tableAndEquipmentRelocateOnActualPlayerKill(GameTestHelper test) {
        var player = player(test);
        equip(player, false, false);
        kill(test, pig(test, true), test.getLevel().damageSources().playerAttack(player));
        assertLoot(test, player, 0, 4);
        test.assertTrue(count(player, Items.GOLD_INGOT) == 0 && drops(test, Items.GOLD_INGOT).size() == 1,
                "unmarked main hand must not relocate equipment");
        drops(test, Items.GOLD_INGOT).getFirst().discard();
        drops(test, Items.EMERALD).getFirst().discard();

        equip(player, true, false);
        kill(test, pig(test, true), test.getLevel().damageSources().playerAttack(player));
        assertLoot(test, player, 4, 0);
        test.assertTrue(count(player, Items.GOLD_INGOT) == 1 && drops(test, Items.GOLD_INGOT).isEmpty(),
                "guaranteed equipment must be relocated too");

        // Real spawnAtLocation outside death must still spawn when a marked player is present.
        var ordinary = Objects.requireNonNull(pig(test, false).spawnAtLocation(new ItemStack(Items.EMERALD)));
        test.assertTrue(drops(test, Items.EMERALD).equals(List.of(ordinary)) && count(player, Items.EMERALD) == 4,
                "an ordinary entity item spawn was mistaken for a death drop");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void indirectKillConservesPartialAndFullRemainders(GameTestHelper test) {
        var player = player(test);
        var inventory = player.getInventory();
        equip(player, true, false);
        for (int i = 1; i < Inventory.INVENTORY_SIZE; i++) inventory.setItem(i, new ItemStack(Items.DIRT, 64));
        inventory.setItem(1, new ItemStack(Items.EMERALD, 63));
        var arrow = Objects.requireNonNull(EntityType.ARROW.create(test.getLevel()));
        arrow.setOwner(player);
        var damage = test.getLevel().damageSources().arrow(arrow, arrow.getOwner());

        kill(test, pig(test, false), damage);
        assertLoot(test, player, 64, 3);
        var residual = drops(test, Items.EMERALD).getFirst();
        test.assertTrue(saved(residual).getShort("PickupDelay") == 10,
                "the remaining stack must keep its original death-drop entity metadata");
        residual.discard();

        kill(test, pig(test, false), damage);
        assertLoot(test, player, 64, 4);
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void offhandEnvironmentalAndDisabledLootFollowVanilla(GameTestHelper test) {
        var player = player(test);
        var level = test.getLevel();
        equip(player, false, true);
        kill(test, pig(test, false), level.damageSources().playerAttack(player));
        assertLoot(test, player, 0, 4);
        drops(test, Items.EMERALD).getFirst().discard();

        equip(player, true, false);
        var environmentalVictim = pig(test, false);
        test.assertTrue(environmentalVictim.hurt(level.damageSources().playerAttack(player), 1), "player hit failed");
        kill(test, environmentalVictim, level.damageSources().fellOutOfWorld());
        assertLoot(test, player, 0, 4);
        drops(test, Items.EMERALD).getFirst().discard();

        var rule = level.getGameRules().getRule(GameRules.RULE_DOMOBLOOT);
        boolean previous = rule.get();
        rule.set(false, level.getServer());
        try {
            kill(test, pig(test, false), level.damageSources().playerAttack(player));
            assertLoot(test, player, 0, 0);
        } finally {
            rule.set(previous, level.getServer());
        }
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void fabricVetoDoesNotDispenseDeathLoot(GameTestHelper test) {
        var player = player(test);
        equip(player, true, false);
        var pig = pig(test, true);
        var damage = test.getLevel().damageSources().playerAttack(player);
        vetoedVictim = pig;
        try {
            pig.hurt(damage, 100);
            test.assertTrue(pig.isAlive(), "Fabric death veto did not preserve the victim");
            assertLoot(test, player, 0, 0);
            test.assertTrue(drops(test, Items.GOLD_INGOT).isEmpty() && count(player, Items.GOLD_INGOT) == 0,
                    "vetoed death dispensed equipped items");
        } finally {
            vetoedVictim = null;
        }
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void playerDeathInventoryUsesTheDeathScopeNotToss(GameTestHelper test) {
        var killer = player(test);
        var victim = player(test);
        equip(killer, true, false);
        for (int i = 1; i < Inventory.INVENTORY_SIZE; i++) killer.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        killer.getInventory().setItem(1, new ItemStack(Items.EMERALD, 63));
        var activeMagnet = new ItemStack(magnet);
        activeMagnet.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        victim.getInventory().setItem(Inventory.SLOT_OFFHAND, activeMagnet);
        victim.getInventory().setItem(0, new ItemStack(Items.EMERALD, 4));

        var level = test.getLevel();
        var rule = level.getGameRules().getRule(GameRules.RULE_KEEPINVENTORY);
        boolean previous = rule.get();
        rule.set(false, level.getServer());
        try {
            // Enter real ServerPlayer death dispatch directly rather than altering the test server's PvP settings.
            victim.setHealth(0);
            victim.die(level.damageSources().playerAttack(killer));
            assertLoot(test, killer, 64, 3);
            assertOnlyToss(test, victim, Items.EMERALD, 40, false);
            assertOnlyToss(test, victim, magnet, 40, false);
        } finally {
            rule.set(previous, level.getServer());
        }
        test.succeed();
    }

    private static ServerPlayer player(GameTestHelper test) {
        var player = GameTestPlayers.makeMockSurvivalServerPlayer(test);
        var pos = test.absolutePos(POS);
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        return player;
    }

    private static Pig pig(GameTestHelper test, boolean withEquipment) {
        var pig = test.spawn(EntityType.PIG, POS);
        var nbt = new CompoundTag();
        pig.addAdditionalSaveData(nbt);
        nbt.putString("DeathLootTable", PROBE_ID.toString());
        pig.readAdditionalSaveData(nbt);
        if (withEquipment) {
            pig.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.GOLD_INGOT));
            pig.setGuaranteedDrop(EquipmentSlot.MAINHAND);
        }
        return pig;
    }

    private static void kill(GameTestHelper test, Pig pig, DamageSource source) {
        test.assertTrue(pig.hurt(source, 100) && pig.isDeadOrDying(), "real damage did not kill the entity");
    }

    private static void equip(ServerPlayer player, boolean mainHand, boolean offhand) {
        var inventory = player.getInventory();
        var tool = new ItemStack(Items.IRON_SWORD);
        if (mainHand || offhand) tool.set(GTDataComponents.RELOCATE_MOB_DROPS.get(), Unit.INSTANCE);
        inventory.setItem(inventory.selected, offhand ? ItemStack.EMPTY : tool);
        inventory.setItem(Inventory.SLOT_OFFHAND, offhand ? tool : ItemStack.EMPTY);
    }

    private static int count(ServerPlayer player, Item item) {
        return player.getInventory().countItem(item);
    }

    private static List<ItemEntity> drops(GameTestHelper test, Item item) {
        return test.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(test.absolutePos(POS)).inflate(2),
                drop -> drop.getItem().is(item));
    }

    private static void assertLoot(GameTestHelper test, ServerPlayer player, int inInventory, int inWorld) {
        var spawned = drops(test, Items.EMERALD);
        test.assertTrue(count(player, Items.EMERALD) == inInventory && (inWorld == 0 ? spawned.isEmpty() :
                spawned.size() == 1 && spawned.getFirst().getItem().getCount() == inWorld),
                "expected " + inInventory + " inventory emeralds and " + inWorld + " in one world drop");
    }

    private static CompoundTag saved(ItemEntity item) {
        var nbt = new CompoundTag();
        item.addAdditionalSaveData(nbt);
        return nbt;
    }

    private static void assertOnlyToss(GameTestHelper test, ServerPlayer player, Item item, int delay, boolean named) {
        var spawned = drops(test, item);
        test.assertTrue(spawned.size() == 1, "expected one actual tossed item, got " + spawned.size());
        assertToss(test, player, spawned.getFirst(), delay, named);
    }

    private static void assertToss(GameTestHelper test, ServerPlayer player, ItemEntity item, int delay, boolean named) {
        test.assertTrue(item != null && test.getLevel().getEntity(item.getUUID()) == item, "expected a real toss entity");
        var nbt = saved(item);
        test.assertTrue(nbt.getShort("PickupDelay") == delay,
                "expected pickup delay " + delay + ", got " + nbt.getShort("PickupDelay"));
        test.assertTrue(!nbt.contains("Owner") && (named ?
                nbt.hasUUID("Thrower") && nbt.getUUID("Thrower").equals(player.getUUID()) : !nbt.contains("Thrower")),
                "toss must not change vanilla thrower/owner fields");
        item.discard();
    }

    /** A GameTest-only item to exercise the missing native inventory behavior binding. */
    private static final class MagnetProbe extends Item implements InventoryMagnet {

        private MagnetProbe() {
            super(new Item.Properties().stacksTo(1));
        }

        @Override
        public boolean isMagnetActive(ItemStack stack) {
            return stack.getOrDefault(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
        }
    }
}
