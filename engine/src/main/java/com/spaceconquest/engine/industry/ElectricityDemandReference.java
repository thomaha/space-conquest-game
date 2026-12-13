package com.spaceconquest.engine.industry;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;

/** Contemporary global electricity-use reference used to calibrate modeled end-use demand. */
public record ElectricityDemandReference(double population, double grossGenerationTwh,
                                         double gridAndPlantLossShare, Map<String, Double> endUseShares,
                                         Map<String, Double> generationShares) {
    private static final String RESIDENTIAL = "residential";

    public ElectricityDemandReference {
        endUseShares = Map.copyOf(endUseShares);
        generationShares = generationShares == null ? Map.of() : Map.copyOf(generationShares);
        double shareTotal = endUseShares.values().stream().mapToDouble(Double::doubleValue).sum();
        if (!Double.isFinite(population) || population <= 0 || !Double.isFinite(grossGenerationTwh)
                || grossGenerationTwh <= 0 || !fraction(gridAndPlantLossShare)
                || endUseShares.isEmpty() || endUseShares.values().stream().anyMatch(value -> !fraction(value))
                || Math.abs(shareTotal - 1.0) > 0.001 || !endUseShares.containsKey(RESIDENTIAL)
                || !generationShares.isEmpty() && (generationShares.values().stream().anyMatch(value -> !fraction(value))
                || Math.abs(generationShares.values().stream().mapToDouble(Double::doubleValue).sum() - 1.0) > 0.005))
            throw new IllegalArgumentException("Invalid electricity demand reference");
    }

    /** Average net residential kWh delivered per person per day, before distribution losses. */
    public double residentialKwhPerPersonDay() {
        return kwhPerPersonDay(RESIDENTIAL);
    }

    public double residentialKwPerPerson() { return residentialKwhPerPersonDay() / 24.0; }

    /** Net electricity delivered per person per day for an end-use sector in the reference profile. */
    public double kwhPerPersonDay(String sector) {
        Double share = endUseShares.get(sector);
        if (share == null) throw new IllegalArgumentException("Unknown electricity end-use sector: " + sector);
        return grossGenerationTwh * 1_000_000_000.0 * (1.0 - gridAndPlantLossShare)
                * share / population / 365.0;
    }

    public double kwPerPerson(String sector) { return kwhPerPersonDay(sector) / 24.0; }

    /** Gross average generating capacity required per person, before end-use and grid losses. */
    public double grossAverageKwPerPerson() {
        return grossGenerationTwh * 1_000_000_000.0 / population / (365.0 * 24.0);
    }

    /** Net delivered annual electricity attributed to a sector, in TWh. */
    public double netSectorConsumptionTwh(String sector) {
        Double share = endUseShares.get(sector);
        if (share == null) throw new IllegalArgumentException("Unknown electricity end-use sector: " + sector);
        return grossGenerationTwh * (1.0 - gridAndPlantLossShare) * share;
    }

    /** Gross generation attributed to a sector after distributing reference losses proportionally. */
    public double grossSectorGenerationTwh(String sector) {
        Double share = endUseShares.get(sector);
        if (share == null) throw new IllegalArgumentException("Unknown electricity end-use sector: " + sector);
        return grossGenerationTwh * share;
    }

    /** Average generating capacity attributed to an end-use sector before reference losses, in GW. */
    public double grossAverageSectorSupplyGw(String sector) {
        return grossSectorGenerationTwh(sector) * 1_000.0 / (365.0 * 24.0);
    }

    public double netDeliveredGenerationTwh() {
        return grossGenerationTwh * (1.0 - gridAndPlantLossShare);
    }

    public double annualGridAndPlantLossTwh() {
        return grossGenerationTwh * gridAndPlantLossShare;
    }

    /** Average grid-generation capacity implied by this sector, in GW. */
    public double averageSectorDemandGw(String sector) {
        return netSectorConsumptionTwh(sector) * 1_000.0 / (365.0 * 24.0);
    }

    private static boolean fraction(double value) { return Double.isFinite(value) && value >= 0 && value <= 1; }

    public static ElectricityDemandReference load() { return Loaded.REFERENCE; }

    private static final class Loaded {
        private static final ElectricityDemandReference REFERENCE = read();
        private static ElectricityDemandReference read() {
            try (var input = ElectricityDemandReference.class.getResourceAsStream("/electricity_demand_reference.json")) {
                if (input == null) throw new IOException("Missing electricity demand reference");
                return new ObjectMapper().readValue(input, ElectricityDemandReference.class);
            } catch (IOException failure) { throw new UncheckedIOException(failure); }
        }
    }
}
