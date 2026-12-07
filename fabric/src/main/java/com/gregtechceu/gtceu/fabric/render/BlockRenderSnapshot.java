package com.gregtechceu.gtceu.fabric.render;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Fabric port: immutable input to chunk model emission, not a serialization format. The block entity owns
 * syncing and publishing this value on the client, after all of the relevant gameplay fields have been applied.
 * No live block entity, item stack, capability, or client model belongs in the snapshot.
 *
 * @param paintColor RGB, or -1 for the native material color
 * @param connections six direction bits indexed by {@link Direction#get3DDataValue()}
 * @param blockedConnections six direction bits indexed the same way
 * @param appearance optional common connected-texture appearance; per-side facade appearance takes precedence
 */
public record BlockRenderSnapshot(Map<String, String> properties, int paintColor,
                                  int connections, int blockedConnections, Map<Direction, Cover> covers,
                                  @Nullable BlockState appearance, @Nullable BlockState frameState) {

    public static final BlockRenderSnapshot EMPTY = new BlockRenderSnapshot(Map.of(), -1, 0, 0, Map.of(), null);
    private static final int DIRECTION_MASK = 0x3f;

    public BlockRenderSnapshot {
        properties = Map.copyOf(properties);
        covers = Map.copyOf(covers);
        if (paintColor < -1 || paintColor > 0xffffff) throw new IllegalArgumentException("Not RGB: " + paintColor);
        if (((connections | blockedConnections) & ~DIRECTION_MASK) != 0) {
            throw new IllegalArgumentException("Not a six-direction connection mask");
        }
    }

    public BlockRenderSnapshot(Map<String, String> properties, int paintColor, int connections,
                               int blockedConnections, Map<Direction, Cover> covers, @Nullable BlockState appearance) {
        this(properties, paintColor, connections, blockedConnections, covers, appearance, null);
    }

    /** Model IDs are resolved against the current bake; overlay IDs are sprites on the block atlas. */
    public record Cover(@Nullable ResourceLocation model, @Nullable BlockState facade,
                        @Nullable ResourceLocation overlay, @Nullable ResourceLocation emissiveOverlay,
                        boolean renderPlate) {

        public Cover(@Nullable ResourceLocation model, @Nullable BlockState facade) {
            this(model, facade, null, null, facade == null || facade.canOcclude());
        }
    }
}
