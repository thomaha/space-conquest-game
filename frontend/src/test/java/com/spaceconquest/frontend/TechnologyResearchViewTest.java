package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.CommandQueue;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.*;
import com.spaceconquest.engine.technology.*;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.text.Text;
import org.junit.jupiter.api.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class TechnologyResearchViewTest {
    @BeforeAll static void start() throws Exception {
        var ready = new CountDownLatch(1);
        try { Platform.startup(ready::countDown); } catch (IllegalStateException running) { ready.countDown(); }
        assertTrue(ready.await(5, TimeUnit.SECONDS));
    }
    private void fx(Runnable action) throws Exception {
        var done = new CompletableFuture<Void>();
        Platform.runLater(() -> { try { action.run(); done.complete(null); } catch (Throwable failure) { done.completeExceptionally(failure); } });
        done.get(10, TimeUnit.SECONDS);
    }
    private void layout(TechnologyView view) {
        if (view.getRoot().getScene() == null) new javafx.scene.Scene(view.getRoot());
        view.getRoot().applyCss(); view.getRoot().layout();
    }
    private GameState world() {
        var empire = new Empire("owner", "Owner", "human", "Individualist", 100000, 0,
                List.of("sol"), List.of(), Map.of(), List.of("electricity", "solar_power"), List.of());
        var planet = new Planet("earth", "Earth", "", 1, 9.81, 1, 0, 12742, "terrestrial", "breathable", true, 1,
                List.of(), List.of(), List.of(new Population("human", Map.of(25, 20000L))));
        var economy = new SystemEconomy("sol", "owner", .2, .2, .2, .2, .2, 10000, 0, 1, 1, 1, 1, 1,
                10, 6, 15, 10, 20, 30, 25, 100, .1);
        var state = GameState.builder().empires(List.of(empire)).systemEconomies(List.of(economy))
                .solarSystems(List.of(new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "Yellow", List.of(planet), List.of()))).build();
        state = state.toBuilder().householdAccounts(new HouseholdEconomyProcessor().process(state, List.of()).householdAccounts()).build();
        assertEquals(6, ResearchWorkforce.capacity(state, empire));
        return state.withResearchProjects(List.of(new ResearchProject("active", "owner", "nuclear_fission", false, 17, 3000, 6, 1)));
    }
    @Test void progressRefreshKeepsTheAssignmentControlAndItsDraft() throws Exception {
        var state = world();
        var active = state.researchProjects().getFirst();
        var next = state.withResearchProjects(List.of(new ResearchProject(active.id(), active.empireId(),
                active.targetTechOrAppId(), active.isApplication(), 42, active.requiredPoints(),
                active.assignedScientists(), active.speedModifier())));
        fx(() -> {
            var view = new TechnologyView(null);
            view.setPlayerEmpireId("owner");
            view.updateData(state);
            view.show();
            layout(view);
            @SuppressWarnings("unchecked")
            var assignment = (Spinner<Integer>) view.getRoot().lookup("#research-assignment-active");
            var progress = (ProgressBar) view.getRoot().lookup("#research-progress-active");
            assignment.getValueFactory().setValue(50);
            view.updateData(next);
            assertSame(assignment, view.getRoot().lookup("#research-assignment-active"));
            assertEquals(50, assignment.getValue());
            assertSame(progress, view.getRoot().lookup("#research-progress-active"));
            assertEquals(42 / active.requiredPoints(), progress.getProgress(), 1e-9);
        });
    }

    @Test void fullyAssignedScientistsCanBeReducedPausedAndCancelledThroughQueuedControls() throws Exception {
        var state = world(); var queue = new CommandQueue();
        var catalog = DataModelLoader.loadTechnologies();
        var owner = state.empires().getFirst();
        var funding = ResearchFunding.quote(state, owner, DataModelLoader.loadRaces(), catalog, new ResearchProcessor());
        var estimate = ResearchFeedback.estimate(owner, state.researchProjects().getFirst(), catalog, funding);
        fx(() -> {
            var view = new TechnologyView(null); view.setPlayerEmpireId("owner"); view.setHumanController(new HumanController(queue));
            view.updateData(state); view.show(); layout(view);
            assertTrue(((Text) view.getRoot().lookup("#research-scientists")).getText().contains("Unassigned: 0"));
            assertEquals(LocalizationCatalog.format("ui.technology.workforce_productivity", funding.pointsPerScientist()),
                    ((Label) view.getRoot().lookup("#research-workforce-productivity")).getText());
            assertTrue(((Text) view.getRoot().lookup("#research-estimate-active")).getText()
                    .contains(LocalizationCatalog.format("ui.technology.days_remaining", estimate.daysRemaining())));
            @SuppressWarnings("unchecked") var spinner = (Spinner<Integer>) view.getRoot().lookup("#research-assignment-active");
            spinner.getValueFactory().setValue(50); ((Button) view.getRoot().lookup("#research-update-active")).fire();
            ((Button) view.getRoot().lookup("#research-pause-active")).fire();
            assertEquals(6, state.researchProjects().getFirst().assignedScientists(), "UI must only stage commands");
        });
        var paused = queue.drainAndExecute(state);
        assertEquals(0, paused.researchProjects().getFirst().assignedScientists()); assertEquals(17, paused.researchProjects().getFirst().accumulatedPoints());
        fx(() -> {
            var view = new TechnologyView(null); view.setPlayerEmpireId("owner"); view.setHumanController(new HumanController(queue));
            view.updateData(paused); view.show(); layout(view); ((Button) view.getRoot().lookup("#research-cancel-active")).fire();
            assertTrue(((Text) view.getRoot().lookup("#research-estimate-active")).getText().contains("Paused"));
        });
        assertTrue(queue.drainAndExecute(paused).researchProjects().isEmpty());
    }
    @Test void unsupportedSalvageIsDisabledAndTheSummaryUsesPaidStaffing() throws Exception {
        var state = world().toBuilder().householdAccounts(List.of()).build(); var queue = new CommandQueue();
        fx(() -> {
            var view = new TechnologyView(null); view.setPlayerEmpireId("owner"); view.setHumanController(new HumanController(queue));
            view.updateData(state); view.show(); layout(view);
            var salvage = (Button) view.getRoot().lookup("#research-salvage"); assertTrue(salvage.isDisabled()); salvage.fire();
            assertTrue(queue.isEmpty());
            assertTrue(((Text) view.getRoot().lookup("#research-scientists")).getText().contains("Funded scientists: 0"));
            assertNull(view.getRoot().lookup("#research-start-warp"));
            assertNull(view.getRoot().lookup("#research-start-laser_weapons"));
            assertNull(view.getRoot().lookup("#application-support-batteries"));
            assertNotNull(view.getRoot().lookup("#research-update-active"));        });
    }
    @Test void bankedInsightShowsCatalogApplicationNameAndKeepsOtherEmpiresHidden() throws Exception {
        var snapshot = world().withResearchInsights(List.of(
                new ResearchInsight("owner", "solar_power", 12.5),
                new ResearchInsight("other", "warp_drive", 8.0)));
        String solarName = DataModelLoaderUnchecked.catalog().stream().flatMap(technology -> technology.applications().stream())
                .filter(application -> application.id().equals("solar_power"))
                .map(TechnicalApplication::name).findFirst().orElseThrow();
        fx(() -> {
            var view = new TechnologyView(null); view.setPlayerEmpireId("owner");
            view.updateData(snapshot); view.show(); layout(view);
            var section = (javafx.scene.layout.VBox) view.getRoot().lookup("#research-insight-bank");
            var text = section.getChildren().stream().filter(Text.class::isInstance)
                    .map(Text.class::cast).map(Text::getText).toList();
            assertTrue(text.stream().anyMatch(line -> line.contains(solarName)
                    && line.contains("(solar_power)") && line.contains("12.5 research points")));
            assertTrue(text.stream().noneMatch(line -> line.contains("warp_drive")));
        });
    }
    @Test void pendingOutcomesAndMissingPrerequisitesExplainDisabledActionsWithoutQueuingCommands() throws Exception {
        var base = world().withResearchProjects(List.of());
        var completed = new ResearchProject("complete", "owner", "solar_power", true, 500, 500, 5, 1);
        var state = base.withApplicationOptimizations(ApplicationRefinement.completed(base.applicationOptimizations(), completed,
                new ResearchProcessor().rollBreakthrough(.1)));
        var queue = new CommandQueue();
        fx(() -> {
            var view = new TechnologyView(null); view.setPlayerEmpireId("owner"); view.setHumanController(new HumanController(queue));
            view.updateData(state); view.show(); layout(view);
            assertNull(view.getRoot().lookup("#research-start-solar_power"));
            assertNull(view.getRoot().lookup("#research-start-laser_weapons"));
            assertNotNull(view.getRoot().lookup("#research-pending-solar_power"));
            assertTrue(queue.isEmpty());            assertFalse(((Button) view.getRoot().lookup("#research-start-nuclear_fission")).isDisabled());
        });
    }
    @Test void storedChoicesStayHistoricalAndDeveloperInspectionIsReadOnlyAndOwnerFiltered() throws Exception {
        var original = new ResearchDecision(ResearchDecision.Actor.AI, "Power deficit when chosen.", "solar_power");
        var project = new ResearchProject("ai", "owner", "solar_power", true, 10, 500, 5, 1, original);
        var state = world().withResearchProjects(List.of(project));
        var other = new Empire("other", "Other", "human", "Individualist", 0, 0, List.of(), List.of(), Map.of(), List.of(), List.of());
        state = state.withEmpires(List.of(state.empires().getFirst(), other));
        state = ResearchHistory.record(state, new ResearchEvent(2, "owner", "ai", "solar_power", ResearchEvent.Kind.STARTED, original, null));
        state = ResearchHistory.record(state, new ResearchEvent(3, "other", null, "warp", ResearchEvent.Kind.COMPLETED,
                new ResearchDecision(ResearchDecision.Actor.SIMULATION, "Other empire secret.", null), null));
        final var snapshot = state; var queue = new CommandQueue();
        fx(() -> {
            var view = new TechnologyView(null); view.setPlayerEmpireId("owner"); view.setHumanController(new HumanController(queue));
            view.updateData(snapshot); view.show(); layout(view);
            assertTrue(((Text) view.getRoot().lookup("#research-reason-ai")).getText().contains("Power deficit when chosen"));
            assertTrue(((Text) view.getRoot().lookup("#research-context-ai")).getText().contains("no urgent shortage"));
            var history = (javafx.scene.layout.VBox) view.getRoot().lookup("#research-history-owner");
            assertTrue(history.getChildren().stream().filter(node -> node instanceof Text).map(node -> ((Text) node).getText()).noneMatch(text -> text.contains("secret")));
            assertNull(view.getRoot().lookup("#research-debug-empire"));
            var debug = new ResearchHistoryCard(true).create(snapshot, "owner", DataModelLoaderUnchecked.catalog());
            new javafx.scene.Scene(debug); debug.applyCss();
            @SuppressWarnings("unchecked") var selector = (ComboBox<String>) debug.lookup("#research-debug-empire"); selector.setValue("other");
            assertEquals("Other", selector.getConverter().toString("other"));
            assertNotNull(debug.lookup("#research-history-other"));
            assertTrue(debug.lookupAll(".button").isEmpty()); assertTrue(queue.isEmpty());
        });
    }
    @Test void chooserRefreshesAfterScientistsAreFreedAndRetainsPendingDecisions() throws Exception {
        var occupied = world();
        var available = occupied.withResearchProjects(List.of());
        var completed = new ResearchProject("complete", "owner", "solar_power", true, 500, 500, 5, 1);
        var pending = available.withApplicationOptimizations(ApplicationRefinement.completed(
                available.applicationOptimizations(), completed, new ResearchProcessor().rollBreakthrough(.1)));
        fx(() -> {
            var view = new TechnologyView(null);
            view.setPlayerEmpireId("owner");
            view.setHumanController(new HumanController(new CommandQueue()));
            view.updateData(occupied); view.show(); layout(view);
            assertNull(view.getRoot().lookup("#research-start-nuclear_fission"));
            assertNotNull(view.getRoot().lookup("#research-update-active"));
            view.updateData(available); layout(view);
            assertNotNull(view.getRoot().lookup("#research-start-nuclear_fission"));
            var effort = (Spinner<?>) view.getRoot().lookup("#research-new-effort-nuclear_fission");
            var range = (SpinnerValueFactory.IntegerSpinnerValueFactory) effort.getValueFactory();
            assertEquals(17, range.getMin(), "With six scientists, smaller percentages fund nobody");
            assertEquals(100, range.getMax());
            assertNull(view.getRoot().lookup("#research-start-warp"));
            assertNull(view.getRoot().lookup("#research-start-electricity"));
            view.updateData(pending); layout(view);
            assertNull(view.getRoot().lookup("#research-start-solar_power"));
            assertNotNull(view.getRoot().lookup("#research-pending-solar_power"));
            assertNotNull(view.getRoot().lookup("#research-start-nuclear_fission"));
        });
    }
    @Test void activeProjectCannotTakeEffortReservedByAnotherProject() throws Exception {
        var state = world().withResearchProjects(List.of(
                new ResearchProject("first", "owner", "nuclear_fission", false, 0, 3000, 3, 1).withEffort(60, 3),
                new ResearchProject("second", "owner", "solar_power", true, 0, 3000, 2, 1).withEffort(40, 2)));
        fx(() -> {
            var view = new TechnologyView(null);
            view.setPlayerEmpireId("owner"); view.setHumanController(new HumanController(new CommandQueue()));
            view.updateData(state); view.show(); layout(view);
            @SuppressWarnings("unchecked") var percent = (Spinner<Integer>) view.getRoot().lookup("#research-assignment-first");
            var update = (Button) view.getRoot().lookup("#research-update-first");
            assertEquals(LocalizationCatalog.format("ui.technology.effort_summary", 100, 0),
                    ((Label) view.getRoot().lookup("#research-effort-summary")).getText());
            assertEquals(LocalizationCatalog.format("ui.technology.search_count", 0, 0),
                    ((Label) view.getRoot().lookup("#research-choice-count")).getText());
            assertEquals(60, percent.getValue());
            assertFalse(update.isDisabled());
            percent.getValueFactory().setValue(61);
            assertTrue(update.isDisabled());
            assertFalse(((Button) view.getRoot().lookup("#research-pause-first")).isDisabled());
            percent.getValueFactory().setValue(50);
            assertFalse(update.isDisabled());
        });
    }
    @Test void newResearchReportsRejectionWhenStaffingDisappearsBeforeTheTick() throws Exception {
        var state = world().withResearchProjects(List.of());
        var queue = new CommandQueue();
        var reference = new java.util.concurrent.atomic.AtomicReference<TechnologyView>();
        fx(() -> {
            var view = new TechnologyView(null); reference.set(view);
            view.setPlayerEmpireId("owner"); view.setHumanController(new HumanController(queue));
            view.updateData(state); view.show(); layout(view);
            ((Button) view.getRoot().lookup("#research-start-nuclear_fission")).fire();
            assertFalse(queue.isEmpty());
            assertTrue(state.researchProjects().isEmpty());
        });
        var changed = state.toBuilder().householdAccounts(List.of()).build();
        var result = queue.drainAndExecute(changed);
        assertTrue(result.researchProjects().isEmpty());
        fx(() -> {
            var feedback = (Label) reference.get().getRoot().lookup("#research-command-feedback");
            assertEquals(LocalizationCatalog.text("ui.technology.change.rejected"), feedback.getText());
        });
    }
    @Test void activeResearchActionsFitWithinANarrowViewport() throws Exception {
        var state = world();
        fx(() -> {
            var view = new TechnologyView(null);
            view.setPlayerEmpireId("owner");
            view.setHumanController(new HumanController(new CommandQueue()));
            view.updateData(state);
            view.show();
            var root = view.getRoot();
            new javafx.scene.Scene(root, 520, 680);
            root.applyCss();
            root.layout();
            var viewport = root.lookup(".viewport");
            var bounds = viewport.localToScene(viewport.getBoundsInLocal());
            for (String action : List.of("update", "pause", "cancel")) {
                var button = root.lookup("#research-" + action + "-active");
                var buttonBounds = button.localToScene(button.getBoundsInLocal());
                assertTrue(buttonBounds.getMaxX() <= bounds.getMaxX(), action + " bounds " + buttonBounds + " viewport " + bounds);
            }
            var estimate = (Text) root.lookup("#research-estimate-active");
            assertTrue(estimate.getWrappingWidth() < bounds.getWidth());
        });
    }

    @Test void researchChooserFiltersAndGroupHeadingsFitWithinANarrowViewport() throws Exception {
        var state = world().withResearchProjects(List.of());
        fx(() -> {
            var view = new TechnologyView(null);
            view.setPlayerEmpireId("owner");
            view.setHumanController(new HumanController(new CommandQueue()));
            view.updateData(state);
            view.show();
            var root = view.getRoot();
            new javafx.scene.Scene(root, 520, 680);
            root.applyCss();
            root.layout();
            for (String id : List.of("research-choice-search", "research-choice-category", "research-choice-subject")) {
                var control = root.lookup("#" + id);
                assertNotNull(control, id);
                var controlBounds = control.localToScene(control.getBoundsInLocal());
                var viewport = root.lookup(".viewport");
                var viewportBounds = viewport.localToScene(viewport.getBoundsInLocal());
                assertTrue(controlBounds.getMaxX() <= viewportBounds.getMaxX(), id + " extends past the viewport");
            }
            assertNotNull(root.lookup("#research-group-power"));
        });
    }

    private static class DataModelLoaderUnchecked {
        static List<Technology> catalog() { try { return DataModelLoader.loadTechnologies(); } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); } }
    }

    @Test void researchBrowserBuildsOnePageAndSearchesTheWholeCatalog() throws Exception {
        fx(() -> {
            var built = new java.util.concurrent.atomic.AtomicInteger();
            var choices = java.util.stream.IntStream.range(0, 45).mapToObj(index ->
                    new ResearchChoiceBrowser.Choice("Choice " + index, "", () -> {
                        built.incrementAndGet();
                        return new Label("Card " + index);
                    }, false, "power")).toList();
            var view = ResearchChoiceBrowser.create(choices, "", ignored -> {}, "all", ignored -> {},
                    "all", ignored -> {}, 0, ignored -> {});
            assertEquals(20, built.get());
            new javafx.scene.Scene(view);
            view.applyCss();
            var next = view.lookupAll(".button").stream().filter(Button.class::isInstance)
                    .map(Button.class::cast).filter(button -> button.getText().equals(
                            LocalizationCatalog.text("ui.technology.next_page"))).findFirst().orElseThrow();
            next.fire();
            assertEquals(40, built.get());
            ((TextField) view.lookup("#research-choice-search")).setText("Choice 44");
            assertTrue(view.lookupAll(".label").stream().filter(Label.class::isInstance)
                    .map(Label.class::cast).anyMatch(label -> label.getText().equals("Card 44")));
        });
    }

    @Test void searchingForAnApplicationFindsItsSharedDiscovery() throws Exception {
        var state = world().withResearchProjects(List.of());
        var old = state.empires().getFirst();
        var empire = new Empire(old.id(), old.name(), old.raceId(), old.societyStructure(),
                old.treasuryCredits(), old.corporateTaxRate(), old.controlledSystemIds(), old.ministries(),
                old.systemGovernorAssignments(), List.of("industrial_production", "electricity"), old.activeShipDesignIds());
        fx(() -> {
            var view = new TechnologyView(null);
            view.setPlayerEmpireId(empire.id());
            view.updateData(state.withEmpires(List.of(empire)));
            view.show();
            layout(view);
            String name = TechnologyDisplayNames.application("limestone_quarrying");
            ((TextField) view.getRoot().lookup("#research-choice-search")).setText(name);
            layout(view);
            assertNotNull(view.getRoot().lookup("#research-start-construction_material_quarrying"));
            assertNull(view.getRoot().lookup("#research-start-limestone_quarrying"));
            assertTrue(view.getRoot().lookupAll(".label").stream().filter(Label.class::isInstance)
                    .map(Label.class::cast).anyMatch(label -> label.getText().startsWith("Unlocks at generation 1")
                            && label.getText().contains(name)));
            @SuppressWarnings("unchecked")
            var category = (ComboBox<String>) view.getRoot().lookup("#research-choice-category");
            category.setValue("foundational");
            assertNull(view.getRoot().lookup("#research-start-construction_material_quarrying"));
            category.setValue("application");
            assertNotNull(view.getRoot().lookup("#research-start-construction_material_quarrying"));
            @SuppressWarnings("unchecked")
            var subject = (ComboBox<String>) view.getRoot().lookup("#research-choice-subject");
            subject.setValue("metallurgy");
            ((TextField) view.getRoot().lookup("#research-choice-search"))
                    .setText(TechnologyDisplayNames.application("tin_copper_solder_manufacturing"));
            assertNotNull(view.getRoot().lookup("#research-group-metallurgy"));
            assertNotNull(view.getRoot().lookup("#research-start-tin_and_solder"));
            assertNull(view.getRoot().lookup("#research-start-tin_copper_solder_manufacturing"));
            subject.setValue("food_water");
            ((TextField) view.getRoot().lookup("#research-choice-search"))
                    .setText(TechnologyDisplayNames.application("household_wastewater_treatment"));
            assertNotNull(view.getRoot().lookup("#research-group-food_water"));
            assertNotNull(view.getRoot().lookup("#research-start-water_and_sanitation"));
            assertNull(view.getRoot().lookup("#research-start-household_wastewater_treatment"));
        });
    }
}
