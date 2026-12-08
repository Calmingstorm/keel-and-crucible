package net.calmingstorm.kcf07test;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;

import com.mojang.serialization.Codec;

import java.util.Map;
import java.util.function.Supplier;

/** Client companion only. These inert items do not implement any GT gameplay. */
public final class K11ItemFixture implements ModInitializer {

    static Item wrench;
    static Item electricWrench;
    static Item cell;
    static Item tank;
    static Item chest;
    static DataComponentType<FluidVariant> fluid;
    static DataComponentType<Long> amount;

    @Override
    public void onInitialize() {
        register();
    }

    public static void register() {
        fluid = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Scene.id("k11_item_cell_fluid"),
                DataComponentType.<FluidVariant>builder().persistent(FluidVariant.CODEC)
                        .networkSynchronized(FluidVariant.PACKET_CODEC).build());
        amount = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, Scene.id("k11_item_chest_count"),
                DataComponentType.<Long>builder().persistent(Codec.LONG).build());
        wrench = item("steel_wrench");
        electricWrench = item("lv_steel_wrench");
        cell = item("fluid_cell");
        tank = item("iv_quantum_tank");
        chest = item("iv_quantum_chest");
        Map<String, Supplier<ItemStack>> cases = Map.ofEntries(
                Map.entry("wrench", () -> new ItemStack(wrench)),
                Map.entry("powered_wrench", () -> new ItemStack(electricWrench)),
                Map.entry("empty", () -> new ItemStack(cell)),
                Map.entry("water", () -> cell(FluidVariant.of(Fluids.WATER))),
                Map.entry("lava", () -> cell(FluidVariant.of(Fluids.LAVA))),
                Map.entry("variant", () -> cell(FluidVariant.of(TintFixture.variant.source))),
                Map.entry("tank", () -> new ItemStack(tank)),
                Map.entry("tank_water", K11ItemFixture::tankWithWater),
                Map.entry("chest", () -> new ItemStack(chest)),
                Map.entry("chest_diamond", K11ItemFixture::chestWithDiamond),
                Map.entry("clear", () -> ItemStack.EMPTY));
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> {
            var root = Commands.literal("k11item").requires(source -> source.hasPermission(2));
            cases.forEach((name, stack) -> root.then(Commands.literal(name)
                    .executes(call -> equip(call.getSource(), name, stack.get()))));
            dispatcher.register(root);
        });
    }

    private static Item item(String name) {
        return Registry.register(BuiltInRegistries.ITEM, Scene.id("k11_item_" + name), new Item(new Item.Properties()));
    }

    static ItemStack cell(FluidVariant content) {
        var stack = new ItemStack(cell);
        stack.set(fluid, content);
        return stack;
    }

    static ItemStack chestWithDiamond() {
        var stack = new ItemStack(chest);
        stack.set(amount, 1024L);
        return stack;
    }

    static ItemStack tankWithWater() {
        var stack = new ItemStack(tank);
        stack.set(fluid, FluidVariant.of(Fluids.WATER));
        return stack;
    }

    static ItemStack stored(ItemStack stack) {
        return stack.getOrDefault(amount, 0L) > 0 ? new ItemStack(Items.DIAMOND) : ItemStack.EMPTY;
    }

    private static int equip(CommandSourceStack source, String name, ItemStack stack) {
        var player = source.getPlayer();
        if (player == null) return 0;
        player.setItemSlot(EquipmentSlot.MAINHAND, stack);
        player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        source.sendSuccess(() -> Component.literal("K11 item " + name), false);
        return 1;
    }
}
