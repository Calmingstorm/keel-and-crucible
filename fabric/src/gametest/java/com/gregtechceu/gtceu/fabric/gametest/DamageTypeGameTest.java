package com.gregtechceu.gtceu.fabric.gametest;

import com.gregtechceu.gtceu.common.data.GTDamageTypes;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageEffects;
import net.minecraft.world.damagesource.DamageScaling;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class DamageTypeGameTest implements FabricGameTest {

    private static final Map<String, ResourceKey<DamageType>> CORE = Map.of(
            "chemical", GTDamageTypes.CHEMICAL, "electric", GTDamageTypes.ELECTRIC, "heat", GTDamageTypes.HEAT,
            "radiation", GTDamageTypes.RADIATION, "turbine", GTDamageTypes.TURBINE);
    private static final Set<String> MEDICAL = Set.of(
            "medical_condition/arsenicosis", "medical_condition/asbestosis", "medical_condition/carbon_monoxide_poisoning",
            "medical_condition/carcinogen", "medical_condition/chemical_burns", "medical_condition/irritant",
            "medical_condition/methanol_poisoning", "medical_condition/nausea", "medical_condition/none",
            "medical_condition/poison", "medical_condition/weak_poison");

    @GameTest(template = EMPTY_STRUCTURE)
    public void nativeDefinitions(GameTestHelper helper) {
        var level = helper.getLevel();
        var registry = level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
        Set<String> expected = new HashSet<>(MEDICAL);
        expected.addAll(CORE.keySet());
        var actual = registry.keySet().stream().filter(id -> id.getNamespace().equals("gtceu"))
                .map(ResourceLocation::getPath).collect(Collectors.toSet());
        helper.assertTrue(expected.equals(actual), "Unexpected GT damage type IDs: " + actual);
        for (String path : expected) {
            var key = ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath("gtceu", path));
            var holder = registry.getHolderOrThrow(key);
            helper.assertTrue(holder.isBound(), "Unbound damage type: " + key);
            if (CORE.containsKey(path)) {
                helper.assertTrue(CORE.get(path).equals(key), "Wrong native ResourceKey: " + key);
            }
            var source = new DamageSource(registry.getHolderOrThrow(CORE.getOrDefault(path, key)));
            helper.assertTrue(source.typeHolder() == holder && source.is(key), "Wrong DamageSource type: " + key);
            var value = source.type();
            helper.assertTrue(value.msgId().equals("gtceu." + path.replace('/', '.')), "Wrong message ID: " + key);
            var scaling = MEDICAL.contains(path) ? DamageScaling.NEVER : DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER;
            helper.assertTrue(value.scaling() == scaling, "Wrong damage scaling: " + key);
            var effect = path.equals("heat") ? DamageEffects.BURNING : DamageEffects.HURT;
            helper.assertTrue(value.effects() == effect, "Wrong damage effects: " + key);
            helper.assertTrue(value.exhaustion() == 0.0F, "Wrong damage exhaustion: " + key);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void vanillaTagMembership(GameTestHelper helper) {
        Set<String> bypassesArmor = new HashSet<>(MEDICAL);
        bypassesArmor.addAll(Set.of("chemical", "heat", "radiation", "turbine"));
        assertTag(helper, DamageTypeTags.BYPASSES_ARMOR, bypassesArmor);
        assertTag(helper, DamageTypeTags.IS_FIRE, Set.of("heat"));
        assertTag(helper, DamageTypeTags.IS_LIGHTNING, Set.of("electric"));
        assertTag(helper, DamageTypeTags.WITHER_IMMUNE_TO, Set.of("radiation"));
        helper.succeed();
    }

    private static void assertTag(GameTestHelper helper, TagKey<DamageType> tag, Set<String> expected) {
        var registry = helper.getLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE);
        var named = registry.getTag(tag);
        helper.assertTrue(named.isPresent(), "Missing live damage tag: " + tag.location());
        var actual = named.orElseThrow().stream().map(holder -> {
            var key = holder.unwrapKey().orElseThrow();
            helper.assertTrue(holder.isBound() && registry.getHolderOrThrow(key) == holder, "Invalid tag holder: " + key);
            return key.location();
        }).toList();
        helper.assertTrue(actual.stream().anyMatch(id -> id.getNamespace().equals("minecraft")),
                "Native contribution replaced the vanilla tag: " + tag.location());
        var gtMembers = actual.stream().filter(id -> id.getNamespace().equals("gtceu"))
                .map(ResourceLocation::getPath).collect(Collectors.toSet());
        helper.assertTrue(expected.equals(gtMembers), tag.location() + " expected " + expected + ", got " + gtMembers);
    }
}
