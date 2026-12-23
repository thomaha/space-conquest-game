package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MunicipalMaterialProcessorTest {
    private final MunicipalMaterialProcessor processor = new MunicipalMaterialProcessor();

    @Test void municipalReplacementMatchesFactoryShellAndEquipmentWear() {
        var stock = new OreInventory(List.of(
                new OreLot("precast_concrete", "shell", 3_652_500, OreAssay.standard("precast_concrete")),
                new OreLot("machinery", "equipment", 3_652_500, OreAssay.standard("machinery"))));
        var daily = MunicipalAssetReplacementDemand.bySector(Map.of("infrastructure", stock)).get("infrastructure");
        assertEquals(ConstructionMaterialMaintenance.dailyStructuralReplacementRequirements(
                Map.of("precast_concrete", 3_652_500.0)).get("precast_concrete"), daily.get("precast_concrete"), 1e-9);
        assertEquals(ConstructionMaterialMaintenance.dailyEquipmentReplacementRequirements(
                Map.of("machinery", 3_652_500.0)).get("machinery"), daily.get("machinery"), 1e-9);
        assertEquals(10 * daily.get("precast_concrete"), daily.get("machinery"), 1e-9);
    }

    @Test void smallStocksRetireWholeKilogramsAcrossDays() {
        var stock = new OreInventory(List.of(
                new OreLot("precast_concrete", "shell", 18_263, OreAssay.standard("precast_concrete"))));
        var assets = Map.of("infrastructure", stock);
        double total = 0;
        for (int turn = 1; turn <= 40; turn++) {
            double retired = MunicipalAssetReplacementDemand.bySector(assets, turn)
                    .get("infrastructure").get("precast_concrete");
            assertTrue(retired == 0 || retired == 1);
            total += retired;
        }
        assertEquals(10, total);
    }

    @Test void zeroSectorAllocationDoesNotBuyThatSectorsMaterials() {
        var initial = municipal(world(true, 1));
        var base = initial.systemEconomies().getFirst();
        var noEducation = new SystemEconomy(base.systemId(), base.empireId(), 0,
                base.lawAndOrderAllocation(), base.healthAndWelfareAllocation(),
                base.infrastructureAllocation(), base.planetaryMilitiasAllocation(),
                base.totalBudgetCredits(), base.accumulatedMilitiaInvestment(), base.educationLevel(),
                base.lawAndOrderLevel(), base.healthAndWelfareLevel(), base.infrastructureLevel(),
                base.planetaryMilitiaLevel(), base.employedTeachers(), base.employedScientists(),
                base.employedPolice(), base.employedMedicalWorkers(), base.employedEngineers(),
                base.employedTechnicians(), base.employedSoldiers(), base.recruitableSoldiers(),
                base.taxRate(), base.empireContributionRate(), base.budgetCreditsPerResident(),
                base.householdServiceRequirementShare());

        var result = processor.process(initial.withSystemEconomies(List.of(noEducation)));

        assertEquals(0, result.balanceSheets().getFirst().municipalMaterials()
                .serviceCoverage().get("education").purchasedCredits(), 1e-9);
    }

    @Test void publicAllocationsBuyLocalAssetsWithoutDoubleChargingAndRefundMissingSupplies() {
        var initial = world(true, 1); var charged = municipal(initial); var result = processor.process(charged);
        var sheet = result.balanceSheets().getFirst(); var materials = sheet.municipalMaterials();
        assertEquals(materials.serviceCoverage().values().stream()
                .mapToDouble(MunicipalMaterials.ServiceCoverage::purchasedCredits).sum(),
                materials.purchaseCredits(), 1e-8);
        assertEquals(materials.purchaseCredits(), result.marketAccounts().getFirst().unsettledSalesCredits(), 1e-8);
        assertEquals(charged.planetaryBalanceSheets().getFirst().uncollectedLocalCredits(), sheet.uncollectedLocalCredits(), 1e-8);
        assertEquals(1e6 + sheet.totalRevenueCredits() - sheet.totalExpenditureCredits(),
                sheet.uncollectedLocalCredits(), 1e-8);
        assertTrue(materials.purchasesKg().get("precast_concrete") > 0);
        assertTrue(materials.purchasesKg().get("construction_aggregate") > 0,
                "The infrastructure allocation should procure locally sourced road and rail aggregate.");
        assertTrue(materials.purchasesKg().get("sawn_timber") > 0);
        assertTrue(materials.recoveredStock().massKg("steel_scrap") > 0,
                "Wear on seeded public assets should create recoverable scrap.");
        assertEquals(MunicipalMaterialPolicy.load().sectors().keySet(), materials.sectorAssets().keySet());
        assertElements(elements(charged), elements(apply(charged, result)));
        var repeated = processor.process(apply(charged, result));
        assertEquals(result, repeated);
        var empty = world(false, 1); var emptyFinance = municipal(empty);
        var unavailable = processor.process(emptyFinance);
        assertEquals(0, unavailable.balanceSheets().getFirst().municipalMaterials().purchaseCredits());
        var unavailableSheet = unavailable.balanceSheets().getFirst();
        double unspentMaterials = unavailableSheet.municipalMaterials().serviceCoverage().values().stream()
                .mapToDouble(c -> c.requiredCredits() - c.purchasedCredits()).sum();
        assertEquals(emptyFinance.planetaryBalanceSheets().getFirst().publicSectorFundingCredits(),
                unavailableSheet.publicSectorFundingCredits() + unspentMaterials, 1e-8);
        assertEquals(emptyFinance.planetaryBalanceSheets().getFirst().uncollectedLocalCredits() + unspentMaterials,
                unavailableSheet.uncollectedLocalCredits(), 1e-8);
        assertTrue(unavailable.commercialHubs().stream().filter(h -> h.entityId().equals("earth"))
                .flatMap(h -> h.activeOrders().values().stream()).anyMatch(o -> o.demandKg() > 0));
    }

    @Test void debtBlockedReplacementFundingIsRefunded() {
        var financed = municipal(world(false, 1));
        var startingSheet = financed.planetaryBalanceSheets().getFirst();
        double desiredMaterialFunding = Math.max(0, startingSheet.publicSectorFundingCredits()
                - startingSheet.publicIndustrySubsidiesCredits());
        var indebtedSheet = startingSheet.withOutstandingDebt(
                Math.max(startingSheet.outstandingDebtCredits(), desiredMaterialFunding));
        var indebted = financed.withPlanetaryBalanceSheets(List.of(indebtedSheet));

        var settled = processor.process(indebted).balanceSheets().getFirst();

        assertEquals(0, settled.municipalMaterials().purchaseCredits(), 1e-8);
        assertEquals(startingSheet.publicIndustrySubsidiesCredits(), settled.publicSectorFundingCredits(), 1e-8,
                "Funding blocked by municipal debt must be returned instead of recorded as spent.");
        assertEquals(startingSheet.totalExpenditureCredits() - desiredMaterialFunding,
                settled.totalExpenditureCredits(), 1e-8);
    }

    @Test void infrastructureReplacementRestoresWearWithoutGrowingTheAssetBase() {
        var firstFinance = municipal(world(true, 1));
        var first = processor.process(firstFinance);
        var firstState = apply(firstFinance, first);
        double initialAggregate = firstState.planetaryBalanceSheets().getFirst().municipalMaterials()
                .sectorAssets().get("infrastructure").massKg("construction_aggregate");

        var nextDay = firstState.toBuilder().turn(2).build();
        var secondFinance = municipal(nextDay);
        var second = processor.process(secondFinance);
        var secondMaterials = second.balanceSheets().getFirst().municipalMaterials();
        double retainedAfterWear = initialAggregate - MunicipalAssetReplacementDemand.bySector(
                firstState.planetaryBalanceSheets().getFirst().municipalMaterials().sectorAssets(), 2)
                .get("infrastructure").get("construction_aggregate");
        double secondDayAggregate = secondMaterials.sectorAssets().get("infrastructure")
                .massKg("construction_aggregate");

        assertTrue(secondMaterials.purchasesKg().getOrDefault("construction_aggregate", 0.0) > 0,
                "The recurring infrastructure material appropriation should buy road and rail aggregate.");
        assertEquals(retainedAfterWear + secondMaterials.purchasesKg().getOrDefault("construction_aggregate", 0.0),
                secondDayAggregate, Math.max(1e-6, initialAggregate * 1e-10),
                "Replacement purchases should only restore the amount retired by wear.");
        assertTrue(secondDayAggregate <= initialAggregate + Math.max(1e-6, initialAggregate * 1e-10),
                "Routine replacement must not expand the infrastructure asset base.");
        assertEquals(secondMaterials.serviceCoverage().values().stream()
                .mapToDouble(MunicipalMaterials.ServiceCoverage::purchasedCredits).sum(),
                secondMaterials.purchaseCredits(), 1e-8);
        assertElements(elements(secondFinance), elements(apply(secondFinance, second)));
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

    @Test void publicServiceTransfersAreReservedBeforeMunicipalMaterialPurchases() {
        var charged = municipal(world(true, 1));
        var sheet = charged.planetaryBalanceSheets().getFirst();
        double serviceReservation = sheet.publicSectorFundingCredits() * 0.75;

        var result = processor.process(charged, null, Map.of(sheet.planetId(), serviceReservation));
        double materialPurchases = result.balanceSheets().getFirst().municipalMaterials().purchaseCredits();

        assertTrue(materialPurchases <= sheet.publicSectorFundingCredits() - serviceReservation + 1e-8);
        assertTrue(materialPurchases + serviceReservation <= sheet.publicSectorFundingCredits() + 1e-8);
    }

    @Test void infrastructureCreditsScaleTheConfiguredPhysicalMaterialMix() {
        var initial = municipal(world(true, 1));
        var result = processor.process(initial);
        var purchased = result.balanceSheets().getFirst().municipalMaterials();
        var stock = purchased.sectorAssets().get("infrastructure");
        var policy = MunicipalMaterialPolicy.load().sectors().get("infrastructure");
        var basket = policy.basket(List.of(), Set.of());
        assertEquals(1.5 * 775, basket.get("construction_aggregate"), 1e-9,
                "Road and rail aggregate use is 45% versus concrete's 30% share.");
        double scheduled = MunicipalAssetReplacementDemand.bySector(
                initial.planetaryBalanceSheets().getFirst().municipalMaterials().sectorAssets(), 1)
                .get("infrastructure").get("construction_aggregate");
        assertTrue(purchased.purchasesKg().get("construction_aggregate")
                        <= scheduled,
                "Routine purchases must not exceed infrastructure aggregate retired through wear.");
        assertTrue(purchased.serviceCoverage().get("infrastructure").purchasedCredits()
                        <= purchased.serviceCoverage().get("infrastructure").requiredCredits() + 1e-8,
                "Replacement spending must remain within the funded infrastructure requirement.");
    }

    @Test void retirementConservesAssaysRetainsUnfundedScrapAndSurvivesCurrentSaveReload() throws Exception {
        var firstFinance = municipal(world(true, 1));
        var first = processor.process(firstFinance); var state = apply(firstFinance, first);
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
        assertTrue(m.recoveredStock().massKg("construction_aggregate") > 0 || m.recyclingSalesCredits() > 0,
                "Recovered aggregate may be sold to meet the new infrastructure demand.");
        assertTrue(m.wasteElementsKg().values().stream().mapToDouble(Double::doubleValue).sum() > 0);
        var aggregate = m.recoveredStock();
        if (aggregate.massKg("construction_aggregate") > 0)
            assertTrue(aggregate.assay("construction_aggregate", aggregate.massKg("construction_aggregate"))
                    .massPercent().containsKey("Ca"));
        var after = apply(state, second); assertElements(elements(state), elements(after));
        var mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var save = SaveGame.fromGameState(after, "now", 1, "2100-01-01T00:00:00");
        var restored = mapper.readValue(mapper.writeValueAsBytes(save), SaveGame.class).toGameState(2, "RUNNING");
        assertEquals(after.planetaryBalanceSheets(), restored.planetaryBalanceSheets());
        var saleState = after.toBuilder().turn(3).marketAccounts(List.of(new MarketAccount("hub", 1e6))).build();
        // Isolate the sale from any refund of the previous day's unspent replacement appropriation.
        var sold = processor.process(saleState, null, Map.of("earth",
                saleState.planetaryBalanceSheets().getFirst().publicSectorFundingCredits()));
        var sale = sold.balanceSheets().getFirst().municipalMaterials().recyclingSalesCredits();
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
        var baselineCoverage = full.balanceSheets().getFirst().municipalMaterials().serviceCoverage();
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
            assertEquals(baselineCoverage.get(unaffected).fraction(), coverage.get(unaffected).fraction(), 1e-9);
        var next = municipal(world(true, 2)).withPlanetaryBalanceSheets(result.balanceSheets());
        var restored = processor.process(next);
        assertTrue(restored.balanceSheets().getFirst().municipalMaterials().purchaseCredits() > 0);
        var debt = supplied.withPlanetaryBalanceSheets(List.of(supplied.planetaryBalanceSheets().getFirst().withOutstandingDebt(1e6)));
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
                orders.put(id, new MarketOrder(id, supplied ? id.equals("construction_aggregate") ? 1e12 : 100000 : 0, 0, 1, 0))));
        var hub = new CommercialHub("hub", "earth", 0, 1e8, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 1, orders);
        return GameState.builder().turn(turn).solarSystems(List.of(system)).empires(List.of(empire)).commercialHubs(List.of(hub))
                .systemEconomies(List.of(SystemEconomy.createDefault("sol", "owner", 100000)
                        .withBudgetAtPopulation(1e6, 100000)))
                .marketAccounts(List.of(new MarketAccount("hub", 0)))
                .planetaryBalanceSheets(List.of(PlanetaryBalanceSheet.createEmpty("earth", "sol", "owner").withUncollectedLocalCredits(1e6))).build();
    }
    private GameState municipal(GameState state) {
        if (state.planetaryBalanceSheets().stream().allMatch(s -> s.municipalMaterials().sectorAssets().isEmpty())) {
            var opening = state.toBuilder().turn(0).build();
            var seeded = MunicipalLegacyAssetSeeder.seed(opening, state.planetaryBalanceSheets(),
                    GameStartScenario.PRE_SPACE_FLIGHT);
            state = state.withPlanetaryBalanceSheets(seeded);
        }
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
        elements.forEach(e -> {
            double expected = before.getOrDefault(e, 0.0), actual = after.getOrDefault(e, 0.0);
            assertEquals(expected, actual, Math.max(1e-6, Math.abs(expected) * 1e-12), e);
        });
    }
}
