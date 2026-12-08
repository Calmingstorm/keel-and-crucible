package com.gregtechceu.gtceu.fabric.client.model;

import com.gregtechceu.gtceu.common.data.GTMaterialBlocks;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Function;

/** Translates the native storage icon's ordered solid and translucent cube layers to Fabric quads. */
public final class StorageMaterialModels {
    static final String LOADER = "gtceu:storage_material";

    private StorageMaterialModels() {}

    public static void register() {
        for (var binding : GTMaterialBlocks.entries()) {
            var block = binding.block();
            GTModelLoading.addGeneratedMaterialBlock(BuiltInRegistries.BLOCK.getKey(block), block,
                    block.material.getMaterialIconSet(), block.tagPrefix.materialIconType());
            MaterialTintRegistration.registerBlock((state, level, pos, layer) -> block.material.getLayerARGB(layer), block);
            MaterialTintRegistration.registerItem((stack, layer) -> block.material.getLayerARGB(layer), binding.item());
        }
    }

    static UnbakedModel read(JsonObject json, Function<ResourceLocation, JsonObject> rawModel) {
        var children = GsonHelper.getAsJsonObject(json, "children");
        List<Layer> layers = new ArrayList<>();
        for (var value : GsonHelper.getAsJsonArray(json, "item_render_order")) {
            var name = value.getAsString();
            var child = GsonHelper.getAsJsonObject(children, name);
            layers.add(new Layer(BlockModel.fromString(child.toString()), MachineModelGeometry.read(child, rawModel)));
        }
        if (layers.size() != 2 || layers.getFirst().geometry().blend() != BlendMode.SOLID ||
                layers.getLast().geometry().blend() != BlendMode.TRANSLUCENT) {
            throw new JsonParseException("Storage material requires a solid base followed by a translucent overlay");
        }
        return new StorageModel(List.copyOf(layers));
    }

    private record Layer(BlockModel model, MachineModelGeometry geometry) {}

    private record StorageModel(List<Layer> layers) implements UnbakedModel {
        @Override
        public Collection<ResourceLocation> getDependencies() {
            var ids = new LinkedHashSet<ResourceLocation>();
            layers.forEach(layer -> ids.addAll(layer.model().getDependencies()));
            return ids;
        }

        @Override
        public void resolveParents(Function<ResourceLocation, UnbakedModel> resolver) {
            layers.forEach(layer -> layer.model().resolveParents(resolver));
        }

        @Override
        public BakedModel bake(ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state) {
            var base = layers.getFirst();
            var overlay = layers.getLast();
            BakedModel vanilla = base.model().bake(baker, sprites, state);
            var renderer = RendererAccess.INSTANCE.getRenderer();
            if (renderer == null) return vanilla;
            var faces = new ArrayList<>(base.geometry().bake(base.model(), state, sprites, renderer));
            faces.addAll(overlay.geometry().bake(overlay.model(), state, sprites, renderer, 1));
            return new LayeredBlockModel(vanilla, List.copyOf(faces));
        }
    }
}
