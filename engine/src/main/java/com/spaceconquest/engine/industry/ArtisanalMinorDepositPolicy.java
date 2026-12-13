package com.spaceconquest.engine.industry;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;

/** Data-defined finite reserve sizes for shallow or otherwise small artisanal occurrences. */
public record ArtisanalMinorDepositPolicy(int occurrencesPerBody, Map<String, Double> reserveKgByMaterial) {
    public ArtisanalMinorDepositPolicy {
        reserveKgByMaterial = reserveKgByMaterial == null ? Map.of() : Map.copyOf(reserveKgByMaterial);
        if (occurrencesPerBody < 1 || occurrencesPerBody > 20 || reserveKgByMaterial.isEmpty()
                || reserveKgByMaterial.entrySet().stream().anyMatch(entry ->
                entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null
                        || !Double.isFinite(entry.getValue()) || entry.getValue() <= 0))
            throw new IllegalArgumentException("Invalid artisanal minor-deposit reserves");
    }

    public static ArtisanalMinorDepositPolicy load() {
        try (var input = ArtisanalMinorDepositPolicy.class.getResourceAsStream(
                "/artisanal_minor_deposit_policy.json")) {
            if (input == null) throw new IOException("Missing artisanal minor-deposit policy");
            return new ObjectMapper().readValue(input, ArtisanalMinorDepositPolicy.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
