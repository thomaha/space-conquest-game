package com.spaceconquest.engine.industry;

import java.util.Map;

/** Data-defined electrical energy required to create each listed output material. */
public record EnergyMaterialConversion(Map<String, Double> energyKwhPerOutputKg) {
    public EnergyMaterialConversion {
        energyKwhPerOutputKg = Map.copyOf(energyKwhPerOutputKg);
        if (energyKwhPerOutputKg.isEmpty() || energyKwhPerOutputKg.entrySet().stream().anyMatch(entry ->
                entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null
                        || !Double.isFinite(entry.getValue()) || entry.getValue() <= 0))
            throw new IllegalArgumentException("Energy conversion requires positive energy per output material mass");
    }

    public double requiredEnergyKwh(Map<String, Double> outputsKg) {
        double required = 0;
        for (var conversion : energyKwhPerOutputKg.entrySet()) {
            Double outputKg = outputsKg.get(conversion.getKey());
            if (outputKg == null || !Double.isFinite(outputKg) || outputKg <= 0)
                throw new IllegalArgumentException("Energy-converted material must be a positive recipe output: " + conversion.getKey());
            required += outputKg * conversion.getValue();
        }
        return required;
    }
}
