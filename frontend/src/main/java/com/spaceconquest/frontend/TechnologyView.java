package com.spaceconquest.frontend;

import com.spaceconquest.control.command.ResolveApplicationResearchCommand;
import com.spaceconquest.engine.technology.ApplicationRefinement;
import com.spaceconquest.engine.technology.ResearchVarianceResult;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.CancelResearchCommand;
import com.spaceconquest.control.command.ShareTechnologyCommand;
import com.spaceconquest.control.command.RevokeTechnologyExchangeCommand;
import com.spaceconquest.control.command.SelectOptimizationPathCommand;
import com.spaceconquest.control.command.StartResearchCommand;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.TechnicalApplication;
import com.spaceconquest.engine.Technology;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.economy.SystemEconomy;
import com.spaceconquest.engine.technology.ResearchProject;
import com.spaceconquest.engine.technology.ApplicationProduction;
import com.spaceconquest.engine.technology.TechnologyExchangeRoute;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import com.spaceconquest.control.command.SetResearchEffortCommand;
import javafx.scene.control.ComboBox;
import javafx.scene.layout.HBox;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Visualizes the technology tree, active research and reverse-engineering salvage queues. */
public class TechnologyView {
    private static final Logger logger = LogManager.getLogger(TechnologyView.class);

    private VBox root;
    private VBox content;
    private ScrollPane scrollPane;
    private Label feedbackLabel;
    private final Menubar menubar;
    private HumanController humanController;
    private String playerEmpireId = "terran_confederation";
    private final List<ResearchProject> activeResearchProjects = new ArrayList<>();
    private final List<TechnologyExchangeRoute> exchangeRoutes = new ArrayList<>();
    private final List<SystemEconomy> systemEconomies = new ArrayList<>();
    private Empire playerEmpire;
    private GameState snapshot = new GameState();
    private List<Technology> technologies = List.of();
    private com.spaceconquest.engine.technology.ResearchFunding funding;
    private final ResearchHistoryCard researchHistoryCard = new ResearchHistoryCard(Boolean.getBoolean("spaceconquest.debug.research"));
    private String researchSearch = "";
    private String researchCategory = "all";
    private String researchSubject = "all";
    private int researchPage;
    private final java.util.Map<String, Boolean> expandedResearchSections = new java.util.HashMap<>();
    private long totalScientists = 0;
    private double unassignedScientistEffort = 0;
    private List<com.spaceconquest.engine.Race> races;
    private String renderedResearchStructure = "";
    private final ControlStateMemory controlStateMemory = new ControlStateMemory();

    public TechnologyView(Menubar menubar) {
        this.menubar = menubar;
        build();
    }

    public void setHumanController(HumanController controller) {
        this.humanController = controller;
    }

    public void setPlayerEmpireId(String empireId) {
        if (empireId != null && !empireId.isEmpty()) {
            this.playerEmpireId = empireId;
        }
    }

    private void build() {
        root = new VBox(15);
        content = new VBox(15);
        scrollPane = new ScrollPane(content);
        root.setMinWidth(0); content.setMinWidth(0); scrollPane.setMinWidth(0);
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        root.setPadding(new Insets(20));
        root.setStyle("-fx-background-color: rgba(12, 20, 42, 0.95); " +
                "-fx-border-color: #78aaff; -fx-border-width: 2; " +
                "-fx-border-radius: 10; -fx-background-radius: 10;");
        root.setPrefSize(880, 680);
        AccessibleUi.apply(root);

        Text title = new Text(LocalizationCatalog.text("ui.technology.title"));
        title.setFill(Color.WHITE);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 22));

        Button closeButton = new Button(LocalizationCatalog.text("ui.common.close"));
        closeButton.setStyle("-fx-background-color: #c0392b; -fx-text-fill: white; -fx-font-weight: bold;");
        closeButton.setOnAction(e -> {
            root.setVisible(false);
            if (menubar != null) {
                menubar.closePage();
            }
        });

        HBox header = new HBox(title);
        header.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(title, Priority.ALWAYS);

        javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        header.getChildren().addAll(spacer, closeButton);

        feedbackLabel = new Label(LocalizationCatalog.text("ui.technology.ready"));
        feedbackLabel.setWrapText(true);
        feedbackLabel.setTextFill(Color.LIGHTCYAN);
        feedbackLabel.setFont(Font.font("Verdana", 11));

        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background: transparent; -fx-background-color: transparent;");
        scrollPane.setPadding(new Insets(10));

        root.getChildren().addAll(header, feedbackLabel, scrollPane);
        root.setVisible(false);
    }

    public VBox getRoot() {
        return root;
    }

    public void show() {
        loadData();
        root.setVisible(true);
        root.toFront();
    }

    public void hide() {
        root.setVisible(false);
        if (menubar != null) {
            menubar.closePage();
        }
    }

    public void setResearchProjects(List<ResearchProject> projects) {
        activeResearchProjects.clear();
        if (projects != null) {
            activeResearchProjects.addAll(projects);
        }
        if (root.isVisible()) {
            loadData();
        }
    }

    public void updateData(GameState state) {
        if (state == null) return;
        snapshot = state;
        activeResearchProjects.clear();
        activeResearchProjects.addAll(state.researchProjects());
        exchangeRoutes.clear();
        exchangeRoutes.addAll(state.technologyExchangeRoutes());
        systemEconomies.clear();
        systemEconomies.addAll(state.systemEconomies());
        playerEmpire = state.empires().stream().filter(empire -> empire.id().equals(playerEmpireId))
                .findFirst().orElse(null);

        if (root != null && root.isVisible()) {
            loadData();
        }
    }

    private void loadData() {
        double previousScroll = scrollPane.getVvalue();
        var focusedSearch = root.getScene() != null
                && root.getScene().getFocusOwner() instanceof TextField field
                && "research-choice-search".equals(field.getId())
                && field == content.lookup("#research-choice-search") ? field : null;
        if (technologies.isEmpty()) {
            try { technologies = DataModelLoader.loadTechnologies(); }
            catch (IOException failure) { logger.error("Failed to load technology catalog", failure); technologies = List.of(); }
        }
        if (races == null) {
            try { races = DataModelLoader.loadRaces(); }
            catch (IOException failure) { logger.error("Failed to load race catalog for research preview", failure); races = List.of(); }
        }
        funding = playerEmpire == null ? null : com.spaceconquest.engine.technology.ResearchFunding.quote(
                snapshot, playerEmpire, races, technologies, new com.spaceconquest.engine.technology.ResearchProcessor());
        totalScientists = funding == null ? 0 : funding.capacity();
        String structure = ResearchViewRefresh.structure(playerEmpire, playerEmpireId, totalScientists,
                activeResearchProjects, snapshot, exchangeRoutes);
        if (structure.equals(renderedResearchStructure) && !content.getChildren().isEmpty()) {
            ResearchViewRefresh.update(content, playerEmpireId, totalScientists,
                    Math.min(100.0, committedEffort()), funding, activeResearchProjects, this::researchEstimateMessage);
            return;
        }
        renderedResearchStructure = structure;
        controlStateMemory.remember("research", content);
        content.getChildren().clear();

        content.getChildren().add(createScientistSummarySection());

        content.getChildren().add(createActiveResearchSection());

        addPendingResearchDecisions();
            Text techTreeHeader = new Text(LocalizationCatalog.text("ui.technology.tree_header"));
            techTreeHeader.setFill(Color.LIGHTBLUE);
            techTreeHeader.setFont(Font.font("Verdana", FontWeight.BOLD, 16));
            content.getChildren().add(techTreeHeader);

            var choices = new ArrayList<ResearchChoiceBrowser.Choice>();
            boolean canStaffNewProject = totalScientists > 0
                    && maxNewProjectEffort() >= minimumEffortPercent();
            for (Technology tech : canStaffNewProject ? technologies : List.<Technology>of()) {
                if (researchAvailability(tech.id(), false).isEmpty()) {
                    choices.add(new ResearchChoiceBrowser.Choice(TechnologyDisplayNames.technology(tech.id()),
                            ResearchChoiceBrowser.searchableDescription(tech, technologies),
                            () -> createTechBox(tech), !tech.baselineApplications().isEmpty(), ResearchChoiceBrowser.group(tech.id(), tech.id())));

                }
                for (TechnicalApplication app : tech.applications()) {
                    if (researchAvailability(app.id(), true).isEmpty()) {
                        choices.add(new ResearchChoiceBrowser.Choice(TechnologyDisplayNames.application(app.id()),
                                LocalizationCatalog.text("application." + app.id() + ".description"), () -> createAppBox(app),
                                true, ResearchChoiceBrowser.group(tech.id(), app.id()), playerEmpire.unlockedTechIds().contains(app.id())));
    
                    }
                }
            }
            var chooser = ResearchChoiceBrowser.create(choices, researchSearch, value -> researchSearch = value,
                    researchCategory, value -> researchCategory = value,
                    researchSubject, value -> researchSubject = value, researchPage, value -> researchPage = value);
            content.getChildren().add(chooser);
            if (focusedSearch != null && chooser.lookup("#research-choice-search") instanceof TextField search) {
                search.requestFocus();
                search.selectRange(focusedSearch.getAnchor(), focusedSearch.getCaretPosition());
            }
        content.getChildren().addAll(
                researchSection("insights", "ui.technology.banked_insight", createBankedInsightSection()),
                researchSection("history", "ui.research_history.title", researchHistoryCard.create(snapshot, playerEmpireId, technologies)),
                researchSection("exchanges", "ui.technology.exchange_title", createExchangeAccordsSection()),
                researchSection("salvage", "ui.technology.reverse_engineering.title", createReverseEngineeringSection()));
        javafx.application.Platform.runLater(() -> {
            if (root.isVisible()) scrollPane.setVvalue(previousScroll);
        });
        controlStateMemory.restore("research", content);
    }

    private void addPendingResearchDecisions() {
        boolean pendingShown = false;
        for (Technology tech : technologies) for (TechnicalApplication app : tech.applications()) {
            boolean pending = snapshot.applicationOptimizations().stream().anyMatch(value -> playerEmpireId.equals(value.empireId())
                    && app.id().equals(value.applicationId()) && value.pendingOutcome() != null);
            if (!pending) continue;
            if (!pendingShown) {
                content.getChildren().add(new Label(LocalizationCatalog.text("ui.technology.pending_decisions")));
                pendingShown = true;
            }
            var decision = new VBox(6, new Label(TechnologyDisplayNames.application(app.id())), createOptimizationBox(app));
            decision.setId("research-pending-" + app.id());
            AccessibleUi.apply(decision);
            content.getChildren().add(decision);
        }
    }

    private javafx.scene.control.TitledPane researchSection(String id, String titleField, javafx.scene.Node body) {
        var pane = new javafx.scene.control.TitledPane(LocalizationCatalog.text(titleField), body);
        pane.setId("research-section-" + id);
        pane.setAnimated(false);
        pane.setExpanded(expandedResearchSections.getOrDefault(id, false));
        pane.expandedProperty().addListener((observable, oldValue, value) -> expandedResearchSections.put(id, value));
        AccessibleUi.apply(pane);
        return pane;
    }

    private VBox createBankedInsightSection() {
        VBox section = new VBox(6);
        section.setId("research-insight-bank");
        section.setPadding(new Insets(12));
        section.setStyle("-fx-background-color: rgba(30, 45, 75, 0.7); -fx-background-radius: 8; -fx-border-color: #4a90e2; -fx-border-width: 1; -fx-border-radius: 8;");
        AccessibleUi.apply(section);
        Text title = new Text(LocalizationCatalog.text("ui.technology.banked_insight"));
        title.setFill(Color.LIGHTBLUE);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 14));
        section.getChildren().add(title);
        var banked = snapshot.researchInsights().stream()
                .filter(item -> playerEmpireId.equals(item.empireId()))
                .sorted(java.util.Comparator.comparing(com.spaceconquest.engine.technology.ResearchInsight::applicationId))
                .toList();
        if (banked.isEmpty()) {
            Text empty = new Text(LocalizationCatalog.text("ui.technology.no_banked_insight"));
            empty.setFill(Color.WHITE);
            section.getChildren().add(empty);
        } else {
            for (var insight : banked) {
                Text balance = new Text(LocalizationCatalog.format("ui.technology.insight_balance",
                        applicationName(insight.applicationId()), insight.progressPoints()));
                balance.setFill(Color.WHITE);
                section.getChildren().add(balance);
            }
        }
        return section;
    }

    private String applicationName(String applicationId) {
        return technologies.stream().flatMap(technology -> technology.applications().stream())
                .filter(application -> application.id().equals(applicationId))
                .map(application -> TechnologyDisplayNames.application(application.id(), application.name()))
                .findFirst().orElse(TechnologyDisplayNames.application(applicationId));
    }

    private VBox createActiveResearchSection() {
        VBox section = new VBox(10);
        section.setMinWidth(0);
        section.setPadding(new Insets(12));
        section.setStyle("-fx-background-color: rgba(30, 45, 75, 0.7); -fx-background-radius: 8; -fx-border-color: #4a90e2; -fx-border-width: 1; -fx-border-radius: 8;");

        Text sectionTitle = new Text(LocalizationCatalog.text("ui.technology.active_header"));
        sectionTitle.setFill(Color.GOLD);
        sectionTitle.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        section.getChildren().add(sectionTitle);

        var playerProjects = activeResearchProjects.stream().filter(project -> project.ownerType()
                == com.spaceconquest.engine.technology.ResearchOwnerType.EMPIRE
                && project.empireId().equals(playerEmpireId)).toList();
        if (playerProjects.isEmpty()) {
            Text emptyText = new Text(LocalizationCatalog.text("ui.technology.no_active_projects"));
            emptyText.setFill(Color.LIGHTGRAY);
            emptyText.setFont(Font.font("Verdana", 12));
            section.getChildren().add(emptyText);
        } else {
            for (ResearchProject project : playerProjects) {

                VBox projBox = new VBox(6);
                projBox.setMinWidth(0);
                projBox.setPadding(new Insets(8));
                projBox.setStyle("-fx-background-color: rgba(20, 30, 50, 0.6); -fx-background-radius: 5;");

                FlowPane header = new FlowPane(10, 8);
                header.setAlignment(Pos.CENTER_LEFT);
                Text name = new Text(LocalizationCatalog.format("ui.technology.project_target",
                        project.isApplication() ? TechnologyDisplayNames.application(project.targetTechOrAppId())
                                : TechnologyDisplayNames.technology(project.targetTechOrAppId()),
                        LocalizationCatalog.text(project.isApplication() ? "ui.technology.application" : "ui.technology.foundational")));
                name.setFill(Color.LIGHTCYAN);
                name.setFont(Font.font("Verdana", FontWeight.BOLD, 13));

                Text scientists = new Text(LocalizationCatalog.format("ui.technology.project_scientists",
                        project.requestedScientistEffort(totalScientists), project.paused()
                                ? LocalizationCatalog.text("ui.technology.paused") : ""));
                scientists.setFill(Color.LIGHTGREEN);
                scientists.setFont(Font.font("Verdana", 11));

                Text speedMod = new Text(LocalizationCatalog.format("ui.technology.project_multiplier", project.speedModifier()));
                speedMod.setFill(Color.YELLOW);
                speedMod.setFont(Font.font("Verdana", 11));

                header.getChildren().addAll(name, scientists, speedMod);

                ProgressBar bar = new ProgressBar(project.accumulatedPoints() / Math.max(1.0, project.requiredPoints()));
                bar.setId("research-progress-" + project.id());
                bar.setMaxWidth(Double.MAX_VALUE);

                Text progressText = new Text(LocalizationCatalog.format("ui.technology.project_progress",
                        project.accumulatedPoints(), project.requiredPoints(), project.getProgressPercentage()));
                progressText.setId("research-progress-text-" + project.id());
                progressText.setFill(Color.WHITE);
                progressText.setFont(Font.font("Verdana", 11));

                VBox barRow = new VBox(5, bar, progressText);
                barRow.setAlignment(Pos.CENTER_LEFT);

                Text breakthroughText = new Text(LocalizationCatalog.text("ui.technology.breakthrough_variance"));
                breakthroughText.setFill(Color.LIGHTSKYBLUE);
                breakthroughText.setFont(Font.font("Verdana", 9));

                projBox.getChildren().addAll(header, barRow, breakthroughText);
                projBox.getChildren().add(createProjectEstimate(project));
                projBox.getChildren().addAll(ResearchHistoryCard.reason(project), ResearchHistoryCard.context(snapshot, project, technologies));
                projBox.getChildren().add(createResearchAssignmentControls(project));
                section.getChildren().add(projBox);
            }
        }

        return section;
    }

    private Text createProjectEstimate(ResearchProject project) {
        Text text = new Text(researchEstimateMessage(project));
        text.setId("research-estimate-" + project.id());
        text.setFill(Color.LIGHTSKYBLUE); text.setFont(Font.font("Verdana", 11)); wrapResearchText(text);
        return text;
    }

    private String researchEstimateMessage(ResearchProject project) {
        String message = LocalizationCatalog.text("ui.technology.estimate_unavailable");
        if (funding != null) {
            var estimate = com.spaceconquest.engine.technology.ResearchFeedback.estimate(playerEmpire, project, technologies, funding);
            message = LocalizationCatalog.format("ui.technology.funding_estimate",
                    estimate.fundedScientists(), estimate.pointsPerDay(), estimate.exchangeBonus() * 100);
            message += estimate.daysRemaining() == null ? LocalizationCatalog.text("ui.technology.no_completion_estimate")
                    : LocalizationCatalog.format("ui.technology.days_remaining", estimate.daysRemaining());
            if (!estimate.reason().isEmpty()) message += "\n" + researchMessage(estimate.reason());
            message += "\n" + LocalizationCatalog.text("ui.technology.estimate_assumption");
        }
        return message;
    }

    private String researchAvailability(String target, boolean application) {
        return com.spaceconquest.engine.technology.ResearchFeedback.availability(snapshot, playerEmpire, target, application, technologies);
    }

    private Text researchStatus(String target, boolean application) {
        String reason = researchAvailability(target, application);
        String displayReason = reason.isEmpty() ? "" : researchMessage(reason);
        Text status = new Text(reason.isEmpty() ? LocalizationCatalog.text("ui.technology.ready_to_assign") : displayReason);
        status.setId("research-status-" + target); status.setFill(reason.isEmpty() ? Color.LIGHTGREEN : Color.ORANGE);
        wrapResearchText(status); status.setFont(Font.font("Verdana", 10)); return status;
    }

    private void wrapResearchText(Text text) {
        text.wrappingWidthProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
                () -> Math.max(100, scrollPane.getViewportBounds().getWidth() - 80),
                scrollPane.viewportBoundsProperty()));
    }

    private VBox createScientistSummarySection() {
        VBox section = new VBox(5);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(40, 60, 90, 0.6); -fx-background-radius: 8;");

        long totalScientists = funding != null ? funding.capacity()
                : playerEmpire == null ? 0 : com.spaceconquest.engine.technology.ResearchWorkforce.capacity(snapshot, playerEmpire);
        double assignedEffort = funding == null ? 0 : Math.min(funding.capacity(), funding.requested());
        double unassignedEffort = Math.max(0, totalScientists - assignedEffort);

        this.totalScientists = totalScientists;
        this.unassignedScientistEffort = unassignedEffort;

        Text summaryTitle = new Text(LocalizationCatalog.text("ui.technology.scientist_allocation"));
        summaryTitle.setFill(Color.LIGHTBLUE);
        summaryTitle.setFont(Font.font("Verdana", FontWeight.BOLD, 14));

        Text headcount = new Text(LocalizationCatalog.format("ui.technology.scientist_counts",
                totalScientists, assignedEffort, unassignedEffort));
        headcount.setId("research-scientists");
        headcount.setFill(Color.WHITE);
        headcount.setFont(Font.font("Verdana", 12));

        double committed = Math.min(100.0, committedEffort());
        var effort = new Label(LocalizationCatalog.format("ui.technology.effort_summary",
                committed, Math.max(0, 100 - committed)));
        effort.setId("research-effort-summary");
        effort.setWrapText(true);
        var explanation = new Label(LocalizationCatalog.text("ui.technology.workforce_explanation"));
        explanation.setWrapText(true);
        section.getChildren().addAll(summaryTitle, effort, headcount);
        if (funding != null && funding.capacity() > 0) {
            var productivity = new Label(LocalizationCatalog.format("ui.technology.workforce_productivity",
                    funding.pointsPerScientist()));
            productivity.setId("research-workforce-productivity");
            productivity.setWrapText(true);
            section.getChildren().add(productivity);
        }
        section.getChildren().add(explanation);
        AccessibleUi.apply(section);
        return section;
    }

    private double committedEffort() {
        return activeResearchProjects.stream().filter(project -> project.ownerType()
                        == com.spaceconquest.engine.technology.ResearchOwnerType.EMPIRE
                        && playerEmpireId.equals(project.empireId()))
                .mapToDouble(project -> project.effortPercent() != null ? project.effortPercent()
                        : totalScientists > 0 ? 100.0 * project.assignedScientists() / totalScientists
                        : project.assignedScientists() > 0 ? 100 : 0).sum();
    }

    private Spinner<Integer> availableEffort(String targetId) {
        int available = maxNewProjectEffort();
        int minimum = minimumEffortPercent();
        var effort = new Spinner<Integer>(minimum, available, available);
        effort.setId("research-new-effort-" + targetId);
        return effort;
    }

    private int maxNewProjectEffort() {
        return (int) Math.floor(Math.max(0, 100 - committedEffort() + 1e-6));
    }
    private int minimumEffortPercent() {
        return totalScientists <= 0 ? 101 : Math.max(1, (int) Math.ceil(100.0 / totalScientists));
    }
    private Spinner<Integer> allocationPercent(double assignedEffort) {
        int percent = totalScientists <= 0 ? 0
                : Math.clamp(Math.round(100.0 * assignedEffort / totalScientists), 0, 100);
        return new Spinner<Integer>(0, 100, percent);
    }

    private double scientistEffortForPercent(int percent) {
        return totalScientists * (double) percent / 100;
    }

    private VBox allocationDisplay(Spinner<Integer> percent) {
        percent.setEditable(false);
        percent.setAccessibleText(LocalizationCatalog.text("ui.technology.effort_percent"));
        var equivalent = new Label();
        Runnable refresh = () -> equivalent.setText(LocalizationCatalog.format(
                "ui.technology.effort_equivalent", scientistEffortForPercent(percent.getValue())));
        percent.valueProperty().addListener((observable, oldValue, value) -> refresh.run());
        refresh.run();
        var box = new VBox(4, new Label(LocalizationCatalog.text("ui.technology.effort_percent")), percent, equivalent);
        AccessibleUi.apply(box);
        return box;
    }

    private long researchRequestVersion;

    private void submitResearchChange(com.spaceconquest.control.command.GameCommand command, String queuedField, Object... values) {
        long request = ++researchRequestVersion;
        String owner = playerEmpireId;
        feedbackLabel.setId("research-command-feedback");
        feedbackLabel.setText(LocalizationCatalog.format(queuedField, values));
        feedbackLabel.setTextFill(Color.WHITE);
        humanController.stageTrackedCommand(command).whenComplete((outcome, failure) ->
                javafx.application.Platform.runLater(() -> {
                    if (request != researchRequestVersion || !java.util.Objects.equals(owner, playerEmpireId)) return;
                    String field = failure != null ? "failed" : switch (outcome) {
                        case EXECUTED -> "applied";
                        case REJECTED -> "rejected";
                        case CANCELLED -> "cancelled";
                    };
                    feedbackLabel.setText(LocalizationCatalog.text("ui.technology.change." + field));
                    feedbackLabel.setTextFill(Color.WHITE);
                }));
    }

    private FlowPane createResearchAssignmentControls(ResearchProject project) {
        var count = allocationPercent(project.requestedScientistEffort(totalScientists));
        if (project.effortPercent() != null) count.getValueFactory().setValue(project.effortPercent());
        count.setEditable(true); count.setPrefWidth(90);
        var assign = new Button(LocalizationCatalog.text("ui.technology.update_assignment"));
        var pause = new Button(LocalizationCatalog.text("ui.technology.pause"));
        var cancel = new Button(LocalizationCatalog.text("ui.technology.cancel_discard_progress"));
        count.setId("research-assignment-" + project.id()); assign.setId("research-update-" + project.id());
        pause.setId("research-pause-" + project.id()); cancel.setId("research-cancel-" + project.id());
        assign.setDisable(humanController == null); pause.setDisable(humanController == null); cancel.setDisable(humanController == null);
        double ownEffort = project.effortPercent() != null ? project.effortPercent()
                : totalScientists > 0 ? 100.0 * project.assignedScientists() / totalScientists
                : project.assignedScientists() > 0 ? 100 : 0;
        int available = (int) Math.floor(Math.max(0, 100 - committedEffort() + ownEffort) + 1e-9);
        var budget = new Label(LocalizationCatalog.format("ui.technology.project_effort_budget", available));
        budget.setWrapText(true);
        Runnable validateEffort = () -> assign.setDisable(humanController == null || count.getValue() > available);
        count.valueProperty().addListener((observable, oldValue, value) -> validateEffort.run());
        validateEffort.run();
        assign.setOnAction(event -> {
            submitResearchChange(new SetResearchEffortCommand(playerEmpireId, project.targetTechOrAppId(), project.isApplication(), count.getValue()),
                    "ui.technology.assignment_queued");
        });
        pause.setOnAction(event -> {
            submitResearchChange(new SetResearchEffortCommand(playerEmpireId, project.targetTechOrAppId(), project.isApplication(), 0),
                    "ui.technology.pause_queued");
        });
        cancel.setOnAction(event -> {
            submitResearchChange(new CancelResearchCommand(playerEmpireId, project.id()), "ui.technology.cancel_queued");
        });
        var allocation = new VBox(4, allocationDisplay(count), budget);
        AccessibleUi.apply(allocation);
        allocation.maxWidthProperty().bind(javafx.beans.binding.Bindings.max(100, scrollPane.widthProperty().subtract(100)));
        var actions = new FlowPane(8, 8, allocation, assign, pause, cancel);
        actions.setMinWidth(0);
        return actions;
    }

    private VBox createExchangeAccordsSection() {
        VBox section = new VBox(8);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(35, 55, 85, 0.65); -fx-background-radius: 8; -fx-border-color: #27ae60; -fx-border-width: 1; -fx-border-radius: 8;");

        Text title = new Text(LocalizationCatalog.text("ui.technology.exchange_title"));
        title.setFill(Color.LIGHTGREEN);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 14));
        section.getChildren().add(title);

        List<TechnologyExchangeRoute> myRoutes = exchangeRoutes.stream()
                .filter(r -> r.receiverEmpireId().equals(playerEmpireId) || r.senderEmpireId().equals(playerEmpireId))
                .toList();

        if (myRoutes.isEmpty()) {
            Text empty = new Text(LocalizationCatalog.text("ui.technology.no_exchanges"));
            empty.setFill(Color.LIGHTGRAY);
            empty.setFont(Font.font("Verdana", 11));
            section.getChildren().add(empty);
        } else {
            for (TechnologyExchangeRoute route : myRoutes) {
                String desc = route.senderEmpireId().equals(playerEmpireId) ?
                        LocalizationCatalog.format("ui.technology.exchange.sending",
                                TechnologyDisplayNames.technology(route.technologyId()), EmpireDisplayNames.name(snapshot, route.receiverEmpireId()), route.trainingSpeedBonus() * 100) :
                                LocalizationCatalog.format("ui.technology.exchange.receiving",
                                TechnologyDisplayNames.technology(route.technologyId()), EmpireDisplayNames.name(snapshot, route.senderEmpireId()), route.prePopulatedPercentage() * 100);

                Text routeText = new Text(LocalizationCatalog.format("ui.technology.exchange.route",
                        desc, LocalizationCatalog.text(com.spaceconquest.engine.technology.ResearchExchange.eligible(snapshot, route, technologies)
                                ? "ui.technology.exchange.active" : "ui.technology.exchange.suspended")));
                routeText.setFill(Color.GAINSBORO);
                routeText.setFont(Font.font("Verdana", 11));
                section.getChildren().add(routeText);
                var revoke = new Button(LocalizationCatalog.text("ui.technology.exchange.end")); revoke.setDisable(humanController == null);
                revoke.setOnAction(event -> humanController.stageCommand(new RevokeTechnologyExchangeCommand(playerEmpireId, route.routeId())));
                section.getChildren().add(revoke);
            }
        }

        section.getChildren().add(createExchangeControls());
        return section;
    }
    private HBox createExchangeControls() {
        var receiver = new ComboBox<String>(); receiver.setPromptText(LocalizationCatalog.text("ui.technology.exchange.partner_prompt"));
        var target = new ComboBox<String>(); target.setPromptText(LocalizationCatalog.text("ui.technology.exchange.knowledge_prompt"));
        receiver.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return EmpireDisplayNames.name(snapshot, id); }
            @Override public String fromString(String name) { return snapshot.empires().stream()
                    .filter(empire -> empire.name().equals(name)).map(Empire::id).findFirst().orElse(null); }
        });
        target.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return com.spaceconquest.engine.technology.ResearchFeedback.name(id, technologies); }
            @Override public String fromString(String name) { return playerEmpire == null ? null : playerEmpire.unlockedTechIds().stream()
                    .filter(id -> com.spaceconquest.engine.technology.ResearchFeedback.name(id, technologies).equals(name))
                    .findFirst().orElse(null); }
        });
        var share = new Button(LocalizationCatalog.text("ui.technology.exchange.share")); share.setDisable(true);
        if (playerEmpire != null) snapshot.empires().stream().filter(empire -> !playerEmpireId.equals(empire.id()))
                .filter(empire -> snapshot.diplomaticRelations().stream().anyMatch(relation ->
                        (playerEmpireId.equals(relation.empireAId()) && empire.id().equals(relation.empireBId())
                        || playerEmpireId.equals(relation.empireBId()) && empire.id().equals(relation.empireAId()))
                        && ("COMMERCIAL_ALLIANCE".equals(relation.tier()) || "INTEGRATED_FEDERATION".equals(relation.tier()))))
                .map(Empire::id).forEach(receiver.getItems()::add);
        receiver.valueProperty().addListener((observable, old, selected) -> {
            target.getItems().clear();
            if (selected != null && playerEmpire != null) playerEmpire.unlockedTechIds().stream()
                    .filter(id -> new ShareTechnologyCommand(playerEmpireId, selected, id).validate(snapshot)).forEach(target.getItems()::add);
        });
        target.valueProperty().addListener((observable, old, selected) -> share.setDisable(humanController == null || selected == null));
        share.setOnAction(event -> {
            humanController.stageCommand(new ShareTechnologyCommand(playerEmpireId, receiver.getValue(), target.getValue()));
            feedbackLabel.setText(LocalizationCatalog.text("ui.technology.exchange.queued"));
        });
        return new HBox(8, receiver, target, share);
    }

    private VBox createReverseEngineeringSection() {
        VBox section = new VBox(8);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(25, 40, 65, 0.65); -fx-background-radius: 8; -fx-border-color: #9b59b6; -fx-border-width: 1; -fx-border-radius: 8;");

        Text title = new Text(LocalizationCatalog.text("ui.technology.reverse_engineering.title"));
        title.setFill(Color.VIOLET);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 14));
        section.getChildren().add(title);

        Text missionProgress = new Text(LocalizationCatalog.text("ui.technology.reverse_engineering.unavailable"));
        missionProgress.setFill(Color.LIGHTBLUE);
        missionProgress.setFont(Font.font("Verdana", 11));
        section.getChildren().add(missionProgress);

        HBox controls = new HBox(10);
        controls.setAlignment(Pos.CENTER_LEFT);

        Button deconstructBtn = new Button(LocalizationCatalog.text("ui.technology.reverse_engineering.analyze"));
        deconstructBtn.setId("research-salvage");
        deconstructBtn.setDisable(true);
        deconstructBtn.setStyle("-fx-background-color: #8e44ad; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11px;");

        Text desc = new Text(LocalizationCatalog.text("ui.technology.reverse_engineering.description"));
        desc.setFill(Color.LIGHTGRAY);
        desc.setFont(Font.font("Verdana", 11));

        controls.getChildren().addAll(deconstructBtn, desc);
        section.getChildren().add(controls);
        return section;
    }

    private VBox createTechBox(Technology tech) {
        VBox techBox = new VBox(6);
        techBox.setPadding(new Insets(10));
        techBox.setStyle("-fx-background-color: rgba(60, 80, 120, 0.5); -fx-background-radius: 5;");

        FlowPane titleRow = new FlowPane(10, 8);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        Text techName = new Text(TechnologyDisplayNames.technology(tech.id(), tech.name()));
        techName.wrappingWidthProperty().bind(javafx.beans.binding.Bindings.max(100, scrollPane.widthProperty().subtract(100)));
        techName.setFill(Color.LIGHTBLUE);
        techName.setFont(Font.font("Verdana", FontWeight.BOLD, 16));

        Text techComplexity = new Text(LocalizationCatalog.format("ui.technology.complexity", tech.complexity()));
        techComplexity.setFill(Color.LIGHTSKYBLUE);
        techComplexity.setFont(Font.font("Verdana", 12));

        Spinner<Integer> scientistSpinner = availableEffort(tech.id());
        scientistSpinner.setPrefWidth(80);
        scientistSpinner.setEditable(true);

        Button researchBtn = new Button(LocalizationCatalog.text("ui.technology.start_research"));
        boolean researched = playerEmpire != null && playerEmpire.unlockedTechIds().contains(tech.id());
        researchBtn.setId("research-start-" + tech.id());
        researchBtn.setDisable(!researchAvailability(tech.id(), false).isEmpty() || humanController == null);
        if (researched) researchBtn.setText(LocalizationCatalog.text("ui.technology.researched"));
        researchBtn.setStyle("-fx-background-color: #2980b9; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11px;");
        researchBtn.setOnAction(e -> {
            double effort = scientistEffortForPercent(scientistSpinner.getValue());
            if (effort <= 0) {
                feedbackLabel.setText(LocalizationCatalog.text("ui.technology.zero_scientists"));
                feedbackLabel.setTextFill(Color.ORANGERED);
                return;
            }

            if (effort > unassignedScientistEffort + 1e-9) {
                feedbackLabel.setText(LocalizationCatalog.text("ui.technology.insufficient_scientists"));
                feedbackLabel.setTextFill(Color.ORANGERED);
                return;
            }

            if (humanController != null) {
                submitResearchChange(new SetResearchEffortCommand(
                        playerEmpireId, tech.id(), false, scientistSpinner.getValue()
                ), "ui.technology.queued", TechnologyDisplayNames.technology(tech.id()));
            }
        });

        titleRow.getChildren().addAll(techName, techComplexity, allocationDisplay(scientistSpinner), researchBtn);

        Text techDesc = new Text(LocalizationCatalog.text("technology." + tech.id() + ".description"));
        techDesc.setFill(Color.WHITE);
        techDesc.setWrappingWidth(740);

        Text bonusText = new Text(LocalizationCatalog.format("ui.technology.foundational_cost",
                com.spaceconquest.engine.technology.ResearchPolicy.current().cost(playerEmpire, tech.id(), false, technologies)));
        bonusText.setFill(Color.LIGHTCYAN);
        bonusText.setFont(Font.font("Verdana", 10));

        var details = new VBox(6, techDesc);
        techDesc.wrappingWidthProperty().bind(javafx.beans.binding.Bindings.max(100, details.widthProperty().subtract(20)));
        techBox.getChildren().addAll(titleRow, bonusText);
        String bundlePreview = ResearchChoiceBrowser.bundlePreview(tech, technologies);
        if (!bundlePreview.isBlank()) {
            var preview = new Label(bundlePreview);
            preview.setWrapText(true);
            AccessibleUi.apply(preview);
            techBox.getChildren().add(preview);
        }
        if (!tech.baselineApplications().isEmpty()
                || !ResearchChoiceBrowser.separatelyResearchedApplications(tech, technologies).isEmpty()) {
            techBox.getChildren().add(researchSection("technology-applications-" + tech.id(),
                    "ui.technology.application_list.title", ResearchApplicationList.create(tech, technologies)));
        }
        techBox.getChildren().add(researchStatus(tech.id(), false));

        if (!tech.requiredTechnologies().isEmpty()) {
            Text reqs = new Text(LocalizationCatalog.format("ui.technology.requires", tech.requiredTechnologies().stream()
                    .map(TechnologyDisplayNames::technology).collect(java.util.stream.Collectors.joining(", "))));
            reqs.setFill(Color.GOLD);
            reqs.setFont(Font.font("Verdana", 11));
            reqs.wrappingWidthProperty().bind(techDesc.wrappingWidthProperty());
            details.getChildren().add(reqs);
        }
        techBox.getChildren().add(researchSection("technology-details-" + tech.id(), "ui.technology.details", details));
        return techBox;
    }

    private VBox createAppBox(TechnicalApplication app) {
        VBox appBox = new VBox(4);
        appBox.setPadding(new Insets(6));
        appBox.setStyle("-fx-background-color: rgba(30, 45, 65, 0.4); -fx-background-radius: 4;");

        FlowPane appHeader = createAppHeader(app);

        Text appDesc = new Text(LocalizationCatalog.text("application." + app.id() + ".description"));
        appDesc.setFill(Color.GAINSBORO);
        appDesc.setFont(Font.font("Verdana", 11));
        appDesc.setWrappingWidth(700);

        VBox optBox = createOptimizationBox(app);

        var details = new VBox(6, appDesc);
        appDesc.wrappingWidthProperty().bind(javafx.beans.binding.Bindings.max(100, details.widthProperty().subtract(20)));
        appBox.getChildren().add(appHeader);
        Text benefits = new Text(ResearchBenefitText.describe(app));
        benefits.setId("application-benefits-" + app.id()); benefits.setFill(Color.LIGHTGREEN);
        benefits.setFont(Font.font("Verdana", 11)); wrapResearchText(benefits);
        appBox.getChildren().addAll(benefits, researchStatus(app.id(), true));
        var support = com.spaceconquest.engine.technology.ApplicationIntegration.describe(app);
        Text integration = new Text(LocalizationCatalog.format("ui.technology.integration",
                LocalizationCatalog.text("ui.technology.integration_status." + support.status().name().toLowerCase(java.util.Locale.ROOT)),
                LocalizationCatalog.text("ui.technology.integration_detail." + support.status().name().toLowerCase(java.util.Locale.ROOT))));
        integration.setId("application-support-" + app.id());
        integration.setFill(support.status() == com.spaceconquest.engine.technology.ApplicationIntegration.Status.PLANNED
                ? Color.ORANGE : Color.LIGHTBLUE);
        integration.setFont(Font.font("Verdana", 10)); integration.setWrappingWidth(700);
        integration.wrappingWidthProperty().bind(appDesc.wrappingWidthProperty());
        details.getChildren().add(integration);

        if (!app.requiredTechnologies().isEmpty()) {
            Text reqs = new Text(LocalizationCatalog.format("ui.technology.application_requires",
                    app.requiredTechnologies().stream().map(TechnologyDisplayNames::technology)
                            .collect(java.util.stream.Collectors.joining(", "))));
            reqs.setFill(Color.ORANGE);
            reqs.setFont(Font.font("Verdana", 10));
            reqs.wrappingWidthProperty().bind(appDesc.wrappingWidthProperty());
            details.getChildren().add(reqs);
        }

        if (!app.affectedFactors().isEmpty()) {
            Text factors = new Text(LocalizationCatalog.format("ui.technology.design_factors",
                    app.affectedFactors().stream().map(TechnologyView::factorName)
                            .collect(java.util.stream.Collectors.joining(", "))));
            factors.setFill(Color.LIGHTCYAN);
            factors.setFont(Font.font("Verdana", 10));
            factors.wrappingWidthProperty().bind(appDesc.wrappingWidthProperty());
            details.getChildren().add(factors);
        }

        if (!app.requiredMaterials().isEmpty()) {
            Text materials = new Text(LocalizationCatalog.format("ui.technology.materials", app.requiredMaterials().stream()
                    .map(MaterialDisplayNames::name).collect(java.util.stream.Collectors.joining(", "))));
            materials.setFill(Color.KHAKI);
            materials.setFont(Font.font("Verdana", 10));
            materials.wrappingWidthProperty().bind(appDesc.wrappingWidthProperty());
            details.getChildren().add(materials);
        }

        appBox.getChildren().addAll(researchSection("application-details-" + app.id(), "ui.technology.details", details), optBox);
        return appBox;
    }

    private FlowPane createAppHeader(TechnicalApplication app) {
        FlowPane appHeader = new FlowPane(10, 8);
        appHeader.setAlignment(Pos.CENTER_LEFT);

        var modifiers = ApplicationProduction.modifiers(snapshot, playerEmpireId, app.id());
        Text appName = new Text(LocalizationCatalog.format("ui.technology.application_header",
                TechnologyDisplayNames.application(app.id(), app.name()),
                app.calculateOptimizedComplexity(modifiers)));
        appName.wrappingWidthProperty().bind(javafx.beans.binding.Bindings.max(100, scrollPane.widthProperty().subtract(100)));
        appName.setFill(Color.LIGHTGREEN);
        appName.setFont(Font.font("Verdana", FontWeight.BOLD, 13));

        boolean researched = playerEmpire != null && playerEmpire.unlockedTechIds().contains(app.id());
        Text appBonus = new Text(LocalizationCatalog.format("ui.technology.application_cost",
                LocalizationCatalog.text(researched ? "ui.technology.refinement" : "ui.technology.research"),
                com.spaceconquest.engine.technology.ResearchPolicy.current().cost(playerEmpire, app.id(), true, technologies)));
        appBonus.setFill(Color.KHAKI);
        appBonus.setFont(Font.font("Verdana", 10));

        Spinner<Integer> appScientistSpinner = availableEffort(app.id());
        appScientistSpinner.setPrefWidth(80);
        appScientistSpinner.setEditable(true);

        var development = ApplicationRefinement.find(snapshot.applicationOptimizations(), playerEmpireId, app.id());
        Button appResearchBtn = new Button(LocalizationCatalog.text(researched
                ? "ui.technology.refine_application" : "ui.technology.research_application"));
        appResearchBtn.setId("research-start-" + app.id());
        appResearchBtn.setDisable(humanController == null || !researchAvailability(app.id(), true).isEmpty());
        appResearchBtn.setStyle("-fx-background-color: #16a085; -fx-text-fill: white; -fx-font-size: 10px; -fx-font-weight: bold;");
        appResearchBtn.setOnAction(e -> {
            double effort = scientistEffortForPercent(appScientistSpinner.getValue());
            if (effort <= 0) {
                feedbackLabel.setText(LocalizationCatalog.text("ui.technology.zero_scientists"));
                feedbackLabel.setTextFill(Color.ORANGERED);
                return;
            }

            if (effort > unassignedScientistEffort + 1e-9) {
                feedbackLabel.setText(LocalizationCatalog.text("ui.technology.insufficient_scientists"));
                feedbackLabel.setTextFill(Color.ORANGERED);
                return;
            }

            if (humanController != null) {
                submitResearchChange(new SetResearchEffortCommand(
                        playerEmpireId, app.id(), true, appScientistSpinner.getValue()
                ), "ui.technology.queued", TechnologyDisplayNames.application(app.id()));
            }
        });

        appHeader.getChildren().addAll(appName, appBonus, allocationDisplay(appScientistSpinner), appResearchBtn);
        return appHeader;
    }

    private VBox createOptimizationBox(TechnicalApplication app) {
        VBox optBox = new VBox(4);
        var development = ApplicationRefinement.find(snapshot.applicationOptimizations(), playerEmpireId, app.id());
        var modifiers = ApplicationProduction.modifiers(snapshot, playerEmpireId, app.id());
        String selectedPath = snapshot.applicationOptimizations().stream()
                .filter(selection -> playerEmpireId.equals(selection.empireId()) && app.id().equals(selection.applicationId()))
                .map(selection -> switch (selection.pathChoice()) {
                    case "PATH_A" -> LocalizationCatalog.text("ui.technology.path.performance");
                    case "PATH_B" -> LocalizationCatalog.text("ui.technology.path.miniaturization");
                    case "RESEARCH" -> LocalizationCatalog.text("ui.technology.path.research_improvement");
                    default -> LocalizationCatalog.text("ui.technology.none");
                })
                .findFirst().orElse(LocalizationCatalog.text("ui.technology.none"));
        Text optHeader = new Text(LocalizationCatalog.format("ui.technology.optimization_header", selectedPath,
                modifiers.effectMultiplier() * 100.0, modifiers.costMultiplier() * 100.0,
                development == null ? 0 : development.completedRefinements()));
        optHeader.setFill(Color.LIGHTCORAL);
        optHeader.setFont(Font.font("Verdana", FontWeight.BOLD, 9));

        FlowPane optControls = new FlowPane(10, 8);
        optControls.setAlignment(Pos.CENTER_LEFT);

        var policy = com.spaceconquest.engine.technology.ResearchPolicy.current();
        Button pathABtn = new Button(optimizationLabel("ui.technology.path_a", policy.performance()));
        boolean eligible = humanController != null && ApplicationProduction.canOptimize(playerEmpire, app.id(), technologies);
        eligible = eligible && (development == null || development.canChoosePath());
        pathABtn.setDisable(!eligible);
        pathABtn.setStyle("-fx-background-color: #2980b9; -fx-text-fill: white; -fx-font-size: 10px;");
        pathABtn.setOnAction(e -> {
            if (humanController != null) {
                humanController.stageCommand(new SelectOptimizationPathCommand(
                        playerEmpireId, app.id(), SelectOptimizationPathCommand.PATH_A_PERFORMANCE
                ));
                feedbackLabel.setText(LocalizationCatalog.format("ui.technology.optimization_queued",
                        LocalizationCatalog.text("ui.technology.path.performance"),
                        TechnologyDisplayNames.application(app.id(), app.name())));
                feedbackLabel.setTextFill(Color.LIGHTGREEN);
            }
        });

        Button pathBBtn = new Button(optimizationLabel("ui.technology.path_b", policy.miniaturization()));
        pathBBtn.setDisable(!eligible);
        pathBBtn.setStyle("-fx-background-color: #27ae60; -fx-text-fill: white; -fx-font-size: 10px;");
        pathBBtn.setOnAction(e -> {
            if (humanController != null) {
                humanController.stageCommand(new SelectOptimizationPathCommand(
                        playerEmpireId, app.id(), SelectOptimizationPathCommand.PATH_B_MINIATURIZATION
                ));
                feedbackLabel.setText(LocalizationCatalog.format("ui.technology.optimization_queued",
                        LocalizationCatalog.text("ui.technology.path.miniaturization"),
                        TechnologyDisplayNames.application(app.id(), app.name())));
                feedbackLabel.setTextFill(Color.LIGHTGREEN);
            }
        });

        optControls.getChildren().addAll(pathABtn, pathBBtn);
        optBox.getChildren().addAll(optHeader, optControls);
        if (development != null && development.pendingOutcome() != null)
            optBox.getChildren().add(createResearchDecisionControls(app, development.pendingOutcome()));
        return optBox;
    }

    private static String optimizationLabel(String fieldId, ResearchVarianceResult result) {
        return LocalizationCatalog.format("ui.technology.optimization_option", LocalizationCatalog.text(fieldId),
                (result.effectMultiplier() - 1) * 100, (result.costMultiplier() - 1) * 100, result.complexityShift());
    }

    private FlowPane createResearchDecisionControls(TechnicalApplication app, ResearchVarianceResult outcome) {
        Label result = new Label(LocalizationCatalog.format("ui.technology.outcome_details",
                LocalizationCatalog.text("ui.technology.outcome." + outcome.outcomeType().toLowerCase(java.util.Locale.ROOT)),
                outcome.effectMultiplier() * 100, outcome.costMultiplier() * 100, outcome.complexityShift()));
        result.setWrapText(true);
        result.maxWidthProperty().bind(javafx.beans.binding.Bindings.max(100, scrollPane.widthProperty().subtract(100)));
        result.setTextFill(Color.KHAKI);
        Button accept = new Button(LocalizationCatalog.text("ui.technology.accept_improvement"));
        accept.setDisable(humanController == null
                || ResearchVarianceResult.OPTIMIZED_SUCCESS.equals(outcome.outcomeType()));
        accept.setOnAction(event -> {
            humanController.stageCommand(new ResolveApplicationResearchCommand(playerEmpireId, app.id(), true));
            feedbackLabel.setText(LocalizationCatalog.format("ui.technology.decision_queued",
                    LocalizationCatalog.text("ui.technology.accepted"), TechnologyDisplayNames.application(app.id(), app.name())));
        });
        Button discard = new Button(LocalizationCatalog.text("ui.technology.discard_prototype"));
        discard.setDisable(humanController == null);
        discard.setOnAction(event -> {
            humanController.stageCommand(new ResolveApplicationResearchCommand(playerEmpireId, app.id(), false));
            feedbackLabel.setText(LocalizationCatalog.format("ui.technology.decision_queued",
                    LocalizationCatalog.text("ui.technology.discarded"), TechnologyDisplayNames.application(app.id(), app.name())));
        });
        FlowPane controls = new FlowPane(10, 8, result, accept, discard);
        controls.setAlignment(Pos.CENTER_LEFT);
        return controls;
    }

    private static String factorName(String factorId) {
        String key = "application.factor." + factorId.toLowerCase(java.util.Locale.ROOT).replace('-', '_') + ".name";
        return LocalizationCatalog.textOr(key, LocalizationCatalog.text("ui.technology.unknown_factor"));
    }

    private String researchMessage(String message) {
        return ResearchMessageDisplayText.translate(message, technologies);
    }
}

