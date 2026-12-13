package com.spaceconquest.engine.industry;

/** Captured installed capacity and current operator proficiency; neither measures task work in hours. */
public record ProductionEquipment(String id, String processType, double workUnitsPerDay,
                                  int referenceOperators, String operatorProfession,
                                  double autonomousFraction, double operatorSkill, int parallelLines, FactoryInstallation installation,
                                  int lineSize) {
    public static final int MAX_PRODUCTION_LINES = 20;
    /** Standard player-facing line scale. */
    public static final int STANDARD_LINE_SIZE_MAX = 100;
    /** Aggregate lines can represent the full int-sized workforce across the opening line limit. */
    public static final int MAX_AGGREGATE_LINE_SIZE = Integer.MAX_VALUE / MAX_PRODUCTION_LINES;
    public ProductionEquipment(String id, String processType, double workUnitsPerDay, int referenceOperators,
                               String operatorProfession, double autonomousFraction, double operatorSkill, int parallelLines) {
        this(id, processType, workUnitsPerDay, referenceOperators, operatorProfession, autonomousFraction, operatorSkill, parallelLines, null, 1);
    }
    public ProductionEquipment(String id, String processType, double workUnitsPerDay, int referenceOperators,
                               String operatorProfession, double autonomousFraction, double operatorSkill,
                               int parallelLines, FactoryInstallation installation) {
        this(id, processType, workUnitsPerDay, referenceOperators, operatorProfession, autonomousFraction,
                operatorSkill, parallelLines, installation, 1);
    }
    public ProductionEquipment withInstallation(FactoryInstallation value) {
        return new ProductionEquipment(id, processType, workUnitsPerDay, referenceOperators, operatorProfession,
                autonomousFraction, operatorSkill, parallelLines, value, lineSize);
    }
    public ProductionEquipment(String id, String processType, double workUnitsPerDay, int referenceOperators,
                               String operatorProfession, double autonomousFraction, double operatorSkill) {
        this(id, processType, workUnitsPerDay, referenceOperators, operatorProfession, autonomousFraction, operatorSkill, 1);
    }
    public ProductionEquipment {
        // Existing application data omits this optional size value.
        if (lineSize == 0) lineSize = 1;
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
}
