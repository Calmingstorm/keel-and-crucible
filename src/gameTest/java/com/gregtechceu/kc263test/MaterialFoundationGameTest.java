package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.material.MaterialBuilder;
import com.gregtechceu.gtceu.api.data.chemical.material.event.PostMaterialEvent;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.item.TagPrefixItem;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.api.registry.registrate.GTRegistrate;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;
import com.gregtechceu.gtceu.common.data.GTElements;
import com.gregtechceu.gtceu.common.data.GTCreativeModeTabs;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.gregtechceu.gtceu.common.data.materials.ElementMaterials;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.VarInt;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.tags.TagKey;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.registries.RegisterEvent;

final class MaterialFoundationGameTest {

    private static final Identifier TEST_ID = GTCEu.id("kc263test:material_foundation");
    private static final Identifier ADDON_ID = GTCEu.id("kc263test:sodium");
    private static MaterialRegistryEntry addonMaterial;
    private static int postCalls;

    private MaterialFoundationGameTest() {}

    static void register(IEventBus bus, GTRegistrate addon) {
        addonMaterial = addon.material("sodium", builder -> builder.dust().element(GTElements.Na));
        bus.addListener(MaterialFoundationGameTest::postMaterial);
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION,
                entries -> entries.register(TEST_ID, MaterialFoundationGameTest::test)));
    }

    private static void postMaterial(PostMaterialEvent event) {
        if (++postCalls != 1 || !GTRegistries.MATERIALS.isRegistryClosed() || GTRegistries.MATERIALS.isFrozen()
                || !addonMaterial.isBound() || !addonMaterial.value().hasProperty(PropertyKey.DUST)
                || addonMaterial.value().getMaterialRGB() != -1) {
            throw new IllegalStateException("PostMaterialEvent did not observe the original close/verify ordering");
        }
        var illegal = new MaterialBuilder(GTCEu.id("kc263test:too_late"), null).dust().createMaterial();
        try {
            GTRegistries.MATERIALS.register(illegal);
            throw new AssertionError("PostMaterialEvent accepted a new material");
        } catch (IllegalStateException expected) {
            if (!expected.getMessage().contains("PostMaterialEvent")) throw expected;
        }
        addonMaterial.value().setFormula("Na2");
    }

    private static void test(GameTestHelper test) {
        var materials = GTRegistries.MATERIALS;
        var sodium = ElementMaterials.Sodium.value();
        var addon = addonMaterial.value();
        test.assertTrue(postCalls == 1 && materials.isRegistryClosed() && materials.isFrozen(),
                "material lifecycle did not finish once before server start");
        test.assertTrue(materials.getValue(GTCEu.id("sodium")) == sodium && materials.getValue(ADDON_ID) == addon
                && addon != sodium && addon.getMaterialRGB() == 0xffffff
                && addon.getChemicalFormula().equals("Na₂") && sodium.getChemicalFormula().equals("Na"),
                "canonical GT/addon material IDs or the real post-event mutation changed");

        var dustId = GTCEu.id("sodium_dust");
        var dust = BuiltInRegistries.ITEM.get(dustId).orElseThrow();
        test.assertTrue(dust.value() instanceof TagPrefixItem form && form.material == sodium
                && form.tagPrefix == TagPrefix.dust.value() && GTMaterialItems.getItem(form.tagPrefix, form.material).get() == form,
                "sodium dust must come from the real material/prefix generation table");
        test.assertTrue(dust.is(TagKey.create(Registries.ITEM, GTCEu.id("c:dusts/sodium")))
                && dust.is(TagKey.create(Registries.ITEM, GTCEu.id("c:dusts"))), "native sodium dust unification tags are absent");

        var type = GTDataComponents.ITEM_MATERIAL.get();
        test.assertTrue(!new ItemStack(dust.value()).has(type), "main's dust does not get item_material by default");
        var access = test.getLevel().getServer().registryAccess();
        var tab = GTCreativeModeTabs.ITEM.get();
        var tape = GTItems.BASIC_TAPE.asStack();
        test.assertTrue(tab.getIconItem().is(tape.getItem()), "Items tab did not use the native Basic Tape icon");
        for (boolean permissions : new boolean[] {false, true}) {
            CreativeModeTabs.tryRebuildTabContents(FeatureFlags.VANILLA_SET, permissions, access);
            test.assertTrue(tab.getDisplayItems().stream().filter(item -> ItemStack.isSameItemSameComponents(item, tape)).count() == 1
                    && tab.getSearchTabDisplayItems().stream().anyMatch(item -> ItemStack.isSameItemSameComponents(item, tape)),
                    "the real tape producer did not emit its native stack once in parent and search membership");
        }
        var encoded = type.codec().encodeStart(JsonOps.INSTANCE, addon).getOrThrow();
        test.assertTrue(encoded.equals(new JsonPrimitive(ADDON_ID.toString()))
                && type.codec().parse(JsonOps.INSTANCE, encoded).getOrThrow() == addon
                && type.codec().parse(JsonOps.INSTANCE, new JsonPrimitive("kc263test:missing")).error().isPresent(),
                "persistent component must use the qualified name and canonical material, without fallback");

        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), access, ConnectionType.NEOFORGE);
        try {
            type.streamCodec().encode(buffer, addon);
            test.assertTrue(VarInt.read(buffer) == materials.getId(addon) && !buffer.isReadable(),
                    "item_material stream codec must encode only the synchronized raw ID");
            buffer.clear();
            // Transport witness only. On main the turbine rotor, not a dust stack, writes this component.
            var stack = new ItemStack(Items.STICK);
            stack.set(type, addon);
            var ops = RegistryOps.create(JsonOps.INSTANCE, access);
            var persistent = ItemStack.CODEC.encodeStart(ops, stack).getOrThrow();
            test.assertTrue(persistent.getAsJsonObject().getAsJsonObject("components")
                    .get("gtceu:item_material").equals(new JsonPrimitive(ADDON_ID.toString()))
                    && ItemStack.CODEC.parse(ops, persistent).getOrThrow().get(type) == addon,
                    "persistent stack did not use the same qualified material name");
            ItemStack.STREAM_CODEC.encode(buffer, stack);
            var decoded = ItemStack.STREAM_CODEC.decode(buffer);
            test.assertTrue(decoded.is(Items.STICK) && decoded.get(type) == addon && !buffer.isReadable(),
                    "stack stream codec did not restore the exact addon material instance");
        } finally {
            buffer.release();
        }
        test.succeed();
    }
}
