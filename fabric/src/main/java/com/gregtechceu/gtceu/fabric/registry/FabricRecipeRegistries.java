package com.gregtechceu.gtceu.fabric.registry;

import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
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

    public static final Codec<ChanceLogic> CHANCE_LOGIC_CODEC = CHANCE_LOGICS.byNameCodec();

    /** Same resource-key encoding as the chance-logic field in the native GT recipe payload. */
    public static final StreamCodec<RegistryFriendlyByteBuf, ChanceLogic> CHANCE_LOGIC_STREAM_CODEC = StreamCodec.of(
            (buf, logic) -> buf.writeResourceKey(CHANCE_LOGICS.getResourceKey(logic).orElseThrow()),
            buf -> buf.registryAccess().registryOrThrow(CHANCE_LOGIC)
                    .getHolderOrThrow(buf.readResourceKey(CHANCE_LOGIC)).value());

    private FabricRecipeRegistries() {}

    public static FabricRegistrations.Entry<ChanceLogic, ChanceLogic> deferChanceLogic(String path, ChanceLogic logic) {
        return FabricRegistryBootstrap.REGISTRATIONS.defer(CHANCE_LOGICS, path, () -> logic);
    }
}
