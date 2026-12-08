package com.gregtechceu.gtceu.fabric.client.model;

import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.fabric.client.render.bloom.BloomGeometry;
import com.gregtechceu.gtceu.fabric.client.render.item.FluidCellModels;

import com.gregtechceu.gtceu.fabric.GTFabric;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.model.loading.v1.DelegatingUnbakedModel;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.level.block.Block;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/** Fabric port of the K&C model-loader boundary. Vanilla models still use vanilla's resolver. */
public final class GTModelLoading {

    private static final String MACHINE = "gtceu:machine";
    private static final String PIPE = "gtceu:pipe";
    private static final String FACADE = "gtceu:facade";
    private static final FileToIdConverter MODELS = FileToIdConverter.json("models");
    private static final FileToIdConverter BLOCKSTATES = FileToIdConverter.json("blockstates");
    private static final Set<ResourceLocation> COVER_MODELS = ConcurrentHashMap.newKeySet();
    private static final Map<ResourceLocation, JsonObject> GENERATED_MODELS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, GeneratedBlock> GENERATED_BLOCKS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, MaterialModel> MATERIAL_ITEM_MODELS = new ConcurrentHashMap<>();

    private GTModelLoading() {}

    /** Call from client initialization to make a cover's optional standalone model available after every bake. */
    public static void addCoverModel(ResourceLocation id) {
        COVER_MODELS.add(id);
    }

    /**
     * Supply a default for a registered material's generated model (for example a wire's center or arm).
     * Register client-side before the first reload. A resource-pack model at the same ID wins.
     */
    public static void addGeneratedModel(ResourceLocation id, JsonObject json) {
        if (!id.getNamespace().equals("gtceu")) throw new IllegalArgumentException("Not a K&C model ID: " + id);
        if (GENERATED_MODELS.putIfAbsent(id, json.deepCopy()) != null) {
            throw new IllegalArgumentException("Duplicate generated K&C model: " + id);
        }
    }

    /** Bind an already registered block with one generated model; don't override authored blockstate JSON. */
    public static void addGeneratedBlock(ResourceLocation blockId, Block block, ResourceLocation modelId) {
        Objects.requireNonNull(modelId);
        if (GENERATED_BLOCKS.putIfAbsent(blockId,
                new GeneratedBlock(Objects.requireNonNull(block), ignored -> modelId)) != null) {
            throw new IllegalArgumentException("Duplicate generated K&C block model: " + blockId);
        }
    }

    /** Register the model source for an already-bound tag-prefix item, including namespaced addon items. */
    public static void addGeneratedMaterialItem(ResourceLocation itemId, MaterialIconSet iconSet, String iconType) {
        var id = itemId.withPrefix("item/");
        if (MATERIAL_ITEM_MODELS.putIfAbsent(id, new MaterialModel("item", iconSet, iconType)) != null) {
            throw new IllegalArgumentException("Duplicate generated material item model: " + itemId);
        }
    }

    /** The placed block and its inventory model both use the same material icon hierarchy. */
    public static void addGeneratedMaterialBlock(ResourceLocation blockId, Block block,
                                                 MaterialIconSet iconSet, String iconType) {
        var model = new MaterialModel("block", iconSet, iconType);
        var itemModelId = blockId.withPrefix("item/");
        if (GENERATED_BLOCKS.containsKey(blockId) || MATERIAL_ITEM_MODELS.containsKey(itemModelId)) {
            throw new IllegalArgumentException("Duplicate generated material block model: " + blockId);
        }
        GENERATED_BLOCKS.put(blockId, new GeneratedBlock(Objects.requireNonNull(block), model::resolve));
        MATERIAL_ITEM_MODELS.put(itemModelId, model);
    }

    public static void register() {
        PreparableModelLoadingPlugin.register((resources, executor) -> CompletableFuture.supplyAsync(
                () -> new Reload(resources, CTMModels.prepare(resources), BloomGeometry.prepare(resources)), executor), (reload, plugin) -> {
                    plugin.addModels(COVER_MODELS.stream().sorted().toList());
                    GENERATED_BLOCKS.entrySet().stream().sorted(Map.Entry.comparingByKey(Comparator.naturalOrder()))
                            .filter(entry -> reload.resources.getResource(BLOCKSTATES.idToFile(entry.getKey())).isEmpty())
                            .forEach(entry -> {
                                var binding = entry.getValue();
                                plugin.registerBlockStateResolver(binding.block(), context -> {
                                    var model = new DelegatingUnbakedModel(binding.model().apply(reload.resources));
                                    for (var state : binding.block().getStateDefinition().getPossibleStates()) {
                                        context.setModel(state, model);
                                    }
                                });
                            });
                    plugin.resolveModel().register(context -> reload.resolve(context.id(), context::getOrLoadModel));
                    plugin.modifyModelAfterBake().register(ModelModifier.WRAP_LAST_PHASE, (model, context) -> {
                        var resourceId = context.resourceId();
                        if (model != null && !model.isCustomRenderer() && resourceId != null &&
                                resourceId.getPath().startsWith("block/") && resourceId.getNamespace().equals("gtceu") &&
                                context.sourceModel() instanceof net.minecraft.client.renderer.block.model.BlockModel block &&
                                !block.getElements().isEmpty()) {
                            var renderer = net.fabricmc.fabric.api.renderer.v1.RendererAccess.INSTANCE.getRenderer();
                            var geometry = MachineModelGeometry.read(reload.rawModel(resourceId), reload::rawModel);
                            if (renderer != null && geometry.needsFabricPass()) {
                                return new LayeredBlockModel(model, geometry.bake(block, context.settings(), context.textureGetter(), renderer));
                            }
                        }
                        var top = context.topLevelId();
                        if (top == null) return model;
                        var connected = reload.ctm.wrap(model, context.textureGetter());
                        // Do not opt unrelated vanilla blocks into FRAPI solely for bloom.
                        return !top.variant().equals("inventory") && !top.id().getNamespace().equals("minecraft") &&
                                (top.id().getNamespace().equals("gtceu") ||
                                connected != model || (model != null && !model.isVanillaAdapter())) ?
                                        reload.bloom.wrap(connected) : connected;
                    });
                });
    }

    private record GeneratedBlock(Block block, Function<ResourceManager, ResourceLocation> model) {}

    private record MaterialModel(String directory, MaterialIconSet iconSet, String iconType) {

        private MaterialModel {
            Objects.requireNonNull(iconSet);
            Objects.requireNonNull(iconType);
        }

        private ResourceLocation resolve(ResourceManager resources) {
            var current = iconSet;
            // Consult the current pack stack on each reload, not the source tree's available assets.
            while (true) {
                var model = current.id.withPath(directory + "/material_sets/" + current.getName() + "/" + iconType);
                if (current.isRootIconset || resources.getResource(MODELS.idToFile(model)).isPresent()) return model;
                current = Objects.requireNonNull(current.parentIconset, "Material icon set missing its parent").value();
            }
        }
    }

    private static final class Reload {

        private final ResourceManager resources;
        private final CTMModels ctm;
        private final BloomGeometry bloom;
        private final ConcurrentHashMap<ResourceLocation, Optional<JsonObject>> json = new ConcurrentHashMap<>();

        private Reload(ResourceManager resources, CTMModels ctm, BloomGeometry bloom) {
            this.resources = resources;
            this.ctm = ctm;
            this.bloom = bloom;
        }

        @Nullable
        private JsonObject rawModel(ResourceLocation id) {
            JsonObject value = json.computeIfAbsent(id, this::readModel).orElse(null);
            return value == null ? null : value.deepCopy();
        }

        private Optional<JsonObject> readModel(ResourceLocation id) {
            var resource = resources.getResource(MODELS.idToFile(id));
            if (resource.isEmpty()) return Optional.ofNullable(GENERATED_MODELS.get(id));
            try (var reader = resource.get().openAsReader()) {
                return Optional.of(GsonHelper.parse(reader));
            } catch (IOException | RuntimeException e) {
                GTFabric.LOGGER.warn("Could not inspect model {} from {}", id, resource.get().sourcePackId(), e);
                return Optional.empty(); // Vanilla reports failures for models for which the resolver returns null.
            }
        }

        @Nullable
        private UnbakedModel resolve(ResourceLocation id, Function<ResourceLocation, UnbakedModel> dependency) {
            // Vanilla models do not opt into the K&C JSON loaders. Their parents can still be
            // read when a K&C model explicitly inherits their geometry.
            if (id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE)) return null;
            var material = MATERIAL_ITEM_MODELS.get(id);
            if (material != null && resources.getResource(MODELS.idToFile(id)).isEmpty()) {
                return new DelegatingUnbakedModel(material.resolve(resources));
            }
            JsonObject model = rawModel(id);
            if (model == null) return null;
            try {
                return switch (GsonHelper.getAsString(model, "loader", "")) {
                    case MACHINE -> MachineModels.read(model, this::rawModel);
                    case PIPE -> PipeModels.read(model, this::rawModel);
                    case FACADE -> PipeModels.readFacade(model);
                    case StorageMaterialModels.LOADER -> StorageMaterialModels.read(model, this::rawModel);
                    case "neoforge:fluid_container" -> FluidCellModels.read(model);
                    case "" -> {
                        UnbakedModel alias = pureAlias(id, model, dependency);
                        // Vanilla cannot load defaults that exist only in the generated-model registry.
                        yield alias == null && GENERATED_MODELS.containsKey(id) &&
                                resources.getResource(MODELS.idToFile(id)).isEmpty() ?
                                        net.minecraft.client.renderer.block.model.BlockModel.fromString(model.toString()) : alias;
                    }
                    default -> null;
                };
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Invalid K&C model " + id, e);
            }
        }

        @Nullable
        private UnbakedModel pureAlias(ResourceLocation id, JsonObject model,
                                       Function<ResourceLocation, UnbakedModel> dependency) {
            // Stock machine items are pure aliases of the custom block model. Vanilla attempts to cast the
            // target to BlockModel; pass the same custom UnbakedModel to the item baker instead.
            if (!id.getPath().startsWith("item/") || model.size() != 1 || !model.has("parent")) return null;
            ResourceLocation parent = ResourceLocation.parse(GsonHelper.getAsString(model, "parent"));
            JsonObject target = rawModel(parent);
            if (target == null) return null;
            return switch (GsonHelper.getAsString(target, "loader", "")) {
                case MACHINE, PIPE, FACADE, StorageMaterialModels.LOADER -> dependency.apply(parent);
                default -> null;
            };
        }
    }
}
