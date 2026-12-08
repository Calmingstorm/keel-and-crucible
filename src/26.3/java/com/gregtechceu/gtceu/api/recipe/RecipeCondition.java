package com.gregtechceu.gtceu.api.recipe;

import com.gregtechceu.gtceu.api.recipe.condition.RecipeConditionType;
import com.gregtechceu.gtceu.api.registry.GTRegistries;

import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.Level;

import com.google.gson.JsonObject;
import com.mojang.datafixers.Products;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.function.Function;

public abstract class RecipeCondition<T extends RecipeCondition<T>> {

    public static final Codec<RecipeCondition<?>> CODEC = GTRegistries.RECIPE_CONDITIONS.byNameCodec()
            .dispatch(RecipeCondition::getType, RecipeConditionType::getCodec);
    public static final StreamCodec<RegistryFriendlyByteBuf, RecipeCondition<?>> STREAM_CODEC =
            ByteBufCodecs.fromCodecWithRegistries(CODEC);

    protected boolean isReverse;

    protected RecipeCondition(boolean isReverse) {
        this.isReverse = isReverse;
    }

    public static <T extends RecipeCondition<T>> Products.P1<RecordCodecBuilder.Mu<T>, Boolean> isReverse(
            RecordCodecBuilder.Instance<T> instance) {
        return instance.group(Codec.BOOL.optionalFieldOf("reverse", false).forGetter(RecipeCondition::isReverse));
    }

    public static <T extends RecipeCondition<T>> MapCodec<T> simpleCodec(Function<Boolean, T> factory) {
        return RecordCodecBuilder.mapCodec(instance -> isReverse(instance).apply(instance, factory));
    }

    public boolean isReverse() {
        return isReverse;
    }

    public RecipeCondition<T> setReverse(boolean reverse) {
        isReverse = reverse;
        return this;
    }

    public boolean isOr() {
        return false;
    }

    public final boolean check(Level level) {
        return testCondition(level) != isReverse;
    }

    protected abstract boolean testCondition(Level level);

    public abstract RecipeConditionType<T> getType();

    public abstract Component getTooltips();

    public abstract T createTemplate();

    public final JsonObject serialize(HolderLookup.Provider registries) {
        return CODEC.encodeStart(registries.createSerializationContext(JsonOps.INSTANCE), this)
                .getOrThrow().getAsJsonObject();
    }

    public static RecipeCondition<?> deserialize(HolderLookup.Provider registries, JsonObject json) {
        return CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE), json).getOrThrow();
    }

    public final void toNetwork(RegistryFriendlyByteBuf buf) {
        STREAM_CODEC.encode(buf, this);
    }

    public static RecipeCondition<?> fromNetwork(RegistryFriendlyByteBuf buf) {
        return STREAM_CODEC.decode(buf);
    }
}
