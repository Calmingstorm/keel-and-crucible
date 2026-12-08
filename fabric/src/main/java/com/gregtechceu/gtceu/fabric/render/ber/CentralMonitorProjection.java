package com.gregtechceu.gtceu.fabric.render.ber;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Fabric render adapter for the synchronized state consumed by CentralMonitorRender on main. */
public record CentralMonitorProjection(boolean formed, boolean working, Direction front, int rightDist, int upDist,
                                       List<BlockPos> monitorPositions, List<Group> groups) {

    public CentralMonitorProjection {
        Objects.requireNonNull(front, "front");
        monitorPositions = monitorPositions.stream().map(BlockPos::immutable).toList();
        groups = List.copyOf(groups);
    }

    public interface Provider {

        CentralMonitorProjection centralMonitorProjection();
    }

    public boolean displaysContent() {
        return formed && working;
    }

    /** Matches main's inclusive block bounds; positions are absolute display parts, not the rectangular grid. */
    public AABB renderBounds(BlockPos controller) {
        AABB bounds = AABB.encapsulatingFullBlocks(controller.offset(-1, -1, -1), controller.offset(1, 1, 1));
        for (BlockPos display : monitorPositions) {
            bounds = bounds.minmax(new AABB(display));
        }
        return bounds;
    }

    /** Cells are in monitor coordinates (X right, Y down), relative to the entire display origin. */
    public record Group(List<BlockPos> relativeCells, List<Module> modules) {

        public Group {
            relativeCells = relativeCells.stream().map(BlockPos::immutable).distinct().sorted(
                    Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingInt(BlockPos::getX)).toList();
            modules = List.copyOf(modules);
        }
    }

    /** Ordered renderable projections of the installed slot-zero item's module components. */
    public sealed interface Module permits Text, Image {}

    public record Text(double scale, List<Component> lines, List<Graphic> graphics) implements Module {

        public Text(double scale, List<Component> lines) {
            this(scale, lines, List.of());
        }

        public Text {
            scale = Double.isFinite(scale) ? Math.max(scale, 0.0001) : 1;
            lines = lines.stream().map(Text::snapshot).toList();
            graphics = List.copyOf(graphics);
        }

        private static Component snapshot(Component component) {
            // A record/list copy alone leaves MutableComponent trees shared with packet/gameplay state.
            return ComponentSerialization.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, component)
                    .flatMap(data -> ComponentSerialization.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, data))
                    .result().orElseGet(() -> Component.literal(component.getString()));
        }
    }

    /** An already resolved image texture, owned and reloaded by the provider, not fetched by the BER. */
    public record Image(ResourceLocation texture) implements Module {

        public Image {
            Objects.requireNonNull(texture, "texture");
        }
    }

    /** A resolved textured placeholder in a text module's ordered graphics layers. */
    public record Graphic(float x, float y, float x2, float y2, ResourceLocation texture) {

        public Graphic {
            Objects.requireNonNull(texture, "texture");
            if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(x2) || !Float.isFinite(y2) ||
                    x2 <= x || y2 <= y) {
                throw new IllegalArgumentException("Invalid monitor graphic bounds");
            }
        }

        public boolean fits(Group group, BlockPos origin) {
            // Main tests the cell containing the upper endpoint, treating exact block boundaries as exclusive.
            return x >= 0 && y >= 0 && group.relativeCells().contains(origin.offset(
                    (int) Math.ceil(x2) - 1, (int) Math.ceil(y2) - 1, 0));
        }
    }
}
