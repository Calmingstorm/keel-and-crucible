"""Project the pinned native storage icon models and their texture dependencies."""

import json
import re

from project import Reject, json_unique


ICON_SOURCE = 'api/data/chemical/material/info/MaterialIconSet.java'
RESOURCES = 'src/main/resources/'
ASSETS = 'assets/gtceu/'
MATERIAL_SETS = 'block/material_sets/'
TINTED = 'block/cube/tinted/'
NATIVE_LOADER = b'"neoforge:composite"'
FABRIC_LOADER = b'"gtceu:storage_material"'
FACES = ('down', 'up', 'north', 'south', 'west', 'east')

# Reviewed direct block model inventory for the native icon graph. In particular,
# missing or changed input for one of these must never turn into a fallback.
# Paper and powder have native files but no registration in this graph.
COMPOSITES = frozenset('dull emerald fine lapis lignite netherstar opal quartz radioactive '
                       'rough sand shiny wood'.split())
SINGLE_LAYER = frozenset({'glass'})
DIRECT = COMPOSITES | SINGLE_LAYER
INHERITED = frozenset('bright certus diamond flint fluid gem_horizontal gem_vertical magnetic metallic ruby'.split())


def storage_edit(statement, pretty, admitted):
    """Adapt only the actual native storage edits for bound material fields."""
    if not statement.startswith('block.'):
        return None
    ignored = re.fullmatch(r'block\.setIgnored\(([A-Za-z][A-Za-z_0-9]*)(.*?)\);', statement)
    amount = re.fullmatch(r'block\.modifyMaterialAmount\(([A-Za-z][A-Za-z_0-9]*),(\d+)\);', statement)
    if ignored:
        field, args = ignored.groups()
        replacements = args[1:].split(',') if args.startswith(',') else []
        if ((args and not replacements) or
                any(not re.fullmatch(r'(?:Blocks|Items)\.[A-Z_0-9]+', value) for value in replacements)):
            raise Reject(f'Unsupported storage replacement: {pretty}')
        row = {'ignored': ['minecraft:' + value.split('.')[1].lower() for value in replacements]}
    elif amount:
        field = amount[1]
        row = {'amount': int(amount[2])}
    else:
        raise Reject(f'Unsupported native storage edit for bound material: {pretty}')
    row['material'] = 'gtceu:' + admitted[field][0]
    return '        GTTagPrefixes.' + pretty.replace('block.', 'block.get().', 1), row

ICON_DECLARATION = re.compile(
    r'public static final Holder<MaterialIconSet> ([A-Z0-9_]+)\s*=\s*'
    r'REGISTRATE\.materialIconSet\("([a-z0-9_]+)"(?:,\s*(null|[A-Z0-9_]+))?\);')


def _icon_graph(text):
    declarations = ICON_DECLARATION.findall(text)
    fields = re.findall(r'\bstatic\s+final\s+Holder\s*<\s*MaterialIconSet\s*>', text)
    if (len(declarations) != len(fields) or len(declarations) != text.count('REGISTRATE.materialIconSet(')
            or not re.search(r'public MaterialIconSet\(@NotNull ResourceLocation id\)\s*\{\s*'
                             r'this\(id, MaterialIconSet\.DULL\);\s*\}', text)):
        raise Reject('Unsupported native MaterialIconSet declarations or default parent')

    graph, ids = {}, {}
    for field, name, parent in declarations:
        parent = parent or 'DULL'
        if field in ids or name in graph or (parent != 'null' and parent not in ids):
            raise Reject(f'Invalid native storage icon registration: {field} ({name}, parent {parent})')
        graph[name] = None if parent == 'null' else ids[parent]
        ids[field] = name
    if (graph.keys() - {'radioactive'} != (DIRECT | INHERITED) - {'radioactive'}
            or ids.get('DULL') != 'dull' or graph['dull'] is not None):
        raise Reject('Native MaterialIconSet graph no longer matches the storage model inventory')
    return graph


def _model_path(model):
    return f'{ASSETS}models/{model}.json'


def _icon_model(icon):
    return f'{MATERIAL_SETS}{icon}/block'


def _read_json(native, path):
    raw = native(RESOURCES + path)
    try:
        return raw, json_unique(raw.decode())
    except (ValueError, Reject) as exc:
        raise Reject(f'Invalid native storage JSON: {path}: {exc}') from exc


def _check_json(actual, expected, path):
    # Compare JSON values without accepting Python's True == 1 or 1.0 == 1.
    if json.dumps(actual, sort_keys=True) != json.dumps(expected, sort_keys=True):
        raise Reject(f'Unsupported native storage JSON schema, parent, or texture: {path}')


def _cube(parent, tint, directional):
    return {'parent': parent, 'elements': [{
        'from': [0, 0, 0], 'to': [16, 16, 16],
        'faces': {face: {'texture': '#' + (face if directional else 'all'),
                         'cullface': face, 'tintindex': tint} for face in FACES},
    }]}


def _storage_model(icon):
    base = 'gtceu:' + _icon_model('dull' if icon == 'radioactive' else icon)
    primary = 'gtceu:' + TINTED + 'all_0'
    if icon in SINGLE_LAYER:
        return {'parent': primary, 'textures': {'all': base}}, (base,)

    secondary = 'gtceu:' + _icon_model(icon) + '_secondary'
    expected = {
        'parent': 'gtceu:' + _icon_model('dull') if icon == 'radioactive' else 'block/block',
        'loader': 'neoforge:composite',
        'children': {
            'base': {'parent': primary, 'render_type': 'solid', 'textures': {'all': base}},
            'secondary': {'parent': 'gtceu:' + TINTED + 'all', 'render_type': 'translucent',
                          'textures': {'all': secondary}},
        },
        'item_render_order': ['base', 'secondary'],
    }
    if icon != 'radioactive':
        expected['textures'] = {'particle': base}
    return expected, (base, secondary)


def project_storage_icons(source, native, resource, copy_resource, icon_sets):
    """Use project_materials callbacks to emit the storage-icon dependency closure.

    Pass an iterable of native icon names (or a single name), not material IDs.
    None covers the whole native graph. Dull, shiny, and registered radioactive
    are always included. Return the requested/required names' resolved model IDs;
    a fallback such as metallic only emits its ancestor's actual native model.
    """
    graph = _icon_graph(source(ICON_SOURCE))
    if icon_sets is None:
        icon_sets = graph
    elif isinstance(icon_sets, str):
        icon_sets = (icon_sets,)
    selected = {'dull', 'shiny'}
    if 'radioactive' in graph:
        selected.add('radioactive')
    for icon in icon_sets:
        if not isinstance(icon, str) or icon.lower() not in graph:
            raise Reject(f'Unknown native storage icon set: {icon!r}')
        selected.add(icon.lower())

    owners = {}
    for icon in sorted(selected):
        owner = icon
        while owner not in DIRECT:
            owner = graph[owner]
            if owner is None:
                raise Reject(f'Native storage icon set has no model or fallback: {icon}')
        owners[icon] = owner

    # Validate every input before emitting. The caller's native callback checks
    # pin/worktree provenance even for transformed JSON and transitive assets.
    copied, rewritten = set(), {}
    for name, expected in {
        'all_0': _cube('block/cube_all', 0, False),
        'all': {'parent': 'gtceu:' + TINTED + 'default',
                'textures': {slot: '#all' for slot in (*FACES, 'particle')}},
        'default': _cube('block/cube', 1, True),
    }.items():
        path = _model_path(TINTED + name)
        _, model = _read_json(native, path)
        _check_json(model, expected, path)
        copied.add(path)

    for icon in sorted(set(owners.values())):
        path = _model_path(_icon_model(icon))
        raw, model = _read_json(native, path)
        expected, textures = _storage_model(icon)
        _check_json(model, expected, path)
        if icon in COMPOSITES:
            if (list(model['children']) != model['item_render_order']
                    or raw.count(NATIVE_LOADER) != 1):
                raise Reject(f'Unsupported native storage layer order or loader literal: {path}')
            rewritten[path] = raw.replace(NATIVE_LOADER, FABRIC_LOADER, 1)
        else:
            copied.add(path)
        for texture in textures:
            copied.add(f'{ASSETS}textures/{texture.removeprefix("gtceu:")}.png')

    if 'radioactive' in owners:
        path = f'{ASSETS}textures/{_icon_model("radioactive")}_secondary.png.mcmeta'
        _, metadata = _read_json(native, path)
        _check_json(metadata, {'animation': {}}, path)
        copied.add(path)

    for path in sorted(copied):
        native(RESOURCES + path)
    for path in sorted(copied):
        copy_resource(path)
    for path, raw in sorted(rewritten.items()):
        resource(path, raw)
    return {icon: 'gtceu:' + _icon_model(owner) for icon, owner in owners.items()}
