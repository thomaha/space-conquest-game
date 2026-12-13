package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MetalApplicationDataTest {
    @Test void everyNaturallySourcedRefinedMaterialHasADeclaredProductionPath() throws Exception {
        var materials = DataModelLoader.loadMaterials();
        var recipes = IndustryRecipeCatalog.allDefinedRecipes();
        var reachable = new HashSet<String>();
        materials.stream().filter(Material::foundInNature).map(Material::id).forEach(reachable::add);
        boolean changed;
        do {
            changed = false;
            for (var recipe : recipes) if (reachable.containsAll(recipe.inputsKg().keySet()))
                changed |= reachable.addAll(recipe.outputsKg().keySet());
        } while (changed);
        var unreachable = materials.stream().filter(m -> m.id().startsWith("refined_") && !reachable.contains(m.id()))
                .map(Material::id).sorted().toList();
        assertTrue(unreachable.isEmpty(), "Refined materials without a natural-feed production path: " + unreachable);
    }

    @Test void extractionDefinitionsAllBelongToResearchableApplications() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream().flatMap(t -> t.applications().stream()).toList();
        for (var recipe : IndustryRecipeCatalog.all()) if (recipe.extractsDeposit()) {
            var application = applications.stream().filter(a -> a.id().equals(recipe.applicationId())).findFirst().orElseThrow();
            assertEquals(application.productionRecipe(), recipe);
            assertNotNull(recipe.factory()); assertNotNull(recipe.work());
            assertNotNull(application.operatingReserve());
            assertTrue(recipe.inputSources().stream().anyMatch(i -> i.source() == ProcessInput.Source.DEPOSIT));
        }
    }

    @Test void metallurgicalRecipesConserveTheirDeclaredElementsIncludingRealRetainedResidue() throws Exception {
        var technologies = DataModelLoader.loadTechnologies();
        var knowledge = new ArrayList<String>();
        technologies.forEach(t -> { knowledge.add(t.id()); t.applications().forEach(a -> knowledge.add(a.id())); });
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0, List.of(), List.of(), Map.of(), knowledge, List.of());
        var state = GameState.builder().empires(List.of(owner)).build();
        var checks = new ArrayList<org.junit.jupiter.api.function.Executable>();
        for (var recipe : IndustryRecipeCatalog.all()) {
            if (recipe.factory() == null || !recipe.factory().marketOrientations().contains("METALLURGY")) continue;
            var input = new TreeMap<String, Double>(); var output = new TreeMap<String, Double>();
            if (recipe.refineryProcess() != null) {
                var work = ProductionWork.initialEquipment(recipe.applicationId());
                var facility = new IndustrialFacility("unit", "body", recipe.applicationId(), "owner", IndustrialFacility.PUBLIC_STATE,
                        recipe.minTier(), work.referenceOperators(), work.operatorProfession(), false, 0);
                var plan = RefineryProcess.plan(state, facility, RefineryState.empty());
                input.putAll(plan.intakePerBatch().elementsKg());
                plan.recipe().outputsKg().forEach((id, kg) -> elements(output, id, kg));
                plan.residuePerBatch().elementsKg().forEach((e, kg) -> output.merge(e, kg, Double::sum));
            } else if (recipe.assayProcess() != null) {
                var orders = new TreeMap<String, MarketOrder>();
                recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
                recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                        ? new MarketOrder(id, 0, kg, 1, 0)
                        : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                                old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
                var hub = new CommercialHub("hub", "body", 0, 1e12,
                        1e12, 10, orders);
                var plan = AssayProcess.plan(recipe, hub);
                for (var source : plan.recipe().inputSources()) elements(input, source.materialId(), source.kgPerBatch());
                plan.outputsPerBatch().lots().forEach(lot -> lot.assay().elementsKg(lot.massKg())
                        .forEach((element, kg) -> output.merge(element, kg, Double::sum)));
            } else {
                recipe.inputSources().forEach(i -> elements(input, i.materialId(), i.kgPerBatch()));
                recipe.outputsKg().forEach((id, kg) -> elements(output, id, kg));
            }
            var elements = new TreeSet<>(input.keySet()); elements.addAll(output.keySet());
            for (String element : elements) checks.add(() -> assertEquals(input.getOrDefault(element, 0.0), output.getOrDefault(element, 0.0),
                    Math.max(1e-5, Math.abs(input.getOrDefault(element, 0.0)) * 1e-10),
                    recipe.applicationId() + " changes " + element));
        }
        assertAll("Metallurgical elemental conservation", checks);
    }

    @Test void nuclearSeparationRetainsTheMassThatUsedToDisappear() {
        for (String id : List.of("uranium_refining", "thorium_refining")) {
            var recipe = IndustryRecipeCatalog.find(id);
            assertNotNull(recipe.assayProcess(), id);
            var orders = new TreeMap<String, MarketOrder>();
            recipe.inputsKg().forEach((material, kg) -> orders.put(material,
                    new MarketOrder(material, kg, 0, 1, 0)));
            recipe.outputsKg().forEach((material, kg) -> orders.put(material,
                    new MarketOrder(material, 0, kg, 1, 0)));
            var hub = new CommercialHub("hub", "body", 0, 1e12,
                    recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 10, orders);
            var plan = AssayProcess.plan(recipe, hub);
            assertNotNull(plan, id);
            assertEquals(recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                    plan.outputsPerBatch().lots().stream().mapToDouble(OreLot::massKg).sum(), 1e-6, id);
            assertTrue(plan.recipe().outputsKg().get(recipe.assayProcess().residue()) > 0, id);
        }
    }

    private void elements(Map<String, Double> elements, String material, double mass) {
        try {
            var definition = DataModelLoader.loadMaterials().stream().filter(m -> m.id().equals(material)).findFirst().orElseThrow();
            definition.composition().forEach((element, percent) -> elements.merge(element, mass * percent / 100, Double::sum));
        } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
    }
}
