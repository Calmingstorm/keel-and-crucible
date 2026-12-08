package brachy.modularui.drawable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;

import org.jetbrains.annotations.Nullable;

/**
 * Looks up ModularUI textures in the vanilla GUI atlas.
 * <p>
 * Vanilla only stitches {@code textures/gui/sprites} into that atlas. ModularUI's
 * {@code assets/minecraft/atlases/gui.json} adds a directory source for all of {@code textures/gui}, so every GUI
 * texture can be drawn from the atlas by its path relative to {@code textures/gui}.
 */
public final class GuiSpriteManager {

    private GuiSpriteManager() {}

    public static TextureAtlas getAtlas() {
        return Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.GUI);
    }

    /**
     * @param location the sprite id, e.g. {@code "modularui:slot/item"}
     * @return the sprite, or {@code null} if the atlas does not contain it
     */
    public static @Nullable TextureAtlasSprite getSprite(Identifier location) {
        TextureAtlasSprite sprite = getAtlas().getSprite(location);
        if (sprite.contents().name().equals(MissingTextureAtlasSprite.getLocation())) {
            return null;
        }
        return sprite;
    }
}
