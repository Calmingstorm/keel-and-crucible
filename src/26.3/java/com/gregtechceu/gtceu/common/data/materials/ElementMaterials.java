package com.gregtechceu.gtceu.common.data.materials;

import com.gregtechceu.gtceu.api.fluids.FluidBuilder;
import com.gregtechceu.gtceu.api.fluids.FluidState;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;
import com.gregtechceu.gtceu.common.data.GTElements;

import static com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags.*;
import static com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet.*;
import static com.gregtechceu.gtceu.common.data.materials.FirstDegreeMaterials.STD_METAL;
import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

/** Exact elemental declarations from main whose complete property/flag dependencies are active on 26.3. */
public final class ElementMaterials {

    public static MaterialRegistryEntry Actinium;
    public static MaterialRegistryEntry Astatine;
    public static MaterialRegistryEntry Barium;
    public static MaterialRegistryEntry Berkelium;
    public static MaterialRegistryEntry Bismuth;
    public static MaterialRegistryEntry Bohrium;
    public static MaterialRegistryEntry Boron;
    public static MaterialRegistryEntry Caesium;
    public static MaterialRegistryEntry Calcium;
    public static MaterialRegistryEntry Californium;
    public static MaterialRegistryEntry Copernicium;
    public static MaterialRegistryEntry Curium;
    public static MaterialRegistryEntry Dubnium;
    public static MaterialRegistryEntry Dysprosium;
    public static MaterialRegistryEntry Einsteinium;
    public static MaterialRegistryEntry Erbium;
    public static MaterialRegistryEntry Fermium;
    public static MaterialRegistryEntry Flerovium;
    public static MaterialRegistryEntry Francium;
    public static MaterialRegistryEntry Gadolinium;
    public static MaterialRegistryEntry Germanium;
    public static MaterialRegistryEntry Hafnium;
    public static MaterialRegistryEntry Hassium;
    public static MaterialRegistryEntry Holmium;
    public static MaterialRegistryEntry Iodine;
    public static MaterialRegistryEntry Lawrencium;
    public static MaterialRegistryEntry Livermorium;
    public static MaterialRegistryEntry Mendelevium;
    public static MaterialRegistryEntry Meitnerium;
    public static MaterialRegistryEntry Moscovium;
    public static MaterialRegistryEntry Neon;
    public static MaterialRegistryEntry Neptunium;
    public static MaterialRegistryEntry Nihonium;
    public static MaterialRegistryEntry Nobelium;
    public static MaterialRegistryEntry Oganesson;
    public static MaterialRegistryEntry Phosphorus;
    public static MaterialRegistryEntry Polonium;
    public static MaterialRegistryEntry Praseodymium;
    public static MaterialRegistryEntry Promethium;
    public static MaterialRegistryEntry Protactinium;
    public static MaterialRegistryEntry Radium;
    public static MaterialRegistryEntry Rhenium;
    public static MaterialRegistryEntry Roentgenium;
    public static MaterialRegistryEntry Rubidium;
    public static MaterialRegistryEntry Rutherfordium;
    public static MaterialRegistryEntry Scandium;
    public static MaterialRegistryEntry Seaborgium;
    public static MaterialRegistryEntry Selenium;
    public static MaterialRegistryEntry Sodium;
    public static MaterialRegistryEntry Strontium;
    public static MaterialRegistryEntry Technetium;
    public static MaterialRegistryEntry Tellurium;
    public static MaterialRegistryEntry Tennessine;
    public static MaterialRegistryEntry Terbium;
    public static MaterialRegistryEntry Thallium;
    public static MaterialRegistryEntry Thulium;
    public static MaterialRegistryEntry Ytterbium;
    public static MaterialRegistryEntry Zirconium;

    public static MaterialRegistryEntry Carbon;
    public static MaterialRegistryEntry Cerium;
    public static MaterialRegistryEntry Chlorine;
    public static MaterialRegistryEntry Deuterium;
    public static MaterialRegistryEntry Hydrogen;
    public static MaterialRegistryEntry Helium3;
    public static MaterialRegistryEntry Krypton;
    public static MaterialRegistryEntry Lanthanum;
    public static MaterialRegistryEntry Lutetium;
    public static MaterialRegistryEntry Magnesium;
    public static MaterialRegistryEntry Potassium;
    public static MaterialRegistryEntry Xenon;

    public static MaterialRegistryEntry Antimony;
    public static MaterialRegistryEntry Gallium;
    public static MaterialRegistryEntry Indium;
    public static MaterialRegistryEntry Tantalum;
    public static MaterialRegistryEntry Zinc;

    private ElementMaterials() {}

    public static void register() {
        Actinium = REGISTRATE.material("actinium", builder -> builder
                .color(0xC3D1FF).secondaryColor(0x397090).iconSet(METALLIC)
                .element(GTElements.Ac));

        Antimony = REGISTRATE.material("antimony", builder -> builder
                .ingot()
                .liquid(new FluidBuilder().temperature(904))
                .color(0xeaeaff).secondaryColor(0x8181bd).iconSet(SHINY)
                .flags(MORTAR_GRINDABLE)
                .element(GTElements.Sb));

        Astatine = REGISTRATE.material("astatine", builder -> builder
                .color(0x65204f).secondaryColor(0x17212b)
                .element(GTElements.At));

        Barium = REGISTRATE.material("barium", builder -> builder
                .dust()
                .color(0xede192).secondaryColor(0xa7ad4d).iconSet(METALLIC)
                .element(GTElements.Ba));

        Berkelium = REGISTRATE.material("berkelium", builder -> builder
                .color(0x645A88).iconSet(RADIOACTIVE)
                .element(GTElements.Bk));

        Bismuth = REGISTRATE.material("bismuth", builder -> builder
                .ingot(1)
                .liquid(new FluidBuilder().temperature(545))
                .color(0x5fdddd).secondaryColor(0x517385).iconSet(METALLIC)
                .element(GTElements.Bi));

        Bohrium = REGISTRATE.material("bohrium", builder -> builder
                .color(0xde67ff).secondaryColor(0xDC57FF).iconSet(RADIOACTIVE)
                .element(GTElements.Bh));

        Boron = REGISTRATE.material("boron", builder -> builder
                .dust()
                .color(0xbffdbf).secondaryColor(0x6d7058)
                .element(GTElements.B));

        Caesium = REGISTRATE.material("caesium", builder -> builder
                .dust()
                .color(0xd1821c).secondaryColor(0x231f14).iconSet(SHINY)
                .element(GTElements.Cs));

        Calcium = REGISTRATE.material("calcium", builder -> builder
                .dust()
                .color(0xFFF5DE).secondaryColor(0xa4a4a4).iconSet(METALLIC)
                .element(GTElements.Ca));

        Californium = REGISTRATE.material("californium", builder -> builder
                .color(0xA85A12).iconSet(RADIOACTIVE)
                .element(GTElements.Cf));

        Copernicium = REGISTRATE.material("copernicium", builder -> builder
                .color(0x565c5d).secondaryColor(0xffd34b).iconSet(RADIOACTIVE)
                .element(GTElements.Cn)
        // .radioactiveHazard(1)
        );

        Curium = REGISTRATE.material("curium", builder -> builder
                .color(0x7B544E).iconSet(RADIOACTIVE)
                .element(GTElements.Cm)
        // .radioactiveHazard(1)
        );

        Dubnium = REGISTRATE.material("dubnium", builder -> builder
                .color(0xc7ddde).secondaryColor(0x00f3ff).iconSet(RADIOACTIVE)
                .element(GTElements.Db));

        Dysprosium = REGISTRATE.material("dysprosium", builder -> builder
                .color(0x6a664b).secondaryColor(0x423307)
                .iconSet(METALLIC)
                .element(GTElements.Dy));

        Einsteinium = REGISTRATE.material("einsteinium", builder -> builder
                .color(0xCE9F00).iconSet(RADIOACTIVE)
                .element(GTElements.Es));

        Erbium = REGISTRATE.material("erbium", builder -> builder
                .color(0xeccbdb).secondaryColor(0x5d625a)
                .iconSet(METALLIC)
                .element(GTElements.Er));

        Fermium = REGISTRATE.material("fermium", builder -> builder
                .color(0xc99fe7).secondaryColor(0x890085).iconSet(METALLIC)
                .element(GTElements.Fm)
        // .radioactiveHazard(1)
        );

        Flerovium = REGISTRATE.material("flerovium", builder -> builder
                .color(0x2a384e).secondaryColor(0xd2ff00)
                .iconSet(RADIOACTIVE)
                .element(GTElements.Fl));

        Francium = REGISTRATE.material("francium", builder -> builder
                .color(0xAAAAAA).secondaryColor(0x0000ff).iconSet(RADIOACTIVE)
                .element(GTElements.Fr));

        Gadolinium = REGISTRATE.material("gadolinium", builder -> builder
                .color(0x828a7a).secondaryColor(0x363420).iconSet(METALLIC)
                .element(GTElements.Gd));

        Gallium = REGISTRATE.material("gallium", builder -> builder
                .ingot()
                .liquid(new FluidBuilder().temperature(303))
                .color(0x7a84ca).secondaryColor(0x13132e).iconSet(SHINY)
                .appendFlags(STD_METAL, GENERATE_FOIL)
                .element(GTElements.Ga));

        Germanium = REGISTRATE.material("germanium", builder -> builder
                .color(0x4a4a4a).secondaryColor(0x2d2612).iconSet(SHINY)
                .element(GTElements.Ge));

        Hafnium = REGISTRATE.material("hafnium", builder -> builder
                .color(0x99999A).secondaryColor(0x2b4a3a).iconSet(SHINY)
                .element(GTElements.Hf));

        Hassium = REGISTRATE.material("hassium", builder -> builder
                .color(0x738786).secondaryColor(0x62ffd5)
                .iconSet(RADIOACTIVE)
                .element(GTElements.Hs));

        Holmium = REGISTRATE.material("holmium", builder -> builder
                .color(0xf6fc9c).secondaryColor(0xa3a3a3)
                .iconSet(METALLIC)
                .element(GTElements.Ho));

        Indium = REGISTRATE.material("indium", builder -> builder
                .ingot()
                .liquid(new FluidBuilder().temperature(430))
                .color(0x5c3588).secondaryColor(0x2b0b4a).iconSet(SHINY)
                .element(GTElements.In));

        Iodine = REGISTRATE.material("iodine", builder -> builder
                .dust()
                .color(0x3e4467).secondaryColor(0x021e40).iconSet(SHINY)
                .element(GTElements.I));

        Lawrencium = REGISTRATE.material("lawrencium", builder -> builder
                .color(0x5D7575)
                .iconSet(RADIOACTIVE)
                .element(GTElements.Lr));

        Livermorium = REGISTRATE.material("livermorium", builder -> builder
                .color(0x939393).secondaryColor(0xff5e5e).iconSet(RADIOACTIVE)
                .element(GTElements.Lv));

        Mendelevium = REGISTRATE.material("mendelevium", builder -> builder
                .color(0x1D4ACF).iconSet(RADIOACTIVE)
                .element(GTElements.Md));

        Meitnerium = REGISTRATE.material("meitnerium", builder -> builder
                .color(0x4f3c82).secondaryColor(0x6e90ff).iconSet(RADIOACTIVE)
                .element(GTElements.Mt));

        Moscovium = REGISTRATE.material("moscovium", builder -> builder
                .color(0x2a1b40).secondaryColor(0xbd91ff).iconSet(RADIOACTIVE)
                .element(GTElements.Mc));

        Neon = REGISTRATE.material("neon", builder -> builder
                .gas()
                .color(0xFAB4B4)
                .element(GTElements.Ne));

        Neptunium = REGISTRATE.material("neptunium", builder -> builder
                .color(0x284D7B).iconSet(RADIOACTIVE)
                .element(GTElements.Np)
        // .radioactiveHazard(1)
        );

        Nihonium = REGISTRATE.material("nihonium", builder -> builder
                .color(0x323957).secondaryColor(0xbfabff).iconSet(RADIOACTIVE)
                .element(GTElements.Nh));

        Nobelium = REGISTRATE.material("nobelium", builder -> builder
                .color(0x3e4758).secondaryColor(0x43deff)
                .iconSet(RADIOACTIVE)
                .element(GTElements.No));

        Oganesson = REGISTRATE.material("oganesson", builder -> builder
                .color(0x443936).secondaryColor(0xff1dbd).iconSet(RADIOACTIVE)
                .element(GTElements.Og));

        Phosphorus = REGISTRATE.material("phosphorus", builder -> builder
                .dust()
                .color(0x77332c).secondaryColor(0x220202)
                .element(GTElements.P));

        Polonium = REGISTRATE.material("polonium", builder -> builder
                .color(0x163b27).secondaryColor(0x00ff78)
                .iconSet(RADIOACTIVE)
                .element(GTElements.Po)
        // .radioactiveHazard(1)
        );

        Praseodymium = REGISTRATE.material("praseodymium", builder -> builder
                .color(0x718060).secondaryColor(0x3f3447).iconSet(METALLIC)
                .element(GTElements.Pr));

        Promethium = REGISTRATE.material("promethium", builder -> builder
                .color(0x814947).secondaryColor(0xd0ff71)
                .iconSet(RADIOACTIVE)
                .element(GTElements.Pm)
        // .radioactiveHazard(1)
        );

        Protactinium = REGISTRATE.material("protactinium", builder -> builder
                .color(0xA78B6D).iconSet(RADIOACTIVE)
                .element(GTElements.Pa)
        // .radioactiveHazard(1)
        );

        Radium = REGISTRATE.material("radium", builder -> builder
                .color(0x838361).secondaryColor(0x89ff21).iconSet(RADIOACTIVE)
                .element(GTElements.Ra)
        // .radioactiveHazard(1)
        );

        Rhenium = REGISTRATE.material("rhenium", builder -> builder
                .color(0xcbcfd7).secondaryColor(0x37393d).iconSet(SHINY)
                .element(GTElements.Re));

        Roentgenium = REGISTRATE.material("roentgenium", builder -> builder
                .color(0x388c48).secondaryColor(0x198a92).iconSet(RADIOACTIVE)
                .element(GTElements.Rg));

        Rubidium = REGISTRATE.material("rubidium", builder -> builder
                .color(0xde0f0f).secondaryColor(0x3a1f1f).iconSet(SHINY)
                .element(GTElements.Rb));

        Rutherfordium = REGISTRATE.material("rutherfordium", builder -> builder
                .color(0x6b6157).secondaryColor(0xFFF6A1).iconSet(RADIOACTIVE)
                .element(GTElements.Rf));

        Scandium = REGISTRATE.material("scandium", builder -> builder
                .color(0xb1b2ac).secondaryColor(0x1c3433)
                .iconSet(METALLIC)
                .element(GTElements.Sc));

        Seaborgium = REGISTRATE.material("seaborgium", builder -> builder
                .color(0x19C5FF).secondaryColor(0xff19b2).iconSet(RADIOACTIVE)
                .element(GTElements.Sg));

        Selenium = REGISTRATE.material("selenium", builder -> builder
                .color(0xffdf77).secondaryColor(0x055d28).iconSet(SHINY)
                .element(GTElements.Se));

        Sodium = REGISTRATE.material("sodium", builder -> builder
                .dust()
                .color(0x7c80ff).secondaryColor(0x2b30a3).iconSet(METALLIC)
                .element(GTElements.Na));

        Strontium = REGISTRATE.material("strontium", builder -> builder
                .color(0x7a7953).secondaryColor(0x4c0b06).iconSet(METALLIC)
                .element(GTElements.Sr));

        Tantalum = REGISTRATE.material("tantalum", builder -> builder
                .ingot()
                .liquid(new FluidBuilder().temperature(3290))
                .color(0xa8a7c6).secondaryColor(0x1f2b20).iconSet(METALLIC)
                .appendFlags(STD_METAL, GENERATE_FOIL, GENERATE_FINE_WIRE)
                .element(GTElements.Ta));

        Technetium = REGISTRATE.material("technetium", builder -> builder
                .color(0x7430e1).secondaryColor(0x7430e1).iconSet(RADIOACTIVE)
                .element(GTElements.Tc)
        // .radioactiveHazard(1)
        );

        Tellurium = REGISTRATE.material("tellurium", builder -> builder
                .color(0x8fea66).secondaryColor(0x00bfff)
                .iconSet(RADIOACTIVE)
                .element(GTElements.Te));

        Tennessine = REGISTRATE.material("tennessine", builder -> builder
                .color(0x785cc4).secondaryColor(0x7959d4).iconSet(RADIOACTIVE)
                .element(GTElements.Ts));

        Terbium = REGISTRATE.material("terbium", builder -> builder
                .color(0xcedab4).secondaryColor(0x263640)
                .iconSet(METALLIC)
                .element(GTElements.Tb));

        Thallium = REGISTRATE.material("thallium", builder -> builder
                .color(0x5d6b8e).secondaryColor(0x815b63).iconSet(SHINY)
                .element(GTElements.Tl)
        // .poison(PoisonProperty.PoisonType.CONTACT)
        );

        Thulium = REGISTRATE.material("thulium", builder -> builder
                .color(0x467681).secondaryColor(0x682c2c)
                .iconSet(METALLIC)
                .element(GTElements.Tm));

        Ytterbium = REGISTRATE.material("ytterbium", builder -> builder
                .color(0xA7A7A7).iconSet(METALLIC)
                .element(GTElements.Yb));

        Zinc = REGISTRATE.material("zinc", builder -> builder
                .ingot(1)
                .liquid(new FluidBuilder().temperature(693))
                .color(0xEBEBFA).secondaryColor(0x232c30).iconSet(METALLIC)
                .appendFlags(STD_METAL, MORTAR_GRINDABLE, GENERATE_FOIL, GENERATE_RING, GENERATE_FINE_WIRE)
                .element(GTElements.Zn));

        Zirconium = REGISTRATE.material("zirconium", builder -> builder
                .color(0xb99b7e).secondaryColor(0x271813).iconSet(METALLIC)
                .element(GTElements.Zr));

        Carbon = REGISTRATE.material("carbon", builder -> builder
                .dust()
                .liquid(new FluidBuilder().temperature(4600))
                .color(0x333030).secondaryColor(0x221c1c)
                .element(GTElements.C));

        Cerium = REGISTRATE.material("cerium", builder -> builder
                .dust()
                .liquid(new FluidBuilder().temperature(1068))
                .color(0x87917D).secondaryColor(0x5e6458).iconSet(METALLIC)
                .element(GTElements.Ce));

        Chlorine = REGISTRATE.material("chlorine", builder -> builder
                .gas(new FluidBuilder().state(FluidState.GAS).customStill())
                .element(GTElements.Cl)
        // TODO hazard
        );

        Deuterium = REGISTRATE.material("deuterium", builder -> builder
                .gas(new FluidBuilder().state(FluidState.GAS).customStill())
                .element(GTElements.D));

        Hydrogen = REGISTRATE.material("hydrogen", builder -> builder
                .gas()
                .color(0x0000B5)
                .element(GTElements.H));

        Helium3 = REGISTRATE.material("helium_3", builder -> builder
                .gas(new FluidBuilder()
                        .customStill()
                        .translation("gtceu.fluid.generic"))
                .element(GTElements.He3));

        Krypton = REGISTRATE.material("krypton", builder -> builder
                .gas(new FluidBuilder()
                        .customStill()
                        .translation("gtceu.fluid.generic"))
                .color(0x80FF80)
                .element(GTElements.Kr));

        Lanthanum = REGISTRATE.material("lanthanum", builder -> builder
                .dust()
                .liquid(new FluidBuilder().temperature(1193))
                .color(0xd17d50).secondaryColor(0x4a3560).iconSet(METALLIC)
                .element(GTElements.La));

        Lutetium = REGISTRATE.material("lutetium", builder -> builder
                .dust()
                .liquid(new FluidBuilder().temperature(1925))
                .color(0x00ccff).secondaryColor(0x4c687a).iconSet(METALLIC)
                .element(GTElements.Lu));

        Magnesium = REGISTRATE.material("magnesium", builder -> builder
                .dust()
                .liquid(new FluidBuilder().temperature(923))
                .color(0xd6e3ff).secondaryColor(0x594d19).iconSet(FINE)
                .element(GTElements.Mg));

        Potassium = REGISTRATE.material("potassium", builder -> builder
                .dust(1)
                .liquid(new FluidBuilder().temperature(337))
                .color(0xd2e1f2).secondaryColor(0x6189b8).iconSet(METALLIC)
                .element(GTElements.K));

        Xenon = REGISTRATE.material("xenon", builder -> builder
                .gas()
                .color(0x00FFFF)
                .element(GTElements.Xe));

        SimpleCompoundFluids.register();
    }
}
