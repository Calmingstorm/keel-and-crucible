package com.gregtechceu.gtceu.client.model.runtimegen;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.item.MaterialBlockItem;
import com.gregtechceu.gtceu.api.item.TagPrefixItem;
import com.mojang.serialization.MapCodec;
import com.tterrag.registrate.providers.generators.RegistrateItemModelGenerator;
import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.data.models.model.ItemModelUtils;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import org.jspecify.annotations.Nullable;

/** Emits the item definition linking the material's icon-set model to its layer colors. */
@EventBusSubscriber(modid = GTCEu.MOD_ID, value = Dist.CLIENT)
public final class TagPrefixItemModelGenerator {

    private TagPrefixItemModelGenerator() {}

    public static void generate(RegistrateItemModelGenerator generator, TagPrefixItem item) {
        var iconSet = item.material.getMaterialIconSet();
        var type = item.tagPrefix.materialIconType();
        // Resolve the pinned inherited models at datagen, where no client resource manager is loaded.
        if (iconSet == MaterialIconSet.LIGNITE.value()) {
            if (type.startsWith("dust")) iconSet = MaterialIconSet.ROUGH.value();
            else if (!type.equals("gem")) iconSet = MaterialIconSet.DULL.value();
        } else if (iconSet == MaterialIconSet.METALLIC.value() && (type.equals("foil") || type.equals("wire_fine"))) {
            iconSet = MaterialIconSet.DULL.value();
        }
        var model = iconSet.id.withPath("item/material_sets/" + iconSet.name + "/" + type);
        generator.itemModelOutput.accept(item, ItemModelUtils.tintedModel(model, new MaterialTint(0), new MaterialTint(1)));
    }

    @SubscribeEvent
    public static void registerTintSource(RegisterColorHandlersEvent.ItemTintSources event) {
        event.register(GTCEu.id("material_tint"), MaterialTint.MAP_CODEC);
    }

    public record MaterialTint(int layer) implements ItemTintSource {

        public static final MapCodec<MaterialTint> MAP_CODEC = ExtraCodecs.NON_NEGATIVE_INT.fieldOf("layer")
                .xmap(MaterialTint::new, MaterialTint::layer);

        @Override
        public int calculate(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner) {
            return switch (stack.getItem()) {
                case TagPrefixItem item -> item.material.getLayerARGB(layer);
                case MaterialBlockItem item -> item.material.getLayerARGB(layer);
                default -> -1;
            };
        }

        @Override
        public MapCodec<MaterialTint> type() {
            return MAP_CODEC;
        }
    }
}
