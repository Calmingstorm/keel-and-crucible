package com.gregtechceu.gtceu.api.capability.recipe;

import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.content.ContentModifier;
import com.gregtechceu.gtceu.api.recipe.content.RecipeContentType;
import com.gregtechceu.gtceu.fabric.registry.FabricRecipeRegistries;
import com.gregtechceu.gtceu.utils.codec.DispatchedMapCodec;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import com.mojang.serialization.Codec;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** The registered serialization and content semantics of a GT recipe capability. */
public final class RecipeCapability<T> {

    public static final Codec<Map<RecipeCapability<?>, List<Content>>> CODEC = new DispatchedMapCodec<>(
            FabricRecipeRegistries.RECIPE_CAPABILITIES.byNameCodec(), capability -> capability.content.codec().listOf());
    public static final Codec<Map<RecipeCapability<?>, List<?>>> INGREDIENT_CODEC = new DispatchedMapCodec<>(
            FabricRecipeRegistries.RECIPE_CAPABILITIES.byNameCodec(), capability -> capability.ingredientCodec().listOf());
    public static final StreamCodec<RegistryFriendlyByteBuf, RecipeCapability<?>> STREAM_CODEC = StreamCodec.of(
            (buf, capability) -> buf.writeResourceKey(FabricRecipeRegistries.RECIPE_CAPABILITIES
                    .getResourceKey(capability).orElseThrow()),
            buf -> buf.registryAccess().registryOrThrow(FabricRecipeRegistries.RECIPE_CAPABILITY)
                    .getHolderOrThrow(buf.readResourceKey(FabricRecipeRegistries.RECIPE_CAPABILITY)).value());

    public static final Comparator<RecipeCapability<?>> COMPARATOR = Comparator.comparingInt(capability -> capability.sortIndex);

    public final ResourceLocation id;
    public final int color;
    public final boolean doRenderSlot;
    public final int sortIndex;
    private final RecipeContentType<T> content;

    public RecipeCapability(ResourceLocation id, int color, boolean doRenderSlot, int sortIndex,
                            RecipeContentType<T> content) {
        this.id = id;
        this.color = color;
        this.doRenderSlot = doRenderSlot;
        this.sortIndex = sortIndex;
        this.content = content;
    }

    public ResourceLocation getId() {
        return id;
    }

    public Codec<T> ingredientCodec() {
        return content.ingredientCodec();
    }

    public StreamCodec<RegistryFriendlyByteBuf, Content> contentStreamCodec() {
        return content.streamCodec();
    }

    public T of(Object value) {
        return content.of(value);
    }

    public T copyContent(Object value) {
        return content.copyContent(value);
    }

    public T copyContent(Object value, ContentModifier modifier) {
        return content.copyContent(value, modifier);
    }

    public MutableComponent getName() {
        return Component.translatable(id.toLanguageKey("recipe_capability"));
    }

    public MutableComponent getColoredName() {
        return getName().withStyle(style -> style.withColor(color));
    }

    @Override
    public String toString() {
        return id.toString();
    }
}
