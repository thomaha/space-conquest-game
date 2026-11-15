package com.spaceconquest.engine.industry;

/**
 * Subterranean geological mineral vein located in a celestial body crust.
 *
 * @param id                    unique deposit identifier
 * @param planetId              host planet or moon identifier
 * @param materialId            mineral or ore material identifier
 * @param initialVolumeKg       total original deposit volume in kilograms
 * @param remainingVolumeKg     remaining extractable volume in kilograms
 * @param concentrationModifier extraction speed modifier, independent of elemental grade
 * @param isDiscovered          true if uncovered through geological prospecting
 * @param ownerEntityId         public state or private corporate leaseholder
 * @param assay                 deposit-specific elemental assay; null selects the material template
 */
public record GeologicalDeposit(
        String id,
        String planetId,
        String materialId,
        double initialVolumeKg,
        double remainingVolumeKg,
        double concentrationModifier,
        boolean isDiscovered,
        String ownerEntityId,
        OreAssay assay,
        AsteroidBeltPosition beltPosition
) {
    public GeologicalDeposit(String id, String planetId, String materialId, double initialVolumeKg,
                             double remainingVolumeKg, double concentrationModifier, boolean isDiscovered,
                             String ownerEntityId) {
        this(id, planetId, materialId, initialVolumeKg, remainingVolumeKg, concentrationModifier,
                isDiscovered, ownerEntityId, null, null);
    }

    public GeologicalDeposit(String id, String planetId, String materialId, double initialVolumeKg,
                             double remainingVolumeKg, double concentrationModifier, boolean isDiscovered,
                             String ownerEntityId, OreAssay assay) {
        this(id, planetId, materialId, initialVolumeKg, remainingVolumeKg, concentrationModifier,
                isDiscovered, ownerEntityId, assay, null);
    }

    public OreAssay effectiveAssay() { return assay == null ? OreAssay.standard(materialId) : assay; }

    public GeologicalDeposit withRemainingVolumeKg(double remaining) {
        if (!Double.isFinite(remaining) || remaining < 0 || remaining > remainingVolumeKg)
            throw new IllegalArgumentException("Invalid deposit depletion");
        return new GeologicalDeposit(id, planetId, materialId, initialVolumeKg, remaining, concentrationModifier,
                isDiscovered, ownerEntityId, assay, beltPosition);
    }

    public GeologicalDeposit discoveredBy(String owner) {
        return new GeologicalDeposit(id, planetId, materialId, initialVolumeKg, remainingVolumeKg,
                concentrationModifier, true, owner, assay, beltPosition);
    }

    public boolean isDepleted() {
        return remainingVolumeKg <= 0.0;
    }

    /** A discovered finite lot remains a valid extraction target until its reserve reaches zero. */
    public boolean isExploitable() {
        return isDiscovered && Double.isFinite(remainingVolumeKg) && remainingVolumeKg > 0;
    }

    public double getDepletionPercentage() {
        if (initialVolumeKg <= 0.0) return 100.0;
        return (1.0 - (remainingVolumeKg / initialVolumeKg)) * 100.0;
    }
}
