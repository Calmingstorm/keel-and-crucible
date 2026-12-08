#!/usr/bin/env python3
"""Project the dependency-closed native GT item component declarations."""

import argparse
import json
import re
from pathlib import Path

from project import REPO, Reject, git, output_path, publish, read_regular, sha


PIN = 'd57b438ce119d802f69c3af4895a7d3d0fb80885'
JAVA = 'src/main/java/'
PACKAGE = 'com/gregtechceu/gtceu/'
SOURCE = PACKAGE + 'common/data/item/GTDataComponents.java'
SOURCE_SHA = '20f43a8345414b587a10b8aa64c2bc811ad69f409701ebd2c9bd71bd9b51fb64'
DEPENDENCIES = (
    'api/GTValues.java', 'api/item/datacomponents/CreativeMachineInfo.java',
    'api/item/datacomponents/SimpleEnergyContent.java', 'common/item/datacomponents/DataItem.java',
    'utils/GlobalPosWithRot.java',
)
ADMITTED = frozenset('''
    disallow_container_item relocate_mined_blocks relocate_mob_drops active item_material module_energy_credit
    netherite_plated fly_mode data_item scanner_mode circuit_config energy_content data_copy_pos data_copy_tag
    computer_monitor_cover_p image_module_url monitor_target ender_redstone_link_transmitter_uuid placeholder_uuid
    creative_machine_info taped lighter_open
'''.split())
DECLARATION = re.compile(
    r'public static final DeferredHolder<DataComponentType<\?>, DataComponentType<(\w+)>> (\w+)\s*=\s*'
    r'DATA_COMPONENTS\s*\.registerComponentType\("([a-z_]+)",\s*(builder -> [^;]+)\);')


def derive(repo):
    inputs = {}

    def native(path):
        source = JAVA + path
        raw = git(repo, 'cat-file', 'blob', f'{PIN}:{source}')
        if (git(repo, 'ls-tree', 'HEAD', '--', source) != git(repo, 'ls-tree', PIN, '--', source)
                or git(repo, 'diff', '--cached', PIN, '--', source)
                or read_regular(repo, Path(source)) != raw):
            raise Reject(f'Native component input drift: {source}')
        inputs[source] = sha(raw)
        return raw

    source = native(SOURCE)
    if sha(source) != SOURCE_SHA:
        raise Reject('Native GTDataComponents changed; review linked value types and codec replacements')
    rows = [m.groups() for m in DECLARATION.finditer(source.decode()) if m[3] in ADMITTED]
    if len(rows) != len(ADMITTED) or {row[2] for row in rows} != ADMITTED:
        raise Reject('Unexpected component declaration inventory')

    text = '''package com.gregtechceu.gtceu.common.data.item;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.item.datacomponents.CreativeMachineInfo;
import com.gregtechceu.gtceu.api.item.datacomponents.SimpleEnergyContent;
import com.gregtechceu.gtceu.common.item.datacomponents.DataItem;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;
import com.gregtechceu.gtceu.utils.GlobalPosWithRot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Unit;
import net.minecraft.world.item.component.CustomData;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;

import java.util.UUID;
import java.util.function.UnaryOperator;

public final class GTDataComponents {

    private static final StreamCodec<ByteBuf, Unit> UNIT_STREAM_CODEC = StreamCodec.unit(Unit.INSTANCE);
'''
    for value, field, name, builder in rows:
        # Native ArmorUtils.CREDITS_PER_EU is the same GTValues.M constant.
        builder = builder.replace('ArmorUtils.CREDITS_PER_EU', 'GTValues.M')
        builder = re.sub(r'\s+', ' ', builder)
        builder = builder.replace(' .', '.')
        if name == 'item_material':
            native_builder = ('builder -> builder.persistent(GTRegistries.MATERIALS.byNameCodec())'
                              '.networkSynchronized(ByteBufCodecs.registry(GTRegistries.Keys.MATERIAL))')
            if builder != native_builder:
                raise Reject('Native material component codecs differ')
            builder = 'builder -> builder.persistent(Material.CODEC).networkSynchronized(Material.STREAM_CODEC)'
        text += f'''    public static final FabricRegistrations.Entry<DataComponentType<?>, DataComponentType<{value}>> {field} =
            register("{name}", {builder});
'''
    text += '''
    private GTDataComponents() {}

    private static <T> FabricRegistrations.Entry<DataComponentType<?>, DataComponentType<T>> register(
            String name, UnaryOperator<DataComponentType.Builder<T>> builder) {
        return FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.DATA_COMPONENT_TYPE, name,
                () -> builder.apply(DataComponentType.builder()).build());
    }

    public static void init() {}
}
'''

    def notice(path):
        return f'// Projected from {JAVA}{path}; LGPL-3.0, see LICENSE.\n'.encode()

    projected = {'java/' + SOURCE: notice(SOURCE) + text.encode()}
    for path in (PACKAGE + dependency for dependency in DEPENDENCIES):
        projected['java/' + path] = notice(path) + native(path)
    projected['ledger.json'] = (json.dumps({'native': PIN, 'inputs': inputs,
        'admitted': [name for _, _, name, _ in rows],
        'outputs': {name: sha(raw) for name, raw in projected.items()}}, indent=2) + '\n').encode()
    return projected


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', required=True, type=Path)
    args = parser.parse_args()
    try:
        result = derive(REPO)
        print(f'Component projection: {publish(output_path(args.out), result)} {len(ADMITTED)} native components')
    except (Reject, ValueError, KeyError, OSError) as exc:
        parser.exit(2, f'Component projection failed: {exc}\n')
