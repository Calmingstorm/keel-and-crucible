package com.gregtechceu.gtceu.api.recipe.chance.logic;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.content.ContentModifier;
import com.gregtechceu.gtceu.api.registry.GTRegistries;

import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.RegisterEvent;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Policies for rolling a capability's chanced contents. */
public abstract class ChanceLogic {

    public static final DeferredHolder<ChanceLogic, ChanceLogic> OR = holder("or");
    public static final DeferredHolder<ChanceLogic, ChanceLogic> AND = holder("and");
    @Deprecated
    public static final DeferredHolder<ChanceLogic, ChanceLogic> FIRST = holder("first");
    public static final DeferredHolder<ChanceLogic, ChanceLogic> XOR = holder("xor");
    public static final DeferredHolder<ChanceLogic, ChanceLogic> NONE = holder("none");

    private static final RandomSource RNG = RandomSource.createThreadSafe();

    private static DeferredHolder<ChanceLogic, ChanceLogic> holder(String name) {
        return DeferredHolder.create(GTRegistries.Keys.CHANCE_LOGIC, GTCEu.id(name));
    }

    public static void register(RegisterEvent event) {
        event.register(GTRegistries.Keys.CHANCE_LOGIC, helper -> {
            helper.register(OR.getId(), new Policy("or", ChanceLogic::rollAny));
            helper.register(AND.getId(), new Policy("and", (cap, entries, cache, times) ->
                    rollInOrder(entries, cache, times, false)));
            helper.register(FIRST.getId(), new Policy("first", (cap, entries, cache, times) ->
                    rollInOrder(entries, cache, times, true)));
            helper.register(XOR.getId(), new Policy("xor", ChanceLogic::rollWeighted));
            helper.register(NONE.getId(), new Policy("none", (cap, entries, cache, times) -> List.of()));
        });
    }

    public static int getMaxChancedValue() {
        return 10_000;
    }

    public abstract Component getTranslation();

    public abstract List<Content> roll(RecipeCapability<?> capability, List<Content> entries,
                                       @Nullable Object2IntMap<?> cache, int times);

    public List<Content> roll(RecipeCapability<?> capability, List<Content> entries, int times) {
        return roll(capability, entries, null, times);
    }

    private static List<Content> rollAny(RecipeCapability<?> capability, List<Content> entries,
                                         @Nullable Object2IntMap<?> cache, int times) {
        List<Content> result = new ArrayList<>();
        for (Content entry : entries) {
            int max = entry.maxChance();
            long total = (long) times * entry.chance();
            long guaranteed = total / max;
            if (guaranteed > 0) result.add(entry.copyChanced(capability, ContentModifier.multiplier(guaranteed)));
            int chance = (int) (total % max);
            int cached = cachedChance(entry, cache);
            long roll = (long) chance + cached;
            while (roll >= max) {
                result.add(entry);
                roll -= max;
                chance -= max;
            }
            updateCache(entry, cache, chance / 2 + cached);
        }
        return List.copyOf(result);
    }

    private static List<Content> rollInOrder(List<Content> entries, @Nullable Object2IntMap<?> cache, int times,
                                             boolean first) {
        List<Content> result = new ArrayList<>();
        for (int i = 0; i < times; i++) {
            boolean all = true;
            for (Content entry : entries) {
                boolean passed = rollStep(entry, cache, entry.maxChance());
                if (first && passed) {
                    result.add(entry);
                    break;
                }
                if (!first && !passed) {
                    all = false;
                    break;
                }
            }
            if (!first && all) result.addAll(entries);
        }
        return List.copyOf(result);
    }

    private static List<Content> rollWeighted(RecipeCapability<?> capability, List<Content> entries,
                                              @Nullable Object2IntMap<?> cache, int times) {
        if (entries.isEmpty()) return List.of();
        int max = getMaxChancedValue();
        int[] weights = new int[entries.size()];
        long total = 0;
        for (int i = 0; i < entries.size(); i++) {
            Content entry = entries.get(i);
            weights[i] = entry.maxChance() == max ? entry.chance() :
                    (int) ((entry.chance() / (float) entry.maxChance()) * max);
            total += weights[i];
        }
        List<Content> normalized = new ArrayList<>(entries.size());
        int remainder = max;
        for (int i = 0; i < entries.size(); i++) {
            int chance = total == max ? weights[i] : i == entries.size() - 1 ? remainder :
                    (int) (weights[i] * ((float) max / total));
            normalized.add(new Content(entries.get(i).content(), chance, max));
            remainder -= chance;
        }

        List<Content> result = new ArrayList<>();
        int remaining = times;
        if (times > 1) {
            for (Content entry : normalized) {
                int guaranteed = (int) ((long) times * entry.chance() / max);
                if (guaranteed > 0) {
                    result.add(entry.copyChanced(capability, ContentModifier.multiplier(guaranteed)));
                    remaining -= guaranteed;
                }
            }
        }
        for (int i = 0; i < remaining; i++) {
            int threshold = max;
            for (Content entry : normalized) {
                if (rollStep(entry, cache, threshold)) {
                    result.add(entry);
                    break;
                }
                threshold -= entry.chance();
            }
        }
        return List.copyOf(result);
    }

    private static boolean rollStep(Content entry, @Nullable Object2IntMap<?> cache, int threshold) {
        int cached = cachedChance(entry, cache);
        int chance = entry.chance();
        boolean passed = (long) chance + cached >= threshold;
        updateCache(entry, cache, (passed ? chance - threshold : chance) / 2 + cached);
        return passed;
    }

    private static int cachedChance(Content entry, @Nullable Object2IntMap<?> cache) {
        return cache != null && cache.containsKey(entry.content()) ? cache.getInt(entry.content()) :
                RNG.nextInt(entry.maxChance());
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static void updateCache(Content entry, @Nullable Object2IntMap<?> cache, int chance) {
        if (cache != null) ((Object2IntMap) cache).put(entry.content(), chance);
    }

    @FunctionalInterface
    private interface Roller {
        List<Content> roll(RecipeCapability<?> capability, List<Content> entries, @Nullable Object2IntMap<?> cache,
                           int times);
    }

    private static final class Policy extends ChanceLogic {
        private final String name;
        private final Roller roller;

        private Policy(String name, Roller roller) {
            this.name = name;
            this.roller = roller;
        }

        @Override
        public Component getTranslation() {
            return Component.translatable("gtceu.chance_logic." + name);
        }

        @Override
        public List<Content> roll(RecipeCapability<?> capability, List<Content> entries,
                                  @Nullable Object2IntMap<?> cache, int times) {
            return times <= 0 ? List.of() : roller.roll(capability, entries, cache, times);
        }

        @Override
        public String toString() {
            return "ChanceLogic{" + name + "}";
        }
    }
}
