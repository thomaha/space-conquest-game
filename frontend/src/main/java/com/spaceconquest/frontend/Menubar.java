package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.ai.EmpireAIController;
import com.spaceconquest.control.ai.IndependentCorporationDiplomacyController;
import com.spaceconquest.control.ai.IndependentCorporationResearchController;
import com.spaceconquest.control.ai.ShadowSyndicateAIController;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameClock;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.FleetEngagementRecord;
import com.spaceconquest.engine.combat.TacticalCombatProcessor;
import com.spaceconquest.engine.scenario.VictoryConditionChecker;
import com.spaceconquest.frontend.empire.EmpireView;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.prefs.Preferences;

import static com.almasb.fxgl.dsl.FXGL.*;

/**
 * The top-level navigation, command pipeline and real-time game-clock loop for the space conquest game.
 */
public class Menubar {

    private VBox root;
    private HBox campaignToolbar;
    private VBox detailPanel;
    private Label detailTitle;
    private Label detailText;
    private final List<VBox> overlayNodes = new ArrayList<>();

    private final HumanController humanController = new HumanController();
    private final Map<String, EmpireAIController> empireAIControllers = new LinkedHashMap<>();
    private final IndependentCorporationDiplomacyController independentCorporationDiplomacyController =
            new IndependentCorporationDiplomacyController(humanController.getCommandQueue());
    private final IndependentCorporationResearchController independentCorporationResearchController =
            new IndependentCorporationResearchController(humanController.getCommandQueue());
    private ShadowSyndicateAIController shadowSyndicateAIController;
    private String playerEmpireId = "terran_confederation";

    private final MenubarViewRegistry viewRegistry = new MenubarViewRegistry();
    private final MenubarClockController clockController = new MenubarClockController();
    private final Preferences preferences = createPreferences();
    private Button pauseButton;
    private boolean autoPauseOnCombat = loadAutoPauseOnCombat();
    private double subdailyCombatSeconds;
    private final CombatStartTracker combatStartTracker = new CombatStartTracker();
    private final MenubarNavigation navigation = new MenubarNavigation();
    private final AtomicLong worldGeneration = new AtomicLong();
    private volatile GameState publishedState;
    private final ExecutorService simulationExecutor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "space-conquest-simulation");
        thread.setDaemon(true);
        return thread;
    });

    private Main mainApp;

    private static Preferences createPreferences() {
        try {
            return Preferences.userNodeForPackage(Menubar.class);
        } catch (SecurityException exception) {
            return null;
        }
    }

    private boolean loadAutoPauseOnCombat() {
        if (preferences == null) return true;
        try {
            return preferences.getBoolean("autoPauseOnCombat", true);
        } catch (SecurityException exception) {
            return true;
        }
    }

    public HumanController getHumanController() {
        return humanController;
    }

    public Main getMainApp() {
        return mainApp;
    }

    public void submitSimulationTask(Runnable task) {
        simulationExecutor.execute(task);
    }

    public void invalidateWorldRefreshes() {
        worldGeneration.incrementAndGet();
        publishedState = null;
        combatStartTracker.reset();
    }

    GameState getPublishedState() {
        return publishedState;
    }

    public String getPlayerEmpireId() {
        return playerEmpireId;
    }

    public void setPlayerEmpireId(String empireId) {
        if (empireId != null && !empireId.isEmpty()) {
            if (!empireId.equals(playerEmpireId)) combatStartTracker.reset();
            this.playerEmpireId = empireId;
            viewRegistry.setPlayerEmpireId(empireId);
        }
    }

    public void updateAllViews(GameState state) {
        if (state == null) return;
        publishedState = state;
        viewRegistry.updateAllViews(state, humanController, playerEmpireId);
    }

    public TechnologyView getTechView() { return viewRegistry.getTechView(); }
    public GameMenuView getGameMenuView() { return viewRegistry.getGameMenuView(); }
    public GalaxyListView getGalaxyListView() { return viewRegistry.getGalaxyListView(); }
    public EmpireView getEmpireView() { return viewRegistry.getEmpireView(); }
    public CorporateView getCorporateView() { return viewRegistry.getCorporateView(); }
    public DiplomacyView getDiplomacyView() { return viewRegistry.getDiplomacyView(); }
    public CommercialHubView getCommercialHubView() { return viewRegistry.getCommercialHubView(); }
    public CampaignManagerView getCampaignManagerView() { return viewRegistry.getCampaignManagerView(); }
    public OrbitalStationView getOrbitalStationView() { return viewRegistry.getOrbitalStationView(); }
    public EspionageView getEspionageView() { return viewRegistry.getEspionageView(); }
    public TerraformingView getTerraformingView() { return viewRegistry.getTerraformingView(); }
    public MegastructureView getMegastructureView() { return viewRegistry.getMegastructureView(); }
    public GalacticSenateView getGalacticSenateView() { return viewRegistry.getGalacticSenateView(); }
    public GalaxyCanvasView getGalaxyCanvasView() { return viewRegistry.getGalaxyCanvasView(); }
    public ScenarioEditorView getScenarioEditorView() { return viewRegistry.getScenarioEditorView(); }
    public IndustryView getIndustryView() { return viewRegistry.getIndustryView(); }
    public ShipDesignerView getShipDesignerView() { return viewRegistry.getShipDesignerView(); }
    public FleetManagementView getFleetManagementView() { return viewRegistry.getFleetManagementView(); }
    public PlanetDetailView getPlanetDetailView() { return viewRegistry.getPlanetDetailView(); }
    public VictoryDefeatView getVictoryDefeatView() { return viewRegistry.getVictoryDefeatView(); }
    public TutorialOnboardingView getTutorialView() { return viewRegistry.getTutorialView(); }
    public EmpireCreationWizardView getEmpireWizardView() { return viewRegistry.getEmpireWizardView(); }
    public AudioSettingsView getAudioSettingsView() { return viewRegistry.getAudioSettingsView(); }
    public ScreenSettingsView getScreenSettingsView() { return viewRegistry.getScreenSettingsView(); }
    public AudioPlaybackManager getAudioPlaybackManager() { return viewRegistry.getAudioPlaybackManager(); }

    public int getSpeedIndex() {
        return clockController.getSpeedIndex();
    }

    public void restoreTime(LocalDateTime time, int speed) {
        clockController.restoreTime(time, speed);
    }

    public void setCampaignActive(boolean active) {
        if (campaignToolbar != null) {
            campaignToolbar.getChildren().stream().filter(Button.class::isInstance)
                    .map(Button.class::cast).forEach(button -> button.setDisable(!active));
        }
        if (!active) clockController.showNoCampaign();
    }

    public void showGameStartDialog() {
        startNewGameSetup();
    }

    public void startNewGameSetup() {
        hideAllPanels();
        openPage();
        if (getScenarioEditorView() != null) {
            getScenarioEditorView().show();
        }
    }

    public void build(Main mainApp) {
        this.mainApp = mainApp;
        root = new VBox(8);
        AccessibleUi.apply(root);

        shadowSyndicateAIController = new ShadowSyndicateAIController("shadow_syndicate_sol", humanController.getCommandQueue());

        viewRegistry.initViews(this, mainApp, humanController, playerEmpireId);

        double scale = ScreenSettingsManager.getInstance().getUiScale();
        root.getTransforms().setAll(new javafx.scene.transform.Scale(scale, scale, 0, 0));
        root.setPadding(new Insets(10));
        root.setAlignment(Pos.CENTER_LEFT);
        root.setStyle("-fx-background-color: rgba(12, 20, 42, 0.92); -fx-background-radius: 6;"
                + " -fx-border-color: rgba(120, 170, 255, 0.55); -fx-border-radius: 6;");
        root.setPrefWidth((getAppWidth() - 20) / scale);

        HBox navigationBox = buildToolbar();
        root.getChildren().add(navigationBox);

        buildDetailPanel(scale);

        setupOverlayEventInterception(root);
        setupOverlayEventInterception(detailPanel);

        if (root.getParent() == null) {
            root.setTranslateX(10);
            root.setTranslateY(10);
            addUINode(root);
        }
        if (detailPanel.getParent() == null) {
            addUINode(detailPanel);
        }

        registerAllOverlays();
        clockController.init(this::handleSimulationPulse, this::submitSpeedChange);
    }

    private HBox buildToolbar() {
        HBox toolbar = new HBox(6);
        campaignToolbar = toolbar;
        toolbar.setAlignment(Pos.CENTER_LEFT);

        toolbar.getChildren().addAll(
                buildNavButton(LocalizationCatalog.text("ui.navigation.empire"), this::showEmpireView),
                buildNavButton(LocalizationCatalog.text("ui.navigation.diplomacy"), () -> getDiplomacyView().show()),
                buildNavButton(LocalizationCatalog.text("ui.navigation.technology"), this::showTechView),
                buildNavButton(LocalizationCatalog.text("ui.navigation.shipyard"), this::showShipyardView),
                buildNavButton(LocalizationCatalog.text("ui.navigation.fleets"), this::showFleetsView),
                buildNavButton(LocalizationCatalog.text("ui.navigation.trade"), this::showCommercialHubView),
                buildNavButton(LocalizationCatalog.text("ui.navigation.espionage"), this::showEspionageView),
                buildNavButton(LocalizationCatalog.text("ui.navigation.senate"), this::showSenateView),
                buildNavButton(LocalizationCatalog.text("ui.navigation.systems"), this::showCanvasView),
                navigation.createSpecialButton(LocalizationCatalog.text("ui.navigation.tutorial"), MenubarNavigation.STYLE_TUTORIAL_NORMAL, this::showTutorialView),
                navigation.createNavButton(LocalizationCatalog.text("ui.navigation.galaxy_map"), this::showGalaxyView)
        );

        VBox timeView = new VBox(2, clockController.getClockLabel(), clockController.getSpeedLabel());
        timeView.setAlignment(Pos.CENTER_RIGHT);
        HBox.setHgrow(timeView, Priority.ALWAYS);

        Button slower = MenubarNavigation.createSmallButton("−");
        slower.setTooltip(new Tooltip(LocalizationCatalog.text("ui.time.decrease_speed")));
        slower.setOnAction(e -> clockController.changeSpeed(-1));

        pauseButton = MenubarNavigation.createSmallButton("Ⅱ");
        clockController.bindPauseButton(pauseButton);
        pauseButton.setTooltip(new Tooltip(LocalizationCatalog.text("ui.time.pause_resume")));
        pauseButton.setOnAction(e -> clockController.togglePaused(pauseButton));

        CheckBox autoPause = new CheckBox(LocalizationCatalog.text("ui.time.auto_pause_combat"));
        autoPause.setSelected(autoPauseOnCombat);
        autoPause.setTooltip(new Tooltip(LocalizationCatalog.text("ui.time.auto_pause_combat_tooltip")));
        autoPause.setStyle("-fx-text-fill: white;");
        autoPause.selectedProperty().addListener((observable, oldValue, selected) -> {
            autoPauseOnCombat = selected;
            if (preferences != null) {
                try {
                    preferences.putBoolean("autoPauseOnCombat", selected);
                } catch (SecurityException ignored) {
                    // Optional UI preference persistence may be unavailable in restricted environments.
                }
            }
        });

        Button faster = MenubarNavigation.createSmallButton("+");
        faster.setTooltip(new Tooltip(LocalizationCatalog.text("ui.time.increase_speed")));
        faster.setOnAction(e -> clockController.changeSpeed(1));

        Button gameMenu = new Button(LocalizationCatalog.text("ui.game_menu.title"));
        gameMenu.setStyle(MenubarNavigation.STYLE_NORMAL);
        gameMenu.setPrefHeight(52);
        gameMenu.setCursor(javafx.scene.Cursor.HAND);
        gameMenu.setOnAction(e -> toggleGameMenu());

        HBox timeControls = new HBox(4, timeView, slower, pauseButton, faster, autoPause, gameMenu);
        timeControls.setAlignment(Pos.CENTER_RIGHT);
        toolbar.getChildren().add(timeControls);

        return toolbar;
    }

    private Button buildNavButton(String text, Runnable action) {
        return navigation.createNavButton(text, () -> {
            hideAllPanels();
            openPage();
            action.run();
        });
    }

    private void showTutorialView() {
        hideAllPanels();
        openPage();
        getTutorialView().show();
    }

    private void showGalaxyView() {
        hideAllPanels();
        GameState state = publishedState;
        getGalaxyListView().show(state == null ? List.of() : state.solarSystems());
    }

    private void showEmpireView() {
        getEmpireView().show();
    }

    private void showTechView() {
        GameState state = publishedState;
        if (state != null) {
            getTechView().setResearchProjects(state.researchProjects());
        }
        getTechView().show();
    }

    private void showShipyardView() {
        GameState state = publishedState;
        if (state != null) {
            getShipDesignerView().updateData(state);
        }
        getShipDesignerView().show();
    }

    private void showFleetsView() {
        GameState state = publishedState;
        if (state != null) {
            getFleetManagementView().updateData(state);
        }
        getFleetManagementView().show();
    }

    private void showCommercialHubView() {
        GameState state = publishedState;
        if (state != null) {
            getCommercialHubView().updateData(state);
            getCommercialHubView().show(state.commercialHubs(), state.tradeRoutes());
        } else {
            getCommercialHubView().show(List.of(), List.of());
        }
    }

    private void showEspionageView() {
        GameState state = publishedState;
        if (state != null) {
            getEspionageView().updateData(state);
        }
        getEspionageView().show();
    }

    private void showSenateView() {
        GameState state = publishedState;
        if (state != null) {
            getGalacticSenateView().updateData(state);
        }
        getGalacticSenateView().show();
    }

    private void showCanvasView() {
        GameState state = publishedState;
        if (state != null) {
            getGalaxyCanvasView().updateData(state);
        }
        getGalaxyCanvasView().show();
    }

    private void buildDetailPanel(double scale) {
        detailPanel = new VBox(8);
        detailTitle = new Label();
        detailText = new Label();

        detailTitle.setTextFill(Color.WHITE);
        detailTitle.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");
        detailText.setTextFill(Color.LIGHTGRAY);
        detailText.setWrapText(true);

        Button close = MenubarNavigation.createSmallButton("X");
        close.setOnAction(e -> {
            detailPanel.setVisible(false);
            closePage();
        });

        HBox detailHeader = new HBox(detailTitle, close);
        detailHeader.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(detailTitle, Priority.ALWAYS);

        detailPanel.getTransforms().setAll(new javafx.scene.transform.Scale(scale, scale, 0, 0));
        detailPanel.getChildren().addAll(detailHeader, detailText);
        detailPanel.setPadding(new Insets(14));
        detailPanel.setPrefWidth(300);
        detailPanel.setTranslateX(20 * scale);
        detailPanel.setTranslateY(95 * scale);
        detailPanel.setVisible(false);
        detailPanel.setStyle("-fx-background-color: rgba(25, 38, 75, 0.94); -fx-background-radius: 6;"
                + " -fx-border-color: rgba(120, 170, 255, 0.7); -fx-border-radius: 6;");
    }

    private void registerAllOverlays() {
        overlayNodes.clear();
        for (VBox node : viewRegistry.getAllOverlayRoots()) {
            centerAndAddOverlay(node);
        }
    }

    public static void setupOverlayEventInterception(Region node) {
        if (node == null) return;
        node.setPickOnBounds(true);
        node.addEventHandler(MouseEvent.MOUSE_PRESSED, Event::consume);
        node.addEventHandler(MouseEvent.MOUSE_RELEASED, Event::consume);
        node.addEventHandler(MouseEvent.MOUSE_CLICKED, Event::consume);
        node.addEventHandler(MouseEvent.MOUSE_DRAGGED, Event::consume);
        node.addEventHandler(ScrollEvent.SCROLL, Event::consume);
    }

    private void centerAndAddOverlay(VBox node) {
        if (node != null) {
            setupOverlayEventInterception(node);
            if (!overlayNodes.contains(node)) {
                overlayNodes.add(node);
            }
            if (node.getParent() == null) {
                double scale = ScreenSettingsManager.getInstance().getUiScale();
                double targetWidth = Math.max(300, (getAppWidth() / scale) - 20);
                double targetHeight = Math.max(200, (getAppHeight() / scale) - 80);
                node.setPrefSize(targetWidth, targetHeight);
                node.setMinSize(targetWidth, targetHeight);
                node.setMaxSize(targetWidth, targetHeight);
                node.getTransforms().setAll(new javafx.scene.transform.Scale(scale, scale, 0, 0));
                node.setTranslateX(10 * scale);
                node.setTranslateY(70 * scale);
                addUINode(node);
            }
        }
    }

    public boolean isAnyOverlayVisible() {
        if (detailPanel != null && detailPanel.isVisible()) {
            return true;
        }
        for (VBox overlay : overlayNodes) {
            if (overlay != null && overlay.isVisible()) {
                return true;
            }
        }
        return false;
    }

    public void hideAllPanels() {
        if (detailPanel != null) {
            detailPanel.setVisible(false);
        }
        navigation.setActiveButton(null);
        viewRegistry.hideAll();
    }

    public void toggleGameMenu() {
        if (getGameMenuView() != null) {
            if (getGameMenuView().getRoot().isVisible()) {
                getGameMenuView().hide();
            } else {
                hideAllPanels();
                openPage();
                getGameMenuView().show();
            }
        }
    }

    public void openPage() {
        clockController.openPage();
    }

    public void showPlanetDetails(PlanetaryBodyEntry body) {
        if (body == null || publishedState == null) return;
        hideAllPanels();
        openPage();
        var view = getPlanetDetailView();
        view.updateData(publishedState);
        view.setSelectedBody(body);
        view.show();
    }

    public void showIndustryForBody(String bodyId) {
        if (bodyId == null) return;
        hideAllPanels();
        openPage();
        getIndustryView().showForBody(bodyId);
    }

    public void closePage() {
        if (mainApp != null && !mainApp.hasActiveCampaign()) {
            clockController.showNoCampaign();
            navigation.setActiveButton(null);
            return;
        }
        clockController.closePage();
        navigation.setActiveButton(null);
    }

    private void submitSpeedChange(GameClock.ClockSpeed speed) {
        if (mainApp != null) {
            simulationExecutor.execute(() -> {
                synchronized (mainApp.getEngine()) {
                    mainApp.getEngine().getGameClock().setSpeed(speed);
                    boolean minuteCombat = speed == GameClock.ClockSpeed.SPEED_1_MIN;
                    mainApp.getEngine().setSubdailyCombatEnabled(minuteCombat);
                    if (!minuteCombat) subdailyCombatSeconds = 0.0;
                }
            });
        }
    }

    private void handleSimulationPulse(double realSeconds) {
        if (mainApp == null || !mainApp.hasActiveCampaign()) return;
        long generation = worldGeneration.get();
        simulationExecutor.execute(() -> {
            GameState state = null;
            VictoryConditionChecker.VictoryCheckResult victoryResult = null;
            LocalDateTime time;
            boolean autoPausedForCombat = false;
            FleetEngagementRecord combatFocusEncounter = null;
            synchronized (mainApp.getEngine()) {
                GameClock gameClock = mainApp.getEngine().getGameClock();
                boolean minuteCombat = gameClock.getSpeed() == GameClock.ClockSpeed.SPEED_1_MIN;
                mainApp.getEngine().setSubdailyCombatEnabled(minuteCombat);
                int dueTurns = gameClock.update(realSeconds);
                int processedTurns = 0;
                for (int i = 0; i < dueTurns; i++) {
                    GameState currentState = mainApp.getEngine().getGameState();
                    updateEmpireAIControllers(currentState);
                    if (shadowSyndicateAIController != null) shadowSyndicateAIController.onGameStateUpdate(currentState);
                    humanController.getCommandQueue().processCommands(mainApp.getEngine());
                    mainApp.getEngine().processScheduledTurn();
                    processedTurns++;
                    GameState turnState = mainApp.getEngine().getGameState();
                    FleetEngagementRecord startedEncounter = combatStartTracker.combatStarted(currentState, turnState, playerEmpireId);
                    if (autoPauseOnCombat && startedEncounter != null) {
                        combatFocusEncounter = startedEncounter;
                        gameClock.discardScheduledTurns(dueTurns - processedTurns);
                        autoPausedForCombat = true;
                        break;
                    }
                }
                int combatIntervals = minuteCombat ? collectMinuteCombatIntervals(realSeconds, gameClock) : 0;
                for (int i = 0; i < combatIntervals && !autoPausedForCombat; i++) {
                    GameState currentState = mainApp.getEngine().getGameState();
                    humanController.getCommandQueue().processCommands(mainApp.getEngine());
                    GameState combatState = mainApp.getEngine().processCombatInterval();
                    FleetEngagementRecord startedEncounter = combatStartTracker.combatStarted(currentState, combatState, playerEmpireId);
                    if (autoPauseOnCombat && startedEncounter != null) {
                        combatFocusEncounter = startedEncounter;
                        autoPausedForCombat = true;
                    }
                }
                time = gameClock.getGameTime();
                if (dueTurns > 0 || combatIntervals > 0) {
                    state = mainApp.getEngine().getGameState();
                    VictoryConditionChecker checker = mainApp.getEngine().getVictoryConditionChecker();
                    if (checker != null) {
                        victoryResult = checker.evaluateVictory(state, mainApp.getEngine().getCampaignSetup(),
                                state.galacticCommunity(), state.megastructures());
                    }
                }
            }
            GameState stateForUi = state;
            VictoryConditionChecker.VictoryCheckResult victoryForUi = victoryResult;
            boolean autoPauseForUi = autoPausedForCombat;
            FleetEngagementRecord focusEncounterForUi = combatFocusEncounter;
            Platform.runLater(() -> {
                if (generation != worldGeneration.get()) return;
                if (autoPauseForUi) {
                    hideAllPanels();
                    if (focusEncounterForUi != null) mainApp.focusCombat(focusEncounterForUi, stateForUi);
                    clockController.pauseForEvent(pauseButton);
                }
                clockController.displayTime(time);
                if (stateForUi != null) refreshAfterTurn(stateForUi, victoryForUi);
            });
        });
    }

    private int collectMinuteCombatIntervals(double realSeconds, GameClock gameClock) {
        subdailyCombatSeconds += realSeconds * gameClock.getSpeed().getRateMultiplier() * 3_600.0;
        int intervals = (int) Math.floor(subdailyCombatSeconds / TacticalCombatProcessor.SECONDS_PER_ROUND);
        subdailyCombatSeconds -= intervals * TacticalCombatProcessor.SECONDS_PER_ROUND;
        return intervals;
    }

    private void updateEmpireAIControllers(GameState state) {
        Set<String> activeEmpireIds = state.empires().stream()
                .map(Empire::id)
                .filter(empireId -> !empireId.equals(playerEmpireId))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        empireAIControllers.keySet().retainAll(activeEmpireIds);
        for (String empireId : activeEmpireIds) {
            empireAIControllers.computeIfAbsent(empireId,
                    id -> new EmpireAIController(id, humanController.getCommandQueue()));
        }
        empireAIControllers.values().forEach(controller -> controller.onGameStateUpdate(state));
        independentCorporationDiplomacyController.onGameStateUpdate(state);
        independentCorporationResearchController.onGameStateUpdate(state);
    }

    private void refreshAfterTurn(GameState state, VictoryConditionChecker.VictoryCheckResult victoryResult) {
        publishedState = state;
        humanController.onGameStateUpdate(state);
        if (mainApp != null) mainApp.updateCombatPresentation(state, playerEmpireId);
        viewRegistry.refreshOnTick(state);
        if (victoryResult != null && victoryResult.isVictoryAchieved()
                && getVictoryDefeatView() != null && !getVictoryDefeatView().isSandboxModeActive()) {
            getVictoryDefeatView().showVictory(victoryResult, playerEmpireId, state);
        }
    }

    public List<FleetEngagementRecord> restoreCombatState(GameState state) {
        List<FleetEngagementRecord> activeEncounters = combatStartTracker.restoreActiveEncounters(state, playerEmpireId);
        if (!autoPauseOnCombat || activeEncounters.isEmpty()) return activeEncounters;
        hideAllPanels();
        clockController.pauseForEvent(pauseButton);
        return activeEncounters;
    }

    public void focusRestoredCombat(List<FleetEngagementRecord> encounters, GameState state) {
        if (autoPauseOnCombat && encounters != null && !encounters.isEmpty() && mainApp != null) {
            mainApp.focusCombat(encounters.getLast(), state);
        }
    }
}
