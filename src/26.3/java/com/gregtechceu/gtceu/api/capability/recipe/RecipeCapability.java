package com.gregtechceu.gtceu.api.capability.recipe;

import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.content.ContentModifier;
import com.gregtechceu.gtceu.api.recipe.content.IContentSerializer;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

import com.mojang.serialization.Codec;

import java.util.Comparator;
import java.util.List;

/** A recipe capability's typed payload contract, independent of machine traits and UI. */
public abstract class RecipeCapability<T> {

    public static final Comparator<RecipeCapability<?>> COMPARATOR = Comparator.comparingInt(cap -> cap.sortIndex);

    public final Identifier id;
    public final int color;
    public final boolean doRenderSlot;
    public final int sortIndex;
    public final IContentSerializer<T> serializer;

    protected RecipeCapability(Identifier id, int color, boolean doRenderSlot, int sortIndex,
                               IContentSerializer<T> serializer) {
        this.id = id;
        this.color = color;
        this.doRenderSlot = doRenderSlot;
        this.sortIndex = sortIndex;
        this.serializer = serializer;
    }

    public T of(Object value) {
        return serializer.of(value);
    }

    public Identifier getId() {
        return id;
    }

    public static Codec<List<Content>> contentCodec(RecipeCapability<?> capability) {
        return Content.codec(capability).listOf();
    }

    public static <T> Codec<List<T>> ingredientCodec(RecipeCapability<T> capability) {
        return Content.ingredientCodec(capability).listOf();
    }

    public final StreamCodec<RegistryFriendlyByteBuf, Content> contentStreamCodec() {
        return Content.streamCodec(this);
    }

    public abstract T copyInner(T content);

    public T copyWithModifier(T content, ContentModifier modifier) {
        return copyInner(content);
    }

    public final T copyContent(Object content) {
        return copyInner(serializer.contentClass().cast(content));
    }

    public final T copyContent(Object content, ContentModifier modifier) {
        return copyWithModifier(serializer.contentClass().cast(content), modifier);
    }

    @Override
    public String toString() {
        return id.toString();
    }
}
