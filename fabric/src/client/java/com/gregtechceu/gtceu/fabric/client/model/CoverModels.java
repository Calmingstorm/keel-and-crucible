package com.gregtechceu.gtceu.fabric.client.model;

import com.gregtechceu.gtceu.fabric.render.BlockRenderSnapshot;

import net.fabricmc.fabric.api.client.model.loading.v1.FabricBakedModelManager;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.material.ShadeMode;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;

/** The thin, six-sided cover backing and per-side overlays used by GT's cover renderer. */
final class CoverModels {

    private static final ResourceLocation PLATE = ResourceLocation.fromNamespaceAndPath("gtceu",
            "block/cover/cover_back_plate");
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final AABB OVERLAY = new AABB(0, 0, 0, 1, 1, 1).inflate(0.014);
    private static final AABB EMISSIVE_OVERLAY = new AABB(0, 0, 0, 1, 1, 1).inflate(0.0145);
    static final float PLATE_THICKNESS = 1f / 16;

    private final TextureAtlasSprite plate;

    CoverModels(Function<Material, TextureAtlasSprite> sprites) {
        this.plate = sprites.apply(new Material(InventoryMenu.BLOCK_ATLAS, PLATE));
    }

    static void emitBlock(BakedModel model, BlockAndTintGetter view, BlockState state, BlockPos pos,
                          Supplier<RandomSource> random, RenderContext context) {
        ((FabricBakedModel) model).emitBlockQuads(view, state, pos, random, context);
    }

    static void emitItem(BakedModel model, ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
        ((FabricBakedModel) model).emitItemQuads(stack, random, context);
    }

    void covers(BlockRenderSnapshot snapshot, BlockAndTintGetter view, BlockState holder, BlockPos pos,
                Supplier<RandomSource> random, RenderContext context, float thickness) {
        Map<Direction, BlockRenderSnapshot.Cover> covers = snapshot.covers();
        if (covers.isEmpty()) return;
        for (Direction side : DIRECTIONS) {
            BlockRenderSnapshot.Cover cover = covers.get(side);
            if (cover == null) continue;
            BlockState facade = cover.facade();
            boolean plateVisible = cover.renderPlate() && (facade == null || facade.canOcclude());
            if (thickness > 0 && plateVisible && !missing(plate)) {
                AABB slab = slab(side, thickness);
                for (Direction face : DIRECTIONS) {
                    if (face == side && facade != null) continue;
                    if (face != side && face != side.getOpposite() && covers.containsKey(face)) continue;
                    Direction cull = face == side.getOpposite() ? null : face;
                    emitFace(plate, slab, face, cull, true, false, context);
                }
            }
            if (facade != null) FacadeModels.emitBlockFacade(facade, side, thickness, plateVisible, view, pos, context);
            if (cover.overlay() != null) emitOverlay(cover.overlay(), side, false, context);
            if (cover.emissiveOverlay() != null) emitOverlay(cover.emissiveOverlay(), side, true, context);
            if (cover.model() != null) {
                var manager = Minecraft.getInstance().getModelManager();
                BakedModel extra = ((FabricBakedModelManager) manager).getModel(cover.model());
                if (extra != manager.getMissingModel() && !(extra instanceof Delegate) && !extra.isCustomRenderer()) {
                    // Optional models use holder-space coordinates; select faces for the decorated side.
                    context.pushTransform(quad -> quad.nominalFace() == side);
                    try {
                        emitBlock(extra, view, holder, pos, random, context);
                    } finally {
                        context.popTransform();
                    }
                }
            }
        }
    }

    void frame(BlockRenderSnapshot snapshot, BlockAndTintGetter view, BlockPos pos, RenderContext context) {
        BlockState frame = snapshot.frameState();
        if (frame == null) return;
        Minecraft client = Minecraft.getInstance();
        BakedModel model = client.getBlockRenderer().getBlockModel(frame);
        if (model.isCustomRenderer()) return;
        BlendMode blend = BlendMode.fromRenderLayer(ItemBlockRenderTypes.getChunkRenderType(frame));
        context.pushTransform(quad -> {
            Direction cull = quad.cullFace();
            if (cull != null && snapshot.covers().containsKey(cull)) return false;
            if (quad.material().blendMode() == BlendMode.DEFAULT) PipeModelMetadata.material(quad, blend, null);
            tint(quad, index -> client.getBlockColors().getColor(frame, view, pos, index));
            return true;
        });
        try {
            emitBlock(model, view, frame, pos, random(frame.getSeed(pos)), context);
        } finally {
            context.popTransform();
        }
    }

    static Supplier<RandomSource> random(long seed) {
        RandomSource random = RandomSource.create(seed);
        return () -> {
            random.setSeed(seed);
            return random;
        };
    }

    static void tint(MutableQuadView quad, IntUnaryOperator color) {
        int index = quad.colorIndex();
        if (index == -1 || quad.material().disableColorIndex()) return;
        if (index <= -101) {
            quad.material(RendererAccess.INSTANCE.getRenderer().materialFinder().copyFrom(quad.material())
                    .emissive(true).ambientOcclusion(TriState.FALSE).find());
        }
        int tint = color.applyAsInt(index);
        quad.colorIndex(-1);
        if (tint == -1) return;
        for (int i = 0; i < 4; i++) quad.color(i, multiply(quad.color(i), tint | 0xff000000));
    }

    static int multiply(int argb, int tint) {
        if (tint == -1) return argb;
        int result = 0;
        for (int bit = 0; bit < 32; bit += 8) {
            result |= ((argb >>> bit & 0xff) * (tint >>> bit & 0xff) / 255) << bit;
        }
        return result;
    }

    private static boolean missing(TextureAtlasSprite sprite) {
        return sprite == null || sprite.contents().name().equals(MissingTextureAtlasSprite.getLocation());
    }

    private static void emitOverlay(ResourceLocation id, Direction side, boolean emissive, RenderContext context) {
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(id);
        if (!missing(sprite)) emitFace(sprite, emissive ? EMISSIVE_OVERLAY : OVERLAY, side, side, false, emissive,
                context);
    }

    static AABB slab(Direction face, float thickness) {
        return switch (face) {
            case DOWN -> new AABB(0, 0, 0, 1, thickness, 1);
            case UP -> new AABB(0, 1 - thickness, 0, 1, 1, 1);
            case NORTH -> new AABB(0, 0, 0, 1, 1, thickness);
            case SOUTH -> new AABB(0, 0, 1 - thickness, 1, 1, 1);
            case WEST -> new AABB(0, 0, 0, thickness, 1, 1);
            case EAST -> new AABB(1 - thickness, 0, 0, 1, 1, 1);
        };
    }

    private static void emitFace(TextureAtlasSprite sprite, AABB bounds, Direction face, @Nullable Direction cull,
                                 boolean cubeUV, boolean emissive, RenderContext context) {
        Vector3f from = new Vector3f((float) bounds.minX * 16, (float) bounds.minY * 16, (float) bounds.minZ * 16);
        Vector3f to = new Vector3f((float) bounds.maxX * 16, (float) bounds.maxY * 16, (float) bounds.maxZ * 16);
        float[] uv = !cubeUV ? new float[] { 0, 0, 16, 16 } : switch (face) {
            case UP -> new float[] { from.x(), from.z(), to.x(), to.z() };
            case DOWN -> new float[] { from.x(), to.z(), to.x(), from.z() };
            case NORTH -> new float[] { to.x(), to.y(), from.x(), from.y() };
            case SOUTH -> new float[] { from.x(), to.y(), to.x(), from.y() };
            case WEST -> new float[] { from.z(), to.y(), to.z(), from.y() };
            case EAST -> new float[] { to.z(), to.y(), from.z(), from.y() };
        };
        BlockElementFace element = new BlockElementFace(cull, -1, "", new BlockFaceUV(uv, 0));
        BakedQuad quad = new FaceBakery().bakeQuad(from, to, element, sprite, face, BlockModelRotation.X0_Y0, null,
                !emissive);
        var material = RendererAccess.INSTANCE.getRenderer().materialFinder().blendMode(BlendMode.CUTOUT_MIPPED)
                .shadeMode(ShadeMode.VANILLA).emissive(emissive);
        if (emissive) material.ambientOcclusion(TriState.FALSE);
        context.getEmitter().fromVanilla(quad, material.find(), cull).emit();
    }

    static class Delegate implements BakedModel, FabricBakedModel {

        protected final BakedModel base;

        Delegate(BakedModel base) { this.base = base; }

        @Override
        public boolean isVanillaAdapter() { return false; }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction face, RandomSource random) {
            return base.getQuads(state, face, random);
        }

        @Override
        public boolean useAmbientOcclusion() { return base.useAmbientOcclusion(); }

        @Override
        public boolean isGui3d() { return base.isGui3d(); }

        @Override
        public boolean usesBlockLight() { return base.usesBlockLight(); }

        @Override
        public boolean isCustomRenderer() { return base.isCustomRenderer(); }

        @Override
        public TextureAtlasSprite getParticleIcon() { return base.getParticleIcon(); }

        @Override
        public ItemTransforms getTransforms() { return base.getTransforms(); }

        @Override
        public ItemOverrides getOverrides() { return base.getOverrides(); }

        @Override
        public void emitBlockQuads(BlockAndTintGetter view, BlockState state, BlockPos pos,
                                   Supplier<RandomSource> random, RenderContext context) {
            emitBlock(base, view, state, pos, random, context);
        }

        @Override
        public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
            emitItem(base, stack, random, context);
        }
    }

    static final class Wrapped extends Delegate {

        private final CoverModels covers;

        Wrapped(BakedModel base, CoverModels covers) {
            super(base);
            this.covers = covers;
        }

        @Override
        public void emitBlockQuads(BlockAndTintGetter view, BlockState state, BlockPos pos,
                                   Supplier<RandomSource> random, RenderContext context) {
            BlockRenderSnapshot snapshot = RenderSnapshots.get(view, pos);
            EnumSet<Direction> hidden = EnumSet.noneOf(Direction.class);
            snapshot.covers().forEach((side, cover) -> {
                BlockState facade = cover.facade();
                if (facade != null && facade.canOcclude() &&
                        ItemBlockRenderTypes.getChunkRenderType(facade) == RenderType.solid()) hidden.add(side);
            });
            if (hidden.isEmpty()) {
                super.emitBlockQuads(view, state, pos, random, context);
            } else {
                context.pushTransform(quad -> !hidden.contains(quad.nominalFace()));
                try {
                    super.emitBlockQuads(view, state, pos, random, context);
                } finally {
                    context.popTransform();
                }
            }
            covers.covers(snapshot, view, state, pos, random, context, 0);
        }
    }
}
