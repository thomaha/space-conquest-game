package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.PopulationProcessor;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.demographics.ColonyFocus;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.HouseholdDemandPolicy;
import com.spaceconquest.engine.economy.HouseholdEmployment;
import com.spaceconquest.engine.economy.HouseholdWellbeing;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.GeologicalDeposit;
import com.spaceconquest.engine.industry.ProcessInput;
import com.spaceconquest.engine.industry.PowerBillingProcessor;
import com.spaceconquest.engine.industry.PowerProcessor;
import com.spaceconquest.engine.market.MarketProcessor;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Creates opening assets for generated campaigns without simulating a trading day. */
public class StartingEconomySeeder {
    private final Map<String, Race> races = new HashMap<>();
    private final PopulationProcessor populationProcessor = new PopulationProcessor();

    public StartingEconomySeeder(List<Race> races) {
        for (Race race : races) this.races.put(race.id(), race);
    }

    public record HomeAssets(List<Corporation> corporations, List<IndustrialFacility> facilities) {}

    public HomeAssets createHomeAssets(Empire empire, Planet home, GameStartScenario scenario) {
        var geology = StartingGeologySetup.load();
        var deposits = new ArrayList<GeologicalDeposit>();
        var ironDeposit = geology.ironDeposit(home, empire);
        if (ironDeposit != null) deposits.add(ironDeposit);
        deposits.addAll(geology.homeDeposits(home, empire));
        var ice = geology.iceDeposit(home, empire);
        if (ice != null) deposits.add(ice);
        return createHomeAssets(empire, home, scenario, deposits);
    }

    public HomeAssets createHomeAssets(Empire empire, Planet home, GameStartScenario scenario,
                                      List<GeologicalDeposit> localDeposits) {
        var setup = StartingEconomySetup.load();
        long population = home.populations().stream().mapToLong(Population::totalCount).sum();
        int tier = setup.tier(scenario);
        List<StartingEconomySetup.Facility> lineup = selectViableSuppliers(setup, scenario, home, localDeposits);
        Map<String, Integer> jobs = planJobs(empire, home, scenario, tier, lineup);
        String prefix = setup.facilityIdPrefix() + empire.id() + "_" + home.id() + "_";
        String corporatePrefix = setup.corporationIdPrefix() + empire.id() + "_";

        List<IndustrialFacility> plannedFacilities = new ArrayList<>(lineup.stream()
                .map(spec -> facility(prefix + spec.id(), home, spec.application(), ownerFor(
                        openingOwnerRole(spec, empire), empire.id(), corporatePrefix, setup),
                        openingOwnership(spec, empire), tier,
                        spec.workerCount(jobs), spec.profession()))
                .toList());
        List<IndustrialFacility> facilities = commissionOpeningIndustry(
                StartingApplicationKnowledge.supportedAssets(empire, plannedFacilities), empire, home, tier, prefix);

        if (isHive(empire, setup)) {
            List<IndustrialFacility> gridFacilities = facilities.stream()
                    .filter(facility -> !setup.hiveExcludedApplications().contains(facility.applicationId()))
                    .map(facility -> new IndustrialFacility(facility.id(), facility.planetId(),
                            facility.applicationId(), empire.id(), IndustrialFacility.HIVE_GRID,
                            facility.tier(), facility.allocatedWorkers(), facility.workerProfessionId(),
                            false, 0.0, facility.productionEquipment()))
                    .toList();
            return new HomeAssets(List.of(), gridFacilities);
        }

        double capital = Math.max(setup.minimumCorporateCapital(), population * setup.corporateCreditsPerPerson());
        List<Corporation> corporations = setup.corporationGroups().stream()
                .map(group -> corporation(corporationId(group.role(), corporatePrefix), empire, home,
                        group.orientation(), capital, facilities.stream()
                                .filter(f -> f.ownerEntityId().equals(corporationId(group.role(), corporatePrefix)))
                                .map(IndustrialFacility::id).toList(), List.of()))
                .toList();
        return new HomeAssets(retainFacilities(corporations, facilities), facilities);
    }

    private List<Corporation> retainFacilities(List<Corporation> corporations, List<IndustrialFacility> facilities) {
        var retained = facilities.stream().map(IndustrialFacility::id).collect(java.util.stream.Collectors.toSet());
        return corporations.stream().map(c -> new Corporation(c.id(), c.name(), c.empireId(),
                c.headquartersEntityId(), c.marketOrientation(), c.liquidCapitalReserves(),
                c.ownedFacilityIds().stream().filter(retained::contains).toList(), c.ownedShipIds(), c.claimedVeinIds(), c.controlledSystemIds())).toList();
    }

    private String corporationId(String role, String corporatePrefix) { return corporatePrefix + role; }

    private String ownerFor(String role, String empireId, String corporatePrefix, StartingEconomySetup setup) {
        if (setup.publicOwnerRole().equals(role)) return empireId;
        if (setup.corporationGroups().stream().noneMatch(group -> group.role().equals(role)))
            throw new IllegalArgumentException("Unknown starting facility owner role: " + role);
        return corporationId(role, corporatePrefix);
    }

    private String openingOwnerRole(StartingEconomySetup.Facility facility, Empire empire) {
        if (isHive(empire, StartingEconomySetup.load())) return StartingEconomySetup.load().publicOwnerRole();
        if (openingOwnership(facility, empire).equals(IndustrialFacility.PUBLIC_STATE))
            return StartingEconomySetup.load().publicOwnerRole();
        String publicRole = StartingEconomySetup.load().publicOwnerRole();
        return facility.ownerRole().equals(publicRole)
                ? SocietalEconomicOwnershipPolicy.load().forSociety(empire.societyStructure())
                .privateIndustryCorporationRole() : facility.ownerRole();
    }

    private String openingOwnership(StartingEconomySetup.Facility facility, Empire empire) {
        if (isHive(empire, StartingEconomySetup.load())) return IndustrialFacility.HIVE_GRID;
        return SocietalEconomicOwnershipPolicy.load().isPublicIndustry(empire.societyStructure(), facility.application())
                ? IndustrialFacility.PUBLIC_STATE : IndustrialFacility.PRIVATE_CORPORATE;
    }

    private boolean isHive(Empire empire, StartingEconomySetup setup) {
        return empire.societyStructure() != null
                && empire.societyStructure().toLowerCase().contains(setup.hiveSocietyMarker());
    }

    private List<IndustrialFacility> commissionOpeningIndustry(List<IndustrialFacility> planned, Empire empire, Planet home, int tier, String prefix) {
        var facilities = openingProcessLines(planned);
        double demandKw = facilities.stream().mapToDouble(facility -> {
            var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(facility.applicationId());
            double research = recipe != null && com.spaceconquest.engine.industry.ProductionWork.definition(facility.applicationId()) != null
                    ? recipe.technologyMultiplier(empire) : 1;
            return PowerProcessor.requestedIndustryKw(facility, facility.allocatedWorkers()) * research;
        }).sum()
                + PowerBillingProcessor.householdDemandKwh(empire, home.populations().stream().mapToLong(Population::totalCount).sum()) / 24.0;
        double openingGenerationKw = facilities.stream().mapToDouble(f -> {
            var plant = com.spaceconquest.engine.industry.PowerPlantCatalog.forFacility(f);
            return plant == null ? 0 : plant.kwPerTier() * com.spaceconquest.engine.industry.GenerationCapacity.scale(f, plant, f.allocatedWorkers());
        }).sum();
        var setup = StartingEconomySetup.load();
        var supplementalPlant = com.spaceconquest.engine.industry.PowerPlantCatalog.find(setup.supplementalPowerApplication());
        double supplementalKw = supplementalPlant.kwPerTier() * com.spaceconquest.engine.industry.FactorySizing.multiplier(tier);
        int extraFissionPlants = (int) Math.ceil(Math.max(0.0,
                demandKw * setup.powerReserveFactor() - openingGenerationKw) / supplementalKw);
        if (extraFissionPlants > 0) {
            facilities.add(ScenarioFactoryAssets.commission(com.spaceconquest.engine.industry.GenerationCapacity.pool(facility(
                    prefix + setup.supplementalPowerFacilityIdSuffix(), home, setup.supplementalPowerApplication(),
                    empire.id(), IndustrialFacility.PUBLIC_STATE, tier, supplementalPlant.requiredWorkers(),
                    supplementalPlant.workerProfessionId()), extraFissionPlants)));
        }

        return facilities;
    }

    private Map<String, Integer> planJobs(Empire empire, Planet home, GameStartScenario scenario, int tier,
                                          List<StartingEconomySetup.Facility> lineup) {
        var needs = HouseholdDemandPolicy.load().replacementResidents(home.id(), home.populations());
        var setup = StartingEconomySetup.load();
        var opening = OpeningIndustryDefinition.load().stream()
                .filter(d -> d.scenario() == scenario && d.empireId().equals(empire.id())).findFirst().orElse(null);
        if (opening != null) needs = opening.householdTarget(needs);
        Map<String, Double> basic = new HashMap<>();
        for (Population group : home.populations()) {
            Race race = races.get(group.raceId());
            if (race == null) continue;
            populationProcessor.calculateDailyMarketRequirements(group.totalCount(), race, home.atmosphere())
                    .forEach((resource, kg) -> basic.merge(resource, kg, Double::sum));
        }
        var assembly = StartingWorkforcePlanner.householdProduction(setup, needs);
        return StartingWorkforcePlanner.plan(setup, scenario, tier, basic, assembly,
                lineup);
    }

    private boolean processInputsAvailable(String application, Planet home, List<GeologicalDeposit> deposits) {
        var definition = DevelopmentKnowledge.definition(application);
        if (definition == null || definition.generation(1) == null || definition.generation(1).recipe() == null) return true;
        var generation = definition.generation(1);
        if (!ProcessInput.environmentAvailable(home.hasLiquidWater(), home.atmosphere(),
                generation.recipe().inputSources())) return false;
        for (var input : generation.recipe().inputSources()) {
            boolean available = switch (input.source()) {
                case MARKET -> true;
                case DEPOSIT -> deposits.stream().anyMatch(deposit -> deposit.planetId().equals(home.id())
                        && deposit.materialId().equals(input.materialId()) && deposit.remainingVolumeKg() > 0);
                case WILD_RESOURCE_STOCK -> false;
                case SURFACE_LIQUID_WATER, AMBIENT_ATMOSPHERE -> true;
                case NO_SURFACE_LIQUID_WATER -> !home.hasLiquidWater();
            };
            if (!available) return false;
        }
        return true;
    }

    private List<StartingEconomySetup.Facility> selectViableSuppliers(StartingEconomySetup setup,
                                                                       GameStartScenario scenario,
                                                                       Planet home,
                                                                       List<GeologicalDeposit> deposits) {
        var eligible = setup.facilitiesFor(scenario).stream()
                .filter(spec -> processInputsAvailable(spec.application(), home, deposits)).toList();
        var selected = new ArrayList<StartingEconomySetup.Facility>();
        eligible.stream().filter(spec -> spec.job() == null).forEach(selected::add);
        var candidates = new java.util.LinkedHashMap<String, List<StartingEconomySetup.Facility>>();
        for (var facility : eligible) {
            if (facility.job() == null) continue;
            String output = setup.workforceOutputMaterials().get(facility.job());
            if (output == null) throw new IllegalArgumentException("No configured workforce output for " + facility.job());
            candidates.computeIfAbsent(output, ignored -> new ArrayList<>()).add(facility);
        }
        candidates.forEach((material, options) -> selected.add(selectSupplier(scenario, material, options, setup)));
        return List.copyOf(selected);
    }

    private StartingEconomySetup.Facility selectSupplier(GameStartScenario scenario, String material,
                                                          List<StartingEconomySetup.Facility> candidates,
                                                          StartingEconomySetup setup) {
        if (candidates.size() == 1) return candidates.getFirst();
        var priority = setup.supplierPriority(scenario, material);
        if (priority == null || priority.isEmpty())
            throw new IllegalArgumentException("No supplier priority configured for " + material);
        for (String job : priority) {
            var matching = candidates.stream().filter(candidate -> candidate.job().equals(job)).toList();
            if (matching.size() > 1) throw new IllegalArgumentException("Supplier priority selects multiple facilities for " + material + ": " + job);
            if (!matching.isEmpty()) return matching.getFirst();
        }
        throw new IllegalArgumentException("Supplier priority excludes viable candidates for " + material);
    }

    private IndustrialFacility facility(String id, Planet home, String application, String owner,
                                        String ownership, int tier, int workers, String profession) {
        var equipment = com.spaceconquest.engine.industry.ProductionWork.initialEquipment(application);
        return new IndustrialFacility(id, home.id(), application, owner, ownership, tier,
                workers, equipment == null ? profession : equipment.operatorProfession(), false, 0.0);
    }

    /** Opening workforce plans commission real parallel lines rather than overstaffing one machine. */
    private ArrayList<IndustrialFacility> openingProcessLines(List<IndustrialFacility> planned) {
        var result = new ArrayList<IndustrialFacility>();
        for (var facility : planned) {
            var equipment = facility.productionEquipment();
            if (equipment == null || equipment.referenceOperators() <= 0 || facility.allocatedWorkers() <= equipment.referenceOperators()) {
                result.add(ScenarioFactoryAssets.commission(facility)); continue;
            }
            int equivalentLines = Math.max(equipment.parallelLines(), Math.ceilDiv(facility.allocatedWorkers(), equipment.referenceOperators()));
            int lines = Math.min(equivalentLines, com.spaceconquest.engine.industry.ProductionEquipment.MAX_PRODUCTION_LINES);
            int lineSize = Math.max(1, (int) Math.ceil(equivalentLines / (double) lines));
            var installed = new com.spaceconquest.engine.industry.ProductionEquipment(equipment.id(), equipment.processType(),
                    equipment.workUnitsPerDay(), equipment.referenceOperators(), equipment.operatorProfession(),
                    equipment.autonomousFraction(), equipment.operatorSkill(), lines, null, lineSize,
                    equipment.referenceWorkersByProfession());
            result.add(ScenarioFactoryAssets.commission(new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(), facility.ownerEntityId(),
                    facility.ownershipType(), facility.tier(), facility.allocatedWorkers(), installed.operatorProfession(), false, 0, installed)));
        }
        return result;
    }

    private Corporation corporation(String id, Empire empire, Planet home, String orientation,
                                    double capital, List<String> facilities, List<String> ships) {
        return new Corporation(id, empire.name() + " " + orientation.toLowerCase(), empire.id(),
                home.id(), orientation, capital, facilities, ships, List.of());
    }

    public CommercialHub createOpeningHub(String id, String bodyId, String atmosphere, List<Population> populations,
                                          double logisticsRange) {
        return createOpeningHub(id, bodyId, atmosphere, populations, logisticsRange,
                GameStartScenario.PRE_SPACE_FLIGHT.startingTechnologies());
    }

    public CommercialHub createOpeningHub(String id, String bodyId, String atmosphere, List<Population> populations,
                                          double logisticsRange, List<String> knowledge) {
        return createOpeningHub(id, bodyId, atmosphere, populations, logisticsRange, knowledge, false);
    }

    public CommercialHub createOpeningHub(String id, String bodyId, String atmosphere, List<Population> populations,
                                          double logisticsRange, List<String> knowledge, boolean hive) {
        Map<String, Double> dailyNeeds = new HashMap<>();
        long population = 0;
        for (Population group : populations) {
            population += group.totalCount();
            Race race = races.get(group.raceId());
            Map<String, Double> needs = race == null
                    ? Map.of(StartingEconomySetup.load().fallbackFoodMaterial(),
                    group.totalCount() * StartingEconomySetup.load().fallbackFoodKgPerPerson())
                    : populationProcessor.calculateDailyMarketRequirements(group.totalCount(), race, atmosphere);
            needs.forEach((resource, quantity) -> dailyNeeds.merge(resource, quantity, Double::sum));
        }
        var openingHouseholds = new ArrayList<HouseholdAccount>();
        addBodyHouseholds(openingHouseholds, bodyId, "", StartingEconomySetup.load().openingHouseholdOwnerId(),
                atmosphere, populations, knowledge, hive);
        var goods = HouseholdDemandPolicy.load().residents(bodyId, "", populations, openingHouseholds);
        goods.materialsKg().forEach((material, kg) -> dailyNeeds.merge(material, kg, Double::sum));
        com.spaceconquest.engine.economy.HouseholdNeedsPolicy.load().residentFood(bodyId, populations, openingHouseholds, races)
                .forEach((material, kg) -> dailyNeeds.merge(material, kg, Double::sum));
        var setup = StartingEconomySetup.load();
        var assemblyInputs = householdInputs(goods);
        setup.householdIntermediateMaterials().forEach(material ->
                dailyNeeds.put(material, assemblyInputs.getOrDefault(material, 0.0)));
        double industrialStock = Math.max(setup.industrialStockMinimumKg(), population);
        StartingMaterialEndowment.available(knowledge).forEach((material, multiplier) ->
                dailyNeeds.putIfAbsent(material, industrialStock * multiplier / setup.initialMarketDays()));
        Map<String, MarketOrder> orders = new HashMap<>();
        double storedWeight = 0.0;
        for (Map.Entry<String, Double> need : dailyNeeds.entrySet()) {
            int defaultDays = setup.householdIntermediateMaterials().contains(need.getKey()) ? setup.intermediateReserveDays()
                    : setup.liveChainMaterials().contains(need.getKey()) ? setup.liveChainReserveDays() : setup.initialMarketDays();
            int days = setup.materialReserveDays().getOrDefault(need.getKey(), defaultDays);
            double stock = need.getValue() * days;
            double price = MarketProcessor.basePricePerKg(need.getKey());
            orders.put(need.getKey(), new MarketOrder(need.getKey(), stock, need.getValue(), price, 0.0));
            storedWeight += stock;
        }
        return new CommercialHub(id, bodyId, setup.hubTransactionTariff(),
                Math.max(setup.hubMinimumStorageKg(), storedWeight * setup.hubStorageCapacityMultiplier()),
                storedWeight, logisticsRange, Map.copyOf(orders));
    }

    public List<HouseholdAccount> createOpeningHouseholds(List<SolarSystem> systems, List<Empire> empires) {
        List<HouseholdAccount> accounts = new ArrayList<>();
        for (SolarSystem system : systems) {
            Empire owner = empires.stream().filter(empire -> empire.controlledSystemIds().contains(system.id()))
                    .findFirst().orElse(null);
            if (owner == null || isHive(owner, StartingEconomySetup.load())) continue;
            for (Planet planet : system.planets()) {
                addBodyHouseholds(accounts, planet.id(), system.id(), owner.id(), planet.atmosphere(), planet.populations(),
                        owner.unlockedTechIds(), isHive(owner, StartingEconomySetup.load()));
                for (Moon moon : planet.moons()) {
                    addBodyHouseholds(accounts, moon.id(), system.id(), owner.id(), moon.atmosphere(), moon.populations(),
                            owner.unlockedTechIds(), isHive(owner, StartingEconomySetup.load()));
                }
            }
        }
        return List.copyOf(accounts);
    }

    /** Existing opening assembly choices read actual application bills instead of copied coefficients. */
    private Map<String, Double> householdInputs(HouseholdDemandPolicy.Needs needs) {
        return StartingWorkforcePlanner.householdProduction(StartingEconomySetup.load(), needs).inputs();
    }

    private void addBodyHouseholds(List<HouseholdAccount> accounts, String bodyId, String systemId,
                                   String empireId, String atmosphere, List<Population> populations,
                                   List<String> knowledge, boolean hive) {
        for (Population population : populations) {
            Map<String, Long> byProfession = new TreeMap<>();
            population.toDemographics(bodyId, systemId, ColonyFocus.BALANCED).cohorts().forEach(cohort ->
                    byProfession.merge(cohort.professionId(), cohort.headcount(), Long::sum));
            byProfession.forEach((profession, count) -> accounts.add(new HouseholdAccount(
                    bodyId, systemId, empireId, population.raceId(), profession, count,
                    openingHouseholdLiquidity(profession, races.get(population.raceId()), atmosphere, count,
                            knowledge, hive),
                    0.0, 0.0, 0.0, 0.0,
                    Map.of(), StartingHouseholdEndowment.load().ownershipFractions()
                            .get(StartingEconomySetup.load().householdConsumerGoodsMaterial()),
                    HouseholdDemandPolicy.load().needs(profession, count).luxuryKg() == 0 ? 1.0
                            : StartingHouseholdEndowment.load().ownershipFractions()
                            .get(StartingEconomySetup.load().householdLuxuryGoodsMaterial()),
                    0.0, 0.0, HouseholdWellbeing.healthy(),
                    HouseholdEmployment.none(), StartingHouseholdEndowment.load().possessions(profession, count))));
        }
    }

    private double openingHouseholdLiquidity(String profession, Race race, String atmosphere, long headcount,
                                             List<String> knowledge, boolean hive) {
        var setup = StartingEconomySetup.load();
        double minimum = headcount * setup.householdCreditsPerPerson();
        if (race == null || headcount <= 0) return minimum;
        double dailyBasketCost = populationProcessor.calculateDailyMarketRequirements(headcount, race, atmosphere)
                .entrySet().stream().mapToDouble(entry -> entry.getValue()
                        * MarketProcessor.basePricePerKg(entry.getKey())).sum();
        var needs = com.spaceconquest.engine.economy.HouseholdNeedsPolicy.load();
        var nutrients = populationProcessor.calculateDailyNutrientRequirements(headcount, race);
        for (boolean luxury : List.of(false, true)) {
            var food = luxury ? needs.luxuryFood() : needs.basicFood();
            double kilograms = needs.foodKg(luxury, profession, headcount, nutrients);
            dailyBasketCost += kilograms * MarketProcessor.basePricePerKg(food.materialId());
        }
        var durablePolicy = HouseholdDemandPolicy.load();
        var startingGoods = StartingHouseholdEndowment.load().possessions(profession, headcount)
                .retire(1, profession);
        var durablePurchases = durablePolicy.purchases(profession, headcount, startingGoods);
        dailyBasketCost += durablePurchases.consumerKg() * MarketProcessor.basePricePerKg("consumer_goods")
                + durablePurchases.luxuryKg() * MarketProcessor.basePricePerKg("luxury_goods");
        var serviceCategories = com.spaceconquest.engine.economy.ServiceCategoryPolicy.load();
        var servicePolicy = com.spaceconquest.engine.economy.ServiceSectorPolicy.load();
        double residentServiceCost = serviceCategories.residentRequirementCredits(headcount,
                HouseholdDemandPolicy.load().stratum(profession));
        double householdServiceShare = race == null ? servicePolicy.householdServiceRequirementShare()
                : SocietalEconomicOwnershipPolicy.load().householdServiceRequirementShare(race.societyStructure());
        dailyBasketCost += residentServiceCost * householdServiceShare;
        double householdKwh = com.spaceconquest.engine.industry.PowerBillingProcessor
                .householdDemandKwh(knowledge, hive, headcount);
        dailyBasketCost += householdKwh * com.spaceconquest.engine.industry.ElectricityPricingPolicy.current()
                .openingReserveEstimateCreditsPerKwh();
        return Math.max(minimum, dailyBasketCost * setup.householdLiquidityReserveDays());
    }
}
