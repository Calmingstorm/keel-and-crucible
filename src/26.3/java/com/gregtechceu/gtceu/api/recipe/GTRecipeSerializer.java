package com.gregtechceu.gtceu.api.recipe;

import com.gregtechceu.gtceu.api.recipe.category.GTRecipeCategory;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.crafting.RecipeSerializer;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

public final class GTRecipeSerializer {

    private static final int MAX_CONDITIONS = 256;

    public static final Codec<GTRecipeType> GT_RECIPE_TYPE_CODEC = BuiltInRegistries.RECIPE_TYPE.byNameCodec()
            .comapFlatMap(type -> type instanceof GTRecipeType gtType ? DataResult.success(gtType) :
                    DataResult.error(() -> "Not a GT recipe type: " + type), Function.identity());

    // ResearchItem and standalone recipes persist the registry name, not its numeric network ID.
    public static final StreamCodec<ByteBuf, GTRecipeType> GT_RECIPE_TYPE_STREAM_CODEC = new StreamCodec<>() {
        @Override
        public GTRecipeType decode(ByteBuf buf) {
            Identifier id = Identifier.STREAM_CODEC.decode(buf);
            if (BuiltInRegistries.RECIPE_TYPE.getValue(id) instanceof GTRecipeType type) return type;
            throw new DecoderException("Not a registered GT recipe type: " + id);
        }

        @Override
        public void encode(ByteBuf buf, GTRecipeType type) {
            Identifier id = BuiltInRegistries.RECIPE_TYPE.getKey(type);
            if (id == null) throw new EncoderException("Unregistered GT recipe type: " + type);
            Identifier.STREAM_CODEC.encode(buf, id);
        }
    };

    private GTRecipeSerializer() {}

    /** Standalone disk codec for GT callers that do not use the vanilla serializer dispatch. */
    public static final MapCodec<GTRecipe> CODEC = RecordCodecBuilder.<TypedPayload>mapCodec(instance -> instance.group(
            GT_RECIPE_TYPE_CODEC.fieldOf("type").forGetter(TypedPayload::type),
            Payload.CODEC.forGetter(TypedPayload::payload)
    ).apply(instance, TypedPayload::new)).flatXmap(
            typed -> typed.payload().toRecipe(typed.type()),
            recipe -> DataResult.success(new TypedPayload(recipe.recipeType, Payload.fromRecipe(recipe))));

    /** Standalone wire codec. Unlike RecipeHolder's inner codec it frames its own type and ID. */
    public static final StreamCodec<RegistryFriendlyByteBuf, GTRecipe> STREAM_CODEC = StreamCodec.of(
            (buf, recipe) -> {
                if (recipe.getId() == null) throw new EncoderException("Standalone GT recipe requires an ID");
                GT_RECIPE_TYPE_STREAM_CODEC.encode(buf, recipe.recipeType);
                Identifier.STREAM_CODEC.encode(buf, recipe.getId());
                writePayload(buf, recipe);
            },
            buf -> {
                GTRecipeType type = GT_RECIPE_TYPE_STREAM_CODEC.decode(buf);
                Identifier id = Identifier.STREAM_CODEC.decode(buf);
                GTRecipe recipe = readPayload(buf, type);
                recipe.setId(id);
                return recipe;
            });

    public static RecipeSerializer<GTRecipe> forType(GTRecipeType type) {
        // Recipe.DIRECT_CODEC owns the only JSON "type" field. RecipeHolder owns the recipe key,
        // and Recipe.STREAM_CODEC selects this bound serializer before reading the inner payload.
        return new RecipeSerializer<>(Payload.CODEC.flatXmap(payload -> payload.toRecipe(type), recipe ->
                recipe.recipeType == type ? DataResult.success(Payload.fromRecipe(recipe)) :
                        DataResult.error(() -> "Serializer for " + type + " cannot encode " + recipe.recipeType)),
                StreamCodec.of((buf, recipe) -> {
                    if (recipe.recipeType != type) {
                        throw new EncoderException("Serializer for " + type + " cannot encode " + recipe.recipeType);
                    }
                    writePayload(buf, recipe);
                }, buf -> readPayload(buf, type)));
    }

    private record TypedPayload(GTRecipeType type, Payload payload) {}

    private record Payload(RecipeIO io, List<RecipeCondition<?>> conditions, CompoundTag data, int duration,
                           RecipeParallels parallels, Optional<GTRecipeCategory> category,
                           int groupColor, boolean keepSpoilingProgress) {

        static final MapCodec<Payload> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                RecipeIO.CODEC.forGetter(Payload::io),
                RecipeCondition.CODEC.listOf(0, MAX_CONDITIONS).optionalFieldOf("recipeConditions", List.of())
                        .forGetter(Payload::conditions),
                CompoundTag.CODEC.optionalFieldOf("data", new CompoundTag()).forGetter(Payload::data),
                ExtraCodecs.NON_NEGATIVE_INT.fieldOf("duration").forGetter(Payload::duration),
                RecipeParallels.CODEC.optionalFieldOf("all_parallels", RecipeParallels.DEFAULT)
                        .forGetter(Payload::parallels),
                GTRegistries.RECIPE_CATEGORIES.byNameCodec().optionalFieldOf("category").forGetter(Payload::category),
                Codec.INT.optionalFieldOf("groupColor", -1).forGetter(Payload::groupColor),
                Codec.BOOL.optionalFieldOf("keepSpoilingProgress", true).forGetter(Payload::keepSpoilingProgress)
        ).apply(instance, Payload::new));

        DataResult<GTRecipe> toRecipe(GTRecipeType type) {
            GTRecipeCategory resolvedCategory = category.orElseGet(type::getCategory);
            if (resolvedCategory.getRecipeType() != type) {
                return DataResult.error(() -> "Recipe category " + resolvedCategory.id + " is not for " + type);
            }
            return DataResult.success(new GTRecipe(type, io, conditions, data, duration, parallels, resolvedCategory,
                    groupColor, keepSpoilingProgress));
        }

        static Payload fromRecipe(GTRecipe recipe) {
            return new Payload(recipe.getRecipeIO(), recipe.conditions, recipe.data, recipe.duration,
                    RecipeParallels.fromRecipe(recipe), Optional.of(recipe.recipeCategory), recipe.groupColor,
                    recipe.keepSpoilingProgress);
        }
    }

    public record RecipeParallels(int parallels, int subtickParallels, int batchParallels) {

        private static final RecipeParallels DEFAULT = new RecipeParallels(1, 1, 1);

        public static final Codec<RecipeParallels> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.fieldOf("parallels").forGetter(RecipeParallels::parallels),
                Codec.INT.fieldOf("subtickParallels").forGetter(RecipeParallels::subtickParallels),
                Codec.INT.fieldOf("batchParallels").forGetter(RecipeParallels::batchParallels)
        ).apply(instance, RecipeParallels::new));

        private static RecipeParallels fromRecipe(GTRecipe recipe) {
            return new RecipeParallels(recipe.parallels, recipe.subtickParallels, recipe.batchParallels);
        }
    }

    private static final StreamCodec<RegistryFriendlyByteBuf, List<RecipeCondition<?>>> CONDITIONS_STREAM_CODEC =
            RecipeCondition.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_CONDITIONS));

    private static void writePayload(RegistryFriendlyByteBuf buf, GTRecipe recipe) {
        RecipeIO.STREAM_CODEC.encode(buf, recipe.getRecipeIO());
        CONDITIONS_STREAM_CODEC.encode(buf, recipe.conditions);
        ByteBufCodecs.COMPOUND_TAG.encode(buf, recipe.data);
        buf.writeVarInt(recipe.duration);
        buf.writeVarInt(recipe.parallels);
        buf.writeVarInt(recipe.subtickParallels);
        buf.writeVarInt(recipe.batchParallels);
        buf.writeInt(recipe.groupColor);
        Identifier.STREAM_CODEC.encode(buf, recipe.recipeCategory.id);
        buf.writeBoolean(recipe.keepSpoilingProgress);
    }

    private static GTRecipe readPayload(RegistryFriendlyByteBuf buf, GTRecipeType type) {
        RecipeIO io = RecipeIO.STREAM_CODEC.decode(buf);
        List<RecipeCondition<?>> conditions = CONDITIONS_STREAM_CODEC.decode(buf);
        CompoundTag data = ByteBufCodecs.COMPOUND_TAG.decode(buf);
        int duration = buf.readVarInt();
        if (duration < 0) throw new DecoderException("Negative GT recipe duration: " + duration);
        var parallels = new RecipeParallels(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
        int groupColor = buf.readInt();
        Identifier categoryId = Identifier.STREAM_CODEC.decode(buf);
        GTRecipeCategory category = GTRegistries.RECIPE_CATEGORIES.getValue(categoryId);
        if (category == null || category.getRecipeType() != type) {
            throw new DecoderException("Recipe category " + categoryId + " is not for " + type);
        }
        return new GTRecipe(type, io, conditions, data, duration, parallels, category, groupColor, buf.readBoolean());
    }
}
