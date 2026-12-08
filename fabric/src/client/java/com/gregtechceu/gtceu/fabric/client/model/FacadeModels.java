package com.gregtechceu.gtceu.fabric.client.model;

import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.function.Function;
import java.util.function.Supplier;

/** Vanilla source block geometry, flattened against a cover plane while keeping its atlas UVs and tints. */
final class FacadeModels {

    private static final ResourceLocation FACADE_COMPONENT = ResourceLocation.fromNamespaceAndPath("gtceu", "facade");
    private static final float SURFACE_OFFSET = 0.0005f;

    private FacadeModels() {}

    static UnbakedModel read(JsonObject json) {
        BlockModel base = BlockModel.fromString(GsonHelper.getAsJsonObject(json, "default_model").toString());
        return new ItemModel(base);
    }

    static void emitBlockFacade(BlockState facade, Direction side, float thickness, boolean plateVisible,
                                BlockAndTintGetter view, BlockPos pos, RenderContext context) {
        if (!validSource(facade)) return;
        Minecraft client = Minecraft.getInstance();
        BakedModel model = client.getBlockRenderer().getBlockModel(facade);
        if (model.isCustomRenderer()) return;
        BlendMode blend = BlendMode.fromRenderLayer(ItemBlockRenderTypes.getChunkRenderType(facade));
        context.pushTransform(quad -> {
            Direction face = quad.nominalFace();
            if (face != side && (plateVisible || thickness == 0)) return false;
            if (!flatten(quad, face, side, thickness, thickness == 0 && !facade.canOcclude())) return false;
            quad.cullFace(face == side ? side : null);
            if (quad.material().blendMode() == BlendMode.DEFAULT) PipeModelMetadata.material(quad, blend, null);
            CoverModels.tint(quad, index -> client.getBlockColors().getColor(facade, view, pos, index));
            return true;
        });
        try {
            CoverModels.emitBlock(model, view, facade, pos, CoverModels.random(facade.getSeed(pos)), context);
        } finally {
            context.popTransform();
        }
    }

    private static boolean validSource(BlockState state) {
        // This is also the canonical facade item's eligibility check. Most importantly it prevents a facade
        // model from feeding the holder's attachment back into itself through another cover-bearing model.
        return !state.hasBlockEntity() && state.getRenderShape() == RenderShape.MODEL;
    }

    private static boolean flatten(MutableQuadView quad, Direction face, Direction side, float depth,
                                   boolean separateBacking) {
        var slab = CoverModels.slab(side, depth);
        float[] min = { (float) slab.minX, (float) slab.minY, (float) slab.minZ };
        float[] max = { (float) slab.maxX, (float) slab.maxY, (float) slab.maxZ };
        int axis = side.getAxis().ordinal();
        int axisU = (face.getAxis().ordinal() + 1) % 3;
        int axisV = (face.getAxis().ordinal() + 2) % 3;
        if (separateBacking) {
            float offset = side.getAxisDirection().getStep() * SURFACE_OFFSET;
            min[axis] += offset;
            max[axis] += offset;
        }

        float[][] vertices = new float[4][3];
        float[] u = new float[4];
        float[] v = new float[4];
        for (int i = 0; i < 4; i++) {
            for (int k = 0; k < 3; k++) vertices[i][k] = quad.posByIndex(i, k);
            u[i] = quad.u(i);
            v[i] = quad.v(i);
        }
        float[][] target = new float[4][3];
        for (int i = 0; i < 4; i++) {
            for (int k = 0; k < 3; k++) {
                // Canonical facade position forcing chooses the closest edge of the cover slab, not scale.
                target[i][k] = ((min[k] + max[k]) / 2 - vertices[i][k] > Mth.EPSILON) ? min[k] : max[k];
            }
        }
        // Skip quads that collapse (for example any side face on a thickness-zero holder).
        if (Math.abs(area(target[0], target[1], target[2], axisU, axisV)) <= Mth.EPSILON &&
                Math.abs(area(target[0], target[2], target[3], axisU, axisV)) <= Mth.EPSILON) return false;

        // Vanilla face UVs are affine in the plane (including rotated UVs). Take a non-collinear triple and
        // interpolate/extrapolate the old UV at the new position. This makes slab sides show only one pixel.
        int a = 1;
        int b = 2;
        float denominator = area(vertices[0], vertices[a], vertices[b], axisU, axisV);
        if (Math.abs(denominator) <= Mth.EPSILON) {
            b = 3;
            denominator = area(vertices[0], vertices[a], vertices[b], axisU, axisV);
        }
        if (Math.abs(denominator) <= Mth.EPSILON) {
            a = 2;
            denominator = area(vertices[0], vertices[a], vertices[b], axisU, axisV);
        }
        for (int i = 0; i < 4; i++) {
            float[] pt = target[i];
            quad.pos(i, pt[0], pt[1], pt[2]);
            if (Math.abs(denominator) > Mth.EPSILON) {
                float wa = area(vertices[0], pt, vertices[b], axisU, axisV) / denominator;
                float wb = area(vertices[0], vertices[a], pt, axisU, axisV) / denominator;
                quad.uv(i, u[0] + wa * (u[a] - u[0]) + wb * (u[b] - u[0]),
                        v[0] + wa * (v[a] - v[0]) + wb * (v[b] - v[0]));
            }
        }
        quad.nominalFace(face);
        return true;
    }

    private static float area(float[] origin, float[] a, float[] b, int u, int v) {
        return (a[u] - origin[u]) * (b[v] - origin[v]) - (a[v] - origin[v]) * (b[u] - origin[u]);
    }

    @Nullable
    private static <T> BlockState facadeState(ItemStack stack, DataComponentType<T> type) {
        T data = stack.get(type);
        if (data instanceof BlockState state) return state;
        // The canonical FacadeWrapper.CODEC is BlockState.CODEC.xmap(...). Use that wire format instead
        // of reflecting into a component class not projected until Fabric's item registry is ported.
        var codec = type.codec();
        if (data == null || codec == null) return null;
        return codec.encodeStart(JsonOps.INSTANCE, data).result()
                .flatMap(json -> BlockState.CODEC.parse(JsonOps.INSTANCE, json).result()).orElse(null);
    }

    private record ItemModel(BlockModel model) implements UnbakedModel {

        @Override
        public Collection<ResourceLocation> getDependencies() { return model.getDependencies(); }

        @Override
        public void resolveParents(Function<ResourceLocation, UnbakedModel> resolver) { model.resolveParents(resolver); }

        @Override
        public BakedModel bake(ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state) {
            BakedModel base = model.bake(baker, model, sprites, state, true);
            return base == null ? null : new BakedItem(base);
        }
    }

    private static final class BakedItem extends CoverModels.Delegate {

        BakedItem(BakedModel base) { super(base); }

        @Override
        public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
            super.emitItemQuads(stack, random, context);
            DataComponentType<?> type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(FACADE_COMPONENT);
            if (type == null) return;
            BlockState facade = facadeState(stack, type);
            if (facade == null || !validSource(facade)) return;
            Minecraft client = Minecraft.getInstance();
            BakedModel source = client.getBlockRenderer().getBlockModel(facade);
            if (source.isCustomRenderer()) return;
            ItemStack facadeStack = facade.getBlock().asItem().getDefaultInstance();
            var colors = ColorProviderRegistry.ITEM.get(facadeStack.getItem());
            BlendMode layer = BlendMode.fromRenderLayer(ItemBlockRenderTypes.getChunkRenderType(facade));
            context.pushTransform(quad -> {
                if (quad.nominalFace() != Direction.NORTH ||
                        !flatten(quad, Direction.NORTH, Direction.NORTH, CoverModels.PLATE_THICKNESS, false)) return false;
                if (quad.material().blendMode() == BlendMode.DEFAULT) PipeModelMetadata.material(quad, layer, null);
                CoverModels.tint(quad, index -> colors == null ? -1 : colors.getColor(facadeStack, index));
                return true;
            });
            try {
                context.bakedModelConsumer().accept(source, facade);
            } finally {
                context.popTransform();
            }
        }
    }
}
