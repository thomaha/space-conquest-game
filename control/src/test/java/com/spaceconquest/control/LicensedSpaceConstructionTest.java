package com.spaceconquest.control;

import com.spaceconquest.control.command.AddStationModuleCommand;
import com.spaceconquest.control.command.BuildOrbitalStationCommand;
import com.spaceconquest.control.command.ExpandOrbitalStationFrameCommand;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.governance.DiplomaticParticipant;
import com.spaceconquest.engine.governance.DiplomaticPact;
import com.spaceconquest.engine.governance.DiplomaticProposal;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.SensorModuleCatalog;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

class LicensedSpaceConstructionTest {
    @Test
    void stationFrameAndModuleConstructionUseAnAcceptedTerritorialLicense() {
        var state = licensedWorld();
        var build = new BuildOrbitalStationCommand("Licensed station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 26, "steel", 1.0, 500.0,
                "standard_orbital_station");
        var expand = new ExpandOrbitalStationFrameCommand("yard", 1);
        var install = new AddStationModuleCommand("yard", "Basic sensor", SensorModuleCatalog.BASIC,
                0, 0, 0, 100_000, "none", 0);

        assertTrue(build.validate(state));
        assertTrue(expand.validate(state));
        assertTrue(install.validate(state));
    }

    @Test
    void affiliatedCorporationCanBuildAnOrbitalStationUnderItsParentsLicense() {
        var state = licensedWorld();
        var build = new BuildOrbitalStationCommand("Corporate station", "sol", "earth", "builder",
                OrbitalStation.OWNERSHIP_PRIVATE_CORPORATE, 26, "steel", 1.0, 500.0,
                "standard_orbital_station");

        assertTrue(build.validate(state));
    }

    private static GameState licensedWorld() {
        var state = new SensorModuleTest().world(List.of("rocketry", "electricity", "electronics",
                "space_stations", "energy_fields", "scanners", "orbital_station_assembly", "solar_power"));
        Empire owner = state.empires().getFirst();
        Empire home = new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(),
                owner.treasuryCredits(), owner.corporateTaxRate(), List.of("home"), owner.ministries(),
                owner.systemGovernorAssignments(), owner.unlockedTechIds(), owner.activeShipDesignIds());
        Empire foreign = new Empire("foreign", "Foreign", "human", "Individualist", 1_000_000, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var license = new DiplomaticProposal("license", DiplomaticParticipant.empire(home.id()),
                DiplomaticParticipant.empire(foreign.id()), DiplomaticPact.CONSTRUCTION_LICENSE, 100,
                DiplomaticProposal.STATUS_ACCEPTED);
        var builder = new Corporation("builder", "Builder", home.id(), "earth", "INDUSTRY", 1_000_000,
                List.of(), List.of(), List.of());
        return state.toBuilder().empires(List.of(home, foreign)).corporations(List.of(builder))
                .diplomaticProposals(List.of(license)).build();
    }
}
