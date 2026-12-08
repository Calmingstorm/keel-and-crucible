/*
 * This file is derived from ConnectedTexturesMod (https://github.com/Chisel-Team/ConnectedTexturesMod).
 * Copyright (c) 2023 Chisel Team.
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or
 * (at your option) any later version.
 *
 * ConnectedTexturesMod is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License along
 * with ConnectedTexturesMod; if not, see <https://www.gnu.org/licenses/>.
 * This Fabric adaptation uses GPL version 3; see COPYING.
 */
package com.gregtechceu.gtceu.fabric.client.model;

import net.fabricmc.fabric.api.block.v1.FabricBlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Port of K&amp;C's TextureConnections, ConnectionCheck, OctagonalOrientation and Submap,
 * derived from ConnectedTexturesMod at revision 19a58b080ff2d4fec4fd44ffdb426fc078ce853d.
 */
final class CTMConnections {

    private static final int TOP = 0;
    private static final int TOP_RIGHT = 1;
    private static final int RIGHT = 2;
    private static final int BOTTOM_RIGHT = 3;
    private static final int BOTTOM = 4;
    private static final int BOTTOM_LEFT = 5;
    private static final int LEFT = 6;
    private static final int TOP_LEFT = 7;
    private static final BlockPos[][] OFFSETS = new BlockPos[6][8];

    static {
        for (Direction face : Direction.values()) {
            Direction right = switch (face) {
                case NORTH -> Direction.WEST;
                case SOUTH, UP, DOWN -> Direction.EAST;
                case EAST -> Direction.NORTH;
                case WEST -> Direction.SOUTH;
            };
            Direction up = switch (face) {
                case UP -> Direction.NORTH;
                case DOWN -> Direction.SOUTH;
                default -> Direction.UP;
            };
            BlockPos[] offsets = OFFSETS[face.get3DDataValue()];
            offsets[TOP] = BlockPos.ZERO.relative(up);
            offsets[RIGHT] = BlockPos.ZERO.relative(right);
            offsets[BOTTOM] = BlockPos.ZERO.relative(up.getOpposite());
            offsets[LEFT] = BlockPos.ZERO.relative(right.getOpposite());
            offsets[TOP_RIGHT] = offsets[TOP].offset(offsets[RIGHT]);
            offsets[BOTTOM_RIGHT] = offsets[BOTTOM].offset(offsets[RIGHT]);
            offsets[BOTTOM_LEFT] = offsets[BOTTOM].offset(offsets[LEFT]);
            offsets[TOP_LEFT] = offsets[TOP].offset(offsets[LEFT]);
        }
    }

    private CTMConnections() {}

    static int mask(BlockAndTintGetter view, BlockPos pos, BlockState state, Direction face) {
        BlockPos[] offsets = OFFSETS[face.get3DDataValue()];
        int mask = 0;
        for (int i = 0; i < 8; i += 2) {
            if (connects(view, pos, state, pos.offset(offsets[i]), face)) mask |= 1 << i;
        }
        // A diagonal cannot affect the tile unless both its orthogonal edges connect.
        for (int i = 1; i < 8; i += 2) {
            if (connected(mask, i - 1) && connected(mask, (i + 1) & 7) &&
                    connects(view, pos, state, pos.offset(offsets[i]), face)) mask |= 1 << i;
        }
        return mask;
    }

    private static boolean connects(BlockAndTintGetter view, BlockPos pos, BlockState state, BlockPos neighbor,
                                    Direction face) {
        BlockState there = view.getBlockState(neighbor);
        BlockState appearance = appearance(view, pos, state, face, neighbor, there);
        if (appearance != appearance(view, neighbor, there, face, pos, state)) return false;
        BlockPos outside = neighbor.relative(face);
        // A matching block in front of the neighbor hides its face. Do not connect underneath it.
        return appearance != appearance(view, outside, view.getBlockState(outside), face, pos, state);
    }

    private static BlockState appearance(BlockAndTintGetter view, BlockPos pos, BlockState state, Direction face,
                                         BlockPos sourcePos, BlockState sourceState) {
        if (state.hasBlockEntity()) {
            var snapshot = RenderSnapshots.get(view, pos);
            var cover = snapshot.covers().get(face);
            if (cover != null && cover.facade() != null) return cover.facade();
            if (snapshot.appearance() != null) return snapshot.appearance();
        }
        return ((FabricBlockState) state).getAppearance(view, pos, face, sourceState, sourcePos);
    }

    /** Row-major index of the 4x4 connection sheet, or -1 to retain the original quadrant. */
    static int tile(int mask, int x, int y) {
        boolean horizontal = connected(mask, x == 0 ? LEFT : RIGHT);
        boolean vertical = connected(mask, y == 0 ? TOP : BOTTOM);
        if (!horizontal && !vertical) return -1;
        int diagonal = y == 0 ? (x == 0 ? TOP_LEFT : TOP_RIGHT) : (x == 0 ? BOTTOM_LEFT : BOTTOM_RIGHT);
        if (horizontal && vertical && connected(mask, diagonal)) return y * 4 + x;
        // The canonical Submap table is [row][column], not [column][row] (F03 capture regression).
        return (y + (horizontal ? 2 : 0)) * 4 + x + (vertical ? 2 : 0);
    }

    private static boolean connected(int mask, int i) {
        return (mask & (1 << i)) != 0;
    }
}
