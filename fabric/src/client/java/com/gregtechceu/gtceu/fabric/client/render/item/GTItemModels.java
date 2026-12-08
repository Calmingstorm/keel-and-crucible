package com.gregtechceu.gtceu.fabric.client.render.item;

import com.gregtechceu.gtceu.fabric.client.model.GTModelLoading;
import com.gregtechceu.gtceu.fabric.client.model.MaterialTintRegistration;
import com.gregtechceu.gtceu.fabric.client.render.ber.MachineDetailRenderers;
import com.gregtechceu.gtceu.fabric.client.render.ber.TankFluidRenderer;
import com.gregtechceu.gtceu.fabric.render.ber.TankRenderState;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/** Client-only bindings for registered GT items. Does not create items or supply assets. */
public final class GTItemModels {

    private static final Set<ResourceLocation> MACHINE_ITEMS = ConcurrentHashMap.newKeySet();
    private static final ThreadLocal<Set<Item>> ACTIVE_DETAILS = ThreadLocal.withInitial(HashSet::new);

    private GTItemModels() {}

    public static void register() {
        ModelLoadingPlugin.register(plugin -> plugin.modifyModelAfterBake().register(ModelModifier.WRAP_LAST_PHASE,
                (model, context) -> {
                    ModelResourceLocation id = context.topLevelId();
                    if (model == null || id == null || !id.variant().equals(ModelResourceLocation.INVENTORY_VARIANT) ||
                            !MACHINE_ITEMS.contains(id.id()) || model.isCustomRenderer()) return model;
                    return new MachineItemModel(model);
                }));
    }

    /** Supply a generated fallback for a real GT tool, analogous to ToolItemModelGenerator on NeoForge. */
    public static void registerGeneratedTool(Item item, ResourceLocation toolModel, int primary, int secondary,
                                             boolean dyeBase) {
        var model = new JsonObject();
        model.addProperty("parent", Objects.requireNonNull(toolModel).toString());
        GTModelLoading.addGeneratedModel(itemId(item).withPrefix("item/"), model);
        registerTool(item, primary, secondary, dyeBase);
    }

    /** Bind colors for an item whose layered handheld model is already authored. */
    public static void registerTool(Item item, int primary, int secondary, boolean dyeBase) {
        itemId(item);
        MaterialTintRegistration.registerItem(toolColor(primary, secondary, dyeBase), item);
    }

    /** Tool layers differ from tag-prefix items: untinted/dyeable base, primary head, secondary overlay. */
    public static ItemColor toolColor(int primary, int secondary, boolean dyeBase) {
        int head = primary | 0xFF000000;
        int opaqueSecondary = secondary | 0xFF000000;
        int overlay = opaqueSecondary == -1 ? head : opaqueSecondary;
        return (stack, tint) -> switch (tint) {
            case 0, -101 -> {
                var dyed = dyeBase ? stack.get(DataComponents.DYED_COLOR) : null;
                yield dyed == null ? -1 : dyed.rgb() | 0xFF000000;
            }
            case 1, -111 -> head;
            case 2, -121 -> overlay;
            default -> -1;
        };
    }

    /**
     * Attach a dynamic detail to the item's ordinary model. The stock shell still runs through vanilla/FRAPI,
     * including its display transforms, material flags, tint and foil. Bind after item registration and before baking.
     * Register only items that need an additional renderer; static machine items need only the F07 model alias.
     */
    public static void registerMachine(Item item, MachineDetail detail) {
        var id = itemId(item);
        Objects.requireNonNull(detail, "detail");
        if (MACHINE_ITEMS.contains(id)) throw new IllegalArgumentException("Machine item already bound: " + id);
        BuiltinItemRendererRegistry.INSTANCE.register(item,
                (stack, mode, pose, buffers, light, overlay) -> renderMachine(id, detail, stack, mode, pose, buffers,
                        light, overlay));
        MACHINE_ITEMS.add(id);
    }

    /** Bind the component-derived item stack and amount for the quantum/creative chest. Null means empty. */
    public static void registerQuantumChest(Item item, Function<ItemStack, ChestContents> contents) {
        Objects.requireNonNull(contents, "contents");
        registerMachine(item, (stack, mode, pose, buffers, light, overlay) -> {
            var content = contents.apply(stack);
            if (content == null || content.stored().isEmpty()) return;
            var mc = Minecraft.getInstance();
            // Native rotation is one turn per 80 ticks; reduce before converting to float.
            float tick = mc.player != null ? mc.player.tickCount % 80 : 0;
            tick += mc.getTimer().getGameTimeDeltaPartialTick(false);
            MachineDetailRenderers.renderQuantumChestItem(pose, buffers, tick, mc.level, content.stored(),
                    content.amount(), content.creative());
        });
    }

    /** Bind the actual synchronized stored fluid and registered tank capacity; no held item uses a lock preview. */
    public static void registerQuantumTank(Item item, Function<ItemStack, TankContents> contents) {
        Objects.requireNonNull(contents, "contents");
        registerMachine(item, (stack, mode, pose, buffers, light, overlay) -> {
            var content = contents.apply(stack);
            if (content == null || content.stored().isBlank() || content.amount() == 0) return;
            var state = new TankRenderState(Direction.NORTH, Direction.UP, content.stored(), content.amount(),
                    content.capacity(), FluidVariant.blank(), content.gas(), content.creative());
            TankFluidRenderer.render(state, null, null, pose, buffers);
        });
    }

    public record ChestContents(ItemStack stored, long amount, boolean creative) {

        public ChestContents {
            Objects.requireNonNull(stored, "stored");
            if (amount < 0) throw new IllegalArgumentException("Negative chest amount");
        }
    }

    /** Amount and capacity are in Fabric droplets, not millibuckets. */
    public record TankContents(FluidVariant stored, long amount, long capacity, boolean gas, boolean creative) {

        public TankContents {
            Objects.requireNonNull(stored, "stored");
            if (amount < 0 || capacity < 0) throw new IllegalArgumentException("Negative tank quantity");
        }
    }

    static ResourceLocation itemId(Item item) {
        return BuiltInRegistries.ITEM.getResourceKey(Objects.requireNonNull(item, "item"))
                .orElseThrow(() -> new IllegalArgumentException("Register the item before binding its model"))
                .location();
    }

    private static void renderMachine(ResourceLocation id, MachineDetail detail, ItemStack stack,
                                      ItemDisplayContext mode, PoseStack pose, MultiBufferSource buffers,
                                      int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        BakedModel top = mc.getModelManager().getModel(ModelResourceLocation.inventory(id));
        // Apply neither the outer display transform nor the -0.5 translation a second time. The base model's
        // vanilla/FRAPI path still receives the real display context, which selects buffers/glint in 1.21.1.
        BakedModel shell = top instanceof MachineItemModel wrapped ? wrapped.shell : mc.getModelManager().getMissingModel();
        if (top instanceof MachineItemModel wrapped) {
            var active = ACTIVE_DETAILS.get();
            if (active.add(stack.getItem())) {
                pose.pushPose();
                try {
                    detail.render(stack, mode, pose, buffers, light, overlay);
                } finally {
                    pose.popPose();
                    active.remove(stack.getItem());
                    if (active.isEmpty()) ACTIVE_DETAILS.remove();
                }
            }
        }
        pose.pushPose();
        try {
            pose.translate(0.5f, 0.5f, 0.5f);
            mc.getItemRenderer().render(stack, mode, false, pose, buffers, light, overlay, shell);
        } finally {
            pose.popPose();
        }
    }

    @FunctionalInterface
    public interface MachineDetail {

        /** The pose already includes the display transform and vanilla's item centering. Preserve its balance. */
        void render(ItemStack stack, ItemDisplayContext mode, PoseStack pose, MultiBufferSource buffers,
                    int packedLight, int packedOverlay);
    }

    private static final class MachineItemModel extends ForwardingBakedModel implements FabricBakedModel {

        private final BakedModel shell;

        private MachineItemModel(BakedModel base) {
            super(base);
            shell = new MachineItemShell(base);
        }

        @Override
        public boolean isCustomRenderer() {
            return true;
        }

        @Override
        public boolean isVanillaAdapter() {
            return true; // Indigo must not intercept the outer call before Fabric dispatches the dynamic renderer.
        }

        @Override
        public ItemOverrides getOverrides() {
            return ItemOverrides.EMPTY;
        }
    }

    private static final class MachineItemShell extends ForwardingBakedModel implements FabricBakedModel {

        private MachineItemShell(BakedModel base) {
            super(base);
        }

        @Override
        public ItemTransforms getTransforms() {
            return ItemTransforms.NO_TRANSFORMS;
        }
    }
}
