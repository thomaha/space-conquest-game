package com.spaceconquest.engine.technology;

/** Banked foreign-technology insight awaiting a matching application research project. */
public record ResearchInsight(String empireId, String applicationId, double progressPoints) {
    public ResearchInsight {
        if (empireId == null || empireId.isBlank() || applicationId == null || applicationId.isBlank()
                || !Double.isFinite(progressPoints) || progressPoints <= 0)
            throw new IllegalArgumentException("Invalid research insight");
    }
}
