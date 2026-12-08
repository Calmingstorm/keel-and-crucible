package com.gregtechceu.gtceu.client.model.machine;

import com.google.gson.JsonObject;
import com.mojang.math.Quadrant;

import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.geometry.UnbakedGeometry;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;

/** 26.3 machine geometry: the casing and the two front overlay variants resolve on each reload. */
public record UnbakedMachineModel(Identifier parent, Identifier casing, Identifier idle,
                                  Identifier working) implements UnbakedModel {

    static UnbakedMachineModel read(JsonObject json) {
        return new UnbakedMachineModel(modelId(json, "parent"), modelId(json, "casing"),
                modelId(json, "idle"), modelId(json, "working"));
    }

    private static Identifier modelId(JsonObject json, String key) {
        return Identifier.parse(GsonHelper.getAsString(json, key));
    }

    @Override
    public void resolveDependencies(Resolver resolver) {
        resolver.markDependency(casing);
        resolver.markDependency(idle);
        resolver.markDependency(working);
    }

    @Override
    public UnbakedGeometry geometry() {
        // Item/model display: deterministic casing and idle front, with the declared parent transforms.
        return (textures, baker, state, name) -> new QuadCollection.Builder()
                .addAll(bakeGeometry(baker, casing, state))
                .addAll(bakeGeometry(baker, idle, state))
                .build();
    }

    private static QuadCollection bakeGeometry(ModelBaker baker, Identifier model, ModelState state) {
        ResolvedModel resolved = baker.getModel(model);
        return resolved.bakeTopGeometry(resolved.getTopTextureSlots(), baker, state);
    }

    Parts bakeParts(ModelBaker baker, Direction front) {
        Quadrant rotation = switch (front) {
            case NORTH -> Quadrant.R0;
            case EAST -> Quadrant.R90;
            case SOUTH -> Quadrant.R180;
            case WEST -> Quadrant.R270;
            default -> throw new IllegalArgumentException("Expected a horizontal machine front: " + front);
        };
        ModelState state = Variant.SimpleModelState.DEFAULT.withY(rotation).asModelState();
        return new Parts(SimpleModelWrapper.bake(baker, casing, state), SimpleModelWrapper.bake(baker, idle, state),
                SimpleModelWrapper.bake(baker, working, state));
    }

    record Parts(BlockStateModelPart casing, BlockStateModelPart idle, BlockStateModelPart working) {}
}
