package com.gregtechceu.gtceu.fabric.client.render.ber;

import com.gregtechceu.gtceu.fabric.render.ber.MachineDetailSnapshot.GrowingPlant;
import com.gregtechceu.gtceu.fabric.render.ber.MachineDetailSnapshot.GrowthMode;
import com.gregtechceu.gtceu.fabric.render.ber.MachineDetailSnapshot.PlantParts;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.List;

/** Vanilla block-model pass and main's recipe-progress growth modes. */
final class GrowingPlantDetail {

    private static final TagKey<Block> TALL_PLANTS = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("gtceu", "tall_plants"));
    private static final float EPSILON = 1e-25f;

    private GrowingPlantDetail() {}

    static AABB bounds(GrowingPlant plant, BlockPos pos) {
        AABB bounds = AABB.encapsulatingFullBlocks(pos.offset(-1, 0, -1), pos.offset(2, 2, 2));
        for (Vec3 offset : plant.offsets()) {
            Vector3f v = rotateOffset(plant.front(), offset);
            // The native offsets are local, even though main adds those unrotated points to its world-position box.
            double x = pos.getX() + (double) v.x;
            double y = pos.getY() + (double) v.y;
            double z = pos.getZ() + (double) v.z;
            bounds = bounds.minmax(new AABB(x, y - 1, z, x + 1, y + 2, z + 1));
        }
        return bounds;
    }

    private static Vector3f rotateOffset(Direction front, Vec3 offset) {
        Vector3f rotated = offset.toVector3f().rotateX(-Mth.HALF_PI);
        return front.getRotation().transform(rotated);
    }

    static void render(GrowingPlant plant, Level level, BlockPos pos, PoseStack pose, MultiBufferSource buffers) {
        Block block = plant.block();
        if (block == null) return;
        BlockState state = block.defaultBlockState();
        PlantParts parts = plant.parts() != null ? plant.parts() : vanillaParts(block);
        GrowthMode mode = resolveMode(plant.mode(), state, parts);
        List<PlantPiece> pieces = plantPieces(state, mode, plant.progress(), parts);
        if (pieces.isEmpty()) return;
        for (Vec3 offset : plant.offsets()) {
            Vector3f rotated = rotateOffset(plant.front(), offset);
            BlockPos lightPos = pos.offset(BlockPos.containing(rotated.x, rotated.y, rotated.z));
            pose.pushPose();
            try {
                pose.translate(rotated.x, rotated.y + EPSILON, rotated.z);
                for (PlantPiece piece : pieces) {
                    pose.pushPose();
                    try {
                        pose.translate(0, piece.y, 0);
                        if (mode == GrowthMode.SCALE) {
                            float scale = (float) plant.progress();
                            pose.last().pose().scaleAround(scale, 0.5f, 0, 0.5f);
                            pose.last().normal().scale(scale);
                        } else if (mode == GrowthMode.GROWING_PLANT && parts instanceof PlantParts.Vine vine) {
                            pose.rotateAround(vine.growthDirection().getRotation(), 0.5f, 0.5f, 0.5f);
                        }
                        int light = LevelRenderer.getLightColor(level, piece.state, lightPos);
                        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(piece.state, pose, buffers,
                                light, OverlayTexture.NO_OVERLAY);
                    } finally {
                        pose.popPose();
                    }
                }
            } finally {
                pose.popPose();
            }
        }
    }

    static GrowthMode resolveMode(@Nullable GrowthMode mode, BlockState state, @Nullable PlantParts parts) {
        Block block = state.getBlock();
        if (mode == null) {
            if (parts instanceof PlantParts.Vine) return GrowthMode.GROWING_PLANT;
            if (parts instanceof PlantParts.Stem) return GrowthMode.STEM;
            if (block instanceof GrowingPlantBlock || block instanceof StemBlock) return GrowthMode.SCALE;
            IntegerProperty property = ageProperty(state);
            if (property != null) {
                for (GrowthMode candidate : GrowthMode.values()) {
                    if (property.equals(modeProperty(candidate))) return candidate;
                }
            }
            if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) ||
                    state.hasProperty(BlockStateProperties.HALF) || state.is(TALL_PLANTS)) return GrowthMode.DOUBLE_TRANSLATE;
            return state.is(BlockTags.FLOWERS) ? GrowthMode.TRANSLATE : GrowthMode.SCALE;
        }
        if (mode == GrowthMode.GROWING_PLANT && !(parts instanceof PlantParts.Vine)) return GrowthMode.SCALE;
        if (mode == GrowthMode.STEM && !(parts instanceof PlantParts.Stem)) return GrowthMode.SCALE;
        IntegerProperty property = modeProperty(mode);
        if (property == null || state.hasProperty(property)) return mode;
        if (mode == GrowthMode.AGE_4 && state.hasProperty(BlockStateProperties.PICKLES)) return GrowthMode.PICKLES;
        if (mode == GrowthMode.AGE_4 && state.hasProperty(BlockStateProperties.FLOWER_AMOUNT)) return GrowthMode.FLOWER_AMOUNT;
        if (mode == GrowthMode.AGE_7 && parts instanceof PlantParts.Stem) return GrowthMode.STEM;
        return GrowthMode.SCALE;
    }

    static List<PlantPiece> plantPieces(BlockState state, GrowthMode mode, double progress, @Nullable PlantParts parts) {
        return switch (mode) {
            case NONE -> List.of();
            case SCALE -> List.of(new PlantPiece(state, 0));
            case TRANSLATE -> List.of(new PlantPiece(state, (float) (progress - 1)));
            case DOUBLE_TRANSLATE -> {
                float translation = (float) (progress * 2 - 1);
                PlantPiece top = new PlantPiece(topHalf(state), translation);
                yield progress > 0.5 ? List.of(new PlantPiece(state, translation - 1), top) : List.of(top);
            }
            case GROWING_PLANT -> {
                PlantParts.Vine vine = (PlantParts.Vine) parts;
                BlockState head = vine.head().defaultBlockState();
                IntegerProperty age = ageProperty(head);
                if (age != null) head = head.trySetValue(age, progress < 0.5 ? stage(age, progress) : maxAge(age));
                if (progress >= 0.25) head = head.trySetValue(BlockStateProperties.BERRIES, true);
                float translation = (float) (progress * 2 - 1);
                PlantPiece top = new PlantPiece(head, translation);
                if (progress < 0.5) yield List.of(top);
                BlockState body = vine.body().defaultBlockState();
                if (progress >= 0.75) body = body.trySetValue(BlockStateProperties.BERRIES, true);
                yield List.of(new PlantPiece(body, translation - 1), top);
            }
            case STEM -> {
                int stage = Mth.floor(progress * (StemBlock.MAX_AGE + 2));
                yield List.of(new PlantPiece(stage > StemBlock.MAX_AGE ? ((PlantParts.Stem) parts).fruit().defaultBlockState()
                        : state.trySetValue(StemBlock.AGE, stage), 0));
            }
            default -> {
                boolean startsEmpty = mode == GrowthMode.PICKLES || mode == GrowthMode.FLOWER_AMOUNT;
                IntegerProperty property = modeProperty(mode);
                int min = minAge(property);
                int max = maxAge(property);
                if (state.getBlock() instanceof CropBlock crop) max = Math.max(max, crop.getMaxAge());
                int start = startsEmpty ? 0 : min;
                int end = startsEmpty ? 4 : max;
                int stage = start + Mth.floor(progress * (end + 1 - start));
                if (stage < min) yield List.of();
                int age = Math.min(stage, max);
                state = state.getBlock() instanceof CropBlock crop ? crop.getStateForAge(age) : state.trySetValue(property, age);
                boolean hasTop = state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) ||
                        state.hasProperty(BlockStateProperties.HALF);
                yield hasTop ? List.of(new PlantPiece(state, 0), new PlantPiece(topHalf(state), 1)) : List.of(new PlantPiece(state, 0));
            }
        };
    }

    private static BlockState topHalf(BlockState state) {
        return state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) ?
                state.trySetValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER) :
                state.trySetValue(BlockStateProperties.HALF, Half.TOP);
    }

    private static @Nullable IntegerProperty ageProperty(BlockState state) {
        for (var property : state.getProperties()) {
            if (property instanceof IntegerProperty integer &&
                    (property.getName().equals("age") || property.getName().equals("pickles") ||
                            property.getName().equals("flower_amount"))) return integer;
        }
        return null;
    }

    private static @Nullable IntegerProperty modeProperty(GrowthMode mode) {
        return switch (mode) {
            case AGE_1 -> BlockStateProperties.AGE_1;
            case AGE_2 -> BlockStateProperties.AGE_2;
            case AGE_3 -> BlockStateProperties.AGE_3;
            case AGE_4 -> BlockStateProperties.AGE_4;
            case AGE_5 -> BlockStateProperties.AGE_5;
            case AGE_7 -> BlockStateProperties.AGE_7;
            case AGE_15 -> BlockStateProperties.AGE_15;
            case AGE_25 -> BlockStateProperties.AGE_25;
            case PICKLES -> BlockStateProperties.PICKLES;
            case FLOWER_AMOUNT -> BlockStateProperties.FLOWER_AMOUNT;
            default -> null;
        };
    }

    private static int minAge(IntegerProperty property) {
        return property.getPossibleValues().stream().mapToInt(Integer::intValue).min().orElseThrow();
    }

    private static int maxAge(IntegerProperty property) {
        return property.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElseThrow();
    }

    private static int stage(IntegerProperty age, double progress) {
        int min = minAge(age);
        int max = maxAge(age);
        return Math.min(max, min + Mth.floor(progress * (max + 1 - min)));
    }

    static @Nullable PlantParts vanillaParts(Block block) {
        if (block == Blocks.KELP || block == Blocks.KELP_PLANT) {
            return new PlantParts.Vine(Blocks.KELP, Blocks.KELP_PLANT, Direction.UP);
        }
        if (block == Blocks.CAVE_VINES || block == Blocks.CAVE_VINES_PLANT) {
            return new PlantParts.Vine(Blocks.CAVE_VINES, Blocks.CAVE_VINES_PLANT, Direction.DOWN);
        }
        if (block == Blocks.TWISTING_VINES || block == Blocks.TWISTING_VINES_PLANT) {
            return new PlantParts.Vine(Blocks.TWISTING_VINES, Blocks.TWISTING_VINES_PLANT, Direction.UP);
        }
        if (block == Blocks.WEEPING_VINES || block == Blocks.WEEPING_VINES_PLANT) {
            return new PlantParts.Vine(Blocks.WEEPING_VINES, Blocks.WEEPING_VINES_PLANT, Direction.DOWN);
        }
        if (block == Blocks.PUMPKIN_STEM) return new PlantParts.Stem(Blocks.PUMPKIN);
        if (block == Blocks.MELON_STEM) return new PlantParts.Stem(Blocks.MELON);
        return null;
    }

    record PlantPiece(BlockState state, float y) {}
}
