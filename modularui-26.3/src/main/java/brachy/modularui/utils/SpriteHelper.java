package brachy.modularui.utils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.data.AtlasIds;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Finds representative sprites for blocks and items. Minecraft 26.1 no longer exposes baked quads through a single
 * model interface, so these helpers return the model's particle sprite.
 */
public class SpriteHelper {

    /**
     * @param facing unused; kept for API compatibility
     */
    public static TextureAtlasSprite getSpriteOfBlockState(BlockState blockState, Direction facing) {
        return Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(blockState)
                .particleMaterial().sprite();
    }

    public static TextureAtlasSprite getSpriteOfItem(ItemStack item) {
        ItemStackRenderState state = new ItemStackRenderState();
        Minecraft.getInstance().getItemModelResolver()
                .updateForTopItem(state, item, ItemDisplayContext.GUI, null, null, 0);
        Material.Baked material = state.pickParticleMaterial(RandomSource.create());
        return material != null ? material.sprite() : missingSprite();
    }

    public static TextureAtlasSprite missingSprite() {
        TextureAtlas atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS);
        return atlas.getSprite(MissingTextureAtlasSprite.getLocation());
    }
}
