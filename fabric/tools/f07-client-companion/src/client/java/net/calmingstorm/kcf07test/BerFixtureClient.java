package net.calmingstorm.kcf07test;

import com.gregtechceu.gtceu.fabric.client.model.RenderSnapshots;
import com.gregtechceu.gtceu.fabric.client.render.ber.FabricCentralMonitorRenderer;
import com.gregtechceu.gtceu.fabric.client.render.ber.FabricFusionRingRenderer;
import com.gregtechceu.gtceu.fabric.client.render.ber.FluidAreaBlockEntityRenderer;
import com.gregtechceu.gtceu.fabric.client.render.ber.GTBlockEntityRenderers;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.minecraft.client.multiplayer.ClientLevel;

import java.util.List;

public final class BerFixtureClient {

    private BerFixtureClient() {}

    public static void install() {
        BlockEntityRendererRegistry.register(BerFixture.ENTITY, context -> GTBlockEntityRenderers.combine(List.of(
                GTBlockEntityRenderers.tank(BerFixture.Entity::tank).create(context),
                GTBlockEntityRenderers.machinery(BerFixture.Entity::detail, () -> true).create(context),
                new FabricCentralMonitorRenderer<>(context, entity -> entity.getBlockState().is(BerFixture.MONITOR)),
                new FabricFusionRingRenderer<>(context, entity -> entity.getBlockState().is(BerFixture.FUSION)),
                new FluidAreaBlockEntityRenderer<>(BerFixture.Entity::area, () -> true,
                        entity -> entity.getBlockState().is(BerFixture.AREA)))));
        BerFixture.onClientSnapshot = entity -> {
            if (entity.getLevel() instanceof ClientLevel level) {
                RenderSnapshots.invalidate(level, entity.getBlockPos());
                Scene.LOG.info("K11 BER client snapshot {} {}", entity.getBlockPos().toShortString(), entity.mode());
            }
        };
    }
}
