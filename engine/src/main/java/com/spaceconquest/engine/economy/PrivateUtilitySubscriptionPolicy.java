package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/** Identifies utility processes whose private operators recover operating costs from subscribers. */
public record PrivateUtilitySubscriptionPolicy(double householdPayerShare,
                                               List<String> providerApplicationIds) {
    public PrivateUtilitySubscriptionPolicy {
        providerApplicationIds = providerApplicationIds == null ? List.of() : List.copyOf(providerApplicationIds);
        if (!Double.isFinite(householdPayerShare) || householdPayerShare < 0 || householdPayerShare > 1
                || providerApplicationIds.isEmpty() || providerApplicationIds.stream()
                .anyMatch(id -> id == null || id.isBlank()))
            throw new IllegalArgumentException("Invalid private utility subscription policy");
    }

    public boolean isProvider(String applicationId) {
        return applicationId != null && providerApplicationIds.contains(applicationId);
    }

    public static PrivateUtilitySubscriptionPolicy load() { return Loaded.VALUE; }

    private static PrivateUtilitySubscriptionPolicy read() {
        try (var input = PrivateUtilitySubscriptionPolicy.class
                .getResourceAsStream("/private_utility_subscription_policy.json")) {
            if (input == null) throw new IOException("Missing private utility subscription policy");
            return new ObjectMapper().readValue(input, PrivateUtilitySubscriptionPolicy.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static final class Loaded { private static final PrivateUtilitySubscriptionPolicy VALUE = read(); }
}
