package com.gregtechceu.gtceu.fabric.client.render.ber;

import com.gregtechceu.gtceu.fabric.client.model.RenderSnapshots;
import com.gregtechceu.gtceu.fabric.render.ber.RotorHolderVisualState;

import net.minecraft.client.color.block.BlockColor;

/** Register on rotor holders only; signed emissive colors are read from the same immutable chunk snapshot. */
public final class RotorHolderTint {

    private RotorHolderTint() {}

    public static BlockColor withFallback(BlockColor baseColor) {
        return (state, view, pos, index) -> {
            if (view != null && pos != null &&
                    (index == RotorHolderVisualState.ROTOR_TINT || index == RotorHolderVisualState.EMISSIVE_ROTOR_TINT)) {
                int tint = RotorHolderVisualState.tint(RenderSnapshots.get(view, pos), index);
                if (tint != -1) return tint;
            }
            return baseColor.getColor(state, view, pos, index);
        };
    }
}
