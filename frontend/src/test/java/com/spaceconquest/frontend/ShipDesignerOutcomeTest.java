package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.CommandQueue;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.TechnicalApplication;
import com.spaceconquest.engine.ship.CombatModuleCatalog;
import com.spaceconquest.engine.ship.ShipPowerProfile;
import com.spaceconquest.engine.ship.ShipBlueprintFactory;
import com.spaceconquest.engine.ship.ChemicalFreighterCatalog;
import com.spaceconquest.engine.ship.ShipComponentCatalog;
import com.spaceconquest.engine.ship.ShipDesignSpecification;
import com.spaceconquest.engine.ship.ShipRole;
import com.spaceconquest.engine.technology.ApplicationOptimization;
import com.spaceconquest.engine.technology.ResearchVarianceResult;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;
import javafx.scene.layout.GridPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class ShipDesignerOutcomeTest {
    @Test void armorSelectorHidesProductsWithoutResearchedProductionApplications() throws Exception {
        onFxThread(() -> {
            var owner = new Empire("unresearched", "Unresearched", "human", "Individualist", 0, 0,
                    List.of(), List.of(), Map.of(), List.of(), List.of());
            var selector = ShipDesignerView.armorMaterialChoice(GameState.builder().empires(List.of(owner)).build(), owner.id());
            assertEquals(List.of(com.spaceconquest.engine.ArmorRating.defaultMaterialId()), selector.getItems());
        });
    }

    @Test void armorSelectorShowsTi64GradesOnlyThroughResearchedApplication() throws Exception {
        var known = com.spaceconquest.engine.DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> java.util.stream.Stream.concat(java.util.stream.Stream.of(technology.id()),
                        technology.applications().stream().map(TechnicalApplication::id)))
                .filter(id -> !id.matches("titanium_6al4v_armor_plate_forming_l(?:[2-9]|10)"))
                .toList();
        var gradeOneOwner = new Empire("grade-one", "Grade one", "human", "Individualist", 0, 0,
                List.of(), List.of(), Map.of(), known, List.of());
        var gradeTwoOwner = new Empire("grade-two", "Grade two", "human", "Individualist", 0, 0,
                List.of(), List.of(), Map.of(), java.util.stream.Stream.concat(known.stream(),
                        java.util.stream.Stream.of("titanium_6al4v_armor_plate_forming_l2")).toList(), List.of());
        onFxThread(() -> {
            var gradeOne = ShipDesignerView.armorMaterialChoice(GameState.builder().empires(List.of(gradeOneOwner)).build(), gradeOneOwner.id());
            var gradeTwo = ShipDesignerView.armorMaterialChoice(GameState.builder().empires(List.of(gradeTwoOwner)).build(), gradeTwoOwner.id());
            assertTrue(gradeOne.getItems().contains("titanium_6al4v_armor_plate"));
            assertFalse(gradeOne.getItems().contains("titanium_6al4v_armor_plate_l2"));
            assertTrue(gradeTwo.getItems().contains("titanium_6al4v_armor_plate_l2"));
            assertFalse(gradeTwo.getItems().contains("titanium_6al4v_armor_plate_l3"));
        });
    }

    @Test void armorRatingPreviewTracksMaterialStrengthAndThickness() throws Exception {
        onFxThread(() -> {
            var material = ShipDesignerView.armorMaterialChoice();
            assertEquals(com.spaceconquest.engine.ArmorRating.knownMaterialIds(), material.getItems());
            assertEquals(24, material.getItems().size());
            assertTrue(material.getItems().contains("titanium_aluminide_armor_plate"));
            assertTrue(material.getItems().contains("titanium_6al4v_armor_plate"));
            assertTrue(material.getItems().contains("titanium_6al4v_armor_plate_l10"));
            assertTrue(material.getItems().contains("inconel_armor_plate"));
            assertTrue(material.getItems().contains("aluminum_copper_armor_plate"));
            assertTrue(material.getItems().contains("aluminum_lithium_2195_armor_plate"));
            material.setValue("steel_armor_plate");
            var thickness = new javafx.scene.control.Spinner<Double>(0.5, 20, 1, 0.5);
            var rating = ShipDesignerView.armorRatingLabel(material, thickness);
            assertTrue(rating.getText().contains("1.00 steel-equivalent cm"));
            assertTrue(rating.getText().contains("1.00× steel"));
            assertTrue(rating.getText().contains("kg/m²"));
            thickness.getValueFactory().setValue(2.0);
            assertTrue(rating.getText().contains("2.00 steel-equivalent cm"));
            material.setValue("titanium_aluminide_armor_plate");
            assertTrue(rating.getText().contains("2.67× steel"));
        });
    }
    @Test void thrustToMassPreviewReflectsArmorDrivenDryMassAndRatedLoad() throws Exception {
        onFxThread(() -> {
            var baseline = new com.spaceconquest.engine.ship.ShipDesignValidator.ValidationResult(
                    true, true, 1, 0, 10000, 2000, 5000, 100000, 1, List.of());
            var heavierArmor = new com.spaceconquest.engine.ship.ShipDesignValidator.ValidationResult(
                    true, true, 1, 0, 12000, 2000, 5000, 100000, 1, List.of());
            String baselineLabel = ShipDesignerView.thrustMassAccelerationSummary(baseline);
            String heavierLabel = ShipDesignerView.thrustMassAccelerationSummary(heavierArmor);
            assertTrue(baselineLabel.contains("10.000 m/s² dry"));
            assertTrue(baselineLabel.contains("5.882 m/s² at rated full cargo and fuel"));
            assertTrue(heavierLabel.contains("8.333 m/s² dry"));
            assertTrue(heavierLabel.contains("5.263 m/s² at rated full cargo and fuel"));
        });
    }
    @Test void combatPowerPreviewCountsEveryApplicationDefinedProjectileLaunch() throws Exception {
        onFxThread(() -> {
            try {
                var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
                var application = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.valueToTree(
                        CombatModuleCatalog.application(CombatModuleCatalog.MISSILE));
                var stats = (com.fasterxml.jackson.databind.node.ObjectNode) application.get("combatModule").get("operationalStats");
                stats.put("launchesPerRound", 3); stats.put("weaponSalvoKwh", 6);
                var weapon = mapper.treeToValue(application, TechnicalApplication.class).combatModule();
                var modules = List.of(weapon);
                var power = ShipPowerProfile.capture(modules);
                var method = ShipDesignerView.class.getDeclaredMethod("createPowerDemandBox", ShipPowerProfile.class, List.class, double.class);
                method.setAccessible(true);
                var box = (VBox) method.invoke(new ShipDesignerView(null), power, modules, 0.0);
                var combat = (javafx.scene.text.Text) box.lookup("#designer-combat-power");
                double expected = power.hotelKw() + 18 * 60;
                assertTrue(combat.getText().contains(String.format("%.1f kW", expected)), combat.getText());
                assertTrue(box.getChildren().stream().filter(javafx.scene.text.Text.class::isInstance)
                        .map(javafx.scene.text.Text.class::cast).anyMatch(text -> text.getText().contains("18.00 kWh of salvos")));
                assertEquals(1, CombatModuleCatalog.module(weapon.id()).operationalStats().get("launchesPerRound"));
            } catch (ReflectiveOperationException | java.io.IOException e) { throw new AssertionError(e); }
        });
    }
    @Test void chemicalFreighterPresetRegistersOnTickAndPreservesEquipmentWhenEditing() throws Exception {
        var owner = new Empire("empire", "Empire", "human", "Individualist", 1e6, 0,
                List.of(), List.of(), Map.of(), List.of("rocketry", "electricity", "solar_power", "industrial_production"), List.of());
        var initial = GameState.builder().empires(List.of(owner)).build();
        var queue = new CommandQueue();
        var ready = new java.util.concurrent.CompletableFuture<VBox>();
        onFxThread(() -> {
            var card = ChemicalFreighterDesignCard.create(initial, "empire", new HumanController(queue), new Label());
            var register = (Button) card.lookup("#register-chemical-freighter");
            register.disabledProperty().addListener((observable, old, disabled) -> { if (!disabled) ready.complete(card); });
            if (!register.isDisabled()) ready.complete(card);
        });
        var card = ready.get(10, TimeUnit.SECONDS);
        onFxThread(() -> {
            assertTrue(((Label) card.lookup("#chemical-freighter-preview")).getText().contains("120,000 kg"));
            ((Button) card.lookup("#register-chemical-freighter")).fire();
            assertTrue(initial.shipDesigns().isEmpty());
            assertEquals(1, queue.size());
        });
        var registered = queue.drainAndExecute(initial);
        assertEquals(ChemicalFreighterCatalog.modules("mod_chemical_rocket"), registered.shipDesigns().getFirst().equippedModuleIds());
        onFxThread(() -> {
            var view = view(queue, registered);
            button(content(view), "Edit design").fire();
            button(content(view), "Save blueprint changes").fire();
            var edited = queue.drainAndExecute(registered);
            assertEquals(registered.shipDesigns().getFirst().equippedModuleIds(), edited.shipDesigns().getFirst().equippedModuleIds());
            assertEquals(120000, edited.shipDesigns().getFirst().fuelCapacityKg());
            assertEquals(2500, edited.shipDesigns().getFirst().maxCargoMassKg());
        });
    }
    @BeforeAll
    static void initializeJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Toolkit already initialized by another view test.
        }
    }

    private GameState state(boolean research) {
        var empire = new Empire("empire", "Empire", "human", "Individualist", 100_000, 0,
                List.of(), List.of(), Map.of(), research ? List.of("rocketry", "rocket_engines") : List.of(), List.of());
        return GameState.builder().empires(List.of(empire)).build();
    }

    private ShipDesignerView view(CommandQueue queue, GameState state) {
        var view = new ShipDesignerView(null);
        view.setPlayerEmpireId("empire");
        view.setHumanController(new HumanController(queue));
        view.initializeAfterConstruction();
        view.updateData(state);
        view.show();
        return view;
    }

    private Button button(Parent parent, String text) {
        for (var node : parent.getChildrenUnmodifiable()) {
            if (node instanceof Button button && text.equals(button.getText())) return button;
            if (node instanceof Parent child) {
                Button found = button(child, text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private VBox content(ShipDesignerView view) {
        return (VBox) ((ScrollPane) view.getRoot().getChildren().get(2)).getContent();
    }

    private String feedback(ShipDesignerView view) {
        return ((Label) view.getRoot().getChildren().get(1)).getText();
    }

    private ComboBox<?> powerCombo(ShipDesignerView view) {
        var section = (VBox) content(view).getChildren().getFirst();
        var grid = section.getChildren().stream().filter(GridPane.class::isInstance)
                .map(GridPane.class::cast).findFirst().orElseThrow();
        return grid.getChildren().stream().filter(ComboBox.class::isInstance).map(node -> (ComboBox<?>) node)
                .filter(combo -> combo.getValue() instanceof ShipPowerOption).findFirst().orElseThrow();
    }

    private void onFxThread(Runnable assertions) throws Exception {
        var task = new FutureTask<Void>(() -> { assertions.run(); return null; });
        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }

    @Test
    void rejectedUnchangedEditIsNotConfirmedFromTheExistingBlueprint() throws Exception {
        onFxThread(() -> {
            var specification = new ShipDesignSpecification("blueprint", "Freighter", "empire", ShipRole.CARGO_TRANSPORT,
                    "steel", ShipComponentCatalog.workbenchModules("mod_chemical_rocket", false), "steel", 1);
            var blueprint = ShipBlueprintFactory.evaluate(state(true), specification).design();
            assertNotNull(blueprint);
            var initial = state(true).withShipDesigns(List.of(blueprint));
            var queue = new CommandQueue();
            var view = view(queue, initial);
            button(content(view), "Edit design").fire();
            button(content(view), "Save blueprint changes").fire();
            var lostResearch = state(false).withShipDesigns(List.of(blueprint));
            var rejected = queue.drainAndExecute(lostResearch);
            assertEquals(List.of(blueprint), rejected.shipDesigns());
            view.updateData(rejected);
            assertTrue(feedback(view).contains("were rejected"), feedback(view));
        });
    }

    @Test
    void pendingSubmissionWaitsForItsReceiptAndConfirmsRecomputedStats() throws Exception {
        onFxThread(() -> {
            var initial = state(true);
            var queue = new CommandQueue();
            var view = view(queue, initial);
            button(content(view), "Register blueprint design").fire();
            view.updateData(initial.toBuilder().turn(99).build());
            assertTrue(feedback(view).contains("queued"), feedback(view));
            var improvement = new ApplicationOptimization("empire", "rocket_engines", "PATH_A",
                    new ResearchVarianceResult(ResearchVarianceResult.OPTIMIZED_SUCCESS, 1.15, 1.20, 1));
            var changed = initial.toBuilder().applicationOptimizations(List.of(improvement)).build();
            var registered = queue.drainAndExecute(changed);
            assertEquals(690_000, registered.shipDesigns().getFirst().totalThrustN(), 0.001);
            view.updateData(registered);
            assertTrue(feedback(view).contains("is registered"), feedback(view));
        });
    }

    @Test
    void clearedSubmissionShowsCancellation() throws Exception {
        onFxThread(() -> {
            var initial = state(true);
            var queue = new CommandQueue();
            var view = view(queue, initial);
            button(content(view), "Register blueprint design").fire();
            queue.clear();
            view.updateData(initial);
            assertTrue(feedback(view).contains("was cancelled"), feedback(view));
            assertTrue(initial.shipDesigns().isEmpty());
        });
    }

    @Test
    void designerOffersEarlyPowerAndPreservesSelectedResearchedFissionPowerWhenEditing() throws Exception {
        onFxThread(() -> {
            var initial = state(true);
            var queue = new CommandQueue();
            var view = view(queue, initial);
            assertEquals(1, powerCombo(view).getItems().size());
            assertEquals(ShipComponentCatalog.CHEMICAL_GENERATOR_ID,
                    ((ShipPowerOption) powerCombo(view).getValue()).primaryId());
            var owner = initial.empires().getFirst();
            var researched = new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(),
                    owner.treasuryCredits(), owner.corporateTaxRate(), owner.controlledSystemIds(), owner.ministries(),
                    owner.systemGovernorAssignments(), List.of("rocketry", "nuclear_fission"), owner.activeShipDesignIds());
            var nuclear = initial.toBuilder().empires(List.of(researched)).build();
            view.updateData(nuclear);
            assertEquals(2, powerCombo(view).getItems().size());
            powerCombo(view).getSelectionModel().select(1);
            button(content(view), "Register blueprint design").fire();
            var registered = queue.drainAndExecute(nuclear);
            assertTrue(registered.shipDesigns().getFirst().equippedModuleIds()
                    .contains(ShipComponentCatalog.FISSION_REACTOR_ID));
            view.updateData(registered);
            button(content(view), "Edit design").fire();
            assertEquals(ShipComponentCatalog.FISSION_REACTOR_ID, ((ShipPowerOption) powerCombo(view).getValue()).primaryId());
        });
    }

    @Test void combinedSolarBackupIsStagedAndPreservedWhenEditing() throws Exception {
        onFxThread(() -> {
            for (boolean nuclear : List.of(false, true)) {
                var initial = state(true);
                var owner = initial.empires().getFirst();
                var technologies = new java.util.ArrayList<>(List.of("rocketry", "electricity", "solar_power"));
                if (nuclear) technologies.add("nuclear_fission");
                String backupId = nuclear ? ShipComponentCatalog.FISSION_REACTOR_ID : ShipComponentCatalog.CHEMICAL_GENERATOR_ID;
                var solarOwner = new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(),
                        owner.treasuryCredits(), owner.corporateTaxRate(), owner.controlledSystemIds(), owner.ministries(),
                        owner.systemGovernorAssignments(), technologies, owner.activeShipDesignIds());
                initial = initial.toBuilder().empires(List.of(solarOwner)).build();
                var queue = new CommandQueue();
                var view = view(queue, initial);
                var combo = powerCombo(view);
                assertEquals(nuclear ? 5 : 3, combo.getItems().size());
                int hybrid = -1;
                for (int i = 0; i < combo.getItems().size(); i++)
                    if (combo.getItems().get(i) instanceof ShipPowerOption option
                            && option.solarSupport() && option.primaryId().equals(backupId)) hybrid = i;
                assertTrue(hybrid >= 0);
                combo.getSelectionModel().select(hybrid);
                button(content(view), "Register blueprint design").fire();
                assertTrue(initial.shipDesigns().isEmpty(), "The view must stage rather than mutate state.");
                var registered = queue.drainAndExecute(initial);
                var design = registered.shipDesigns().getFirst();
                assertTrue(design.equippedModuleIds().containsAll(List.of(ShipComponentCatalog.SOLAR_ARRAY_ID,
                        backupId, nuclear ? ShipComponentCatalog.REACTOR_TANK_ID : ShipComponentCatalog.GENERATOR_TANK_ID)));
                assertEquals(120, design.powerProfile().solarKw());
                assertEquals(500, nuclear ? design.powerProfile().fissionKw() : design.powerProfile().chemicalKw());
                view.updateData(registered);
                button(content(view), "Edit design").fire();
                assertTrue(((ShipPowerOption) powerCombo(view).getValue()).solarSupport());
                button(content(view), "Save blueprint changes").fire();
                var edited = queue.drainAndExecute(registered);
                assertEquals(design.equippedModuleIds(), edited.shipDesigns().getFirst().equippedModuleIds());
            }
        });
    }
}
