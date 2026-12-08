package brachy.modularui.test;

import brachy.modularui.ModularUI;
import brachy.modularui.api.widget.IWidget;
import brachy.modularui.integration.jei.ModularUIJeiPlugin;
import brachy.modularui.integration.jei.recipe.ModularUIJeiCategory;
import brachy.modularui.integration.recipeviewer.RecipeSlotRole;
import brachy.modularui.integration.recipeviewer.handlers.IngredientProvider;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.utils.handlers.fluid.EmptyFluidTank;
import brachy.modularui.utils.handlers.fluid.IMultiTankFluidHandler;
import brachy.modularui.utils.handlers.fluid.MultiTankFluidHandler;
import brachy.modularui.value.DoubleValue;
import brachy.modularui.widgets.slot.FluidSlot;
import brachy.modularui.widgets.slot.ItemSlot;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.IFluidTank;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.wrapper.EmptyItemHandler;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Function;

@NotNullByDefault
public class TestRecipeViewerGuis {

    private static final IItemHandlerModifiable EMPTY_INFINITE_ITEM_HANDLER = new EmptyItemHandler() {

        @Override
        public int getSlots() {
            return Integer.MAX_VALUE; // pls don't iterate UwU
        }
    };
    private static final IMultiTankFluidHandler EMPTY_MULTI_TANK_FLUID_HANDLER = new MultiTankFluidHandler() {

        @Override
        public int getTanks() {
            return Integer.MAX_VALUE; // pls don't iterate UwU
        }

        @Override
        public IFluidTank getFluidTank(int index) {
            return EmptyFluidTank.INSTANCE;
        }
    };

    public static IWidget buildViewerUI(TestMachine.Recipe recipe) {
        var panel = new ModularPanel<>("recipe_viewer_recipe")
                .coverChildren(60, 40)
                .invisible();
        IWidget recipeUI = TestMachine.Recipes.buildMachineUI(panel,
                EMPTY_INFINITE_ITEM_HANDLER, EMPTY_INFINITE_ITEM_HANDLER,
                EMPTY_MULTI_TANK_FLUID_HANDLER, EMPTY_MULTI_TANK_FLUID_HANDLER,
                DoubleValue.simulateProgress(5000), true);

        recipeUI.visitTransformAllChildren(w -> {
            if (w instanceof ItemSlot slot) {
                List<ItemStack> l = slot.getRecipeRole() == RecipeSlotRole.INPUT ? recipe.inItems : recipe.outItems;
                int index = slot.getSlot().getSlotIndex();
                ItemStack item = index >= l.size() ? ItemStack.EMPTY : l.get(index);
                return slot.toRecipeViewerSlot()
                        .value(item)
                        .tooltip(tooltip -> {
                            tooltip.newLine().add(Component.translatable("modularui.test"));
                        });
            } else if (w instanceof FluidSlot slot) {
                List<FluidStack> l = slot.getRecipeRole() == RecipeSlotRole.INPUT ? recipe.inFluids : recipe.outFluids;
                int index = slot.getSyncHandler().getTankIndex();
                FluidStack fluid = index < 0 || index >= l.size() ? FluidStack.EMPTY : l.get(index);
                return slot.toRecipeViewerSlot()
                        .value(fluid)
                        .tooltipBuilder(tooltip -> {
                            tooltip.addLine(Component.literal("Amount: " + fluid.getAmount() + " L")
                                    .withStyle(ChatFormatting.BLUE));
                            tooltip.addLine(Component
                                    .literal("Temperature: " + fluid.getFluid().getFluidType().getTemperature() + " K")
                                    .withStyle(ChatFormatting.RED));
                            String liquid = !fluid.getFluid().is(Tags.Fluids.GASEOUS) ? "liquid" : "gas";
                            tooltip.addLine(Component.literal("State: " + liquid).withStyle(ChatFormatting.GREEN));
                        });
            } else if (w instanceof IngredientProvider<?> slot) {
                return slot.toRecipeViewerSlot();
            }
            return w;
        });
        return panel.child(recipeUI);
    }

    public static void openTestRecipeViewerCategory() {
        if (ModularUI.Mods.JEI.isLoaded()) {
            JEI.openRecipeCategory();
        }
    }

    public static class JEI {

        public static final RecipeType<TestMachine.Recipe> RECIPE_TYPE = new RecipeType<>(ModularUI.id("machine"),
                TestMachine.Recipe.class);

        public static void openRecipeCategory() {
            ModularUIJeiPlugin.getRuntime().getRecipesGui().showTypes(List.of(RECIPE_TYPE));
        }

        public static void registerCategory(IRecipeCategoryRegistration registry) {
            registry.addRecipeCategories(new RecipeCategory(TestRecipeViewerGuis::buildViewerUI, r -> r.id));
        }

        public static void registerRecipes(IRecipeRegistration registry) {
            registry.addRecipes(RECIPE_TYPE, TestMachine.Recipes.list);
        }

        public static void registerRecipeCatalyst(IRecipeCatalystRegistration registry) {
            registry.addRecipeCatalyst(TestRegistration.TEST_MACHINE_BLOCK_ITEM.get(), RECIPE_TYPE);
        }

        public static class RecipeCategory extends ModularUIJeiCategory<TestMachine.Recipe> {

            protected RecipeCategory(Function<TestMachine.Recipe, IWidget> recipeUI,
                                     Function<TestMachine.Recipe, Identifier> recipeIdGetter) {
                super(recipeUI, recipeIdGetter);
            }

            @Override
            public RecipeType<TestMachine.Recipe> getRecipeType() {
                return RECIPE_TYPE;
            }

            @Override
            public int getMaxWidth() {
                return 112;
            }

            @Override
            public int getMaxHeight() {
                return 108;
            }

            @Override
            public void setupRecipeIngredients(IRecipeLayoutBuilder builder, TestMachine.Recipe recipe,
                                               IFocusGroup focuses) {
                builder.addSlot(RecipeIngredientRole.INPUT)
                        .addItemStacks(recipe.inItems)
                        .addIngredients(NeoForgeTypes.FLUID_STACK, recipe.inFluids);
                builder.addSlot(RecipeIngredientRole.OUTPUT)
                        .addItemStacks(recipe.outItems)
                        .addIngredients(NeoForgeTypes.FLUID_STACK, recipe.outFluids);
            }

            @Override
            public @Nullable Identifier getRegistryName(TestMachine.Recipe recipe) {
                return recipe.id;
            }
        }
    }
}
