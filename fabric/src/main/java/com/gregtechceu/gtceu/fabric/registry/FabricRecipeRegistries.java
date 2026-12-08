package com.gregtechceu.gtceu.fabric.registry;

import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.category.GTRecipeCategory;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.api.recipe.content.RecipeContentType;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedFluidIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedItemIngredient;
import com.gregtechceu.gtceu.fabric.GTFabric;

import net.fabricmc.fabric.api.event.registry.FabricRegistryBuilder;
import net.fabricmc.fabric.api.event.registry.RegistryAttribute;
import net.minecraft.core.Registry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import com.mojang.serialization.Codec;

/** Loader bindings for the production recipe registries that are dependency-closed on Fabric. */
public final class FabricRecipeRegistries {

    public static final ResourceKey<Registry<ChanceLogic>> CHANCE_LOGIC =
            ResourceKey.createRegistryKey(ResourceLocation.fromNamespaceAndPath(GTFabric.MOD_ID, "chance_logic"));

    public static final Registry<ChanceLogic> CHANCE_LOGICS = FabricRegistryBuilder.createSimple(CHANCE_LOGIC)
            .attribute(RegistryAttribute.SYNCED).buildAndRegister();

    public static final ResourceKey<Registry<RecipeCapability<?>>> RECIPE_CAPABILITY =
            ResourceKey.createRegistryKey(FabricRegistryBootstrap.id("recipe_capability"));
    public static final Registry<RecipeCapability<?>> RECIPE_CAPABILITIES =
            FabricRegistryBuilder.createSimple(RECIPE_CAPABILITY).attribute(RegistryAttribute.SYNCED).buildAndRegister();
    public static final ResourceKey<Registry<GTRecipeCategory>> RECIPE_CATEGORY =
            ResourceKey.createRegistryKey(FabricRegistryBootstrap.id("recipe_category"));
    public static final Registry<GTRecipeCategory> RECIPE_CATEGORIES =
            FabricRegistryBuilder.createSimple(RECIPE_CATEGORY).attribute(RegistryAttribute.SYNCED).buildAndRegister();

    public static final Codec<ChanceLogic> CHANCE_LOGIC_CODEC = CHANCE_LOGICS.byNameCodec();

    /** Same resource-key encoding as the chance-logic field in the native GT recipe payload. */
    public static final StreamCodec<RegistryFriendlyByteBuf, ChanceLogic> CHANCE_LOGIC_STREAM_CODEC = StreamCodec.of(
            (buf, logic) -> buf.writeResourceKey(CHANCE_LOGICS.getResourceKey(logic).orElseThrow()),
            buf -> buf.registryAccess().registryOrThrow(CHANCE_LOGIC)
                    .getHolderOrThrow(buf.readResourceKey(CHANCE_LOGIC)).value());

    public static final FabricRegistrations.Entry<RecipeCapability<?>, RecipeCapability<SizedItemIngredient>> ITEM =
            deferCapability("item", 0xFFD96106, true, 0, RecipeContentType.ITEM);
    public static final FabricRegistrations.Entry<RecipeCapability<?>, RecipeCapability<SizedFluidIngredient>> FLUID =
            deferCapability("fluid", 0xFF3C70EE, true, 1, RecipeContentType.FLUID);
    public static final FabricRegistrations.Entry<RecipeCapability<?>, RecipeCapability<EnergyStack>> EU =
            deferCapability("eu", 0xFFFFFF00, false, 2, RecipeContentType.EU);

    private FabricRecipeRegistries() {}

    public static FabricRegistrations.Entry<ChanceLogic, ChanceLogic> deferChanceLogic(String path, ChanceLogic logic) {
        return FabricRegistryBootstrap.REGISTRATIONS.defer(CHANCE_LOGICS, path, () -> logic);
    }

    private static <T> FabricRegistrations.Entry<RecipeCapability<?>, RecipeCapability<T>> deferCapability(
            String path, int color, boolean renderSlot, int sortIndex, RecipeContentType<T> contentType) {
        return FabricRegistryBootstrap.REGISTRATIONS.defer(RECIPE_CAPABILITIES, path,
                () -> new RecipeCapability<>(FabricRegistryBootstrap.id(path), color, renderSlot, sortIndex, contentType));
    }
}
