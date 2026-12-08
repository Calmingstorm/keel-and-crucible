package com.gregtechceu.gtceu.api.registry.registrate.builder;

import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.MachineDefinition.Hull;
import com.gregtechceu.gtceu.api.machine.MachineDefinition.PanelKind;
import com.gregtechceu.gtceu.api.machine.MachineDefinition.RecipeModifier;
import com.gregtechceu.gtceu.api.machine.MachineDefinition.RenderSpec;
import com.gregtechceu.gtceu.api.machine.MachineDefinition.VentSide;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;

/** Fabric binding points for supported native singleblock declarations. */
public final class MachineBuilder<E extends BlockEntity> {

    private final FabricRegistrations registrations;
    private final Registry<MachineDefinition> definitions;
    private final String path;
    private final Runtime<E> runtime;
    private final Consumer<Runnable> afterBind;
    private int tier = -1;
    private RotationState rotation;
    private FabricRegistrations.Entry<RecipeType<?>, GTRecipeType> recipe;
    private RecipeModifier modifier;
    private PanelKind panel;
    private IntFunction<String> theme;
    private String englishName;
    private List<Supplier<Component>> tooltips = List.of();
    private Hull hull;
    private ResourceLocation overlay;
    private boolean highPressure;
    private VentSide vent;
    private boolean registered;

    public MachineBuilder(FabricRegistrations registrations, Registry<MachineDefinition> definitions, String path,
                          Runtime<E> runtime, Consumer<Runnable> afterBind) {
        this.registrations = registrations;
        this.definitions = definitions;
        this.path = path;
        this.runtime = runtime;
        this.afterBind = afterBind;
    }

    public MachineBuilder<E> tier(int value) { tier = value; return this; }
    public MachineBuilder<E> rotationState(RotationState value) { rotation = value; return this; }

    public MachineBuilder<E> recipeType(FabricRegistrations.Entry<RecipeType<?>, GTRecipeType> value) {
        recipe = value;
        return this;
    }

    public MachineBuilder<E> recipeModifier(RecipeModifier value) { modifier = value; return this; }
    public MachineBuilder<E> ui(PanelKind value) { panel = value; return this; }
    public MachineBuilder<E> themeId(IntFunction<String> value) { theme = value; return this; }
    public MachineBuilder<E> langValue(String value) { englishName = value; return this; }

    public MachineBuilder<E> tooltips(List<Supplier<Component>> value) {
        tooltips = List.copyOf(value);
        return this;
    }

    public MachineBuilder<E> ventDirection(VentSide value) { vent = value; return this; }

    public MachineBuilder<E> workableSteamHullModel(boolean pressure, ResourceLocation value) {
        hull = Hull.STEAM;
        highPressure = pressure;
        overlay = value;
        return this;
    }

    public MachineBuilder<E> workableTieredHullModel(ResourceLocation value) {
        hull = Hull.TIERED;
        overlay = value;
        return this;
    }

    public FabricRegistrations.Entry<MachineDefinition, MachineDefinition> register() {
        if (registered || tier < 0 || rotation == null || recipe == null || modifier == null || panel == null ||
                englishName == null || hull == null || overlay == null || !runtime.supports(hull, tier, highPressure, vent)) {
            throw new IllegalStateException("Incomplete or unsupported machine declaration: " + path);
        }
        registered = true;
        int finalTier = tier;
        var finalRotation = rotation;
        var finalRecipe = recipe;
        var finalModifier = modifier;
        var finalPanel = panel;
        var finalTheme = theme == null ? null : theme.apply(tier);
        var finalName = englishName;
        var finalTooltips = tooltips;
        var render = new RenderSpec(hull, overlay, highPressure, vent, runtime.activeProperty());
        var bindings = new Bindings<E>();
        var block = registrations.defer(BuiltInRegistries.BLOCK, path,
                () -> runtime.block(BlockBehaviour.Properties.ofFullCopy(Blocks.DISPENSER), finalRotation, bindings));
        FabricRegistrations.Entry<BlockEntityType<?>, BlockEntityType<E>> entity =
                registrations.defer(BuiltInRegistries.BLOCK_ENTITY_TYPE, path,
                        () -> BlockEntityType.Builder.<E>of((pos, state) -> runtime.entity(bindings, pos, state), block.get())
                                .build(null));
        bindings.entity = entity;
        FabricRegistrations.Entry<Item, BlockItem> item = registrations.defer(BuiltInRegistries.ITEM, path,
                () -> new MachineItem(block.get(), bindings));
        var definition = registrations.defer(definitions, path,
                () -> new MachineDefinition(block.key().location(), finalTier, finalRotation, finalRecipe.get(),
                        finalModifier, finalPanel, finalTheme, finalName, finalTooltips, render, block, entity, item));
        bindings.definition = definition;
        afterBind.accept(() -> runtime.bindLookups(entity.get()));
        return definition;
    }

    /** Resolve the block/entity/definition cycle only after F06 binds the entries. */
    public static final class Bindings<E extends BlockEntity> {

        private FabricRegistrations.Entry<BlockEntityType<?>, BlockEntityType<E>> entity;
        private FabricRegistrations.Entry<MachineDefinition, MachineDefinition> definition;

        public BlockEntityType<E> entityType() { return entity.get(); }
        public MachineDefinition definition() { return definition.get(); }
    }

    public interface Runtime<E extends BlockEntity> {

        boolean supports(Hull hull, int tier, boolean highPressure, @Nullable VentSide vent);

        BooleanProperty activeProperty();

        Block block(BlockBehaviour.Properties properties, RotationState rotation, Bindings<E> bindings);

        E entity(Bindings<E> bindings, BlockPos pos, BlockState state);

        void bindLookups(BlockEntityType<E> type);
    }

    private static final class MachineItem extends BlockItem {

        private final Bindings<?> bindings;

        private MachineItem(Block block, Bindings<?> bindings) {
            super(block, new Item.Properties());
            this.bindings = bindings;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flags) {
            super.appendHoverText(stack, context, lines, flags);
            var definition = bindings.definition();
            var key = "%s.machine.%s.tooltip".formatted(definition.id().getNamespace(), definition.id().getPath());
            if (Language.getInstance().has(key)) lines.add(Component.translatable(key));
            definition.tooltips().stream().map(Supplier::get).filter(Objects::nonNull).forEach(lines::add);
        }
    }
}
