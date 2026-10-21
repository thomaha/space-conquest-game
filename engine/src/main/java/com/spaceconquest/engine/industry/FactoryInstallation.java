package com.spaceconquest.engine.industry;

import java.util.*;

/** Captured sophistication, independent capacity and physical machinery retained at the facility. */
public record FactoryInstallation(int sophistication, int size, List<Machine> machinery, List<Machine> retiredMachinery) {
    public record Machine(String materialId, String type, int level, double kg, java.util.Map<String, Double> recoveryOutputsKgPerInputKg) {
        public Machine(String materialId, String type, int level, double kg) {
            this(materialId, type, level, kg, java.util.Map.of());
        }
        public Machine {
            recoveryOutputsKgPerInputKg = recoveryOutputsKgPerInputKg == null ? java.util.Map.of() : java.util.Map.copyOf(recoveryOutputsKgPerInputKg);
            if (materialId == null || materialId.isBlank() || type == null || type.isBlank() || level < 0 || !Double.isFinite(kg) || kg <= 0)
                throw new IllegalArgumentException("Invalid installed machine receipt");
            if (recoveryOutputsKgPerInputKg.entrySet().stream().anyMatch(e -> e.getKey().isBlank()
                    || !Double.isFinite(e.getValue()) || e.getValue() <= 0))
                throw new IllegalArgumentException("Invalid installed machine recovery receipt");
        }
    }
    public FactoryInstallation {
        machinery = List.copyOf(machinery); retiredMachinery = List.copyOf(retiredMachinery);
        if (sophistication < 0 || size < 1 || size > FactorySizing.MAX_SIZE) throw new IllegalArgumentException("Invalid factory installation");
    }
}
