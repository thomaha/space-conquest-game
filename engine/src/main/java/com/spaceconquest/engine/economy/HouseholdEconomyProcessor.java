package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameClock;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.EngineTickPerformanceDiagnostics;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.PopulationProcessor;
import com.spaceconquest.engine.Profession;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.RespirationPolicy;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.OrbitalAtmosphereDay;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.demographics.CitizenCohort;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.PowerBillingProcessor;
import com.spaceconquest.engine.ship.ShipyardWorkCapacity;
import com.spaceconquest.engine.market.MarketPurchaseQueue;
import com.spaceconquest.engine.market.MarketHubPricing;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Pays funded jobs, collects personal tax and clears daily household demand against local stock. */
public class HouseholdEconomyProcessor {
    private record ServiceDemand(Map<String, Double> baselineUnitsByCategory,
                                 Map<String, Double> purchasedSurplusUnitsByCategory) {
        private double baselineUnits() { return baselineUnitsByCategory.values().stream().mapToDouble(Double::doubleValue).sum(); }
        private double totalUnits() { return baselineUnits() + purchasedSurplusUnitsByCategory.values().stream().mapToDouble(Double::doubleValue).sum(); }
    }
    private static final String ORBITAL_MODULE_PAYROLL_APPLICATION = "orbital_yard_module_payroll";
    private static final int WORKING_AGE = 18;
    private static final int RETIREMENT_AGE = 65;
    private static final double PENSION_CREDITS_PER_RETIREE = 0.05;
    private static final String SECONDARY_GOOD = "consumer_goods";
    private static final String LUXURY_GOOD = "luxury_goods";
    private static final LabourForceParticipationPolicy LABOUR_FORCE_POLICY = LabourForceParticipationPolicy.load();
    private static final HealthWorkforcePolicy HEALTH_WORKFORCE = HealthWorkforcePolicy.load();
    private static final ArtisanFishingPolicy ARTISAN_FISHING_POLICY = ArtisanFishingPolicy.load();
    private static final ArtisanForestryPolicy ARTISAN_FORESTRY_POLICY = ArtisanForestryPolicy.load();
    private static final ArtisanHuntingPolicy ARTISAN_HUNTING_POLICY = ArtisanHuntingPolicy.load();
    private static final ArtisanMiningPolicy ARTISAN_MINING_POLICY = ArtisanMiningPolicy.load();
    private static final ArtisanWorkforcePolicy ARTISAN_WORKFORCE_POLICY = ArtisanWorkforcePolicy.load();
    private static final ArtisanFoodReservePolicy ARTISAN_FOOD_RESERVE_POLICY = ArtisanFoodReservePolicy.load();
    private static final HouseholdSavingsSpendingPolicy SAVINGS_SPENDING_POLICY = HouseholdSavingsSpendingPolicy.load();
    private static final HouseholdDepositPolicy DEPOSIT_POLICY = HouseholdDepositPolicy.current();
    private static final PublicSectorStaffingPolicy PUBLIC_STAFFING = PublicSectorStaffingPolicy.load();
    private final PopulationProcessor populationProcessor = new PopulationProcessor();
    private final HouseholdJobMobility jobMobility = new HouseholdJobMobility();

    public TurnResult process(GameState input, List<Race> races) {
        return process(input, races, GameClock.beginsNewMonthAtTurn(input.turn(), GameClock.START_TIME));
    }

    public TurnResult process(GameState input, List<Race> races, boolean monthlyHiringReview) {
        return process(input, races, monthlyHiringReview, null);
    }

    public TurnResult process(GameState input, List<Race> races, boolean monthlyHiringReview,
                              MarketPurchaseQueue sharedPurchases) {
        GameState prepared = com.spaceconquest.engine.industry.FactoryConstruction.prepare(input, sharedPurchases);
        return processPrepared(prepared, races, monthlyHiringReview, sharedPurchases,
                com.spaceconquest.engine.industry.GridSupplyPricing.prices(prepared));
    }

    public TurnResult process(GameState input, List<Race> races, boolean monthlyHiringReview,
                              MarketPurchaseQueue sharedPurchases, Map<String, Double> energyPrices) {
        GameState prepared = com.spaceconquest.engine.industry.FactoryConstruction.prepare(input, sharedPurchases);
        return processPrepared(prepared, races, monthlyHiringReview, sharedPurchases, energyPrices);
    }

    public TurnResult processPrepared(GameState state, List<Race> races, boolean monthlyHiringReview,
                                      MarketPurchaseQueue sharedPurchases, Map<String, Double> energyPrices) {
        return processPrepared(state, races, monthlyHiringReview, sharedPurchases, energyPrices, Map.of());
    }

    /** Applies verified artisan net earnings keyed by body/race/profession without counting them as payroll. */
    public TurnResult processPrepared(GameState state, List<Race> races, boolean monthlyHiringReview,
                                      MarketPurchaseQueue sharedPurchases, Map<String, Double> energyPrices,
                                      Map<String, ArtisanHouseholdIncome> selfEmploymentIncomeByHousehold) {
        selfEmploymentIncomeByHousehold = new HashMap<>(validSelfEmploymentIncome(selfEmploymentIncomeByHousehold));
        CorporateDividendSettlement.Result dividendSettlement = CorporateDividendSettlement.settle(state);
        Map<String, Double> dividendsByHouseholdStratum = dividendSettlement.dailyIncomePerResidentByBodyRaceStratum();
        var payrollFacilities = new ArrayList<IndustrialFacility>();
        state.surveyTeams().stream().filter(t -> t.fleetId().isBlank()).filter(t -> com.spaceconquest.engine.industry.SurveyOperations.controls(state, t.empireId(), t.bodyId()))
                .map(com.spaceconquest.engine.industry.SurveyTeam::payrollJob).forEach(payrollFacilities::add);
        payrollFacilities.addAll(state.industrialFacilities());
        payrollFacilities.addAll(com.spaceconquest.engine.industry.FactoryConstruction.payrollJobs(state));
        var industryPayrollFacilities = IndustryJobSlots.prioritizeCriticalInfrastructure(payrollFacilities);
        Map<String, Race> raceById = new HashMap<>();
        for (Race race : races) raceById.put(race.id(), race);
        Map<String, HouseholdAccount> previous = new HashMap<>();
        for (HouseholdAccount account : state.householdAccounts())
            previous.merge(account.key(), account, HouseholdAccountAggregation::merge);
        Map<String, CommercialHub> hubs = new LinkedHashMap<>();
        for (CommercialHub hub : state.commercialHubs()) hubs.put(hub.id(), hub.observeDay(state.turn()));
        Map<MarketPurchaseQueue.StockKey, Double> openingStock = new HashMap<>();
        for (var hub : hubs.values()) for (var order : hub.activeOrders().values())
            openingStock.put(new MarketPurchaseQueue.StockKey(hub.id(), order.resourceId()), order.supplyKg());
        var purchases = sharedPurchases == null
                ? new MarketPurchaseQueue(openingStock, Map.of()) : sharedPurchases;
        Map<String, MarketAccount> marketAccounts = new HashMap<>();
        for (MarketAccount account : state.marketAccounts()) marketAccounts.put(account.hubId(), account);
        Map<String, com.spaceconquest.engine.ecology.WildResourceStock> wildStocks = new LinkedHashMap<>();
        for (var stock : state.wildResourceStocks()) wildStocks.put(stock.id(), stock);
        Map<String, Map<String, com.spaceconquest.engine.ecology.WildResourceStock>> wildStocksByBody =
                wildStocksByBody(wildStocks);
        Map<String, com.spaceconquest.engine.industry.GeologicalDeposit> geologicalDeposits = new LinkedHashMap<>();
        for (var deposit : state.geologicalDeposits()) geologicalDeposits.put(deposit.id(), deposit);
        Map<String, Map<String, com.spaceconquest.engine.industry.GeologicalDeposit>> depositsByBody =
                depositsByBody(geologicalDeposits);
        Map<String, Corporation> corporations = new LinkedHashMap<>();
        for (Corporation corporation : dividendSettlement.corporations()) corporations.put(corporation.id(), corporation);
        Map<String, Empire> empires = new LinkedHashMap<>();
        for (Empire empire : state.empires()) empires.put(empire.id(), empire);
        Map<String, IndustryAccount> industryAccounts = new LinkedHashMap<>();
        for (IndustryAccount account : state.industryAccounts()) industryAccounts.put(account.facilityId(), account);
        Map<String, Map<String, Double>> retainedFoodByHousehold = retainedFoodByHousehold(
                state, payrollFacilities, industryAccounts);
        Map<String, Integer> industryJobs = new HashMap<>();
        for (IndustrialFacility facility : payrollFacilities) {
            var decision = state.businessLedger().operatingDecisions().get(facility.id());
            int requested = decision == null ? Math.max(0, facility.allocatedWorkers()) : decision.requestedWorkers();
            if (com.spaceconquest.engine.logistics.InfrastructureService.find(facility.applicationId()) != null)
                requested = (int) Math.min(requested, facility.productionEquipment().referenceCrew());
            IndustryJobSlots.add(industryJobs, facility, requested);
        }
        for (OrbitalStation station : state.orbitalStations()) {
            for (IndustrialFacility job : orbitalYardJobs(state, station)) {
                IndustryJobSlots.add(industryJobs, job, job.allocatedWorkers());
            }
        }
        Map<String, Integer> paidWorkersByFacility = new HashMap<>();
        Map<String, Double> wagesByFacility = new HashMap<>();
        Map<String, Double> outputCompensationByFacility = new HashMap<>();
        List<ArtisanPayment> artisanPayments = new ArrayList<>();
        Map<String, PayrollSource> payrollSourcesByFacility = new HashMap<>();
        Map<String, Double> taxByBody = new HashMap<>();
        Map<String, Double> grossWagesByBody = new HashMap<>();
        Map<String, Double> publicWagesByBody = new HashMap<>();
        Map<String, Double> serviceWagesByBody = new HashMap<>();
        HouseholdSaleJournal saleJournal = new HouseholdSaleJournal(dividendSettlement.financialDebtLedger(), state.turn());
        Map<String, Double> infrastructureWagesBySystem = new HashMap<>();
        Map<String, Double> welfareByBody = new HashMap<>();
        List<HouseholdAccount> accounts = new ArrayList<>();
        Map<String, Map<String, Double>> provisionsByStation = new HashMap<>();
        Map<String, OrbitalAtmosphereDay> atmosphereDaysByStation = new HashMap<>();
        Map<String, ServiceDeliveryRecord> serviceDeliveryRecords = new HashMap<>();

        var educationServices = WorkforceSkillPolicy.educationServices(state);
        for (SolarSystem system : state.solarSystems()) {
            Empire empire = state.empires().stream()
                    .filter(candidate -> candidate.controlledSystemIds().contains(system.id()))
                    .findFirst().orElse(null);
            if (empire == null || (empire.societyStructure() != null
                    && empire.societyStructure().toLowerCase().contains("hive"))) continue;
            SystemEconomy economy = state.systemEconomies().stream()
                    .filter(item -> item.systemId().equals(system.id()) && item.empireId().equals(empire.id()))
                    .findFirst().orElse(null);
            long systemPopulation = SystemEconomyPopulation.count(state, system.id());
            Map<String, Long> publicJobs = publicJobs(economy, systemPopulation);
            Map<String, Long> publicTrainingDemand = new HashMap<>(publicJobs);
            limitPublicHiring(state, empire.id(), system.id(), publicJobs, monthlyHiringReview);
            for (Planet planet : system.planets()) {
                processBody(state, planet.id(), true, planet.atmosphere(), system.id(), empire, planet.populations(),
                        residentialHousingCoverage(state, planet.id(), planet.atmosphere(), planet.populations(), raceById), economy, educationServices,
                        payrollFacilities, industryPayrollFacilities, raceById, previous, publicJobs, publicTrainingDemand, industryJobs, corporations,
                        empires, industryAccounts, paidWorkersByFacility, wagesByFacility, payrollSourcesByFacility,
                        hubs, marketAccounts, taxByBody, grossWagesByBody, publicWagesByBody,
                        serviceWagesByBody,
                        infrastructureWagesBySystem,
                        welfareByBody, accounts, energyPrices, purchases, null, null, saleJournal, serviceDeliveryRecords,
                        selfEmploymentIncomeByHousehold, outputCompensationByFacility, artisanPayments,
                        retainedFoodByHousehold, wildStocksByBody.computeIfAbsent(planet.id(), ignored -> new LinkedHashMap<>()),
                        depositsByBody.computeIfAbsent(planet.id(), ignored -> new LinkedHashMap<>()), dividendsByHouseholdStratum);
                for (Moon moon : planet.moons()) {
                    processBody(state, moon.id(), true, moon.atmosphere(), system.id(), empire, moon.populations(),
                            residentialHousingCoverage(state, moon.id(), moon.atmosphere(), moon.populations(), raceById), economy, educationServices,
                            payrollFacilities, industryPayrollFacilities, raceById, previous, publicJobs, publicTrainingDemand, industryJobs, corporations,
                            empires, industryAccounts, paidWorkersByFacility, wagesByFacility, payrollSourcesByFacility,
                            hubs, marketAccounts, taxByBody, grossWagesByBody, publicWagesByBody,
                            serviceWagesByBody,
                            infrastructureWagesBySystem,
                            welfareByBody, accounts, energyPrices, purchases, null, null, saleJournal, serviceDeliveryRecords,
                            selfEmploymentIncomeByHousehold, outputCompensationByFacility, artisanPayments,
                            retainedFoodByHousehold, wildStocksByBody.computeIfAbsent(moon.id(), ignored -> new LinkedHashMap<>()),
                            depositsByBody.computeIfAbsent(moon.id(), ignored -> new LinkedHashMap<>()), dividendsByHouseholdStratum);
                }
            }
            for (var station : state.orbitalStations()) {
                if (!system.id().equals(station.systemId()) || station.populations().isEmpty()) continue;
                Map<String, Double> provisions = new HashMap<>(station.storedCargoKg());
                provisionsByStation.put(station.id(), provisions);
                var stationAtmosphere = OrbitalAtmosphereDay.begin(station, raceById, provisions);
                atmosphereDaysByStation.put(station.id(), stationAtmosphere);
                List<IndustrialFacility> stationJobs = new ArrayList<>(payrollFacilities);
                stationJobs.addAll(orbitalYardJobs(state, station));
                List<IndustrialFacility> stationIndustryPayrollJobs =
                        IndustryJobSlots.prioritizeCriticalInfrastructure(stationJobs);
                processBody(state, station.id(), false, "none", system.id(), empire, station.populations(),
                        ResidentialHousingCoverage.evaluateEnclosed(station.habitationCapacityByAtmosphereProfile(),
                                station.populations(), raceById), economy, educationServices,
                        stationJobs, stationIndustryPayrollJobs, raceById, previous, publicJobs, publicTrainingDemand, industryJobs,
                        corporations, empires, industryAccounts, paidWorkersByFacility,
                        wagesByFacility, payrollSourcesByFacility, hubs, marketAccounts, taxByBody, grossWagesByBody,
                        publicWagesByBody, serviceWagesByBody, infrastructureWagesBySystem, welfareByBody, accounts, energyPrices, purchases, provisions,
                        stationAtmosphere, saleJournal, serviceDeliveryRecords, selfEmploymentIncomeByHousehold,
                        outputCompensationByFacility, artisanPayments, retainedFoodByHousehold,
                        wildStocksByBody.computeIfAbsent(station.id(), ignored -> new LinkedHashMap<>()),
                        depositsByBody.computeIfAbsent(station.id(), ignored -> new LinkedHashMap<>()),
                        dividendsByHouseholdStratum);
            }
            for (var belt : system.asteroidBelts()) {
                if (belt.populations().isEmpty()) continue;
                processBody(state, belt.id(), false, "none", system.id(), empire, belt.populations(), Map.of(), economy, educationServices,
                        payrollFacilities, industryPayrollFacilities, raceById, previous, publicJobs, publicTrainingDemand, industryJobs,
                        corporations, empires, industryAccounts, paidWorkersByFacility,
                        wagesByFacility, payrollSourcesByFacility, hubs, marketAccounts, taxByBody, grossWagesByBody,
                        publicWagesByBody, serviceWagesByBody, infrastructureWagesBySystem, welfareByBody, accounts, energyPrices, purchases,
                        null, null, saleJournal, serviceDeliveryRecords, selfEmploymentIncomeByHousehold,
                        outputCompensationByFacility, artisanPayments, retainedFoodByHousehold,
                        wildStocksByBody.computeIfAbsent(belt.id(), ignored -> new LinkedHashMap<>()),
                        depositsByBody.computeIfAbsent(belt.id(), ignored -> new LinkedHashMap<>()),
                        dividendsByHouseholdStratum);
            }
        }
        wildStocksByBody.values().forEach(wildStocks::putAll);
        depositsByBody.values().forEach(geologicalDeposits::putAll);
        var coalescedAccounts = HouseholdAccountAggregation.coalesce(accounts);
        accounts.clear();
        accounts.addAll(coalescedAccounts);
        retainEstates(state, accounts, previous, hubs, marketAccounts, saleJournal);
        if (sharedPurchases == null) purchases.finish();
        Set<String> orbitalBodies = state.orbitalStations().stream()
                .map(com.spaceconquest.engine.macrostructure.OrbitalStation::id)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        BusinessLedger serviceOpening = state.businessLedger();
        for (var entry : serviceDeliveryRecords.entrySet())
            serviceOpening = serviceOpening.withServiceDeliveryRecord(entry.getKey(), entry.getValue());
        BusinessLedger business = settleHouseholdServiceReceipts(state, serviceOpening, accounts, state.turn());
        business = com.spaceconquest.engine.industry.FactoryConstruction.recordPayroll(business,
                paidWorkersByFacility);
        return new TurnResult(HouseholdWaterService.sanitation(accounts, orbitalBodies), updateStationPayroll(state.orbitalStations(),
                paidWorkersByFacility, wagesByFacility, provisionsByStation, atmosphereDaysByStation), List.copyOf(hubs.values()),
                List.copyOf(corporations.values()), List.copyOf(empires.values()),
                marketAccounts.values().stream()
                        .sorted(Comparator.comparing(MarketAccount::hubId)).toList(),
                Map.copyOf(taxByBody), Map.copyOf(grossWagesByBody), Map.copyOf(publicWagesByBody),
                Map.copyOf(serviceWagesByBody),
                Map.copyOf(welfareByBody), Map.copyOf(paidWorkersByFacility),
                        Map.copyOf(wagesByFacility), List.copyOf(industryAccounts.values()),
                Map.copyOf(infrastructureWagesBySystem), business, Map.copyOf(payrollSourcesByFacility),
                saleJournal.ledger(), List.copyOf(artisanPayments), Map.copyOf(outputCompensationByFacility),
                List.copyOf(wildStocks.values()), List.copyOf(geologicalDeposits.values()));
    }

    private BusinessLedger settleHouseholdServiceReceipts(GameState state, BusinessLedger opening,
                                                           List<HouseholdAccount> accounts, long turn) {
        Map<String, Double> receipts = new TreeMap<>();
        Map<String, Double> transportReceipts = new TreeMap<>();
        Map<String, Map<String, Double>> categoryDemandByBody = new HashMap<>();
        var categories = ServiceCategoryPolicy.load();
        var economiesBySystem = new HashMap<String, SystemEconomy>();
        state.systemEconomies().forEach(economy -> economiesBySystem.put(economy.systemId(), economy));
        for (HouseholdAccount account : accounts) {
            SystemEconomy economy = economiesBySystem.get(account.systemId());
            double privateSocial = PrivateSocialServiceDemand.forPopulation(economy, account.headcount())
                    .paidCredits(account, economy, categories);
            double generalServices = Math.max(0, account.serviceSpendingCredits()
                    - account.transportSpendingCredits() - privateSocial);
            receipts.merge(account.bodyId(), generalServices, Double::sum);
            transportReceipts.merge(account.bodyId(), account.transportSpendingCredits(), Double::sum);
            categories.residentDemand(account.headcount(), account.incomeStratum())
                    .forEach((category, amount) -> categoryDemandByBody
                            .computeIfAbsent(account.bodyId(), ignored -> new HashMap<>())
                            .merge(category, amount * categories.categories().get(category).dailyUnitCostCredits(), Double::sum));
        }
        BusinessLedger updated = opening;
        for (String bodyId : opening.serviceDeliveryByBody().keySet()) {
            var record = updated.serviceDeliveryRecord(bodyId).beginReceiptTurn(turn);
            updated = updated.withServiceDeliveryRecord(bodyId, record);
        }
        for (var receipt : receipts.entrySet()) {
            double transport = transportReceipts.getOrDefault(receipt.getKey(), 0.0);
            double service = receipt.getValue();
            if (service <= 0 && transport <= 0) continue;
            var categoryReceipts = ServiceReceiptAllocation.split(service,
                    categoryDemandByBody.getOrDefault(receipt.getKey(), Map.of()),
                    ServiceReceiptAllocation.Payer.HOUSEHOLD);
            var record = updated.serviceDeliveryRecord(receipt.getKey())
                    .receivePayments(service, 0, 0, categoryReceipts, turn)
                    .receivePayments(transport, 0, 0, Map.of(), turn)
                    .withPrivateTransportReceipt(transport);
            updated = updated.withServiceDeliveryRecord(receipt.getKey(), record);
        }
        return updated;
    }

    private void retainEstates(GameState state, List<HouseholdAccount> accounts, Map<String, HouseholdAccount> previous,
                               Map<String, CommercialHub> hubs, Map<String, MarketAccount> markets,
                               HouseholdSaleJournal saleJournal) {
        long turn = state.turn();
        Set<String> active = new HashSet<>(); accounts.forEach(a -> active.add(a.key()));
        for (var old : previous.values()) {
            if (active.contains(old.key()) || old.savingsCredits() == 0 && !old.durables().hasCustody()
                    && !old.water().hasCustody() && old.foodPantry().isEmpty()
                    && old.artisanInventory().isEmpty()) continue;
            var sale = HouseholdGoodsMarket.sell(state, turn, old.bodyId(),
                    retireDurables(state, turn, old.empireId(), old.incomeStratum(),
                            old.durables()), hubs, markets,
                    saleJournal.demandBasketCreditsByHub());
            saleJournal.record(old.key(), "durables", sale.hubPayments());
            var water = HouseholdWaterService.settle(state, turn, old.bodyId(), old.water(), 0,
                    com.spaceconquest.engine.industry.OreInventory.empty(), hubs, markets,
                    HouseholdWaterPolicy.load().wastewaterFraction(), saleJournal.demandBasketCreditsByHub());
            saleJournal.record(old.key(), "wastewater", water.hubPayments());
            accounts.add(new HouseholdAccount(old.bodyId(), old.systemId(), old.empireId(), old.raceId(),
                    old.professionId(), 0, old.savingsCredits() + sale.credits() + water.credits(), 0, 0, 0, 0,
                    Map.of(), 1, 1, 0, 0, old.wellbeing().withNeedGroups(
                            old.wellbeing().subsistence().assess(turn, Map.of(), Map.of()), Map.of()),
                    HouseholdEmployment.none(), sale.goods(), water.water())
                    .withFoodPantry(old.foodPantry()).withArtisanInventory(old.artisanInventory())
                    .withIncomeStatus(old.incomeStatus()));
        }
    }

    private HouseholdDurables retireDurables(GameState state, long turn, String ownerId, String incomeStratum,
                                              HouseholdDurables durables) {
        var applicationLevels = new HashMap<String, Integer>();
        HouseholdDemandPolicy.load().durables().values().stream()
                .flatMap(rule -> rule.embeddedComponents().values().stream())
                .map(HouseholdDemandPolicy.EmbeddedComponent::collectionApplicationId)
                .filter(applicationId -> applicationId != null).distinct()
                .forEach(applicationId -> applicationLevels.put(applicationId,
                        state.developmentKnowledge().level(state, ownerId, applicationId)));
        return durables.retireForStratum(turn, incomeStratum, applicationLevels);
    }

    private void processBody(GameState state, String bodyId, boolean planetarySurface, String atmosphere,
                             String systemId, Empire empire,
                             List<Population> populations,
                             Map<String, ResidentialHousingCoverage.Coverage> housingCoverage,
                             SystemEconomy economy, WorkforceSkillPolicy.EducationServices educationServices,
                             List<IndustrialFacility> facilities, List<IndustrialFacility> industryPayrollFacilities,
                             Map<String, Race> races,
                             Map<String, HouseholdAccount> previous, Map<String, Long> publicJobs,
                             Map<String, Long> publicTrainingDemand,
                             Map<String, Integer> industryJobs,
                             Map<String, Corporation> corporations, Map<String, Empire> empires,
                             Map<String, IndustryAccount> industryAccounts,
                             Map<String, Integer> paidWorkersByFacility,
                             Map<String, Double> wagesByFacility, Map<String, PayrollSource> payrollSourcesByFacility,
                             Map<String, CommercialHub> hubs,
                             Map<String, MarketAccount> marketAccounts, Map<String, Double> taxes,
                             Map<String, Double> grossWages, Map<String, Double> publicWages,
                             Map<String, Double> serviceWages,
                             Map<String, Double> infrastructureWages,
                             Map<String, Double> welfareByBody,
                             List<HouseholdAccount> accounts, Map<String, Double> energyPrices,
                             MarketPurchaseQueue purchases, Map<String, Double> provisions,
                             OrbitalAtmosphereDay stationAtmosphere, HouseholdSaleJournal saleJournal,
                             Map<String, ServiceDeliveryRecord> serviceDeliveryRecords,
                             Map<String, ArtisanHouseholdIncome> selfEmploymentIncomeByHousehold,
                             Map<String, Double> outputCompensationByFacility,
                             List<ArtisanPayment> artisanPayments,
                             Map<String, Map<String, Double>> retainedFoodByHousehold,
                             Map<String, com.spaceconquest.engine.ecology.WildResourceStock> wildStocks,
                             Map<String, com.spaceconquest.engine.industry.GeologicalDeposit> geologicalDeposits,
                             Map<String, Double> dividendsByHouseholdStratum) {
        long turn = state.turn();
        long bodyStartedAt = EngineTickPerformanceDiagnostics.start();
        int startingHouseholdCount = accounts.size();
        Map<String, com.spaceconquest.engine.ecology.WildResourceStock> bodyWildStocks = wildStocks;
        List<com.spaceconquest.engine.ecology.WildResourceStock> currentWildStocks =
                List.copyOf(bodyWildStocks.values());
        Set<String> fishingResourceIds = ARTISAN_FISHING_POLICY.harvestResourceIds();
        boolean forestOpportunity = ARTISAN_WORKFORCE_POLICY.recurringSeasonOccursInCurrentPeriod(turn,
                ARTISAN_FORESTRY_POLICY.harvestSeasonStartDay(), ARTISAN_FORESTRY_POLICY.harvestSeasonDays())
                && currentWildStocks.stream().anyMatch(stock ->
                ARTISAN_FORESTRY_POLICY.biomassResourceId().equals(stock.resourceId()) && stock.biomassKg() > 0);
        boolean huntingOpportunity = ARTISAN_WORKFORCE_POLICY.recurringSeasonOccursInCurrentPeriod(turn,
                ARTISAN_HUNTING_POLICY.harvestSeasonStartDay(), ARTISAN_HUNTING_POLICY.harvestSeasonDays())
                && currentWildStocks.stream().anyMatch(stock ->
                ARTISAN_HUNTING_POLICY.biomassResourceId().equals(stock.resourceId()) && stock.biomassKg() > 0);
        boolean fishingOpportunity = currentWildStocks.stream().anyMatch(stock ->
                fishingResourceIds.contains(stock.resourceId()) && stock.biomassKg() > 0
                        && ARTISAN_WORKFORCE_POLICY.recurringSeasonOccursInCurrentPeriod(turn,
                        stock.artisanSeasonStartDay(), stock.artisanSeasonDays()));
        double tariff = energyPrices.getOrDefault(bodyId, 0.0);
        ServiceSectorPolicy servicePolicy = ServiceSectorPolicy.load();
        ServiceCategoryPolicy serviceCategories = ServiceCategoryPolicy.load();
        var serviceOpeningRecord = state.businessLedger().serviceDeliveryRecord(bodyId);
        List<HouseholdAccount> previousBodyAccounts = previous.values().stream()
                .filter(account -> bodyId.equals(account.bodyId())).toList();
        ServiceDemand priorServiceDemand = requiredServiceDemand(state, populations, bodyId, facilities,
                industryAccounts, paidWorkersByFacility, previousBodyAccounts, servicePolicy, economy);
        ArtisanLabourPolicy artisanPolicy = ArtisanLabourPolicy.load();
        Map<String, Double> priorCategoryDemand = totalCategoryDemand(priorServiceDemand);
        double requiredDirectServiceBudget = serviceCategories.requirementCredits(priorCategoryDemand);
        double directServiceBudget = serviceOpeningRecord.lastSettledTurn() < 0
                ? requiredDirectServiceBudget * servicePolicy.unobservedServiceCoverage()
                : Math.min(requiredDirectServiceBudget, serviceOpeningRecord.directServiceReceiptsCredits());
        Map<String, Long> desiredServiceWorkers = serviceCategories.fundedWorkers(
                priorCategoryDemand, directServiceBudget);
        Map<String, Long> servicePositionsRemaining = new HashMap<>(desiredServiceWorkers);
        Map<String, Long> trainingJobs = new HashMap<>(publicTrainingDemand);
        serviceCategories.categories().forEach((category, definition) ->
                trainingJobs.put(definition.workerProfessionId(), desiredServiceWorkers.getOrDefault(category, 0L)));
        long bodyPopulation = populations.stream().mapToLong(Population::totalCount).sum();
        var privateSocialServices = PrivateSocialServiceDemand.forPopulation(economy, bodyPopulation);
        double privateSocialCoverage = privateSocialServices.fundedCoverage(previousBodyAccounts, economy,
                serviceCategories, servicePolicy.unobservedServiceCoverage(),
                serviceOpeningRecord.lastSettledTurn() >= 0);
        Map<String, Long> privateSocialPositionsRemaining = new HashMap<>(
                PrivateSocialServiceDemand.privateWorkerTargets(economy, bodyPopulation,
                        privateSocialCoverage, privateSocialCoverage));
        privateSocialPositionsRemaining.forEach((profession, workers) ->
                trainingJobs.merge(profession, workers, Long::sum));
        Map<String, List<CitizenCohort>> groups = new TreeMap<>();
        var distribution = jobMobility.distributeWithTransitions(bodyId, systemId, populations,
                previous, trainingJobs, facilities, industryJobs, economy,
                educationServices.coverage(empire.id(), systemId, bodyId), turn);
        var artisanCustody = HouseholdArtisanCustody.allocate(bodyId, previous,
                distribution.artisanEntrantsByProfession(), distribution.artisanExitsByProfession());
        for (CitizenCohort cohort : distribution.cohorts()) {
            groups.computeIfAbsent(cohort.raceId() + "/" + cohort.professionId() + "/"
                            + cohort.incomeStratumId(),
                    ignored -> new ArrayList<>()).add(cohort);
        }
        var counts = new TreeMap<String, Long>();
        groups.values().forEach(cs -> cs.forEach(c -> counts.merge(HouseholdAccount.key(bodyId,
                c.raceId(), c.professionId(), c.incomeStratumId()), c.headcount(), Long::sum)));
        var custody = HouseholdDurableCustody.allocate(bodyId, counts, previous);
        previous.replaceAll((key, old) -> custody.containsKey(key) ? old.withDurables(custody.get(key)) : old);
        var savings = HouseholdSavingsCustody.allocate(bodyId, counts, previous);
        saleJournal.recordSavingsReassignment(bodyId, previous, savings);
        previous.replaceAll((key, old) -> savings.containsKey(key)
                ? old.withSavingsCredits(savings.get(key)) : old);
        Map<String, Map<String, Double>> retainedHouseholdStocks = allocateRetainedFood(bodyId, groups,
                retainedFoodByHousehold);
        var householdNeedsPolicy = HouseholdNeedsPolicy.load();
        var artisanGoodsPolicy = ArtisanConsumerGoodsPolicy.load();
        var artisanFarmingPolicy = ArtisanFarmingPolicy.load();
        var artisanLandAccess = artisanFarmingPolicy.landAccess(state, bodyId);
        double artisanLandRemaining = artisanLandAccess.unclaimedLandHectares();
        double artisanLandRetention = artisanLandAccess.retainedClaimFraction();
        var orderedGroups = new ArrayList<>(groups.values());
        orderedGroups.sort(java.util.Comparator.comparing(cohorts -> bodyId + "/" + cohorts.getFirst().raceId()
                + "/" + cohorts.getFirst().professionId() + "/" + cohorts.getFirst().incomeStratumId()));
        Map<String, Long> artisanEntrantsByRaceTier = artisanEntrantsByRaceTier(
                distribution.artisanEntrantsByProfession());
        Map<String, Long> artisanEntrantsByRace = new HashMap<>();
        artisanEntrantsByRaceTier.forEach((key, workers) -> artisanEntrantsByRace.merge(
                key.substring(0, key.indexOf('/')), workers, Long::sum));
        Map<String, Double> miningShortfall = localMiningShortfall(bodyId, hubs);
        double bodyHealthSatisfaction = healthServiceCoverage(state, empire.id(), systemId, bodyId,
                bodyPopulation);
        for (List<CitizenCohort> cohorts : orderedGroups) {
            CitizenCohort first = cohorts.getFirst();
            long headcount = cohorts.stream().mapToLong(CitizenCohort::headcount).sum();
            long working = cohorts.stream().filter(c -> c.ageBracket() >= WORKING_AGE
                    && c.ageBracket() < RETIREMENT_AGE).mapToLong(CitizenCohort::headcount).sum();
            long retired = cohorts.stream().filter(c -> c.ageBracket() >= RETIREMENT_AGE)
                    .mapToLong(CitizenCohort::headcount).sum();
            String key = HouseholdAccount.key(bodyId, first.raceId(), first.professionId(),
                    first.incomeStratumId());
            HouseholdAccount priorHousehold = previous.get(key);
            String sourceKey = first.raceId() + "/" + first.professionId() + "/" + first.incomeStratumId();
            Map<String, Long> sourceProfessions = distribution.sourceProfessionsByTarget()
                    .getOrDefault(sourceKey, Map.of());
            Map<String, HouseholdIncomeStatus> sourceStatuses = new HashMap<>();
            sourceProfessions.keySet().forEach(sourceToken -> {
                String[] sourceParts = sourceToken.split("\\|", 2);
                if (sourceParts.length != 2) return;
                HouseholdAccount source = previous.get(HouseholdAccount.key(bodyId, first.raceId(),
                        sourceParts[0], sourceParts[1]));
                if (source != null) sourceStatuses.put(sourceToken, source.incomeStatus());
            });
            HouseholdIncomeStatus incomeStatus = priorHousehold == null
                    ? HouseholdIncomeStatusInheritance.forNewProfession(first.professionId(),
                            first.incomeStratumId(), sourceProfessions, sourceStatuses)
                    : priorHousehold.incomeStatus();
            if ("artisan".equals(first.professionId()) && !"artisan".equals(incomeStatus.stratumId()))
                incomeStatus = incomeStatus.withStratum("artisan");
            String householdStratum = incomeStatus.stratumId();
            Map<String, Double> foodStock = new HashMap<>();
            Map<String, Double> artisanInputStock = new HashMap<>();
            HouseholdArtisanInventory previousArtisanInventory = priorHousehold == null
                    ? HouseholdArtisanInventory.empty()
                    : artisanCustody.sourceInputsByHousehold().getOrDefault(key,
                            priorHousehold.artisanInventory());
            HouseholdFoodPantry previousArtisanFood = priorHousehold == null
                    ? HouseholdFoodPantry.empty()
                    : artisanCustody.sourceFoodByHousehold().getOrDefault(key,
                            priorHousehold.foodPantry());
            double artisanLand = previousArtisanInventory.farmlandHectares() * artisanLandRetention;
            long previousArtisanWorkers = priorHousehold == null ? 0
                    : priorHousehold.employment().artisanWorkers();
            Map<String, Long> priorActivityWorkers = priorHousehold == null
                    ? new HashMap<>() : new HashMap<>(artisanCustody.sourceActivitiesByHousehold()
                    .getOrDefault(key, priorHousehold.employment().artisanActivityWorkers()));
            if ("artisan".equals(first.professionId())) {
                double share = artisanTierShare(first.raceId(), first.incomeStratumId(),
                        artisanEntrantsByRaceTier, artisanEntrantsByRace);
                scaleCounts(artisanCustody.artisanActivitiesByRace()
                        .getOrDefault(first.raceId(), Map.of()), share)
                        .forEach((activity, workers) -> priorActivityWorkers.merge(activity, workers, Long::sum));
            }
            else artisanCustody.transferredActivitiesByRaceProfession()
                    .getOrDefault(first.raceId() + "/" + first.professionId() + "/"
                            + first.incomeStratumId(), Map.of())
                    .forEach((activity, workers) -> priorActivityWorkers.merge(activity, workers, Long::sum));
            var retainedStock = retainedHouseholdStocks.getOrDefault(key, Map.of());
            retainedStock.forEach((material, amount) -> {
                if (isHouseholdFoodMaterial(householdNeedsPolicy, material)) foodStock.merge(material, amount, Double::sum);
                else if (artisanGoodsPolicy.potentialInputMaterials().contains(material)
                        || ARTISAN_FISHING_POLICY.outputMaterialIds().contains(material))
                    artisanInputStock.merge(material, amount, Double::sum);
            });
            previousArtisanFood.stockKg()
                    .forEach((material, amount) -> foodStock.merge(material, amount, Double::sum));
            previousArtisanInventory.stockKg()
                    .forEach((material, amount) -> artisanInputStock.merge(material, amount, Double::sum));
            if ("artisan".equals(first.professionId())) {
                double share = artisanTierShare(first.raceId(), first.incomeStratumId(),
                        artisanEntrantsByRaceTier, artisanEntrantsByRace);
                HouseholdArtisanInventory transferred = artisanCustody.artisanInputsByRace()
                        .getOrDefault(first.raceId(), HouseholdArtisanInventory.empty());
                scaleMass(transferred.stockKg(), share).forEach((material, amount) ->
                        artisanInputStock.merge(material, amount, Double::sum));
                artisanLand += transferred.farmlandHectares() * share * artisanLandRetention;
                artisanCustody.artisanFoodByRace().getOrDefault(first.raceId(), HouseholdFoodPantry.empty())
                        .stockKg().entrySet().stream().collect(java.util.stream.Collectors.toMap(
                                Map.Entry::getKey, entry -> entry.getValue() * share))
                        .forEach((material, amount) -> foodStock.merge(material, amount, Double::sum));
            } else {
                String raceProfessionKey = first.raceId() + "/" + first.professionId() + "/"
                        + first.incomeStratumId();
                HouseholdArtisanInventory returnedInputs = artisanCustody
                        .transferredInputsByRaceProfession().getOrDefault(raceProfessionKey,
                                HouseholdArtisanInventory.empty());
                returnedInputs.stockKg().forEach((material, amount) ->
                        artisanInputStock.merge(material, amount, Double::sum));
                artisanLand += returnedInputs.farmlandHectares() * artisanLandRetention;
                artisanCustody.transferredFoodByRaceProfession()
                        .getOrDefault(raceProfessionKey, HouseholdFoodPantry.empty())
                        .stockKg().forEach((material, amount) -> foodStock.merge(material, amount, Double::sum));
            }
            var sale = HouseholdGoodsMarket.sell(state, turn, bodyId,
                    retireDurables(state, turn, empire.id(), householdStratum,
                            custody.getOrDefault(key, HouseholdDurables.empty())), hubs, marketAccounts,
                    saleJournal.demandBasketCreditsByHub());
            saleJournal.record(key, "durables", sale.hubPayments());
            double wage = Profession.getBaseWageForProfession(first.professionId());
            long publicHired = Math.min(working, publicJobs.getOrDefault(first.professionId(), 0L));
            publicJobs.merge(first.professionId(), -publicHired, Long::sum);
            publicTrainingDemand.computeIfPresent(first.professionId(), (profession, remaining) -> Math.max(0, remaining - working));
            double publicPay = publicHired * wage;
            IndustryHire industryHire = payIndustryWorkers(bodyId, empire.id(), first.professionId(),
                    working - publicHired, wage, industryPayrollFacilities, industryJobs, corporations, empires,
                    industryAccounts, paidWorkersByFacility, wagesByFacility, payrollSourcesByFacility);
            double industrialPay = industryHire.wages();
            long serviceHired = 0;
            double servicePay = 0;
            long privateSocialHired = 0;
            long availableServiceWorkers = Math.max(0, working - publicHired - industryHire.workers());
            privateSocialHired = Math.min(availableServiceWorkers,
                    privateSocialPositionsRemaining.getOrDefault(first.professionId(), 0L));
            double privateSocialPay = privateSocialHired * wage;
            privateSocialPositionsRemaining.merge(first.professionId(), -privateSocialHired, Long::sum);
            String serviceCategory = serviceCategories.categoryForProfession(first.professionId());
            if (serviceCategory != null) {
                var category = serviceCategories.categories().get(serviceCategory);
                serviceHired = Math.min(Math.max(0, availableServiceWorkers - privateSocialHired),
                        servicePositionsRemaining.getOrDefault(serviceCategory, 0L));
                servicePay = privateSocialPay + serviceHired * category.dailyCashWageCredits();
                servicePositionsRemaining.merge(serviceCategory, -serviceHired, Long::sum);
            } else {
                servicePay = privateSocialPay;
            }
            serviceHired += privateSocialHired;
            double welfareSupportFraction = priorHousehold == null || priorHousehold.welfareClaimCredits() <= 0
                    ? 0.0 : Math.clamp(priorHousehold.welfareIncomeCredits()
                    / priorHousehold.welfareClaimCredits(), 0.0, 1.0);
            long formalWorkers = publicHired + industryHire.workers() + serviceHired;
            long artisanAvailableWorkers = LABOUR_FORCE_POLICY.availableArtisanWorkers(working, formalWorkers);
            ArtisanHire artisanHire = payArtisanWorkers(state, bodyId, empire.id(), first.professionId(), key,
                    artisanAvailableWorkers,
                    priorHousehold == null ? 0 : priorHousehold.employment().artisanWorkers(),
                    welfareSupportFraction, artisanPolicy, turn,
                    facilities, industryJobs, corporations, empires, industryAccounts,
                    outputCompensationByFacility, artisanPayments, paidWorkersByFacility);
            long independentWorkersAvailable = Math.max(0, artisanAvailableWorkers - artisanHire.workers());
            long transitionedArtisans = "artisan".equals(first.professionId()) ? 0
                    : distribution.artisanEntrantsByProfession().getOrDefault(
                            first.raceId() + "/" + first.professionId() + "/"
                                    + first.incomeStratumId(), 0L);
            long priorLocalArtisans = Math.max(0, previousArtisanWorkers - transitionedArtisans);
            long artisanHelperWorkerDays = independentWorkersAvailable > 0 || priorLocalArtisans > 0
                    ? LABOUR_FORCE_POLICY.artisanHelperWorkerDays(working, retired, formalWorkers) : 0;
            long helperConsumerGoodsWorkerDays = artisanGoodsPolicy.helperConsumerGoodsWorkerDays(
                    artisanHelperWorkerDays);
            long generalArtisanHelperWorkerDays = artisanHelperWorkerDays - helperConsumerGoodsWorkerDays;
            long artisanProductionWorkersAvailable = independentWorkersAvailable + artisanHelperWorkerDays;
            long artisanGeneralWorkersAvailable = independentWorkersAvailable + generalArtisanHelperWorkerDays;
            ARTISAN_MINING_POLICY.prospectMinorOccurrences(bodyId, artisanProductionWorkersAvailable,
                    geologicalDeposits, miningShortfall, artisanInputStock, artisanGoodsPolicy)
                    .forEach(deposit -> geologicalDeposits.put(deposit.id(), deposit));
            boolean miningOpportunity = ARTISAN_MINING_POLICY.hasViableOpportunityInCurrentReviewPeriod(bodyId,
                    artisanProductionWorkersAvailable, turn, ARTISAN_WORKFORCE_POLICY, geologicalDeposits,
                    miningShortfall, artisanInputStock, artisanGoodsPolicy, previousArtisanWorkers);
            long miningCapacityToday = ARTISAN_MINING_POLICY.viableWorkers(bodyId,
                    artisanProductionWorkersAvailable, turn, geologicalDeposits, miningShortfall,
                    artisanInputStock, artisanGoodsPolicy, previousArtisanWorkers);
            Map<String, Double> foodNeedsForProcessingCapacity = calculateArtisanFoodNeeds(
                    headcount, races.get(first.raceId()), atmosphere, provisions != null, artisanFarmingPolicy);
            boolean farmOpportunity = artisanProductionWorkersAvailable > 0
                    && (artisanLand > 0 || artisanLandRemaining > 0);
            var workdayPlan = ArtisanWorkdayAllocation.mixedHousehold(artisanFarmingPolicy, artisanGoodsPolicy,
                    ARTISAN_FORESTRY_POLICY, ARTISAN_HUNTING_POLICY, ARTISAN_MINING_POLICY,
                    ARTISAN_FISHING_POLICY, farmOpportunity, forestOpportunity, huntingOpportunity,
                    miningOpportunity, fishingOpportunity);
            Map<String, Long> activityCapacities = new HashMap<>();
            long farmCapacity = farmOpportunity ? (long) Math.floor((artisanLand + artisanLandRemaining + 1e-9)
                    / artisanFarmingPolicy.landHectaresPerArtisanWorker()) : 0;
            activityCapacities.put("farming", farmCapacity);
            Map<String, Double> processingCapacityInputs = new HashMap<>(artisanInputStock);
            if (farmOpportunity) processingCapacityInputs.merge(artisanFarmingPolicy.cropMaterialId(),
                    artisanFarmingPolicy.harvestKg(turn, artisanLand + artisanLandRemaining), Double::sum);
            artisanFarmingPolicy.viableProcessingWorkers(artisanProductionWorkersAvailable,
                    foodNeedsForProcessingCapacity, processingCapacityInputs, foodStock,
                    artisanGoodsPolicy, artisanProductionWorkersAvailable).forEach((food, capacity) ->
                    activityCapacities.put("food_processing:" + food, capacity));
            var craftCapacity = artisanGoodsPolicy.plan(artisanProductionWorkersAvailable, artisanInputStock);
            long consumerGoodsCapacity = Math.min(artisanProductionWorkersAvailable, (long) Math.ceil(
                    craftCapacity.formalWorkerDays() + craftCapacity.fallbackWorkerDays()));
            activityCapacities.put("consumer_goods", consumerGoodsCapacity);
            activityCapacities.put("forestry", ARTISAN_FORESTRY_POLICY.viableWorkers(bodyId,
                    artisanProductionWorkersAvailable, currentWildStocks, turn));
            activityCapacities.put("hunting", ARTISAN_HUNTING_POLICY.viableWorkers(bodyId,
                    artisanProductionWorkersAvailable, currentWildStocks, turn));
            activityCapacities.put("mining", miningCapacityToday);
            activityCapacities.put("fishing", ARTISAN_FISHING_POLICY.viableArtisanCapacity(bodyId,
                    artisanProductionWorkersAvailable, currentWildStocks, turn));
            Map<String, Long> activityWorkers = workdayPlan.workersByActivity(
                    artisanGeneralWorkersAvailable, activityCapacities);
            long allocatedConsumerGoodsWorkers = activityWorkers.getOrDefault("consumer_goods", 0L);
            long spareConsumerGoodsCapacity = Math.max(0,
                    activityCapacities.getOrDefault("consumer_goods", 0L) - allocatedConsumerGoodsWorkers);
            long helperConsumerGoodsCapacity = Math.min(helperConsumerGoodsWorkerDays,
                    spareConsumerGoodsCapacity);
            if (helperConsumerGoodsCapacity > 0)
                activityWorkers = new HashMap<>(activityWorkers);
            if (helperConsumerGoodsCapacity > 0)
                activityWorkers.merge("consumer_goods", helperConsumerGoodsCapacity, Long::sum);
            long farmWorkerBudget = activityWorkers.getOrDefault("farming", 0L);
            long forestryWorkerBudget = activityWorkers.getOrDefault("forestry", 0L);
            long huntingWorkerBudget = activityWorkers.getOrDefault("hunting", 0L);
            long miningWorkerBudget = activityWorkers.getOrDefault("mining", 0L);
            long fishingWorkerBudget = activityWorkers.getOrDefault("fishing", 0L);
            long miningCapacity = ARTISAN_MINING_POLICY.viableWorkers(bodyId, miningWorkerBudget,
                    turn, geologicalDeposits, miningShortfall, artisanInputStock,
                    artisanGoodsPolicy, previousArtisanWorkers);
            long miningWorkers = artisanPolicy.workersForNextDay(
                    priorActivityWorkers.getOrDefault("mining", 0L), miningCapacity,
                    miningWorkerBudget, welfareSupportFraction, key + "/mining", turn);
            long fisheryCapacity = ARTISAN_FISHING_POLICY.viableArtisanCapacity(bodyId,
                    fishingWorkerBudget, currentWildStocks, turn);
            long fisheryWorkers = artisanPolicy.workersForNextDay(
                    priorActivityWorkers.getOrDefault("fishing", 0L), fisheryCapacity,
                    fishingWorkerBudget, welfareSupportFraction, key + "/fishing", turn);
            long forestryCapacity = ARTISAN_FORESTRY_POLICY.viableWorkers(bodyId,
                    forestryWorkerBudget, currentWildStocks, turn);
            long forestryWorkers = artisanPolicy.workersForNextDay(
                    priorActivityWorkers.getOrDefault("forestry", 0L), forestryCapacity,
                    forestryWorkerBudget, welfareSupportFraction, key + "/forestry", turn);
            long huntingCapacity = ARTISAN_HUNTING_POLICY.viableWorkers(bodyId,
                    huntingWorkerBudget, currentWildStocks, turn);
            long huntingWorkers = artisanPolicy.workersForNextDay(
                    priorActivityWorkers.getOrDefault("hunting", 0L), huntingCapacity,
                    huntingWorkerBudget, welfareSupportFraction, key + "/hunting", turn);
            long farmWorkers = 0;
            if (farmOpportunity) {
                long priorFarmers = priorActivityWorkers.getOrDefault("farming", 0L);
                double landAvailableToGroup = artisanLand + artisanLandRemaining;
                farmWorkers = artisanFarmingPolicy.farmersForNextDay(priorFarmers,
                        farmWorkerBudget, welfareSupportFraction, landAvailableToGroup, artisanPolicy,
                        key, turn);
                double desiredLand = artisanFarmingPolicy.desiredLandHectares(farmWorkers);
                double previouslyClaimedLand = artisanLand;
                double updatedLand = Math.min(landAvailableToGroup, desiredLand);
                artisanLandRemaining = Math.max(0, artisanLandRemaining + artisanLand - updatedLand);
                artisanLand = updatedLand;
                artisanInputStock.merge(artisanFarmingPolicy.cropMaterialId(),
                        artisanFarmingPolicy.harvestKg(turn, artisanLand), Double::sum);
                boolean matureScenarioOpening = turn <= 1;
                boolean artisanWorkersEntered = "artisan".equals(first.professionId())
                        && artisanEntrantsByRace.getOrDefault(first.raceId(), 0L) > 0;
                seedNewArtisanHouseholdFoodReserve(matureScenarioOpening || artisanWorkersEntered, farmWorkers,
                        artisanProductionWorkersAvailable,
                        Math.max(0, artisanLand - previouslyClaimedLand), foodNeedsForProcessingCapacity,
                        foodStock, artisanFarmingPolicy);
            }
            Race race = races.get(first.raceId());
            Map<String, Double> requirements = new HashMap<>(race != null
                    ? populationProcessor.calculateDailyMarketRequirements(headcount, race, atmosphere, provisions != null)
                    : HouseholdNeedsPolicy.load().stapleFoodRequirement(headcount));
            var foodPolicy = HouseholdNeedsPolicy.load();
            boolean foodEligible = race == null || requirements.containsKey(foodPolicy.qualityFoodEligibilityMaterial());
            String stapleFoodId = foodPolicy.subsistenceFood().materialId();
            String respirationProfile = race == null ? "" : RespirationPolicy.load().profileIdForRace(race);
            if (stationAtmosphere != null && race != null)
                requirements = new HashMap<>(stationAtmosphere.consume(respirationProfile, requirements,
                        RespirationPolicy.load().forRace(race).requiredKg(headcount), provisions));
            Map<String, Double> artisanFoodNeeds = new HashMap<>();
            if (foodEligible) for (var staple : foodPolicy.stapleFoodRequirement(headcount).entrySet())
                requirements.merge(staple.getKey(), staple.getValue(), Math::max);
            for (var route : artisanFarmingPolicy.foodProcessingRoutes())
                artisanFoodNeeds.putIfAbsent(route.foodMaterialId(), requirements.getOrDefault(route.foodMaterialId(), 0.0));
            Map<String, Long> foodProcessingWorkersByFood = new HashMap<>();
            for (var route : artisanFarmingPolicy.foodProcessingRoutes()) {
                String activity = "food_processing:" + route.foodMaterialId();
                long workerBudget = activityWorkers.getOrDefault(activity, 0L);
                long workers = artisanPolicy.workersForNextDay(priorActivityWorkers.getOrDefault(activity, 0L),
                        workerBudget, workerBudget, welfareSupportFraction, key + "/" + activity, turn);
                foodProcessingWorkersByFood.put(route.foodMaterialId(), workers);
            }
            long consumerGoodsBudget = activityWorkers.getOrDefault("consumer_goods", 0L);
            long consumerGoodsWorkers = artisanPolicy.workersForNextDay(
                    priorActivityWorkers.getOrDefault("consumer_goods", 0L),
                    consumerGoodsBudget, consumerGoodsBudget, welfareSupportFraction,
                    key + "/consumer_goods", turn);
            Map<String, Double> foodProcessingInputs = artisanFarmingPolicy.availableForFoodProcessing(
                    artisanInputStock, artisanGoodsPolicy, artisanProductionWorkersAvailable);
            var artisanFood = artisanFarmingPolicy.processFood(foodProcessingWorkersByFood,
                    artisanFoodNeeds, foodProcessingInputs, foodStock);
            artisanFood.consumedInputsKg().forEach((material, amount) -> artisanInputStock.computeIfPresent(
                    material, (id, available) -> Math.max(0, available - amount)));
            artisanFood.residueOutputKg().forEach((material, amount) -> artisanInputStock.merge(material, amount, Double::sum));
            artisanFood.foodOutputKg().forEach((material, amount) -> foodStock.merge(material, amount, Double::sum));
            long foodProcessingWorkers = artisanFood.workersByFood().values().stream()
                    .mapToLong(Long::longValue).sum();
            ArtisanMiningSale mining = settleArtisanMining(state, turn, key, bodyId, miningWorkers,
                    artisanProductionWorkersAvailable, artisanInputStock, geologicalDeposits, artisanGoodsPolicy,
                    miningShortfall, hubs, marketAccounts, saleJournal);
            miningWorkers = mining.workers();
            ArtisanCraftingResult crafting = craftConsumerGoods(state, turn, key, bodyId,
                    householdStratum, first.professionId(), headcount,
                    consumerGoodsWorkers, artisanGoodsPolicy,
                    artisanInputStock, sale.goods(), hubs, marketAccounts, saleJournal);
            artisanInputStock.clear();
            artisanInputStock.putAll(crafting.remainingInputs().stockKg());
            var productionActivityWorkers = new HashMap<String, Long>();
            productionActivityWorkers.put("farming", farmWorkers);
            productionActivityWorkers.put("mining", miningWorkers);
            productionActivityWorkers.put("fishing", fisheryWorkers);
            productionActivityWorkers.put("forestry", forestryWorkers);
            productionActivityWorkers.put("hunting", huntingWorkers);
            productionActivityWorkers.put("consumer_goods", crafting.workers());
            artisanFood.workersByFood().forEach((food, workers) ->
                    productionActivityWorkers.put("food_processing:" + food, workers));
            Map<String, Long> artisanActivityWorkers = new HashMap<>(ArtisanWorkdayAllocation.limitToWorkers(
                    productionActivityWorkers, independentWorkersAvailable));
            long nonFacilityArtisans = artisanActivityWorkers.values().stream().mapToLong(Long::longValue).sum();
            double artisanProductionWorkerDays = farmWorkers + miningWorkers
                    + fisheryWorkers + forestryWorkers + huntingWorkers + artisanFood.workerDays()
                    + crafting.workerDays();
            double artisanEffectiveWorkerDays = artisanHire.workers() + Math.min(nonFacilityArtisans,
                    artisanProductionWorkerDays);
            ArtisanFarmSale farmSale = sellArtisanFarmSurplus(state, turn, key, bodyId,
                    artisanProductionWorkersAvailable, artisanFarmingPolicy, artisanGoodsPolicy,
                    artisanInputStock, hubs, marketAccounts, saleJournal);
            artisanInputStock.clear();
            artisanInputStock.putAll(farmSale.remainingInputs());
            ArtisanForestSale forestry = settleArtisanForestry(state, turn, key, bodyId, forestryWorkers,
                    artisanProductionWorkersAvailable, artisanInputStock, bodyWildStocks, wildStocks,
                    artisanGoodsPolicy, hubs, marketAccounts, saleJournal);
            long huntingDays = huntingWorkers;
            long fishingDays = fisheryWorkers;
            double animalFoodNeed = foodPolicy.animalSourceKgForStratum(householdStratum, headcount, requirements);
            ArtisanFishSale fishing = settleArtisanFishing(state, turn, key, bodyId, fishingDays,
                    animalFoodNeed, foodStock, artisanInputStock, bodyWildStocks, wildStocks, hubs, marketAccounts,
                    saleJournal, foodPolicy);
            ArtisanHuntingSale hunting = settleArtisanHunting(state, turn, key, bodyId, huntingDays,
                    animalFoodNeed, foodStock, artisanInputStock, bodyWildStocks, wildStocks, hubs,
                    marketAccounts, saleJournal, foodPolicy, artisanGoodsPolicy, artisanProductionWorkersAvailable);
            if (nonFacilityArtisans > 0 || crafting.workers() > 0 || foodProcessingWorkers > 0
                    || farmSale.salesCredits() > 0 || forestry.salesCredits() > 0
                    || fishing.salesCredits() > 0 || hunting.salesCredits() > 0
                    || mining.salesCredits() > 0) artisanHire = new ArtisanHire(
                    artisanHire.workers() + nonFacilityArtisans,
                    artisanHire.outputIncomeCredits() + crafting.salesCredits() + farmSale.salesCredits()
                            + forestry.salesCredits() + fishing.salesCredits() + hunting.salesCredits()
                            + mining.salesCredits(),
                    artisanHire.taxableOutputCredits() + crafting.salesCredits() + farmSale.salesCredits()
                            + forestry.salesCredits() + fishing.salesCredits() + hunting.salesCredits()
                            + mining.salesCredits());
            if (artisanHire.outputIncomeCredits() > 0) {
                selfEmploymentIncomeByHousehold.merge(key, new ArtisanHouseholdIncome(
                        artisanHire.outputIncomeCredits(), artisanHire.taxableOutputCredits()),
                        (left, right) -> new ArtisanHouseholdIncome(
                                left.cashEarningsCredits() + right.cashEarningsCredits(),
                                left.taxableEarningsCredits() + right.taxableEarningsCredits()));
            }
            double wageIncome = publicPay + industrialPay + servicePay;
            ArtisanHouseholdIncome artisanIncome = selfEmploymentIncomeByHousehold.getOrDefault(key,
                    ArtisanHouseholdIncome.none());
            double selfEmploymentIncome = artisanIncome.cashEarningsCredits();
            double openingSavings = Math.max(0.0, savings.getOrDefault(key, 0.0));
            double depositInterest = DEPOSIT_POLICY.dailyInterestCredits(openingSavings);
            double dividendIncome = dividendsByHouseholdStratum.getOrDefault(
                    CorporateDividendSettlement.householdStratumKey(bodyId, first.raceId(), householdStratum), 0.0)
                    * headcount;
            saleJournal.recordDepositInterest(bodyId, depositInterest);
            double income = wageIncome + selfEmploymentIncome + depositInterest + dividendIncome;
            double welfareScale = economy == null ? 1.0 : economy.welfareAllocation();
            double taxableIncome = wageIncome + artisanIncome.taxableEarningsCredits()
                    + depositInterest + dividendIncome;
            double assessedTax = economy == null ? taxableIncome * 0.10
                    : PersonalIncomeTax.dailyTax(incomeStatus.projectedMonthlyTaxableIncomeCredits(turn,
                    Math.max(0, wageIncome + depositInterest + dividendIncome) / Math.max(1, headcount),
                    Math.max(0, artisanIncome.taxableEarningsCredits()) / Math.max(1, headcount)),
                    headcount, economy);
            double tax = PersonalIncomeTax.limitToAvailableFunds(assessedTax,
                    openingSavings + income + sale.credits());
            var housingNeed = housingCoverage.getOrDefault(first.raceId(), ResidentialHousingCoverage.Coverage.untracked());
            double electricityNeed = PowerBillingProcessor.householdDemandKwh(empire, headcount);
            double currentCashFlow = income - tax + sale.credits();
            Wallet wallet = new Wallet(openingSavings + currentCashFlow);
            // Missing stock remains a physical shortage, not a cash benefit for other goods.
            double basicCost = purchasableBasicCost(bodyId, requirements, hubs)
                    + electricityNeed * tariff;
            double netMonthlyIncomePerResident = incomeStatus.projectedMonthlyPreWelfareIncomeCredits(turn,
                    Math.max(0.0, income - tax) / Math.max(1, headcount));
            double supportFactor = HouseholdWelfarePolicy.load().supportFactor(netMonthlyIncomePerResident,
                    openingSavings / Math.max(1, headcount));
            double fullPension = retired * PENSION_CREDITS_PER_RETIREE;
            double savingsForBasics = Math.min(openingSavings, basicCost);
            double basicSupport = Math.max(0.0, basicCost - currentCashFlow - fullPension - savingsForBasics);
            double fullWelfareClaim = (fullPension + basicSupport) * supportFactor;
            double welfare = fullWelfareClaim * welfareScale;
            wallet.credits += welfare;
            currentCashFlow += welfare;
            Map<String, Double> unmetBasic = new LinkedHashMap<>();
            requirements.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
                if (foodEligible && stapleFoodId.equals(entry.getKey())) return;
                double fromProvisions = withdraw(provisions, entry.getKey(), entry.getValue());
                if (fromProvisions > 0 && HouseholdWaterPolicy.load().potableMaterialId().equals(entry.getKey())) {
                    wallet.waterBought = wallet.waterBought.plus(new com.spaceconquest.engine.industry.OreInventory(
                            List.of(new com.spaceconquest.engine.industry.OreLot(entry.getKey(),
                                    "station-provisions:" + bodyId, fromProvisions,
                                    com.spaceconquest.engine.industry.OreAssay.standard(entry.getKey())))));
                }
                double bought = fromProvisions + buy(key, bodyId, entry.getKey(), entry.getValue() - fromProvisions, wallet, 0.0,
                        hubs, marketAccounts, purchases);
                if (bought + 0.000001 < entry.getValue()) unmetBasic.put(entry.getKey(), entry.getValue() - bought);
            });
            if (stationAtmosphere != null && race != null) {
                long profilePopulation = stationAtmosphere.profilePopulation(respirationProfile);
                double share = profilePopulation <= 0 ? 0 : (double) headcount / profilePopulation;
                stationAtmosphere.pressureDeficitKg(respirationProfile).forEach((gas, deficit) ->
                        unmetBasic.merge(gas, deficit * share, Double::sum));
            }
            var water = buyWater(state, turn, bodyId, previous.get(key), requirements, wallet, hubs, marketAccounts,
                    provisions == null ? HouseholdWaterPolicy.load().wastewaterFraction()
                            : HouseholdWaterPolicy.load().orbitalWastewaterFraction(), key, saleJournal);
            double preferredFoodSavingsFloor = SAVINGS_SPENDING_POLICY.protectedCredits(
                    openingSavings, currentCashFlow, wallet.spent, wallet.credits);
            FoodPurchase preferredFood = purchasePreferredFood(bodyId, householdStratum, headcount,
                    foodEligible, requirements, unmetBasic,
                    provisions, wallet, electricityNeed * tariff, welfare, preferredFoodSavingsFloor,
                    hubs, marketAccounts, key, purchases, foodPolicy,
                    foodStock);
            if (foodEligible) {
                double requiredStapleKg = foodPolicy.subsistenceFood().requiredKg(headcount);
                double fallbackStaple = foodPolicy.fallbackStapleKg(headcount, requirements,
                        preferredFood.basicBoughtKg(), preferredFood.exclusiveBoughtKg(),
                        preferredFood.animalSourceBoughtKg());
                fallbackStaple = Math.max(0, fallbackStaple
                        - preferredFood.additionalFoodCaloriesKcal() / foodPolicy.subsistenceFood().kilocaloriesPerKg());
                requirements.put(stapleFoodId, fallbackStaple);
                double stapleFromPantry = withdraw(foodStock, stapleFoodId, fallbackStaple);
                double stapleFromProvisions = stapleFromPantry
                        + withdraw(provisions, stapleFoodId, fallbackStaple - stapleFromPantry);
                double stapleBought = stapleFromProvisions + buy(key, bodyId, stapleFoodId,
                        fallbackStaple - stapleFromProvisions, wallet, 0.0, hubs, marketAccounts, purchases);
                double providedKcal = preferredFood.basicBoughtKg() * foodPolicy.basicFood().kilocaloriesPerKg()
                        + preferredFood.exclusiveBoughtKg() * foodPolicy.luxuryFood().kilocaloriesPerKg()
                        + preferredFood.animalSourceBoughtKg() * foodPolicy.animalSourceFood().kilocaloriesPerKg()
                        + preferredFood.additionalFoodCaloriesKcal()
                        + stapleBought * foodPolicy.subsistenceFood().kilocaloriesPerKg();
                double unmetStapleEquivalent = Math.max(0, requiredStapleKg
                        - providedKcal / foodPolicy.subsistenceFood().kilocaloriesPerKg());
                requirements.put(stapleFoodId, requiredStapleKg);
                if (unmetStapleEquivalent > 0.000001)
                    unmetBasic.put(stapleFoodId, unmetStapleEquivalent);
                else unmetBasic.remove(stapleFoodId);
            }
            wallet.protectedNonPrimaryCredits = SAVINGS_SPENDING_POLICY.protectedCredits(
                    openingSavings, currentCashFlow, wallet.spent, wallet.credits);
            HouseholdWellbeing priorWellbeing = priorHousehold == null
                    ? HouseholdWellbeing.healthy() : priorHousehold.wellbeing();
            HouseholdEmployment priorEmployment = priorHousehold == null
                    ? HouseholdEmployment.none() : priorHousehold.employment();
            double serviceShare = economy == null ? servicePolicy.householdServiceRequirementShare()
                    : economy.householdServiceRequirementShare();
            double generalServiceRequirement = serviceCategories.residentRequirementCredits(headcount,
                    householdStratum) * serviceShare;
            double privateSocialRequirement = headcount * privateSocialServices.totalCreditsPerResident();
            boolean householdBasicsMet = unmetBasic.isEmpty() && water.fulfillment() >= 1 - 1e-9;
            double passengerTransportCost = planetarySurface ? headcount * PlanetaryTransportPolicy.dailyTransportCostPerResident(
                    PlanetaryTransportPolicy.PERSONNEL, bodyId, hubs.values(),
                    PlanetaryTransportPolicy.biofuelShare(state, bodyId), tariff)
                    * PlanetaryTransportPolicy.privateTransportShare(state, bodyId) : 0.0;
            var durable = buyDurables(bodyId, householdStratum, first.professionId(), headcount, crafting.goods(), wallet,
                    Math.max(electricityNeed * tariff, wallet.protectedNonPrimaryCredits), householdBasicsMet,
                    requirements, hubs, marketAccounts, key, purchases, preferredFood);
            double discretionaryCredits = Math.max(0, wallet.credits - wallet.protectedNonPrimaryCredits);
            double ordinaryServicePayment = Math.min(discretionaryCredits, generalServiceRequirement);
            double privateSocialPayment = Math.min(discretionaryCredits - ordinaryServicePayment,
                    privateSocialRequirement);
            double passengerTransportPayment = Math.min(discretionaryCredits - ordinaryServicePayment
                            - privateSocialPayment,
                    passengerTransportCost);
            double servicePayment = ordinaryServicePayment + privateSocialPayment + passengerTransportPayment;
            wallet.credits = Math.max(0.0, wallet.credits - servicePayment);
            if (servicePayment > 0) saleJournal.recordServicePayment(key, bodyId, servicePayment);
            durable = buyOptionalConsumerGoods(bodyId, householdStratum, first.professionId(), headcount, durable, wallet,
                    Math.max(electricityNeed * tariff, wallet.protectedNonPrimaryCredits), householdBasicsMet,
                    hubs, marketAccounts, key, purchases);
            durable = buyOptionalFood(bodyId, householdStratum, headcount, durable, wallet,
                    Math.max(electricityNeed * tariff + welfare, wallet.protectedNonPrimaryCredits),
                    householdBasicsMet, requirements,
                    hubs, marketAccounts, key, purchases, foodPolicy);
            Map<String, Double> foodSatisfaction = new HashMap<>(durable.foodMet());
            if (preferredFood.animalSourceRequestedKg() > 0) foodSatisfaction.put(
                    foodPolicy.animalSourceFood().materialId(), Math.clamp(
                            preferredFood.animalSourceBoughtKg() / preferredFood.animalSourceRequestedKg(), 0, 1));
            var assessedNeeds = HouseholdSubsistence.history(key, headcount, counts, previous)
                    .assess(turn, requirements, unmetBasic);
            if (housingNeed.artificialAtmosphereRequired())
                assessedNeeds = assessedNeeds.withRequiredHousingCoverage(housingNeed.requiredGood());
            double housingBasicCoverage = housingNeed.artificialAtmosphereRequired() ? 1 : housingNeed.basicGood();
            var serviceRecord = state.businessLedger().serviceDeliveryRecord(bodyId);
            double generalServiceSatisfaction = serviceRecord.lastSettledTurn() < 0
                    ? servicePolicy.unobservedServiceCoverage()
                    : serviceCategories.householdCoverage(householdStratum,
                    serviceRecord.categoryResults(), serviceRecord.coverageRatio());
            double publicEducationSatisfaction = educationServices.coverage(empire.id(), systemId, bodyId)
                    * PublicServiceDelivery.factor(state, empire.id(), bodyId, "education");
            double educationSatisfaction = Math.clamp(publicEducationSatisfaction, 0, 1);
            double healthSatisfaction = Math.clamp(bodyHealthSatisfaction, 0, 1);
            accounts.add(new HouseholdAccount(bodyId, systemId, empire.id(), first.raceId(),
                    first.professionId(), headcount, wallet.credits, wageIncome, welfare, tax, wallet.spent,
                    servicePayment, unmetBasic, Math.min(durable.consumerCoverage(), housingBasicCoverage), durable.luxuryCoverage(),
                    0.0, electricityNeed, priorWellbeing.withServiceSatisfaction(
                            educationSatisfaction, healthSatisfaction)
                    .withGeneralServiceSatisfaction(generalServiceSatisfaction)
                    .withConsumerGoodsSatisfaction(durable.consumerGoodsCoverage())
                    .withNeedGroups(assessedNeeds, foodSatisfaction,
                            foodPolicy.preferenceHappinessModifierForStratum(householdStratum, foodSatisfaction)),
                    priorEmployment.settle(working, publicHired, industryHire.workers(), serviceHired,
                            artisanHire.workers(), Map.copyOf(artisanActivityWorkers),
                            artisanEffectiveWorkerDays), durable.goods(), water,
                    WorkforceSkillPolicy.average(cohorts, headcount), fullWelfareClaim,
                    passengerTransportPayment, selfEmploymentIncome, new HouseholdFoodPantry(foodStock))
                    .withArtisanInventory(new HouseholdArtisanInventory(artisanInputStock, artisanLand))
                    .withIncomeStatus(incomeStatus)
                    .recordIncome(turn, Math.max(0.0, wageIncome + welfare + selfEmploymentIncome
                                    + depositInterest + dividendIncome - tax)
                                    / Math.max(1, headcount),
                            Math.max(0, artisanIncome.taxableEarningsCredits()) / Math.max(1, headcount),
                            dividendIncome, Math.max(0.0, income - tax) / Math.max(1, headcount),
                            Math.max(0.0, wallet.credits) / Math.max(1, headcount)));
            taxes.merge(bodyId, tax, Double::sum);
            grossWages.merge(bodyId, wageIncome, Double::sum);
            publicWages.merge(bodyId, publicPay, Double::sum);
            serviceWages.merge(bodyId, servicePay, Double::sum);
            if ("engineer".equals(first.professionId()) || "technician".equals(first.professionId())) {
                infrastructureWages.merge(systemId, publicPay, Double::sum);
            }
            welfareByBody.merge(bodyId, welfare, Double::sum);
        }
        for (var facility : facilities) {
            if (bodyId.equals(facility.planetId()) && facility.tier() > 0)
                paidWorkersByFacility.putIfAbsent(facility.id(), 0);
        }
        settleServiceProduction(state, bodyId, populations, economy, facilities, industryAccounts,
                paidWorkersByFacility, accounts, hubs, marketAccounts, purchases, saleJournal,
                serviceDeliveryRecords, servicePolicy);
        saleJournal.flushCashTransfers();
        EngineTickPerformanceDiagnostics.finish(turn, "household_body_processing",
                accounts.size() - startingHouseholdCount, bodyStartedAt);
    }

    private Map<String, ArtisanHouseholdIncome> validSelfEmploymentIncome(
            Map<String, ArtisanHouseholdIncome> incomeByHousehold) {
        if (incomeByHousehold == null || incomeByHousehold.isEmpty()) return Map.of();
        Map<String, ArtisanHouseholdIncome> valid = new HashMap<>();
        incomeByHousehold.forEach((key, amount) -> {
            if (key == null || key.isBlank() || amount == null)
                throw new IllegalArgumentException("Self-employment income must be defined by household key");
            valid.put(key, amount);
        });
        return Map.copyOf(valid);
    }

    private Map<String, Map<String, Double>> retainedFoodByHousehold(GameState state,
            List<IndustrialFacility> facilities, Map<String, IndustryAccount> accounts) {
        Map<String, Map<String, Double>> retainedByGroup = new HashMap<>();
        for (IndustrialFacility facility : facilities) {
            IndustryAccount account = accounts.get(facility.id());
            var work = com.spaceconquest.engine.industry.ProductionWork.definition(state, facility);
            if (account == null || work == null || account.householdRetainedKg().isEmpty()) continue;
            String group = facility.planetId() + "/" + work.equipment().operatorProfession();
            Map<String, Double> supplies = retainedByGroup.computeIfAbsent(group, ignored -> new HashMap<>());
            account.householdRetainedKg().forEach((material, amount) ->
                    supplies.merge(material, Math.max(0, amount), Double::sum));
        }
        return retainedByGroup;
    }

    private boolean isHouseholdFoodMaterial(HouseholdNeedsPolicy policy, String materialId) {
        return policy.subsistenceFood().materialId().equals(materialId)
                || policy.basicFood().materialId().equals(materialId)
                || policy.luxuryFood().materialId().equals(materialId)
                || policy.animalSourceFood().materialId().equals(materialId);
    }

    private Map<String, Long> artisanEntrantsByRaceTier(Map<String, Long> entrantsBySource) {
        Map<String, Long> result = new HashMap<>();
        entrantsBySource.forEach((key, workers) -> {
            String[] parts = key.split("/", 3);
            if (parts.length == 3) result.merge(parts[0] + "/" + parts[2], workers, Long::sum);
        });
        return result;
    }

    private double artisanTierShare(String raceId, String stratum, Map<String, Long> entrantsByTier,
                                    Map<String, Long> entrantsByRace) {
        long total = entrantsByRace.getOrDefault(raceId, 0L);
        if (total == 0) return 0.0;
        if ("artisan".equals(stratum)) return 1.0;
        return (double) entrantsByTier.getOrDefault(raceId + "/" + stratum, 0L) / total;
    }

    private Map<String, Long> scaleCounts(Map<String, Long> counts, double share) {
        Map<String, Long> result = new HashMap<>();
        counts.forEach((key, value) -> {
            long scaled = Math.max(0, Math.round(value * share));
            if (scaled > 0) result.put(key, scaled);
        });
        return result;
    }

    private Map<String, Double> scaleMass(Map<String, Double> mass, double share) {
        Map<String, Double> result = new HashMap<>();
        mass.forEach((key, value) -> result.put(key, value * share));
        return result;
    }

    private Map<String, Map<String, Double>> allocateRetainedFood(String bodyId,
            Map<String, List<CitizenCohort>> groups, Map<String, Map<String, Double>> professionPools) {
        Map<String, Map<String, Double>> allocated = new HashMap<>();
        Map<String, List<String>> keysByProfession = new TreeMap<>();
        Map<String, Long> peopleByKey = new HashMap<>();
        groups.forEach((group, cohorts) -> {
            CitizenCohort first = cohorts.getFirst();
            String key = HouseholdAccount.key(bodyId, first.raceId(), first.professionId(),
                    first.incomeStratumId());
            keysByProfession.computeIfAbsent(first.professionId(), ignored -> new ArrayList<>()).add(key);
            peopleByKey.put(key, cohorts.stream().mapToLong(CitizenCohort::headcount).sum());
        });
        keysByProfession.forEach((profession, keys) -> {
            Map<String, Double> remaining = new HashMap<>(professionPools.getOrDefault(
                    bodyId + "/" + profession, Map.of()));
            long remainingPeople = keys.stream().mapToLong(key -> peopleByKey.getOrDefault(key, 0L)).sum();
            for (String key : keys) {
                long people = peopleByKey.getOrDefault(key, 0L);
                double share = remainingPeople <= 0 ? 0 : (double) people / remainingPeople;
                Map<String, Double> portion = new HashMap<>();
                remaining.forEach((material, amount) -> {
                    double allocatedKg = amount * share;
                    if (allocatedKg > 0) portion.put(material, allocatedKg);
                });
                allocated.put(key, portion);
                portion.forEach((material, amount) -> remaining.computeIfPresent(material,
                        (ignored, available) -> Math.max(0, available - amount)));
                remainingPeople -= people;
            }
        });
        return allocated;
    }

    private ServiceDemand requiredServiceDemand(GameState state, List<Population> populations, String bodyId,
                                                List<IndustrialFacility> facilities,
                                                Map<String, IndustryAccount> industryAccounts,
                                                Map<String, Integer> paidWorkersByFacility,
                                                List<HouseholdAccount> accounts,
                                                ServiceSectorPolicy policy, SystemEconomy economy) {
        var categoryPolicy = ServiceCategoryPolicy.load();
        var baseline = new HashMap<String, Double>();
        ServiceCategoryPolicy.load().categories().keySet().forEach(category -> baseline.put(category, 0.0));
        var surplus = new HashMap<String, Double>();
        ServiceCategoryPolicy.load().categories().keySet().forEach(category -> surplus.put(category, 0.0));
        long residents = populations.stream().mapToLong(Population::totalCount).sum();
        long residentsCounted = 0;
        for (HouseholdAccount account : accounts) {
            if (!bodyId.equals(account.bodyId())) continue;
            residentsCounted += account.headcount();
            categoryPolicy.residentDemand(account.headcount(), account.incomeStratum())
                    .forEach((category, units) -> baseline.merge(category, units, Double::sum));
        }
        if (residentsCounted == 0) {
            categoryPolicy.residentDemand(residents, "basic")
                    .forEach((category, units) -> baseline.merge(category, units, Double::sum));
        }
        for (var facility : facilities) {
            if (!bodyId.equals(facility.planetId()) || facility.tier() <= 0) continue;
            int workers = paidWorkersByFacility.getOrDefault(facility.id(),
                    industryAccounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()))
                            .paidWorkers());
            var factoryDemand = categoryPolicy.factoryDemand(workers, facility.applicationId());
            factoryDemand.forEach((category, units) -> baseline.merge(category, units, Double::sum));
            double optional = FactoryServicePurchasePolicy.optionalUnits(policy,
                    categoryPolicy, facility.applicationId(),
                    state.businessLedger().operatingDecisions().get(facility.id()), workers);
            distributeByShare(surplus, optional, factoryDemand);
        }
        publicSectorServiceSupportUnits(accounts, bodyId).forEach((category, units) -> baseline.merge(category, units, Double::sum));
        return new ServiceDemand(Map.copyOf(baseline), Map.copyOf(surplus));
    }

    private void distributeByShare(Map<String, Double> target, double units, Map<String, Double> shares) {
        double total = shares.values().stream().mapToDouble(Double::doubleValue).sum();
        if (units <= 0 || total <= 0) return;
        shares.forEach((category, amount) -> target.merge(category, units * amount / total, Double::sum));
    }

    private Map<String, Double> totalCategoryDemand(ServiceDemand demand) {
        var totals = new HashMap<>(demand.baselineUnitsByCategory());
        demand.purchasedSurplusUnitsByCategory().forEach((category, units) ->
                totals.merge(category, units, Double::sum));
        return Map.copyOf(totals);
    }

    private Map<String, Double> publicSectorServiceSupportUnits(List<HouseholdAccount> accounts, String bodyId) {
        var support = PublicSectorServicePolicy.load();
        var categoryPolicy = ServiceCategoryPolicy.load();
        var units = new HashMap<String, Double>();
        for (HouseholdAccount account : accounts) {
            if (!bodyId.equals(account.bodyId())) continue;
            double workers = account.employment().publicWorkers();
            String sector = support.sectorForProfession(account.professionId());
            if (sector != null) support.dailyCategoryUnits(sector, workers)
                    .forEach((category, amount) -> units.merge(category, amount, Double::sum));
        }
        return units;
    }

    private void settleServiceProduction(GameState state, String bodyId, List<Population> populations,
                                         SystemEconomy economy,
                                         List<IndustrialFacility> facilities,
                                         Map<String, IndustryAccount> industryAccounts,
                                         Map<String, Integer> paidWorkersByFacility,
                                         List<HouseholdAccount> accounts,
                                         Map<String, CommercialHub> hubs,
                                         Map<String, MarketAccount> marketAccounts,
                                         MarketPurchaseQueue purchases,
                                         HouseholdSaleJournal saleJournal,
                                         Map<String, ServiceDeliveryRecord> serviceDeliveryRecords,
                                         ServiceSectorPolicy policy) {
        var opening = state.businessLedger().serviceDeliveryRecord(bodyId).beginReceiptTurn(state.turn());
        if (state.turn() <= opening.lastSettledTurn()) return;
        ServiceDemand demand = requiredServiceDemand(state, populations, bodyId, facilities,
                industryAccounts, paidWorkersByFacility, accounts, policy, economy);
        double required = demand.totalUnits();
        ServiceCategoryPolicy categoryPolicy = ServiceCategoryPolicy.load();
        Map<String, Double> categoryRequirements = totalCategoryDemand(demand);
        var workersByCategory = new HashMap<String, Long>();
        var outputByCategory = new HashMap<String, Double>();
        long workers = 0;
        double payroll = 0;
        for (var entry : categoryPolicy.categories().entrySet()) {
            long categoryWorkers = accounts.stream().filter(account -> bodyId.equals(account.bodyId())
                            && entry.getValue().workerProfessionId().equals(account.professionId()))
                    .mapToLong(account -> account.employment().serviceWorkers()).sum();
            workersByCategory.put(entry.getKey(), categoryWorkers);
            workers += categoryWorkers;
            payroll += categoryWorkers * entry.getValue().dailyCashWageCredits();
            outputByCategory.put(entry.getKey(), categoryWorkers * entry.getValue().unitsPerWorkerDay());
        }
        if (opening.lastSettledTurn() < 0 && workers == 0 && required <= 0.0) return;
        var candidateByCategory = new HashMap<String, Double>();
        for (var entry : categoryPolicy.categories().entrySet())
            candidateByCategory.put(entry.getKey(), Math.min(categoryRequirements.getOrDefault(entry.getKey(), 0.0),
                    outputByCategory.getOrDefault(entry.getKey(), 0.0)));
        double candidateUnits = candidateByCategory.values().stream().mapToDouble(Double::doubleValue).sum();
        double desiredInputCost = candidateByCategory.entrySet().stream().mapToDouble(entry -> {
            var category = categoryPolicy.categories().get(entry.getKey());
            return entry.getValue() * category.dailyUnitCostCredits() * category.consumerGoodsOperatingCostShare();
        }).sum();
        double inputBudget = desiredInputCost;
        String operatingInput = policy.operatingInputMaterialId();
        double price = lowestLocalBuyerPrice(bodyId, operatingInput, hubs);
        Wallet inputWallet = new Wallet(inputBudget);
        double requestedKg = price <= 0 || desiredInputCost <= 0 ? 0 : desiredInputCost / price;
        double acquiredKg = 0;
        if (requestedKg > 0) {
            double protectedCash = Math.max(0, inputWallet.credits - inputBudget);
            acquiredKg = buy("service-sector:" + bodyId, bodyId, operatingInput, requestedKg,
                    inputWallet, protectedCash, hubs, marketAccounts, purchases);
            for (var payment : inputWallet.hubPayments)
                saleJournal.recordServiceInput(bodyId, operatingInput, payment.hubId(), payment.cashPaid());
        }
        double householdTransportReceipts = accounts.stream().filter(account -> bodyId.equals(account.bodyId()))
                .mapToDouble(HouseholdAccount::transportSpendingCredits).sum();
        double publicTransportReceipts = PlanetaryTransportPolicy.bodyPopulation(state, bodyId)
                * PlanetaryTransportPolicy.publicTransportCostPerResidentDay(bodyId, hubs.values(),
                PlanetaryTransportPolicy.effectivePublicTransportShare(state, bodyId),
                PlanetaryTransportPolicy.biofuelShare(state, bodyId));
        double transportBudget = householdTransportReceipts + publicTransportReceipts;
        Wallet transportWallet = new Wallet(transportBudget);
        Map<String, Double> transportFuelDemand = PlanetaryTransportPolicy.dailyFuelDemandKg(
                PlanetaryTransportPolicy.bodyPopulation(state, bodyId),
                PlanetaryTransportPolicy.biofuelShare(state, bodyId));
        double requestedFuelKg = transportFuelDemand.values().stream().mapToDouble(Double::doubleValue).sum();
        Map<String, Double> purchasedFuelKg = purchaseTransportFuels(bodyId, transportFuelDemand, transportWallet,
                hubs, marketAccounts, purchases, saleJournal);
        double acquiredFuelKg = purchasedFuelKg.values().stream().mapToDouble(Double::doubleValue).sum();
        double transportFuelCoverage = requestedFuelKg <= 0 ? 1.0
                : Math.clamp(acquiredFuelKg / requestedFuelKg, 0, 1);
        double inputCoverage = requestedKg <= 0 ? (desiredInputCost <= 0 ? 1.0 : 0.0)
                : Math.clamp(acquiredKg / requestedKg, 0, 1);
        if (exceedsBudget(inputWallet.spent, inputBudget)
                || exceedsBudget(transportWallet.spent, transportBudget))
            throw new IllegalStateException("Direct service costs exceeded current buyer funding: body=" + bodyId
                    + ", serviceInputs=" + inputWallet.spent + ", inputBudget=" + inputBudget
                    + ", transportSpent=" + transportWallet.spent + ", transportBudget=" + transportBudget);
        var deliveredByCategory = new HashMap<String, Double>();
        candidateByCategory.forEach((category, units) -> {
            double inputShare = categoryPolicy.categories().get(category).consumerGoodsOperatingCostShare();
            double inputMultiplier = 1.0 - inputShare * (1.0 - inputCoverage);
            deliveredByCategory.put(category, units * inputMultiplier);
        });
        double delivered = deliveredByCategory.values().stream().mapToDouble(Double::doubleValue).sum();
        var settled = opening.settleAgainstCategories(0, 0, 0, inputWallet.spent, payroll,
                workers, required, demand.baselineUnits(), delivered, state.turn(), categoryRequirements,
                demand.baselineUnitsByCategory(), deliveredByCategory);
        serviceDeliveryRecords.put(bodyId, settled.withTransportFuelSettlement(transportWallet.spent,
                transportFuelCoverage, transportFuelDemand, purchasedFuelKg));
    }

    private boolean exceedsBudget(double spent, double budget) {
        double tolerance = Math.max(1e-7, Math.abs(budget) * 1e-12);
        return spent > budget + tolerance;
    }

    private Map<String, Double> purchaseTransportFuels(String bodyId, Map<String, Double> demand, Wallet wallet,
                                           Map<String, CommercialHub> hubs,
                                           Map<String, MarketAccount> marketAccounts,
                                           MarketPurchaseQueue purchases, HouseholdSaleJournal saleJournal) {
        Map<String, Double> acquiredByFuel = new HashMap<>();
        for (var fuel : new TreeMap<>(demand).entrySet()) {
            double bought = buy("service-sector:" + bodyId, bodyId, fuel.getKey(), fuel.getValue(),
                    wallet, 0, hubs, marketAccounts, purchases);
            acquiredByFuel.put(fuel.getKey(), bought);
            for (var payment : wallet.hubPayments)
                saleJournal.recordServiceInput(bodyId, fuel.getKey(), payment.hubId(), payment.cashPaid());
            wallet.hubPayments.clear();
        }
        return Map.copyOf(acquiredByFuel);
    }

    private double lowestLocalBuyerPrice(String bodyId, String resourceId,
                                         Map<String, CommercialHub> hubs) {
        return hubs.values().stream().filter(hub -> bodyId.equals(hub.entityId()))
                .filter(hub -> hub.activeOrders().containsKey(resourceId))
                .filter(hub -> hub.activeOrders().get(resourceId).supplyKg() > 0)
                .mapToDouble(hub -> MarketHubPricing.buyerPrice(hub,
                        hub.activeOrders().get(resourceId).pricePerKg()))
                .min().orElse(0.0);
    }

    private static ResidentialHousing residentialHousing(GameState state, String bodyId) {
        return state.planetaryBalanceSheets().stream().filter(sheet -> sheet.planetId().equals(bodyId))
                .map(PlanetaryBalanceSheet::residentialHousing).findFirst().orElse(null);
    }

    private static Map<String, ResidentialHousingCoverage.Coverage> residentialHousingCoverage(GameState state,
            String bodyId, String atmosphere, List<Population> populations, Map<String, Race> races) {
        ResidentialHousing housing = residentialHousing(state, bodyId);
        return housing == null || housing.capacityByApplicationId().isEmpty() ? Map.of()
                : ResidentialHousingCoverage.evaluate(housing, atmosphere, populations, races);
    }

    private static double healthServiceCoverage(GameState state, String empireId, String systemId,
                                                String bodyId, long bodyPopulation) {
        if (bodyPopulation <= 0) return 0;
        long paidHealthcareWorkers = state.householdAccounts().stream()
                .filter(account -> account.empireId().equals(empireId)
                        && account.systemId().equals(systemId) && account.bodyId().equals(bodyId)
                        && account.professionId().equals(HEALTH_WORKFORCE.professionId())
                        && account.wageIncomeCredits() > 0)
                .mapToLong(account -> Math.min(account.headcount(), account.employment().publicWorkers()
                        + account.employment().industryWorkers() + account.employment().serviceWorkers())).sum();
        return Math.clamp(HEALTH_WORKFORCE.coverage(paidHealthcareWorkers, bodyPopulation)
                * PublicServiceDelivery.factor(state, empireId, bodyId, "health"), 0, 1);
    }

    private HouseholdWater buyWater(GameState state, long turn, String body, HouseholdAccount previous, Map<String, Double> required,
                                    Wallet wallet, Map<String, CommercialHub> hubs, Map<String, MarketAccount> markets,
                                    double wastewaterFraction, String householdKey,
                                    HouseholdSaleJournal saleJournal) {
        var sale = HouseholdWaterService.settle(state, turn, body, previous == null ? HouseholdWater.empty() : previous.water(),
                required.getOrDefault(HouseholdWaterPolicy.load().potableMaterialId(), 0.0), wallet.waterBought,
                hubs, markets, wastewaterFraction, saleJournal.demandBasketCreditsByHub());
        saleJournal.record(householdKey, "wastewater", sale.hubPayments());
        wallet.credits += sale.credits();
        return sale.water();
    }

    private record IndustryHire(long workers, double wages) {}
    private record ArtisanHire(long workers, double outputIncomeCredits, double taxableOutputCredits) {}
    private record ArtisanCraftingResult(long workers, HouseholdArtisanInventory remainingInputs,
                                        HouseholdDurables goods, double salesCredits, double workerDays) {}
    private record ArtisanFarmSale(Map<String, Double> remainingInputs, double salesCredits) {}
    private record ArtisanFishSale(double salesCredits) {}
    private record ArtisanForestSale(double salesCredits) {}
    private record ArtisanHuntingSale(double salesCredits) {}
    private record ArtisanMiningSale(double salesCredits, long workers) {}

    private Map<String, Double> calculateArtisanFoodNeeds(long residents, Race race,
            String atmosphere, boolean hasProvisions, ArtisanFarmingPolicy farmingPolicy) {
        var policy = HouseholdNeedsPolicy.load();
        var requirements = new HashMap<>(race == null ? policy.stapleFoodRequirement(residents)
                : populationProcessor.calculateDailyMarketRequirements(residents, race, atmosphere, hasProvisions));
        boolean eligible = race == null || requirements.containsKey(policy.qualityFoodEligibilityMaterial());
        if (eligible) policy.stapleFoodRequirement(residents).forEach((material, amount) ->
                requirements.merge(material, amount, Math::max));
        Map<String, Double> foodNeeds = new HashMap<>();
        for (var route : farmingPolicy.foodProcessingRoutes())
            foodNeeds.putIfAbsent(route.foodMaterialId(), requirements.getOrDefault(route.foodMaterialId(), 0.0));
        return Map.copyOf(foodNeeds);
    }

    private void seedNewArtisanHouseholdFoodReserve(boolean newArtisanHousehold, long farmers,
            long availableWorkers, double farmlandHectares,
            Map<String, Double> dailyFoodNeedsKg, Map<String, Double> pantryStockKg,
            ArtisanFarmingPolicy farmingPolicy) {
        if (!newArtisanHousehold || farmers <= 0 || farmlandHectares <= 0) return;
        double annualCropHarvestKg = farmlandHectares * farmingPolicy.annualCropYieldKgPerHectare();
        double remainingCropKg = annualCropHarvestKg;
        for (var route : farmingPolicy.foodProcessingRoutes()) {
            if (!farmingPolicy.cropMaterialId().equals(route.inputMaterialId()) || remainingCropKg <= 0) continue;
            double annualProcessingCapacityKg = availableWorkers * route.workerShare()
                    * route.inputKgPerWorkerDay() * 365.0;
            double processedCropKg = Math.min(remainingCropKg, annualProcessingCapacityKg);
            double priorSeasonFoodKg = processedCropKg * route.foodOutputShare();
            double existingFoodKg = pantryStockKg.getOrDefault(route.foodMaterialId(), 0.0);
            double reserveKg = ARTISAN_FOOD_RESERVE_POLICY.householdRetentionKg(priorSeasonFoodKg,
                    dailyFoodNeedsKg.getOrDefault(route.foodMaterialId(), 0.0), existingFoodKg, 1.0);
            if (reserveKg > 0) pantryStockKg.merge(route.foodMaterialId(), reserveKg, Double::sum);
            remainingCropKg -= processedCropKg;
        }
    }

    private Map<String, Map<String, com.spaceconquest.engine.ecology.WildResourceStock>> wildStocksByBody(
            Map<String, com.spaceconquest.engine.ecology.WildResourceStock> stocks) {
        Map<String, Map<String, com.spaceconquest.engine.ecology.WildResourceStock>> indexed = new LinkedHashMap<>();
        stocks.values().forEach(stock -> indexed.computeIfAbsent(stock.bodyId(), ignored -> new LinkedHashMap<>())
                .put(stock.id(), stock));
        return indexed;
    }

    private Map<String, Map<String, com.spaceconquest.engine.industry.GeologicalDeposit>> depositsByBody(
            Map<String, com.spaceconquest.engine.industry.GeologicalDeposit> deposits) {
        Map<String, Map<String, com.spaceconquest.engine.industry.GeologicalDeposit>> indexed = new LinkedHashMap<>();
        deposits.values().forEach(deposit -> indexed.computeIfAbsent(deposit.planetId(), ignored -> new LinkedHashMap<>())
                .put(deposit.id(), deposit));
        return indexed;
    }

    private Map<String, Double> localMiningShortfall(String bodyId, Map<String, CommercialHub> hubs) {
        Map<String, Double> shortfall = new HashMap<>();
        for (CommercialHub hub : hubs.values()) {
            if (!bodyId.equals(hub.entityId())) continue;
            hub.activeOrders().values().forEach(order -> {
                double unmet = Math.max(0, order.demandKg() - order.supplyKg());
                if (unmet > 0) shortfall.merge(order.resourceId(), unmet, Double::sum);
            });
        }
        return shortfall;
    }

    private ArtisanMiningSale settleArtisanMining(GameState state, long turn, String householdKey,
            String bodyId, long workers, long artisans,
            Map<String, Double> artisanStock,
            Map<String, com.spaceconquest.engine.industry.GeologicalDeposit> deposits,
            ArtisanConsumerGoodsPolicy goodsPolicy, Map<String, Double> miningShortfall,
            Map<String, CommercialHub> hubs,
            Map<String, MarketAccount> marketAccounts, HouseholdSaleJournal saleJournal) {
        var harvest = ARTISAN_MINING_POLICY.harvest(bodyId, turn, workers, artisans, deposits,
                artisanStock, miningShortfall, goodsPolicy);
        if (harvest.ore().lots().isEmpty()) return new ArtisanMiningSale(0, 0);
        harvest.deposits().forEach(deposit -> deposits.put(deposit.id(), deposit));
        var saleLots = new ArrayList<com.spaceconquest.engine.industry.OreLot>();
        Map<String, Double> retainedByMaterial = new HashMap<>();
        harvest.ore().lots().forEach(lot -> {
            double target = goodsPolicy.householdInputReserveKg(lot.materialId(), artisans);
            double already = artisanStock.getOrDefault(lot.materialId(), 0.0)
                    + retainedByMaterial.getOrDefault(lot.materialId(), 0.0);
            double retained = Math.min(lot.massKg(), Math.max(0, target - already));
            if (retained > 0) retainedByMaterial.merge(lot.materialId(), retained, Double::sum);
            double saleable = lot.massKg() - retained;
            if (saleable > 1e-9) saleLots.add(new com.spaceconquest.engine.industry.OreLot(
                    lot.materialId(), lot.originId(), saleable, lot.assay()));
        });
        retainedByMaterial.forEach((material, amount) -> artisanStock.merge(material, amount, Double::sum));
        if (saleLots.isEmpty()) return new ArtisanMiningSale(0, harvest.workers());
        var sale = LocalMaterialSales.sell(state, turn, bodyId,
                new com.spaceconquest.engine.industry.OreInventory(saleLots), hubs, marketAccounts, true,
                saleJournal.demandBasketCreditsByHub());
        saleJournal.record(householdKey, "artisan-mining", sale.hubPayments());
        reduceMiningShortfall(miningShortfall, saleLots, sale.remaining());
        sale.remaining().lots().forEach(lot -> artisanStock.merge(lot.materialId(), lot.massKg(), Double::sum));
        return new ArtisanMiningSale(sale.credits(), harvest.workers());
    }

    private void reduceMiningShortfall(Map<String, Double> shortfall,
            List<com.spaceconquest.engine.industry.OreLot> offered,
            com.spaceconquest.engine.industry.OreInventory remaining) {
        Map<String, Double> soldByMaterial = new HashMap<>();
        for (var lot : offered) soldByMaterial.merge(lot.materialId(), lot.massKg(), Double::sum);
        soldByMaterial.replaceAll((material, offeredKg) -> Math.max(0,
                offeredKg - remaining.massKg(material)));
        soldByMaterial.forEach((material, soldKg) -> shortfall.computeIfPresent(material,
                (id, unmetKg) -> Math.max(0, unmetKg - soldKg)));
    }

    private ArtisanCraftingResult craftConsumerGoods(GameState state, long turn, String householdKey,
            String bodyId, String stratum, String profession, long residents, long availableWorkers,
            ArtisanConsumerGoodsPolicy policy, Map<String, Double> inputStock,
            HouseholdDurables goods, Map<String, CommercialHub> hubs,
            Map<String, MarketAccount> marketAccounts, HouseholdSaleJournal saleJournal) {
        if (availableWorkers <= 0 || policy.consumerGoodsWorkerShare() <= 0)
            return new ArtisanCraftingResult(0, new HouseholdArtisanInventory(inputStock), goods, 0, 0);
        HouseholdArtisanInventory inventory = new HouseholdArtisanInventory(inputStock);
        double workerDays = availableWorkers;
        var production = inventory.produceConsumerGoods(policy, workerDays);
        double outputKg = production.plan().outputKg();
        if (outputKg <= 0) return new ArtisanCraftingResult(0,
                production.remainingInventory(), goods, 0, 0);

        double ownedKg = goods.assets().massKg(policy.outputMaterialId());
        var demand = HouseholdDemandPolicy.load();
        double targetKg = demand.stockTargetKgForProfession(policy.outputMaterialId(), profession, residents);
        double retainedKg = Math.min(outputKg, Math.max(0, targetKg - ownedKg));
        var output = new com.spaceconquest.engine.industry.OreInventory(List.of(
                new com.spaceconquest.engine.industry.OreLot(policy.outputMaterialId(),
                        "artisan:" + householdKey, outputKg,
                        com.spaceconquest.engine.industry.OreAssay.standard(policy.outputMaterialId()))));
        var surplus = output.remove(policy.outputMaterialId(), retainedKg, outputKg);
        var sale = com.spaceconquest.engine.economy.LocalMaterialSales.sell(state, turn, bodyId,
                surplus, hubs, marketAccounts, true, saleJournal.demandBasketCreditsByHub());
        saleJournal.record(householdKey, "artisan-goods", sale.hubPayments());
        var householdGoods = goods;
        if (retainedKg > 0) householdGoods = householdGoods.acquired(output.take(
                policy.outputMaterialId(), retainedKg, outputKg));
        if (!sale.remaining().lots().isEmpty()) householdGoods = householdGoods.acquired(sale.remaining());
        long workers = Math.min(availableWorkers, (long) Math.ceil(
                production.plan().formalWorkerDays() + production.plan().fallbackWorkerDays()));
        return new ArtisanCraftingResult(workers, production.remainingInventory(), householdGoods,
                sale.credits(), production.plan().formalWorkerDays() + production.plan().fallbackWorkerDays());
    }

    private ArtisanFishSale settleArtisanFishing(GameState state, long turn, String householdKey,
            String bodyId, long workers, double dailyFoodNeed, Map<String, Double> foodStock,
            Map<String, Double> artisanStock,
            Map<String, com.spaceconquest.engine.ecology.WildResourceStock> bodyWildStocks,
            Map<String, com.spaceconquest.engine.ecology.WildResourceStock> wildStocks,
            Map<String, CommercialHub> hubs, Map<String, MarketAccount> marketAccounts,
            HouseholdSaleJournal saleJournal, HouseholdNeedsPolicy foodPolicy) {
        var result = ARTISAN_FISHING_POLICY.catchForHousehold(bodyId, turn, workers, bodyWildStocks);
        if (result.catchKg() <= 0) return new ArtisanFishSale(0);
        bodyWildStocks.putAll(result.stocks());
        wildStocks.putAll(result.stocks());
        String food = foodPolicy.animalSourceFood().materialId();
        double caughtFood = result.outputsKg().getOrDefault(food, 0.0);
        double retained = ARTISAN_FOOD_RESERVE_POLICY.householdRetentionKg(caughtFood, dailyFoodNeed,
                foodStock.getOrDefault(food, 0.0), 1.0);
        foodStock.merge(food, retained, Double::sum);
        var saleLots = new ArrayList<com.spaceconquest.engine.industry.OreLot>();
        result.outputsKg().forEach((material, amount) -> {
            double saleable = material.equals(food) ? Math.max(0, amount - retained) : amount;
            if (saleable > 0) saleLots.add(new com.spaceconquest.engine.industry.OreLot(material,
                    "artisan:" + householdKey, saleable,
                    com.spaceconquest.engine.industry.OreAssay.standard(material)));
        });
        if (saleLots.isEmpty()) return new ArtisanFishSale(0);
        var sale = LocalMaterialSales.sell(state, turn, bodyId,
                new com.spaceconquest.engine.industry.OreInventory(saleLots), hubs, marketAccounts, true,
                saleJournal.demandBasketCreditsByHub());
        saleJournal.record(householdKey, "artisan-fishing", sale.hubPayments());
        sale.remaining().lots().forEach(lot -> {
            if (lot.materialId().equals(food)) foodStock.merge(food, lot.massKg(), Double::sum);
            else artisanStock.merge(lot.materialId(), lot.massKg(), Double::sum);
        });
        return new ArtisanFishSale(sale.credits());
    }

    private ArtisanHuntingSale settleArtisanHunting(GameState state, long turn, String householdKey,
            String bodyId, long workers, double dailyFoodNeed, Map<String, Double> foodStock,
            Map<String, Double> artisanStock,
            Map<String, com.spaceconquest.engine.ecology.WildResourceStock> bodyWildStocks,
            Map<String, com.spaceconquest.engine.ecology.WildResourceStock> wildStocks,
            Map<String, CommercialHub> hubs, Map<String, MarketAccount> marketAccounts,
            HouseholdSaleJournal saleJournal, HouseholdNeedsPolicy foodPolicy,
            ArtisanConsumerGoodsPolicy goodsPolicy, long artisans) {
        var harvest = ARTISAN_HUNTING_POLICY.harvest(bodyId, turn, workers, bodyWildStocks);
        if (harvest.biomassKg() <= 0) return new ArtisanHuntingSale(0);
        bodyWildStocks.putAll(harvest.stocks());
        wildStocks.putAll(harvest.stocks());
        String food = ARTISAN_HUNTING_POLICY.foodMaterialId();
        double retained = ARTISAN_FOOD_RESERVE_POLICY.householdRetentionKg(
                harvest.outputsKg().getOrDefault(food, 0.0), dailyFoodNeed,
                foodStock.getOrDefault(food, 0.0), 1.0);
        if (retained > 0) foodStock.merge(food, retained, Double::sum);
        String hide = ARTISAN_HUNTING_POLICY.hideMaterialId();
        double retainedHide = Math.min(harvest.outputsKg().getOrDefault(hide, 0.0),
                Math.max(0, goodsPolicy.householdInputReserveKg(hide, artisans)
                        - artisanStock.getOrDefault(hide, 0.0)));
        if (retainedHide > 0) artisanStock.merge(hide, retainedHide, Double::sum);
        var lots = new ArrayList<com.spaceconquest.engine.industry.OreLot>();
        harvest.outputsKg().forEach((material, amount) -> {
            double saleable = material.equals(food) ? Math.max(0, amount - retained)
                    : material.equals(hide) ? Math.max(0, amount - retainedHide) : amount;
            if (saleable > 0) lots.add(new com.spaceconquest.engine.industry.OreLot(material,
                    "artisan:" + householdKey, saleable,
                    com.spaceconquest.engine.industry.OreAssay.standard(material)));
        });
        if (lots.isEmpty()) return new ArtisanHuntingSale(0);
        var sale = LocalMaterialSales.sell(state, turn, bodyId,
                new com.spaceconquest.engine.industry.OreInventory(lots), hubs, marketAccounts, true,
                saleJournal.demandBasketCreditsByHub());
        saleJournal.record(householdKey, "artisan-hunting", sale.hubPayments());
        sale.remaining().lots().forEach(lot -> artisanStock.merge(lot.materialId(), lot.massKg(), Double::sum));
        return new ArtisanHuntingSale(sale.credits());
    }

    private ArtisanForestSale settleArtisanForestry(GameState state, long turn, String householdKey,
            String bodyId, long workers, long artisans, Map<String, Double> artisanStock,
            Map<String, com.spaceconquest.engine.ecology.WildResourceStock> bodyWildStocks,
            Map<String, com.spaceconquest.engine.ecology.WildResourceStock> wildStocks,
            ArtisanConsumerGoodsPolicy goodsPolicy, Map<String, CommercialHub> hubs,
            Map<String, MarketAccount> marketAccounts, HouseholdSaleJournal saleJournal) {
        var harvest = ARTISAN_FORESTRY_POLICY.harvest(bodyId, turn, workers, bodyWildStocks);
        if (harvest.biomassKg() <= 0) return new ArtisanForestSale(0);
        bodyWildStocks.putAll(harvest.stocks());
        wildStocks.putAll(harvest.stocks());
        String roundwood = ARTISAN_FORESTRY_POLICY.roundwoodMaterialId();
        double reserve = goodsPolicy.householdInputReserveKg(roundwood, artisans);
        double retained = Math.min(harvest.outputsKg().getOrDefault(roundwood, 0.0),
                Math.max(0, reserve - artisanStock.getOrDefault(roundwood, 0.0)));
        if (retained > 0) artisanStock.merge(roundwood, retained, Double::sum);
        var lots = new ArrayList<com.spaceconquest.engine.industry.OreLot>();
        harvest.outputsKg().forEach((material, amount) -> {
            double saleable = material.equals(roundwood) ? Math.max(0, amount - retained) : amount;
            if (saleable > 0) lots.add(new com.spaceconquest.engine.industry.OreLot(material,
                    "artisan:" + householdKey, saleable,
                    com.spaceconquest.engine.industry.OreAssay.standard(material)));
        });
        if (lots.isEmpty()) return new ArtisanForestSale(0);
        var sale = LocalMaterialSales.sell(state, turn, bodyId,
                new com.spaceconquest.engine.industry.OreInventory(lots), hubs, marketAccounts, true,
                saleJournal.demandBasketCreditsByHub());
        saleJournal.record(householdKey, "artisan-forestry", sale.hubPayments());
        sale.remaining().lots().forEach(lot -> artisanStock.merge(lot.materialId(), lot.massKg(), Double::sum));
        return new ArtisanForestSale(sale.credits());
    }

    private ArtisanFarmSale sellArtisanFarmSurplus(GameState state, long turn, String householdKey,
            String bodyId, long artisans, ArtisanFarmingPolicy farmPolicy, ArtisanConsumerGoodsPolicy craftPolicy,
            Map<String, Double> inputStock, Map<String, CommercialHub> hubs,
            Map<String, MarketAccount> marketAccounts, HouseholdSaleJournal saleJournal) {
        String crop = farmPolicy.cropMaterialId();
        double retainedCropKg = Math.min(inputStock.getOrDefault(crop, 0.0),
                craftPolicy.householdInputReserveKg(crop, artisans));
        double saleableCropKg = Math.max(0, inputStock.getOrDefault(crop, 0.0) - retainedCropKg);
        var lots = new ArrayList<com.spaceconquest.engine.industry.OreLot>();
        addArtisanSaleLot(lots, crop, householdKey, saleableCropKg);
        for (String residue : farmPolicy.residueMaterialIds())
            addArtisanSaleLot(lots, residue, householdKey, inputStock.getOrDefault(residue, 0.0));
        if (lots.isEmpty()) return new ArtisanFarmSale(Map.copyOf(inputStock), 0);
        var sale = LocalMaterialSales.sell(state, turn, bodyId,
                new com.spaceconquest.engine.industry.OreInventory(lots), hubs, marketAccounts, true,
                saleJournal.demandBasketCreditsByHub());
        saleJournal.record(householdKey, "artisan-farm", sale.hubPayments());
        Map<String, Double> remaining = new HashMap<>(inputStock);
        remaining.put(crop, retainedCropKg + sale.remaining().massKg(crop));
        for (String residue : farmPolicy.residueMaterialIds())
            remaining.put(residue, sale.remaining().massKg(residue));
        return new ArtisanFarmSale(Map.copyOf(remaining), sale.credits());
    }

    private void addArtisanSaleLot(List<com.spaceconquest.engine.industry.OreLot> lots, String material,
            String householdKey, double amountKg) {
        if (amountKg > 0) lots.add(new com.spaceconquest.engine.industry.OreLot(material,
                "artisan:" + householdKey, amountKg,
                com.spaceconquest.engine.industry.OreAssay.standard(material)));
    }

    public record ArtisanPayment(String householdKey, String sourceAccountType, String sourceAccountId,
                                 String sourceCashAccount, String facilityId, double amountCredits) {}

    private record DurablePurchase(HouseholdDurables goods, double consumerCoverage, double luxuryCoverage,
                                   double consumerGoodsCoverage, Map<String, Double> foodMet) {}
    private record FoodPurchase(double basicRequestedKg, double exclusiveRequestedKg,
                                double basicBoughtKg, double exclusiveBoughtKg,
                                double animalSourceRequestedKg, double animalSourceBoughtKg,
                                double additionalFoodCaloriesKcal) {}

    private FoodPurchase purchasePreferredFood(String body, String stratum, long people, boolean eligible,
            Map<String, Double> requirements, Map<String, Double> unmet, Map<String, Double> provisions, Wallet wallet,
            double protectedElectricityCredits, double protectedWelfareCredits, double protectedSavingsCredits,
            Map<String, CommercialHub> hubs,
            Map<String, MarketAccount> markets, String walletId, MarketPurchaseQueue purchases,
            HouseholdNeedsPolicy policy, Map<String, Double> retainedFood) {
        var preference = policy.preferenceForStratum(stratum);
        double basic = policy.foodKgForStratum(false, stratum, people, requirements);
        double exclusive = policy.foodKgForStratum(true, stratum, people, requirements);
        double animalSource = policy.animalSourceKgForStratum(stratum, people, requirements);
        double additionalFoodCalories = eligible && "artisan".equals(stratum)
                ? consumeArtisanPantryCalories(people, retainedFood, policy) : 0;
        if (!eligible || preference.basicFoodShare() + preference.exclusiveFoodShare() <= 0 && animalSource <= 0)
            return new FoodPurchase(basic, exclusive, 0, 0, animalSource, 0, additionalFoodCalories);
        double retainedAnimalSource = withdraw(retainedFood, policy.animalSourceFood().materialId(), animalSource);
        if (!unmet.isEmpty()) return new FoodPurchase(basic, exclusive, 0, 0,
                animalSource, retainedAnimalSource, additionalFoodCalories);
        double protectedPreferenceCredits = protectedElectricityCredits + protectedWelfareCredits
                + protectedSavingsCredits;
        double basicBought = 0, exclusiveBought = 0;
        boolean exclusiveFirst = preference.exclusiveFoodShare() > preference.basicFoodShare();
        if (exclusiveFirst) {
            exclusiveBought = buyPreferredTier(body, policy.luxuryFood().materialId(), exclusive,
                    people, requirements, provisions, retainedFood, basicBought, exclusiveBought, 0, wallet,
                    protectedPreferenceCredits, hubs, markets, walletId, purchases, policy);
            basicBought = buyPreferredTier(body, policy.basicFood().materialId(), basic,
                    people, requirements, provisions, retainedFood, basicBought, exclusiveBought, 0, wallet,
                    protectedPreferenceCredits, hubs, markets, walletId, purchases, policy);
        } else {
            basicBought = buyPreferredTier(body, policy.basicFood().materialId(), basic,
                    people, requirements, provisions, retainedFood, basicBought, exclusiveBought, 0, wallet,
                    protectedPreferenceCredits, hubs, markets, walletId, purchases, policy);
            exclusiveBought = buyPreferredTier(body, policy.luxuryFood().materialId(), exclusive,
                    people, requirements, provisions, retainedFood, basicBought, exclusiveBought, 0, wallet,
                    protectedPreferenceCredits, hubs, markets, walletId, purchases, policy);
        }
        double animalBought = retainedAnimalSource + buyPreferredTier(body, policy.animalSourceFood().materialId(),
                animalSource - retainedAnimalSource,
                people, requirements, provisions, retainedFood, basicBought, exclusiveBought, 0, wallet,
                protectedPreferenceCredits, hubs, markets, walletId, purchases, policy);
        return new FoodPurchase(basic, exclusive, basicBought, exclusiveBought, animalSource, animalBought,
                additionalFoodCalories);
    }

    private double consumeArtisanPantryCalories(long people, Map<String, Double> retainedFood,
            HouseholdNeedsPolicy policy) {
        double remainingKcal = policy.preferenceForStratum("artisan").dailyEnergyKcal() * Math.max(0, people);
        Map<String, Double> calorieDensity = Map.of(
                policy.subsistenceFood().materialId(), policy.subsistenceFood().kilocaloriesPerKg(),
                policy.basicFood().materialId(), policy.basicFood().kilocaloriesPerKg(),
                policy.luxuryFood().materialId(), policy.luxuryFood().kilocaloriesPerKg(),
                policy.animalSourceFood().materialId(), policy.animalSourceFood().kilocaloriesPerKg());
        double consumedKcal = 0;
        for (String material : List.of(policy.subsistenceFood().materialId(), policy.basicFood().materialId(),
                policy.luxuryFood().materialId(), policy.animalSourceFood().materialId())) {
            double density = calorieDensity.getOrDefault(material, 0.0);
            if (density <= 0 || remainingKcal <= 0) continue;
            double consumedKg = Math.min(retainedFood.getOrDefault(material, 0.0), remainingKcal / density);
            if (consumedKg <= 0) continue;
            withdraw(retainedFood, material, consumedKg);
            double calories = consumedKg * density;
            consumedKcal += calories;
            remainingKcal = Math.max(0, remainingKcal - calories);
        }
        return consumedKcal;
    }

    private double buyPreferredTier(String body, String material, double requested, long people,
            Map<String, Double> physiology, Map<String, Double> provisions,
            Map<String, Double> retainedFood,
            double basicBought, double exclusiveBought, double animalBought, Wallet wallet,
            double protectedCredits,
            Map<String, CommercialHub> hubs,
            Map<String, MarketAccount> markets, String walletId, MarketPurchaseQueue purchases,
            HouseholdNeedsPolicy policy) {
        double residual = policy.fallbackStapleKg(people, physiology, basicBought, exclusiveBought, animalBought);
        double reserve = purchasableBasicCost(body,
                Map.of(policy.subsistenceFood().materialId(), residual), hubs);
        double suppliedFromPantry = withdraw(retainedFood, material, requested);
        double suppliedFromProvisions = withdraw(provisions, material, requested - suppliedFromPantry);
        return suppliedFromPantry + suppliedFromProvisions + buy(walletId, body, material,
                requested - suppliedFromPantry - suppliedFromProvisions, wallet,
                protectedCredits + reserve,
                hubs, markets, purchases);
    }

    private DurablePurchase buyDurables(String body, String stratum, String profession, long people,
                                       HouseholdDurables goods, Wallet wallet,
                                       double reserved, boolean basicsMet, Map<String, Double> physiology,
                                       Map<String, CommercialHub> hubs, Map<String, MarketAccount> markets,
                                       String walletId, MarketPurchaseQueue purchases, FoodPurchase preferredFood) {
        var policy = HouseholdDemandPolicy.load();
        var requested = policy.purchasesForProfessionAndStratum(profession, stratum, people, goods);
        var food = HouseholdNeedsPolicy.load();
        double fine = food.foodKgForStratum(false, stratum, people, physiology);
        double exclusive = food.foodKgForStratum(true, stratum, people, physiology);
        double fineBought = preferredFood.basicBoughtKg(), exclusiveBought = preferredFood.exclusiveBoughtKg();
        if (basicsMet) {
            buy(walletId, body, SECONDARY_GOOD, requested.consumerKg(), wallet, reserved, hubs, markets, purchases);
            buy(walletId, body, LUXURY_GOOD, requested.luxuryKg(), wallet, reserved, hubs, markets, purchases);
        }
        goods = goods.acquired(wallet.durableGoods);
        wallet.durableGoods = com.spaceconquest.engine.industry.OreInventory.empty();
        var daily = policy.needsForProfessionAndStratum(profession, stratum, people);
        boolean foodEligible = physiology.containsKey(food.qualityFoodEligibilityMaterial());
        var preference = food.preferenceForStratum(stratum);
        double fineMet = !foodEligible ? 0 : preference.basicFoodShare() <= 0 ? 1.0
                : fine <= 0 ? 1.0 : Math.clamp(fineBought / fine, 0, 1);
        double exclusiveMet = !foodEligible ? 0 : preference.exclusiveFoodShare() <= 0 ? 1.0
                : Math.clamp(exclusiveBought / exclusive, 0, 1);
        return new DurablePurchase(goods, Math.min(fineMet, policy.fulfillment(SECONDARY_GOOD, daily.consumerKg(), goods)),
                Math.min(exclusiveMet, policy.fulfillment(LUXURY_GOOD, daily.luxuryKg(), goods)),
                policy.coverageRatioForProfessionAndStratum(
                        SECONDARY_GOOD, profession, stratum, people, goods),
                Map.of(food.basicFood().materialId(), fineMet, food.luxuryFood().materialId(), exclusiveMet,
                        food.luxuryFood().materialId() + ".bonus", 0.0));
    }

    private DurablePurchase buyOptionalFood(String body, String stratum, long people,
            DurablePurchase current, Wallet wallet, double protectedCredits, boolean basicsMet,
            Map<String, Double> physiology, Map<String, CommercialHub> hubs,
            Map<String, MarketAccount> markets, String walletId, MarketPurchaseQueue purchases,
            HouseholdNeedsPolicy policy) {
        if (!basicsMet) return current;
        double basicRequest = policy.foodKgForStratum(false, stratum, people, physiology);
        double exclusiveRequest = policy.foodKgForStratum(true, stratum, people, physiology);
        double basicBought = current.foodMet().getOrDefault(policy.basicFood().materialId(), 0.0)
                * basicRequest;
        double exclusiveBought = current.foodMet().getOrDefault(policy.luxuryFood().materialId(), 0.0)
                * exclusiveRequest;
        double extraRequest = policy.extraExclusiveFoodKgForStratum(stratum, people, physiology);
        double extraBought = 0;
        if (policy.preferenceForStratum(stratum).basicFoodShare()
                + policy.preferenceForStratum(stratum).exclusiveFoodShare() <= 0) {
            basicBought = buy(walletId, body, policy.basicFood().materialId(), basicRequest, wallet,
                    protectedCredits, hubs, markets, purchases);
            exclusiveBought = buy(walletId, body, policy.luxuryFood().materialId(), exclusiveRequest, wallet,
                    protectedCredits, hubs, markets, purchases);
        } else if (extraRequest > 0) {
            extraBought = buy(walletId, body, policy.luxuryFood().materialId(), extraRequest, wallet,
                    protectedCredits, hubs, markets, purchases);
        }
        boolean eligible = physiology.containsKey(policy.qualityFoodEligibilityMaterial());
        double basicMet = !eligible || basicRequest <= 0 ? 0 : Math.clamp(basicBought / basicRequest, 0, 1);
        double exclusiveMet = !eligible || exclusiveRequest <= 0 ? 0
                : Math.clamp(exclusiveBought / exclusiveRequest, 0, 1);
        double extraMet = !eligible || extraRequest <= 0 ? 0 : Math.clamp(extraBought / extraRequest, 0, 1);
        return new DurablePurchase(current.goods(), current.consumerCoverage(), current.luxuryCoverage(),
                current.consumerGoodsCoverage(), Map.of(policy.basicFood().materialId(), basicMet,
                policy.luxuryFood().materialId(), exclusiveMet,
                policy.luxuryFood().materialId() + ".bonus", extraMet));
    }

    private DurablePurchase buyOptionalConsumerGoods(String body, String stratum, String profession, long people,
                                                      DurablePurchase current, Wallet wallet,
                                                      double protectedElectricityCredits, boolean basicsMet,
                                                      Map<String, CommercialHub> hubs,
                                                      Map<String, MarketAccount> markets, String walletId,
                                                      MarketPurchaseQueue purchases) {
        if (!basicsMet) return current;
        var policy = HouseholdDemandPolicy.load();
        double requested = policy.optionalConsumerGoodsPurchaseForProfessionAndStratum(
                profession, stratum, people, current.goods());
        buy(walletId, body, SECONDARY_GOOD, requested, wallet, protectedElectricityCredits,
                hubs, markets, purchases);
        var goods = current.goods().acquired(wallet.durableGoods);
        wallet.durableGoods = com.spaceconquest.engine.industry.OreInventory.empty();
        var daily = policy.needsForProfessionAndStratum(profession, stratum, people);
        return new DurablePurchase(goods,
                Math.min(current.consumerCoverage(), policy.fulfillment(SECONDARY_GOOD, daily.consumerKg(), goods)),
                current.luxuryCoverage(), policy.coverageRatioForProfessionAndStratum(
                        SECONDARY_GOOD, profession, stratum, people, goods),
                current.foodMet());
    }

    private List<IndustrialFacility> orbitalYardJobs(GameState state, OrbitalStation station) {
        List<IndustrialFacility> jobs = new ArrayList<>();
        for (StationModule module : station.modules()) {
            if (!module.isOnline() || module.productionApplicationId() != null
                    || !ShipyardWorkCapacity.isYardWorkforceModule(module)) continue;
            jobs.add(new IndustrialFacility(module.id(), station.id(),
                    ORBITAL_MODULE_PAYROLL_APPLICATION, station.ownerEntityId(),
                    station.ownershipType(), 1, ShipyardWorkCapacity.requiredWorkers(
                    state, station.ownerEntityId(), module),
                    ShipyardWorkCapacity.moduleProfession(module), false, 0.0));
        }
        return jobs;
    }

    private List<OrbitalStation> updateStationPayroll(List<OrbitalStation> stations,
                                                       Map<String, Integer> paidWorkers,
                                                       Map<String, Double> wageCosts,
                                                       Map<String, Map<String, Double>> provisionsByStation,
                                                       Map<String, OrbitalAtmosphereDay> atmosphereDaysByStation) {
        return stations.stream().map(station -> {
            List<StationModule> modules = station.modules().stream().map(module ->
                    ShipyardWorkCapacity.isYardWorkforceModule(module)
                            ? module.withPayroll(paidWorkers.getOrDefault(payrollFacilityId(module), 0),
                            wageCosts.getOrDefault(payrollFacilityId(module), 0.0)) : module).toList();
            Map<String, Double> cargo = provisionsByStation.getOrDefault(station.id(), station.storedCargoKg());
            return new OrbitalStation(station.id(), station.name(), station.systemId(),
                    station.planetOrbitId(), station.ownerEntityId(), station.ownershipType(),
                    station.totalSlots(), modules,
                    cargo,
                    station.currentPowerGenerationKw(), station.currentPowerDemandKw(),
                    station.currentShieldHealth(), station.maxShieldHealth(),
                    station.currentHullHealth(), station.maxHullHealth(),
                    station.armorMaterialId(), station.armorThicknessCm(),
                    station.isOperational(), station.populations(), station.parkingAltitudeKm(), station.orbitalPhaseRadians(),
                    station.storedOreInventory().adjusted(station.storedCargoKg(), cargo), station.storedFuelKg(),
                    station.fuelPreservation(), station.structuralMaterialId(), station.constructionMaterialSourcesKg(),
                    atmosphereDaysByStation.containsKey(station.id())
                            ? atmosphereDaysByStation.get(station.id()).snapshot()
                            : station.cabinAtmosphereByProfile());
        }).toList();
    }

    private String payrollFacilityId(StationModule module) {
        return module.productionApplicationId() == null ? module.id()
                : com.spaceconquest.engine.macrostructure.OrbitalFactoryFacilityProcessor.facilityId(module.id());
    }

    private double withdraw(Map<String, Double> provisions, String materialId, double requestedKg) {
        if (provisions == null || requestedKg <= 0) return 0;
        double available = Math.max(0, provisions.getOrDefault(materialId, 0.0));
        double supplied = Math.min(available, requestedKg);
        double remaining = available - supplied;
        if (remaining <= 1e-9) provisions.remove(materialId);
        else provisions.put(materialId, remaining);
        return supplied;
    }

    private IndustryHire payIndustryWorkers(String bodyId, String empireId, String professionId,
                                      long available,
                                      double wage, List<IndustrialFacility> facilities,
                                      Map<String, Integer> industryJobs, Map<String, Corporation> corporations,
                                      Map<String, Empire> empires, Map<String, IndustryAccount> industryAccounts,
                                      Map<String, Integer> paidWorkers,
                                      Map<String, Double> wagesByFacility,
                                      Map<String, PayrollSource> payrollSourcesByFacility) {
        double paid = 0.0;
        long hiredTotal = 0L;
        for (IndustrialFacility facility : facilities) {
            if (available <= 0) break;
            if (!bodyId.equals(facility.planetId()) || !IndustryJobSlots.supports(facility, professionId)
                    || facility.tier() <= 0) continue;
            Corporation corporation = corporations.get(facility.ownerEntityId());
            Empire stateOwner = empires.get(facility.ownerEntityId());
            boolean privateOwner = IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())
                    && corporation != null && empireId.equals(corporation.empireId());
            boolean publicOwner = IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())
                    && stateOwner != null && empireId.equals(stateOwner.id());
            if (!privateOwner && !publicOwner) continue;
            boolean treasuryJob = ORBITAL_MODULE_PAYROLL_APPLICATION.equals(facility.applicationId())
                    || com.spaceconquest.engine.industry.FactoryConstruction.PAYROLL_APPLICATION.equals(facility.applicationId());
            IndustryAccount account = industryAccounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()));
            double funds = privateOwner ? corporation.liquidCapitalReserves()
                    : treasuryJob ? stateOwner.treasuryCredits() : account.operatingCashCredits();
            var work = com.spaceconquest.engine.industry.ProductionWork.definition(facility.applicationId());
            boolean outputPaid = work != null && com.spaceconquest.engine.industry.ProductionWork.Definition.OUTPUT_SHARE
                    .equals(work.compensationMode());
            if (outputPaid) continue;
            String jobKey = IndustryJobSlots.key(facility.id(), professionId);
            int professionJobs = industryJobs.getOrDefault(jobKey, 0);
            long hired = Math.min(available, Math.min(professionJobs,
                    wage <= 0.0 ? professionJobs : (long) Math.floor(Math.max(0.0, funds) / wage)));
            if (hired <= 0) continue;
            double payment = hired * wage;
            if (privateOwner) {
                corporations.put(corporation.id(), new Corporation(corporation.id(), corporation.name(),
                        corporation.empireId(), corporation.headquartersEntityId(), corporation.marketOrientation(),
                        funds - payment, corporation.ownedFacilityIds(), corporation.ownedShipIds(),
                        corporation.claimedVeinIds(), corporation.controlledSystemIds()));
            } else if (treasuryJob) {
                empires.put(stateOwner.id(), new Empire(stateOwner.id(), stateOwner.name(),
                        stateOwner.raceId(), stateOwner.societyStructure(), funds - payment,
                        stateOwner.corporateTaxRate(), stateOwner.controlledSystemIds(),
                        stateOwner.ministries(), stateOwner.systemGovernorAssignments(),
                        stateOwner.unlockedTechIds(), stateOwner.activeShipDesignIds(), stateOwner.corporateInterestExpenseDeductibility()));
            } else {
                industryAccounts.put(facility.id(), account.withOperatingCash(funds - payment));
            }
            industryJobs.merge(jobKey, -(int) hired, Integer::sum);
            paidWorkers.merge(facility.id(), (int) hired, Integer::sum);
            wagesByFacility.merge(facility.id(), payment, Double::sum);
            PayrollSource payrollSource = privateOwner
                    ? new PayrollSource("CORPORATION", corporation.id(), "CASH")
                    : treasuryJob ? new PayrollSource("EMPIRE", stateOwner.id(), "CASH")
                    : new PayrollSource("INDUSTRY_ACCOUNT", facility.id(), "OPERATING_CASH");
            payrollSourcesByFacility.put(facility.id(), payrollSource);
            available -= hired;
            paid += payment;
            hiredTotal += hired;
        }
        return new IndustryHire(hiredTotal, paid);
    }

    private ArtisanHire payArtisanWorkers(GameState state, String bodyId, String empireId, String professionId,
            String householdKey, long available, long priorArtisanWorkers,
            double welfareSupportFraction, ArtisanLabourPolicy policy, long turn,
            List<IndustrialFacility> facilities,
            Map<String, Integer> industryJobs, Map<String, Corporation> corporations,
            Map<String, Empire> empires, Map<String, IndustryAccount> industryAccounts,
            Map<String, Double> outputCompensationByFacility,
            List<ArtisanPayment> artisanPayments, Map<String, Integer> paidWorkers) {
        long capacity = viableArtisanCapacity(state, bodyId, empireId, professionId, facilities,
                industryJobs, corporations, empires, industryAccounts);
        available = Math.min(available, policy.workersForNextDay(priorArtisanWorkers,
                capacity, available, welfareSupportFraction, householdKey + "/legacy-output-share", turn));
        long hiredTotal = 0;
        double earnings = 0;
        double taxable = 0;
        for (IndustrialFacility facility : facilities) {
            if (available <= 0) break;
            if (!bodyId.equals(facility.planetId()) || !IndustryJobSlots.supports(facility, professionId)
                    || facility.tier() <= 0) continue;
            var work = com.spaceconquest.engine.industry.ProductionWork.definition(state, facility);
            if (work == null || !com.spaceconquest.engine.industry.ProductionWork.Definition.OUTPUT_SHARE
                    .equals(work.compensationMode())) continue;
            Corporation corporation = corporations.get(facility.ownerEntityId());
            Empire stateOwner = empires.get(facility.ownerEntityId());
            boolean privateOwner = IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())
                    && corporation != null && empireId.equals(corporation.empireId());
            boolean publicOwner = IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())
                    && stateOwner != null && empireId.equals(stateOwner.id());
            if (!privateOwner && !publicOwner) continue;
            IndustryAccount account = industryAccounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()));
            int professionJobs = industryJobs.getOrDefault(IndustryJobSlots.key(facility.id(), professionId), 0);
            long producingWorkers = ArtisanProductionCapacity.viableWorkers(
                    professionJobs, account.paidWorkers(), account.producedKg());
            if (producingWorkers <= 0) continue;
            OutputCompensation result = settleOutputPaidWorkers(facility, householdKey, available,
                    industryJobs, privateOwner ? corporation.liquidCapitalReserves() : account.operatingCashCredits(),
                    account, corporation, privateOwner,
                    industryAccounts, corporations, paidWorkers, outputCompensationByFacility, artisanPayments);
            available -= result.workers();
            hiredTotal += result.workers();
            earnings += result.earnings();
            taxable += result.taxableEarnings();
        }
        return new ArtisanHire(hiredTotal, earnings, taxable);
    }

    private long viableArtisanCapacity(GameState state, String bodyId, String empireId, String professionId,
            List<IndustrialFacility> facilities, Map<String, Integer> industryJobs,
            Map<String, Corporation> corporations, Map<String, Empire> empires,
            Map<String, IndustryAccount> industryAccounts) {
        long capacity = 0;
        for (IndustrialFacility facility : facilities) {
            if (!bodyId.equals(facility.planetId()) || !IndustryJobSlots.supports(facility, professionId)
                    || facility.tier() <= 0) continue;
            var work = com.spaceconquest.engine.industry.ProductionWork.definition(state, facility);
            if (work == null || !com.spaceconquest.engine.industry.ProductionWork.Definition.OUTPUT_SHARE
                    .equals(work.compensationMode())) continue;
            Corporation corporation = corporations.get(facility.ownerEntityId());
            Empire stateOwner = empires.get(facility.ownerEntityId());
            boolean privateOwner = IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())
                    && corporation != null && empireId.equals(corporation.empireId());
            boolean publicOwner = IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())
                    && stateOwner != null && empireId.equals(stateOwner.id());
            if (!privateOwner && !publicOwner) continue;
            IndustryAccount account = industryAccounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()));
            capacity += ArtisanProductionCapacity.viableWorkers(industryJobs.getOrDefault(
                            IndustryJobSlots.key(facility.id(), professionId), 0),
                    account.paidWorkers(), account.producedKg());
        }
        return capacity;
    }

    private OutputCompensation settleOutputPaidWorkers(IndustrialFacility facility, String householdKey,
            long available, Map<String, Integer> industryJobs, double funds, IndustryAccount account,
            Corporation corporation, boolean privateOwner, Map<String, IndustryAccount> industryAccounts,
            Map<String, Corporation> corporations, Map<String, Integer> paidWorkers,
            Map<String, Double> outputCompensationByFacility, List<ArtisanPayment> artisanPayments) {
        long producingWorkers = Math.max(0, account.paidWorkers());
        String jobKey = IndustryJobSlots.key(facility.id(), facility.workerProfessionId());
        long hired = Math.min(available, Math.min(industryJobs.getOrDefault(jobKey, 0), producingWorkers));
        if (hired <= 0) return new OutputCompensation(0, 0, 0);
        double soldKg = account.soldKg().values().stream().mapToDouble(Double::doubleValue).sum();
        double producedKg = account.producedKg().values().stream().mapToDouble(Double::doubleValue).sum();
        long workerDays = hired;
        double dailyCosts = account.inputCostsCredits() + account.powerCostsCredits()
                + account.tariffCredits() + account.maintenanceCostsCredits();
        double retainedKg = account.householdRetainedKg().values().stream().mapToDouble(Double::doubleValue).sum();
        var settlement = ArtisanOutputSettlement.settleRealized(facility.applicationId(), workerDays,
                account.paidWorkers(), producedKg, retainedKg, soldKg, account.salesCredits(), dailyCosts);
        double earned = Math.min(Math.max(0, funds), Math.max(0, settlement.netEarningsCredits()));
        double taxable = Math.min(earned, settlement.taxableEarningsCredits());
        if (privateOwner) corporations.put(corporation.id(), new Corporation(corporation.id(), corporation.name(),
                corporation.empireId(), corporation.headquartersEntityId(), corporation.marketOrientation(),
                funds - earned, corporation.ownedFacilityIds(), corporation.ownedShipIds(),
                corporation.claimedVeinIds(), corporation.controlledSystemIds()));
        else industryAccounts.put(facility.id(), account.withOperatingCash(funds - earned));
        if (earned > 0) {
            outputCompensationByFacility.merge(facility.id(), earned, Double::sum);
            artisanPayments.add(new ArtisanPayment(householdKey, privateOwner ? "CORPORATION" : "INDUSTRY_ACCOUNT",
                    privateOwner ? corporation.id() : facility.id(), privateOwner ? "CASH" : "OPERATING_CASH",
                    facility.id(), earned));
        }
        industryJobs.merge(jobKey, -(int) hired, Integer::sum);
        paidWorkers.merge(facility.id(), (int) hired, Integer::sum);
        return new OutputCompensation(hired, earned, taxable);
    }

    private record OutputCompensation(long workers, double earnings, double taxableEarnings) {}

    private double buy(String walletId, String bodyId, String resourceId, double requested, Wallet wallet,
                       double protectedCredits,
                       Map<String, CommercialHub> hubs, Map<String, MarketAccount> accounts,
                       MarketPurchaseQueue purchases) {
        if (requested <= 0.0) return 0.0;
        double acquired = 0.0;
        for (CommercialHub hub : List.copyOf(hubs.values())) {
            if (!bodyId.equals(hub.entityId())) continue;
            MarketOrder order = hub.activeOrders().get(resourceId);
            if (order == null || !Double.isFinite(order.supplyKg()) || order.supplyKg() <= 0.0
                    || !Double.isFinite(order.pricePerKg()) || order.pricePerKg() < 0.0) continue;
            double price = com.spaceconquest.engine.market.MarketHubPricing.buyerPrice(hub, order.pricePerKg());
            purchases.reconcileStock(hub.id(), resourceId, order.supplyKg());
            purchases.reconcileBuyerCredits(walletId, Math.max(0.0, wallet.credits - protectedCredits));
            purchases.submit(walletId, hub.id(), resourceId, requested - acquired, price, price);
            var receipt = purchases.settlePending().getFirst();
            double quantity = receipt.purchasedKg();
            double cost = receipt.paymentCredits();
            if (quantity <= 0.0) continue;
            if (HouseholdDemandPolicy.load().durables().containsKey(resourceId))
                wallet.durableGoods = wallet.durableGoods.plus(order.oreInventory().take(resourceId, quantity, order.supplyKg()));
            if (HouseholdWaterPolicy.load().potableMaterialId().equals(resourceId))
                wallet.waterBought = wallet.waterBought.plus(order.oreInventory().take(resourceId, quantity, order.supplyKg()));
            wallet.credits = Math.max(0.0, wallet.credits - cost);
            wallet.spent += cost;
            wallet.hubPayments.add(new LocalMaterialSales.HubPayment(hub.id(), cost, 0.0));
            MarketAccount previous = accounts.get(hub.id());
            accounts.put(hub.id(), (previous == null ? new MarketAccount(hub.id(), 0.0) : previous)
                    .receive(cost));
            var updatedOrder = new MarketOrder(resourceId, order.supplyKg() - quantity,
                    order.demandKg(), order.pricePerKg(), order.shortcomingScore(),
                    order.withSupply(order.supplyKg() - quantity).oreInventory());
            hubs.put(hub.id(), hub.withMaterialInventory(hub.stockHistory().currentTurn(),
                    Math.max(0.0, hub.currentStoredWeightKg() - quantity), resourceId, updatedOrder));
            purchases.reconcileStock(hub.id(), resourceId, Math.max(0.0, order.supplyKg() - quantity));
            acquired += quantity;
            if (acquired >= requested) break;
        }
        return acquired;
    }

    private double purchasableBasicCost(String bodyId, Map<String, Double> requirements,
                                        Map<String, CommercialHub> hubs) {
        double cost = 0.0;
        for (var requirement : requirements.entrySet()) {
            double remaining = requirement.getValue();
            for (CommercialHub hub : hubs.values()) {
                if (!bodyId.equals(hub.entityId())) continue;
                MarketOrder order = hub.activeOrders().get(requirement.getKey());
                if (order == null || !Double.isFinite(order.supplyKg()) || order.supplyKg() <= 0.0
                        || !Double.isFinite(order.pricePerKg()) || order.pricePerKg() < 0.0) continue;
                double quantity = Math.min(remaining, order.supplyKg());
                cost += quantity * com.spaceconquest.engine.market.MarketHubPricing.buyerPrice(hub, order.pricePerKg());
                remaining -= quantity;
                if (remaining <= 0.0) break;
            }
        }
        return cost;
    }

    private Map<String, Long> publicJobs(SystemEconomy economy, long systemPopulation) {
        if (economy == null) return new HashMap<>();
        Map<String, Long> jobs = new HashMap<>();
        jobs.put("bureaucrat", (long) Math.floor(Math.max(0, systemPopulation)
                * PUBLIC_STAFFING.bureaucratsPerResident() * Math.clamp(economy.publicServicesAllocation(), 0, 1)));
        var education = EducationStaffing.fundedPositions(economy);
        jobs.put("teacher", education.teachers());
        jobs.put("scientist", education.scientists());
        jobs.put("police", economy.employedPolice());
        jobs.put("medical_worker", economy.employedMedicalWorkers());
        jobs.put("engineer", economy.employedEngineers());
        jobs.put("technician", economy.employedTechnicians());
        jobs.put("soldier", economy.employedSoldiers());
        return jobs;
    }

    private void limitPublicHiring(GameState state, String empireId, String systemId, Map<String, Long> jobs,
                                   boolean monthlyHiringReview) {
        if (jobs.isEmpty()) return;
        Map<String, Long> previouslyPaid = new HashMap<>();
        boolean payrollRecorded = false;
        for (var account : state.householdAccounts()) {
            if (!empireId.equals(account.empireId()) || !systemId.equals(account.systemId())) continue;
            payrollRecorded |= account.employment().workingAge() > 0;
            if (account.wageIncomeCredits() > 0)
                previouslyPaid.merge(account.professionId(), account.employment().publicWorkers(), Long::sum);
        }
        if (state.turn() <= 1 && !payrollRecorded) return;
        jobs.replaceAll((profession, funded) -> WorkforceSkillPolicy.publicHiringLimit(
                profession, funded, previouslyPaid.getOrDefault(profession, 0L), monthlyHiringReview));
    }

    private static final class Wallet {
        private com.spaceconquest.engine.industry.OreInventory durableGoods = com.spaceconquest.engine.industry.OreInventory.empty();
        private com.spaceconquest.engine.industry.OreInventory waterBought = com.spaceconquest.engine.industry.OreInventory.empty();
        private final List<LocalMaterialSales.HubPayment> hubPayments = new ArrayList<>();
        private double credits;
        private double spent;
        private double protectedNonPrimaryCredits;

        private Wallet(double credits) {
            this.credits = credits < 0 && credits > -1e-9 ? 0.0 : credits;
        }
    }

    private static final class HouseholdSaleJournal {
        private com.spaceconquest.engine.economy.FinancialDebtLedger ledger;
        private final long turn;
        private final Map<String, Double> depositInterestByBody = new TreeMap<>();
        private final Map<String, Double> demandBasketCreditsByHub = new HashMap<>();
        private final List<FinancialDebtLedger.HouseholdMaterialSale> materialSales = new ArrayList<>();
        private final List<FinancialDebtLedger.CashTransfer> cashTransfers = new ArrayList<>();

        private HouseholdSaleJournal(com.spaceconquest.engine.economy.FinancialDebtLedger opening, long turn) {
            ledger = opening;
            this.turn = turn;
        }

        private Map<String, Double> demandBasketCreditsByHub() {
            return demandBasketCreditsByHub;
        }

        private void record(String householdId, String saleType,
                            List<LocalMaterialSales.HubPayment> payments) {
            if (payments != null && !payments.isEmpty()) materialSales.add(
                    new FinancialDebtLedger.HouseholdMaterialSale(householdId, saleType, payments));
        }

        private void recordServicePayment(String householdId, String bodyId, double amount) {
            cashTransfers.add(new FinancialDebtLedger.CashTransfer("HOUSEHOLD", householdId, "CASH",
                    "SERVICE_WORKERS", bodyId, "DIRECT_PAYMENT", amount, turn,
                    "HOUSEHOLD_SERVICE_PAYMENT", bodyId));
        }

        private void recordServiceInput(String bodyId, String materialId, String hubId, double amount) {
            cashTransfers.add(new FinancialDebtLedger.CashTransfer("SERVICE_WORKERS", bodyId,
                    "DIRECT_PAYMENT", "MARKET_HUB", hubId, "CASH", amount, turn,
                    "SERVICE_OPERATING_INPUT_PURCHASE", materialId));
        }

        private void flushCashTransfers() {
            if (!materialSales.isEmpty()) {
                ledger = ledger.recordHouseholdMaterialSales(materialSales, turn);
                materialSales.clear();
            }
            if (cashTransfers.isEmpty()) return;
            ledger = ledger.recordCashTransfers(cashTransfers);
            cashTransfers.clear();
        }

        private void recordDepositInterest(String bodyId, double amount) {
            if (amount > 0.0) depositInterestByBody.merge(bodyId, amount, Double::sum);
        }

        private void recordSavingsReassignment(String bodyId, Map<String, HouseholdAccount> opening,
                                               Map<String, Double> allocated) {
            ledger = ledger.recordHouseholdSavingsReassignment(bodyId, opening, allocated, turn);
        }

        private com.spaceconquest.engine.economy.FinancialDebtLedger ledger() {
            flushCashTransfers();
            depositInterestByBody.forEach((bodyId, amount) ->
                    ledger = ledger.recordHouseholdDepositInterest(bodyId, amount, turn));
            depositInterestByBody.clear();
            return ledger;
        }
    }

    public record TurnResult(List<HouseholdAccount> householdAccounts,
                             List<OrbitalStation> orbitalStations,
                             List<CommercialHub> commercialHubs,
                             List<Corporation> corporations, List<Empire> empires,
                             List<MarketAccount> marketAccounts,
                             Map<String, Double> incomeTaxByBody, Map<String, Double> grossWagesByBody,
                             Map<String, Double> publicWagesByBody, Map<String, Double> serviceWagesByBody,
                             Map<String, Double> welfareByBody,
                             Map<String, Integer> paidWorkersByFacility,
                             Map<String, Double> wagesByFacility,
                             List<IndustryAccount> industryAccounts,
                             Map<String, Double> infrastructureWagesBySystem, BusinessLedger businessLedger,
                             Map<String, PayrollSource> payrollSourcesByFacility,
                             com.spaceconquest.engine.economy.FinancialDebtLedger financialDebtLedger,
                             List<ArtisanPayment> artisanPayments,
                             Map<String, Double> outputCompensationByFacility,
                             List<com.spaceconquest.engine.ecology.WildResourceStock> wildResourceStocks,
                             List<com.spaceconquest.engine.industry.GeologicalDeposit> geologicalDeposits) {}

    public record PayrollSource(String accountType, String accountId, String cashAccountClass) {}
}
