package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FerriteMagnetIndustryTest {
    private static final Map<String, String> APPLICATION_OUTPUTS = Map.of(
            "barite_ore_extraction", "barite_ore",
            "barite_beneficiation", "barite_concentrate",
            "barite_reduction", "barium_sulfide",
            "barium_carbonate_conversion", "barium_carbonate",
            "ferrite_magnet_manufacturing", "ferrite_magnets",
            "celestite_ore_extraction", "celestite_ore",
            "celestite_beneficiation", "celestite_concentrate",
            "celestite_soda_ash_conversion", "strontium_carbonate",
            "strontium_ferrite_magnet_manufacturing", "strontium_ferrite_magnets");

    @Test void dataDefinedFerriteSupplyChainRunsFromOreToMagnets() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (var entry : APPLICATION_OUTPUTS.entrySet()) {
            var recipe = IndustryRecipeCatalog.find(entry.getKey());
            assertNotNull(recipe, entry.getKey());
            assertTrue(recipe.outputsKg().containsKey(entry.getValue()), entry.getKey());
            var state = world(entry.getKey(), recipe);
            var result = new IndustryMarketProcessor().process(state, Map.of("factory", 1000), Map.of(),
                    Map.of("factory", 1000), Map.of("factory",
                            new ProductionWork.EnergyBudget(recipe.work().energyKwhPerBatch(), 0)));
            var account = result.industryAccounts().getFirst();
            assertTrue(account.producedKg().getOrDefault(entry.getValue(), 0.0) > 0, entry.getKey());
        }
    }

    private GameState world(String applicationId, IndustryRecipeCatalog.Recipe recipe) throws Exception {
        var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg), 1, 0, old.oreInventory())));
        var technologies = new ArrayList<String>();
        for (var technology : DataModelLoader.loadTechnologies()) {
            technologies.add(technology.id());
            technology.applications().forEach(application -> technologies.add(application.id()));
        }
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0,
                List.of("sol"), List.of(), Map.of(), technologies, List.of());
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", applicationId,
                "owner", IndustrialFacility.PUBLIC_STATE, 1, 1000, "industrial_worker", false, 0));
        var deposits = recipe.inputSources().stream().filter(input -> input.source() == ProcessInput.Source.DEPOSIT)
                .map(input -> new GeologicalDeposit(input.materialId(), "earth", input.materialId(),
                        input.kgPerBatch(), input.kgPerBatch(), 1, true, "owner")).toList();
        double storage = recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum() + 1;
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .industrialFacilities(List.of(facility)).geologicalDeposits(deposits)
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e12, storage, 10, orders)))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(1e12)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e12))).build();
    }
}
