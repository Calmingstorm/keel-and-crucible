package com.gregtechceu.gtceu.fabric.client.model;

import net.fabricmc.fabric.api.renderer.v1.mesh.MeshBuilder;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadView;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

import java.util.function.Supplier;

/** Face-plane clipping and UV remapping for K&amp;C's canonical two-by-two quadrants. */
final class CTMQuads {

    private static final float EPS = 1.0e-5f;

    private CTMQuads() {}

    static boolean split(QuadView quad, Direction face, TextureAtlasSprite base, TextureAtlasSprite sheet,
                         int mask, Supplier<MeshBuilder> builder) {
        float left = Float.POSITIVE_INFINITY;
        float top = Float.POSITIVE_INFINITY;
        float right = Float.NEGATIVE_INFINITY;
        float bottom = Float.NEGATIVE_INFINITY;
        float depth = quad.posByIndex(0, face.getAxis().ordinal());
        for (int i = 0; i < 4; i++) {
            if (!near(quad.posByIndex(i, face.getAxis().ordinal()), depth)) return false;
            float x = x(quad, face, i);
            float y = y(quad, face, i);
            left = Math.min(left, x);
            right = Math.max(right, x);
            top = Math.min(top, y);
            bottom = Math.max(bottom, y);
        }
        if (right - left <= EPS || bottom - top <= EPS || left < -EPS || top < -EPS ||
                right > 1 + EPS || bottom > 1 + EPS) return false;

        // Map the four physical corners to incoming vertices. Keep the original winding and metadata.
        int[] corners = { -1, -1, -1, -1 }; // TL, BL, BR, TR
        for (int i = 0; i < 4; i++) {
            float x = x(quad, face, i);
            float y = y(quad, face, i);
            boolean l = near(x, left);
            boolean t = near(y, top);
            if ((!l && !near(x, right)) || (!t && !near(y, bottom))) return false;
            int corner = l ? (t ? 0 : 1) : (t ? 3 : 2);
            if (corners[corner] != -1) return false;
            corners[corner] = i;
        }
        if (((corners[0] - corners[2]) & 1) != 0) return false;

        // Unbake and derotate the UVs in face order before clipping. Mirrored, sheared, out-of-
        // sprite or non-rectangular UV layouts have no unambiguous tile and are left intact.
        float[] us = new float[4];
        float[] vs = new float[4];
        float minU = Float.POSITIVE_INFINITY;
        float minV = Float.POSITIVE_INFINITY;
        for (int i = 0; i < 4; i++) {
            us[i] = (quad.u(corners[i]) - base.getU0()) / (base.getU1() - base.getU0());
            vs[i] = (quad.v(corners[i]) - base.getV0()) / (base.getV1() - base.getV0());
            if (!(us[i] >= -EPS && us[i] <= 1 + EPS && vs[i] >= -EPS && vs[i] <= 1 + EPS)) return false;
            minU = Math.min(minU, us[i]);
            minV = Math.min(minV, vs[i]);
        }
        int rotation = 0;
        while (rotation < 4 && (!near(us[rotation], minU) || !near(vs[rotation], minV))) rotation++;
        if (rotation == 4) return false;
        for (int i = 0; i < 4; i++) {
            float u = us[i];
            float v = vs[i];
            switch (rotation) {
                case 1 -> { us[i] = v; vs[i] = 1 - u; }
                case 2 -> { us[i] = 1 - u; vs[i] = 1 - v; }
                case 3 -> { us[i] = 1 - v; vs[i] = u; }
            }
        }
        if (!near(us[0], us[1]) || !near(us[2], us[3]) || !near(vs[0], vs[3]) || !near(vs[1], vs[2]) ||
                us[3] - us[0] <= EPS || vs[1] - vs[0] <= EPS) return false;

        boolean hasNormals = quad.hasNormal(0) && quad.hasNormal(1) && quad.hasNormal(2) && quad.hasNormal(3);
        boolean hasConnectedQuadrant = false;
        for (int y = 0; y < 2; y++) {
            for (int x = 0; x < 2; x++) {
                if (CTMConnections.tile(mask, x, y) >= 0 &&
                        Math.min(right, (x + 1) * .5f) - Math.max(left, x * .5f) > EPS &&
                        Math.min(bottom, (y + 1) * .5f) - Math.max(top, y * .5f) > EPS) hasConnectedQuadrant = true;
            }
        }
        if (!hasConnectedQuadrant) return false;

        var out = builder.get().getEmitter();
        for (int y = 0; y < 2; y++) {
            for (int x = 0; x < 2; x++) {
                float x0 = Math.max(left, x * .5f);
                float x1 = Math.min(right, (x + 1) * .5f);
                float y0 = Math.max(top, y * .5f);
                float y1 = Math.min(bottom, (y + 1) * .5f);
                if (x1 - x0 <= EPS || y1 - y0 <= EPS) continue;
                int tile = CTMConnections.tile(mask, x, y);
                out.copyFrom(quad);
                for (int corner = 0; corner < 4; corner++) {
                    int i = corners[corner];
                    float px = corner < 2 ? x0 : x1;
                    float py = corner == 0 || corner == 3 ? y0 : y1;
                    float a = (px - left) / (right - left);
                    float b = (py - top) / (bottom - top);
                    pos(out, face, i, px, py, depth);
                    float u = Mth.lerp(a, us[0], us[3]);
                    float v = Mth.lerp(b, vs[0], vs[1]);
                    if (tile >= 0) {
                        // Piecewise scale source UVs into this quadrant of the canonical sheet.
                        u = ((tile & 3) + Mth.clamp(2 * u - x, 0, 1)) * .25f;
                        v = ((tile >> 2) + Mth.clamp(2 * v - y, 0, 1)) * .25f;
                    }
                    out.uv(i, u, v);
                    interpolateAttributes(quad, out, corners, i, a, b, hasNormals);
                }
                out.spriteBake(tile >= 0 ? sheet : base, MutableQuadView.BAKE_NORMALIZED);
                out.emit();
            }
        }
        return true;
    }

    private static void interpolateAttributes(QuadView in, MutableQuadView out, int[] corners, int i,
                                              float x, float y, boolean hasNormals) {
        if ((x == 0 || x == 1) && (y == 0 || y == 1)) return;
        int tl = corners[0], bl = corners[1], br = corners[2], tr = corners[3];
        out.color(i, channels(x, y, in.color(tl), in.color(bl), in.color(br), in.color(tr), 4));
        int ltl = in.lightmap(tl), lbl = in.lightmap(bl), lbr = in.lightmap(br), ltr = in.lightmap(tr);
        if (ltl == lbl && ltl == lbr && ltl == ltr) {
            out.lightmap(i, ltl);
        } else {
            int block = Math.round(bilerp(x, y, LightTexture.block(ltl), LightTexture.block(lbl),
                    LightTexture.block(lbr), LightTexture.block(ltr)));
            int sky = Math.round(bilerp(x, y, LightTexture.sky(ltl), LightTexture.sky(lbl),
                    LightTexture.sky(lbr), LightTexture.sky(ltr)));
            out.lightmap(i, LightTexture.pack(block, sky));
        }
        if (hasNormals) {
            out.normal(i,
                    bilerp(x, y, in.normalX(tl), in.normalX(bl), in.normalX(br), in.normalX(tr)),
                    bilerp(x, y, in.normalY(tl), in.normalY(bl), in.normalY(br), in.normalY(tr)),
                    bilerp(x, y, in.normalZ(tl), in.normalZ(bl), in.normalZ(br), in.normalZ(tr)));
        }
    }

    private static int channels(float x, float y, int tl, int bl, int br, int tr, int count) {
        if (tl == tr && tl == bl && tl == br) return tl;
        int packed = 0;
        for (int shift = 0; shift < count * 8; shift += 8) {
            int value = Math.round(bilerp(x, y, (tl >>> shift) & 0xff, (bl >>> shift) & 0xff,
                    (br >>> shift) & 0xff, (tr >>> shift) & 0xff));
            packed |= value << shift;
        }
        return packed;
    }

    private static float bilerp(float x, float y, float tl, float bl, float br, float tr) {
        return Mth.lerp(y, Mth.lerp(x, tl, tr), Mth.lerp(x, bl, br));
    }

    private static boolean near(float a, float b) {
        return Math.abs(a - b) <= EPS;
    }

    private static float x(QuadView quad, Direction face, int i) {
        return switch (face) {
            case NORTH -> 1 - quad.x(i);
            case EAST -> 1 - quad.z(i);
            case WEST -> quad.z(i);
            default -> quad.x(i);
        };
    }

    private static float y(QuadView quad, Direction face, int i) {
        return switch (face) {
            case UP -> quad.z(i);
            case DOWN -> 1 - quad.z(i);
            default -> 1 - quad.y(i);
        };
    }

    private static void pos(MutableQuadView quad, Direction face, int i, float x, float y, float depth) {
        switch (face) {
            case DOWN -> quad.pos(i, x, depth, 1 - y);
            case UP -> quad.pos(i, x, depth, y);
            case NORTH -> quad.pos(i, 1 - x, 1 - y, depth);
            case SOUTH -> quad.pos(i, x, 1 - y, depth);
            case WEST -> quad.pos(i, depth, 1 - y, x);
            case EAST -> quad.pos(i, depth, 1 - y, 1 - x);
        }
    }
}
