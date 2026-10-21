package com.spaceconquest.engine.industry;

/** Physical ore or intermediate stock; provenance and assay travel with its mass. */
public record OreLot(String materialId, String originId, double massKg, OreAssay assay) {
    public OreLot {
        if (materialId == null || materialId.isBlank() || originId == null || originId.isBlank()
                || !Double.isFinite(massKg) || massKg <= 0 || assay == null)
            throw new IllegalArgumentException("Invalid assayed stock lot");
    }
    public OreLot scale(double fraction) { return new OreLot(materialId, originId, massKg * fraction, assay); }
}
