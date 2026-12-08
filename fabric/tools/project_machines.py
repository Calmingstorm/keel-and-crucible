#!/usr/bin/env python3
"""Project checked native machine declaration chains with real Fabric runtimes."""

import argparse
import json
import re
from pathlib import Path
from textwrap import dedent, indent

from project import REPO, Reject, git, output_path, publish, read_regular, sha


PIN = 'dc28a7bb98f16006480152065bc9d9063272e263'
JAVA = 'src/main/java/com/gregtechceu/gtceu/'
SOURCE = JAVA + 'common/data/GTMachines.java'
UTILS = JAVA + 'common/data/machines/GTMachineUtils.java'
IDS = ('lp_steam_compressor', 'lv_compressor')


def match(text, pattern):
    hits = re.findall(pattern, text, re.S | re.M)
    if len(hits) != 1:
        raise Reject(f'Expected one native machine fragment: {pattern}')
    return hits[0]


def replace(text, before, after):
    if text.count(before) != 1:
        raise Reject(f'Expected one native machine adaptation: {before}')
    return text.replace(before, after, 1)


def derive(repo):
    inputs = {}

    def native(path):
        raw = git(repo, 'cat-file', 'blob', f'{PIN}:{path}')
        if (git(repo, 'ls-tree', 'HEAD', '--', path) != git(repo, 'ls-tree', PIN, '--', path)
                or git(repo, 'diff', '--cached', PIN, '--', path)
                or read_regular(repo, Path(path)) != raw):
            raise Reject(f'Native machine input drift: {path}')
        inputs[path] = sha(raw)
        return raw

    machines = native(SOURCE).decode()
    utils = native(UTILS).decode()
    # These are the contracts being adapted, not admitted Java sources.
    for contract in ('api/registry/registrate/builder/MachineBuilder.java', 'api/registry/GTRegistries.java',
                     'api/machine/MachineDefinition.java', 'api/machine/steam/SimpleSteamMachine.java',
                     'api/machine/steam/SteamWorkableMachine.java', 'api/machine/SimpleTieredMachine.java',
                     'api/block/MetaMachineBlock.java', 'common/data/GTRecipeModifiers.java',
                     'common/data/models/GTMachineModels.java'):
        native(JAVA + contract)

    fields = []
    for field in sorted(('STEAM_COMPRESSOR', 'COMPRESSOR'), key=lambda f: machines.index(f' {f} =')):
        body = match(machines, rf'^    public static final [^;\n]+ {field} =\s*([^;]+);')
        fields.append(f'    public static final Entry<MachineDefinition, MachineDefinition> {field} = {body};')

    # Retain the native fluent chains. Adapt only unavailable holder/model/UI/modifier endpoints.
    steam = match(utils, r'\(pressure, builder\) -> builder\n((?:[ \t]+\.[^\n]+\n)*[ \t]+\.register\(\))\);')
    steam = dedent(steam)
    for before, after in (
            ('SimpleSteamMachine::recipeModifier', 'SteamCompressorBlockEntity::recipeModifier'),
            ('GTGuiTheme.STEEL.getId()', 'STEEL_THEME'), ('GTGuiTheme.BRONZE.getId()', 'BRONZE_THEME'),
            ('GTSingleblockMachinePanels.GENERAL_MACHINE', 'PanelKind.GENERAL_MACHINE'),
            ('modelProperty(GTMachineModelProperties.VENT_DIRECTION, RelativeDirection.BACK)',
             'ventDirection(VentSide.BACK)'), ('GTCEu.id(', 'registrate.makeResourceLocation(')):
        steam = replace(steam, before, after)
    steam_name = match(utils, r'return registerSteamMachines\(registrate, ("steam_" \+ name), SimpleSteamMachine::new,')
    steam_setup = match(utils, r'lowTier = builder.apply\(false,\s+registrate.machine\((.*?)\)\);')
    steam_setup = replace(steam_setup, 'holder -> factory.buildMachine(holder, false)', 'CompressorRuntimes.LOW_PRESSURE')
    steam_setup = replace(steam_setup, 'FormattingUtil.toEnglishName(', 'toEnglishName(')
    steam_setup = 'registrate.machine(' + steam_setup + ')'
    steam_setup = replace(steam_setup, '.formatted(name)', '.formatted(steamName)')
    steam_setup = replace(steam_setup, 'toEnglishName(name)', 'toEnglishName(steamName)')

    electric = match(utils, r'(?<=\n) {24}builder\n(.*?\.ui\(panelFactory\));\n\n {24}return builder.register\(\);')
    electric = dedent(electric)
    electric = replace(electric, 'tankScalingFunction.applyAsInt(tier)', 'defaultTankSize(tier)')
    electric = replace(electric, '.ui(panelFactory)', '.ui(PanelKind.GENERAL_MACHINE)')
    tier_name = match(utils, r'\.machine\((GTValues.VNL\[tier\] \+ "_" \+ name),\s+info -> factory.buildMachine')
    oc = match(utils, r'} else \{\s*builder.recipeModifier\((GTRecipeModifiers\.OC_NON_PERFECT)\);')
    oc = replace(oc, 'GTRecipeModifiers.OC_NON_PERFECT', 'ElectricCompressorBlockEntity::nonPerfectOverclock')

    themes = native(JAVA + 'common/mui/GTGuiTheme.java').decode()
    bronze, steel = (match(themes, rf'{name} = templateBuilder\(("gtceu:[a-z]+")\)') for name in ('BRONZE', 'STEEL'))
    tank = match(utils, r'defaultTankSizeFunction = tier -> (.*?\*\s+FluidType.BUCKET_VOLUME);')
    tank = replace(tank, 'FluidType.BUCKET_VOLUME', '1000')  # mB, not Fabric Transfer droplets

    text = f'''// Projected from {SOURCE} and {UTILS}; LGPL-3.0, see LICENSE.
package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.MachineDefinition.PanelKind;
import com.gregtechceu.gtceu.api.machine.MachineDefinition.VentSide;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.common.blockentity.ElectricCompressorBlockEntity;
import com.gregtechceu.gtceu.common.blockentity.SteamCompressorBlockEntity;
import com.gregtechceu.gtceu.fabric.registry.CompressorRuntimes;
import com.gregtechceu.gtceu.fabric.registry.FabricMachineRegistrate;
import com.gregtechceu.gtceu.fabric.registry.FabricRecipeRegistries;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations.Entry;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.crafting.RecipeType;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static com.gregtechceu.gtceu.api.GTValues.*;

public final class GTMachines {{

    private static final FabricMachineRegistrate REGISTRATE = FabricRegistryBootstrap.MACHINE_REGISTRATE;
    private static final String BRONZE_THEME = {bronze};
    private static final String STEEL_THEME = {steel};

{chr(10).join(fields)}

    private GTMachines() {{}}

    // Admit only the low-pressure arm of the native pair. Do not build an unsupported HP entry.
    private static Entry<MachineDefinition, MachineDefinition> registerSimpleSteamMachines(
            FabricMachineRegistrate registrate, String name, Entry<RecipeType<?>, GTRecipeType> recipeType) {{
        final boolean pressure = false;
        String steamName = {steam_name};
        var builder = {steam_setup};
        return builder
{indent(steam, '                ')};
    }}

    // Admit only LV. Other tiers require their own proven runtime semantics (including actual overclocking).
    private record SimpleMachineBuilder(FabricMachineRegistrate registrate, String name,
                                        Entry<RecipeType<?>, GTRecipeType> recipeType) {{

        Entry<MachineDefinition, MachineDefinition> register() {{
            final int tier = LV;
            var builder = registrate.machine({tier_name}, CompressorRuntimes.LV).tier(tier);
            builder.recipeModifier({oc});
            builder
{indent(electric, '                    ')};
            return builder.register();
        }}
    }}

    private static int defaultTankSize(int tier) {{
        return {tank};
    }}

    private static String toEnglishName(String name) {{
        return Arrays.stream(name.toLowerCase(Locale.ROOT).split("_"))
                .map(word -> word.isEmpty() ? word : Character.toUpperCase(word.charAt(0)) + word.substring(1))
                .collect(Collectors.joining(" "));
    }}

    private static List<Supplier<Component>> workableTiered(int tier, long voltage, long capacity,
            Entry<RecipeType<?>, GTRecipeType> type, long tankCapacity, boolean input) {{
        var tooltips = new ArrayList<Supplier<Component>>();
        tooltips.add(() -> Component.translatable(input ? "gtceu.universal.tooltip.voltage_in" :
                "gtceu.universal.tooltip.voltage_out", formatNumbers(voltage), VNF[tier]));
        tooltips.add(() -> Component.translatable("gtceu.universal.tooltip.energy_storage_capacity", formatNumbers(capacity)));
        tooltips.add(() -> {{
            // Fabric has no fluid recipe capability in this slice; don't invent one just for a tooltip.
            var fluid = FabricRecipeRegistries.RECIPE_CAPABILITIES.get(REGISTRATE.makeResourceLocation("fluid"));
            if (fluid == null || (type.get().getMaxInputs(fluid) == 0 && type.get().getMaxOutputs(fluid) == 0)) return null;
            return Component.translatable("gtceu.universal.tooltip.fluid_storage_capacity", formatNumbers(tankCapacity));
        }});
        return tooltips;
    }}

    private static String formatNumbers(long value) {{ return NumberFormat.getInstance(Locale.ROOT).format(value); }}

    public static void init() {{}}
}}
'''
    rotation = 'api/data/RotationState.java'
    outputs = {'java/com/gregtechceu/gtceu/common/data/GTMachines.java': text.encode(),
               'java/com/gregtechceu/gtceu/' + rotation: native(JAVA + rotation)}
    for entry_id in IDS:
        for asset in (f'blockstates/{entry_id}.json', f'models/block/machine/{entry_id}.json',
                      f'models/item/{entry_id}.json'):
            path = 'assets/gtceu/' + asset
            outputs['resources/' + path] = native('src/generated/resources/' + path)
    outputs['ledger.json'] = (json.dumps({'native': PIN, 'inputs': inputs, 'admitted': IDS,
        'outputs': {name: sha(raw) for name, raw in outputs.items()}}, indent=2, sort_keys=True) + '\n').encode()
    return outputs


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', required=True, type=Path)
    args = parser.parse_args()
    try:
        print(f'Machine projection: {publish(output_path(args.out), derive(REPO))} {len(IDS)} native definitions')
    except (Reject, ValueError, OSError) as exc:
        parser.exit(2, f'Machine projection failed: {exc}\n')
