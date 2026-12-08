package com.gregtechceu.gtceu.fabric;

import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.common.item.ProgrammedCircuitItem;
import com.gregtechceu.gtceu.fabric.client.gui.MachineGauge;
import com.gregtechceu.gtceu.fabric.client.model.GTModelLoading;
import com.gregtechceu.gtceu.fabric.client.model.StorageMaterialModels;
import com.gregtechceu.gtceu.fabric.client.network.GTClientNetwork;
import com.gregtechceu.gtceu.fabric.client.render.ber.GTBlockEntityRenderers;
import com.gregtechceu.gtceu.fabric.client.render.bloom.GTBloom;
import com.gregtechceu.gtceu.fabric.client.render.item.GTItemModels;
import com.gregtechceu.gtceu.fabric.menu.SteamCompressorPanel;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;

import java.util.concurrent.atomic.AtomicBoolean;

public final class GTFabricClient implements ClientModInitializer {

    private static final AtomicBoolean MODEL_RELOAD_SEEN = new AtomicBoolean();

    @Override
    public void onInitializeClient() {
        SteamCompressorPanel.registerClientNeedle(MachineGauge::new);
        GTClientNetwork.register();
        GTModelLoading.register();
        StorageMaterialModels.register();
        for (var entry : GTMaterialItems.entries()) {
            var item = entry.get();
            ColorProviderRegistry.ITEM.register((stack, layer) -> item.material.getLayerARGB(layer), item);
            GTModelLoading.addGeneratedMaterialItem(entry.key().location(), item.material.getMaterialIconSet(),
                    item.tagPrefix.materialIconType());
        }
        PotionFluidRendering.register();
        MaterialFluidRendering.register();
        LaserPipeRendering.register();
        GTBlockEntityRenderers.install();
        GTBloom.install();
        GTItemModels.register();
        ItemProperties.register(ProgrammedCircuitItem.ENTRY.get(),
                ResourceLocation.fromNamespaceAndPath(GTFabric.MOD_ID, "circuit"),
                (stack, level, entity, seed) -> ProgrammedCircuitItem.configuration(stack) / 100f);
        // The native MachineBuilder defaults its workable block, including the steam vent decal, to cutout.
        for (var definition : FabricRegistryBootstrap.MACHINES) {
            BlockRenderLayerMap.INSTANCE.putBlock(definition.getBlock(), RenderType.cutout());
        }
        GTFabric.LOGGER.info("Keel & Crucible Fabric client bootstrap");
    }

    /** F05 injection marker; GTModelLoading owns the per-reload model and atlas lifecycle. */
    public static void onModelsReloading() {
        if (MODEL_RELOAD_SEEN.compareAndSet(false, true)) {
            GTFabric.LOGGER.info("Keel & Crucible Fabric client model reload hook applied");
        }
    }
}
