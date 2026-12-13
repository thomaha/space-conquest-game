package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.MoveFleetCommand;
import com.spaceconquest.control.command.MoveFleetLocalCommand;
import com.spaceconquest.control.command.QueueShipBuildCommand;
import com.spaceconquest.control.command.LoadOrbitalCargoCommand;
import com.spaceconquest.control.command.LoadSurfaceCargoCommand;
import com.spaceconquest.control.command.LoadPassengersCommand;
import com.spaceconquest.control.command.AssignShipCrewCommand;
import com.spaceconquest.control.command.DisembarkShipCrewCommand;
import com.spaceconquest.control.command.LoadTroopsCommand;
import com.spaceconquest.control.command.InvadePlanetCommand;
import com.spaceconquest.control.command.RefuelShipCommand;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.market.MarketHubPricing;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.habitation.PassengerStasis;
import com.spaceconquest.engine.habitation.PassengerManifest;
import com.spaceconquest.engine.governance.DiplomacyProcessor;
import com.spaceconquest.control.command.SetFleetStanceCommand;
import com.spaceconquest.control.command.TargetSubsystemCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.ShipConstructionOrder;
import com.spaceconquest.engine.ship.ShipConstructionRequirements;
import com.spaceconquest.engine.ship.ShipManufacturingCapacity;
import com.spaceconquest.engine.ship.ShipyardWorkCapacity;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.FleetPositioning;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.InterstellarTravel;
import com.spaceconquest.engine.ship.ShipRole;
import com.spaceconquest.engine.ship.PropulsionCatalog;
import com.spaceconquest.engine.combat.TacticalCombatProcessor;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.util.StringConverter;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Interactive UI panel for monitoring fleet dispositions, warp transits, fuel reserves, shipyard commissioning and fleet stances.
 */
public class FleetManagementView {
    private record MaterialReadiness(boolean fullyAvailable, boolean completePrice,
                                     double estimatedCost) {}

    private VBox root;
    private VBox content;
    private ScrollPane scrollPane;
    private Label feedbackLabel;
    private final Menubar menubar;
    private HumanController humanController;
    private String playerEmpireId = "terran_confederation";
    private final List<Fleet> activeFleets = new ArrayList<>();
    private final List<ShipConstructionOrder> constructionOrders = new ArrayList<>();
    private final List<String> buildSystemIds = new ArrayList<>();
    private final List<ShipDesign> buildDesigns = new ArrayList<>();
    private GameState snapshot;
    private final java.util.Set<String> expandedRepairFleets = new java.util.HashSet<>();
    private final java.util.Set<String> expandedSensorFleets = new java.util.HashSet<>();
    private final java.util.Set<String> expandedWeaponFleets = new java.util.HashSet<>();

    public FleetManagementView(Menubar menubar) {
        this.menubar = menubar;
    }

    public void setHumanController(HumanController controller) {
        this.humanController = controller;
    }

    public void setPlayerEmpireId(String empireId) {
        if (empireId != null && !empireId.isEmpty()) {
            this.playerEmpireId = empireId;
        }
    }

    public void initializeAfterConstruction() {
        build();
    }

    private void build() {
        root = new VBox(15);
        content = new VBox(12);
        scrollPane = new ScrollPane(content);

        root.setPadding(new Insets(20));
        root.setStyle("-fx-background-color: rgba(10, 18, 38, 0.96); " +
                "-fx-border-color: #e17055; -fx-border-width: 2; " +
                "-fx-border-radius: 10; -fx-background-radius: 10;");
        root.setPrefSize(920, 700);

        Text title = new Text(LocalizationCatalog.text("ui.fleets.title"));
        title.setFill(Color.WHITE);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 22));

        Button closeButton = new Button(LocalizationCatalog.text("ui.common.close"));
        closeButton.setStyle("-fx-background-color: #c0392b; -fx-text-fill: white; -fx-font-weight: bold;");
        closeButton.setOnAction(e -> hide());

        HBox header = new HBox(title);
        header.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(title, Priority.ALWAYS);

        javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        header.getChildren().addAll(spacer, closeButton);

        feedbackLabel = new Label(LocalizationCatalog.text("ui.fleets.ready"));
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
        renderContent();
        root.setVisible(true);
        root.toFront();
    }

    public void hide() {
        root.setVisible(false);
        if (menubar != null) {
            menubar.closePage();
        }
    }

    public void updateFleets(List<Fleet> fleets) {
        activeFleets.clear();
        if (fleets != null) {
            activeFleets.addAll(fleets);
        }
        if (root.isVisible()) {
            renderContent();
        }
    }

    public void updateData(GameState state) {
        if (state == null) return;
        snapshot = state;
        activeFleets.clear();
        activeFleets.addAll(state.fleets());
        constructionOrders.clear();
        constructionOrders.addAll(state.shipConstructionOrders().stream()
                .filter(order -> playerEmpireId.equals(order.ownerEntityId())).toList());
        buildSystemIds.clear();
        state.empires().stream().filter(empire -> playerEmpireId.equals(empire.id()))
                .findFirst().ifPresent(empire -> {
                    var systems = new java.util.TreeSet<>(empire.controlledSystemIds());
                    addLicensedYardSystems(state, systems);
                    buildSystemIds.addAll(systems);
                });
        buildDesigns.clear();
        buildDesigns.addAll(state.shipDesigns().stream()
                .filter(design -> playerEmpireId.equals(design.ownerEntityId())
                        && !design.isProprietaryCorporateDesign() && !design.isRealizedEquipmentSnapshot()).toList());
        if (root.isVisible()) renderContent();
    }

    private void addLicensedYardSystems(GameState state, java.util.Set<String> systems) {
        var scopes = com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy.ConstructionType.values();
        state.orbitalStations().stream().filter(station -> station.modules().stream().anyMatch(module -> {
            var yard = com.spaceconquest.engine.ship.ShipyardTechnology.yard(module.type());
            return yard != null && yard.buildsShips() && yard.baseComplexity() > 0;
        })).filter(station -> java.util.Arrays.stream(scopes).anyMatch(scope ->
                com.spaceconquest.engine.ship.ShipyardAccess.permitted(state, playerEmpireId,
                        station.ownerEntityId(), station.systemId(), scope)))
                .map(com.spaceconquest.engine.macrostructure.OrbitalStation::systemId).forEach(systems::add);
        state.industrialFacilities().stream().filter(facility ->
                com.spaceconquest.engine.ship.ShipyardTechnology.isSurface(facility.applicationId()))
                .map(facility -> new java.util.AbstractMap.SimpleImmutableEntry<>(facility.ownerEntityId(),
                        com.spaceconquest.engine.industry.ConstructionMaterials.systemForBody(state, facility.planetId())))
                .filter(entry -> entry.getValue() != null && java.util.Arrays.stream(scopes).anyMatch(scope ->
                        com.spaceconquest.engine.ship.ShipyardAccess.permitted(state, playerEmpireId,
                                entry.getKey(), entry.getValue(), scope)))
                .map(java.util.Map.Entry::getValue).forEach(systems::add);
    }

    private void renderContent() {
        content.getChildren().clear();

        // 1. Shipyard Construction Queue Section
        content.getChildren().add(createShipyardQueueSection());
        content.getChildren().add(createOrbitalCargoSection());
        content.getChildren().add(FleetOrganizationCard.create(snapshot, playerEmpireId, humanController, feedbackLabel));
        content.getChildren().add(IndependentShipsCard.create(snapshot, playerEmpireId, () -> snapshot,
                humanController, feedbackLabel));
        content.getChildren().add(FleetFuelSharingCard.create(snapshot, playerEmpireId, humanController, feedbackLabel));
        content.getChildren().add(ShipRefitCard.create(snapshot, playerEmpireId, () -> snapshot, humanController));

        // 2. Active Fleets Section
        content.getChildren().add(createActiveFleetsSection());
    }

    private VBox createShipyardQueueSection() {
        VBox section = new VBox(10);
        section.setPadding(new Insets(12));
        section.setStyle("-fx-background-color: rgba(25, 45, 75, 0.75); -fx-background-radius: 8; -fx-border-color: #e17055; -fx-border-width: 1; -fx-border-radius: 8;");

        Text title = new Text(LocalizationCatalog.text("ui.fleets.construction.title"));
        title.setFill(Color.LIGHTCORAL);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 15));

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(8);

        Label sysLbl = new Label(LocalizationCatalog.text("ui.fleets.construction.system"));
        sysLbl.setTextFill(Color.LIGHTCYAN);
        ComboBox<String> sysCombo = new ComboBox<>();
        sysCombo.setId("shipyard-system");
        sysCombo.getItems().addAll(buildSystemIds);
        sysCombo.setConverter(new StringConverter<>() {
            @Override public String toString(String id) { return systemName(id); }
            @Override public String fromString(String name) { return buildSystemIds.stream()
                    .filter(id -> systemName(id).equals(name)).findFirst().orElse(null); }
        });
        if (!buildSystemIds.isEmpty()) sysCombo.setValue(buildSystemIds.getFirst());

        Label designLbl = new Label(LocalizationCatalog.text("ui.fleets.construction.blueprint"));
        designLbl.setTextFill(Color.LIGHTCYAN);
        ComboBox<ShipDesign> designCombo = new ComboBox<>();
        designCombo.getItems().addAll(buildDesigns);
        designCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(ShipDesign design) {
                return design == null ? "" : design.name() + " ["
                        + LocalizationCatalog.text("ui.ship_designer.designation."
                        + design.designation().name().toLowerCase(java.util.Locale.ROOT))
                        + "] [" + ShipCapabilityDisplayNames.summary(design) + "]";
            }

            @Override
            public ShipDesign fromString(String value) {
                return null;
            }
        });
        if (!buildDesigns.isEmpty()) designCombo.setValue(buildDesigns.getFirst());

        Button queueBtn = new Button(LocalizationCatalog.text("ui.fleets.construction.queue"));
        queueBtn.setStyle("-fx-background-color: #e17055; -fx-text-fill: white; -fx-font-weight: bold;");
        VBox readinessPreview = new VBox(5);
        Runnable refreshReadiness = () -> {
            readinessPreview.getChildren().setAll(buildReadinessPreview(
                    sysCombo.getValue(), designCombo.getValue()));
            QueueShipBuildCommand command = new QueueShipBuildCommand(playerEmpireId,
                    designCombo.getValue() == null ? null : designCombo.getValue().id(),
                    sysCombo.getValue());
            if (snapshot == null) {
                queueBtn.setDisable(true);
                return;
            }
            boolean valid = command.validate(snapshot);
            if (!valid) valid = command.validateForFinancing(snapshot);
            queueBtn.setDisable(!valid);
        };
        sysCombo.valueProperty().addListener((observable, old, selected) -> refreshReadiness.run());
        designCombo.valueProperty().addListener((observable, old, selected) -> refreshReadiness.run());

        queueBtn.setOnAction(e -> {
            if (humanController != null && designCombo.getValue() != null
                    && sysCombo.getValue() != null) {
                ShipDesign selectedDesign = designCombo.getValue();
                String selectedSystem = sysCombo.getValue();
                GameState requestedSnapshot = snapshot;
                var ordinary = new QueueShipBuildCommand(playerEmpireId, selectedDesign.id(), selectedSystem);
                queueBtn.setDisable(true);
                feedbackLabel.setText(LocalizationCatalog.text("ui.finance.loan.calculating"));
                FrontendWorkPool.supplyAsync(() -> inspectBuildFinancing(requestedSnapshot, ordinary))
                        .whenComplete((preview, failure) -> javafx.application.Platform.runLater(() -> {
                            if (snapshot != requestedSnapshot || failure != null || preview == null) return;
                            if (preview.shortfall() <= 0.000001 || preview.offers().isEmpty()) {
                                humanController.stageCommand(ordinary);
                                showBuildQueued(selectedDesign, selectedSystem);
                            } else {
                                var result = InvestmentLoanConfirmation.offerPrepared(humanController,
                                        "ship_construction_purchase", preview.shortfall(), preview.offers());
                                if (result == InvestmentLoanConfirmation.Result.STAGED) showBuildQueued(selectedDesign, selectedSystem);
                                else if (result == InvestmentLoanConfirmation.Result.NO_OFFER)
                                    feedbackLabel.setText(LocalizationCatalog.text("ui.finance.loan.unavailable"));
                                else feedbackLabel.setText(LocalizationCatalog.text("ui.finance.loan.cancelled"));
                                feedbackLabel.setTextFill(result == InvestmentLoanConfirmation.Result.STAGED
                                        ? Color.LIGHTGREEN : Color.LIGHTCYAN);
                            }
                            queueBtn.setDisable(false);
                        }));
            }
        });

        grid.add(sysLbl, 0, 0);
        grid.add(sysCombo, 1, 0);
        grid.add(designLbl, 2, 0);
        grid.add(designCombo, 3, 0);
        refreshReadiness.run();
        section.getChildren().addAll(title, grid, readinessPreview, queueBtn);
        appendConstructionOrders(section);
        return section;
    }

    private record ShipBuildFinancing(double shortfall,
            List<com.spaceconquest.control.command.InvestmentLoanOffers.Offer> offers) {}

    private ShipBuildFinancing inspectBuildFinancing(GameState state, QueueShipBuildCommand ordinary) {
        var purchase = new com.spaceconquest.control.command.FinancedQueueShipBuildCommand(
                playerEmpireId, ordinary.designId(), ordinary.systemId());
        String ownerType = com.spaceconquest.control.command.InvestmentOrderPurchaseQuote.ownerType(state, playerEmpireId);
        var total = com.spaceconquest.control.command.InvestmentOrderPurchaseQuote.totalCost(
                state, ownerType, playerEmpireId, purchase);
        if (total.isEmpty()) return new ShipBuildFinancing(0, List.of());
        double shortfall = total.getAsDouble()
                - com.spaceconquest.engine.economy.EconomicOwnership.cash(state, playerEmpireId);
        if (shortfall <= 0.000001) return new ShipBuildFinancing(0, List.of());
        var offers = com.spaceconquest.control.command.InvestmentLoanOffers.forPurchase(state, ownerType,
                playerEmpireId, "ship_construction_purchase", shortfall, purchase);
        return new ShipBuildFinancing(shortfall, offers);
    }

    private void showBuildQueued(ShipDesign design, String systemId) {
        feedbackLabel.setText(LocalizationCatalog.format("ui.fleets.construction_queued",
                design.name(), systemName(systemId)));
        feedbackLabel.setTextFill(Color.LIGHTGREEN);
    }

    private void appendConstructionOrders(VBox section) {
        if (constructionOrders.isEmpty()) {
            section.getChildren().add(new Label(LocalizationCatalog.text("ui.fleets.construction.none")));
            return;
        }
        for (ShipConstructionOrder order : constructionOrders) {
            double work = order.requiredWorkHours() <= 0 ? 100
                    : 100 * order.accumulatedWorkHours() / order.requiredWorkHours();
            double required = order.requiredMaterialsKg().values().stream().mapToDouble(Double::doubleValue).sum();
            double consumed = order.consumedMaterialsKg().values().stream().mapToDouble(Double::doubleValue).sum();
            double materials = required <= 0 ? 100 : 100 * consumed / required;
            String typeKey = "ui.ship_designer.designation." + order.constructionType().name()
                    .toLowerCase(java.util.Locale.ROOT);
            Label progress = new Label(LocalizationCatalog.format("ui.fleets.ship_construction_progress",
                    designName(order.designId()), systemName(order.systemId()), work, materials)
                    + " | " + LocalizationCatalog.text(typeKey));
            progress.setTextFill(Color.LIGHTCYAN);
            section.getChildren().add(progress);
        }
    }

    private List<javafx.scene.Node> buildReadinessPreview(String systemId, ShipDesign design) {
        List<javafx.scene.Node> lines = new ArrayList<>();
        Text heading = new Text(LocalizationCatalog.text("ui.fleets.construction.readiness"));
        heading.setFill(Color.LIGHTBLUE);
        heading.setFont(Font.font("Verdana", FontWeight.BOLD, 12));
        lines.add(heading);
        if (snapshot == null || systemId == null || design == null) {
            lines.add(readinessText(LocalizationCatalog.text("ui.fleets.readiness.select_prompt"),
                    Color.LIGHTGRAY));
            return lines;
        }

        QueueShipBuildCommand command = new QueueShipBuildCommand(playerEmpireId, design.id(), systemId);
        ShipConstructionRequirements.Estimate estimate =
                ShipConstructionRequirements.estimate(design);
        String yardEntityId = command.resolveYardEntity(snapshot);
        lines.add(readinessText(LocalizationCatalog.format("ui.fleets.readiness.complexity",
                ShipManufacturingCapacity.requiredComplexity(design)), Color.LIGHTCYAN));
        if (yardEntityId == null) {
            lines.add(readinessText(LocalizationCatalog.text("ui.fleets.readiness.no_yard"),
                    Color.SALMON));
        }
        CommercialHub hub = yardEntityId == null ? null : snapshot.commercialHubs().stream()
                .filter(item -> yardEntityId.equals(item.entityId())).findFirst().orElse(null);
        if (yardEntityId != null && hub == null) {
            lines.add(readinessText(LocalizationCatalog.text("ui.fleets.readiness.no_hub"),
                    Color.SALMON));
        }

        if (yardEntityId != null) lines.add(readinessText(LocalizationCatalog.format(
                "ui.fleets.readiness.build_site", destinationName(yardEntityId),
                ShipManufacturingCapacity.forYard(snapshot, playerEmpireId, systemId, yardEntityId)),
                Color.GAINSBORO));
        ShipyardWorkCapacity.Profile profile = yardEntityId == null
                ? null : ShipyardWorkCapacity.forYard(snapshot, playerEmpireId,
                systemId, yardEntityId);
        if (profile == null) {
            lines.add(readinessText(LocalizationCatalog.format("ui.fleets.readiness.base_work",
                    estimate.workUnits()), Color.LIGHTCYAN));
        } else {
            appendWorkProfile(lines, profile, estimate, systemId, yardEntityId);
        }

        MaterialReadiness materials = appendMaterialReadiness(lines, hub, estimate);
        appendCostReadiness(lines, materials, snapshot.empires().stream()
                .filter(item -> playerEmpireId.equals(item.id())).findFirst().orElse(null));
        if (!command.validate(snapshot)) {
            lines.add(readinessText(LocalizationCatalog.text("ui.fleets.readiness.ineligible"),
                    Color.SALMON));
        }
        return lines;
    }

    private void appendWorkProfile(List<javafx.scene.Node> lines,
                                   ShipyardWorkCapacity.Profile profile,
                                   ShipConstructionRequirements.Estimate estimate,
                                   String systemId, String yardEntityId) {
        lines.add(readinessText(LocalizationCatalog.format("ui.fleets.readiness.yard_profile",
                yardTypeName(profile.yardType()), profile.baseWorkPerDay()), Color.LIGHTCYAN));
        snapshot.industrialFacilities().stream()
                .filter(facility -> yardEntityId.equals(facility.planetId())
                        && playerEmpireId.equals(facility.ownerEntityId())
                        && com.spaceconquest.engine.ship.ShipyardTechnology.isSurface(facility.applicationId()))
                .findFirst().ifPresent(facility -> lines.add(readinessText(
                        LocalizationCatalog.format("ui.fleets.readiness.surface_tier", facility.tier(),
                                facility.isUndergoingExpansion()
                                        ? LocalizationCatalog.text("ui.fleets.readiness.upgrading") : ""),
                        Color.GAINSBORO)));
        snapshot.orbitalStations().stream()
                .filter(station -> yardEntityId.equals(station.id()))
                .findFirst().ifPresent(station -> station.modules().stream()
                        .filter(ShipyardWorkCapacity::isYardWorkforceModule)
                        .forEach(module -> lines.add(readinessText(
                                LocalizationCatalog.format("ui.fleets.readiness.module_payroll",
                                module.name(), module.paidWorkers(),
                                ShipyardWorkCapacity.requiredWorkers(snapshot,
                                        station.ownerEntityId(), module),
                                module.dailyWageCostsCredits(),
                                LocalizationCatalog.text(module.isOnline() ? "ui.fleets.readiness.online"
                                        : "ui.fleets.readiness.offline")),
                                module.isOnline() ? Color.GAINSBORO : Color.LIGHTYELLOW))));
        if (!profile.installedYardModules().isEmpty()) {
            String installed = profile.installedYardModules().entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .map(entry -> ShipyardModuleDisplayNames.name(entry.getKey()) + " × " + entry.getValue())
                    .collect(java.util.stream.Collectors.joining(", "));
            lines.add(readinessText(LocalizationCatalog.format("ui.fleets.readiness.modules", installed), Color.GAINSBORO));
        }
        lines.add(readinessText(LocalizationCatalog.format("ui.fleets.readiness.technology_modifiers",
                profile.technologyMultiplier(), profile.workerRequirementMultiplier()), Color.GAINSBORO));
        boolean surfaceYard = "Surface shipyard".equals(profile.yardType());
        profile.staffingByProfession().values().stream()
                .sorted(java.util.Comparator.comparing(ShipyardWorkCapacity.Staffing::professionId))
                .forEach(staff -> lines.add(readinessText(
                        LocalizationCatalog.format("ui.fleets.readiness.staffing",
                        PeopleDisplayNames.profession(staff.professionId()), staff.filledWorkers(),
                        staff.requiredWorkers(), LocalizationCatalog.text(surfaceYard
                                ? "ui.fleets.readiness.paid" : "ui.fleets.readiness.available"),
                        staff.filledFraction() * 100.0),
                        staff.filledFraction() >= 0.999 ? Color.LIGHTGREEN : Color.LIGHTYELLOW)));
        if (!profile.staffingByProfession().isEmpty()) {
            lines.add(readinessText(profile.isFullyStaffed()
                            ? LocalizationCatalog.text("ui.fleets.readiness.fully_staffed")
                            : LocalizationCatalog.format("ui.fleets.readiness.understaffed",
                            profile.staffingFraction() * 100.0),
                    profile.isFullyStaffed() ? Color.LIGHTGREEN : Color.LIGHTYELLOW));
        }
        lines.add(readinessText(LocalizationCatalog.format("ui.fleets.readiness.effective_capacity",
                profile.workPerDay()), profile.workPerDay() > 0.0 ? Color.LIGHTCYAN : Color.SALMON));
        if (profile.workPerDay() > 0.0) {
            double queuedAhead = snapshot.shipConstructionOrders().stream()
                    .filter(order -> systemId.equals(order.systemId())
                            && yardEntityId.equals(order.yardBodyId()))
                    .mapToDouble(order -> Math.max(0.0,
                            order.requiredWorkHours() - order.accumulatedWorkHours())).sum();
            long minimumDays = (long) Math.ceil((queuedAhead + estimate.workUnits())
                    / profile.workPerDay());
            lines.add(readinessText(LocalizationCatalog.format("ui.fleets.readiness.production_estimate",
                    estimate.workUnits(), queuedAhead, minimumDays), Color.LIGHTCYAN));
        } else {
            lines.add(readinessText(LocalizationCatalog.text("ui.fleets.readiness.not_operational"),
                    Color.SALMON));
        }
    }

    private MaterialReadiness appendMaterialReadiness(List<javafx.scene.Node> lines,
                                                       CommercialHub hub,
                                                       ShipConstructionRequirements.Estimate estimate) {
        boolean fullyAvailable = true;
        boolean completePrice = true;
        double estimatedCost = 0.0;
        for (Map.Entry<String, Double> entry : new java.util.TreeMap<>(estimate.materialsKg()).entrySet()) {
            double requiredKg = entry.getValue();
            MarketOrder quote = hub == null ? null : hub.activeOrders().get(entry.getKey());
            double availableKg = quote == null || !Double.isFinite(quote.supplyKg())
                    ? 0.0 : Math.max(0.0, quote.supplyKg());
            double shortfallKg = Math.max(0.0, requiredKg - availableKg);
            if (shortfallKg > 0.000001) fullyAvailable = false;
            String priceText = LocalizationCatalog.text("ui.fleets.readiness.price_unavailable");
            if (quote != null && Double.isFinite(quote.pricePerKg()) && quote.pricePerKg() >= 0.0) {
                double buyerPrice = MarketHubPricing.buyerPrice(hub, quote.pricePerKg());
                estimatedCost += requiredKg * buyerPrice;
                priceText = LocalizationCatalog.format("ui.fleets.readiness.price_per_kg", buyerPrice);
            } else {
                completePrice = false;
            }
            String stockText = LocalizationCatalog.format("ui.fleets.readiness.material_stock",
                    MaterialDisplayNames.name(entry.getKey()), requiredKg, availableKg);
            if (shortfallKg > 0.000001) stockText += LocalizationCatalog.format(
                    "ui.fleets.readiness.shortfall", shortfallKg);
            lines.add(readinessText(stockText + " | " + priceText,
                    shortfallKg > 0.000001 ? Color.LIGHTYELLOW : Color.GAINSBORO));
        }
        return new MaterialReadiness(fullyAvailable, completePrice, estimatedCost);
    }

    private void appendCostReadiness(List<javafx.scene.Node> lines, MaterialReadiness materials,
                                     Empire empire) {
        double treasury = empire == null ? 0.0 : empire.treasuryCredits();
        lines.add(readinessText(LocalizationCatalog.format(materials.completePrice()
                        ? "ui.fleets.readiness.full_cost" : "ui.fleets.readiness.unknown_cost",
                        materials.estimatedCost(), treasury), Color.LIGHTCYAN));
        if (materials.completePrice() && materials.estimatedCost() > treasury) {
            lines.add(readinessText(LocalizationCatalog.format("ui.fleets.readiness.treasury_short",
                    materials.estimatedCost() - treasury), Color.SALMON));
        }
        if (materials.fullyAvailable() && materials.completePrice()
                && materials.estimatedCost() <= treasury) {
            lines.add(readinessText(LocalizationCatalog.text("ui.fleets.readiness.covered"),
                    Color.LIGHTGREEN));
        } else if (materials.fullyAvailable() && !materials.completePrice()) {
            lines.add(readinessText(LocalizationCatalog.text("ui.fleets.readiness.covered_unknown_cost"),
                    Color.LIGHTYELLOW));
        } else {
            lines.add(readinessText(LocalizationCatalog.text("ui.fleets.readiness.may_pause"),
                    Color.LIGHTYELLOW));
        }
    }

    private Text readinessText(String value, Color color) {
        Text text = new Text(value);
        text.setFill(color);
        text.setFont(Font.font("Verdana", 11));
        return text;
    }

    private VBox createOrbitalCargoSection() {
        VBox section = new VBox(8);
        section.setPadding(new Insets(12));
        section.setStyle("-fx-background-color: rgba(25, 45, 75, 0.75); -fx-background-radius: 8;");
        Label title = new Label(LocalizationCatalog.text("ui.fleets.cargo.title"));
        title.setTextFill(Color.LIGHTCYAN);
        ComboBox<String> shipCombo = new ComboBox<>();
        ComboBox<String> bodyCombo = new ComboBox<>();
        shipCombo.setId("ship-supply-carrier");
        bodyCombo.setId("ship-supply-source");
        ComboBox<String> materialCombo = new ComboBox<>();
        ComboBox<String> reactorFuelCombo = new ComboBox<>();
        shipCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return shipDesignName(id); }
            @Override public String fromString(String value) { return null; }
        });
        bodyCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return marketName(id); }
            @Override public String fromString(String value) { return null; }
        });
        materialCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return MaterialDisplayNames.name(id); }
            @Override public String fromString(String value) { return null; }
        });
        reactorFuelCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return MaterialDisplayNames.name(id); }
            @Override public String fromString(String value) { return null; }
        });
        Spinner<Integer> quantity = new Spinner<>(1, 100_000, 100, 100);
        quantity.setEditable(true);
        quantity.setPrefWidth(110);
        if (snapshot != null) {
            snapshot.fleets().stream().filter(fleet -> playerEmpireId.equals(fleet.ownerEntityId())
                    && !fleet.hasInterstellarOrder() && !fleet.location().underway())
                    .flatMap(fleet -> fleet.ships().stream())
                    .map(ShipInstance::id).forEach(shipCombo.getItems()::add);
        }
        bodyCombo.valueProperty().addListener((observable, old, body) ->
                populateMaterialChoices(body, materialCombo));
        shipCombo.valueProperty().addListener((observable, old, ship) -> {
            populateBodyChoices(ship, bodyCombo);
            populateReactorFuelChoices(ship, reactorFuelCombo);
        });
        if (!shipCombo.getItems().isEmpty()) shipCombo.setValue(shipCombo.getItems().getFirst());
        Button load = new Button(LocalizationCatalog.text("ui.fleets.cargo.buy_load"));
        load.setDisable(shipCombo.getItems().isEmpty());
        load.setOnAction(event -> {
            if (humanController == null || snapshot == null || materialCombo.getValue() == null) return;
            String bodyId = hubEntity(bodyCombo.getValue());
            if (bodyId == null) return;
            boolean surface = snapshot.fleets().stream().anyMatch(fleet ->
                    fleet.location().isAt(FleetLocation.Site.surface(bodyId))
                            && fleet.ships().stream().anyMatch(ship ->
                            ship.id().equals(shipCombo.getValue())));
            com.spaceconquest.control.command.GameCommand command = surface
                    ? new LoadSurfaceCargoCommand(shipCombo.getValue(), bodyCombo.getValue(),
                    materialCombo.getValue(), quantity.getValue())
                    : new LoadOrbitalCargoCommand(shipCombo.getValue(), bodyCombo.getValue(),
                    materialCombo.getValue(), quantity.getValue());
            if (!command.validate(snapshot)) {
                feedbackLabel.setText(LocalizationCatalog.text("ui.fleets.cargo.unavailable"));
                feedbackLabel.setTextFill(Color.SALMON);
                return;
            }
            humanController.stageCommand(command);
            feedbackLabel.setText(LocalizationCatalog.format("ui.fleets.cargo.queued",
                    quantity.getValue(), MaterialDisplayNames.name(materialCombo.getValue()),
                    shipDesignName(shipCombo.getValue())));
            feedbackLabel.setTextFill(Color.LIGHTGREEN);
        });
        Button refuel = new Button(LocalizationCatalog.text("ui.fleets.cargo.buy_refuel"));
        refuel.setId("buy-main-propellant");
        refuel.setDisable(shipCombo.getItems().isEmpty());
        refuel.setOnAction(event -> refuelShip(shipCombo.getValue(), bodyCombo.getValue(),
                quantity.getValue(), reactorFuelCombo.getValue()));
        section.getChildren().addAll(title, new HBox(8,
                new Label(LocalizationCatalog.text("ui.fleets.cargo.ship")), shipCombo,
                new Label(LocalizationCatalog.text("ui.fleets.cargo.hub")), bodyCombo,
                new Label(LocalizationCatalog.text("ui.fleets.cargo.material")), materialCombo,
                new Label(LocalizationCatalog.text("ui.fleets.cargo.kg")), quantity, load),
                new HBox(8, new Label(LocalizationCatalog.text("ui.fleets.cargo.reactor_fuel")), reactorFuelCombo, refuel));
        return section;
    }

    private void populateReactorFuelChoices(String shipId, ComboBox<String> choices) {
        choices.getItems().clear();
        if (snapshot == null || shipId == null) return;
        snapshot.fleets().stream().flatMap(fleet -> fleet.ships().stream())
                .filter(ship -> shipId.equals(ship.id())).findFirst()
                .flatMap(ship -> snapshot.shipDesigns().stream()
                        .filter(design -> design.id().equals(ship.designId())).findFirst())
                .ifPresent(design -> {
                    var drive = PropulsionCatalog.mainDrive(design.equippedModuleIds());
                    if (drive != null) PropulsionCatalog.reactorFuels(drive.moduleId(), design).stream()
                            .map(PropulsionCatalog.ReactorFuel::materialId)
                            .forEach(choices.getItems()::add);
                });
        if (!choices.getItems().isEmpty()) choices.setValue(choices.getItems().getFirst());
    }

    private void refuelShip(String shipId, String bodyId, double quantityKg,
                            String reactorFuelId) {
        if (humanController == null || snapshot == null) return;
        RefuelShipCommand command = new RefuelShipCommand(shipId, bodyId,
                quantityKg, reactorFuelId);
        if (!command.validate(snapshot)) {
            feedbackLabel.setText(LocalizationCatalog.text("ui.fleets.cargo.fuel_unavailable"));
            feedbackLabel.setTextFill(Color.SALMON);
            return;
        }
        humanController.stageCommand(command);
        feedbackLabel.setText(LocalizationCatalog.format("ui.fleets.cargo.refuel_queued",
                quantityKg, shipDesignName(shipId)));
        feedbackLabel.setTextFill(Color.LIGHTGREEN);
    }

    private void populateMaterialChoices(String body, ComboBox<String> materialCombo) {
        materialCombo.getItems().clear();
        if (snapshot == null || body == null) return;
        snapshot.commercialHubs().stream().filter(hub -> body.equals(hub.id()))
                .findFirst().ifPresent(hub -> hub.activeOrders().values().stream()
                .filter(order -> order.supplyKg() > 0.0).map(order -> order.resourceId())
                .sorted().forEach(materialCombo.getItems()::add));
        if (!materialCombo.getItems().isEmpty())
            materialCombo.setValue(materialCombo.getItems().getFirst());
    }

    private void populateBodyChoices(String shipId, ComboBox<String> bodyCombo) {
        bodyCombo.getItems().clear();
        if (snapshot == null || shipId == null) return;
        Fleet fleet = snapshot.fleets().stream().filter(item -> item.ships().stream()
                .anyMatch(ship -> shipId.equals(ship.id()))).findFirst().orElse(null);
        String systemId = fleet == null ? null : fleet.currentSystemId();
        snapshot.commercialHubs().stream()
                .filter(hub -> systemId != null && systemId.equals(FleetPositioning.systemForHub(snapshot, hub)))
                .filter(hub -> {
                    String body = hub.entityId();
                    return fleet.location().stationaryAt(FleetLocation.Site.surface(body))
                        || fleet.location().stationaryAt(FleetLocation.Site.orbit(body))
                        || fleet.location().stationaryAt(FleetLocation.Site.docked(body));
                })
                .map(CommercialHub::id).sorted().forEach(bodyCombo.getItems()::add);
        if (!bodyCombo.getItems().isEmpty()) bodyCombo.setValue(bodyCombo.getItems().getFirst());
    }

    private String hubEntity(String hubId) {
        return snapshot == null || hubId == null ? null : snapshot.commercialHubs().stream()
                .filter(hub -> hubId.equals(hub.id())).map(CommercialHub::entityId).findFirst().orElse(null);
    }

    private String marketName(String hubId) {
        CommercialHub selected = snapshot == null ? null : snapshot.commercialHubs().stream()
                .filter(hub -> hubId != null && hubId.equals(hub.id())).findFirst().orElse(null);
        if (selected == null) return "";
        int ordinal = (int) snapshot.commercialHubs().stream()
                .filter(hub -> selected.entityId().equals(hub.entityId()))
                .sorted(java.util.Comparator.comparing(CommercialHub::id))
                .takeWhile(hub -> !hub.id().equals(selected.id())).count() + 1;
        return bodyName(selected.entityId()) + " · "
                + LocalizationCatalog.format("ui.ship.power.market_number", ordinal);
    }

    private VBox createActiveFleetsSection() {
        VBox section = new VBox(10);
        section.setPadding(new Insets(10));
        section.setStyle("-fx-background-color: rgba(20, 35, 60, 0.7); -fx-background-radius: 8;");

        Text summary = new Text(LocalizationCatalog.format("ui.fleets.active.summary", activeFleets.size()));
        summary.setFill(Color.LIGHTSKYBLUE);
        summary.setFont(Font.font("Verdana", FontWeight.BOLD, 15));
        section.getChildren().add(summary);

        if (activeFleets.isEmpty()) {
            Text empty = new Text(LocalizationCatalog.text("ui.fleets.active.empty"));
            empty.setFill(Color.LIGHTGRAY);
            section.getChildren().add(empty);
        } else {
            for (Fleet fleet : activeFleets) {
                section.getChildren().add(createFleetCard(fleet));
            }
        }

        return section;
    }

    private VBox createFleetCard(Fleet fleet) {
        VBox card = new VBox(8);
        card.setPadding(new Insets(10));
        card.setStyle("-fx-background-color: rgba(30, 45, 75, 0.7); -fx-background-radius: 8; -fx-border-color: #fab1a0; -fx-border-width: 1; -fx-border-radius: 8;");

        HBox topRow = new HBox(12);
        topRow.setAlignment(Pos.CENTER_LEFT);

        Text nameText = new Text(LocalizationCatalog.format("ui.fleets.active.fleet_heading",
                fleet.name(), fleet.ships().size()));
        nameText.setFill(Color.WHITE);
        nameText.setFont(Font.font("Verdana", FontWeight.BOLD, 14));

        Text locationText = new Text(locationLabel(fleet));
        locationText.setFill(fleet.isInterstellarTransit() ? Color.GOLD : Color.LIGHTGREEN);
        locationText.setFont(Font.font("Verdana", 12));

        topRow.getChildren().addAll(nameText, locationText);

        VBox departurePreview = new VBox(4);
        HBox orderRow = createInterstellarOrders(fleet, departurePreview);

        VBox shipList = new VBox(4);
        shipList.setPadding(new Insets(4, 0, 0, 10));
        for (ShipInstance ship : fleet.ships()) {
            Text shipText = new Text(LocalizationCatalog.format("ui.fleets.active.ship_summary",
                    designName(ship.designId()), ship.currentHullHealth(), ship.currentShieldHealth(),
                    ship.currentFuelKg()));
            shipText.setFill(Color.GAINSBORO);
            shipText.setFont(Font.font("Verdana", 11));
            shipList.getChildren().add(shipText);
            ShipDesign design = snapshot == null ? null : snapshot.shipDesigns().stream()
                    .filter(item -> item.id().equals(ship.designId())).findFirst().orElse(null);
            var shipPower = ShipPowerCard.create(snapshot, fleet, ship, design, humanController, feedbackLabel);
            var shipCargo = ShipCargoDeliveryCard.unload(snapshot, ship, fleet.location(), humanController, feedbackLabel);
            var shipPickup = ShipCargoDeliveryCard.pickup(snapshot, ship, fleet.location(), humanController, feedbackLabel);
            var shipTransfer = ShipSupplyTransferCard.create(snapshot, fleet, ship, design, humanController, feedbackLabel);
            CommandLinkStatus.gateFleet(snapshot, fleet, List.of(shipPower, shipCargo, shipPickup, shipTransfer));
            shipList.getChildren().addAll(shipPower, shipCargo, shipPickup, shipTransfer);
            PropulsionCatalog.Drive drive = design == null ? null
                    : PropulsionCatalog.mainDrive(design.equippedModuleIds());
            if (drive != null) {
                Label fuelDetail = new Label(LocalizationCatalog.format("ui.fleets.active.tank",
                        ship.currentFuelKg(), design.fuelCapacityKg(), drive.propellantLabel()));
                fuelDetail.setTextFill(Color.LIGHTCYAN);
                shipList.getChildren().add(fuelDetail);
                for (PropulsionCatalog.ReactorFuel reactorFuel :
                        PropulsionCatalog.reactorFuels(drive.moduleId(), design)) {
                    if (reactorFuel.kgPerPropellantKg() <= 0.0) continue;
                    double stocked = ship.storedCargoKg().getOrDefault(
                            reactorFuel.materialId(), 0.0);
                    if (stocked <= 0.0) continue;
                    Label reserve = new Label(LocalizationCatalog.format("ui.fleets.active.reactor_fuel",
                            stocked, MaterialDisplayNames.name(reactorFuel.materialId())));
                    reserve.setTextFill(Color.LIGHTCYAN);
                    shipList.getChildren().add(reserve);
                }
            }
            if (ship.passengerCount() > 0) {
                boolean permanentCrew = snapshot.passengerManifests().stream().anyMatch(manifest ->
                        ship.id().equals(manifest.shipId()) && manifest.permanentCrew());
                Label passengers = new Label(LocalizationCatalog.format(permanentCrew
                        ? "ui.fleets.active.crew" : "ui.fleets.active.passengers",
                        ship.passengerCount(), PeopleDisplayNames.race(ship.passengerRaceId()),
                        transitModeName(ship.transitMode()), cargoSummary(ship.storedCargoKg())));
                passengers.setTextFill(Color.LIGHTCYAN);
                passengers.setWrapText(true);
                shipList.getChildren().add(passengers);
            }
        }

        var localOrders = FleetLocalOrdersCard.create(snapshot, fleet, humanController, feedbackLabel);
        var salvageOrders = FleetDebrisSalvageCard.create(snapshot, fleet, humanController, feedbackLabel);
        var combatOrders = createCombatTargetOrders(fleet);
        var guardOrders = FleetGuardCard.create(snapshot, fleet, playerEmpireId, humanController, feedbackLabel);
        var shieldOrders = FleetShieldPolicyCard.create(snapshot, fleet, playerEmpireId, humanController, feedbackLabel, () -> snapshot);
        var interceptOrders = FleetInterceptCard.create(snapshot, fleet, playerEmpireId, humanController, feedbackLabel);
        var escortOrders = FleetEscortCard.create(snapshot, fleet, playerEmpireId, humanController, feedbackLabel);
        var passengerOrders = createPassengerOrders(fleet);
        var crewOrders = createCrewOrders(fleet);
        var troopOrders = createTroopOrders(fleet);
        var invasionOrders = createInvasionOrders(fleet);
        var fuelReserve = FleetFuelReserveCard.create(snapshot, fleet, humanController, feedbackLabel);
        var orbitalStatus = OrbitalTravelCard.status(snapshot, fleet, humanController, feedbackLabel);
        List<javafx.scene.Node> orderControls = List.of(orderRow, localOrders, salvageOrders, combatOrders,
                guardOrders, shieldOrders, interceptOrders, escortOrders, passengerOrders, crewOrders, troopOrders, invasionOrders,
                fuelReserve, orbitalStatus);
        CommandLinkStatus.gateFleet(snapshot, fleet, orderControls);
        card.getChildren().addAll(topRow, orbitalStatus, fuelReserve, orderRow, departurePreview, localOrders,
                salvageOrders, combatOrders, guardOrders, shieldOrders, interceptOrders, escortOrders, passengerOrders, crewOrders, troopOrders,
                invasionOrders, FleetRepairStatusCard.create(snapshot, fleet, () -> snapshot, expandedRepairFleets),
                FleetWeaponStatusCard.create(snapshot, fleet, playerEmpireId, humanController, feedbackLabel, () -> snapshot, expandedWeaponFleets),
                FleetServiceStatusCard.create(snapshot, fleet, playerEmpireId, () -> snapshot, expandedWeaponFleets),
                CombatTargetingHistoryCard.create(snapshot, fleet, playerEmpireId, expandedWeaponFleets),
                AuxiliarySupplyCard.create(snapshot, fleet, playerEmpireId, humanController, feedbackLabel, () -> snapshot, expandedWeaponFleets),
                SensorContactCard.create(snapshot, playerEmpireId, fleet.currentSystemId(), fleet, () -> snapshot, expandedSensorFleets, fleet.id()), shipList);
        var commandLink = CommandLinkStatus.label(CommandLinkStatus.forFleet(snapshot, fleet));
        if (commandLink != null) card.getChildren().add(1, commandLink);
        var asteroidBaseCard = AsteroidMiningBaseCard.create(snapshot, fleet, playerEmpireId, () -> snapshot,
                humanController, feedbackLabel);
        if (asteroidBaseCard != null) {
            CommandLinkStatus.gateFleet(snapshot, fleet, asteroidBaseCard);
            card.getChildren().add(card.getChildren().size() - 1, asteroidBaseCard);
        }
        return card;
    }

    private String locationLabel(Fleet fleet) {
        if (fleet.location().localFlight() != null && fleet.location().localFlight().vectorFlight() != null) {
            var gravity = fleet.location().localFlight().vectorFlight().trajectory().gravity();
            String frame = gravity == null || gravity.frame().kind() == com.spaceconquest.engine.ship.OrbitalFlight.CenterKind.STELLAR
                    ? LocalizationCatalog.text("ui.fleets.system_space")
                    : LocalizationCatalog.format("ui.fleets.body_orbit", bodyName(gravity.frame().centerBodyId()));
            return LocalizationCatalog.format("ui.fleets.location.maneuver", frame,
                    fleet.location().localFlight().motion().velocityMps(),
                    LocalizationCatalog.text(fleet.location().localFlight().interrupted()
                            ? "ui.fleets.location.drifting" : "ui.fleets.location.stable"));
        }
        if (fleet.location().orbitalFlight() != null) return LocalizationCatalog.format(
                "ui.fleets.location.orbital", OrbitalTravelText.fleetStatus(fleet.location().orbitalFlight().status()));
        if (fleet.location().localFlight() != null && fleet.location().localFlight().interrupted())
            return LocalizationCatalog.format("ui.fleets.location.local_interrupted",
                    fleet.location().localFlight().motion().velocityMps(), fleet.location().progress() * 100);
        if (Fleet.MODE_POWER_INTERRUPTED.equals(fleet.interstellarMode()))
            return LocalizationCatalog.format("ui.fleets.location.power_interrupted", fleet.location().inTransit()
                    ? LocalizationCatalog.format("ui.fleets.location.local_transfer", fleet.location().progress() * 100)
                    : fleet.interstellarDistanceMeters() <= 0 && fleet.hasInterstellarOrder()
                    ? LocalizationCatalog.format("ui.fleets.location.warp_corridor", fleet.transitProgress() * 100)
                    : fleet.flightMotion() == null ? LocalizationCatalog.text("ui.fleets.location.awaiting_assistance")
                    : LocalizationCatalog.format("ui.fleets.location.coasting", fleet.flightMotion().velocityMps()));
        if (Fleet.MODE_RECOVERY.equals(fleet.interstellarMode()) && fleet.flightMotion().trajectory().rescueOrder() != null)
            return LocalizationCatalog.format("ui.fleets.location.rescue_active",
                    fleet.flightMotion().velocityMps(),
                    (fleet.flightMotion().trajectory().totalSeconds() - fleet.flightMotion().elapsedSeconds()) / 86400);
        if (Fleet.MODE_RECOVERY.equals(fleet.interstellarMode()))
            return LocalizationCatalog.format("ui.fleets.location.recovery",
                    systemName(fleet.targetSystemId()),
                    fleet.transitProgress() * 100, fleet.flightMotion().velocityMps());
        if (fleet.isInterstellarTransit()) {
            if (Fleet.MODE_SUBLIGHT.equals(fleet.interstellarMode())
                    && fleet.interstellarDistanceMeters() > 0.0) {
                double speedKmS = InterstellarTravel.velocityMps(
                        fleet.interstellarDistanceMeters(), fleet.interstellarAccelerationMps2(),
                        fleet.interstellarPeakSpeedMps() > 0.0
                                ? fleet.interstellarPeakSpeedMps() : InterstellarTravel.MAX_CRUISE_MPS,
                        fleet.interstellarElapsedDays() * InterstellarTravel.SECONDS_PER_DAY) / 1000.0;
                return LocalizationCatalog.format("ui.fleets.location.sublight",
                        systemName(fleet.targetSystemId()), fleet.transitProgress() * 100.0,
                        speedKmS, Math.max(0.0,
                                Math.ceil(fleet.interstellarTravelDays() - fleet.interstellarElapsedDays())));
            }
            return LocalizationCatalog.format("ui.fleets.location.warp",
                    systemName(fleet.targetSystemId()), fleet.transitProgress() * 100.0,
                    fleet.interstellarTravelDays());
        }
        FleetLocation location = fleet.location();
        String current = siteName(location.current());
        if (location.inTransit()) return LocalizationCatalog.format("ui.fleets.location.local_transfer_progress",
                current, siteName(location.destination()),
                location.progress() * 100.0);
        if (fleet.targetSystemId() != null && !fleet.targetSystemId().isBlank())
            return LocalizationCatalog.format("ui.fleets.location.departure", current,
                    systemName(fleet.targetSystemId()));
        return LocalizationCatalog.format("ui.fleets.location.current", systemName(fleet.currentSystemId()), current);
    }

    private String systemName(String systemId) {
        if (systemId == null || systemId.isBlank()) return LocalizationCatalog.text("ui.fleets.unknown_system");
        return snapshot == null ? LocalizationCatalog.text("ui.fleets.unknown_system")
                : snapshot.solarSystems().stream().filter(system -> system.id().equals(systemId))
                .map(system -> LocalizationCatalog.textOr("system." + system.id() + ".name", system.name()))
                .findFirst().orElse(LocalizationCatalog.text("ui.fleets.unknown_system"));
    }

    private String bodyName(String bodyId) {
        return CorporateDisplayNames.headquarters(snapshot, bodyId);
    }

    private String designName(String designId) {
        if (snapshot == null) return LocalizationCatalog.text("ui.fleets.unknown_blueprint");
        return snapshot.shipDesigns().stream().filter(design -> design.id().equals(designId))
                .map(ShipDesign::name).findFirst().orElse(LocalizationCatalog.text("ui.fleets.unknown_blueprint"));
    }

    private String shipDesignName(String shipId) {
        if (snapshot == null || shipId == null) return LocalizationCatalog.text("ui.fleets.unknown_blueprint");
        String designId = snapshot.fleets().stream().flatMap(fleet -> fleet.ships().stream())
                .filter(ship -> ship.id().equals(shipId)).map(ShipInstance::designId).findFirst().orElse(null);
        return designName(designId);
    }

    private String transitModeName(String mode) {
        String key = ShipInstance.MODE_CRYOGENIC_STASIS.equals(mode) ? "cryogenic_stasis" : "conscious";
        return LocalizationCatalog.text("ui.fleets.active.transit_mode." + key);
    }

    private String cargoSummary(java.util.Map<String, Double> cargoKg) {
        if (cargoKg == null || cargoKg.isEmpty())
            return LocalizationCatalog.text("ui.fleets.active.no_supplies");
        return cargoKg.entrySet().stream().filter(entry -> entry.getValue() > 0.0)
                .sorted(java.util.Map.Entry.comparingByKey())
                .map(entry -> LocalizationCatalog.format("ui.fleets.active.cargo_item",
                        entry.getValue(), MaterialDisplayNames.name(entry.getKey())))
                .collect(java.util.stream.Collectors.joining(" · "));
    }

    private String destinationName(String entityId) {
        if (snapshot == null || entityId == null) return LocalizationCatalog.text("ui.fleets.unknown_site");
        String bodyName = snapshot.solarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> planet.id().equals(entityId)).map(planet -> LocalizationCatalog.textOr(
                        "body." + planet.id() + ".name", planet.name())).findFirst()
                .orElseGet(() -> snapshot.solarSystems().stream().flatMap(system -> system.planets().stream())
                        .flatMap(planet -> planet.moons().stream()).filter(moon -> moon.id().equals(entityId))
                        .map(moon -> LocalizationCatalog.textOr("body." + moon.id() + ".name", moon.name()))
                        .findFirst().orElse(null));
        if (bodyName != null) return bodyName;
        return snapshot.orbitalStations().stream().filter(station -> station.id().equals(entityId))
                .map(com.spaceconquest.engine.macrostructure.OrbitalStation::name).findFirst()
                .orElse(LocalizationCatalog.text("ui.fleets.unknown_site"));
    }

    private String yardTypeName(String type) {
        String key = switch (type) {
            case "Surface shipyard" -> "surface";
            case "Orbital shipyard" -> "orbital";
            default -> "unavailable";
        };
        return LocalizationCatalog.text("ui.fleets.yard_type." + key);
    }

    private String siteName(FleetLocation.Site site) {
        if (site == null) return LocalizationCatalog.text("ui.fleets.unknown_site");
        String location = switch (site.kind()) {
            case SURFACE, ORBIT -> bodyName(site.entityId());
            case DOCKED -> snapshot == null ? LocalizationCatalog.text("ui.fleets.unknown_site")
                    : snapshot.orbitalStations().stream().filter(station -> station.id().equals(site.entityId()))
                    .map(com.spaceconquest.engine.macrostructure.OrbitalStation::name).findFirst()
                    .orElse(LocalizationCatalog.text("ui.fleets.unknown_site"));
            case DEEP_SPACE -> deepSpaceSiteName(site.entityId());
        };
        String kind = LocalizationCatalog.text("ui.fleets.site_kind." + site.kind().name().toLowerCase(java.util.Locale.ROOT));
        return LocalizationCatalog.format("ui.fleets.site_location", kind, location);
    }

    private String deepSpaceSiteName(String entityId) {
        if (snapshot == null) return LocalizationCatalog.text("ui.fleets.deep_space");
        var base = snapshot.asteroidMiningBases().stream().filter(item -> item.beltId().equals(entityId)).findFirst().orElse(null);
        if (base != null) return base.name();
        var belt = snapshot.solarSystems().stream().flatMap(system -> system.asteroidBelts().stream())
                .filter(item -> item.id().equals(entityId)).findFirst().orElse(null);
        if (belt != null) return AsteroidBeltDisplayNames.name(belt);
        return LocalizationCatalog.text("ui.fleets.deep_space");
    }

    private HBox createInterstellarOrders(Fleet fleet, VBox departurePreview) {
        HBox orderRow = new HBox(10);
        orderRow.setAlignment(Pos.CENTER_LEFT);

        ComboBox<String> targetCombo = new ComboBox<>();
        targetCombo.setConverter(new StringConverter<>() {
            @Override public String toString(String id) { return systemName(id); }
            @Override public String fromString(String name) { return null; }
        });
        if (snapshot != null) snapshot.solarSystems().stream().map(system -> system.id())
                .filter(id -> !id.equals(fleet.currentSystemId()))
                .forEach(targetCombo.getItems()::add);
        if (!targetCombo.getItems().isEmpty()) targetCombo.setValue(targetCombo.getItems().getFirst());

        Button moveBtn = new Button(LocalizationCatalog.text("ui.fleets.orders.move"));
        moveBtn.setStyle("-fx-background-color: #0984e3; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11px;");

        javafx.scene.control.CheckBox emergency = new javafx.scene.control.CheckBox(
                LocalizationCatalog.text("ui.fleet.local_orders.emergency"));
        Runnable refreshDeparture = () -> FleetDeparturePreviewCard.refresh(departurePreview, moveBtn,
                snapshot, fleet, targetCombo.getValue(), emergency.isSelected());
        targetCombo.valueProperty().addListener((observable, old, selected) -> refreshDeparture.run());
        emergency.selectedProperty().addListener((observable, old, selected) -> refreshDeparture.run());
        refreshDeparture.run();
        moveBtn.setOnAction(e -> {
            if (humanController != null && snapshot != null) {
                MoveFleetCommand command = new MoveFleetCommand(fleet.id(), targetCombo.getValue(), emergency.isSelected());
                if (!com.spaceconquest.engine.ship.FleetSupplySimulation.hasOrders(fleet) && !command.validate(snapshot)) {
                    feedbackLabel.setText(LocalizationCatalog.text("ui.fleets.orders.departure_unavailable"));
                    feedbackLabel.setTextFill(Color.SALMON);
                    return;
                }
                humanController.stageCommand(command);
                feedbackLabel.setText(LocalizationCatalog.format("ui.fleets.orders.departure_queued",
                        fleet.name(), systemName(targetCombo.getValue())));
                feedbackLabel.setTextFill(Color.LIGHTGREEN);
            }
        });

        ComboBox<String> stanceCombo = new ComboBox<>();
        stanceCombo.getItems().addAll("PASSIVE", "AGGRESSIVE", "PATROL", "ESCORT");
        stanceCombo.setConverter(new StringConverter<>() {
            @Override public String toString(String value) {
                return value == null ? "" : LocalizationCatalog.text("ui.fleets.orders.stance." + value.toLowerCase(java.util.Locale.ROOT));
            }
            @Override public String fromString(String value) { return value; }
        });
        stanceCombo.setValue(fleet.fleetStance() != null ? fleet.fleetStance() : "PASSIVE");

        Button stanceBtn = new Button(LocalizationCatalog.text("ui.fleets.orders.set_stance"));
        stanceBtn.setStyle("-fx-background-color: #00b894; -fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 11px;");
        stanceBtn.setOnAction(e -> {
            if (humanController != null) {
                humanController.stageCommand(new SetFleetStanceCommand(
                        fleet.id(), stanceCombo.getValue()
                ));
                feedbackLabel.setText(LocalizationCatalog.format("ui.fleets.orders.stance_updated",
                        fleet.name(), LocalizationCatalog.text("ui.fleets.orders.stance."
                                + stanceCombo.getValue().toLowerCase(java.util.Locale.ROOT))));
                feedbackLabel.setTextFill(Color.LIGHTGREEN);
            }
        });

        orderRow.getChildren().addAll(new Label(LocalizationCatalog.text("ui.fleets.orders.travel_to")), targetCombo, moveBtn, emergency,
                new Label(LocalizationCatalog.text("ui.fleets.orders.stance_label")), stanceCombo, stanceBtn);

        return orderRow;
    }

    private HBox createCombatTargetOrders(Fleet fleet) {
        ComboBox<String> target = new ComboBox<>();
        target.getItems().addAll(TacticalCombatProcessor.TARGET_SUBSYSTEM_ALL,
                TacticalCombatProcessor.TARGET_SUBSYSTEM_WARP, TacticalCombatProcessor.TARGET_SUBSYSTEM_WEAPONS,
                TacticalCombatProcessor.TARGET_SUBSYSTEM_SHIELDS, TacticalCombatProcessor.TARGET_SUBSYSTEM_ENGINES);
        target.setConverter(new StringConverter<>() {
            @Override public String toString(String value) {
                if (value == null) return "";
                return switch (value) {
                    case TacticalCombatProcessor.TARGET_SUBSYSTEM_WARP -> LocalizationCatalog.text("ui.independent_ships.target.warp");
                    case TacticalCombatProcessor.TARGET_SUBSYSTEM_WEAPONS -> LocalizationCatalog.text("ui.independent_ships.target.weapons");
                    case TacticalCombatProcessor.TARGET_SUBSYSTEM_SHIELDS -> LocalizationCatalog.text("ui.independent_ships.target.shields");
                    case TacticalCombatProcessor.TARGET_SUBSYSTEM_ENGINES -> LocalizationCatalog.text("ui.independent_ships.target.engines");
                    default -> LocalizationCatalog.text("ui.independent_ships.target.any");
                };
            }
            @Override public String fromString(String value) { return value; }
        });
        target.setValue(fleet.combatTargetSubsystem());
        Button apply = new Button(LocalizationCatalog.text("ui.fleets.orders.set_combat_target"));
        apply.setOnAction(event -> {
            if (humanController == null || snapshot == null || target.getValue() == null) return;
            TargetSubsystemCommand command = new TargetSubsystemCommand(fleet.id(), target.getValue());
            if (!command.validate(snapshot)) {
                feedbackLabel.setText(LocalizationCatalog.text("ui.fleets.orders.combat_target_unavailable"));
                feedbackLabel.setTextFill(Color.SALMON);
                return;
            }
            humanController.stageCommand(command);
            feedbackLabel.setText(LocalizationCatalog.format("ui.independent_ships.target_queued",
                    target.getConverter().toString(target.getValue()), fleet.name()));
            feedbackLabel.setTextFill(Color.LIGHTGREEN);
        });
        return new HBox(8, new Label(LocalizationCatalog.text("ui.fleets.orders.combat_priority")), target, apply);
    }

    private HBox createPassengerOrders(Fleet fleet) {
        HBox row = new HBox(8);
        if (snapshot == null || fleet.location().inTransit() || fleet.hasInterstellarOrder()) return row;
        String source = fleet.location().current().entityId();
        boolean surfaceSource = fleet.location().current().kind() == FleetLocation.Kind.SURFACE;
        boolean stationSource = fleet.location().current().kind() == FleetLocation.Kind.DOCKED
                && snapshot.orbitalStations().stream().anyMatch(station -> station.id().equals(source)
                && station.hasModuleType(com.spaceconquest.engine.macrostructure.StationModule.TYPE_HABITATION));
        if (!surfaceSource && !stationSource) return row;
        ComboBox<String> ships = new ComboBox<>();
        ships.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return shipDesignName(id); }
            @Override public String fromString(String value) { return null; }
        });
        fleet.ships().stream().filter(ship -> ship.passengerCount() == 0)
                .forEach(ship -> ships.getItems().add(ship.id()));
        ships.setPromptText(LocalizationCatalog.text("ui.fleets.passengers.ship_prompt"));
        ComboBox<String> races = new ComboBox<>();
        races.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return PeopleDisplayNames.race(id); }
            @Override public String fromString(String text) { return text; }
        });
        snapshot.solarSystems().forEach(system -> system.planets().forEach(planet -> {
            List<Population> sourceGroups = source.equals(planet.id()) ? planet.populations()
                    : planet.moons().stream().filter(moon -> source.equals(moon.id()))
                    .flatMap(moon -> moon.populations().stream()).toList();
            sourceGroups.stream().filter(group -> group.totalCount() > 0)
                    .forEach(group -> races.getItems().add(group.raceId()));
        }));
        snapshot.orbitalStations().stream().filter(station -> source.equals(station.id()))
                .flatMap(station -> station.populations().stream())
                .filter(group -> group.totalCount() > 0).forEach(group -> races.getItems().add(group.raceId()));
        races.setPromptText(LocalizationCatalog.text("ui.fleets.passengers.residents_prompt"));
        ComboBox<String> destinations = new ComboBox<>();
        destinations.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return destinationName(id); }
            @Override public String fromString(String value) { return null; }
        });
        snapshot.solarSystems().forEach(system -> system.planets().forEach(planet -> {
            if (!source.equals(planet.id())) destinations.getItems().add(planet.id());
            planet.moons().forEach(moon -> {
                if (!source.equals(moon.id())) destinations.getItems().add(moon.id());
            });
        }));
        snapshot.orbitalStations().stream().filter(station -> !source.equals(station.id())
                && station.hasModuleType(com.spaceconquest.engine.macrostructure.StationModule.TYPE_HABITATION))
                .forEach(station -> destinations.getItems().add(station.id()));
        destinations.setPromptText(LocalizationCatalog.text("ui.fleets.passengers.destination_prompt"));
        Spinner<Integer> count = new Spinner<>(1, 100_000, 1, 1);
        count.setEditable(true);
        ComboBox<String> mode = new ComboBox<>();
        mode.getItems().add(ShipInstance.MODE_CONSCIOUS);
        mode.setValue(ShipInstance.MODE_CONSCIOUS);
        ships.valueProperty().addListener((observable, old, selected) -> {
            mode.getItems().setAll(ShipInstance.MODE_CONSCIOUS);
            ShipInstance ship = fleet.ships().stream().filter(item -> item.id().equals(selected))
                    .findFirst().orElse(null);
            if (PassengerStasis.available(snapshot, ship))
                mode.getItems().add(ShipInstance.MODE_CRYOGENIC_STASIS);
            mode.setValue(ShipInstance.MODE_CONSCIOUS);
        });
        Button book = new Button(LocalizationCatalog.text("ui.fleets.passengers.book"));
        book.disableProperty().bind(ships.valueProperty().isNull()
                .or(races.valueProperty().isNull()).or(destinations.valueProperty().isNull()));
        book.setOnAction(event -> {
            if (humanController == null) return;
            humanController.stageCommand(new LoadPassengersCommand(fleet.id(),
                    ships.getValue(), races.getValue(), count.getValue(),
                    mode.getValue(), destinations.getValue()));
            feedbackLabel.setText(LocalizationCatalog.format("ui.fleets.passengers.queued",
                    destinationName(destinations.getValue())));
            feedbackLabel.setTextFill(Color.LIGHTGREEN);
        });
        row.getChildren().addAll(new Label(LocalizationCatalog.text("ui.fleets.passengers.title")), ships, races,
                destinations, count, mode, book);
        return row;
    }

    private HBox createCrewOrders(Fleet fleet) {
        HBox row = new HBox(8);
        if (snapshot == null || fleet.location().inTransit() || fleet.hasInterstellarOrder()) return row;
        var crewManifest = snapshot.passengerManifests().stream().filter(manifest -> manifest.permanentCrew()
                && fleet.ships().stream().anyMatch(ship -> ship.id().equals(manifest.shipId())))
                .findFirst().orElse(null);
        if (crewManifest != null) {
            Button disembark = new Button(LocalizationCatalog.text("ui.fleets.crew.disembark"));
            disembark.setOnAction(event -> {
                var command = new DisembarkShipCrewCommand(fleet.id(), crewManifest.shipId());
                if (humanController == null || !command.validate(snapshot)) return;
                humanController.stageCommand(command);
                feedbackLabel.setText(LocalizationCatalog.text("ui.fleets.crew.disembark_queued"));
                feedbackLabel.setTextFill(Color.LIGHTGREEN);
            });
            row.getChildren().addAll(new Label(LocalizationCatalog.text("ui.fleets.crew.assigned")), disembark);
            return row;
        }
        String source = fleet.location().current().entityId();
        boolean validPort = fleet.location().current().kind() == FleetLocation.Kind.SURFACE
                || fleet.location().current().kind() == FleetLocation.Kind.DOCKED
                && snapshot.orbitalStations().stream().anyMatch(station -> station.id().equals(source)
                && station.populations().stream().anyMatch(population -> population.totalCount() > 0));
        if (!validPort) return row;
        ComboBox<String> ships = new ComboBox<>();
        ships.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return shipDesignName(id); }
            @Override public String fromString(String value) { return null; }
        });
        fleet.ships().stream().filter(ship -> ship.passengerCount() == 0)
                .map(ShipInstance::id).forEach(ships.getItems()::add);
        ships.setPromptText(LocalizationCatalog.text("ui.fleets.crew.ship_prompt"));
        ComboBox<String> races = new ComboBox<>();
        races.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return PeopleDisplayNames.race(id); }
            @Override public String fromString(String value) { return value; }
        });
        localPopulations(source).stream().filter(population -> adultResidents(population) > 0)
                .map(Population::raceId).distinct().forEach(races.getItems()::add);
        if (races.getItems().isEmpty()) return row;
        races.setPromptText(LocalizationCatalog.text("ui.fleets.crew.race_prompt"));
        int availableAdults = (int) Math.min(Integer.MAX_VALUE, localPopulations(source).stream()
                .mapToLong(this::adultResidents).sum());
        Spinner<Integer> count = new Spinner<>(1, Math.max(1, availableAdults), 1, 1);
        count.setEditable(true);
        Button assign = new Button(LocalizationCatalog.text("ui.fleets.crew.assign"));
        assign.disableProperty().bind(ships.valueProperty().isNull().or(races.valueProperty().isNull()));
        assign.setOnAction(event -> {
            if (humanController == null) return;
            var command = new AssignShipCrewCommand(fleet.id(), ships.getValue(), races.getValue(), count.getValue());
            if (!command.validate(snapshot)) {
                feedbackLabel.setText(LocalizationCatalog.text("ui.fleets.crew.unavailable"));
                feedbackLabel.setTextFill(Color.SALMON);
                return;
            }
            humanController.stageCommand(command);
            feedbackLabel.setText(LocalizationCatalog.format("ui.fleets.crew.queued", count.getValue()));
            feedbackLabel.setTextFill(Color.LIGHTGREEN);
        });
        row.getChildren().addAll(new Label(LocalizationCatalog.text("ui.fleets.crew.title")), ships,
                races, count, assign);
        return row;
    }

    private List<Population> localPopulations(String bodyId) {
        var populations = new ArrayList<Population>();
        snapshot.solarSystems().forEach(system -> system.planets().forEach(planet -> {
            if (bodyId.equals(planet.id())) populations.addAll(planet.populations());
            planet.moons().stream().filter(moon -> bodyId.equals(moon.id()))
                    .forEach(moon -> populations.addAll(moon.populations()));
        }));
        snapshot.orbitalStations().stream().filter(station -> bodyId.equals(station.id()))
                .forEach(station -> populations.addAll(station.populations()));
        return List.copyOf(populations);
    }

    private long adultResidents(Population population) {
        return population.ageGroups().entrySet().stream().filter(entry -> entry.getKey() >= 18 && entry.getKey() < 65)
                .mapToLong(Map.Entry::getValue).sum();
    }

    private HBox createTroopOrders(Fleet fleet) {
        HBox row = new HBox(8);
        if (snapshot == null || fleet.location().inTransit() || fleet.hasInterstellarOrder()
                || fleet.location().current().kind() != FleetLocation.Kind.SURFACE) return row;
        String sourceBodyId = fleet.location().current().entityId();
        ComboBox<String> ships = new ComboBox<>();
        ships.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return shipDesignName(id); }
            @Override public String fromString(String value) { return null; }
        });
        fleet.ships().stream().filter(ship -> ship.passengerCount() == 0)
                .filter(ship -> snapshot.shipDesigns().stream().anyMatch(design ->
                        design.id().equals(ship.designId())
                                && com.spaceconquest.engine.ship.ShipCapabilities.troopTransport(design)))
                .map(ShipInstance::id).forEach(ships.getItems()::add);
        ships.setPromptText(LocalizationCatalog.text("ui.fleets.troops.ship_prompt"));
        ComboBox<String> races = new ComboBox<>();
        races.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return PeopleDisplayNames.race(id); }
            @Override public String fromString(String text) { return text; }
        });
        snapshot.householdAccounts().stream().filter(account -> sourceBodyId.equals(account.bodyId())
                && fleet.ownerEntityId().equals(account.empireId())
                && "soldier".equalsIgnoreCase(account.professionId())
                && account.employment().publicWorkers() > 0)
                .map(account -> account.raceId()).distinct().forEach(races.getItems()::add);
        races.setPromptText(LocalizationCatalog.text("ui.fleets.troops.cohort_prompt"));
        ComboBox<String> destinations = new ComboBox<>();
        destinations.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return destinationName(id); }
            @Override public String fromString(String value) { return null; }
        });
        snapshot.solarSystems().forEach(system -> {
            String controllerId = snapshot.empires().stream()
                    .filter(empire -> empire.controlledSystemIds().contains(system.id()))
                    .map(empire -> empire.id()).findFirst().orElse(null);
            if (controllerId == null || controllerId.equals(fleet.ownerEntityId())
                    || !DiplomacyProcessor.TOTAL_WAR.equalsIgnoreCase(
                    new DiplomacyProcessor().getDiplomaticTier(fleet.ownerEntityId(), controllerId,
                            snapshot.diplomaticRelations()))) return;
            system.planets().stream().map(planet -> planet.id()).forEach(destinations.getItems()::add);
        });
        destinations.setPromptText(LocalizationCatalog.text("ui.fleets.troops.destination_prompt"));
        Spinner<Integer> count = new Spinner<>(1, 1_000_000, 1, 1);
        count.setEditable(true);
        Button load = new Button(LocalizationCatalog.text("ui.fleets.troops.load"));
        load.disableProperty().bind(ships.valueProperty().isNull().or(races.valueProperty().isNull())
                .or(destinations.valueProperty().isNull()));
        load.setOnAction(event -> {
            if (humanController == null) return;
            humanController.stageCommand(new LoadTroopsCommand(fleet.id(), ships.getValue(),
                    races.getValue(), count.getValue(), destinations.getValue()));
            feedbackLabel.setText(LocalizationCatalog.format("ui.fleets.troops.queued",
                    destinationName(destinations.getValue())));
            feedbackLabel.setTextFill(Color.LIGHTGREEN);
        });
        row.getChildren().addAll(new Label(LocalizationCatalog.text("ui.fleets.troops.title")), ships, races,
                destinations, count, load);
        return row;
    }

    private HBox createInvasionOrders(Fleet fleet) {
        HBox row = new HBox(8);
        if (snapshot == null || fleet.location().inTransit() || fleet.hasInterstellarOrder()
                || fleet.location().current().kind() != FleetLocation.Kind.SURFACE) return row;
        String bodyId = fleet.location().current().entityId();
        snapshot.passengerManifests().stream().filter(PassengerManifest::combatDeployment)
                .filter(manifest -> bodyId.equals(manifest.destinationBodyId()))
                .filter(manifest -> fleet.ships().stream().anyMatch(ship ->
                        ship.id().equals(manifest.shipId()) && ship.passengerCount() == manifest.headcount()))
                .forEach(manifest -> {
                    String systemId = snapshot.solarSystems().stream()
                            .filter(system -> system.planets().stream().anyMatch(planet -> bodyId.equals(planet.id())))
                            .map(system -> system.id()).findFirst().orElse(null);
                    if (systemId == null) return;
                    Button invade = new Button(LocalizationCatalog.format("ui.fleets.invasion.action",
                            bodyName(bodyId), manifest.headcount()));
                    invade.setOnAction(event -> {
                        if (humanController == null) return;
                        humanController.stageCommand(new InvadePlanetCommand(fleet.ownerEntityId(),
                                systemId, bodyId, fleet.id(), manifest.shipId()));
                        feedbackLabel.setText(LocalizationCatalog.format("ui.fleets.invasion.queued",
                                bodyName(bodyId)));
                        feedbackLabel.setTextFill(Color.LIGHTGOLDENRODYELLOW);
                    });
                    row.getChildren().add(invade);
                });
        return row;
    }
}
