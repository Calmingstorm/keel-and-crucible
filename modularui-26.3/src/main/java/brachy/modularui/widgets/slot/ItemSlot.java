package brachy.modularui.widgets.slot;

import brachy.modularui.api.ITheme;
import brachy.modularui.api.IThemeApi;
import brachy.modularui.api.value.ISyncOrValue;
import brachy.modularui.api.widget.IVanillaSlot;
import brachy.modularui.api.widget.Interactable;
import brachy.modularui.core.mixins.client.AbstractContainerScreenAccessor;
import brachy.modularui.core.mixins.client.ScreenAccessor;
import brachy.modularui.drawable.GuiDraw;
import brachy.modularui.integration.recipeviewer.RecipeSlotRole;
import brachy.modularui.integration.recipeviewer.entry.item.ItemStackList;
import brachy.modularui.integration.recipeviewer.handlers.IngredientProvider;
import brachy.modularui.screen.ClientScreenHandler;
import brachy.modularui.screen.RichTooltip;
import brachy.modularui.screen.viewport.ModularGuiContext;
import brachy.modularui.theme.SlotTheme;
import brachy.modularui.theme.WidgetThemeEntry;
import brachy.modularui.value.sync.ItemSlotSyncHandler;
import brachy.modularui.widget.Widget;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.IndexModifier;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.StacksResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

import lombok.Getter;
import lombok.Setter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.UnaryOperator;

public class ItemSlot extends Widget<ItemSlot> implements IVanillaSlot, Interactable, IngredientProvider<ItemStack> {

    public static final int SIZE = 18;

    @Getter
    private RecipeSlotRole recipeRole = RecipeSlotRole.RENDER_ONLY;

    public static ItemSlot create(boolean phantom) {
        return phantom ? new PhantomItemSlot() : new ItemSlot();
    }

    private ItemSlotSyncHandler syncHandler;
    private RichTooltip tooltip;
    @Setter
    protected UnaryOperator<ItemStack> itemHook;

    public ItemSlot() {
        itemTooltip().autoUpdate(true);// .setHasTitleMargin(true);
        itemTooltip().tooltipBuilder(tooltip -> {
            if (!isSynced()) return;
            ItemStack stack = getSlot().getItem();
            buildTooltip(stack, tooltip);
        });
    }

    @Override
    public void onInit() {
        if (getScreen().isOverlay()) {
            throw new IllegalStateException("Overlays can't have slots!");
        }
        size(SIZE);
    }

    @Override
    public boolean isValidSyncOrValue(@NotNull ISyncOrValue syncOrValue) {
        return syncOrValue instanceof ItemSlotSyncHandler;
    }

    @Override
    protected void setSyncOrValue(@NotNull ISyncOrValue syncOrValue) {
        super.setSyncOrValue(syncOrValue);
        this.syncHandler = syncOrValue.castOrThrow(ItemSlotSyncHandler.class);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        boolean shouldBeEnabled = areAncestorsEnabled();
        if (shouldBeEnabled != getSlot().isActive()) {
            this.syncHandler.setEnabled(shouldBeEnabled, true);
        }
    }

    @Override
    public void draw(ModularGuiContext context, WidgetThemeEntry<?> widgetTheme) {
        if (this.syncHandler == null) return;
        drawSlot(context, getSlot());
    }

    @Override
    public void drawOverlay(ModularGuiContext context, WidgetThemeEntry<?> widgetTheme) {
        super.drawOverlay(context, widgetTheme);
        drawOverlay(context);
    }

    protected void drawOverlay(ModularGuiContext context) {
        if (isHovering()) {
            GuiDraw.drawRect(context.getGraphics(), 1, 1, 16, 16, getSlotHoverColor());
        }
    }

    @Override
    public void drawForeground(ModularGuiContext context) {
        RichTooltip tooltip = getTooltip();
        if (tooltip != null && !context.getUISettings().drawTooltipExternally() &&
                isHoveringFor(tooltip.showUpTimer())) {
            tooltip.draw(context, getSlot().getItem());
        }
    }

    public void buildTooltip(ItemStack stack, RichTooltip tooltip) {
        if (stack.isEmpty()) return;
        tooltip.addFromItem(stack);
    }

    @Override
    public WidgetThemeEntry<?> getWidgetThemeEntryInternal(ITheme theme) {
        PlayerSlotType playerSlotType = this.syncHandler != null ? this.syncHandler.getPlayerSlotType() : null;
        if (playerSlotType == null) return theme.getWidgetThemeEntry(IThemeApi.ITEM_SLOT);
        return switch (playerSlotType) {
            case HOTBAR -> theme.getWidgetThemeEntry(IThemeApi.ITEM_SLOT_PLAYER_HOTBAR);
            case MAIN_INVENTORY -> theme.getWidgetThemeEntry(IThemeApi.ITEM_SLOT_PLAYER_MAIN_INV);
            case OFFHAND -> theme.getWidgetThemeEntry(IThemeApi.ITEM_SLOT_PLAYER_OFFHAND);
            case ARMOR -> theme.getWidgetThemeEntry(IThemeApi.ITEM_SLOT_PLAYER_ARMOR);
        };
    }

    public int getSlotHoverColor() {
        WidgetThemeEntry<SlotTheme> entry = getWidgetThemeEntry(getTheme(), SlotTheme.class);
        return entry.theme().getSlotHoverColor();
    }

    @Override
    public @NotNull Result onMousePressed(int button) {
        ClientScreenHandler.clickSlot(getScreen(), getSlot());
        return Result.SUCCESS;
    }

    @Override
    public boolean onMouseReleased(int button) {
        ClientScreenHandler.releaseSlot();
        return true;
    }

    @Override
    public void onMouseDrag(int button, double dragX, double dragY) {
        ClientScreenHandler.dragSlot(button, dragX, dragY);
    }

    public ModularSlot getSlot() {
        return this.syncHandler.getSlot();
    }

    @Override
    public Slot getVanillaSlot() {
        return this.syncHandler.getSlot();
    }

    @Override
    public boolean handleAsVanillaSlot() {
        return true;
    }

    @Override
    public @NotNull ItemSlotSyncHandler getSyncHandler() {
        if (this.syncHandler == null) {
            throw new IllegalStateException("Widget is not initialised!");
        }
        return this.syncHandler;
    }

    public RichTooltip getItemTooltip() {
        return super.getTooltip();
    }

    public RichTooltip itemTooltip() {
        return super.tooltip();
    }

    @Override
    public @Nullable RichTooltip getTooltip() {
        if (isSynced() && !getSlot().getItem().isEmpty()) {
            return getItemTooltip();
        }
        return tooltip;
    }

    @Override
    public ItemSlot tooltip(RichTooltip tooltip) {
        this.tooltip = tooltip;
        return this;
    }

    @Override
    public @NotNull RichTooltip tooltip() {
        if (this.tooltip == null) {
            this.tooltip = new RichTooltip().parent(this);
        }
        return this.tooltip;
    }

    public ItemSlot slot(ModularSlot slot) {
        return syncHandler(new ItemSlotSyncHandler(slot));
    }

    public ItemSlot slot(StacksResourceHandler<ItemStack, ItemResource> itemHandler, int index) {
        return slot(new ModularSlot(itemHandler, index));
    }

    public ItemSlot slot(ResourceHandler<ItemResource> itemHandler, IndexModifier<ItemResource> modifier, int index) {
        return slot(new ModularSlot(itemHandler, modifier, index));
    }

    public ItemSlot syncHandler(ItemSlotSyncHandler syncHandler) {
        setSyncOrValue(ISyncOrValue.orEmpty(syncHandler));
        return this;
    }

    private void drawSlot(ModularGuiContext context, ModularSlot slot) {
        // TODO: NEA animations
        Screen screen = getScreen().getScreenWrapper().wrappedScreen();
        if (!(screen instanceof AbstractContainerScreen<?> containerScreen)) {
            throw new IllegalStateException("The gui must be an instance of GuiContainer if it contains slots!");
        }

        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) containerScreen;
        ItemStack slotStack = slot.getItem();
        boolean isDragPreview = false;

        ItemStack carried = containerScreen.getMenu().getCarried();
        int amount = -1;
        String format = null;

        if (!getSyncHandler().isPhantom() && acc.getIsQuickCrafting() && acc.getQuickCraftSlots().contains(slot) &&
                !carried.isEmpty()) {
            if (acc.getQuickCraftSlots().size() == 1) {
                return;
            }

            if (AbstractContainerMenu.canItemQuickReplace(slot, carried, true) &&
                    getScreen().getContainer().canDragTo(slot)) {
                slotStack = carried.copy();
                isDragPreview = true;

                int maxSize = Math.min(slotStack.getMaxStackSize(), slot.getMaxStackSize(slotStack));
                amount = slot.getItem().getCount();
                amount += AbstractContainerMenu.getQuickCraftPlaceCount(acc.getQuickCraftSlots().size(),
                        acc.getQuickCraftingType(), slotStack);
                if (amount > maxSize) {
                    amount = maxSize;
                    format = ChatFormatting.YELLOW.toString();
                }
            } else {
                acc.getQuickCraftSlots().remove(slot);
                acc.invokeRecalculateQuickCraftRemaining();
            }
        }

        float z = context.getCurrentDrawingZ() + 100;

        if (isDragPreview) {
            GuiDraw.drawRect(context.getGraphics(), 1, 1, 16, 16, 0x80FFFFFF);
        }

        if (!slotStack.isEmpty()) {
            context.getGraphics().item(slotStack, 1, 1);
            if (amount < 0) {
                amount = slotStack.getCount();
            }
            GuiDraw.drawStandardSlotAmountText(context, amount, format, getArea(), z);

            // Count of one suppresses vanilla's count, but leaves durability and other decorators intact.
            context.getGraphics().itemDecorations(((ScreenAccessor) screen).getFont(),
                    slotStack.copyWithCount(1), 1, 1, null);
        }
    }

    @Override
    public ItemStackList getIngredients() {
        return ItemStackList.of(this.syncHandler.getSlot().getItem());
    }

    @Override
    public @NotNull Class<ItemStack> ingredientClass() {
        return ItemStack.class;
    }

    public ItemSlot recipeRole(RecipeSlotRole recipeRole) {
        this.recipeRole = recipeRole;
        return this;
    }

    @Override
    public UnaryOperator<ItemStack> renderMappingFunction() {
        return this.itemHook != null ? this.itemHook : UnaryOperator.identity();
    }
}
