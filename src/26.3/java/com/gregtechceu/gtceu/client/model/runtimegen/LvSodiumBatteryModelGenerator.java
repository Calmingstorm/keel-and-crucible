package com.gregtechceu.gtceu.client.model.runtimegen;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.common.item.LvSodiumBatteryItem;

import net.minecraft.client.data.models.model.ItemModelUtils;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.RangeSelectItemModel;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRangeSelectItemModelPropertyEvent;

import com.mojang.serialization.MapCodec;
import com.tterrag.registrate.providers.generators.RegistrateItemModelGenerator;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;

/** Maps main's eight charge predicates and authored model variants onto 26.3 range selection. */
@EventBusSubscriber(modid = GTCEu.MOD_ID, value = Dist.CLIENT)
public final class LvSodiumBatteryModelGenerator {

    private LvSodiumBatteryModelGenerator() {}

    public static void generate(RegistrateItemModelGenerator generator, LvSodiumBatteryItem item) {
        var entries = new ArrayList<RangeSelectItemModel.Entry>(8);
        for (int level = 0; level < 8; level++) {
            var model = ItemModelUtils.plainModel(GTCEu.id("item/lv_sodium_battery/" + level));
            entries.add(ItemModelUtils.override(model, level / 100.0F));
        }
        generator.itemModelOutput.accept(item, ItemModelUtils.rangeSelect(new ChargeLevel(),
                entries.getFirst().model(), entries));
    }

    @SubscribeEvent
    public static void registerProperty(RegisterRangeSelectItemModelPropertyEvent event) {
        event.register(GTCEu.id("battery"), ChargeLevel.MAP_CODEC);
    }

    private record ChargeLevel() implements RangeSelectItemModelProperty {

        private static final MapCodec<ChargeLevel> MAP_CODEC = MapCodec.unit(new ChargeLevel());

        @Override
        public float get(ItemStack stack, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
            long bucket = LvSodiumBatteryItem.getCharge(stack) * 7 / LvSodiumBatteryItem.CAPACITY;
            return bucket / 100.0F;
        }

        @Override
        public MapCodec<ChargeLevel> type() {
            return MAP_CODEC;
        }
    }
}
