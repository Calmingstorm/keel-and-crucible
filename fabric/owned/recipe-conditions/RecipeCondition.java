package com.gregtechceu.gtceu.api.recipe;

import com.gregtechceu.gtceu.api.recipe.condition.RecipeConditionType;
import com.gregtechceu.gtceu.common.data.GTRecipeConditions;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.Level;

import com.google.gson.JsonObject;
import com.mojang.datafixers.Products;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.Function;

public abstract class RecipeCondition<T extends RecipeCondition<T>> {

    public static final Codec<RecipeCondition<?>> CODEC = Codec.lazyInitialized(() ->
            GTRecipeConditions.REGISTRY.byNameCodec().dispatch(RecipeCondition::getType, RecipeConditionType::getCodec));
    public static final StreamCodec<RegistryFriendlyByteBuf, RecipeCondition<?>> STREAM_CODEC =
            StreamCodec.of((buf, condition) -> condition.toNetwork(buf), RecipeCondition::fromNetwork);

    public static <RC extends RecipeCondition<RC>> Products.P1<RecordCodecBuilder.Mu<RC>, Boolean> isReverse(
            RecordCodecBuilder.Instance<RC> instance) {
        return instance.group(Codec.BOOL.optionalFieldOf("reverse", false).forGetter(RecipeCondition::isReverse));
    }

    public static <RC extends RecipeCondition<RC>> MapCodec<RC> simpleCodec(Function<Boolean, RC> factory) {
        return RecordCodecBuilder.mapCodec(instance -> isReverse(instance).apply(instance, factory));
    }

    protected boolean isReverse;

    protected RecipeCondition() {
        this(false);
    }

    protected RecipeCondition(boolean isReverse) {
        this.isReverse = isReverse;
    }

    public boolean isReverse() {
        return isReverse;
    }

    @SuppressWarnings("unchecked")
    public T setReverse(boolean reverse) {
        this.isReverse = reverse;
        return (T) this;
    }

    public abstract RecipeConditionType<T> getType();

    public boolean isOr() {
        return false;
    }

    public abstract Component getTooltips();

    public final boolean check(Context context) {
        return check(null, context);
    }

    public final boolean check(@Nullable GTRecipe recipe, Context context) {
        return testCondition(recipe, context) != isReverse;
    }

    protected abstract boolean testCondition(@Nullable GTRecipe recipe, Context context);

    public abstract T createTemplate();

    public final JsonObject serialize(HolderLookup.Provider registryAccess) {
        return CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, registryAccess), this)
                .getOrThrow().getAsJsonObject();
    }

    public static RecipeCondition<?> deserialize(HolderLookup.Provider registryAccess, JsonObject config) {
        return CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, registryAccess), config).getOrThrow();
    }

    public final void toNetwork(RegistryFriendlyByteBuf buf) {
        buf.writeWithCodec(RegistryOps.create(NbtOps.INSTANCE, buf.registryAccess()), CODEC, this);
    }

    public static RecipeCondition<?> fromNetwork(RegistryFriendlyByteBuf buf) {
        return buf.readWithCodec(RegistryOps.create(NbtOps.INSTANCE, buf.registryAccess()), CODEC,
                NbtAccounter.create(FriendlyByteBuf.DEFAULT_NBT_QUOTA));
    }

    /** The real placed machine's location; no machine runtime is implied by decoding a recipe. */
    public record Context(Level level, BlockPos pos) {

        public Context {
            Objects.requireNonNull(level);
            pos = pos.immutable();
        }
    }
}
