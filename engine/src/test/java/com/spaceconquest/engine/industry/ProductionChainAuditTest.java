package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.market.MarketDemandProcessor;
import com.spaceconquest.engine.market.MarketProcessor;
import com.spaceconquest.engine.technology.ApplicationIntegration;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Repeatable catalog review and physical factory-to-market accounting probes. */
class ProductionChainAuditTest {
    @Test
    void auditCatalogClosureAndRecipeEconomics() throws Exception {
        var technologies = DataModelLoader.loadTechnologies();
        var materials = DataModelLoader.loadMaterials();
        var applications = technologies.stream().flatMap(t -> t.applications().stream()).toList();
        var assembledModuleIds = applications.stream().filter(app -> app.shipModule() != null)
                .map(app -> app.shipModule().id()).collect(java.util.stream.Collectors.toSet());
        var recipes = IndustryRecipeCatalog.allDefinedRecipes().stream()
                .sorted(Comparator.comparing(IndustryRecipeCatalog.Recipe::applicationId)).toList();
        var materialIds = new TreeSet<String>();
        materials.forEach(m -> assertTrue(materialIds.add(m.id()), "Duplicate material: " + m.id()));
        var researchIds = new TreeSet<String>();
        technologies.forEach(t -> assertTrue(researchIds.add(t.id()), "Duplicate foundation: " + t.id()));
        applications.forEach(a -> assertTrue(researchIds.add(a.id()), "Duplicate research ID: " + a.id()));
        for (var technology : technologies) {
            assertTrue(researchIds.containsAll(technology.requiredTechnologies()), technology.id());
            for (var app : technology.applications()) {
                assertTrue(researchIds.containsAll(app.requiredTechnologies()), app.id());
                assertTrue(materialIds.containsAll(app.requiredMaterials()), app.id());
            }
        }
        var reachable = closure(recipes, Set.of());
        var natural = new TreeSet<String>();
        materials.stream().filter(Material::foundInNature).forEach(m -> natural.add(m.id()));
        var conditional = closure(recipes, natural);
        var produced = new TreeSet<String>();
        recipes.forEach(r -> produced.addAll(r.outputsKg().keySet()));
        var unavailable = new TreeSet<>(materialIds);
        unavailable.removeAll(conditional);
        var noRecipe = new TreeSet<>(materialIds);
        noRecipe.removeAll(produced);
        var counts = new EnumMap<ApplicationIntegration.Status, Integer>(ApplicationIntegration.Status.class);
        applications.forEach(a -> counts.merge(ApplicationIntegration.describe(a).status(), 1, Integer::sum));
        var report = new StringBuilder("# Production catalog audit\n\n");
        report.append("Catalog: ").append(technologies.size()).append(" foundations, ")
                .append(applications.size()).append(" applications, ").append(materials.size())
                .append(" materials and ").append(recipes.size()).append(" production recipes, including cultivation.\n\n")
                .append("Consumer classifications reported by ApplicationIntegration: ").append(counts).append(". ")
                .append("These are metadata classifications, not proof of complete production chains.\n\n")
                .append("Reachable through industrial recipes with all research, facilities, power, labor and funding assumed: ")
                .append(reachable.size()).append(" materials. Deposit extraction, surface liquid water and declared atmospheric intake are assumed where required.\n\n")
                .append("Reachable when every natural material is additionally supplied by a hypothetical accessible small-body deposit and mining ship: ")
                .append(conditional.size()).append(" materials. This is a conditional upper bound, not a generated-campaign guarantee.\n\n")
                .append("Still unreachable under that upper bound: ").append(unavailable).append(".\n\n")
                .append("No industrial output recipe (includes natural goods potentially accessible to ships): ")
                .append(noRecipe).append(".\n\n");
        var researchReachable = new TreeSet<String>();
        boolean changed;
        do {
            changed = false;
            for (var technology : technologies) {
                if (researchReachable.containsAll(technology.requiredTechnologies()))
                    changed |= researchReachable.add(technology.id());
                for (var app : technology.applications())
                    if (researchReachable.contains(technology.id()) && researchReachable.containsAll(app.requiredTechnologies()))
                        changed |= researchReachable.add(app.id());
            }
        } while (changed);
        var researchBlocked = new TreeSet<>(researchIds); researchBlocked.removeAll(researchReachable);
        report.append("Research nodes unreachable from an empty knowledge set under catalog prerequisites: ")
                .append(researchBlocked).append(".\n\n");
        appendRecipes(report, recipes, researchIds, materialIds, assembledModuleIds, reachable, conditional);
        appendApplications(report, technologies, conditional);
        Files.createDirectories(Path.of("target"));
        Files.writeString(Path.of("target/production-chain-audit.md"), report);
    }

    private TreeSet<String> closure(List<IndustryRecipeCatalog.Recipe> recipes, Set<String> seeds) {
        var result = new TreeSet<>(seeds);
        boolean changed;
        do {
            changed = false;
            for (var recipe : recipes) if (result.containsAll(recipe.inputsKg().keySet()))
                changed |= result.addAll(recipe.outputsKg().keySet());
        } while (changed);
        return result;
    }

    private void appendRecipes(StringBuilder report, List<IndustryRecipeCatalog.Recipe> recipes,
                               Set<String> researchIds, Set<String> materialIds, Set<String> assembledModuleIds,
                               Set<String> reachable, Set<String> conditional) {
        report.append("## Recipe checks and baseline economics\n\n")
                .append("One complete recipe batch at tier 1-equivalent staffing; cultivation batches span their declared growing interval. Power includes the recipe's minimum operating tier. ")
                .append("Prices are MarketProcessor base credits/kg, not current spot prices. Sales assume all outputs sell at the 80% wholesale share. ")
                .append("Contribution excludes wages, maintenance, capital, transport and tax. Byproduct sales are optimistic. ")
                .append("Staffing is reference operator headcount for work-unit recipes and legacy headcount per daily batch otherwise. No research improvements are applied.\n\n")
                .append("| Recipe | Catalog application | Missing inputs: industrial / conditional | Reference staffing | kWh/batch | Input credits | Wholesale credits | Before labor and power | Input kg / output kg |\n")
                .append("| --- | --- | --- | ---: | ---: | ---: | ---: | ---: | --- |\n");
        var appIds = new HashSet<String>();
        try {
            DataModelLoader.loadTechnologies().forEach(t -> t.applications().forEach(a -> appIds.add(a.id())));
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
        for (var recipe : recipes) {
            assertTrue(researchIds.containsAll(recipe.requiredTechnologies()), recipe.applicationId());
            assertTrue(materialIds.containsAll(recipe.inputsKg().keySet()), recipe.applicationId());
            var missingMaterialOutputs = new TreeSet<>(recipe.outputsKg().keySet());
            missingMaterialOutputs.removeAll(materialIds);
            missingMaterialOutputs.removeAll(assembledModuleIds);
            assertTrue(missingMaterialOutputs.isEmpty(), recipe.applicationId());
            var missing = new TreeSet<>(recipe.inputsKg().keySet()); missing.removeAll(reachable);
            var blocked = new TreeSet<>(recipe.inputsKg().keySet()); blocked.removeAll(conditional);
            double input = value(recipe.inputsKg()), sales = value(recipe.outputsKg()) * IndustryMarketProcessor.WHOLESALE_SHARE;
            var work = recipe.work() == null ? ProductionWork.definition(recipe.applicationId()) : recipe.work();
            report.append("| ").append(recipeLabel(recipe)).append(" | ").append(appIds.contains(recipe.applicationId()))
                    .append(" | ").append(missing).append(" / ").append(blocked).append(" | ")
                    .append(work == null ? recipe.workersPerBatch() : work.equipment().referenceOperators()).append(" | ")
                    .append(number(work == null ? recipe.powerDrawKw() * 24 * recipe.minTier() : work.energyKwhPerBatch()))
                    .append(" | ").append(number(input)).append(" | ").append(number(sales))
                    .append(" | ").append(number(sales - input)).append(" | ")
                    .append(number(sum(recipe.inputsKg()))).append(" / ").append(number(sum(recipe.outputsKg()))).append(" |\n");
        }
    }

    private void appendApplications(StringBuilder report, List<Technology> technologies, Set<String> conditional) {
        report.append("\n## Application material coverage\n\n")
                .append("Declared requiredMaterials are names without quantities. Hardware receipts can differ and need separate review.\n\n")
                .append("| Foundation | Application | Reported consumer | Declared materials lacking even a conditional supply chain |\n")
                .append("| --- | --- | --- | --- |\n");
        for (var technology : technologies) for (var app : technology.applications()) {
            var missing = new TreeSet<>(app.requiredMaterials()); missing.removeAll(conditional);
            report.append("| ").append(technology.id()).append(" | ").append(app.id()).append(" | ")
                    .append(ApplicationIntegration.describe(app).consumer()).append(" | ").append(missing).append(" |\n");
        }
    }

    @Test
    void everyDailyIndustrialRecipeTransfersPaidOutputToTheMarketWithoutCreatingMoney() throws Exception {
        var tech = DataModelLoader.loadTechnologies();
        var knowledge = new ArrayList<String>();
        tech.forEach(t -> { knowledge.add(t.id()); t.applications().forEach(a -> knowledge.add(a.id())); });
        var systems = DataModelLoader.loadSolarSystems();
        var environment = GameState.builder().solarSystems(systems).build();
        var sites = new ArrayList<String>();
        systems.forEach(system -> system.planets().forEach(planet -> {
            sites.add(planet.id()); planet.moons().forEach(moon -> sites.add(moon.id()));
        }));
        var recipes = IndustryRecipeCatalog.allDefinedRecipes();
        var assembledModuleIds = DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream())
                .filter(app -> app.shipModule() != null).map(app -> app.shipModule().id())
                .collect(java.util.stream.Collectors.toSet());
        // Ship modules are assembled at shipyards and are not bulk commodities sold by industrial factories.
        recipes = recipes.stream().filter(recipe -> java.util.Collections.disjoint(
                recipe.outputsKg().keySet(), assembledModuleIds))
                .filter(recipe -> !recipe.applicationId().startsWith("artisanal_"))
                .filter(recipe -> recipe.farming() == null || recipe.farming().growingDays() <= 1)
                .toList();
        String selectedApplication = System.getProperty("production.audit.application", "");
        if (!selectedApplication.isBlank()) recipes = recipes.stream()
                .filter(recipe -> recipe.applicationId().equals(selectedApplication)).toList();
        assertFalse(recipes.isEmpty(), "No production recipe selected for audit: " + selectedApplication);
        double initialHubCash = 1e12;
        for (var recipe : recipes) {
            String body = sites.stream().filter(id -> recipe.infrastructure() == null || recipe.infrastructure().permitsSite(environment, id))
                    .filter(id -> recipe.farming() == null || recipe.farming().availableHectares(environment, id) > 0)
                    .filter(id -> ProcessInput.environmentAvailable(environment, id, recipe.inputSources())).findFirst()
                    .orElseThrow(() -> new AssertionError("No compatible audit site for " + recipe.applicationId()));
            int tier = recipe.minTier();
            var work = recipe.work() == null ? ProductionWork.definition(recipe.applicationId()) : recipe.work();
            var facility = new IndustrialFacility("factory", body, recipe.applicationId(), "corp",
                    IndustrialFacility.PRIVATE_CORPORATE, tier, recipe.workersPerBatch(),
                    work == null ? "industrial_worker" : work.equipment().operatorProfession(), false, 0);
            facility = installFixtureMachinery(facility, recipe);
            var orders = new HashMap<String, MarketOrder>();
            var outputIds = new TreeSet<>(recipe.outputsKg().keySet());
            if (recipe.assayProcess() != null) outputIds.add(recipe.assayProcess().residue());
            double inputMass = recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
            double declaredOutputMass = recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
            double outputDemandBudgetKg = inputMass + declaredOutputMass;
            outputIds.forEach(id -> {
                double initialSupply = recipe.inputsKg().getOrDefault(id, 0.0) * 1000;
                double demand = 1e15; // This audit explicitly provides a buyer for the whole output batch.
                orders.put(id, new MarketOrder(id, initialSupply, demand, MarketProcessor.basePricePerKg(id), 0));
            });
            recipe.inputsKg().forEach((id, kg) -> {
                if (!recipe.outputsKg().containsKey(id))
                    orders.put(id, new MarketOrder(id, kg * 1000, 1e8, MarketProcessor.basePricePerKg(id), 0));
            });
            double stored = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
            double storageCapacity = stored + outputDemandBudgetKg * 2;
            var deposits = new ArrayList<GeologicalDeposit>();
            recipe.inputSources().stream().filter(input -> input.source() == ProcessInput.Source.DEPOSIT).forEach(input -> deposits.add(
                    new GeologicalDeposit("deposit_" + input.materialId(), body, input.materialId(), 1e9, 1e9, 1, true, "corp")));
            int establishmentDays = recipe.farming() == null ? 0 : recipe.farming().establishmentDays();
            long auditTurn = Math.max(0, establishmentDays - 1L);
            var auditIndustryAccount = IndustryAccount.empty("factory");
            if (establishmentDays > 0) auditIndustryAccount = auditIndustryAccount.withFarmingState(
                    new FarmingState(recipe.applicationId(), -1, -1, 0, 0));
            boolean releasingMatureBatch = recipe.work() != null && recipe.work().residenceDays() > 0;
            if (releasingMatureBatch) auditIndustryAccount = auditIndustryAccount.withPendingProduction(List.of(
                    new PendingProduction(recipe.applicationId(), auditTurn, 1, recipe.outputsKg(), OreInventory.empty())));
            var state = GameState.builder().turn(auditTurn).solarSystems(systems)
                    .empires(List.of(new Empire("empire", "Empire", "human", "Individualist", 0, 0,
                            List.of(), List.of(), Map.of(), knowledge, List.of())))
                    .corporations(List.of(new Corporation("corp", "Corp", "empire", body, "INDUSTRY", 1e12,
                            List.of("factory"), List.of(), List.of())))
                    .industrialFacilities(List.of(facility)).geologicalDeposits(deposits)
                    .developmentKnowledge(auditDevelopmentKnowledge(facility, recipe))
                    .commercialHubs(List.of(new CommercialHub("hub", body, 0, storageCapacity, stored, 10, orders)))
                    .marketAccounts(List.of(new MarketAccount("hub", initialHubCash)))
                    .industryAccounts(List.of(auditIndustryAccount)).build();
            var openingBuffer = new IndustryMarketProcessor().replenishInputs(state,
                    Map.of("factory", recipe.workersPerBatch()), null);
            state = state.toBuilder().empires(openingBuffer.empires()).corporations(openingBuffer.corporations())
                    .commercialHubs(openingBuffer.hubs()).marketAccounts(openingBuffer.marketAccounts())
                    .industryAccounts(openingBuffer.industryAccounts()).businessLedger(openingBuffer.businessLedger()).build();
            var settledOrders = new HashMap<>(state.commercialHubs().getFirst().activeOrders());
            var assayPlan = AssayProcess.plan(recipe, state.commercialHubs().getFirst());
            var expectedOutputs = assayPlan == null ? recipe.outputsKg() : assayPlan.recipe().outputsKg();
            var refreshed = state.withCommercialHubs(new MarketDemandProcessor().refresh(state, DataModelLoader.loadRaces()));
            for (String id : recipe.outputsKg().keySet())
                if (com.spaceconquest.engine.market.MarketStockpilePolicy.baseTargetKg(id) == 0 && !recipe.inputsKg().containsKey(id))
                    assertEquals(0, refreshed.commercialHubs().getFirst().activeOrders().get(id).demandKg(), recipe.applicationId());
            int auditWorkers = releasingMatureBatch ? 0 : recipe.workersPerBatch();
            var result = new IndustryMarketProcessor().process(state, Map.of("factory", auditWorkers), Map.of());
            for (int day = 1; recipe.farming() != null && day <= recipe.farming().growingDays()
                    && result.industryAccounts().getFirst().producedKg().values().stream()
                    .mapToDouble(Double::doubleValue).sum() <= 0; day++) {
                state = state.toBuilder().turn(auditTurn + day).empires(result.empires()).corporations(result.corporations())
                        .commercialHubs(result.hubs()).marketAccounts(result.marketAccounts()).industryAccounts(result.industryAccounts()).build();
                result = new IndustryMarketProcessor().process(state, Map.of("factory", auditWorkers), Map.of());
            }
            var account = result.industryAccounts().getFirst();
            assertOutputSettlement(recipe, expectedOutputs, state, facility, settledOrders, result, releasingMatureBatch);
            double money = result.corporations().getFirst().liquidCapitalReserves()
                    + result.marketAccounts().getFirst().unsettledSalesCredits();
            assertEquals(2e12, money, 0.01, recipe.applicationId());
            assertTrue(account.unsoldStockKg().isEmpty(), recipe.applicationId() + ": " + account.unsoldStockKg());
        }
    }

    private void assertOutputSettlement(IndustryRecipeCatalog.Recipe recipe, Map<String, Double> expectedOutputs,
            GameState state, IndustrialFacility facility, Map<String, MarketOrder> orders,
            IndustryMarketProcessor.TurnResult result, boolean releasingMatureBatch) {
        var account = result.industryAccounts().getFirst();
        var maintenancePurchases = expectedMaintenancePurchases(recipe, expectedOutputs, state,
                facility, orders, result, releasingMatureBatch, account);
        for (String id : recipe.outputsKg().keySet()) {
            double output = account.producedKg().getOrDefault(id, 0.0);
            double expectedPerBatch = PhysicalUnitRounding.kilograms(expectedOutputs.getOrDefault(id, 0.0));
            if (expectedPerBatch <= 1e-9) {
                assertEquals(0, output, 1e-6, recipe.applicationId() + ": input assay yields no " + id);
                continue;
            }
            assertTrue(output > 0, productionFailureDetails(recipe, id, state, facility, account));
            assertEquals(output, account.soldKg().getOrDefault(id, 0.0), 1e-6,
                    recipe.applicationId() + ": " + id + ", demand=" + orders.get(id).demandKg()
                            + ", price=" + orders.get(id).pricePerKg());
            double initial = orders.get(id).supplyKg();
            double consumedBatches = output / expectedPerBatch;
            if (recipe.farming() != null)
                consumedBatches += account.farmingState().cultivatedBatches();
            double consumed = 0; // Production consumes the factory's paid opening buffer, not market stock.
            double maintenance = maintenancePurchases.getOrDefault(id, 0.0);
            assertEquals(initial - consumed + output - maintenance,
                    result.hubs().getFirst().activeOrders().get(id).supplyKg(), 1e-6,
                    recipe.applicationId() + ": " + id + ", initial=" + initial
                            + ", consumed=" + consumed + ", produced=" + output
                            + ", maintenance=" + maintenance);
        }
        assertTrue(account.unsoldStockKg().isEmpty(), recipe.applicationId() + ": " + account.unsoldStockKg());
    }

    private Map<String, Double> expectedMaintenancePurchases(IndustryRecipeCatalog.Recipe recipe,
            Map<String, Double> expectedOutputs, GameState state, IndustrialFacility facility,
            Map<String, MarketOrder> initialOrders, IndustryMarketProcessor.TurnResult result,
            boolean releasingMatureBatch, IndustryAccount account) {
        String sampleOutput = expectedOutputs.entrySet().stream()
                .filter(entry -> PhysicalUnitRounding.kilograms(entry.getValue()) > 0)
                .map(Map.Entry::getKey).findFirst().orElse("");
        double producedPerBatch = PhysicalUnitRounding.kilograms(expectedOutputs.getOrDefault(sampleOutput, 0.0));
        double actualOutput = account.producedKg().getOrDefault(sampleOutput, 0.0);
        double batches = producedPerBatch <= 0 ? 0 : actualOutput / producedPerBatch;
        var projectedStock = new HashMap<String, com.spaceconquest.engine.industry.MaterialGradePolicy.MarketStock>();
        initialOrders.forEach((id, order) -> {
            double output = account.producedKg().getOrDefault(id, 0.0);
            double consumed = 0; // Inputs were purchased into the opening buffer before production.
            if (recipe.farming() != null) consumed += recipe.inputsKg().getOrDefault(id, 0.0)
                    * account.farmingState().cultivatedBatches();
            projectedStock.put(id, new com.spaceconquest.engine.industry.MaterialGradePolicy.MarketStock(
                    Math.max(0, order.supplyKg() - consumed + output), order.pricePerKg()));
        });
        var needs = FacilityMaintenancePolicy.dailyMaterialRequirements(state, facility);
        return MaterialGradePolicy.planMarketInputs(needs, 1, projectedStock, MaterialGradePolicy.catalog())
                .purchaseKg();
    }

    private String productionFailureDetails(IndustryRecipeCatalog.Recipe recipe, String id, GameState state,
                                            IndustrialFacility facility, IndustryAccount account) {
        var quote = ProductionWork.quote(state, facility, recipe.workersPerBatch());
        var hub = state.commercialHubs().getFirst();
        return recipe.applicationId() + ": " + id + ", quote=" + quote
                + ", inputsPaid=" + account.inputCostsCredits() + ", powerPaid=" + account.powerCostsCredits()
                + ", produced=" + account.producedKg() + ", unsold=" + account.unsoldStockKg()
                + ", unlocked=" + IndustryRecipeCatalog.isUnlocked(state, facility, state.empires().getFirst())
                + ", manufacturing=" + FacilityManufacturingCapacity.canOperate(state, facility)
                + ", inputPlan=" + MaterialGradePolicy.planMarketInputs(recipe.inputsKg(), 1,
                MaterialGradePolicy.marketStock(hub), MaterialGradePolicy.catalog())
                + ", replenishment=" + FactoryStaffing.replenishmentBatches(state, facility, recipe, hub)
                + ", assayAccepted=" + AssayProcess.accepts(recipe, hub);
    }

    private String recipeLabel(IndustryRecipeCatalog.Recipe recipe) {
        var development = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(recipe.applicationId());
        return development == null ? recipe.applicationId() : recipe.applicationId() + " (generation "
                + development.generations().stream().filter(g -> recipe.equals(g.recipe())).findFirst().orElseThrow().level() + ")";
    }

    private IndustrialFacility installFixtureMachinery(IndustrialFacility facility, IndustryRecipeCatalog.Recipe recipe) throws Exception {
        var development = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(facility.applicationId());
        if (development == null) return facility;
        var installed = new ArrayList<FactoryInstallation.Machine>();
        var generation = development.generations().stream().filter(g -> recipe.equals(g.recipe())).findFirst().orElseThrow();
        for (var need : generation.equipment()) {
            var material = DataModelLoader.loadMaterials().stream().filter(m -> m.equipment() != null
                    && m.equipment().type().equals(need.type()) && m.equipment().level() >= need.minimumLevel()).findFirst()
                    .orElseThrow(() -> new AssertionError("Missing fixture equipment for " + facility.applicationId()
                            + ": " + need.type() + " level " + need.minimumLevel()));
            installed.add(new FactoryInstallation.Machine(material.id(), need.type(), material.equipment().level(), need.quantityKg()));
        }
        return new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(), facility.ownerEntityId(), facility.ownershipType(),
                facility.tier(), facility.allocatedWorkers(), facility.workerProfessionId(), false, 0,
                recipe.work().equipment().withInstallation(new FactoryInstallation(generation.level(), 1, installed, List.of())));
    }

    private com.spaceconquest.engine.technology.DevelopmentKnowledge auditDevelopmentKnowledge(
            IndustrialFacility facility, IndustryRecipeCatalog.Recipe recipe) {
        var installed = facility.productionEquipment() == null ? null : facility.productionEquipment().installation();
        var definition = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(recipe.applicationId());
        if (installed == null || installed.sophistication() <= 0 || definition == null)
            return com.spaceconquest.engine.technology.DevelopmentKnowledge.empty();
        var generation = definition.generation(installed.sophistication());
        if (generation == null) return com.spaceconquest.engine.technology.DevelopmentKnowledge.empty();
        var knowledge = com.spaceconquest.engine.technology.DevelopmentKnowledge.empty()
                .learn("empire", recipe.applicationId(), installed.sophistication());
        for (var requirement : generation.productRequirements().entrySet())
            knowledge = knowledge.learn("empire", requirement.getKey(), requirement.getValue());
        return knowledge;
    }

    private double value(Map<String, Double> amounts) {
        return amounts.entrySet().stream().mapToDouble(e -> e.getValue() * MarketProcessor.basePricePerKg(e.getKey())).sum();
    }
    private double sum(Map<String, Double> amounts) { return amounts.values().stream().mapToDouble(Double::doubleValue).sum(); }
    private String number(double value) { return String.format(Locale.ROOT, "%.2f", value); }
}
