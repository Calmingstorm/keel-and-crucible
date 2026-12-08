package com.gregtechceu.gtceu.fabric.client.model;

import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;

/** Applies NeoForge element/face light and AO without changing the original geometry or tint index. */
final class PipeModelMetadata {

    private PipeModelMetadata() {}

    static UnbakedModel read(JsonObject json, Function<ResourceLocation, JsonObject> raw) {
        BlockModel model = BlockModel.fromString(json.toString());
        List<Map<Direction, FaceData>> data = faceData(json, raw);
        if (data.stream().allMatch(Map::isEmpty)) return model;
        return new Decorated(model, data);
    }

    static boolean hasFaceData(@Nullable JsonObject json, Function<ResourceLocation, JsonObject> raw) {
        return faceData(json, raw).stream().anyMatch(map -> !map.isEmpty());
    }

    private static List<Map<Direction, FaceData>> faceData(@Nullable JsonObject json,
                                                           Function<ResourceLocation, JsonObject> raw) {
        Set<ResourceLocation> visited = new HashSet<>();
        FaceData defaults = null;
        while (json != null) {
            if (defaults == null) defaults = FaceData.read(json, null);
            if (json.has("elements")) {
                JsonArray list = GsonHelper.getAsJsonArray(json, "elements");
                if (!list.isEmpty()) {
                    List<Map<Direction, FaceData>> data = new ArrayList<>();
                    for (var value : list) {
                        JsonObject element = value.getAsJsonObject();
                        FaceData inherited = FaceData.read(element, defaults);
                        Map<Direction, FaceData> faces = new EnumMap<>(Direction.class);
                        for (var face : GsonHelper.getAsJsonObject(element, "faces").entrySet()) {
                            Direction side = Direction.byName(face.getKey());
                            FaceData props = FaceData.read(face.getValue().getAsJsonObject(), inherited);
                            if (side != null && props != null) faces.put(side, props);
                        }
                        data.add(Map.copyOf(faces));
                    }
                    return List.copyOf(data);
                }
            }
            if (!json.has("parent")) break;
            ResourceLocation parent = ResourceLocation.tryParse(GsonHelper.getAsString(json, "parent"));
            if (parent == null || !visited.add(parent)) break;
            json = raw.apply(parent);
        }
        return List.of();
    }

    static BlendMode blend(String name) {
        return switch (name) {
            case "minecraft:solid", "solid" -> BlendMode.SOLID;
            case "minecraft:cutout", "cutout" -> BlendMode.CUTOUT;
            case "minecraft:cutout_mipped", "cutout_mipped" -> BlendMode.CUTOUT_MIPPED;
            case "minecraft:translucent", "translucent", "minecraft:tripwire", "tripwire" -> BlendMode.TRANSLUCENT;
            default -> BlendMode.DEFAULT;
        };
    }

    static void material(MutableQuadView quad, BlendMode layer, @Nullable FaceData data) {
        var finder = RendererAccess.INSTANCE.getRenderer().materialFinder().copyFrom(quad.material()).blendMode(layer);
        if (data != null) {
            if (data.ao() != null) finder.ambientOcclusion(data.ao() ? TriState.TRUE : TriState.FALSE);
            if (data.block() == 15 && data.sky() == 15) finder.emissive(true);
            for (int i = 0; i < 4; i++) {
                int light = quad.lightmap(i);
                quad.lightmap(i, LightTexture.pack(Math.max(LightTexture.block(light), data.block()),
                        Math.max(LightTexture.sky(light), data.sky())));
                quad.color(i, CoverModels.multiply(quad.color(i), data.color()));
            }
        }
        quad.material(finder.find());
    }

    private record FaceData(@Nullable Boolean ao, int block, int sky, int color) {

        static @Nullable FaceData read(JsonObject json, @Nullable FaceData fallback) {
            if (!json.has("neoforge_data")) return fallback;
            JsonObject data = GsonHelper.getAsJsonObject(json, "neoforge_data");
            Boolean ao = data.has("ambient_occlusion") ? GsonHelper.getAsBoolean(data, "ambient_occlusion") : null;
            int block = Mth.clamp(GsonHelper.getAsInt(data, "block_light", 0), 0, 15);
            int sky = Mth.clamp(GsonHelper.getAsInt(data, "sky_light", 0), 0, 15);
            int color = -1;
            if (data.has("color")) {
                var entry = data.getAsJsonPrimitive("color");
                color = entry.isString() ? (int) Long.decode(entry.getAsString()).longValue() : entry.getAsInt();
            }
            return new FaceData(ao, block, sky, color);
        }
    }

    private record Decorated(BlockModel model, List<Map<Direction, FaceData>> metadata) implements UnbakedModel {

        @Override
        public Collection<ResourceLocation> getDependencies() {
            return model.getDependencies();
        }

        @Override
        public void resolveParents(Function<ResourceLocation, UnbakedModel> resolver) {
            model.resolveParents(resolver);
        }

        @Override
        public BakedModel bake(ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state) {
            BakedModel base = model.bake(baker, sprites, state);
            var elements = model.getElements();
            if (base == null || elements.size() != metadata.size()) return base;
            FaceBakery bakery = new FaceBakery();
            List<StyledQuad> styled = new ArrayList<>();
            for (int i = 0; i < elements.size(); i++) {
                var element = elements.get(i);
                for (var entry : metadata.get(i).entrySet()) {
                    Direction side = entry.getKey();
                    var face = element.faces.get(side);
                    if (face == null) continue;
                    TextureAtlasSprite sprite = sprites.apply(model.getMaterial(face.texture()));
                    BakedQuad baked = bakery.bakeQuad(element.from, element.to, face, sprite, side, state,
                            element.rotation, element.shade);
                    Direction cull = face.cullForDirection() == null ? null :
                            Direction.rotate(state.getRotation().getMatrix(), face.cullForDirection());
                    styled.add(new StyledQuad(baked, cull, entry.getValue()));
                }
            }
            return styled.isEmpty() ? base : new StyledModel(base, List.copyOf(styled));
        }
    }

    private record StyledQuad(BakedQuad quad, @Nullable Direction cull, FaceData data) {

        boolean matches(MutableQuadView rendered) {
            if (rendered.cullFace() != cull || rendered.colorIndex() != quad.getTintIndex()) return false;
            int[] vertices = quad.getVertices();
            for (int i = 0; i < 4; i++) {
                int index = i * FaceBakery.VERTEX_INT_SIZE;
                if (Float.floatToIntBits(rendered.x(i)) != vertices[index] ||
                        Float.floatToIntBits(rendered.y(i)) != vertices[index + 1] ||
                        Float.floatToIntBits(rendered.z(i)) != vertices[index + 2] ||
                        Float.floatToIntBits(rendered.u(i)) != vertices[index + FaceBakery.UV_INDEX] ||
                        Float.floatToIntBits(rendered.v(i)) != vertices[index + FaceBakery.UV_INDEX + 1]) return false;
            }
            return true;
        }
    }

    private static final class StyledModel extends CoverModels.Delegate {

        private final List<StyledQuad> styled;

        private StyledModel(BakedModel base, List<StyledQuad> styled) {
            super(base);
            this.styled = styled;
        }

        private boolean apply(MutableQuadView quad) {
            for (StyledQuad candidate : styled) {
                if (candidate.matches(quad)) {
                    material(quad, quad.material().blendMode(), candidate.data());
                    break;
                }
            }
            return true;
        }

        @Override
        public void emitBlockQuads(BlockAndTintGetter view, BlockState state, BlockPos pos,
                                   Supplier<RandomSource> random, RenderContext context) {
            context.pushTransform(this::apply);
            try {
                CoverModels.emitBlock(base, view, state, pos, random, context);
            } finally {
                context.popTransform();
            }
        }

        @Override
        public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
            context.pushTransform(this::apply);
            try {
                CoverModels.emitItem(base, stack, random, context);
            } finally {
                context.popTransform();
            }
        }
    }
}
