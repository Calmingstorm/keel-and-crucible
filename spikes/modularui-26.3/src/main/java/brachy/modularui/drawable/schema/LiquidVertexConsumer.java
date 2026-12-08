package brachy.modularui.drawable.schema;

import net.minecraft.core.SectionPos;
import net.minecraft.util.LightCoordsUtil;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.jspecify.annotations.NullMarked;

import javax.annotation.ParametersAreNonnullByDefault;

/**
 * The only purpose of this vertex consumer proxy is to transform vertex positions emitted by the
 * {@link net.minecraft.client.renderer.block.FluidRenderer} into absolute coordinates. The renderer assumes it is
 * being called in the context of tessellating a chunk section (16x16x16) and emits corresponding coordinates, while we
 * batch all visible chunks in schemas together. Schemas are fully lit, so it also replaces the fluid's light.
 */
@ParametersAreNonnullByDefault
@NullMarked
public class LiquidVertexConsumer implements VertexConsumer {

    private final VertexConsumer delegate;
    private final float offsetX;
    private final float offsetY;
    private final float offsetZ;
    private final @Nullable PoseStack.Pose pose;
    private final Vector3f scratch = new Vector3f();

    public LiquidVertexConsumer(VertexConsumer delegate, SectionPos sectionPos) {
        this(delegate, sectionPos, null);
    }

    public LiquidVertexConsumer(VertexConsumer delegate, SectionPos sectionPos, @Nullable PoseStack.Pose pose) {
        this.delegate = delegate;
        this.offsetX = sectionPos.minBlockX();
        this.offsetY = sectionPos.minBlockY();
        this.offsetZ = sectionPos.minBlockZ();
        this.pose = pose;
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        if (this.pose == null) {
            this.delegate.addVertex(x + this.offsetX, y + this.offsetY, z + this.offsetZ);
        } else {
            this.delegate.addVertex(this.pose, x + this.offsetX, y + this.offsetY, z + this.offsetZ);
        }
        return this;
    }

    @Override
    public void addVertex(float x, float y, float z, int color, float u, float v, int overlayCoords, int lightCoords,
                          float nx, float ny, float nz) {
        if (this.pose == null) {
            this.delegate.addVertex(x + this.offsetX, y + this.offsetY, z + this.offsetZ, color, u, v,
                    overlayCoords, LightCoordsUtil.FULL_BRIGHT, nx, ny, nz);
        } else {
            this.pose.transformNormal(nx, ny, nz, this.scratch);
            float normalX = this.scratch.x;
            float normalY = this.scratch.y;
            float normalZ = this.scratch.z;
            this.pose.pose().transformPosition(x + this.offsetX, y + this.offsetY, z + this.offsetZ, this.scratch);
            this.delegate.addVertex(this.scratch.x, this.scratch.y, this.scratch.z, color, u, v, overlayCoords,
                    LightCoordsUtil.FULL_BRIGHT, normalX, normalY, normalZ);
        }
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
        this.delegate.setColor(red, green, blue, alpha);
        return this;
    }

    @Override
    public VertexConsumer setColor(int color) {
        this.delegate.setColor(color);
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        this.delegate.setUv(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        this.delegate.setUv1(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        this.delegate.setLight(LightCoordsUtil.FULL_BRIGHT);
        return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v) {
        this.delegate.setUv3(u, v);
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        if (this.pose == null) {
            this.delegate.setNormal(x, y, z);
        } else {
            this.pose.transformNormal(x, y, z, this.scratch);
            this.delegate.setNormal(this.scratch.x, this.scratch.y, this.scratch.z);
        }
        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width) {
        this.delegate.setLineWidth(width);
        return this;
    }
}
