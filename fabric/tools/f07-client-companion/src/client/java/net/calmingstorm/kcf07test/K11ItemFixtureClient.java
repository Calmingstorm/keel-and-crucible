package net.calmingstorm.kcf07test;

import com.gregtechceu.gtceu.fabric.client.render.item.FluidCellModels;
import com.gregtechceu.gtceu.fabric.client.render.item.GTItemModels;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;

public final class K11ItemFixtureClient implements ClientModInitializer {

    private static final int STEEL = 0xA7A7A7;
    private static final int STEEL_SECONDARY = 0x121C37;

    @Override
    public void onInitializeClient() {
        register();
    }

    public static void register() {
        GTItemModels.registerTool(K11ItemFixture.wrench, STEEL, STEEL_SECONDARY, false);
        GTItemModels.registerTool(K11ItemFixture.electricWrench, STEEL, STEEL_SECONDARY, false);
        FluidCellModels.registerCell(K11ItemFixture.cell,
                stack -> stack.getOrDefault(K11ItemFixture.fluid, FluidVariant.blank()));
        GTItemModels.registerQuantumChest(K11ItemFixture.chest, stack -> new GTItemModels.ChestContents(
                K11ItemFixture.stored(stack), Math.max(0, stack.getOrDefault(K11ItemFixture.amount, 0L)), false));
        GTItemModels.registerQuantumTank(K11ItemFixture.tank, stack -> new GTItemModels.TankContents(
                stack.getOrDefault(K11ItemFixture.fluid, FluidVariant.blank()),
                3 * FluidConstants.BUCKET, 8 * FluidConstants.BUCKET, false, false));
        ClientTickEvents.END_CLIENT_TICK.register(K11ItemContractChecks::check);
    }
}
