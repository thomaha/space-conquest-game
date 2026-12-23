package com.spaceconquest.engine.industry;

/** Data-defined annual replacement fractions for materials embodied in constructed assets. */
public record ConstructionMaterialMaintenanceConfiguration(double annualReplacementFraction,
        double structuralAnnualReplacementFraction, double residentialHousingAnnualReplacementFraction,
        double daysPerYear) {
    public ConstructionMaterialMaintenanceConfiguration {
        if (!Double.isFinite(annualReplacementFraction) || annualReplacementFraction < 0
                || annualReplacementFraction > 1
                || !Double.isFinite(structuralAnnualReplacementFraction)
                || structuralAnnualReplacementFraction < 0 || structuralAnnualReplacementFraction > 1
                || !Double.isFinite(residentialHousingAnnualReplacementFraction)
                || residentialHousingAnnualReplacementFraction < 0 || residentialHousingAnnualReplacementFraction > 1
                || !Double.isFinite(daysPerYear) || daysPerYear <= 0)
            throw new IllegalArgumentException("Invalid construction material maintenance configuration");
    }
}
