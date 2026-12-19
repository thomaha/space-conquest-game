package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HouseholdGoodsRecipeTest {
    @Test void consumerGoodsManufacturingUsesBalancedElectricityPerBatch() {
        var recipe = IndustryRecipeCatalog.find("consumer_goods_mfg");

        assertEquals(6000, recipe.work().energyKwhPerBatch(), 1e-9);
        assertEquals(250, recipe.powerDrawKw(), 1e-9);
    }

    @Test void refurbishmentResidueProducesPaidLocalScrapThroughTheSortingFacility() throws Exception {
        String app = "consumer_goods_scrap_sorting";
        var initial = world(app);
        var facility = initial.industrialFacilities().getFirst();
        var staffed = new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(),
                facility.ownerEntityId(), facility.ownershipType(), facility.tier(), 100,
                facility.workerProfessionId(), facility.isUndergoingExpansion(), facility.expansionProgress(),
                facility.productionEquipment());
        initial = initial.withIndustrialFacilities(List.of(staffed));
        var result = execute(initial, app, 100);
        var account = result.industryAccounts().getFirst();
        assertEquals(250, account.producedKg().get("steel_scrap"), 1e-7);
        assertEquals(80, account.producedKg().get("aluminum_scrap"), 1e-7);
        assertEquals(49, account.producedKg().get("copper_scrap"), 1e-7);
        assertEquals(102, account.producedKg().get("glass_cullet"), 1e-7);
        assertEquals(519, account.producedKg().get("consumer_goods_dismantling_residue"), 1e-5);
        assertTrue(account.inputCostsCredits() > 0);
        assertEquals(500, result.productionEnergyKwh().get("earth"), 1e-7);
    }

    @Test void discardedLuxuryGoodsProducePaidLocalPreciousAndStructuralScrap() throws Exception {
        String app = "luxury_goods_scrap_sorting";
        var initial = world(app);
        var facility = initial.industrialFacilities().getFirst();
        var staffed = new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(),
                facility.ownerEntityId(), facility.ownershipType(), facility.tier(), 100,
                facility.workerProfessionId(), facility.isUndergoingExpansion(), facility.expansionProgress(),
                facility.productionEquipment());
        initial = initial.withIndustrialFacilities(List.of(staffed));
        var result = execute(initial, app, 100);
        var account = result.industryAccounts().getFirst();
        assertEquals(156, account.producedKg().get("steel_scrap"), 1e-7);
        assertEquals(50, account.producedKg().get("aluminum_scrap"), 1e-7);
        assertEquals(154, account.producedKg().get("copper_scrap"), 1e-7);
        assertEquals(4, account.producedKg().get("gold_silver_scrap"), 1e-7);
        assertEquals(635, account.producedKg().get("luxury_goods_dismantling_residue"), 1e-7);
        assertTrue(account.inputCostsCredits() > 0);
        assertEquals(500, result.productionEnergyKwh().get("earth"), 1e-7);
    }

    @Test void collectedNdFeBAssembliesArePaidAndPreparedForTheExistingMagnetRecycler() throws Exception {
        String app = "household_ndfeb_magnet_preparation";
        var initial = world(app);
        var facility = initial.industrialFacilities().getFirst();
        var staffed = new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(),
                facility.ownerEntityId(), facility.ownershipType(), facility.tier(), 100,
                facility.workerProfessionId(), facility.isUndergoingExpansion(), facility.expansionProgress(),
                facility.productionEquipment());
        initial = initial.withIndustrialFacilities(List.of(staffed));
        var result = execute(initial, app, 100);
        var account = result.industryAccounts().getFirst();
        assertEquals(980, account.producedKg().get("sorted_ndfeb_scrap"), 1e-7);
        assertEquals(20, account.producedKg().get("household_ndfeb_preparation_residue"), 1e-7);
        assertTrue(account.inputCostsCredits() > 0);
        assertEquals(500, result.productionEnergyKwh().get("earth"), 1e-7);
    }

    @Test void luxuryGoodsUsesMagnetComponentOnlyWhenAllOptionalInputsAreLocallyAvailable() throws Exception {
        String app = "luxury_goods_mfg";
        var initial = world(app);
        var recipe = IndustryRecipeCatalog.find(app);
        var option = recipe.inputOptions().stream().filter(value -> value.id().equals("ndfeb_magnet_component"))
                .findFirst().orElseThrow();
        var hub = initial.commercialHubs().getFirst();
        var orders = new TreeMap<>(hub.activeOrders());
        option.materialsKg().forEach((id, kg) -> {
            var old = orders.get(id);
            orders.put(id, new MarketOrder(id, kg * 10, old == null ? 0 : old.demandKg(), 1, 0));
        });
        // Keep the default mixed-REE bill unavailable so the test isolates whether
        // the data-defined magnet bill is selected when its inputs are locally stocked.
        var legacyRareEarths = orders.get("refined_rare_earths");
        orders.put("refined_rare_earths", new MarketOrder("refined_rare_earths", 0,
                legacyRareEarths == null ? 0 : legacyRareEarths.demandKg(), 1, 0));
        double stored = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        initial = initial.withCommercialHubs(List.of(hub.withInventory(0, stored, orders)));
        var stock = MaterialGradePolicy.marketStock(initial.commercialHubs().getFirst());
        option.materialsKg().forEach((id, kg) -> assertTrue(stock.get(id).availableKg() >= kg, id));
        var plan = MaterialGradePolicy.planMarketInputs(option.materialsKg(), 1, stock, MaterialGradePolicy.catalog());
        assertEquals(1, plan.batches(), plan.toString());
        var selected = IndustryRecipeCatalog.selectAvailableInputOption(recipe, initial.commercialHubs().getFirst());
        assertTrue(selected.inputsKg().containsKey("ndfeb_magnets"), selected.inputsKg().toString());
        assertTrue(selected.outputAssays().get("luxury_goods").massPercent().containsKey("Dy"));
        var result = execute(initial, app);
        assertEquals(880, result.industryAccounts().getFirst().producedKg().get("luxury_goods"), 1e-6);
    }

    @Test void luxuryGoodsCanUseFerriteMagnetsWithoutRareEarthInputs() throws Exception {
        String app = "luxury_goods_mfg";
        var recipe = IndustryRecipeCatalog.find(app);
        var option = recipe.inputOptions().stream().filter(value -> value.id().equals("ferrite_magnet_component"))
                .findFirst().orElseThrow();
        assertEquals(4_000, option.materialsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertEquals(30, option.materialsKg().get("ferrite_magnets"), 1e-9);
        for (String rareEarthInput : List.of("refined_rare_earths", "refined_lanthanum", "refined_cerium", "ndfeb_magnets"))
            assertFalse(option.materialsKg().containsKey(rareEarthInput), rareEarthInput);

        var initial = world(app);
        var hub = initial.commercialHubs().getFirst();
        var orders = new TreeMap<>(hub.activeOrders());
        option.materialsKg().forEach((id, kg) -> {
            var old = orders.get(id);
            orders.put(id, new MarketOrder(id, kg * 10, old == null ? 0 : old.demandKg(), 1, 0));
        });
        for (String rareEarthInput : List.of("refined_rare_earths", "refined_lanthanum", "refined_cerium", "ndfeb_magnets")) {
            var old = orders.get(rareEarthInput);
            orders.put(rareEarthInput, new MarketOrder(rareEarthInput, 0,
                    old == null ? 0 : old.demandKg(), 1, 0));
        }
        double stored = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        initial = initial.withCommercialHubs(List.of(hub.withInventory(0, stored, orders)));
        var selected = IndustryRecipeCatalog.selectAvailableInputOption(recipe, initial.commercialHubs().getFirst());
        assertEquals(option.materialsKg(), selected.inputsKg());

        var inputElements = new TreeMap<String, Double>();
        option.materialsKg().forEach((id, kg) -> OreAssay.standard(id).elementsKg(kg)
                .forEach((element, amount) -> inputElements.merge(element, amount, Double::sum)));
        var outputElements = selected.outputAssays().get("luxury_goods").elementsKg(4_000);
        var elements = new HashSet<>(inputElements.keySet());
        elements.addAll(outputElements.keySet());
        elements.forEach(element -> assertEquals(inputElements.getOrDefault(element, 0.0),
                outputElements.getOrDefault(element, 0.0), 1e-6, element));
        assertEquals(880, execute(initial, app).industryAccounts().getFirst()
                .producedKg().get("luxury_goods"), 1e-6);
    }

    @Test void consumerGoodsCanUseFerriteMagnetsForAppliancesWithoutRareEarthInputs() throws Exception {
        String app = "consumer_goods_mfg";
        var recipe = IndustryRecipeCatalog.find(app);
        var option = recipe.inputOptions().stream().filter(value -> value.id().equals("ferrite_appliances"))
                .findFirst().orElseThrow();
        assertEquals(1000, option.materialsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertEquals(1, option.materialsKg().get("ferrite_magnets"), 1e-9);
        for (String rareEarthInput : List.of("refined_rare_earths", "refined_lanthanum", "refined_cerium", "ndfeb_magnets"))
            assertFalse(option.materialsKg().containsKey(rareEarthInput), rareEarthInput);

        var materialById = DataModelLoader.loadMaterials().stream()
                .collect(java.util.stream.Collectors.toMap(Material::id, material -> material));
        var inputElements = new TreeMap<String, Double>();
        option.materialsKg().forEach((id, kg) -> materialById.get(id).composition().forEach((element, percent) ->
                inputElements.merge(element, kg * percent / 100, Double::sum)));
        var assay = option.outputAssays().get("consumer_goods");
        assertNotNull(assay);
        var outputElements = new TreeMap<String, Double>();
        assay.forEach((element, percent) -> outputElements.put(element, 1000 * percent / 100));
        var elements = new HashSet<>(inputElements.keySet());
        elements.addAll(outputElements.keySet());
        elements.forEach(element -> assertEquals(inputElements.getOrDefault(element, 0.0),
                outputElements.getOrDefault(element, 0.0), 1e-6, element));

        var initial = world(app);
        var hub = initial.commercialHubs().getFirst();
        var orders = new TreeMap<>(hub.activeOrders());
        recipe.inputOptions().forEach(candidate -> candidate.materialsKg().forEach((id, kg) -> {
            var old = orders.get(id);
            double supply = option.materialsKg().containsKey(id) ? kg * 10 : 0;
            if (id.equals("bio_polymers")) supply = 399;
            orders.put(id, new MarketOrder(id, supply, old == null ? 0 : old.demandKg(), 1, 0));
        }));
        recipe.inputOptions().stream().flatMap(candidate -> candidate.materialsKg().keySet().stream())
                .distinct().forEach(id -> {
                    var old = orders.get(id);
                    orders.put(id, new MarketOrder(id, option.materialsKg().getOrDefault(id, 0.0),
                            old == null ? 0 : old.demandKg(), 1, 0));
                });
        double stored = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        initial = initial.withCommercialHubs(List.of(hub.withInventory(0, stored, orders)));
        var selected = IndustryRecipeCatalog.selectAvailableInputOption(recipe, initial.commercialHubs().getFirst());
        assertEquals(option.materialsKg(), selected.inputsKg());
        assertEquals(option.materialsKg(), DevelopmentKnowledge.definition(app).generation(1).recipe()
                .inputOptions().stream().filter(candidate -> candidate.id().equals(option.id())).findFirst()
                .orElseThrow().materialsKg());
        var result = execute(initial, app);
        assertEquals(1000, result.industryAccounts().getFirst().producedKg().get("consumer_goods"), 1e-6);
    }

    @Test void preciousScrapRefiningProducesPaidGoldSilverAndRetainedResidue() throws Exception {
        String app = "gold_silver_scrap_refining";
        var initial = world(app);
        var facility = initial.industrialFacilities().getFirst();
        var staffed = new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(),
                facility.ownerEntityId(), facility.ownershipType(), facility.tier(), 100,
                facility.workerProfessionId(), facility.isUndergoingExpansion(), facility.expansionProgress(),
                facility.productionEquipment());
        initial = initial.withIndustrialFacilities(List.of(staffed));
        var result = execute(initial, app, 100);
        var account = result.industryAccounts().getFirst();
        assertEquals(92, account.producedKg().get("gold"), 1e-7);
        assertEquals(858, account.producedKg().get("silver"), 1e-7);
        assertEquals(50, account.producedKg().get("gold_silver_refining_residue"), 1e-7);
        assertTrue(account.inputCostsCredits() > 0);
        assertEquals(1000, result.productionEnergyKwh().get("earth"), 1e-7);
    }

    @Test void householdBillsConserveEveryElementAndChargeActualPurchasedInputs() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : List.of("consumer_goods_mfg", "luxury_goods_mfg", "consumer_goods_refurbishment", "luxury_goods_refurbishment",
                "household_wastewater_treatment", "household_water_polishing", "household_sewage_containment")) {
            var recipe = IndustryRecipeCatalog.find(app);
            assertEquals(recipe, DevelopmentKnowledge.definition(app).generation(1).recipe());
            var initial = world(app);
            if (app.equals("luxury_goods_refurbishment")) {
                initial = withoutOpeningIndustryStock(initial);
            }
            var result = execute(initial, app);
            var account = result.industryAccounts().getFirst();
            var work = ProductionWork.quote(initial, initial.industrialFacilities().getFirst(), 10);
            var beforeHub = initial.commercialHubs().getFirst();
            var selectedRecipe = IndustryRecipeCatalog.selectAvailableInputOption(recipe,
                    beforeHub);
            var byproducts = recipe.infrastructure() == null ? Set.<String>of()
                    : Set.copyOf(recipe.infrastructure().byproductMaterialIds());
            String primaryOutput = recipe.outputsKg().keySet().stream()
                    .filter(id -> !byproducts.contains(id)).findFirst()
                    .orElseGet(() -> recipe.outputsKg().keySet().iterator().next());
            double actualBatches = account.producedKg().getOrDefault(primaryOutput, 0.0)
                    / recipe.outputsKg().get(primaryOutput);
            recipe.outputsKg().forEach((id, kg) -> assertEquals(
                    com.spaceconquest.engine.PhysicalUnitRounding.kilograms(kg * actualBatches),
                    account.producedKg().getOrDefault(id, 0.0),
                    1.0, app + "/" + id + ", produced=" + account.producedKg()
                            + ", batches=" + actualBatches + ", work=" + work));
            var in = new TreeMap<String, Double>(); var out = new TreeMap<String, Double>();
            selectedRecipe.inputsKg().forEach((id, kg) -> OreAssay.standard(id).elementsKg(kg * actualBatches)
                    .forEach((e, amount) -> in.merge(e, amount, Double::sum)));
            account.producedKg().forEach((id, kg) -> selectedRecipe.outputAssays()
                    .getOrDefault(id, OreAssay.standard(id)).elementsKg(kg)
                    .forEach((e, amount) -> out.merge(e, amount, Double::sum)));
            var elements = new HashSet<>(in.keySet()); elements.addAll(out.keySet());
            elements.forEach(e -> assertEquals(in.getOrDefault(e, 0.0), out.getOrDefault(e, 0.0), 1.0, app + "/" + e));
            assertEquals(recipe.work().energyKwhPerBatch() * actualBatches,
                    result.productionEnergyKwh().get("earth"), 2.0);
            assertTrue(account.operatingCashCredits() < initial.industryAccounts().getFirst().operatingCashCredits());
            recipe.inputsKg().forEach((id, kg) -> assertTrue(result.hubs().getFirst()
                    .activeOrders().get(id).supplyKg() <= beforeHub.activeOrders().get(id).supplyKg() + 1,
                    id + " market stock increased during consumption"));
        }
        var luxury = IndustryRecipeCatalog.find("luxury_goods_mfg");
        assertEquals(4_000, luxury.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertEquals(5, luxury.inputsKg().get("refined_rare_earths"), 1e-9);
        var magnetOption = luxury.inputOptions().stream().filter(option -> option.id().equals("ndfeb_magnet_component"))
                .findFirst().orElseThrow();
        assertEquals(5, magnetOption.materialsKg().get("ndfeb_magnets"), 1e-9);
        assertEquals(1.875, magnetOption.materialsKg().get("refined_lanthanum"), 1e-9);
        assertEquals(1.875, magnetOption.materialsKg().get("refined_cerium"), 1e-9);
        assertEquals(896.25, magnetOption.materialsKg().get("bio_polymers"), 1e-9);
    }

    @Test void basicContainmentRequiresPaidFiniteInputsAndStopsAtItsRetainedStorageLimit() throws Exception {
        String app = "household_sewage_containment"; String output = "contained_domestic_effluent";
        var recipe = IndustryRecipeCatalog.find(app); var state = world(app);
        double capacity = recipe.infrastructure().retainedOutputCapacityKg()
                * state.industrialFacilities().getFirst().productionEquipment().effectiveLines();
        var old = new IndustryAccount("factory", Map.of(output, capacity - 500_000), Map.of(), Map.of(),
                0, 0, 0, 0, 0, 0).withOperatingCash(1e9);
        state = state.withIndustryAccounts(List.of(old));
        var hub = state.commercialHubs().getFirst();
        var orders = new TreeMap<>(hub.activeOrders());
        var outputOrder = orders.get(output);
        orders.put(output, new MarketOrder(output, outputOrder.supplyKg(), 0, outputOrder.pricePerKg(),
                outputOrder.shortcomingScore(), outputOrder.oreInventory()));
        state = state.withCommercialHubs(List.of(hub.withInventory(state.turn(),
                hub.currentStoredWeightKg(), orders)));
        var result = execute(state, app); var account = result.industryAccounts().getFirst();
        assertEquals(500_000, account.producedKg().get(output), 1e-6,
                "stock=" + account.inputStockKg() + ", paid=" + account.paidWorkers()
                        + ", maintenance=" + account.maintenanceCoverageFraction()
                        + ", cash=" + account.operatingCashCredits());
        assertEquals(capacity, account.unsoldStockKg().get(output), 1e-6);
        assertEquals(250, result.productionEnergyKwh().get("earth"), 1e-6);
        assertEquals(500_000, account.inputStockKg().get("household_wastewater"), 1e-6);
        assertTrue(account.inputCostsCredits() > 0);
        var full = state.withIndustryAccounts(result.industryAccounts()).withCommercialHubs(result.hubs());
        assertEquals(0, FactoryOutputStorage.maximumBatches(full, full.industrialFacilities().getFirst(), recipe));
        assertTrue(execute(full, app).industryAccounts().getFirst().producedKg().isEmpty());
        var forecast = new com.spaceconquest.engine.market.MarketDemandProcessor().refresh(full, List.of()).getFirst();
        assertEquals(3, forecast.activeOrders().get("household_wastewater").demandKg(), 1,
                "the market keeps a small baseline stockpile order even when the plant has no capacity");
        assertEquals(0, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg("household_wastewater"));
    }

    @Test void domesticReuseRequiresBothStagesFiniteReagentsAndCompatibleFeed() throws Exception {
        var treatment = IndustryRecipeCatalog.find("household_wastewater_treatment");
        assertEquals(1100, treatment.work().energyKwhPerBatch(), 1e-9);
        assertFalse(treatment.outputsKg().containsKey("purified_water"));
        assertEquals(1_900_000, treatment.outputsKg().get("reclaimed_household_water"));
        assertEquals(1_980_000, IndustryRecipeCatalog.find("household_water_polishing").outputsKg().get("purified_water"));
        var apps = DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream()).toList();
        assertTrue(apps.stream().filter(a -> a.id().equals("household_water_polishing")).findFirst().orElseThrow()
                .requiredTechnologies().contains("household_wastewater_treatment"));
        for (String app : List.of("household_wastewater_treatment", "household_water_polishing")) {
            var recipe = IndustryRecipeCatalog.find(app);
            for (String missing : recipe.inputsKg().keySet()) {
                var initial = world(app); var hub = initial.commercialHubs().getFirst();
                var orders = new TreeMap<>(hub.activeOrders()); orders.remove(missing);
                initial = initial.withCommercialHubs(List.of(hub.withInventory(0,
                        orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
                assertTrue(execute(initial, app).industryAccounts().getFirst().producedKg().isEmpty(), app + "/" + missing);
            }
            var initial = world(app); var hub = initial.commercialHubs().getFirst();
            String feed = app.equals("household_water_polishing") ? "reclaimed_household_water" : "household_wastewater";
            var orders = new TreeMap<>(hub.activeOrders());
            orders.put(feed, orders.get(feed).withInventory(new OreInventory(List.of(
                    new OreLot(feed, "incompatible", 1000, new OreAssay(Map.of("Cu", 100.0)))))));
            initial = initial.withCommercialHubs(List.of(hub.withInventory(0, hub.currentStoredWeightKg(), orders)));
            assertTrue(execute(initial, app).industryAccounts().getFirst().producedKg().isEmpty());
        }
    }

    @Test void edibleHydroponicsCanUseTheDedicatedLowCostDisinfectedWaterGrade() throws Exception {
        for (String application : List.of("hydroponic_growth_arrays", "fully_automated_hydroponic_growth_arrays")) {
            var recipe = IndustryRecipeCatalog.find(application);
            assertTrue(recipe.inputsKg().getOrDefault("purified_water", 0.0) > 0, application);
            assertFalse(recipe.inputsKg().containsKey("reclaimed_household_water"), application);
            assertTrue(recipe.inputOptions().stream().noneMatch(option ->
                    option.materialsKg().containsKey("reclaimed_household_water")), application);
            assertTrue(recipe.inputOptions().stream().anyMatch(option ->
                    option.materialsKg().containsKey("hydroponic_reclaimed_water")), application);
            assertTrue(recipe.inputOptions().stream().anyMatch(option ->
                    option.materialsKg().containsKey("purified_water")), application);
        }

        var treatment = IndustryRecipeCatalog.find("hydroponic_reclaimed_water_treatment");
        assertEquals(600, treatment.work().energyKwhPerBatch(), 1e-9);
        assertEquals(2, treatment.workersPerBatch());
        assertTrue(treatment.outputsKg().containsKey("hydroponic_reclaimed_water"));
        var treated = execute(world(treatment.applicationId()), treatment.applicationId());
        double treatedKg = treated.industryAccounts().getFirst().producedKg()
                .get("hydroponic_reclaimed_water");
        assertTrue(treatedKg > 0 && treatedKg <= 1_980_000);
        assertEquals(600 * treatedKg / 1_980_000, treated.productionEnergyKwh().get("earth"), 1e-9);
        var treatmentApplication = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(application -> application.id().equals("hydroponic_reclaimed_water_treatment"))
                .findFirst().orElseThrow();
        assertTrue(treatmentApplication.requiredTechnologies().contains("household_wastewater_treatment"));

        var farm = IndustryRecipeCatalog.find("hydroponic_growth_arrays");
        var initial = world(farm.applicationId());
        var hub = initial.commercialHubs().getFirst();
        var orders = new TreeMap<>(hub.activeOrders());
        orders.remove("purified_water");
        orders.put("hydroponic_reclaimed_water", new MarketOrder("hydroponic_reclaimed_water",
                farm.inputsKg().get("purified_water"), 0, 0.6, 0));
        double weight = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        var suppliedHub = hub.withInventory(0, weight, orders);
        var selected = IndustryRecipeCatalog.selectAvailableInputOption(farm, suppliedHub);
        assertEquals(0, selected.inputsKg().getOrDefault("purified_water", 0.0), 1e-9);
        assertEquals(farm.inputsKg().get("purified_water"),
                selected.inputsKg().get("hydroponic_reclaimed_water"), 1e-9);
    }

    @Test void actualTreatedLotsSupplyAPaidPolishingRunWithFiniteRecovery() throws Exception {
        var first = execute(world("household_wastewater_treatment"), "household_wastewater_treatment");
        var producer = first.industryAccounts().getFirst();
        var treatedOrder = first.hubs().getFirst().activeOrders().get("reclaimed_household_water");
        double treatedAvailableKg = treatedOrder.supplyKg();
        assertTrue(producer.producedKg().getOrDefault("reclaimed_household_water", 0.0) >= treatedAvailableKg);
        var treated = treatedOrder.oreInventory().take("reclaimed_household_water", treatedAvailableKg,
                treatedOrder.supplyKg());
        assertEquals(treatedAvailableKg, treated.massKg("reclaimed_household_water"), 1e-9);
        var second = world("household_water_polishing"); var hub = second.commercialHubs().getFirst();
        var orders = new TreeMap<>(hub.activeOrders());
        orders.put("reclaimed_household_water", new MarketOrder("reclaimed_household_water", treatedAvailableKg,
                0, 1, 0, treated.take("reclaimed_household_water", treatedAvailableKg, treatedAvailableKg)));
        second = second.withCommercialHubs(List.of(hub.withInventory(0, treatedAvailableKg + 1, orders)));
        var result = execute(second, "household_water_polishing");
        assertEquals(treatedAvailableKg * .99,
                result.industryAccounts().getFirst().producedKg().get("purified_water"), 1e-7);
        assertEquals(treatedAvailableKg * .002, result.productionEnergyKwh().get("earth"), 1e-7);
        assertEquals(2000 - treatedAvailableKg / 1000,
                result.hubs().getFirst().activeOrders().get("activated_carbon").supplyKg(), 1e-7);
        assertTrue(result.industryAccounts().getFirst().inputCostsCredits() > 0);
    }

    @Test void actualDisinfectedReclaimedWaterSuppliesHydroponicProduction() throws Exception {
        String domesticTreatmentApp = "household_wastewater_treatment";
        double householdWaterKg = 2_500_000;
        var purchasedWater = new OreInventory(List.of(new OreLot("purified_water", "household:purchase",
                householdWaterKg, OreAssay.standard("purified_water"))));
        var generatedWastewater = com.spaceconquest.engine.economy.HouseholdWater.empty()
                .consumed(0, householdWaterKg, purchasedWater).wastewater();
        assertEquals(2_000_000, generatedWastewater.massKg("household_wastewater"), 1e-7);
        var domesticInput = world(domesticTreatmentApp);
        var domesticHub = domesticInput.commercialHubs().getFirst();
        var domesticOrders = new TreeMap<>(domesticHub.activeOrders());
        var wastewaterOrder = domesticOrders.get("household_wastewater");
        domesticOrders.put("household_wastewater", new MarketOrder("household_wastewater", 2_000_000,
                wastewaterOrder.demandKg(), wastewaterOrder.pricePerKg(), wastewaterOrder.shortcomingScore(),
                generatedWastewater));
        double domesticStock = domesticOrders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        domesticInput = domesticInput.withCommercialHubs(List.of(
                domesticHub.withInventory(0, domesticStock, domesticOrders)));
        var domesticTreatment = execute(domesticInput, domesticTreatmentApp);
        var reclaimedOrder = domesticTreatment.hubs().getFirst().activeOrders().get("reclaimed_household_water");
        double reclaimedKg = reclaimedOrder.supplyKg();
        assertTrue(reclaimedKg > 0);
        var actualReclaimedWater = reclaimedOrder.oreInventory().take("reclaimed_household_water",
                reclaimedKg, reclaimedKg);

        String treatmentApp = "hydroponic_reclaimed_water_treatment";
        var disinfectionInput = world(treatmentApp);
        var disinfectionHub = disinfectionInput.commercialHubs().getFirst();
        var disinfectionOrders = new TreeMap<>(disinfectionHub.activeOrders());
        disinfectionOrders.put("reclaimed_household_water", new MarketOrder("reclaimed_household_water",
                reclaimedKg, 0, reclaimedOrder.pricePerKg(), 0, actualReclaimedWater));
        double disinfectionStock = disinfectionOrders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        disinfectionInput = disinfectionInput.withCommercialHubs(List.of(
                disinfectionHub.withInventory(0, disinfectionStock, disinfectionOrders)));
        var disinfection = execute(disinfectionInput, treatmentApp);
        var producedWater = disinfection.hubs().getFirst().activeOrders().get("hydroponic_reclaimed_water");
        double availableKg = producedWater.supplyKg();
        assertTrue(availableKg >= 2000);
        assertEquals(availableKg, disinfection.industryAccounts().getFirst().producedKg()
                .getOrDefault("hydroponic_reclaimed_water", 0.0), 1e-7);
        assertTrue(disinfection.hubs().getFirst().activeOrders()
                .get("reclaimed_household_water").supplyKg() < reclaimedKg);
        var actualWater = producedWater.oreInventory().take("hydroponic_reclaimed_water", 2000, availableKg);

        String farmApp = "hydroponic_growth_arrays";
        var farm = world(farmApp);
        var hub = farm.commercialHubs().getFirst();
        var orders = new TreeMap<>(hub.activeOrders());
        orders.remove("purified_water");
        orders.put("hydroponic_reclaimed_water", new MarketOrder("hydroponic_reclaimed_water",
                2000, 0, 0.6, 0, actualWater));
        double stockKg = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        farm = farm.withCommercialHubs(List.of(hub.withInventory(0, stockKg, orders)));

        IndustryMarketProcessor.TurnResult production = null;
        double totalInputCosts = 0;
        for (int day = 0; day < IndustryRecipeCatalog.find(farmApp).farming().growingDays(); day++) {
            production = execute(farm, farmApp);
            totalInputCosts += production.industryAccounts().getFirst().inputCostsCredits();
            farm = farm.toBuilder().turn(farm.turn() + 1)
                    .empires(production.empires()).corporations(production.corporations())
                    .commercialHubs(production.hubs()).marketAccounts(production.marketAccounts())
                    .geologicalDeposits(production.deposits()).industryAccounts(production.industryAccounts())
                    .businessLedger(production.businessLedger()).build();
        }
        var producedFood = production.industryAccounts().getFirst();
        assertTrue(producedFood.producedKg().getOrDefault("food_matrix", 0.0) > 0);
        assertTrue(totalInputCosts > 0);
        assertTrue(production.hubs().getFirst().activeOrders()
                .get("hydroponic_reclaimed_water").supplyKg() < 2000);
        assertFalse(production.hubs().getFirst().activeOrders().containsKey("purified_water"));
    }

    @Test void ordinaryGoodsNeedNoRareEarthsAndLuxuryStopsWithoutItsPreciousComponents() throws Exception {
        var ordinary = IndustryRecipeCatalog.find("consumer_goods_mfg");
        assertFalse(ordinary.inputsKg().containsKey("refined_rare_earths"));
        assertFalse(ordinary.inputsKg().containsKey("gold"));
        assertTrue(execute(world(ordinary.applicationId()), ordinary.applicationId()).industryAccounts().getFirst()
                .producedKg().getOrDefault("consumer_goods", 0.0) > 0);
        var luxury = IndustryRecipeCatalog.find("luxury_goods_mfg");
        for (String missing : List.of("precious_metal_contacts", "refined_rare_earths", "gold", "silver")) {
            assertTrue(luxury.inputsKg().get(missing) > 0);
            var initial = world(luxury.applicationId()); var hub = initial.commercialHubs().getFirst();
            var orders = new HashMap<>(hub.activeOrders()); orders.remove(missing);
            initial = initial.withCommercialHubs(List.of(hub.withInventory(0,
                    orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
            assertEquals(0, execute(initial, luxury.applicationId()).industryAccounts().getFirst()
                    .producedKg().getOrDefault("luxury_goods", 0.0), 1e-6, missing);
        }
        assertTrue(OreAssay.standard("luxury_goods").massPercent().containsKey("Au"));
        assertTrue(OreAssay.standard("luxury_goods").massPercent().containsKey("Ag"));
        assertTrue(OreAssay.standard("luxury_goods").massPercent().containsKey("Nd"));
        for (String app : List.of("consumer_goods_refurbishment", "luxury_goods_refurbishment")) {
            var initial = world(app); var hub = initial.commercialHubs().getFirst();
            initial = initial.withCommercialHubs(List.of(hub.withInventory(0, 0, Map.of())));
            assertTrue(execute(initial, app).industryAccounts().getFirst().producedKg().isEmpty(),
                    "No refurbishment output without finite discarded goods");
            var altered = world(app); var original = altered.commercialHubs().getFirst();
            var orders = new TreeMap<>(original.activeOrders());
            var recipe = IndustryRecipeCatalog.find(app);
            String feed = recipe.assayProcess() == null
                    ? recipe.inputsKg().keySet().stream()
                            .filter(id -> id.startsWith("discarded_")).findFirst().orElseThrow()
                    : recipe.assayProcess().feedstock();
            orders.put(feed, new MarketOrder(feed, 1_000, 0, orders.get(feed).pricePerKg(), 0,
                    new OreInventory(List.of(new OreLot(feed, "incompatible:all-copper", 1_000,
                            new OreAssay(Map.of("Cu", 100.0)))))));
            altered = altered.withCommercialHubs(List.of(original.withInventory(0, 1_000, orders)));
            var result = execute(altered, app);
            if (app.equals("consumer_goods_refurbishment")) {
                var plan = AssayProcess.plan(recipe, altered.commercialHubs().getFirst());
                assertEquals(100, plan.outputsPerBatch().massKg("consumer_goods"), 1e-6);
                var recovered = plan.outputsPerBatch().elementsKg("consumer_goods", 100);
                assertTrue(recovered.entrySet().stream().filter(entry -> !entry.getKey().equals("Cu"))
                        .allMatch(entry -> entry.getValue() < 1e-5), recovered.toString());
                assertTrue(result.industryAccounts().getFirst().producedKg().getOrDefault("consumer_goods", 0.0) > 0);
            } else {
                assertTrue(result.industryAccounts().getFirst().producedKg().isEmpty(),
                        "Fixed luxury refurbishment must reject an incompatible feed assay");
            }
        }
    }

    @Test void timberGoodsProductionAndRefurbishmentPreserveTheChosenRouteAssay() throws Exception {
        var baseRecipe = IndustryRecipeCatalog.find("consumer_goods_mfg");
        var timberRoute = baseRecipe.inputOptions().stream()
                .filter(option -> option.id().equals("timber_furnishings")).findFirst().orElseThrow();
        var producing = withoutOpeningIndustryStock(world(baseRecipe.applicationId()));
        var producerHub = producing.commercialHubs().getFirst();
        var timberOrders = new TreeMap<String, MarketOrder>();
        timberOrders.put("consumer_goods", new MarketOrder("consumer_goods", 0, 1_000, 1, 0));
        timberRoute.materialsKg().forEach((id, kg) -> timberOrders.put(id,
                new MarketOrder(id, kg, 0, 1, 0)));
        producing = producing.withCommercialHubs(List.of(producerHub.withInventory(0,
                timberRoute.materialsKg().values().stream().mapToDouble(Double::doubleValue).sum(), timberOrders)));
        var generationRecipe = DevelopmentKnowledge.definition(baseRecipe.applicationId()).generation(1).recipe();
        assertEquals(timberRoute.materialsKg(), IndustryRecipeCatalog
                .selectAvailableInputOption(generationRecipe, producing.commercialHubs().getFirst()).inputsKg());

        var producedResult = execute(producing, baseRecipe.applicationId());
        var made = producedResult.industryAccounts().getFirst();
        assertTrue(made.producedKg().getOrDefault("consumer_goods", 0.0) > 0);
        var consumedGoodsOrder = producedResult.hubs().getFirst().activeOrders().get("consumer_goods");
        var totalGoodsInventory = made.oreInventory().plus(consumedGoodsOrder.oreInventory());
        var madeAssay = totalGoodsInventory.assay("consumer_goods", made.producedKg().get("consumer_goods"));
        assertAssayEquals(new OreAssay(timberRoute.outputAssays().get("consumer_goods")), madeAssay,
                made.producedKg().get("consumer_goods"), "actual=" + madeAssay.massPercent()
                        + ", outputOre=" + made.oreInventory().lots()
                        + ", marketOre=" + consumedGoodsOrder.oreInventory().lots());

        var refurbishment = withoutOpeningIndustryStock(world("consumer_goods_refurbishment"));
        var refurbHub = refurbishment.commercialHubs().getFirst();
        var refurbishmentOrders = new TreeMap<>(refurbHub.activeOrders());
        refurbishmentOrders.put("consumer_goods", new MarketOrder("consumer_goods", 0, 100, 1, 0));
        refurbishmentOrders.put("discarded_consumer_goods", new MarketOrder("discarded_consumer_goods", 0, 0, 1, 0));
        var discarded = new MarketOrder("discarded_consumer_goods", 1_000, 0, 1, 0,
                new OreInventory(List.of(new OreLot("discarded_consumer_goods", "timber-goods", 1_000, madeAssay))));
        refurbishmentOrders.put("discarded_consumer_goods", discarded);
        refurbishment = refurbishment.withCommercialHubs(List.of(refurbHub.withInventory(0, 1_000,
                refurbishmentOrders)));
        var refurbishmentPlan = AssayProcess.plan(IndustryRecipeCatalog.find("consumer_goods_refurbishment"),
                refurbishment.commercialHubs().getFirst());
        assertAssayEquals(madeAssay, refurbishmentPlan.outputsPerBatch().assay("consumer_goods", 100), 100,
                "direct refurbishment plan");
        var refurbishedResult = execute(refurbishment, "consumer_goods_refurbishment");
        var refurbished = refurbishedResult.industryAccounts().getFirst();
        assertEquals(100, refurbished.producedKg().get("consumer_goods"), 1e-6);
        var refurbishedHubOrder = refurbishedResult.hubs().getFirst().activeOrders().get("consumer_goods");
        var refurbishedInventory = refurbished.oreInventory().plus(refurbishedHubOrder.oreInventory());
        var refurbishedAssay = refurbishedInventory.assay("consumer_goods", 100);
        assertAssayEquals(madeAssay, refurbishedAssay, refurbished.producedKg().get("consumer_goods"), "refurbished");
    }

    @Test void solarApplianceRouteUsesOptionalPanelStockAndPreservesOutputMass() {
        var recipe = IndustryRecipeCatalog.find("consumer_goods_mfg");
        var solarRoute = recipe.inputOptions().stream()
                .filter(option -> option.id().equals("solar_appliances")).findFirst().orElseThrow();

        assertEquals(2.0, solarRoute.materialsKg().get("photovoltaic_panel_stock"));
        assertEquals(398.0, solarRoute.materialsKg().get("bio_polymers"));
        assertEquals(1000.0, solarRoute.materialsKg().values().stream().mapToDouble(Double::doubleValue).sum());
        assertEquals(100.0, solarRoute.outputAssays().get("consumer_goods").values()
                .stream().mapToDouble(Double::doubleValue).sum(), 1e-8);
        assertEquals("polymer_furnishings", recipe.defaultInputOptionId());
    }

    @Test void solarApplianceRouteConsumesPanelsWhenItsBillIsAvailable() throws Exception {
        var recipe = IndustryRecipeCatalog.find("consumer_goods_mfg");
        var solarRoute = recipe.inputOptions().stream()
                .filter(option -> option.id().equals("solar_appliances")).findFirst().orElseThrow();
        var initial = world(recipe.applicationId());
        var hub = initial.commercialHubs().getFirst();
        var orders = new TreeMap<>(hub.activeOrders());
        recipe.inputOptions().forEach(option -> option.materialsKg().keySet().forEach(material -> {
            var old = orders.get(material);
            orders.put(material, new MarketOrder(material, 0, old == null ? 0 : old.demandKg(), 1, 0));
        }));
        solarRoute.materialsKg().forEach((material, kg) -> orders.put(material,
                new MarketOrder(material, kg, orders.get(material).demandKg(), 1, 0)));
        double weight = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        initial = initial.withCommercialHubs(List.of(hub.withInventory(0, weight, orders)));

        var result = execute(initial, recipe.applicationId());

        assertTrue(result.industryAccounts().getFirst().producedKg().getOrDefault("consumer_goods", 0.0) > 0);
        assertEquals(0.0, result.hubs().getFirst().activeOrders().get("photovoltaic_panel_stock").supplyKg(), 1e-8);
    }

    private void assertAssayEquals(OreAssay expected, OreAssay actual, double outputKg, String context) {
        expected.massPercent().forEach((element, percent) ->
                assertEquals(percent, actual.massPercent().get(element), 100.0 / Math.max(1, outputKg),
                        element + "/" + context));
    }

    private GameState world(String app) throws Exception {
        var recipe = IndustryRecipeCatalog.find(app);
        var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, Math.max(1, kg), 0, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        var known = new ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(t -> { known.add(t.id()); t.applications().forEach(a -> known.add(a.id())); });
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0,
                List.of("sol"), List.of(), Map.of(), known, List.of());
        int openingWorkers = 10;
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", app, "owner",
                IndustrialFacility.PUBLIC_STATE, 1, openingWorkers, "industrial_worker", false, 0));
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .industrialFacilities(List.of(facility)).commercialHubs(List.of(new CommercialHub("hub", "earth", 0,
                        1e9, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders)))
                .industryAccounts(List.of(new IndustryAccount("factory", Map.of(), recipe.outputsKg(), Map.of(),
                        0, 0, 0, 0, 0, 0).withOperatingCash(1e9)))
                .businessLedger(com.spaceconquest.engine.economy.BusinessLedger.empty()
                        .withServiceDeliveryRecord("earth", com.spaceconquest.engine.economy.ServiceDeliveryRecord
                                .empty("earth").settleAgainstRequirement(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)))
                .marketAccounts(List.of(new MarketAccount("hub", 0))).facilityMarketHubIds(Map.of("factory", "hub")).build();
    }

    private GameState withoutOpeningIndustryStock(GameState state) {
        var previous = state.industryAccounts().getFirst();
        var account = new IndustryAccount(previous.facilityId(), Map.of(), Map.of(), Map.of(),
                0, 0, 0, 0, 0, 0).withOperatingCash(previous.operatingCashCredits());
        return state.withIndustryAccounts(List.of(account));
    }

    private IndustryMarketProcessor.TurnResult execute(GameState state, String app) {
        return execute(state, app, 10);
    }

    private IndustryMarketProcessor.TurnResult execute(GameState state, String app, int workers) {
        var processor = new IndustryMarketProcessor();
        int actualWorkers = workers;
        var staffing = Map.of("factory", actualWorkers);
        var openingRestock = processor.replenishInputs(state, staffing, null);
        var stockedState = state.toBuilder().empires(openingRestock.empires())
                .corporations(openingRestock.corporations()).commercialHubs(openingRestock.hubs())
                .marketAccounts(openingRestock.marketAccounts()).geologicalDeposits(openingRestock.deposits())
                .wildResourceStocks(openingRestock.wildResourceStocks())
                .industryAccounts(openingRestock.industryAccounts()).businessLedger(openingRestock.businessLedger()).build();
        var production = processor.process(stockedState, staffing, Map.of(), staffing,
                Map.of("factory", new ProductionWork.EnergyBudget(
                        IndustryRecipeCatalog.find(app).work().energyKwhPerBatch(), 0)));
        double openingInputCost = openingRestock.industryAccounts().stream()
                .filter(account -> account.facilityId().equals("factory"))
                .mapToDouble(IndustryAccount::inputCostsCredits).findFirst().orElse(0.0);
        var accounts = production.industryAccounts().stream().map(account -> account.facilityId().equals("factory")
                ? account.withInputRestock(account.inputStockKg(), openingInputCost) : account).toList();
        return new IndustryMarketProcessor.TurnResult(production.empires(), production.corporations(),
                production.hubs(), production.marketAccounts(), production.deposits(), accounts,
                production.wildResourceStocks(), production.imperialReceipts(), production.imperialExpenses(),
                production.productionEnergyKwh(), production.productionPlantSales(), production.businessLedger(),
                production.supplierPayments(), production.contractPayments(), production.escrowRefunds());
    }
}
