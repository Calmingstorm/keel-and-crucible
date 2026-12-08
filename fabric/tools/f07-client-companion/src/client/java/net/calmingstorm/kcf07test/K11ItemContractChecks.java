package net.calmingstorm.kcf07test;

import com.gregtechceu.gtceu.fabric.client.render.item.GTItemModels;

import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.model.WrapperBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.util.HashSet;
import java.util.Set;

/** Exercises actual item model reloading/baking and calls FRAPI emission without using pixel assertions. */
final class K11ItemContractChecks {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static BakedModel lastCell;

    private K11ItemContractChecks() {}

    static void check(Minecraft client) {
        if (client.getOverlay() != null) return;
        var cell = model(client, K11ItemFixture.cell);
        if (lastCell == cell) return;
        checkTools(client);
        checkCells(cell);
        checkMachines(client);
        lastCell = cell;
        LOGGER.info("[kc-k11-item] PASS stock tool layers, cell variant geometry/tint/light and machine dispatch model");
    }

    private static void checkTools(Minecraft client) {
        var tools = new Item[] { K11ItemFixture.wrench, K11ItemFixture.electricWrench };
        for (var tool : tools) {
            var stack = new ItemStack(tool);
            var provider = ColorProviderRegistry.ITEM.get(tool);
            require(provider != null, "no wrench color provider");
            require(provider.getColor(stack, 0) == -1 && provider.getColor(stack, 1) == 0xFFA7A7A7 &&
                    provider.getColor(stack, 2) == 0xFF121C37 && provider.getColor(stack, -121) == 0xFF121C37 &&
                    provider.getColor(stack, 3) == -1, "incorrect wrench layer colors");
            var layers = new HashSet<Integer>();
            model(client, tool).getQuads(null, null, RandomSource.create(42)).forEach(q -> layers.add(q.getTintIndex()));
            require(layers.equals(Set.of(0, 1, 2)), "stock wrench layers did not bake: " + layers);
            require(GTItemModels.toolColor(0x2468AC, -1, false).getColor(stack, -121) == 0xFF2468AC,
                    "secondary tint did not fall back to primary");
            stack.set(DataComponents.DYED_COLOR, new DyedItemColor(0x127ABC, false));
            require(GTItemModels.toolColor(0x2468AC, -1, true).getColor(stack, -101) == 0xFF127ABC &&
                    provider.getColor(stack, 0) == -1, "opt-in dyed base did not stay isolated");
        }
    }

    private static void checkCells(BakedModel cell) {
        require(!cell.isVanillaAdapter() && !cell.isGui3d() && !cell.usesBlockLight(), "not a flat FRAPI cell");
        require(cell.getParticleIcon().contents().name().equals(ResourceLocation.parse("gtceu:item/fluid_cell/base")),
                "missing stock shell sprite");
        var water = FluidVariant.of(Fluids.WATER);
        var lava = FluidVariant.of(Fluids.LAVA);
        var variant = FluidVariant.of(TintFixture.variant.source);
        var empty = emit(cell, new ItemStack(K11ItemFixture.cell), null, -1, false);
        require(empty.base > 0 && empty.window == 0, "empty cell emitted a fluid window or no shell");
        for (var fluid : new FluidVariant[] { water, lava, variant }) {
            boolean luminous = fluid.equals(lava);
            var result = emit(cell, K11ItemFixture.cell(fluid), FluidVariantRendering.getSprite(fluid),
                    luminous ? 0xFFFF7000 : FluidVariantRendering.getColor(fluid), luminous);
            require(result.base == empty.base && result.window > 0 && result.front && result.back,
                    "filled cell lost shell, fluid, or either flat side: " + fluid);
        }
        var restored = emit(cell, new ItemStack(K11ItemFixture.cell), null, -1, false);
        require(restored.base == empty.base && restored.window == 0, "cell retained the previous stack's fluid");
    }

    private static void checkMachines(Minecraft client) {
        for (var item : new Item[] { K11ItemFixture.tank, K11ItemFixture.chest }) {
            var machine = model(client, item);
            require(machine.isCustomRenderer() && machine.isVanillaAdapter(), "machine bypasses Fabric builtin dispatch");
            require(BuiltinItemRendererRegistry.INSTANCE.get(item) != null, "missing machine callback");
            require(machine instanceof WrapperBakedModel wrapper && wrapper.getWrappedModel() != null &&
                    !wrapper.getWrappedModel().isCustomRenderer() && !wrapper.getWrappedModel().isVanillaAdapter(),
                    "machine shell lost FRAPI model");
        }
        require(!new ItemStack(K11ItemFixture.tank).has(K11ItemFixture.fluid) &&
                K11ItemFixture.tankWithWater().has(K11ItemFixture.fluid), "tank stack content not isolated");
        require(K11ItemFixture.stored(new ItemStack(K11ItemFixture.chest)).isEmpty() &&
                !K11ItemFixture.stored(K11ItemFixture.chestWithDiamond()).isEmpty(), "chest stack content not isolated");
    }

    private static BakedModel model(Minecraft client, Item item) {
        BakedModel model = client.getModelManager().getModel(ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(item)));
        require(model != client.getModelManager().getMissingModel(), "missing fixture model " + item);
        return model;
    }

    private static Emitted emit(BakedModel model, ItemStack stack, TextureAtlasSprite sprite, int color, boolean glow) {
        var mesh = RendererAccess.INSTANCE.getRenderer().meshBuilder();
        var context = new Probe(mesh.getEmitter());
        model.emitItemQuads(stack, () -> RandomSource.create(42), context);
        var result = new Emitted();
        mesh.build().forEach(quad -> {
            if (!quad.material().disableColorIndex()) {
                result.base++;
                return;
            }
            result.window++;
            require(sprite != null && quad.material().blendMode() == BlendMode.TRANSLUCENT &&
                    quad.material().emissive() == glow, "wrong fluid pass");
            for (int v = 0; v < 4; v++) {
                require(quad.color(v) == color && quad.u(v) >= sprite.getU0() && quad.u(v) <= sprite.getU1() &&
                        quad.v(v) >= sprite.getV0() && quad.v(v) <= sprite.getV1(), "wrong fluid tint or UV region");
            }
            result.front |= quad.nominalFace() == Direction.SOUTH;
            result.back |= quad.nominalFace() == Direction.NORTH;
        });
        result.base += context.base;
        return result;
    }

    private static final class Emitted {
        int base, window;
        boolean front, back;
    }

    @SuppressWarnings("removal")
    private static final class Probe implements RenderContext {
        final QuadEmitter emitter;
        int base;

        Probe(QuadEmitter emitter) { this.emitter = emitter; }
        @Override public QuadEmitter getEmitter() { return emitter; }
        @Override public void pushTransform(QuadTransform transform) { throw new AssertionError("Unexpected transform"); }
        @Override public void popTransform() { throw new AssertionError("Unexpected transform"); }
        @Override public BakedModelConsumer bakedModelConsumer() {
            return new BakedModelConsumer() {
                @Override public void accept(BakedModel model) { accept(model, null); }
                @Override public void accept(BakedModel model, BlockState state) {
                    base += model.getQuads(state, null, RandomSource.create(42)).size();
                }
            };
        }
    }

    private static void require(boolean check, String message) {
        if (!check) throw new AssertionError("[kc-k11-item] " + message);
    }
}
