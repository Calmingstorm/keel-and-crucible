package com.gregtechceu.gtceu.fabric.client.render.item;

import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.block.model.ItemModelGenerator;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;

import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;

/** Stock GT cell JSON, baked against the active pack and rendered from Fabric transfer variant data. */
public final class FluidCellModels {

    private static final Map<Item, Function<ItemStack, FluidVariant>> CONTENTS = new ConcurrentHashMap<>();
    private static final FaceBakery FACES = new FaceBakery();

    private FluidCellModels() {}

    /** Read real synchronized cell content from the stack; return a blank variant for empty/zero amount. */
    public static void registerCell(Item item, Function<ItemStack, FluidVariant> contents) {
        var id = GTItemModels.itemId(item);
        if (CONTENTS.putIfAbsent(item, Objects.requireNonNull(contents, "contents")) != null) {
            throw new IllegalArgumentException("Fluid cell already bound: " + id);
        }
    }

    /** Supports the stock GT cell family, including the glass vial's cover mask. */
    public static UnbakedModel read(JsonObject json) {
        JsonObject normalized = json.deepCopy();
        if (GsonHelper.getAsString(normalized, "parent", "").equals("neoforge:item/default")) {
            // The vanilla parent supplies the same 1.21.1 display transforms and front GUI lighting.
            normalized.addProperty("parent", "minecraft:item/generated");
        }
        JsonObject textures = GsonHelper.getAsJsonObject(normalized, "textures", null);
        if (textures == null) {
            textures = new JsonObject();
            normalized.add("textures", textures);
        }
        textures.addProperty("layer0", "#base");
        var fluid = ResourceLocation.parse(GsonHelper.getAsString(json, "fluid", "minecraft:empty"));
        return new CellUnbaked(BlockModel.fromString(normalized.toString()), fluid,
                GsonHelper.getAsBoolean(json, "cover_is_mask", true),
                GsonHelper.getAsBoolean(json, "apply_fluid_luminosity", true));
    }

    private record CellUnbaked(BlockModel model, ResourceLocation defaultFluid, boolean coverIsMask,
                               boolean fluidLuminosity) implements UnbakedModel {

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
            var shell = new ItemModelGenerator().generateBlockModel(sprites, model);
            var base = shell.bake(baker, model, sprites, state, false);
            var renderer = RendererAccess.INSTANCE.getRenderer();
            if (renderer == null) return base;

            var window = sprite("fluid", sprites);
            var cover = sprite("cover", sprites);
            var coverSprite = coverIsMask ? sprite("base", sprites) : cover;
            var windowQuads = window == null ? List.<BakedQuad>of() : mask(window, state, 1.002f);
            var coverQuads = cover == null || coverSprite == null ? List.<BakedQuad>of() : mask(cover, state, 1.004f);
            var finder = renderer.materialFinder().blendMode(BlendMode.TRANSLUCENT).disableColorIndex(true);
            var ordinary = finder.find();
            var luminous = finder.emissive(true).find();
            var fallback = FluidVariant.of(BuiltInRegistries.FLUID.get(defaultFluid));
            return new CellBaked(base, windowQuads, coverQuads, coverSprite, ordinary, luminous, fallback,
                    fluidLuminosity);
        }

        @Nullable
        private TextureAtlasSprite sprite(String name, Function<Material, TextureAtlasSprite> sprites) {
            if (!model.hasTexture(name)) return null;
            var sprite = sprites.apply(model.getMaterial(name));
            return isMissing(sprite) ? null : sprite;
        }
    }

    private static boolean isMissing(@Nullable TextureAtlasSprite sprite) {
        return sprite == null || MissingTextureAtlasSprite.getLocation().equals(sprite.contents().name());
    }

    private static final class CellBaked extends ForwardingBakedModel implements FabricBakedModel {

        private final List<BakedQuad> window;
        private final List<BakedQuad> cover;
        @Nullable private final TextureAtlasSprite coverSprite;
        private final RenderMaterial ordinary;
        private final RenderMaterial luminous;
        private final FluidVariant fallback;
        private final boolean fluidLuminosity;

        private CellBaked(BakedModel base, List<BakedQuad> window, List<BakedQuad> cover,
                          @Nullable TextureAtlasSprite coverSprite, RenderMaterial ordinary, RenderMaterial luminous,
                          FluidVariant fallback, boolean fluidLuminosity) {
            super(base);
            this.window = window;
            this.cover = cover;
            this.coverSprite = coverSprite;
            this.ordinary = ordinary;
            this.luminous = luminous;
            this.fallback = fallback;
            this.fluidLuminosity = fluidLuminosity;
        }

        @Override
        public boolean isVanillaAdapter() {
            return false;
        }

        @Override
        public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
            super.emitItemQuads(stack, random, context);
            var reader = CONTENTS.get(stack.getItem());
            var variant = reader == null ? fallback : reader.apply(stack);
            if (!window.isEmpty() && variant != null && !variant.isBlank()) {
                var sprite = FluidVariantRendering.getSprite(variant);
                if (!isMissing(sprite)) {
                    var fluid = variant.getFluid();
                    boolean glow = fluidLuminosity && fluid.defaultFluidState().createLegacyBlock().getLightEmission() > 0;
                    int color = fluid == Fluids.LAVA ? 0xFFFF7000 : FluidVariantRendering.getColor(variant);
                    emitLayer(window, sprite, glow ? luminous : ordinary, color, context);
                }
            }
            if (coverSprite != null) emitLayer(cover, coverSprite, ordinary, -1, context);
        }
    }

    private static void emitLayer(List<BakedQuad> quads, TextureAtlasSprite sprite, RenderMaterial material,
                                  int color, RenderContext context) {
        var emitter = context.getEmitter();
        for (var quad : quads) {
            emitter.fromVanilla(quad, material, null);
            var source = quad.getSprite();
            for (int v = 0; v < 4; v++) {
                emitter.uv(v, sprite.getU(source.getUOffset(emitter.u(v))),
                        sprite.getV(source.getVOffset(emitter.v(v))));
                emitter.color(v, color);
            }
            emitter.emit();
        }
    }

    private static List<BakedQuad> mask(TextureAtlasSprite sprite, ModelState state, float depthScale) {
        var depth = state.getRotation().compose(new Transformation(new Matrix4f().scaling(1, 1, depthScale)));
        ModelState layer = new ModelState() {

            @Override public Transformation getRotation() { return depth; }
            @Override public boolean isUvLocked() { return state.isUvLocked(); }
        };
        var contents = sprite.contents();
        int width = contents.width();
        int height = contents.height();
        float dx = 16f / width;
        float dy = 16f / height;
        var pixels = new BitSet(width * height);
        contents.getUniqueFrames().forEach(frame -> {
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    if (!contents.isTransparent(frame, x, y)) pixels.set(y * width + x);
                }
            }
        });
        var result = new ArrayList<BakedQuad>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width;) {
                if (!pixels.get(y * width + x)) {
                    x++;
                    continue;
                }
                int start = x++;
                while (x < width && pixels.get(y * width + x)) x++;
                // A span cannot cover a transparent pixel, including holes and runs touching the right edge.
                var from = new Vector3f(start * dx, 16 - (y + 1) * dy, 7.5f);
                var to = new Vector3f(x * dx, 16 - y * dy, 8.5f);
                float top = y * dy;
                float bottom = (y + 1) * dy;
                face(result, sprite, layer, from, to, Direction.SOUTH, from.x, top, to.x, bottom);
                face(result, sprite, layer, from, to, Direction.NORTH, 16 - to.x, top, 16 - from.x, bottom);
                for (int col = start; col < x; col++) {
                    float left = col * dx;
                    float right = (col + 1) * dx;
                    var a = new Vector3f(left, from.y, from.z);
                    var b = new Vector3f(right, to.y, to.z);
                    if (col == start) face(result, sprite, layer, a, b, Direction.WEST, left, top, right, bottom);
                    if (col == x - 1) face(result, sprite, layer, a, b, Direction.EAST, left, top, right, bottom);
                    if (y == 0 || !pixels.get((y - 1) * width + col)) {
                        face(result, sprite, layer, a, b, Direction.UP, left, top, right, bottom);
                    }
                    if (y == height - 1 || !pixels.get((y + 1) * width + col)) {
                        face(result, sprite, layer, a, b, Direction.DOWN, left, top, right, bottom);
                    }
                }
            }
        }
        return List.copyOf(result);
    }

    private static void face(List<BakedQuad> result, TextureAtlasSprite sprite, ModelState state, Vector3f from,
                             Vector3f to, Direction direction, float u0, float v0, float u1, float v1) {
        var uv = new BlockFaceUV(new float[] { u0, v0, u1, v1 }, 0);
        result.add(FACES.bakeQuad(from, to, new BlockElementFace(null, -1, "#mask", uv),
                sprite, direction, state, null, true));
    }
}
