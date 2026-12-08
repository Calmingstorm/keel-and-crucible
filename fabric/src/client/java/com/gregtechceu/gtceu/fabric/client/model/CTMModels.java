package com.gregtechceu.gtceu.fabric.client.model;

import com.gregtechceu.gtceu.fabric.GTFabric;

import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/** One metadata snapshot per Model Loading API reload, with no global baked model or sprite cache. */
public final class CTMModels {

    private static final FileToIdConverter TEXTURES = new FileToIdConverter("textures", ".png");
    private static final MetadataSectionType<Optional<ResourceLocation>> METADATA = MetadataSectionType.fromCodec(
            "gtceu", ResourceLocation.CODEC.lenientOptionalFieldOf("connection_texture").codec());
    private static final Direction[] FACES = Direction.values();

    private final Map<ResourceLocation, ResourceLocation> connections;

    private CTMModels(Map<ResourceLocation, ResourceLocation> connections) {
        this.connections = Map.copyOf(connections);
    }

    public static CTMModels prepare(ResourceManager resources) {
        Map<ResourceLocation, ResourceLocation> connections = new HashMap<>();
        TEXTURES.listMatchingResources(resources).forEach((file, resource) -> {
            try {
                // Use Resource's metadata, not a separate .mcmeta lookup. This follows the pack stack
                // and filters as the texture loader does, including PNG overrides without metadata.
                resource.metadata().getSection(METADATA).flatMap(Function.identity())
                        .ifPresent(connection -> connections.put(TEXTURES.fileToId(file), connection));
            } catch (IOException | RuntimeException e) {
                GTFabric.LOGGER.warn("Ignoring invalid connected-texture metadata for {} in {}",
                        file, resource.sourcePackId(), e);
            }
        });
        return new CTMModels(connections);
    }

    /** AfterBake/WRAP_LAST, on top-level block models (not their child models). */
    @Nullable
    public BakedModel wrap(@Nullable BakedModel model, Function<Material, TextureAtlasSprite> textureGetter) {
        if (model == null || connections.isEmpty() || model.isCustomRenderer() || model instanceof CTMBakedModel) {
            return model;
        }
        // A SimpleBakedModel's material set is independent of state and randomness. Don't opt
        // unrelated vanilla cubes out of the fast path. Dynamic models may choose their materials
        // from state, child models, snapshots or randomness and cannot safely be probed this way.
        if (model.getClass() == SimpleBakedModel.class) {
            Map<TextureAtlasSprite, TextureAtlasSprite> sprites = new HashMap<>();
            Set<TextureAtlasSprite> seen = new HashSet<>();
            RandomSource random = RandomSource.create(0);
            for (int i = -1; i < FACES.length; i++) {
                for (var quad : model.getQuads(null, i < 0 ? null : FACES[i], random)) {
                    var original = quad.getSprite();
                    var connection = connections.get(original.contents().name());
                    if (connection == null || !TextureAtlas.LOCATION_BLOCKS.equals(original.atlasLocation()) ||
                            !seen.add(original)) continue;
                    var target = textureGetter.apply(new Material(TextureAtlas.LOCATION_BLOCKS, connection));
                    if (target != null && !MissingTextureAtlasSprite.getLocation().equals(target.contents().name())) {
                        sprites.put(original, target);
                    }
                }
            }
            return sprites.isEmpty() ? model : new CTMBakedModel(model, Map.of(), Map.copyOf(sprites));
        }
        return new CTMBakedModel(model, connections, Map.of());
    }
}
