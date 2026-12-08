#!/usr/bin/env python3
"""Project pinned native material declarations and the assets they reference."""

import argparse
import json
import re
from pathlib import Path

from project import REPO, Reject, check_pin, git, json_unique, output_path, publish, read_regular, sha, tree

PIN = 'd57b438ce119d802f69c3af4895a7d3d0fb80885'
PACKAGE = 'com/gregtechceu/gtceu'
JAVA = 'src/main/java/' + PACKAGE + '/'
ASSETS = 'assets/gtceu/'
RESOURCES = 'src/main/resources/'
GENERATED = 'src/generated/resources/'

# Selection only. The pin supplies definition bodies and order.
MATERIALS = {
    'ElementMaterials': set('barium boron caesium calcium iodine phosphorus sodium'.split()),
    'FirstDegreeMaterials': set('platinum_group_sludge metal_mixture calcium_phosphide ilmenite_slag'.split()),
    'OrganicChemistryMaterials': set(),
    'UnknownCompositionMaterials': set('rare_earth collagen gelatin agar meat bauxite_slag '
                                       'light_rare_earth_sludge heavy_rare_earth_sludge'.split()),
    'SecondDegreeMaterials': set(),
    'HigherDegreeMaterials': set(),
    'GCYMMaterials': set(),
}
PREFIXES = {'small_dust', 'tiny_dust', 'dust'}
FLUID_FIRST, FLUID_LAST = 'wood_gas', 'coal_tar'
FLUID_FAMILY = 'UnknownCompositionMaterials'
# The compressor needs the native primary steam gas. The chemistry graph (H/O and
# oxygen's secondary phases) is not part of this slice. Guard the omitted native
# composition instead of introducing placeholder materials or secondary fluids.
STEAM_BODY = '''
                .gas(new FluidBuilder()
                        .state(FluidState.GAS)
                        .temperature(373)
                        .customStill())
                .flags(DISABLE_DECOMPOSITION)
                .components(Hydrogen, 2, Oxygen, 1)'''
FLUID_DECLARATION = re.compile(
    r'\s*\.(?:(?P<default>fluid|gas)\(\)|(?P<phase>liquid|gas)\(new FluidBuilder\(\)'
    r'(?P<options>(?:\s*\.(?:block\(\)|customStill\(\)|temperature\([1-9]\d*\)|burnTime\([1-9]\d*\)|'
    r'attribute\(FluidAttributes\.ACID\)))*)\))'
    r'(?P<material>(?:\s*\.(?:(?:color|secondaryColor)\(0x[0-9a-fA-F]{6}\)|'
    r'flags\((?:STICKY|FLAMMABLE|EXPLOSIVE)(?:, (?:STICKY|FLAMMABLE|EXPLOSIVE))*\)))*)')
DECLARATION = re.compile(r'^        (\w+) = REGISTRATE\.material\("([a-z_0-9]+)", builder -> builder(.*?)\);', re.M | re.S)
PREFIX = re.compile(r'public static final TagPrefixEntry (\w+) = REGISTRATE\.tagPrefix\("([a-z_]+)"\)(.*?)\.register\(\);', re.S)
METHOD = re.compile(r'\.([a-z][A-Za-z]*)\(')


def fluid_interval(source):
    # Independently collect registration names so an unparsed entry cannot be skipped.
    names = re.findall(r'REGISTRATE\.material\("([a-z_0-9]+)"', source)
    if names.count(FLUID_FIRST) != 1 or names.count(FLUID_LAST) != 1:
        raise Reject('Native fluid interval endpoints missing or duplicated')
    start, stop = names.index(FLUID_FIRST), names.index(FLUID_LAST)
    if start > stop or len(names[start:stop + 1]) != len(set(names[start:stop + 1])):
        raise Reject('Invalid native fluid interval')
    return names[start:stop + 1]


def fluid_spec(name, body):
    match = FLUID_DECLARATION.fullmatch(body)
    if match is None:
        raise Reject(f'Unsupported primary fluid declaration: {name}')
    options = match['options'] or ''
    for calls in (METHOD.findall(options), METHOD.findall(match['material'])):
        if len(calls) != len(set(calls)):
            raise Reject(f'Repeated fluid builder call: {name}')
    gas = (match['phase'] or match['default']) == 'gas'
    custom = '.customStill()' in options
    sprite = (f'block/fluids/fluid.{name}' if custom else
              'block/material_sets/dull/gas' if gas else 'block/material_sets/fluid/liquid')
    return {'id': f'gtceu:{name}', 'phase': 'gas' if gas else 'liquid',
            'block': '.block()' in options, 'custom_still': custom, 'sprite': 'gtceu:' + sprite}

HEADER = '''// Projected from pinned K&C definitions; LGPL-3.0, see LICENSE.
package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations.Entry;
import java.util.function.UnaryOperator;
import static com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap.*;
'''


def derive(repo):
    check_pin(repo, PIN)
    inputs, outputs = {}, {}

    def native(path):
        if path in inputs:
            return inputs[path]
        raw = git(repo, 'cat-file', 'blob', f'{PIN}:{path}')
        if (tree(repo, 'HEAD', (path,)) != tree(repo, PIN, (path,))
                or git(repo, 'diff', '--cached', PIN, '--', path)
                or read_regular(repo, Path(path)) != raw):
            raise Reject(f'Native material input drift: {path}')
        inputs[path] = raw
        return raw

    def source(path):
        return native(JAVA + path).decode()

    def write(path, data):
        if isinstance(data, str):
            data = data.encode()
        if path in outputs and outputs[path] != data:
            raise Reject(f'Conflicting material output: {path}')
        outputs[path] = data

    def resource(path, data):
        write('resources/' + path, data)

    def copy_resource(path, root=RESOURCES):
        raw = native(root + path)
        resource(path, raw)
        return raw

    registrations = source('common/data/GTMaterials.java')
    families = re.findall(r'^        (\w+Materials)\.register\(\);$', registrations, re.M)
    if families != list(MATERIALS):
        raise Reject(f'Native material family order differs: {families}')
    # Guard the native implementation contracts the loader-owned port adapts.
    for name in ('api/data/chemical/material/Material.java', 'api/data/chemical/material/MaterialBuilder.java',
                 'api/data/chemical/material/properties/DustProperty.java', 'api/data/chemical/material/registry/MaterialRegistry.java',
                 'api/data/chemical/material/stack/MaterialStack.java', 'api/data/chemical/material/stack/MaterialEntry.java',
                 'api/data/chemical/material/ItemMaterialData.java', 'api/data/chemical/material/info/MaterialFlags.java',
                 'api/data/tag/TagType.java', 'api/item/TagPrefixItem.java', 'api/registry/GTRegistries.java',
                 'api/registry/registrate/builder/TagPrefixBuilder.java', 'client/model/runtimegen/TagPrefixItemModelGenerator.java',
                 'common/CommonProxy.java', 'common/data/GTItems.java', 'common/data/GTMaterialItems.java',
                 'core/MixinHelpers.java', 'data/tags/TagPrefixTagLoader.java',
                 'api/fluids/FluidBuilder.java', 'api/fluids/FluidConstants.java', 'api/fluids/FluidState.java',
                 'api/fluids/GTFluid.java', 'api/fluids/GTFluidType.java', 'api/fluids/store/FluidStorageKeys.java',
                 'api/fluids/store/FluidStorageImpl.java', 'api/data/chemical/material/properties/FluidProperty.java',
                 'api/fluids/attribute/FluidAttribute.java', 'api/fluids/attribute/FluidAttributes.java',
                 'api/data/chemical/material/info/MaterialIconSet.java', 'client/TooltipsHandler.java',
                 'common/block/MaterialFluidBlock.java', 'common/item/GTBucketItem.java', 'common/data/GTFluids.java',
                 'common/data/models/GTModels.java', 'data/tags/BlockTagLoader.java', 'utils/GTUtil.java'):
        source(name)

    material_ids, fluid_specs, declarations, previous = [], {}, [], set()
    interval = fluid_interval(source(f'common/data/materials/{FLUID_FAMILY}.java'))
    modifications = registrations[registrations.index('void modifyMaterials'):
                                  registrations.index('public static MaterialRegistryEntry Aluminium;')]
    for family in families:
        selected_fluids = set(interval) if family == FLUID_FAMILY else set()
        if family == 'FirstDegreeMaterials':
            selected_fluids.add('steam')
        selected = MATERIALS[family] | selected_fluids
        seen = set()
        for field, name, body in DECLARATION.findall(source(f'common/data/materials/{family}.java')):
            if name not in selected:
                continue
            methods = METHOD.findall(body)
            if name in seen or field in previous:
                raise Reject(f'Duplicate material declaration: {field}, {name}')
            if name in selected_fluids:
                if name == 'steam':
                    if body != STEAM_BODY:
                        raise Reject('Native steam declaration changed')
                    fluid_body = '.gas(new FluidBuilder().temperature(373).customStill())'
                    body = fluid_body + '.flags(DISABLE_DECOMPOSITION)'
                    methods = METHOD.findall(body)
                else:
                    fluid_body = body
                fluid_specs[name] = fluid_spec(name, fluid_body)
            elif (methods.count('dust') != 1
                  or set(methods) - {'dust', 'color', 'secondaryColor', 'iconSet', 'element', 'components', 'flags'}):
                raise Reject(f'Unsupported declaration: {name}: {methods}')
            if re.search(r'\b' + field + r'\b', modifications):
                raise Reject(f'{name} has a native post-material edit or ignored prefix')
            if 'components' in methods:
                composition = re.search(r'\.components\((\w+), (\d+), (\w+), (\d+)\)', body)
                if composition is None or not {composition[1], composition[3]} <= previous:
                    raise Reject(f'{name} has unbound or unsupported composition')
            if name not in selected_fluids and 'flags' in methods and not re.search(r'\.flags\(DISABLE_DECOMPOSITION\)', body):
                raise Reject(f'{name} has unsupported flags')
            seen.add(name)
            previous.add(field)
            material_ids.append(name)
            declarations.append(f'    public static final Entry<Material, Material> {field} = material("{name}", builder -> builder{body});')
        if seen != selected:
            raise Reject(f'Missing native {family} declarations: {selected - seen}')

    if list(fluid_specs) != ['steam', *interval]:
        raise Reject('Fluid interval is not contiguous in native registration order')

    write(f'java/{PACKAGE}/common/data/GTMaterials.java', HEADER + '''import com.gregtechceu.gtceu.api.data.chemical.material.MaterialBuilder;
import com.gregtechceu.gtceu.api.fluids.FluidBuilder;
import com.gregtechceu.gtceu.api.fluids.attribute.FluidAttributes;
import static com.gregtechceu.gtceu.api.data.chemical.material.Material.Flag.*;
import static com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet.*;

public final class GTMaterials {
    private GTMaterials() {}

''' + '\n\n'.join(declarations) + '''

    public static void init() {}

    private static Entry<Material, Material> material(String path, UnaryOperator<MaterialBuilder> definition) {
        return REGISTRATIONS.defer(MATERIALS, path, () -> definition.apply(new MaterialBuilder(id(path))).createMaterial());
    }
}
''')

    amount = re.search(r'public static final long M = (\d+);', source('api/GTValues.java'))
    if amount is None:
        raise Reject('Native GTValues.M not found')
    declarations, prefix_specs, expected_lang = [], {}, {}
    icon_types = source('api/data/chemical/material/info/MaterialIconType.java')
    for field, name, body in PREFIX.findall(source('api/data/tag/TagPrefix.java')):
        if name not in PREFIXES:
            continue
        defaults, icon, pattern, lang = (re.search(rx, body) for rx in
                                        (r'\.defaultTagPath\("([a-z_%s/]+)"\)', r'MaterialIconType\.(\w+)',
                                         r'\.idPattern\("([a-z_%s]+)"\)', r'\.lang\("([^"]+)"\)'))
        if name in prefix_specs or defaults is None or icon is None:
            raise Reject(f'Unsupported prefix declaration: {name}')
        model = re.sub(r'([A-Z])', lambda c: '_' + c[1].lower(), icon[1])
        if f'MaterialIconType {icon[1]} = new MaterialIconType("{icon[1]}");' not in icon_types:
            raise Reject(f'Could not resolve native icon type: {icon[1]}')
        prefix_specs[name] = (pattern[1] if pattern else '%s_' + name, model, defaults[1])
        expected_lang['tag_prefix.gtceu.' + name] = lang[1] if lang else '%s Dust'
        body = re.sub(r'\n +\.lang\("[^"]+"\)', '', body)
        body = body.replace('MaterialIconType.' + icon[1], json.dumps(model)).replace('GTValues.M', 'M')
        declarations.append(f'    public static final Entry<TagPrefix, TagPrefix> {field} = prefix("{name}", builder -> builder{body});')
    if set(prefix_specs) != PREFIXES:
        raise Reject('Missing native dust prefixes')
    write(f'java/{PACKAGE}/common/data/GTTagPrefixes.java', HEADER + '''import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import java.util.function.Predicate;

public final class GTTagPrefixes {
    private GTTagPrefixes() {}
    public static final long M = ''' + amount[1] + '''L;
    private static final Predicate<Material> hasDustProperty = material -> material.getDustProperty() != null;

''' + '\n\n'.join(declarations) + '''

    public static void init() {}

    private static Entry<TagPrefix, TagPrefix> prefix(String path, UnaryOperator<TagPrefix.Builder> definition) {
        return REGISTRATIONS.defer(TAG_PREFIXES, path, () -> definition.apply(new TagPrefix.Builder(id(path))).build());
    }
}
''')

    lang = json_unique(native(GENERATED + ASSETS + 'lang/en_us.json').decode())
    if not all(f'material.gtceu.{name}' in lang for name in material_ids):
        raise Reject('Missing native material translation')
    for key, expected in expected_lang.items():
        if lang.get(key) != expected:
            raise Reject(f'Native prefix lang differs from declaration: {key}')
    items, member_tags = [], []
    native_textures = set(git(repo, 'ls-tree', '-r', '--name-only', '-z', PIN, '--',
                              RESOURCES + ASSETS + 'textures/block').decode().split('\0'))
    for name, spec in fluid_specs.items():
        if spec['block']:
            for path in (f'blockstates/{name}.json', f'models/block/{name}.json'):
                copy_resource(ASSETS + path, GENERATED)
        sprite = 'textures/' + spec['sprite'].split(':', 1)[1] + '.png'
        copy_resource(ASSETS + sprite)
        if RESOURCES + ASSETS + sprite + '.mcmeta' in native_textures:
            copy_resource(ASSETS + sprite + '.mcmeta')
        # NeoForge's dynamic container model cannot load on Fabric. Use an upright layered bucket instead.
        overlay = name if spec['custom_still'] and name != 'steam' else 'tint_mask'
        if name in {'oil', 'heavy_oil', 'raw_oil', 'light_oil'}:
            overlay = 'oil'
        model = {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'minecraft:item/bucket',
                                                                   'layer1': f'gtceu:item/material_bucket/{overlay}'}}
        resource(ASSETS + f'models/item/{name}_bucket.json', json.dumps(model) + '\n')
    replaceable = copy_resource('data/minecraft/tags/block/replaceable.json', GENERATED)
    replaceable_ids = json_unique(replaceable.decode())['values']
    if not set(replaceable_ids) <= {spec['id'] for spec in fluid_specs.values() if spec['block']}:
        raise Reject('Native replaceable tag is not dependency-closed')
    if fluid_specs:
        native(RESOURCES + ASSETS + 'models/item/bucket/bucket.json')
        for key in ('gtceu.fluid.generic', 'item.gtceu.bucket', 'gtceu.fluid.type_acid.tooltip'):
            if key not in lang:
                raise Reject(f'Missing native fluid translation: {key}')
    native_item_models = set(git(repo, 'ls-tree', '-r', '--name-only', '-z', PIN, '--',
                                 RESOURCES + ASSETS + 'models/item/material_sets').decode().split('\0'))
    native_textures_items = set(git(repo, 'ls-tree', '-r', '--name-only', '-z', PIN, '--',
                                    RESOURCES + ASSETS + 'textures/item/material_sets').decode().split('\0'))
    for pattern, model, tag_pattern in prefix_specs.values():
        for name in material_ids:
            if name in fluid_specs:
                continue
            item = pattern % name
            items.append('gtceu:' + item)
            member_tags.append('c:' + tag_pattern % name)
        # A resource pack may override any icon set. Keep the native fallback graph
        # and its assets independent of which individual items are currently generated.
        candidates = sorted(path.removeprefix(RESOURCES) for path in native_item_models
                            if path.endswith(f'/{model}.json'))
        if ASSETS + f'models/item/material_sets/dull/{model}.json' not in candidates:
            raise Reject(f'Missing native root icon model for {model}')
        for parent_path in candidates:
            parent_json = json_unique(copy_resource(parent_path).decode())
            parent = parent_json.get('parent')
            if (parent not in ('item/generated', 'minecraft:item/generated')
                    and (not isinstance(parent, str) or not parent.startswith('gtceu:item/material_sets/')
                         or ASSETS + 'models/' + parent.removeprefix('gtceu:') + '.json' not in candidates)):
                raise Reject(f'Unsupported native material model parent: {parent_json}')
            for texture in parent_json.get('textures', {}).values():
                if not re.fullmatch(r'gtceu:item/material_sets/[a-z0-9_/]+', texture):
                    raise Reject(f'Unsupported material texture: {texture}')
                texture_path = ASSETS + 'textures/' + texture.removeprefix('gtceu:') + '.png'
                copy_resource(texture_path)
                if RESOURCES + texture_path + '.mcmeta' in native_textures_items:
                    copy_resource(texture_path + '.mcmeta')
    # project_casings already packages the guarded complete native en_us locale.

    skin = 'data/gtceu/tags/gtceu/tag_prefix/skin_contact_trigger.json'
    if set(json_unique(copy_resource(skin, GENERATED).decode())['values']) != {'gtceu:' + p for p in PREFIXES}:
        raise Reject('Native skin contact tag is not closed')
    ledger = {'native': PIN, 'inputs': {path: sha(raw) for path, raw in inputs.items()},
              'outputs': {path: sha(raw) for path, raw in outputs.items()},
              'materials': ['gtceu:' + key for key in material_ids], 'prefixes': ['gtceu:' + key for key in prefix_specs],
              'items': items, 'member_tags': member_tags, 'fluid_materials': [spec['id'] for spec in fluid_specs.values()],
              'fluid_specs': list(fluid_specs.values()), 'fluid_replaceable_blocks': replaceable_ids,
              'parent_tags': ['c:' + tag.rsplit('/', 1)[0] for _, _, tag in prefix_specs.values()]}
    write('ledger.json', json.dumps(ledger, indent=2, sort_keys=True) + '\n')
    return outputs


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', required=True, type=Path)
    args = parser.parse_args()
    try:
        results = derive(REPO)
        print(f'Material projection: {publish(output_path(args.out), results)} {len(results) - 1} outputs')
    except (Reject, ValueError, OSError, KeyError) as exc:
        parser.exit(2, f'Material projection failed: {exc}\n')
