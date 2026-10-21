package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.ToDoubleFunction;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** A bounded seven-day observation of the real Contemporary start, without replenishment or extra knowledge. */
class OpeningDemandAuditTest {
    private static final int DAYS = 7;

    @Test void contemporaryOpeningRecordsPaidDemandSupplySanitationAndCash() throws Exception {
        var initial = new GalaxyGenerator().generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var home = initial.solarSystems().getFirst().planets().stream().filter(p -> !p.populations().isEmpty())
                .max(Comparator.comparingLong(p -> p.populations().stream().mapToLong(Population::totalCount).sum())).orElseThrow();
        String body = home.id();
        var engine = new SpaceConquestEngine(42); engine.applyGameState(initial);
        var report = new StringBuilder("# Seven-day opening demand audit\n\n")
                .append("Recorded on 21 October 2026. Contemporary Terran start, two generated systems and no AI empires. ")
                .append("Seven ordinary daily ticks; no test-injected research, factories, material, cash or supply orders. Automatic investment remains active. ")
                .append("The world generator is not seeded; combat uses seed 42. These are observations from one generated opening, not an equilibrium claim.\n\n")
                .append("Population: ").append(home.populations().stream().mapToLong(Population::totalCount).sum())
                .append(". Body: `").append(body).append("`. Opening facilities: ")
                .append(initial.industrialFacilities().stream().filter(f -> body.equals(f.planetId())).count()).append(".\n\n")
                .append("| Day | Water met | Essential supplies met | Basic requirements met | Luxury requirements met | Sanitation | Uncollected wastewater kg | Household savings | Welfare today | Municipal debt | Local market cash |\n")
                .append("| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        var production = new TreeMap<String, Double>(); var sales = new TreeMap<String, Double>();
        var costs = new TreeMap<String, Double>(); var receipts = new TreeMap<String, Double>();
        var transfers = new TreeMap<String, Double>();
        var strata = new StringBuilder("\n## Daily household results by stratum\n\n")
                .append("Coverage and ownership are weighted by residents. Minimum subsistence and exposure counters identify shortages hidden by aggregate averages. Wages are net of income tax; spending includes electricity.\n\n")
                .append("| Day | Stratum | Residents | Minimum subsistence | Food met | Water met | Finer food met | Exclusive food met | Ordinary ownership | Luxury ownership | Savings | Net wages | Spending | Welfare | Maximum food shortage days | Maximum water shortage days | Deaths |\n")
                .append("| ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        var idle = new TreeMap<String, Integer>(); var reasons = new TreeMap<String, Integer>();
        var unmet = new TreeMap<String, Double>(); double purchasedWater = 0; double collectionReceipts = 0;
        var logger = org.apache.logging.log4j.LogManager.getLogger(SpaceConquestEngine.class);
        var oldLevel = logger.getLevel(); Configurator.setLevel(logger.getName(), Level.WARN);
        try {
            for (int day = 1; day <= DAYS; day++) {
                engine.stepTurn(); var state = engine.getGameState(); checkState(state);
                var accounts = state.householdAccounts().stream().filter(a -> body.equals(a.bodyId())).toList();
                recordStrata(strata, day, accounts);
                report.append(String.format(Locale.ROOT, "| %d | %.4f | %.4f | %.4f | %.4f | %.4f | %.2f | %.2f | %.2f | %.2f | %.2f |%n",
                        day, weighted(accounts, a -> a.water().fulfillment()), weighted(accounts, a -> a.wellbeing().materialCoverage()),
                        weighted(accounts, HouseholdAccount::secondaryNeedsMetFraction), weighted(accounts, HouseholdAccount::luxuryNeedsMetFraction),
                        weighted(accounts, a -> a.water().sanitationCoverage()), accounts.stream().mapToDouble(a ->
                                a.water().wastewater().massKg(HouseholdWaterPolicy.load().wastewaterMaterialId())).sum(),
                        accounts.stream().mapToDouble(HouseholdAccount::savingsCredits).sum(),
                        accounts.stream().mapToDouble(HouseholdAccount::welfareIncomeCredits).sum(),
                        state.planetaryBalanceSheets().stream().filter(s -> body.equals(s.planetId())).mapToDouble(PlanetaryBalanceSheet::outstandingDebtCredits).sum(),
                        state.marketAccounts().stream().filter(a -> a.hubId().equals(hub(state, body).id())).mapToDouble(MarketAccount::unsettledSalesCredits).sum()));
                accounts.forEach(a -> a.unmetBasicKg().forEach((id, kg) -> unmet.merge(id, kg, Double::sum)));
                purchasedWater += accounts.stream().mapToDouble(a -> a.water().purchasedKg()).sum();
                collectionReceipts += accounts.stream().mapToDouble(a -> a.water().salesCredits()).sum();
                recordIndustry(state, body, production, sales, costs, receipts, idle, reasons, transfers);
                state.industrialFacilities().stream().filter(f -> body.equals(f.planetId()) && f.applicationId().equals("household_sewage_containment"))
                        .forEach(f -> state.industryAccounts().stream().filter(a -> a.facilityId().equals(f.id())).findFirst().ifPresent(a ->
                                System.out.printf(Locale.ROOT, "Sanitation produced %.0f kg power %.0f wages %.0f subsidy %.0f cash %.0f%n",
                                        a.producedKg().getOrDefault("contained_domestic_effluent", 0.0), a.powerCostsCredits(),
                                        a.wageCostsCredits(), a.subsidyCredits(), a.operatingCashCredits())));
                System.out.printf(Locale.ROOT, "Opening demand day %d/%d: water %.4f sanitation %.4f%n", day, DAYS,
                        weighted(accounts, a -> a.water().fulfillment()), weighted(accounts, a -> a.water().sanitationCoverage()));
                assertEquals(1, weighted(accounts, a -> a.water().sanitationCoverage()), 1e-9,
                        "Funded basic containment must preserve sanitation during the bounded opening");
            }
        } finally { Configurator.setLevel(logger.getName(), oldLevel); }
        var closing = engine.getGameState();
        report.append("\nCumulative unmet basic kg: `").append(unmet).append("`. Purchased household water: ")
                .append(String.format(Locale.ROOT, "%.2f kg. Collection receipts: %.2f credits.%n", purchasedWater, collectionReceipts));
        report.append(strata);
        stocks(report, initial, closing, body, production, sales);
        openingPlan(report, initial, body);
        demandCapacity(report, closing, body, production);
        supplyQuotes(report, closing, body);
        foodAccess(report, closing, body);
        report.append("\n## Supplier operating observations\n\n")
                .append("Cumulative paid input, wage, electricity and maintenance expenses; sales receipts exclude reserve transfers. ")
                .append("No replacement-capital allowance or corporate tax is deducted in this table. Idle counts mean zero material production, including intentional stock pauses.\n\n")
                .append("| Application | Produced kg | Sold kg | Operating expenses | Sales receipts | Zero-output facility-days | Recorded operating transfers |\n")
                .append("| --- | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        costs.forEach((app, cost) -> report.append(String.format(Locale.ROOT, "| %s | %.2f | %.2f | %.2f | %.2f | %d | %.2f |%n", app,
                production.getOrDefault("app:" + app, 0.0), sales.getOrDefault("app:" + app, 0.0), cost,
                receipts.getOrDefault(app, 0.0), idle.getOrDefault(app, 0), transfers.getOrDefault(app, 0.0))));
        report.append("\nRecorded operating-plan reasons (facility-days): `").append(reasons).append("`.\n");
        report.append("\n## Interpretation limits\n\n")
                .append("Households begin with finite normal possessions; wear replacement and any later acquisition gaps remain paid local demand. ")
                .append("Seven days cannot establish long-term replacement affordability or supply-chain self-sufficiency. ")
                .append("Full basic coverage funded by welfare is not proof of household wage sufficiency or municipal fiscal sustainability. ")
                .append("Collected water is not treated water; research and installed paid treatment remain necessary. ")
                .append("Nonnegative inventory and cash checks are accounting invariants, not assertions that this opening is balanced.\n\n")
                .append("Reproduce with JDK 27: `mvn -pl engine -Dtest=OpeningDemandAuditTest test`. Output: `engine/target/opening-demand-audit.md`. ")
                .append("No full suite or longer simulation is included.\n");
        Files.createDirectories(Path.of("target")); Files.writeString(Path.of("target/opening-demand-audit.md"), report);
        assertEquals(DAYS, closing.turn() - initial.turn());
    }

    private void recordStrata(StringBuilder report, int day, List<HouseholdAccount> accounts) {
        var policy = HouseholdDemandPolicy.load(); var food = HouseholdNeedsPolicy.load();
        for (String stratum : List.of("basic", "comfortable", "affluent")) {
            var groups = accounts.stream().filter(a -> a.headcount() > 0 && policy.stratum(a.professionId()).equals(stratum)).toList();
            report.append(String.format(Locale.ROOT,
                    "| %d | %s | %d | %.6f | %.6f | %.6f | %.6f | %.6f | %.6f | %.6f | %.2f | %.2f | %.2f | %.2f | %d | %d | %d |%n",
                    day, stratum, groups.stream().mapToLong(HouseholdAccount::headcount).sum(),
                    groups.stream().mapToDouble(a -> a.wellbeing().subsistence().coverage()).min().orElse(1),
                    weighted(groups, a -> a.wellbeing().subsistence().foodCoverage()),
                    weighted(groups, a -> a.wellbeing().subsistence().waterCoverage()),
                    weighted(groups, a -> a.wellbeing().foodFulfillment().getOrDefault(food.basicFood().materialId(), 1.0)),
                    weighted(groups, a -> a.wellbeing().foodFulfillment().getOrDefault(food.luxuryFood().materialId(), 1.0)),
                    weighted(groups, a -> policy.fulfillment("consumer_goods", policy.needs(a.professionId(), a.headcount()).consumerKg(), a.durables())),
                    weighted(groups, a -> policy.fulfillment("luxury_goods", policy.needs(a.professionId(), a.headcount()).luxuryKg(), a.durables())),
                    groups.stream().mapToDouble(HouseholdAccount::savingsCredits).sum(),
                    groups.stream().mapToDouble(a -> a.wageIncomeCredits() - a.incomeTaxPaidCredits()).sum(),
                    groups.stream().mapToDouble(a -> a.marketSpendingCredits() + a.electricitySpendingCredits()).sum(),
                    groups.stream().mapToDouble(HouseholdAccount::welfareIncomeCredits).sum(),
                    groups.stream().mapToInt(a -> a.wellbeing().subsistence().foodShortageDays()).max().orElse(0),
                    groups.stream().mapToInt(a -> a.wellbeing().subsistence().waterShortageDays()).max().orElse(0),
                    groups.stream().mapToLong(a -> a.wellbeing().subsistence().deathsToday()).sum()));
        }
    }

    private void foodAccess(StringBuilder report, GameState state, String body) throws Exception {
        var owner = state.empires().stream().filter(e -> e.controlledSystemIds().contains(state.solarSystems().stream()
                .filter(s -> s.planets().stream().anyMatch(p -> p.id().equals(body))).findFirst().orElseThrow().id())).findFirst().orElseThrow();
        var catalog = DataModelLoader.loadTechnologies();
        report.append("\n## Food production access\n\n")
                .append("| Application | Known | Researchable now | Installed local facilities | Rated batches/day |\n")
                .append("| --- | --- | --- | ---: | ---: |\n");
        for (String app : List.of("industrial_soil_cultivation", "food_processing", "fine_food_preparation", "exclusive_food_preparation")) {
            var facilities = state.industrialFacilities().stream().filter(f -> body.equals(f.planetId()) && app.equals(f.applicationId())).toList();
            report.append(String.format(Locale.ROOT, "| %s | %s | %s | %d | %.4f |%n", app, owner.unlockedTechIds().contains(app),
                    com.spaceconquest.engine.technology.ApplicationProduction.canResearch(owner, app, true, catalog), facilities.size(),
                    facilities.stream().mapToDouble(f -> ProductionWork.quote(state, f, f.allocatedWorkers()).batchesPerDay()).sum()));
        }
    }

    private void openingPlan(StringBuilder report, GameState state, String body) {
        var definition = com.spaceconquest.engine.scenario.OpeningIndustryDefinition.load().getFirst();
        var home = state.solarSystems().stream().flatMap(s -> s.planets().stream())
                .filter(p -> p.id().equals(body)).findFirst().orElseThrow();
        var target = definition.householdTarget(HouseholdDemandPolicy.load().replacementResidents(body, home.populations()));
        var owner = state.empires().stream().filter(e -> e.id().equals(definition.empireId())).findFirst().orElseThrow();
        var facilities = state.industrialFacilities().stream().filter(f -> f.planetId().equals(body)).toList();
        var planned = facilities.stream().filter(f -> f.id().startsWith("opening:")).toList();
        double cash = state.industryAccounts().stream().filter(a -> planned.stream().anyMatch(f -> f.id().equals(a.facilityId())))
                .mapToDouble(IndustryAccount::operatingCashCredits).sum();
        double kwh = planned.stream().mapToDouble(f -> ProductionWork.nominalKw(f, f.allocatedWorkers()) * 24).sum();
        double generation = planned.stream().mapToDouble(f -> {
            var plant = PowerPlantCatalog.forFacility(f);
            return plant == null ? 0 : plant.kwPerTier() * GenerationCapacity.scale(f, plant, f.allocatedWorkers()) * 24;
        }).sum();
        report.append("\n## Opening production target and reserves\n\n")
                .append(String.format(Locale.ROOT, "Ordinary target: %.2f kg/day; luxury target: %.2f kg/day. ", target.consumerKg(), target.luxuryKg()))
                .append(String.format(Locale.ROOT, "District facility cash: %.2f credits. Local market cash: %.2f credits. Remaining treasury: %.2f credits.%n%n",
                        cash, state.marketAccounts().stream().filter(a -> a.hubId().equals(hub(state, body).id()))
                                .mapToDouble(MarketAccount::unsettledSalesCredits).sum(), owner.treasuryCredits()))
                .append(String.format(Locale.ROOT, "District rated industrial electricity: %.2f kWh/day; added generation: %.2f kWh/day. ", kwh, generation))
                .append("District assigned jobs: ").append(planned.stream().mapToLong(IndustrialFacility::allocatedWorkers).sum())
                .append(". All local assigned industry jobs: ").append(facilities.stream().mapToLong(IndustrialFacility::allocatedWorkers).sum())
                .append(". External input reserve days: `").append(new TreeMap<>(definition.externalReserveDays()))
                .append("`. These are finite startup buffers, not a sustained harvest guarantee.\n");
    }

    private void recordIndustry(GameState state, String body, Map<String, Double> production, Map<String, Double> sales,
            Map<String, Double> costs, Map<String, Double> receipts, Map<String, Integer> idle, Map<String, Integer> reasons, Map<String, Double> transfers) {
        var facilities = new HashMap<String, IndustrialFacility>();
        state.industrialFacilities().stream().filter(f -> body.equals(f.planetId())).forEach(f -> facilities.put(f.id(), f));
        for (var account : state.industryAccounts()) {
            var facility = facilities.get(account.facilityId()); if (facility == null) continue;
            String app = facility.applicationId();
            account.producedKg().forEach((id, kg) -> production.merge(id, kg, Double::sum));
            account.soldKg().forEach((id, kg) -> sales.merge(id, kg, Double::sum));
            production.merge("app:" + app, account.producedKg().values().stream().mapToDouble(Double::doubleValue).sum(), Double::sum);
            sales.merge("app:" + app, account.soldKg().values().stream().mapToDouble(Double::doubleValue).sum(), Double::sum);
            costs.merge(app, account.inputCostsCredits() + account.wageCostsCredits() + account.powerCostsCredits()
                    + account.maintenanceCostsCredits(), Double::sum);
            receipts.merge(app, account.salesCredits(), Double::sum);
            transfers.merge(app, account.subsidyCredits(), Double::sum);
            if (account.producedKg().isEmpty()) idle.merge(app, 1, Integer::sum);
            var decision = state.businessLedger().operatingDecisions().get(facility.id());
            if (decision != null) reasons.merge(app + ": " + decision.reason(), 1, Integer::sum);
        }
    }

    private void supplyQuotes(StringBuilder report, GameState state, String body) {
        var forecast = GridSupplyPricing.forecast(state);
        report.append("\n## Closing cost diagnostics\n\nGrid tariff credits/kWh: ")
                .append(forecast.tariffs().getOrDefault(body, 0.0)).append(".\n\n")
                .append("| Application | Assigned workers | Paid workers | Cash | Input expense today | Power expense today | Wage expense today | Rated batches/day | Allocated kWh |\n")
                .append("| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (var facility : state.industrialFacilities()) {
            if (!body.equals(facility.planetId()) || !List.of("consumer_goods_mfg", "industrial_surface_water_treatment", "household_sewage_containment",
                    "aluminum_refining", "bayer_alumina_refining", "carbon_anode_manufacturing", "cryolite_synthesis",
                    "copper_ore_mining", "copper_flotation", "copper_smelting", "copper_refining", "copper_water_recovery",
                    "hydrogen_fluoride_production", "fluorite_extraction", "water_electrolysis", "polysilicon_refining",
                    "food_processing", "fine_food_preparation", "exclusive_food_preparation").contains(facility.applicationId())) continue;
            var account = state.industryAccounts().stream().filter(a -> a.facilityId().equals(facility.id())).findFirst().orElseThrow();
            report.append(String.format(Locale.ROOT, "| %s | %d | %d | %.2f | %.2f | %.2f | %.2f | %.4f | %.2f |%n",
                    facility.applicationId(), facility.allocatedWorkers(), account.paidWorkers(), com.spaceconquest.engine.market.FacilitySupplyPricing.cash(state, facility),
                    account.inputCostsCredits(), account.powerCostsCredits(), account.wageCostsCredits(),
                    ProductionWork.quote(state, facility, facility.allocatedWorkers()).batchesPerDay(), forecast.productionEnergyKwh().getOrDefault(facility.id(), 0.0)));
        }
        report.append("\nFinite closing offers (not guaranteed sales):\n\n");
        com.spaceconquest.engine.market.FacilitySupplyPricing.offers(state, hub(state, body), forecast.tariffs().getOrDefault(body, .02), forecast.productionEnergyKwh())
                .stream().filter(o -> List.of("purified_water", "consumer_goods", "refined_aluminum", "alumina", "carbon_anodes", "cryolite",
                        "refined_copper", "copper_concentrate", "blister_copper", "copper_ore", "fluoride_tailings", "caustic_soda",
                        "hydrogen_fluoride", "fluorite", "oxygen_gas", "hydrogen_gas", "copper_process_water").contains(o.materialId()))
                .forEach(o -> report.append(String.format(Locale.ROOT, "- %s from `%s`: %.2f kg/day at %.4f credits/kg; operating cost %.2f and daily capital reserve %.2f.%n",
                        o.materialId(), o.supplierId(), o.quantityKg(), o.retailPricePerKg(), o.operatingCosts(), o.capitalReserve())));
        report.append("\nConsumer assembly input prices per kg: ");
        IndustryRecipeCatalog.find("consumer_goods_mfg").inputsKg().keySet().stream().sorted().forEach(id -> {
            var order = hub(state, body).activeOrders().get(id);
            report.append(id).append('=').append(order == null ? "unavailable" : order.pricePerKg()).append("; ");
        });
        report.append('\n');
        report.append("\nCopper and electrolyte input prices per batch:\n\n");
        for (String app : List.of("copper_flotation", "copper_smelting", "copper_refining", "cryolite_synthesis", "hydrogen_fluoride_production", "water_electrolysis", "copper_water_recovery")) {
            report.append("- ").append(app).append(": ");
            IndustryRecipeCatalog.find(app).inputsKg().forEach((id, kg) -> {
                var order = hub(state, body).activeOrders().get(id);
                report.append(id).append(" kg=").append(kg).append(" price=").append(order == null ? "unavailable" : order.pricePerKg()).append("; ");
            });
            report.append('\n');
        }
        report.append("\nAluminum electrolysis inputs: ");
        IndustryRecipeCatalog.find("aluminum_refining").inputsKg().forEach((id, kg) -> {
            var order = hub(state, body).activeOrders().get(id);
            report.append(id).append(" batch kg=").append(kg).append(" price=").append(order == null ? "unavailable" : order.pricePerKg()).append("; ");
        });
        report.append('\n');
    }

    private void stocks(StringBuilder report, GameState initial, GameState closing, String body,
                        Map<String, Double> production, Map<String, Double> sales) {
        report.append("\n## Local commodity observations\n\n")
                .append("Production and market sales are cumulative across local facilities. Stock is hub inventory only; unsold producer stock remains separate.\n\n")
                .append("| Commodity | Opening stock kg | Closing stock kg | Closing demand kg/day | Closing price | Produced kg | Sold kg |\n")
                .append("| --- | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (String id : List.of("purified_water", "household_wastewater", "reclaimed_household_water", "food_matrix", "fine_food", "exclusive_food", "consumer_goods",
                "luxury_goods", "refined_aluminum", "alumina", "carbon_anodes", "cryolite", "refined_copper", "blister_copper",
                "copper_concentrate", "copper_ore", "caustic_soda", "fluoride_tailings", "industrial_glass", "tin_copper_solder",
                "bio_polymers", "activated_carbon", "hydrated_lime", "precious_metal_contacts", "refined_rare_earths", "nitrates",
                "hydrogen_fluoride", "fluorite", "oxygen_gas", "hydrogen_gas", "copper_process_water")) {
            var first = hub(initial, body).activeOrders().getOrDefault(id, new MarketOrder(id, 0, 0, 0, 0));
            var last = hub(closing, body).activeOrders().getOrDefault(id, new MarketOrder(id, 0, 0, 0, 0));
            report.append(String.format(Locale.ROOT, "| %s | %.2f | %.2f | %.2f | %.4f | %.2f | %.2f |%n", id,
                    first.supplyKg(), last.supplyKg(), last.demandKg(), last.pricePerKg(),
                    production.getOrDefault(id, 0.0), sales.getOrDefault(id, 0.0)));
        }
    }

    private void demandCapacity(StringBuilder report, GameState state, String body, Map<String, Double> production) {
        var home = state.solarSystems().stream().flatMap(s -> s.planets().stream()).filter(p -> p.id().equals(body)).findFirst().orElseThrow();
        var policy = HouseholdDemandPolicy.load();
        var desired = policy.residents(body, "", home.populations(), state.householdAccounts());
        var replacement = policy.replacementResidents(body, home.populations());
        var recipe = IndustryRecipeCatalog.find("consumer_goods_mfg");
        double output = recipe.outputsKg().get("consumer_goods");
        double capacity = state.industrialFacilities().stream().filter(f -> f.planetId().equals(body) && f.applicationId().equals(recipe.applicationId()))
                .mapToDouble(f -> ProductionWork.quote(state, f, f.allocatedWorkers()).batchesPerDay() * output).sum();
        report.append("\n## Consumer demand and supplier capacity\n\n")
                .append(String.format(Locale.ROOT, "Closing household acquisition request: %.2f kg/day. Balanced starting-strata replacement reference: %.2f kg/day. Installed assembly capacity: %.2f kg/day. Market demand also includes industrial inputs and stock replenishment.%n%n",
                        desired.consumerKg(), replacement.consumerKg(), capacity))
                .append(String.format(Locale.ROOT, "Luxury household request: %.2f kg/day. Luxury replacement reference: %.2f kg/day.%n%n",
                        desired.luxuryKg(), replacement.luxuryKg()))
                .append("Supplier nameplate assumes configured crews and available research rather than funded inputs or electricity. Actual output is the seven-day average. Other local consumers compete for the same supply.\n\n")
                .append("| Assembly input | Required at full assembly kg/day | Local supplier nameplate kg/day | Actual kg/day | Equivalent consumer goods from actual input kg/day |\n")
                .append("| --- | ---: | ---: | ---: | ---: |\n");
        recipe.inputsKg().forEach((id, kg) -> {
            double supplied = state.industrialFacilities().stream().filter(f -> f.planetId().equals(body)).mapToDouble(f -> {
                var r = IndustryRecipeCatalog.forFacility(state, f);
                return r == null ? 0 : r.outputsKg().getOrDefault(id, 0.0) * ProductionWork.quote(state, f, f.allocatedWorkers()).batchesPerDay();
            }).sum();
            double actual = production.getOrDefault(id, 0.0) / DAYS;
            report.append(String.format(Locale.ROOT, "| %s | %.2f | %.2f | %.2f | %.2f |%n", id, kg * capacity / output,
                    supplied, actual, actual * output / kg));
        });
    }

    private void checkState(GameState state) {
        for (var hub : state.commercialHubs()) {
            double total = hub.activeOrders().values().stream().mapToDouble(MarketOrder::supplyKg).sum();
            assertEquals(total, hub.currentStoredWeightKg(), Math.max(.01, total * 1e-6), hub.id());
            assertTrue(total <= hub.storageCapacityKg() + .01, hub.id());
            hub.activeOrders().values().forEach(o -> assertTrue(Double.isFinite(o.supplyKg()) && o.supplyKg() >= 0));
        }
        state.corporations().forEach(c -> assertTrue(Double.isFinite(c.liquidCapitalReserves()) && c.liquidCapitalReserves() >= 0));
        state.marketAccounts().forEach(a -> assertTrue(Double.isFinite(a.unsettledSalesCredits()) && a.unsettledSalesCredits() >= 0));
        state.householdAccounts().forEach(a -> assertTrue(Double.isFinite(a.savingsCredits()) && a.savingsCredits() >= 0));
        state.geologicalDeposits().forEach(d -> assertTrue(d.remainingVolumeKg() >= 0 && d.remainingVolumeKg() <= d.initialVolumeKg()));
    }

    private CommercialHub hub(GameState state, String body) {
        return state.commercialHubs().stream().filter(h -> body.equals(h.entityId())).findFirst().orElseThrow();
    }
    private double weighted(List<HouseholdAccount> accounts, ToDoubleFunction<HouseholdAccount> metric) {
        long people = accounts.stream().mapToLong(HouseholdAccount::headcount).sum();
        return people == 0 ? 1 : accounts.stream().mapToDouble(a -> a.headcount() * metric.applyAsDouble(a)).sum() / people;
    }
}
