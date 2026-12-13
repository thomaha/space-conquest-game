package com.spaceconquest.control.command;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import java.util.*;

/** Tick-revalidated direct construction, size expansion or sophistication upgrade of a developed factory. */
public record BuildDevelopedFactoryCommand(String ownerId, String bodyId, String applicationId, int sophistication,
                                           int size, String facilityId) implements GameCommand {
    public DevelopedFactory.Quote quote(GameState state) {
        var existing = facilityId == null ? null : state.industrialFacilities().stream().filter(f -> f.id().equals(facilityId)).findFirst().orElse(null);
        if (facilityId != null && existing == null) return new DevelopedFactory.Quote("Unknown facility", Map.of(), null, 0);
        return DevelopedFactory.quote(state, ownerId, bodyId, applicationId, sophistication, size, existing);
    }
    @Override public boolean validate(GameState state) {
        String systemId = state == null || bodyId == null ? null : ConstructionMaterials.systemForBody(state, bodyId);
        if (systemId == null && state != null && bodyId != null) systemId = state.orbitalStations().stream()
                .filter(station -> bodyId.equals(station.id())).map(com.spaceconquest.engine.macrostructure.OrbitalStation::systemId)
                .findFirst().orElse(null);
        return state != null && ownerId != null && bodyId != null && applicationId != null
                && !populationInitiated(applicationId)
                && (state.empires().stream().anyMatch(e -> e.id().equals(ownerId))
                || state.corporations().stream().anyMatch(c -> c.id().equals(ownerId)))
                && com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.canConstruct(state, ownerId, systemId)
                && quote(state).valid();
    }

    private boolean populationInitiated(String application) {
        var work = ProductionWork.definition(application);
        return work != null && work.populationInitiated();
    }
    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var quote = quote(state);
        String id = facilityId == null ? "fac_" + UUID.randomUUID() : facilityId;
        var existing = state.industrialFacilities().stream().filter(f -> f.id().equals(id)).findFirst().orElse(null);
        GameState next;
        if (existing == null) {
            String ownership = state.corporations().stream().anyMatch(c -> c.id().equals(ownerId))
                    ? IndustrialFacility.PRIVATE_CORPORATE : IndustrialFacility.PUBLIC_STATE;
            if (state.empires().stream().anyMatch(e -> e.id().equals(ownerId) && e.societyStructure() != null
                    && e.societyStructure().toLowerCase(java.util.Locale.ROOT).contains("hive"))) ownership = IndustrialFacility.HIVE_GRID;
            var pendingEquipment = quote.equipment().withInstallation(new FactoryInstallation(sophistication, size, List.of(), List.of()));
            var facility = new IndustrialFacility(id, bodyId, applicationId, ownerId, ownership, 0,
                    Math.toIntExact(quote.equipment().referenceCrew()), quote.equipment().operatorProfession(), true, 0, pendingEquipment);
            next = FacilityOperatingCapital.addFacility(state, facility);
            if (IndustrialFacility.PRIVATE_CORPORATE.equals(ownership)) next = next.withCorporations(next.corporations().stream().map(c -> {
                if (!c.id().equals(ownerId)) return c;
                var owned = new ArrayList<>(c.ownedFacilityIds()); owned.add(id);
                return new Corporation(c.id(), c.name(), c.empireId(), c.headquartersEntityId(), c.marketOrientation(), c.liquidCapitalReserves(),
                        owned, c.ownedShipIds(), c.claimedVeinIds(), c.controlledSystemIds());
            }).toList());
        } else {
            var facilities = new ArrayList<>(state.industrialFacilities());
            facilities.set(facilities.indexOf(existing), new IndustrialFacility(existing.id(), bodyId, applicationId, ownerId,
                    existing.ownershipType(), existing.tier(), existing.allocatedWorkers(), existing.workerProfessionId(), true, 0, existing.productionEquipment()));
            next = state.withIndustrialFacilities(facilities);
        }
        var projects = new ArrayList<>(next.expansionProjects());
        projects.add(new FacilityExpansionProject("project_" + UUID.randomUUID(), id, 1, 0, quote.work(), 0,
                quote.materialsKg(), Map.of(), quote.equipment()));
        return next.withExpansionProjects(projects);
    }
}
