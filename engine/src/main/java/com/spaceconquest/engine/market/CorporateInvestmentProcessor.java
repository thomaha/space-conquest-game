package com.spaceconquest.engine.market;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.FacilityExpansionProject;
import com.spaceconquest.engine.industry.ConstructionMaterialCatalog;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.FacilityManufacturingCapacity;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.ship.*;
import com.spaceconquest.engine.technology.ApplicationProduction;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.nio.charset.StandardCharsets;

/** Converts funded corporate investments into physical game-state assets. */
public class CorporateInvestmentProcessor {
    public static final double INFRASTRUCTURE_COST = 8000.0;
    public static final double SHIP_PROCUREMENT_COST = 12000.0;
    private static final Map<String, Map<String, List<IndustryRecipeCatalog.Recipe>>> INVESTMENT_RECIPES_BY_OUTPUT_AND_ORIENTATION =
            indexInvestmentRecipes();

    private record InvestmentCandidate(MarketOrder order, String applicationId, double score) {}

    private static Map<String, Map<String, List<IndustryRecipeCatalog.Recipe>>> indexInvestmentRecipes() {
        Map<String, Map<String, List<IndustryRecipeCatalog.Recipe>>> recipes = new HashMap<>();
        for (IndustryRecipeCatalog.Recipe recipe : IndustryRecipeCatalog.all()) {
            if (!infrastructureInvestmentCandidate(recipe)) continue;
            var orientations = new java.util.HashSet<String>();
            recipe.infrastructure().marketOrientations().forEach(orientation -> {
                if (orientation != null) orientations.add(orientation.toUpperCase(Locale.ROOT));
            });
            for (String output : recipe.outputsKg().keySet())
                for (String orientation : orientations)
                    recipes.computeIfAbsent(output, ignored -> new HashMap<>())
                            .computeIfAbsent(orientation, ignored -> new ArrayList<>()).add(recipe);
        }
        recipes.replaceAll((output, byOrientation) -> {
            byOrientation.replaceAll((orientation, values) -> List.copyOf(values));
            return Map.copyOf(byOrientation);
        });
        return Map.copyOf(recipes);
    }

    static boolean infrastructureInvestmentCandidate(IndustryRecipeCatalog.Recipe recipe) {
        return recipe != null && recipe.infrastructure() != null && !populationInitiated(recipe.applicationId());
    }

    private List<IndustryRecipeCatalog.Recipe> candidatesFor(Corporation corporation, String resourceId) {
        String orientation = corporation.marketOrientation();
        if (orientation == null) return List.of();
        return INVESTMENT_RECIPES_BY_OUTPUT_AND_ORIENTATION.getOrDefault(resourceId, Map.of())
                .getOrDefault(orientation.toUpperCase(Locale.ROOT), List.of());
    }

    public GameState processCorporateInvestments(GameState state, Map<String, Double> trustPenalties) {
        return processCorporateInvestments(state, trustPenalties,
                com.spaceconquest.engine.industry.GridSupplyPricing.forecast(state));
    }

    public GameState processCorporateInvestments(GameState state, Map<String, Double> trustPenalties,
                                                  com.spaceconquest.engine.industry.GridSupplyPricing.Forecast powerForecast) {
        GameState current = state;
        var hubsByOwner = controlledHubsByOwner(state);
        for (Corporation corporation : state.corporations()) {
            if (!corporation.isIndependentNation() && trustPenalties != null
                    && trustPenalties.getOrDefault(corporation.empireId(), 0.0) < -20.0) continue;
            if ("TRANSPORT".equalsIgnoreCase(corporation.marketOrientation())) continue;
            InvestmentCandidate candidate = null;
            CommercialHub target = null;
            for (CommercialHub hub : hubsByOwner.getOrDefault(investmentOwnerId(corporation), List.of())) {
                InvestmentCandidate hubCandidate = bestInvestmentCandidate(current, corporation, hub, true, powerForecast);
                if (hubCandidate == null) continue;
                if (candidate == null || hubCandidate.score() > candidate.score()) {
                    candidate = hubCandidate;
                    target = hub;
                }
            }
            if (target == null || candidate == null) continue;
            MarketOrder order = candidate.order();
            if (CorporateInvestmentPolicy.current().qualifiesForInfrastructure(order.shortcomingScore())
                    && opportunityScore(current, corporation, target, order, powerForecast,
                    candidate.applicationId()) > 0.0) {
                String application = candidate.applicationId();
                current = invest(current, corporation.id(), target.entityId(), "INFRASTRUCTURE",
                        infrastructureCost(application), powerForecast);
            }
        }
        return current;
    }

    private Map<String, List<CommercialHub>> controlledHubsByOwner(GameState state) {
        Map<String, String> systemsByBody = systemsByBody(state);
        Map<String, List<CommercialHub>> indexed = new HashMap<>();
        for (CommercialHub hub : state.commercialHubs()) {
            String systemId = systemsByBody.get(hub.entityId());
            if (systemId == null) continue;
            var sovereign = com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy
                    .sovereignForSystem(state, systemId);
            if (sovereign != null) indexed.computeIfAbsent(sovereign.id(), ignored -> new ArrayList<>()).add(hub);
        }
        indexed.replaceAll((ownerId, hubs) -> List.copyOf(hubs));
        return Map.copyOf(indexed);
    }

    private String investmentOwnerId(Corporation corporation) {
        return corporation.isIndependentNation() ? corporation.id() : corporation.empireId();
    }

    private Map<String, String> systemsByBody(GameState state) {
        Map<String, String> indexed = new HashMap<>();
        for (var station : state.orbitalStations()) indexed.putIfAbsent(station.id(), station.systemId());
        for (var system : state.solarSystems()) {
            for (var belt : system.asteroidBelts()) indexed.putIfAbsent(belt.id(), system.id());
            for (var planet : system.planets()) {
                indexed.putIfAbsent(planet.id(), system.id());
                for (var moon : planet.moons()) indexed.putIfAbsent(moon.id(), system.id());
            }
        }
        return indexed;
    }

    public boolean canInvest(GameState state, String corporationId, String bodyId, String type, double credits) {
        return canInvest(state, corporationId, bodyId, type, credits, null);
    }

    private boolean canInvest(GameState state, String corporationId, String bodyId, String type, double credits,
                              com.spaceconquest.engine.industry.GridSupplyPricing.Forecast powerForecast) {
        if (state == null || corporationId == null || bodyId == null || type == null || !Double.isFinite(credits)) return false;
        Corporation corporation = state.corporations().stream()
                .filter(item -> corporationId.equals(item.id())).findFirst().orElse(null);
        if (corporation == null || !controlsBody(state, corporation, bodyId)) return false;
        CommercialHub hub = state.commercialHubs().stream()
                .filter(item -> bodyId.equals(item.entityId())).findFirst().orElse(null);
        if (hub == null) return false;
        if ("INFRASTRUCTURE".equalsIgnoreCase(type)) {
            var forecast = powerForecast == null
                    ? com.spaceconquest.engine.industry.GridSupplyPricing.forecast(state) : powerForecast;
            MarketOrder order = bestInvestmentOrder(state, corporation, hub, false, forecast);
            String application = order == null ? null
                    : applicationForBody(state, corporation, bodyId, order.resourceId(), forecast);
            if (application == null) return false;
            boolean alreadyBuilding = state.expansionProjects().stream().anyMatch(project ->
                    state.industrialFacilities().stream().anyMatch(facility ->
                            project.facilityId().equals(facility.id())
                                    && corporationId.equals(facility.ownerEntityId())
                                    && bodyId.equals(facility.planetId())
                                    && application.equals(facility.applicationId())));
            if (alreadyBuilding) return false;
            IndustryRecipeCatalog.Recipe recipe = IndustryRecipeCatalog.find(application);
            if (recipe == null || populationInitiated(application)) return false;
            var developed = developedQuote(state, corporationId, bodyId, application);
            if (developed != null && (!developed.valid() || !expansionMaterialsAvailable(state, corporationId, bodyId, application, developed))) return false;
            return credits == infrastructureCost(application) && corporation.liquidCapitalReserves() >= credits
                    && IndustryRecipeCatalog.isUnlocked(state, recipe, corporationId)
                    && (recipe.infrastructure() == null || recipe.infrastructure().permitsSite(state, bodyId))
                    && cultivationSite(state, corporation, bodyId, recipe)
                    && productionPowerAvailable(state, corporation, bodyId, recipe)
                    && com.spaceconquest.engine.industry.ProcessInput.maximumBatches(state, bodyId,
                    recipe.inputSources(), state.geologicalDeposits()) > 0;
        }
        if ("FLEET".equalsIgnoreCase(type) || "SHIP".equalsIgnoreCase(type)) {
            if (credits != SHIP_PROCUREMENT_COST || corporation.liquidCapitalReserves() < credits
                    || state.shipConstructionOrders().stream().anyMatch(order -> corporationId.equals(order.ownerEntityId()))) return false;
            ShipDesign existingDesign = ownedFleetDesign(state, corporation, bodyId);
            return existingDesign != null;
        }
        return false;
    }

    private static boolean populationInitiated(String applicationId) {
        var work = com.spaceconquest.engine.industry.ProductionWork.definition(applicationId);
        return work != null && work.populationInitiated();
    }

    public GameState invest(GameState state, String corporationId, String bodyId, String type, double credits) {
        return invest(state, corporationId, bodyId, type, credits, null);
    }

    private GameState invest(GameState state, String corporationId, String bodyId, String type, double credits,
                             com.spaceconquest.engine.industry.GridSupplyPricing.Forecast powerForecast) {
        if (state == null) return null;
        var forecast = powerForecast;
        if (forecast == null && "INFRASTRUCTURE".equalsIgnoreCase(type))
            forecast = com.spaceconquest.engine.industry.GridSupplyPricing.forecast(state);
        if (!canInvest(state, corporationId, bodyId, type, credits, forecast)) return state;
        Corporation corporation = state.corporations().stream()
                .filter(item -> corporationId.equals(item.id())).findFirst().orElseThrow();
        List<String> facilityIds = new ArrayList<>(corporation.ownedFacilityIds());
        List<String> shipIds = new ArrayList<>(corporation.ownedShipIds());
        GameState.Builder builder = state.toBuilder();
        if ("INFRASTRUCTURE".equalsIgnoreCase(type)) {
            CommercialHub hub = state.commercialHubs().stream()
                    .filter(item -> bodyId.equals(item.entityId())).findFirst().orElseThrow();
            String application = applicationForBody(state, corporation, bodyId,
                    bestInvestmentOrder(state, corporation, hub, false, forecast).resourceId(), forecast);
            IndustryRecipeCatalog.Recipe recipe = IndustryRecipeCatalog.find(application);
            var existing = existingFactory(state, corporationId, bodyId, application);
            var developed = developedQuote(state, corporationId, bodyId, application);
            var equipment = com.spaceconquest.engine.industry.ProductionWork.initialEquipment(application);
            String id = existing == null ? deterministicId("facility_corp_",
                    corporationId + ":" + bodyId + ":" + application) : existing.id();
            int targetTier = Math.max(recipe.minTier(), Math.max(existing == null ? 1 : existing.tier() + 1,
                    FacilityManufacturingCapacity.minimumTier(state, corporationId, application)));
            if (developed != null) targetTier = 1;
            String profession = equipment != null ? equipment.operatorProfession() : "industrial_worker";
            List<IndustrialFacility> facilities = new ArrayList<>(state.industrialFacilities());
            facilities.removeIf(facility -> id.equals(facility.id()));
            facilities.add(new IndustrialFacility(id, bodyId, application, corporationId,
                    IndustrialFacility.PRIVATE_CORPORATE, existing == null ? 0 : existing.tier(),
                    existing == null ? (equipment == null ? Math.max(1, recipe.workersPerBatch()) : Math.toIntExact(equipment.referenceCrew())) : existing.allocatedWorkers(),
                    existing == null ? profession : existing.workerProfessionId(), true, 0.0,
                    existing == null ? developed == null ? null : developed.equipment().withInstallation(
                            new com.spaceconquest.engine.industry.FactoryInstallation(1, 1, List.of(), List.of())) : existing.productionEquipment()));
            builder.industrialFacilities(facilities);
            List<FacilityExpansionProject> projects = new ArrayList<>(state.expansionProjects());
            projects.add(new FacilityExpansionProject(deterministicId("project_corp_",
                    id + ":" + state.turn() + ":" + targetTier), id,
                    targetTier, 0.0, developed != null ? developed.work() : ApplicationProduction.constructionWorkHours(
                    state, corporationId, application, ConstructionMaterialCatalog.facilityWork(application,
                            existing == null ? targetTier : targetTier - existing.tier(), existing != null)
                            * ConstructionMaterialCatalog.installedLines(existing)), credits,
                    developed != null ? developed.materialsKg() : existing == null ? ConstructionMaterialCatalog.facility(state, corporationId, application, targetTier)
                            : ConstructionMaterialCatalog.facility(state, existing, targetTier - existing.tier()), Map.of(), developed == null ? null : developed.equipment()));
            builder.expansionProjects(projects);
            if (!facilityIds.contains(id)) facilityIds.add(id);
        } else {
            ShipDesign design = ownedFleetDesign(state, corporation, bodyId);
            List<ShipDesign> designs = new ArrayList<>(state.shipDesigns());
            if (designs.stream().noneMatch(item -> item.id().equals(design.id()))) {
                designs.add(design);
                builder.shipDesigns(designs);
            }
            ShipConstructionRequirements.Estimate quote = ShipConstructionRequirements.estimate(design);
            List<ShipConstructionOrder> orders = new ArrayList<>(state.shipConstructionOrders());
            orders.add(new ShipConstructionOrder(deterministicId("corp_",
                    corporationId + ":" + bodyId + ":" + design.id() + ":" + state.turn()), corporationId,
                    design.id(), systemForBody(state, bodyId), bodyId, 0.0,
                    quote.workUnits(), quote.materialsKg(), Map.of(), ShipyardAccess.contractAt(state, corporationId, systemForBody(state, bodyId), bodyId, design)));
            builder.shipConstructionOrders(orders);
        }
        List<Corporation> corporations = new ArrayList<>();
        for (Corporation item : state.corporations()) {
            corporations.add(item.id().equals(corporationId) ? new Corporation(item.id(), item.name(),
                    item.empireId(), item.headquartersEntityId(), item.marketOrientation(),
                    item.liquidCapitalReserves() - credits, facilityIds, shipIds, item.claimedVeinIds(), item.controlledSystemIds()) : item);
        }
        var ledger = state.financialDebtLedger().recordInvestmentPayment("CORPORATION", corporationId,
                credits, state.turn(), "corporate_investment:" + corporationId + ":" + bodyId + ":" + type.toUpperCase(java.util.Locale.ROOT));
        return builder.corporations(corporations).financialDebtLedger(ledger).build();
    }

    private static String deterministicId(String prefix, String key) {
        return prefix + UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    private com.spaceconquest.engine.industry.DevelopedFactory.Quote developedQuote(GameState state, String owner, String body, String application) {
        if (com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(application) == null) return null;
        var existing = existingFactory(state, owner, body, application);
        var installed = existing == null ? null : com.spaceconquest.engine.industry.DevelopedFactory.installation(existing);
        if (existing != null && (installed == null || installed.sophistication() != 1))
            return new com.spaceconquest.engine.industry.DevelopedFactory.Quote("Generation-specific investment requires an explicit order", Map.of(), null, 0);
        return com.spaceconquest.engine.industry.DevelopedFactory.quote(state, owner, body, application, 1, installed == null ? 1 : installed.size() + 1, existing);
    }

    private boolean expansionMaterialsAvailable(GameState state, String owner, String body, String application,
                                                com.spaceconquest.engine.industry.DevelopedFactory.Quote quote) {
        var existing = existingFactory(state, owner, body, application);
        if (existing == null) return true;
        var hub = com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, existing);
        return hub != null && com.spaceconquest.engine.industry.MaterialGradePolicy.marketShortfallsKg(
                quote.materialsKg(), 1, com.spaceconquest.engine.industry.MaterialGradePolicy.marketStock(hub),
                com.spaceconquest.engine.industry.MaterialGradePolicy.catalog()).isEmpty();
    }

    private String fleetRole(Corporation corporation) {
        return "EXTRACTION".equalsIgnoreCase(corporation.marketOrientation())
                ? ShipRole.MINING_SHIP : ShipRole.CARGO_TRANSPORT;
    }

    private ShipDesign ownedFleetDesign(GameState state, Corporation corporation, String bodyId) {
        double cargo = state.commercialHubs().stream().filter(hub -> bodyId.equals(hub.entityId()))
                .flatMap(hub -> hub.activeOrders().values().stream()).mapToDouble(MarketOrder::demandKg).max().orElse(0);
        return CorporateShipDesigner.choose(state, corporation.id(), fleetRole(corporation), cargo);
    }
    public double findMaxShortcoming(Corporation corporation, List<CommercialHub> hubs) {
        return hubs == null ? 0.0 : hubs.stream().map(hub -> bestOrder(corporation, hub))
                .filter(order -> order != null).mapToDouble(MarketOrder::shortcomingScore).max().orElse(0.0);
    }

    private MarketOrder bestOrder(Corporation corporation, CommercialHub hub) {
        return hub.activeOrders().values().stream()
                .filter(order -> "TRANSPORT".equalsIgnoreCase(corporation.marketOrientation())
                        || applicationFor(corporation, order.resourceId()) != null)
                .max(Comparator.<MarketOrder>comparingDouble(order ->
                        opportunityScore(corporation, hub, order))
                        .thenComparingDouble(MarketOrder::shortcomingScore)).orElse(null);
    }

    private MarketOrder bestInvestmentOrder(GameState state, Corporation corporation, CommercialHub hub) {
        return bestInvestmentOrder(state, corporation, hub, false);
    }
    private MarketOrder bestInvestmentOrder(GameState state, Corporation corporation, CommercialHub hub, boolean requireProfit) {
        return bestInvestmentOrder(state, corporation, hub, requireProfit,
                com.spaceconquest.engine.industry.GridSupplyPricing.forecast(state));
    }
    private MarketOrder bestInvestmentOrder(GameState state, Corporation corporation, CommercialHub hub,
                                            boolean requireProfit,
                                            com.spaceconquest.engine.industry.GridSupplyPricing.Forecast powerForecast) {
        InvestmentCandidate candidate = bestInvestmentCandidate(state, corporation, hub, requireProfit, powerForecast);
        return candidate == null ? null : candidate.order();
    }

    private InvestmentCandidate bestInvestmentCandidate(GameState state, Corporation corporation, CommercialHub hub,
                                                          boolean requireProfit,
                                                          com.spaceconquest.engine.industry.GridSupplyPricing.Forecast powerForecast) {
        var empire = state.empires().stream().filter(value -> value.id().equals(corporation.empireId())).findFirst().orElse(null);
        InvestmentCandidate best = null;
        for (MarketOrder order : hub.activeOrders().values()) {
            String application = applicationForBody(state, corporation, hub.entityId(), order.resourceId(), powerForecast);
            if (application == null) continue;
            var recipe = IndustryRecipeCatalog.find(application);
            if (!IndustryRecipeCatalog.isUnlocked(state, recipe, corporation.id())) continue;
            if (state.industrialFacilities().stream().anyMatch(facility -> corporation.id().equals(facility.ownerEntityId())
                    && hub.entityId().equals(facility.planetId()) && application.equals(facility.applicationId()) && facility.isUndergoingExpansion())) continue;
            if (com.spaceconquest.engine.industry.ProcessInput.maximumBatches(state, hub.entityId(),
                    recipe.inputSources(), state.geologicalDeposits()) <= 0) continue;
            if (!CorporateInvestmentPolicy.current().qualifiesForInfrastructure(order.shortcomingScore())) continue;
            double score = opportunityScore(state, corporation, hub, order, powerForecast, application);
            if (requireProfit && score <= 0) continue;
            if (best == null || score > best.score()
                    || (score == best.score() && order.resourceId().compareTo(best.order().resourceId()) > 0)) {
                best = new InvestmentCandidate(order, application, score);
            }
        }
        return best;
    }

    private double opportunityScore(Corporation corporation, CommercialHub hub, MarketOrder order) {
        return opportunityScore(null, corporation, hub, order);
    }
    private double opportunityScore(GameState state, Corporation corporation, CommercialHub hub, MarketOrder order) {
        var forecast = state == null ? null : com.spaceconquest.engine.industry.GridSupplyPricing.forecast(state);
        return opportunityScore(state, corporation, hub, order, forecast);
    }
    private double opportunityScore(GameState state, Corporation corporation, CommercialHub hub, MarketOrder order,
                                    com.spaceconquest.engine.industry.GridSupplyPricing.Forecast powerForecast) {
        String application = state == null ? applicationFor(corporation, order.resourceId())
                : applicationForBody(state, corporation, hub.entityId(), order.resourceId(), powerForecast);
        return opportunityScore(state, corporation, hub, order, powerForecast, application);
    }

    private double opportunityScore(GameState state, Corporation corporation, CommercialHub hub, MarketOrder order,
                                    com.spaceconquest.engine.industry.GridSupplyPricing.Forecast powerForecast,
                                    String application) {
        if ("TRANSPORT".equalsIgnoreCase(corporation.marketOrientation())) {
            return order.shortcomingScore();
        }
        IndustryRecipeCatalog.Recipe recipe = IndustryRecipeCatalog.find(application);
        if (recipe == null || order.demandKg() <= 0.0 || order.shortcomingScore() <= 0.0) return 0.0;
        var existing = state == null ? null : existingFactory(state, corporation.id(), hub.entityId(), application);
        var developed = state == null ? null : developedQuote(state, corporation.id(), hub.entityId(), application);
        if (developed != null && (!developed.valid() || !expansionMaterialsAvailable(state, corporation.id(), hub.entityId(), application, developed))) return 0;
        int tier = state == null ? recipe.minTier() : Math.max(recipe.minTier(), Math.max(existing == null ? 1 : existing.tier() + 1,
                FacilityManufacturingCapacity.minimumTier(state, corporation.id(), application)));
        double effect = state == null ? 1 : ApplicationProduction.modifiersForOwner(state, corporation.id(), application).effectMultiplier();
        double technology = state == null ? 1 : recipe.technologyMultiplier(state, corporation.id());
        boolean workBased = com.spaceconquest.engine.industry.ProductionWork.definition(application) != null && state != null;
        String profession = "industrial_worker";
        var installed = com.spaceconquest.engine.industry.ProductionWork.initialEquipment(application);
        if (installed != null) profession = installed.operatorProfession();
        int operators = com.spaceconquest.engine.industry.ProductionWork.initialEquipment(application) == null ? recipe.workersPerBatch()
                : Math.toIntExact(com.spaceconquest.engine.industry.ProductionWork.initialEquipment(application).referenceCrew());
        if (developed != null) { tier = 1; installed = developed.equipment(); operators = Math.toIntExact(installed.referenceCrew()); }
        var preview = new IndustrialFacility(existing == null ? "preview" : existing.id(), hub.entityId(), application, corporation.id(),
                IndustrialFacility.PRIVATE_CORPORATE, tier, developed != null || existing == null ? operators : existing.allocatedWorkers(),
                existing == null ? profession : existing.workerProfessionId(), false, 0,
                developed != null ? installed : existing == null ? null : existing.productionEquipment());
        double throughput = workBased ? com.spaceconquest.engine.industry.ProductionWork.quote(state, preview, preview.allocatedWorkers()).batchesPerDay()
                : Math.pow(1.5, Math.max(0, tier - 1)) * effect * technology;
        double priorThroughput = existing == null || !FacilityManufacturingCapacity.canOperate(state, existing) ? 0
                : workBased ? com.spaceconquest.engine.industry.ProductionWork.quote(state, existing, existing.allocatedWorkers()).batchesPerDay()
                : Math.pow(1.5, Math.max(0, existing.tier() - 1)) * effect * technology;
        var operatingRecipe = workBased ? IndustryRecipeCatalog.forFacility(state, preview) : recipe;
        double revenue = operatingRecipe.outputsKg().entrySet().stream().mapToDouble(output -> {
            MarketOrder buyer = hub.activeOrders().get(output.getKey());
            return buyer == null || buyer.demandKg() <= 0.0 ? 0.0
                    : (Math.min(output.getValue() * throughput, buyer.demandKg()) - Math.min(output.getValue() * priorThroughput, buyer.demandKg()))
                    * buyer.pricePerKg() * MarketCreditPolicy.WHOLESALE_SHARE;
        }).sum();
        double inputs = operatingRecipe.inputsKg().entrySet().stream().mapToDouble(input -> {
            MarketOrder seller = hub.activeOrders().get(input.getKey());
            return input.getValue() * (throughput - priorThroughput) * (seller == null
                    ? MarketProcessor.basePricePerKg(input.getKey())
                    : MarketHubPricing.buyerPrice(hub, seller.pricePerKg()));
        }).sum();
        double payroll = existing == null ? com.spaceconquest.engine.industry.FacilityPayroll
                .dailyCostCredits(preview, operators) : developed == null ? 0 : Math.max(0,
                com.spaceconquest.engine.industry.FacilityPayroll.dailyCostCredits(preview, operators)
                        - com.spaceconquest.engine.industry.FacilityPayroll.dailyCostCredits(existing,
                        existing.allocatedWorkers()));
        if (state != null) revenue = Math.min(revenue, inputs + state.marketAccounts().stream()
                .filter(a -> a.hubId().equals(hub.id())).mapToDouble(com.spaceconquest.engine.economy.MarketAccount::unsettledSalesCredits).findFirst().orElse(0));
        double tariff = state == null ? 0.0 : powerForecast.tariffs().getOrDefault(hub.entityId(), 0.0);
        double power = workBased ? Math.max(0, throughput - priorThroughput)
                * com.spaceconquest.engine.industry.ProductionWork.definition(state, preview).energyKwhPerBatch() * tariff
                : recipe.powerDrawKw() * (tier - (existing == null ? 0 : existing.tier())) * 24.0 * tariff;
        int addedTiers = existing == null ? tier : tier - existing.tier();
        double construction = (developed != null ? developed.materialsKg() : state == null ? ConstructionMaterialCatalog.facility(application, addedTiers)
                : existing == null ? ConstructionMaterialCatalog.facility(state, corporation.id(), application, addedTiers)
                : ConstructionMaterialCatalog.facility(state, existing, addedTiers))
                .entrySet().stream().mapToDouble(material ->
                        material.getValue() * MarketProcessor.basePricePerKg(material.getKey())).sum();
        double upkeep = FacilitySupplyPricing.declaredMaintenance(preview)
                - (existing == null ? 0 : FacilitySupplyPricing.declaredMaintenance(existing));
        double reserve = (infrastructureCost(application) + construction) / SupplyPricingPolicy.current().capitalRecoveryDays();
        double profit = revenue - SupplyPricingPolicy.current().targetMarginReceipts(inputs + payroll + power + upkeep, reserve,
                state == null ? 0 : SupplyPricingPolicy.taxRate(state, corporation.id()));
        return Math.max(0.0, profit) * order.shortcomingScore()
                / (infrastructureCost(application) + construction);
    }

    private double infrastructureCost(String application) {
        var definition = com.spaceconquest.engine.industry.FactoryDefinition.find(application);
        return definition == null ? INFRASTRUCTURE_COST : definition.investmentCredits();
    }

    private IndustrialFacility existingFactory(GameState state, String owner, String body, String application) {
        return state.industrialFacilities().stream().filter(facility -> owner.equals(facility.ownerEntityId()) && body.equals(facility.planetId())
                && application.equals(facility.applicationId()) && facility.tier() > 0 && !facility.isUndergoingExpansion())
                .min(Comparator.comparingInt(IndustrialFacility::tier).thenComparing(IndustrialFacility::id)).orElse(null);
    }

    private String applicationFor(Corporation corporation, String resourceId) {
        var defined = candidatesFor(corporation, resourceId).stream()
                .map(IndustryRecipeCatalog.Recipe::applicationId).sorted().findFirst();
        return defined.orElse(null);
    }

    private String applicationForBody(GameState state, Corporation corporation, String bodyId,
                                      String resourceId) {
        return applicationForBody(state, corporation, bodyId, resourceId,
                com.spaceconquest.engine.industry.GridSupplyPricing.forecast(state));
    }

    private String applicationForBody(GameState state, Corporation corporation, String bodyId,
                                      String resourceId,
                                      com.spaceconquest.engine.industry.GridSupplyPricing.Forecast powerForecast) {
        var candidates = candidatesFor(corporation, resourceId);
        if (candidates.isEmpty()) return applicationFor(corporation, resourceId);
        return candidates.stream().filter(recipe -> IndustryRecipeCatalog.isUnlocked(state, recipe, corporation.id())
                && recipe.infrastructure().permitsSite(state, bodyId)
                && cultivationSite(state, corporation, bodyId, recipe)
                && com.spaceconquest.engine.industry.ProcessInput.maximumBatches(state, bodyId,
                recipe.inputSources(), state.geologicalDeposits()) > 0)
                .min(Comparator.comparingDouble((IndustryRecipeCatalog.Recipe recipe) ->
                                unitProcessCost(state, bodyId, recipe, resourceId, powerForecast))
                        .thenComparing(IndustryRecipeCatalog.Recipe::applicationId))
                .map(IndustryRecipeCatalog.Recipe::applicationId).orElse(null);
    }

    private double unitProcessCost(GameState state, String body, IndustryRecipeCatalog.Recipe recipe, String product,
                                   com.spaceconquest.engine.industry.GridSupplyPricing.Forecast powerForecast) {
        var hub = state.commercialHubs().stream().filter(h -> h.entityId().equals(body)).findFirst().orElse(null);
        double inputs = recipe.inputsKg().entrySet().stream().mapToDouble(i -> {
            var order = hub == null ? null : hub.activeOrders().get(i.getKey());
            return i.getValue() * (order == null ? MarketProcessor.basePricePerKg(i.getKey()) : Math.max(0, order.pricePerKg()));
        }).sum();
        return (inputs + com.spaceconquest.engine.industry.ProductionWork.definition(recipe.applicationId()).energyKwhPerBatch()
                * powerForecast.tariffs().getOrDefault(body,
                0.0)) / recipe.outputsKg().get(product);
    }

    private boolean cultivationSite(GameState state, Corporation corporation, String body, IndustryRecipeCatalog.Recipe recipe) {
        if (recipe.farming() == null) return true;
        var existing = existingFactory(state, corporation.id(), body, recipe.applicationId());
        if (existing != null && state.industryAccounts().stream().anyMatch(a -> a.facilityId().equals(existing.id()) && a.farmingState().cultivatedBatches() > 0)) return false;
        int tier = Math.max(FacilityManufacturingCapacity.minimumTier(state, corporation.id(), recipe.applicationId()),
                existing == null ? recipe.minTier() : existing.tier() + 1);
        return com.spaceconquest.engine.industry.FarmingDefinition.canInstall(state, recipe.applicationId(), body,
                existing == null ? "" : existing.id(), tier, existing == null ? null : existing.productionEquipment());
    }

    /** Do not commission additional load onto a known saturated grid; pending projects reserve capacity. */
    private boolean productionPowerAvailable(GameState state, Corporation corporation, String body, IndustryRecipeCatalog.Recipe recipe) {
        var grid = state.powerGrids().stream().filter(g -> g.entityId().equals(body)).findFirst().orElse(null);
        if (grid == null) return true;
        var existing = existingFactory(state, corporation.id(), body, recipe.applicationId());
        int tier = Math.max(FacilityManufacturingCapacity.minimumTier(state, corporation.id(), recipe.applicationId()),
                existing == null ? recipe.minTier() : existing.tier() + 1);
        var equipment = com.spaceconquest.engine.industry.ProductionWork.initialEquipment(recipe.applicationId());
        var preview = existing == null ? new IndustrialFacility("preview", body, recipe.applicationId(), corporation.id(),
                IndustrialFacility.PRIVATE_CORPORATE, tier, equipment == null ? recipe.workersPerBatch() : Math.toIntExact(equipment.referenceCrew()),
                equipment == null ? "industrial_worker" : equipment.operatorProfession(), false, 0) : atTier(existing, tier);
        var developed = developedQuote(state, corporation.id(), body, recipe.applicationId());
        if (developed != null) {
            if (!developed.valid()) return false;
            preview = new IndustrialFacility(preview.id(), body, recipe.applicationId(), corporation.id(), IndustrialFacility.PRIVATE_CORPORATE,
                    1, Math.toIntExact(developed.equipment().referenceCrew()), developed.equipment().operatorProfession(), false, 0, developed.equipment());
        }
        double additional = Math.max(0, nominalPower(state, preview) - (existing == null ? 0 : nominalPower(state, existing)));
        double reserved = 0;
        for (var project : state.expansionProjects()) {
            var facility = state.industrialFacilities().stream().filter(f -> f.id().equals(project.facilityId()) && f.planetId().equals(body)).findFirst().orElse(null);
            if (facility != null) reserved += Math.max(0, nominalPower(state, atProject(facility, project)) - nominalPower(state, facility));
        }
        double committed = state.industrialFacilities().stream().filter(f -> f.planetId().equals(body))
                .mapToDouble(f -> nominalPower(state, f)).sum();
        committed += state.householdAccounts().stream().filter(h -> h.bodyId().equals(body)).mapToDouble(h ->
                com.spaceconquest.engine.industry.PowerBillingProcessor.householdDemandKwh(state.empires().stream()
                        .filter(e -> e.id().equals(h.empireId())).findFirst().orElse(null), h.headcount()) / 24).sum();
        committed += state.launchActivities().stream().filter(a -> a.bodyId().equals(body)).mapToDouble(a -> a.powerKwh() / 24).sum();
        return additional + reserved <= Math.max(0, grid.totalGenerationKw() - Math.max(committed, grid.totalDemandKw())) + 1e-6;
    }

    private double nominalPower(GameState state, IndustrialFacility facility) {
        if (facility.tier() <= 0) return 0;
        return com.spaceconquest.engine.industry.ProductionWork.definition(facility.applicationId()) == null
                ? com.spaceconquest.engine.industry.PowerProcessor.requestedIndustryKw(facility, facility.allocatedWorkers())
                : com.spaceconquest.engine.industry.ProductionWork.quote(state, facility, facility.allocatedWorkers()).energyKwh() / 24;
    }
    private IndustrialFacility atTier(IndustrialFacility facility, int tier) {
        return new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(), facility.ownerEntityId(),
                facility.ownershipType(), tier, facility.allocatedWorkers(), facility.workerProfessionId(), false, 0, facility.productionEquipment());
    }
    private IndustrialFacility atProject(IndustrialFacility facility, FacilityExpansionProject project) {
        var equipment = project.targetEquipment();
        return equipment == null ? atTier(facility, project.targetTier()) : new IndustrialFacility(facility.id(), facility.planetId(),
                facility.applicationId(), facility.ownerEntityId(), facility.ownershipType(), project.targetTier(),
                Math.toIntExact(equipment.referenceCrew()), equipment.operatorProfession(), false, 0, equipment);
    }

    private boolean controlsBody(GameState state, Corporation corporation, String bodyId) {
        String systemId = systemForBody(state, bodyId);
        return systemId != null && com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy
                .canConstruct(state, corporation.id(), systemId);
    }

    private String systemForBody(GameState state, String bodyId) {
        return com.spaceconquest.engine.industry.ConstructionMaterials.systemForBody(state, bodyId);
    }
}
