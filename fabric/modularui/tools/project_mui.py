#!/usr/bin/env python3
"""Checked Fabric projection of the brachy -8 source snapshot (LGPL-3.0-only)."""
import hashlib
import json
from pathlib import Path
import re
import shutil
import subprocess
import sys
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / 'build/pinned/modularui-sources.jar'
SHA = '4ed1e3e34dfd658dc856c9d5110b28da3ffb720824333a6f4953df3adb90b116'
PREFIX = 'brachy/modularui/'
SKIP = ('test/', 'integration/emi/', 'integration/jei/', 'integration/rei/',
        'integration/embeddium/', 'core/mixins/emi/', 'core/mixins/jei/',
        'core/mixins/rei/')
SKIP_FILES = {'factory/inventory/CuriosHandler.java',
              'core/mixins/common/CombinedInvWrapperAccessor.java',
              'core/mixins/common/ReloadableServerResourcesMixin.java',
              'core/mixins/common/RegistryFriendlyByteBufMixin.java'}
SKIP_ASSETS = {
    f'assets/modularui/{directory}/{name}.json'
    for directory in ('blockstates', 'models/item') for name in ('machine_block', 'test_block')
} | {'assets/modularui/textures/items/tablet.png'}


def one(s, old, new):
    if s.count(old) != 1:
        raise ValueError(f'expected one occurrence: {old!r}; found {s.count(old)}')
    return s.replace(old, new)


def regex_one(s, pat, new):
    result, n = re.subn(pat, new, s, flags=re.S | re.M)
    if n != 1:
        raise ValueError(f'expected one match: {pat!r}; found {n}')
    return result


def port_common(base):
    def edit(rel, f):
        p = base / rel
        p.write_text(f(p.read_text()))

    def inventory(s):
        s = regex_one(s, r'    @ApiStatus.Internal\n    public static void init\(\) \{.*?(?=    static final Map)',
                      '    @ApiStatus.Internal\n    public static void init() { getAllRegistered(); }\n\n')
        s = one(s, '    public static final CuriosHandler CURIOS = CuriosHandler.INSTANCE;\n\n', '')
        s = one(s, '            if (type instanceof CuriosHandler) continue;\n', '')
        for name in ['brachy.modularui.api.MCHelper', 'brachy.modularui.factory.UIFactories',
                     'brachy.modularui.test.TestItem', 'com.mojang.blaze3d.platform.InputConstants',
                     'net.neoforged.bus.api.SubscribeEvent', 'net.neoforged.neoforge.client.event.InputEvent',
                     'net.neoforged.neoforge.common.NeoForge']:
            s = one(s, f'import {name};\n', '')
        return s

    def registries(s):
        s = one(s, 'import net.neoforged.neoforge.common.conditions.ICondition;\n', '')
        s = one(s, 'implements ICondition.IContext, RegistryAccess.Frozen', 'implements RegistryAccess.Frozen')
        s = one(s, 'private static RegistryAccessContainer current', 'private static volatile RegistryAccessContainer current')
        s = one(s, '    private static ICondition.IContext tagContext = ICondition.IContext.TAGS_INVALID;\n', '')
        s = one(s, 'ICondition.IContext tagContext', 'Void unusedConditionContext')
        s = regex_one(s, r'        if \(tagContext != null\) \{[^}]+\}\n', '')
        return regex_one(s, r'    // region tag context methods.*?(?=    // region registry access methods)', '')

    def config(s):
        names = {'IntValue': 'Integer', 'DoubleValue': 'Double', 'BooleanValue': 'Boolean'}
        defs = []
        for m in re.finditer(r'public static final (\w+(?:<[^>]+>)?) (\w+) = BUILDER\b[\s\S]*?\n\s*\.define(?:InRange|Enum)?\("\w+", ([^\n]+)\);', s):
            typ, name, value = m.groups()
            value = re.sub(r', [-0-9.]+, [-0-9.]+$', '', value).replace('ModularUI.isDev()', 'false')
            param = names.get(typ, typ[typ.index('<') + 1:-1] if '<' in typ else '')
            defs.append(f'    public static final Default<{param}> {name} = new Default<>({value});')
        if len(defs) != 26:
            raise ValueError(f'config defaults count {len(defs)}')
        s = re.sub(r'^import net\.neoforged\.[^;]+;\n', '', s, flags=re.M)
        return regex_one(s, r'    private static final ModConfigSpec.*?(?=    public static int defaultScrollSpeed)',
                         '    // F01 uses snapshot defaults; no config persistence or test/debug overlays.\n'
                         '    public record Default<T>(T get) {\n'
                         '        public int getAsInt() { return ((Number) get).intValue(); }\n'
                         '        public boolean getAsBoolean() { return (Boolean) get; }\n'
                         '    }\n\n' + '\n'.join(defs) + '\n\n'
                         '    public static boolean isLoaded() { return true; }\n\n')

    def sided(s):
        s = one(s, 'import net.neoforged.neoforge.network.connection.ConnectionType;\n', '')
        s = one(s, 'import net.neoforged.neoforge.server.ServerLifecycleHooks;\n', '')
        s = one(s, ', ConnectionType.NEOFORGE', '')
        return one(s, 'ServerLifecycleHooks.getCurrentServer()', 'ModularUI.getMinecraftServer()')

    def lang(s):
        s = one(s, 'import net.neoforged.fml.ModContainer;\n', '')
        s = one(s, 'import net.neoforged.fml.ModList;', 'import net.fabricmc.loader.api.FabricLoader;')
        return regex_one(s, r'        Optional<\? extends ModContainer> container =.*?(?=        return FormattingUtil)',
                         '        var container = FabricLoader.getInstance().getModContainer(namespace);\n'
                         '        if (container.isPresent()) return container.get().getMetadata().getName();\n')

    def viewer(s):
        s = re.sub(r'^import brachy.modularui.integration.(?:emi|jei|rei)\.[^;]+;\n', '', s, flags=re.M)
        return regex_one(s, r'        if \(current == null\) \{.*?        return current;', '        return DUMMY;')

    edit('factory/inventory/InventoryTypes.java', inventory)
    edit('utils/RegistryAccessContainer.java', registries)
    edit('ModularUIConfig.java', config)
    edit('utils/sides/SidedAccessHelper.java', sided)
    edit('utils/LangUtil.java', lang)
    edit('integration/recipeviewer/handlers/RecipeViewerHandler.java', viewer)
    edit('widgets/slot/PlayerSlotGroup.java', lambda s: one(s,
        'slot.getSlotIndex() >= 9 && slot.getSlotIndex() < 36', 'slot.getContainerSlot() >= 9 && slot.getContainerSlot() < 36'))
    edit('value/sync/PanelSyncHandler.java', lambda s: one(one(s,
        'import net.neoforged.neoforge.common.NeoForge;\n', ''), '        NeoForge.EVENT_BUS.post(event);\n', '        BuildPanelEvent.EVENT.invoker().accept(event);\n'))


def port_storage_imports(s):
    s = re.sub(r'net\.neoforged\.neoforge\.items(?:\.wrapper)?\.', 'brachy.modularui.fabric.storage.', s)
    return re.sub(r'net\.neoforged\.neoforge\.fluids(?:\.capability(?:\.templates)?)?\.(FluidStack|IFluidTank|IFluidHandler|FluidTank)\b',
                  r'brachy.modularui.fabric.storage.\1', s)


def port_dist(s):
    # IDE-only localization hint (no runtime behavior).
    s = s.replace('import com.demonwav.mcdev.annotations.Translatable;\n', '').replace('@Translatable ', '')
    s = re.sub(r'(?m)^import net\.neoforged\.api\.distmarker\.OnlyIn;\n', '', s)
    s = re.sub(r'@OnlyIn\(Dist\.(?:CLIENT|DEDICATED_SERVER)\)\s*', '', s)
    if re.search(r'\bDist\b', re.sub(r'^import .*\.Dist;\n', '', s, flags=re.M)):
        s = s.replace('net.neoforged.api.distmarker.Dist', 'net.fabricmc.api.EnvType')
        s = re.sub(r'\bDist\b', 'EnvType', s).replace('EnvType.DEDICATED_SERVER', 'EnvType.SERVER')
        return (s.replace('this.side.isClient()', 'this.side == EnvType.CLIENT')
                 .replace('side.isClient(), side.isDedicatedServer()', 'side == EnvType.CLIENT, side == EnvType.SERVER'))
    return re.sub(r'(?m)^import net\.neoforged\.api\.distmarker\.Dist;\n', '', s)


def main(java, res):
    if hashlib.sha256(SOURCE.read_bytes()).hexdigest() != SHA:
        raise ValueError('unexpected pinned ModularUI sources hash')
    for dest in (java, res):
        # Limit removal to generated trees owned by this project.
        if not dest.is_relative_to(ROOT / 'build') or dest.name not in ('java', 'resources'):
            raise ValueError(f'unsafe output {dest}')
        if dest.exists():
            shutil.rmtree(dest)
    with ZipFile(SOURCE) as snap:
        for name in sorted(snap.namelist()):
            if name.endswith('/'):
                continue
            if name.startswith(PREFIX) and name.endswith('.java'):
                rel = name.removeprefix(PREFIX)
                if rel in SKIP_FILES or rel.startswith(SKIP):
                    continue
                p = java / name
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_text(port_storage_imports(snap.read(name).decode().replace('\r\n', '\n')))
            elif name == 'pack.mcmeta' or (name.startswith('assets/') and name not in SKIP_ASSETS):
                p = res / name
                p.parent.mkdir(parents=True, exist_ok=True)
                p.write_bytes(snap.read(name))
    port_common(java / PREFIX)
    for script in ('port_client.py', 'port_protocol.py', 'port_items.py', 'port_fluids.py', 'port_menus.py'):
        subprocess.run([sys.executable, str(ROOT / 'tools' / script), str(java)], check=True)
    unfinished = []
    for path in sorted(java.rglob('*.java')):
        s = port_dist(path.read_text())
        path.write_text(s)
        unfinished += [f'{path.relative_to(java)}:{i}: {l.strip()}' for i, l in enumerate(s.splitlines(), 1)
                       if 'net.neoforged' in l and not l.lstrip().startswith(('//', '*'))]
    if unfinished:
        raise ValueError('remaining NeoForge symbols:\n' + '\n'.join(unfinished))
    cfg = {
        'required': True, 'minVersion': '0.8', 'package': 'brachy.modularui.core.mixins',
        'compatibilityLevel': 'JAVA_21', 'injectors': {'defaultRequire': 1, 'maxShiftBy': 5},
        'mixins': ['common.AbstractContainerMenuAccessor', 'common.ComponentMixin', 'common.ComponentSerializationMixin',
                   'common.SlotAccessor', 'common.ServerPlayerAccessor', 'common.TextColorMixin', 'common.WorldLoaderMixin'],
        'client': ['client.' + x for x in ('AbstractContainerScreenAccessor', 'AbstractContainerScreenMixin',
                   'AbstractWidgetMixin', 'MinecraftMixin', 'ScreenAccessor', 'StringSplitterAccessor',
                   'ScreenRenderMixin', 'MainTargetStencilMixin', 'RenderTargetStencilMixin',
                   'KeyboardInputMixin', 'MouseInputMixin')],
    }
    (res / 'modularui.mixins.json').write_text(json.dumps(cfg, indent=2) + '\n')
    print(f'Projected {sum(1 for _ in java.rglob("*.java"))} ModularUI sources from sha256 {SHA}')


if __name__ == '__main__':
    main(*(Path(a).resolve() for a in sys.argv[1:]))
