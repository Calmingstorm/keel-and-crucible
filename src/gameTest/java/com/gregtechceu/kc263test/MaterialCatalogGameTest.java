package com.gregtechceu.kc263test;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.item.TagPrefixItem;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

final class MaterialCatalogGameTest {

    private static final Identifier TEST_ID = GTCEu.id("kc263test:material_catalog");
    private static final Set<String> ELEMENTAL_FLUID_IDS = Set.of("bismuth", "carbon", "cerium", "chlorine", "deuterium",
            "helium_3", "hydrogen", "krypton", "lanthanum", "lutetium", "magnesium", "molybdenum", "neon", "potassium", "xenon");
    private static final List<String> MATERIAL_IDS = Arrays.stream("""
            actinium astatine barium berkelium bismuth bohrium boron caesium calcium californium carbon cerium chlorine
            copernicium curium deuterium dubnium dysprosium einsteinium erbium fermium flerovium francium gadolinium
            germanium hafnium hassium helium_3 holmium hydrogen iodine krypton lanthanum lawrencium livermorium
            lutetium magnesium mendelevium meitnerium molybdenum moscovium neon neptunium nihonium nobelium oganesson phosphorus
            polonium potassium praseodymium promethium protactinium radium rhenium roentgenium rubidium rutherfordium
            scandium seaborgium selenium sodium strontium technetium tellurium tennessine terbium thallium thulium xenon
            ytterbium zirconium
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
                new Dust("barium", "Ba", 0xede192, 0xa7ad4d, "metallic"),
                new Dust("bismuth", "Bi", 0x5fdddd, 0x517385, "metallic"),
                new Dust("boron", "B", 0xbffdbf, 0x6d7058, "dull"),
                new Dust("caesium", "Cs", 0xd1821c, 0x231f14, "shiny"),
                new Dust("calcium", "Ca", 0xfff5de, 0xa4a4a4, "metallic"),
                new Dust("carbon", "C", 0x333030, 0x221c1c, "dull"),
                new Dust("cerium", "Ce", 0x87917d, 0x5e6458, "metallic"),
                new Dust("iodine", "I", 0x3e4467, 0x021e40, "shiny"),
                new Dust("lanthanum", "La", 0xd17d50, 0x4a3560, "metallic"),
                new Dust("lutetium", "Lu", 0x00ccff, 0x4c687a, "metallic"),
                new Dust("magnesium", "Mg", 0xd6e3ff, 0x594d19, "fine"),
                new Dust("molybdenum", "Mo", 0xc1c1ce, 0x404068, "shiny"),
                new Dust("phosphorus", "P", 0x77332c, 0x220202, "dull"),
                new Dust("potassium", "K", 0xd2e1f2, 0x6189b8, "metallic"),
                new Dust("sodium", "Na", 0x7c80ff, 0x2b30a3, "metallic"));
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
            boolean ingot = id.equals("bismuth") || id.equals("molybdenum");
            boolean fluid = ELEMENTAL_FLUID_IDS.contains(id);
            test.assertTrue(material.getElement() != null && material.hasProperty(PropertyKey.INGOT) == ingot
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
        expectedItems.add("bismuth_ingot"); // The storage test checks the ingot and block item identity.
        expectedItems.add("molybdenum_ingot"); // The furnace test checks the registered smelting result.
        expectedItems.add("raw_molybdenum");
        test.assertTrue(actualItems.equals(expectedItems), "wrong native material form IDs: " + actualItems);
        // No partially declared metal, fluid or flagged ore should leak into the registry.
        for (String id : Set.of("aluminium", "cadmium", "sulfur")) {
            test.assertTrue(materials.get(GTCEu.id(id)).isEmpty(), "unsupported declaration was truncated: " + id);
        }
        GTCEu.LOGGER.info("KC263_CATALOG_COUNTS blocks={} items={} fluids={} materials={} components={} tabs={} material_items={} prefixes={}",
                nativeIds(BuiltInRegistries.BLOCK).size(), nativeIds(BuiltInRegistries.ITEM).size(),
                nativeIds(BuiltInRegistries.FLUID).size(), materialIds.size(), nativeIds(BuiltInRegistries.DATA_COMPONENT_TYPE).size(),
                nativeIds(BuiltInRegistries.CREATIVE_MODE_TAB).size(), actualItems.size(), nativeIds(GTRegistries.TAG_PREFIXES).size());
        GTCEu.LOGGER.info("KC263_CATALOG_IDS materials={} material_items={}", materialIds, actualItems);
        test.succeed();
    }

    private static List<String> nativeIds(Registry<?> registry) {
        return registry.keySet().stream().filter(id -> GTCEu.MOD_ID.equals(id.getNamespace()))
                .map(Identifier::getPath).sorted().toList();
    }

    private record Dust(String id, String formula, int primary, int secondary, String iconSet) {}

    private record Form(TagPrefix prefix, String id, String pattern, String tag, long amount) {}
}
