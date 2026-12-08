package com.gregtechceu.gtceu.utils;

import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeSerializer;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;

import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipProvider;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;

import java.util.HashSet;
import java.util.function.Consumer;

/** Retains the research component's legacy type name without the scanner runtime. */
public final class ResearchManager {

    private ResearchManager() {}

    public record ResearchItem(String researchId, GTRecipeType recipeType) implements TooltipProvider {

        // spotless:off
        public static final Codec<ResearchItem> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("research_id").forGetter(ResearchItem::researchId),
                GTRecipeSerializer.GT_RECIPE_TYPE_CODEC.fieldOf("research_type").forGetter(ResearchItem::recipeType)
        ).apply(instance, ResearchItem::new));
        // spotless:on

        public static final StreamCodec<ByteBuf, ResearchItem> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, ResearchItem::researchId,
                GTRecipeSerializer.GT_RECIPE_TYPE_STREAM_CODEC, ResearchItem::recipeType,
                ResearchItem::new);

        @Override
        public void addToTooltip(Item.TooltipContext context, Consumer<Component> tooltipAdder,
                                 TooltipFlag tooltipFlag, DataComponentGetter components) {
            var recipes = recipeType.getDataStickEntry(researchId);
            if (recipes == null || recipes.isEmpty()) return;

            tooltipAdder.accept(Component.translatable("behavior.data_item.title", recipeType.getName()));
            var level = context.level();
            var displayContext = level == null ? ContextMap.EMPTY : SlotDisplayContext.fromLevel(level);
            var added = new HashSet<Item>();
            for (GTRecipe recipe : recipes) {
                var outputs = recipe.outputs.get(ItemRecipeCapability.CAP);
                if (outputs == null || outputs.isEmpty()) continue;

                var ingredient = ItemRecipeCapability.CAP.of(outputs.getFirst().content()).ingredient();
                var output = ingredient.display().resolveForFirstStack(displayContext);
                if (!output.isEmpty() && added.add(output.getItem())) {
                    tooltipAdder.accept(Component.translatable("behavior.data_item.data", output.getHoverName()));
                }
            }
        }
    }
}
