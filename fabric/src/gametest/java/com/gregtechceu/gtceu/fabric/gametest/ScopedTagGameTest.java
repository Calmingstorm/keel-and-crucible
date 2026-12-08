package com.gregtechceu.gtceu.fabric.gametest;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

import java.util.List;

/** Required in ordinary CI, without staging or reloading any test pack. */
public final class ScopedTagGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void optionalAbsentTags(GameTestHelper helper) {
        for (String mod : List.of("elevatorid", "enderio", "rftoolsutility", "travelanchors")) {
            helper.assertTrue(!FabricLoader.getInstance().isModLoaded(mod), "Optional mod is present: " + mod);
        }
        var registries = helper.getLevel().registryAccess();
        assertTag(helper, registries.registryOrThrow(Registries.BLOCK), "gtceu:cleanroom_floors", List.of());
        var entities = registries.registryOrThrow(Registries.ENTITY_TYPE);
        assertTag(helper, entities, "c:iron_golems", List.of("minecraft:iron_golem"));
        assertTag(helper, entities, "c:spiders", List.of("minecraft:spider", "minecraft:cave_spider"));
        helper.succeed();
    }

    private static <T> void assertTag(GameTestHelper helper, Registry<T> registry, String name, List<String> expected) {
        TagKey<T> key = TagKey.create(registry.key(), ResourceLocation.parse(name));
        var named = registry.getTag(key);
        helper.assertTrue(named.isPresent(), "Live tag key absent: " + name);
        var actual = named.orElseThrow().stream().map(holder -> {
            var entryKey = holder.unwrapKey().orElseThrow();
            helper.assertTrue(holder.isBound() && registry.getHolder(entryKey).orElseThrow() == holder,
                    "Tag member is not the registry's bound holder: " + entryKey);
            return entryKey.location().toString();
        }).toList();
        helper.assertTrue(expected.equals(actual), name + " expected " + expected + ", got " + actual);
    }
}
