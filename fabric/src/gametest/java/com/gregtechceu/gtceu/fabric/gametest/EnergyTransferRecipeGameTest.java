package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.item.capability.ElectricItem;
import com.gregtechceu.gtceu.api.item.datacomponents.SimpleEnergyContent;
import com.gregtechceu.gtceu.api.recipe.ShapedEnergyTransferRecipe;
import com.gregtechceu.gtceu.common.data.GTRecipeSerializers;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.List;
import java.util.Objects;

public final class EnergyTransferRecipeGameTest implements FabricGameTest, ModInitializer {

    private static final long BATTERY_MAX = 20_000_000_000L;
    private static final FabricRegistrations ITEMS = new FabricRegistrations("gtceu_fabric_gametest");
    private static final FabricRegistrations.Entry<Item, Item> TOOL = ITEMS.defer(BuiltInRegistries.ITEM,
            "energy_probe_tool", () -> new Item(new Item.Properties().stacksTo(1)));
    private static final FabricRegistrations.Entry<Item, Item> BATTERY = ITEMS.defer(BuiltInRegistries.ITEM,
            "energy_probe_battery", () -> new Item(new Item.Properties().stacksTo(16)));

    @Override
    public void onInitialize() {
        ITEMS.registerAll();
        ElectricItem.registerForItems(512, GTValues.LV, true, false, TOOL.get());
        ElectricItem.registerForItems(BATTERY_MAX, GTValues.UV, true, true, BATTERY.get());
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void electricItemProvider(GameTestHelper helper) {
        var component = GTDataComponents.ENERGY_CONTENT.get();
        var tool = new ItemStack(TOOL.get());
        var electric = Objects.requireNonNull(ElectricItem.ITEM.find(tool, null));
        helper.assertTrue(electric.getTier() == GTValues.LV && electric.getTransferLimit() == 32
                        && electric.getMaxCharge() == 512 && electric.getCharge() == 0 && !tool.has(component),
                "GT lookup did not resolve real tier/stats or changed a stack just by finding it");
        helper.assertTrue(electric.charge(500, GTValues.ULV, true, false) == 0
                        && electric.charge(500, GTValues.LV, false, true) == 32 && !tool.has(component),
                "GT charging ignored tier, voltage limit or simulation");
        helper.assertTrue(electric.charge(500, GTValues.LV, false, false) == 32
                        && electric.charge(500, GTValues.LV, true, false) == 480
                        && electric.getCharge() == 512,
                "GT charging did not persist charge, cap it by capacity or honor transfer-limit bypass");
        electric.setDischargeMode(true);
        helper.assertTrue(electric.isDischargeMode() && !electric.canProvideChargeExternally()
                        && electric.discharge(100, GTValues.LV, true, true, false) == 0
                        && electric.canUse(512) && electric.getCharge() == 512
                        && electric.discharge(100, GTValues.LV, false, false, false) == 32,
                "GT discharging ignored external-discharge policy, transfer limit or simulation");
        helper.assertTrue(new SimpleEnergyContent(512, 480, false, true).equals(tool.get(component)),
                "GT electrical state did not persist through the real energy component");

        var battery = new ItemStack(BATTERY.get(), 2);
        battery.set(component, new SimpleEnergyContent(BATTERY_MAX + 500, BATTERY_MAX));
        var stacked = Objects.requireNonNull(ElectricItem.ITEM.find(battery, null));
        helper.assertTrue(stacked.getMaxCharge() == BATTERY_MAX + 500 && stacked.getCharge() == BATTERY_MAX
                        && stacked.charge(100, GTValues.UV, true, false) == 0
                        && stacked.discharge(100, GTValues.UV, true, true, false) == 0,
                "GT stacked-item operation or long per-stack capacity override changed");
        var componentOnly = new ItemStack(Items.DIRT);
        componentOnly.set(component, new SimpleEnergyContent(100, 50));
        helper.assertTrue(ElectricItem.ITEM.find(componentOnly, null) == null,
                "Energy component alone must not make an unregistered item electric or invent a tier");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void shapedEnergyTransferDispatch(GameTestHelper helper) {
        var entry = GTRecipeSerializers.CRAFTING_SHAPED_ENERGY_TRANSFER;
        helper.assertTrue(BuiltInRegistries.RECIPE_SERIALIZER.getHolderOrThrow(entry.key()) == entry.holder()
                        && entry.holder().value() == entry.get(),
                "Energy transfer serializer must be a real vanilla registry holder");
        var json = JsonParser.parseString("""
                {"type":"gtceu:crafting_shaped_energy_transfer","group":"energy_probe","category":"equipment",
                 "pattern":["ABs"],"key":{
                   "A":[{"item":"gtceu_fabric_gametest:energy_probe_tool"},{"item":"minecraft:dirt"}],
                   "B":[{"item":"gtceu_fabric_gametest:energy_probe_battery"},{"item":"minecraft:dirt"}],
                   "s":{"item":"minecraft:stick"}},
                 "chargeIngredient":[{"item":"minecraft:stick"},{"item":"gtceu_fabric_gametest:energy_probe_battery"},
                                     {"item":"gtceu_fabric_gametest:energy_probe_tool"}],
                 "overrideCharge":false,"transferMaxCharge":true,"show_notification":false,
                 "result":{"id":"minecraft:wooden_shovel","components":{"minecraft:damage":1,
                           "gtceu:energy_content":{"max_charge":750,"charge":125,"infinite":false,"discharge_mode":true}}}}
                """);
        var registries = helper.getLevel().registryAccess();
        var component = GTDataComponents.ENERGY_CONTENT.get();
        var ops = registries.createSerializationContext(JsonOps.INSTANCE);
        var recipe = (ShapedEnergyTransferRecipe) Recipe.CODEC.parse(ops, json).getOrThrow();
        var encodedBefore = Recipe.CODEC.encodeStart(ops, recipe).getOrThrow();
        var packet = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
        try {
            Recipe.STREAM_CODEC.encode(packet, recipe);
            var decoded = (ShapedEnergyTransferRecipe) Recipe.STREAM_CODEC.decode(packet);
            helper.assertTrue(!packet.isReadable(), "Vanilla recipe dispatch left unread energy recipe bytes");

            var tool = new ItemStack(TOOL.get());
            tool.set(component, new SimpleEnergyContent(420, 60));
            var battery = new ItemStack(BATTERY.get());
            var donorContent = new SimpleEnergyContent(BATTERY_MAX + 300, BATTERY_MAX - 12, true, true);
            battery.set(component, donorContent);
            var stick = new ItemStack(Items.STICK);
            stick.set(component, new SimpleEnergyContent(789, 456));
            var forward = CraftingInput.of(3, 1, List.of(tool, battery, stick));
            var mirror = CraftingInput.of(3, 1, List.of(stick, battery, tool));
            var withoutDonor = CraftingInput.of(3, 1,
                    List.of(new ItemStack(Items.DIRT), new ItemStack(Items.DIRT), stick));
            for (var shaped : List.of(recipe, decoded)) {
                helper.assertTrue(shaped.getSerializer() == entry.get() && shaped.getType() == RecipeType.CRAFTING
                                && shaped.getGroup().equals("energy_probe")
                                && shaped.category() == CraftingBookCategory.EQUIPMENT && !shaped.showNotification()
                                && !shaped.isOverrideCharge() && shaped.isTransferMaxCharge(),
                        "JSON or packet recipe dispatch lost energy recipe identity or metadata");
                helper.assertTrue(shaped.matches(forward, helper.getLevel()) && shaped.matches(mirror, helper.getLevel())
                                && shaped.matches(withoutDonor, helper.getLevel()),
                        "Energy transfer changed ordinary shaped crafting/mirror behavior");
                var preview = shaped.getResultItem(registries);
                helper.assertTrue(new SimpleEnergyContent(BATTERY_MAX, 0).equals(preview.get(component)),
                        "Recipe book did not use the first capable display donor and its native default capacity");
                var crafted = shaped.assemble(forward, registries);
                helper.assertTrue(crafted.is(Items.WOODEN_SHOVEL)
                                && crafted.getOrDefault(DataComponents.DAMAGE, 0) == 1
                                && new SimpleEnergyContent(donorContent.maxCharge(), donorContent.charge())
                                        .equals(crafted.get(component))
                                && donorContent.equals(battery.get(component)),
                        "Crafting did not copy max and current EU from the first capable ingredient, or mutated input");
                helper.assertTrue(new SimpleEnergyContent(BATTERY_MAX, 0)
                        .equals(shaped.assemble(withoutDonor, registries).get(component)),
                        "Without a capable input, vanilla shaped assembly should fall back to the recipe preview");
            }
        } finally {
            packet.release();
        }
        var encodedAfter = Recipe.CODEC.encodeStart(ops, recipe).getOrThrow();
        helper.assertTrue(encodedBefore.equals(encodedAfter)
                        && encodedAfter.getAsJsonObject().get("type").getAsString()
                                .equals("gtceu:crafting_shaped_energy_transfer")
                        && Recipe.CODEC.parse(ops, encodedAfter).getOrThrow() instanceof ShapedEnergyTransferRecipe,
                "Preview or assemble rewrote saved recipe state, or JSON dispatch was not retained");
        var inertJson = json.deepCopy().getAsJsonObject();
        inertJson.add("chargeIngredient", JsonParser.parseString("{\"item\":\"minecraft:stick\"}"));
        var inertRecipe = (ShapedEnergyTransferRecipe) Recipe.CODEC.parse(ops, inertJson).getOrThrow();
        var componentOnly = new ItemStack(Items.STICK);
        componentOnly.set(component, new SimpleEnergyContent(789, 456));
        var inertInput = CraftingInput.of(3, 1, List.of(new ItemStack(Items.DIRT), new ItemStack(Items.DIRT),
                componentOnly));
        helper.assertTrue(new SimpleEnergyContent(750, 125, false, true)
                .equals(inertRecipe.assemble(inertInput, registries).get(component)),
                "Without a capable candidate, component-bearing non-electric inputs must not affect the result");
        helper.succeed();
    }
}
