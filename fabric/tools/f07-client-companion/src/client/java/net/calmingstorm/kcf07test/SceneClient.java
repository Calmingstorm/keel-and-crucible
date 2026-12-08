package net.calmingstorm.kcf07test;

import com.gregtechceu.gtceu.fabric.client.model.MaterialTintRegistration;
import com.gregtechceu.gtceu.fabric.client.model.RenderSnapshots;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.WrapperBakedModel;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.StringJoiner;

public final class SceneClient implements ClientModInitializer {
    private boolean verifiedItems;

    @Override public void onInitializeClient() {
        BerFixtureClient.install();
        K11ItemFixtureClient.register();
        K11BloomFixture.install();
        MaterialTintRegistration.registerBlock(MaterialTintRegistration.pipeBlock(0xffffff, false,
                (level, pos) -> RenderSnapshots.get(level, pos).paintColor()), Scene.PIPE);
        Scene.onClientSnapshot = entity -> {
            if (entity.getLevel() instanceof ClientLevel level) {
                RenderSnapshots.invalidate(level, entity.getBlockPos());
                Scene.LOG.info("F07 client snapshot {} {}", entity.getBlockPos().toShortString(), entity.mode());
                var baked = Minecraft.getInstance().getBlockRenderer().getBlockModel(entity.getBlockState());
                var viewSnapshot = RenderSnapshots.get(level, entity.getBlockPos());
                Scene.LOG.info("F07 client render probe {} mode={} model={} vanilla={} snapshotIdentity={}/{} active={} connections={} blocked={} covers={}",
                        entity.getBlockPos().toShortString(), entity.mode(), modelChain(baked),
                        ((FabricBakedModel) baked).isVanillaAdapter(), entity.getRenderData() == entity.renderSnapshot(),
                        viewSnapshot == entity.renderSnapshot(), viewSnapshot.properties().get("recipe_logic_status"),
                        viewSnapshot.connections(), viewSnapshot.blockedConnections(), viewSnapshot.covers().keySet());
            }
        };
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override public ResourceLocation getFabricId() { return Scene.id("reload_witness"); }
            @Override public void onResourceManagerReload(ResourceManager resourceManager) {
                Scene.LOG.info("F07 client resources reloaded");
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (verifiedItems || client.getOverlay() != null) return;
            for (Item item : new Item[] { Scene.EBF_ITEM, Scene.PIPE_ITEM, Scene.FACADE_ITEM }) {
                var model = client.getItemRenderer().getModel(new ItemStack(item), null, null, 0);
                // A resolving alias with a missing child can still fall back to the missing model.
                if (model == client.getModelManager().getMissingModel()) {
                    throw new IllegalStateException("Missing baked F07 scene item: " + item);
                }
            }
            Scene.LOG.info("F07 scene machine item alias, duct item and facade item models baked");
            verifiedItems = true;
        });
    }

    private static String modelChain(BakedModel model) {
        var names = new StringJoiner(" → ");
        for (int i = 0; i < 8 && model != null; i++) {
            names.add(model.getClass().getName());
            if (!(model instanceof WrapperBakedModel wrapper)) break;
            var next = wrapper.getWrappedModel();
            if (next == model) break;
            model = next;
        }
        return names.toString();
    }
}
