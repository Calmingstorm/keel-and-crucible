package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialStack;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.item.MaterialBlockItem;
import com.gregtechceu.gtceu.api.item.TagPrefixItem;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

final class MaterialCatalogGameTest {

    private static final Identifier TEST_ID = GTCEu.id("kc263test:material_catalog");
    private static final Set<String> ELEMENTAL_FLUID_IDS = Set.of("bismuth", "carbon", "cerium", "chlorine", "deuterium",
            "helium_3", "hydrogen", "krypton", "lanthanum", "lutetium", "magnesium", "neon", "potassium", "xenon",
            "antimony", "gallium", "indium", "tantalum", "zinc");
    private static final Set<String> METALS = Set.of("antimony", "bismuth", "gallium", "indium", "tantalum", "zinc");
    private static final List<String> MATERIAL_IDS = Arrays.stream("""
            actinium antimony astatine barium berkelium bismuth bohrium boron caesium calcium californium carbon cerium chlorine
            copernicium curium deuterium dubnium dysprosium einsteinium erbium fermium flerovium francium gadolinium
            gallium germanium hafnium hassium helium_3 holmium hydrogen indium iodine krypton lanthanum lawrencium livermorium
            lutetium magnesium mendelevium meitnerium moscovium neon neptunium nihonium nobelium oganesson phosphorus
            polonium potassium praseodymium promethium protactinium radium rhenium roentgenium rubidium rutherfordium
            scandium seaborgium selenium sodium strontium tantalum technetium tellurium tennessine terbium thallium thulium xenon
            ytterbium zinc zirconium
            """.strip().split("\\s+")).sorted().toList();

    private MaterialCatalogGameTest() {}

    static void register(IEventBus bus) {
        bus.addListener((RegisterEvent event) -> event.register(Registries.TEST_FUNCTION,
                entries -> entries.register(TEST_ID, MaterialCatalogGameTest::test)));
    }

    private static void test(GameTestHelper test) {
        var materials = GTRegistries.MATERIALS;
        var materialIds = nativeIds(materials);
        var elements = materialIds.stream().filter(id -> materials.getValue(GTCEu.id(id)).getElement() != null).toList();
        test.assertTrue(elements.equals(MATERIAL_IDS), "wrong native elemental material IDs: " + elements);
        var dusts = List.of(
                new Dust("antimony", "Sb", 0xeaeaff, 0x8181bd, "shiny"),
                new Dust("barium", "Ba", 0xede192, 0xa7ad4d, "metallic"),
                new Dust("bismuth", "Bi", 0x5fdddd, 0x517385, "metallic"),
                new Dust("boron", "B", 0xbffdbf, 0x6d7058, "dull"),
                new Dust("caesium", "Cs", 0xd1821c, 0x231f14, "shiny"),
                new Dust("calcium", "Ca", 0xfff5de, 0xa4a4a4, "metallic"),
                new Dust("carbon", "C", 0x333030, 0x221c1c, "dull"),
                new Dust("cerium", "Ce", 0x87917d, 0x5e6458, "metallic"),
                new Dust("gallium", "Ga", 0x7a84ca, 0x13132e, "shiny"),
                new Dust("indium", "In", 0x5c3588, 0x2b0b4a, "shiny"),
                new Dust("iodine", "I", 0x3e4467, 0x021e40, "shiny"),
                new Dust("lanthanum", "La", 0xd17d50, 0x4a3560, "metallic"),
                new Dust("lutetium", "Lu", 0x00ccff, 0x4c687a, "metallic"),
                new Dust("magnesium", "Mg", 0xd6e3ff, 0x594d19, "fine"),
                new Dust("phosphorus", "P", 0x77332c, 0x220202, "dull"),
                new Dust("potassium", "K", 0xd2e1f2, 0x6189b8, "metallic"),
                new Dust("sodium", "Na", 0x7c80ff, 0x2b30a3, "metallic"),
                new Dust("tantalum", "Ta", 0xa8a7c6, 0x1f2b20, "metallic"),
                new Dust("zinc", "Zn", 0xEBEBFA, 0x232c30, "metallic"));
        var forms = List.of(
                new Form(TagPrefix.dust.value(), "dust", "%s_dust", "dusts", 3_628_800),
                new Form(TagPrefix.dustSmall.value(), "small_dust", "small_%s_dust", "small_dusts", 907_200),
                new Form(TagPrefix.dustTiny.value(), "tiny_dust", "tiny_%s_dust", "tiny_dusts", 403_200));
        var expectedItems = new TreeSet<String>();
        for (var dust : dusts) {
            var material = materials.getValue(GTCEu.id(dust.id));
            test.assertTrue(material.hasProperty(PropertyKey.DUST) && !material.hasProperty(PropertyKey.EMPTY)
                    && material.getElement() == GTRegistries.ELEMENTS.getValue(GTCEu.id(dust.id))
                    && material.getChemicalFormula().equals(dust.formula)
                    && material.getMaterialRGB() == dust.primary && material.getMaterialSecondaryRGB() == dust.secondary
                    && material.getMaterialIconSet().name.equals(dust.iconSet), "wrong dust declaration: " + dust.id);
            for (var form : forms) {
                var id = form.pattern.formatted(dust.id);
                var item = BuiltInRegistries.ITEM.get(GTCEu.id(id)).orElseThrow();
                test.assertTrue(form.prefix.id().equals(GTCEu.id(form.id)) && form.prefix.doGenerateItem(material)
                        && form.prefix.getMaterialAmount(material) == form.amount
                        && item.value() instanceof TagPrefixItem generated && generated.material == material
                        && generated.tagPrefix == form.prefix && GTMaterialItems.getItem(form.prefix, material).get() == generated,
                        "not a native generated form: " + id);
                var stack = new ItemStack(item.value());
                test.assertTrue(stack.getMaxStackSize() == 64 && !stack.has(GTDataComponents.ITEM_MATERIAL.get()),
                        "wrong item defaults: " + id);
                for (String path : List.of(form.tag, form.tag + "/" + dust.id)) {
                    test.assertTrue(item.is(TagKey.create(Registries.ITEM, GTCEu.id("c:" + path))), "missing tag " + path);
                }
                expectedItems.add(id);
            }
        }

        var dustIds = dusts.stream().map(Dust::id).toList();
        for (String id : MATERIAL_IDS) {
            var material = materials.getValue(GTCEu.id(id));
            boolean fluid = ELEMENTAL_FLUID_IDS.contains(id);
            test.assertTrue(material.getElement() != null && material.hasProperty(PropertyKey.INGOT) == METALS.contains(id)
                    && !material.hasProperty(PropertyKey.GEM) && !material.hasFlag(MaterialFlags.FORCE_GENERATE_BLOCK),
                    "wrong elemental or storage block eligibility: " + id);
            test.assertTrue(material.hasProperty(PropertyKey.FLUID) == fluid, "unexpected fluid eligibility: " + id);
            if (!dustIds.contains(id)) {
                test.assertTrue(material.hasProperty(PropertyKey.EMPTY) == !fluid && !material.hasProperty(PropertyKey.DUST),
                        "wrong gas-only or element-only declaration: " + id);
                for (var form : forms) {
                    test.assertTrue(!form.prefix.doGenerateItem(material) && GTMaterialItems.getItem(form.prefix, material) == null,
                            "non-dust declaration generated " + form.id + ": " + id);
                }
            }
        }
        // Witness native defaults, a secondary tint, and retention of actual element-only rows.
        var astatine = materials.getValue(GTCEu.id("astatine"));
        var copernicium = materials.getValue(GTCEu.id("copernicium"));
        test.assertTrue(astatine.getMaterialIconSet().name.equals("dull") && astatine.getMaterialRGB() == 0x65204f
                && astatine.getLayerARGB(1) == 0xff17212b && astatine.getChemicalFormula().equals("At")
                && copernicium.getMaterialIconSet().name.equals("radioactive")
                && copernicium.getChemicalFormula().equals("Cn"), "element-only declaration data changed");

        var actualItems = new TreeSet<String>();
        for (var id : BuiltInRegistries.ITEM.keySet()) {
            if (!GTCEu.MOD_ID.equals(id.getNamespace())) continue;
            if (BuiltInRegistries.ITEM.getValue(id) instanceof TagPrefixItem) actualItems.add(id.getPath());
        }
        verifySolidFamilies(test, forms, expectedItems);
        test.assertTrue(actualItems.equals(expectedItems), "wrong native material form IDs: " + actualItems);
        // No partially declared metal, fluid or flagged ore should leak into the registry.
        for (String id : Set.of("aluminium", "cadmium", "sulfur", "darmstadtium", "soldering_alloy",
                "battery_alloy", "creosote", "heavy_oil", "oil", "treated_wood")) {
            test.assertTrue(materials.get(GTCEu.id(id)).isEmpty(), "unsupported declaration was truncated: " + id);
        }
        test.assertTrue(List.of(nativeIds(BuiltInRegistries.BLOCK).size(), nativeIds(BuiltInRegistries.ITEM).size(),
                nativeIds(BuiltInRegistries.FLUID).size(), materialIds.size(), nativeIds(BuiltInRegistries.DATA_COMPONENT_TYPE).size(),
                nativeIds(BuiltInRegistries.CREATIVE_MODE_TAB).size()).equals(List.of(17, 253, 278, 196, 2, 2)),
                "wrong blocks/items/fluids/materials/components/tabs counts");
        GTCEu.LOGGER.info("KC263_CATALOG_COUNTS blocks={} items={} fluids={} materials={} components={} tabs={} material_items={} prefixes={}",
                nativeIds(BuiltInRegistries.BLOCK).size(), nativeIds(BuiltInRegistries.ITEM).size(),
                nativeIds(BuiltInRegistries.FLUID).size(), materialIds.size(), nativeIds(BuiltInRegistries.DATA_COMPONENT_TYPE).size(),
                nativeIds(BuiltInRegistries.CREATIVE_MODE_TAB).size(), actualItems.size(), nativeIds(GTRegistries.TAG_PREFIXES).size());
        GTCEu.LOGGER.info("KC263_CATALOG_IDS materials={} material_items={}", materialIds, actualItems);
        test.succeed();
    }

    private static void verifySolidFamilies(GameTestHelper test, List<Form> dustForms, Set<String> expected) {
        var allMetals = new TreeSet<>(METALS);
        allMetals.add("indium_gallium_phosphide");
        var coke = GTRegistries.MATERIALS.getValue(GTCEu.id("coke"));
        var phosphide = GTRegistries.MATERIALS.getValue(GTCEu.id("indium_gallium_phosphide"));
        test.assertTrue(phosphide.getMaterialComponents().equals(List.of(
                new MaterialStack(GTRegistries.MATERIALS.getValue(GTCEu.id("indium")), 1),
                new MaterialStack(GTRegistries.MATERIALS.getValue(GTCEu.id("gallium")), 1),
                new MaterialStack(GTRegistries.MATERIALS.getValue(GTCEu.id("phosphorus")), 1)))
                && phosphide.getChemicalFormula().equals("InGaP") && phosphide.hasFlag(MaterialFlags.DECOMPOSITION_BY_CENTRIFUGING),
                "wrong phosphide composition or flags");
        test.assertTrue(coke.getMaterialComponents().equals(List.of(
                new MaterialStack(GTRegistries.MATERIALS.getValue(GTCEu.id("carbon")), 1)))
                && coke.getChemicalFormula().equals("C") && coke.getMaterialIconSet().name.equals("lignite")
                && coke.hasFlags(MaterialFlags.FLAMMABLE, MaterialFlags.NO_SMELTING, MaterialFlags.NO_SMASHING,
                        MaterialFlags.MORTAR_GRINDABLE) && !coke.hasProperty(PropertyKey.FLUID), "wrong Coke declaration");

        verifyForm(test, expected, TagPrefix.ingot.value(), "%s_ingot", "ingots", 3_628_800, 64, allMetals);
        verifyForm(test, expected, TagPrefix.nugget.value(), "%s_nugget", "nuggets", 403_200, 64, allMetals);
        var plates = Set.of("gallium", "indium_gallium_phosphide", "tantalum", "zinc");
        verifyForm(test, expected, TagPrefix.plate.value(), "%s_plate", "plates", 3_628_800, 64, plates);
        verifyForm(test, expected, TagPrefix.plateDouble.value(), "double_%s_plate", "double_plates", 7_257_600, 32, plates);
        verifyForm(test, expected, TagPrefix.foil.value(), "%s_foil", "foils", 907_200, 64, Set.of("gallium", "tantalum", "zinc"));
        verifyForm(test, expected, TagPrefix.wireFine.value(), "fine_%s_wire", "fine_wires", 453_600, 64, Set.of("tantalum", "zinc"));
        verifyForm(test, expected, TagPrefix.rod.value(), "%s_rod", "rods", 1_814_400, 64, Set.of("zinc"));
        verifyForm(test, expected, TagPrefix.ring.value(), "%s_ring", "rings", 907_200, 64, Set.of("zinc"));
        for (var form : dustForms) {
            verifyForm(test, expected, form.prefix, form.pattern, form.tag, form.amount, 64,
                    Set.of("coke", "indium_gallium_phosphide"));
        }
        var gems = Set.of("coke");
        verifyForm(test, expected, TagPrefix.gem.value(), "%s_gem", "gems", 3_628_800, 64, gems);
        verifyForm(test, expected, TagPrefix.gemChipped.value(), "chipped_%s_gem", "chipped_gems", 907_200, 64, gems);
        verifyForm(test, expected, TagPrefix.gemFlawed.value(), "flawed_%s_gem", "flawed_gems", 1_814_400, 64, gems);
        verifyForm(test, expected, TagPrefix.gemFlawless.value(), "flawless_%s_gem", "flawless_gems", 7_257_600, 32, gems);
        verifyForm(test, expected, TagPrefix.gemExquisite.value(), "exquisite_%s_gem", "exquisite_gems", 14_515_200, 16, gems);
        allMetals.add("coke");
        for (var id : allMetals) {
            var key = GTCEu.id(id + "_block");
            var item = BuiltInRegistries.ITEM.getValue(key);
            test.assertTrue(item instanceof MaterialBlockItem form && form.material == GTRegistries.MATERIALS.getValue(GTCEu.id(id))
                    && form.tagPrefix == TagPrefix.block.value() && form.getBlock() == BuiltInRegistries.BLOCK.getValue(key)
                    && item.builtInRegistryHolder().is(TagKey.create(Registries.ITEM, GTCEu.id("c:storage_blocks/" + id)))
                    && form.getBlock().defaultBlockState().is(TagKey.create(Registries.BLOCK, GTCEu.id("c:storage_blocks/" + id))),
                    "wrong native storage block or tags: " + key);
            if (id.equals("coke")) verifyFuel(test, new ItemStack(item), 28_800);
        }
    }

    private static void verifyForm(GameTestHelper test, Set<String> expected, TagPrefix prefix, String pattern,
                                   String tag, long amount, int maxStack, Set<String> materials) {
        for (String id : materials) {
            var material = GTRegistries.MATERIALS.getValue(GTCEu.id(id));
            String path = pattern.formatted(id);
            var item = BuiltInRegistries.ITEM.get(GTCEu.id(path)).orElseThrow();
            var stack = new ItemStack(item.value());
            test.assertTrue(prefix.getMaterialAmount(material) == amount && stack.getMaxStackSize() == maxStack
                    && item.value() instanceof TagPrefixItem generated && generated.material == material
                    && generated.tagPrefix == prefix && GTMaterialItems.getItem(prefix, material).get() == generated,
                    "wrong native form: " + path);
            for (String part : List.of(tag, tag + "/" + id)) {
                test.assertTrue(item.is(TagKey.create(Registries.ITEM, GTCEu.id("c:" + part))), "missing tag c:" + part);
            }
            if (id.equals("coke")) verifyFuel(test, stack, (int) (3200 * amount / 3_628_800));
            expected.add(path);
        }
    }

    private static void verifyFuel(GameTestHelper test, ItemStack stack, int ticks) {
        var fuel = stack.get(DataComponents.COOKING_FUEL);
        test.assertTrue(fuel != null && fuel.burnTime() instanceof ResolvableInt.Constant time && time.value() == ticks,
                "wrong cooking fuel duration: " + stack);
    }

    private static List<String> nativeIds(Registry<?> registry) {
        return registry.keySet().stream().filter(id -> GTCEu.MOD_ID.equals(id.getNamespace()))
                .map(Identifier::getPath).sorted().toList();
    }

    private record Dust(String id, String formula, int primary, int secondary, String iconSet) {}

    private record Form(TagPrefix prefix, String id, String pattern, String tag, long amount) {}
}
