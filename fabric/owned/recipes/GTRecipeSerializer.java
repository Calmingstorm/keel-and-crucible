package com.gregtechceu.gtceu.api.recipe;

import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.category.GTRecipeCategory;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.fabric.registry.FabricRecipeRegistries;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/** Native GT machine recipe JSON and non-KubeJS packet layout. */
public final class GTRecipeSerializer implements RecipeSerializer<GTRecipe> {

    public static final Codec<GTRecipeType> GT_RECIPE_TYPE_CODEC = BuiltInRegistries.RECIPE_TYPE.byNameCodec()
            .comapFlatMap(type -> type instanceof GTRecipeType gtType ? DataResult.success(gtType) :
                    DataResult.error(() -> "Not a GT recipe type: " + type), Function.identity());
    public static final Codec<Map<RecipeCapability<?>, ChanceLogic>> CHANCE_LOGIC_MAP_CODEC = Codec.unboundedMap(
            FabricRecipeRegistries.RECIPE_CAPABILITIES.byNameCodec(), FabricRecipeRegistries.CHANCE_LOGIC_CODEC);

    public static final MapCodec<GTRecipe> CODEC = RecordCodecBuilder.<GTRecipe>mapCodec(instance -> instance.group(
            GT_RECIPE_TYPE_CODEC.fieldOf("type").forGetter(recipe -> recipe.recipeType),
            RecipeIO.CODEC.forGetter(GTRecipe::getRecipeIO),
            RecipeCondition.CODEC.listOf().optionalFieldOf("recipeConditions", List.of()).forGetter(recipe -> recipe.conditions),
            CompoundTag.CODEC.optionalFieldOf("data", new CompoundTag()).forGetter(recipe -> recipe.data),
            ExtraCodecs.NON_NEGATIVE_INT.fieldOf("duration").forGetter(recipe -> recipe.duration),
            RecipeParallels.CODEC.optionalFieldOf("all_parallels", RecipeParallels.DEFAULT)
                    .forGetter(recipe -> new RecipeParallels(recipe.parallels, recipe.subtickParallels, recipe.batchParallels)),
            FabricRecipeRegistries.RECIPE_CATEGORIES.byNameCodec().optionalFieldOf("category")
                    .forGetter(recipe -> Optional.of(recipe.recipeCategory)),
            Codec.INT.optionalFieldOf("groupColor", -1).forGetter(recipe -> recipe.groupColor),
            Codec.BOOL.optionalFieldOf("keepSpoilingProgress", true).forGetter(recipe -> recipe.keepSpoilingProgress))
            .apply(instance, (type, io, conditions, data, duration, parallels, category, color, keep) ->
                    new GTRecipe(type, null, io, conditions, data, duration, parallels,
                            category.orElseGet(type::getCategory), color, keep)))
            .validate(recipe -> recipe.recipeCategory.getRecipeType() == recipe.recipeType ? DataResult.success(recipe) :
                    DataResult.error(() -> "Category " + recipe.recipeCategory.id + " does not belong to " + recipe.recipeType.id));

    private static final int MAX_PACKET_ENTRIES = 65_536;
    private static final StreamCodec<RegistryFriendlyByteBuf, List<RecipeCondition<?>>> CONDITIONS_STREAM_CODEC =
            RecipeCondition.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_PACKET_ENTRIES));
    public static final StreamCodec<RegistryFriendlyByteBuf, GTRecipe> STREAM_CODEC = StreamCodec.of(
            GTRecipeSerializer::toNetwork, GTRecipeSerializer::fromNetwork);

    @Override
    public MapCodec<GTRecipe> codec() {
        return CODEC;
    }

    @Override
    public StreamCodec<RegistryFriendlyByteBuf, GTRecipe> streamCodec() {
        return STREAM_CODEC;
    }

    public static GTRecipe fromNetwork(RegistryFriendlyByteBuf buf) {
        ResourceLocation typeId = buf.readResourceLocation();
        RecipeType<?> candidate = BuiltInRegistries.RECIPE_TYPE.get(typeId);
        if (!(candidate instanceof GTRecipeType type)) throw new DecoderException("Not a GT recipe type: " + typeId);
        ResourceLocation id = buf.readResourceLocation();
        var inputs = readContents(buf);
        var tickInputs = readContents(buf);
        var outputs = readContents(buf);
        var tickOutputs = readContents(buf);
        var conditions = CONDITIONS_STREAM_CODEC.decode(buf);
        var inputChanceLogics = readByCapability(buf, ignored -> FabricRecipeRegistries.CHANCE_LOGIC_STREAM_CODEC);
        var outputChanceLogics = readByCapability(buf, ignored -> FabricRecipeRegistries.CHANCE_LOGIC_STREAM_CODEC);
        var tickInputChanceLogics = readByCapability(buf, ignored -> FabricRecipeRegistries.CHANCE_LOGIC_STREAM_CODEC);
        var tickOutputChanceLogics = readByCapability(buf, ignored -> FabricRecipeRegistries.CHANCE_LOGIC_STREAM_CODEC);
        var io = new RecipeIO(inputs, outputs, tickInputs, tickOutputs,
                inputChanceLogics, outputChanceLogics, tickInputChanceLogics, tickOutputChanceLogics);
        CompoundTag data = buf.readNbt();
        int duration = buf.readVarInt();
        if (duration < 0) throw new DecoderException("Negative GT recipe duration: " + duration);
        var parallels = new RecipeParallels(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
        int groupColor = buf.readInt();
        ResourceLocation categoryId = buf.readResourceLocation();
        GTRecipeCategory category = FabricRecipeRegistries.RECIPE_CATEGORIES.get(categoryId);
        if (category == null || category.getRecipeType() != type) {
            throw new DecoderException("Invalid GT recipe category " + categoryId + " for " + typeId);
        }
        return new GTRecipe(type, id, io, conditions, data == null ? new CompoundTag() : data, duration,
                parallels, category, groupColor, buf.readBoolean());
    }

    public static void toNetwork(RegistryFriendlyByteBuf buf, GTRecipe recipe) {
        ResourceLocation id = recipe.getId();
        if (id == null) throw new EncoderException("Machine recipe must have a recipe ID before network encoding");
        buf.writeResourceLocation(recipe.recipeType.id);
        buf.writeResourceLocation(id);
        writeContents(buf, recipe.inputs);
        writeContents(buf, recipe.tickInputs);
        writeContents(buf, recipe.outputs);
        writeContents(buf, recipe.tickOutputs);
        CONDITIONS_STREAM_CODEC.encode(buf, recipe.conditions);
        writeByCapability(buf, recipe.inputChanceLogics, ignored -> FabricRecipeRegistries.CHANCE_LOGIC_STREAM_CODEC);
        writeByCapability(buf, recipe.outputChanceLogics, ignored -> FabricRecipeRegistries.CHANCE_LOGIC_STREAM_CODEC);
        writeByCapability(buf, recipe.tickInputChanceLogics, ignored -> FabricRecipeRegistries.CHANCE_LOGIC_STREAM_CODEC);
        writeByCapability(buf, recipe.tickOutputChanceLogics, ignored -> FabricRecipeRegistries.CHANCE_LOGIC_STREAM_CODEC);
        buf.writeNbt(recipe.data);
        buf.writeVarInt(recipe.duration);
        buf.writeVarInt(recipe.parallels);
        buf.writeVarInt(recipe.subtickParallels);
        buf.writeVarInt(recipe.batchParallels);
        buf.writeInt(recipe.groupColor);
        buf.writeResourceLocation(recipe.recipeCategory.id);
        buf.writeBoolean(recipe.keepSpoilingProgress);
    }

    private static StreamCodec<RegistryFriendlyByteBuf, List<Content>> contentListCodec(RecipeCapability<?> capability) {
        return capability.contentStreamCodec().apply(ByteBufCodecs.list(MAX_PACKET_ENTRIES));
    }

    private static Map<RecipeCapability<?>, List<Content>> readContents(RegistryFriendlyByteBuf buf) {
        return readByCapability(buf, GTRecipeSerializer::contentListCodec);
    }

    private static void writeContents(RegistryFriendlyByteBuf buf, Map<RecipeCapability<?>, List<Content>> contents) {
        writeByCapability(buf, contents, GTRecipeSerializer::contentListCodec);
    }

    private static <T> Map<RecipeCapability<?>, T> readByCapability(RegistryFriendlyByteBuf buf,
            Function<RecipeCapability<?>, StreamCodec<RegistryFriendlyByteBuf, T>> valueCodec) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_PACKET_ENTRIES) throw new DecoderException("Invalid capability map size: " + size);
        Map<RecipeCapability<?>, T> entries = new LinkedHashMap<>();
        for (int i = 0; i < size; i++) {
            RecipeCapability<?> capability = RecipeCapability.STREAM_CODEC.decode(buf);
            if (entries.containsKey(capability)) throw new DecoderException("Duplicate recipe capability: " + capability);
            entries.put(capability, valueCodec.apply(capability).decode(buf));
        }
        return entries;
    }

    private static <T> void writeByCapability(RegistryFriendlyByteBuf buf, Map<RecipeCapability<?>, T> entries,
            Function<RecipeCapability<?>, StreamCodec<RegistryFriendlyByteBuf, T>> valueCodec) {
        if (entries.size() > MAX_PACKET_ENTRIES) throw new EncoderException("Too many recipe capabilities");
        buf.writeVarInt(entries.size());
        entries.forEach((capability, value) -> {
            RecipeCapability.STREAM_CODEC.encode(buf, capability);
            valueCodec.apply(capability).encode(buf, value);
        });
    }

    public record RecipeIO(Map<RecipeCapability<?>, List<Content>> inputs,
                           Map<RecipeCapability<?>, List<Content>> outputs,
                           Map<RecipeCapability<?>, List<Content>> tickInputs,
                           Map<RecipeCapability<?>, List<Content>> tickOutputs,
                           Map<RecipeCapability<?>, ChanceLogic> inputChanceLogics,
                           Map<RecipeCapability<?>, ChanceLogic> outputChanceLogics,
                           Map<RecipeCapability<?>, ChanceLogic> tickInputChanceLogics,
                           Map<RecipeCapability<?>, ChanceLogic> tickOutputChanceLogics) {

        public static final MapCodec<RecipeIO> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                RecipeCapability.CODEC.optionalFieldOf("inputs", Map.of()).forGetter(RecipeIO::inputs),
                RecipeCapability.CODEC.optionalFieldOf("outputs", Map.of()).forGetter(RecipeIO::outputs),
                RecipeCapability.CODEC.optionalFieldOf("tickInputs", Map.of()).forGetter(RecipeIO::tickInputs),
                RecipeCapability.CODEC.optionalFieldOf("tickOutputs", Map.of()).forGetter(RecipeIO::tickOutputs),
                CHANCE_LOGIC_MAP_CODEC.optionalFieldOf("inputChanceLogics", Map.of()).forGetter(RecipeIO::inputChanceLogics),
                CHANCE_LOGIC_MAP_CODEC.optionalFieldOf("outputChanceLogics", Map.of()).forGetter(RecipeIO::outputChanceLogics),
                CHANCE_LOGIC_MAP_CODEC.optionalFieldOf("tickInputChanceLogics", Map.of()).forGetter(RecipeIO::tickInputChanceLogics),
                CHANCE_LOGIC_MAP_CODEC.optionalFieldOf("tickOutputChanceLogics", Map.of()).forGetter(RecipeIO::tickOutputChanceLogics))
                .apply(instance, RecipeIO::new));
    }

    public record RecipeParallels(int parallels, int subtickParallels, int batchParallels) {

        private static final RecipeParallels DEFAULT = new RecipeParallels(1, 1, 1);
        public static final Codec<RecipeParallels> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.fieldOf("parallels").forGetter(RecipeParallels::parallels),
                Codec.INT.fieldOf("subtickParallels").forGetter(RecipeParallels::subtickParallels),
                Codec.INT.fieldOf("batchParallels").forGetter(RecipeParallels::batchParallels))
                .apply(instance, RecipeParallels::new));
    }
}
