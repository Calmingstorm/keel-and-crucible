package brachy.modularui.utils;

import brachy.modularui.api.layout.IViewportStack;
import brachy.modularui.screen.viewport.GuiContext;
import brachy.modularui.widget.sizer.Area;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

/**
 * Clips drawing to nested areas.
 * <p>
 * Minecraft 26.1 draws GUI elements after the screen has been extracted, so clipping is recorded on each element
 * through the GUI scissor stack. Each pushed area is transformed to screen space and replaced by its axis-aligned
 * bounding box. Shapes other than rectangles, and areas under rotation, therefore clip to their bounding box.
 */
public class Stencil {

    private static final ObjectArrayList<Area> stencils = new ObjectArrayList<>();

    private final GuiContext context;

    @ApiStatus.Internal
    public Stencil(GuiContext context) {
        this.context = context;
    }

    /**
     * Forgets all pushed areas. Called when a screen starts or stops drawing.
     */
    public static void reset() {
        stencils.clear();
    }

    /**
     * Pushes a stencil with the given area. The area is transformed with the current transformation of the context.
     */
    public void push(@NotNull Rectangle area) {
        push(area.x, area.y, area.width, area.height);
    }

    public void pushAtZero(@NotNull Rectangle area) {
        push(0, 0, area.width, area.height);
    }

    public void push(float x, float y, float w, float h) {
        push((int) Math.floor(x), (int) Math.floor(y), (int) Math.ceil(w), (int) Math.ceil(h));
    }

    /**
     * Pushes a stencil shape. Only the given bounding box clips; the shape itself is not drawn.
     *
     * @deprecated Minecraft 26.1 GUIs cannot clip to arbitrary shapes. Use a rectangle.
     */
    @Deprecated
    public void push(Runnable stencilShape, int x, int y, int w, int h) {
        push(x, y, w, h);
    }

    /**
     * @deprecated Minecraft 26.1 GUIs cannot clip to arbitrary shapes. Use a rectangle.
     */
    @Deprecated
    public void push(Runnable stencilShape, int x, int y, int w, int h, boolean hideStencilShape) {
        push(x, y, w, h);
    }

    public void push(int x, int y, int w, int h) {
        Area scissor = new Area(x, y, w, h);
        scissor.transformAndRectanglerize(this.context);
        if (!stencils.isEmpty()) {
            stencils.top().clamp(scissor);
        }
        stencils.add(scissor);
        GuiGraphicsExtractor graphics = this.context.getGraphics();
        if (graphics != null) {
            // the area is already in screen space, so push it without the current pose
            graphics.pose().pushMatrix();
            graphics.pose().identity();
            graphics.enableScissor(scissor.x, scissor.y, scissor.x + scissor.width, scissor.y + scissor.height);
            graphics.pose().popMatrix();
        }
    }

    /**
     * Removes the top most stencil
     */
    public void pop() {
        if (stencils.isEmpty()) {
            throw new IllegalStateException("Tried to pop an empty stencil stack!");
        }
        stencils.pop();
        GuiGraphicsExtractor graphics = this.context.getGraphics();
        if (graphics != null) {
            graphics.disableScissor();
        }
    }

    public static boolean isInsideScissorArea(Area area, IViewportStack stack) {
        if (stencils.isEmpty()) return true;
        Area.SHARED.set(0, 0, area.width, area.height);
        Area.SHARED.transformAndRectanglerize(stack);
        return stencils.top().intersects(Area.SHARED);
    }
}
