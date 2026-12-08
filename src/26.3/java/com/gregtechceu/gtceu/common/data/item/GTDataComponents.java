package com.gregtechceu.gtceu.common.data.item;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class GTDataComponents {

    private static final DeferredRegister.DataComponents DATA_COMPONENTS = DeferredRegister
            .createDataComponents(Registries.DATA_COMPONENT_TYPE, GTCEu.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Material>> ITEM_MATERIAL = DATA_COMPONENTS
            .registerComponentType("item_material", builder -> builder
                    .persistent(GTRegistries.MATERIALS.byNameCodec())
                    .networkSynchronized(ByteBufCodecs.registry(GTRegistries.Keys.MATERIAL)));

    private GTDataComponents() {}

    public static void init(IEventBus modBus) {
        DATA_COMPONENTS.register(modBus);
    }
}
