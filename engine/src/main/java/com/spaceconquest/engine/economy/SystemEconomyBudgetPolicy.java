package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;

/** Scenario-independent baseline for per-resident public budget defaults. */
public record SystemEconomyBudgetPolicy(double defaultDailyCreditsPerResident) {
    public SystemEconomyBudgetPolicy {
        if (!Double.isFinite(defaultDailyCreditsPerResident) || defaultDailyCreditsPerResident < 0)
            throw new IllegalArgumentException("Invalid per-resident public budget default");
    }

    public static SystemEconomyBudgetPolicy load() { return Loaded.VALUE; }

    private static final class Loaded {
        private static final SystemEconomyBudgetPolicy VALUE = read();

        private static SystemEconomyBudgetPolicy read() {
            try (var input = SystemEconomyBudgetPolicy.class.getResourceAsStream("/system_economy_budget_policy.json")) {
                if (input == null) throw new IOException("Missing system economy budget policy");
                return new ObjectMapper().readValue(input, SystemEconomyBudgetPolicy.class);
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }
}
