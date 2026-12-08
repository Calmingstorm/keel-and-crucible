package brachy.modularui.utils;

import brachy.modularui.api.widget.ResizeDragArea;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.cursor.CursorType;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.sdl.SDLMouse;

import java.awt.image.BufferedImage;

public class CursorHandler {

    public enum CursorIcon {

        DEFAULT,
        TEXT,
        POINTER,
        NOT_ALLOWED,
        CROSSHAIR,
        RESIZE_HORIZONTAL,
        RESIZE_VERTICAL,
        RESIZE_TL_BR,
        RESIZE_TR_BL,
        RESIZE_ALL,
    }

    // Allocate these only once, and only after SDL and the window are initialized.
    private static final class DiagonalCursors {

        static final CursorType TL_BR = createSafeCursor(SDLMouse.SDL_SYSTEM_CURSOR_NWSE_RESIZE, "modularui_nwse");
        static final CursorType TR_BL = createSafeCursor(SDLMouse.SDL_SYSTEM_CURSOR_NESW_RESIZE, "modularui_nesw");
    }

    public static void setCursorResizeIcon(@Nullable ResizeDragArea dragArea) {
        setCursorIcon(resizeIcon(dragArea));
    }

    public static void setCursorResizeIcon(GuiGraphicsExtractor graphics, @Nullable ResizeDragArea dragArea) {
        setCursorIcon(graphics, resizeIcon(dragArea));
    }

    private static CursorIcon resizeIcon(@Nullable ResizeDragArea dragArea) {
        if (dragArea == null) return CursorIcon.DEFAULT;
        return switch (dragArea) {
            case TOP_LEFT, BOTTOM_RIGHT -> CursorIcon.RESIZE_TL_BR;
            case TOP_RIGHT, BOTTOM_LEFT -> CursorIcon.RESIZE_TR_BL;
            case TOP, BOTTOM -> CursorIcon.RESIZE_VERTICAL;
            case RIGHT, LEFT -> CursorIcon.RESIZE_HORIZONTAL;
        };
    }

    public static void setCursorIcon(CursorIcon cursorIcon) {
        Minecraft.getInstance().getWindow().selectCursor(cursorType(cursorIcon));
    }

    public static void setCursorIcon(GuiGraphicsExtractor graphics, CursorIcon cursorIcon) {
        graphics.requestCursor(cursorType(cursorIcon));
    }

    private static CursorType cursorType(CursorIcon cursorIcon) {
        return switch (cursorIcon) {
            case DEFAULT -> CursorType.DEFAULT;
            case TEXT -> CursorTypes.IBEAM;
            case POINTER -> CursorTypes.POINTING_HAND;
            case CROSSHAIR -> CursorTypes.CROSSHAIR;
            case RESIZE_HORIZONTAL -> CursorTypes.RESIZE_EW;
            case RESIZE_VERTICAL -> CursorTypes.RESIZE_NS;
            case RESIZE_TL_BR -> DiagonalCursors.TL_BR;
            case RESIZE_TR_BL -> DiagonalCursors.TR_BL;
            case RESIZE_ALL -> CursorTypes.RESIZE_ALL;
            case NOT_ALLOWED -> CursorTypes.NOT_ALLOWED;
        };
    }

    public static void resetCursorIcon() {
        setCursorIcon(CursorIcon.DEFAULT);
    }

    public static CursorType createSafeCursor(int shape, String name) {
        return CursorType.createStandardCursor(shape, name, CursorType.DEFAULT);
    }

    /** Convert a cursor image to Minecraft's native image format. The caller owns the returned image. */
    public static NativeImage readCursorImage(BufferedImage img, boolean inverse, boolean transpose) {
        int width = transpose ? img.getHeight() : img.getWidth();
        int height = transpose ? img.getWidth() : img.getHeight();
        NativeImage image = new NativeImage(width, height, false);
        for (int y = 0; y < height; y++) {
            int sourceY = inverse ? y : height - 1 - y;
            for (int x = 0; x < width; x++) {
                image.setPixel(x, y, transpose ? img.getRGB(sourceY, x) : img.getRGB(x, sourceY));
            }
        }
        return image;
    }
}
