package com.spaceconquest.engine.scenario;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.economy.*;
import com.spaceconquest.engine.industry.*;
import java.io.*;
import java.util.*;

/** Existing private possessions at campaign creation, separate from market stock and ongoing income. */
public record StartingHouseholdEndowment(Map<String, Double> ownershipFractions) {
    public StartingHouseholdEndowment {
        ownershipFractions = Map.copyOf(ownershipFractions);
        if (!ownershipFractions.keySet().equals(HouseholdDemandPolicy.load().durables().keySet())
                || ownershipFractions.values().stream().anyMatch(v -> !Double.isFinite(v) || v < 0 || v > 1))
            throw new IllegalArgumentException("Invalid starting household ownership fractions");
    }

    public HouseholdDurables possessions(String profession, long headcount) {
        var policy = HouseholdDemandPolicy.load();
        var lots = new ArrayList<OreLot>();
        policy.needs(profession, headcount).materialsKg().forEach((id, daily) -> {
            double kg = daily * policy.durables().get(id).serviceLifeDays() * ownershipFractions.get(id);
            if (kg > 0) lots.add(new OreLot(id, "starting_household:" + id, kg, OreAssay.standard(id)));
        });
        return HouseholdDurables.empty().acquired(new OreInventory(lots));
    }

    public static StartingHouseholdEndowment load() { return Loaded.VALUE; }
    private static final class Loaded {
        static final StartingHouseholdEndowment VALUE = read();
        private static StartingHouseholdEndowment read() {
            try (var input = StartingHouseholdEndowment.class.getResourceAsStream("/starting_household_endowment.json")) {
                if (input == null) throw new IOException("Missing starting household endowment");
                return new ObjectMapper().readValue(input, StartingHouseholdEndowment.class);
            } catch (IOException failure) { throw new UncheckedIOException(failure); }
        }
    }
}
