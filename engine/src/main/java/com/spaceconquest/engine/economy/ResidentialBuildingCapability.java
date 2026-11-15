package com.spaceconquest.engine.economy;

import java.util.List;
import com.spaceconquest.engine.industry.MaterialBillOption;

/** Data-defined surface housing capacity, construction bill and gravity envelope. */
public record ResidentialBuildingCapability(long capacityResidents, double requiredWorkHours,
                                            double constructionWorkHoursPerDay,
                                            String defaultMaterialOptionId,
                                            List<MaterialBillOption> constructionMaterialOptions,
                                            double minimumGravityMs2, double maximumGravityMs2,
                                            String artificialAtmosphereProfileId) {
    public ResidentialBuildingCapability(long capacityResidents, double requiredWorkHours,
            double constructionWorkHoursPerDay, String defaultMaterialOptionId,
            List<MaterialBillOption> constructionMaterialOptions,
            double minimumGravityMs2, double maximumGravityMs2) {
        this(capacityResidents, requiredWorkHours, constructionWorkHoursPerDay, defaultMaterialOptionId,
                constructionMaterialOptions, minimumGravityMs2, maximumGravityMs2, "");
    }
    public ResidentialBuildingCapability {
        defaultMaterialOptionId = defaultMaterialOptionId == null ? "" : defaultMaterialOptionId;
        artificialAtmosphereProfileId = artificialAtmosphereProfileId == null ? "" : artificialAtmosphereProfileId.trim();
        constructionMaterialOptions = constructionMaterialOptions == null ? List.of() : List.copyOf(constructionMaterialOptions);
        String selectedDefault = defaultMaterialOptionId;
        if (capacityResidents <= 0 || !Double.isFinite(requiredWorkHours) || requiredWorkHours <= 0
                || !Double.isFinite(constructionWorkHoursPerDay) || constructionWorkHoursPerDay <= 0
                || constructionMaterialOptions.isEmpty() || defaultMaterialOptionId.isBlank()
                || constructionMaterialOptions.stream().map(MaterialBillOption::id).distinct().count() != constructionMaterialOptions.size()
                || constructionMaterialOptions.stream().noneMatch(option -> option.id().equals(selectedDefault))
                || !Double.isFinite(minimumGravityMs2) || minimumGravityMs2 < 0
                || !Double.isFinite(maximumGravityMs2) || maximumGravityMs2 < minimumGravityMs2)
            throw new IllegalArgumentException("Invalid residential building capability");
    }

    public MaterialBillOption materialOption(String optionId) {
        String requested = optionId == null || optionId.isBlank() ? defaultMaterialOptionId : optionId;
        return constructionMaterialOptions.stream().filter(option -> option.id().equals(requested)).findFirst().orElse(null);
    }

    public MaterialBillOption defaultMaterialOption() { return materialOption(defaultMaterialOptionId); }

    public boolean providesArtificialAtmosphere() { return !artificialAtmosphereProfileId.isBlank(); }

    public boolean permitsGravity(double gravityMs2) {
        return Double.isFinite(gravityMs2) && gravityMs2 >= minimumGravityMs2 && gravityMs2 <= maximumGravityMs2;
    }
}
