package com.spaceconquest.engine.industry;

import java.util.HashMap;
import java.util.Map;

/** Captured installed capacity and current operator proficiency; neither measures task work in hours. */
public record ProductionEquipment(String id, String processType, double workUnitsPerDay,
                                  int referenceOperators, String operatorProfession,
                                  double autonomousFraction, double operatorSkill, int parallelLines, FactoryInstallation installation,
                                  int lineSize, Map<String, Integer> referenceWorkersByProfession) {
    public static final int MAX_PRODUCTION_LINES = 20;
    /** Standard player-facing line scale. */
    public static final int STANDARD_LINE_SIZE_MAX = 100;
    /** Aggregate lines can represent the full int-sized workforce across the opening line limit. */
    public static final int MAX_AGGREGATE_LINE_SIZE = Integer.MAX_VALUE / MAX_PRODUCTION_LINES;
    public ProductionEquipment(String id, String processType, double workUnitsPerDay, int referenceOperators,
                               String operatorProfession, double autonomousFraction, double operatorSkill, int parallelLines) {
        this(id, processType, workUnitsPerDay, referenceOperators, operatorProfession, autonomousFraction,
                operatorSkill, parallelLines, null, 1, null);
    }
    public ProductionEquipment(String id, String processType, double workUnitsPerDay, int referenceOperators,
                               String operatorProfession, double autonomousFraction, double operatorSkill,
                               int parallelLines, FactoryInstallation installation) {
        this(id, processType, workUnitsPerDay, referenceOperators, operatorProfession, autonomousFraction,
                operatorSkill, parallelLines, installation, 1, null);
    }
    public ProductionEquipment(String id, String processType, double workUnitsPerDay, int referenceOperators,
                               String operatorProfession, double autonomousFraction, double operatorSkill,
                               int parallelLines, FactoryInstallation installation, int lineSize) {
        this(id, processType, workUnitsPerDay, referenceOperators, operatorProfession, autonomousFraction,
                operatorSkill, parallelLines, installation, lineSize, null);
    }
    public ProductionEquipment withInstallation(FactoryInstallation value) {
        return new ProductionEquipment(id, processType, workUnitsPerDay, referenceOperators, operatorProfession,
                autonomousFraction, operatorSkill, parallelLines, value, lineSize, referenceWorkersByProfession);
    }
    public ProductionEquipment(String id, String processType, double workUnitsPerDay, int referenceOperators,
                               String operatorProfession, double autonomousFraction, double operatorSkill) {
        this(id, processType, workUnitsPerDay, referenceOperators, operatorProfession, autonomousFraction, operatorSkill, 1);
    }
    public ProductionEquipment {
        // Existing application data omits this optional size value.
        if (lineSize == 0) lineSize = 1;
        referenceWorkersByProfession = normalizeCrew(referenceWorkersByProfession, operatorProfession, referenceOperators);
        if (id == null || id.isBlank() || processType == null || processType.isBlank()
                || !Double.isFinite(workUnitsPerDay) || workUnitsPerDay <= 0 || referenceOperators <= 0
                || operatorProfession == null || operatorProfession.isBlank()
                || !Double.isFinite(autonomousFraction) || autonomousFraction < 0 || autonomousFraction > 1
                || !Double.isFinite(operatorSkill) || operatorSkill < 0 || operatorSkill > 2
                || parallelLines <= 0 || parallelLines > MAX_PRODUCTION_LINES
                || lineSize < 1 || lineSize > MAX_AGGREGATE_LINE_SIZE
                || !Double.isFinite(workUnitsPerDay * parallelLines * lineSize))
            throw new IllegalArgumentException("Invalid production equipment " + id + " (parallelLines="
                    + parallelLines + ", lineSize=" + lineSize + ", referenceOperators=" + referenceOperators + ")");
    }

    public double staffedFraction(int operators) {
        return autonomousFraction + (1 - autonomousFraction)
                * Math.clamp(Math.max(0, operators) * operatorSkill / referenceCrew(), 0, 1);
    }
    public double effectiveLines() { return parallelLines * lineSize
            * (installation == null ? 1 : FactorySizing.multiplier(installation.size())); }
    public double ratedWorkPerDay() { return workUnitsPerDay * effectiveLines(); }
    public long referenceCrew() { return (long) Math.ceil(referenceOperators * effectiveLines()); }

    /** Distributes requested jobs using the application crew mix with deterministic largest remainders. */
    public Map<String, Integer> workersByProfession(int totalWorkers) {
        int requested = Math.max(0, totalWorkers);
        if (requested == 0) return Map.of();
        int crewSize = referenceWorkersByProfession.values().stream().mapToInt(Integer::intValue).sum();
        Map<String, Integer> result = new HashMap<>();
        Map<String, Double> remainders = new HashMap<>();
        int assigned = 0;
        for (var entry : referenceWorkersByProfession.entrySet()) {
            double exact = (double) requested * entry.getValue() / crewSize;
            int whole = (int) Math.floor(exact);
            result.put(entry.getKey(), whole);
            remainders.put(entry.getKey(), exact - whole);
            assigned += whole;
        }
        var remainderOrder = remainders.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed().thenComparing(Map.Entry::getKey))
                .map(Map.Entry::getKey).toList();
        for (int index = 0; index < requested - assigned; index++)
            result.merge(remainderOrder.get(index % remainderOrder.size()), 1, Integer::sum);
        result.values().removeIf(count -> count <= 0);
        return Map.copyOf(result);
    }

    public boolean supportsProfession(String professionId) {
        return referenceWorkersByProfession.containsKey(professionId);
    }

    private static Map<String, Integer> normalizeCrew(Map<String, Integer> crew, String primary, int total) {
        Map<String, Integer> normalized = crew == null || crew.isEmpty()
                ? Map.of(primary, total) : Map.copyOf(crew);
        long crewTotal = normalized.values().stream().mapToLong(Integer::longValue).sum();
        if (normalized.entrySet().stream().anyMatch(entry -> entry.getKey() == null || entry.getKey().isBlank()
                || entry.getValue() == null || entry.getValue() <= 0)
                || crewTotal != total
                || !normalized.containsKey(primary))
            throw new IllegalArgumentException("Reference crew must assign every operator to a valid profession");
        return normalized;
    }
}
