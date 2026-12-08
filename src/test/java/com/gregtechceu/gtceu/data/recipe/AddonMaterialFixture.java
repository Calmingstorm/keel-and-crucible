package com.gregtechceu.gtceu.data.recipe;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.event.MaterialEvent;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Keel & Crucible test fixture: a material owned by another namespace, registered the way a GregTech addon registers
 * one. GregTech then generates its items under that namespace. Test source set only; never in a release jar.
 */
@Mod.EventBusSubscriber(modid = GTCEu.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class AddonMaterialFixture {

    public static final String NAMESPACE = "kc_gametest";
    public static Material ADDON_METAL;
    // Shares GregTech's Red Alloy's name in another namespace.
    public static Material RED_ALLOY_TWIN;

    private AddonMaterialFixture() {}

    @SubscribeEvent
    public static void registerMaterials(MaterialEvent event) {
        ADDON_METAL = new Material.Builder(ResourceLocation.fromNamespaceAndPath(NAMESPACE, "addon_metal"))
                .ingot()
                .color(0x8a5c2e)
                .buildAndRegister();
        RED_ALLOY_TWIN = new Material.Builder(ResourceLocation.fromNamespaceAndPath(NAMESPACE, "red_alloy"))
                .ingot()
                .color(0x5a1e1e)
                .buildAndRegister();
    }
}
