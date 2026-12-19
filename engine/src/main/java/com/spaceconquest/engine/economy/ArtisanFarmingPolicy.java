package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;

/** Data-defined household farming land, seasonal harvest and household-scale food conversion. */
public record ArtisanFarmingPolicy(String farmingApplicationId, String farmerProfessionId,
        String cropMaterialId, List<FoodProcessingRoute> foodProcessingRoutes,
        double landHectaresPerArtisanWorker, double farmerWorkerShare, double maximumMarginalLandShare,
        double annualCropYieldKgPerHectare, int harvestStartDay, int harvestSeasonDays) {

    public record LandAccess(double allowanceHectares, double existingClaimsHectares) {
        public LandAccess {
            if (!Double.isFinite(allowanceHectares) || allowanceHectares < 0
                    || !Double.isFinite(existingClaimsHectares) || existingClaimsHectares < 0)
                throw new IllegalArgumentException("Invalid artisan land access");
        }

        public double unclaimedLandHectares() {
            return Math.max(0, allowanceHectares - existingClaimsHectares);
        }

        public double retainedClaimFraction() {
            return existingClaimsHectares <= 0 ? 1
                    : Math.min(1, allowanceHectares / existingClaimsHectares);
        }
    }

    public record FoodProcessingRoute(String inputMaterialId, String foodMaterialId, String residueMaterialId,
            double foodOutputShare, double residueOutputShare, double inputKgPerWorkerDay,
            double workerShare, int householdReserveDays) {
        public FoodProcessingRoute {
            if (blank(inputMaterialId) || blank(foodMaterialId)
                    || residueOutputShare > 0 && blank(residueMaterialId)
                    || !positive(foodOutputShare) || !fraction(residueOutputShare)
                    || Math.abs(foodOutputShare + residueOutputShare - 1) > 1e-9
                    || !positive(inputKgPerWorkerDay) || !fraction(workerShare)
                    || householdReserveDays < 1 || householdReserveDays > 365)
                throw new IllegalArgumentException("Invalid artisan food-processing route");
        }
    }

    public ArtisanFarmingPolicy {
        if (blank(farmingApplicationId) || blank(farmerProfessionId) || blank(cropMaterialId)
                || foodProcessingRoutes == null || foodProcessingRoutes.isEmpty()
                || foodProcessingRoutes.stream().anyMatch(java.util.Objects::isNull)
                || foodProcessingRoutes.stream().map(FoodProcessingRoute::foodMaterialId).distinct().count()
                != foodProcessingRoutes.size()
                || foodProcessingRoutes.stream().mapToDouble(FoodProcessingRoute::workerShare).sum() > 1
                || !positive(landHectaresPerArtisanWorker) || !fraction(farmerWorkerShare)
                || !positive(maximumMarginalLandShare) || maximumMarginalLandShare > 1
                || !positive(annualCropYieldKgPerHectare) || harvestStartDay < 0 || harvestStartDay >= 365
                || harvestSeasonDays < 1 || harvestSeasonDays > 365)
            throw new IllegalArgumentException("Invalid artisan farming policy");
        foodProcessingRoutes = List.copyOf(foodProcessingRoutes);
    }

    public static ArtisanFarmingPolicy load() {
        return Loaded.VALUE;
    }

    private static final class Loaded {
        private static final ArtisanFarmingPolicy VALUE = read();
    }

    private static ArtisanFarmingPolicy read() {
        try (var input = ArtisanFarmingPolicy.class.getResourceAsStream("/artisan_farming_policy.json")) {
            if (input == null) throw new IOException("Missing artisan farming policy");
            return new ObjectMapper().readValue(input, ArtisanFarmingPolicy.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    public double suitableLandHectares(GameState state, String bodyId) {
        var recipe = IndustryRecipeCatalog.find(farmingApplicationId);
        return recipe == null || recipe.farming() == null ? 0
                : recipe.farming().availableHectares(state, bodyId);
    }

    public double marginalLandHectares(GameState state, String bodyId) {
        var recipe = IndustryRecipeCatalog.find(farmingApplicationId);
        return recipe == null || recipe.farming() == null ? 0
                : recipe.farming().marginalLandHectares(state, bodyId);
    }

    public double industrialLandHectares(GameState state, String bodyId) {
        var artisanLand = IndustryRecipeCatalog.find(farmingApplicationId);
        if (artisanLand == null || artisanLand.farming() == null) return 0;
        double occupied = 0;
        for (var facility : state.industrialFacilities()) {
            if (!bodyId.equals(facility.planetId())) continue;
            var recipe = IndustryRecipeCatalog.find(facility.applicationId());
            if (recipe != null && artisanLand.farming().sharesLandUseWith(recipe.farming()))
                occupied += recipe.farming().reservedHectares(state, facility);
        }
        return occupied;
    }

    public double artisanLandCapacity(GameState state, String bodyId) {
        return landAccess(state, bodyId).unclaimedLandHectares();
    }

    /** Land artisans may occupy after industrial cultivation has claimed its suitable parcels. */
    public double artisanLandAllowanceHectares(GameState state, String bodyId) {
        double suitableLandNotReservedByIndustry = Math.max(0,
                suitableLandHectares(state, bodyId) - industrialLandHectares(state, bodyId));
        double marginalAllowance = marginalLandHectares(state, bodyId) * maximumMarginalLandShare;
        return suitableLandNotReservedByIndustry + marginalAllowance;
    }

    /** Scales old artisan plots down when new industrial land use displaces them. */
    public double retainedLandClaimFraction(GameState state, String bodyId) {
        return landAccess(state, bodyId).retainedClaimFraction();
    }

    public LandAccess landAccess(GameState state, String bodyId) {
        return new LandAccess(artisanLandAllowanceHectares(state, bodyId),
                claimedFarmlandHectares(state, bodyId));
    }

    public double claimedFarmlandHectares(GameState state, String bodyId) {
        return state.householdAccounts().stream().filter(account -> bodyId.equals(account.bodyId()))
                .mapToDouble(account -> account.artisanInventory().farmlandHectares()).sum();
    }

    public double desiredLandHectares(long artisanWorkers) {
        return Math.max(0, artisanWorkers) * landHectaresPerArtisanWorker;
    }

    public long farmersForNextDay(long priorFarmers, long availableWorkers, double welfareSupportFraction,
                                  double usableLandHectares, ArtisanLabourPolicy labourPolicy) {
        return farmersForNextDay(priorFarmers, availableWorkers, welfareSupportFraction,
                usableLandHectares, labourPolicy, "artisan-farming", 0);
    }

    public long farmersForNextDay(long priorFarmers, long availableWorkers, double welfareSupportFraction,
                                  double usableLandHectares, ArtisanLabourPolicy labourPolicy,
                                  String householdKey, long turn) {
        if (usableLandHectares < 0 || !Double.isFinite(usableLandHectares) || labourPolicy == null)
            throw new IllegalArgumentException("Invalid artisan farm capacity");
        long landCapacity = (long) Math.floor((usableLandHectares + 1e-9)
                / landHectaresPerArtisanWorker);
        return labourPolicy.workersForNextDay(priorFarmers, landCapacity, availableWorkers,
                welfareSupportFraction, householdKey + "/farming", turn);
    }

    public long farmersRepresentedByLand(double farmlandHectares) {
        if (!Double.isFinite(farmlandHectares) || farmlandHectares < 0)
            throw new IllegalArgumentException("Invalid artisan farmland");
        return Math.round(farmlandHectares / landHectaresPerArtisanWorker);
    }

    public double harvestKg(long turn, double ownedLandHectares) {
        int dayOfYear = Math.floorMod(turn, 365);
        int harvestDay = Math.floorMod(dayOfYear - harvestStartDay, 365);
        if (harvestDay >= harvestSeasonDays || ownedLandHectares <= 0) return 0;
        return ownedLandHectares * annualCropYieldKgPerHectare / harvestSeasonDays;
    }

    public FoodProcessing processFood(long availableWorkers, Map<String, Double> dailyFoodNeedsKg,
            Map<String, Double> inputStockKg, Map<String, Double> pantryStockKg) {
        if (availableWorkers < 0) throw new IllegalArgumentException("Invalid artisan worker count");
        var shares = new java.util.HashMap<String, Double>();
        for (FoodProcessingRoute route : foodProcessingRoutes)
            shares.put(route.foodMaterialId(), route.workerShare());
        var workersByFood = new ArtisanWorkdayAllocation(shares).workersByActivity(availableWorkers);
        return processFood(workersByFood, dailyFoodNeedsKg, inputStockKg, pantryStockKg);
    }

    /** Processes food using full-day worker cohorts already assigned to each route. */
    public FoodProcessing processFood(Map<String, Long> workersByFood,
            Map<String, Double> dailyFoodNeedsKg, Map<String, Double> inputStockKg,
            Map<String, Double> pantryStockKg) {
        if (workersByFood == null || workersByFood.values().stream().anyMatch(workers -> workers == null || workers < 0)
                || invalidAmounts(dailyFoodNeedsKg) || invalidAmounts(inputStockKg)
                || invalidAmounts(pantryStockKg))
            throw new IllegalArgumentException("Invalid artisan food processing inputs");
        double laborDaysUsed = 0;
        var used = new java.util.HashMap<String, Double>();
        var remainingInputs = new java.util.HashMap<>(inputStockKg);
        var food = new java.util.HashMap<String, Double>();
        var residue = new java.util.HashMap<String, Double>();
        var workers = new java.util.HashMap<String, Long>();
        for (FoodProcessingRoute route : foodProcessingRoutes) {
            double dailyNeed = dailyFoodNeedsKg.getOrDefault(route.foodMaterialId(), 0.0);
            double reserveGap = Math.max(0, dailyNeed * (route.householdReserveDays() + 1.0)
                    - pantryStockKg.getOrDefault(route.foodMaterialId(), 0.0));
            long workerBudget = workersByFood.getOrDefault(route.foodMaterialId(), 0L);
            double inputCapacity = workerBudget * route.inputKgPerWorkerDay();
            double maxInputForReserve = reserveGap / route.foodOutputShare();
            double inputKg = Math.min(remainingInputs.getOrDefault(route.inputMaterialId(), 0.0),
                    Math.min(inputCapacity, maxInputForReserve));
            if (inputKg <= 0 || workerBudget <= 0) continue;
            laborDaysUsed += inputKg / route.inputKgPerWorkerDay();
            long routeWorkers = Math.min(workerBudget,
                    (long) Math.ceil(inputKg / route.inputKgPerWorkerDay()));
            workers.merge(route.foodMaterialId(), routeWorkers, Long::sum);
            used.merge(route.inputMaterialId(), inputKg, Double::sum);
            remainingInputs.computeIfPresent(route.inputMaterialId(),
                    (material, available) -> Math.max(0, available - inputKg));
            food.merge(route.foodMaterialId(), inputKg * route.foodOutputShare(), Double::sum);
            if (route.residueOutputShare() > 0)
                residue.merge(route.residueMaterialId(), inputKg * route.residueOutputShare(), Double::sum);
        }
        return new FoodProcessing(Map.copyOf(used), Map.copyOf(food), Map.copyOf(residue),
                Map.copyOf(workers), laborDaysUsed);
    }

    /** Caps route assignments by stocked inputs, pantry demand and protected craft reserves. */
    public Map<String, Long> viableProcessingWorkers(long availableWorkers,
            Map<String, Double> dailyFoodNeedsKg, Map<String, Double> inputStockKg,
            Map<String, Double> pantryStockKg, ArtisanConsumerGoodsPolicy craftPolicy,
            long artisanCohortWorkers) {
        if (availableWorkers < 0 || artisanCohortWorkers < 0 || craftPolicy == null
                || invalidAmounts(dailyFoodNeedsKg) || invalidAmounts(inputStockKg)
                || invalidAmounts(pantryStockKg))
            throw new IllegalArgumentException("Invalid artisan processing capacity inputs");
        var remainingInputs = new java.util.HashMap<>(availableForFoodProcessing(
                inputStockKg, craftPolicy, artisanCohortWorkers));
        var capacities = new java.util.HashMap<String, Long>();
        for (FoodProcessingRoute route : foodProcessingRoutes) {
            String input = route.inputMaterialId();
            double need = dailyFoodNeedsKg.getOrDefault(route.foodMaterialId(), 0.0);
            double reserveGap = Math.max(0, need * (route.householdReserveDays() + 1.0)
                    - pantryStockKg.getOrDefault(route.foodMaterialId(), 0.0));
            double workableInput = Math.min(remainingInputs.getOrDefault(input, 0.0),
                    reserveGap / route.foodOutputShare());
            long capacity = workableInput <= 0 ? 0 : Math.min(availableWorkers,
                    (long) Math.ceil(workableInput / route.inputKgPerWorkerDay()));
            capacities.put(route.foodMaterialId(), capacity);
            remainingInputs.computeIfPresent(input,
                    (material, available) -> Math.max(0, available - workableInput));
        }
        return Map.copyOf(capacities);
    }

    /** Leaves cohort-wide craft reserves untouched before processing household food. */
    public Map<String, Double> availableForFoodProcessing(Map<String, Double> inputStockKg,
            ArtisanConsumerGoodsPolicy craftPolicy, long artisanCohortWorkers) {
        if (invalidAmounts(inputStockKg) || craftPolicy == null || artisanCohortWorkers < 0)
            throw new IllegalArgumentException("Invalid artisan processing reserve inputs");
        var available = new java.util.HashMap<>(inputStockKg);
        var reservedMaterials = new java.util.HashSet<String>();
        for (FoodProcessingRoute route : foodProcessingRoutes) {
            String input = route.inputMaterialId();
            if (reservedMaterials.add(input)) available.computeIfPresent(input,
                    (material, stock) -> Math.max(0, stock
                            - craftPolicy.householdInputReserveKg(material, artisanCohortWorkers)));
        }
        return Map.copyOf(available);
    }

    public List<String> residueMaterialIds() {
        return foodProcessingRoutes.stream().filter(route -> route.residueOutputShare() > 0)
                .map(FoodProcessingRoute::residueMaterialId).distinct().toList();
    }

    private static boolean invalidAmounts(Map<String, Double> values) {
        return values == null || values.values().stream()
                .anyMatch(value -> value == null || !Double.isFinite(value) || value < 0);
    }

    public record FoodProcessing(Map<String, Double> consumedInputsKg, Map<String, Double> foodOutputKg,
            Map<String, Double> residueOutputKg, Map<String, Long> workersByFood, double workerDays) {
        public FoodProcessing {
            consumedInputsKg = Map.copyOf(consumedInputsKg);
            foodOutputKg = Map.copyOf(foodOutputKg);
            residueOutputKg = Map.copyOf(residueOutputKg);
            workersByFood = Map.copyOf(workersByFood);
        }
    }

    private static boolean blank(String value) { return value == null || value.isBlank(); }
    private static boolean positive(double value) { return Double.isFinite(value) && value > 0; }
    private static boolean fraction(double value) { return Double.isFinite(value) && value >= 0 && value <= 1; }
}
