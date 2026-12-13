package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.market.*;
import com.spaceconquest.engine.ship.CorporateShipDesigner;
import com.spaceconquest.engine.ship.CorporateShipDesignPolicy;
import com.spaceconquest.engine.ship.ShipBlueprintFactory;
import com.spaceconquest.engine.ship.ShipComponentCatalog;
import com.spaceconquest.engine.ship.PropulsionCatalog;
import com.spaceconquest.engine.ship.ShipDesignSpecification;
import com.spaceconquest.engine.ship.ShipyardAccess;
import com.spaceconquest.engine.ship.ShipRole;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IndependentCorporateInvestmentTest {
    @Test
    void independentCorporationCanDesignFromItsOwnTerritorialResearch() throws Exception {
        var state = BusinessTestWorld.create("hydroponic_growth_arrays");
        var originalEmpire = state.empires().getFirst();
        var empire = new Empire(originalEmpire.id(), originalEmpire.name(), originalEmpire.raceId(),
                originalEmpire.societyStructure(), originalEmpire.treasuryCredits(), originalEmpire.corporateTaxRate(),
                List.of(), originalEmpire.ministries(), originalEmpire.systemGovernorAssignments(),
                List.of(), originalEmpire.activeShipDesignIds());
        var originalCompany = state.corporations().getFirst();
        var company = new Corporation(originalCompany.id(), originalCompany.name(), null, "site", "TRANSPORT",
                1e8, originalCompany.ownedFacilityIds(), originalCompany.ownedShipIds(), originalCompany.claimedVeinIds(),
                List.of("sol"));
        var knowledge = DevelopmentKnowledge.empty();
        for (var technology : DataModelLoader.loadTechnologies()) {
            knowledge = knowledge.learn(company.id(), technology.id(), 10);
            for (String required : technology.requiredTechnologies()) knowledge = knowledge.learn(company.id(), required, 10);
            for (var application : technology.applications()) {
                knowledge = knowledge.learn(company.id(), application.id(), 10);
                for (String required : application.requiredTechnologies()) knowledge = knowledge.learn(company.id(), required, 10);
            }
        }
        state = state.toBuilder().empires(List.of(empire)).corporations(List.of(company))
                .developmentKnowledge(knowledge).build();

        String drive = CorporateShipDesignPolicy.current().drives().getFirst();
        boolean reactor = !PropulsionCatalog.reactorFuels(drive).isEmpty();
        var modules = new ArrayList<>(List.of(drive, reactor ? ShipComponentCatalog.FISSION_REACTOR_ID
                : ShipComponentCatalog.CHEMICAL_GENERATOR_ID, ShipComponentCatalog.BATTERY_ID,
                reactor ? ShipComponentCatalog.REACTOR_TANK_ID : ShipComponentCatalog.GENERATOR_TANK_ID,
                CorporateShipDesignPolicy.current().cargoModules().getFirst(), PropulsionCatalog.FUEL_TANK_MODULE_ID));
        int capacity = modules.stream().map(ShipComponentCatalog::module).mapToInt(module -> module.slotCost()).sum();
        var evaluation = ShipBlueprintFactory.evaluate(state, new ShipDesignSpecification("candidate", "candidate",
                company.id(), ShipRole.CARGO_TRANSPORT, "formed_ship_structure", modules,
                CorporateShipDesignPolicy.current().armorMaterial(), CorporateShipDesignPolicy.current().armorThicknessCm(), capacity));
        org.junit.jupiter.api.Assertions.assertTrue(evaluation.valid(), evaluation.errors().toString());
        var design = CorporateShipDesigner.choose(state, company.id(), ShipRole.CARGO_TRANSPORT, 10_000);

        assertNotNull(design);
        assertEquals(company.id(), design.ownerEntityId());
        assertTrue(design.maxCargoMassKg() >= 10_000);
        assertTrue(ShipyardAccess.permitted(state, company.id(), company.id(), "sol"));
        assertFalse(ShipyardAccess.permitted(state, company.id(), empire.id(), "sol"));
        var processor = new CorporateInvestmentProcessor();
        assertTrue(processor.canInvest(state, company.id(), "site", "SHIP",
                CorporateInvestmentProcessor.SHIP_PROCUREMENT_COST));
        var invested = processor.invest(state, company.id(), "site", "SHIP",
                CorporateInvestmentProcessor.SHIP_PROCUREMENT_COST);
        assertEquals(company.id(), invested.shipConstructionOrders().getFirst().ownerEntityId());
    }

    @Test
    void independentCorporationCanBuildTerritorialIndustryUsingItsOwnResearchAndReserves() throws Exception {
        var state = BusinessTestWorld.create("hydroponic_growth_arrays");
        var originalEmpire = state.empires().getFirst();
        var empire = new Empire(originalEmpire.id(), originalEmpire.name(), originalEmpire.raceId(),
                originalEmpire.societyStructure(), originalEmpire.treasuryCredits(), originalEmpire.corporateTaxRate(),
                List.of(), originalEmpire.ministries(), originalEmpire.systemGovernorAssignments(),
                originalEmpire.unlockedTechIds(), originalEmpire.activeShipDesignIds());
        var originalCompany = state.corporations().getFirst();
        var company = new Corporation(originalCompany.id(), originalCompany.name(), null, "site", "METALLURGY",
                1e8, originalCompany.ownedFacilityIds(), originalCompany.ownedShipIds(), originalCompany.claimedVeinIds(),
                List.of("sol"));
        var knowledge = DevelopmentKnowledge.empty();
        for (var technology : DataModelLoader.loadTechnologies()) {
            knowledge = knowledge.learn(company.id(), technology.id(), 1);
            for (String required : technology.requiredTechnologies()) knowledge = knowledge.learn(company.id(), required, 1);
            for (var application : technology.applications()) {
                knowledge = knowledge.learn(company.id(), application.id(), 1);
                for (String required : application.requiredTechnologies()) knowledge = knowledge.learn(company.id(), required, 1);
            }
        }
        var hub = state.commercialHubs().getFirst();
        var orders = new HashMap<>(hub.activeOrders());
        orders.put("photovoltaic_calcination_vapor", new MarketOrder("photovoltaic_calcination_vapor", 0, 1e9, 1e6, 1));
        orders.put("aluminum_hydroxide", new MarketOrder("aluminum_hydroxide", 1e9, 100, 2, 0));
        state = state.toBuilder().empires(List.of(empire)).corporations(List.of(company))
                .developmentKnowledge(knowledge).commercialHubs(List.of(new CommercialHub(hub.id(), hub.entityId(),
                        hub.transactionTariffRate(), hub.storageCapacityKg(), hub.currentStoredWeightKg(),
                        hub.logisticsRangeUnits(), orders))).build();
        assertTrue(com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.canConstruct(state, company.id(), "sol"));
        var recipe = IndustryRecipeCatalog.find("photovoltaic_aluminum_hydroxide_calcination");
        assertTrue(IndustryRecipeCatalog.isUnlocked(state, recipe, company.id()));
        assertTrue(recipe.infrastructure().permitsSite(state, "site"));
        assertTrue(com.spaceconquest.engine.industry.ProcessInput.maximumBatches(state, "site",
                recipe.inputSources(), state.geologicalDeposits()) > 0);
        assertTrue(recipe.infrastructure().marketOrientations().contains(company.marketOrientation()));
        assertNotNull(com.spaceconquest.engine.industry.DevelopedFactory.quote(state,
                company.id(), "site", "food_processing", 1, 1, null));
        var processor = new CorporateInvestmentProcessor();
        assertTrue(processor.canInvest(state, company.id(), "site", "INFRASTRUCTURE", 12_000));
        var autonomous = processor.processCorporateInvestments(state, Map.of(),
                com.spaceconquest.engine.industry.GridSupplyPricing.forecast(state));
        assertTrue(autonomous.expansionProjects().stream().anyMatch(project -> autonomous.industrialFacilities().stream()
                .anyMatch(facility -> facility.id().equals(project.facilityId()) && company.id().equals(facility.ownerEntityId()))));

        var invested = processor.invest(state, company.id(), "site", "INFRASTRUCTURE", 12_000);

        assertTrue(invested.expansionProjects().stream().anyMatch(project -> invested.industrialFacilities().stream()
                .anyMatch(facility -> facility.id().equals(project.facilityId()) && company.id().equals(facility.ownerEntityId()))));
        assertTrue(invested.corporations().stream().filter(value -> value.id().equals(company.id()))
                .anyMatch(value -> value.liquidCapitalReserves() < company.liquidCapitalReserves()));
    }
}
