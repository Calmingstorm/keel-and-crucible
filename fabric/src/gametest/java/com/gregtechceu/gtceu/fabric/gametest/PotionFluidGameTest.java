package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.common.fluid.potion.PotionBottleTransfer;
import com.gregtechceu.gtceu.common.fluid.potion.PotionFluid;

import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariantAttributes;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleVariantStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.material.Fluids;

import java.util.List;
import java.util.Optional;

public final class PotionFluidGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void holdersAndStates(GameTestHelper helper) {
        var source = PotionFluid.SOURCE.get();
        var flowing = PotionFluid.FLOWING.get();
        var fluids = BuiltInRegistries.FLUID;
        helper.assertTrue(source != flowing && source.isSame(flowing) && flowing.isSame(source), "Not a paired family");
        helper.assertTrue(!source.isSame(Fluids.WATER) && !source.isSame(Fluids.LAVA), "Vanilla fluid alias");
        helper.assertTrue(source.getFlowing() == flowing && flowing.getSource() == source, "Broken family links");
        helper.assertTrue(fluids.getHolderOrThrow(PotionFluid.SOURCE.key()) == PotionFluid.SOURCE.holder()
                && source.builtInRegistryHolder() == PotionFluid.SOURCE.holder()
                && fluids.getHolderOrThrow(PotionFluid.FLOWING.key()) == PotionFluid.FLOWING.holder()
                && flowing.builtInRegistryHolder() == PotionFluid.FLOWING.holder(), "Not actual fluid registry holders");
        helper.assertTrue(fluids.getId(source) < fluids.getId(flowing), "Wrong native fluid order");
        helper.assertTrue(fluids.getTag(PotionFluid.TAG).orElseThrow().stream().toList()
                .equals(List.of(PotionFluid.FLOWING.holder(), PotionFluid.SOURCE.holder())), "Wrong bound potion tag");
        helper.assertTrue(source.defaultFluidState().isSource() && !flowing.defaultFluidState().isSource(),
                "Wrong source/flowing states");
        helper.assertTrue(source.defaultFluidState().getAmount() == 7 && flowing.defaultFluidState().getAmount() == 7
                && flowing.getFlowing(4, false).getAmount() == 4, "Wrong native fluid levels");
        helper.assertTrue(source.getBucket() == Items.AIR && flowing.getBucket() == Items.AIR
                && source.defaultFluidState().createLegacyBlock().isAir()
                && flowing.defaultFluidState().createLegacyBlock().isAir(), "Potion fluid is not placeable");
        helper.assertTrue(!BuiltInRegistries.BLOCK.containsKey(ResourceLocation.parse("gtceu:potion"))
                && !BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse("gtceu:potion_bucket")), "Synthetic fluid companions");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void variantAndBottleTransfer(GameTestHelper helper) {
        var potion = new PotionContents(Optional.of(Potions.SWIFTNESS), Optional.of(0xaabbcc),
                List.of(new MobEffectInstance(MobEffects.NIGHT_VISION, 300, 1)));
        var variant = PotionFluid.of(potion);
        helper.assertTrue(!variant.equals(PotionFluid.of(Potions.SWIFTNESS)), "Variant discarded custom components");
        var ops = helper.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var encoded = FluidVariant.CODEC.encodeStart(ops, variant).getOrThrow();
        var decoded = FluidVariant.CODEC.parse(ops, encoded).getOrThrow();
        helper.assertTrue(variant.equals(decoded) && decoded.getFluid() == PotionFluid.SOURCE.get(), "Fluid codec lost identity/components");
        var name = FluidVariantAttributes.getName(variant).getContents();
        helper.assertTrue(name instanceof TranslatableContents t && t.getKey().equals("fluid.gtceu.potion.effect.swiftness"),
                "Missing potion-specific attribute name");

        var original = new ItemStack(Items.POTION);
        original.set(DataComponents.POTION_CONTENTS, potion);
        original.set(DataComponents.CUSTOM_NAME, Component.literal("Test bottle"));
        var slot = new SingleVariantStorage<ItemVariant>() {
            @Override
            protected ItemVariant getBlankVariant() { return ItemVariant.blank(); }
            @Override
            protected long getCapacity(ItemVariant ignored) { return 1; }
        };
        slot.variant = ItemVariant.of(original);
        slot.amount = 1;
        var context = ContainerItemContext.ofSingleSlot(slot);
        var amount = PotionBottleTransfer.BOTTLE_AMOUNT;
        helper.assertTrue(amount == FluidConstants.BUCKET / 4, "Not the native quarter-bucket bottle amount");
        var filled = FluidStorage.ITEM.find(original, context);
        helper.assertTrue(filled != null, "Filled bottle not discoverable");
        try (var tx = Transaction.openOuter()) {
            helper.assertTrue(filled.extract(PotionFluid.of(Potions.HEALING), amount, tx) == 0
                    && filled.extract(variant, amount - 1, tx) == 0, "Accepted wrong fluid or partial bottle");
            helper.assertTrue(filled.extract(variant, amount, tx) == amount, "Potion extraction failed");
            helper.assertTrue(slot.variant.isOf(Items.GLASS_BOTTLE), "Extraction did not swap bottle");
        }
        helper.assertTrue(slot.variant.matches(original), "Aborted extraction lost item contents");
        try (var tx = Transaction.openOuter()) {
            helper.assertTrue(filled.extract(variant, amount, tx) == amount, "Commit extraction failed");
            tx.commit();
        }
        helper.assertTrue(slot.variant.isOf(Items.GLASS_BOTTLE), "Committed extraction did not keep empty bottle");
        var empty = FluidStorage.ITEM.find(slot.variant.toStack(), context);
        helper.assertTrue(empty != null, "Empty bottle not discoverable");
        try (var tx = Transaction.openOuter()) {
            helper.assertTrue(empty.insert(FluidVariant.of(Fluids.LAVA), amount, tx) == 0
                    && empty.insert(variant, amount - 1, tx) == 0, "Accepted untagged fluid or partial fill");
            helper.assertTrue(empty.insert(variant, amount, tx) == amount, "Potion refill failed");
            tx.commit();
        }
        helper.assertTrue(slot.variant.matches(original), "Refill lost custom potion data");
        helper.succeed();
    }
}
