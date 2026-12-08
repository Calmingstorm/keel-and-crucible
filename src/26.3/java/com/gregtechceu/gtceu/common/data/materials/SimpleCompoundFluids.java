package com.gregtechceu.gtceu.common.data.materials;

import com.gregtechceu.gtceu.api.fluids.FluidBuilder;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MaterialRegistryEntry;

import static com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags.DECOMPOSITION_BY_CENTRIFUGING;
import static com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags.DECOMPOSITION_BY_ELECTROLYZING;
import static com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags.DISABLE_DECOMPOSITION;
import static com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags.EXPLOSIVE;
import static com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags.FLAMMABLE;
import static com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialFlags.STICKY;
import static com.gregtechceu.gtceu.common.data.materials.ElementMaterials.Carbon;
import static com.gregtechceu.gtceu.common.data.materials.ElementMaterials.Chlorine;
import static com.gregtechceu.gtceu.common.data.materials.ElementMaterials.Hydrogen;
import static com.gregtechceu.gtceu.common.data.materials.ElementMaterials.Potassium;
import static com.gregtechceu.gtceu.common.data.materials.ElementMaterials.Sodium;
import static com.gregtechceu.gtceu.common.registry.GTRegistration.REGISTRATE;

/**
 * Fluid-only materials from main (35b1af9b5) with a single gas or liquid and active components.
 * Vanilla fluid aliases, fluid blocks, attributes, hazards, and materials needing additional forms are deferred.
 */
public final class SimpleCompoundFluids {

    public static MaterialRegistryEntry SodiumPotassium;
    public static MaterialRegistryEntry Methane;
    public static MaterialRegistryEntry Cumene;
    public static MaterialRegistryEntry Chloromethane;
    public static MaterialRegistryEntry Isoprene;
    public static MaterialRegistryEntry Propane;
    public static MaterialRegistryEntry Propene;
    public static MaterialRegistryEntry Ethane;
    public static MaterialRegistryEntry Butene;
    public static MaterialRegistryEntry Butane;
    public static MaterialRegistryEntry Styrene;
    public static MaterialRegistryEntry Butadiene;
    public static MaterialRegistryEntry Dichlorobenzene;
    public static MaterialRegistryEntry Ethylene;
    public static MaterialRegistryEntry Toluene;
    public static MaterialRegistryEntry Dimethylbenzene;
    public static MaterialRegistryEntry Octane;
    public static MaterialRegistryEntry Naphthalene;
    public static MaterialRegistryEntry Cyclohexane;
    public static MaterialRegistryEntry WoodGas;
    public static MaterialRegistryEntry WoodVinegar;
    public static MaterialRegistryEntry WoodTar;
    public static MaterialRegistryEntry CharcoalByproducts;
    public static MaterialRegistryEntry Biomass;
    public static MaterialRegistryEntry BioDiesel;
    public static MaterialRegistryEntry FermentedBiomass;
    public static MaterialRegistryEntry Creosote;
    public static MaterialRegistryEntry Diesel;
    public static MaterialRegistryEntry RocketFuel;
    public static MaterialRegistryEntry Glue;
    public static MaterialRegistryEntry Lubricant;
    public static MaterialRegistryEntry McGuffium239;
    public static MaterialRegistryEntry SeedOil;
    public static MaterialRegistryEntry DrillingFluid;
    public static MaterialRegistryEntry ConstructionFoam;
    public static MaterialRegistryEntry SulfuricHeavyFuel;
    public static MaterialRegistryEntry HeavyFuel;
    public static MaterialRegistryEntry LightlyHydroCrackedHeavyFuel;
    public static MaterialRegistryEntry SeverelyHydroCrackedHeavyFuel;
    public static MaterialRegistryEntry LightlySteamCrackedHeavyFuel;
    public static MaterialRegistryEntry SeverelySteamCrackedHeavyFuel;
    public static MaterialRegistryEntry SulfuricLightFuel;
    public static MaterialRegistryEntry LightFuel;
    public static MaterialRegistryEntry LightlyHydroCrackedLightFuel;
    public static MaterialRegistryEntry SeverelyHydroCrackedLightFuel;
    public static MaterialRegistryEntry LightlySteamCrackedLightFuel;
    public static MaterialRegistryEntry SeverelySteamCrackedLightFuel;
    public static MaterialRegistryEntry SulfuricNaphtha;
    public static MaterialRegistryEntry Naphtha;
    public static MaterialRegistryEntry LightlyHydroCrackedNaphtha;
    public static MaterialRegistryEntry SeverelyHydroCrackedNaphtha;
    public static MaterialRegistryEntry LightlySteamCrackedNaphtha;
    public static MaterialRegistryEntry SeverelySteamCrackedNaphtha;
    public static MaterialRegistryEntry SulfuricGas;
    public static MaterialRegistryEntry RefineryGas;
    public static MaterialRegistryEntry LightlyHydroCrackedGas;
    public static MaterialRegistryEntry SeverelyHydroCrackedGas;
    public static MaterialRegistryEntry LightlySteamCrackedGas;
    public static MaterialRegistryEntry SeverelySteamCrackedGas;
    public static MaterialRegistryEntry HydroCrackedEthane;
    public static MaterialRegistryEntry HydroCrackedEthylene;
    public static MaterialRegistryEntry HydroCrackedPropene;
    public static MaterialRegistryEntry HydroCrackedPropane;
    public static MaterialRegistryEntry HydroCrackedButane;
    public static MaterialRegistryEntry HydroCrackedButene;
    public static MaterialRegistryEntry HydroCrackedButadiene;
    public static MaterialRegistryEntry SteamCrackedEthane;
    public static MaterialRegistryEntry SteamCrackedEthylene;
    public static MaterialRegistryEntry SteamCrackedPropene;
    public static MaterialRegistryEntry SteamCrackedPropane;
    public static MaterialRegistryEntry SteamCrackedButane;
    public static MaterialRegistryEntry SteamCrackedButene;
    public static MaterialRegistryEntry SteamCrackedButadiene;
    public static MaterialRegistryEntry LPG;
    public static MaterialRegistryEntry RawGrowthMedium;
    public static MaterialRegistryEntry SterileGrowthMedium;
    public static MaterialRegistryEntry Oil;
    public static MaterialRegistryEntry HeavyOil;
    public static MaterialRegistryEntry Bacteria;
    public static MaterialRegistryEntry BacterialSludge;
    public static MaterialRegistryEntry EnrichedBacterialSludge;
    public static MaterialRegistryEntry Mutagen;
    public static MaterialRegistryEntry GelatinMixture;
    public static MaterialRegistryEntry RawGasoline;
    public static MaterialRegistryEntry Gasoline;
    public static MaterialRegistryEntry HighOctaneGasoline;
    public static MaterialRegistryEntry CoalGas;
    public static MaterialRegistryEntry CoalTar;
    public static MaterialRegistryEntry CetaneBoostedDiesel;
    public static MaterialRegistryEntry FishOil;
    public static MaterialRegistryEntry RubySlurry;
    public static MaterialRegistryEntry SapphireSlurry;
    public static MaterialRegistryEntry GreenSapphireSlurry;
    public static MaterialRegistryEntry DyeBlack;
    public static MaterialRegistryEntry DyeRed;
    public static MaterialRegistryEntry DyeGreen;
    public static MaterialRegistryEntry DyeBrown;
    public static MaterialRegistryEntry DyeBlue;
    public static MaterialRegistryEntry DyePurple;
    public static MaterialRegistryEntry DyeCyan;
    public static MaterialRegistryEntry DyeLightGray;
    public static MaterialRegistryEntry DyeGray;
    public static MaterialRegistryEntry DyePink;
    public static MaterialRegistryEntry DyeLime;
    public static MaterialRegistryEntry DyeYellow;
    public static MaterialRegistryEntry DyeLightBlue;
    public static MaterialRegistryEntry DyeMagenta;
    public static MaterialRegistryEntry DyeOrange;
    public static MaterialRegistryEntry DyeWhite;
    public static MaterialRegistryEntry ImpureEnrichedNaquadahSolution;
    public static MaterialRegistryEntry EnrichedNaquadahSolution;
    public static MaterialRegistryEntry EnrichedNaquadahWaste;
    public static MaterialRegistryEntry ImpureNaquadriaSolution;
    public static MaterialRegistryEntry NaquadriaSolution;
    public static MaterialRegistryEntry NaquadriaWaste;
    public static MaterialRegistryEntry UUMatter;
    public static MaterialRegistryEntry BauxiteSlurry;
    public static MaterialRegistryEntry CrackedBauxiteSlurry;
    public static MaterialRegistryEntry BauxiteSludge;
    public static MaterialRegistryEntry DecalcifiedBauxiteSludge;
    public static MaterialRegistryEntry RareEarthSludgeMixture;
    public static MaterialRegistryEntry Dichloroethane;

    private SimpleCompoundFluids() {}

    public static void register() {
        // FirstDegreeMaterials
        SodiumPotassium = REGISTRATE.material("sodium_potassium", builder -> builder
                .fluid()
                .color(0x64FCB4)
                .flags(DECOMPOSITION_BY_CENTRIFUGING)
                .components(Sodium, 1, Potassium, 1));

        // OrganicChemistryMaterials
        Methane = REGISTRATE.material("methane", builder -> builder
                .gas(new FluidBuilder()
                        .translation("gtceu.fluid.gas_generic"))
                .color(0xFF0078)
                .components(Carbon, 1, Hydrogen, 4));

        Cumene = REGISTRATE.material("cumene", builder -> builder
                .gas()
                .color(0x552200)
                .flags(DISABLE_DECOMPOSITION)
                .components(Carbon, 9, Hydrogen, 12));

        Chloromethane = REGISTRATE.material("chloromethane", builder -> builder
                .gas()
                .color(0xC82CA0)
                .flags(DISABLE_DECOMPOSITION)
                .components(Carbon, 1, Hydrogen, 3, Chlorine, 1));

        Isoprene = REGISTRATE.material("isoprene", builder -> builder
                .fluid()
                .color(0x141414)
                .components(Carbon, 5, Hydrogen, 8));

        Propane = REGISTRATE.material("propane", builder -> builder
                .gas()
                .color(0xFAE250)
                .flags(DISABLE_DECOMPOSITION)
                .components(Carbon, 3, Hydrogen, 8));

        Propene = REGISTRATE.material("propene", builder -> builder
                .gas()
                .color(0xFFDD55)
                .components(Carbon, 3, Hydrogen, 6));

        Ethane = REGISTRATE.material("ethane", builder -> builder
                .gas()
                .color(0xC8C8FF)
                .components(Carbon, 2, Hydrogen, 6));

        Butene = REGISTRATE.material("butene", builder -> builder
                .gas()
                .color(0xCF5005)
                .flags(DISABLE_DECOMPOSITION)
                .components(Carbon, 4, Hydrogen, 8));

        Butane = REGISTRATE.material("butane", builder -> builder
                .gas()
                .color(0xB6371E)
                .flags(DISABLE_DECOMPOSITION)
                .components(Carbon, 4, Hydrogen, 10));

        Styrene = REGISTRATE.material("styrene", builder -> builder
                .fluid()
                .color(0xD2C8BE)
                .flags(DISABLE_DECOMPOSITION)
                .components(Carbon, 8, Hydrogen, 8));

        Butadiene = REGISTRATE.material("butadiene", builder -> builder
                .gas()
                .color(0xB55A10)
                .flags(DISABLE_DECOMPOSITION)
                .components(Carbon, 4, Hydrogen, 6));

        Dichlorobenzene = REGISTRATE.material("dichlorobenzene", builder -> builder
                .fluid()
                .color(0x004455)
                .flags(DISABLE_DECOMPOSITION)
                .components(Carbon, 6, Hydrogen, 4, Chlorine, 2));

        Ethylene = REGISTRATE.material("ethylene", builder -> builder
                .gas()
                .color(0xE1E1E1)
                .flags(DISABLE_DECOMPOSITION)
                .components(Carbon, 2, Hydrogen, 4));

        Toluene = REGISTRATE.material("toluene", builder -> builder
                .liquid(new FluidBuilder().customStill())
                .flags(DISABLE_DECOMPOSITION)
                .components(Carbon, 7, Hydrogen, 8));

        Dimethylbenzene = REGISTRATE.material("dimethylbenzene", builder -> builder
                .fluid()
                .color(0x669C40)
                .flags(DISABLE_DECOMPOSITION)
                .components(Carbon, 8, Hydrogen, 10)
                .formula("C6H4(CH3)2", true));

        Octane = REGISTRATE.material("octane", builder -> builder
                .fluid()
                .flags(DISABLE_DECOMPOSITION)
                .color(0x8A0A09)
                .components(Carbon, 8, Hydrogen, 18));

        Naphthalene = REGISTRATE.material("naphthalene", builder -> builder
                .fluid()
                .flags(DISABLE_DECOMPOSITION)
                .color(0xF4F4D7)
                .components(Carbon, 10, Hydrogen, 8));

        Cyclohexane = REGISTRATE.material("cyclohexane", builder -> builder
                .fluid()
                .color(0xe8b113).secondaryColor(0x602a10)
                .components(Carbon, 6, Hydrogen, 12));

        // UnknownCompositionMaterials
        WoodGas = REGISTRATE.material("wood_gas", builder -> builder
                .gas()
                .color(0xDECD87).secondaryColor(0xdeb287));

        WoodVinegar = REGISTRATE.material("wood_vinegar", builder -> builder
                .fluid()
                .color(0xD45500).secondaryColor(0x905800));

        WoodTar = REGISTRATE.material("wood_tar", builder -> builder
                .fluid()
                .color(0x3a271a).secondaryColor(0x28170B)
                .flags(STICKY, FLAMMABLE));

        CharcoalByproducts = REGISTRATE.material("charcoal_byproducts", builder -> builder
                .fluid().color(0x784421));

        Biomass = REGISTRATE.material("biomass", builder -> builder
                .liquid(new FluidBuilder().customStill()).color(0x00FF00));

        BioDiesel = REGISTRATE.material("bio_diesel", builder -> builder
                .fluid().color(0xFF8000)
                .flags(FLAMMABLE, EXPLOSIVE));

        FermentedBiomass = REGISTRATE.material("fermented_biomass", builder -> builder
                .liquid(new FluidBuilder().temperature(300))
                .color(0x445500));

        Diesel = REGISTRATE.material("diesel", builder -> builder
                .liquid(new FluidBuilder().customStill()).flags(FLAMMABLE, EXPLOSIVE));

        RocketFuel = REGISTRATE.material("rocket_fuel", builder -> builder
                .fluid().flags(FLAMMABLE, EXPLOSIVE).color(0xBDB78C));

        Creosote = REGISTRATE.material("creosote", builder -> builder
                .liquid(new FluidBuilder().block().customStill().burnTime(6400)).color(0x804000)
                .flags(STICKY));

        Glue = REGISTRATE.material("glue", builder -> builder
                .liquid(new FluidBuilder().customStill()).flags(STICKY));

        Lubricant = REGISTRATE.material("lubricant", builder -> builder
                .liquid(new FluidBuilder().customStill()));

        McGuffium239 = REGISTRATE.material("mc_guffium_239", builder -> builder
                .liquid(new FluidBuilder().customStill()));

        SeedOil = REGISTRATE.material("seed_oil", builder -> builder
                .liquid(new FluidBuilder().customStill())
                .color(0xFFFFFF)
                .flags(STICKY, FLAMMABLE));

        DrillingFluid = REGISTRATE.material("drilling_fluid", builder -> builder
                .fluid().color(0xFFFFAA));

        ConstructionFoam = REGISTRATE.material("construction_foam", builder -> builder
                .fluid().color(0x808080));

        SulfuricHeavyFuel = REGISTRATE.material("sulfuric_heavy_fuel", builder -> builder
                .liquid(new FluidBuilder().customStill()).flags(FLAMMABLE));

        HeavyFuel = REGISTRATE.material("heavy_fuel", builder -> builder
                .liquid(new FluidBuilder().customStill()).flags(FLAMMABLE));

        LightlyHydroCrackedHeavyFuel = REGISTRATE.material("lightly_hydro_cracked_heavy_fuel", builder -> builder
                .liquid(new FluidBuilder()
                        .temperature(775)
                        .customStill())
                .color(0xFFFF00).flags(FLAMMABLE));

        SeverelyHydroCrackedHeavyFuel = REGISTRATE.material("severely_hydro_cracked_heavy_fuel", builder -> builder
                .liquid(new FluidBuilder()
                        .temperature(775)
                        .customStill())
                .color(0xFFFF00).flags(FLAMMABLE));

        LightlySteamCrackedHeavyFuel = REGISTRATE.material("lightly_steam_cracked_heavy_fuel", builder -> builder
                .liquid(new FluidBuilder()
                        .temperature(775)
                        .customStill())
                .flags(FLAMMABLE));

        SeverelySteamCrackedHeavyFuel = REGISTRATE.material("severely_steam_cracked_heavy_fuel", builder -> builder
                .liquid(new FluidBuilder()
                        .temperature(775)
                        .customStill())
                .flags(FLAMMABLE));

        SulfuricLightFuel = REGISTRATE.material("sulfuric_light_fuel", builder -> builder
                .liquid(new FluidBuilder()
                        .customStill())
                .flags(FLAMMABLE));

        LightFuel = REGISTRATE.material("light_fuel", builder -> builder
                .liquid(new FluidBuilder().customStill()).flags(FLAMMABLE));

        LightlyHydroCrackedLightFuel = REGISTRATE.material("lightly_hydro_cracked_light_fuel", builder -> builder
                .liquid(new FluidBuilder()
                        .temperature(775)
                        .customStill())
                .color(0xB7AF08).flags(FLAMMABLE));

        SeverelyHydroCrackedLightFuel = REGISTRATE.material("severely_hydro_cracked_light_fuel", builder -> builder
                .liquid(new FluidBuilder()
                        .temperature(775)
                        .customStill())
                .color(0xB7AF08).flags(FLAMMABLE));

        LightlySteamCrackedLightFuel = REGISTRATE.material("lightly_steam_cracked_light_fuel", builder -> builder
                .liquid(new FluidBuilder()
                        .temperature(775)
                        .customStill())
                .flags(FLAMMABLE));

        SeverelySteamCrackedLightFuel = REGISTRATE.material("severely_steam_cracked_light_fuel", builder -> builder
                .liquid(new FluidBuilder()
                        .temperature(775)
                        .customStill())
                .flags(FLAMMABLE));

        SulfuricNaphtha = REGISTRATE.material("sulfuric_naphtha", builder -> builder
                .liquid(new FluidBuilder().customStill()).flags(FLAMMABLE));

        Naphtha = REGISTRATE.material("naphtha", builder -> builder
                .liquid(new FluidBuilder().customStill()).flags(FLAMMABLE));

        LightlyHydroCrackedNaphtha = REGISTRATE.material("lightly_hydro_cracked_naphtha", builder -> builder
                .liquid(new FluidBuilder()
                        .temperature(775)
                        .customStill())
                .color(0xBFB608).flags(FLAMMABLE));

        SeverelyHydroCrackedNaphtha = REGISTRATE.material("severely_hydro_cracked_naphtha", builder -> builder
                .liquid(new FluidBuilder()
                        .temperature(775)
                        .customStill())
                .color(0xBFB608).flags(FLAMMABLE));

        LightlySteamCrackedNaphtha = REGISTRATE.material("lightly_steam_cracked_naphtha", builder -> builder
                .liquid(new FluidBuilder()
                        .temperature(775)
                        .customStill())
                .color(0xBFB608).flags(FLAMMABLE));

        SeverelySteamCrackedNaphtha = REGISTRATE.material("severely_steam_cracked_naphtha", builder -> builder
                .liquid(new FluidBuilder()
                        .temperature(775)
                        .customStill())
                .color(0xBFB608).flags(FLAMMABLE));

        SulfuricGas = REGISTRATE.material("sulfuric_gas", builder -> builder
                .gas(new FluidBuilder().customStill())
                .color(0xECDCCC));

        RefineryGas = REGISTRATE.material("refinery_gas", builder -> builder
                .gas(new FluidBuilder().customStill())
                .color(0xB4B4B4)
                .flags(FLAMMABLE));

        LightlyHydroCrackedGas = REGISTRATE.material("lightly_hydro_cracked_gas", builder -> builder
                .gas(new FluidBuilder().temperature(775))
                .color(0xA0A0A0)
                .flags(FLAMMABLE));

        SeverelyHydroCrackedGas = REGISTRATE.material("severely_hydro_cracked_gas", builder -> builder
                .gas(new FluidBuilder().temperature(775))
                .color(0xC8C8C8)
                .flags(FLAMMABLE));

        LightlySteamCrackedGas = REGISTRATE.material("lightly_steam_cracked_gas", builder -> builder
                .gas(new FluidBuilder().temperature(775))
                .color(0xE0E0E0)
                .flags(FLAMMABLE));

        SeverelySteamCrackedGas = REGISTRATE.material("severely_steam_cracked_gas", builder -> builder
                .gas(new FluidBuilder().temperature(775))
                .color(0xE0E0E0).flags(FLAMMABLE));

        HydroCrackedEthane = REGISTRATE.material("hydro_cracked_ethane", builder -> builder
                .gas(new FluidBuilder().temperature(775))
                .color(0x9696BC).flags(FLAMMABLE));

        HydroCrackedEthylene = REGISTRATE.material("hydro_cracked_ethylene", builder -> builder
                .gas(new FluidBuilder().temperature(775))
                .color(0xA3A3A0).flags(FLAMMABLE));

        HydroCrackedPropene = REGISTRATE.material("hydro_cracked_propene", builder -> builder
                .gas(new FluidBuilder().temperature(775))
                .color(0xBEA540).flags(FLAMMABLE));

        HydroCrackedPropane = REGISTRATE.material("hydro_cracked_propane", builder -> builder
                .gas(new FluidBuilder().temperature(775))
                .color(0xBEA540).flags(FLAMMABLE));

        HydroCrackedButane = REGISTRATE.material("hydro_cracked_butane", builder -> builder
                .gas(new FluidBuilder().temperature(775))
                .color(0x852C18).flags(FLAMMABLE));

        HydroCrackedButene = REGISTRATE.material("hydro_cracked_butene", builder -> builder
                .gas(new FluidBuilder().temperature(775))
                .color(0x993E05).flags(FLAMMABLE));

        HydroCrackedButadiene = REGISTRATE.material("hydro_cracked_butadiene", builder -> builder
                .gas(new FluidBuilder().temperature(775))
                .color(0xAD5203).flags(FLAMMABLE));

        SteamCrackedEthane = REGISTRATE.material("steam_cracked_ethane", builder -> builder
                .gas(new FluidBuilder().temperature(775))
                .color(0x9696BC).flags(FLAMMABLE));

        SteamCrackedEthylene = REGISTRATE.material("steam_cracked_ethylene", builder -> builder
                .gas(new FluidBuilder().temperature(775))
                .color(0xA3A3A0).flags(FLAMMABLE));

        SteamCrackedPropene = REGISTRATE.material("steam_cracked_propene", builder -> builder
                .gas(new FluidBuilder().temperature(775))
                .color(0xBEA540).flags(FLAMMABLE));

        SteamCrackedPropane = REGISTRATE.material("steam_cracked_propane", builder -> builder
                .gas(new FluidBuilder().temperature(775))
                .color(0xBEA540).flags(FLAMMABLE));

        SteamCrackedButane = REGISTRATE.material("steam_cracked_butane", builder -> builder
                .gas(new FluidBuilder().temperature(775))
                .color(0x852C18).flags(FLAMMABLE));

        SteamCrackedButene = REGISTRATE.material("steam_cracked_butene", builder -> builder
                .gas(new FluidBuilder().temperature(775))
                .color(0x993E05).flags(FLAMMABLE));

        SteamCrackedButadiene = REGISTRATE.material("steam_cracked_butadiene", builder -> builder
                .gas(new FluidBuilder().temperature(775))
                .color(0xAD5203).flags(FLAMMABLE));

        LPG = REGISTRATE.material("lpg", builder -> builder
                .liquid(new FluidBuilder().customStill())
                .color(0xFCFCAC).flags(FLAMMABLE, EXPLOSIVE));

        RawGrowthMedium = REGISTRATE.material("raw_growth_medium", builder -> builder
                .fluid().color(0xA47351));

        SterileGrowthMedium = REGISTRATE.material("sterilized_growth_medium", builder -> builder
                .fluid().color(0xAC876E));

        // On main customStill() also disables tint; opt in explicitly on 26.3.
        Oil = REGISTRATE.material("oil", builder -> builder
                .liquid(new FluidBuilder().block().customStill().disableColor())
                .color(0x0A0A0A)
                .flags(STICKY, FLAMMABLE));

        HeavyOil = REGISTRATE.material("heavy_oil", builder -> builder
                .liquid(new FluidBuilder().block().customStill().disableColor())
                .color(0x0A0A0A)
                .flags(STICKY, FLAMMABLE));

        Bacteria = REGISTRATE.material("bacteria", builder -> builder
                .fluid().color(0x808000));

        BacterialSludge = REGISTRATE.material("bacterial_sludge", builder -> builder
                .fluid().color(0x355E3B));

        EnrichedBacterialSludge = REGISTRATE.material("enriched_bacterial_sludge", builder -> builder
                .fluid().color(0x7FFF00));

        Mutagen = REGISTRATE.material("mutagen", builder -> builder
                .fluid().color(0x00FF7F));

        GelatinMixture = REGISTRATE.material("gelatin_mixture", builder -> builder
                .fluid().color(0x588BAE));

        RawGasoline = REGISTRATE.material("raw_gasoline", builder -> builder
                .fluid().color(0xFF6400).flags(FLAMMABLE));

        Gasoline = REGISTRATE.material("gasoline", builder -> builder
                .fluid().color(0xFAA500).flags(FLAMMABLE, EXPLOSIVE));

        HighOctaneGasoline = REGISTRATE.material("high_octane_gasoline", builder -> builder
                .fluid().color(0xFFA500).flags(FLAMMABLE, EXPLOSIVE));

        CoalGas = REGISTRATE.material("coal_gas", builder -> builder
                .gas().color(0x333333));

        CoalTar = REGISTRATE.material("coal_tar", builder -> builder
                .fluid().color(0x1A1A1A).flags(STICKY, FLAMMABLE));

        CetaneBoostedDiesel = REGISTRATE.material("cetane_boosted_diesel", builder -> builder
                .liquid(new FluidBuilder().customStill())
                .color(0xC8FF00)
                .flags(FLAMMABLE, EXPLOSIVE));

        FishOil = REGISTRATE.material("fish_oil", builder -> builder
                .fluid()
                .color(0xDCC15D)
                .flags(STICKY, FLAMMABLE));

        RubySlurry = REGISTRATE.material("ruby_slurry", builder -> builder
                .fluid().color(0xff6464));

        SapphireSlurry = REGISTRATE.material("sapphire_slurry", builder -> builder
                .fluid().color(0x6464c8));

        GreenSapphireSlurry = REGISTRATE.material("green_sapphire_slurry", builder -> builder
                .fluid().color(0x64c882));

        DyeBlack = REGISTRATE.material("black_dye", builder -> builder
                .fluid().color(0x202020));

        DyeRed = REGISTRATE.material("red_dye", builder -> builder
                .fluid().color(0xFF0000));

        DyeGreen = REGISTRATE.material("green_dye", builder -> builder
                .fluid().color(0x00FF00));

        DyeBrown = REGISTRATE.material("brown_dye", builder -> builder
                .fluid().color(0x604000));

        DyeBlue = REGISTRATE.material("blue_dye", builder -> builder
                .fluid().color(0x0020FF));

        DyePurple = REGISTRATE.material("purple_dye", builder -> builder
                .fluid().color(0x800080));

        DyeCyan = REGISTRATE.material("cyan_dye", builder -> builder
                .fluid().color(0x00FFFF));

        DyeLightGray = REGISTRATE.material("light_gray_dye", builder -> builder
                .fluid().color(0xC0C0C0));

        DyeGray = REGISTRATE.material("gray_dye", builder -> builder
                .fluid().color(0x808080));

        DyePink = REGISTRATE.material("pink_dye", builder -> builder
                .fluid().color(0xFFC0C0));

        DyeLime = REGISTRATE.material("lime_dye", builder -> builder
                .fluid().color(0x80FF80));

        DyeYellow = REGISTRATE.material("yellow_dye", builder -> builder
                .fluid().color(0xFFFF00));

        DyeLightBlue = REGISTRATE.material("light_blue_dye", builder -> builder
                .fluid().color(0x6080FF));

        DyeMagenta = REGISTRATE.material("magenta_dye", builder -> builder
                .fluid().color(0xFF00FF));

        DyeOrange = REGISTRATE.material("orange_dye", builder -> builder
                .fluid().color(0xFF8000));

        DyeWhite = REGISTRATE.material("white_dye", builder -> builder
                .fluid().color(0xFFFFFF));

        ImpureEnrichedNaquadahSolution = REGISTRATE.material("impure_enriched_naquadah_solution", builder -> builder
                .fluid().color(0x388438));

        EnrichedNaquadahSolution = REGISTRATE.material("enriched_naquadah_solution", builder -> builder
                .fluid().color(0x3AAD3A));

        EnrichedNaquadahWaste = REGISTRATE.material("enriched_naquadah_waste", builder -> builder
                .fluid().color(0x355B35));

        ImpureNaquadriaSolution = REGISTRATE.material("impure_naquadria_solution", builder -> builder
                .fluid().color(0x518451));

        NaquadriaSolution = REGISTRATE.material("naquadria_solution", builder -> builder
                .fluid().color(0x61AD61));

        NaquadriaWaste = REGISTRATE.material("naquadria_waste", builder -> builder
                .fluid().color(0x425B42));

        UUMatter = REGISTRATE.material("uu_matter", builder -> builder
                .liquid(new FluidBuilder()
                        .temperature(300)
                        .customStill()));

        BauxiteSlurry = REGISTRATE.material("bauxite_slurry", builder -> builder
                .fluid()
                .color(0x051650));

        CrackedBauxiteSlurry = REGISTRATE.material("cracked_bauxite_slurry", builder -> builder
                .liquid(775)
                .color(0x052C50));

        BauxiteSludge = REGISTRATE.material("bauxite_sludge", builder -> builder
                .fluid()
                .color(0x563D2D));

        DecalcifiedBauxiteSludge = REGISTRATE.material("decalcified_bauxite_sludge", builder -> builder
                .fluid()
                .color(0x6F2DA8));

        RareEarthSludgeMixture = REGISTRATE.material("rare_earth_sludge_mixture", builder -> builder
                .liquid()
                .color(0xF0C267));

        // SecondDegreeMaterials
        Dichloroethane = REGISTRATE.material("dichloroethane", builder -> builder
                .liquid()
                .color(0xafc979)
                .flags(DECOMPOSITION_BY_ELECTROLYZING)
                .components(Carbon, 2, Hydrogen, 4, Chlorine, 2));
    }
}
