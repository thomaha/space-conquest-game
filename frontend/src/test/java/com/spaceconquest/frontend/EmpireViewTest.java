package com.spaceconquest.frontend;

import com.spaceconquest.frontend.empire.EmpireView;
import com.spaceconquest.frontend.empire.CorporationsTab;
import com.spaceconquest.frontend.empire.Tab;
import com.spaceconquest.frontend.empire.FilterCategory;
import com.spaceconquest.frontend.empire.SortOption;
import com.spaceconquest.frontend.empire.EconomySubView;
import com.spaceconquest.frontend.empire.EmpireEconomyReport;
import com.spaceconquest.frontend.empire.SystemEconomyReport;
import com.spaceconquest.frontend.empire.ColonyEconomyEntry;
import com.spaceconquest.frontend.empire.CorporateEconomyEntry;
import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.BuildFacilityCommand;
import com.spaceconquest.control.command.ColonizePlanetCommand;
import com.spaceconquest.control.command.PlaceFacilityOnTileCommand;
import com.spaceconquest.control.command.StartProspectingMissionCommand;
import com.spaceconquest.control.command.StartTerraformingProjectCommand;
import com.spaceconquest.control.command.SetCorporateMilitaryShipbuildingLicenseCommand;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MinistryAssignment;
import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.SpaceConquestEngine;
import com.spaceconquest.engine.economy.PlanetaryBalanceSheet;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.HouseholdDurables;
import com.spaceconquest.engine.economy.HouseholdWater;
import com.spaceconquest.engine.economy.HouseholdWellbeing;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.SpaceElevator;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.technology.ResearchProject;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class EmpireViewTest {

    @BeforeAll
    public static void initJavaFx() {
        try {
            javafx.application.Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Toolkit already initialized
        }
    }

    @Test
    public void testPlanetaryBodyEntryFromPlanet() {
        Planet colonizedPlanet = new Planet(
                "earth", "Earth", "Home world",
                5.97e24, 9.81, 1.0, 0.0, 12742.0, "TERRESTRIAL", "Oxygen-Nitrogen",
                true, 0.71, List.of("iron_ore", "copper_ore", "silicates"),
                List.of(), List.of(new Population("human", Map.of(20, 5000000L, 30, 3000000L)))
        );
        SolarSystem sol = new SolarSystem(
                "sol", "Sol", "Home solar system",
                0.0, 0.0, 0.0, 1.0, 1392700.0, "#fff5f0",
                List.of(colonizedPlanet), List.of()
        );

        PlanetaryBodyEntry entry = PlanetaryBodyEntry.fromPlanet(colonizedPlanet, sol, List.of());
        assertNotNull(entry);
        assertEquals("earth", entry.id());
        assertEquals("Earth", entry.name());
        assertEquals("Earth", entry.localizedName());
        assertEquals("body.earth.name", entry.nameFieldId());
        assertEquals("sol", entry.systemId());
        assertEquals("Sol", entry.systemName());
        assertFalse(entry.isMoon());
        assertNull(entry.parentPlanetName());
        assertEquals(8000000L, entry.totalPopulation());
        assertTrue(entry.isColonized());
        assertFalse(entry.isColonizable(), "Colonized worlds should not be marked colonizable targets");
        assertEquals(9.81, entry.gravity(), 0.001);
        assertEquals(12742.0, entry.diameter(), 0.001);
        assertEquals(3, entry.resourceCount());
        assertEquals("Oxygen-Nitrogen", entry.getAtmosphere());
        assertTrue(entry.hasLiquidWater());
        assertEquals("TERRESTRIAL", entry.getBodyType());
        assertEquals(3, entry.getResources().size());
    }

    @Test
    public void testPlanetSurfaceMapOnlyMarksDiscoveredDeposits() {
        Planet planet = new Planet("survey-world", "Survey World", "", 5.0e24, 9.0, 1.0, 0, 12000,
                "TERRESTRIAL", "Nitrogen", false, 0, List.of(), List.of(), List.of());
        var hidden = new com.spaceconquest.engine.industry.GeologicalDeposit(
                "hidden-vein", planet.id(), "iron_ore", 1000, 1000, 1, false, "terran_confederation");
        var discovered = new com.spaceconquest.engine.industry.GeologicalDeposit(
                "mapped-vein", planet.id(), "copper_ore", 1000, 1000, 1, true, "terran_confederation");

        PlanetaryBodyEntry hiddenEntry = PlanetaryBodyEntry.fromPlanet(planet, null, List.of(hidden));
        PlanetaryBodyEntry mappedEntry = PlanetaryBodyEntry.fromPlanet(planet, null, List.of(discovered));

        assertTrue(hiddenEntry.biomeGrid().tiles().stream().noneMatch(tile -> tile.hasDeposit()));
        assertTrue(mappedEntry.biomeGrid().tiles().stream().anyMatch(tile -> tile.hasDeposit()));
    }

    @Test
    public void testPlanetaryBodyEntryFromMoon() {
        Moon luna = new Moon(
                "luna", "Luna", "Earth's natural satellite",
                7.34e22, 1.62, 384400.0, 3474.0, "None",
                false, 0.0, List.of("helium_3", "silicates"),
                List.of()
        );
        Planet earth = new Planet(
                "earth", "Earth", "Home world",
                5.97e24, 9.81, 1.0, 0.0, 12742.0, "TERRESTRIAL", "Oxygen-Nitrogen",
                true, 0.71, List.of(), List.of(luna), List.of()
        );
        SolarSystem sol = new SolarSystem(
                "sol", "Sol", "Sol system",
                0.0, 0.0, 0.0, 1.0, 1392700.0, "#fff5f0",
                List.of(earth), List.of()
        );

        PlanetaryBodyEntry entry = PlanetaryBodyEntry.fromMoon(luna, earth, sol, List.of());
        assertNotNull(entry);
        assertEquals("luna", entry.id());
        assertEquals("Luna", entry.name());
        assertEquals("sol", entry.systemId());
        assertEquals("Sol", entry.systemName());
        assertTrue(entry.isMoon());
        assertEquals("Earth", entry.parentPlanetName());
        assertEquals(0L, entry.totalPopulation());
        assertFalse(entry.isColonized());
        assertTrue(entry.isColonizable(), "Uncolonized moon with 1.62 m/s² is colonizable");
        assertEquals(1.62, entry.gravity(), 0.001);
        assertEquals(3474.0, entry.diameter(), 0.001);
        assertEquals(2, entry.resourceCount());
        assertEquals("None", entry.getAtmosphere());
        assertFalse(entry.hasLiquidWater());
        assertEquals("Moon", entry.getBodyType());
    }

    @Test
    public void testFilteringPredicates() {
        Planet earth = new Planet(
                "earth", "Earth", "Colonized",
                5.97e24, 9.81, 1.0, 0, 12742, "TERRESTRIAL", "Oxygen-Nitrogen",
                true, 0.71, List.of("iron"), List.of(),
                List.of(new Population("human", Map.of(25, 1000L)))
        );
        Planet mars = new Planet(
                "mars", "Mars", "Colonizable",
                6.41e23, 3.71, 1.5, 0, 6779, "TERRESTRIAL", "Carbon Dioxide",
                false, 0.0, List.of("iron", "nickel"), List.of(),
                List.of()
        );
        Planet jupiter = new Planet(
                "jupiter", "Jupiter", "Uninhabitable Gas Giant",
                1.89e27, 24.79, 5.2, 0, 139820, "GAS_GIANT", "Hydrogen-Helium",
                false, 0.0, List.of("hydrogen"), List.of(),
                List.of()
        );
        Moon europa = new Moon(
                "europa", "Europa", "Colonizable Moon",
                4.8e22, 1.315, 670900, 3121, "Trace",
                true, 0.1, List.of("water_ice"), List.of()
        );

        SolarSystem sol = new SolarSystem(
                "sol", "Sol", "Sol",
                0, 0, 0, 1.0, 1392700, "#ffffff",
                List.of(earth, mars, new Planet(jupiter.id(), jupiter.name(), jupiter.description(),
                        jupiter.mass(), jupiter.gravity(), jupiter.distance(), jupiter.inclination(),
                        jupiter.diameter(), jupiter.type(), jupiter.atmosphere(), jupiter.hasLiquidWater(),
                        jupiter.waterLevel(), jupiter.resources(), List.of(europa), List.of())),
                List.of()
        );

        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.updateData(List.of(sol), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        // Default: Colonized
        view.setCurrentFilter(FilterCategory.COLONIZED);
        List<PlanetaryBodyEntry> colonized = view.getFilteredAndSortedPlanetaryBodies();
        assertEquals(1, colonized.size());
        assertEquals("earth", colonized.getFirst().id());

        // Uncolonized: mars, jupiter, europa
        view.setCurrentFilter(FilterCategory.UNCOLONIZED);
        List<PlanetaryBodyEntry> uncolonized = view.getFilteredAndSortedPlanetaryBodies();
        assertEquals(3, uncolonized.size());

        // Colonizable: mars, europa (jupiter is gas giant with 24.79 m/s²)
        view.setCurrentFilter(FilterCategory.COLONIZABLE);
        List<PlanetaryBodyEntry> colonizable = view.getFilteredAndSortedPlanetaryBodies();
        assertEquals(2, colonizable.size());
        assertTrue(colonizable.stream().anyMatch(b -> b.id().equals("mars")));
        assertTrue(colonizable.stream().anyMatch(b -> b.id().equals("europa")));

        // All bodies: earth, mars, jupiter, europa
        view.setCurrentFilter(FilterCategory.ALL_BODIES);
        List<PlanetaryBodyEntry> all = view.getFilteredAndSortedPlanetaryBodies();
        assertEquals(4, all.size());

        // Only planets: earth, mars, jupiter
        view.setCurrentFilter(FilterCategory.ONLY_PLANETS);
        List<PlanetaryBodyEntry> planetsOnly = view.getFilteredAndSortedPlanetaryBodies();
        assertEquals(3, planetsOnly.size());
        assertTrue(planetsOnly.stream().noneMatch(PlanetaryBodyEntry::isMoon));

        // Only moons: europa
        view.setCurrentFilter(FilterCategory.ONLY_MOONS);
        List<PlanetaryBodyEntry> moonsOnly = view.getFilteredAndSortedPlanetaryBodies();
        assertEquals(1, moonsOnly.size());
        assertEquals("europa", moonsOnly.getFirst().id());
    }

    @Test
    public void testSortingComparators() {
        Planet p1 = new Planet("b_alpha", "Beta Planet", "", 1e24, 5.0, 1, 0, 5000, "TERRESTRIAL", "", false, 0, List.of("a", "b", "c"), List.of(), List.of(new Population("r", Map.of(20, 100L))));
        Planet p2 = new Planet("a_omega", "Alpha Planet", "", 1e24, 15.0, 1, 0, 15000, "TERRESTRIAL", "", false, 0, List.of("a"), List.of(), List.of(new Population("r", Map.of(20, 500L))));

        SolarSystem sysB = new SolarSystem("sys_b", "Zeta System", "", 0, 0, 0, 1, 1000, "#fff", List.of(p1), List.of());
        SolarSystem sysA = new SolarSystem("sys_a", "Alpha System", "", 0, 0, 0, 1, 1000, "#fff", List.of(p2), List.of());

        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.updateData(List.of(sysB, sysA), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
        view.setCurrentFilter(FilterCategory.ALL_BODIES);

        // Name A-Z
        view.setCurrentSort(SortOption.NAME_AZ);
        List<PlanetaryBodyEntry> sortByName = view.getFilteredAndSortedPlanetaryBodies();
        assertEquals("Alpha Planet", sortByName.getFirst().name());
        assertEquals("Beta Planet", sortByName.get(1).name());

        // System name
        view.setCurrentSort(SortOption.SYSTEM_NAME);
        List<PlanetaryBodyEntry> sortBySystem = view.getFilteredAndSortedPlanetaryBodies();
        assertEquals("Alpha System", sortBySystem.getFirst().systemName());
        assertEquals("Zeta System", sortBySystem.get(1).systemName());

        // Population Descending
        view.setCurrentSort(SortOption.POPULATION_DESC);
        List<PlanetaryBodyEntry> sortByPop = view.getFilteredAndSortedPlanetaryBodies();
        assertEquals(500L, sortByPop.getFirst().totalPopulation());
        assertEquals(100L, sortByPop.get(1).totalPopulation());

        // Size Descending
        view.setCurrentSort(SortOption.SIZE_DESC);
        List<PlanetaryBodyEntry> sortBySize = view.getFilteredAndSortedPlanetaryBodies();
        assertEquals(15000.0, sortBySize.getFirst().diameter());
        assertEquals(5000.0, sortBySize.get(1).diameter());

        // Gravity Descending
        view.setCurrentSort(SortOption.GRAVITY_DESC);
        List<PlanetaryBodyEntry> sortByGrav = view.getFilteredAndSortedPlanetaryBodies();
        assertEquals(15.0, sortByGrav.getFirst().gravity());
        assertEquals(5.0, sortByGrav.get(1).gravity());

        // Resources Descending
        view.setCurrentSort(SortOption.RESOURCES_DESC);
        List<PlanetaryBodyEntry> sortByRes = view.getFilteredAndSortedPlanetaryBodies();
        assertEquals(3, sortByRes.getFirst().resourceCount());
        assertEquals(1, sortByRes.get(1).resourceCount());
    }

    @Test
    public void testTechnologyValidation() {
        Empire playerEmpire = new Empire(
                "terran_confederation", "Terran Confederation", "human", "Individualist",
                50000.0, 0.15, List.of("sol"),
                List.of(new MinistryAssignment("interior", "diplomat", 1.2)),
                Map.of(),
                List.of("electricity", "rocketry", "geological_prospecting"),
                List.of()
        );

        ResearchProject projectDone = new ResearchProject(
                "proj_gene", "terran_confederation", "gene_technology",
                false, 5000.0, 5000.0, 10, 1.0
        );

        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.setPlayerEmpireId("terran_confederation");
        view.updateData(List.of(), List.of(playerEmpire), List.of(), List.of(projectDone), List.of(), List.of(), List.of(), List.of(), List.of());

        assertTrue(view.isTechnologyUnlocked("electricity"));
        assertTrue(view.isTechnologyUnlocked("rocketry"));
        assertTrue(view.isTechnologyUnlocked("geological_prospecting"));
        assertTrue(view.isTechnologyUnlocked("gene_technology"), "Completed research project should unlock tech");
        assertFalse(view.isTechnologyUnlocked("antimatter"), "Unresearched tech should remain locked");
    }

    @Test
    public void testTabSwitchingAndRoot() {
        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        assertNotNull(view.getRoot());
        assertEquals(Tab.ECONOMY, view.getCurrentTab());

        view.selectTab(Tab.CABINET);
        assertEquals(Tab.CABINET, view.getCurrentTab());

        view.selectTab(Tab.PLANETS);
        assertEquals(Tab.PLANETS, view.getCurrentTab());

        view.selectTab(Tab.STATIONS);
        assertEquals(Tab.STATIONS, view.getCurrentTab());

        view.selectTab(Tab.CORPORATIONS);
        assertEquals(Tab.CORPORATIONS, view.getCurrentTab());

        view.selectTab(Tab.MEGASTRUCTURES);
        assertEquals(Tab.MEGASTRUCTURES, view.getCurrentTab());

        view.selectTab(Tab.ECONOMY);
        assertEquals(Tab.ECONOMY, view.getCurrentTab());
    }

    @Test
    public void testClickingThroughTabsWhileVisibleWithLoadedData() {
        SpaceConquestEngine engine = SpaceConquestEngine.fromSolScenario();
        GameState gameState = engine.getGameState();

        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.setPlayerEmpireId("terran_confederation");
        view.updateData(gameState);
        view.show();
        assertTrue(view.getRoot().isVisible());

        // Cycle through all tabs repeatedly while root is visible
        for (int i = 0; i < 3; i++) {
            for (Tab tab : Tab.values()) {
                assertDoesNotThrow(() -> view.selectTab(tab), "Switching to tab " + tab + " must not throw");
                assertEquals(tab, view.getCurrentTab());
            }
        }
    }

    @Test
    public void testPolicySelectionStagesAValidatedEmpireCommand() {
        GameState state = SpaceConquestEngine.fromSolScenario().getGameState();
        HumanController controller = new HumanController();
        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.setPlayerEmpireId("terran_confederation");
        view.setHumanController(controller);
        view.updateData(state);
        view.selectTab(Tab.POLICIES);

        var selector = findComboBox(view.getRoot());
        assertNotNull(selector);
        assertNotNull(findNodeWithStyleClass(view.getRoot(), "accessible-ui"));
        var option = com.spaceconquest.engine.governance.EmpirePolicyCatalog.find("state_industry_operation")
                .options().stream().filter(item -> item.id().equals("profitability_first")).findFirst().orElseThrow();
        assertEquals("State industry operation", selector.getAccessibleText());
        selector.setValue(option);
        javafx.event.Event.fireEvent(selector, new javafx.event.ActionEvent());
        assertEquals(com.spaceconquest.frontend.LocalizationCatalog.text(option.descriptionFieldId()),
                selector.getAccessibleHelp());
        assertEquals(1, controller.getCommandQueue().size());
        GameState changed = controller.getCommandQueue().drainAndExecute(state);
        assertEquals("profitability_first", com.spaceconquest.engine.governance.EmpirePolicyCatalog.selectedOption(
                changed, "terran_confederation", "state_industry_operation"));
    }

    @Test
    public void testOrbitalStationsAndElevatorsFilteringForPlayerEmpire() {
        StationModule labMod = new StationModule("mod_1", "Physics Lab", StationModule.TYPE_THEORETICAL_PHYSICS_LAB, 6, 12000.0, 50.0, 0.0, Map.of(), "scientist", 5, true);
        StationModule shipyardMod = new StationModule("mod_2", "Capital Slipway", StationModule.TYPE_CAPITAL_SLIPWAY, 12, 28000.0, 30.0, 0.0, Map.of(), "technician", 5, true);

        OrbitalStation terranStation = new OrbitalStation(
                "station_terran", "Terran Starbase Alpha", "sol", "earth",
                "terran_confederation", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 50,
                List.of(labMod, shipyardMod), Map.of(),
                350.0, 80.0, 50000.0, 50000.0, 20000.0, 20000.0,
                "titanium_alloy", 15.0, true
        );

        OrbitalStation vulkanStation = new OrbitalStation(
                "station_vulkan", "Vulkan Orbital Forge", "vulcan-system", "vulcan",
                "vulkan_forge", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 60,
                List.of(shipyardMod), Map.of(),
                500.0, 120.0, 70000.0, 70000.0, 30000.0, 30000.0,
                "nanotube_composite", 20.0, true
        );

        SpaceElevator terranElevator = new SpaceElevator(
                "elev_earth", "earth", "terran_confederation",
                100000.0, 0.90, 100.0, true
        );

        SpaceElevator vulkanElevator = new SpaceElevator(
                "elev_vulcan", "vulcan", "vulkan_forge",
                150000.0, 0.95, 100.0, true
        );

        ConstructionDeploymentProject terranProj = new ConstructionDeploymentProject(
                "proj_1", "ship_1", "sol", "luna",
                "ORBITAL_STATION", 2.0, 5.0, Map.of(), false
        );

        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.setPlayerEmpireId("terran_confederation");
        view.updateData(
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(terranStation, vulkanStation),
                List.of(terranElevator, vulkanElevator),
                List.of(terranProj),
                List.of()
        );

        // When player is terran_confederation: only Terran stations & elevators returned
        List<OrbitalStation> terranStations = view.getOrbitalStationsForPlayerEmpire();
        assertEquals(1, terranStations.size());
        assertEquals("station_terran", terranStations.getFirst().id());

        List<SpaceElevator> terranElevators = view.getSpaceElevatorsForPlayerEmpire();
        assertEquals(1, terranElevators.size());
        assertEquals("elev_earth", terranElevators.getFirst().id());

        // Switch player empire to vulkan_forge
        view.setPlayerEmpireId("vulkan_forge");
        List<OrbitalStation> vulkanStations = view.getOrbitalStationsForPlayerEmpire();
        assertEquals(1, vulkanStations.size());
        assertEquals("station_vulkan", vulkanStations.getFirst().id());

        List<SpaceElevator> vulkanElevators = view.getSpaceElevatorsForPlayerEmpire();
        assertEquals(1, vulkanElevators.size());
        assertEquals("elev_vulcan", vulkanElevators.getFirst().id());
    }

    @Test
    public void testCorporationRegistryFilteringForPlayerEmpire() {
        Corporation terranCorp = new Corporation(
                "corp_terran_mining", "Asteroid Mining Syndicate", "terran_confederation", "earth",
                "EXTRACTION", 25000.0, List.of("fac_1"), List.of("ship_1"), List.of("vein_1")
        );
        Corporation siliconCorp = new Corporation(
                "corp_silicon_logic", "Silicon Logic Foundry", "silicon_hegemony", "silicon_prime",
                "COMPUTING", 50000.0, List.of("fac_core"), List.of("freighter_1"), List.of()
        );

        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.setPlayerEmpireId("terran_confederation");
        view.updateData(
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(),
                List.of(terranCorp, siliconCorp)
        );

        // Terran player sees only Terran corporations
        List<Corporation> terranCorps = view.getCorporationsForPlayerEmpire();
        assertEquals(1, terranCorps.size());
        assertEquals("corp_terran_mining", terranCorps.getFirst().id());
        assertEquals("Asteroid Mining Syndicate", terranCorps.getFirst().name());
        assertEquals(25000.0, terranCorps.getFirst().liquidCapitalReserves());

        // Switch to silicon hegemony
        view.setPlayerEmpireId("silicon_hegemony");
        List<Corporation> siliconCorps = view.getCorporationsForPlayerEmpire();
        assertEquals(1, siliconCorps.size());
        assertEquals("corp_silicon_logic", siliconCorps.getFirst().id());

        // Switch to an empire with no corporations
        view.setPlayerEmpireId("vulkan_forge");
        List<Corporation> vulkanCorps = view.getCorporationsForPlayerEmpire();
        assertTrue(vulkanCorps.isEmpty());
    }

    @Test
    public void corporationRegistryStagesParentLicenseGrantAndRevocation() {
        Empire parent = new Empire("parent", "Parent", "human", "Individualist", 1_000_000,
                0, List.of("home"), List.of(), Map.of(), List.of(), List.of());
        Corporation subsidiary = new Corporation("subsidiary", "Shipbuilder", parent.id(), "home",
                "INDUSTRY", 10_000, List.of(), List.of(), List.of());
        GameState state = GameState.builder().empires(List.of(parent)).corporations(List.of(subsidiary)).build();
        HumanController controller = new HumanController();
        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.setPlayerEmpireId(parent.id());
        view.setHumanController(controller);
        view.updateData(state);
        javafx.scene.layout.VBox content = corporationsContent(view);
        Button grant = buttonNamed(content, "ui.corporations.military_shipbuilding_license.grant");
        grant.fire();
        assertEquals(1, controller.getCommandQueue().size());
        assertEquals(parent.id(), controller.getCommandQueue().drainAndExecute(state)
                .corporateMilitaryShipbuildingLicenses().get(subsidiary.id()));

        state = state.toBuilder().corporateMilitaryShipbuildingLicenses(Map.of(subsidiary.id(), parent.id())).build();
        view.updateData(state);
        content = corporationsContent(view);
        Button revoke = buttonNamed(content, "ui.corporations.military_shipbuilding_license.revoke");
        revoke.fire();
        assertEquals(1, controller.getCommandQueue().size());
        assertFalse(controller.getCommandQueue().drainAndExecute(state).corporateMilitaryShipbuildingLicenses()
                .containsKey(subsidiary.id()));
    }

    private javafx.scene.layout.VBox corporationsContent(EmpireView view) {
        javafx.scene.layout.VBox container = new CorporationsTab(view).buildCorporationsTabContent();
        ScrollPane scrollPane = (ScrollPane) container.getChildren().getFirst();
        return (javafx.scene.layout.VBox) scrollPane.getContent();
    }

    private Button buttonNamed(javafx.scene.Parent root, String labelKey) {
        String label = LocalizationCatalog.text(labelKey);
        var pending = new java.util.ArrayDeque<javafx.scene.Node>();
        pending.add(root);
        while (!pending.isEmpty()) {
            javafx.scene.Node node = pending.removeFirst();
            if (node instanceof Button button && label.equals(button.getText())) return button;
            if (node instanceof javafx.scene.Parent parent) pending.addAll(parent.getChildrenUnmodifiable());
        }
        throw new AssertionError("Could not find button: " + label);
    }

    @Test
    public void testEmpireViewWithGameState() {
        SpaceConquestEngine engine = SpaceConquestEngine.fromSolScenario();
        GameState gameState = engine.getGameState();

        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.setPlayerEmpireId("terran_confederation");
        assertDoesNotThrow(() -> view.updateData(gameState));

        assertFalse(view.getAllPlanetaryBodies().isEmpty());
        assertEquals(Tab.ECONOMY, view.getCurrentTab());

        view.selectTab(Tab.CABINET);
        assertEquals(Tab.CABINET, view.getCurrentTab());

        view.selectTab(Tab.STATIONS);
        assertEquals(Tab.STATIONS, view.getCurrentTab());

        view.selectTab(Tab.CORPORATIONS);
        assertEquals(Tab.CORPORATIONS, view.getCurrentTab());
        assertFalse(view.getCorporationsForPlayerEmpire().isEmpty(), "Default Terran corporations should be populated");
    }

    @Test
    public void testEmpireEconomyReportCalculationAndLedgers() {
        SpaceConquestEngine engine = SpaceConquestEngine.fromSolScenario();
        engine.stepTurn();
        GameState gameState = engine.getGameState();

        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.setPlayerEmpireId("terran_confederation");
        view.updateData(gameState);

        EmpireEconomyReport report = view.calculateEmpireEconomyReport();
        assertNotNull(report);

        // Verify sovereign metrics
        assertTrue(report.treasuryCredits() > 0.0);
        assertTrue(report.totalPopulation() > 0L);
        assertTrue(report.colonizedWorldCount() >= 1);
        assertTrue(report.controlledSystemCount() >= 1);
        assertEquals(0.15, report.corporateTaxRate(), 0.001);

        // The central report reflects only recorded treasury movements.
        var imperialSheet = gameState.imperialBalanceSheets().stream()
                .filter(sheet -> "terran_confederation".equals(sheet.empireId())).findFirst().orElseThrow();
        assertEquals(imperialSheet.incomeCredits(), report.totalIncome(), 0.001);
        assertEquals(imperialSheet.expenditureCredits(), report.totalCosts(), 0.001);
        assertEquals(imperialSheet.outstandingDebtCredits(), report.outstandingDebtCredits(), 0.001);
        assertEquals(report.totalIncome() - report.totalCosts(), report.netBudgetBalance(), 0.001);

        // Verify colony entries (Earth should be present with population and tax collected)
        assertFalse(report.colonyEntries().isEmpty());
        ColonyEconomyEntry earthEntry = report.colonyEntries().stream()
                .filter(c -> c.bodyId().equalsIgnoreCase("earth"))
                .findFirst()
                .orElse(null);
        assertNotNull(earthEntry);
        assertEquals("Earth", earthEntry.bodyName());
        assertEquals("Sol", earthEntry.systemName());
        assertFalse(earthEntry.isMoon());
        assertTrue(earthEntry.population() > 0);
        assertTrue(earthEntry.grossOutputCredits() > 0);
        assertTrue(earthEntry.taxCollectedCredits() > 0);
        assertTrue(earthEntry.localGovernanceCostCredits() > 0);
        PlanetaryBalanceSheet earthSheet = gameState.planetaryBalanceSheets().stream()
                .filter(sheet -> "earth".equalsIgnoreCase(sheet.planetId())).findFirst().orElseThrow();
        assertEquals(earthSheet.incomeTaxRevenue(), earthEntry.taxCollectedCredits(), 0.001);
        assertEquals(earthSheet.totalExpenditureCredits(), earthEntry.localGovernanceCostCredits(), 0.001);
        assertEquals(earthSheet.netBalanceCredits(), earthEntry.netContributionCredits(), 0.001);

        var systemReport = view.calculateSystemEconomyReport("sol");
        var card = com.spaceconquest.frontend.empire.EconomyCards.createSystemCelestialBodiesLedgerCard(systemReport, view);
        var labels = card.lookupAll(".label").stream().map(node -> ((javafx.scene.control.Label) node).getText()).toList();
        assertTrue(labels.contains(String.format("%,.0f", earthSheet.incomeTaxRevenue())));
        assertTrue(labels.contains("Not recorded"));
        assertTrue(allText(card).contains("(Moon)"));
        var bodyList = (javafx.scene.layout.VBox) card.getChildren().get(1);
        var ledger = bodyList.getChildren().stream().filter(javafx.scene.layout.GridPane.class::isInstance)
                .map(javafx.scene.layout.GridPane.class::cast).findFirst().orElseThrow();
        assertEquals(4, ledger.getColumnConstraints().size());
        assertEquals(100.0, ledger.getColumnConstraints().stream()
                .mapToDouble(javafx.scene.layout.ColumnConstraints::getPercentWidth).sum(), 0.001);
        assertTrue(ledger.getColumnConstraints().stream()
                .allMatch(column -> column.getHgrow() == javafx.scene.layout.Priority.ALWAYS));
        var missingFinancialCells = ledger.getChildren().stream()
                .filter(javafx.scene.control.Label.class::isInstance)
                .map(javafx.scene.control.Label.class::cast)
                .filter(label -> "Not recorded".equals(label.getText())).toList();
        assertFalse(missingFinancialCells.isEmpty());
        assertTrue(missingFinancialCells.stream().allMatch(label -> label.getTooltip() != null
                && label.getTooltip().getText().contains("No saved municipal balance sheet")));
        assertTrue(allText(card).contains("Recorded public materials (1 saved body balance sheet)"));
        var earthLink = card.lookupAll(".button").stream().map(javafx.scene.control.Button.class::cast)
                .filter(button -> "Earth".equals(button.getText())).findFirst().orElseThrow();
        earthLink.fire();
        assertEquals(Tab.PLANETS, view.getCurrentTab());
        assertEquals("earth", view.getSelectedBody().id());
        PlanetaryBodyEntry uncolonized = view.getAllPlanetaryBodies().stream()
                .filter(body -> "sol".equals(body.systemId()) && !body.isColonized()).findFirst().orElseThrow();
        view.setCurrentFilter(FilterCategory.COLONIZED);
        var uncolonizedLink = card.lookupAll(".button").stream().map(javafx.scene.control.Button.class::cast)
                .filter(button -> uncolonized.name().equals(button.getText())).findFirst().orElseThrow();
        uncolonizedLink.fire();
        assertEquals(FilterCategory.ALL_BODIES, view.getCurrentFilter());
        assertEquals(uncolonized.id(), view.getSelectedBody().id());

        // Verify corporate entries
        assertFalse(report.corporateEntries().isEmpty());
        for (CorporateEconomyEntry corp : report.corporateEntries()) {
            assertNotNull(corp.corporationName());
            assertNotNull(corp.marketOrientation());
            assertTrue(corp.liquidCapital() >= 0);
        }
        var colonyCard = com.spaceconquest.frontend.empire.EconomyCards.createColonyLedgerCard(report);
        var colonyRows = (VBox) colonyCard.getChildren().get(1);
        assertTrue(colonyRows.getChildren().stream().allMatch(javafx.scene.layout.FlowPane.class::isInstance));
        var corporateCard = com.spaceconquest.frontend.empire.EconomyCards.createCorporateEconomyCard(report);
        var corporateRows = (VBox) corporateCard.getChildren().get(1);
        assertTrue(corporateRows.getChildren().stream().allMatch(javafx.scene.layout.FlowPane.class::isInstance));

        GameState withoutImperialLedger = gameState.withImperialBalanceSheets(List.of());
        view.updateData(withoutImperialLedger);
        var treasuryCard = com.spaceconquest.frontend.empire.EconomyCards.createEmpireTreasuryCard(
                view.getPlayerEmpire(), view.calculateEmpireEconomyReport());
        var treasuryLabels = treasuryCard.lookupAll(".label").stream()
                .map(node -> ((javafx.scene.control.Label) node).getText()).toList();
        assertTrue(treasuryLabels.stream().anyMatch(text -> text.startsWith("Liquid treasury:")));
        assertTrue(treasuryLabels.contains("No imperial balance sheet has been recorded."));
        assertFalse(treasuryLabels.stream().anyMatch(text -> text.startsWith("Net treasury flow:")));
        assertFalse(treasuryLabels.stream().anyMatch(text -> text.startsWith("Imperial debt:")));
        var overviewCard = com.spaceconquest.frontend.empire.EconomyCards.createEconomyOverviewCard(
                view.calculateEmpireEconomyReport(), view.getPlayerEmpire());
        var overviewLabels = overviewCard.lookupAll(".label").stream()
                .map(node -> ((javafx.scene.control.Label) node).getText()).toList();
        assertTrue(overviewLabels.contains("No imperial balance sheet has been recorded."));
        assertFalse(overviewLabels.stream().anyMatch(text -> text.startsWith("Treasury receipts:")));
        assertFalse(overviewLabels.stream().anyMatch(text -> text.startsWith("Treasury expenditures:")));

        view.updateData(gameState.withImperialBalanceSheets(List.of()).withPlanetaryBalanceSheets(List.of()));
        EmpireEconomyReport noLedgerReport = view.calculateEmpireEconomyReport();
        assertTrue(allText(com.spaceconquest.frontend.empire.EconomyCards.createIncomesAndRevenuesCard(noLedgerReport))
                .contains("No imperial balance sheet has been recorded."));
        assertTrue(allText(com.spaceconquest.frontend.empire.EconomyCards.createExpensesAndCostsCard(noLedgerReport))
                .contains("No imperial balance sheet has been recorded."));
        SystemEconomyReport noSystemLedger = view.calculateSystemEconomyReport("sol");
        assertFalse(allText(com.spaceconquest.frontend.empire.EconomyCards.createSystemEconomyOverviewCard(noSystemLedger))
                .contains("Gross Economic Output:"));
        assertFalse(allText(com.spaceconquest.frontend.empire.EconomyCards.createSystemRevenuesCard(noSystemLedger))
                .contains("+0 ₵"));
        assertFalse(allText(com.spaceconquest.frontend.empire.EconomyCards.createSystemExpensesCard(noSystemLedger))
                .contains("-0 ₵"));

        view.updateData(gameState.withPlanetaryBalanceSheets(List.of(earthSheet)));
        var partialSystemReport = view.calculateSystemEconomyReport("sol");
        var partialSystemCard = com.spaceconquest.frontend.empire.EconomyCards
                .createSystemEconomyOverviewCard(partialSystemReport);
        assertTrue(allText(partialSystemCard).contains(
                "Financial totals aggregate 1 saved municipal body balance sheets."));
    }

    @Test
    public void testHumanControllerCommandStaging() {
        HumanController controller = new HumanController();
        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.setHumanController(controller);
        view.setPlayerEmpireId("terran_confederation");

        Planet mars = new Planet("mars", "Mars", "", 6.4e23, 0.38, 1.5, 0, 6779, "TERRESTRIAL", "CO2", false, 0, List.of("iron"), List.of(), List.of());
        SolarSystem sol = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1000, "#fff", List.of(mars), List.of());
        view.updateData(List.of(sol), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        // Stage commands directly to controller as done in UI buttons
        controller.stageCommand(new StartProspectingMissionCommand("mars", "terran_confederation"));
        controller.stageCommand(new BuildFacilityCommand("mars", "solar_power_array", "terran_confederation", "PUBLIC_STATE", 50, "technician"));
        controller.stageCommand(new PlaceFacilityOnTileCommand("mars", 0, "solar_power_array", "terran_confederation", "PUBLIC_STATE", 50, "technician"));
        controller.stageCommand(new ColonizePlanetCommand("terran_confederation", "sol", "mars", "fleet_1"));
        controller.stageCommand(new StartTerraformingProjectCommand("terran_confederation", "mars", "cyanobacteria_seeding", 1.0, 288.0, Map.of()));

        assertEquals(5, controller.getCommandQueue().size());
    }

    @Test
    public void testGasGiantStatusAndDynamicGridInEmpireView() {
        Planet jupiter = new Planet("jupiter", "Jupiter", "Gas Giant", 1.89e27, 24.79, 5.2, 0, 139820, "GAS_GIANT", "Hydrogen-Helium", false, 0.0, List.of("hydrogen"), List.of(), List.of());
        Planet earth = new Planet("earth", "Earth", "Terrestrial", 5.97e24, 1.0, 1.0, 0, 12742, "TERRESTRIAL", "Oxygen-Nitrogen", true, 0.71, List.of("iron"), List.of(), List.of());
        Moon deimos = new Moon("deimos", "Deimos", "Tiny moon", 1.48e15, 0.003, 23463, 12.4, "None", false, 0.0, List.of(), List.of());

        SolarSystem sol = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1000, "#fff", List.of(jupiter, earth), List.of());

        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.updateData(List.of(sol), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());

        PlanetaryBodyEntry jupiterEntry = PlanetaryBodyEntry.fromPlanet(jupiter, sol, List.of());
        PlanetaryBodyEntry earthEntry = PlanetaryBodyEntry.fromPlanet(earth, sol, List.of());
        PlanetaryBodyEntry deimosEntry = PlanetaryBodyEntry.fromMoon(deimos, earth, sol, List.of());

        view.setSelectedBody(jupiterEntry);
        assertEquals("jupiter", view.getSelectedBody().id());
        assertTrue(view.getSelectedBody().getBodyType().toUpperCase().contains("GAS"));

        com.spaceconquest.engine.biome.BiomeAdjacencyProcessor proc = new com.spaceconquest.engine.biome.BiomeAdjacencyProcessor();
        assertEquals(0, proc.generateDefaultGrid(jupiter, List.of()).totalTiles());

        com.spaceconquest.engine.biome.PlanetBiomeGrid earthGrid = proc.generateDefaultGrid(earth, List.of());
        assertEquals(40, earthGrid.totalTiles());
        assertEquals(5, earthGrid.rows());
        assertEquals(List.of(2, 10, 16, 10, 2), earthGrid.rowColumnCounts());
        assertEquals(2, earthGrid.columnsInRow(0));
        assertEquals(16, earthGrid.columnsInRow(2));
        assertEquals(2, earthGrid.columnsInRow(4));

        long polarCount = earthGrid.tiles().stream().filter(t -> com.spaceconquest.engine.biome.SurfaceTile.BIOME_POLAR_ICE.equals(t.biomeType())).count();
        long desertCount = earthGrid.tiles().stream().filter(t -> com.spaceconquest.engine.biome.SurfaceTile.BIOME_EQUATORIAL_DESERT.equals(t.biomeType())).count();
        long oceanCount = earthGrid.tiles().stream().filter(com.spaceconquest.engine.biome.SurfaceTile::isWaterCovered).count();
        assertEquals(2, polarCount, "5% polar ice");
        assertEquals(2, desertCount, "5% desert");
        assertEquals(28, oceanCount, "70% water");

        assertEquals(6, proc.generateDefaultGrid(new Planet(deimos.id(), deimos.name(), "", 1e15, deimos.gravity(), 1, 0, deimos.diameter(), "MOON", "None", false, 0, List.of(), List.of(), List.of()), List.of()).totalTiles());
    }

    @Test
    public void testNewGalaxyCreationUpdatesEmpireViewData() throws Exception {
        com.spaceconquest.engine.GalaxyGenerator generator = new com.spaceconquest.engine.GalaxyGenerator();
        GameState newGalaxyState = generator.generateGameState(6, com.spaceconquest.engine.GameStartScenario.PRE_SPACE_FLIGHT);

        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.setPlayerEmpireId("terran_confederation");

        // Initially update with default scenario
        SpaceConquestEngine engine = SpaceConquestEngine.fromSolScenario();
        view.updateData(engine.getGameState());

        boolean containsDefaultSol = view.getAllPlanetaryBodies().stream().anyMatch(b -> b.id().equals("earth"));
        assertTrue(containsDefaultSol, "Default scenario should include Earth");

        // Now simulate new galaxy generation and state application
        view.updateData(newGalaxyState);

        List<PlanetaryBodyEntry> updatedBodies = view.getAllPlanetaryBodies();
        assertFalse(updatedBodies.isEmpty(), "New galaxy should have planetary bodies");

        // The new galaxy's system IDs and planet IDs are from the generator (not static Sol/Earth)
        List<String> generatedSystemIds = newGalaxyState.solarSystems().stream().map(SolarSystem::id).toList();
        for (PlanetaryBodyEntry body : updatedBodies) {
            assertTrue(generatedSystemIds.contains(body.systemId()), "All bodies in EmpireView must belong to the new galaxy systems");
        }

        // Verify colonized filter returns the new starting colony
        List<PlanetaryBodyEntry> colonizedBodies = view.getFilteredAndSortedPlanetaryBodies();
        assertFalse(colonizedBodies.isEmpty(), "New galaxy should have at least 1 colonized starting body");
        assertTrue(colonizedBodies.getFirst().isColonized(), "Colonized filter must only return colonized worlds");

        // Verify all bodies filter returns all generated planets and moons
        view.setCurrentFilter(FilterCategory.ALL_BODIES);
        List<PlanetaryBodyEntry> allBodies = view.getFilteredAndSortedPlanetaryBodies();
        assertEquals(updatedBodies.size(), allBodies.size(), "ALL_BODIES filter should list all planets and moons from the new galaxy");
    }

    @Test
    public void testMegastructuresTabAndFilteringForPlayerEmpire() {
        com.spaceconquest.engine.megastructure.Megastructure terranDyson = new com.spaceconquest.engine.megastructure.Megastructure(
                "mega_dyson_sol", "Sol Dyson Swarm", com.spaceconquest.engine.megastructure.Megastructure.TYPE_DYSON_SWARM,
                "sol", "sol_star", "terran_confederation",
                2, 2, 10.0, 10.0, true, 50000000.0, Map.of(), 0
        );

        com.spaceconquest.engine.megastructure.Megastructure terranGateway = new com.spaceconquest.engine.megastructure.Megastructure(
                "mega_gate_sol", "Sol Hyperlane Gateway", com.spaceconquest.engine.megastructure.Megastructure.TYPE_HYPERLANE_GATEWAY,
                "sol", "deep_space", "terran_confederation",
                0, 1, 5.0, 15.0, false, 0.0, Map.of(), 0
        );

        com.spaceconquest.engine.megastructure.Megastructure vulkanRing = new com.spaceconquest.engine.megastructure.Megastructure(
                "mega_ring_vulcan", "40 Eridani Ringworld", com.spaceconquest.engine.megastructure.Megastructure.TYPE_RINGWORLD,
                "40_eridani", "star_eridani", "vulkan_forge",
                3, 3, 20.0, 20.0, true, 10000000.0, Map.of(), 50000000
        );

        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.setPlayerEmpireId("terran_confederation");
        view.updateData(
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(),
                List.of(terranDyson, terranGateway, vulkanRing)
        );

        // When player is terran_confederation: only Terran megastructures returned
        List<com.spaceconquest.engine.megastructure.Megastructure> terranMegas = view.getMegastructuresForPlayerEmpire();
        assertEquals(2, terranMegas.size());
        assertTrue(terranMegas.stream().anyMatch(m -> m.id().equals("mega_dyson_sol")));
        assertTrue(terranMegas.stream().anyMatch(m -> m.id().equals("mega_gate_sol")));
        assertFalse(terranMegas.stream().anyMatch(m -> m.id().equals("mega_ring_vulcan")));

        // Switch player empire to vulkan_forge
        view.setPlayerEmpireId("vulkan_forge");
        List<com.spaceconquest.engine.megastructure.Megastructure> vulkanMegas = view.getMegastructuresForPlayerEmpire();
        assertEquals(1, vulkanMegas.size());
        assertEquals("mega_ring_vulcan", vulkanMegas.getFirst().id());
    }

    @Test
    public void testMegastructureTechnologyGatingAtGameStart() {
        SpaceConquestEngine engine = SpaceConquestEngine.fromSolScenario();
        GameState gameState = engine.getGameState();

        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.setPlayerEmpireId("terran_confederation");
        view.updateData(gameState);

        // At game start, stellar_megastructures should NOT be unlocked
        assertFalse(view.isTechnologyUnlocked("stellar_megastructures"),
                "Stellar megastructures requires high-tier research not unlocked at game start");

        // When research is unlocked, verification passes
        Empire empireWithTech = new Empire(
                "terran_confederation", "Terran Confederation", "human", "DEMOCRACY",
                100000.0, 0.15, List.of("sol"),
                List.of(), Map.of(),
                List.of("electricity", "industrial_production", "rocketry", "stellar_megastructures"),
                List.of()
        );
        view.updateData(
                gameState.solarSystems(), List.of(empireWithTech), gameState.systemGovernors(),
                gameState.researchProjects(), gameState.geologicalDeposits(), gameState.powerGrids(),
                gameState.industrialFacilities(), gameState.expansionProjects(), gameState.terraformingProjects(),
                gameState.orbitalStations(), gameState.spaceElevators(), gameState.constructionProjects(),
                gameState.corporations(), gameState.megastructures()
        );

        assertTrue(view.isTechnologyUnlocked("stellar_megastructures"),
                "Stellar megastructures is unlocked after research");
    }

    @Test
    public void testTutorialOnboardingKeepsCampaignTutorialWithoutTacticalArenaTab() {
        TutorialOnboardingView tutorialView = PostConstructionInitializer.initialize(new TutorialOnboardingView(null), TutorialOnboardingView::initializeAfterConstruction);

        assertNotNull(tutorialView.getRoot());
        assertEquals(TutorialOnboardingView.Tab.TUTORIAL, tutorialView.getCurrentTab());
        assertEquals(1, TutorialOnboardingView.Tab.values().length);
        assertEquals(TutorialOnboardingView.Tab.TUTORIAL, tutorialView.getCurrentTab());
    }

    @Test
    public void testPlanetSidebarRowsUseTextHeightAndFullWidth() throws Exception {
        GameState state = SpaceConquestEngine.fromSolScenario().getGameState();
        java.util.concurrent.CompletableFuture<double[]> measurements = new java.util.concurrent.CompletableFuture<>();
        javafx.application.Platform.runLater(() -> {
            try {
                EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
                view.updateData(state);
                view.selectTab(Tab.PLANETS);
                view.show();
                javafx.scene.layout.VBox root = view.getRoot();
                new javafx.scene.Scene(root, 960, 720);
                root.resize(960, 720);
                root.applyCss();
                root.layout();
                javafx.scene.layout.VBox tabContent = (javafx.scene.layout.VBox) root.getChildren().get(2);
                javafx.scene.layout.HBox planets = (javafx.scene.layout.HBox) tabContent.getChildren().getFirst();
                javafx.scene.layout.VBox sidebar = (javafx.scene.layout.VBox) planets.getChildren().getFirst();
                javafx.scene.control.ListView<?> list = (javafx.scene.control.ListView<?>) sidebar.getChildren().get(2);
                javafx.scene.control.ListCell<?> firstCell = list.lookupAll(".list-cell").stream()
                        .filter(javafx.scene.control.ListCell.class::isInstance)
                        .map(javafx.scene.control.ListCell.class::cast).filter(cell -> !cell.isEmpty())
                        .findFirst().orElseThrow();
                javafx.scene.control.Button first = (javafx.scene.control.Button) firstCell.getGraphic();
                measurements.complete(new double[]{first.getHeight(), first.getWidth(), list.getWidth()});
            } catch (Throwable error) {
                measurements.completeExceptionally(error);
            }
        });
        double[] sizes = measurements.get(10, java.util.concurrent.TimeUnit.SECONDS);
        assertTrue(sizes[0] <= 70, "A three-line planet entry should remain compact");
        assertEquals(sizes[2] - 16, sizes[1], 1.0, "Planet entries should fill the cell between its horizontal insets");
    }

    @Test
    public void testPlanetIndustryListingUsesOnlySelectedBodyAndReportsRealizedFinances() {
        IndustrialFacility goods = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("fac_goods", "earth", "consumer_goods_mfg",
                "terran_confederation", IndustrialFacility.PUBLIC_STATE, 2, 120, "industrial_worker", false, 0.0));
        IndustrialFacility smelter = new IndustrialFacility("fac_smelter", "earth", "smelter",
                "terran_confederation", IndustrialFacility.PUBLIC_STATE, 1, 50, "smelter_operator", true, 0.5);
        IndustrialFacility otherBody = new IndustrialFacility("fac_mars", "mars", "mining_outpost",
                "terran_confederation", IndustrialFacility.PUBLIC_STATE, 1, 25, "miner", false, 0.0);
        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.updateData(GameState.builder().industrialFacilities(List.of(goods, smelter, otherBody))
                .industryAccounts(List.of(new com.spaceconquest.engine.industry.IndustryAccount(
                        "fac_goods", Map.of("consumer_goods", 25.0), Map.of("consumer_goods", 100.0),
                        Map.of("consumer_goods", 75.0), 40.0, 30.0, 150.0, 0.0, 0.0, 5.0))).build());

        PlanetaryBodyEntry earth = new PlanetaryBodyEntry("earth", "Earth", "sol", "Sol", false,
                null, null, null, 0, false, false, 0, 0, 0, null);
        var earthSection = view.createIndustrySection(earth);
        String earthDetails = allText(earthSection);
        assertTrue(earthDetails.contains("Industries and facilities (2)"));
        assertTrue(earthDetails.contains(TechnologyDisplayNames.application("consumer_goods_mfg")));
        assertFalse(earthDetails.contains("fac_goods"));
        @SuppressWarnings("unchecked") var localList = (javafx.scene.control.ListView<IndustrialFacility>) findIndustryNode(earthSection, "planet-factory-list");
        assertEquals(List.of("fac_goods", "fac_smelter"), localList.getItems().stream().map(IndustrialFacility::id).toList());
        assertFalse(earthDetails.contains("fac_mars"));
        double expectedThroughput = goods.getEffectiveThroughputMultiplier()
                * com.spaceconquest.engine.industry.FactorySizing.multiplier(2);
        assertTrue(earthDetails.contains(LocalizationCatalog.format("ui.planet.industry.card.effective_throughput",
                LocalizationCatalog.format("ui.planet.industry.card.generation_size", 1, 2),
                String.format(java.util.Locale.ROOT, "%.2f", expectedThroughput), "")));
        assertTrue(earthDetails.contains(goods.allocatedWorkers() + " assigned Industrial worker"));
        assertTrue(earthDetails.contains(com.spaceconquest.frontend.MaterialDisplayNames.name("consumer_goods")));
        assertTrue(earthDetails.contains("Sales: 150.00 credits"));
        assertTrue(earthDetails.contains("Electricity: 5.00 credits"));
        assertTrue(earthDetails.contains("Pretax profit or loss: 75.00 credits"));
        localList.getSelectionModel().select(smelter);
        assertTrue(allText(earthSection).contains("Operating balance: Unavailable before the first simulation day"));

        PlanetaryBodyEntry mars = new PlanetaryBodyEntry("mars", "Mars", "sol", "Sol", false,
                null, null, null, 0, false, false, 0, 0, 0, null);
        String marsDetails = allText(view.createIndustrySection(mars));
        assertTrue(marsDetails.contains("Industries and facilities (1)"));
        assertTrue(marsDetails.contains(TechnologyDisplayNames.application("mining_outpost")),
                "Facilities should be shown even when the body has no population yet");
        assertFalse(marsDetails.contains("fac_mars"));
        assertFalse(marsDetails.contains("fac_goods"));
    }

    private static String allText(javafx.scene.Node node) {
        String ownText = node instanceof javafx.scene.control.Labeled label ? label.getText()
                : node instanceof javafx.scene.text.Text text ? text.getText() : "";
        for (var child : industryChildren(node)) ownText += " " + allText(child);
        return ownText;
    }
    private static java.util.List<javafx.scene.Node> industryChildren(javafx.scene.Node node) {
        if (node instanceof javafx.scene.control.TabPane tabs) return tabs.getTabs().stream().map(javafx.scene.control.Tab::getContent).filter(java.util.Objects::nonNull).toList();
        if (node instanceof javafx.scene.control.SplitPane split) return split.getItems();
        if (node instanceof javafx.scene.control.ScrollPane scroll) return scroll.getContent() == null ? List.of() : List.of(scroll.getContent());
        return node instanceof javafx.scene.Parent parent ? parent.getChildrenUnmodifiable() : List.of();
    }
    private static javafx.scene.Node findIndustryNode(javafx.scene.Node node, String id) {
        if (id.equals(node.getId())) return node;
        for (var child : industryChildren(node)) { var found = findIndustryNode(child, id); if (found != null) return found; }
        return null;
    }
    @SuppressWarnings("rawtypes")
    private static javafx.scene.control.ComboBox findComboBox(javafx.scene.Node node) {
        if (node instanceof javafx.scene.control.ComboBox combo) return combo;
        for (var child : industryChildren(node)) {
            var found = findComboBox(child);
            if (found != null) return found;
        }
        return null;
    }

    private static javafx.scene.Node findNodeWithStyleClass(javafx.scene.Node node, String styleClass) {
        if (node.getStyleClass().contains(styleClass)) return node;
        for (var child : industryChildren(node)) {
            var found = findNodeWithStyleClass(child, styleClass);
            if (found != null) return found;
        }
        return null;
    }

    @Test
    public void testEmpireEconomyIsRenderedOnFirstOpen() {
        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.updateData(SpaceConquestEngine.fromSolScenario().getGameState());

        view.show();

        assertTrue(view.getRoot().isVisible());
        assertEquals(Tab.ECONOMY, view.getCurrentTab());
        assertEquals(EconomySubView.IMPERIAL, view.getEconomySubView());

        VBox tabContent = (VBox) view.getRoot().getChildren().get(2);
        assertEquals(1, tabContent.getChildren().size());
        VBox economyContent = (VBox) tabContent.getChildren().getFirst();
        HBox subNavigation = (HBox) economyContent.getChildren().getFirst();
        Button empireFinancesButton = (Button) subNavigation.getChildren().getFirst();
        assertEquals(EconomySubView.IMPERIAL.getDisplayName(), empireFinancesButton.getText());
        assertTrue(empireFinancesButton.getStyle().contains("#27ae60"));

        ScrollPane treasury = (ScrollPane) ((VBox) economyContent.getChildren().get(1)).getChildren().getFirst();
        assertTrue(((VBox) treasury.getContent()).getChildren().getFirst() instanceof VBox);
    }

    @Test
    public void testEconomySubViewSwitchingAndSystemSelection() {
        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.setPlayerEmpireId("terran_confederation");

        assertEquals(EconomySubView.IMPERIAL, view.getEconomySubView());

        view.setEconomySubView(EconomySubView.SYSTEM);
        assertEquals(EconomySubView.SYSTEM, view.getEconomySubView());

        view.setSelectedEconomySystemId("sol");
        assertEquals("sol", view.getSelectedEconomySystemId());

        view.setEconomySubView(EconomySubView.IMPERIAL);
        assertEquals(EconomySubView.IMPERIAL, view.getEconomySubView());
    }

    @Test
    public void testSystemEconomyReportCalculation() {
        SpaceConquestEngine engine = SpaceConquestEngine.fromSolScenario();
        engine.stepTurn();
        GameState initial = engine.getGameState();
        GameState state = initial.withPlanetaryBalanceSheets(initial.planetaryBalanceSheets().stream()
                .map(sheet -> "sol".equals(sheet.systemId()) ? sheet.withOutstandingDebt(1234.0) : sheet)
                .toList());

        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.setPlayerEmpireId("terran_confederation");
        view.updateData(state);

        SystemEconomyReport report = view.calculateSystemEconomyReport("sol");
        assertNotNull(report);
        assertEquals("sol", report.systemId());
        assertEquals("Sol", report.systemName());
        assertTrue(report.systemPopulation() > 0, "Sol system should have populated colonies");
        assertTrue(report.colonizedBodiesCount() >= 1, "Sol system should have at least 1 colonized world");
        assertTrue(report.grossSystemOutput() > 0, "Gross output should be calculated");
        assertTrue(report.colonialTaxes() > 0, "Colonial taxes should be collected");
        assertTrue(report.fromBalanceSheets());
        assertEquals(state.planetaryBalanceSheets().stream()
                .filter(sheet -> "sol".equals(sheet.systemId()))
                .mapToDouble(PlanetaryBalanceSheet::incomeTaxRevenue).sum(), report.colonialTaxes(), 0.001);
        assertEquals(state.planetaryBalanceSheets().stream()
                .filter(sheet -> "sol".equals(sheet.systemId()))
                .mapToDouble(PlanetaryBalanceSheet::totalExpenditureCredits).sum(), report.totalExpenditures(), 0.001);
        assertEquals(state.planetaryBalanceSheets().stream()
                .filter(sheet -> "sol".equals(sheet.systemId()))
                .mapToDouble(PlanetaryBalanceSheet::outstandingDebtCredits).sum(),
                report.outstandingDebtCredits(), 0.001);
        assertEquals(state.planetaryBalanceSheets().stream()
                .filter(sheet -> "sol".equals(sheet.systemId()))
                .mapToDouble(PlanetaryBalanceSheet::uncollectedLocalCredits).sum(),
                report.municipalReserveCredits(), 0.001);
        assertNotNull(report.economy());
        assertEquals(0.20, report.economy().educationAllocation(), 0.001);
        assertEquals(0.20, report.economy().planetaryMilitiasAllocation(), 0.001);
    }

    @Test
    public void testPlanetPagesShowHouseholdsAndIndustriesSeparately() {
        SpaceConquestEngine engine = SpaceConquestEngine.fromSolScenario();
        engine.stepTurn();
        GameState state = engine.getGameState().withHouseholdAccounts(engine.getGameState().householdAccounts().stream()
                .map(EmpireViewTest::withoutRecordedFoodFulfillment)
                .map(account -> account.withSkills(new com.spaceconquest.engine.economy.HouseholdSkills(.41, .73))).toList());
        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.updateData(state);
        view.show(Tab.PLANETS);

        HBox planetsLayout = (HBox) ((VBox) view.getRoot().getChildren().get(2)).getChildren().getFirst();
        VBox bodySidebar = (VBox) planetsLayout.getChildren().getFirst();
        javafx.scene.control.ListView<?> bodyList = (javafx.scene.control.ListView<?>) bodySidebar.getChildren().get(2);
        String selectedPopulation = String.format("%,d", view.getSelectedBody().totalPopulation());
        assertTrue(bodyList.getItems().stream().map(PlanetaryBodyEntry.class::cast).anyMatch(body -> body == view.getSelectedBody()
                && String.format("%,d", body.totalPopulation()).equals(selectedPopulation)));

        VBox overview = planetPageContent(view);
        assertFalse(allText(overview).contains("Industries and facilities"));
        HBox navigation = (HBox) overview.getChildren().get(1);
        ((Button) navigation.getChildren().get(1)).fire();
        VBox people = planetPageContent(view);
        assertTrue(allText(people).contains("Household economy and wellbeing"));
        assertTrue(allText(people).contains("Average attained education: 41.0%"));
        assertTrue(allText(people).contains("Local teaching capacity:"));
        assertTrue(allText(people).contains("coverage after qualifications"));
        assertTrue(allText(people).contains("Attained education and job proficiency: 41.00% / 73.00%"));
        assertTrue(allText(people).contains("Unemployed:"));
        assertTrue(allText(people).contains("Finer food met: Not recorded"));
        assertTrue(allText(people).contains("Exclusive food met: Not recorded"));
        assertTrue(allText(people).contains("Water and sanitation data: Not recorded for all household groups"));
        assertTrue(allText(people).contains("Ordinary goods ownership met: Not recorded"));
        assertTrue(allText(people).contains("Household durable data: Not recorded for all household groups"));
        assertFalse(allText(people).contains("Industries and facilities"));

        ((Button) ((HBox) people.getChildren().get(1)).getChildren().get(2)).fire();
        VBox industries = planetPageContent(view);
        assertTrue(allText(industries).contains("Industries and facilities"));
        assertFalse(allText(industries).contains("Household economy and wellbeing"));
    }

    @Test
    public void testPlanetDetailRowsUseResponsiveLabelWidths() {
        SpaceConquestEngine engine = SpaceConquestEngine.fromSolScenario();
        engine.stepTurn();
        EmpireView view = PostConstructionInitializer.initialize(new EmpireView(null), EmpireView::initializeAfterConstruction);
        view.updateData(engine.getGameState());
        PlanetaryBodyEntry earth = view.getAllPlanetaryBodies().stream()
                .filter(body -> "earth".equals(body.id())).findFirst().orElseThrow();

        VBox economy = view.createTechnologyGatedOperationsSection(earth);
        HBox detailRow = (HBox) economy.getChildren().stream().filter(HBox.class::isInstance).findFirst().orElseThrow();
        Label label = (Label) detailRow.getChildren().get(0);
        Label value = (Label) detailRow.getChildren().get(1);
        assertTrue(label.prefWidthProperty().isBound());
        assertEquals(0, label.getMinWidth());
        assertTrue(label.isWrapText());
        assertEquals(0, value.getMinWidth());
        assertEquals(javafx.scene.layout.Priority.ALWAYS, HBox.getHgrow(value));
    }

    private static HouseholdAccount withoutRecordedFoodFulfillment(HouseholdAccount account) {
        var wellbeing = account.wellbeing();
        return new HouseholdAccount(account.bodyId(), account.systemId(), account.empireId(), account.raceId(),
                account.professionId(), account.headcount(), account.savingsCredits(), account.wageIncomeCredits(),
                account.welfareIncomeCredits(), account.incomeTaxPaidCredits(), account.marketSpendingCredits(),
                account.unmetBasicKg(), account.secondaryNeedsMetFraction(), account.luxuryNeedsMetFraction(),
                account.electricitySpendingCredits(), account.unmetBasicElectricityKwh(),
                new HouseholdWellbeing(wellbeing.materialCoverage(), wellbeing.electricityCoverage(),
                        wellbeing.wellbeingIndex(), wellbeing.annualShortfallDays(), wellbeing.observedDays(),
                wellbeing.subsistence(), Map.of()), account.employment(), HouseholdDurables.empty(), HouseholdWater.empty());
    }

    private static VBox planetPageContent(EmpireView view) {
        VBox tabContent = (VBox) view.getRoot().getChildren().get(2);
        HBox planets = (HBox) tabContent.getChildren().getFirst();
        VBox main = (VBox) planets.getChildren().get(1);
        ScrollPane scroll = (ScrollPane) main.getChildren().getFirst();
        return (VBox) ((VBox) scroll.getContent()).getChildren().getFirst();
    }
}
