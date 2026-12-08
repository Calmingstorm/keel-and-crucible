package brachy.modularui.core.mixins.rei;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import me.shedaniel.rei.impl.client.gui.widget.EntryWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EntryWidget.class)
public interface EntryWidgetAccessor {

    @Invoker(value = "drawHighlighted", remap = false)
    void modularui$invokeDrawHighlighted(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta);
}
