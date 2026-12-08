package com.gregtechceu.gtceu.api.recipe.content;

import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;

public record Content(Object content, int chance, int maxChance) {

    public static <T> Codec<T> ingredientCodec(RecipeCapability<T> capability) {
        return capability.serializer.codec();
    }

    public static <T> Codec<Content> codec(RecipeCapability<T> capability) {
        return RecordCodecBuilder.create(instance -> instance.group(
                ingredientCodec(capability).fieldOf("content").forGetter(value -> capability.of(value.content)),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("chance", ChanceLogic.getMaxChancedValue())
                        .forGetter(Content::chance),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("maxChance", ChanceLogic.getMaxChancedValue())
                        .forGetter(Content::maxChance)
        ).apply(instance, Content::new));
    }

    public static <T> StreamCodec<RegistryFriendlyByteBuf, Content> streamCodec(RecipeCapability<T> capability) {
        return StreamCodec.of((buf, content) -> {
            if (content.chance < 0 || content.maxChance < 0) {
                throw new EncoderException("Recipe content chances cannot be negative");
            }
            capability.serializer.toNetwork(buf, capability.of(content.content));
            buf.writeVarInt(content.chance);
            buf.writeVarInt(content.maxChance);
        }, buf -> {
            T value = capability.serializer.fromNetwork(buf);
            int chance = buf.readVarInt();
            int maxChance = buf.readVarInt();
            if (chance < 0 || maxChance < 0) {
                throw new DecoderException("Recipe content chances cannot be negative");
            }
            return new Content(value, chance, maxChance);
        });
    }

    public Content copy(RecipeCapability<?> capability) {
        return new Content(capability.copyContent(content), chance, maxChance);
    }

    public Content copy(RecipeCapability<?> capability, ContentModifier modifier) {
        return chance < maxChance ? copy(capability) : copyChanced(capability, modifier);
    }

    public Content copyChanced(RecipeCapability<?> capability, ContentModifier modifier) {
        return modifier == ContentModifier.IDENTITY ? copy(capability) :
                new Content(capability.copyContent(content, modifier), chance, maxChance);
    }

    public boolean isChanced() {
        return chance > 0 && chance < maxChance;
    }
}
