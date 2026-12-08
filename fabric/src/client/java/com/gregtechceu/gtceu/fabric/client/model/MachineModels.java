package com.gregtechceu.gtceu.fabric.client.model;

import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import com.gregtechceu.gtceu.fabric.render.BlockRenderSnapshot;

import com.mojang.math.Transformation;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockModel;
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
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Loads K&C machine geometry and state selectors using Fabric's model-bake boundary. */
final class MachineModels {

    private MachineModels() {}

    static UnbakedModel read(JsonObject json) {
        return read(json, id -> null);
    }

    static UnbakedModel read(JsonObject json, Function<ResourceLocation, JsonObject> rawModel) {
        ResourceLocation machineId = ResourceLocation.parse(GsonHelper.getAsString(json, "machine"));
        BlockModel display = BlockModel.fromString(json.toString());
        var variants = new ArrayList<Selection>();
        var parts = new ArrayList<Selection>();
        if (json.has("variants")) {
            for (var entry : GsonHelper.getAsJsonObject(json, "variants").entrySet()) {
                variants.add(new Selection(MachineModelConditions.variant(entry.getKey()), choices(entry.getValue(), rawModel)));
            }
        }
        if (json.has("multipart")) {
            for (JsonElement element : GsonHelper.getAsJsonArray(json, "multipart")) {
                JsonObject part = GsonHelper.convertToJsonObject(element, "machine multipart part");
                Predicate<Map<String, String>> condition = part.has("when") ?
                        MachineModelConditions.multipart(GsonHelper.getAsJsonObject(part, "when")) : state -> true;
                parts.add(new Selection(condition, choices(part.get("apply"), rawModel)));
            }
        }
        if (variants.isEmpty() && parts.isEmpty()) {
            throw new JsonParseException("Machine model " + machineId + " needs variants or multipart");
        }
        return new MachineUnbaked(display, List.copyOf(variants), List.copyOf(parts),
                FabricRegistryBootstrap.MACHINES.get(machineId));
    }

    private static List<Choice> choices(@Nullable JsonElement value, Function<ResourceLocation, JsonObject> rawModel) {
        if (value == null) throw new JsonParseException("Missing machine variant/apply model");
        var choices = new ArrayList<Choice>();
        long totalWeight = 0;
        for (JsonElement element : value.isJsonArray() ? value.getAsJsonArray().asList() : List.of(value)) {
            JsonObject variant = GsonHelper.convertToJsonObject(element, "machine variant");
            JsonElement model = variant.get("model");
            ResourceLocation reference = null;
            BlockModel inline = null;
            JsonObject geometry;
            if (GsonHelper.isStringValue(variant, "model")) {
                reference = ResourceLocation.parse(GsonHelper.getAsString(variant, "model"));
                geometry = rawModel.apply(reference);
            } else {
                geometry = GsonHelper.convertToJsonObject(model, "model");
                inline = BlockModel.fromString(geometry.toString());
            }
            int x = readAngle(variant, "x");
            int y = readAngle(variant, "y");
            int z = readAngle(variant, "gtceu:z");
            int weight = GsonHelper.getAsInt(variant, "weight", 1);
            totalWeight += weight;
            if (weight < 1 || totalWeight > Integer.MAX_VALUE) {
                throw new JsonParseException("Invalid machine variant weight: " + weight);
            }
            choices.add(new Choice(reference, inline, MachineModelGeometry.read(geometry, rawModel),
                    rotation(x, y, z), GsonHelper.getAsBoolean(variant, "uvlock", false), weight));
        }
        if (choices.isEmpty()) throw new JsonParseException("Empty machine variant array");
        return List.copyOf(choices);
    }

    private static int readAngle(JsonObject variant, String key) {
        int angle = GsonHelper.getAsInt(variant, key, 0);
        if (angle < 0 || angle >= 360 || angle % 90 != 0) {
            throw new JsonParseException("Invalid machine variant rotation " + key + "=" + angle);
        }
        return angle;
    }

    private static Transformation rotation(int x, int y, int z) {
        if (z == 0) return BlockModelRotation.by(x, y).getRotation();
        return new Transformation(null, new Quaternionf().rotateYXZ(-y * Mth.DEG_TO_RAD, -x * Mth.DEG_TO_RAD,
                -z * Mth.DEG_TO_RAD), null, null);
    }

    private record Rotation(Transformation getRotation, boolean isUvLocked) implements ModelState {}

    private record Choice(@Nullable ResourceLocation reference, @Nullable BlockModel inline, MachineModelGeometry geometry,
                          Transformation rotation, boolean uvLock, int weight) {

        void dependencies(Set<ResourceLocation> dependencies) {
            if (inline != null) dependencies.addAll(inline.getDependencies());
            if (reference != null) dependencies.add(reference);
        }

        BakedChoice bake(ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, Rotation outer,
                         @Nullable Renderer renderer) {
            ModelState transform = new Rotation(outer.getRotation().compose(rotation), uvLock || outer.isUvLocked());
            UnbakedModel source = inline != null ? inline : baker.getModel(reference);
            if (source instanceof BlockModel block && !block.getElements().isEmpty()) {
                return new BakedChoice(geometry.bake(block, transform, sprites, renderer), null,
                        sprites.apply(block.getMaterial("particle")), weight);
            }
            BakedModel baked = reference != null ? baker.bake(reference, transform) : source.bake(baker, sprites, transform);
            if (baked == null) baked = baker.bake(ModelBakery.MISSING_MODEL_LOCATION, BlockModelRotation.X0_Y0);
            return new BakedChoice(List.of(), baked, baked.getParticleIcon(), weight);
        }
    }

    private record Selection(Predicate<Map<String, String>> condition, List<Choice> choices) {

        BakedSelection bake(ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, Rotation transform,
                            @Nullable Renderer renderer) {
            var baked = choices.stream().map(choice -> choice.bake(baker, sprites, transform, renderer)).toList();
            return new BakedSelection(condition, baked, choices.stream().mapToInt(Choice::weight).sum());
        }
    }

    private record MachineUnbaked(BlockModel display, List<Selection> variants, List<Selection> parts,
                                  @Nullable MachineDefinition definition)
            implements UnbakedModel {

        @Override
        public Collection<ResourceLocation> getDependencies() {
            Set<ResourceLocation> dependencies = new LinkedHashSet<>(display.getDependencies());
            for (Selection selection : variants) {
                selection.choices().forEach(choice -> choice.dependencies(dependencies));
            }
            for (Selection selection : parts) {
                selection.choices().forEach(choice -> choice.dependencies(dependencies));
            }
            return dependencies;
        }

        @Override
        public void resolveParents(Function<ResourceLocation, UnbakedModel> resolver) {
            display.resolveParents(resolver);
            for (Selection selection : variants) {
                selection.choices().forEach(choice -> resolveChoice(choice, resolver));
            }
            for (Selection selection : parts) {
                selection.choices().forEach(choice -> resolveChoice(choice, resolver));
            }
        }

        private static void resolveChoice(Choice choice, Function<ResourceLocation, UnbakedModel> resolver) {
            if (choice.inline() != null) choice.inline().resolveParents(resolver);
            else resolver.apply(choice.reference()).resolveParents(resolver);
        }

        @Override
        public BakedModel bake(ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state) {
            BakedModel base = display.bake(baker, sprites, state);
            BakedModel missing = baker.bake(ModelBakery.MISSING_MODEL_LOCATION, BlockModelRotation.X0_Y0);
            Renderer renderer = RendererAccess.INSTANCE.getRenderer();
            List<Orientation> orientations = new ArrayList<>(4);
            for (int roll = 0; roll < 360; roll += 90) {
                Rotation transform = new Rotation(state.getRotation().compose(rotation(0, 0, roll)), state.isUvLocked());
                orientations.add(new Orientation(
                        variants.stream().map(variant -> variant.bake(baker, sprites, transform, renderer)).toList(),
                        parts.stream().map(part -> part.bake(baker, sprites, transform, renderer)).toList()));
            }
            TextureAtlasSprite particle = display.hasTexture("particle") ? sprites.apply(display.getMaterial("particle")) :
                    orientations.getFirst().particle(missing);
            BakedModel baked = new MachineBaked(base, missing, renderer == null, List.copyOf(orientations),
                    state.getRotation(), particle, definition);
            return renderer == null ? baked : PipeModels.wrapCovers(baked, sprites);
        }
    }

    private record BakedChoice(List<MachineModelGeometry.Face> faces, @Nullable BakedModel delegate,
                               TextureAtlasSprite particle, int weight) {}

    private record BakedSelection(Predicate<Map<String, String>> condition, List<BakedChoice> choices, int totalWeight) {

        BakedChoice pick(long seed) {
            if (choices.size() == 1) return choices.getFirst();
            int roll = RandomSource.create(seed).nextInt(totalWeight);
            for (BakedChoice choice : choices) {
                if (roll < choice.weight()) return choice;
                roll -= choice.weight();
            }
            throw new IllegalStateException("Invalid baked machine model weights");
        }
    }

    private record Orientation(List<BakedSelection> variants, List<BakedSelection> parts) {

        @Nullable
        BakedSelection variant(Map<String, String> properties) {
            for (BakedSelection selection : variants) {
                if (selection.condition().test(properties)) return selection;
            }
            return null;
        }

        TextureAtlasSprite particle(BakedModel missing) {
            Map<String, String> defaults = Map.of();
            BakedSelection variant = variant(defaults);
            if (variant != null) return variant.choices().getFirst().particle();
            for (BakedSelection part : parts) {
                if (part.condition().test(defaults)) return part.choices().getFirst().particle();
            }
            if (!variants.isEmpty()) return variants.getFirst().choices().getFirst().particle();
            return missing.getParticleIcon();
        }
    }

    // Keep the Fabric renderer interface explicit in the production classfile.
    private static final class MachineBaked extends ForwardingBakedModel implements FabricBakedModel {

        private static final List<Direction> ROLLED_UP = List.of(Direction.UP, Direction.EAST, Direction.DOWN, Direction.WEST);

        private final BakedModel missing;
        private final boolean vanillaFallback;
        private final List<Orientation> orientations;
        private final Transformation outerRotation;
        private final TextureAtlasSprite particle;
        private final @Nullable MachineDefinition definition;

        MachineBaked(BakedModel display, BakedModel missing, boolean vanillaFallback, List<Orientation> orientations,
                     Transformation outerRotation, TextureAtlasSprite particle, @Nullable MachineDefinition definition) {
            super(display);
            this.missing = missing;
            this.vanillaFallback = vanillaFallback;
            this.orientations = orientations;
            this.outerRotation = outerRotation;
            this.particle = particle;
            this.definition = definition;
        }

        @Override
        public boolean isVanillaAdapter() {
            return vanillaFallback;
        }

        @Override
        public TextureAtlasSprite getParticleIcon() {
            return particle;
        }

        private Orientation orientation(@Nullable BlockState state) {
            if (state != null) {
                for (var property : state.getProperties()) {
                    if (!property.getName().equals("upwards_facing") || !(state.getValue(property) instanceof Direction up)) {
                        continue;
                    }
                    // Vanilla reads X/Y but ignores the generated `gtceu:z`. Match the actual up direction against
                    // the four local quarter-rolls before the baked X/Y.
                    var matrix = outerRotation.getMatrix();
                    for (int roll = 0; roll < ROLLED_UP.size(); roll++) {
                        if (Direction.rotate(matrix, ROLLED_UP.get(roll)) == up) return orientations.get(roll);
                    }
                    break;
                }
                if (definition != null && state.is(definition.getBlock()) &&
                        definition.rotationState() == RotationState.ALL &&
                        state.getValue(definition.rotationState().property) == Direction.UP) {
                    // The native non-extended UP blockstate uses X=270 plus Z=180. Vanilla drops gtceu:z.
                    return orientations.get(2);
                }
            }
            return orientations.getFirst();
        }

        private Map<String, String> properties(@Nullable BlockState state, Map<String, String> snapshot) {
            if (definition == null || (state != null && !state.is(definition.getBlock()))) return snapshot;
            // Synchronized immutable blockstate drives these machines. No BE packet or extra invalidation needed.
            return state == null ? definition.render().properties(false) : definition.render().properties(state);
        }

        @Override
        public void emitBlockQuads(BlockAndTintGetter view, BlockState state, BlockPos pos,
                                   Supplier<RandomSource> random, RenderContext context) {
            BlockRenderSnapshot data = RenderSnapshots.get(view, pos);
            emit(orientation(state), properties(state, data.properties()), random, choice -> {
                if (choice.delegate() != null) choice.delegate().emitBlockQuads(view, state, pos, random, context);
                for (var face : choice.faces()) face.emit(context.getEmitter(), data.paintColor());
            }, () -> missing.emitBlockQuads(view, state, pos, random, context));
        }

        @Override
        public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
            emit(orientations.getFirst(), properties(null, Map.of()), random, choice -> {
                if (choice.delegate() != null) choice.delegate().emitItemQuads(stack, random, context);
                for (var face : choice.faces()) face.emit(context.getEmitter(), -1);
            }, () -> missing.emitItemQuads(stack, random, context));
        }

        private void emit(Orientation orientation, Map<String, String> state, Supplier<RandomSource> random,
                          Consumer<BakedChoice> emit, Runnable emitMissing) {
            long seed = random.get().nextLong();
            BakedSelection variant = orientation.variant(state);
            boolean matched = false;
            for (BakedSelection part : orientation.parts()) {
                if (part.condition().test(state)) {
                    emit.accept(part.pick(seed));
                    matched = true;
                }
            }
            if (variant != null) emit.accept(variant.pick(seed));
            else if (!matched && orientation.parts().isEmpty()) emitMissing.run();
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction cull, RandomSource random) {
            List<BakedQuad> quads = new ArrayList<>();
            emit(orientation(state), properties(state, Map.of()), () -> random, choice -> {
                if (choice.delegate() != null) quads.addAll(choice.delegate().getQuads(state, cull, random));
                for (var face : choice.faces()) {
                    if (face.cull() == cull) quads.add(face.quad());
                }
            }, () -> quads.addAll(missing.getQuads(state, cull, random)));
            return quads;
        }
    }
}
