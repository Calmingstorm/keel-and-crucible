#!/usr/bin/env python3
"""Project the pinned ModularUI client onto Fabric 1.21.1 (Mojang mappings)."""
from pathlib import Path
import re
import sys


class Port:
    def __init__(self, root):
        self.root = Path(root) / 'brachy/modularui'
        self.pending = {}

    def read(self, name):
        if name not in self.pending:
            self.pending[name] = (self.root / (name + '.java')).read_text(encoding='utf-8')
        return self.pending[name]

    def write(self, name, text):
        self.pending[name] = text

    def replace(self, name, old, new):
        text = self.read(name)
        if old not in text:
            raise ValueError(f'{name}: missing snapshot anchor {old!r}')
        self.write(name, text.replace(old, new))

    def span(self, name, start, end, text):
        source = self.read(name)
        a = source.index(start)
        b = source.index(end, a + len(start))
        self.write(name, source[:a] + text + source[b:])

    def imports(self, name, remove=(), add=()):
        source = self.read(name)
        for item in remove:
            source = re.sub(r'^import ' + re.escape(item) + r';\n', '', source, flags=re.M)
        if add:
            e = source.index(';') + 1
            source = source[:e] + '\n\n' + '\n'.join('import ' + t + ';' for t in add) + source[e:]
        self.write(name, source)

    def strip_neo(self, name):
        source = re.sub(r'^import net\.neoforged[^;]+;\n', '', self.read(name), flags=re.M)
        self.write(name, re.sub(r'^\s*@OnlyIn\(Dist\.CLIENT\)\n', '\n', source, flags=re.M))

    def omit(self, *names):
        for name in names:
            self.pending[name] = None

    def flush(self):
        for name, text in self.pending.items():
            path = self.root / (name + '.java')
            if text is None:
                path.unlink(missing_ok=True)
            else:
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(text, encoding='utf-8')


def screens(p):
    n = 'screen/ClientScreenHandler'
    p.strip_neo(n)
    p.imports(n, ('org.lwjgl.opengl.GL11',), (
        'brachy.modularui.animation.AnimatorManager',
        'net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents',
        'net.fabricmc.fabric.api.client.screen.v1.ScreenEvents',
        'net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents',
        'net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents',
    ))
    p.replace(n, '@EventBusSubscriber(modid = ModularUI.MOD_ID, value = Dist.CLIENT)\n', '')
    p.span(n, '    // we need to know the actual gui', '    public static void onFrameUpdate()', '''    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> onClientTick());
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            defaultContext.updateScreenArea(width, height);
            if (validateGui(screen)) currentScreen.onResize(width, height);
            OverlayStack.foreach(ms -> ms.onResize(width, height), false);
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, key, scan, mods) -> !keyInput(s, key, scan, mods, true));
            ScreenKeyboardEvents.allowKeyRelease(screen).register((s, key, scan, mods) -> !keyInput(s, key, scan, mods, false));
            ScreenMouseEvents.allowMouseClick(screen).register((s, x, y, button) -> !mouseButton(s, x, y, button, true));
            ScreenMouseEvents.allowMouseRelease(screen).register((s, x, y, button) -> !mouseButton(s, x, y, button, false));
            ScreenMouseEvents.allowMouseScroll(screen).register((s, x, y, wx, wy) -> !mouseScroll(s, x, y, wx, wy));
        });
    }

    private static boolean keyInput(Screen screen, int key, int scan, int mods, boolean press) {
        if (screen != Minecraft.getInstance().screen) return false;
        defaultContext.updateKey(key, scan, mods, press);
        if (validateGui(screen)) currentScreen.getContext().updateKey(key, scan, mods, press);
        return handleKeyboardInput(currentScreen, screen, press, InputPhase.EARLY, key, scan, mods)
                || (press && handleKeyboardInput(currentScreen, screen, true, InputPhase.LATE, key, scan, mods));
    }

    public static boolean charTyped(Screen screen, char character, int mods) {
        if (screen != Minecraft.getInstance().screen) return false;
        defaultContext.updateTypedChar(character, mods);
        if (validateGui(screen)) currentScreen.getContext().updateTypedChar(character, mods);
        return doAction(currentScreen, ms -> ms.charTyped(character, mods));
    }

    // Input can be delivered between frames (including the first frame after a resize).
    // Fabric supplies the current GUI-scaled coordinates; don't use the last rendered hover.
    private static void updatePointer(GuiContext context, double x, double y) {
        context.updateState((int) Math.floor(x), (int) Math.floor(y), context.getRenderPartialTicks());
    }

    private static boolean updatePointer(Screen screen, double x, double y) {
        if (screen != Minecraft.getInstance().screen) return false;
        updatePointer(defaultContext, x, y);
        foreach(currentScreen, ms -> {
            updatePointer(ms.getContext(), x, y);
            ms.getPanelManager().getOpenPanels().forEach(ModularPanel::findHoveredWidgets);
            ms.getContext().updateHoveredWidgets();
        });
        return true;
    }

    private static boolean mouseButton(Screen screen, double x, double y, int button, boolean press) {
        if (button == -1 || !updatePointer(screen, x, y)) return false;
        defaultContext.updateMouseButton(button, press);
        if (validateGui(screen)) currentScreen.getContext().updateMouseButton(button, press);
        if ((currentScreen != null && currentScreen.handleDraggableInput(button, press))
                || doAction(currentScreen, ms -> press ? ms.mousePressed(button) : ms.mouseReleased(button))) {
            RecipeViewerHandler.getCurrent().setSearchFocused(false);
            return true;
        }
        return false;
    }

    private static boolean mouseScroll(Screen screen, double x, double y, double wx, double wy) {
        if ((wx == 0 && wy == 0) || !updatePointer(screen, x, y)) return false;
        defaultContext.updateMouseWheel(wx, wy);
        if (validateGui(screen)) currentScreen.getContext().updateMouseWheel(wx, wy);
        return doAction(currentScreen, ms -> ms.mouseScrolled(wx, wy));
    }

    public static boolean mouseDragged(Screen screen, double x, double y, int button, double dx, double dy) {
        return updatePointer(screen, x, y) && doAction(currentScreen, ms -> ms.mouseDragged(button, dx, dy));
    }

    public static boolean render(Screen screen, GuiGraphics graphics, int mx, int my, float partialTick) {
        AnimatorManager.onDraw();
        defaultContext.setGraphics(graphics);
        defaultContext.updateState(mx, my, partialTick);
        defaultContext.reset();
        if (validateGui(screen)) {
            currentScreen.getContext().setGraphics(graphics);
            currentScreen.getContext().updateState(mx, my, partialTick);
            drawScreen(graphics, currentScreen, screen, mx, my, partialTick);
            return true;
        }
        return false;
    }

    private static void onClientTick() {
        OverlayStack.onTick();
        defaultContext.tick();
        if (validateGui()) currentScreen.onUpdate();
        ticks++;
    }

''')
    p.replace(n, 'private static void onGuiChanged(Screen oldScreen, Screen newScreen) {\n        if (oldScreen == newScreen) return;',
              'public static void onGuiChanged(Screen oldScreen, Screen newScreen) {\n        if (oldScreen == newScreen) return;\n        AnimatorManager.onClose();')
    p.replace(n, '.isActiveAndMatches(InputConstants.getKey(keyCode, scanCode))', '.matches(keyCode, scanCode)')
    p.replace(n, 'press && handleKeyboardInput(currentScreen, screen, true, InputPhase.LATE, key, scan, mods)',
              'press && screen == Minecraft.getInstance().screen\n'
              '                    && handleKeyboardInput(currentScreen, screen, true, InputPhase.LATE, key, scan, mods)')
    p.replace(n, '            // noinspection removal,UnstableApiUsage\n            NeoForge.EVENT_BUS.post(new ScreenEvent.BackgroundRendered(screen, guiGraphics));\n', '')
    p.replace(n, '        // noinspection UnstableApiUsage\n        NeoForge.EVENT_BUS.post(new ContainerScreenEvent.Render.Foreground(mcScreen, graphics, mouseX, mouseY));\n', '')
    p.replace(n, 'mcScreen.getGuiLeft()', 'acc.getLeftPos()')
    p.replace(n, 'mcScreen.getGuiTop()', 'acc.getTopPos()')
    p.replace(n, 'var font = IClientItemExtensions.of(stack).getFont(stack, IClientItemExtensions.FontContext.ITEM_COUNT);\n        if (font == null) font = ((ScreenAccessor) mcScreen).getFont();', 'var font = ((ScreenAccessor) mcScreen).getFont();')
    p.replace(n, 'mcScreen.renderables', '((ScreenAccessor) mcScreen).getRenderables()')
    p.replace(n, 'slot.getSlotIndex()', 'slot.getContainerSlot()')
    # ItemSlot also calls these helpers with its widget viewport pushed. Vanilla's
    # outside-panel, quick-craft and touchscreen tests all require screen coordinates.
    for method in ('mouseClicked', 'mouseReleased', 'mouseDragged'):
        p.replace(n, f'{method}(ctx.getMouseX(), ctx.getMouseY(),',
                  f'{method}(ctx.getAbsMouseX(), ctx.getAbsMouseY(),')
    p.imports(n, ('brachy.modularui.api.widget.Interactable',))
    p.replace(n, '    private static boolean debugToggleActive = false;\n', '')
    p.span(n, '        // debug mode C + CTRL + SHIFT + ALT', '        boolean hasLevel', '')
    p.replace(n, '    private static void invalidateCurrentScreen()', '''    public static void popGuiLayer() {
        Screen parent = currentScreen == null ? null : currentScreen.getContext().getParent();
        MCHelper.popScreen(parent != null, parent);
    }

    private static void invalidateCurrentScreen()''')
    p.replace('screen/ModularScreen', 'Minecraft.getInstance().popGuiLayer();', 'ClientScreenHandler.popGuiLayer();')
    p.imports('api/MCHelper', add=('brachy.modularui.screen.ClientScreenHandler',))
    p.replace('api/MCHelper', 'getMc().popGuiLayer();', 'ClientScreenHandler.popGuiLayer();')

    n = 'screen/viewport/ModularGuiContext'
    p.replace('screen/ModularPanel', '    private void findHoveredWidgets() {', '    void findHoveredWidgets() {')
    p.replace(n, '        List<LocatedWidget> newBelowMouse = this.screen.getPanelManager().getAllHoveredWidgetsList(false);',
              '''        updateHoveredWidgets();
    }

    @ApiStatus.Internal
    public void updateHoveredWidgets() {
        List<LocatedWidget> newBelowMouse = this.screen.getPanelManager().getAllHoveredWidgetsList(false);''')
    p.replace(n, '            checkHoverEnd(newBelowMouse, oldBelowMouse, IWidget::onMouseLeaveArea);\n        } else {',
              '''            checkHoverEnd(newBelowMouse, oldBelowMouse, IWidget::onMouseLeaveArea);
        } else {
            this.screen.getScreenWrapper().setHoveredSlot(null);''')

    n = 'animation/AnimatorManager'
    p.strip_neo(n)
    p.span(n, '    public static void init()', '        long time = Util.getMillis()', '    public static void onDraw() {\n')
    p.replace(n, '    @SubscribeEvent(priority = EventPriority.LOWEST)\n    public void onClose(ScreenEvent.Closing event) {', '    public static void onClose() {')

    n = 'core/mixins/client/ScreenAccessor'
    p.imports(n, add=('net.minecraft.client.gui.components.Renderable',))
    p.replace(n, '    @Accessor\n    Font getFont();', '    @Accessor\n    Font getFont();\n\n    @Accessor\n    List<Renderable> getRenderables();')
    p.replace('core/mixins/client/AbstractContainerScreenAccessor', '    @Accessor\n    void setLeftPos(int v);',
              '    @Accessor\n    int getLeftPos();\n\n    @Accessor\n    void setLeftPos(int v);\n\n    @Accessor\n    int getTopPos();')
    p.replace('core/mixins/client/AbstractWidgetMixin', 'opcode = Opcodes.PUTFIELD,', 'opcode = Opcodes.PUTFIELD,\n                    shift = At.Shift.AFTER,')


def mixins(p):
    n = 'core/mixins/client/MinecraftMixin'
    p.imports(n, add=('com.llamalad7.mixinextras.injector.wrapoperation.Operation',
                       'com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation'))
    p.span(n, '    @Inject(method = "setScreen"', '\n}', '''    @WrapOperation(method = "setScreen", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/Minecraft;screen:Lnet/minecraft/client/gui/screens/Screen;",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD))
    private void modularui$trackScreenChange(Minecraft client, Screen next, Operation<Void> original) {
        Screen previous = this.screen;
        original.call(client, next);
        ClientScreenHandler.onGuiChanged(previous, next);
    }''')

    p.write('core/mixins/client/ScreenRenderMixin', '''package brachy.modularui.core.mixins.client;

import brachy.modularui.overlay.OverlayStack;
import brachy.modularui.screen.ClientScreenHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class ScreenRenderMixin {
    @WrapOperation(method = "renderWithTooltip", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"))
    private void modularui$renderToolkit(Screen screen, GuiGraphics graphics, int x, int y, float tick,
                                         Operation<Void> vanilla) {
        if (!ClientScreenHandler.render(screen, graphics, x, y, tick)) vanilla.call(screen, graphics, x, y, tick);
    }

    @Inject(method = "renderWithTooltip", at = @At("TAIL"))
    private void modularui$renderOverlay(GuiGraphics graphics, int x, int y, float tick, CallbackInfo ci) {
        OverlayStack.draw(graphics, x, y, tick);
    }
}
''')

    # Fabric screen callbacks have no equivalent for typed characters or mouse dragging.
    p.write('core/mixins/client/KeyboardInputMixin', '''package brachy.modularui.core.mixins.client;

import brachy.modularui.screen.ClientScreenHandler;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardInputMixin {
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void modularui$type(long window, int codePoint, int mods, CallbackInfo ci) {
        if (window != minecraft.getWindow().getWindow() || minecraft.screen == null || minecraft.getOverlay() != null) return;
        boolean handled = false;
        for (char unit : Character.toChars(codePoint)) handled |= ClientScreenHandler.charTyped(minecraft.screen, unit, mods);
        if (handled) ci.cancel();
    }
}
''')

    # Only the vanilla hardware-input lambda: direct slot forwarding must not re-enter the toolkit.
    p.write('core/mixins/client/MouseInputMixin', '''package brachy.modularui.core.mixins.client;

import brachy.modularui.screen.ClientScreenHandler;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MouseHandler.class)
public abstract class MouseInputMixin {
    @WrapOperation(method = "method_55795", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseDragged(DDIDD)Z"))
    private boolean modularui$drag(Screen screen, double x, double y, int button, double dx, double dy,
                                  Operation<Boolean> vanilla) {
        return ClientScreenHandler.mouseDragged(screen, x, y, button, dx, dy)
                || vanilla.call(screen, x, y, button, dx, dy);
    }
}
''')

    n = 'core/ModularUIMixinPlugin'
    p.imports(n, ('net.neoforged.fml.loading.FMLLoader',), ('net.fabricmc.loader.api.FabricLoader',))
    p.span(n, '        if (FMLLoader.getLoadingModList().hasErrors())', '        mixinClassName =', '')
    p.replace(n, '!FMLLoader.isProduction()', 'FabricLoader.getInstance().isDevelopmentEnvironment()')
    p.replace(n, 'FMLLoader.getLoadingModList().getModFileById(modId) != null', 'FabricLoader.getInstance().isModLoaded(modId)')

    n = 'core/extensions/IRegistryFriendlyByteBufExtension'
    p.imports(n, ('net.neoforged.neoforge.network.connection.ConnectionType', 'io.netty.buffer.ByteBuf'))
    p.span(n, '    private RegistryFriendlyByteBuf self()', '    static RegistryFriendlyByteBuf createEmpty', '')
    p.replace(n, ', registryAccess, ConnectionType.NEOFORGE)', ', registryAccess)')
    p.span(n, '    default RegistryFriendlyByteBuf mui$wrapByteBuf', '\n}', '')
    p.omit('core/mixins/common/CombinedInvWrapperAccessor', 'core/mixins/common/RegistryFriendlyByteBufMixin',
           'core/mixins/common/ReloadableServerResourcesMixin', 'core/mixins/client/GuiGraphicsMixin')


def stencil(p):
    # The main framebuffer has separate startup/fallback and resize allocation paths. Both
    # require packed depth and stencil. Fabulous blits main depth into secondary
    # depth targets, so those attachments must use the same format on this client.
    for target, allocate, attach, predicate in (
        ('MainTarget', 'allocateDepthAttachment', 'createFrameBuffer', 'true'),
        ('RenderTarget', 'createBuffers', 'createBuffers', 'true'),
    ):
        ordinal = '' if target == 'MainTarget' else ', ordinal = 0'
        p.write('core/mixins/client/' + target + 'StencilMixin', f'''package brachy.modularui.core.mixins.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.MainTarget;
import com.mojang.blaze3d.pipeline.RenderTarget;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.nio.IntBuffer;

@Mixin({target}.class)
public abstract class {target}StencilMixin {{
    @WrapOperation(method = "{allocate}", at = @At(value = "INVOKE"{ordinal}, remap = false,
            target = "Lcom/mojang/blaze3d/platform/GlStateManager;_texImage2D(IIIIIIIILjava/nio/IntBuffer;)V"))
    private void modularui$allocate(int target, int level, int internal, int width, int height,
                                       int border, int format, int type, IntBuffer pixels, Operation<Void> original) {{
        if ({predicate} && format == GL11.GL_DEPTH_COMPONENT) {{
            original.call(target, level, GL30.GL_DEPTH32F_STENCIL8, width, height, border,
                    GL30.GL_DEPTH_STENCIL, GL30.GL_FLOAT_32_UNSIGNED_INT_24_8_REV, pixels);
        }} else original.call(target, level, internal, width, height, border, format, type, pixels);
    }}

    @WrapOperation(method = "{attach}", at = @At(value = "INVOKE", remap = false,
            target = "Lcom/mojang/blaze3d/platform/GlStateManager;_glFramebufferTexture2D(IIIII)V"))
    private void modularui$attach(int target, int attachment, int textureTarget, int texture,
                                  int level, Operation<Void> original) {{
        if ({predicate} && attachment == GL30.GL_DEPTH_ATTACHMENT) attachment = GL30.GL_DEPTH_STENCIL_ATTACHMENT;
        original.call(target, attachment, textureTarget, texture, level);
    }}
}}
''')


def event(p, name, clazz):
    p.strip_neo(name)
    p.imports(name, add=('net.fabricmc.fabric.api.event.Event', 'net.fabricmc.fabric.api.event.EventFactory'))
    p.replace(name, f'class {clazz} extends Event {{', f'''class {clazz} {{
    @FunctionalInterface
    public interface Listener extends java.util.function.Consumer<{clazz}> {{}}

    public static final Event<Listener> EVENT = EventFactory.createArrayBacked(Listener.class,
            listeners -> event -> {{ for (Listener listener : listeners) listener.accept(event); }});
''')


def widgets(p):
    event(p, 'screen/BuildPanelEvent', 'BuildPanelEvent')
    event(p, 'screen/event/OpenScreenEvent', 'OpenScreenEvent')
    event(p, 'theme/ReloadThemeEvent', 'ReloadThemeEvent')
    p.replace('overlay/OverlayStack', '''        if (i >= 0 && i < overlay.size() - 1) {
            overlay.remove(i);
        }
        overlay.add(screen);
        screen.onOpen();''', '''        if (i >= 0) {
            if (i < overlay.size() - 1) {
                overlay.remove(i);
                overlay.add(screen);
            }
            return;
        }
        overlay.add(screen);
        screen.onOpen();''')
    p.replace('theme/ReloadThemeEvent', '{@link net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent FMLConstructModEvent}', 'the client mod initializer')
    for name, old, new in (
        ('screen/ModularScreen', 'NeoForge.EVENT_BUS.post(new BuildPanelEvent.MainPanel(this))',
         'BuildPanelEvent.EVENT.invoker().accept(new BuildPanelEvent.MainPanel(this))'),
        ('screen/SecondaryPanel', 'NeoForge.EVENT_BUS.post(event)', 'BuildPanelEvent.EVENT.invoker().accept(event)'),
        ('theme/ThemeManager', 'NeoForge.EVENT_BUS.post(new ReloadThemeEvent())', 'ReloadThemeEvent.EVENT.invoker().accept(new ReloadThemeEvent())'),
        ('overlay/OverlayStack', 'NeoForge.EVENT_BUS.post(event)', 'OpenScreenEvent.EVENT.invoker().accept(event)'),
    ):
        p.strip_neo(name)
        p.replace(name, old, new)

    n = 'overlay/DebugOverlay'
    p.strip_neo(n)
    p.span(n, '\n                                .child(new ContextMenuButton<>("menu_hover_info")',
           '\n    private boolean logWidgetTrees', '));\n    }\n')

    n = 'screen/RichTooltip'
    p.strip_neo(n)
    p.imports(n, add=('brachy.modularui.core.mixins.client.AbstractContainerScreenAccessor',))
    p.replace(n, 'containerScreen.getSlotUnderMouse()', '((AbstractContainerScreenAccessor) containerScreen).getHoveredSlot()')
    p.replace(n, 'containerScreen.getGuiLeft()', '((AbstractContainerScreenAccessor) containerScreen).getLeftPos()')
    p.replace(n, 'containerScreen.getGuiTop()', '((AbstractContainerScreenAccessor) containerScreen).getTopPos()')
    p.span(n, '        // wrap the List<Either<Component, TooltipComponent>>', '        // rich event to gather additional tooltip', '')
    for var in ('richGatherEventPre', 'richGatherEventPost', 'event'):
        p.replace(n, f'        if (NeoForge.EVENT_BUS.post({var}).isCanceled()) return;',
                  f'        RichTooltipEvent.EVENT.invoker().accept({var});\n        if ({var}.isCanceled()) return;')

    n = 'screen/event/RichTooltipEvent'
    p.strip_neo(n)
    p.imports(n, add=('net.fabricmc.fabric.api.event.Event', 'net.fabricmc.fabric.api.event.EventFactory'))
    p.replace(n, '    private RichTooltipEvent() {}', '''    @FunctionalInterface
    public interface Listener extends java.util.function.Consumer<RichTooltipEvent> {}

    public static final Event<Listener> EVENT = EventFactory.createArrayBacked(Listener.class,
            listeners -> event -> { for (Listener listener : listeners) listener.accept(event); });

    @Getter @Setter private boolean canceled;''')
    p.replace(n, 'extends Event implements ICancellableEvent', 'extends RichTooltipEvent')
    p.replace(n, 'extends Gather implements ICancellableEvent', 'extends Gather')
    p.replace(n, 'extends RenderTooltipEvent.Pre implements ICancellableEvent', 'extends RichTooltipEvent')
    p.replace(n, 'extends RenderTooltipEvent.Color', 'extends RichTooltipEvent')
    p.replace(n, '    public static class Pre extends RichTooltipEvent {\n', '''    public static class Pre extends RichTooltipEvent {
        @Getter private final ItemStack itemStack;
        @Getter private final GuiGraphics graphics;
        @Getter @Setter private int x, y;
        @Getter private final int screenWidth, screenHeight;
        @Getter @Setter private Font font;
        @Getter private final List<ClientTooltipComponent> components;
        @Getter private final ClientTooltipPositioner positioner;
''')
    p.replace(n, '            super(stack, graphics, x, y, screenWidth, screenHeight, font, components, positioner);', '''            this.itemStack = stack;
            this.graphics = graphics;
            this.x = x;
            this.y = y;
            this.screenWidth = screenWidth;
            this.screenHeight = screenHeight;
            this.font = font;
            this.components = components;
            this.positioner = positioner;''')
    p.replace(n, '    public static class Color extends RichTooltipEvent {\n', '''    public static class Color extends RichTooltipEvent {
        @Getter private final ItemStack itemStack;
        @Getter private final GuiGraphics graphics;
        @Getter private final int x, y;
        @Getter private final Font font;
        @Getter private final List<ClientTooltipComponent> components;
        @Getter @Setter private int backgroundStart, backgroundEnd, borderStart, borderEnd;
''')
    p.replace(n, '            super(stack, graphics, x, y, font, background, borderStart, borderEnd, components);', '''            this.itemStack = stack;
            this.graphics = graphics;
            this.x = x;
            this.y = y;
            this.font = font;
            this.components = components;
            this.backgroundStart = this.backgroundEnd = background;
            this.borderStart = borderStart;
            this.borderEnd = borderEnd;''')


def drawables(p):
    n = 'drawable/GuiDraw'
    p.imports(n, ('net.neoforged.neoforge.client.event.RenderTooltipEvent',
                  'net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions',
                  'net.neoforged.neoforge.common.NeoForge'), (
                  'brachy.modularui.utils.FluidTextureType',
                  'net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry'))
    p.span(n, '        ResourceLocation fluidStill =', '        graphics.setColor(Color.getRedF(fluidColor)', '''        var state = fluid.defaultFluidState();
        var handler = FluidRenderHandlerRegistry.INSTANCE.get(fluid);
        TextureAtlasSprite sprite = FluidTextureType.STILL.map(state);
        // Fabric handlers return RGB (and vanilla water uses a biome tint); GUI fluids remain opaque.
        int fluidColor = handler == null ? 0xFFFFFFFF : 0xFF000000 | handler.getFluidColor(null, null, state);
''')
    p.span(n, '        RenderTooltipEvent.Color colorEvent;', '        backgroundTop = colorEvent.getBackgroundStart();', '''        var colorEvent = new RichTooltipEvent.Color(stack, graphics, x, y, context.getFont(),
                backgroundTop, borderColorStart, borderColorEnd, lines, tooltip);
        RichTooltipEvent.EVENT.invoker().accept(colorEvent);
''')
    # Mojang exposes only integer GuiGraphics text positions; translate the pose to keep subpixel layout.
    p.replace(n, '        graphics.pose().scale(scale, scale, 0f);\n        float sf = 1 / scale;\n        graphics.drawString(Minecraft.getInstance().font, text, x * sf, y * sf, color, shadow);',
              '        graphics.pose().translate(x, y, 0f);\n        graphics.pose().scale(scale, scale, 1f);\n        graphics.drawString(Minecraft.getInstance().font, text, 0, 0, color, shadow);')
    for name, old, a, b in (
        ('TextLine', 'this.text', 'x', 'y'), ('ComposedLine', 's', 'x', 'y + drawY'),
    ):
        p.replace('drawable/text/' + name, f'context.getGraphics().drawString(font, {old}, {a}, {b}, color, shadow);',
                  f'GuiDraw.drawText(context.getGraphics(), font, {old}, {a}, {b}, color, shadow);')
        p.imports('drawable/text/' + name, add=('brachy.modularui.drawable.GuiDraw',))
    p.imports(n, add=('net.minecraft.client.gui.Font',))
    p.replace(n, '    @SuppressWarnings("UnstableApiUsage")\n    public static void drawTooltipBackground', '''    public static void drawText(GuiGraphics graphics, Font font, FormattedCharSequence text,
                                float x, float y, int color, boolean shadow) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0f);
        graphics.drawString(font, text, 0, 0, color, shadow);
        graphics.pose().popPose();
    }

    @SuppressWarnings("UnstableApiUsage")
    public static void drawTooltipBackground''')

    n = 'utils/FluidTextureType'
    p.write(n, '''package brachy.modularui.utils;

import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.material.FluidState;

public enum FluidTextureType {
    STILL, FLOWING, OVERLAY;

    public TextureAtlasSprite map(FluidState state) {
        var handler = FluidRenderHandlerRegistry.INSTANCE.get(state.getType());
        if (handler != null) {
            TextureAtlasSprite[] sprites = handler.getFluidSprites(null, null, state);
            if (sprites != null && sprites.length > 0) {
                if (ordinal() < sprites.length && sprites[ordinal()] != null) return sprites[ordinal()];
                if (sprites[0] != null) return sprites[0];
            }
        }
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(MissingTextureAtlasSprite.getLocation());
    }
}
''')
    n = 'utils/SpriteHelper'
    p.imports(n, ('net.neoforged.neoforge.client.model.data.ModelData',))
    p.replace(n, ', ModelData.EMPTY, null)', ')')

    n = 'drawable/schema/BaseSchemaRenderer'
    p.imports(n, ('brachy.modularui.integration.embeddium.SodiumCompat',
                  'net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions',
                  'net.neoforged.neoforge.client.model.data.ModelData'))
    p.span(n, '            if (ModularUI.Mods.isSodiumLikeLoaded()) {', '            VertexBuffer vertexBuffer', '')
    p.span(n, '                    BakedModel model = blockRenderDispatcher.getBlockModel(blockState);', '\n                }\n            }', '''                    RenderType renderType = ItemBlockRenderTypes.getChunkRenderType(blockState);
                    BufferBuilder builder = getOrBeginLayer(bufferLayers, sectionBufferBuilders, renderType);
                    randomSource.setSeed(blockState.getSeed(pos));
                    poseStack.pushPose();
                    poseStack.translate(pos.getX(), pos.getY(), pos.getZ());
                    blockRenderDispatcher.renderBatched(blockState, pos, BaseSchemaRenderer.this.renderLevel,
                            poseStack, builder, true, randomSource);
                    poseStack.popPose();''')
    p.replace(n, '            var props = IClientFluidTypeExtensions.of(fluidState);\n', '')
    p.replace(n, '.map(props)', '.map(fluidState)')
    p.span(n, '            // NEO: fix flickering leaves', '            renderBlocks(renderResult, RenderType.cutout());',
           '            renderBlocks(renderResult, RenderType.cutoutMipped());\n')

    p.replace('drawable/text/RichText', 'component.asModular()', 'ModularComponent.of(component)')
    p.replace('api/drawable/Text', 'keys[0].asModular()', 'ModularComponent.of(keys[0])')
    p.replace('drawable/text/ModularComponent', 'extends MutableComponent implements Text {',
              'extends MutableComponent implements Text, ToModularComponent {')
    p.replace('drawable/schema/SchemaLevel', '        entity.onAddedToLevel();\n', '')
    p.span('drawable/schema/SchemaLevel', '    @Override\n    public void markAndNotifyBlock',
           '    @Override\n    public String gatherChunkSourceStats', '')


def main(root):
    p = Port(root)
    screens(p)
    mixins(p)
    stencil(p)
    widgets(p)
    drawables(p)
    p.flush()


if __name__ == '__main__':
    if len(sys.argv) != 2:
        raise SystemExit('usage: port_client.py GENERATED_JAVA_ROOT')
    main(sys.argv[1])
