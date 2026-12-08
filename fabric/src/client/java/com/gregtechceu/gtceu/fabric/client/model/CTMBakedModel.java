package com.gregtechceu.gtceu.fabric.client.model;

import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.mesh.MeshBuilder;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.SpriteFinder;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.function.Supplier;

/** Quad-preserving adapter for vanilla, weighted, multipart and native Fabric models. */
// Do not rely on Loom's development-only injection into BakedModel for this contract.
final class CTMBakedModel extends ForwardingBakedModel implements FabricBakedModel {

    private final Map<ResourceLocation, ResourceLocation> connections;
    private final Map<TextureAtlasSprite, TextureAtlasSprite> boundSprites;

    CTMBakedModel(BakedModel wrapped, Map<ResourceLocation, ResourceLocation> connections,
                  Map<TextureAtlasSprite, TextureAtlasSprite> boundSprites) {
        super(wrapped);
        this.connections = connections;
        this.boundSprites = boundSprites;
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter view, BlockState state, BlockPos pos,
                               Supplier<RandomSource> random, RenderContext context) {
        Renderer renderer = RendererAccess.INSTANCE.getRenderer();
        TextureAtlas atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        SpriteFinder finder = SpriteFinder.get(atlas);
        // Falling blocks (and other non-world uses) can supply an approximate position.
        if (renderer == null || finder == null || view.getBlockState(pos) != state) {
            wrapped.emitBlockQuads(view, state, pos, random, context);
            return;
        }

        var transform = new Connections(view, state, pos, context, atlas, finder, renderer);
        context.pushTransform(transform);
        try {
            wrapped.emitBlockQuads(view, state, pos, random, context);
        } finally {
            context.popTransform();
        }
        // The context emitter cannot be used inside a transform. Independent mesh output is
        // buffered until our transform is popped; any surrounding transforms still run on it.
        if (transform.replacements != null) transform.replacements.build().outputTo(context.getEmitter());
    }

    private final class Connections implements RenderContext.QuadTransform {

        private final BlockAndTintGetter view;
        private final BlockState state;
        private final BlockPos pos;
        private final RenderContext context;
        private final TextureAtlas atlas;
        private final SpriteFinder finder;
        private final Renderer renderer;
        private final boolean mayCull;
        // A mask for each face, encoded as mask + 1. Scoped to this one emission, not the section/model.
        private final int[] masks = new int[6];
        private MeshBuilder replacements;

        private Connections(BlockAndTintGetter view, BlockState state, BlockPos pos, RenderContext context,
                            TextureAtlas atlas, SpriteFinder finder, Renderer renderer) {
            this.view = view;
            this.state = state;
            this.pos = pos;
            this.context = context;
            this.atlas = atlas;
            this.finder = finder;
            this.renderer = renderer;
            this.mayCull = !context.hasTransform();
        }

        @Override
        public boolean transform(MutableQuadView quad) {
            if (split(quad)) return false;
            if (replacements == null) return true;
            // Preserve emission order (notably for translucent layers). Once a split was buffered,
            // buffer the remainder, including original quads that need no transformation.
            replacements.getEmitter().copyFrom(quad).emit();
            return false;
        }

        private boolean split(MutableQuadView quad) {
            if (mayCull && quad.cullFace() != null && context.isFaceCulled(quad.cullFace())) return false;
            TextureAtlasSprite sprite = finder.find(quad);
            if (sprite == null || MissingTextureAtlasSprite.getLocation().equals(sprite.contents().name())) {
                return false;
            }
            var sheet = boundSprites.get(sprite);
            if (sheet == null) {
                var id = connections.get(sprite.contents().name());
                if (id == null) return false;
                sheet = atlas.getSprite(id);
                if (MissingTextureAtlasSprite.getLocation().equals(sheet.contents().name())) return false;
            }

            Direction face = quad.lightFace();
            int index = face.get3DDataValue();
            if (masks[index] == 0) masks[index] = CTMConnections.mask(view, pos, state, face) + 1;
            int mask = masks[index] - 1;
            return mask != 0 && CTMQuads.split(quad, face, sprite, sheet, mask, this::replacementBuilder);
        }

        private MeshBuilder replacementBuilder() {
            if (replacements == null) replacements = renderer.meshBuilder();
            return replacements;
        }
    }
}
