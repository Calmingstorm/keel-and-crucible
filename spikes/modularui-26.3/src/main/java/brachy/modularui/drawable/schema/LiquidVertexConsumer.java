package brachy.modularui.drawable.schema;

import net.minecraft.core.SectionPos;
import net.minecraft.util.LightCoordsUtil;

import com.mojang.blaze3d.vertex.VertexConsumer;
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

    public LiquidVertexConsumer(VertexConsumer delegate, SectionPos sectionPos) {
        this.delegate = delegate;
        this.offsetX = sectionPos.minBlockX();
        this.offsetY = sectionPos.minBlockY();
        this.offsetZ = sectionPos.minBlockZ();
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        return delegate.addVertex(x + offsetX, y + offsetY, z + offsetZ);
    }

    @Override
    public void addVertex(float x, float y, float z, int color, float u, float v, int overlayCoords, int lightCoords,
                          float nx, float ny, float nz) {
        delegate.addVertex(x + offsetX, y + offsetY, z + offsetZ, color, u, v, overlayCoords,
                LightCoordsUtil.FULL_BRIGHT, nx, ny, nz);
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
        return delegate.setColor(red, green, blue, alpha);
    }

    @Override
    public VertexConsumer setColor(int color) {
        return delegate.setColor(color);
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        return delegate.setUv(u, v);
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        return delegate.setUv1(u, v);
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        return delegate.setLight(LightCoordsUtil.FULL_BRIGHT);
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        return delegate.setNormal(x, y, z);
    }

    @Override
    public VertexConsumer setLineWidth(float width) {
        return delegate.setLineWidth(width);
    }
}
