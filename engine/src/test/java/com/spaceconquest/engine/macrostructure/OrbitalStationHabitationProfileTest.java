package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.ship.ShipyardTechnology;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OrbitalStationHabitationProfileTest {
    @Test
    void capacityRequiresMatchingHabitationAndOnlineLifeSupportProfiles() {
        var habitation = ShipyardTechnology.stationModuleTemplate("orbital_habitation_block").module();
        var lifeSupport = ShipyardTechnology.stationModuleTemplate("orbital_life_support").module();
        var station = station(List.of(habitation, lifeSupport));

        assertEquals(Map.of("oxygen", 600L), station.habitationCapacityByAtmosphereProfile());
        assertEquals(600, station.habitationCapacity());

        var mismatchedLifeSupport = lifeSupport.withHabitationAtmosphereProfile("nitrogen");
        assertEquals(Map.of(), station(List.of(habitation, mismatchedLifeSupport))
                .habitationCapacityByAtmosphereProfile());
    }

    @Test
    void issClassCompartmentsKeepTheirCapacitySeparateFromModuleSlots() {
        var habitation = ShipyardTechnology.stationModuleTemplate("orbital_habitation_block_small").module();
        var lifeSupport = ShipyardTechnology.stationModuleTemplate("orbital_life_support_small").module();
        var station = station(List.of(habitation, lifeSupport));

        assertEquals(6, habitation.slotSize());
        assertEquals(Map.of("oxygen", 6L), station.habitationCapacityByAtmosphereProfile());
    }

    private static OrbitalStation station(List<StationModule> modules) {
        return new OrbitalStation("station", "Habitat", "system", "", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, modules, Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 1, true, List.of());
    }
}
