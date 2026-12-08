package net.calmingstorm.kcf07test;

import com.gregtechceu.gtceu.fabric.client.model.MaterialTintRegistration;
import com.gregtechceu.gtceu.fabric.client.model.TintFluidRegistration;
import com.mojang.logging.LogUtils;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.fabricmc.fabric.api.transfer.v1.client.fluid.FluidVariantRendering;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import org.slf4j.Logger;

import java.util.Set;
import java.util.function.IntUnaryOperator;
import java.util.stream.Collectors;

/** Exercises the installed providers only after initial model baking and atlas stitching. */
public final class TintFixtureClient implements ClientModInitializer {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation STILL = gt("block/material_sets/fluid/liquid");
    private static final ResourceLocation FLOW = gt("block/material_sets/powder/fluid");
    private static final int PRIMARY = 0x29D573;
    private static final int SECONDARY = 0xD653EE;
    private static final int WIRE = 0xFFC438;
    private static final int FIXED_ARGB = 0x8030DBFF;
    private static final int VARIANT_WORLD_ARGB = 0xFFFF7D24;
    private static final int VARIANT_PLAIN_ARGB = 0xB4FFD030;
    private static final int VARIANT_MARKED_ARGB = 0x647F48FF;
    private static final DataComponentPatch MARKED = DataComponentPatch.builder()
            .set(DataComponents.CUSTOM_NAME, Component.literal("F07 marked fluid")).build();
    private boolean verified;

    @Override
    public void onInitializeClient() {
        IntUnaryOperator material = layer -> switch (layer) {
            case 0 -> PRIMARY;
            case 1 -> SECONDARY;
            default -> throw new AssertionError("Invalid raw material index " + layer);
        };
        MaterialTintRegistration.registerItem(MaterialTintRegistration.materialItem(material), TintFixture.materialItem);
        MaterialTintRegistration.registerBlock(MaterialTintRegistration.materialBlock(material), TintFixture.materialBlock);
        MaterialTintRegistration.registerItem(MaterialTintRegistration.wireItem(WIRE), TintFixture.wireItem);
        MaterialTintRegistration.registerBlock(MaterialTintRegistration.wireBlock(WIRE), TintFixture.wireBlock);

        var fixed = TintFixture.fixed;
        var variant = TintFixture.variant;
        TintFluidRegistration.register(fixed.source, fixed.flowing, STILL, FLOW, FIXED_ARGB);
        TintFluidRegistration.register(variant.source, variant.flowing, STILL, FLOW, VARIANT_WORLD_ARGB,
                (fluidVariant, level, pos) -> fluidVariant.getComponents().equals(MARKED)
                        ? VARIANT_MARKED_ARGB : VARIANT_PLAIN_ARGB);
        for (var pair : new TintFixture.FluidPair[] { fixed, variant }) {
            MaterialTintRegistration.registerItem(MaterialTintRegistration.fluidBucket(pair.source), pair.bucket);
            MaterialTintRegistration.registerBlock(MaterialTintRegistration.fluidBlock(), pair.block);
        }

        // CLIENT_STARTED fires before the loading overlay finishes applying the first reload.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!verified && client.getOverlay() == null) {
                verify(client);
                verified = true;
            }
        });
    }

    private static void verify(Minecraft client) {
        verifyItem(TintFixture.materialItem, 0xFF29D573, 0xFFD653EE, -1);
        verifyBlock(client, TintFixture.materialBlock, 0xFF29D573, 0xFFD653EE, -1);
        checkColor("material item emissive", 0xFFD653EE, itemColor(TintFixture.materialItem, -102));
        checkColor("material block emissive", 0xFFD653EE,
                client.getBlockColors().getColor(TintFixture.materialBlock.defaultBlockState(), null, null, -102));
        verifyItem(TintFixture.wireItem, 0xFFFFC438, 0xFFFFC438, -1);
        verifyBlock(client, TintFixture.wireBlock, 0xFFFFC438, 0xFFFFC438, -1);

        verifyPair(client, TintFixture.fixed, FIXED_ARGB, FIXED_ARGB, FIXED_ARGB);
        verifyPair(client, TintFixture.variant, VARIANT_WORLD_ARGB, VARIANT_PLAIN_ARGB, VARIANT_MARKED_ARGB);
        verifyModel(client, TintFixture.materialItem, Set.of(0, 1, 2));
        verifyModel(client, TintFixture.wireItem, Set.of(0, 1, 2));
        verifyModel(client, TintFixture.fixed.bucket, Set.of(0, 1));
        verifyModel(client, TintFixture.variant.bucket, Set.of(0, 1));
        TintContractChecks.verify();
        LOGGER.info("[kc-f07-tint] PASS registry providers, baked item tint indices, both fluid pairs and atlas sprites");
    }

    private static void verifyPair(Minecraft client, TintFixture.FluidPair pair, int world, int plain, int marked) {
        verifyItem(pair.bucket, -1, world, -1);
        verifyBlock(client, pair.block, world, world, world);
        var src = FluidVariant.of(pair.source);
        var custom = FluidVariant.of(pair.source, MARKED);
        check(FluidVariant.of(pair.flowing).equals(src), "Flowing variant should normalize to source: " + pair.flowing);
        checkColor("plain transfer tint " + pair.source, plain, FluidVariantRendering.getColor(src));
        checkColor("marked transfer tint " + pair.source, marked, FluidVariantRendering.getColor(custom));
        verifySprites("transfer sprites " + pair.source, FluidVariantRendering.getSprites(custom));
        for (Fluid fluid : new Fluid[] { pair.source, pair.flowing }) {
            var state = fluid == pair.source ? pair.block.defaultBlockState().getFluidState()
                    : pair.source.getFlowing(4, false);
            check(state.getType() == fluid, "Wrong fluid state type for " + fluid);
            var handler = FluidRenderHandlerRegistry.INSTANCE.getOverride(fluid);
            check(handler != null, "No world handler for " + fluid);
            checkColor("world tint " + fluid, world, handler.getFluidColor(null, null, state));
            verifySprites("world sprites " + fluid, handler.getFluidSprites(null, null, state));
            // Direct lookup is needed: FluidVariant.of(flowing) otherwise exercises only the source binding.
            var variantHandler = FluidVariantRendering.getHandler(fluid);
            check(variantHandler != null, "No transfer handler for " + fluid);
            checkColor("direct marked transfer tint " + fluid, marked, variantHandler.getColor(custom, null, null));
        }
    }

    private static int itemColor(Item item, int index) {
        var provider = ColorProviderRegistry.ITEM.get(item);
        check(provider != null, "Missing item color provider for " + BuiltInRegistries.ITEM.getKey(item));
        return provider.getColor(new ItemStack(item), index);
    }

    private static void verifyItem(Item item, int... expected) {
        for (int i = 0; i < expected.length; i++) {
            checkColor(BuiltInRegistries.ITEM.getKey(item) + " item index " + i, expected[i], itemColor(item, i));
        }
    }

    private static void verifyBlock(Minecraft client, Block block, int... expected) {
        var state = block.defaultBlockState();
        check(ColorProviderRegistry.BLOCK.get(block) != null,
                "Missing block color provider for " + BuiltInRegistries.BLOCK.getKey(block));
        for (int i = 0; i < expected.length; i++) {
            checkColor(BuiltInRegistries.BLOCK.getKey(block) + " block index " + i, expected[i],
                    client.getBlockColors().getColor(state, null, null, i));
        }
    }

    private static void verifyModel(Minecraft client, Item item, Set<Integer> expectedIndices) {
        var id = BuiltInRegistries.ITEM.getKey(item);
        var model = client.getItemRenderer().getModel(new ItemStack(item), null, null, 0);
        check(model != client.getModelManager().getMissingModel(), "Missing baked item model for " + id);
        var indices = model.getQuads(null, null, RandomSource.create(0)).stream()
                .filter(BakedQuad::isTinted)
                .map(BakedQuad::getTintIndex)
                .collect(Collectors.toSet());
        check(indices.equals(expectedIndices), id + " expected tint indices " + expectedIndices + " but found " + indices);
    }

    private static void verifySprites(String label, TextureAtlasSprite[] sprites) {
        check(sprites != null && sprites.length >= 2, label + " missing sprite pair");
        check(sprites[0] != null && STILL.equals(sprites[0].contents().name()), label + " missing " + STILL);
        check(sprites[1] != null && FLOW.equals(sprites[1].contents().name()), label + " missing " + FLOW);
    }

    private static ResourceLocation gt(String path) {
        return ResourceLocation.fromNamespaceAndPath("gtceu", path);
    }

    private static void checkColor(String probe, int expected, int actual) {
        if (actual != expected) {
            throw new IllegalStateException("[kc-f07-tint] " + probe + ": expected %08x, got %08x".formatted(expected, actual));
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException("[kc-f07-tint] " + message);
    }
}
