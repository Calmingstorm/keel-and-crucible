package com.gregtechceu.gtceu.fabric.client.render.bloom;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.SpriteFinder;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;

import com.gregtechceu.gtceu.fabric.GTFabric;
import com.gregtechceu.gtceu.fabric.client.model.RenderSnapshots;
import com.gregtechceu.gtceu.fabric.render.BlockRenderSnapshot;
import com.mojang.blaze3d.vertex.BufferBuilder;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** Copies final FRAPI block quads (including CTM) without replacing a chunk renderer or adding a render layer. */
public final class BloomGeometry {

    private static final FileToIdConverter TEXTURES = new FileToIdConverter("textures", ".png");
    private static final MetadataSectionType<Optional<Boolean>> METADATA = MetadataSectionType.fromCodec(
            "gtceu", com.mojang.serialization.Codec.BOOL.optionalFieldOf("bloom").codec());
    private static final int RANGE = 64;
    private static final int MAX_QUADS = 32768;
    private static final int MAX_QUADS_PER_BLOCK = 256;

    // Cache lifetime is one loaded client chunk. A worker holding a removed bucket can no longer publish into the live map.
    private static final Map<Long, Map<BlockPos, Mark>> CHUNKS = new ConcurrentHashMap<>();
    private final Map<ResourceLocation, Boolean> metadata;

    private BloomGeometry(Map<ResourceLocation, Boolean> metadata) {
        this.metadata = Map.copyOf(metadata);
    }

    public static void install() {
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) ->
                CHUNKS.putIfAbsent(chunk.getPos().toLong(), new ConcurrentHashMap<>()));
        ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> CHUNKS.remove(chunk.getPos().toLong()));
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, world) -> CHUNKS.clear());
    }

    public static BloomGeometry prepare(ResourceManager resources) {
        var result = new HashMap<ResourceLocation, Boolean>();
        TEXTURES.listMatchingResources(resources).forEach((id, resource) -> {
            try {
                resource.metadata().getSection(METADATA).flatMap(value -> value)
                        .ifPresent(enabled -> result.put(TEXTURES.fileToId(id), enabled));
            } catch (IOException | RuntimeException e) {
                GTFabric.LOGGER.warn("Ignoring invalid bloom metadata for {} in {}", id, resource.sourcePackId(), e);
            }
        });
        return new BloomGeometry(result);
    }

    public BakedModel wrap(BakedModel model) {
        return model == null || model.isCustomRenderer() ? model : new BloomModel(model);
    }

    private final class BloomModel extends ForwardingBakedModel implements FabricBakedModel {

        private BloomModel(BakedModel model) {
            super(model);
        }

        @Override
        public boolean isVanillaAdapter() {
            return false;
        }

        @Override
        public void emitBlockQuads(BlockAndTintGetter level, BlockState state, BlockPos pos,
                                   Supplier<RandomSource> random, RenderContext context) {
            var bucket = CHUNKS.get(ChunkPos.asLong(pos.getX() >> 4, pos.getZ() >> 4));
            Minecraft client = Minecraft.getInstance();
            if (bucket == null || level == client.level || level.getBlockState(pos) != state) {
                wrapped.emitBlockQuads(level, state, pos, random, context);
                return;
            }
            SpriteFinder sprites = SpriteFinder.get(client.getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS));
            if (sprites == null) {
                wrapped.emitBlockQuads(level, state, pos, random, context);
                return;
            }
            var quads = new ArrayList<MaskQuad>();
            context.pushTransform(quad -> {
                if (quads.size() >= MAX_QUADS_PER_BLOCK || context.isFaceCulled(quad.cullFace())) return true;
                var sprite = sprites.find(quad);
                Boolean rule = sprite == null ? null : metadata.get(sprite.contents().name());
                if (rule == Boolean.FALSE) return true;
                if (rule != Boolean.TRUE && !quad.material().emissive()) return true;
                int[] packed = new int[32];
                quad.toVanilla(packed, 0);
                int tint = quad.material().disableColorIndex() ? -1 : quad.colorIndex();
                quads.add(new MaskQuad(packed, tint, rule == Boolean.TRUE));
                return true;
            });
            try {
                wrapped.emitBlockQuads(level, state, pos, random, context);
            } finally {
                context.popTransform();
            }
            if (quads.isEmpty()) bucket.remove(pos);
            else bucket.put(pos.immutable(), new Mark(this, state, RenderSnapshots.get(level, pos), List.copyOf(quads)));
        }
    }

    static int draw(net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext context,
                    Supplier<BufferBuilder> buffer, boolean emissiveByDefault) {
        var camera = context.camera().getPosition();
        var eye = context.camera().getBlockPosition();
        var client = Minecraft.getInstance();
        var models = client.getBlockRenderer().getBlockModelShaper();
        int count = 0;
        for (int z = (eye.getZ() - RANGE) >> 4; z <= (eye.getZ() + RANGE) >> 4; z++) {
            for (int x = (eye.getX() - RANGE) >> 4; x <= (eye.getX() + RANGE) >> 4; x++) {
                var marks = CHUNKS.get(ChunkPos.asLong(x, z));
                if (marks == null) continue;
                for (var entry : marks.entrySet()) {
                    var pos = entry.getKey();
                    var mark = entry.getValue();
                    if (eye.distSqr(pos) > RANGE * RANGE || mark.state() != context.world().getBlockState(pos) ||
                            mark.model() != models.getBlockModel(mark.state()) ||
                            !mark.snapshot().equals(RenderSnapshots.get(context.world(), pos)) ||
                            (context.frustum() != null && !context.frustum().isVisible(
                                    new net.minecraft.world.phys.AABB(pos).inflate(0.25)))) continue;
                    for (var quad : mark.quads()) {
                        if (!quad.explicit() && !emissiveByDefault) continue;
                        int tint = quad.tint() < 0 ? -1 : client.getBlockColors().getColor(mark.state(), context.world(), pos, quad.tint());
                        quad.write(buffer.get(), (float) (pos.getX() - camera.x), (float) (pos.getY() - camera.y),
                                (float) (pos.getZ() - camera.z), tint);
                        if (++count == MAX_QUADS) return count;
                    }
                }
            }
        }
        return count;
    }

    private record Mark(BakedModel model, BlockState state, BlockRenderSnapshot snapshot, List<MaskQuad> quads) {}

    private record MaskQuad(int[] vertices, int tint, boolean explicit) {

        void write(BufferBuilder target, float x, float y, float z, int tintArgb) {
            for (int i = 0; i < vertices.length; i += 8) {
                int abgr = vertices[i + 3];
                int red = (abgr & 255) * ((tintArgb >>> 16) & 255) / 255;
                int green = ((abgr >>> 8) & 255) * ((tintArgb >>> 8) & 255) / 255;
                int blue = ((abgr >>> 16) & 255) * (tintArgb & 255) / 255;
                target.addVertex(x + Float.intBitsToFloat(vertices[i]), y + Float.intBitsToFloat(vertices[i + 1]),
                                z + Float.intBitsToFloat(vertices[i + 2]))
                        .setColor(red, green, blue, abgr >>> 24)
                        .setUv(Float.intBitsToFloat(vertices[i + 4]), Float.intBitsToFloat(vertices[i + 5]))
                        .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
            }
        }
    }
}
