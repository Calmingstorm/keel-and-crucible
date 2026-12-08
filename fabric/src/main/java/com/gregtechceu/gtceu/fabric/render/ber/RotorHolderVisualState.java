package com.gregtechceu.gtceu.fabric.render.ber;

import com.gregtechceu.gtceu.fabric.render.BlockRenderSnapshot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;

/**
 * Fabric projection of RotorHolderPartMachine and GTMachineModels' rotor holder variants. Not applicable to the
 * plain turbine casing blocks. The stock spinning model swaps in an atlas-animated sprite, not rotating geometry.
 */
public record RotorHolderVisualState(boolean formed, boolean hasRotor, boolean spinning, boolean emissive) {

    public static final int ROTOR_TINT = 2;
    public static final int EMISSIVE_ROTOR_TINT = -103;
    private static final String ROTOR_COLOR = "gtceu:rotor_argb";
    // F07 MachineModelGeometry moves emissive (rank 4) quads outward by four layer steps.
    private static final double FRONT_MARGIN = 4.0 / 1024.0;

    /** Call with the validated installed rotor, not merely a nonempty inventory slot. */
    public static RotorHolderVisualState project(boolean formed, boolean hasRotor, int rotorSpeed,
                                                 boolean emissiveRotorMaterial) {
        return new RotorHolderVisualState(formed, hasRotor, rotorSpeed > 0, hasRotor && emissiveRotorMaterial);
    }

    /** Publish the returned F07 snapshot before scheduling the model rebuild; keeps other machine properties intact. */
    public BlockRenderSnapshot applyTo(BlockRenderSnapshot base) {
        return applyTo(base, -1);
    }

    /** The stock faces, both normal and fullbright, use the installed material's primary ARGB. */
    public BlockRenderSnapshot applyTo(BlockRenderSnapshot base, int materialArgb) {
        var properties = new HashMap<>(base.properties());
        properties.put("is_formed", Boolean.toString(formed));
        properties.put("has_rotor", Boolean.toString(hasRotor));
        properties.put("rotor_spinning", Boolean.toString(spinning));
        properties.put("emissive_rotor", Boolean.toString(emissive));
        if (hasRotor && materialArgb != -1) properties.put(ROTOR_COLOR, Integer.toString(materialArgb));
        else properties.remove(ROTOR_COLOR);
        return new BlockRenderSnapshot(properties, base.paintColor(), base.connections(), base.blockedConnections(),
                base.covers(), base.appearance(), base.frameState());
    }

    public static int tint(BlockRenderSnapshot snapshot, int index) {
        if (index != ROTOR_TINT && index != EMISSIVE_ROTOR_TINT) return -1;
        var color = snapshot.properties().get(ROTOR_COLOR);
        return color == null ? -1 : Integer.parseInt(color);
    }

    /**
     * Holder plus authored 3×3 front-plane envelope (formed ring/base and optional rotor, including the F07 layer
     * offset). The normal chunk renderer owns culling; this does not make quads independent of the holder section.
     */
    public AABB worldBounds(BlockPos holder, Direction front) {
        var box = new AABB(holder);
        if (!formed) return box;
        var plane = switch (front.getAxis()) {
            case X -> box.inflate(0, 1, 1);
            case Y -> box.inflate(1, 0, 1);
            case Z -> box.inflate(1, 1, 0);
        };
        return plane.expandTowards(new Vec3(front.getStepX() * FRONT_MARGIN, front.getStepY() * FRONT_MARGIN,
                front.getStepZ() * FRONT_MARGIN));
    }
}
