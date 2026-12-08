// Fabric port of the native GT shaped energy transfer recipe. LGPL-3.0; see LICENSE.
package com.gregtechceu.gtceu.api.recipe;

import com.gregtechceu.gtceu.api.capability.IElectricItem;
import com.gregtechceu.gtceu.api.item.capability.ElectricItem;
import com.gregtechceu.gtceu.api.item.datacomponents.SimpleEnergyContent;
import com.gregtechceu.gtceu.common.data.GTRecipeSerializers;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

public class ShapedEnergyTransferRecipe extends ShapedRecipe {

    private final ShapedRecipePattern encodedPattern;
    private final ItemStack encodedResult;
    private final Ingredient chargeIngredient;
    // Native GT encodes these flags, but both native execution paths copy max and actual charge unconditionally.
    private final boolean overrideCharge;
    private final boolean transferMaxCharge;

    public ShapedEnergyTransferRecipe(String group, CraftingBookCategory category, ShapedRecipePattern pattern,
                                      Ingredient chargeIngredient, boolean overrideCharge, boolean transferMaxCharge,
                                      ItemStack result, boolean showNotification) {
        super(group, category, pattern, result, showNotification);
        this.encodedPattern = pattern;
        this.encodedResult = result;
        this.chargeIngredient = chargeIngredient;
        this.overrideCharge = overrideCharge;
        this.transferMaxCharge = transferMaxCharge;
    }

    public Ingredient getChargeIngredient() {
        return chargeIngredient;
    }

    public boolean isOverrideCharge() {
        return overrideCharge;
    }

    public boolean isTransferMaxCharge() {
        return transferMaxCharge;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack result = super.assemble(input, registries);
        // Like native GT, candidates are ordered by the ingredient alternatives, then by crafting slot.
        for (ItemStack candidate : chargeIngredient.getItems()) {
            for (int slot = 0; slot < input.size(); slot++) {
                ItemStack donor = input.getItem(slot);
                if (ItemStack.isSameItem(donor, candidate)) {
                    var electric = ElectricItem.ITEM.find(donor, null);
                    if (electric != null) return copyCharge(result, electric);
                }
            }
        }
        return result;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        // ShapedRecipe returns the stored result by reference. A display lookup must not rewrite codec state.
        ItemStack result = super.getResultItem(registries).copy();
        for (ItemStack candidate : chargeIngredient.getItems()) {
            var electric = ElectricItem.ITEM.find(candidate, null);
            if (electric != null) return copyCharge(result, electric);
        }
        return result;
    }

    private static ItemStack copyCharge(ItemStack result, IElectricItem electric) {
        result.set(GTDataComponents.ENERGY_CONTENT.get(), new SimpleEnergyContent(electric.getMaxCharge(),
                electric.getCharge()));
        return result;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return GTRecipeSerializers.CRAFTING_SHAPED_ENERGY_TRANSFER.get();
    }

    public static class Serializer implements RecipeSerializer<ShapedEnergyTransferRecipe> {

        public static final MapCodec<ShapedEnergyTransferRecipe> CODEC = RecordCodecBuilder.mapCodec(instance ->
                instance.group(
                        Codec.STRING.optionalFieldOf("group", "").forGetter(ShapedRecipe::getGroup),
                        CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC)
                                .forGetter(ShapedRecipe::category),
                        ShapedRecipePattern.MAP_CODEC.forGetter(recipe -> recipe.encodedPattern),
                        Ingredient.CODEC.fieldOf("chargeIngredient")
                                .forGetter(ShapedEnergyTransferRecipe::getChargeIngredient),
                        Codec.BOOL.fieldOf("overrideCharge").forGetter(ShapedEnergyTransferRecipe::isOverrideCharge),
                        Codec.BOOL.fieldOf("transferMaxCharge")
                                .forGetter(ShapedEnergyTransferRecipe::isTransferMaxCharge),
                        ItemStack.CODEC.fieldOf("result").forGetter(recipe -> recipe.encodedResult),
                        Codec.BOOL.optionalFieldOf("show_notification", true).forGetter(ShapedRecipe::showNotification))
                        .apply(instance, ShapedEnergyTransferRecipe::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, ShapedEnergyTransferRecipe> STREAM_CODEC =
                StreamCodec.of(Serializer::encode, Serializer::decode);

        private static void encode(RegistryFriendlyByteBuf buf, ShapedEnergyTransferRecipe recipe) {
            ByteBufCodecs.STRING_UTF8.encode(buf, recipe.getGroup());
            CraftingBookCategory.STREAM_CODEC.encode(buf, recipe.category());
            ShapedRecipePattern.STREAM_CODEC.encode(buf, recipe.encodedPattern);
            Ingredient.CONTENTS_STREAM_CODEC.encode(buf, recipe.getChargeIngredient());
            ByteBufCodecs.BOOL.encode(buf, recipe.isOverrideCharge());
            ByteBufCodecs.BOOL.encode(buf, recipe.isTransferMaxCharge());
            ItemStack.STREAM_CODEC.encode(buf, recipe.encodedResult);
            ByteBufCodecs.BOOL.encode(buf, recipe.showNotification());
        }

        private static ShapedEnergyTransferRecipe decode(RegistryFriendlyByteBuf buf) {
            return new ShapedEnergyTransferRecipe(ByteBufCodecs.STRING_UTF8.decode(buf),
                    CraftingBookCategory.STREAM_CODEC.decode(buf), ShapedRecipePattern.STREAM_CODEC.decode(buf),
                    Ingredient.CONTENTS_STREAM_CODEC.decode(buf), ByteBufCodecs.BOOL.decode(buf),
                    ByteBufCodecs.BOOL.decode(buf), ItemStack.STREAM_CODEC.decode(buf), ByteBufCodecs.BOOL.decode(buf));
        }

        @Override
        public MapCodec<ShapedEnergyTransferRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ShapedEnergyTransferRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
