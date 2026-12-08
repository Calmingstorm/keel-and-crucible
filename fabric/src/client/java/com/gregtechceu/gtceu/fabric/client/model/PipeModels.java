package com.gregtechceu.gtceu.fabric.client.model;

import com.gregtechceu.gtceu.fabric.render.BlockRenderSnapshot;

import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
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

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.math.Transformation;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Native reader for the same parts/restrictors variant lists consumed by the NeoForge pipe loader. */
public final class PipeModels {

    private static final Direction[] DIRECTIONS = Direction.values();
    private static final Set<String> CENTER_NAMES = Set.of("center", "core", "null", "none");
    private static final int ALL_OPEN = 0x3f;
    private static final int ITEM_CONNECTIONS = (1 << Direction.NORTH.get3DDataValue()) |
            (1 << Direction.SOUTH.get3DDataValue());

    private PipeModels() {}

    public static UnbakedModel read(JsonObject json) {
        return read(json, id -> null);
    }

    public static UnbakedModel read(JsonObject json, Function<ResourceLocation, JsonObject> rawModel) {
        Choices center = null;
        Map<Direction, Choices> arms = new EnumMap<>(Direction.class);
        Map<Direction, Choices> restrictors = new EnumMap<>(Direction.class);
        if (json.has("parts")) {
            for (var entry : GsonHelper.getAsJsonObject(json, "parts").entrySet()) {
                Direction side = Direction.byName(entry.getKey());
                if (side != null) {
                    arms.put(side, readChoices(entry.getValue(), rawModel));
                } else if (!CENTER_NAMES.contains(entry.getKey().toLowerCase(Locale.ROOT))) {
                    throw new JsonParseException("Invalid pipe model part specifier " + entry.getKey());
                } else if (center != null) {
                    throw new JsonParseException("Cannot specify more than one center model for a pipe");
                } else {
                    center = readChoices(entry.getValue(), rawModel);
                }
            }
        }
        if (json.has("restrictors")) {
            for (var entry : GsonHelper.getAsJsonObject(json, "restrictors").entrySet()) {
                Direction side = Direction.byName(entry.getKey());
                if (side == null) throw new JsonParseException("Invalid pipe restrictor side " + entry.getKey());
                restrictors.put(side, readChoices(entry.getValue(), rawModel));
            }
        }
        if (center == null) {
            Variant fallback = json.has("parent") || json.has("elements") ? inline(json, rawModel) :
                    new Variant(ModelBakery.MISSING_MODEL_LOCATION, null, BlockModelRotation.X0_Y0.getRotation(),
                            false, 1, BlendMode.DEFAULT);
            center = new Choices(List.of(fallback));
        }
        float thickness = 0;
        for (Direction side : DIRECTIONS) {
            Choices models = restrictors.get(side);
            if (models == null) continue;
            for (Variant model : models.variants()) {
                if (model.id() == null) continue;
                String path = model.id().getPath();
                if (!path.startsWith("block/pipe/restrictor/")) continue;
                int marker = path.lastIndexOf("/thickness_");
                if (marker < 0) continue;
                try {
                    float parsed = Float.parseFloat(path.substring(marker + "/thickness_".length()));
                    if (parsed > 0 && parsed <= 16) thickness = parsed;
                } catch (NumberFormatException ignored) {
                    // Third-party names need not follow the generator naming scheme.
                }
                if (thickness > 0) break;
            }
            if (thickness > 0) break;
        }
        return new Pipe(center, Map.copyOf(arms), Map.copyOf(restrictors), thickness);
    }

    public static UnbakedModel readFacade(JsonObject json) {
        return FacadeModels.read(json);
    }

    public static BakedModel wrapCovers(BakedModel model, Function<Material, TextureAtlasSprite> sprites) {
        return new CoverModels.Wrapped(model, new CoverModels(sprites));
    }

    private static Choices readChoices(JsonElement input, Function<ResourceLocation, JsonObject> rawModel) {
        List<Variant> variants = new ArrayList<>();
        if (input.isJsonArray()) {
            if (input.getAsJsonArray().isEmpty()) throw new JsonParseException("Empty pipe variant array");
            for (JsonElement value : input.getAsJsonArray()) variants.add(readVariant(value, rawModel));
        } else {
            variants.add(readVariant(input, rawModel));
        }
        long weight = variants.stream().mapToLong(Variant::weight).sum();
        if (weight > Integer.MAX_VALUE) throw new JsonParseException("Pipe model weight total is too large");
        return new Choices(List.copyOf(variants));
    }

    private static Variant readVariant(JsonElement input, Function<ResourceLocation, JsonObject> rawModel) {
        if (!input.isJsonObject()) throw new JsonParseException("Expected an object for a pipe variant");
        JsonObject json = input.getAsJsonObject();
        int x = rotation(json, "x");
        int y = rotation(json, "y");
        int z = rotation(json, "gtceu:z");
        Transformation transform = z == 0 ? BlockModelRotation.by(x, y).getRotation() :
                new Transformation(null, new Quaternionf().rotateYXZ(-y * Mth.DEG_TO_RAD,
                        -x * Mth.DEG_TO_RAD, -z * Mth.DEG_TO_RAD), null, null);
        int weight = GsonHelper.getAsInt(json, "weight", 1);
        if (weight < 1) throw new JsonParseException("Pipe variant weight must be positive");
        boolean uvLock = GsonHelper.getAsBoolean(json, "uvlock", false);
        JsonElement source = json.get("model");
        if (source != null && source.isJsonPrimitive() && source.getAsJsonPrimitive().isString()) {
            ResourceLocation id = ResourceLocation.tryParse(source.getAsString());
            if (id == null) throw new JsonParseException("Invalid pipe model resource " + source);
            JsonObject raw = rawModel.apply(id);
            // Keep the referenced model vanilla in the global loader: these same part files can be parents
            // of items. Attach NeoForge-only face data to just the pipe's bake of the referenced model.
            UnbakedModel decorated = raw != null && !raw.has("loader") && PipeModelMetadata.hasFaceData(raw, rawModel) ?
                    PipeModelMetadata.read(raw, rawModel) : null;
            return new Variant(id, decorated, transform, uvLock, weight, blend(raw, rawModel));
        }
        if (source != null && source.isJsonObject()) {
            JsonObject model = source.getAsJsonObject();
            return new Variant(null, PipeModelMetadata.read(model, rawModel), transform, uvLock, weight,
                    blend(model, rawModel));
        }
        throw new JsonParseException("A pipe variant needs a model resource or inline block model");
    }

    private static Variant inline(JsonObject json, Function<ResourceLocation, JsonObject> rawModel) {
        return new Variant(null, PipeModelMetadata.read(json, rawModel), BlockModelRotation.X0_Y0.getRotation(), false,
                1, blend(json, rawModel));
    }

    private static BlendMode blend(@Nullable JsonObject json, Function<ResourceLocation, JsonObject> rawModel) {
        Set<ResourceLocation> visited = new LinkedHashSet<>();
        while (json != null) {
            if (json.has("render_type")) {
                return PipeModelMetadata.blend(GsonHelper.getAsString(json, "render_type"));
            }
            if (!json.has("parent")) break;
            ResourceLocation parent = ResourceLocation.tryParse(GsonHelper.getAsString(json, "parent"));
            if (parent == null || !visited.add(parent)) break;
            json = rawModel.apply(parent);
        }
        return BlendMode.DEFAULT;
    }

    private static int rotation(JsonObject json, String name) {
        int angle = GsonHelper.getAsInt(json, name, 0);
        if (angle < 0 || angle >= 360 || angle % 90 != 0) {
            throw new JsonParseException("Invalid pipe variant rotation " + name + "=" + angle);
        }
        return angle;
    }

    private record Variant(@Nullable ResourceLocation id, @Nullable UnbakedModel inline,
                           Transformation rotation, boolean uvLock, int weight, BlendMode blend) {

        BakedVariant bake(ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState root) {
            ModelState transform = new ModelState() {
                @Override
                public Transformation getRotation() {
                    return root.getRotation().compose(rotation);
                }

                @Override
                public boolean isUvLocked() {
                    return uvLock;
                }
            };
            BakedModel baked = inline != null ? inline.bake(baker, sprites, transform) : baker.bake(id, transform);
            if (baked == null) baked = baker.bake(ModelBakery.MISSING_MODEL_LOCATION, transform);
            return new BakedVariant(baked, weight, blend);
        }
    }

    private record Choices(List<Variant> variants) {

        void collect(Set<ResourceLocation> dependencies) {
            for (Variant variant : variants) {
                if (variant.id() != null) dependencies.add(variant.id());
                if (variant.inline() != null) dependencies.addAll(variant.inline().getDependencies());
            }
        }

        void resolve(Function<ResourceLocation, UnbakedModel> resolver) {
            for (Variant variant : variants) {
                if (variant.inline() != null) variant.inline().resolveParents(resolver);
            }
        }

        BakedChoices bake(ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state) {
            return new BakedChoices(variants.stream().map(variant -> variant.bake(baker, sprites, state)).toList(),
                    variants.stream().mapToInt(Variant::weight).sum());
        }
    }

    private record Pipe(Choices center, Map<Direction, Choices> arms,
                        Map<Direction, Choices> restrictors, float thickness) implements UnbakedModel {

        @Override
        public Collection<ResourceLocation> getDependencies() {
            Set<ResourceLocation> result = new LinkedHashSet<>();
            center.collect(result);
            arms.values().forEach(part -> part.collect(result));
            restrictors.values().forEach(part -> part.collect(result));
            return result;
        }

        @Override
        public void resolveParents(Function<ResourceLocation, UnbakedModel> resolver) {
            center.resolve(resolver);
            arms.values().forEach(part -> part.resolve(resolver));
            restrictors.values().forEach(part -> part.resolve(resolver));
        }

        @Override
        public BakedModel bake(ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state) {
            Map<Direction, BakedChoices> bakedArms = new EnumMap<>(Direction.class);
            Map<Direction, BakedChoices> bakedRestrictors = new EnumMap<>(Direction.class);
            arms.forEach((direction, part) -> bakedArms.put(direction, part.bake(baker, sprites, state)));
            restrictors.forEach((direction, part) -> bakedRestrictors.put(direction, part.bake(baker, sprites, state)));
            BakedChoices bakedCenter = center.bake(baker, sprites, state);
            float coverThickness = thickness > 0 ? Math.min(CoverModels.PLATE_THICKNESS, (16 - thickness) / 32) :
                    CoverModels.PLATE_THICKNESS;
            return new BakedPipe(bakedCenter, bakedArms, bakedRestrictors, new CoverModels(sprites), coverThickness);
        }
    }

    private record BakedVariant(BakedModel model, int weight, BlendMode blend) {}

    private record BakedChoices(List<BakedVariant> variants, int totalWeight) {

        BakedVariant select(RandomSource random) {
            if (variants.size() == 1) return variants.getFirst();
            // WeightedBakedModel selects using abs((int) nextLong()). Handle MIN_VALUE without overflow.
            int index = (int) (Math.abs((long) (int) random.nextLong()) % totalWeight);
            for (BakedVariant variant : variants) {
                index -= variant.weight();
                if (index < 0) return variant;
            }
            throw new AssertionError("Invalid pipe variant weights");
        }
    }

    private static final class BakedPipe extends CoverModels.Delegate {

        private final BakedChoices center;
        private final Map<Direction, BakedChoices> arms;
        private final Map<Direction, BakedChoices> restrictors;
        private final CoverModels coverModels;
        private final float coverThickness;

        private BakedPipe(BakedChoices center, Map<Direction, BakedChoices> arms,
                          Map<Direction, BakedChoices> restrictors, CoverModels coverModels, float coverThickness) {
            super(center.variants().getFirst().model());
            this.center = center;
            this.arms = arms;
            this.restrictors = restrictors;
            this.coverModels = coverModels;
            this.coverThickness = coverThickness;
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random) {
            if (state != null) return center.select(random).model().getQuads(state, side, random);
            List<BakedQuad> result = new ArrayList<>();
            visit(ITEM_CONNECTIONS, 0, part -> result.addAll(part.select(random).model().getQuads(null, side, random)));
            return result;
        }

        @Override
        public void emitBlockQuads(BlockAndTintGetter view, BlockState state, BlockPos pos,
                                   Supplier<RandomSource> random, RenderContext context) {
            BlockRenderSnapshot snapshot = RenderSnapshots.get(view, pos);
            visit(snapshot.connections(), snapshot.blockedConnections(), part -> {
                BakedVariant variant = part.select(random.get());
                BlendMode layer = variant.blend();
                if (layer == BlendMode.DEFAULT) layer = BlendMode.CUTOUT_MIPPED;
                final BlendMode defaultLayer = layer;
                context.pushTransform(quad -> {
                    if (quad.material().blendMode() == BlendMode.DEFAULT) {
                        PipeModelMetadata.material(quad, defaultLayer, null);
                    }
                    return true;
                });
                try {
                    CoverModels.emitBlock(variant.model(), view, state, pos, random, context);
                } finally {
                    context.popTransform();
                }
            });
            coverModels.frame(snapshot, view, pos, context);
            coverModels.covers(snapshot, view, state, pos, random, context, coverThickness);
        }

        @Override
        public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
            visit(ITEM_CONNECTIONS, 0, part -> CoverModels.emitItem(part.select(random.get()).model(), stack, random,
                    context));
        }

        private void visit(int connections, int blocked, Consumer<BakedChoices> consumer) {
            if (connections != ALL_OPEN) consumer.accept(center);
            for (Direction side : DIRECTIONS) {
                int bit = 1 << side.get3DDataValue();
                if ((connections & bit) == 0) continue;
                BakedChoices arm = arms.get(side);
                if (arm != null) consumer.accept(arm);
                if ((blocked & bit) != 0) {
                    BakedChoices restrictor = restrictors.get(side);
                    if (restrictor != null) consumer.accept(restrictor);
                }
            }
        }
    }
}
