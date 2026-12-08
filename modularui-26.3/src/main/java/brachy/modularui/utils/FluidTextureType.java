package brachy.modularui.utils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.function.Function;

/**
 * Selects one of the sprites of a fluid. Since Minecraft 26.1 fluid textures come from the fluid's model rather than
 * from the client fluid type extensions.
 */
public enum FluidTextureType {

    STILL(FluidModel::stillMaterial),
    FLOWING(FluidModel::flowingMaterial),
    OVERLAY(FluidModel::overlayMaterial);

    private final Function<FluidModel, Material.Baked> mapper;

    FluidTextureType(Function<FluidModel, Material.Baked> mapper) {
        this.mapper = mapper;
    }

    public TextureAtlasSprite map(FluidStack fluidStack) {
        return map(fluidStack.getFluid());
    }

    /**
     * @return the sprite of this type, or the still sprite if the fluid has no sprite of this type
     */
    public TextureAtlasSprite map(Fluid fluid) {
        FluidModel model = Minecraft.getInstance().getModelManager().getFluidStateModelSet()
                .get(fluid.defaultFluidState());
        Material.Baked material = this.mapper.apply(model);
        if (material == null) material = model.stillMaterial();
        return material.sprite();
    }
}
