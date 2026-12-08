package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.fabric.item.GTToolDamage;
import com.gregtechceu.gtceu.fabric.item.ShieldDisableItem;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.Unbreakable;
import net.minecraft.world.level.GameType;

import com.mojang.authlib.GameProfile;

import java.util.UUID;

/** The Fabric registry has no material tool implementation yet; these are test-only items. */
public final class ToolCombatGameTest implements ModInitializer, FabricGameTest {

    private static Item tool;
    private static Item otherShield;

    @Override
    public void onInitialize() {
        tool = register("f13_tool_combat_probe", new CombatProbe());
        otherShield = register("f13_shield_cooldown_probe", new ShieldItem(new Item.Properties().durability(32)));
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void shieldDisableDispatchesOnlyOnBlockedMelee(GameTestHelper test) {
        var attacker = test.makeMockPlayer(GameType.SURVIVAL);
        var pos = test.absolutePos(new BlockPos(1, 2, 1)).getCenter();
        attacker.setPos(pos.add(0.0, 0.0, 2.0));
        var weapon = new ItemStack(tool);
        attacker.setItemSlot(EquipmentSlot.MAINHAND, weapon);
        var melee = test.getLevel().damageSources().playerAttack(attacker);

        var ordinary = blockingPlayer(test, new ItemStack(Items.SHIELD));
        ordinary.hurt(melee, 5.0F);
        test.assertTrue(ordinary.isBlocking() && !ordinary.getCooldowns().isOnCooldown(Items.SHIELD),
                "A tool that denies shield disable must leave the shield active");
        test.assertTrue(calls(weapon) == 1, "Blocked damage did not dispatch the item contract exactly once");

        CustomData.update(DataComponents.CUSTOM_DATA, weapon, tag -> tag.putBoolean("enable", true));
        var custom = blockingPlayer(test, new ItemStack(otherShield));
        float health = custom.getHealth();
        custom.hurt(melee, 5.0F);
        test.assertTrue(!custom.isUsingItem() && custom.getHealth() == health,
                "The hit should be blocked before it stops shield use");
        test.assertTrue(custom.getCooldowns().isOnCooldown(otherShield) &&
                !custom.getCooldowns().isOnCooldown(Items.SHIELD), "Only the active blocking item should cool down");
        test.assertTrue(calls(weapon) == 2, "Enabled shield disable did not dispatch exactly once");

        var arrow = test.spawn(EntityType.ARROW, 1, 2, 1);
        arrow.setPos(pos.add(0.0, 0.0, 2.0));
        arrow.setOwner(attacker);
        var projectile = blockingPlayer(test, new ItemStack(Items.SHIELD));
        projectile.hurt(test.getLevel().damageSources().arrow(arrow, attacker), 5.0F);
        test.assertTrue(projectile.isBlocking() && projectile.getHealth() == health && calls(weapon) == 2,
                "A blocked projectile must not dispatch to the owner's held tool");

        var backHit = blockingPlayer(test, new ItemStack(Items.SHIELD));
        attacker.setPos(pos.add(0.0, 0.0, -2.0));
        backHit.hurt(melee, 5.0F);
        test.assertTrue(backHit.getHealth() < health && calls(weapon) == 2 &&
                !backHit.getCooldowns().isOnCooldown(Items.SHIELD), "An unblocked hit called the shield hook");

        attacker.setPos(pos.add(0.0, 0.0, 2.0));
        attacker.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        attacker.setItemSlot(EquipmentSlot.OFFHAND, weapon);
        var sword = blockingPlayer(test, new ItemStack(Items.SHIELD));
        sword.hurt(melee, 5.0F);
        test.assertTrue(sword.isBlocking() && calls(weapon) == 2, "Offhand tool or vanilla sword disabled a shield");

        attacker.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        var axe = blockingPlayer(test, new ItemStack(Items.SHIELD));
        axe.hurt(melee, 5.0F);
        test.assertTrue(!axe.isUsingItem() && axe.getCooldowns().isOnCooldown(Items.SHIELD),
                "Vanilla axe shield disable no longer works");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void gtWearBreaksPastStackLimitNotAtIt(GameTestHelper test) {
        var stack = new ItemStack(tool);
        stack.set(DataComponents.MAX_DAMAGE, 3);
        var player = new BreakProbePlayer(test);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);

        GTToolDamage.damage(stack, player, 2);
        test.assertTrue(stack.getDamageValue() == 2, "Requested wear was not applied exactly once");
        GTToolDamage.damage(stack, player, 1);
        test.assertTrue(!stack.isEmpty() && stack.getDamageValue() == 3 &&
                player.statAwards == 0 && player.breakNotifications == 0, "The tool broke when wear merely reached max");
        GTToolDamage.damage(stack, player, 1);
        test.assertTrue(player.getMainHandItem().isEmpty(), "GT tool was not consumed after passing its maximum");
        test.assertTrue(player.statAwards == 1, "Expected one ITEM_BROKEN award for the GT tool");
        test.assertTrue(player.breakNotifications == 1 && player.sawToolBeforeShrink,
                "Expected one main-hand break notification before the GT stack was consumed");

        var vanilla = new ItemStack(Items.IRON_PICKAXE);
        vanilla.setDamageValue(vanilla.getMaxDamage() - 1);
        vanilla.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        test.assertTrue(vanilla.isEmpty(), "An ordinary tool should still break when wear reaches max");

        var detached = new ItemStack(tool);
        GTToolDamage.damage(detached, null, detached.getMaxDamage());
        test.assertTrue(!detached.isEmpty() && detached.getDamageValue() == detached.getMaxDamage(),
                "Null wearer did not apply native non-enchanted wear");
        GTToolDamage.damage(detached, null, 1);
        test.assertTrue(detached.isEmpty(), "Null wearer break should consume the item");
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void gtWearRespectsCreativeUnbreakableAndNonpositiveInputs(GameTestHelper test) {
        var stack = new ItemStack(tool);
        stack.setDamageValue(2);
        var creative = GameTestPlayers.makeMockSurvivalServerPlayer(test);
        creative.setGameMode(GameType.CREATIVE);
        test.assertTrue(creative.hasInfiniteMaterials(), "Fixture player is not creative");
        GTToolDamage.damage(stack, creative, 2);
        test.assertTrue(stack.getDamageValue() == 2, "Creative use wore the tool");

        GTToolDamage.damage(stack, null, 0);
        GTToolDamage.damage(stack, null, -1);
        test.assertTrue(stack.getDamageValue() == 2, "Nonpositive wear changed the tool");

        stack.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
        GTToolDamage.damage(stack, null, 100);
        test.assertTrue(!stack.isEmpty() && stack.getDamageValue() == 2, "Unbreakable tool was worn or consumed");

        var enchanted = new ItemStack(tool);
        var wearReducer = ResourceKey.create(Registries.ENCHANTMENT, id("f13_durability_probe"));
        enchanted.enchant(test.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolderOrThrow(wearReducer), 1);
        var noUser = enchanted.copy();
        GTToolDamage.damage(enchanted, test.spawnWithNoFreeWill(EntityType.PIG, 1, 2, 1), 3);
        test.assertTrue(enchanted.getDamageValue() == 2,
                "Server-side non-player wear should apply the enchantment effect exactly once");
        GTToolDamage.damage(enchanted, test.spawnWithNoFreeWill(EntityType.PIG, 1, 2, 1), 1);
        test.assertTrue(enchanted.getDamageValue() == 2, "An enchantment reducing wear to zero should not wear the tool");
        GTToolDamage.damage(noUser, null, 3);
        test.assertTrue(noUser.getDamageValue() == 3, "A stack without a user should not run durability enchantments");
        test.succeed();
    }

    private static Player blockingPlayer(GameTestHelper test, ItemStack shield) {
        var defender = test.makeMockPlayer(GameType.SURVIVAL);
        defender.setNoGravity(true);
        defender.setPos(test.absolutePos(new BlockPos(1, 2, 1)).getCenter());
        defender.setYRot(0.0F);
        defender.setXRot(0.0F);
        defender.setItemInHand(InteractionHand.OFF_HAND, shield);
        defender.startUsingItem(InteractionHand.OFF_HAND);
        for (int i = 0; i < 6; i++) defender.tick();
        defender.setYHeadRot(0.0F);
        test.assertTrue(defender.isBlocking() && defender.getUseItem() == shield, "Fixture is not actively blocking");
        return defender;
    }

    private static Item register(String path, Item item) {
        return Registry.register(BuiltInRegistries.ITEM, id(path), item);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("gtceu_fabric_gametest", path);
    }

    private static int calls(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt("calls");
    }

    /** Observe side effects directly; the dedicated GameTest server does not persist player stats. */
    private static final class BreakProbePlayer extends ServerPlayer {

        private int statAwards;
        private int breakNotifications;
        private boolean sawToolBeforeShrink;

        private BreakProbePlayer(GameTestHelper test) {
            this(test, CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "f13-tool-test"), false));
        }

        private BreakProbePlayer(GameTestHelper test, CommonListenerCookie cookie) {
            super(test.getLevel().getServer(), test.getLevel(), cookie.gameProfile(), cookie.clientInformation());
            connection = new ServerGamePacketListenerImpl(test.getLevel().getServer(),
                    new Connection(PacketFlow.SERVERBOUND), this, cookie) {

                @Override
                public void send(Packet<?> packet, PacketSendListener listener) {}
            };
            setGameMode(GameType.SURVIVAL);
            setPos(test.absolutePos(new BlockPos(1, 2, 1)).getCenter());
        }

        @Override
        public void awardStat(Stat<?> stat, int amount) {
            if (stat.equals(Stats.ITEM_BROKEN.get(tool))) statAwards += amount;
            super.awardStat(stat, amount);
        }

        @Override
        public void onEquippedItemBroken(Item item, EquipmentSlot slot) {
            if (item == tool && slot == EquipmentSlot.MAINHAND) {
                breakNotifications++;
                sawToolBeforeShrink = getMainHandItem().is(tool);
            }
            super.onEquippedItemBroken(item, slot);
        }
    }

    private static final class CombatProbe extends Item implements ShieldDisableItem {

        private CombatProbe() {
            super(new Properties().durability(8));
        }

        @Override
        public boolean canDisableShield(ItemStack weapon, ItemStack shield, Player defender, LivingEntity attacker) {
            if (weapon != attacker.getMainHandItem() || shield != defender.getOffhandItem() ||
                    shield != defender.getUseItem() || shield == weapon || !defender.isBlocking()) {
                throw new IllegalStateException("Shield hook did not receive the distinct live combat context");
            }
            CompoundTag data = weapon.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
            data.putInt("calls", data.getInt("calls") + 1);
            weapon.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
            return data.getBoolean("enable");
        }
    }
}
