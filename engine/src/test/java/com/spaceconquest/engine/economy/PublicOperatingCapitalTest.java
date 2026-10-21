package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import java.util.*;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class PublicOperatingCapitalTest {
    @TempDir Path directory;
    @Test void optedInWorkingCashDebitsTreasuryExactlyOnceWithoutCreatingStock() throws Exception {
        var state = world(1); var factory = state.industrialFacilities().getFirst();
        var quote = FacilityOperatingReadiness.inspect(state, "owner", factory.id());
        assertEquals(FacilityOperatingReadiness.Status.CASH_LOW, quote.status());
        var funded = PublicOperatingCapital.prepare(state); var account = funded.industryAccounts().getFirst();
        assertEquals(quote.transferCredits(), account.operatingCashCredits(), 1e-7);
        assertEquals(quote.transferCredits(), account.subsidyCredits(), 1e-7);
        assertEquals(state.empires().getFirst().treasuryCredits(), funded.empires().getFirst().treasuryCredits() + account.operatingCashCredits(), 1e-7);
        assertEquals(state.commercialHubs(), funded.commercialHubs());
        assertEquals(state.businessLedger(), funded.businessLedger());
        assertSame(funded, PublicOperatingCapital.prepare(funded));
        assertFalse(account.publicSubsidyEnabled(), "Automatic working capital does not opt into municipal subsidies");
        var saves = new SaveGameManager(directory); var file = directory.resolve("working-capital.scsave").toFile();
        saves.save(file, funded, 1, GameClock.START_TIME.toString());
        var restored = saves.load(file).toGameState(funded.turn(), funded.status());
        assertEquals(funded.industryAccounts(), restored.industryAccounts());
        assertSame(restored, PublicOperatingCapital.prepare(restored));
    }

    @Test void blockedOrStockedPlantsAndLowTreasuriesReceiveNoTransfer() throws Exception {
        var state = world(1); var hub = state.commercialHubs().getFirst(); var orders = new TreeMap<>(hub.activeOrders());
        orders.put("cryolite", new MarketOrder("cryolite", 60000, 2000, 1, 0));
        var stocked = state.withCommercialHubs(List.of(hub.withInventory(0, hub.currentStoredWeightKg() + 60000, orders)));
        assertSame(stocked, PublicOperatingCapital.prepare(stocked));
        orders = new TreeMap<>(hub.activeOrders()); orders.remove("hydrogen_fluoride");
        var absent = state.withCommercialHubs(List.of(hub.withInventory(0, 0, orders)));
        assertSame(absent, PublicOperatingCapital.prepare(absent));
        var owner = state.empires().getFirst();
        var poor = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), 1, 0,
                owner.controlledSystemIds(), owner.ministries(), owner.systemGovernorAssignments(), owner.unlockedTechIds(), List.of())));
        assertSame(poor, PublicOperatingCapital.prepare(poor));
        var locked = state.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), 1e9, 0,
                owner.controlledSystemIds(), owner.ministries(), owner.systemGovernorAssignments(), List.of(), List.of())));
        assertSame(locked, PublicOperatingCapital.prepare(locked));
    }

    @Test void installedScaleRaisesTheReserveLimitWhileCurrentReplenishmentBoundsActualFunding() throws Exception {
        var state = world(10); var factory = state.industrialFacilities().getFirst();
        assertEquals(FactorySizing.multiplier(10), OperatingReservePolicy.capacityUnits(factory), 1e-7);
        var quote = FacilityOperatingReadiness.inspect(state, "owner", factory.id());
        assertEquals(FacilityOperatingReadiness.Status.CASH_LOW, quote.status());
        assertTrue(quote.targetCashCredits() > OperatingReservePolicy.forApplication(factory.applicationId()).maximumCashCredits());
        assertTrue(quote.targetCashCredits() <= OperatingReservePolicy.forApplication(factory.applicationId()).maximumCashCredits() * FactorySizing.multiplier(10));
        var hub = state.commercialHubs().getFirst(); var orders = new TreeMap<>(hub.activeOrders());
        orders.put("cryolite", new MarketOrder("cryolite", 59900, 2000, 1, 0));
        var smallGap = state.withCommercialHubs(List.of(hub.withInventory(0, hub.currentStoredWeightKg() + 59900, orders)));
        var reduced = FacilityOperatingReadiness.inspect(smallGap, "owner", factory.id());
        assertTrue(reduced.targetCashCredits() < quote.targetCashCredits() / 100);
        assertTrue(reduced.potentialWorkers() < quote.potentialWorkers());
    }

    private GameState world(int size) throws Exception {
        var known = new ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(t -> { known.add(t.id()); t.applications().forEach(a -> known.add(a.id())); });
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var factory = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", "cryolite_synthesis", "owner",
                IndustrialFacility.PUBLIC_STATE, size, 1000, "industrial_worker", false, 0));
        var orders = new TreeMap<String, MarketOrder>();
        IndustryRecipeCatalog.find(factory.applicationId()).inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg * FactorySizing.multiplier(size), 0, 1, 0)));
        orders.put("cryolite", new MarketOrder("cryolite", 0, 2000 * FactorySizing.multiplier(size), 1, 0));
        double stock = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        var workers = new HouseholdAccount("earth", "sol", "owner", "human", "industrial_worker", 1000000, 0, 0, 0, 0, 0,
                Map.of(), 0, 0, 0, 0, HouseholdWellbeing.healthy(), new HouseholdEmployment(1000000, 0, 0, 0));
        return GameState.builder().empires(List.of(owner)).solarSystems(DataModelLoader.loadSolarSystems()).industrialFacilities(List.of(factory))
                .householdAccounts(List.of(workers)).industryAccounts(List.of(IndustryAccount.empty("factory")))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e12, stock, 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e9)))
                .powerGrids(List.of(new PowerGridState("earth", 0, 0, 0, 1e12, 1e12, false))).build();
    }
}
