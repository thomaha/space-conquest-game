package com.spaceconquest.engine.industry;

import java.util.*;

/** Captured sophistication, independent capacity and physical machinery retained at the facility. */
public record FactoryInstallation(int sophistication, int size, List<Machine> machinery, List<Machine> retiredMachinery) {
    public record Machine(String materialId, String type, int level, double kg) {
        public Machine {
            if (materialId == null || materialId.isBlank() || type == null || type.isBlank() || level < 0 || !Double.isFinite(kg) || kg <= 0)
                throw new IllegalArgumentException("Invalid installed machine receipt");
        }
    }
    public FactoryInstallation {
        machinery = List.copyOf(machinery); retiredMachinery = List.copyOf(retiredMachinery);
        if (sophistication < 0 || size < 1 || size > FactorySizing.MAX_SIZE) throw new IllegalArgumentException("Invalid factory installation");
    }
}
