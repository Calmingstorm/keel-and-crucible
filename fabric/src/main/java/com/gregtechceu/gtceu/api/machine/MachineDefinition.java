package com.gregtechceu.gtceu.api.machine;

import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** A bound definition shared by gameplay, client models and machine panels. */
public record MachineDefinition(ResourceLocation id, int tier, RotationState rotationState, GTRecipeType recipeType,
                                RecipeModifier recipeModifier, PanelKind panelKind, @Nullable String themeId,
                                String englishName, List<Supplier<Component>> tooltips, RenderSpec render,
                                FabricRegistrations.Entry<Block, ? extends Block> blockEntry,
                                FabricRegistrations.Entry<BlockEntityType<?>, ? extends BlockEntityType<?>> entityEntry,
                                FabricRegistrations.Entry<Item, BlockItem> itemEntry) {

    public MachineDefinition {
        tooltips = List.copyOf(tooltips);
    }

    public Block getBlock() { return blockEntry.get(); }
    public BlockEntityType<?> getBlockEntityType() { return entityEntry.get(); }
    public BlockItem getItem() { return itemEntry.get(); }

    public enum PanelKind { GENERAL_MACHINE }

    @FunctionalInterface
    public interface RecipeModifier {

        @Nullable Work apply(MachineDefinition definition, int duration, EnergyStack cost);
    }

    public record Work(int duration, int costPerTick) {}

    public enum Hull { STEAM, TIERED }

    /** Server-safe inputs for the authored machine model, baked on the client on each reload. */
    public record RenderSpec(Hull hull, ResourceLocation overlay, boolean highPressure,
                             @Nullable VentSide vent, BooleanProperty activeProperty) {

        public Map<String, String> properties(boolean active) {
            String status = active ? "working" : "idle";
            // Waiting and working use identical art in the native workable models.
            return vent == null ? Map.of("recipe_logic_status", status) :
                    Map.of("recipe_logic_status", status, "steam_vent", vent.modelValue);
        }

        public Map<String, String> properties(BlockState state) { return properties(state.getValue(activeProperty)); }
    }

    public enum VentSide {

        BACK("back");

        private final String modelValue;

        VentSide(String modelValue) { this.modelValue = modelValue; }

        public Direction resolve(Direction front) { return front.getOpposite(); }
    }
}
