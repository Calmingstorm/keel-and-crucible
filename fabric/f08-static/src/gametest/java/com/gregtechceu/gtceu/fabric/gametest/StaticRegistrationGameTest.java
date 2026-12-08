package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.api.data.DimensionMarker;
import com.gregtechceu.gtceu.api.sound.CustomSoundEntry;
import com.gregtechceu.gtceu.common.data.GTDimensionMarkers;
import com.gregtechceu.gtceu.common.data.GTSoundEntries;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations.Entry;
import com.gregtechceu.gtceu.fabric.registry.FabricSounds;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootTable;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.Files;

public final class StaticRegistrationGameTest implements FabricGameTest {

    @GameTest(template = EMPTY_STRUCTURE)
    public void productionSounds(GameTestHelper helper) throws IOException {
        var mod = FabricLoader.getInstance().getModContainer("gtceu").orElseThrow();
        JsonObject expected;
        try (var reader = Files.newBufferedReader(mod.findPath("assets/gtceu/sounds.json").orElseThrow())) {
            expected = JsonParser.parseReader(reader).getAsJsonObject();
        }
        helper.assertTrue(FabricSounds.REGISTRY.size() == 39 &&
                GTSoundEntries.FORGE_HAMMER.holder() == FabricSounds.REGISTRY.getHolderOrThrow(
                        GTSoundEntries.FORGE_HAMMER.key()), "Missing registered GT sounds or registry holder");
        var sounds = new JsonObject();
        int nextId = 0;
        int nextEventId = BuiltInRegistries.SOUND_EVENT.getId(GTSoundEntries.FORGE_HAMMER.get().getMainEvent());
        for (var sound : FabricSounds.REGISTRY) {
            var id = sound.getId();
            var event = sound.getMainEvent();
            helper.assertTrue(sound instanceof CustomSoundEntry && event.getLocation().equals(id) &&
                    BuiltInRegistries.SOUND_EVENT.get(id) == event, "Wrong sound event for " + id);
            helper.assertTrue(FabricSounds.REGISTRY.getId(sound) == nextId++ &&
                    BuiltInRegistries.SOUND_EVENT.getId(event) == nextEventId++, "Wrong registration order for " + id);
            helper.assertTrue(mod.findPath("assets/gtceu/sounds/" + id.getPath() + ".ogg").isPresent(),
                    "Missing audio for " + id);
            sound.write(sounds);
        }
        helper.assertTrue(sounds.equals(expected), "Live SoundEntry definitions differ from packaged sounds.json");
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void productionDimensionMarkers(GameTestHelper helper) {
        helper.assertTrue(GTDimensionMarkers.REGISTRY.size() == 3, "Unexpected number of dimension markers");
        assertMarker(helper, 0, "overworld", GTDimensionMarkers.OVERWORLD, GTDimensionMarkers.OVERWORLD_MARKER);
        assertMarker(helper, 1, "nether", GTDimensionMarkers.NETHER, GTDimensionMarkers.NETHER_MARKER);
        assertMarker(helper, 2, "end", GTDimensionMarkers.END, GTDimensionMarkers.END_MARKER);

        // Native marker API is independently useful: laziness, icon replacement, and custom names.
        var customName = Component.literal("Marker test");
        var custom = new DimensionMarker(3, () -> Items.STONE, customName);
        var original = custom.getIcon();
        helper.assertTrue(original == custom.getIcon() && original.is(Items.STONE) &&
                customName.equals(original.get(DataComponents.ITEM_NAME)), "Marker failed to memoize its named icon");
        custom.setIcon(() -> Items.DIRT);
        helper.assertTrue(custom.getIcon() != original && custom.getIcon().is(Items.DIRT) &&
                customName.equals(custom.getIcon().get(DataComponents.ITEM_NAME)), "Marker failed to replace icon");
        helper.succeed();
    }

    private static void assertMarker(GameTestHelper helper, int rawId, String path,
                                     Entry<DimensionMarker, DimensionMarker> entry, Entry<Block, Block> icon) {
        var marker = entry.get();
        var block = icon.get();
        var stack = marker.getIcon();
        helper.assertTrue(entry.key().location().toString().equals("minecraft:" + path) &&
                entry.holder() == GTDimensionMarkers.REGISTRY.getHolderOrThrow(entry.key()) &&
                GTDimensionMarkers.REGISTRY.getId(marker) == rawId, "Wrong registered marker: " + path);
        helper.assertTrue(marker.getTier() == 0 && marker.getOverrideName() == null && stack.is(block.asItem()) &&
                stack.getItem() instanceof BlockItem item && item.getBlock() == block &&
                BuiltInRegistries.ITEM.get(icon.key().location()) == item &&
                icon.holder() == BuiltInRegistries.BLOCK.getHolderOrThrow(icon.key()), "Wrong icon for " + path);
        var pos = new BlockPos(rawId, 2, 0);
        helper.setBlock(pos, block.defaultBlockState());
        helper.assertBlockPresent(block, pos);
        var loot = helper.getLevel().getServer().reloadableRegistries().getLootTable(block.getLootTable());
        helper.assertTrue(loot != LootTable.EMPTY, "No native block loot table for " + icon.key().location());
    }
}
