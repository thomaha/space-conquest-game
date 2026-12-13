package com.spaceconquest.frontend;

import com.spaceconquest.frontend.empire.EconomySubView;
import com.spaceconquest.frontend.empire.FilterCategory;
import com.spaceconquest.frontend.empire.Tab;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.SpaceConquestEngine;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalizationCatalogTest {
    @Test
    void generatedAsteroidBeltsUseLocaleNames() {
        var inner = new com.spaceconquest.engine.AsteroidBelt("sol_inner_belt", "Internal English name", "",
                java.util.List.of(), java.util.List.of());
        var outer = new com.spaceconquest.engine.AsteroidBelt("sol_outer_belt", "Internal English name", "",
                java.util.List.of(), java.util.List.of());
        assertEquals("Asteroid belt", AsteroidBeltDisplayNames.name(inner));
        assertEquals("Outer icy belt", AsteroidBeltDisplayNames.name(outer));
    }

    @Test
    void shipSolarEnvironmentConditionsResolveThroughLocaleFields() {
        assertEquals("Solar arrays are unavailable during atmospheric travel.",
                ShipSolarEnvironmentDisplayText.description(
                        new com.spaceconquest.engine.ship.ShipSolarEnvironment(0, 24, 0,
                                "arrays_unavailable_during_atmospheric_travel")));
        assertEquals(LocalizationCatalog.text("ui.ship.power.solar_environment.unknown"),
                ShipSolarEnvironmentDisplayText.description(
                        new com.spaceconquest.engine.ship.ShipSolarEnvironment(0, 24, 0, "unrecognized")));
    }

    @Test
    void combatModuleTooltipsResolveNamesAndProseThroughLocaleFields() {
        var applicationIds = new java.util.HashSet<String>();
        for (String id : com.spaceconquest.engine.ship.CombatModuleCatalog.IDS) {
            var module = com.spaceconquest.engine.ship.CombatModuleCatalog.module(id);
            var application = com.spaceconquest.engine.ship.CombatModuleCatalog.application(id);
            applicationIds.add(application.id());
            String description = CombatModuleDisplayText.description(module);
            assertTrue(description.startsWith(LocalizationCatalog.text("application." + application.id() + ".name")));
            assertTrue(description.contains(LocalizationCatalog.text("application." + application.id() + ".description")));
            assertFalse(description.contains("⟦"), "Missing combat module tooltip field for " + id);
            for (String prerequisiteId : application.requiredTechnologies())
                assertFalse(description.contains(prerequisiteId), "Combat tooltip leaked prerequisite ID " + prerequisiteId);
        }
        assertTrue(applicationIds.size() > 1);
        assertTrue(LocalizationCatalog.text("ui.combat_module.description.operational").length() > 0);
    }

    @Test
    void shipDesignValidationKeepsKnownReasonsAndDynamicValuesLocalized() {
        assertEquals(LocalizationCatalog.text("ui.ship_designer.validation.drive_research"),
                ShipDesignValidationText.translate("The selected propulsion drive has not been researched"));
        assertEquals(LocalizationCatalog.format("ui.ship_designer.validation.hull_capacity", "8"),
                ShipDesignValidationText.translate("Hull capacity exceeds researched structural engineering limit of 8"));
        assertEquals(LocalizationCatalog.format("ui.ship_designer.validation.unknown_component",
                        ShipModuleDisplayNames.name("mod_ship_gun")),
                ShipDesignValidationText.translate("Unknown component: mod_ship_gun"));
    }

    @Test
    void everySurfaceBiomeHasALocalizedName() {
        var missing = new java.util.ArrayList<String>();
        for (String biome : java.util.List.of(
                com.spaceconquest.engine.biome.SurfaceTile.BIOME_POLAR_ICE,
                com.spaceconquest.engine.biome.SurfaceTile.BIOME_EQUATORIAL_DESERT,
                com.spaceconquest.engine.biome.SurfaceTile.BIOME_VOLCANIC_RIDGE,
                com.spaceconquest.engine.biome.SurfaceTile.BIOME_OCEANIC_SHELF,
                com.spaceconquest.engine.biome.SurfaceTile.BIOME_MOUNTAIN_RANGE,
                com.spaceconquest.engine.biome.SurfaceTile.BIOME_TEMPERATE_PLAINS,
                com.spaceconquest.engine.biome.SurfaceTile.BIOME_RADIOACTIVE_CRATER,
                com.spaceconquest.engine.biome.SurfaceTile.BIOME_BARREN_ROCK)) {
            collectMissing(missing, "biome." + biome.toLowerCase(java.util.Locale.ROOT) + ".name");
        }
        assertTrue(missing.isEmpty(), "Missing localization fields: " + missing);
    }

    @Test
    void enumBackedSelectorsHaveLocalizedOptions() {
        var missing = new java.util.ArrayList<String>();
        for (var speed : com.spaceconquest.engine.GameClock.ClockSpeed.values()) {
            if (speed != com.spaceconquest.engine.GameClock.ClockSpeed.PAUSED)
                collectMissing(missing, "ui.time.speed." + speed.name().toLowerCase(java.util.Locale.ROOT));
        }
        collectMissing(missing, "ui.time.paused");
        collectMissing(missing, "ui.time.date_time_format");
        for (var source : com.spaceconquest.engine.ship.ShipSupplyTransfer.Source.values())
            collectMissing(missing, "ui.ship_supply.source." + source.name().toLowerCase(java.util.Locale.ROOT));
        for (var blocker : com.spaceconquest.engine.ship.ShipWeaponReadiness.Blocker.values())
            collectMissing(missing, "ui.fleets.weapon.status." + blocker.name().toLowerCase(java.util.Locale.ROOT));
        for (var kind : com.spaceconquest.engine.ship.ShipModelComparison.Kind.values())
            collectMissing(missing, "ui.ship_refit.change_kind." + kind.name().toLowerCase(java.util.Locale.ROOT));
        for (var mode : com.spaceconquest.engine.ship.FleetShieldPolicy.Mode.values())
            collectMissing(missing, "ui.fleet.shield.mode." + mode.name().toLowerCase(java.util.Locale.ROOT));
        for (String status : java.util.List.of("all", "attention", "awaiting"))
            collectMissing(missing, "ui.planet.industry.status." + status);
        for (String filter : java.util.List.of("researched", "stocked", "all"))
            collectMissing(missing, "ui.industry.build.filter." + filter);
        for (String service : com.spaceconquest.engine.ship.ShipServicePower.PRIORITY)
            collectMissing(missing, "ui.ship.power.service." + service);
        for (String risk : java.util.List.of("routine", "cold_war", "total_war"))
            collectMissing(missing, "ui.fleet.fuel_reserve.risk." + risk);
        assertTrue(missing.isEmpty(), "Missing localization fields: " + missing);
    }

    @Test
    void researchSubjectGroupsHaveLocalizedHeadings() {
        var missing = new java.util.ArrayList<String>();
        ResearchChoiceBrowser.groupIds().forEach(group ->
                collectMissing(missing, "ui.technology.group." + group));
        assertTrue(missing.isEmpty(), "Missing localization fields: " + missing);
    }

    @Test
    void enumBackedStatusDisplaysHaveLocalizedLabelsAndDetails() {
        var missing = new java.util.ArrayList<String>();
        for (var status : com.spaceconquest.engine.ship.OrbitalFlight.Status.values())
            collectMissing(missing, "ui.orbital_travel.status." + status.name().toLowerCase(java.util.Locale.ROOT));
        for (var activity : com.spaceconquest.engine.ship.ShipServicePower.Activity.values())
            collectMissing(missing, "ui.sensor_contacts.activity." + activity.name().toLowerCase(java.util.Locale.ROOT));
        for (var status : com.spaceconquest.engine.technology.ApplicationIntegration.Status.values()) {
            String suffix = status.name().toLowerCase(java.util.Locale.ROOT);
            collectMissing(missing, "ui.technology.integration_status." + suffix);
            collectMissing(missing, "ui.technology.integration_detail." + suffix);
        }
        for (var kind : com.spaceconquest.engine.ship.FleetLocation.Kind.values())
            collectMissing(missing, "ui.fleets.site_kind." + kind.name().toLowerCase(java.util.Locale.ROOT));
        for (var kind : com.spaceconquest.engine.ship.FleetServiceEvent.Kind.values())
            collectMissing(missing, "ui.fleets.service.event_kind." + kind.name().toLowerCase(java.util.Locale.ROOT));
        for (var destination : com.spaceconquest.engine.ship.ShipSupplyTransfer.Destination.values())
            collectMissing(missing, "ui.ship_supply.destination." + destination.name().toLowerCase(java.util.Locale.ROOT));
        for (var profile : com.spaceconquest.engine.ship.ShipMissionProfile.values())
            collectMissing(missing, "ship_mission_profile." + profile.name().toLowerCase(java.util.Locale.ROOT) + ".name");
        assertTrue(missing.isEmpty(), "Missing localization fields: " + missing);
    }

    @Test
    void shipyardBlockerDisplayFieldsAreLocalized() {
        var missing = new java.util.ArrayList<String>();
        ShipYardBlockerDisplay.localizationFields().forEach(field -> collectMissing(missing, field));
        assertTrue(missing.isEmpty(), "Missing localization fields: " + missing);
    }

    @Test
    void planetHouseholdMassValuesUseLocalizedUnitTemplates() {
        assertEquals("12.5 kg", LocalizationCatalog.format("ui.planet.people.mass_kg", "12.5"));
        assertEquals("12.5 / 3.0 kg",
                LocalizationCatalog.format("ui.planet.people.mass_kg_pair", "12.5", "3.0"));
    }

    @Test
    void asteroidMiningBaseMassLabelsUseLocaleTemplates() {
        assertEquals("Ceres base — 120 / 500 kg stored",
                LocalizationCatalog.format("ui.asteroid_base.storage_capacity", "Ceres base", "120", "500"));
        assertEquals("Iron — 35 kg",
                LocalizationCatalog.format("ui.asteroid_base.inventory.material_row", "Iron", "35"));
    }

    @Test
    void asteroidStationSummaryLocalizesHangarAndFuelCapacity() {
        assertEquals("Civilian cargo hangar: installed | Fuel storage capacity: 100 kg",
                LocalizationCatalog.format("ui.asteroid_base.station_services",
                        LocalizationCatalog.text("ui.common.installed"), "100"));
    }

    @Test
    void economyCurrencyAmountsUseLocaleTemplate() {
        assertEquals("+1,250 ₵", LocalizationCatalog.format("ui.economy.currency_amount", "+1,250"));
        assertEquals("1,250 / 800 ₵", LocalizationCatalog.format("ui.economy.currency_amount_pair", "1,250", "800"));
    }

    @Test
    void materialQuantityUnitsResolveFromLocaleFields() {
        assertEquals("Iron Ore: 2.50 kg", MaterialDisplayNames.quantitiesKg(java.util.Map.of("iron_ore", 2.5)));
        assertEquals("Iron Ore: 1.25 h", MaterialDisplayNames.quantitiesHours(java.util.Map.of("iron_ore", 1.25)));
    }

    @Test
    void percentageValuesUseLocaleTemplates() {
        assertEquals("12.5%", LocalizationCatalog.format("ui.unit.percent_value", "12.5"));
        assertEquals("Fe 12.50%", LocalizationCatalog.format("ui.planet.commodities.composition_percent",
                "Fe", LocalizationCatalog.format("ui.unit.percent_value", "12.50")));
    }

    @Test
    void displayedNumericValuesUseTheActiveFormattingLocale() {
        var original = java.util.Locale.getDefault();
        try {
            java.util.Locale.setDefault(java.util.Locale.GERMANY);
            assertEquals("1.234,50", LocalSupplyChain.number(1234.5));
        } finally {
            java.util.Locale.setDefault(original);
        }
    }

    @Test
    void diplomacyAndSenateValuesHaveLocalizedLabels() {
        var missing = new java.util.ArrayList<String>();
        for (String tier : java.util.List.of(
                com.spaceconquest.engine.governance.DiplomacyProcessor.TOTAL_WAR,
                com.spaceconquest.engine.governance.DiplomacyProcessor.COLD_WAR,
                com.spaceconquest.engine.governance.DiplomacyProcessor.NEUTRAL,
                com.spaceconquest.engine.governance.DiplomacyProcessor.COMMERCIAL_ALLIANCE,
                com.spaceconquest.engine.governance.DiplomacyProcessor.INTEGRATED_FEDERATION)) {
            collectMissing(missing, "ui.diplomacy.tier." + tier.toLowerCase(java.util.Locale.ROOT));
        }
        for (String pact : java.util.List.of(
                com.spaceconquest.engine.governance.DiplomaticPact.MUTUAL_TRADE_AGREEMENT,
                com.spaceconquest.engine.governance.DiplomaticPact.SENSOR_DATA_SHARING,
                com.spaceconquest.engine.governance.DiplomaticPact.RESEARCH_SHARING_ACCORD,
                com.spaceconquest.engine.governance.DiplomaticPact.DEFENSIVE_PACT,
                com.spaceconquest.engine.governance.DiplomaticPact.MILITARY_ACCESS,
                com.spaceconquest.engine.governance.DiplomaticPact.VASSALIZATION_TREATY)) {
            collectMissing(missing, "ui.diplomacy.pact." + pact.toLowerCase(java.util.Locale.ROOT));
        }
        for (String status : java.util.List.of(
                com.spaceconquest.engine.governance.DiplomaticProposal.STATUS_PENDING,
                com.spaceconquest.engine.governance.DiplomaticProposal.STATUS_ACCEPTED,
                com.spaceconquest.engine.governance.DiplomaticProposal.STATUS_REVOKED,
                com.spaceconquest.engine.governance.DiplomaticProposal.STATUS_REJECTED,
                com.spaceconquest.engine.governance.DiplomaticProposal.STATUS_WITHDRAWN,
                com.spaceconquest.engine.governance.DiplomaticProposal.STATUS_EXPIRED)) {
            collectMissing(missing, "ui.diplomacy.proposal.status." + status.toLowerCase(java.util.Locale.ROOT));
        }
        for (String resolution : java.util.List.of(
                com.spaceconquest.engine.community.GalacticResolution.TYPE_MUTUAL_DEFENSE,
                com.spaceconquest.engine.community.GalacticResolution.TYPE_ANTI_PIRACY,
                com.spaceconquest.engine.community.GalacticResolution.TYPE_ENVIRONMENTAL_ACCORD,
                com.spaceconquest.engine.community.GalacticResolution.TYPE_FREE_TRADE,
                com.spaceconquest.engine.community.GalacticResolution.TYPE_SANCTION_EMBARGO,
                com.spaceconquest.engine.community.GalacticResolution.TYPE_SANCTION_FREEZE,
                com.spaceconquest.engine.community.GalacticResolution.TYPE_MILITARY_INTERVENTION)) {
            collectMissing(missing, "ui.senate.resolution_type." + resolution.toLowerCase(java.util.Locale.ROOT));
        }
        assertTrue(missing.isEmpty(), "Missing localization fields: " + missing);
    }

    @Test
    void everyTechnologyAndApplicationHasLocalizedNamesAndDescriptions() throws IOException {
        var missing = new java.util.ArrayList<String>();
        for (var technology : DataModelLoader.loadTechnologies()) {
            collectMissing(missing, "technology." + technology.id() + ".name");
            collectMissing(missing, "technology." + technology.id() + ".description");
            for (var application : technology.applications()) {
                collectMissing(missing, "application." + application.id() + ".name");
                collectMissing(missing, "application." + application.id() + ".description");
            }
        }
        for (var scenario : com.spaceconquest.engine.GameStartScenario.values()) {
            collectMissing(missing, "scenario." + scenario.name() + ".name");
            collectMissing(missing, "scenario." + scenario.name() + ".description");
        }
        com.spaceconquest.engine.ship.ShipyardTechnology.allStationBlueprints().forEach((id, blueprint) ->
                collectMissing(missing, "station_blueprint." + id + ".name"));
        assertTrue(missing.isEmpty(), "Missing localization fields: " + missing);
    }

    private static void collectMissing(java.util.List<String> missing, String fieldId) {
        String value = LocalizationCatalog.text(fieldId);
        if (value.startsWith("⟦") || value.isBlank()) missing.add(fieldId);
    }

    @Test
    void readinessAndShipValidationDiagnosticsResolveThroughLocaleFields() {
        assertEquals("Power grid deficit: output (4.0 kW) is below total draw (6.0 kW).",
                ShipDesignValidationText.translate("Power grid deficit: output (4.0 kW) is less than total draw (6.0 kW)"));
        assertEquals("Waiting: crossing electricity and arrival reserve are insufficient.",
                TradeReadinessDisplayText.tradeLeg("Waiting: crossing electricity and arrival reserve are insufficient."));
        assertEquals("This parking orbit is outside the planetary sphere-of-influence approximation.",
                OrbitalTravelDisplayText.translate("Parking orbit is outside the planetary sphere-of-influence approximation"));
        assertEquals("Resume paused work with funded scientists.",
                ResearchHistoryDisplayText.decisionReason("Resume paused work with funded scientists."));
        assertEquals("A local power deficit calls for feasible installed generation.",
                ResearchHistoryDisplayText.applicationContext("Local power deficit; improve feasible installed generation."));
        var combatState = com.spaceconquest.engine.GameState.builder().build();
        var decision = new com.spaceconquest.engine.combat.FleetEngagementRecord.TargetingDecision(4, "enemy-ship",
                "Laser cannon prioritizes enemy-ship: reduce incoming damage by neutralizing funded weapons or critical missile guidance; funded firepower 12.500 per round; combined funded threat 18.000; expected hits to neutralize 2.00; expected immediate threat reduction 4.000; committed fire reduction 3.000; guidance threat 1.500. Forecasts are estimates, not guaranteed damage.");
        String combatText = CombatTargetingHistoryText.decision(combatState, decision);
        assertTrue(combatText.contains("prioritized"));
        assertFalse(combatText.contains("enemy-ship"));
    }

    @Test
    void shipRecoveryReadinessMessagesAreLocalizedWithoutLeakingEntityIds() {
        var state = com.spaceconquest.engine.GameState.builder().build();
        assertEquals("Unknown ship: braking alone needs at least 12.500 kg propellant; 10.000 kg is aboard.",
                ShipPowerReadinessText.recovery(state, "ship-secret-id: braking alone needs at least 12.500 kg propellant; 10.000 kg aboard."));
        assertEquals("Orbital recovery from this ballistic state is unsupported; no free capture or docking is available.",
                ShipPowerReadinessText.recovery(state,
                        "Orbital recovery from this ballistic state is unsupported; no free capture or docking is available"));
        assertEquals("Ship electrical readiness details are unavailable.",
                ShipPowerReadinessText.forecast(state, "ship-secret-id", "unrecognized engine message"));
    }

    @Test
    void asteroidMiningStatusAndDecisionTextUseLocalizedReasons() {
        var state = com.spaceconquest.engine.GameState.builder().build();
        assertEquals("Waiting: Nearest commercial hub storage is full",
                AsteroidMiningText.status(state, "Waiting: nearest commercial hub storage is full"));
        assertEquals("Extracting ore; Service status is unavailable",
                AsteroidMiningText.status(state, "Extracting | Waiting: unrecognized private diagnostic"));
        assertEquals("Positive projected return", AsteroidMiningText.decisionReason("Positive projected return"));
        assertEquals("Decision details are unavailable", AsteroidMiningText.decisionReason("unknown raw reason"));
    }

    @Test
    void researchFeedbackLocalizesProgressAndPrerequisiteNames() throws IOException {
        var catalog = DataModelLoader.loadTechnologies();
        var prerequisite = catalog.getFirst();
        assertEquals("No funded research progress. Check scientist funding and project speed.",
                ResearchMessageDisplayText.translate(
                        "No funded progress. Check controlled population, education funding, scientist staffing and project speed.", catalog));
        assertEquals(LocalizationCatalog.format("ui.technology.blocked.requires_research",
                        TechnologyDisplayNames.technology(prerequisite.id())),
                ResearchMessageDisplayText.translate("Requires research: " + prerequisite.name() + ".", catalog));
        assertEquals(LocalizationCatalog.text("ui.technology.blocked.other"),
                ResearchMessageDisplayText.translate("unrecognized research source prose", catalog));
    }

    @Test
    void systemMapTooltipTemplatesKeepLocalizedLabelsAndGameDataValues() {
        assertEquals("The home system of humanity.", LocalizationCatalog.textOr("system.sol.description", "unlocalized source description"));
        assertEquals("A generated star system.", LocalizationCatalog.text("ui.map.system.description.generated"));
        assertEquals("Unexplored: Alpha Centauri",
                LocalizationCatalog.format("ui.map.system.fog_label", "Alpha Centauri"));
        assertEquals("COMBAT", LocalizationCatalog.text("ui.map.combat.marker"));
        assertEquals("Solar array (under construction)",
                LocalizationCatalog.format("ui.map.megastructure.construction_label", "Solar array"));
        assertEquals("Captured into orbit", OrbitalTravelText.fleetStatus(
                com.spaceconquest.engine.ship.OrbitalFlight.Status.CAPTURED));
        assertEquals("Orbital travel status unavailable", OrbitalTravelText.fleetStatus(null));
        String star = LocalizationCatalog.format("ui.map.info.star", "Sol", "G2V star", 1.989e30, 1_392_700, 8);
        assertTrue(star.startsWith("Star: Sol\nDescription: G2V star"));
        assertTrue(star.contains("Planets: 8"));
        String planet = LocalizationCatalog.format("ui.map.info.planet", "Terrestrial", "Earth",
                5.972e24, 9.81, 149_600_000, 12_742, 0, "Nitrogen and oxygen", "Yes", "Iron ore", 1,
                LocalizationCatalog.text("ui.map.volcanism.present"), 1.0);
        assertTrue(planet.startsWith("Terrestrial: Earth"));
        assertTrue(planet.contains("Gravity: 9.81 m/s²"));
        assertTrue(planet.contains("Resources: Iron ore\nMoons: 1"));
        assertTrue(planet.contains("Active volcanism: Present\nGeothermal site index: 1.00"));
        String moon = LocalizationCatalog.format("ui.map.info.moon", "Moon", "Earth",
                7.342e22, 1.62, 384_400, 3_474, "No atmosphere", "No", "Silicates",
                LocalizationCatalog.text("ui.map.volcanism.absent"), 0.25);
        assertTrue(moon.startsWith("Moon: Moon (orbiting Earth)"));
        assertTrue(moon.contains("Active volcanism: Not detected\nGeothermal site index: 0.25"));
    }

    @Test
    void volcanicHotspotAppearanceIsLoadedFromExternalCatalog() {
        assertEquals(javafx.scene.paint.Color.web("#ff642f"),
                CelestialAppearanceCatalog.color("volcanismHotspotColor"));
        assertTrue(CelestialAppearanceCatalog.value("volcanismHotspotOpacity", 0) > 0);
        assertTrue(CelestialAppearanceCatalog.value("volcanismHotspotOpacity", 1) <= 1);
        assertTrue(CelestialAppearanceCatalog.value("volcanismHotspotRadiusFactor", 0) > 0);
    }

    @Test
    void orbitalConstructorChoicesShowLocalizedShipNamesInsteadOfInternalIds() {
        var design = new com.spaceconquest.engine.ship.ShipDesign("design-id", "Independent carrier", "owner",
                "GENERAL_PURPOSE", "steel", java.util.List.of(), "steel", 0, 1000, 1000,
                0, 0, 100, 0, 0, true, false);
        var ship = new com.spaceconquest.engine.ship.ShipInstance("private-ship-id", design.id(), "owner",
                100, 0, 0, java.util.Map.of());
        var independent = new com.spaceconquest.engine.ship.IndependentShip(ship, "sol", 0, 0,
                com.spaceconquest.engine.ship.FleetLocation.at(
                        com.spaceconquest.engine.ship.FleetLocation.Site.orbit("earth")), "ALL");
        var state = com.spaceconquest.engine.GameState.builder().shipDesigns(java.util.List.of(design))
                .independentShips(java.util.List.of(independent)).build();

        String display = OrbitalStationConstructionCard.constructorDisplayName(state, "Builder fleet", ship.id());
        assertEquals("Builder fleet / Independent carrier", display);
        assertFalse(display.contains(ship.id()));
    }

    @Test
    void orbitalFactoryChoicesAndTooltipsUseLocalizedTemplates() {
        assertEquals("Copper processing · generation 3 · size 2",
                LocalizationCatalog.format("ui.stations.factory_choice", "Copper processing", 3, 2));
        String tooltip = LocalizationCatalog.format("ui.stations.factory_module_tooltip", 3, 2, 4, 1250,
                "copper line", 12.5, 40);
        assertTrue(tooltip.startsWith("Installs generation 3, size 2 in a 4-slot,"));
        assertTrue(tooltip.contains("copper line"));
        assertTrue(tooltip.contains("Rated process demand:"));
        assertTrue(tooltip.endsWith("40 workers."));
    }

    @Test
    void stationModuleTypeIdsResolveToLocalizedNames() {
        assertEquals("Solar panel array", StationModuleDisplayNames.type("SOLAR_ARRAY"));
        assertEquals("Military hangar", StationModuleDisplayNames.type("MILITARY_HANGAR"));
        assertEquals(LocalizationCatalog.text("ui.stations.module.unknown"),
                StationModuleDisplayNames.type("UNRECOGNIZED_MODULE_TYPE"));
        assertEquals("Station: Aurora (System: Sol, orbiting Earth)",
                LocalizationCatalog.format("ui.stations.summary.title", "Aurora", "Sol", "Earth"));
        String genericModule = LocalizationCatalog.format("ui.stations.summary.module_generic", "Solar panel array",
                2, 0.5, 4.0, "technician", 3, "Operational", "");
        assertTrue(genericModule.contains("Solar panel array (2 slots)"));
        assertFalse(genericModule.contains("SOLAR_ARRAY"));
        String elevator = LocalizationCatalog.format("ui.stations.elevator.summary", "Earth", "Terran Union",
                1000, 15, 99.5);
        assertTrue(elevator.contains("Planet: Earth | Owner: Terran Union"));
        assertFalse(elevator.contains("elevator-001"));
    }

    @Test
    void orbitalPowerDiagnosticsUseLocalizedTemplatesAndStatusNames() {
        String battery = new OrbitalBatteryStatus(250, 1000, 50, 75).displayText();
        assertTrue(battery.startsWith("Battery charge:"));
        assertTrue(battery.contains("charge limit:"));
        String combat = new OrbitalCombatPowerStatus(120, 100, 20, 30, 5, true).displayText();
        assertTrue(combat.startsWith("Demand with combat systems active:"));
        assertTrue(combat.endsWith("emergency power/brownout: active"));
        String normal = new OrbitalCombatPowerStatus(120, 100, 20, 30, 0, false).displayText();
        assertTrue(normal.endsWith("emergency power/brownout: inactive"));
    }

    @Test
    void empireWizardChoicesAndTraitsHaveLocalizedNamesAndDescriptions() {
        var missing = new java.util.ArrayList<String>();
        for (String government : java.util.List.of(
                com.spaceconquest.engine.scenario.CustomEmpireProfile.GOV_DEMOCRACY,
                com.spaceconquest.engine.scenario.CustomEmpireProfile.GOV_AUTOCRACY,
                com.spaceconquest.engine.scenario.CustomEmpireProfile.GOV_CORPORATE_OLIGARCHY,
                com.spaceconquest.engine.scenario.CustomEmpireProfile.GOV_HIVE_MIND))
            collectMissing(missing, "ui.empire_wizard.government." + government.toLowerCase(java.util.Locale.ROOT));
        for (String biology : java.util.List.of(
                com.spaceconquest.engine.scenario.CustomEmpireProfile.BIO_CARBON_HUMANOID,
                com.spaceconquest.engine.scenario.CustomEmpireProfile.BIO_CARBON_AVIAN,
                com.spaceconquest.engine.scenario.CustomEmpireProfile.BIO_CARBON_REPTILIAN,
                com.spaceconquest.engine.scenario.CustomEmpireProfile.BIO_SILICON_LITHOVORE,
                com.spaceconquest.engine.scenario.CustomEmpireProfile.BIO_GASEOUS_BREATHER))
            collectMissing(missing, "ui.empire_wizard.biochemical_type." + biology.toLowerCase(java.util.Locale.ROOT));
        for (var trait : com.spaceconquest.engine.scenario.SpeciesTrait.getStandardTraits()) {
            collectMissing(missing, "ui.empire_wizard.trait." + trait.id() + ".name");
            collectMissing(missing, "ui.empire_wizard.trait." + trait.id() + ".description");
        }
        for (String color : java.util.List.of("3498db", "e74c3c", "2ecc71", "f39c12", "9b59b6"))
            collectMissing(missing, "ui.empire_wizard.color." + color);
        Assertions.assertTrue(missing.isEmpty(), () -> "Missing empire wizard fields: " + String.join(", ", missing));
    }

    @Test
    void empirePoliciesAndOptionsHaveLocalizedNamesAndDescriptions() {
        var missing = new java.util.ArrayList<String>();
        for (var policy : com.spaceconquest.engine.governance.EmpirePolicyCatalog.all()) {
            collectMissing(missing, policy.nameFieldId());
            collectMissing(missing, policy.descriptionFieldId());
            for (var option : policy.options()) {
                collectMissing(missing, option.nameFieldId());
                collectMissing(missing, option.descriptionFieldId());
            }
        }
        Assertions.assertTrue(missing.isEmpty(), () -> "Missing policy localization fields: " + String.join(", ", missing));
    }

    @Test
    void resolvesUiAndDataFieldIdsFromExternalCatalog() {
        assertEquals("Economy", Tab.ECONOMY.getDisplayName());
        assertEquals("System budget and taxes", EconomySubView.SYSTEM.getDisplayName());
        assertEquals("All planetary bodies", FilterCategory.ALL_BODIES.getLabel());
        assertEquals("Population: 12", LocalizationCatalog.format("ui.planet.body.population_label", "12"));
        assertEquals("Earth", LocalizationCatalog.textOr("body.earth.name", "source value"));
        assertEquals("Iron Ore", MaterialDisplayNames.name("iron_ore"));
        assertEquals("Human", PeopleDisplayNames.race("human"));
        assertEquals("Farmer", PeopleDisplayNames.profession("farmer"));
        assertEquals("Household economy and wellbeing", LocalizationCatalog.text("ui.planet.people.households.title"));
        assertEquals("Unmet Iron Ore", LocalizationCatalog.format("ui.planet.people.unmet_good", MaterialDisplayNames.name("iron_ore")));
        assertEquals("Colonial economy ledger (3 colonized worlds)", LocalizationCatalog.format("ui.economy.colonies.title", 3));
        assertEquals("Private corporations and commercial registry (2 enterprises)",
                LocalizationCatalog.format("ui.economy.corporations.title", 2));
        assertEquals("Extraction", MarketOrientationDisplayNames.name("EXTRACTION"));
        assertEquals("Metallurgy", MarketOrientationDisplayNames.name("METALLURGY"));
        assertEquals("Agriculture", MarketOrientationDisplayNames.name("AGRICULTURE"));
        assertEquals("Transport", MarketOrientationDisplayNames.name("TRANSPORT"));
        assertEquals("Consumer", MarketOrientationDisplayNames.name("CONSUMER"));
        assertEquals("Star system economy overview — Sol system",
                LocalizationCatalog.format("ui.economy.system.title", "Sol"));
        assertEquals("Treasury reserves:", LocalizationCatalog.text("ui.economy.sovereign.treasury_reserves"));
        assertEquals("Education", LocalizationCatalog.text("service.education.name"));
        assertEquals("Not recorded", LocalizationCatalog.text("ui.economy.system.not_recorded"));
        assertEquals("Planet survey and power", LocalizationCatalog.text("ui.planet.detail.title"));
        assertEquals("Body: Earth | Generation: 10.0 kW | Demand: 8.0 kW | Net: 2.0 kW | Battery: 4.0 / 5.0 kWh | Tariff: 0.1234 credits/kWh | STABLE",
                LocalizationCatalog.format("ui.planet.detail.power_grids.summary", "Earth", "10.0", "8.0", "2.0", "4.0", "5.0", "0.1234", "STABLE"));
        assertEquals("Surface biome and environmental telemetry", LocalizationCatalog.text("ui.planet.surface.telemetry_title"));
        assertEquals("Empire management", LocalizationCatalog.text("ui.empire.view.title"));
        assertEquals("Population and demographics", LocalizationCatalog.text("ui.planet.population.title"));
        assertEquals("BROWNOUT ACTIVE", LocalizationCatalog.text("ui.planet.detail.power_grids.brownout"));
        assertEquals("Equatorial desert", LocalizationCatalog.text("biome.equatorial_desert.name"));
        assertEquals("Build on tile #7", LocalizationCatalog.format("ui.planet.surface.build_accessible", 7));
        assertEquals("Nitrogen and oxygen", PlanetaryBodyEntry.atmosphereName("NITROGEN_OXYGEN"));
        assertEquals("Gas giant", PlanetaryBodyEntry.typeName("GAS_GIANT"));
        assertEquals("Hive Mind", SocietyDisplayNames.name("Hive Mind"));
        assertEquals("Cargo transport", ShipRoleDisplayNames.name("CARGO_TRANSPORT"));
        assertEquals("Fighter", ShipRoleDisplayNames.name("FIGHTER"));
        assertEquals("Methane/LOX rocket engines", ShipModuleDisplayNames.name(
                com.spaceconquest.engine.ship.PropulsionCatalog.module("mod_methalox_rocket")));
        assertEquals("No sensor module", LocalizationCatalog.text("ui.ship_designer.no_sensor_module"));
        assertEquals("Dedicated supply tanks", LocalizationCatalog.text("ui.ship_supply.source.supply_tank"));
        assertEquals("Electrical fuel: Liquid oxygen", LocalizationCatalog.format("ui.ship_supply.electrical_fuel", "Liquid oxygen"));
        assertEquals("Switched off for power shortage: Sensors, Weapons",
                LocalizationCatalog.format("ui.ship.power.shed_services",
                        LocalizationCatalog.text("ui.ship.power.service.sensors") + ", "
                                + LocalizationCatalog.text("ui.ship.power.service.weapons")));
        assertEquals("Queued electrical fuel purchase for Pioneer.",
                LocalizationCatalog.format("ui.ship.power.electrical_fuel_queued", "Pioneer"));
        assertEquals("Buy stored grid electricity (kWh)",
                LocalizationCatalog.text("ui.ship.power.buy_grid_electricity"));
        assertEquals("Total transfer: 12.500000 kg", LocalizationCatalog.format("ui.fuel_sharing.total", "12.500000"));
        assertEquals("Dedicated supply tanks (2,000 kg): Liquid oxygen (LOX) 100.00 kg | Pump rate: 50.0 kg/h",
                LocalizationCatalog.format("ui.ship_supply_storage.inventory", "2,000", "Liquid oxygen (LOX) 100.00 kg", "50.0"));
        assertEquals("Paused local transfer: 50.0% complete | 2 days remaining | Maneuver fuel already committed",
                LocalizationCatalog.format("ui.ship.power.recovery.paused",
                        LocalizationCatalog.text("ui.ship.power.recovery.local_transfer"), "50.0", "2",
                        LocalizationCatalog.text("ui.ship.power.recovery.fuel_committed")));
        assertEquals("Wreck of {0}", LocalizationCatalog.text("ui.salvage.ship_wreck"));
        assertEquals("Ministry of finance and central commerce", MinistryDisplayNames.name("ministry_finance_commerce"));
        assertEquals(LocalizationCatalog.text("ui.economy.unknown_ministry"), MinistryDisplayNames.name("future_ministry_id"));
        assertEquals("Microgravity", FactorySpecificationCard.environmentName("MICROGRAVITY_NATIVE"));
        assertEquals(LocalizationCatalog.text("ui.industry.factory_spec.unknown_environment"),
                FactorySpecificationCard.environmentName("FUTURE_ENVIRONMENT"));
        assertEquals("Dyson swarm", MegastructureDisplayNames.type("DYSON_SWARM"));
        assertEquals("Ringworld", MegastructureDisplayNames.type("RINGWORLD"));
        assertEquals("Imperial megastructures and stellar engineering projects",
                LocalizationCatalog.text("ui.megastructures.title"));
        assertEquals("No active megastructures detected. Mastery of the stars requires monumental engineering.",
                LocalizationCatalog.text("ui.megastructures.empty"));
        assertEquals("Space elevator at Earth", LocalizationCatalog.format("ui.stations.elevator_name", "Earth"));
        assertEquals("Orbital stations, shipyard slipways and space elevators",
                LocalizationCatalog.text("ui.stations.view.title"));
        assertEquals("Build Solar array (4 slots)",
                LocalizationCatalog.format("ui.stations.build_module_slots", "Solar array", 4));
        assertEquals("Build Cargo hangar (30 ship hull slots, 100 kg cargo, 500 kg fuel)",
                LocalizationCatalog.format("ui.stations.build_civilian_hangar", "Cargo hangar", 100, 500, 30));
        assertEquals("Build Military hangar (30 ship hull slots)",
                LocalizationCatalog.format("ui.stations.build_military_hangar", "Military hangar", 30));
        assertEquals(" | Ship-fit capacity: 30 hull slots",
                LocalizationCatalog.format("ui.stations.module.ship_fit_capacity", 30));
        assertEquals("The station has no docking service or berth that can fit this ship or fleet.",
                LocalizationCatalog.text("ui.orbital_travel.docking_unavailable"));
        assertEquals("Steel frame stock: 120 kg for 3 slots. This material supports up to 10 slots with current research.",
                LocalizationCatalog.format("ui.stations.construction.frame_preview", "Steel", 120, 3, 10));
        assertEquals("2 → 5 slots (limit 10). Additional frame stock: 120 kg of Steel.",
                LocalizationCatalog.format("ui.stations.frame_expansion.limit_details", 2, 5, 10, 120, "Steel"));
        assertEquals("Station: Test station (System: Sol, orbiting Earth)",
                LocalizationCatalog.format("ui.stations.summary.title", "Test station", "Sol", "Earth"));
        String stationStats = LocalizationCatalog.format("ui.stations.summary.stats", 1, 10, 3, 600,
                90.0, 20.0, 30.0, 100.0, 200.0, 300.0, 400.0, "Steel", 2.0, 5.0,
                LocalizationCatalog.text("ui.stations.operational"), "0.1234");
        assertTrue(stationStats.contains("Slots: 1/10"));
        assertTrue(stationStats.contains("Power: 20.0/30.0 kW"));
        assertTrue(stationStats.contains("Tariff: 0.1234 credits/kWh"));
        assertEquals("Unknown location", CorporateDisplayNames.headquarters(null, "internal-location-id"));
        var gameState = SpaceConquestEngine.fromSolScenario().getGameState();
        var body = gameState.solarSystems().stream().flatMap(system -> system.planets().stream()).findFirst().orElseThrow();
        assertEquals(LocalizationCatalog.textOr("body." + body.id() + ".name", body.name()),
                CorporateDisplayNames.headquarters(gameState, body.id()));
        assertEquals("Small-body resource extraction", TechnologyDisplayNames.technology("space_mining"));
        assertEquals("Ship mining arrays", TechnologyDisplayNames.application("ship_mining_arrays"));
        assertEquals("Planetary geoengineering", TechnologyDisplayNames.technology("planetary_geoengineering"));
        assertEquals(LocalizationCatalog.text("ui.fleets.unknown_guard_target"),
                FleetGuardCard.targetName(gameState, com.spaceconquest.engine.ship.FleetGuardOrder.TargetType.FLEET, "missing-fleet"));
        assertEquals(LocalizationCatalog.textOr("body." + body.id() + ".name", body.name()),
                FleetGuardCard.targetName(gameState, com.spaceconquest.engine.ship.FleetGuardOrder.TargetType.BODY, body.id()));
    }

    @Test
    void exposesMissingFieldIdsInsteadOfEmbeddingAnotherLocaleFallback() {
        assertEquals("⟦ui.missing.label⟧", LocalizationCatalog.text("ui.missing.label"));
    }

    @Test
    void surfaceTransportLabelsResolveFromTheEnglishCatalog() {
        for (var field : java.util.List.of("introduction", "no_snapshot", "no_providers", "provider_status",
                "capacity_remaining", "capacity_exhausted", "mass_driver_unavailable", "local_cargo_prompt",
                "owned_ship_prompt", "no_local_stock", "select_cargo_and_ship", "launch_button",
                "launch_tooltip", "launch_queued", "launch_unavailable", "cargo_heading")) {
            String fieldId = "ui.planet.transport." + field;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing surface transport localization field " + fieldId);
        }
        for (var mode : java.util.List.of("mass_driver", "space_elevator", "rocket")) {
            String fieldId = "ui.planet.transport.mode." + mode;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing surface transport localization field " + fieldId);
        }
    }

    @Test
    void orbitalStationCargoLabelsAndCommandOutcomesResolveFromTheEnglishCatalog() {
        for (var field : java.util.List.of("storage_used", "dock_ship", "unload_button", "load_button",
                "unload_result", "load_result", "unload_failed", "load_failed")) {
            String fieldId = "ui.station_cargo_transfer." + field;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing orbital station cargo localization field " + fieldId);
        }
        for (var outcome : java.util.List.of("executed", "rejected", "cancelled")) {
            String fieldId = "ui.command.outcome." + outcome;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing command outcome localization field " + fieldId);
        }
    }

    @Test
    void localSupplyChainInstanceAndProductionLabelsResolveFromTheEnglishCatalog() {
        for (var field : java.util.List.of("facility_instance", "consumers_and_production")) {
            String fieldId = "ui.planet.supply_chain." + field;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing local supply chain localization field " + fieldId);
        }
    }

    @Test
    void businessFinanceAndProductionConstraintLabelsResolveFromTheEnglishCatalog() {
        for (var field : java.util.List.of("replacement_reserve", "unfunded_target", "operating_decision", "contract",
                "release_reserve", "queued", "request_failed", "request_executed", "request_rejected", "request_cancelled")) {
            String fieldId = "ui.industry.finance." + field;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing business finance localization field " + fieldId);
        }
        for (var kind : java.util.List.of("deposit", "rated_generator_fuel", "electricity", "working_capital",
                "market_storage", "research", "manufacturing_capacity", "local_marketplace", "work_or_site",
                "generator_environment", "rated_generator_funding")) {
            String fieldId = "ui.industry.constraint." + kind;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing production constraint localization field " + fieldId);
        }
        for (var field : java.util.List.of("electricity", "credits", "kilograms")) {
            String fieldId = "ui.industry.resource." + field;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing production resource localization field " + fieldId);
        }
    }

    @Test
    void hubStockTargetLabelsResolveFromTheEnglishCatalog() {
        for (var field : java.util.List.of("automatic_policy", "refill_requested", "waiting_threshold", "save",
                "invalid_target", "queued_at", "number_required", "help", "reorder_label", "target_label")) {
            String fieldId = "ui.hub_stock." + field;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing hub stock target localization field " + fieldId);
        }
    }

    @Test
    void hubFuelPlanningLabelsResolveFromTheEnglishCatalog() {
        for (var field : java.util.List.of("input_help", "preview_help", "estimate", "preview", "queue",
                "inputs_changed_preview", "inputs_changed_estimate", "fuel_changed", "estimating", "estimate_failed",
                "targets_unavailable", "invalid_inputs", "queued_at", "heading", "departure", "daily_demand",
                "supplier_cycle", "safety_days", "ingredient_target", "formula", "planning_caveat",
                "estimate_overview", "no_usage_history", "usage_history", "stockout_history", "supplier_estimate",
                "estimate_caveat", "review_delays", "no_cycle_estimate", "mixture_separator")) {
            String fieldId = "ui.hub_fuel_plan." + field;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing hub fuel planning localization field " + fieldId);
        }
    }

    @Test
    void hubFuelCoverageLabelsResolveFromTheEnglishCatalog() {
        for (var field : java.util.List.of("checking", "unavailable", "heading", "note", "usable", "ingredient_stock",
                "configured_target", "automatic_target", "request_and_source", "replenishment_needed", "awaiting_inbound",
                "no_request", "no_history", "history", "history_period", "routes", "list_separator")) {
            String fieldId = "ui.hub_fuel_coverage." + field;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing hub fuel coverage localization field " + fieldId);
        }
        for (var warning : java.util.List.of("no_fuel", "stockout", "below_reorder", "no_source_stock", "no_route",
                "roaming_only", "unavailable_routes")) {
            String fieldId = "ui.hub_fuel_coverage.warning." + warning;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing hub fuel coverage localization field " + fieldId);
        }
    }

    @Test
    void commercialHubViewLabelsResolveFromTheEnglishCatalog() {
        for (var field : java.util.List.of("title", "close", "ready", "empty", "metrics")) {
            String fieldId = "ui.commercial_hubs." + field;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing commercial hub localization field " + fieldId);
        }
        for (var field : java.util.List.of("title", "origin", "destination", "freighter", "material", "transfer",
                "minimum_stock", "commission", "roaming", "queued_roaming", "queued_fixed")) {
            String fieldId = "ui.commercial_hubs.create_route." + field;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing commercial hub localization field " + fieldId);
        }
        for (var field : java.util.List.of("roaming", "fixed")) {
            String fieldId = "ui.commercial_hubs.route_name." + field;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing commercial hub localization field " + fieldId);
        }
        for (var field : java.util.List.of("heading", "empty", "mixed_cargo", "row", "finances", "manifest_item",
                "manifest_separator", "mode_roaming", "mode_fixed", "cancel", "decommissioned")) {
            String fieldId = "ui.commercial_hubs.routes." + field;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing commercial hub localization field " + fieldId);
        }
        for (var field : java.util.List.of("heading", "row")) {
            String fieldId = "ui.commercial_hubs.orders." + field;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing commercial hub localization field " + fieldId);
        }
    }

    @Test
    void systemEconomyWorkbenchLabelsResolveFromTheEnglishCatalog() {
        for (var field : java.util.List.of("title", "description", "total_budget",
                "education", "law", "health", "infrastructure", "militia", "tax", "empire_transfer",
                "projected_balance", "last_transfer", "presets", "preset_balanced", "preset_industry", "preset_security",
                "preset_welfare", "preset_tax", "stage_policy", "ready", "queued", "no_controller",
                "calculated_budget", "sector_funding_readout", "contribution_readout", "proposed_tax",
                "last_balance", "no_balance", "percent_label")) {
            String fieldId = "ui.economy.workbench." + field;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing system economy workbench localization field " + fieldId);
        }
    }

    @Test
    void factoryGenerationCardStringsResolveFromTheEnglishCatalog() {
        for (var field : java.util.List.of("title", "loading_generations", "generations_unavailable", "no_generations",
                "preview_construction", "queue_construction", "research_generation", "level_zero_note",
                "generation_research_available", "request_machinery_stock", "machinery_stock_requested",
                "current_installation", "checking_requirements", "preview_unavailable", "preview_ready",
                "construction_queued", "research_queued", "application_and_site", "new_or_existing",
                "sophistication", "size", "scientists", "preview_recovery", "queue_decommission",
                "select_factory_for_recovery", "decommission_queued", "decommission_heading", "checking_recovery",
                "recovery_unavailable", "recovered_materials", "recovery_proceeds", "unrecoverable_residue",
                "recovery_ready", "decommission_needs_preparation", "loading_specification", "specification_unavailable")) {
            String fieldId = "ui.industry.factory_card." + field;
            Assertions.assertFalse(LocalizationCatalog.text(fieldId).startsWith("⟦"),
                    () -> "Missing factory card localization field " + fieldId);
        }
    }

    @Test
    void factoryResearchStatusLocalizesStructuredAlternativeRequirements() throws IOException {
        var catalog = DataModelLoader.loadTechnologies();
        var status = new com.spaceconquest.engine.technology.ResearchFeedback.DevelopmentStatus(
                com.spaceconquest.engine.technology.ResearchFeedback.DevelopmentStatusCode.EQUIPMENT_REQUIREMENTS,
                2, 0, java.util.List.of(), java.util.List.of(
                java.util.Map.of("ship_structure_forming", 2),
                java.util.Map.of("carbon_fiber_composite_forming", 1)));
        String text = FactoryResearchStatusDisplay.text(status, catalog);
        assertTrue(text.startsWith("Requires one of:"));
        assertTrue(text.contains("level 2"));
        Assertions.assertFalse(text.contains("⟦"));
    }

    @Test
    void decommissionBlockerUsesLocalizedMaterialName() {
        var blocker = new com.spaceconquest.control.command.DecommissionDevelopedFactoryQuote.BlockerData(
                com.spaceconquest.control.command.DecommissionDevelopedFactoryQuote.BlockerCode.INVALID_RECOVERY_PRICE,
                "steel_scrap");
        assertEquals("No valid recovery price for Steel scrap.", DecommissionBlockerDisplay.text(blocker));
    }

    @Test
    void externalNameCatalogsCoverCurrentMaterialPeopleAndTechnologyIds() throws IOException {
        var missing = new java.util.ArrayList<String>();
        for (var material : DataModelLoader.loadMaterials()) {
            collectMissing(missing, LocalizationCatalog.text(MaterialDisplayNames.fieldId(material.id())), "material", material.id());
            collectMissing(missing, MaterialDisplayNames.name(material.id()), "material display", material.id());
            if (material.equipment() != null)
                collectMissing(missing, EquipmentTypeDisplayNames.name(material.equipment().type()),
                        "equipment type", material.equipment().type());
        }
        for (var race : DataModelLoader.loadRaces())
            collectMissing(missing, PeopleDisplayNames.race(race.id()), "race", race.id());
        for (var profession : DataModelLoader.loadProfessions())
            collectMissing(missing, PeopleDisplayNames.profession(profession.id()), "profession", profession.id());
        for (var ministry : DataModelLoader.loadMinistries())
            collectMissing(missing, MinistryDisplayNames.name(ministry.id()), "ministry", ministry.id());
        for (var technology : DataModelLoader.loadTechnologies()) {
            collectMissing(missing, LocalizationCatalog.text("technology." + technology.id() + ".name"), "technology", technology.id());
            collectMissing(missing, TechnologyDisplayNames.technology(technology.id()), "technology display", technology.id());
            for (var application : technology.applications()) {
                collectMissing(missing, LocalizationCatalog.text("application." + application.id() + ".name"), "application", application.id());
                collectMissing(missing, TechnologyDisplayNames.application(application.id()), "application display", application.id());
                if (application.combatModule() != null)
                    collectMissing(missing, ShipModuleDisplayNames.name(application.combatModule().id()),
                            "ship module", application.combatModule().id());
                var work = com.spaceconquest.engine.industry.ProductionWork.definition(application.id());
                if (work != null) collectMissing(missing,
                        LocalizationCatalog.text(IndustryProcessDisplayNames.fieldId(work.processType())),
                        "industry process", work.processType());
                if (application.shipyardTechnology() != null)
                    application.shipyardTechnology().yards().keySet().forEach(type -> collectMissing(missing,
                            LocalizationCatalog.text(ShipyardModuleDisplayNames.fieldId(type)), "shipyard module", type));
                if (application.productionRecipe() != null) {
                    var recipe = application.productionRecipe();
                    if (recipe.farming() != null && recipe.farming().controlled() != null)
                        recipe.farming().controlled().energyKwhPerBatch().keySet().forEach(carrier -> collectMissing(missing,
                                LocalizationCatalog.text("ui.industry.energy_carrier." + carrier), "farming energy carrier", carrier));
                    if (recipe.refineryProcess() != null) recipe.refineryProcess().profiles().stream()
                            .flatMap(profile -> profile.operatingConditions().keySet().stream()).distinct()
                            .forEach(parameter -> collectMissing(missing,
                                    LocalizationCatalog.text("industry.refinery.parameter." + parameter),
                                    "refinery parameter", parameter));
                }
            }
        }
        for (var source : com.spaceconquest.engine.industry.ProcessInput.Source.values())
            collectMissing(missing, LocalizationCatalog.text("industry.process_source." + source.name().toLowerCase(java.util.Locale.ROOT)),
                    "industry input source", source.name());
        for (var kind : com.spaceconquest.engine.ship.FleetServiceEvent.Kind.values())
            collectMissing(missing, LocalizationCatalog.text("ui.fleets.service.event_kind."
                    + kind.name().toLowerCase(java.util.Locale.ROOT)), "fleet service event", kind.name());
        for (var profile : com.spaceconquest.engine.ship.ShipMissionProfile.values())
            collectMissing(missing, ShipMissionProfileDisplayNames.name(profile), "ship mission profile", profile.name());
        for (var kind : com.spaceconquest.engine.ship.FleetLocation.Kind.values())
            collectMissing(missing, LocalizationCatalog.text("ui.fleets.site_kind."
                    + kind.name().toLowerCase(java.util.Locale.ROOT)), "fleet location kind", kind.name());
        com.spaceconquest.engine.ship.ShipyardTechnology.allStationModuleTemplates().values().stream()
                .map(template -> template.module().type()).distinct()
                .forEach(type -> collectMissing(missing, StationModuleDisplayNames.type(type), "station module type", type));
        com.spaceconquest.engine.ship.ShipyardTechnology.allStationModuleTemplates().forEach((id, template) -> {
            if (!template.combatModuleId().isBlank())
                collectMissing(missing, ShipModuleDisplayNames.name(template.combatModule()), "station weapon module", id);
        });
        com.spaceconquest.engine.ship.SensorModuleCatalog.IDS.forEach(id -> collectMissing(missing,
                StationModuleDisplayNames.name(com.spaceconquest.engine.ship.SensorModuleCatalog.stationModule(id)),
                "station sensor module", id));
        Assertions.assertTrue(missing.isEmpty(), () -> "Missing external names: " + String.join(", ", missing));
    }

    @Test
    void externalNameCatalogCoversCurrentSolSystemsAndPlanetaryBodies() {
        var state = SpaceConquestEngine.fromSolScenario().getGameState();
        var missing = new java.util.ArrayList<String>();
        for (var system : state.solarSystems()) {
            collectMissing(missing, LocalizationCatalog.text("system." + system.id() + ".name"), "system", system.id());
            for (var planet : system.planets()) {
                collectMissing(missing, LocalizationCatalog.text("body." + planet.id() + ".name"), "planet", planet.id());
                collectMissing(missing, PlanetaryBodyEntry.typeName(planet.type()), "planet type", planet.type());
                collectMissing(missing, PlanetaryBodyEntry.atmosphereName(planet.atmosphere()),
                        "planet atmosphere", planet.atmosphere());
                for (var moon : planet.moons()) {
                    collectMissing(missing, LocalizationCatalog.text("body." + moon.id() + ".name"), "moon", moon.id());
                    collectMissing(missing, PlanetaryBodyEntry.typeName("Moon"), "planet type", "Moon");
                    collectMissing(missing, PlanetaryBodyEntry.atmosphereName(moon.atmosphere()),
                            "moon atmosphere", moon.atmosphere());
                }
            }
        }
        Assertions.assertTrue(missing.isEmpty(), () -> "Missing localized system/body names: " + String.join(", ", missing));
    }

    @Test
    void unknownDataIdentifiersUseLocalizedFallbacksAndCurrentBiomesAreNamed() {
        assertEquals(LocalizationCatalog.text("ui.people.unknown_race"), PeopleDisplayNames.race("untranslated_race_id"));
        assertEquals(LocalizationCatalog.text("ui.people.unknown_profession"), PeopleDisplayNames.profession("untranslated_profession_id"));
        assertEquals(LocalizationCatalog.text("ui.technology.unknown"), TechnologyDisplayNames.technology("untranslated_technology_id"));
        assertEquals(LocalizationCatalog.text("ui.technology.unknown_application"), TechnologyDisplayNames.application("untranslated_application_id"));
        assertEquals(LocalizationCatalog.text("ui.corporations.unknown_market_orientation"), MarketOrientationDisplayNames.name("untranslated_orientation"));
        assertEquals(LocalizationCatalog.text("ui.fleets.unknown_role"), ShipRoleDisplayNames.name("untranslated_role"));
        assertEquals(LocalizationCatalog.text("ui.economy.unknown_society"), SocietyDisplayNames.name("untranslated_society"));
        assertEquals(LocalizationCatalog.text("ui.megastructure.unknown_type"), MegastructureDisplayNames.type("untranslated_megastructure"));
        assertEquals(LocalizationCatalog.text("ui.ship_designer.unknown_capability"), ShipCapabilityDisplayNames.name("untranslated_capability"));
        assertEquals(LocalizationCatalog.text("atmosphere.unknown.name"), PlanetaryBodyEntry.atmosphereName("untranslated_atmosphere"));
        assertEquals(LocalizationCatalog.text("planet.type.unknown.name"), PlanetaryBodyEntry.typeName("untranslated_body_type"));
        assertEquals("Moon", PlanetaryBodyEntry.typeName("Moon"));
        for (var biome : java.util.List.of("polar_ice", "equatorial_desert", "volcanic_ridge", "oceanic_shelf",
                "mountain_range", "temperate_plains", "radioactive_crater", "barren_rock"))
            assertLocalized(LocalizationCatalog.text("biome." + biome + ".name"), "biome", biome);
    }

    @Test
    void geothermalSiteSuitabilityIsLocalizedFromExternalCatalog() {
        assertEquals("Earth geothermal site index: 1.25 (higher means greater potential; a geothermal plant is required to generate power).",
                LocalizationCatalog.format("ui.planet.detail.power_grids.geothermal_potential", "Earth", "1.25"));
        assertEquals("Earth active volcanism: present", LocalizationCatalog.format(
                "ui.planet.detail.power_grids.volcanism_status", "Earth",
                LocalizationCatalog.text("ui.planet.detail.power_grids.volcanism_present")));
        assertEquals("not detected", LocalizationCatalog.text(
                "ui.planet.detail.power_grids.volcanism_not_present"));
    }

    private static void collectMissing(java.util.List<String> missing, String value, String kind, String id) {
        if (value.startsWith("⟦") || value.equals(LocalizationCatalog.text("ui.material.unknown")))
            missing.add(kind + " " + id);
    }

    private static void assertLocalized(String value, String kind, String id) {
        Assertions.assertFalse(value.startsWith("⟦"), () -> "Missing " + kind + " name field for " + id);
    }
}
