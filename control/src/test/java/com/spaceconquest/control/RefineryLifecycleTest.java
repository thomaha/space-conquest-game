package com.spaceconquest.control;

import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RefineryLifecycleTest {
    @TempDir Path directory;
    @Test void queuedRefinerySelectionUsesSavedResidueAndSurvivesSaveLoad() throws Exception {
        var state = stateWithResidue("refinery", "saved_tailings");
        var lot = RefineryProcess.inventory(state, "refinery").tailings().getFirst();
        var select = new SetRefineryInputCommand("owner", "refinery", null, lot.id());
        assertTrue(select.validate(state)); assertFalse(new SetRefineryInputCommand("foreign", "refinery", null, lot.id()).validate(state));
        assertFalse(new SetRefineryInputCommand("owner", "refinery", null, "foreign_lot").validate(state));
        assertFalse(new SetRefineryInputCommand("owner", "refinery", "gold", null).validate(state));
        var queue = new CommandQueue();
        queue.submit(select); assertNull(RefineryProcess.inventory(state, "refinery").selectedTailingsId());
        state = queue.drainAndExecute(state);
        assertEquals(lot.id(), RefineryProcess.inventory(state, "refinery").selectedTailingsId());
        var saves = new SaveGameManager(directory); var file = saves.save("refinery", state, 1, GameClock.START_TIME.toString());
        state = saves.load(file.toFile()).toGameState(state.turn(), state.status());
        assertEquals(lot.id(), RefineryProcess.inventory(state, "refinery").selectedTailingsId());
        assertTrue(new SetRefineryInputCommand("owner", "refinery", "rare_earth_fluorides", null).validate(state));
    }
    @Test void corporateSelectionUsesTheAffiliatedEmpireAndCannotBorrowAnotherFacilitysResidue() {
        var state = world();
        var lot = new RefineryLot("other_residue", "other", Map.of("Ag", 1.0, "F", 99.0));
        var accounts = new ArrayList<>(state.industryAccounts());
        accounts.removeIf(account -> account.facilityId().equals("other"));
        accounts.add(IndustryAccount.empty("other").withRefineryState(new RefineryState(null, null, List.of(lot), null)));
        state = state.toBuilder().industryAccounts(accounts).build();
        assertFalse(new SetRefineryInputCommand("owner", "refinery", null, lot.id()).validate(state));
        var old = state.industrialFacilities().getFirst();
        var corporate = new IndustrialFacility(old.id(), old.planetId(), old.applicationId(), "corp", IndustrialFacility.PRIVATE_CORPORATE,
                old.tier(), old.allocatedWorkers(), old.workerProfessionId(), false, 0, old.productionEquipment());
        state = state.toBuilder().industrialFacilities(List.of(corporate)).corporations(List.of(new Corporation("corp", "Corp", "owner", "research-world",
                "INDUSTRY", 100000, List.of(old.id()), List.of(), List.of()))).build();
        assertTrue(new SetRefineryInputCommand("owner", "refinery", "rare_earth_fluorides", null).validate(state));
        assertFalse(new SetRefineryInputCommand("corp", "refinery", "rare_earth_fluorides", null).validate(state));
    }
    @Test void queuedOperatingConditionChangesAutomaticCrackerProductMixWithinDataRange() throws Exception {
        var state = crackerWorld();
        var low = new SetRefineryOperatingConditionCommand("owner", "cracker", "coil_outlet_temperature_c", 820);
        assertTrue(low.validate(state));
        assertFalse(new SetRefineryOperatingConditionCommand("owner", "cracker", "coil_outlet_temperature_c", 800).validate(state));
        assertFalse(new SetRefineryOperatingConditionCommand("foreign", "cracker", "coil_outlet_temperature_c", 820).validate(state));
        assertFalse(new SetRefineryOperatingConditionCommand("owner", "cracker", "unknown_setting", 820).validate(state));
        var normal = RefineryProcess.plan(state, state.industrialFacilities().getFirst(), RefineryState.empty()).recipe().outputsKg();
        var queue = new CommandQueue(); queue.submit(low);
        assertTrue(RefineryProcess.inventory(state, "cracker").operatingConditionOverrides().isEmpty());
        state = queue.drainAndExecute(state);
        var saves = new SaveGameManager(directory);
        var file = saves.save("cracker-condition", state, 1, GameClock.START_TIME.toString());
        state = saves.load(file.toFile()).toGameState(state.turn(), state.status());
        var selected = RefineryProcess.inventory(state, "cracker");
        assertEquals(820, selected.operatingConditionOverrides().get("coil_outlet_temperature_c"));
        var adjusted = RefineryProcess.plan(state, state.industrialFacilities().getFirst(), selected).recipe().outputsKg();
        assertTrue(adjusted.get("ethylene") < normal.get("ethylene"));
        assertTrue(adjusted.get("propylene") > normal.get("propylene"));
        assertTrue(adjusted.get("benzene") < normal.get("benzene"));
    }
    private GameState world() {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e7, 0, List.of("sol"), List.of(), Map.of(),
                List.of("electricity", "industrial_production", "rare_earth_refining", "fluoride_recovery"), List.of());
        var state = ResearchTestWorld.staffed(GameState.builder().empires(List.of(owner)).build());
        var orders = new HashMap<String, MarketOrder>();
        var recipe = IndustryRecipeCatalog.find("fluoride_recovery");
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 100000, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, 0, 100000, 10, 0)));
        return state.toBuilder().industrialFacilities(List.of(com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("refinery", "research-world", "fluoride_recovery", "owner",
                        IndustrialFacility.PUBLIC_STATE, 1, 10, "industrial_worker", false, 0))))
                .industryAccounts(List.of(IndustryAccount.empty("refinery").withOperatingCash(1e6)))
                .commercialHubs(List.of(new CommercialHub("hub", "research-world", 0, 1e7, 30000, 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e7))).build();
    }
    private GameState stateWithResidue(String facilityId, String lotId) {
        var state = world();
        var lot = new RefineryLot(lotId, "saved feed residue", Map.of("F", 80.0, "La", 20.0));
        var accounts = new ArrayList<>(state.industryAccounts());
        int index = accounts.indexOf(accounts.stream().filter(account -> account.facilityId().equals(facilityId)).findFirst().orElseThrow());
        accounts.set(index, accounts.get(index).withRefineryState(new RefineryState(null, null, List.of(lot), null)));
        return state.toBuilder().industryAccounts(accounts).build();
    }
    private GameState crackerWorld() {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e7, 0, List.of("sol"), List.of(), Map.of(),
                List.of("electricity", "industrial_production", "petrochemical_steam_cracking"), List.of());
        var state = ResearchTestWorld.staffed(GameState.builder().empires(List.of(owner)).build());
        var recipe = IndustryRecipeCatalog.find("petrochemical_steam_cracking");
        var orders = new HashMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 10 * kg, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, 0, 10 * kg, 1, 0)));
        return state.toBuilder().industrialFacilities(List.of(com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                        new IndustrialFacility("cracker", "research-world", recipe.applicationId(), "owner",
                                IndustrialFacility.PUBLIC_STATE, 1, 1000, "industrial_worker", false, 0))))
                .industryAccounts(List.of(IndustryAccount.empty("cracker")))
                .commercialHubs(List.of(new CommercialHub("hub", "research-world", 0, 1e7, 30000, 10, orders))).build();
    }
    private IndustryMarketProcessor.TurnResult produce(GameState state) {
        return new IndustryMarketProcessor().process(state, Map.of("refinery", 10), Map.of(), Map.of("refinery", 10),
                Map.of("refinery", new ProductionWork.EnergyBudget(7500, 0)));
    }
    private GameState apply(GameState state, IndustryMarketProcessor.TurnResult result) {
        return state.toBuilder().empires(result.empires()).corporations(result.corporations()).industryAccounts(result.industryAccounts())
                .commercialHubs(result.hubs()).marketAccounts(result.marketAccounts()).build();
    }
}
