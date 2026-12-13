package com.spaceconquest.engine.governance;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.GameState;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

/** Definitions and defaults for player-selectable empire policies. */
public final class EmpirePolicyCatalog {
    public record Option(String id, String nameFieldId, String descriptionFieldId,
                         Map<String, Boolean> effects, Map<String, Double> values) {
        public Option {
            effects = effects == null ? Map.of() : Map.copyOf(effects);
            values = values == null ? Map.of() : Map.copyOf(values);
        }
    }
    public record Definition(String id, String nameFieldId, String descriptionFieldId,
                             String defaultOptionId, List<Option> options) {
        public Definition { options = options == null ? List.of() : List.copyOf(options); }
        public boolean hasOption(String optionId) {
            return options.stream().anyMatch(option -> option.id().equals(optionId));
        }
    }
    private record Catalog(List<Definition> policies) {
        private Catalog { policies = policies == null ? List.of() : List.copyOf(policies); }
    }

    private static final Catalog CATALOG = load();
    private EmpirePolicyCatalog() {}

    public static List<Definition> all() { return CATALOG.policies(); }
    public static Definition find(String policyId) {
        return CATALOG.policies().stream().filter(policy -> policy.id().equals(policyId)).findFirst().orElse(null);
    }
    public static boolean isValid(String policyId, String optionId) {
        Definition definition = find(policyId);
        return definition != null && definition.hasOption(optionId);
    }
    public static String selectedOption(GameState state, String empireId, String policyId) {
        Definition definition = find(policyId);
        if (definition == null) return null;
        return state.empirePolicySettings().stream()
                .filter(setting -> setting.empireId().equals(empireId) && setting.policyId().equals(policyId))
                .map(EmpirePolicySetting::optionId).findFirst().orElse(definition.defaultOptionId());
    }
    public static boolean selectedEffect(GameState state, String empireId, String policyId, String effectId) {
        String optionId = selectedOption(state, empireId, policyId);
        Definition definition = find(policyId);
        if (optionId == null || definition == null || effectId == null) return false;
        return definition.options().stream().filter(option -> option.id().equals(optionId)).findFirst()
                .map(option -> option.effects().getOrDefault(effectId, false)).orElse(false);
    }
    public static double selectedValue(GameState state, String empireId, String policyId,
                                       String valueId, double fallback) {
        String optionId = selectedOption(state, empireId, policyId);
        Definition definition = find(policyId);
        if (optionId == null || definition == null || valueId == null) return fallback;
        return definition.options().stream().filter(option -> option.id().equals(optionId)).findFirst()
                .map(option -> option.values().getOrDefault(valueId, fallback)).orElse(fallback);
    }
    public static void validateSettings(List<EmpirePolicySetting> settings, Set<String> empireIds) {
        record PolicyKey(String empireId, String policyId) {}
        Set<PolicyKey> seen = new HashSet<>();
        for (EmpirePolicySetting setting : settings) {
            if (!empireIds.contains(setting.empireId()))
                throw new IllegalArgumentException("Empire policy setting references an unknown empire: " + setting.empireId());
            if (!isValid(setting.policyId(), setting.optionId()))
                throw new IllegalArgumentException("Unknown empire policy option: " + setting.policyId());
            if (!seen.add(new PolicyKey(setting.empireId(), setting.policyId())))
                throw new IllegalArgumentException("Duplicate setting for empire policy: " + setting.policyId());
        }
    }

    private static Catalog load() {
        try (var input = EmpirePolicyCatalog.class.getResourceAsStream("/empire_policies.json")) {
            if (input == null) throw new IOException("Missing empire policy catalog");
            Catalog catalog = new ObjectMapper().readValue(input, Catalog.class);
            validate(catalog);
            return catalog;
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot load empire policy catalog", failure);
        }
    }

    private static void validate(Catalog catalog) {
        Set<String> policyIds = new HashSet<>();
        for (Definition policy : catalog.policies()) {
            if (policy.id() == null || policy.id().isBlank() || !policyIds.add(policy.id())
                    || policy.nameFieldId() == null || policy.descriptionFieldId() == null
                    || policy.options().isEmpty()) throw new IllegalArgumentException("Invalid empire policy definition");
            Set<String> optionIds = new HashSet<>();
            for (Option option : policy.options()) {
                if (option.id() == null || option.id().isBlank() || !optionIds.add(option.id())
                        || option.nameFieldId() == null || option.descriptionFieldId() == null)
                    throw new IllegalArgumentException("Invalid empire policy option: " + policy.id());
                if (option.effects().entrySet().stream().anyMatch(effect -> effect.getKey() == null
                        || effect.getKey().isBlank() || effect.getValue() == null))
                    throw new IllegalArgumentException("Invalid empire policy effect: " + policy.id());
                if (option.values().entrySet().stream().anyMatch(value -> value.getKey() == null
                        || value.getKey().isBlank() || value.getValue() == null || !Double.isFinite(value.getValue())))
                    throw new IllegalArgumentException("Invalid empire policy value: " + policy.id());
            }
            if (!optionIds.contains(policy.defaultOptionId()))
                throw new IllegalArgumentException("Invalid default option for empire policy: " + policy.id());
        }
    }
}
