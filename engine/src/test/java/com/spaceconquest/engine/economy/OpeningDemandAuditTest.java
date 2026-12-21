package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.MarketProcessor;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import java.util.function.ToDoubleFunction;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** A bounded opening observation of the Contemporary start, without replenishment or extra knowledge. */
class OpeningDemandAuditTest {
    private static final int DAYS = Integer.getInteger("openingDemandAudit.days", 40);
    private static final int SYSTEMS = Integer.getInteger("openingDemandAudit.systems", 2);
    private static final long WORLD_SEED = Long.getLong("openingDemandAudit.seed", 42L);
    private static final int PUBLIC_PROFIT_AUDIT_DAY = Integer.getInteger("openingDemandAudit.publicProfitAuditDay", 0);

    private double[] parsePersonalTaxRates(String value) {
        if (value.isBlank()) return null;
        String[] parts = value.split(",");
        if (parts.length != 3) throw new IllegalArgumentException(
                "openingDemandAudit.personalTaxRates must contain basic,middle,affluent rates");
        return java.util.Arrays.stream(parts).mapToDouble(Double::parseDouble).toArray();
    }

    @Test void reportsFiscalSensitivityToIncomeTaxSlider() throws Exception {
        var initial = new GalaxyGenerator(WORLD_SEED).generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        System.out.println("One-day tax sensitivity: rate | income tax | total revenue | expenditure | net balance");
        double priorHouseholdTax = 0.0;
        for (double rate : List.of(0.20, 0.30, 0.40, 0.50)) {
            var economies = initial.systemEconomies().stream()
                    .map(value -> value.withPersonalTaxRates(rate, rate, rate)).toList();
            var engine = new SpaceConquestEngine(WORLD_SEED);
            engine.applyGameState(initial.withSystemEconomies(economies));
            engine.stepTurn();
            var state = engine.getGameState();
            var sheet = state.planetaryBalanceSheets().stream()
                    .filter(value -> initial.solarSystems().getFirst().planets().stream()
                            .anyMatch(planet -> planet.id().equals(value.planetId()) && !planet.populations().isEmpty()))
                    .max(Comparator.comparingDouble(PlanetaryBalanceSheet::grossPlanetaryProduct)).orElseThrow();
            double householdTax = state.householdAccounts().stream()
                    .filter(account -> account.bodyId().equals(sheet.planetId()))
                    .mapToDouble(HouseholdAccount::incomeTaxPaidCredits).sum();
            double householdWages = state.householdAccounts().stream()
                    .filter(account -> account.bodyId().equals(sheet.planetId()))
                    .mapToDouble(HouseholdAccount::wageIncomeCredits).sum();
            System.out.printf(Locale.ROOT, "%.0f%% | %.2f | %.2f | %.2f | %.2f | household tax %.2f wages %.2f%n", rate * 100,
                    sheet.incomeTaxRevenue(), sheet.totalRevenueCredits(), sheet.totalExpenditureCredits(),
                    sheet.netBalanceCredits(), householdTax, householdWages);
            assertTrue(sheet.incomeTaxRevenue() >= 0.0);
            assertTrue(householdTax > priorHouseholdTax, "Higher tax rates should collect more household tax");
            assertEquals(householdTax, sheet.incomeTaxRevenue(), 0.01,
                    "Municipal tax revenue should match household withholding");
            priorHouseholdTax = householdTax;
        }
    }

    @Test void contemporaryOpeningRecordsPaidDemandSupplySanitationAndCash() throws Exception {
        var generated = new GalaxyGenerator(WORLD_SEED).generateGameState(SYSTEMS, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        assertOpeningIndustryHasPaidPayroll(generated, generated.solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty())
                .max(Comparator.comparingLong(planet -> planet.populations().stream()
                        .mapToLong(Population::totalCount).sum())).orElseThrow().id());
        boolean zeroPersonalTax = Boolean.getBoolean("openingDemandAudit.zeroPersonalTax");
        String taxRatesOverride = System.getProperty("openingDemandAudit.personalTaxRates", "").trim();
        double[] overrideRates = parsePersonalTaxRates(taxRatesOverride);
        var initial = zeroPersonalTax || overrideRates != null ? generated.withSystemEconomies(
                generated.systemEconomies().stream().map(economy -> zeroPersonalTax
                        ? economy.withPersonalTaxRates(0.0, 0.0, 0.0)
                        : economy.withPersonalTaxRates(overrideRates[0], overrideRates[1], overrideRates[2])).toList())
                : generated;
        String taxDescription = zeroPersonalTax ? "personal income tax disabled for cash-flow isolation"
                : overrideRates == null ? "scenario-default progressive personal taxes (10% / 20% / 30%)"
                : String.format(Locale.ROOT, "custom progressive personal taxes (%.0f%% / %.0f%% / %.0f%%)",
                        overrideRates[0] * 100, overrideRates[1] * 100, overrideRates[2] * 100);
        var home = initial.solarSystems().getFirst().planets().stream().filter(p -> !p.populations().isEmpty())
                .max(Comparator.comparingLong(p -> p.populations().stream().mapToLong(Population::totalCount).sum())).orElseThrow();
        String body = home.id();
        var openingMunicipalAssetMass = municipalAssetMassBySector(initial, body);
        var openingMarketAccount = initial.marketAccounts().stream()
                .filter(account -> account.hubId().equals(hub(initial, body).id())).findFirst().orElseThrow();
        assertEquals(openingMarketAccount.unsettledSalesCredits(),
                openingMarketAccount.targetOperatingCapitalCredits(), 0.01,
                "Opening industry capital assigned to the hub must be retained as its operating target");
        var engine = new SpaceConquestEngine(WORLD_SEED); engine.applyGameState(initial);
        var openingConsumerFactory = initial.industrialFacilities().stream().filter(f -> body.equals(f.planetId())
                && f.applicationId().equals("consumer_goods_mfg")).findFirst().orElse(null);
        var openingConsumerAccount = openingConsumerFactory == null ? IndustryAccount.empty("consumer_goods_mfg")
                : initial.industryAccounts().stream().filter(a -> a.facilityId().equals(openingConsumerFactory.id()))
                .findFirst().orElse(IndustryAccount.empty(openingConsumerFactory.id()));
        System.out.printf(Locale.ROOT, "Consumer goods opening operating cash %.2f; input buffer kg %s%n",
                openingConsumerAccount.operatingCashCredits(), openingConsumerAccount.inputStockKg());
        var report = new StringBuilder("# ").append(DAYS).append("-day opening demand audit\n\n")
                .append("Recorded on ").append(LocalDate.now()).append(". Contemporary Terran start, ")
                .append(SYSTEMS).append(" generated systems and no AI empires. ")
                .append(DAYS).append(" ordinary daily ticks with ")
                .append(taxDescription)
                .append("; no test-injected research, factories, material, cash or supply orders. Automatic investment remains active. ")
                .append("World and combat use seed ").append(WORLD_SEED)
                .append(". These are observations from one reproducible generated opening, not an equilibrium claim.\n\n")
                .append("Population: ").append(home.populations().stream().mapToLong(Population::totalCount).sum())
                .append(". Body: `").append(body).append("`. Opening facilities: ")
                .append(initial.industrialFacilities().stream().filter(f -> body.equals(f.planetId())).count()).append(".\n\n")
                .append("| Day | Water met | Essential supplies met | Basic requirements met | Luxury requirements met | Sanitation | Uncollected wastewater kg | Household savings | Welfare today | Income tax | Corporate tax | Docking fees | Total revenue | Public funding | State-industry subsidy | Municipal material purchases | Public budget requirement | Public wages | Welfare expense | Infrastructure upkeep | Total expenditure | Net balance | Municipal debt | Empire transfer | Local market cash | Demand-backed market debt |\n")
                .append("| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        var production = new TreeMap<String, Double>(); var sales = new TreeMap<String, Double>();
        var costs = new TreeMap<String, Double>(); var receipts = new TreeMap<String, Double>();
        var inputCosts = new TreeMap<String, Double>(); var wageCosts = new TreeMap<String, Double>();
        var powerCosts = new TreeMap<String, Double>(); var maintenanceCosts = new TreeMap<String, Double>();
        var serviceAndFreightCosts = new TreeMap<String, Double>();
        var transfers = new TreeMap<String, Double>();
        var paidWorkerDays = new TreeMap<String, Long>();
        var artisanActivityWorkerDays = new TreeMap<String, Long>();
        long[] artisanWorkerDays = {0};
        double[] artisanEffectiveWorkerDays = {0};
        var powerReport = new StringBuilder("\n## Grid balance checkpoints\n\n")
                .append("Actual power-grid readings from the selected homeworld.\n\n")
                .append("| Day | Generation kW | Demand kW | Tariff credits/kWh | Household electricity credits | Plant receipts credits | Net kW | Stored kWh | Brownout |\n")
                .append("| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |\n");
        var foodPriceReport = new StringBuilder("\n## Food price formation by day\n\n")
                .append("End-of-day stock, posted demand and recorded paid withdrawals alongside supplier-held output. Stock days use posted demand; withdrawal averages are observed hub stock decreases over the preceding 30 completed days.\n\n")
                .append("| Day | Commodity | Market stock kg | Supplier-held output kg | Order demand kg/day | Paid withdrawal kg/day (30-day avg) | Observed days | Stockout days | Stock days | Reference price | Posted price | Price/reference |\n")
                .append("| ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        var copperReport = new StringBuilder("\n## Copper price and line-cost checkpoints\n\n")
                .append("Market prices and current-day facility account flows at selected checkpoints. Line costs divide same-day recorded costs by same-day total produced mass; this helps separate startup price spikes from persistent conversion losses.\n\n")
                .append("| Day | Commodity | Market stock kg | Demand kg/day | Price / kg |\n")
                .append("| ---: | --- | ---: | ---: | ---: |\n");
        var copperLineReport = new StringBuilder("\n| Day | Application | Paid workers | Produced kg | Sold kg | Input cost | Wages | Power | Receipts | Unsold output kg | Cost / produced kg | Receipts / sold kg |\n")
                .append("| ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        var cashReport = new StringBuilder("\n## Cash location checkpoints\n\n")
                .append("Cash balances are stocks, not daily flows. Market account cash is the hub's available trading balance; municipal and demand-backed market debt are liabilities.\n\n")
                .append("| Day | Households | Market account cash | Market working target | Market owner | Industry operating cash | Municipal reserves | Corporations | Empire treasuries | Business reserves | Market debt | Municipal debt |\n")
                .append("| ---: | ---: | ---: | ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        var serviceReport = new StringBuilder("\n## Service-sector capacity and settlement\n\n")
                .append("Paid service workers, demand, delivery and direct buyer receipts are observed simulation data. No workforce quota is inferred from the global employment reference.\n\n")
                .append("| Day | Resident need | Baseline need | Total need | Delivered | Coverage | Paid service workers | Household receipts | Public receipts | Factory receipts | Payroll | Input costs |\n")
                .append("| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        var serviceCategoryReport = new StringBuilder(ServiceCategoryAudit.header());
        var strata = new StringBuilder("\n## Daily household results by stratum\n\n")
                .append("Coverage and ownership are weighted by residents. Minimum subsistence and exposure counters identify shortages hidden by aggregate averages. Net wages are after tax; artisans are self-employed and their cash income comes from realized sales. ‘No recorded job’ includes both estimated unemployed workers and people outside the labor force. Unpaid domestic work and other inactive statuses are estimates from the global participation reference, not separately simulated activities. Service coverage excludes passenger transport because the service-need benchmark excludes it too.\n\n")
                .append("| Day | Household class | Residents | Working age | Public workers | Industry workers | Service workers | Artisan workers | Assigned workers | No recorded job | Est. unemployed | Outside labor force | Est. unpaid domestic | Other outside labor force | Unemployment pressure | Minimum subsistence | Food met | Water met | Animal-source food met | Finer food met | Exclusive food met | Ordinary ownership | Luxury ownership | Savings | Net wages | Artisan income | Welfare | Market spending | Household services | Transport | Electricity | Total spending | Service need | Service paid | Service paid / need | Maximum food shortage days | Maximum water shortage days | Deaths |\n")
                .append("| ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        var durableStockReport = new StringBuilder("\n## Household durable stock versus target\n\n")
                .append("Raw held mass is compared with the current stratum target before the satisfaction value is clamped. Ratios above 1 show how much stock can suppress replacement purchases.\n\n")
                .append("| Day | Household class | Residents | Consumer goods held kg | Consumer target kg | Held / target | Luxury goods held kg | Luxury target kg | Held / target |\n")
                .append("| ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        appendDurableStockCheckpoint(durableStockReport, 0, initial, body);
        var incomeStrata = new StringBuilder("\n## Household income classification observations\n\n")
                .append("The run rate extrapolates observed disposable income to 30 days; sample days show how much history supports it. Normal income tiers change only after a complete monthly window; artisans remain in their separate class.\n\n")
                .append("| Day | Household class | Residents in class | Residents with income samples | Weighted 30-day income run rate, credits per resident | Weighted observed sample days |\n")
                .append("| ---: | --- | ---: | ---: | ---: | ---: |\n");
        var professionStrata = new StringBuilder("\n## Household profession and income-tier checkpoints\n\n")
                .append("This shows whether a profession's residents remain separated by income tier through job changes and monthly reviews.\n\n")
                .append("| Day | Profession | Income tier | Residents | Observed days | 30-day income run rate per resident | Last recorded turn |\n")
                .append("| ---: | --- | --- | ---: | ---: | ---: | ---: |\n");
        var idle = new TreeMap<String, Integer>(); var reasons = new TreeMap<String, Integer>();
        var continuityAudit = new ProductionContinuityAudit();
        var unmet = new TreeMap<String, Double>(); double purchasedWater = 0; double collectionReceipts = 0;
        var logger = org.apache.logging.log4j.LogManager.getLogger(SpaceConquestEngine.class);
        var oldLevel = logger.getLevel(); Configurator.setLevel(logger.getName(), Level.WARN);
        try {
            for (int day = 1; day <= DAYS; day++) {
                engine.stepTurn(); var state = engine.getGameState(); checkState(state);
                if (day == PUBLIC_PROFIT_AUDIT_DAY) printPublicProfitAudit(state, body, day);
                if (day <= 8) assertEarlyNaphthaPriceStable(state, body);
                assertHubSurplusWasSettled(state, body);
                if (List.of(1, 10, 20, 30, 35, 40).contains(day))
                    printAnimalSupplyCheckpoint(state, body, day);
                if (day == 1) assertPrimarySupplyReady(state, body);
                if (List.of(1, 10, 30, 45, 60, DAYS).contains(day))
                    System.out.printf(Locale.ROOT, "Market credit day %d: %s%n", day,
                            marketCreditFlows(state, body));
                appendPowerObservation(powerReport, day, state, body);
                appendFoodPriceObservation(foodPriceReport, day, state, body);
                if (List.of(1, 10, 30, 60, 90, DAYS).contains(day))
                    appendCopperObservation(copperReport, copperLineReport, day, state, body);
                if (List.of(1, 30, 40, 60, 100, 365, DAYS).contains(day)) {
                    appendCashObservation(cashReport, day, state, body);
                }
                var accounts = state.householdAccounts().stream().filter(a -> body.equals(a.bodyId())).toList();
                if (day == 1 || day == 40 || day == 100 || day == DAYS)
                    appendDurableStockCheckpoint(durableStockReport, day, state, body);
                var municipal = state.planetaryBalanceSheets().stream()
                        .filter(sheet -> body.equals(sheet.planetId())).findFirst().orElseThrow();
                assertNoUnorderedMunicipalExpansion(openingMunicipalAssetMass, municipal);
                double householdIncomeTax = accounts.stream()
                        .mapToDouble(HouseholdAccount::incomeTaxPaidCredits).sum();
                assertEquals(householdIncomeTax, municipal.incomeTaxRevenue(), 0.01,
                        "Municipal income-tax revenue must match household withholding");
                recordStrata(strata, day, state.turn(), accounts, state.systemEconomies());
                recordIncomeStrata(incomeStrata, day, accounts);
                if (List.of(1, 2, 20, 30, 40, DAYS).contains(day))
                    recordProfessionStrata(professionStrata, day, accounts);
                double publicBudget = state.systemEconomies().stream()
                        .filter(value -> value.systemId().equals(municipal.systemId())
                                && value.empireId().equals(municipal.empireId()))
                        .mapToDouble(value -> value.budget(state)).findFirst().orElse(0.0);
                if (List.of(1, 2, 3, 5, 10).contains(day)) {
                    var economy = state.systemEconomies().stream()
                            .filter(value -> value.systemId().equals(municipal.systemId())
                                    && value.empireId().equals(municipal.empireId())).findFirst().orElseThrow();
                    var requirement = PublicSectorBudgetRequirements.forSystem(state, municipal.systemId(),
                            municipal.empireId(), SystemEconomyPopulation.count(state, municipal.systemId()),
                            economy.householdServiceRequirementShare());
                    var replacement = MunicipalAssetReplacementDemand.bySector(
                            municipal.municipalMaterials().sectorAssets());
                    double transport = PlanetaryTransportPolicy.publicTransportCostPerResidentDay(body,
                            state.commercialHubs(), economy.publicTransportShare(), economy.transportBiofuelShare())
                            * SystemEconomyPopulation.count(state, municipal.systemId());
                    System.out.printf(Locale.ROOT, "Public budget day %d: education %.2f law %.2f health %.2f welfare %.2f services %.2f infrastructure %.2f militia %.2f; asset replacement E/L/H/I/M %.2f/%.2f/%.2f/%.2f/%.2f transport %.2f; asset mass E/L/H/I/M %.2f/%.2f/%.2f/%.2f/%.2f; main replacement costs E/H/I: %s | %s | %s; subsidy %.2f materialPurchase %.2f%n",
                            day, requirement.education(), requirement.lawAndOrder(), requirement.healthServices(),
                            requirement.welfare(), requirement.publicServices(), requirement.infrastructure(),
                            requirement.planetaryMilitias(),
                            MunicipalAssetReplacementDemand.cost(state, body, replacement.getOrDefault("education", Map.of())),
                            MunicipalAssetReplacementDemand.cost(state, body, replacement.getOrDefault("law", Map.of())),
                            MunicipalAssetReplacementDemand.cost(state, body, replacement.getOrDefault("health", Map.of())),
                            MunicipalAssetReplacementDemand.cost(state, body, replacement.getOrDefault("infrastructure", Map.of())),
                            MunicipalAssetReplacementDemand.cost(state, body, replacement.getOrDefault("militia", Map.of())),
                            transport,
                            inventoryMass(municipal, "education"), inventoryMass(municipal, "law"),
                            inventoryMass(municipal, "health"), inventoryMass(municipal, "infrastructure"),
                            inventoryMass(municipal, "militia"), replacementCostDrivers(state, body,
                                    replacement.getOrDefault("education", Map.of())), replacementCostDrivers(state, body,
                                    replacement.getOrDefault("health", Map.of())), replacementCostDrivers(state, body,
                                    replacement.getOrDefault("infrastructure", Map.of())), municipal.publicIndustrySubsidiesCredits(),
                            municipal.municipalMaterials().purchaseCredits());
                }
                report.append(String.format(Locale.ROOT, "| %d | %.4f | %.4f | %.4f | %.4f | %.4f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f |%n",
                        day, weighted(accounts, a -> a.water().fulfillment()), weighted(accounts, a -> a.wellbeing().materialCoverage()),
                        weighted(accounts, HouseholdAccount::secondaryNeedsMetFraction), weighted(accounts, HouseholdAccount::luxuryNeedsMetFraction),
                        weighted(accounts, a -> a.water().sanitationCoverage()), accounts.stream().mapToDouble(a ->
                                a.water().wastewater().massKg(HouseholdWaterPolicy.load().wastewaterMaterialId())).sum(),
                        accounts.stream().mapToDouble(HouseholdAccount::savingsCredits).sum(),
                        accounts.stream().mapToDouble(HouseholdAccount::welfareIncomeCredits).sum(),
                        municipal.incomeTaxRevenue(), municipal.corporateProfitTaxRevenue(), municipal.dockingFeeRevenue(),
                        municipal.totalRevenueCredits(), municipal.publicSectorFundingCredits(), municipal.publicIndustrySubsidiesCredits(),
                        municipal.municipalMaterials().purchaseCredits(), publicBudget, municipal.workforceSalaries(),
                        municipal.publicWelfareExpenditures(), municipal.infrastructureUpkeepCosts(),
                        municipal.totalExpenditureCredits(), municipal.netBalanceCredits(), municipal.outstandingDebtCredits(),
                        municipal.empireTransferCredits(),
                        state.marketAccounts().stream().filter(a -> a.hubId().equals(hub(state, body).id())).mapToDouble(MarketAccount::unsettledSalesCredits).sum(),
                        state.marketAccounts().stream().filter(a -> a.hubId().equals(hub(state, body).id())).mapToDouble(MarketAccount::demandBackedCreditDebtCredits).sum()));
                accounts.forEach(a -> a.unmetBasicKg().forEach((id, kg) -> unmet.merge(id, kg, Double::sum)));
                purchasedWater += accounts.stream().mapToDouble(a -> a.water().purchasedKg()).sum();
                collectionReceipts += accounts.stream().mapToDouble(a -> a.water().salesCredits()).sum();
                recordIndustry(state, body, production, sales, costs, inputCosts, wageCosts, powerCosts,
                        maintenanceCosts, serviceAndFreightCosts, receipts, idle, reasons, transfers);
                continuityAudit.record(state, body);
                recordPaidWorkerDays(state, body, paidWorkerDays);
                recordArtisanWorkerDays(state, body, artisanActivityWorkerDays, artisanWorkerDays,
                        artisanEffectiveWorkerDays);
                state.industrialFacilities().stream().filter(f -> body.equals(f.planetId()) && f.applicationId().equals("household_sewage_containment"))
                        .forEach(f -> state.industryAccounts().stream().filter(a -> a.facilityId().equals(f.id())).findFirst().ifPresent(a ->
                                System.out.printf(Locale.ROOT, "Sanitation produced %.0f kg power %.0f wages %.0f subsidy %.0f cash %.0f%n",
                                        a.producedKg().getOrDefault("contained_domestic_effluent", 0.0), a.powerCostsCredits(),
                                        a.wageCostsCredits(), a.subsidyCredits(), a.operatingCashCredits())));
                var service = state.businessLedger().serviceDeliveryRecord(body);
                var consumerGoods = hub(state, body).activeOrders().get("consumer_goods");
                appendServiceObservation(serviceReport, day, home.populations(), service);
                serviceCategoryReport.append(ServiceCategoryAudit.render(day, accounts, service));
                var consumerFactory = state.industrialFacilities().stream().filter(f -> body.equals(f.planetId())
                        && f.applicationId().equals("consumer_goods_mfg")).findFirst().orElseThrow();
                if (List.of(56, 57, 60, DAYS).contains(day))
                    System.out.printf(Locale.ROOT, "Consumer owner day %d: %s facility=%s owner=%s; %s%n", day,
                            consumerFactory.ownershipType(), consumerFactory.id(), consumerFactory.ownerEntityId(),
                            ownerCashAndJournal(state, consumerFactory, day));
                int consumerPaid = state.industryAccounts().stream().filter(a -> a.facilityId().equals(consumerFactory.id()))
                        .mapToInt(IndustryAccount::paidWorkers).findFirst().orElse(0);
                var consumerAccount = state.industryAccounts().stream().filter(a -> a.facilityId().equals(consumerFactory.id()))
                        .findFirst().orElse(IndustryAccount.empty(consumerFactory.id()));
                double consumerInputs = consumerAccount.inputStockKg().values().stream().mapToDouble(Double::doubleValue).sum();
                var consumerForecast = GridSupplyPricing.forecast(state);
                System.out.printf(Locale.ROOT,
                        "Opening demand day %d/%d: water %.4f sanitation %.4f service %.4f workers %d inputs %.0f consumer stock %.0f demand %.0f consumer paid/workPower/inputStock/cash %d/%.0f/%.0f/%.0f flow input/wage/power/sales/production %.0f/%.0f/%.0f/%.0f/%.0f receipts household/public/factory %.0f/%.0f/%.0f%n",
                        day, DAYS, weighted(accounts, a -> a.water().fulfillment()),
                        weighted(accounts, a -> a.water().sanitationCoverage()), service.coverage(),
                        service.paidWorkers(), service.consumerGoodsInputCredits(),
                        consumerGoods == null ? 0 : consumerGoods.supplyKg(),
                        consumerGoods == null ? 0 : consumerGoods.demandKg(), consumerPaid,
                        consumerForecast.productionEnergyKwh().getOrDefault(consumerFactory.id(), 0.0), consumerInputs,
                        consumerAccount.operatingCashCredits(), consumerAccount.inputCostsCredits(),
                        consumerAccount.wageCostsCredits(), consumerAccount.powerCostsCredits(),
                        consumerAccount.salesCredits(), consumerAccount.producedKg().getOrDefault("consumer_goods", 0.0),
                        service.householdReceiptsCredits(),
                        service.publicReceiptsCredits(), service.factoryReceiptsCredits());
            }
        } finally { Configurator.setLevel(logger.getName(), oldLevel); }
        var closing = engine.getGameState();
        appendMunicipalAssetMassAudit(report, openingMunicipalAssetMass, closing, body);
        report.append(CashAccumulationAudit.render(initial, closing, body));
        report.append(CorporateInvestmentAudit.render(initial, closing, body));
        report.append(SystemFinanceAudit.render(closing));
        report.append(powerReport);
        report.append(foodPriceReport);
        report.append(cashReport);
        appendLargestCashHolders(report, closing, body);
        report.append(EmpireTreasuryFlowAudit.render(closing));
        report.append(serviceReport);
        report.append(serviceCategoryReport);
        report.append(copperReport).append(copperLineReport);
        report.append("\nCumulative unmet basic kg: `").append(unmet).append("`. Purchased household water: ")
                .append(String.format(Locale.ROOT, "%.2f kg. Collection receipts: %.2f credits.%n", purchasedWater, collectionReceipts));
        report.append(strata);
        report.append(durableStockReport);
        report.append(incomeStrata);
        report.append(professionStrata);
        stocks(report, initial, closing, body, production, sales);
        appendMaintenanceSupplyAudit(report, initial, closing, body, production);
        appendMaintenanceProducerReadiness(report, closing, body);
        appendProducerChainHoldings(report, closing, body);
        openingPlan(report, initial, body);
        demandCapacity(report, closing, body, production);
        supplyQuotes(report, closing, body);
        appendFoodProducerInputReadiness(report, closing, body);
        appendFertilizerProcessReadiness(report, closing, body);
        foodAccess(report, closing, body, production, paidWorkerDays);
        appendFoodSupplierStockAudit(report, closing, body);
        appendPrimaryEmployment(report, closing, body, paidWorkerDays, artisanActivityWorkerDays,
                artisanWorkerDays[0], artisanEffectiveWorkerDays[0]);
        appendFacilityEmployment(report, closing, body);
        Map<String, Double> serviceAndFreightDue = serviceAndFreightBillsDueByApplication(closing, body);
        report.append("\n## Supplier operating observations\n\n")
                .append("Cumulative production expenses are split into inputs, wages, electricity, maintenance and journaled factory service/freight payments; unpaid service/freight bills at close are shown separately. Sales receipts exclude reserve transfers. ")
                .append("No replacement-capital allowance or corporate tax is deducted. Per-kg columns divide expenses by produced mass and receipts by sold mass, so inventory changes still matter. Idle counts mean zero material production, including intentional stock pauses.\n\n")
                .append("| Application | Produced kg | Sold kg | Input cost | Wage cost | Power cost | Maintenance | Service/freight paid | Service/freight due at close | Total operating cost | Sales receipts | Cost/produced kg | Receipts/sold kg | Zero-output facility-days | Recorded operating transfers |\n")
                .append("| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        costs.forEach((app, cost) -> appendSupplierObservation(report, app, cost, production, sales,
                inputCosts, wageCosts, powerCosts, maintenanceCosts, serviceAndFreightCosts,
                serviceAndFreightDue, receipts, idle, transfers));
        report.append("\nRecorded operating-plan reasons (facility-days): `").append(reasons).append("`.\n");
        continuityAudit.appendTo(report, DAYS);
        report.append("\n## Interpretation limits\n\n")
                .append("Households begin with finite normal possessions; wear replacement and any later acquisition gaps remain paid local demand. ")
                .append(DAYS).append(" days cannot establish long-term replacement affordability or supply-chain self-sufficiency. ")
                .append("Full basic coverage funded by welfare is not proof of household wage sufficiency or municipal fiscal sustainability. ")
                .append("Collected water is not treated water; research and installed paid treatment remain necessary. ")
                .append("Nonnegative inventory and cash checks are accounting invariants, not assertions that this opening is balanced.\n\n")
                .append("Reproduce with JDK 27: `mvn -pl engine -Dtest=OpeningDemandAuditTest test`. Output: `engine/target/opening-demand-audit.md`. ")
                .append("No full suite or longer simulation is included.\n");
        Files.createDirectories(Path.of("target")); Files.writeString(Path.of("target/opening-demand-audit.md"), report);
        assertEquals(DAYS, closing.turn() - initial.turn());
    }

    private void recordStrata(StringBuilder report, int day, long turn, List<HouseholdAccount> accounts,
                              List<SystemEconomy> systemEconomies) {
        var policy = HouseholdDemandPolicy.load(); var food = HouseholdNeedsPolicy.load();
        var servicePolicy = ServiceSectorPolicy.load();
        var serviceCategories = ServiceCategoryPolicy.load();
        var serviceShareBySystem = systemEconomies.stream().collect(java.util.stream.Collectors.toMap(
                economy -> economy.systemId() + "/" + economy.empireId(),
                SystemEconomy::householdServiceRequirementShare, (left, right) -> left));
        for (String stratum : List.of("artisan", "basic", "comfortable", "affluent")) {
            var groups = accounts.stream().filter(a -> a.incomeStratum().equals(stratum)).toList();
            long workingAge = groups.stream().mapToLong(account -> account.employment().workingAge()).sum();
            double householdShare = groups.stream().mapToDouble(account -> serviceShareBySystem
                    .getOrDefault(account.systemId() + "/" + account.empireId(),
                            servicePolicy.householdServiceRequirementShare())).average()
                    .orElse(servicePolicy.householdServiceRequirementShare());
            double serviceNeed = groups.stream().mapToDouble(account -> serviceCategories
                    .residentRequirementCredits(servicePaymentResidents(account), stratum)
                    * serviceShareBySystem.getOrDefault(account.systemId() + "/" + account.empireId(),
                            servicePolicy.householdServiceRequirementShare())).sum();
            double servicePaid = groups.stream().mapToDouble(account -> Math.max(0.0,
                    account.serviceSpendingCredits() - account.transportSpendingCredits())).sum();
            long artisanWorkers = groups.stream().mapToLong(account -> account.employment().artisanWorkers()).sum();
            long employedWorkers = groups.stream().mapToLong(account -> account.employment().publicWorkers()
                    + account.employment().industryWorkers() + account.employment().serviceWorkers()
                    + account.employment().artisanWorkers()).sum();
            long noRecordedJob = Math.max(0, workingAge - employedWorkers);
            long estimatedUnemployed = groups.stream().mapToLong(a -> a.employment().unemployedWorkers()).sum();
            long outsideLaborForce = groups.stream().mapToLong(a -> a.employment().outsideLaborForceWorkers()).sum();
            long unpaidDomestic = groups.stream().mapToLong(a -> a.employment().unpaidDomesticWorkers()).sum();
            long otherOutsideLaborForce = groups.stream()
                    .mapToLong(a -> a.employment().otherOutsideLaborForceWorkers()).sum();
            long activeLaborForce = groups.stream().mapToLong(a -> a.employment().activeLaborForceWorkers()).sum();
            double unemploymentPressure = activeLaborForce == 0 ? 0.0 : groups.stream().mapToDouble(account ->
                    account.employment().unemploymentPressure() * account.employment().activeLaborForceWorkers())
                    .sum() / activeLaborForce;
            boolean stratumTransitionBoundary = turn % HouseholdIncomeStratumPolicy.load().incomeWindowDays() == 0;
            var servicePaymentOverages = groups.stream().filter(account -> {
                double accountNeed = serviceCategories.residentRequirementCredits(servicePaymentResidents(account), stratum)
                        * serviceShareBySystem.getOrDefault(account.systemId() + "/" + account.empireId(),
                                servicePolicy.householdServiceRequirementShare());
                return account.serviceSpendingCredits() - account.transportSpendingCredits() > accountNeed + 0.01;
            }).map(account -> account.professionId() + "/" + account.systemId() + " stratum="
                    + account.incomeStratum() + " residentsAtPayment=" + servicePaymentResidents(account)
                    + " closingResidents=" + account.headcount() + " deaths="
                    + account.wellbeing().subsistence().deathsToday() + " paid="
                    + (account.serviceSpendingCredits() - account.transportSpendingCredits()) + " need="
                    + serviceCategories.residentRequirementCredits(servicePaymentResidents(account), stratum)
                    * serviceShareBySystem.getOrDefault(account.systemId() + "/" + account.empireId(),
                            servicePolicy.householdServiceRequirementShare()))
                    .limit(5).toList();
            assertTrue(stratumTransitionBoundary || servicePaid <= serviceNeed + 0.01,
                    stratum + " service payments exceed need on day " + day + " (turn " + turn + "): paid="
                            + servicePaid + " need=" + serviceNeed + " householdShare=" + householdShare
                            + " overages=" + servicePaymentOverages);
            report.append(String.format(Locale.ROOT,
                    "| %d | %s | %d | %d | %d | %d | %d | %d | %d | %d | %d | %d | %d | %d | %.4f | %.6f | %.6f | %.6f | %.6f | %.6f | %.6f | %.6f | %.6f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.4f | %d | %d | %d |%n",
                    day, stratum, groups.stream().mapToLong(HouseholdAccount::headcount).sum(),
                    workingAge,
                    groups.stream().mapToLong(a -> a.employment().publicWorkers()).sum(),
                    groups.stream().mapToLong(a -> a.employment().industryWorkers()).sum(),
                    groups.stream().mapToLong(a -> a.employment().serviceWorkers()).sum(),
                    artisanWorkers, employedWorkers,
                    noRecordedJob, estimatedUnemployed, outsideLaborForce, unpaidDomestic, otherOutsideLaborForce,
                    unemploymentPressure,
                    groups.stream().mapToDouble(a -> a.wellbeing().subsistence().coverage()).min().orElse(1),
                    weighted(groups, a -> a.wellbeing().subsistence().foodCoverage()),
                    weighted(groups, a -> a.wellbeing().subsistence().waterCoverage()),
                    weighted(groups, a -> a.wellbeing().foodFulfillment().getOrDefault(
                            food.animalSourceFood().materialId(), 1.0)),
                    weighted(groups, a -> a.wellbeing().foodFulfillment().getOrDefault(food.basicFood().materialId(), 1.0)),
                    weighted(groups, a -> a.wellbeing().foodFulfillment().getOrDefault(food.luxuryFood().materialId(), 1.0)),
                    weighted(groups, a -> policy.fulfillment("consumer_goods", policy.needsForProfessionAndStratum(
                            a.professionId(), a.incomeStratum(), a.headcount()).consumerKg(), a.durables())),
                    weighted(groups, a -> policy.fulfillment("luxury_goods", policy.needsForProfessionAndStratum(
                            a.professionId(), a.incomeStratum(), a.headcount()).luxuryKg(), a.durables())),
                    groups.stream().mapToDouble(HouseholdAccount::savingsCredits).sum(),
                    groups.stream().mapToDouble(a -> a.wageIncomeCredits() - a.incomeTaxPaidCredits()).sum(),
                    groups.stream().mapToDouble(HouseholdAccount::selfEmploymentIncomeCredits).sum(),
                    groups.stream().mapToDouble(HouseholdAccount::welfareIncomeCredits).sum(),
                    groups.stream().mapToDouble(HouseholdAccount::marketSpendingCredits).sum(),
                    servicePaid,
                    groups.stream().mapToDouble(HouseholdAccount::transportSpendingCredits).sum(),
                    groups.stream().mapToDouble(HouseholdAccount::electricitySpendingCredits).sum(),
                    groups.stream().mapToDouble(a -> a.marketSpendingCredits() + a.serviceSpendingCredits()
                            + a.electricitySpendingCredits()).sum(),
                    serviceNeed, servicePaid, serviceNeed <= 0 ? 1.0 : servicePaid / serviceNeed,
                    groups.stream().mapToInt(a -> a.wellbeing().subsistence().foodShortageDays()).max().orElse(0),
                    groups.stream().mapToInt(a -> a.wellbeing().subsistence().waterShortageDays()).max().orElse(0),
                    groups.stream().mapToLong(a -> a.wellbeing().subsistence().deathsToday()).sum()));
        }
    }

    private long servicePaymentResidents(HouseholdAccount account) {
        return account.headcount() + account.wellbeing().subsistence().deathsToday();
    }

    private void appendDurableStockCheckpoint(StringBuilder report, int day, GameState state, String body) {
        var policy = HouseholdDemandPolicy.load();
        var totals = new TreeMap<String, double[]>();
        for (var account : state.householdAccounts()) {
            if (!body.equals(account.bodyId()) || account.headcount() <= 0) continue;
            double[] stock = totals.computeIfAbsent(account.incomeStratum(), ignored -> new double[5]);
            var needs = policy.needsForProfessionAndStratum(account.professionId(), account.incomeStratum(),
                    account.headcount());
            stock[0] += account.headcount();
            stock[1] += account.durables().assets().massKg("consumer_goods");
            stock[2] += policy.stockTargetKg("consumer_goods", needs.consumerKg());
            stock[3] += account.durables().assets().massKg("luxury_goods");
            stock[4] += policy.stockTargetKg("luxury_goods", needs.luxuryKg());
        }
        for (String stratum : List.of("artisan", "basic", "comfortable", "affluent")) {
            double[] stock = totals.getOrDefault(stratum, new double[5]);
            report.append(String.format(Locale.ROOT,
                    "| %d | %s | %.0f | %.0f | %.0f | %.4f | %.0f | %.0f | %.4f |%n",
                    day, stratum, stock[0], stock[1], stock[2], stock[2] <= 0 ? 1.0 : stock[1] / stock[2],
                    stock[3], stock[4], stock[4] <= 0 ? 1.0 : stock[3] / stock[4]));
        }
    }

    private void recordIncomeStrata(StringBuilder report, int day, List<HouseholdAccount> accounts) {
        for (String stratum : List.of("artisan", "basic", "comfortable", "affluent")) {
            var groups = accounts.stream().filter(a -> a.incomeStratum().equals(stratum)
                    && a.headcount() > 0).toList();
            var sampled = groups.stream().filter(a -> a.incomeStatus().observedDays() > 0).toList();
            long residents = groups.stream().mapToLong(HouseholdAccount::headcount).sum();
            long sampledResidents = sampled.stream().mapToLong(HouseholdAccount::headcount).sum();
            double income = sampledResidents == 0 ? 0
                    : weighted(sampled, a -> a.incomeStatus().observedThirtyDayIncomeRunRateCredits());
            double sampleDays = sampledResidents == 0 ? 0
                    : weighted(sampled, a -> a.incomeStatus().observedDays());
            report.append(String.format(Locale.ROOT, "| %d | %s | %d | %d | %.2f | %.2f |%n",
                    day, stratum, residents, sampledResidents, income, sampleDays));
        }
    }

    private void recordProfessionStrata(StringBuilder report, int day, List<HouseholdAccount> accounts) {
        var groups = accounts.stream().filter(account -> account.headcount() > 0)
                .collect(java.util.stream.Collectors.groupingBy(account -> account.professionId()
                        + "/" + account.incomeStratum(), TreeMap::new,
                        java.util.stream.Collectors.toList()));
        groups.forEach((professionTier, members) -> {
            var sampled = members.stream().filter(account -> account.incomeStatus().observedDays() > 0).toList();
            long residents = members.stream().mapToLong(HouseholdAccount::headcount).sum();
            long sampledResidents = sampled.stream().mapToLong(HouseholdAccount::headcount).sum();
            double income = sampledResidents == 0 ? 0 : weighted(sampled,
                    account -> account.incomeStatus().observedThirtyDayIncomeRunRateCredits());
            double days = sampledResidents == 0 ? 0 : weighted(sampled,
                    account -> account.incomeStatus().observedDays());
            long lastTurn = members.stream().mapToLong(account -> account.incomeStatus().lastRecordedTurn())
                    .max().orElse(-1);
            String[] parts = professionTier.split("/", 2);
            report.append(String.format(Locale.ROOT, "| %d | %s | %s | %d | %.2f | %.2f | %d |%n",
                    day, parts[0], parts[1], residents, days, income, lastTurn));
        });
    }

    private void appendServiceObservation(StringBuilder report, int day, List<Population> populations,
                                          ServiceDeliveryRecord service) {
        long residents = populations.stream().mapToLong(Population::totalCount).sum();
        var policy = ServiceSectorPolicy.load();
        report.append(String.format(Locale.ROOT,
                "| %d | %.0f | %.0f | %.0f | %.0f | %.4f | %d | %.2f | %.2f | %.2f | %.2f | %.2f |%n",
                day, policy.dailyRequiredServiceUnits(residents), service.baselineServiceUnits(),
                service.requiredServiceUnits(), service.deliveredServiceUnits(), service.coverageRatio(),
                service.paidWorkers(), service.householdReceiptsCredits(), service.publicReceiptsCredits(),
                service.factoryReceiptsCredits(), service.payrollCredits(),
                service.consumerGoodsInputCredits()));
    }

    private void appendPowerObservation(StringBuilder report, int day, GameState state, String body) {
        var grid = state.powerGrids().stream().filter(item -> body.equals(item.entityId())).findFirst();
        if (grid.isEmpty()) {
            report.append(String.format(Locale.ROOT, "| %d | not recorded | not recorded | not recorded | not recorded | not recorded | not recorded | not recorded | not recorded |%n", day));
        } else {
            var current = grid.get();
            var settlement = state.financialDebtLedger().journal().stream()
                    .filter(batch -> batch.eventType().equals("POWER_MARKET_SETTLEMENT"))
                    .max(Comparator.comparingLong(com.spaceconquest.engine.economy.FinancialPostingBatch::turn));
            var postings = settlement.stream().flatMap(batch -> batch.postings().stream()).toList();
            double householdCharges = postings.stream()
                    .filter(posting -> posting.accountType().equals("HOUSEHOLD")
                            && posting.accountClass().equals("ELECTRICITY_EXPENSE"))
                    .mapToDouble(com.spaceconquest.engine.economy.FinancialPosting::debitCredits).sum();
            double plantReceipts = postings.stream()
                    .filter(posting -> posting.accountClass().equals("POWER_SALES"))
                    .mapToDouble(com.spaceconquest.engine.economy.FinancialPosting::creditCredits).sum();
            report.append(String.format(Locale.ROOT, "| %d | %.2f | %.2f | %.4f | %.2f | %.2f | %.2f | %.2f | %s |%n",
                    day, current.totalGenerationKw(), current.totalDemandKw(), current.electricityTariffCreditsPerKwh(),
                    householdCharges, plantReceipts, current.netBalanceKw(), current.currentStoredKwh(),
                    current.isDeficitBrownoutActive()));
        }
        if (day != 1 && day != 30 && day != 60 && day != 190 && day != 192 && day != 193
                && day != 198 && day != 200 && day != 205 && day != 210 && day != 214
                && day != 365 && day != DAYS) return;
        report.append("\n### Generation facilities on day ").append(day).append("\n\n")
                .append("| Application | Facility | Owner type | Staffed | Paid | Decision | Daily cost | Target cash | Funding status | Generated kWh today | Maintenance coverage | Fuel expense | Wage expense | Maintenance expense | Operating cash | Electricity sales | Fuel stock kg | Fuel price |\n")
                .append("| --- | --- | --- | ---: | ---: | --- | ---: | ---: | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        Map<String, IndustryAccount> accounts = new HashMap<>();
        state.industryAccounts().forEach(account -> accounts.put(account.facilityId(), account));
        var decisions = state.businessLedger().operatingDecisions();
        state.industrialFacilities().stream().filter(facility -> body.equals(facility.planetId())
                        && PowerPlantCatalog.forFacility(facility) != null)
                .sorted(Comparator.comparing(IndustrialFacility::applicationId).thenComparing(IndustrialFacility::id))
                .forEach(facility -> {
                    var account = accounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()));
                    var plant = PowerPlantCatalog.forFacility(facility);
                    var hub = FacilityMarketAccess.hub(state, facility);
                    var fuel = plant.fuelMaterialId() == null || hub == null ? null
                            : hub.activeOrders().get(plant.fuelMaterialId());
                    var readiness = FacilityOperatingReadiness.inspect(state, facility.ownerEntityId(), facility.id());
                    var decision = decisions.get(facility.id());
                    report.append(String.format(Locale.ROOT, "| %s | %s | %s | %d | %d | %s | %.2f | %.2f | %s | %.2f | %.4f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.6f |%n",
                            facility.applicationId(), facility.id(), facility.ownershipType(), facility.allocatedWorkers(),
                            account.paidWorkers(), decision == null ? "unplanned" : decision.reason(),
                            readiness.dailyCostCredits(), readiness.targetCashCredits(), readiness.status(),
                            account.generatedKwh(), account.maintenanceCoverageFraction(), account.inputCostsCredits(),
                            account.wageCostsCredits(), account.maintenanceCostsCredits(), account.operatingCashCredits(),
                            account.salesCredits(), fuel == null ? 0 : fuel.supplyKg(), fuel == null ? 0 : fuel.pricePerKg()));
                });
    }

    private void appendCashObservation(StringBuilder report, int day, GameState state, String body) {
        double households = state.householdAccounts().stream().filter(account -> body.equals(account.bodyId()))
                .mapToDouble(HouseholdAccount::savingsCredits).sum();
        String hubId = hub(state, body).id();
        MarketAccount marketAccount = state.marketAccounts().stream().filter(account -> hubId.equals(account.hubId()))
                .findFirst().orElse(new MarketAccount(hubId, 0));
        double market = marketAccount.unsettledSalesCredits();
        String marketOwner = MarketHubOwner.resolve(state, hub(state, body)).map(MarketHubOwner.Owner::entityId)
                .orElse("unowned");
        double marketDebt = state.marketAccounts().stream().filter(account -> hubId.equals(account.hubId()))
                .mapToDouble(MarketAccount::demandBackedCreditDebtCredits).sum();
        double facilities = state.industryAccounts().stream().filter(account -> state.industrialFacilities().stream()
                        .anyMatch(facility -> body.equals(facility.planetId()) && facility.id().equals(account.facilityId())))
                .mapToDouble(IndustryAccount::operatingCashCredits).sum();
        double corporations = state.corporations().stream().mapToDouble(Corporation::liquidCapitalReserves).sum();
        double treasuries = state.empires().stream().mapToDouble(Empire::treasuryCredits).sum();
        double business = state.businessLedger().accounts().values().stream()
                .mapToDouble(BusinessAccount::replacementReserveCredits).sum();
        double municipalDebt = state.planetaryBalanceSheets().stream().filter(sheet -> body.equals(sheet.planetId()))
                .mapToDouble(PlanetaryBalanceSheet::outstandingDebtCredits).sum();
        double municipalReserves = state.planetaryBalanceSheets().stream().filter(sheet -> body.equals(sheet.planetId()))
                .mapToDouble(PlanetaryBalanceSheet::uncollectedLocalCredits).sum();
        report.append(String.format(Locale.ROOT, "| %d | %.2f | %.2f | %.2f | %s | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f |%n",
                day, households, market, marketAccount.targetOperatingCapitalCredits(), marketOwner,
                facilities, municipalReserves, corporations, treasuries,
                business, marketDebt, municipalDebt));
    }

    private String marketCreditFlows(GameState state, String body) {
        String hubId = hub(state, body).id();
        var flows = new TreeMap<String, double[]>();
        for (var batch : state.financialDebtLedger().journal()) {
            if (batch.turn() != state.turn()) continue;
            for (var posting : batch.postings()) {
                if (!"MARKET_HUB".equals(posting.accountType()) || !hubId.equals(posting.accountId())
                        || !"SUPPLIER_CREDIT_LIABILITY".equals(posting.accountClass())) continue;
                double[] totals = flows.computeIfAbsent(batch.eventType(), ignored -> new double[2]);
                totals[0] += posting.creditCredits();
                totals[1] += posting.debitCredits();
            }
        }
        return flows.entrySet().stream().map(entry -> String.format(Locale.ROOT,
                        "%s issued=%.0f repaid=%.0f", entry.getKey(), entry.getValue()[0], entry.getValue()[1]))
                .collect(java.util.stream.Collectors.joining("; "));
    }

    private String ownerCashAndJournal(GameState state, IndustrialFacility facility, int day) {
        String ownerId = facility.ownerEntityId();
        String facilityId = facility.id();
        double cash = IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())
                ? state.industryAccounts().stream().filter(account -> account.facilityId().equals(facilityId))
                    .mapToDouble(IndustryAccount::operatingCashCredits).findFirst().orElse(0.0)
                : state.corporations().stream().filter(owner -> owner.id().equals(ownerId))
                    .mapToDouble(Corporation::liquidCapitalReserves).findFirst()
                    .orElseGet(() -> state.empires().stream().filter(owner -> owner.id().equals(ownerId))
                            .mapToDouble(Empire::treasuryCredits).findFirst().orElse(0.0));
        String postings = state.financialDebtLedger().journal().stream().filter(batch -> batch.turn() == day)
                .filter(batch -> batch.postings().stream().anyMatch(posting -> facilityId.equals(posting.accountId())))
                .map(batch -> batch.eventType() + "=" + batch.postings().stream()
                        .filter(posting -> facilityId.equals(posting.accountId()))
                        .map(posting -> posting.accountType() + "/" + posting.accountClass() + ":-"
                                + posting.debitCredits() + "/+" + posting.creditCredits()).toList())
                .reduce((left, right) -> left + "; " + right).orElse("no owner/facility postings");
        return String.format(Locale.ROOT, "cash=%.2f; %s", cash, postings);
    }

    private void assertEarlyNaphthaPriceStable(GameState state, String body) {
        var order = hub(state, body).activeOrders().get("petrochemical_naphtha");
        if (order == null) return;
        assertTrue(order.pricePerKg() < MarketProcessor.basePricePerKg("petrochemical_naphtha") * 1000,
                "A tiny residual naphtha order must not price a full facility's fixed costs per kilogram");
    }

    private void assertHubSurplusWasSettled(GameState state, String body) {
        var hub = hub(state, body);
        var owner = MarketHubOwner.resolve(state, hub);
        if (owner.isEmpty()) return;
        var account = state.marketAccounts().stream().filter(item -> hub.id().equals(item.hubId()))
                .findFirst().orElseThrow();
        double settlementTolerance = Math.max(1e-6, account.targetOperatingCapitalCredits() * 1e-5);
        assertTrue(account.unsettledSalesCredits() <= account.targetOperatingCapitalCredits() + settlementTolerance,
                "daily settlement must return owned-hub surplus while retaining target capital on day "
                        + state.turn() + ": cash=" + account.unsettledSalesCredits()
                        + " target=" + account.targetOperatingCapitalCredits()
                        + " tolerance=" + settlementTolerance);
    }

    private void appendLargestCashHolders(StringBuilder report, GameState state, String body) {
        var facilityById = state.industrialFacilities().stream()
                .filter(facility -> body.equals(facility.planetId()))
                .collect(java.util.stream.Collectors.toMap(IndustrialFacility::id, facility -> facility));
        report.append("\n## Largest operating cash balances at day ").append(state.turn()).append("\n\n")
                .append("Public facilities after profit distribution. Remaining balances are retained operating reserves.\n\n")
                .append("| Application | Facility | Operating cash | Sales today | Expenses today | Paid workers |\n")
                .append("| --- | --- | ---: | ---: | ---: | ---: |\n");
        state.industryAccounts().stream().filter(account -> facilityById.containsKey(account.facilityId()))
                .filter(account -> account.operatingCashCredits() > 0.0)
                .sorted(Comparator.comparingDouble(IndustryAccount::operatingCashCredits).reversed())
                .limit(15).forEach(account -> {
                    IndustrialFacility facility = facilityById.get(account.facilityId());
                    double expenses = account.inputCostsCredits() + account.wageCostsCredits()
                            + account.tariffCredits() + account.powerCostsCredits()
                            + account.maintenanceCostsCredits();
                    report.append(String.format(Locale.ROOT, "| %s | %s | %.2f | %.2f | %.2f | %d |%n",
                            facility.applicationId(), facility.id(), account.operatingCashCredits(),
                            account.salesCredits(), expenses, account.paidWorkers()));
                });
        report.append("\nMarket balances by hub:\n\n| Hub | Cash | Demand debt | Physical stock kg |\n| --- | ---: | ---: | ---: |\n");
        state.marketAccounts().stream().sorted(Comparator.comparingDouble(MarketAccount::unsettledSalesCredits)
                .reversed()).limit(10).forEach(account -> state.commercialHubs().stream()
                .filter(hub -> hub.id().equals(account.hubId()))
                .findFirst().ifPresent(hub -> report.append(String.format(Locale.ROOT,
                        "| %s (%s) | %.2f | %.2f | %.2f |%n", hub.id(), hub.entityId(),
                        account.unsettledSalesCredits(), account.demandBackedCreditDebtCredits(),
                        hub.currentStoredWeightKg()))));
    }

    private void foodAccess(StringBuilder report, GameState state, String body, Map<String, Double> production,
                            Map<String, Long> paidWorkerDays) throws Exception {
        var owner = state.empires().stream().filter(e -> e.controlledSystemIds().contains(state.solarSystems().stream()
                .filter(s -> s.planets().stream().anyMatch(p -> p.id().equals(body))).findFirst().orElseThrow().id())).findFirst().orElseThrow();
        var catalog = DataModelLoader.loadTechnologies();
        report.append("\n## Food production access and scale\n\n");
        appendFoodDemandScale(report, state, body);
        appendFoodWorkforce(report, state, body);
        appendCropInputDemandByFacility(report, state, body);
        report.append("\n| Application | Known | Researchable now | Facilities | Assigned workers | Average paid workers/day | Closing paid workers | Rated batches/day | Food matrix kg/day, rated | Food matrix kg/day | Harvested crops kg/day | Biomass kg/day | Fine food kg/day | Exclusive food kg/day |\n")
                .append("| --- | --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        appendFoodApplications(report, state, body, owner, catalog, production, paidWorkerDays);
        report.append("\nRealized output and average paid workers are ").append(DAYS)
                .append("-day daily averages; closing paid workers are an end-of-window snapshot. Biomass is not edible food. Treat food matrix and harvested-crop mass as provisional food supply until their nutrition and conversion data are defined.\n");
        appendAnimalFoodPathways(report, state, body, production, paidWorkerDays);
    }

    private void appendCropInputDemandByFacility(StringBuilder report, GameState state, String body) {
        String cropId = "harvested_crops";
        double allocatedInputDemand = 0;
        double paidInputDemand = 0;
        report.append("\n### Crop input requests by facility\n\n")
                .append("The facility estimates use the same work quote and output-storage cap as market input demand. "
                        + "Allocated-worker and paid-worker estimates are shown separately to expose capacity requests "
                        + "that exceed current funded production.\n\n")
                .append("| Facility | Application | Allocated workers | Paid workers | Input kg/day at allocation | Input kg/day at paid staffing |\n")
                .append("| --- | --- | ---: | ---: | ---: | ---: |\n");
        for (IndustrialFacility facility : state.industrialFacilities()) {
            if (!body.equals(facility.planetId())) continue;
            var recipe = IndustryRecipeCatalog.forFacility(state, facility);
            if (recipe == null || recipe.inputsKg().getOrDefault(cropId, 0.0) <= 0) continue;
            int paidWorkers = state.industryAccounts().stream()
                    .filter(account -> account.facilityId().equals(facility.id()))
                    .mapToInt(IndustryAccount::paidWorkers).findFirst().orElse(0);
            double maxBatches = FactoryOutputStorage.maximumBatches(state, facility, recipe);
            double allocatedBatches = Math.min(maxBatches,
                    ProductionWork.quote(state, facility, facility.allocatedWorkers()).batchesPerDay());
            double paidBatches = Math.min(maxBatches,
                    ProductionWork.quote(state, facility, paidWorkers).batchesPerDay());
            double cropPerBatch = recipe.inputsKg().get(cropId);
            double allocatedDemand = allocatedBatches * cropPerBatch;
            double paidDemand = paidBatches * cropPerBatch;
            allocatedInputDemand += allocatedDemand;
            paidInputDemand += paidDemand;
            report.append(String.format(Locale.ROOT,
                    "| %s | %s | %d | %d | %.2f | %.2f |%n", facility.id(), facility.applicationId(),
                    facility.allocatedWorkers(), paidWorkers, allocatedDemand, paidDemand));
        }
        var order = hub(state, body).activeOrders().get(cropId);
        report.append(String.format(Locale.ROOT,
                "\nFacility requests total %.2f kg/day at assigned capacity and %.2f kg/day at paid staffing; "
                        + "market request is %.2f kg/day. The difference includes household demand, stockpile "
                        + "replenishment and any other local buyers.\n",
                allocatedInputDemand, paidInputDemand, order == null ? 0 : order.demandKg()));
    }

    private void appendAnimalFoodPathways(StringBuilder report, GameState state, String body,
                                          Map<String, Double> production, Map<String, Long> paidWorkerDays) {
        report.append("\n### Animal-source food pathways\n\n")
                .append("This separates source-specific production from the shared household food tiers.\n\n")
                .append("| Application | Facilities | Assigned workers | Average paid workers/day | Rated batches/day | Animal food kg/day | Fishmeal kg/day | Fish oil kg/day |\n")
                .append("| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (String app : List.of("livestock_food_production", "artisanal_capture_fisheries",
                "industrial_capture_fisheries", "aquaculture_food_production")) {
            var facilities = state.industrialFacilities().stream()
                    .filter(facility -> body.equals(facility.planetId()) && app.equals(facility.applicationId())).toList();
            report.append(String.format(Locale.ROOT, "| %s | %d | %d | %d | %.2f | %.2f | %.2f | %.2f |%n",
                    app, facilities.size(), facilities.stream().mapToInt(IndustrialFacility::allocatedWorkers).sum(),
                    paidWorkerDays.getOrDefault(app, 0L) / DAYS,
                    facilities.stream().mapToDouble(facility -> ProductionWork.quote(state, facility,
                            facility.allocatedWorkers()).batchesPerDay()).sum(),
                    averageOutput(production, app, "animal_source_food"), averageOutput(production, app, "fishmeal"),
                    averageOutput(production, app, "fish_oil")));
        }
        var animalOrder = hub(state, body).activeOrders().get("animal_source_food");
        if (animalOrder != null) report.append(String.format(Locale.ROOT,
                "\nAnimal-source market at closing: stock %.2f kg, demand %.2f kg/day and price %.4f credits/kg.\n",
                animalOrder.supplyKg(), animalOrder.demandKg(), animalOrder.pricePerKg()));
    }

    private void appendFoodDemandScale(StringBuilder report, GameState state, String body) {
        long residents = state.solarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> body.equals(planet.id())).flatMap(planet -> planet.populations().stream())
                .mapToLong(Population::totalCount).sum();
        var orders = hub(state, body).activeOrders();
        report.append(String.format(Locale.ROOT,
                "Closing population: %d. The following are actual closing local market requests, including household and industrial demand; per-capita rates divide those requests by residents.%n\n"
                        + "| Commodity | Request kg/day | Request kg/person/day | Request kg/person/year |\n"
                        + "| --- | ---: | ---: | ---: |\n", residents));
        for (String commodity : List.of("food_matrix", "fine_food", "exclusive_food", "animal_source_food")) {
            double demand = orders.getOrDefault(commodity, new MarketOrder(commodity, 0, 0, 0, 0)).demandKg();
            double perCapita = residents == 0 ? 0 : demand / residents;
            report.append(String.format(Locale.ROOT, "| %s | %.2f | %.4f | %.1f |%n",
                    commodity, demand, perCapita, perCapita * 360));
        }
    }

    private void appendFoodWorkforce(StringBuilder report, GameState state, String body) {
        var farmers = state.householdAccounts().stream().filter(a -> body.equals(a.bodyId()) && a.professionId().equals("farmer")).toList();
        report.append(String.format(Locale.ROOT,
                "Farmer population: %d; working age: %d; paid public/industry/service jobs: %d/%d/%d. These are residents assigned to the farmer profession, not a claim that all food-chain workers are farmers.%n",
                farmers.stream().mapToLong(HouseholdAccount::headcount).sum(), farmers.stream().mapToLong(a -> a.employment().workingAge()).sum(),
                farmers.stream().mapToLong(a -> a.employment().publicWorkers()).sum(), farmers.stream().mapToLong(a -> a.employment().industryWorkers()).sum(),
                farmers.stream().mapToLong(a -> a.employment().serviceWorkers()).sum()));
    }

    private void appendFoodApplications(StringBuilder report, GameState state, String body, Empire owner,
                                        List<Technology> catalog, Map<String, Double> production,
                                        Map<String, Long> paidWorkerDays) {
        for (String app : List.of("industrial_soil_cultivation", "food_processing", "fine_food_preparation", "exclusive_food_preparation")) {
            var facilities = state.industrialFacilities().stream().filter(f -> body.equals(f.planetId()) && app.equals(f.applicationId())).toList();
            double foodMatrixRated = facilities.stream().mapToDouble(f -> {
                var recipe = IndustryRecipeCatalog.forFacility(state, f);
                return recipe == null ? 0 : ProductionWork.quote(state, f, f.allocatedWorkers()).batchesPerDay()
                        * recipe.outputsKg().getOrDefault("food_matrix", 0.0);
            }).sum();
            int closingPaidWorkers = facilities.stream().mapToInt(f -> state.industryAccounts().stream()
                    .filter(a -> a.facilityId().equals(f.id())).mapToInt(IndustryAccount::paidWorkers).findFirst().orElse(0)).sum();
            long averagePaidWorkers = paidWorkerDays.getOrDefault(app, 0L) / DAYS;
            report.append(String.format(Locale.ROOT, "| %s | %s | %s | %d | %d | %d | %d | %.4f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f |%n",
                    app, owner.unlockedTechIds().contains(app),
                    com.spaceconquest.engine.technology.ApplicationProduction.canResearch(owner, app, true, catalog),
                    facilities.size(), facilities.stream().mapToInt(IndustrialFacility::allocatedWorkers).sum(), averagePaidWorkers, closingPaidWorkers,
                    facilities.stream().mapToDouble(f -> ProductionWork.quote(state, f, f.allocatedWorkers()).batchesPerDay()).sum(),
                    foodMatrixRated, averageOutput(production, app, "food_matrix"),
                    averageOutput(production, app, "harvested_crops"), averageOutput(production, app, "agricultural_biomass"),
                    averageOutput(production, app, "fine_food"), averageOutput(production, app, "exclusive_food")));
        }
    }

    private void appendPrimaryEmployment(StringBuilder report, GameState state, String body,
                                         Map<String, Long> paidWorkerDays,
                                         Map<String, Long> artisanActivityWorkerDays,
                                         long artisanWorkerDays, double artisanEffectiveWorkerDays) {
        var applicationsByProcess = new TreeMap<String, Set<String>>();
        var facilitiesByProcess = new TreeMap<String, Integer>();
        var assignedByProcess = new TreeMap<String, Long>();
        for (var facility : state.industrialFacilities()) {
            if (!body.equals(facility.planetId())) continue;
            var recipe = IndustryRecipeCatalog.find(facility.applicationId());
            if (recipe == null || recipe.work() == null) continue;
            String process = recipe.work().processType();
            if (!isPrimaryProcess(process)) continue;
            applicationsByProcess.computeIfAbsent(process, ignored -> new TreeSet<>()).add(facility.applicationId());
            facilitiesByProcess.merge(process, 1, Integer::sum);
            assignedByProcess.merge(process, (long) facility.allocatedWorkers(), Long::sum);
        }
        report.append("\n## Primary-sector employment\n\n")
                .append("Paid employment is the average over the audited days; assigned positions are capacity, not workers actually paid. Process types classify agriculture, forestry, fisheries, aquaculture and raw extraction. Food processing is excluded.\n\n")
                .append("| Process type | Applications | Facilities | Assigned workers | Average paid workers/day |\n")
                .append("| --- | ---: | ---: | ---: | ---: |\n");
        long totalAssigned = 0;
        long totalPaid = 0;
        for (var entry : applicationsByProcess.entrySet()) {
            long paid = entry.getValue().stream().mapToLong(app -> paidWorkerDays.getOrDefault(app, 0L)).sum() / DAYS;
            long assigned = assignedByProcess.getOrDefault(entry.getKey(), 0L);
            totalAssigned += assigned;
            totalPaid += paid;
            report.append(String.format(Locale.ROOT, "| %s | %d | %d | %d | %d |%n", entry.getKey(),
                    entry.getValue().size(), facilitiesByProcess.getOrDefault(entry.getKey(), 0), assigned, paid));
        }
        report.append(String.format(Locale.ROOT, "| **Total** | — | — | %d | %d |%n", totalAssigned, totalPaid))
                .append("This is a process-based count for the selected body, not a claim that its paid jobs reach the global 930-million reference.\n\n")
                .append("### Artisan work, counted separately\n\n")
                .append("Artisans share cohorts across activities. The table reports unique artisan headcount separately from occupied task-days so a cohort working multiple activities is not double-counted as people.\n\n")
                .append("| Measure | Average per day |\n| --- | ---: |\n")
                .append(String.format(Locale.ROOT, "| Artisan workers | %d |%n| Effective artisan worker-days | %.2f |%n",
                        artisanWorkerDays / DAYS, artisanEffectiveWorkerDays / DAYS));
        artisanActivityWorkerDays.forEach((activity, workerDays) -> report.append(String.format(Locale.ROOT,
                "| %s activity workers | %d |%n", activity, workerDays / DAYS)));
    }

    private boolean isPrimaryProcess(String process) {
        return Set.of("SOIL_CULTIVATION", "FIBER_CULTIVATION", "ANIMAL_HUSBANDRY", "FORESTRY",
                "FISHERIES", "AQUACULTURE", "EXTRACTION").contains(process);
    }

    private void appendFacilityEmployment(StringBuilder report, GameState state, String body) {
        var accounts = new HashMap<String, IndustryAccount>();
        state.industryAccounts().forEach(account -> accounts.put(account.facilityId(), account));
        var facilities = state.industrialFacilities().stream().filter(facility -> body.equals(facility.planetId()))
                .sorted(Comparator.comparing(IndustrialFacility::applicationId).thenComparing(IndustrialFacility::id))
                .toList();
        long positions = 0;
        long paid = 0;
        long zeroPaidFacilities = 0;
        report.append("\n## Facility positions and payroll at close\n\n")
                .append("Positions are facility staffing capacity, not people. Paid workers are actual closing payroll headcount. Positions without paid workers are unfilled facility capacity, not unemployed residents; household job assignments and artisans are reported separately above. Artisan work is self-employment rather than facility payroll. Unpaid family work is not represented as a separate category. Existing facilities with zero paid workers are listed with their operating decision.\n\n")
                .append("| Facility | Application | Owner | Ownership | Profession | Positions | Paid workers | Positions without paid workers | Zero paid | Wage bill today | Operating decision |\n")
                .append("| --- | --- | --- | --- | --- | ---: | ---: | ---: | --- | ---: | --- |\n");
        for (var facility : facilities) {
            var account = accounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()));
            var decision = state.businessLedger().operatingDecisions().get(facility.id());
            String reason = decision == null ? "not recorded" : decision.reason();
            int unfilled = Math.max(0, facility.allocatedWorkers() - account.paidWorkers());
            positions += facility.allocatedWorkers();
            paid += account.paidWorkers();
            if (account.paidWorkers() == 0) zeroPaidFacilities++;
            report.append(String.format(Locale.ROOT,
                    "| %s | %s | %s | %s | %s | %d | %d | %d | %s | %.2f | %s |%n",
                    facility.id(), facility.applicationId(), facility.ownerEntityId(), facility.ownershipType(),
                    facility.workerProfessionId(), facility.allocatedWorkers(), account.paidWorkers(), unfilled,
                    account.paidWorkers() == 0 ? "yes" : "no", account.wageCostsCredits(), reason));
        }
        report.append(String.format(Locale.ROOT,
                "\nClosing facility total: %d positions, %d paid workers, %d positions without paid workers across %d facilities; %d facilities have zero paid workers. These are closing-day values, not the daily average.\n",
                positions, paid, Math.max(0, positions - paid), facilities.size(), zeroPaidFacilities));
    }

    private void recordPaidWorkerDays(GameState state, String body, Map<String, Long> paidWorkerDays) {
        var applicationByFacility = new HashMap<String, String>();
        state.industrialFacilities().stream().filter(facility -> body.equals(facility.planetId()))
                .forEach(facility -> applicationByFacility.put(facility.id(), facility.applicationId()));
        state.industryAccounts().forEach(account -> {
            String application = applicationByFacility.get(account.facilityId());
            if (application != null) paidWorkerDays.merge(application, (long) account.paidWorkers(), Long::sum);
        });
    }

    private void recordArtisanWorkerDays(GameState state, String body, Map<String, Long> activityWorkerDays,
                                         long[] artisanWorkerDays, double[] effectiveWorkerDays) {
        state.householdAccounts().stream().filter(account -> body.equals(account.bodyId()))
                .map(HouseholdAccount::employment).forEach(employment -> {
                    artisanWorkerDays[0] += employment.artisanWorkers();
                    effectiveWorkerDays[0] += employment.artisanEffectiveWorkerDays();
                    employment.artisanActivityWorkers().forEach((activity, workers) ->
                            activityWorkerDays.merge(activity, workers, Long::sum));
                });
    }

    private double averageOutput(Map<String, Double> production, String app, String material) {
        return production.getOrDefault("app:" + app + ":" + material, 0.0) / DAYS;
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
        report.append("\n## Opening production target and opening reserves\n\n")
                .append(String.format(Locale.ROOT, "Ordinary target: %.2f kg/day; luxury target: %.2f kg/day. ", target.consumerKg(), target.luxuryKg()))
                .append(String.format(Locale.ROOT, "At opening, district facility cash is %.2f credits, market working cash is %.2f credits and the remaining empire treasury is %.2f credits.%n%n",
                        cash, state.marketAccounts().stream().filter(a -> a.hubId().equals(hub(state, body).id()))
                                .mapToDouble(MarketAccount::unsettledSalesCredits).sum(), owner.treasuryCredits()))
                .append(String.format(Locale.ROOT, "District rated industrial electricity: %.2f kWh/day; added generation: %.2f kWh/day. ", kwh, generation))
                .append("District assigned jobs: ").append(planned.stream().mapToLong(IndustrialFacility::allocatedWorkers).sum())
                .append(". All local assigned industry jobs: ").append(facilities.stream().mapToLong(IndustrialFacility::allocatedWorkers).sum())
                .append(". External input reserve days: `").append(new TreeMap<>(definition.externalReserveDays()))
                .append("`. These are finite startup buffers, not a sustained harvest guarantee.\n");
    }

    private void recordIndustry(GameState state, String body, Map<String, Double> production, Map<String, Double> sales,
            Map<String, Double> costs, Map<String, Double> inputCosts, Map<String, Double> wageCosts,
            Map<String, Double> powerCosts, Map<String, Double> maintenanceCosts,
            Map<String, Double> serviceAndFreightCosts, Map<String, Double> receipts,
            Map<String, Integer> idle, Map<String, Integer> reasons, Map<String, Double> transfers) {
        var facilities = new HashMap<String, IndustrialFacility>();
        state.industrialFacilities().stream().filter(f -> body.equals(f.planetId())).forEach(f -> facilities.put(f.id(), f));
        Map<String, Double> servicePayments = serviceAndFreightPayments(state);
        for (var account : state.industryAccounts()) {
            var facility = facilities.get(account.facilityId()); if (facility == null) continue;
            String app = facility.applicationId();
            account.producedKg().forEach((id, kg) -> {
                production.merge(id, kg, Double::sum);
                production.merge("app:" + app + ":" + id, kg, Double::sum);
            });
            account.soldKg().forEach((id, kg) -> sales.merge(id, kg, Double::sum));
            production.merge("app:" + app, account.producedKg().values().stream().mapToDouble(Double::doubleValue).sum(), Double::sum);
            sales.merge("app:" + app, account.soldKg().values().stream().mapToDouble(Double::doubleValue).sum(), Double::sum);
            inputCosts.merge(app, account.inputCostsCredits(), Double::sum);
            wageCosts.merge(app, account.wageCostsCredits(), Double::sum);
            powerCosts.merge(app, account.powerCostsCredits(), Double::sum);
            maintenanceCosts.merge(app, account.maintenanceCostsCredits(), Double::sum);
            double servicePayment = servicePayments.getOrDefault(facility.id(), 0.0);
            serviceAndFreightCosts.merge(app, servicePayment, Double::sum);
            costs.merge(app, account.inputCostsCredits() + account.wageCostsCredits() + account.powerCostsCredits()
                    + account.maintenanceCostsCredits(), Double::sum);
            receipts.merge(app, account.salesCredits(), Double::sum);
            transfers.merge(app, account.subsidyCredits(), Double::sum);
            if (account.producedKg().isEmpty()) idle.merge(app, 1, Integer::sum);
            var decision = state.businessLedger().operatingDecisions().get(facility.id());
            if (decision != null) reasons.merge(app + ": " + decision.reason(), 1, Integer::sum);
        }
    }

    private Map<String, Double> serviceAndFreightPayments(GameState state) {
        var payments = new HashMap<String, Double>();
        state.financialDebtLedger().journal().stream()
                .filter(batch -> batch.turn() == state.turn()
                        && batch.eventType().equals("FACTORY_SERVICE_PAYMENT"))
                .forEach(batch -> payments.merge(batch.referenceId(), batch.postings().stream()
                        .mapToDouble(com.spaceconquest.engine.economy.FinancialPosting::debitCredits).sum(), Double::sum));
        return payments;
    }

    private Map<String, Double> serviceAndFreightBillsDueByApplication(GameState state, String body) {
        var dueByApplication = new HashMap<String, Double>();
        for (var facility : state.industrialFacilities()) {
            if (!body.equals(facility.planetId())) continue;
            String serviceBill = BusinessServices.factoryServiceBill(facility.ownerEntityId(), facility.id());
            String freightBill = BusinessServices.factoryTransportBill(facility.ownerEntityId(), facility.id());
            double due = state.businessLedger().unpaidExpenses().getOrDefault(serviceBill, 0.0)
                    + state.businessLedger().unpaidExpenses().getOrDefault(freightBill, 0.0);
            dueByApplication.merge(facility.applicationId(), due, Double::sum);
        }
        return dueByApplication;
    }

    private void appendSupplierObservation(StringBuilder report, String application, double totalCost,
            Map<String, Double> production, Map<String, Double> sales, Map<String, Double> inputCosts,
            Map<String, Double> wageCosts, Map<String, Double> powerCosts, Map<String, Double> maintenanceCosts,
            Map<String, Double> serviceAndFreightCosts, Map<String, Double> serviceAndFreightDue,
            Map<String, Double> receipts,
            Map<String, Integer> idle, Map<String, Double> transfers) {
        double produced = production.getOrDefault("app:" + application, 0.0);
        double sold = sales.getOrDefault("app:" + application, 0.0);
        double serviceAndFreight = serviceAndFreightCosts.getOrDefault(application, 0.0);
        double serviceAndFreightOutstanding = serviceAndFreightDue.getOrDefault(application, 0.0);
        double fullCost = totalCost + serviceAndFreight + serviceAndFreightOutstanding;
        report.append(String.format(Locale.ROOT,
                "| %s | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.2f | %.6f | %.6f | %d | %.2f |%n",
                application, produced, sold, inputCosts.getOrDefault(application, 0.0),
                wageCosts.getOrDefault(application, 0.0), powerCosts.getOrDefault(application, 0.0),
                maintenanceCosts.getOrDefault(application, 0.0), serviceAndFreight,
                serviceAndFreightOutstanding, fullCost,
                receipts.getOrDefault(application, 0.0), produced <= 0 ? 0 : fullCost / produced,
                sold <= 0 ? 0 : receipts.getOrDefault(application, 0.0) / sold,
                idle.getOrDefault(application, 0), transfers.getOrDefault(application, 0.0)));
    }

    private void supplyQuotes(StringBuilder report, GameState state, String body) {
        var forecast = GridSupplyPricing.forecast(state);
        report.append("\n## Closing cost diagnostics\n\nGrid tariff credits/kWh: ")
                .append(forecast.tariffs().getOrDefault(body, 0.0)).append(".\n\n")
                .append("| Application | Assigned workers | Paid workers | Cash | Input expense today | Power expense today | Wage expense today | Rated batches/day | Allocated kWh | Readiness | Operating decision |\n")
                .append("| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- | --- |\n");
        for (var facility : state.industrialFacilities()) {
            if (!body.equals(facility.planetId()) || !List.of("consumer_goods_mfg", "industrial_surface_water_treatment", "household_sewage_containment",
                    "machine_tool_manufacturing", "machinery_manufacturing", "steel_casting_rolling",
                    "pig_iron_refining", "precast_concrete_manufacturing", "industrial_glass_manufacturing",
                    "electronics", "electronic_computers", "solar_panel_manufacturing",
                    "lead_acid_battery_manufacturing", "ferritic_stainless_steelmaking", "hot_dip_galvanizing",
                    "aluminum_refining", "bayer_alumina_refining", "carbon_anode_manufacturing", "cryolite_synthesis",
                    "copper_ore_mining", "copper_flotation", "copper_smelting", "copper_refining", "copper_water_recovery",
                    "hydrogen_fluoride_production", "fluorite_extraction", "water_electrolysis", "silicon_refining", "polysilicon_refining",
                    "hydrogen_chloride_synthesis", "tin_refining", "tin_copper_solder_manufacturing", "metallurgical_coal_mining",
                    "wood_chip_preparation", "graphite_electrode_manufacturing",
                    "industrial_soil_cultivation", "managed_pasture_forage", "livestock_food_production",
                    "artisanal_capture_fisheries", "industrial_capture_fisheries", "aquaculture_food_production",
                    "managed_forestry", "food_processing", "fine_food_preparation", "exclusive_food_preparation").contains(facility.applicationId())) continue;
            var account = state.industryAccounts().stream().filter(a -> a.facilityId().equals(facility.id())).findFirst().orElseThrow();
            var readiness = com.spaceconquest.engine.industry.FacilityOperatingReadiness.inspect(
                    state, facility.ownerEntityId(), facility.id());
            var decision = state.businessLedger().operatingDecisions().get(facility.id());
            String decisionText = decision == null ? "none" : String.format(Locale.ROOT, "%s; operate=%s; workers=%d; receipts=%.2f/%.2f",
                    decision.reason(), decision.operate(), decision.requestedWorkers(), decision.expectedReceipts(), decision.requiredReceipts());
            report.append(String.format(Locale.ROOT, "| %s | %d | %d | %.2f | %.2f | %.2f | %.2f | %.4f | %.2f | %s | %s |%n",
                    facility.applicationId(), facility.allocatedWorkers(), account.paidWorkers(), com.spaceconquest.engine.market.FacilitySupplyPricing.cash(state, facility),
                    account.inputCostsCredits(), account.powerCostsCredits(), account.wageCostsCredits(),
                    ProductionWork.quote(state, facility, facility.allocatedWorkers()).batchesPerDay(),
                    forecast.productionEnergyKwh().getOrDefault(facility.id(), 0.0), readiness.status(), decisionText));
        }
        appendMaintenanceSupplierInputs(report, state, body);
        report.append("\nFinite closing offers (not guaranteed sales):\n\n");
        com.spaceconquest.engine.market.FacilitySupplyPricing.offers(state, hub(state, body), forecast.tariffs().getOrDefault(body, .02), forecast.productionEnergyKwh())
                .stream().filter(o -> List.of("purified_water", "consumer_goods", "harvested_crops",
                        "food_matrix", "fine_food", "exclusive_food",
                        "animal_source_food", "refined_aluminum", "alumina", "carbon_anodes", "cryolite",
                        "refined_copper", "copper_concentrate", "blister_copper", "copper_ore", "caustic_soda",
                        "hydrogen_fluoride", "fluorite", "oxygen_gas", "hydrogen_gas", "copper_process_water").contains(o.materialId()))
                .forEach(o -> report.append(String.format(Locale.ROOT, "- %s from `%s`: %.2f kg/day at %.4f credits/kg; operating cost %.2f and daily capital reserve %.2f.%n",
                        o.materialId(), o.supplierId(), o.quantityKg(), o.retailPricePerKg(), o.operatingCosts(), o.capitalReserve())));
        report.append("\nConsumer assembly input prices per kg: ");
        IndustryRecipeCatalog.find("consumer_goods_mfg").inputsKg().keySet().stream().sorted().forEach(id -> {
            var order = hub(state, body).activeOrders().get(id);
            report.append(id).append('=').append(order == null ? "unavailable" : order.pricePerKg()).append("; ");
        });
        report.append('\n');
        appendConsumerGoodsInputReadiness(report, state, body);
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

    private void appendMaintenanceSupplierInputs(StringBuilder report, GameState state, String body) {
        var inputs = List.of("machine_tool_manufacturing", "machinery_manufacturing", "steel_casting_rolling",
                "pig_iron_refining", "precast_concrete_manufacturing", "industrial_glass_manufacturing",
                "industrial_rubber_compounding", "hot_dip_galvanizing", "solar_panel_manufacturing",
                "electronics", "electronic_computers", "lead_acid_battery_manufacturing");
        var localHub = hub(state, body);
        report.append("\n### Inputs for opening maintenance-material suppliers\n\n")
                .append("Local hub stock and each producer's own input buffer are separate.\n\n")
                .append("| Application | Facility | Input | Hub stock kg | Facility buffer kg | Required per batch kg |\n")
                .append("| --- | --- | --- | ---: | ---: | ---: |\n");
        for (String application : inputs) {
            var recipe = IndustryRecipeCatalog.find(application);
            for (var facility : state.industrialFacilities().stream().filter(value -> body.equals(value.planetId())
                    && application.equals(value.applicationId())).toList()) {
                var account = state.industryAccounts().stream().filter(value -> facility.id().equals(value.facilityId()))
                        .findFirst().orElse(IndustryAccount.empty(facility.id()));
                recipe.inputsKg().forEach((input, required) -> {
                    var order = localHub.activeOrders().get(input);
                    report.append(String.format(Locale.ROOT, "| %s | %s | %s | %.2f | %.2f | %.2f |%n",
                            application, facility.id(), input, order == null ? 0.0 : order.supplyKg(),
                            account.inputStockKg().getOrDefault(input, 0.0), required));
                });
            }
        }
    }

    private void appendMaintenanceProducerReadiness(StringBuilder report, GameState state, String body) {
        var applications = List.of("machinery_manufacturing", "pyro_iron_smelting", "pig_iron_refining",
                "ferritic_stainless_steelmaking", "austenitic_stainless_steelmaking");
        var accounts = state.industryAccounts().stream().collect(java.util.stream.Collectors.toMap(
                IndustryAccount::facilityId, account -> account));
        var powerForecast = com.spaceconquest.engine.industry.GridSupplyPricing.forecast(state);
        var grid = state.powerGrids().stream().filter(value -> body.equals(value.entityId())).findFirst().orElse(null);
        report.append("\n## Maintenance producer readiness at close\n\n")
                .append("Compares current-day output with quoted capacity and the current power forecast for the suppliers behind the remaining shortfalls.\n\n")
                .append(String.format(Locale.ROOT, "Local grid at close: generation %.2f kW, requested demand %.2f kW, brownout %s.%n%n",
                        grid == null ? 0.0 : grid.totalGenerationKw(), grid == null ? 0.0 : grid.totalDemandKw(),
                        grid == null ? "unknown" : grid.isDeficitBrownoutActive()))
                .append("| Application | Facility | Paid workers | Service coverage | Rated batches/day | Rated primary output kg/day | Actual primary output kg today | Rated work energy kWh/day | Forecast work energy kWh/day | Inputs in facility buffer kg | Work blocker | Operating decision |\n")
                .append("| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- | --- | --- |\n");
        for (String application : applications) for (var facility : state.industrialFacilities().stream()
                .filter(value -> body.equals(value.planetId()) && application.equals(value.applicationId())).toList()) {
            var account = accounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()));
            var recipe = IndustryRecipeCatalog.forFacility(state, facility);
            if (recipe == null) continue;
            var byproducts = recipe.infrastructure() == null ? Set.<String>of()
                    : Set.copyOf(recipe.infrastructure().byproductMaterialIds());
            var output = recipe.outputsKg().entrySet().stream()
                    .filter(entry -> !byproducts.contains(entry.getKey()))
                    .findFirst().orElse(recipe.outputsKg().entrySet().stream().findFirst().orElse(null));
            if (output == null) continue;
            var quote = ProductionWork.quote(state, facility, account.paidWorkers());
            var work = ProductionWork.definition(state, facility);
            var decision = state.businessLedger().operatingDecisions().get(facility.id());
            String inputs = account.inputStockKg().entrySet().stream().filter(entry -> entry.getValue() > 0)
                    .sorted(Map.Entry.comparingByKey()).map(entry -> entry.getKey() + "="
                            + String.format(Locale.ROOT, "%.2f", entry.getValue()))
                    .collect(java.util.stream.Collectors.joining(", "));
            double ratedOutput = quote.batchesPerDay() * output.getValue();
            double ratedEnergy = work == null ? 0.0 : quote.batchesPerDay() * work.energyKwhPerBatch();
            report.append(String.format(Locale.ROOT,
                    "| %s | %s | %d | %.4f | %.4f | %.2f | %.2f | %.2f | %.2f | %s | %s | %s |%n",
                    application, facility.id(), account.paidWorkers(),
                    state.businessLedger().serviceCoverageRatio(body, application), quote.batchesPerDay(),
                    ratedOutput, account.producedKg().getOrDefault(output.getKey(), 0.0), ratedEnergy,
                    powerForecast.productionEnergyKwh().getOrDefault(facility.id(), 0.0), inputs,
                    quote.blocker(), decision == null ? "none" : decision.reason()));
        }
    }

    private void printAnimalSupplyCheckpoint(GameState state, String body, int day) {
        var market = hub(state, body);
        var order = market.activeOrders().get("animal_source_food");
        var facility = state.industrialFacilities().stream().filter(value -> body.equals(value.planetId())
                && value.applicationId().equals("livestock_food_production")).findFirst().orElse(null);
        if (order == null || facility == null) return;
        var account = state.industryAccounts().stream().filter(value -> value.facilityId().equals(facility.id()))
                .findFirst().orElse(null);
        double held = account == null ? 0.0 : account.unsoldStockKg().getOrDefault("animal_source_food", 0.0);
        double target = com.spaceconquest.engine.industry.FactoryStaffing.replenishmentTargetKg(market,
                com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(facility.applicationId()),
                "animal_source_food");
        var inputs = account == null ? Map.<String, Double>of() : account.inputStockKg();
        var decision = state.businessLedger().operatingDecisions().get(facility.id());
        var quote = com.spaceconquest.engine.industry.ProductionWork.quote(state, facility, facility.allocatedWorkers());
        var grid = state.powerGrids().stream().filter(value -> body.equals(value.entityId())).findFirst().orElse(null);
        double workEnergy = com.spaceconquest.engine.industry.GridSupplyPricing.forecast(state)
                .productionEnergyKwh().getOrDefault(facility.id(), 0.0);
        if (day == 1) {
            assertTrue(quote.blocker().isBlank(), "livestock production is blocked: " + quote.blocker());
            assertTrue(quote.batchesPerDay() > 0, "opening livestock feed stocks should support production work");
        }
        System.out.printf(Locale.ROOT,
                "Animal source day %d: demand %.0f marketStock %.0f target %.0f supplierHeld %.0f produced %.0f residue %.0f sold %.0f paidWorkers %d decisionWorkers %d facilityCash %.0f inputCost %.0f powerCost %.0f grid %.0f/%.0f brownout %s workEnergy %.0f marketInputs %.0f/%.0f/%.0f facilityInputs %.0f/%.0f/%.0f/%.0f quote %.0f batches blocker %s optionInputs %s constraints %s decision %s%n",
                day, order.demandKg(), order.supplyKg(), target, held,
                account == null ? 0.0 : account.producedKg().getOrDefault("animal_source_food", 0.0),
                account == null ? 0.0 : account.producedKg().getOrDefault("animal_production_residue", 0.0),
                account == null ? 0.0 : account.soldKg().getOrDefault("animal_source_food", 0.0),
                account == null ? 0 : account.paidWorkers(),
                decision == null ? -1 : decision.requestedWorkers(),
                com.spaceconquest.engine.market.FacilitySupplyPricing.cash(state, facility),
                account == null ? 0.0 : account.inputCostsCredits(),
                account == null ? 0.0 : account.powerCostsCredits(),
                grid == null ? 0.0 : grid.totalGenerationKw(), grid == null ? 0.0 : grid.totalDemandKw(),
                grid != null && grid.isDeficitBrownoutActive(), workEnergy,
                market.activeOrders().get("pasture_forage").supplyKg(),
                market.activeOrders().get("agricultural_biomass").supplyKg(),
                market.activeOrders().get("harvested_crops").supplyKg(),
                inputs.getOrDefault("pasture_forage", 0.0), inputs.getOrDefault("agricultural_biomass", 0.0),
                inputs.getOrDefault("harvested_crops", 0.0), inputs.getOrDefault("distillers_grains", 0.0),
                quote.batchesPerDay(), quote.blocker(), com.spaceconquest.engine.industry.IndustryRecipeCatalog
                        .planForFacility(state, facility, inputs).recipe().inputsKg(),
                decision == null ? "none" : decision.constraints(),
                decision == null ? "none" : decision.reason());
    }

    private void printPublicProfitAudit(GameState state, String body, int day) {
        var facilities = state.industrialFacilities().stream().filter(facility -> body.equals(facility.planetId())
                && com.spaceconquest.engine.industry.IndustrialFacility.PUBLIC_STATE
                        .equals(facility.ownershipType()))
                .collect(java.util.stream.Collectors.toMap(
                        com.spaceconquest.engine.industry.IndustrialFacility::id, facility -> facility));
        var dayTransfers = state.financialDebtLedger().journal().stream()
                .filter(batch -> batch.turn() == state.turn())
                .filter(batch -> batch.eventType().equals("PUBLIC_FACILITY_SYSTEM_SURPLUS")
                        || batch.eventType().equals("PUBLIC_FACILITY_TAX_SETTLEMENT")
                        || batch.eventType().equals("PLANET_HUB_SYSTEM_SURPLUS")
                        || batch.eventType().equals("MARKET_HUB_PROFIT_TAX"))
                .toList();
        System.out.printf(Locale.ROOT, "Public profit audit day %d (%s)%n", day, body);
        System.out.printf(Locale.ROOT, "  positive public facility results %.0f; municipality transfers %s%n",
                state.industryAccounts().stream().filter(account -> facilities.containsKey(account.facilityId()))
                        .mapToDouble(account -> Math.max(0.0, account.realizedResultCredits())).sum(),
                dayTransfers.stream().flatMap(batch -> batch.postings().stream())
                        .filter(posting -> "MUNICIPAL_BALANCE_SHEET".equals(posting.accountType())
                                && body.equals(posting.accountId()))
                        .collect(java.util.stream.Collectors.groupingBy(posting -> posting.accountClass(),
                                java.util.stream.Collectors.summingDouble(
                                        com.spaceconquest.engine.economy.FinancialPosting::debitCredits))));
        var municipalJournalByEvent = state.financialDebtLedger().journal().stream()
                .filter(batch -> batch.turn() == state.turn())
                .flatMap(batch -> batch.postings().stream().filter(posting ->
                        "MUNICIPAL_BALANCE_SHEET".equals(posting.accountType())
                                && body.equals(posting.accountId())).map(posting -> Map.entry(
                        batch.eventType(), posting.debitCredits() - posting.creditCredits())))
                .collect(java.util.stream.Collectors.groupingBy(Map.Entry::getKey,
                        java.util.TreeMap::new, java.util.stream.Collectors.summingDouble(Map.Entry::getValue)));
        System.out.printf(Locale.ROOT, "  all municipal journal net debits by event %s%n", municipalJournalByEvent);
        state.industryAccounts().stream().filter(account -> facilities.containsKey(account.facilityId())
                        && account.realizedResultCredits() > 0.0)
                .sorted(java.util.Comparator.comparingDouble(
                        com.spaceconquest.engine.industry.IndustryAccount::realizedResultCredits).reversed())
                .limit(12).forEach(account -> {
                    var facility = facilities.get(account.facilityId());
                    System.out.printf(Locale.ROOT,
                            "  %s %s sales %.0f inputs %.0f wages %.0f power %.0f maintenance %.0f result %.0f cash %.0f sold %s%n",
                            facility.applicationId(), facility.id(), account.salesCredits(), account.inputCostsCredits(),
                            account.wageCostsCredits(), account.powerCostsCredits(), account.maintenanceCostsCredits(),
                            account.realizedResultCredits(), account.operatingCashCredits(), account.soldKg());
                });
        dayTransfers.stream().filter(batch -> batch.postings().stream().anyMatch(posting ->
                        "MUNICIPAL_BALANCE_SHEET".equals(posting.accountType()) && body.equals(posting.accountId())))
                .sorted(java.util.Comparator.comparingDouble((com.spaceconquest.engine.economy.FinancialPostingBatch batch) ->
                        batch.postings().stream().mapToDouble(posting -> posting.debitCredits()
                                + posting.creditCredits()).sum()).reversed())
                .limit(20).forEach(batch -> System.out.printf(Locale.ROOT,
                        "  transfer %s %s %s%n", batch.eventType(), batch.referenceId(), batch.postings()));
    }

    private void appendFoodPriceObservation(StringBuilder report, int day, GameState state, String body) {
        var market = state.commercialHubs().stream().filter(hub -> body.equals(hub.entityId())).findFirst().orElse(null);
        if (market == null) return;
        var localFacilityIds = state.industrialFacilities().stream().filter(facility -> body.equals(facility.planetId()))
                .map(IndustrialFacility::id).collect(java.util.stream.Collectors.toSet());
        for (String material : List.of("harvested_crops", "food_matrix", "fine_food", "exclusive_food", "animal_source_food")) {
            var order = market.activeOrders().get(material);
            if (order == null) continue;
            double demand = order.demandKg();
            double reference = MarketProcessor.basePricePerKg(material);
            var paidUse = market.stockHistory().average(material, day + 1L);
            double heldOutput = state.industryAccounts().stream().filter(account -> localFacilityIds.contains(account.facilityId()))
                    .mapToDouble(account -> account.unsoldStockKg().getOrDefault(material, 0.0)).sum();
            report.append(String.format(Locale.ROOT,
                    "| %d | %s | %.0f | %.0f | %.0f | %.0f | %d | %d | %.3f | %.4f | %.4f | %.3f |%n",
                    day, material, order.supplyKg(), heldOutput, demand, paidUse.dailyWithdrawalKg(),
                    paidUse.observedDays(), paidUse.stockoutDays(), demand <= 0 ? 0 : order.supplyKg() / demand,
                    reference, order.pricePerKg(), reference <= 0 ? 0 : order.pricePerKg() / reference));
        }
    }

    private void appendFoodSupplierStockAudit(StringBuilder report, GameState state, String body) {
        var facilities = state.industrialFacilities().stream().filter(facility -> body.equals(facility.planetId()))
                .collect(java.util.stream.Collectors.toMap(IndustrialFacility::id, facility -> facility));
        var heldBySource = new java.util.TreeMap<String, Double>();
        var sourceFacilities = new java.util.HashMap<String, java.util.Set<String>>();
        for (IndustryAccount account : state.industryAccounts()) {
            var facility = facilities.get(account.facilityId());
            if (facility == null) continue;
            for (String material : List.of("food_matrix", "fine_food", "exclusive_food", "animal_source_food",
                    "harvested_crops")) {
                double held = account.unsoldStockKg().getOrDefault(material, 0.0);
                if (held <= 0) continue;
                String key = facility.applicationId() + "|" + material;
                heldBySource.merge(key, held, Double::sum);
                sourceFacilities.computeIfAbsent(key, ignored -> new java.util.HashSet<>()).add(facility.id());
            }
        }
        report.append("\n## Food stocks held by producer\n\n")
                .append("Closing supplier inventory is listed by application. It is separate from market stock and is not counted as paid consumer withdrawal.\n\n")
                .append("| Application | Material | Facilities holding stock | Unsold stock kg |\n")
                .append("| --- | --- | ---: | ---: |\n");
        heldBySource.forEach((key, held) -> {
            String[] parts = key.split("\\|", 2);
            report.append(String.format(Locale.ROOT, "| %s | %s | %d | %.0f |%n", parts[0], parts[1],
                    sourceFacilities.getOrDefault(key, java.util.Set.of()).size(), held));
        });
    }

    private void appendCopperObservation(StringBuilder marketReport, StringBuilder lineReport,
                                         int day, GameState state, String body) {
        var market = state.commercialHubs().stream()
                .filter(hub -> body.equals(hub.entityId())).findFirst().orElse(null);
        if (market == null) return;
        for (String material : List.of("copper_concentrate", "blister_copper", "refined_copper")) {
            var order = market.activeOrders().get(material);
            if (order == null) continue;
            marketReport.append(String.format(Locale.ROOT, "| %d | %s | %.0f | %.0f | %.4f |%n",
                    day, material, order.supplyKg(), order.demandKg(), order.pricePerKg()));
        }
        Map<String, IndustrialFacility> facilities = state.industrialFacilities().stream()
                .filter(facility -> body.equals(facility.planetId()))
                .collect(java.util.stream.Collectors.toMap(IndustrialFacility::id, facility -> facility));
        for (String application : List.of("copper_smelting", "copper_refining", "copper_scrap_refining")) {
            long workers = 0;
            double produced = 0, sold = 0, inputs = 0, wages = 0, power = 0, receipts = 0, unsold = 0;
            for (IndustryAccount account : state.industryAccounts()) {
                var facility = facilities.get(account.facilityId());
                if (facility == null || !application.equals(facility.applicationId())) continue;
                workers += account.paidWorkers();
                produced += account.producedKg().values().stream().mapToDouble(Double::doubleValue).sum();
                sold += account.soldKg().values().stream().mapToDouble(Double::doubleValue).sum();
                inputs += account.inputCostsCredits();
                wages += account.wageCostsCredits();
                power += account.powerCostsCredits();
                receipts += account.salesCredits();
                unsold += account.unsoldStockKg().values().stream().mapToDouble(Double::doubleValue).sum();
            }
            lineReport.append(String.format(Locale.ROOT,
                    "| %d | %s | %d | %.0f | %.0f | %.2f | %.2f | %.2f | %.2f | %.0f | %.6f | %.6f |%n",
                    day, application, workers, produced, sold, inputs, wages, power, receipts, unsold,
                    produced <= 0 ? 0 : (inputs + wages + power) / produced,
                    sold <= 0 ? 0 : receipts / sold));
        }
    }

    private void assertPrimarySupplyReady(GameState state, String body) {
        for (String application : List.of("industrial_soil_cultivation", "managed_forestry", "managed_pasture_forage")) {
            var facility = state.industrialFacilities().stream().filter(value -> body.equals(value.planetId())
                    && value.applicationId().equals(application)).findFirst().orElse(null);
            assertNotNull(facility, application + " should be present in the contemporary opening");
            var recipe = IndustryRecipeCatalog.find(application);
            assertTrue(recipe.farming().permits(state, facility),
                    application + " should fit its compatible opening land pool");
            var quote = ProductionWork.quote(state, facility, facility.allocatedWorkers());
            assertTrue(quote.batchesPerDay() > 0,
                    application + " should quote opening work; blocker=" + quote.blocker());
        }
    }

    private void assertOpeningIndustryHasPaidPayroll(GameState state, String body) {
        var openingDefinition = com.spaceconquest.engine.scenario.OpeningIndustryDefinition.load().stream()
                .filter(value -> value.scenario() == GameStartScenario.PRE_SPACE_FLIGHT
                        && value.empireId().equals("terran_confederation"))
                .findFirst().orElseThrow();
        var duplicateRoots = openingDefinition.roots().keySet().stream().filter(application ->
                state.industrialFacilities().stream().filter(facility -> body.equals(facility.planetId())
                        && application.equals(facility.applicationId())).count() != 1).toList();
        assertTrue(duplicateRoots.isEmpty(),
                "Each planned opening root should have one sized facility with its own funded input buffer: " + duplicateRoots);
        var unpaid = state.industrialFacilities().stream()
                .filter(facility -> body.equals(facility.planetId()) && facility.allocatedWorkers() > 0)
                .filter(facility -> state.industryAccounts().stream()
                        .filter(account -> facility.id().equals(account.facilityId()))
                        .mapToInt(IndustryAccount::paidWorkers).findFirst().orElse(0) == 0)
                .map(facility -> {
                    var account = state.industryAccounts().stream()
                            .filter(value -> facility.id().equals(value.facilityId())).findFirst().orElse(null);
                    return facility.applicationId() + "[" + facility.id() + ",owner=" + facility.ownerEntityId()
                            + ",type=" + facility.ownershipType() + ",workers=" + facility.allocatedWorkers()
                            + ",cash=" + (account == null ? "missing" : account.operatingCashCredits()) + "]";
                }).sorted().toList();
        assertTrue(unpaid.isEmpty(), "Opening production facilities must have paid staff before day one: " + unpaid);
    }

    private void appendConsumerGoodsInputReadiness(StringBuilder report, GameState state, String body) {
        var recipe = IndustryRecipeCatalog.find("consumer_goods_mfg");
        var localHub = hub(state, body);
        report.append("\nConsumer goods input readiness (closing snapshot):\n\n")
                .append("| Input | Hub stock kg | Facility buffer kg | Required per batch kg | Assay |\n")
                .append("| --- | ---: | ---: | ---: | --- |\n");
        recipe.inputsKg().forEach((id, kg) -> {
            var order = localHub.activeOrders().get(id);
            var actual = order == null || order.oreInventory().lots().isEmpty() ? "none"
                    : order.oreInventory().assay(id, order.supplyKg()).sameElementalComposition(OreAssay.standard(id))
                    ? "matches" : "differs";
            double buffered = state.industryAccounts().stream().filter(value -> value.facilityId().equals(
                    state.industrialFacilities().stream().filter(f -> body.equals(f.planetId())
                            && f.applicationId().equals("consumer_goods_mfg")).map(IndustrialFacility::id)
                            .findFirst().orElse("")))
                    .mapToDouble(value -> value.inputStockKg().getOrDefault(id, 0.0)).findFirst().orElse(0.0);
            report.append(String.format(Locale.ROOT, "| %s | %.2f | %.2f | %.2f | %s |%n", id,
                    order == null ? 0 : order.supplyKg(), buffered, kg, actual));
        });
        var facility = state.industrialFacilities().stream().filter(value -> body.equals(value.planetId())
                && value.applicationId().equals("consumer_goods_mfg")).findFirst().orElse(null);
        if (facility != null) {
            int paid = state.industryAccounts().stream().filter(value -> value.facilityId().equals(facility.id()))
                    .mapToInt(IndustryAccount::paidWorkers).findFirst().orElse(0);
            var quote = ProductionWork.quote(state, facility, paid);
            var inputPlan = MaterialGradePolicy.planMarketInputs(recipe.inputsKg(), quote.batchesPerDay(),
                    MaterialGradePolicy.marketStock(state, facility, localHub), MaterialGradePolicy.catalog());
            var powerForecast = GridSupplyPricing.forecast(state);
            report.append(String.format(Locale.ROOT,
                    "\nPaid crew: %d; batches at paid crew: %.6f; batches covered by closing market stock: %.6f; requested power kW: %.2f; forecast work energy kWh: %.2f; work blocker: %s.\n",
                    paid, quote.batchesPerDay(), inputPlan.batches(), ProductionWork.requestedKw(state, facility, paid),
                    powerForecast.productionEnergyKwh().getOrDefault(facility.id(), 0.0), quote.blocker()));
        }
        report.append("Assay accepted: ").append(AssayProcess.accepts(recipe, localHub)).append(".\n");
    }

    private void stocks(StringBuilder report, GameState initial, GameState closing, String body,
                        Map<String, Double> production, Map<String, Double> sales) {
        report.append("\n## Local commodity observations\n\n")
                .append("Production and market sales are cumulative across local facilities. Stock is hub inventory only; unsold producer stock remains separate.\n\n")
                .append("| Commodity | Opening stock kg | Closing stock kg | Closing demand kg/day | Closing price | Produced kg | Sold kg |\n")
                .append("| --- | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (String id : List.of("purified_water", "household_wastewater", "reclaimed_household_water", "food_matrix", "fine_food", "exclusive_food",
                "animal_source_food", "harvested_crops", "agricultural_biomass", "pasture_forage", "field_crop_seed_stock",
                "ammonium_nitrate_fertilizer", "urea_fertilizer", "phosphates", "potash", "consumer_goods",
                "luxury_goods", "refined_aluminum", "alumina", "carbon_anodes", "cryolite", "refined_copper", "blister_copper",
                "copper_concentrate", "copper_ore", "caustic_soda", "industrial_glass", "tin_copper_solder",
                "bio_polymers", "activated_carbon", "hydrated_lime", "precious_metal_contacts", "refined_rare_earths", "nitrates",
                "silicon", "metallurgical_silicon", "quartz_rock", "metallurgical_coal", "wood_chips", "graphite_electrodes",
                "hydrochloric_acid", "hydrogen_fluoride", "fluorite", "oxygen_gas", "hydrogen_gas", "refined_tin",
                "tin_concentrate", "copper_process_water", "petrochemical_naphtha", "ethylene", "propylene",
                "butadiene", "benzene", "cracker_heavy_fraction", "kiln_water_vapor")) {
            var first = hub(initial, body).activeOrders().getOrDefault(id, new MarketOrder(id, 0, 0, 0, 0));
            var last = hub(closing, body).activeOrders().getOrDefault(id, new MarketOrder(id, 0, 0, 0, 0));
            report.append(String.format(Locale.ROOT, "| %s | %.2f | %.2f | %.2f | %.4f | %.2f | %.2f |%n", id,
                    first.supplyKg(), last.supplyKg(), last.demandKg(), last.pricePerKg(),
                    production.getOrDefault(id, 0.0), sales.getOrDefault(id, 0.0)));
        }
    }

    private void appendMaintenanceSupplyAudit(StringBuilder report, GameState initial, GameState closing,
            String body, Map<String, Double> production) {
        var dailyNeed = new TreeMap<String, Double>();
        for (var facility : initial.industrialFacilities()) {
            if (!body.equals(facility.planetId())) continue;
            FacilityMaintenancePolicy.dailyMaterialRequirements(initial, facility)
                    .forEach((material, kg) -> dailyNeed.merge(material, kg, Double::sum));
        }
        var localHub = hub(closing, body);
        report.append("\n## Construction-material maintenance supply\n\n")
                .append("Opening facilities' daily replacement requirement at the configured annual rate, compared with realized local production over this run. Market stock and demand show whether that output was available for maintenance purchases. This is a supply diagnostic, not a claim that every produced kilogram was reserved for upkeep.\n\n")
                .append("Higher grades satisfy lower-grade maintenance requirements and are included in production, stock and demand totals.\n\n")
                .append("| Required material | Eligible local grades | Opening maintenance need kg/day | Local production kg/day | Closing hub stock kg | Closing market demand kg/day | Closing price |\n")
                .append("| --- | --- | ---: | ---: | ---: | ---: | ---: |\n");
        dailyNeed.forEach((material, required) -> {
            var eligibleIds = MaterialGradePolicy.qualifyingMaterialIds(material, MaterialGradePolicy.catalog());
            double localProduction = eligibleIds.stream().mapToDouble(id -> production.getOrDefault(id, 0.0)).sum();
            double localStock = eligibleIds.stream().mapToDouble(id -> localHub.activeOrders()
                    .getOrDefault(id, new MarketOrder(id, 0, 0, 0, 0)).supplyKg()).sum();
            double localDemand = eligibleIds.stream().mapToDouble(id -> localHub.activeOrders()
                    .getOrDefault(id, new MarketOrder(id, 0, 0, 0, 0)).demandKg()).sum();
            double price = eligibleIds.stream().map(localHub.activeOrders()::get).filter(Objects::nonNull)
                    .mapToDouble(MarketOrder::pricePerKg).min().orElse(0.0);
            report.append(String.format(Locale.ROOT, "| %s | %s | %.4f | %.4f | %.2f | %.4f | %.4f |%n",
                    material, String.join(", ", eligibleIds), required, localProduction / DAYS,
                    localStock, localDemand, price));
        });
    }

    private void appendFoodProducerInputReadiness(StringBuilder report, GameState state, String body) {
        var localHub = hub(state, body);
        report.append("\nFood producer input readiness at close. Market stock and facility buffer are listed separately.\n\n")
                .append("| Application | Facility | Paid workers | Input | Hub stock kg | Facility buffer kg | Required per batch kg | Work blocker |\n")
                .append("| --- | --- | ---: | --- | ---: | ---: | ---: | --- |\n");
        for (String application : List.of("food_processing", "fine_food_preparation", "exclusive_food_preparation",
                "livestock_food_production", "aquaculture_food_production", "biofuel_production")) {
            var recipe = IndustryRecipeCatalog.find(application);
            for (var facility : state.industrialFacilities().stream().filter(value -> body.equals(value.planetId())
                    && application.equals(value.applicationId())).toList()) {
                var account = state.industryAccounts().stream().filter(value -> facility.id().equals(value.facilityId()))
                        .findFirst().orElse(IndustryAccount.empty(facility.id()));
                var quote = ProductionWork.quote(state, facility, account.paidWorkers());
                recipe.inputsKg().forEach((input, required) -> {
                    var order = localHub.activeOrders().get(input);
                    report.append(String.format(Locale.ROOT, "| %s | %s | %d | %s | %.2f | %.2f | %.2f | %s |%n",
                            application, facility.id(), account.paidWorkers(), input,
                            order == null ? 0.0 : order.supplyKg(), account.inputStockKg().getOrDefault(input, 0.0),
                            required, quote.blocker()));
                });
            }
        }
    }

    private void appendFertilizerProcessReadiness(StringBuilder report, GameState state, String body) {
        var hub = hub(state, body);
        report.append("\nFertilizer process input gates at close. Market assay shows whether actual traded lots match the fixed recipe.\n\n")
                .append("| Application | Work blocker | Assay accepted | Input assay match | Input assays | Input stock kg |\n")
                .append("| --- | --- | --- | --- | --- | ---: |\n");
        for (var facility : state.industrialFacilities().stream().filter(value -> body.equals(value.planetId())
                && List.of("urea_fertilizer_production", "ammonium_nitrate_fertilizer_production")
                .contains(value.applicationId())).toList()) {
            var recipe = IndustryRecipeCatalog.find(facility.applicationId());
            var account = state.industryAccounts().stream().filter(value -> facility.id().equals(value.facilityId()))
                    .findFirst().orElse(IndustryAccount.empty(facility.id()));
            boolean matchingInputs = recipe.inputsKg().keySet().stream().allMatch(input -> {
                var order = hub.activeOrders().get(input);
                return order == null || order.oreInventory().lots().isEmpty()
                        || order.oreInventory().assay(input, order.supplyKg())
                        .sameElementalComposition(OreAssay.standard(input));
            });
            String assays = recipe.inputsKg().keySet().stream().map(input -> {
                var order = hub.activeOrders().get(input);
                var actual = order == null ? OreAssay.standard(input)
                        : order.oreInventory().assay(input, order.supplyKg());
                return input + "=" + actual.elementsKg(100.0) + "/standard="
                        + OreAssay.standard(input).elementsKg(100.0);
            }).collect(java.util.stream.Collectors.joining("; "));
            report.append(String.format(Locale.ROOT, "| %s | %s | %s | %s | %s | %s |%n",
                    facility.applicationId(), ProductionWork.quote(state, facility, account.paidWorkers()).blocker(),
                    AssayProcess.accepts(recipe, hub), matchingInputs, assays, account.inputStockKg()));
        }
    }

    private void appendProducerChainHoldings(StringBuilder report, GameState state, String body) {
        var producers = Map.of("ammonium_nitrate_fertilizer", "ammonium_nitrate_fertilizer_production",
                "urea_fertilizer", "urea_fertilizer_production", "phosphates", "phosphates_mining",
                "potash", "potash_mining", "bio_polymers", "biomass_processing");
        var facilities = state.industrialFacilities().stream().filter(facility -> body.equals(facility.planetId()))
                .collect(java.util.stream.Collectors.toMap(IndustrialFacility::id, facility -> facility));
        var accounts = state.industryAccounts().stream()
                .collect(java.util.stream.Collectors.toMap(IndustryAccount::facilityId, account -> account));
        var orders = hub(state, body).activeOrders();
        report.append("\nSelected producer-chain market and producer-held stock at close; producer-held output has not entered hub inventory.\n\n")
                .append("| Commodity | Hub stock kg | Hub demand kg/day | Producer-held output kg | Producer input stocks |\n")
                .append("| --- | ---: | ---: | ---: | --- |\n");
        producers.forEach((commodity, application) -> {
            var order = orders.getOrDefault(commodity, new MarketOrder(commodity, 0, 0, 0, 0));
            double[] heldOutput = new double[1];
            var inputStock = new java.util.TreeMap<String, Double>();
            facilities.values().stream().filter(facility -> application.equals(facility.applicationId()))
                    .map(facility -> accounts.get(facility.id())).filter(java.util.Objects::nonNull).forEach(account -> {
                        heldOutput[0] += account.unsoldStockKg().getOrDefault(commodity, 0.0);
                        account.inputStockKg().forEach((material, kg) -> inputStock.merge(material, kg, Double::sum));
                    });
            String heldInputs = inputStock.entrySet().stream().filter(entry -> entry.getValue() > 0.01)
                    .map(entry -> entry.getKey() + "=" + String.format(Locale.ROOT, "%.2f", entry.getValue()))
                    .collect(java.util.stream.Collectors.joining(", "));
            report.append(String.format(Locale.ROOT, "| %s | %.2f | %.2f | %.2f | %s |%n",
                    commodity, order.supplyKg(), order.demandKg(), heldOutput[0], heldInputs));
        });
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
                .append("Supplier nameplate assumes configured crews and available research rather than funded inputs or electricity. Actual output is the ")
                .append(DAYS).append("-day average. Other local consumers compete for the same supply.\n\n")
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
            String stocks = hub.activeOrders().entrySet().stream()
                    .map(entry -> entry.getKey() + "=" + entry.getValue().supplyKg())
                    .collect(java.util.stream.Collectors.joining(", "));
            if (com.spaceconquest.engine.market.MarketStoragePolicy.capacityLimited(state, hub.entityId()))
                assertTrue(total <= hub.storageCapacityKg() + .01,
                        hub.id() + " stored=" + total + " capacity=" + hub.storageCapacityKg() + " resources=" + stocks);
            hub.activeOrders().values().forEach(o -> assertTrue(Double.isFinite(o.supplyKg()) && o.supplyKg() >= 0));
        }
        state.corporations().forEach(c -> assertTrue(Double.isFinite(c.liquidCapitalReserves()) && c.liquidCapitalReserves() >= 0));
        state.marketAccounts().forEach(a -> assertTrue(Double.isFinite(a.unsettledSalesCredits()) && a.unsettledSalesCredits() >= 0));
        state.householdAccounts().forEach(a -> assertTrue(Double.isFinite(a.savingsCredits()) && a.savingsCredits() >= 0));
        state.geologicalDeposits().forEach(d -> assertTrue(d.remainingVolumeKg() >= 0 && d.remainingVolumeKg() <= d.initialVolumeKg()));
    }

    private double inventoryMass(PlanetaryBalanceSheet sheet, String sector) {
        return sheet.municipalMaterials().sectorAssets().getOrDefault(sector, OreInventory.empty())
                .lots().stream().mapToDouble(OreLot::massKg).sum();
    }

    private Map<String, Double> municipalAssetMassBySector(GameState state, String body) {
        var sheet = state.planetaryBalanceSheets().stream().filter(value -> body.equals(value.planetId()))
                .findFirst().orElseThrow();
        var result = new TreeMap<String, Double>();
        sheet.municipalMaterials().sectorAssets().keySet().forEach(sector ->
                result.put(sector, inventoryMass(sheet, sector)));
        return Map.copyOf(result);
    }

    private void assertNoUnorderedMunicipalExpansion(Map<String, Double> opening,
                                                     PlanetaryBalanceSheet current) {
        opening.forEach((sector, openingKg) -> {
            double currentKg = inventoryMass(current, sector);
            assertTrue(Math.round(currentKg) <= Math.round(openingKg) + 1,
                    sector + " maintenance alone must not expand the opening municipal asset base");
        });
    }

    private void appendMunicipalAssetMassAudit(StringBuilder report, Map<String, Double> opening,
                                               GameState closing, String body) {
        report.append("\n## Municipal asset replacement check\n\n")
                .append("Regular upkeep may restore retired material but cannot increase the opening asset base. Expansion needs a separate funded project.\n\n")
                .append("| Public sector | Opening asset mass kg | Closing asset mass kg | Change kg |\n")
                .append("| --- | ---: | ---: | ---: |\n");
        var finalMass = municipalAssetMassBySector(closing, body);
        opening.forEach((sector, kg) -> report.append(String.format(Locale.ROOT,
                "| %s | %.0f | %.0f | %.0f |%n", sector, kg, finalMass.getOrDefault(sector, 0.0),
                finalMass.getOrDefault(sector, 0.0) - kg)));
    }

    private String replacementCostDrivers(GameState state, String body, Map<String, Double> needs) {
        return needs.entrySet().stream().sorted(Comparator.comparingDouble((Map.Entry<String, Double> entry) ->
                        entry.getValue() * MunicipalAssetReplacementDemand.unitPrice(state, body, entry.getKey()))
                        .reversed()).limit(3).map(entry -> entry.getKey() + "=" + String.format(Locale.ROOT,
                        "%.2f", entry.getValue() * MunicipalAssetReplacementDemand.unitPrice(state, body, entry.getKey())))
                .collect(java.util.stream.Collectors.joining(","));
    }

    private CommercialHub hub(GameState state, String body) {
        return state.commercialHubs().stream().filter(h -> body.equals(h.entityId())).findFirst().orElseThrow();
    }

    private double weighted(List<HouseholdAccount> accounts, ToDoubleFunction<HouseholdAccount> metric) {
        long people = accounts.stream().mapToLong(HouseholdAccount::headcount).sum();
        return people == 0 ? 1 : accounts.stream().mapToDouble(a -> a.headcount() * metric.applyAsDouble(a)).sum() / people;
    }
}
