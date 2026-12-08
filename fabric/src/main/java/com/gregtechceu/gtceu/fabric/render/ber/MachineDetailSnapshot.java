package com.gregtechceu.gtceu.fabric.render.ber;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;

/** Client-neutral values published by a machine (or fixture) after applying its synchronized state. */
public sealed interface MachineDetailSnapshot {

    /** lineCount is the native recipe progress multiplied by the number of recipe input stages. */
    record AssemblyLine(Direction front, Direction up, boolean flipped, boolean working, boolean hasRecipe,
                        float lineCount, int laserColor) implements MachineDetailSnapshot {

        public AssemblyLine {
            requireOrientation(front, up);
            if (!Float.isFinite(lineCount) || lineCount < 0 || lineCount > 17) {
                throw new IllegalArgumentException("Assembly line count must be between 0 and 17");
            }
        }
    }

    enum GrowthMode {
        NONE, SCALE, TRANSLATE, DOUBLE_TRANSLATE, GROWING_PLANT, STEM,
        AGE_1, AGE_2, AGE_3, AGE_4, AGE_5, AGE_7, AGE_15, AGE_25, PICKLES, FLOWER_AMOUNT
    }

    /** Head/body and direction for custom growing plants, or the mature fruit for a custom stem. */
    sealed interface PlantParts {
        record Vine(Block head, Block body, Direction growthDirection) implements PlantParts {
            public Vine {
                Objects.requireNonNull(head, "head");
                Objects.requireNonNull(body, "body");
                Objects.requireNonNull(growthDirection, "growthDirection");
            }
        }

        record Stem(Block fruit) implements PlantParts {
            public Stem {
                Objects.requireNonNull(fruit, "fruit");
            }
        }
    }

    /**
     * Pass a configured block, or resolve the first BlockItem across recipe inputs, tick inputs, outputs,
     * and tick outputs (in that order). A null block means none was available; a null mode means infer it.
     * Offsets are model-local. Supply parts for non-vanilla vines/stems whenever available.
     */
    record GrowingPlant(Direction front, boolean active, double progress, @Nullable Block block,
                        @Nullable GrowthMode mode, List<Vec3> offsets, @Nullable PlantParts parts)
            implements MachineDetailSnapshot {

        public GrowingPlant(Direction front, boolean active, double progress, @Nullable Block block,
                            @Nullable GrowthMode mode, List<Vec3> offsets) {
            this(front, active, progress, block, mode, offsets, null);
        }

        public GrowingPlant {
            Objects.requireNonNull(front, "front");
            offsets = List.copyOf(offsets);
            if (!Double.isFinite(progress) || progress < 0 || progress > 1) {
                throw new IllegalArgumentException("Plant growth progress must be between 0 and 1");
            }
            for (Vec3 offset : offsets) {
                if (!Float.isFinite((float) offset.x) || !Float.isFinite((float) offset.y) ||
                        !Float.isFinite((float) offset.z)) {
                    throw new IllegalArgumentException("Plant offsets must be finite float vectors");
                }
            }
        }
    }

    record QuantumChest(Direction front, Direction up, ItemStack stored, long storedAmount, ItemStack locked,
                        boolean creative) implements MachineDetailSnapshot {

        public QuantumChest {
            requireOrientation(front, up);
            stored = stored.copy();
            locked = locked.copy();
        }

        @Override
        public ItemStack stored() {
            return stored.copy();
        }

        @Override
        public ItemStack locked() {
            return locked.copy();
        }

        public ItemStack displayStack() {
            return (stored.isEmpty() ? locked : stored).copy();
        }
    }

    private static void requireOrientation(Direction front, Direction up) {
        if (front.getAxis() == up.getAxis()) {
            throw new IllegalArgumentException("Machine front and up must be perpendicular");
        }
    }
}
