package com.gregtechceu.gtceu.fabric.render.ber;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Fabric projection of FluidAreaRender and its trait; immutable data owned by each controller. */
public record FluidAreaRenderState(FluidVariant fluid, Set<BlockPos> offsets, List<Direction> faces,
                                   PlaneStyle style) {

    public static final int VIEW_DISTANCE = 32;

    public FluidAreaRenderState {
        Objects.requireNonNull(fluid);
        // Set.copyOf alone would retain mutable BlockPos instances from pattern walkers.
        offsets = offsets.stream().map(BlockPos::immutable).collect(Collectors.toUnmodifiableSet());
        faces = List.copyOf(faces);
        Objects.requireNonNull(style);
    }

    /**
     * Project after syncing formation, orientation, offsets and recipe state. Offsets are controller-relative in
     * world axes (already rotated by the pattern). Pass empty offsets when the render trait is absent. For recipe
     * areas pass the chosen fluid of the last unrolled recipe (output ingredients before inputs, first nonempty
     * fluid of the chosen ingredient), or blank; fixed areas survive idle, recipe areas do not. No shared cache or
     * 20-tick renderer polling: a new snapshot takes effect immediately.
     */
    public static FluidAreaRenderState project(boolean formed, boolean active, Collection<BlockPos> offsets,
                                               Direction front, Direction up, boolean flipped, List<Face> drawnFaces,
                                               FluidVariant fixedFluid, FluidVariant recipeFluid, PlaneStyle style) {
        Objects.requireNonNull(fixedFluid);
        Objects.requireNonNull(recipeFluid);
        FluidVariant visibleFluid = !formed ? FluidVariant.blank() :
                !fixedFluid.isBlank() ? fixedFluid : active ? recipeFluid : FluidVariant.blank();
        List<Face> relative = drawnFaces.isEmpty() ? List.of(Face.UP) : drawnFaces;
        return new FluidAreaRenderState(visibleFluid, formed ? Set.copyOf(offsets) : Set.of(),
                relative.stream().map(face -> face.planeDirection(front, up, flipped)).toList(), style);
    }

    public boolean visible() {
        return !fluid.isBlank() && !offsets.isEmpty() && !faces.isEmpty();
    }

    /** A conservative world-space union of translated tiles; neither local offsets nor view distance are world bounds. */
    public Optional<AABB> worldBounds(BlockPos controller) {
        if (!visible()) return Optional.empty();
        AABB tiles = null;
        for (BlockPos offset : offsets) {
            AABB tile = new AABB(controller.offset(offset));
            tiles = tiles == null ? tile : tiles.minmax(tile);
        }
        AABB bounds = Objects.requireNonNull(tiles);
        for (Direction face : faces) {
            Vec3 shift = style.translation(face);
            bounds = bounds.minmax(tiles.move(shift.x, shift.y, shift.z));
        }
        return Optional.of(bounds);
    }

    // RelativeDirection plus the horizontal inversion required by main's FluidBlockRenderer quad convention.
    public enum Face {
        UP, DOWN, LEFT, RIGHT, FRONT, BACK;

        public Direction planeDirection(Direction front, Direction up, boolean flipped) {
            Direction world = worldDirection(front, up, flipped);
            return world.getAxis() == Direction.Axis.Y ? world : world.getOpposite();
        }

        public Direction worldDirection(Direction front, Direction up, boolean flipped) {
            Direction world = Direction.UP;
            if (front.getAxis() != up.getAxis()) {
                world = switch (this) {
                    case UP -> up;
                    case DOWN -> up.getOpposite();
                    case FRONT -> front;
                    case BACK -> front.getOpposite();
                    case LEFT, RIGHT -> {
                        Direction right = Direction.getNearest(
                                front.getStepY() * up.getStepZ() - front.getStepZ() * up.getStepY(),
                                front.getStepZ() * up.getStepX() - front.getStepX() * up.getStepZ(),
                                front.getStepX() * up.getStepY() - front.getStepY() * up.getStepX());
                        yield (this == LEFT) ^ flipped ? right.getOpposite() : right;
                    }
                };
            } else if (flipped && (this == LEFT || this == RIGHT)) {
                world = Direction.DOWN;
            }
            return world;
        }
    }

    public record PlaneStyle(float offsetX, float offsetY, float offsetZ, float faceOffset,
                             boolean overwriteLight, int blockLight, int skyLight) {

        /** Main's Primitive Blast Furnace, Large Mixer and Large Chemical Bath defaults. */
        public static final PlaneStyle STOCK = new PlaneStyle(0, 0, 0, -0.125f, true, 15, 15);

        public PlaneStyle {
            if (!Float.isFinite(offsetX) || !Float.isFinite(offsetY) || !Float.isFinite(offsetZ) ||
                    !Float.isFinite(faceOffset) || blockLight < 0 || blockLight > 15 || skyLight < 0 || skyLight > 15) {
                throw new IllegalArgumentException("Invalid fluid area offset or light level");
            }
        }

        public Vec3 translation(Direction face) {
            double x = offsetX + (face.getAxis() == Direction.Axis.X ? faceOffset : 0);
            double y = offsetY + (face.getAxis() == Direction.Axis.Y ? faceOffset : 0);
            double z = offsetZ + (face.getAxis() == Direction.Axis.Z ? faceOffset : 0);
            return new Vec3(face == Direction.EAST ? -x : x, face == Direction.DOWN ? -y : y,
                    face == Direction.SOUTH ? -z : z);
        }
    }
}
