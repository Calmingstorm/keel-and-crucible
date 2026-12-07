package com.gregtechceu.gtceu.fabric.client.model;

import net.minecraft.util.GsonHelper;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

final class MachineModelConditions {

    static final Map<String, String> DEFAULTS = Map.ofEntries(
            Map.entry("recipe_logic_status", "idle"),
            Map.entry("active", "false"),
            Map.entry("working_enabled", "true"),
            Map.entry("is_formed", "false"),
            Map.entry("is_painted", "false"),
            Map.entry("taped", "false"),
            Map.entry("steam_vent", "back"),
            Map.entry("steel", "false"),
            Map.entry("charger_state", "idle"),
            Map.entry("transform_up", "false"),
            Map.entry("fe_to_eu", "false"),
            Map.entry("amp_mode", "1a"),
            Map.entry("hpca_part_damaged", "false"),
            Map.entry("random_tick_mode", "true"),
            Map.entry("has_rotor", "false"),
            Map.entry("rotor_spinning", "false"),
            Map.entry("emissive_rotor", "false"));

    private MachineModelConditions() {}

    static Predicate<Map<String, String>> variant(String key) {
        if (key.isEmpty()) return state -> true;
        Set<String> keys = new HashSet<>();
        List<Predicate<Map<String, String>>> checks = new ArrayList<>();
        for (String term : key.split(",", -1)) {
            String[] pair = term.split("=", -1);
            if (pair.length != 2 || pair[0].isEmpty() || pair[1].isEmpty() || !keys.add(pair[0])) {
                throw new JsonParseException("Invalid machine variant selector: " + key);
            }
            checks.add(state -> pair[1].equals(value(state, pair[0])));
        }
        return combine(checks, true);
    }

    static Predicate<Map<String, String>> multipart(JsonObject when) {
        if (when.isEmpty()) throw new JsonParseException("Empty machine multipart condition");
        for (String operator : List.of("AND", "OR")) {
            if (!when.has(operator)) continue;
            if (when.size() != 1) throw new JsonParseException("Machine multipart " + operator + " must stand alone");
            List<Predicate<Map<String, String>>> checks = new ArrayList<>();
            for (JsonElement term : GsonHelper.getAsJsonArray(when, operator)) {
                checks.add(multipart(GsonHelper.convertToJsonObject(term, operator)));
            }
            if (checks.isEmpty()) throw new JsonParseException("Empty machine multipart " + operator);
            return combine(checks, operator.equals("AND"));
        }
        List<Predicate<Map<String, String>>> checks = new ArrayList<>();
        for (var entry : when.entrySet()) {
            String serialized = GsonHelper.convertToString(entry.getValue(), entry.getKey());
            boolean invert = serialized.startsWith("!");
            List<String> options = Arrays.stream((invert ? serialized.substring(1) : serialized).split("\\|", -1))
                    .filter(option -> !option.isEmpty()).toList();
            if (options.isEmpty()) throw new JsonParseException("Empty machine multipart property: " + entry.getKey());
            checks.add(state -> {
                String actual = value(state, entry.getKey());
                return actual != null && options.contains(actual) != invert;
            });
        }
        return combine(checks, true);
    }

    private static Predicate<Map<String, String>> combine(List<Predicate<Map<String, String>>> checks, boolean all) {
        if (checks.size() == 1) return checks.getFirst();
        return state -> {
            for (var check : checks) {
                if (check.test(state) != all) return !all;
            }
            return all;
        };
    }

    private static String value(Map<String, String> state, String key) {
        return state.getOrDefault(key, DEFAULTS.get(key));
    }
}
