package com.spaceconquest.engine.macrostructure;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.SaveGame;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.IndustryMarketProcessor;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.PowerGridState;
import com.spaceconquest.engine.industry.ProductionWork;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrbitalFuelLoopIntegrationTest {
    private static final String LIQUEFACTION_APP = "orbital_methane_gas_liquefaction";
    private static final String FACILITY_ID = OrbitalFactoryFacilityProcessor.facilityId("liquefaction-line");
    private static final String STATION_ID = "orbital-refinery";
    private static final String HUB_ID = "orbital-refinery-hub";

    @Test
    void recoveredMethaneFeedsItsLocalFactoryAfterSaveLoadAndNotFromAnotherBody() throws Exception {
        var prepared = prepareRecoveredMethane();
        double recoveredGasKg = prepared.commercialHubs().getFirst().activeOrders()
                .get("methane_gas").supplyKg();
        assertTrue(recoveredGasKg >= 1_000);

        GameState restored = saveLoad(prepared);
        var restoredFactory = restored.industrialFacilities().getFirst();
        assertTrue(IndustryRecipeCatalog.isUnlocked(restored, restoredFactory, restored.empires().getFirst()));
        assertTrue(com.spaceconquest.engine.industry.FacilityManufacturingCapacity.canOperate(restored, restoredFactory));
        var quote = ProductionWork.quote(restored, restoredFactory, restoredFactory.allocatedWorkers());
        assertTrue(quote.batchesPerDay() > 0, quote.blocker());
        var produced = runLiquefaction(restored);
        var factoryAccount = produced.industryAccounts().stream()
                .filter(account -> account.facilityId().equals(FACILITY_ID)).findFirst().orElseThrow();
        assertEquals(1_000, factoryAccount.producedKg().get("liquid_methane"), 1e-6);
        assertEquals(recoveredGasKg - 1_000, produced.hubs().stream()
                .filter(hub -> HUB_ID.equals(hub.id())).findFirst().orElseThrow()
                .activeOrders().get("methane_gas").supplyKg(), 1e-6);

        GameState remoteOnly = withRemoteMethaneAndNoLocalStock(restored);
        var blocked = runLiquefaction(remoteOnly);
        var blockedAccount = blocked.industryAccounts().stream()
                .filter(account -> account.facilityId().equals(FACILITY_ID)).findFirst().orElseThrow();
        assertEquals(0, blockedAccount.producedKg().getOrDefault("liquid_methane", 0.0), 1e-6);
        assertEquals(10_000, blocked.hubs().stream().filter(hub -> hub.id().equals("remote-hub"))
                .findFirst().orElseThrow().activeOrders().get("methane_gas").supplyKg(), 1e-6);
    }

    @Test
    void recoveredOxygenAndHydrogenVaporsCanBeLiquefiedAtTheStation() throws Exception {
        assertRecoveredPropellantIsLiquefied("orbital_oxygen_gas_liquefaction", "liquid_oxygen", "oxygen_gas");
        assertRecoveredPropellantIsLiquefied("orbital_hydrogen_gas_liquefaction", "liquid_hydrogen", "hydrogen_gas");
    }

    @Test
    void orbitalFactoryElectricityUseIsRemovedFromItsStationBattery() throws Exception {
        GameState state = prepareRecoveredMethane();
        var station = state.orbitalStations().getFirst();
        var battery = new StationModule("station-battery", "Station battery", StationModule.TYPE_POWER,
                1, 100, 0, 0, 20_000, Map.of(), "technician", 0, true, 0, 0, 0, 0,
                0, 0, 0, null, null, null, null, 0, null, 10_000, 10_000);
        station = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), append(station.modules(), battery));
        var priorGrid = new PowerGridState(STATION_ID, 0, 0, 0, 20_000, 20_000, false);
        state = state.toBuilder().orbitalStations(List.of(station)).powerGrids(List.of(priorGrid)).build();
        var facility = state.industrialFacilities().stream()
                .filter(item -> item.id().equals(FACILITY_ID)).findFirst().orElseThrow();
        int workers = IndustryRecipeCatalog.find(LIQUEFACTION_APP).workersPerBatch();

        var day = new com.spaceconquest.engine.industry.PowerProcessor().balanceDay(state,
                Map.of(STATION_ID, 0.0), Map.of(FACILITY_ID, workers));
        var billing = new com.spaceconquest.engine.industry.PowerBillingProcessor().process(state, day,
                List.of(), Map.of(FACILITY_ID, workers), Map.of());
        var production = new IndustryMarketProcessor().process(state, billing.poweredWorkers(), Map.of(),
                Map.of(FACILITY_ID, workers), billing.productionEnergy());
        double usedKwh = production.productionEnergyKwh().getOrDefault(STATION_ID, 0.0);
        var finalGrids = ProductionWork.settleGrids(state, billing.grids(), billing.productionEnergy(),
                production.productionEnergyKwh());

        assertTrue(usedKwh > 0, "liquefaction must consume recipe energy");
        assertEquals(20_000 - usedKwh, finalGrids.getFirst().currentStoredKwh(), 1e-6,
                "actual orbital factory energy use should be debited once from the battery");
    }

    private void assertRecoveredPropellantIsLiquefied(String applicationId, String liquidId, String gasId)
            throws Exception {
        GameState prepared = prepareRecoveredPropellant(applicationId, liquidId, gasId);
        double recoveredGasKg = prepared.commercialHubs().getFirst().activeOrders().get(gasId).supplyKg();
        assertTrue(recoveredGasKg >= 1_000, applicationId + " should receive captured boil-off gas");

        var produced = runLiquefaction(prepared, applicationId);
        var facilityAccount = produced.industryAccounts().stream()
                .filter(account -> account.facilityId().equals(FACILITY_ID)).findFirst().orElseThrow();
        assertEquals(1_000, facilityAccount.producedKg().get(liquidId), 1e-6);
    }

    private GameState prepareRecoveredMethane() throws Exception {
        return prepareRecoveredPropellant(LIQUEFACTION_APP, "liquid_methane", "methane_gas");
    }

    private GameState prepareRecoveredPropellant(String applicationId, String liquidId, String gasId) throws Exception {
        var recipe = IndustryRecipeCatalog.find(applicationId);
        var fuelTanks = new StationModule("propellant-tanks", "Propellant tanks",
                StationModule.TYPE_FUEL_STORAGE, 1, 100_000, 0, 0, Map.of(), "technician",
                0, false, 0, 0, 0, 200_000);
        var storage = new StationModule("ware-storage", "External ware storage",
                StationModule.TYPE_STORAGE, 1, 100, 0, 0, Map.of(), "technician",
                0, true, 0, 0, 4_000, 0);
        var factoryModule = OrbitalFactoryModuleDesign.create(applicationId).module("liquefaction-line");
        var station = new OrbitalStation(STATION_ID, "Orbital refinery", "sol", "orbit", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, List.of(fuelTanks, storage, factoryModule), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true, List.of(), null, 0.0, null, Map.of(
                liquidId, 100_000.0));
        station = OrbitalFuelDeterioration.advanceDay(station);
        var state = GameState.builder().turn(1).orbitalStations(List.of(station))
                .commercialHubs(List.of(new CommercialHub(HUB_ID, STATION_ID, 0, 4_000, 0, 10, Map.of())))
                .build();
        state = new OrbitalFuelGasTransferProcessor().transferToStationCargo(state);
        state = new OrbitalStationCargoStorageProcessor().storeCargo(state);
        var hub = state.commercialHubs().getFirst();
        var hubOrders = new HashMap<>(hub.activeOrders());
        hubOrders.put(liquidId, new MarketOrder(liquidId, 0, 1_000, 2, 0));
        state = state.toBuilder().commercialHubs(List.of(hub.withInventory(state.turn(),
                hub.currentStoredWeightKg(), hubOrders))).build();

        state = new OrbitalFactoryFacilityProcessor().synchronize(state);
        var factory = state.industrialFacilities().stream()
                .filter(item -> item.id().equals(FACILITY_ID)).findFirst().orElseThrow();
        var orders = new ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(technology -> {
            orders.add(technology.id());
            technology.applications().forEach(application -> orders.add(application.id()));
        });
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1_000_000_000,
                0, List.of("sol"), List.of(), Map.of(), orders, List.of());
        var factoryAccount = IndustryAccount.empty(factory.id()).withOperatingCash(1_000_000_000);
        return state.toBuilder().empires(List.of(owner))
                .industryAccounts(List.of(factoryAccount))
                .marketAccounts(List.of(new MarketAccount(HUB_ID, 1_000_000_000))).build();
    }

    private GameState withRemoteMethaneAndNoLocalStock(GameState state) {
        var local = state.commercialHubs().getFirst();
        var localOrders = new HashMap<>(local.activeOrders());
        localOrders.put("methane_gas", new MarketOrder("methane_gas", 0, 0, 1, 0));
        var emptyLocal = local.withInventory(state.turn(), 0, localOrders);
        var remote = new CommercialHub("remote-hub", "mars", 0, 10_000, 1_000, 10,
                Map.of("methane_gas", new MarketOrder("methane_gas", 10_000, 0, 1, 0)));
        return state.toBuilder().commercialHubs(List.of(emptyLocal, remote))
                .marketAccounts(List.of(new MarketAccount(HUB_ID, 1_000_000_000),
                        new MarketAccount(remote.id(), 1_000_000_000))).build();
    }

    private IndustryMarketProcessor.TurnResult runLiquefaction(GameState state) {
        return runLiquefaction(state, LIQUEFACTION_APP);
    }

    private IndustryMarketProcessor.TurnResult runLiquefaction(GameState state, String applicationId) {
        var recipe = IndustryRecipeCatalog.find(applicationId);
        double energy = recipe.work().energyKwhPerBatch();
        var workBudget = Map.of(FACILITY_ID, new ProductionWork.EnergyBudget(energy, 0));
        int workers = recipe.workersPerBatch();
        return new IndustryMarketProcessor().process(state, Map.of(FACILITY_ID, workers), Map.of(),
                Map.of(FACILITY_ID, workers), workBudget);
    }

    private GameState saveLoad(GameState state) throws Exception {
        ObjectMapper mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        SaveGame save = SaveGame.fromGameState(state, "now", 1, "now");
        return mapper.readValue(mapper.writeValueAsString(save), SaveGame.class).toGameState(1, "RUNNING");
    }

    private List<StationModule> append(List<StationModule> modules, StationModule module) {
        var result = new ArrayList<>(modules);
        result.add(module);
        return List.copyOf(result);
    }
}
