package com.gregtechceu.gtceu.fabric.client.gui;

import net.minecraft.util.Mth;

import brachy.modularui.api.drawable.IDrawable;
import brachy.modularui.screen.viewport.GuiContext;
import brachy.modularui.theme.WidgetTheme;
import brachy.modularui.utils.Color;
import brachy.modularui.utils.MUIRenderTypes;

import java.util.function.DoubleSupplier;

/** The native semicircular machine dial, driven only by the menu's synchronized value. */
public final class MachineGauge implements IDrawable {

    private final DoubleSupplier fraction;
    private float angle = Float.NaN;

    public MachineGauge(DoubleSupplier fraction) {
        this.fraction = fraction;
    }

    @Override
    public void draw(GuiContext context, int x, int y, int width, int height, WidgetTheme theme) {
        float target = Mth.lerp(Mth.clamp((float) fraction.getAsDouble(), 0f, 1f), Mth.PI, 0f);
        angle = Float.isNaN(angle) ? target : (angle + target) / 2f;
        float sin = Mth.sin(-angle);
        float cos = Mth.cos(-angle);
        float half = height / 2f;
        int color = Color.BLACK.brighterSafe(4);

        var graphics = context.getGraphics();
        var pose = graphics.pose().last().pose();
        var needle = graphics.bufferSource().getBuffer(MUIRenderTypes.guiTriangleStrip());
        needle.addVertex(pose, x + width * cos, y + width * sin, 0).setColor(color);
        needle.addVertex(pose, x + half * sin, y - half * cos, 0).setColor(color);
        needle.addVertex(pose, x - half * sin, y + half * cos, 0).setColor(color);
        needle.addVertex(pose, x - half * cos, y - half * sin, 0).setColor(color);
    }
}
