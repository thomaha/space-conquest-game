package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.ship.ShipRetirementSalvage;
import java.util.ArrayList;

/** Revalidates, sells locally recoverable factory materials and removes the facility in one tick command. */
public record DecommissionDevelopedFactoryCommand(String ownerId, String facilityId) implements GameCommand {
    public DecommissionDevelopedFactoryQuote quote(GameState state) {
        return DecommissionDevelopedFactoryQuote.inspect(state, ownerId, facilityId);
    }
    @Override public boolean validate(GameState state) {
        return ownerId != null && facilityId != null && quote(state).ready();
    }
    @Override public GameState apply(GameState state) {
        var estimate = quote(state);
        if (!estimate.ready()) return state;
        IndustrialFacility facility = state.industrialFacilities().stream()
                .filter(item -> facilityId.equals(item.id())).findFirst().orElseThrow();
        GameState settled = ShipRetirementSalvage.settle(state, ownerId, estimate.sale());
        var facilities = settled.industrialFacilities().stream().filter(item -> !facilityId.equals(item.id())).toList();
        var projects = settled.expansionProjects().stream().filter(item -> !facilityId.equals(item.facilityId())).toList();
        var accounts = settled.industryAccounts().stream().filter(item -> !facilityId.equals(item.facilityId())).toList();
        var result = settled.toBuilder().industrialFacilities(facilities).expansionProjects(projects).industryAccounts(accounts).build();
        if (IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())) {
            var corporations = new ArrayList<>(result.corporations());
            for (int i = 0; i < corporations.size(); i++) {
                var company = corporations.get(i);
                if (!ownerId.equals(company.id())) continue;
                corporations.set(i, new com.spaceconquest.engine.Corporation(company.id(), company.name(), company.empireId(),
                        company.headquartersEntityId(), company.marketOrientation(), company.liquidCapitalReserves(),
                        company.ownedFacilityIds().stream().filter(id -> !facilityId.equals(id)).toList(),
                        company.ownedShipIds(), company.claimedVeinIds(), company.controlledSystemIds()));
            }
            result = result.withCorporations(corporations);
        }
        return result;
    }
}
