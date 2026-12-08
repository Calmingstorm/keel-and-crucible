package com.gregtechceu.gtceu.fabric.client.model;

import net.fabricmc.fabric.api.renderer.v1.model.FabricBakedModel;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.function.Supplier;

/** Stock ordinary block JSON can carry NeoForge face light and render-type metadata too. */
final class LayeredBlockModel extends ForwardingBakedModel implements FabricBakedModel {

    private final List<MachineModelGeometry.Face> faces;

    LayeredBlockModel(BakedModel model, List<MachineModelGeometry.Face> faces) {
        super(model);
        this.faces = faces;
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter view, BlockState state, BlockPos pos,
                               Supplier<RandomSource> random, RenderContext context) {
        for (var face : faces) face.emit(context.getEmitter(), -1);
    }

    @Override
    public void emitItemQuads(ItemStack stack, Supplier<RandomSource> random, RenderContext context) {
        for (var face : faces) face.emit(context.getEmitter(), -1);
    }
}
