package com.spaceconquest.engine.ship;

import java.util.List;
import java.util.Collection;

/** Propellant compatibility declared by a researched tank application. */
public record ShipTankCapability(List<String> compatiblePropellantMaterialIds) {
    public ShipTankCapability {
        compatiblePropellantMaterialIds = compatiblePropellantMaterialIds == null
                ? List.of() : List.copyOf(compatiblePropellantMaterialIds);
        if (compatiblePropellantMaterialIds.isEmpty()
                || compatiblePropellantMaterialIds.stream().anyMatch(id -> id == null || id.isBlank())
                || compatiblePropellantMaterialIds.stream().distinct().count() != compatiblePropellantMaterialIds.size())
            throw new IllegalArgumentException("Tank compatibility must list unique propellant materials");
    }

    public boolean accepts(String materialId) {
        return materialId != null && compatiblePropellantMaterialIds.contains(materialId);
    }

    public boolean acceptsAll(Collection<String> materialIds) {
        return materialIds != null && !materialIds.isEmpty() && compatiblePropellantMaterialIds.containsAll(materialIds);
    }
}
