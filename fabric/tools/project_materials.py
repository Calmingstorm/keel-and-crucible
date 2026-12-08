#!/usr/bin/env python3
"""Project pinned native material declarations and the assets they reference."""

import argparse
import json
import re
from pathlib import Path
from project_storage_blocks import project_storage_icons, storage_edit

from project import REPO, Reject, check_pin, git, json_unique, output_path, publish, read_regular, sha, tokens, tree

PIN = 'd57b438ce119d802f69c3af4895a7d3d0fb80885'
PACKAGE = 'com/gregtechceu/gtceu'
JAVA = 'src/main/java/' + PACKAGE + '/'
ASSETS = 'assets/gtceu/'
RESOURCES = 'src/main/resources/'
GENERATED = 'src/generated/resources/'

# Only the available property, builder and prefix vocabulary is selection policy.
# Material bodies, dependency order, and operation arguments come from the pin.
FAMILIES = ('ElementMaterials', 'FirstDegreeMaterials', 'OrganicChemistryMaterials',
            'UnknownCompositionMaterials', 'SecondDegreeMaterials', 'HigherDegreeMaterials', 'GCYMMaterials')
DUST_PREFIXES = {'small_dust', 'tiny_dust', 'dust'}
LOW_QUALITY_GEMS = {'chipped_gem', 'flawed_gem'}
GEM_PREFIXES = LOW_QUALITY_GEMS | {'gem', 'flawless_gem', 'exquisite_gem'}
GEM_MATERIALS = {'Charcoal', 'Coke', 'Sugar', 'Wax'}
PREFIXES = DUST_PREFIXES | GEM_PREFIXES | {'ingot', 'raw', 'block'}
SOLID_PROPERTIES = {'dust', 'ingot', 'gem'}
LEAD_BODY = '''
                .ingot(1)
                .liquid(new FluidBuilder().temperature(600))
                .ore()
                .color(0x7e6f82).secondaryColor(0x290633)
                .appendFlags(EXT2_METAL, MORTAR_GRINDABLE, GENERATE_ROTOR, GENERATE_SPRING, GENERATE_SPRING_SMALL,
                        GENERATE_FINE_WIRE)
                .element(GTElements.Pb)
                .oreByproducts(Silver, Sulfur)
                .cableProperties(V[ULV], 2, 2)
                .fluidPipeProperties(1200, 32, true)
                .hazard(HazardProperty.HazardTrigger.INHALATION, GTMedicalConditions.WEAK_POISON)'''
PHASES = {'fluid': 'liquid', 'liquid': 'liquid', 'gas': 'gas', 'plasma': 'plasma'}
SUPPORTED_FLAG_PROPERTIES = {'DUST', 'FLUID', 'INGOT'}
METAL_FLAGS = {'STD_METAL', 'EXT_METAL', 'EXT2_METAL'}
DECLARATION = re.compile(r'^        (\w+) = REGISTRATE\.material\("([a-z_0-9]+)",\s+builder -> builder(.*?)\);', re.M | re.S)
PREFIX = re.compile(r'public static final TagPrefixEntry (\w+) = REGISTRATE\.tagPrefix\("([a-z_]+)"\)(.*?)\.register\(\);', re.S)
NAME = r'[A-Za-z][A-Za-z_0-9]*'
RGB = r'0x[0-9a-fA-F]{6}'
POSITIVE = r'[1-9]\d*(?:_\d+)*'
INTEGER = rf'(?:0|{POSITIVE})'


class Unsupported(ValueError):
    """A recognized declaration uses vocabulary outside the runtime slice."""


def java_tokens(text):
    return tuple(value for value, _, _ in tokens(text))


def builder_calls(parts):
    """Yield top-level calls, distinguishing nested builders from material calls."""
    start = 0
    while start < len(parts):
        if (len(parts) - start < 4 or parts[start] != '.' or parts[start + 2] != '('
                or re.fullmatch(NAME, parts[start + 1]) is None):
            raise Reject('Unrecognized native builder chain: ' + ''.join(parts[start:]))
        end, depth = start + 3, 1
        while end < len(parts) and depth:
            depth += (parts[end] == '(') - (parts[end] == ')')
            end += 1
        if depth:
            raise Reject('Unbalanced native builder call: ' + parts[start + 1])
        yield parts[start + 1], parts[start + 3:end - 1]
        start = end


def phase_options(method, args):
    phase = PHASES[method]
    result = {'phase': phase, 'block': False, 'custom_still': False}
    if not args:
        return result
    if method != 'fluid' and re.fullmatch(POSITIVE, ''.join(args)):
        return dict(result, temperature=int(''.join(args)))
    if method == 'fluid' or args[:4] != ('new', 'FluidBuilder', '(', ')'):
        raise Unsupported(f'unsupported .{method} overload')
    metadata = {
        'block': ('block', '', lambda _: True),
        'customStill': ('custom_still', '', lambda _: True),
        'temperature': ('temperature', POSITIVE, int),
        'burnTime': ('burn_time', INTEGER, int),
        'state': ('state', r'FluidState\.' + phase.upper(), lambda val: val.split('.')[1].lower()),
        'attribute': ('attribute', r'FluidAttributes\.ACID', lambda _: 'acid'),
        'color': ('color', RGB, lambda val: int(val, 16)),
        'name': ('name', r'"[a-z_0-9]+"', json.loads),
        'translation': ('translation', r'"gtceu\.fluid\.[a-z_]+"', json.loads),
    }
    seen = set()
    for option, values in builder_calls(args[4:]):
        arg = ''.join(values)
        rule = metadata.get(option)
        if not rule or option in seen or re.fullmatch(rule[1], arg) is None:
            raise Unsupported(f'unsupported or repeated fluid option .{option}({arg})')
        seen.add(option)
        result[rule[0]] = rule[2](arg)
    return result


def material_spec(body, flag_names, icon_names, element_names, *, allow_gem=False):
    result = {'phases': [], 'components': [], 'properties': set(), 'icon': 'dull'}
    seen = set()
    primary = None
    for method, values in builder_calls(java_tokens(body)):
        arg = ''.join(values)
        key = PHASES.get(method, method)
        if key in seen:
            raise Unsupported(f'repeated .{method}')
        seen.add(key)
        if method in PHASES:
            result['phases'].append(phase_options(method, values))
        elif method == 'primaryFluidKey' and re.fullmatch(r'FluidStorageKeys\.(LIQUID|GAS|PLASMA)', arg):
            primary = arg.split('.')[1].lower()
            if primary not in {entry['phase'] for entry in result['phases']}:
                raise Unsupported(f'primary key {primary} is not yet registered')
        elif (method in SOLID_PROPERTIES and (method != 'gem' or allow_gem)
              and re.fullmatch(rf'(?:{INTEGER}(?:,{INTEGER})?)?', arg)):
            result['properties'].update((method, 'dust'))
        elif method == 'element' and re.fullmatch(r'GTElements\.' + NAME, arg) and arg.split('.')[1] in element_names:
            result['element'] = arg.split('.')[1]
        elif method == 'components' and re.fullmatch(rf'{NAME},{POSITIVE}(?:L)?(?:,{NAME},{POSITIVE}(?:L)?)*', arg):
            parts = arg.split(',')
            result['components'] = list(zip(parts[::2], (int(n.rstrip('L')) for n in parts[1::2])))
        elif method == 'iconSet' and arg in icon_names:
            result['icon'] = icon_names[arg]
        elif method == 'color' and re.fullmatch(RGB + r'(?:,true|,false)?', arg):
            pass
        elif method == 'secondaryColor' and re.fullmatch(RGB, arg):
            pass
        elif method == 'colorAverage' and not arg:
            pass
        elif method == 'formula' and re.fullmatch(r'"[A-Za-z0-9()\[\]]+"(?:,true|,false)?', arg):
            pass
        elif method in ('flags', 'appendFlags') and re.fullmatch(r'[A-Z_0-9]+(?:,[A-Z_0-9]+)*', arg):
            values = arg.split(',')
            if method == 'appendFlags':
                if values[0] not in METAL_FLAGS:
                    raise Unsupported(f'unsupported flag group {values[0]}')
                values = values[1:]
            if set(values) - flag_names:
                raise Unsupported('unsupported flags: ' + ', '.join(sorted(set(values) - flag_names)))
        else:
            raise Unsupported(f'unsupported .{method}({arg})')
    if 'element' in result and result['components']:
        raise Unsupported('mixed element and components')
    if result['phases']:
        result['properties'].add('fluid')
        result['primary'] = primary or result['phases'][0]['phase']
        if not result['properties'] & SOLID_PROPERTIES and result['icon'] == 'dull':
            result['icon'] = 'fluid'
    if not result['properties']:
        if 'element' not in result:
            raise Unsupported('no native base property or intentional elemental empty')
        result['properties'].add('empty')
    return result

def native_flag_names(text):
    definitions = re.findall(r'public static final MaterialFlag (\w+) = (.*?);', text, re.S)
    known = {name for name, _ in definitions}
    supported = set()
    for name, body in definitions:
        props = set(re.findall(r'PropertyKey\.([A-Z_]+)', body))
        refs = set(re.findall(r'\b[A-Z][A-Z_0-9]+\b', body)) & known
        if props <= SUPPORTED_FLAG_PROPERTIES and refs <= supported:
            supported.add(name)
    return supported


def select_materials(family_sources, flag_names, icon_names, element_names):
    """Read every registration in native order and inventory every omission."""
    all_decls = []
    for family, text in family_sources:
        decls = DECLARATION.findall(text)
        scanned = re.findall(r'REGISTRATE\.material\("([a-z_0-9]+)"', text)
        if scanned != [name for _, name, _ in decls] or len(scanned) != text.count('REGISTRATE.material('):
            raise Reject(f'Native {family} registration scan disagrees with extracted declarations')
        all_decls.extend((family, field, name, body) for field, name, body in decls)
    all_fields = {field for _, field, _, _ in all_decls}
    if len(all_fields) != len(all_decls) or len({name for _, _, name, _ in all_decls}) != len(all_decls):
        raise Reject('Duplicate native material declaration')
    admitted, excluded = {}, {}
    for family, field, name, body in all_decls:
        if family == 'ElementMaterials' and name == 'lead':
            if field != 'Lead' or body != LEAD_BODY:
                raise Reject('Native lead cooking declaration changed')
            # The raw item and cooking eligibility are separate from the unavailable ore-block,
            # hazard, cable and pipe properties. Keep the supported primary liquid and colors.
            body = ('.ingot(1).liquid(new FluidBuilder().temperature(600))'
                    '.color(0x7e6f82).secondaryColor(0x290633).element(GTElements.Pb)')
            spec = material_spec(body, flag_names, icon_names, element_names)
            spec['properties'].add('raw')
            admitted[field] = (name, body + '.rawOre()', spec)
            continue
        try:
            if field == 'Concrete':
                raise Unsupported('ordered storage replacements require unbound GT concrete blocks')
            spec = material_spec(body, flag_names, icon_names, element_names, allow_gem=field in GEM_MATERIALS)
            refs = {ref for ref, _ in spec['components']}
            if refs - all_fields:
                raise Reject(f'Unknown native component of {field}: {sorted(refs - all_fields)}')
            if refs - admitted.keys():
                raise Unsupported(f'unbound components: {", ".join(sorted(refs - admitted.keys()))}')
        except Unsupported as exc:
            excluded['gtceu:' + name] = {'family': family, 'field': field, 'reason': str(exc)}
        else:
            admitted[field] = (name, body, spec)
    return admitted, excluded


def phases_for(name, spec, resolve_sprite):
    phases = []
    # Native storage registers priority zero liquid/gas before priority -1 plasma.
    for phase_spec in sorted(spec['phases'], key=lambda entry: entry['phase'] == 'plasma'):
        meta = dict(phase_spec)
        phase = meta['phase']
        primary = phase == spec['primary']
        default_name = (name + '_plasma' if phase == 'plasma' else name if primary else
                        'liquid_' + name if phase == 'liquid' else name + '_gas')
        path = meta.get('name', default_name)
        sprite = (f'block/fluids/fluid.{path}' if meta['custom_still'] else
                  resolve_sprite(spec['icon'], f'textures/block/material_sets/{{icon}}/{phase}.png')
                  .removeprefix('textures/').removesuffix('.png'))
        phases.append(dict(meta, id='gtceu:' + path, material='gtceu:' + name, primary=primary,
                           sprite='gtceu:' + sprite))
    return phases


def native_fluid_aliases(text, admitted, excluded):
    result = []
    for field, source in re.findall(r'^        handleNonMaterialFluids\(GTMaterials\.(\w+)\.value\(\), (.*?)\);$', text, re.M):
        native_source = {'Fluids.WATER': 'minecraft:water', 'Fluids.LAVA': 'minecraft:lava',
                         'NeoForgeMod.MILK': 'minecraft:milk'}.get(source)
        if native_source is None:
            raise Reject(f'Unknown native fluid alias API: {source}')
        if field in admitted:
            name, _, spec = admitted[field]
            if source == 'NeoForgeMod.MILK':
                if any(field == component for _, _, other in admitted.values()
                       for component, _ in other['components']):
                    raise Reject('An admitted declaration depends on unsupported native milk fluid')
                del admitted[field]
                excluded['gtceu:' + name] = {'family': 'UnknownCompositionMaterials', 'field': field,
                                             'reason': 'native NeoForge milk fluid binding unavailable on Fabric'}
                continue
            if spec['primary'] != 'liquid' or len(spec['phases']) != 1:
                raise Reject(f'Unexpected native fluid alias phases: {field}')
            result.append({'material': 'gtceu:' + name, 'id': native_source, 'field': field})
    return result


def prefix_edits(registrations, admitted, prefix_fields, prefix_specs):
    prefix_replacements, edits, outside_prefix_scope, outside_post_scope = [], [], [], []
    suppressions = set()
    storage_edits = []
    # Expand the native helpers in place, preserving replacement/suppression order.
    normal = re.search(r'void excludeAllGems\(Holder<Material> material, ItemLike\.\.\. items\) \{(.*?)\}',
                       registrations, re.S)
    grades = re.search(r'void excludeAllGemsButNormal\(Holder<Material> material\) \{(.*?)\}', registrations, re.S)
    if not normal or not grades or ''.join(java_tokens(normal[1])) != (
            'gem.setIgnored(material,items);excludeAllGemsButNormal(material);'):
        raise Reject('Unsupported native excludeAllGems helper')
    grade_body = ''.join(java_tokens(grades[1]))
    grade_fields = re.findall(rf'({NAME})\.setIgnored\(material\);', grade_body)
    if (grade_body != ''.join(f'{field}.setIgnored(material);' for field in grade_fields)
            or {prefix_fields.get(field) for field in grade_fields} != GEM_PREFIXES - {'gem'}
            or len(grade_fields) != len(GEM_PREFIXES) - 1):
        raise Reject('Unsupported native gem grade suppression helper')

    def suppress(prefix_field, field):
        key = ('gtceu:' + prefix_fields[prefix_field], 'gtceu:' + admitted[field][0])
        if key in suppressions:
            raise Reject(f'Repeated material/prefix suppression: {key}')
        suppressions.add(key)
        edits.append(f'        GTTagPrefixes.{prefix_field}.get().setIgnored({field});')

    match = re.search(r'void modifyMaterials\(PostMaterialEvent event\) \{(.*?)^    \}', registrations, re.M | re.S)
    if not match:
        raise Reject('Missing native post-material method')
    parts = tokens(match[1])
    start = 0
    for i, (token, _, end) in enumerate(parts):
        if token in ('{', '}'):
            start = i + 1
        if token != ';':
            continue
        statement = ''.join(word for word, _, _ in parts[start:i + 1])
        fields = {word for word, _, _ in parts[start:i]} & admitted.keys()
        pretty = match[1][parts[start][1]:end]
        start = i + 1
        if not fields:
            continue
        storage = storage_edit(statement, pretty, admitted)
        if storage is not None:
            edit, row = storage
            edits.append(edit)
            storage_edits.append(row)
            continue
        call = re.fullmatch(rf'({NAME})\.setIgnored\(({NAME}),Items\.([A-Z_0-9]+)\);', statement)
        if call and call[1] in prefix_fields:
            field, name = call[2], admitted[call[2]][0]
            prefix = prefix_fields[call[1]]
            prefix_replacements.append({'prefix': 'gtceu:' + prefix, 'material': 'gtceu:' + name,
                                        'item': 'minecraft:' + call[3].lower(),
                                        'tag': 'c:' + prefix_specs[prefix][2] % name})
            edits.append('        GTTagPrefixes.' + pretty.replace(call[1] + '.', call[1] + '.get().', 1))
        elif (suppressed := re.fullmatch(rf'({NAME})\.setIgnored\(({NAME})\);', statement)) and suppressed[1] in prefix_fields:
            suppress(suppressed[1], suppressed[2])
        elif (gems := re.fullmatch(rf'excludeAllGems\(({NAME}),Items\.([A-Z_0-9]+)\);', statement)) and gems[1] in GEM_MATERIALS:
            field, item = gems.groups()
            prefix_replacements.append({'prefix': 'gtceu:gem', 'material': 'gtceu:' + admitted[field][0],
                                         'item': 'minecraft:' + item.lower(),
                                         'tag': 'c:' + prefix_specs['gem'][2] % admitted[field][0]})
            edits.append(f'        GTTagPrefixes.gem.get().setIgnored({field}, Items.{item});')
            for prefix_field in grade_fields:
                suppress(prefix_field, field)
        elif re.match(rf'(?:{NAME}\.(?:setIgnored|modifyMaterialAmount|addSecondaryMaterial)\(|excludeAllGems(?:ButNormal)?\()', statement):
            if any(re.match(re.escape(prefix) + r'\.', statement) for prefix in prefix_fields):
                raise Reject(f'Unsupported post edit for admitted prefix: {pretty}')
            outside_prefix_scope.append(pretty)
        elif re.fullmatch(rf'DYE_MATERIALS\.put\(DyeColor\.[A-Z_]+,{NAME}\);', statement):
            outside_post_scope.append(pretty)
        else:
            raise Reject(f'Unsupported post edit affecting admitted material: {pretty}')
    replacements = {(r['prefix'], r['material']) for r in prefix_replacements}
    if len(replacements) != len(prefix_replacements) or replacements & suppressions:
        raise Reject('Repeated or conflicting material/prefix replacement')
    return prefix_replacements, suppressions, edits, outside_prefix_scope, outside_post_scope, storage_edits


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
    if tuple(families) != FAMILIES:
        raise Reject(f'Native material family order differs: {families}')
    # Guard the native implementation contracts the loader-owned port adapts.
    for name in ('api/data/chemical/material/Material.java', 'api/data/chemical/material/MaterialBuilder.java',
                 'api/data/chemical/material/properties/DustProperty.java', 'api/data/chemical/material/registry/MaterialRegistry.java',
                 'api/data/chemical/material/properties/GemProperty.java', 'config/ConfigHolder.java',
                 'api/data/chemical/material/stack/MaterialStack.java', 'api/data/chemical/material/stack/MaterialEntry.java',
                 'api/data/chemical/material/ItemMaterialData.java', 'api/data/chemical/material/info/MaterialFlags.java',
                 'api/data/tag/TagType.java', 'api/item/TagPrefixItem.java', 'api/registry/GTRegistries.java',
                 'api/registry/registrate/builder/TagPrefixBuilder.java', 'client/model/runtimegen/TagPrefixItemModelGenerator.java',
                 'common/CommonProxy.java', 'common/data/GTItems.java', 'common/data/GTMaterialItems.java',
                 'core/MixinHelpers.java', 'data/tags/TagPrefixTagLoader.java',
                 'api/fluids/FluidBuilder.java', 'api/fluids/FluidConstants.java', 'api/fluids/FluidState.java',
                 'api/fluids/GTFluid.java', 'api/fluids/GTFluidType.java', 'api/fluids/store/FluidStorageKeys.java',
                 'api/fluids/store/FluidStorageImpl.java', 'api/fluids/store/FluidStorageKey.java',
                 'api/data/chemical/material/properties/FluidProperty.java',
                 'api/data/chemical/material/properties/IngotProperty.java',
                 'api/data/chemical/material/properties/MaterialProperties.java',
                 'api/data/chemical/material/properties/PropertyKey.java',
                 'api/data/chemical/material/info/MaterialFlag.java',
                 'api/fluids/attribute/FluidAttribute.java', 'api/fluids/attribute/FluidAttributes.java',
                 'api/data/chemical/material/info/MaterialIconSet.java', 'client/TooltipsHandler.java',
                 'common/block/MaterialFluidBlock.java', 'common/item/GTBucketItem.java', 'common/data/GTFluids.java',
                 'common/data/models/GTModels.java', 'data/tags/BlockTagLoader.java', 'utils/GTUtil.java',
                 'common/data/GTMaterialBlocks.java', 'api/block/MaterialBlock.java', 'api/item/MaterialBlockItem.java',
                 'client/model/runtimegen/MaterialBlockModelGenerator.java', 'data/recipe/CustomTags.java'):
        source(name)

    icons = re.findall(r'Holder<MaterialIconSet> (\w+) = REGISTRATE\.materialIconSet\("(\w+)"(?:, (\w+))?\);',
                       source('api/data/chemical/material/info/MaterialIconSet.java'))
    icon_names = {field: name for field, name, _ in icons}
    icon_parents = {name: None if parent == 'null' else icon_names[parent] if parent else 'dull'
                    for _, name, parent in icons}
    native_assets = set(git(repo, 'ls-tree', '-r', '--name-only', '-z', PIN, '--', RESOURCES + ASSETS).decode().split('\0'))

    def icon_asset(icon, pattern):
        while icon is not None:
            path = pattern.format(icon=icon)
            if RESOURCES + ASSETS + path in native_assets:
                return path
            icon = icon_parents[icon]
        raise Reject(f'Missing native fallback asset: {pattern}')

    native_flags = native_flag_names(source('api/data/chemical/material/info/MaterialFlags.java'))
    element_names = set(re.findall(r'\b(\w+) = REGISTRATE\.element\(', source('common/data/GTElements.java')))
    admitted, excluded = select_materials(((family, source(f'common/data/materials/{family}.java'))
                                          for family in families), native_flags, icon_names, element_names)
    if {field for field, (_, _, spec) in admitted.items() if 'gem' in spec['properties']} != GEM_MATERIALS:
        raise Reject('Native four-material gem slice could not be projected')
    aliases = native_fluid_aliases(source('common/data/GTFluids.java'), admitted, excluded)
    alias_fields = {a['field'] for a in aliases}
    material_ids = [name for name, _, _ in admitted.values()]
    fluid_specs, fluid_materials, declarations = [], [], []
    for field, (name, body, spec) in admitted.items():
        if spec['phases']:
            fluid_materials.append('gtceu:' + name)
            if field not in alias_fields:
                fluid_specs.extend(phases_for(name, spec, icon_asset))
        declarations.append(f'    public static final Entry<Material, Material> {field} = material("{name}", builder -> builder{body});')
    if len({spec['id'] for spec in fluid_specs}) != len(fluid_specs):
        raise Reject('Duplicate native fluid id')

    amount = re.search(r'public static final long M = (\d+);', source('api/GTValues.java'))
    if amount is None:
        raise Reject('Native GTValues.M not found')
    prefix_declarations, prefix_specs, prefix_fields, expected_lang = [], {}, {}, {}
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
        prefix_fields[field] = name
        expected_lang['tag_prefix.gtceu.' + name] = lang[1] if lang else '%s Ingot' if name == 'ingot' else '%s Dust'
        body = re.sub(r'\n +\.lang\("[^"]+"\)', '', body)
        body = body.replace('MaterialIconType.' + icon[1], json.dumps(model)).replace('GTValues.M', 'M')
        if name == 'block':
            body = body.replace('MaterialFlags.FORCE_GENERATE_BLOCK', 'Flag.FORCE_GENERATE_BLOCK')
        prefix_declarations.append(f'    public static final Entry<TagPrefix, TagPrefix> {field} = prefix("{name}", builder -> builder{body});')
    if set(prefix_specs) != PREFIXES:
        raise Reject('Missing native material prefixes')
    replacements, suppressions, edits, outside_prefix_scope, outside_post_scope, storage_edits = prefix_edits(
        registrations, admitted, prefix_fields, prefix_specs)
    write(f'java/{PACKAGE}/common/data/GTMaterials.java', HEADER + '''import com.gregtechceu.gtceu.api.data.chemical.material.MaterialBuilder;
import com.gregtechceu.gtceu.api.fluids.FluidBuilder;
import com.gregtechceu.gtceu.api.fluids.FluidState;
import com.gregtechceu.gtceu.api.fluids.attribute.FluidAttributes;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKeys;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import static com.gregtechceu.gtceu.api.data.chemical.material.Material.Flag.*;
import static com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet.*;

public final class GTMaterials {
    private GTMaterials() {}

''' + '\n\n'.join(declarations) + '''

    public static void init() {}

    public static void modifyMaterials() {
''' + '\n'.join(edits) + '''
    }

    private static Entry<Material, Material> material(String path, UnaryOperator<MaterialBuilder> definition) {
        return REGISTRATIONS.defer(MATERIALS, path, () -> definition.apply(new MaterialBuilder(id(path))).createMaterial());
    }
}
''')
    write(f'java/{PACKAGE}/common/data/GTTagPrefixes.java', HEADER + '''import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.data.chemical.material.Material.Flag;
import com.gregtechceu.gtceu.config.ConfigHolder;
import net.minecraft.tags.BlockTags;
import java.util.function.Predicate;

public final class GTTagPrefixes {
    private GTTagPrefixes() {}
    public static final long M = ''' + amount[1] + '''L;
    private static final Predicate<Material> hasDustProperty = material -> material.getDustProperty() != null;
    private static final Predicate<Material> hasOreProperty = Material::hasRawOreProperty;
    private static final Predicate<Material> hasIngotProperty = Material::hasIngotProperty;
    private static final Predicate<Material> hasGemProperty = Material::hasGemProperty;

''' + '\n\n'.join(prefix_declarations) + '''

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
    items, member_tags, optional_low_quality_gem_items = [], [], []
    bucket_directory = 'fabric/src/main/resources/' + ASSETS + 'textures/item/material_bucket/'
    bucket_directory_files = {'biomass', 'creosote', 'diesel', 'glue', 'heavy_fuel', 'light_fuel',
                              'lightly_hydro_cracked_heavy_fuel', 'lightly_hydro_cracked_light_fuel',
                              'lightly_hydro_cracked_naphtha', 'lightly_steam_cracked_heavy_fuel',
                              'lightly_steam_cracked_light_fuel', 'lightly_steam_cracked_naphtha',
                              'lpg', 'lubricant', 'mc_guffium_239', 'naphtha', 'natural_gas', 'oil',
                              'refinery_gas', 'seed_oil', 'severely_hydro_cracked_heavy_fuel',
                              'severely_hydro_cracked_light_fuel', 'severely_hydro_cracked_naphtha',
                              'severely_steam_cracked_heavy_fuel', 'severely_steam_cracked_light_fuel',
                              'severely_steam_cracked_naphtha', 'sulfuric_gas', 'sulfuric_heavy_fuel',
                              'sulfuric_light_fuel', 'sulfuric_naphtha'}
    for spec in fluid_specs:
        name = spec['id'].split(':', 1)[1]
        if spec['block']:
            for path in (f'blockstates/{name}.json', f'models/block/{name}.json'):
                copy_resource(ASSETS + path, GENERATED)
        sprite = 'textures/' + spec['sprite'].split(':', 1)[1] + '.png'
        copy_resource(ASSETS + sprite)
        if RESOURCES + ASSETS + sprite + '.mcmeta' in native_assets:
            copy_resource(ASSETS + sprite + '.mcmeta')
        # NeoForge's dynamic container model cannot load on Fabric. Use an upright layered bucket instead.
        overlay = 'oil' if name in {'oil', 'heavy_oil', 'raw_oil', 'light_oil'} else name
        if not spec['custom_still'] or overlay not in bucket_directory_files:
            overlay = 'tint_mask'
        inputs[bucket_directory + overlay + '.png'] = read_regular(repo, Path(bucket_directory + overlay + '.png'))
        model = {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'minecraft:item/bucket',
                                                                   'layer1': f'gtceu:item/material_bucket/{overlay}'}}
        resource(ASSETS + f'models/item/{name}_bucket.json', json.dumps(model) + '\n')
    replaceable = copy_resource('data/minecraft/tags/block/replaceable.json', GENERATED)
    replaceable_ids = json_unique(replaceable.decode())['values']
    if not set(replaceable_ids) <= {spec['id'] for spec in fluid_specs if spec['block']}:
        raise Reject('Native replaceable tag is not dependency-closed')
    if fluid_specs:
        native(RESOURCES + ASSETS + 'models/item/bucket/bucket.json')
        for key in ('gtceu.fluid.generic', 'gtceu.fluid.liquid_generic', 'gtceu.fluid.gas_generic',
                    'gtceu.fluid.gas_vapor', 'gtceu.fluid.plasma', 'item.gtceu.bucket', 'gtceu.fluid.type_acid.tooltip',
                    *(spec['translation'] for spec in fluid_specs if 'translation' in spec)):
            if key not in lang:
                raise Reject(f'Missing native fluid translation: {key}')
    replaced = {(r['prefix'], r['material']): r for r in replacements}
    member_items = {}

    def copy_item_model(model_path, ancestors=()):
        if model_path in ancestors:
            raise Reject(f'Native material item model cycle: {model_path}')
        path = ASSETS + 'models/' + model_path + '.json'
        if 'resources/' + path in outputs:
            return
        model = json_unique(copy_resource(path).decode())
        parent = model.get('parent', '')
        if re.fullmatch(r'gtceu:item/material_sets/[a-z0-9_/]+', parent):
            copy_item_model(parent.removeprefix('gtceu:'), (*ancestors, model_path))
        elif parent not in ('item/generated', 'minecraft:item/generated'):
            raise Reject(f'Unsupported native material item model parent: {path}: {parent}')
        for texture in model['textures'].values():
            if not re.fullmatch(r'gtceu:item/material_sets/[a-z0-9_/]+', texture):
                raise Reject(f'Unsupported material item texture: {texture}')
            copy_resource(ASSETS + 'textures/' + texture.removeprefix('gtceu:') + '.png')

    for prefix, (pattern, model, tag_pattern) in prefix_specs.items():
        if prefix == 'block':
            continue
        for name, _, spec in admitted.values():
            property_name = 'dust' if prefix in DUST_PREFIXES else 'gem' if prefix in GEM_PREFIXES else prefix
            key = ('gtceu:' + prefix, 'gtceu:' + name)
            if property_name not in spec['properties'] or key in suppressions:
                continue
            tag = 'c:' + tag_pattern % name
            member_tags.append(tag)
            swap = replaced.get(key)
            if swap:
                member_items[tag] = swap['item']
                continue
            item = pattern % name
            parent_model = icon_asset(spec['icon'], f'models/item/material_sets/{{icon}}/{model}.json')
            parent = parent_model.removeprefix('models/').removesuffix('.json')
            copy_item_model(parent)
            items.append('gtceu:' + item)
            if prefix in LOW_QUALITY_GEMS:
                optional_low_quality_gem_items.append('gtceu:' + item)
            member_items[tag] = 'gtceu:' + item
    def storage_resource(path, data):
        # The compressor projection already owns this shared, byte-identical parent.
        if path == ASSETS + 'models/block/cube/tinted/default.json':
            if read_regular(repo, Path('fabric/src/main/resources') / path) != data:
                raise Reject(f'Shared storage model differs from native: {path}')
            return
        resource(path, data)

    def copy_storage_resource(path):
        raw = native(RESOURCES + path)
        storage_resource(path, raw)
        return raw

    storage_models = project_storage_icons(source, native, storage_resource, copy_storage_resource,
        {spec['icon'] for name, body, spec in admitted.values()
         if spec['properties'] & {'ingot', 'gem'} or 'FORCE_GENERATE_BLOCK' in java_tokens(body)})
    # project_casings already packages the guarded complete native en_us locale.

    skin = 'data/gtceu/tags/gtceu/tag_prefix/skin_contact_trigger.json'
    if set(json_unique(copy_resource(skin, GENERATED).decode())['values']) != {'gtceu:' + p for p in DUST_PREFIXES}:
        raise Reject('Native skin contact tag is not closed')
    ledger = {'native': PIN, 'inputs': {path: sha(raw) for path, raw in inputs.items()},
              'outputs': {path: sha(raw) for path, raw in outputs.items()},
              'materials': ['gtceu:' + key for key in material_ids], 'prefixes': ['gtceu:' + key for key in prefix_specs],
              'items': items, 'member_tags': member_tags, 'fluid_materials': fluid_materials,
              'member_items': member_items, 'fluid_aliases': aliases,
              'fluid_specs': fluid_specs, 'fluid_replaceable_blocks': replaceable_ids,
              'excluded_materials': excluded, 'out_of_scope_prefix_edits': outside_prefix_scope,
              'out_of_scope_post_edits': outside_post_scope,
              'prefix_replacements': replacements,
              'prefix_suppressions': [{'prefix': prefix, 'material': material}
                                      for prefix, material in sorted(suppressions)],
              'optional_low_quality_gem_items': optional_low_quality_gem_items,
              'storage_modifications': storage_edits, 'storage_icon_models': storage_models,
              'material_properties': {'gtceu:' + name: sorted(spec['properties']) for name, _, spec in admitted.values()},
              'parent_tags': ['c:' + tag.rsplit('/', 1)[0]
                              for prefix, (_, _, tag) in prefix_specs.items() if prefix != 'block']}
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
