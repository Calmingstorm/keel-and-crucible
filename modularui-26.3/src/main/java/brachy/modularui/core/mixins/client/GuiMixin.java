package brachy.modularui.core.mixins.client;

import brachy.modularui.screen.ClientScreenHandler;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiMixin {

    @Shadow
    private @Nullable Screen screen;

    @Inject(method = "setScreen(Lnet/minecraft/client/gui/screens/Screen;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;removed()V"))
    private void modularui$trackRealScreenClose(@Nullable Screen nextScreen, CallbackInfo ci) {
        // Vanilla and NeoForge's Opening event have already resolved the next screen.
        // Closing alone also fires on screen swaps, which must not dispose the menu stack.
        if (nextScreen == null) {
            ClientScreenHandler.onCloseScreens(this.screen);
        }
    }
}
