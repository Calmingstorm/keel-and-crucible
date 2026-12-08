package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.MaterialBuilder;
import com.gregtechceu.gtceu.api.data.chemical.material.MaterialLifecycle;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.fluids.GTFluid;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.item.TagPrefixItem;
import com.gregtechceu.gtceu.common.data.GTElements;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTTagPrefixes;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public final class MaterialRegistrationGameTest implements FabricGameTest {
    @GameTest(template = EMPTY_STRUCTURE)
    public void materialDeclarations(GameTestHelper helper) {
        var materials = FabricRegistryBootstrap.MATERIALS;
        var prefixes = FabricRegistryBootstrap.TAG_PREFIXES;
        materials.forEach(Material::requireFinalized);
        helper.assertTrue(materials.size() >= 295 && prefixes.size() >= 4 && GTMaterialItems.entries().size() >= 210,
                "Expanded material catalog was not generated");
        var calcium = GTMaterials.Calcium.get();
        var compound = GTMaterials.CalciumPhosphide.get();
        var slag = GTMaterials.IlmeniteSlag.get();
        helper.assertTrue(calcium.getElement() == GTElements.Ca.get() && calcium.getProtons() == 20
                && calcium.getRegistryHolder() == GTMaterials.Calcium.holder()
                && calcium.getLayerARGB(0) == 0xfffff5de && calcium.getLayerARGB(-102) == 0xffa4a4a4,
                "Element, holder or layered color does not match the pinned declaration");
        helper.assertTrue(compound.getMaterialComponents().get(0).material() == calcium
                && compound.getMaterialComponents().get(1).material() == GTMaterials.Phosphorus.get()
                && compound.getChemicalFormula().equals("CaP") && compound.getProtons() == 17
                && compound.hasFlag(Material.Flag.DECOMPOSITION_BY_ELECTROLYZING),
                "Compound lost bound components, native formula, average properties or finalization flag");
        helper.assertTrue(GTMaterials.PlatinumGroupSludge.get().hasFlag(Material.Flag.DISABLE_DECOMPOSITION)
                && GTMaterials.RareEarth.get().getDustProperty().harvestLevel() == 0
                && slag.getDustProperty().harvestLevel() == 2 && slag.getMass() == 98
                && slag.getLayerARGB(0) == slag.getLayerARGB(1) && slag.getLayerARGB(2) == -1,
                "Explicit/default material flags, dust properties or colors differ");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void phasedMaterialGraph(GameTestHelper helper) {
        var steam = GTMaterials.Steam.get();
        helper.assertTrue(steam.getMaterialComponents().get(0).material() == GTMaterials.Hydrogen.get()
                && steam.getMaterialComponents().get(1).material() == GTMaterials.Oxygen.get()
                && steam.getChemicalFormula().equals("H₂O") && steam.hasFlag(Material.Flag.DISABLE_DECOMPOSITION)
                && !steam.hasFlag(Material.Flag.DECOMPOSITION_BY_ELECTROLYZING), "Native Steam composition was truncated");
        var scandium = GTMaterials.Scandium.get();
        helper.assertTrue(scandium.hasProperty(PropertyKey.EMPTY) && scandium.getElement() == GTElements.Sc.get()
                && scandium.getChemicalFormula().equals("Sc") && !scandium.hasFluid()
                && GTMaterialItems.getItem(GTTagPrefixes.dust.get(), scandium).isEmpty(),
                "Native intentionally empty element should have chemistry but no generated form");
        var bismuth = GTMaterials.Bismuth.get();
        helper.assertTrue(bismuth.hasIngotProperty() && bismuth.getDustProperty().harvestLevel() == 1
                && ((GTFluid) bismuth.getFluid()).getTemperature() == 545
                && GTMaterialItems.getItem(GTTagPrefixes.ingot.get(), bismuth).orElseThrow().key().location()
                        .equals(FabricRegistryBootstrap.id("bismuth_ingot")), "Bismuth metal forms are not native");

        var editable = new MaterialBuilder(FabricRegistryBootstrap.id("unregistered_lifecycle_probe")).createMaterial();
        MaterialLifecycle.finalizeMaterials(List.of(editable), declarations -> {
            helper.assertTrue(declarations.getFirst().hasProperty(PropertyKey.EMPTY), "Initial verification did not run");
            editable.setProperty(PropertyKey.INGOT, new PropertyKey.IngotProperty());
            editable.addFlags(Material.Flag.GENERATE_FINE_WIRE);
            editable.setFormula("Probe2");
        });
        editable.requireFinalized();
        helper.assertTrue(editable.hasProperty(PropertyKey.DUST) && !editable.hasProperty(PropertyKey.EMPTY)
                && editable.hasFlag(Material.Flag.GENERATE_FOIL) && editable.hasFlag(Material.Flag.GENERATE_PLATE)
                && editable.getChemicalFormula().equals("Probe₂"), "Final verification failed to close the edited graph");
        try {
            editable.addFlags(Material.Flag.FLAMMABLE);
        } catch (IllegalStateException expected) {
            helper.succeed();
            return;
        }
        helper.fail("Finalized material allowed a flag modification");
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void vanillaDustReplacement(GameTestHelper helper) {
        var dust = GTTagPrefixes.dust.get();
        var smallDust = GTTagPrefixes.dustSmall.get();
        var glowstone = GTMaterials.Glowstone.get();
        var replacement = GTMaterialItems.getItem(dust, glowstone).orElseThrow();
        helper.assertTrue(replacement.value() == Items.GLOWSTONE_DUST && dust.isIgnored(glowstone)
                && !dust.doGenerateItem(glowstone) && smallDust.doGenerateItem(glowstone)
                && !BuiltInRegistries.ITEM.containsKey(FabricRegistryBootstrap.id("glowstone_dust"))
                && GTMaterialItems.getMaterialEntry(Items.GLOWSTONE_DUST).orElseThrow().material() == glowstone,
                "Post-material edit generated a duplicate or lost the vanilla replacement");
        helper.assertTrue(dust.getAllItemTags(glowstone).stream().allMatch(replacement::is)
                && GTMaterialItems.getItem(dust, GTMaterials.Bone.get()).orElseThrow().value() == Items.BONE_MEAL,
                "Vanilla replacement is missing its actual material tags or lookup");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void itemsAndTags(GameTestHelper helper) {
        var material = GTMaterials.Calcium.get();
        var prefixes = List.of(GTTagPrefixes.dustSmall.get(), GTTagPrefixes.dustTiny.get(), GTTagPrefixes.dust.get());
        var amounts = List.of(907200L, 403200L, 3628800L);
        var paths = List.of("small_calcium_dust", "tiny_calcium_dust", "calcium_dust");
        for (int i = 0; i < prefixes.size(); i++) {
            var prefix = prefixes.get(i);
            var holder = GTMaterialItems.getItem(prefix, material).orElseThrow();
            var item = (TagPrefixItem) holder.value();
            helper.assertTrue(item.tagPrefix == prefix && item.material == material && holder.isBound()
                    && holder == BuiltInRegistries.ITEM.getHolder(FabricRegistryBootstrap.id(paths.get(i))).orElseThrow(),
                    "Material lookup did not return the native item ID and holder: " + prefix);
            var entry = GTMaterialItems.getMaterialEntry(item).orElseThrow();
            helper.assertTrue(entry.material() == material && entry.tagPrefix() == prefix
                    && entry.getMaterialAmount() == amounts.get(i) && item.getDefaultMaxStackSize() == 64
                    && item.getItemBurnTime() == 0 && item.getDefaultInstance().get(GTDataComponents.ITEM_MATERIAL.get()) == null,
                    "Item mechanics or material amount differ for " + prefix);
            helper.assertTrue(prefix.getAllItemTags(material).stream().allMatch(holder::is),
                    "Generated tags are not bound on " + holder);
            var memberTag = BuiltInRegistries.ITEM.getTag(prefix.getItemTags(material).getFirst()).orElseThrow();
            helper.assertTrue(memberTag.size() == 1 && memberTag.get(0) == holder, "Unexpected material tag members");
        }
        var skin = FabricRegistryBootstrap.TAG_PREFIXES.getTag(TagKey.create(FabricRegistryBootstrap.TAG_PREFIX,
                FabricRegistryBootstrap.id("skin_contact_trigger"))).orElseThrow();
        helper.assertTrue(skin.stream().map(Holder::value).toList().equals(List.of(prefixes.get(2), prefixes.get(0), prefixes.get(1))),
                "Native custom-registry skin-contact tag not loaded in native order");
        helper.assertTrue(GTMaterialItems.getMaterialEntry(Items.STICK).isEmpty(), "Unrelated item is classified as material");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void registryCodecs(GameTestHelper helper) {
        var material = GTMaterials.Calcium.get();
        var prefix = GTTagPrefixes.dustSmall.get();
        var access = helper.getLevel().registryAccess();
        var materialId = new JsonPrimitive("gtceu:calcium");
        var prefixId = new JsonPrimitive("gtceu:small_dust");
        helper.assertTrue(Material.CODEC.encodeStart(JsonOps.INSTANCE, material).getOrThrow().equals(materialId)
                && Material.CODEC.parse(JsonOps.INSTANCE, materialId).getOrThrow() == material
                && TagPrefix.CODEC.encodeStart(JsonOps.INSTANCE, prefix).getOrThrow().equals(prefixId)
                && TagPrefix.CODEC.parse(JsonOps.INSTANCE, prefixId).getOrThrow() == prefix,
                "Registry JSON did not resolve registered production values by ID");
        var missing = new JsonPrimitive("gtceu:unregistered_material_probe");
        helper.assertTrue(Material.CODEC.parse(JsonOps.INSTANCE, missing).error().isPresent()
                && TagPrefix.CODEC.parse(JsonOps.INSTANCE, missing).error().isPresent(),
                "Missing entries must not decode to fake defaults");

        var component = GTDataComponents.ITEM_MATERIAL;
        helper.assertTrue(component.holder() == BuiltInRegistries.DATA_COMPONENT_TYPE.getHolderOrThrow(component.key()),
                "Material component is not bound in the real component registry");
        var stack = new ItemStack(Items.STICK);
        stack.set(component.get(), material);
        var ops = access.createSerializationContext(JsonOps.INSTANCE);
        var data = ItemStack.CODEC.encodeStart(ops, stack).getOrThrow();
        var materialData = data.getAsJsonObject().getAsJsonObject("components").get("gtceu:item_material");
        helper.assertTrue(materialId.equals(materialData)
                && ItemStack.CODEC.parse(ops, data).getOrThrow().get(component.get()) == material,
                "Material data component did not dispatch the native persistent format");
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        try {
            ItemStack.STREAM_CODEC.encode(buffer, stack);
            TagPrefix.STREAM_CODEC.encode(buffer, prefix);
            helper.assertTrue(ItemStack.STREAM_CODEC.decode(buffer).get(component.get()) == material
                    && TagPrefix.STREAM_CODEC.decode(buffer) == prefix && !buffer.isReadable(),
                    "Registry stream dispatch did not preserve exact production identities");
        } finally {
            buffer.release();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void itemTagPackOrder(GameTestHelper helper) throws IOException {
        var material = GTMaterials.Barium.get();
        var prefix = GTTagPrefixes.dust.get();
        var tag = prefix.getItemTags(material).getFirst().location();
        var dust = GTMaterialItems.getItem(prefix, material).orElseThrow().key().location();
        var stick = ResourceLocation.withDefaultNamespace("stick");
        var root = Files.createTempDirectory("kc-material-tag-");
        try {
            Path file = root.resolve("data/c/tags/item/dusts/barium.json");
            Files.createDirectories(file.getParent());
            Files.writeString(file, """
                    {"replace":true,"values":["minecraft:stick"],"remove":["gtceu:barium_dust"]}
                    """);
            var location = new PackLocationInfo("kc-material-tag", Component.literal("KC material test"),
                    PackSource.DEFAULT, Optional.empty());
            var loader = new TagLoader<>(id -> BuiltInRegistries.ITEM.getHolder(id).map(holder -> holder.key().location()),
                    "tags/item");
            try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA,
                    List.of(new PathPackResources(location, root)))) {
                helper.assertTrue(List.copyOf(loader.loadAndBuild(resources).get(tag)).equals(List.of(stick, dust)),
                        "The generated tag did not append after the actual pack definition and its removal");
            }
            try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of())) {
                helper.assertTrue(List.copyOf(loader.loadAndBuild(resources).get(tag)).equals(List.of(dust)),
                        "Rebuilding the tag retained the previous pack's member");
            }
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
        helper.succeed();
    }
}
