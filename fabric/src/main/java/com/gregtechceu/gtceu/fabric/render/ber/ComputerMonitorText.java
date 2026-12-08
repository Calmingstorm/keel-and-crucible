package com.gregtechceu.gtceu.fabric.render.ber;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Objects;

/** Face and resolved display lines from a computer monitor cover; no ComputerCraft classes cross the seam. */
public record ComputerMonitorText(Direction face, List<Component> lines) {

    public ComputerMonitorText {
        Objects.requireNonNull(face);
        lines = lines.stream().map(line -> (Component) line.copy()).toList();
    }

    @Override
    public List<Component> lines() {
        return lines.stream().map(line -> (Component) line.copy()).toList();
    }
}
