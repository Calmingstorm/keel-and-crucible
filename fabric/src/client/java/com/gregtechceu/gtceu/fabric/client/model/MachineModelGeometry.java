package com.gregtechceu.gtceu.fabric.client.model;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** Retains the face metadata that vanilla drops when deserializing an inherited BlockModel. */
record MachineModelGeometry(@Nullable JsonArray elements, BlendMode blend) {

    private static final ResourceLocation VOID_SPRITE = ResourceLocation.fromNamespaceAndPath("gtceu", "block/void");
    private static final float LAYER_STEP = 1.0F / 1024.0F;
    private static final FaceBakery FACE_BAKERY = new FaceBakery();

    static MachineModelGeometry read(@Nullable JsonObject model, Function<ResourceLocation, JsonObject> rawModel) {
        JsonArray elements = null;
        String layer = null;
        Set<ResourceLocation> visited = new HashSet<>();
        while (model != null) {
            if (elements == null && model.has("elements")) {
                JsonArray own = GsonHelper.getAsJsonArray(model, "elements");
                // Vanilla inherits elements when the child has no elements or specifies an empty array.
                if (!own.isEmpty()) elements = own;
            }
            if (layer == null) layer = GsonHelper.getAsString(model, "render_type", null);
            if ((elements != null && layer != null) || !model.has("parent")) break;
            ResourceLocation parent = ResourceLocation.parse(GsonHelper.getAsString(model, "parent"));
            if (!visited.add(parent)) throw new JsonParseException("Circular machine model parent: " + parent);
            model = rawModel.apply(parent);
        }
        BlendMode blend = switch (layer == null ? "" : ResourceLocation.parse(layer).getPath()) {
            case "solid" -> BlendMode.SOLID;
            case "cutout" -> BlendMode.CUTOUT;
            case "cutout_mipped" -> BlendMode.CUTOUT_MIPPED;
            case "translucent", "translucent_moving_block", "tripwire" -> BlendMode.TRANSLUCENT;
            default -> BlendMode.DEFAULT;
        };
        return new MachineModelGeometry(elements, blend);
    }

    List<Face> bake(BlockModel model, ModelState state, Function<Material, TextureAtlasSprite> sprites,
                    @Nullable Renderer renderer) {
        return bake(model, state, sprites, renderer, 0);
    }

    List<Face> bake(BlockModel model, ModelState state, Function<Material, TextureAtlasSprite> sprites,
                    @Nullable Renderer renderer, int depthOffset) {
        List<Face> faces = new ArrayList<>();
        List<BlockElement> bakedElements = model.getElements();
        for (int i = 0; i < bakedElements.size(); i++) {
            BlockElement element = bakedElements.get(i);
            JsonObject data = elements != null && i < elements.size() ? elements.get(i).getAsJsonObject() :
                    new JsonObject();
            JsonObject faceData = GsonHelper.getAsJsonObject(data, "faces", new JsonObject());
            for (var entry : element.faces.entrySet()) {
                Direction direction = entry.getKey();
                BlockElementFace face = entry.getValue();
                Material texture = model.getMaterial(face.texture());
                if (texture.texture().equals(VOID_SPRITE)) continue;
                JsonObject faceJson = GsonHelper.getAsJsonObject(faceData, direction.getSerializedName(),
                        new JsonObject());
                Metadata metadata = Metadata.read(data, faceJson, face);
                Direction cull = face.cullForDirection() == null ? null :
                        Direction.rotate(state.getRotation().getMatrix(), face.cullForDirection());
                // FaceBakery temporarily changes UVs. Copy them so inherited elements may bake independently.
                BlockElementFace bakeFace = new BlockElementFace(face.cullForDirection(), face.tintIndex(), face.texture(),
                        new BlockFaceUV(face.uv().uvs.clone(), face.uv().rotation));
                BakedQuad quad = FACE_BAKERY.bakeQuad(element.from, element.to, bakeFace, sprites.apply(texture),
                        direction, state, element.rotation, element.shade && !metadata.emissive());
                int rank = metadata.depthRank() == 0 && metadata.emissive() ? 4 : metadata.depthRank();
                offset(quad, rank + depthOffset);
                BlendMode faceBlend = rank > 0 && (blend == BlendMode.DEFAULT || blend == BlendMode.SOLID) ?
                        BlendMode.CUTOUT : blend;
                RenderMaterial material = renderer == null ? null : renderer.materialFinder().blendMode(faceBlend)
                        .emissive(metadata.emissive())
                        .ambientOcclusion(!metadata.ambientOcclusion() || metadata.emissive() ||
                                !model.hasAmbientOcclusion() ? TriState.FALSE : TriState.DEFAULT)
                        .find();
                faces.add(new Face(quad, cull, material, metadata.light()));
            }
        }
        return List.copyOf(faces);
    }

    boolean needsFabricPass() {
        if (blend != BlendMode.DEFAULT) return true;
        if (elements == null) return false;
        for (var value : elements) {
            var element = value.getAsJsonObject();
            if (element.has("neoforge_data") || element.has("gtceu:face_layer")) return true;
            for (var face : GsonHelper.getAsJsonObject(element, "faces", new JsonObject()).entrySet()) {
                var properties = face.getValue().getAsJsonObject();
                if (properties.has("neoforge_data") || properties.has("gtceu:face_layer")) return true;
            }
        }
        return false;
    }

    private static void offset(BakedQuad quad, int layer) {
        if (layer == 0) return;
        Direction direction = quad.getDirection();
        int axis = switch (direction.getAxis()) {
            case X -> 0;
            case Y -> 1;
            case Z -> 2;
        };
        float offset = layer * LAYER_STEP * direction.getAxisDirection().getStep();
        int stride = FaceBakery.VERTEX_INT_SIZE;
        int[] vertices = quad.getVertices();
        for (int i = axis; i < vertices.length; i += stride) {
            // Preserve recessed and inset model geometry instead of moving it to the outer block boundary.
            vertices[i] = Float.floatToRawIntBits(Float.intBitsToFloat(vertices[i]) + offset);
        }
    }

    record Face(BakedQuad quad, @Nullable Direction cull, @Nullable RenderMaterial material, int light) {

        void emit(QuadEmitter emitter, int paintColor) {
            emitter.fromVanilla(quad, material, cull);
            if (light != 0) emitter.lightmap(light, light, light, light);
            if (paintColor != -1 && (quad.getTintIndex() == 1 || quad.getTintIndex() == -111)) {
                int argb = 0xff000000 | paintColor;
                emitter.color(argb, argb, argb, argb).colorIndex(-1);
            }
            emitter.emit();
        }
    }

    private record Metadata(int depthRank, boolean emissive, boolean ambientOcclusion, int light) {

        static Metadata read(JsonObject element, JsonObject face, BlockElementFace modelFace) {
            String layer = GsonHelper.getAsString(face, "gtceu:face_layer",
                    GsonHelper.getAsString(element, "gtceu:face_layer", ""));
            int rank = switch (layer) {
                case "machine_face" -> 1;
                case "machine_detail" -> 2;
                case "machine_content" -> 3;
                case "emissive" -> 4;
                case "cover" -> 5;
                case "cover_emissive" -> 6;
                default -> 0;
            };
            JsonObject elementLight = GsonHelper.getAsJsonObject(element, "neoforge_data", new JsonObject());
            JsonObject faceLight = GsonHelper.getAsJsonObject(face, "neoforge_data", elementLight);
            int block = Math.clamp(GsonHelper.getAsInt(faceLight, "block_light", 0), 0, 15);
            int sky = Math.clamp(GsonHelper.getAsInt(faceLight, "sky_light", 0), 0, 15);
            boolean glow = rank == 4 || rank == 6 || modelFace.tintIndex() < -100 || (block == 15 && sky == 15);
            // Canonical generated models mark item/fullbright faces with a negative sentinel even without metadata.
            if (rank == 0 && modelFace.tintIndex() < -100) rank = 4;
            return new Metadata(rank, glow, GsonHelper.getAsBoolean(faceLight, "ambient_occlusion", true),
                    LightTexture.pack(block, sky));
        }
    }
}
