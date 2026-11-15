package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MunicipalMaterialProcessorTest {
    private final MunicipalMaterialProcessor processor = new MunicipalMaterialProcessor();

    @Test void publicAllocationsBuyLocalAssetsWithoutDoubleChargingAndRefundMissingSupplies() {
        var initial = world(true, 1); var charged = municipal(initial); var result = processor.process(charged);
        var sheet = result.balanceSheets().getFirst(); var materials = sheet.municipalMaterials();
        assertEquals(240, materials.purchaseCredits(), 1e-8);
        assertEquals(240, result.marketAccounts().getFirst().unsettledSalesCredits(), 1e-8);
        assertEquals(charged.planetaryBalanceSheets().getFirst().uncollectedLocalCredits(), sheet.uncollectedLocalCredits(), 1e-8);
        assertEquals(1e6 - 1050, sheet.uncollectedLocalCredits(), 1e-8);
        assertTrue(materials.purchasesKg().get("precast_concrete") > 0);
        assertTrue(materials.purchasesKg().get("sawn_timber") > 0);
        assertEquals(0, materials.recoveredStock().lots().size());
        assertEquals(MunicipalMaterialPolicy.load().sectors().keySet(), materials.sectorAssets().keySet());
        assertElements(elements(initial), elements(apply(charged, result)));
        var repeated = processor.process(apply(charged, result));
        assertEquals(result, repeated);
        var empty = world(false, 1); var unavailable = processor.process(municipal(empty));
        assertEquals(0, unavailable.balanceSheets().getFirst().municipalMaterials().purchaseCredits());
        assertEquals(760, unavailable.balanceSheets().getFirst().publicSectorFundingCredits(), 1e-8);
        assertEquals(1e6 - 810, unavailable.balanceSheets().getFirst().uncollectedLocalCredits(), 1e-8);
        assertTrue(unavailable.commercialHubs().stream().filter(h -> h.entityId().equals("earth"))
                .flatMap(h -> h.activeOrders().values().stream()).anyMatch(o -> o.demandKg() > 0));
        var indebted = charged.withPlanetaryBalanceSheets(List.of(charged.planetaryBalanceSheets().getFirst().withOutstandingDebt(10000)));
        assertEquals(0, processor.process(indebted).balanceSheets().getFirst().municipalMaterials().purchaseCredits());
    }

    @Test void municipalPurchasesPayTheHubMarginWithoutChangingItsPostedPrice() {
        var initial = municipal(world(true, 1));
        var hub = initial.commercialHubs().getFirst().withTransactionProfitMarginRate(0.2);
        var priced = initial.withCommercialHubs(List.of(hub));

        var result = processor.process(priced);
        var materials = result.balanceSheets().getFirst().municipalMaterials();
        var updatedHub = result.commercialHubs().getFirst();
        double purchasedKg = materials.purchasesKg().values().stream().mapToDouble(Double::doubleValue).sum();

        assertTrue(purchasedKg > 0);
        assertEquals(1.0, updatedHub.activeOrders().get("precast_concrete").pricePerKg(), 1e-9);
        assertEquals(purchasedKg * 1.2, materials.purchaseCredits(), 1e-7);
        assertEquals(materials.purchaseCredits(), result.marketAccounts().getFirst().unsettledSalesCredits(), 1e-7);
    }

    @Test void retirementConservesAssaysRetainsUnfundedScrapAndSurvivesCurrentSaveReload() throws Exception {
        var first = processor.process(municipal(world(true, 1))); var state = apply(world(true, 1), first);
        state = state.toBuilder().turn(2).build();
        var noCash = new ArrayList<MarketAccount>(); state.commercialHubs().forEach(h -> noCash.add(new MarketAccount(h.id(), 0)));
        state = state.withMarketAccounts(noCash);
        var second = processor.process(state); var m = second.balanceSheets().getFirst().municipalMaterials();
        assertTrue(m.recoveredStock().massKg("steel_scrap") > 0);
        assertTrue(m.recoveredStock().massKg("glass_cullet") > 0);
        assertTrue(m.recoveredStock().massKg("polyethylene_scrap") > 0);
        assertTrue(m.recoveredStock().massKg("polypropylene_scrap") > 0);
        assertTrue(m.recoveredStock().massKg("rubber_scrap") > 0);
        assertTrue(m.recoveredStock().massKg("wood_chips") > 0);
        assertTrue(m.recoveredStock().massKg("manganese_steel_scrap") > 0);
        assertTrue(m.recoveredStock().massKg("stainless_steel_scrap") > 0);
        assertTrue(m.recoveredStock().massKg("galvanized_steel_scrap") > 0);
        assertTrue(m.recoveredStock().massKg("austenitic_stainless_scrap") > 0);
        assertEquals(0, m.recoveredStock().massKg("nickel_scrap"));
        assertTrue(m.recoveredStock().massKg("spent_lead_acid_batteries") > 0);
        assertEquals(0, m.recoveredStock().massKg("lead_scrap"));
        assertEquals(0, m.recoveredStock().massKg("tin_scrap"));
        assertEquals(0, m.recoveredStock().massKg("tin_copper_solder_scrap"));
        assertTrue(m.recoveredStock().massKg("tinplate_scrap") > 0);
        assertEquals(0, m.recyclingSalesCredits());
        assertTrue(m.wasteElementsKg().values().stream().mapToDouble(Double::doubleValue).sum() > 0);
        var aggregate = m.recoveredStock();
        assertTrue(aggregate.assay("construction_aggregate", aggregate.massKg("construction_aggregate")).massPercent().containsKey("Ca"));
        var after = apply(state, second); assertElements(elements(state), elements(after));
        var mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var save = SaveGame.fromGameState(after, "now", 1, "2100-01-01T00:00:00");
        var restored = mapper.readValue(mapper.writeValueAsBytes(save), SaveGame.class).toGameState(2, "RUNNING");
        assertEquals(after.planetaryBalanceSheets(), restored.planetaryBalanceSheets());
        var saleState = after.toBuilder().turn(3).marketAccounts(List.of(new MarketAccount("hub", 1e6))).build();
        var sold = processor.process(saleState); var sale = sold.balanceSheets().getFirst().municipalMaterials().recyclingSalesCredits();
        assertTrue(sale > 0);
        assertEquals(saleState.planetaryBalanceSheets().getFirst().totalRevenueCredits() + sale,
                sold.balanceSheets().getFirst().totalRevenueCredits(), 1e-8);
        assertEquals(saleState.planetaryBalanceSheets().getFirst().uncollectedLocalCredits() + sale,
                sold.balanceSheets().getFirst().uncollectedLocalCredits(), 1e-8);
        assertElements(elements(saleState), elements(apply(saleState, sold)));
    }

    @Test void specialistSparesRequireResearchAndOwnedInstalledEquipmentOnTheSameBody() throws Exception {
        var base = world(true, 1);
        var hub = base.commercialHubs().getFirst(); var orders = new TreeMap<>(hub.activeOrders());
        orders.put("sodium_cooling_units", new MarketOrder("sodium_cooling_units", 100_000, 0, 1, 0));
        base = base.withCommercialHubs(List.of(hub.withInventory(1,
                orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
        var owner = base.empires().getFirst(); var knowledge = new ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(t -> { knowledge.add(t.id()); t.applications().forEach(a -> knowledge.add(a.id())); });
        var known = base.withEmpires(List.of(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(),
                owner.treasuryCredits(), owner.corporateTaxRate(), owner.controlledSystemIds(), owner.ministries(),
                owner.systemGovernorAssignments(), knowledge, owner.activeShipDesignIds())));
        for (var denied : List.of(base, known, withCooling(base, "earth", "owner", false),
                withCooling(known, "another_body", "owner", false), withCooling(known, "earth", "foreign", false),
                withCooling(known, "earth", "owner", true))) {
            var result = processor.process(municipal(denied));
            assertEquals(0, result.balanceSheets().getFirst().municipalMaterials().purchasesKg().getOrDefault("sodium_cooling_units", 0.0));
            assertEquals(0, result.commercialHubs().getFirst().activeOrders().get("sodium_cooling_units").demandKg());
        }
        var installed = municipal(withCooling(known, "earth", "owner", false));
        var result = processor.process(installed); var materials = result.balanceSheets().getFirst().municipalMaterials();
        double acquired = materials.purchasesKg().getOrDefault("sodium_cooling_units", 0.0);
        assertTrue(acquired > 0);
        assertEquals(100_000 - acquired, result.commercialHubs().getFirst().activeOrders().get("sodium_cooling_units").supplyKg(), 1e-7);
        assertEquals(materials.purchaseCredits(), result.marketAccounts().getFirst().unsettledSalesCredits(), 1e-7);
        assertTrue(materials.purchaseCredits() <= installed.planetaryBalanceSheets().getFirst().publicSectorFundingCredits());
        assertElements(elements(installed), elements(apply(installed, result)));
    }

    private GameState withCooling(GameState state, String body, String owner, boolean retired) {
        // A finite, already-installed cooling accessory; stock in the market alone cannot enable its upkeep.
        var cooling = new FactoryInstallation.Machine("sodium_cooling_units", "COOLING", 0, 100);
        var installation = new FactoryInstallation(1, 1, retired ? List.of() : List.of(cooling), retired ? List.of(cooling) : List.of());
        var equipment = new ProductionEquipment("cooling", "PROCESSING", 1_000, 10, "industrial_worker", 0, 1, 1, installation);
        var facility = new IndustrialFacility("installed_cooling", body, "sodium_cooling_unit_assembly", owner,
                IndustrialFacility.PUBLIC_STATE, 1, 0, "industrial_worker", false, 0, equipment);
        return state.withIndustrialFacilities(List.of(facility));
    }

    @Test void serviceCoverageRecordsPartialShortagesAndRecoversFromFreshPaidLocalSupply() {
        var supplied = municipal(world(true, 1));
        var full = processor.process(supplied);
        full.balanceSheets().getFirst().municipalMaterials().serviceCoverage().values()
                .forEach(c -> assertEquals(1, c.fraction(), 1e-9));
        var empty = processor.process(municipal(world(false, 1)));
        empty.balanceSheets().getFirst().municipalMaterials().serviceCoverage().values()
                .forEach(c -> { assertTrue(c.requiredCredits() > 0); assertEquals(0, c.fraction()); });
        var hub = supplied.commercialHubs().getFirst(); var orders = new TreeMap<>(hub.activeOrders());
        orders.put("gypsum_castings", orders.get("gypsum_castings").withSupply(0));
        var partial = supplied.withCommercialHubs(List.of(hub.withInventory(1,
                orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
        var result = processor.process(partial); var coverage = result.balanceSheets().getFirst().municipalMaterials().serviceCoverage();
        for (String affected : List.of("education", "health")) {
            assertTrue(coverage.get(affected).fraction() > 0);
            assertTrue(coverage.get(affected).fraction() < 1);
        }
        for (String unaffected : List.of("law", "infrastructure", "militia"))
            assertEquals(1, coverage.get(unaffected).fraction(), 1e-9);
        var next = municipal(world(true, 2)).withPlanetaryBalanceSheets(result.balanceSheets());
        var restored = processor.process(next);
        restored.balanceSheets().getFirst().municipalMaterials().serviceCoverage().values()
                .forEach(c -> assertEquals(1, c.fraction(), 1e-9));
        assertTrue(restored.balanceSheets().getFirst().municipalMaterials().purchaseCredits() > 0);
        var debt = supplied.withPlanetaryBalanceSheets(List.of(supplied.planetaryBalanceSheets().getFirst().withOutstandingDebt(10_000)));
        processor.process(debt).balanceSheets().getFirst().municipalMaterials().serviceCoverage().values()
                .forEach(c -> assertEquals(0, c.fraction()));
    }

    private GameState world(boolean supplied, long turn) {
        var population = new Population("human", Map.of(25, 100000L));
        var planet = new Planet("earth", "Earth", "", 5.97e24, 9.81, 1, 0, 12742, "TERRESTRIAL",
                "BREATHABLE", true, .7, List.of(), List.of(), List.of(population));
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "Yellow", List.of(planet), List.of());
        var empire = new Empire("owner", "Owner", "human", "Democracy", 0, 0, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var orders = new TreeMap<String, MarketOrder>();
        MunicipalMaterialPolicy.load().sectors().values().forEach(s -> s.basketKg().keySet().forEach(id ->
                orders.put(id, new MarketOrder(id, supplied ? 100000 : 0, 0, 1, 0))));
        var hub = new CommercialHub("hub", "earth", 0, 1e8, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 1, orders);
        return GameState.builder().turn(turn).solarSystems(List.of(system)).empires(List.of(empire)).commercialHubs(List.of(hub))
                .systemEconomies(List.of(SystemEconomy.createDefault("sol", "owner", 100000)
                        .withBudgetAtPopulation(1000, 100000)))
                .marketAccounts(List.of(new MarketAccount("hub", 0)))
                .planetaryBalanceSheets(List.of(PlanetaryBalanceSheet.createEmpty("earth", "sol", "owner").withUncollectedLocalCredits(1e6))).build();
    }
    private GameState municipal(GameState state) {
        var result = new PlanetaryMunicipalProcessor().processMunicipalFinances(state);
        return state.withPlanetaryBalanceSheets(result.balanceSheets()).withIndustryAccounts(result.industryAccounts());
    }
    private GameState apply(GameState state, MunicipalMaterialProcessor.Result result) {
        return state.withPlanetaryBalanceSheets(result.balanceSheets()).withCommercialHubs(result.commercialHubs()).withMarketAccounts(result.marketAccounts());
    }
    private Map<String, Double> elements(GameState state) {
        var result = new TreeMap<String, Double>();
        state.commercialHubs().forEach(h -> h.activeOrders().forEach((id, order) -> order.oreInventory().elementsKg(id, order.supplyKg())
                .forEach((e, kg) -> result.merge(e, kg, Double::sum))));
        state.planetaryBalanceSheets().forEach(s -> {
            var materials = s.municipalMaterials(); var inventories = new ArrayList<>(materials.sectorAssets().values());
            inventories.add(materials.recoveredStock());
            inventories.forEach(i -> i.lots().forEach(l -> l.assay().elementsKg(l.massKg()).forEach((e, kg) -> result.merge(e, kg, Double::sum))));
            materials.wasteElementsKg().forEach((e, kg) -> result.merge(e, kg, Double::sum));
        });
        return result;
    }
    private void assertElements(Map<String, Double> before, Map<String, Double> after) {
        var elements = new HashSet<>(before.keySet()); elements.addAll(after.keySet());
        elements.forEach(e -> assertEquals(before.getOrDefault(e, 0.0), after.getOrDefault(e, 0.0), 1e-6, e));
    }
}
