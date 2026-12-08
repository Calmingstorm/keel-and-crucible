package brachy.modularui.integration.jei;

import brachy.modularui.drawable.TooltipComponentIcon;
import brachy.modularui.integration.recipeviewer.RecipeViewerSlotWidget;
import brachy.modularui.integration.recipeviewer.entry.EntryList;
import brachy.modularui.screen.viewport.ModularGuiContext;
import brachy.modularui.theme.WidgetThemeEntry;
import brachy.modularui.utils.TooltipLines;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.world.item.ItemStack;

import lombok.Getter;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.inputs.RecipeSlotUnderMouse;
import mezz.jei.api.gui.widgets.ISlottedRecipeWidget;
import mezz.jei.common.gui.JeiTooltip;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * A widget that draws a recipe slot built by JEI.
 * Ingredient changes after building will only change the displayed ingredients.
 */
@ApiStatus.Internal
public class JeiRecipeViewerSlot<I, T> extends RecipeViewerSlotWidget<I, JeiRecipeViewerSlot<I, T>>
                                implements ISlottedRecipeWidget {

    @Getter
    private @Nullable IRecipeSlotDrawable slotWidget;
    private boolean configured;
    private boolean overrideDisplay;

    public JeiRecipeViewerSlot(Class<I> ingredientClass) {
        super(ingredientClass);

        size(18, 18);
        tooltipAutoUpdate(true);
        tooltipDynamic(tooltip -> {
            if (slotWidget != null) {
                JeiTooltip tooltipBuilder = new JeiTooltip();
                // TODO ask mezz for new API for this
                // noinspection removal
                slotWidget.getTooltip(tooltipBuilder);
                tooltipBuilder.getLines().forEach(line -> {
                    line.ifLeft(text -> {
                        tooltip.addLine(TooltipLines.asComponent(text));
                    }).ifRight(component -> {
                        tooltip.addDrawableLine(new TooltipComponentIcon(component, false));
                    });
                });
            }
        });
    }

    public void setSlotWidget(IRecipeSlotDrawable slotWidget) {
        this.slotWidget = slotWidget;
        if (this.entries != null) rebuildRealSlot();
    }

    @Override
    public JeiRecipeViewerSlot<I, T> value(EntryList<I> entryList) {
        if (this.configured || this.slotWidget != null) {
            this.overrideDisplay = true;
        }
        return super.value(entryList);
    }

    @Override
    protected void rebuildRealSlot() {
        if (!this.overrideDisplay || this.slotWidget == null || this.entries == null) return;

        // Clear the previous override because the ingredient consumer appends each update.
        this.slotWidget.clearDisplayOverrides();
        this.slotWidget.createDisplayOverrides().addIngredientsUnsafe(this.entries.getStacks().stream()
                .map(this.renderMappingFunction)
                .toList());
    }

    @ApiStatus.Internal
    public void configureJeiSlotBuilder(IRecipeSlotBuilder builder) {
        if (this.entries != null) {
            builder.addIngredientsUnsafe(this.entries.getStacks().stream()
                    .map(this.renderMappingFunction)
                    .toList());
        }
        // mmm I love off-by-one errors
        builder.setPosition(1, 1);
        this.configured = true;
    }

    @Override
    public void draw(ModularGuiContext context, WidgetThemeEntry<?> widgetTheme) {
        if (this.slotWidget == null) {
            drawUnslottedItem(context.getGraphics());
            return;
        }
        this.slotWidget.draw(context.getGraphics(), isHovering());
    }

    /**
     * A slot created after JEI laid out the recipe, such as in a dynamic widget, gets no JEI slot. Draw its first
     * item as EMI's slots would, so that the slot does not show empty.
     */
    private void drawUnslottedItem(GuiGraphicsExtractor graphics) {
        if (this.entries == null || this.entries.getStacks().isEmpty()) return;
        if (!(this.renderMappingFunction.apply(this.entries.getStacks().get(0)) instanceof ItemStack stack) ||
                stack.isEmpty()) {
            return;
        }
        int x = (getArea().width - 16) / 2;
        int y = (getArea().height - 16) / 2;
        graphics.item(stack, x, y);
        graphics.itemDecorations(Minecraft.getInstance().font, stack, x, y);
    }

    /*
     * @Override
     * public Result onMousePressed(int button) {
     * return this.slotWidget.mouseClicked(getContext().getMouseX(), getContext().getMouseY(), button) ? Result.SUCCESS
     * : Result.ACCEPT;
     * }
     * 
     * @Override
     * public Result onKeyPressed(int keyCode, int scanCode, int modifiers) {
     * return this.slotWidget.keyPressed(keyCode, scanCode, modifiers) ? Result.SUCCESS : Result.ACCEPT;
     * }
     */

    @Override
    public Optional<RecipeSlotUnderMouse> getSlotUnderMouse(double mouseX, double mouseY) {
        if (isHovering() && slotWidget != null) {
            return Optional.of(new RecipeSlotUnderMouse(slotWidget, getArea().x, getArea().y));
        }
        return Optional.empty();
    }

    @Override
    public ScreenPosition getPosition() {
        return new ScreenPosition(getArea().x, getArea().y);
    }

    // disable JEI draw functionality
    @Override
    public void drawWidget(GuiGraphicsExtractor guiGraphics, double mouseX, double mouseY) {}
}
