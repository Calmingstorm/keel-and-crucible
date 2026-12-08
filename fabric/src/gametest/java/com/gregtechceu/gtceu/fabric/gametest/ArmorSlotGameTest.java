package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.common.data.GTDamageTypes;
import com.gregtechceu.gtceu.common.item.armor.GTArmorMaterials;
import com.gregtechceu.gtceu.fabric.item.ArmorSlotItem;
import com.gregtechceu.gtceu.fabric.item.ConsumptionHazardItem;

import net.fabricmc.api.ModInitializer;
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
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;

import java.util.Set;

/** Exercises slot and consumption dispatch without assuming native armor or medical conditions are projected. */
public final class ArmorSlotGameTest implements ModInitializer, FabricGameTest {

    private static ArmorItem probe;
    private static Item consumable;

    @Override
    public void onInitialize() {
        probe = Registry.register(BuiltInRegistries.ITEM,
                ResourceLocation.fromNamespaceAndPath("gtceu_fabric_gametest", "f13_armor_slot_probe"), new Probe());
        consumable = Registry.register(BuiltInRegistries.ITEM,
                ResourceLocation.fromNamespaceAndPath("gtceu_fabric_gametest", "f13_consumption_probe"),
                new ConsumptionProbe());
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void ticksStandingAndRidingArmorSlotsOnly(GameTestHelper test) {
        var standing = test.spawnWithNoFreeWill(EntityType.PIG, 1, 2, 1);
        var rider = test.spawnWithNoFreeWill(EntityType.PIG, 3, 2, 1);
        var vehicle = test.spawnWithNoFreeWill(EntityType.PIG, 3, 2, 1);
        test.assertTrue(rider.startRiding(vehicle, true), "Could not mount the fixture rider");

        var standingArmor = new ItemStack(probe);
        var riderArmor = new ItemStack(probe);
        var offhand = new ItemStack(probe);
        standing.setItemSlot(EquipmentSlot.CHEST, standingArmor);
        standing.setItemSlot(EquipmentSlot.OFFHAND, offhand);
        rider.setItemSlot(EquipmentSlot.CHEST, riderArmor);
        int startStanding = standing.tickCount;
        int startRider = rider.tickCount;

        test.runAfterDelay(5, () -> {
            test.assertTrue(rider.isPassenger(), "Fixture rider did not stay mounted");
            assertTicked(test, standing, standingArmor, startStanding);
            assertTicked(test, rider, riderArmor, startRider);
            test.assertTrue(data(offhand).isEmpty(), "The same item type in offhand must not tick as armor");

            int beforeUnequip = data(standingArmor).getInt("ticks");
            standing.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            standing.setItemSlot(EquipmentSlot.MAINHAND, standingArmor);
            test.runAfterDelay(3, () -> {
                test.assertTrue(data(standingArmor).getInt("ticks") == beforeUnequip,
                        "Unequipped probe kept receiving armor ticks");
                test.succeed();
            });
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void dispatchesBeforeVanillaArmorWear(GameTestHelper test) {
        var wearer = test.makeMockPlayer(GameType.SURVIVAL);
        wearer.setPos(test.absolutePos(new BlockPos(1, 2, 1)).getCenter());
        var equipped = new ItemStack(probe);
        var ordinaryBoots = new ItemStack(Items.IRON_BOOTS);
        var inventory = new ItemStack(probe);
        wearer.setItemSlot(EquipmentSlot.CHEST, equipped);
        wearer.setItemSlot(EquipmentSlot.FEET, ordinaryBoots);
        wearer.getInventory().setItem(1, inventory);

        var electric = test.getLevel().damageSources().source(GTDamageTypes.ELECTRIC);
        test.assertTrue(!electric.is(DamageTypeTags.BYPASSES_ARMOR), "Registered electric damage bypasses armor");
        test.assertTrue(wearer.hurt(electric, 12), "Electric hit rejected");
        var observation = data(equipped);
        test.assertTrue(observation.getInt("damageCalls") == 1 && observation.getInt("amount") == 3,
                "Armor hook must receive one floor(max(1, damage/4)) notification: " + observation);
        test.assertTrue(observation.getInt("priorWear") == 0 && observation.getInt("wearer") == wearer.getId()
                && observation.getString("slot").equals(EquipmentSlot.CHEST.getName()),
                "Armor hook must see the equipped stack and slot before wear: " + observation);
        test.assertTrue(equipped.getDamageValue() == 3 && ordinaryBoots.getDamageValue() == 3,
                "Armor hook must preserve exactly one vanilla durability charge");
        test.assertTrue(data(inventory).isEmpty(), "Unequipped probe received an armor hook");

        var lightlyHit = test.makeMockPlayer(GameType.SURVIVAL);
        lightlyHit.setPos(wearer.position());
        var lightlyHitArmor = new ItemStack(probe);
        lightlyHit.setItemSlot(EquipmentSlot.CHEST, lightlyHitArmor);
        test.assertTrue(lightlyHit.hurt(electric, 2), "Small electric hit rejected");
        test.assertTrue(data(lightlyHitArmor).getInt("damageCalls") == 1
                && data(lightlyHitArmor).getInt("amount") == 1 && lightlyHitArmor.getDamageValue() == 1,
                "Non-bypassing hits below four damage must still notify and wear armor by one");

        var unprotected = test.makeMockPlayer(GameType.SURVIVAL);
        unprotected.setPos(wearer.position());
        var heatArmor = new ItemStack(probe);
        unprotected.setItemSlot(EquipmentSlot.CHEST, heatArmor);
        var heat = test.getLevel().damageSources().source(GTDamageTypes.HEAT);
        test.assertTrue(heat.is(DamageTypeTags.BYPASSES_ARMOR), "Registered heat damage lost its bypass tag");
        test.assertTrue(unprotected.hurt(heat, 2) && unprotected.getHealth() < unprotected.getMaxHealth(),
                "Bypass hit did not reach health damage");
        test.assertTrue(data(heatArmor).isEmpty() && heatArmor.getDamageValue() == 0,
                "Bypass hit must neither notify nor wear armor");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void dispatchesOnlyCompletedNonFoodConsumption(GameTestHelper test) {
        var player = GameTestPlayers.makeMockSurvivalServerPlayer(test);
        player.setPos(test.absolutePos(new BlockPos(1, 2, 1)).getCenter());
        var canceled = new ItemStack(consumable);
        player.setItemInHand(InteractionHand.MAIN_HAND, canceled);
        player.startUsingItem(InteractionHand.MAIN_HAND);
        player.releaseUsingItem();
        player.tick();
        test.assertTrue(!canceled.isEmpty() && player.getTags().isEmpty(), "Interrupted use fired the finish hook");

        var food = new ItemStack(consumable);
        food.set(DataComponents.FOOD, new FoodProperties.Builder().nutrition(1).saturationModifier(0).build());
        player.setItemInHand(InteractionHand.MAIN_HAND, food);
        player.startUsingItem(InteractionHand.MAIN_HAND);
        player.tick();
        test.assertTrue(food.isEmpty() && player.getMainHandItem().is(Items.GLASS_BOTTLE)
                && player.getTags().isEmpty(), "Food finish should return its result but skip the hazard hook");

        var nonFood = new ItemStack(consumable);
        CustomData.update(DataComponents.CUSTOM_DATA, nonFood, tag -> tag.putInt("marker", 19));
        player.setItemInHand(InteractionHand.MAIN_HAND, nonFood);
        player.startUsingItem(InteractionHand.MAIN_HAND);
        player.tick();
        player.tick();
        test.assertTrue(nonFood.isEmpty() && player.getMainHandItem().is(Items.GLASS_BOTTLE),
                "Successful finish must preserve the replacement stack");
        test.assertTrue(player.getTags().equals(Set.of("f13_consumed_1_19_true")),
                "Expected a single post-finish callback with the original count and data: " + player.getTags());

        var mob = test.spawnWithNoFreeWill(EntityType.PIG, 3, 2, 1);
        var mobStack = new ItemStack(consumable);
        mob.setItemInHand(InteractionHand.MAIN_HAND, mobStack);
        mob.startUsingItem(InteractionHand.MAIN_HAND);
        test.succeedWhen(() -> test.assertTrue(mobStack.isEmpty() && mob.getMainHandItem().is(Items.GLASS_BOTTLE)
                && mob.getTags().isEmpty(), "A non-player must finish use normally without the player hazard hook"));
    }

    private static void assertTicked(GameTestHelper test, LivingEntity wearer, ItemStack stack, int initialTick) {
        var observation = data(stack);
        int elapsed = wearer.tickCount - initialTick;
        test.assertTrue(elapsed > 0 && observation.getInt("ticks") == elapsed
                && observation.getInt("lastTick") == wearer.tickCount && observation.getInt("clientTicks") == 0
                && observation.getInt("wearer") == wearer.getId()
                && observation.getString("slot").equals(EquipmentSlot.CHEST.getName()),
                "Expected exactly one server notification per tick for " + wearer + ": " + observation);
    }

    private static CompoundTag data(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    private static final class Probe extends ArmorItem implements ArmorSlotItem {

        private Probe() {
            super(GTArmorMaterials.JETPACK.holder(), Type.CHESTPLATE, new Properties().durability(100));
        }

        @Override
        public void tickArmorSlot(ItemStack stack, LivingEntity wearer, EquipmentSlot slot) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
                tag.putInt("ticks", tag.getInt("ticks") + 1);
                tag.putInt("lastTick", wearer.tickCount);
                tag.putInt("wearer", wearer.getId());
                tag.putString("slot", slot.getName());
            });
        }

        @Override
        public void tickLocalArmorSlot(ItemStack stack, Player wearer, EquipmentSlot slot) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack,
                    tag -> tag.putInt("clientTicks", tag.getInt("clientTicks") + 1));
        }

        @Override
        public void onArmorSlotDamage(ItemStack stack, LivingEntity wearer, EquipmentSlot slot, int amount) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
                tag.putInt("damageCalls", tag.getInt("damageCalls") + 1);
                tag.putInt("amount", amount);
                tag.putInt("priorWear", stack.getDamageValue());
                tag.putInt("wearer", wearer.getId());
                tag.putString("slot", slot.getName());
            });
        }
    }

    private static final class ConsumptionProbe extends Item implements ConsumptionHazardItem {

        private ConsumptionProbe() {
            super(new Properties().stacksTo(1));
        }

        @Override
        public int getUseDuration(ItemStack stack, LivingEntity user) {
            return 1;
        }

        @Override
        public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
            stack.shrink(1);
            return new ItemStack(Items.GLASS_BOTTLE);
        }

        @Override
        public void onHazardConsumed(ItemStack originalStack, ServerPlayer player) {
            String observation = "f13_consumed_" + originalStack.getCount() + "_" + data(originalStack).getInt("marker")
                    + "_" + player.getUseItem().isEmpty();
            if (!player.addTag(observation)) player.addTag("duplicate_consumption");
        }
    }
}
