package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameClock;
import com.spaceconquest.engine.GameState;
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
    private static final String ORBITAL_MODULE_PAYROLL_APPLICATION = "orbital_yard_module_payroll";
    private static final int WORKING_AGE = 18;
    private static final int RETIREMENT_AGE = 65;
    private static final double PENSION_CREDITS_PER_RETIREE = 0.05;
    private static final String SECONDARY_GOOD = "consumer_goods";
    private static final String LUXURY_GOOD = "luxury_goods";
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
        var payrollFacilities = new ArrayList<IndustrialFacility>();
        state.surveyTeams().stream().filter(t -> t.fleetId().isBlank()).filter(t -> com.spaceconquest.engine.industry.SurveyOperations.controls(state, t.empireId(), t.bodyId()))
                .map(com.spaceconquest.engine.industry.SurveyTeam::payrollJob).forEach(payrollFacilities::add);
        payrollFacilities.addAll(state.industrialFacilities());
        payrollFacilities.addAll(com.spaceconquest.engine.industry.FactoryConstruction.payrollJobs(state));
        Map<String, Race> raceById = new HashMap<>();
        for (Race race : races) raceById.put(race.id(), race);
        Map<String, HouseholdAccount> previous = new HashMap<>();
        for (HouseholdAccount account : state.householdAccounts()) previous.put(account.key(), account);
        Map<String, CommercialHub> hubs = new LinkedHashMap<>();
        for (CommercialHub hub : state.commercialHubs()) hubs.put(hub.id(), hub.observeDay(state.turn()));
        Map<MarketPurchaseQueue.StockKey, Double> openingStock = new HashMap<>();
        for (var hub : hubs.values()) for (var order : hub.activeOrders().values())
            openingStock.put(new MarketPurchaseQueue.StockKey(hub.id(), order.resourceId()), order.supplyKg());
        var purchases = sharedPurchases == null
                ? new MarketPurchaseQueue(openingStock, Map.of()) : sharedPurchases;
        Map<String, MarketAccount> marketAccounts = new HashMap<>();
        for (MarketAccount account : state.marketAccounts()) marketAccounts.put(account.hubId(), account);
        Map<String, Corporation> corporations = new LinkedHashMap<>();
        for (Corporation corporation : state.corporations()) corporations.put(corporation.id(), corporation);
        Map<String, Empire> empires = new LinkedHashMap<>();
        for (Empire empire : state.empires()) empires.put(empire.id(), empire);
        Map<String, IndustryAccount> industryAccounts = new LinkedHashMap<>();
        for (IndustryAccount account : state.industryAccounts()) industryAccounts.put(account.facilityId(), account);
        Map<String, Integer> industryJobs = new HashMap<>();
        for (IndustrialFacility facility : payrollFacilities) {
            var decision = state.businessLedger().operatingDecisions().get(facility.id());
            industryJobs.put(facility.id(), decision == null ? Math.max(0, facility.allocatedWorkers()) : decision.requestedWorkers());
            if (com.spaceconquest.engine.logistics.InfrastructureService.find(facility.applicationId()) != null)
                industryJobs.computeIfPresent(facility.id(), (id, requested) -> (int) Math.min(requested, facility.productionEquipment().referenceCrew()));
        }
        for (OrbitalStation station : state.orbitalStations()) {
            for (IndustrialFacility job : orbitalYardJobs(state, station)) {
                industryJobs.put(job.id(), job.allocatedWorkers());
            }
        }
        Map<String, Integer> paidWorkersByFacility = new HashMap<>();
        Map<String, Double> wagesByFacility = new HashMap<>();
        Map<String, Double> taxByBody = new HashMap<>();
        Map<String, Double> grossWagesByBody = new HashMap<>();
        Map<String, Double> publicWagesByBody = new HashMap<>();
        Map<String, Double> infrastructureWagesBySystem = new HashMap<>();
        Map<String, Double> welfareByBody = new HashMap<>();
        List<HouseholdAccount> accounts = new ArrayList<>();
        Map<String, Map<String, Double>> provisionsByStation = new HashMap<>();
        Map<String, OrbitalAtmosphereDay> atmosphereDaysByStation = new HashMap<>();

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
            Map<String, Long> publicJobs = publicJobs(economy, systemPopulation,
                    PublicIndustryFunding.reserved(state, economy));
            Map<String, Long> publicTrainingDemand = new HashMap<>(publicJobs);
            limitPublicHiring(state, empire.id(), system.id(), publicJobs, monthlyHiringReview);
            for (Planet planet : system.planets()) {
                processBody(state, planet.id(), planet.atmosphere(), system.id(), empire, planet.populations(),
                        residentialHousingCoverage(state, planet.id(), planet.atmosphere(), planet.populations(), raceById), economy, educationServices,
                        payrollFacilities, raceById, previous, publicJobs, publicTrainingDemand, industryJobs, corporations,
                        empires, industryAccounts, paidWorkersByFacility, wagesByFacility,
                        hubs, marketAccounts, taxByBody, grossWagesByBody, publicWagesByBody,
                        infrastructureWagesBySystem,
                        welfareByBody, accounts, energyPrices, purchases, null, null);
                for (Moon moon : planet.moons()) {
                    processBody(state, moon.id(), moon.atmosphere(), system.id(), empire, moon.populations(),
                            residentialHousingCoverage(state, moon.id(), moon.atmosphere(), moon.populations(), raceById), economy, educationServices,
                            payrollFacilities, raceById, previous, publicJobs, publicTrainingDemand, industryJobs, corporations,
                            empires, industryAccounts, paidWorkersByFacility, wagesByFacility,
                            hubs, marketAccounts, taxByBody, grossWagesByBody, publicWagesByBody,
                            infrastructureWagesBySystem,
                            welfareByBody, accounts, energyPrices, purchases, null, null);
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
                processBody(state, station.id(), "none", system.id(), empire, station.populations(),
                        ResidentialHousingCoverage.evaluateEnclosed(station.habitationCapacityByAtmosphereProfile(),
                                station.populations(), raceById), economy, educationServices,
                        stationJobs, raceById, previous, publicJobs, publicTrainingDemand, industryJobs,
                        corporations, empires, industryAccounts, paidWorkersByFacility,
                        wagesByFacility, hubs, marketAccounts, taxByBody, grossWagesByBody,
                        publicWagesByBody, infrastructureWagesBySystem, welfareByBody, accounts, energyPrices, purchases, provisions,
                        stationAtmosphere);
            }
            for (var belt : system.asteroidBelts()) {
                if (belt.populations().isEmpty()) continue;
                processBody(state, belt.id(), "none", system.id(), empire, belt.populations(), Map.of(), economy, educationServices,
                        payrollFacilities, raceById, previous, publicJobs, publicTrainingDemand, industryJobs,
                        corporations, empires, industryAccounts, paidWorkersByFacility,
                        wagesByFacility, hubs, marketAccounts, taxByBody, grossWagesByBody,
                        publicWagesByBody, infrastructureWagesBySystem, welfareByBody, accounts, energyPrices, purchases, null, null);
            }
        }
        retainEstates(state, accounts, previous, hubs, marketAccounts);
        if (sharedPurchases == null) purchases.finish();
        Set<String> orbitalBodies = state.orbitalStations().stream()
                .map(com.spaceconquest.engine.macrostructure.OrbitalStation::id)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        return new TurnResult(HouseholdWaterService.sanitation(accounts, orbitalBodies), updateStationPayroll(state.orbitalStations(),
                paidWorkersByFacility, wagesByFacility, provisionsByStation, atmosphereDaysByStation), List.copyOf(hubs.values()),
                List.copyOf(corporations.values()), List.copyOf(empires.values()),
                marketAccounts.values().stream()
                        .sorted(Comparator.comparing(MarketAccount::hubId)).toList(),
                Map.copyOf(taxByBody), Map.copyOf(grossWagesByBody), Map.copyOf(publicWagesByBody),
                Map.copyOf(welfareByBody), Map.copyOf(paidWorkersByFacility),
                        Map.copyOf(wagesByFacility), List.copyOf(industryAccounts.values()),
                Map.copyOf(infrastructureWagesBySystem), state.businessLedger());
    }

    private void retainEstates(GameState state, List<HouseholdAccount> accounts, Map<String, HouseholdAccount> previous,
                               Map<String, CommercialHub> hubs, Map<String, MarketAccount> markets) {
        long turn = state.turn();
        Set<String> active = new HashSet<>(); accounts.forEach(a -> active.add(a.key()));
        for (var old : previous.values()) {
            if (active.contains(old.key()) || old.savingsCredits() == 0 && !old.durables().hasCustody() && !old.water().hasCustody()) continue;
            var sale = HouseholdGoodsMarket.sell(state, turn, old.bodyId(), old.durables().retire(turn, old.professionId()), hubs, markets);
            var water = HouseholdWaterService.settle(state, turn, old.bodyId(), old.water(), 0,
                    com.spaceconquest.engine.industry.OreInventory.empty(), hubs, markets);
            accounts.add(new HouseholdAccount(old.bodyId(), old.systemId(), old.empireId(), old.raceId(),
                    old.professionId(), 0, old.savingsCredits() + sale.credits() + water.credits(), 0, 0, 0, 0,
                    Map.of(), 1, 1, 0, 0, old.wellbeing().withNeedGroups(
                            old.wellbeing().subsistence().assess(turn, Map.of(), Map.of()), Map.of()),
                    HouseholdEmployment.none(), sale.goods(), water.water()));
        }
    }

    private void processBody(GameState state, String bodyId, String atmosphere, String systemId, Empire empire,
                             List<Population> populations,
                             Map<String, ResidentialHousingCoverage.Coverage> housingCoverage,
                             SystemEconomy economy, WorkforceSkillPolicy.EducationServices educationServices, List<IndustrialFacility> facilities, Map<String, Race> races,
                             Map<String, HouseholdAccount> previous, Map<String, Long> publicJobs,
                             Map<String, Long> publicTrainingDemand,
                             Map<String, Integer> industryJobs,
                             Map<String, Corporation> corporations, Map<String, Empire> empires,
                             Map<String, IndustryAccount> industryAccounts,
                             Map<String, Integer> paidWorkersByFacility,
                             Map<String, Double> wagesByFacility, Map<String, CommercialHub> hubs,
                             Map<String, MarketAccount> marketAccounts, Map<String, Double> taxes,
                             Map<String, Double> grossWages, Map<String, Double> publicWages,
                             Map<String, Double> infrastructureWages,
                             Map<String, Double> welfareByBody,
                             List<HouseholdAccount> accounts, Map<String, Double> energyPrices,
                             MarketPurchaseQueue purchases, Map<String, Double> provisions,
                             OrbitalAtmosphereDay stationAtmosphere) {
        long turn = state.turn();
        double tariff = energyPrices.getOrDefault(bodyId, PowerBillingProcessor.PRICE_PER_KWH);
        Map<String, List<CitizenCohort>> groups = new TreeMap<>();
        for (CitizenCohort cohort : jobMobility.distribute(bodyId, systemId, populations,
                previous, publicTrainingDemand, facilities, economy,
                educationServices.coverage(empire.id(), systemId, bodyId), turn)) {
            groups.computeIfAbsent(cohort.raceId() + "/" + cohort.professionId(),
                    ignored -> new ArrayList<>()).add(cohort);
        }
        var counts = new TreeMap<String, Long>();
        groups.values().forEach(cs -> cs.forEach(c -> counts.merge(bodyId + "/" + c.raceId() + "/" + c.professionId(), c.headcount(), Long::sum)));
        var custody = HouseholdDurableCustody.allocate(bodyId, counts, previous);
        previous.replaceAll((key, old) -> custody.containsKey(key) ? old.withDurables(custody.get(key)) : old);
        for (List<CitizenCohort> cohorts : groups.values()) {
            CitizenCohort first = cohorts.getFirst();
            long headcount = cohorts.stream().mapToLong(CitizenCohort::headcount).sum();
            long working = cohorts.stream().filter(c -> c.ageBracket() >= WORKING_AGE
                    && c.ageBracket() < RETIREMENT_AGE).mapToLong(CitizenCohort::headcount).sum();
            long retired = cohorts.stream().filter(c -> c.ageBracket() >= RETIREMENT_AGE)
                    .mapToLong(CitizenCohort::headcount).sum();
            String key = bodyId + "/" + first.raceId() + "/" + first.professionId();
            var sale = HouseholdGoodsMarket.sell(state, turn, bodyId,
                    custody.getOrDefault(key, HouseholdDurables.empty()).retire(turn, first.professionId()), hubs, marketAccounts);
            double wage = Profession.getBaseWageForProfession(first.professionId());
            long publicHired = Math.min(working, publicJobs.getOrDefault(first.professionId(), 0L));
            publicJobs.merge(first.professionId(), -publicHired, Long::sum);
            publicTrainingDemand.computeIfPresent(first.professionId(), (profession, remaining) -> Math.max(0, remaining - working));
            double publicPay = publicHired * wage;
            IndustryHire industryHire = payIndustryWorkers(bodyId, empire.id(), first.professionId(),
                    working - publicHired, wage, facilities, industryJobs, corporations, empires,
                    industryAccounts,
                    paidWorkersByFacility, wagesByFacility);
            double industrialPay = industryHire.wages();
            double income = publicPay + industrialPay;
            double welfare = retired * PENSION_CREDITS_PER_RETIREE;
            double taxRate = economy == null ? 0.10 : Math.clamp(economy.taxRate(), 0.0, 0.50);
            double tax = income * taxRate;
            Race race = races.get(first.raceId());
            Map<String, Double> requirements = race != null
                    ? populationProcessor.calculateDailyMarketRequirements(headcount, races.get(first.raceId()), atmosphere,
                            provisions != null)
                    : Map.of("food_matrix", headcount * 0.1);
            String respirationProfile = race == null ? "" : RespirationPolicy.load().profileIdForRace(race);
            if (stationAtmosphere != null && race != null)
                requirements = stationAtmosphere.consume(respirationProfile, requirements,
                        RespirationPolicy.load().forRace(race).requiredKg(headcount), provisions);
            var housingNeed = housingCoverage.getOrDefault(first.raceId(), ResidentialHousingCoverage.Coverage.untracked());
            double electricityNeed = PowerBillingProcessor.householdDemandKwh(empire, headcount);
            Wallet wallet = new Wallet(Math.max(0.0, previous.containsKey(key)
                    ? previous.get(key).savingsCredits() : 0.0) + income + welfare - tax + sale.credits());
            // Missing stock remains a physical shortage, not a cash benefit for other goods.
            double basicCost = purchasableBasicCost(bodyId, requirements, hubs)
                    + electricityNeed * tariff;
            double basicSupport = Math.max(0.0, basicCost - wallet.credits);
            welfare += basicSupport;
            wallet.credits += basicSupport;
            Map<String, Double> unmetBasic = new LinkedHashMap<>();
            requirements.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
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
                            : HouseholdWaterPolicy.load().orbitalWastewaterFraction());
            HouseholdWellbeing priorWellbeing = previous.containsKey(key)
                    ? previous.get(key).wellbeing() : HouseholdWellbeing.healthy();
            HouseholdEmployment priorEmployment = previous.containsKey(key)
                    ? previous.get(key).employment() : HouseholdEmployment.none();
            var durable = buyDurables(bodyId, first.professionId(), headcount, sale.goods(), wallet,
                    electricityNeed * tariff, unmetBasic.isEmpty() && water.fulfillment() >= 1 - 1e-9,
                    requirements, hubs, marketAccounts, key, purchases);
            var assessedNeeds = HouseholdSubsistence.history(key, headcount, counts, previous)
                    .assess(turn, requirements, unmetBasic);
            if (housingNeed.artificialAtmosphereRequired())
                assessedNeeds = assessedNeeds.withRequiredHousingCoverage(housingNeed.requiredGood());
            double housingBasicCoverage = housingNeed.artificialAtmosphereRequired() ? 1 : housingNeed.basicGood();
            accounts.add(new HouseholdAccount(bodyId, systemId, empire.id(), first.raceId(),
                    first.professionId(), headcount, wallet.credits, income, welfare, tax, wallet.spent,
                    unmetBasic, Math.min(durable.consumerCoverage(), housingBasicCoverage), durable.luxuryCoverage(),
                    0.0, electricityNeed, priorWellbeing.withNeedGroups(
                            assessedNeeds, durable.foodMet()),
                    priorEmployment.settle(working, publicHired, industryHire.workers()), durable.goods(), water,
                    WorkforceSkillPolicy.average(cohorts, headcount)));
            taxes.merge(bodyId, tax, Double::sum);
            grossWages.merge(bodyId, income, Double::sum);
            publicWages.merge(bodyId, publicPay, Double::sum);
            if ("engineer".equals(first.professionId()) || "technician".equals(first.professionId())) {
                infrastructureWages.merge(systemId, publicPay, Double::sum);
            }
            welfareByBody.merge(bodyId, welfare, Double::sum);
        }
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

    private HouseholdWater buyWater(GameState state, long turn, String body, HouseholdAccount previous, Map<String, Double> required,
                                    Wallet wallet, Map<String, CommercialHub> hubs, Map<String, MarketAccount> markets,
                                    double wastewaterFraction) {
        var sale = HouseholdWaterService.settle(state, turn, body, previous == null ? HouseholdWater.empty() : previous.water(),
                required.getOrDefault(HouseholdWaterPolicy.load().potableMaterialId(), 0.0), wallet.waterBought,
                hubs, markets, wastewaterFraction);
        wallet.credits += sale.credits();
        return sale.water();
    }

    private record IndustryHire(long workers, double wages) {}

    private record DurablePurchase(HouseholdDurables goods, double consumerCoverage, double luxuryCoverage, Map<String, Double> foodMet) {}
    private DurablePurchase buyDurables(String body, String profession, long people, HouseholdDurables goods, Wallet wallet,
                                       double reserved, boolean basicsMet, Map<String, Double> physiology,
                                       Map<String, CommercialHub> hubs, Map<String, MarketAccount> markets,
                                       String walletId, MarketPurchaseQueue purchases) {
        var policy = HouseholdDemandPolicy.load(); var requested = policy.purchases(profession, people, goods);
        var food = HouseholdNeedsPolicy.load();
        double fine = food.foodKg(false, profession, people, physiology), exclusive = food.foodKg(true, profession, people, physiology);
        double fineBought = 0, exclusiveBought = 0;
        if (basicsMet) {
            fineBought = buy(walletId, body, food.basicFood().materialId(), fine, wallet, reserved, hubs, markets, purchases);
            buy(walletId, body, SECONDARY_GOOD, requested.consumerKg(), wallet, reserved, hubs, markets, purchases);
            exclusiveBought = buy(walletId, body, food.luxuryFood().materialId(), exclusive, wallet, reserved, hubs, markets, purchases);
            buy(walletId, body, LUXURY_GOOD, requested.luxuryKg(), wallet, reserved, hubs, markets, purchases);
        }
        goods = goods.acquired(wallet.durableGoods);
        var daily = policy.needs(profession, people);
        double fineMet = fine <= 0 ? 1 : Math.clamp(fineBought / fine, 0, 1);
        double exclusiveMet = exclusive <= 0 ? 1 : Math.clamp(exclusiveBought / exclusive, 0, 1);
        return new DurablePurchase(goods, Math.min(fineMet, policy.fulfillment(SECONDARY_GOOD, daily.consumerKg(), goods)),
                Math.min(exclusiveMet, policy.fulfillment(LUXURY_GOOD, daily.luxuryKg(), goods)),
                Map.of(food.basicFood().materialId(), fineMet, food.luxuryFood().materialId(), exclusiveMet));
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

    private IndustryHire payIndustryWorkers(String bodyId, String empireId, String professionId, long available,
                                      double wage, List<IndustrialFacility> facilities,
                                      Map<String, Integer> industryJobs, Map<String, Corporation> corporations,
                                      Map<String, Empire> empires, Map<String, IndustryAccount> industryAccounts,
                                      Map<String, Integer> paidWorkers,
                                      Map<String, Double> wagesByFacility) {
        double paid = 0.0;
        long hiredTotal = 0L;
        for (IndustrialFacility facility : facilities) {
            if (available <= 0) break;
            if (!bodyId.equals(facility.planetId()) || !professionId.equals(facility.workerProfessionId())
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
            long hired = Math.min(available, Math.min(industryJobs.getOrDefault(facility.id(), 0),
                    wage <= 0.0 ? industryJobs.getOrDefault(facility.id(), 0)
                            : (long) Math.floor(Math.max(0.0, funds) / wage)));
            if (hired <= 0) continue;
            double payment = hired * wage;
            if (privateOwner) {
                corporations.put(corporation.id(), new Corporation(corporation.id(), corporation.name(),
                        corporation.empireId(), corporation.headquartersEntityId(), corporation.marketOrientation(),
                        funds - payment, corporation.ownedFacilityIds(), corporation.ownedShipIds(),
                        corporation.claimedVeinIds()));
            } else if (treasuryJob) {
                empires.put(stateOwner.id(), new Empire(stateOwner.id(), stateOwner.name(),
                        stateOwner.raceId(), stateOwner.societyStructure(), funds - payment,
                        stateOwner.corporateTaxRate(), stateOwner.controlledSystemIds(),
                        stateOwner.ministries(), stateOwner.systemGovernorAssignments(),
                        stateOwner.unlockedTechIds(), stateOwner.activeShipDesignIds()));
            } else {
                industryAccounts.put(facility.id(), account.withOperatingCash(funds - payment));
            }
            industryJobs.merge(facility.id(), -(int) hired, Integer::sum);
            paidWorkers.merge(facility.id(), (int) hired, Integer::sum);
            wagesByFacility.merge(facility.id(), payment, Double::sum);
            available -= hired;
            paid += payment;
            hiredTotal += hired;
        }
        return new IndustryHire(hiredTotal, paid);
    }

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

    private Map<String, Long> publicJobs(SystemEconomy economy, long systemPopulation,
                                         double reservedInfrastructure) {
        if (economy == null) return new HashMap<>();
        Map<String, Long> jobs = new HashMap<>();
        var education = EducationStaffing.fundedPositions(economy, systemPopulation);
        jobs.put("teacher", education.teachers());
        jobs.put("scientist", education.scientists());
        jobs.put("police", economy.employedPolice());
        jobs.put("medic", economy.employedMedics());
        jobs.put("engineer", economy.employedEngineers());
        jobs.put("technician", economy.employedTechnicians());
        jobs.put("soldier", economy.employedSoldiers());
        double budget = Math.max(0.0, economy.budgetAtPopulation(systemPopulation));
        capPublicJobs(jobs, List.of("police"), budget * economy.lawAndOrderAllocation());
        capPublicJobs(jobs, List.of("medic"), budget * economy.healthAndWelfareAllocation());
        capPublicJobs(jobs, List.of("engineer", "technician"), Math.max(0, budget * economy.infrastructureAllocation() - reservedInfrastructure));
        capPublicJobs(jobs, List.of("soldier"), budget * economy.planetaryMilitiasAllocation());
        return jobs;
    }

    private void capPublicJobs(Map<String, Long> jobs, List<String> professions, double credits) {
        double requested = professions.stream()
                .mapToDouble(profession -> jobs.getOrDefault(profession, 0L)
                        * Profession.getBaseWageForProfession(profession)).sum();
        double fundedShare = requested <= 0.0 ? 0.0 : Math.clamp(credits / requested, 0.0, 1.0);
        for (String profession : professions) {
            jobs.put(profession, (long) Math.floor(jobs.getOrDefault(profession, 0L) * fundedShare));
        }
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
        private double credits;
        private double spent;

        private Wallet(double credits) {
            this.credits = credits;
        }
    }

    public record TurnResult(List<HouseholdAccount> householdAccounts,
                             List<OrbitalStation> orbitalStations,
                             List<CommercialHub> commercialHubs,
                             List<Corporation> corporations, List<Empire> empires,
                             List<MarketAccount> marketAccounts,
                             Map<String, Double> incomeTaxByBody, Map<String, Double> grossWagesByBody,
                             Map<String, Double> publicWagesByBody, Map<String, Double> welfareByBody,
                             Map<String, Integer> paidWorkersByFacility,
                             Map<String, Double> wagesByFacility,
                             List<IndustryAccount> industryAccounts,
                             Map<String, Double> infrastructureWagesBySystem, BusinessLedger businessLedger) {}
}
