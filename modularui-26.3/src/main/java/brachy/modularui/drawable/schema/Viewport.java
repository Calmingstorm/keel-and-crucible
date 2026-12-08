package brachy.modularui.drawable.schema;

import lombok.Getter;
import org.joml.Vector3f;

import java.util.Arrays;

/**
 * The rectangle a schema's projection maps to. The schema renderer draws into its own texture, so the viewport is
 * the drawn area: {@code (0, 0, width, height)} in GUI units, with y going up.
 */
public class Viewport {

    @Getter
    private final int[] viewport = new int[4];

    public void setX(int x) {
        this.viewport[0] = x;
    }

    public void setY(int y) {
        this.viewport[1] = y;
    }

    public void setW(int w) {
        this.viewport[2] = w;
    }

    public void setH(int h) {
        this.viewport[3] = h;
    }

    public int getX() {
        return this.viewport[0];
    }

    public int getY() {
        return this.viewport[1];
    }

    public int getW() {
        return this.viewport[2];
    }

    public int getH() {
        return this.viewport[3];
    }

    /**
     * Sets the viewport, in the bottom-up coordinates the projection uses.
     */
    public void set(int x, int y, int w, int h) {
        setX(x);
        setY(y);
        setW(w);
        setH(h);
    }

    public float rescaleXToViewport(float x, float width) {
        return getX() + (int) (x / width * getW());
    }

    public float rescaleYToViewport(float y, float height) {
        return getY() + (int) ((1.0f - y / height) * (getH() - 1));
    }

    public Vector3f rescaleToViewport(float x, float y, float width, float height, Vector3f dest) {
        dest.x = rescaleXToViewport(x, width);
        dest.y = rescaleYToViewport(y, height);
        return dest;
    }

    public float unscaleXFromViewport(float viewportX, float nonViewportWidth) {
        return ((viewportX - getX()) / (float) getW()) * nonViewportWidth;
    }

    public float unscaleYFromViewport(float viewportY, float nonViewportHeight) {
        return (1f - ((viewportY - getY()) / (float) getH())) * nonViewportHeight;
    }

    public Vector3f unscaleFromViewport(float viewportX, float viewportY, float nonViewportWidth,
                                        float nonViewportHeight, Vector3f dest) {
        dest.x = unscaleXFromViewport(viewportX, nonViewportWidth);
        dest.y = unscaleYFromViewport(viewportY, nonViewportHeight);
        return dest;
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        Viewport other = (Viewport) o;
        return Arrays.equals(this.viewport, other.viewport);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(this.viewport);
    }
}
