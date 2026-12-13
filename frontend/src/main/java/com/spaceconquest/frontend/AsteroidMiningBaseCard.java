package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.BuildAsteroidMiningBaseCommand;
import com.spaceconquest.control.command.CancelShipMiningCommand;
import com.spaceconquest.control.command.LoadShipFromAsteroidMiningBaseCommand;
import com.spaceconquest.control.command.RefuelShipFromAsteroidMiningBaseCommand;
import com.spaceconquest.control.command.StartShipMiningCommand;
import com.spaceconquest.control.command.StoreAsteroidMiningBaseFuelCommand;
import com.spaceconquest.control.command.UnloadShipToAsteroidMiningBaseCommand;
import com.spaceconquest.engine.AsteroidMiningBase;
import com.spaceconquest.engine.AsteroidMiningBaseFueling;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.EconomicOwnership;
import com.spaceconquest.engine.industry.AsteroidBeltFrontier;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.logistics.TradeRoute;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.*;
import com.spaceconquest.engine.technology.AsteroidMiningBaseCatalog;
import com.spaceconquest.engine.technology.ApplicationProduction;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.util.*;
import java.util.function.Supplier;

/** Snapshot-only belt status and queued base construction and cargo transfer controls. */
final class AsteroidMiningBaseCard {
    private record ShipChoice(String id, String label) {
        @Override public String toString() { return label; }
    }
    private record DeliveryChoice(ConstructionDeploymentProject.ConstructorDeliveryOrder order, String label) {
        @Override public String toString() { return label; }
    }
    private record ResourceChoice(String id, String label) {
        @Override public String toString() { return label; }
    }
    private record DirectAggregate(int sales, int unquoted, double kg, double revenue, double fuelCost) {
        DirectAggregate add(MiningResourceEconomics value) {
            return new DirectAggregate(sales + value.directSales(), unquoted + value.salesWithoutCostQuote(),
                    kg + value.soldKg(), revenue + value.revenueCredits(),
                    fuelCost + value.estimatedMinerFuelCostCredits());
        }
    }
    private record FreightAggregate(double kg, double operatingResult) {
        FreightAggregate add(TradeRoute route) {
            return new FreightAggregate(kg + route.totalVolumeMovedKg(),
                    operatingResult + route.cumulativeOperatingResultCredits());
        }
    }
    private record TransferLimits(double unloadKg, double loadKg, double storeFuelKg, double refuelKg) {}
    private AsteroidMiningBaseCard() {}

    static VBox create(GameState state, Fleet fleet, String ownerId, Supplier<GameState> current,
                       HumanController controller, Label feedback) {
        var context = beltContext(state, fleet);
        if (context == null || !ownerId.equals(fleet.ownerEntityId())) return null;
        var root = new VBox(8);
        root.setId("asteroid-base-card");
        root.setPadding(new Insets(10));
        root.setStyle("-fx-background-color: #101b30; -fx-border-color: #49718f; -fx-border-width: 1; -fx-background-radius: 6;");
        AccessibleUi.apply(root);
        root.getChildren().addAll(line(LocalizationCatalog.format("ui.asteroid_base.title", context.name(),
                        String.format(Locale.getDefault(), "%.2f", context.distanceKm()
                                / com.spaceconquest.engine.SolarRadiation.AU_KM)), "asteroid-base-title"),
                discoveredLots(state, context.beltId()),
                economicsSection(state, ownerId, context.beltId()),
                miningSection(state, fleet, ownerId, context.beltId(), current, controller, feedback));
        var base = state.asteroidMiningBases().stream().filter(item -> context.beltId().equals(item.beltId())).findFirst().orElse(null);
        var station = state.orbitalStations().stream().filter(item -> context.beltId().equals(item.planetOrbitId())
                && hasMiningStationServices(item)).findFirst().orElse(null);
        var project = state.constructionProjects().stream().filter(item ->
                context.beltId().equals(item.targetCelestialId())
                        && ConstructionDeploymentProject.TYPE_ORBITAL_STATION.equals(item.targetStructureType())
                        && "asteroid_mining_station".equals(item.stationBlueprintId())).findFirst().orElse(null);
        if (base != null && ownerId.equals(base.ownerEntityId())) {
            root.getChildren().add(storageSection(state, fleet, base, current, controller, feedback));
            VBox backlog = ConstructionBacklogDisplay.create(state, project, ownerId, current, controller, feedback);
            if (backlog != null && ownerId.equals(project.ownerEntityId())) root.getChildren().add(backlog);
        }
        else if (station != null && ownerId.equals(station.ownerEntityId()))
            root.getChildren().add(stationSummary(station));
        else if (station != null) root.getChildren().add(line(LocalizationCatalog.format(
                "ui.asteroid_base.foreign", ownerName(state, station.ownerEntityId())), "asteroid-base-foreign"));
        else if (base != null) root.getChildren().add(line(LocalizationCatalog.format(
                "ui.asteroid_base.foreign", ownerName(state, base.ownerEntityId())), "asteroid-base-foreign"));
        else if (project != null) root.getChildren().add(constructionStatus(state, project));
        else root.getChildren().add(constructionSection(state, fleet, ownerId, context.beltId(), current, controller, feedback));
        return root;
    }

    static VBox createIndependent(GameState state, IndependentShip ship, String ownerId,
                                  Supplier<GameState> current, HumanController controller, Label feedback) {
        if (state == null || ship == null || !ownerId.equals(ship.ownerEntityId())) return null;
        var card = create(state, ship.asFleetProxy(), ownerId, current, controller, feedback);
        if (card != null) card.setId("independent-asteroid-mining-" + ship.id());
        return card;
    }

    private static VBox miningSection(GameState state, Fleet fleet, String ownerId, String beltId,
                                      Supplier<GameState> current, HumanController controller, Label feedback) {
        var section = new VBox(6);
        section.getChildren().add(line(LocalizationCatalog.text("ui.asteroid_base.mining.heading"),
                "asteroid-base-mining-heading"));
        var miners = fleet.ships().stream().filter(ship -> ownerId.equals(ship.ownerEntityId()))
                .filter(ship -> design(state, ship) != null && design(state, ship).equippedModuleIds().stream()
                        .anyMatch(ShipMiningModuleCatalog.ids()::contains))
                .map(ship -> new ShipChoice(ship.id(), FleetDisplayNames.ship(state, ship.id()))).toList();
        if (miners.isEmpty()) {
            section.getChildren().add(line(LocalizationCatalog.text("ui.asteroid_base.mining.no_ship"),
                    "asteroid-base-no-miner"));
            return section;
        }
        var shipSelect = new ComboBox<ShipChoice>(); shipSelect.setId("asteroid-mining-ship"); shipSelect.getItems().setAll(miners);
        shipSelect.getSelectionModel().selectFirst();
        var resourceSelect = new ComboBox<ResourceChoice>(); resourceSelect.setId("asteroid-mining-resource");
        resourceSelect.getItems().add(new ResourceChoice(null,
                LocalizationCatalog.text("ui.asteroid_base.mining.any_resource")));
        var belt = AsteroidBeltFrontier.belt(state, beltId);
        if (belt != null) belt.resources().stream().distinct().sorted()
                .forEach(id -> resourceSelect.getItems().add(new ResourceChoice(id, MaterialDisplayNames.name(id))));
        resourceSelect.getSelectionModel().selectFirst();
        var status = line("", "asteroid-mining-order-status");
        var start = new Button(LocalizationCatalog.text("ui.asteroid_base.mining.start")); start.setId("asteroid-mining-start");
        var cancel = new Button(LocalizationCatalog.text("ui.asteroid_base.mining.cancel")); cancel.setId("asteroid-mining-cancel");
        Runnable refresh = () -> refreshMiningControls(state, fleet, ownerId, beltId, current, controller,
                shipSelect, resourceSelect, status, start, cancel);
        shipSelect.valueProperty().addListener((obs, old, value) -> refresh.run());
        resourceSelect.valueProperty().addListener((obs, old, value) -> refresh.run());
        start.setOnAction(event -> {
            var selected = shipSelect.getValue(); var resource = resourceSelect.getValue();
            var command = new StartShipMiningCommand(ownerId, selected == null ? null : selected.id(), beltId,
                    resource == null ? null : resource.id());
            if (submitTransfer(command, state, current, controller, feedback,
                    LocalizationCatalog.text("ui.asteroid_base.mining.queued"))) {
                status.setText(LocalizationCatalog.text("ui.asteroid_base.mining.queued")); start.setDisable(true);
            }
        });
        cancel.setOnAction(event -> {
            var selected = shipSelect.getValue();
            var command = new CancelShipMiningCommand(ownerId, selected == null ? null : selected.id());
            if (submitTransfer(command, state, current, controller, feedback,
                    LocalizationCatalog.text("ui.asteroid_base.mining.cancel_queued"))) {
                status.setText(LocalizationCatalog.text("ui.asteroid_base.mining.cancel_queued")); cancel.setDisable(true);
            }
        });
        refresh.run();
        section.getChildren().addAll(line(LocalizationCatalog.text("ui.asteroid_base.mining.help"),
                        "asteroid-mining-help"), shipSelect, resourceSelect, status, new HBox(7, start, cancel));
        return section;
    }

    private static void refreshMiningControls(GameState state, Fleet fleet, String ownerId, String beltId,
                                              Supplier<GameState> current, HumanController controller,
                                              ComboBox<ShipChoice> shipSelect, ComboBox<ResourceChoice> resourceSelect,
                                              Label status, Button start, Button cancel) {
        var selected = shipSelect.getValue();
        var ship = selected == null ? null : ship(fleet, selected.id());
        var order = ship == null ? null : state.shipMiningState().orders().get(ship.id());
        if (order != null && "Cancelled".equals(order.status())) order = null;
        if (order == null) status.setText(ship == null
                ? LocalizationCatalog.text("ui.asteroid_base.select_mining_ship") : cargoStatus(state, ship));
        else status.setText(miningDiagnostics(state, fleet, ship, order));
        var resource = resourceSelect.getValue();
        var command = new StartShipMiningCommand(ownerId, selected == null ? null : selected.id(), beltId,
                resource == null ? null : resource.id());
        start.setDisable(controller == null || current.get() != state || order != null || !command.validate(state));
        var cancelCommand = new CancelShipMiningCommand(ownerId, selected == null ? null : selected.id());
        cancel.setDisable(controller == null || current.get() != state || order == null || !cancelCommand.validate(state));
        String linkStatus = selected == null ? null : CommandLinkStatus.forShip(state, selected.id());
        if (linkStatus != null && !CommandLinkStatus.shipCanReceiveOrders(state, selected.id())) {
            start.setDisable(true);
            start.setTooltip(new javafx.scene.control.Tooltip(linkStatus));
            cancel.setDisable(true);
            cancel.setTooltip(new javafx.scene.control.Tooltip(linkStatus));
        } else {
            start.setTooltip(null);
            cancel.setTooltip(null);
        }
    }

    private static String miningDiagnostics(GameState state, Fleet fleet, ShipInstance ship,
                                            ShipMiningOrder order) {
        return LocalizationCatalog.format("ui.asteroid_mining.diagnostics", AsteroidMiningText.status(state, order.status()),
                miningTarget(state, order), order.preferredMaterialId() == null
                        ? LocalizationCatalog.text("ui.asteroid_mining.any_resource")
                        : MaterialDisplayNames.name(order.preferredMaterialId()),
                formatNumber(order.extractedKg(), 0), decisionDiagnostics(state, order),
                serviceStatus(state, fleet, order), fuelStatus(state, fleet, ship), cargoStatus(state, ship));
    }

    private static VBox economicsSection(GameState state, String ownerId, String beltId) {
        var section = new VBox(3);
        section.getChildren().add(line(LocalizationCatalog.text("ui.asteroid_base.economics.heading"),
                "asteroid-mining-economics-heading"));
        var direct = new TreeMap<String, DirectAggregate>();
        state.shipMiningState().economics().values().stream()
                .filter(item -> ownerId.equals(item.ownerId()) && beltId.equals(item.beltId()))
                .flatMap(item -> item.byMaterial().entrySet().stream())
                .forEach(entry -> direct.merge(entry.getKey(), new DirectAggregate(0, 0, 0, 0, 0)
                        .add(entry.getValue()), (left, right) -> new DirectAggregate(
                        left.sales() + right.sales(), left.unquoted() + right.unquoted(),
                        left.kg() + right.kg(), left.revenue() + right.revenue(),
                        left.fuelCost() + right.fuelCost())));
        var freight = freightEconomics(state, ownerId, beltId);
        var materials = new TreeSet<String>();
        materials.addAll(direct.keySet()); materials.addAll(freight.keySet());
        if (materials.isEmpty()) {
            section.getChildren().add(line(LocalizationCatalog.text("ui.asteroid_base.economics.empty"),
                    "asteroid-mining-economics-empty"));
            return section;
        }
        for (String material : materials) {
            var mining = direct.getOrDefault(material, new DirectAggregate(0, 0, 0, 0, 0));
            var shipping = freight.getOrDefault(material, new FreightAggregate(0, 0));
            section.getChildren().add(line(LocalizationCatalog.format("ui.asteroid_base.economics.row",
                    MaterialDisplayNames.name(material), mining.sales(), formatNumber(mining.kg(), 0),
                    formatNumber(mining.revenue(), 1), formatNumber(mining.fuelCost(), 1), mining.unquoted(),
                    formatNumber(shipping.kg(), 0), formatSignedNumber(shipping.operatingResult(), 1)),
                    "asteroid-mining-economics-" + material));
        }
        return section;
    }

    private static Map<String, FreightAggregate> freightEconomics(GameState state, String ownerId, String beltId) {
        String originHub = state.commercialHubs().stream().filter(hub -> beltId.equals(hub.entityId()))
                .map(com.spaceconquest.engine.CommercialHub::id).findFirst().orElse(null);
        if (originHub == null) return Map.of();
        var result = new TreeMap<String, FreightAggregate>();
        state.tradeRoutes().stream().filter(route -> route.id().startsWith("asteroid-freight-")
                        && ownerId.equals(route.ownerEntityId()) && originHub.equals(route.originEntityId()))
                .forEach(route -> result.merge(route.materialId(), new FreightAggregate(0, 0).add(route),
                        (left, right) -> new FreightAggregate(left.kg() + right.kg(),
                                left.operatingResult() + right.operatingResult())));
        return Map.copyOf(result);
    }

    private static String asteroidBeltId(GameState state, ShipMiningOrder order) {
        if (AsteroidBeltFrontier.belt(state, order.depositId()) != null) return order.depositId();
        return state.geologicalDeposits().stream().filter(item -> order.depositId().equals(item.id()))
                .map(item -> AsteroidBeltFrontier.belt(state, item.planetId()) == null ? null : item.planetId())
                .filter(Objects::nonNull).findFirst().orElse(null);
    }

    private static String decisionDiagnostics(GameState state, ShipMiningOrder order) {
        var selected = order.selectedDecision();
        var skipped = order.skippedDecision();
        if (selected == null && skipped == null) return "";
        var lines = new ArrayList<String>();
        if (selected != null) lines.add(formatDecision(state,
                LocalizationCatalog.text("ui.asteroid_mining.decision.selected"), selected));
        if (skipped != null && (selected == null || !skipped.depositId().equals(selected.depositId())))
            lines.add(formatDecision(state,
                    LocalizationCatalog.text("ui.asteroid_mining.decision.last_skipped"), skipped));
        return "\n" + String.join("\n", lines);
    }

    private static String formatDecision(GameState state, String label, ShipMiningDecision decision) {
        String receiver = decision.receiverId().isBlank()
                ? LocalizationCatalog.text("ui.asteroid_mining.no_receiver")
                : receiverName(state, decision.receiverId());
        return LocalizationCatalog.format("ui.asteroid_mining.decision.row", label,
                materialDeposit(state, decision.materialId()), receiver,
                formatNumber(decision.saleCredits(), 1), formatNumber(decision.minerFuelCostCredits(), 1),
                formatNumber(decision.freightCostCredits(), 1), formatNumber(decision.netCredits(), 1),
                AsteroidMiningText.decisionReason(decision.reason()));
    }

    private static String miningTarget(GameState state, ShipMiningOrder order) {
        String id = order.selectedDepositId() == null ? order.depositId() : order.selectedDepositId();
        var deposit = state.geologicalDeposits().stream().filter(item -> id.equals(item.id())).findFirst().orElse(null);
        if (deposit != null) return materialDeposit(state, deposit.materialId());
        var belt = AsteroidBeltFrontier.belt(state, order.depositId());
        return belt == null ? LocalizationCatalog.text("ui.asteroid_mining.unknown_target")
                : LocalizationCatalog.format("ui.asteroid_mining.prospecting", AsteroidBeltDisplayNames.name(belt));
    }

    private static String serviceStatus(GameState state, Fleet fleet, ShipMiningOrder order) {
        String plannedService = " | planned service: ";
        int plannedIndex = order.status().indexOf(plannedService);
        if (plannedIndex >= 0) {
            String planned = order.status().substring(plannedIndex + plannedService.length());
            if (fleet.location().inTransit())
                return LocalizationCatalog.format("ui.asteroid_mining.service.planned_destination",
                        siteLabel(state, fleet.location().destination()), AsteroidMiningText.serviceName(state, planned));
            return LocalizationCatalog.format("ui.asteroid_mining.service.planned_return",
                    AsteroidMiningText.serviceName(state, planned));
        }
        String blocked = " | Waiting: ";
        int blockedIndex = order.status().indexOf(blocked);
        if (blockedIndex >= 0)
            return LocalizationCatalog.format("ui.asteroid_mining.service.status",
                    AsteroidMiningText.serviceStatus(state, order.status().substring(blockedIndex + blocked.length())));
        if (fleet.location().inTransit()) {
            String label = siteLabel(state, fleet.location().destination());
            if (order.status().toLowerCase(Locale.ROOT).contains("service point"))
                return LocalizationCatalog.format("ui.asteroid_mining.service.destination", label);
            if (order.status().toLowerCase(Locale.ROOT).contains("fuel"))
                return LocalizationCatalog.format("ui.asteroid_mining.service.fuel_stop", label);
            return LocalizationCatalog.format("ui.asteroid_mining.service.travel_destination", label);
        }
        if (order.status().startsWith("Waiting:")) return LocalizationCatalog.format(
                "ui.asteroid_mining.service.status",
                AsteroidMiningText.serviceStatus(state, order.status().substring("Waiting: ".length())));
        return LocalizationCatalog.text("ui.asteroid_mining.service.automatic");
    }

    private static String siteLabel(GameState state, FleetLocation.Site site) {
        if (site == null) return LocalizationCatalog.text("ui.asteroid_mining.unknown_site");
        var base = state.asteroidMiningBases().stream().filter(item ->
                site.kind() == FleetLocation.Kind.DEEP_SPACE && site.entityId().equals(item.beltId())).findFirst().orElse(null);
        if (base != null) return base.name();
        var hub = state.commercialHubs().stream().filter(item -> site.entityId().equals(item.entityId())).findFirst().orElse(null);
        if (hub != null) return commercialHubName(asteroidOrBodyName(state, hub.entityId()));
        var belt = AsteroidBeltFrontier.belt(state, site.entityId());
        if (belt != null) return AsteroidBeltDisplayNames.name(belt);
        var deposit = state.geologicalDeposits().stream().filter(item -> site.entityId().equals(item.id())).findFirst().orElse(null);
        if (deposit != null) return materialDeposit(state, deposit.materialId());
        return LocalizationCatalog.text("ui.asteroid_mining.unknown_site");
    }

    private static String receiverName(GameState state, String receiverId) {
        var hub = state.commercialHubs().stream().filter(item -> receiverId.equals(item.id())).findFirst().orElse(null);
        return hub == null ? LocalizationCatalog.text("ui.asteroid_mining.commercial_market")
                : commercialHubName(asteroidOrBodyName(state, hub.entityId()));
    }

    private static String materialDeposit(GameState state, String materialId) {
        return LocalizationCatalog.format("ui.asteroid_mining.material_deposit", MaterialDisplayNames.name(materialId));
    }

    private static String commercialHubName(String location) {
        return LocalizationCatalog.format("ui.asteroid_mining.commercial_hub_at", location);
    }

    private static String asteroidOrBodyName(GameState state, String entityId) {
        var belt = AsteroidBeltFrontier.belt(state, entityId);
        return belt == null ? CorporateDisplayNames.headquarters(state, entityId) : AsteroidBeltDisplayNames.name(belt);
    }

    private static String ownerName(GameState state, String ownerId) {
        var empire = state.empires().stream().filter(item -> ownerId.equals(item.id())).findFirst().orElse(null);
        if (empire != null) return empire.name();
        return state.corporations().stream().filter(item -> ownerId.equals(item.id())).map(com.spaceconquest.engine.Corporation::name)
                .findFirst().orElse(LocalizationCatalog.text("ui.asteroid_mining.unknown_owner"));
    }

    private static String fuelStatus(GameState state, Fleet fleet, ShipInstance ship) {
        var design = design(state, ship);
        if (design == null || design.fuelCapacityKg() <= 0)
            return LocalizationCatalog.text("ui.asteroid_base.fuel.none");
        double protectedKg = fleet.fuelPolicy().reserveKg(state, fleet, ship);
        double usableKg = Math.max(0, ship.currentFuelKg() - protectedKg);
        return LocalizationCatalog.format("ui.asteroid_base.fuel.status", formatNumber(ship.currentFuelKg(), 0),
                formatNumber(design.fuelCapacityKg(), 0), formatNumber(protectedKg, 0), formatNumber(usableKg, 0));
    }

    private static String cargoStatus(GameState state, ShipInstance ship) {
        var design = design(state, ship);
        double capacity = design == null ? 0 : design.maxCargoMassKg();
        double cargo = ship.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum();
        return LocalizationCatalog.format("ui.asteroid_base.cargo.status", formatNumber(cargo, 0),
                formatNumber(capacity, 0));
    }

    private static VBox discoveredLots(GameState state, String beltId) {
        var section = new VBox(3);
        section.getChildren().add(line(LocalizationCatalog.text("ui.asteroid_base.lots.heading"),
                "asteroid-base-lots-heading"));
        var lots = state.geologicalDeposits().stream().filter(item -> beltId.equals(item.planetId()) && item.isDiscovered())
                .sorted(Comparator.comparing(com.spaceconquest.engine.industry.GeologicalDeposit::id)).toList();
        if (lots.isEmpty()) section.getChildren().add(line(LocalizationCatalog.text("ui.asteroid_base.lots.empty"),
                "asteroid-base-lots-empty"));
        for (int index = 0; index < lots.size(); index++) {
            var lot = lots.get(index);
            section.getChildren().add(line(LocalizationCatalog.format("ui.asteroid_base.lots.row",
                index + 1, MaterialDisplayNames.name(lot.materialId()), formatNumber(lot.remainingVolumeKg(), 0),
                    LocalizationCatalog.text(lot.isExploitable() ? "ui.asteroid_base.lots.exploitable"
                            : "ui.asteroid_base.lots.depleted")),
                "asteroid-base-lot-" + safeId(lot.id())));
        }
        return section;
    }

    private static VBox constructionStatus(GameState state, ConstructionDeploymentProject project) {
        var section = new VBox(4);
        double workPercent = 100 * Math.clamp(project.accumulatedProgressTurns() / project.requiredProgressTurns(), 0, 1);
        section.getChildren().addAll(line(LocalizationCatalog.format("ui.asteroid_base.constructor.project_title",
                        project.structureName()), "asteroid-base-construction-status"),
                line(LocalizationCatalog.format("ui.asteroid_base.constructor.project_progress",
                        String.format(Locale.getDefault(), "%.0f", workPercent),
                        String.format(Locale.getDefault(), "%,.0f", mass(project.consumedMaterialsKg())),
                        String.format(Locale.getDefault(), "%,.0f", mass(project.requiredMaterialsKg()))),
                        "asteroid-base-construction-progress"));
        if (project.constructorDeliveryOrder()
                != ConstructionDeploymentProject.ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY
                && !constructorAtProjectSite(state, project))
            section.getChildren().add(line(LocalizationCatalog.text("ui.asteroid_base.constructor.ship_away"),
                    "asteroid-base-construction-constructor-away"));
        boolean reusableYardRequired = project.orbitalYardMethod()
                == ConstructionDeploymentProject.OrbitalYardMethod.REUSABLE;
        if (reusableYardRequired && !ShipyardTechnology.reusableConstructionModulePresentAtSite(state,
                project.ownerEntityId(), project.targetSystemId(), project.targetCelestialId()))
            section.getChildren().add(line(LocalizationCatalog.text("ui.asteroid_base.constructor.yard_away"),
                    "asteroid-base-construction-module-away"));
        project.requiredMaterialsKg().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            double remaining = Math.max(0.0, entry.getValue()
                    - project.consumedMaterialsKg().getOrDefault(entry.getKey(), 0.0));
            if (remaining > 0.000001) section.getChildren().add(line(LocalizationCatalog.format(
                    "ui.asteroid_base.constructor.material_remaining", MaterialDisplayNames.name(entry.getKey()),
                    String.format(Locale.getDefault(), "%,.0f", remaining)),
                    "asteroid-base-construction-remaining-" + safeId(entry.getKey())));
        });
        return section;
    }

    private static boolean constructorAtProjectSite(GameState state, ConstructionDeploymentProject project) {
        if (project.constructionShipId() == null || project.constructionShipId().isBlank()) return true;
        boolean inFleet = state.fleets().stream().anyMatch(fleet ->
                FleetPositioning.atSpaceConstructionSite(state, fleet, project.targetSystemId(),
                        project.targetCelestialId()) && fleet.ships().stream()
                        .anyMatch(ship -> project.constructionShipId().equals(ship.id())));
        return inFleet || state.independentShips().stream().anyMatch(ship ->
                project.constructionShipId().equals(ship.id())
                        && FleetPositioning.atSpaceConstructionSite(state, ship.asFleetProxy(),
                        project.targetSystemId(), project.targetCelestialId()));
    }

    private static VBox constructionSection(GameState state, Fleet fleet, String ownerId, String beltId,
                                           Supplier<GameState> current, HumanController controller, Label feedback) {
        var section = new VBox(7);
        section.getChildren().add(line(LocalizationCatalog.text("ui.asteroid_base.missing"), "asteroid-base-missing"));
        var capability = AsteroidMiningBaseCatalog.capability();
        var empire = EconomicOwnership.empireFor(state, ownerId);
        if (capability == null || !ApplicationProduction.isAvailable(empire, AsteroidMiningBaseCatalog.APPLICATION_ID)) {
            section.getChildren().add(line(LocalizationCatalog.text("ui.asteroid_base.research_required"),
                    "asteroid-base-research-required"));
            return section;
        }
        var builder = new ComboBox<ShipChoice>();
        builder.setId("asteroid-base-builder");
        state.fleets().stream().filter(candidate -> ownerId.equals(candidate.ownerEntityId())
                        && FleetPositioning.atSpaceConstructionSite(state, candidate, fleet.currentSystemId(), beltId))
                .flatMap(candidate -> candidate.ships().stream())
                .filter(ship -> ownerId.equals(ship.ownerEntityId()))
                .filter(ship -> ShipCapabilities.cargo(design(state, ship)))
                .map(ship -> new ShipChoice(ship.id(), FleetDisplayNames.ship(state, ship.id())))
                .forEach(builder.getItems()::add);
        state.independentShips().stream().filter(ship -> ownerId.equals(ship.ownerEntityId())
                        && FleetPositioning.atSpaceConstructionSite(state, ship.asFleetProxy(),
                        fleet.currentSystemId(), beltId))
                .filter(ship -> ShipCapabilities.cargo(design(state, ship.ship())))
                .map(ship -> new ShipChoice(ship.id(), FleetDisplayNames.ship(state, ship.id())))
                .forEach(builder.getItems()::add);
        if (!builder.getItems().isEmpty()) builder.getSelectionModel().selectFirst();
        var name = new TextField(LocalizationCatalog.text("ui.asteroid_base.name_default"));
        name.setId("asteroid-base-name");
        var delivery = new ComboBox<DeliveryChoice>();
        delivery.setId("asteroid-base-constructor-order");
        delivery.getItems().addAll(
                new DeliveryChoice(ConstructionDeploymentProject.ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY,
                        LocalizationCatalog.text("ui.stations.constructor_required_only")),
                new DeliveryChoice(ConstructionDeploymentProject.ConstructorDeliveryOrder.UNLOAD_ALL_AND_RELEASE,
                        LocalizationCatalog.text("ui.stations.constructor_unload_release")),
                new DeliveryChoice(ConstructionDeploymentProject.ConstructorDeliveryOrder.UNLOAD_ALL_AND_CONSUME,
                        LocalizationCatalog.text("ui.stations.constructor_unload_consume")));
        delivery.setValue(delivery.getItems().getFirst());
        var deliveryLabel = new Label(LocalizationCatalog.text("ui.stations.constructor_order"));
        deliveryLabel.setLabelFor(delivery);
        var requirements = new VBox(3);
        var build = new Button(LocalizationCatalog.text("ui.asteroid_base.constructor.build_button"));
        build.setId("asteroid-base-build");
        Runnable refresh = () -> {
            var selected = builder.getValue();
            var requirementLines = new ArrayList<Label>();
            boolean modulePresent = ShipyardTechnology.orbitalConstructionYardPresentAtSite(state, ownerId,
                    fleet.currentSystemId(), beltId);
            requirementLines.add(line(LocalizationCatalog.text(modulePresent
                            ? "ui.asteroid_base.constructor.ready" : "ui.asteroid_base.constructor.required"),
                    "asteroid-base-constructor-requirement"));
            var buildCommand = selected == null ? null : new BuildAsteroidMiningBaseCommand(ownerId,
                    selected.id(), beltId, name.getText().trim(), delivery.getValue().order());
            var constructionBill = buildCommand == null ? Map.<String, Double>of()
                    : buildCommand.materialQuote(state);
            constructionBill.entrySet().stream().sorted(Map.Entry.comparingByKey()).map(entry -> {
                double carried = siteCargoKg(state, fleet.currentSystemId(), beltId, entry.getKey(), ownerId);
                double shortfall = Math.max(0, entry.getValue() - carried);
                String detail = shortfall > 1e-6 ? LocalizationCatalog.format(
                        "ui.asteroid_base.constructor.material_shortfall",
                        String.format(Locale.getDefault(), "%,.0f", shortfall))
                        : LocalizationCatalog.text("ui.asteroid_base.constructor.material_ready");
                return line(LocalizationCatalog.format("ui.asteroid_base.constructor.material_cargo",
                        MaterialDisplayNames.name(entry.getKey()), String.format(Locale.getDefault(), "%,.0f", carried),
                        String.format(Locale.getDefault(), "%,.0f", entry.getValue()), detail),
                        "asteroid-base-requirement-" + safeId(entry.getKey()));
            }).forEach(requirementLines::add);
            requirements.getChildren().setAll(requirementLines);
            build.setDisable(controller == null || current.get() != state || selected == null || name.getText().isBlank()
                    || !new BuildAsteroidMiningBaseCommand(ownerId, selected == null ? null : selected.id(), beltId,
                    name.getText().trim(), delivery.getValue().order()).validate(state));
        };
        builder.valueProperty().addListener((obs, old, value) -> refresh.run());
        name.textProperty().addListener((obs, old, value) -> refresh.run());
        delivery.valueProperty().addListener((obs, old, value) -> refresh.run());
        build.setOnAction(event -> {
            var selected = builder.getValue();
            if (controller == null || selected == null) return;
            var command = new BuildAsteroidMiningBaseCommand(ownerId, selected.id(), beltId,
                    name.getText().trim(), delivery.getValue().order());
            GameState latest = current.get();
            if (latest != state || !command.validate(latest)) { feedback.setText(LocalizationCatalog.text(
                    "ui.asteroid_base.constructor.changed")); return; }
            controller.stageCommand(command);
            feedback.setText(LocalizationCatalog.text("ui.asteroid_base.constructor.queued"));
            build.setDisable(true);
        });
        refresh.run();
        section.getChildren().addAll(line(LocalizationCatalog.text("ui.asteroid_base.constructor.help"),
                "asteroid-base-construction-help"),
                builder, name, deliveryLabel, delivery, requirements, build);
        if (builder.getItems().isEmpty()) section.getChildren().add(line(
                LocalizationCatalog.text("ui.asteroid_base.constructor.no_ship"),
                "asteroid-base-no-builder"));
        return section;
    }


    private static double siteCargoKg(GameState state, String systemId, String beltId,
                                      String materialId, String ownerId) {
        double fleetCargo = state.fleets().stream().filter(candidate -> ownerId.equals(candidate.ownerEntityId())
                        && FleetPositioning.atSpaceConstructionSite(state, candidate, systemId, beltId))
                .flatMap(candidate -> candidate.ships().stream())
                .filter(ship -> ownerId.equals(ship.ownerEntityId()))
                .mapToDouble(ship -> ship.storedCargoKg().getOrDefault(materialId, 0.0)).sum();
        double independentCargo = state.independentShips().stream()
                .filter(candidate -> ownerId.equals(candidate.ownerEntityId())
                        && FleetPositioning.atSpaceConstructionSite(state, candidate.asFleetProxy(), systemId, beltId))
                .mapToDouble(candidate -> candidate.ship().storedCargoKg().getOrDefault(materialId, 0.0)).sum();
        return fleetCargo + independentCargo;
    }

    private static boolean hasMiningStationServices(OrbitalStation station) {
        return station.isOperational() && station.hasModuleType(StationModule.TYPE_CIVILIAN_HANGAR)
                && station.cargoCapacityKg() > 0;
    }

    private static VBox stationSummary(OrbitalStation station) {
        var section = new VBox(5);
        section.getChildren().addAll(line(LocalizationCatalog.format("ui.asteroid_base.storage_capacity",
                        station.name(), String.format(Locale.getDefault(), "%,.0f", station.storedCargoMassKg()),
                        String.format(Locale.getDefault(), "%,.0f", station.cargoCapacityKg())),
                "asteroid-base-station-capacity"),
                line(LocalizationCatalog.format("ui.asteroid_base.station_services",
                                station.hasModuleType(StationModule.TYPE_CIVILIAN_HANGAR)
                                        ? LocalizationCatalog.text("ui.common.installed")
                                        : LocalizationCatalog.text("ui.common.not_installed"),
                                String.format(Locale.getDefault(), "%,.0f", station.fuelStorageCapacityKg())),
                        "asteroid-base-station-services"),
                line(LocalizationCatalog.text("ui.asteroid_base.station_manage"), "asteroid-base-station-manage"));
        return section;
    }

    private static VBox storageSection(GameState state, Fleet fleet, AsteroidMiningBase base,
                                       Supplier<GameState> current, HumanController controller, Label feedback) {
        var section = new VBox(7);
        section.getChildren().addAll(line(LocalizationCatalog.format("ui.asteroid_base.storage_capacity", base.name(),
                String.format(Locale.getDefault(), "%,.0f", base.storedKg()),
                String.format(Locale.getDefault(), "%,.0f", base.storageCapacityKg())), "asteroid-base-capacity"),
                inventory(base.oreInventory(), base),
                storedMaterialInventory(base));
        section.getChildren().add(fuelInventory(base));
        var ships = new ComboBox<ShipChoice>();
        ships.setId("asteroid-base-transfer-ship");
        state.fleets().stream().filter(candidate -> base.ownerEntityId().equals(candidate.ownerEntityId())
                        && FleetPositioning.atSpaceConstructionSite(state, candidate, base.systemId(), base.beltId()))
                .flatMap(candidate -> candidate.ships().stream())
                .filter(ship -> base.ownerEntityId().equals(ship.ownerEntityId()))
                .map(ship -> new ShipChoice(ship.id(), FleetDisplayNames.ship(state, ship.id())))
                .forEach(ships.getItems()::add);
        state.independentShips().stream().filter(candidate -> base.ownerEntityId().equals(candidate.ownerEntityId())
                        && FleetPositioning.atSpaceConstructionSite(state, candidate.asFleetProxy(),
                        base.systemId(), base.beltId()))
                .map(IndependentShip::ship).filter(ship -> base.ownerEntityId().equals(ship.ownerEntityId()))
                .map(ship -> new ShipChoice(ship.id(), FleetDisplayNames.ship(state, ship.id())))
                .forEach(ships.getItems()::add);
        if (!ships.getItems().isEmpty()) ships.getSelectionModel().selectFirst();
        var materials = new ComboBox<String>();
        materials.setId("asteroid-base-transfer-material");
        var fuelMaterials = new ComboBox<String>();
        fuelMaterials.setId("asteroid-base-fuel-material");
        materials.setConverter(materialConverter(materials));
        fuelMaterials.setConverter(materialConverter(fuelMaterials));
        var unloadAmount = transferQuantity("asteroid-base-unload-quantity");
        var loadAmount = transferQuantity("asteroid-base-load-quantity");
        var storeFuelAmount = transferQuantity("asteroid-base-store-fuel-quantity");
        var refuelAmount = transferQuantity("asteroid-base-refuel-quantity");
        var unload = new Button(LocalizationCatalog.text("ui.asteroid_base.unload_stock"));
        unload.setId("asteroid-base-unload");
        var load = new Button(LocalizationCatalog.text("ui.asteroid_base.transfer.load"));
        load.setId("asteroid-base-load");
        var storeFuel = new Button(LocalizationCatalog.text("ui.asteroid_base.transfer.store_fuel"));
        storeFuel.setId("asteroid-base-store-fuel");
        var refuel = new Button(LocalizationCatalog.text("ui.asteroid_base.transfer.refuel"));
        refuel.setId("asteroid-base-refuel");
        Runnable updateButtonStates = () -> {
            var selected = ships.getValue();
            String material = materials.getValue();
            String fuelMaterial = fuelMaterials.getValue();
            unload.setDisable(controller == null || current.get() != state || selected == null || material == null
                    || !new UnloadShipToAsteroidMiningBaseCommand(base.ownerEntityId(), selected.id(), base.id(),
                    material, value(unloadAmount)).validate(state));
            load.setDisable(controller == null || current.get() != state || selected == null || material == null
                    || !new LoadShipFromAsteroidMiningBaseCommand(base.ownerEntityId(), selected.id(), base.id(),
                    material, value(loadAmount)).validate(state));
            storeFuel.setDisable(controller == null || current.get() != state || selected == null || fuelMaterial == null
                    || !new StoreAsteroidMiningBaseFuelCommand(base.ownerEntityId(), selected.id(), base.id(),
                    fuelMaterial, value(storeFuelAmount)).validate(state));
            refuel.setDisable(controller == null || current.get() != state || selected == null
                    || !new RefuelShipFromAsteroidMiningBaseCommand(base.ownerEntityId(), selected.id(), base.id(),
                    value(refuelAmount)).validate(state));
        };
        Runnable refresh = () -> {
            var selected = ships.getValue();
            ShipInstance ship = selected == null ? null : ship(state, selected.id());
            materials.getItems().setAll(materialOptions(state, ship, base));
            if (!materials.getItems().isEmpty() && !materials.getItems().contains(materials.getValue())) materials.getSelectionModel().selectFirst();
            fuelMaterials.getItems().setAll(fuelMaterialOptions(state, ship, base));
            if (!fuelMaterials.getItems().isEmpty() && !fuelMaterials.getItems().contains(fuelMaterials.getValue())) fuelMaterials.getSelectionModel().selectFirst();
            String material = materials.getValue();
            String fuelMaterial = fuelMaterials.getValue();
            TransferLimits limits = selected == null ? new TransferLimits(0, 0, 0, 0)
                    : transferLimits(state, base, ship, material, fuelMaterial);
            setMaximum(unloadAmount, limits.unloadKg());
            setMaximum(loadAmount, limits.loadKg());
            setMaximum(storeFuelAmount, limits.storeFuelKg());
            setMaximum(refuelAmount, limits.refuelKg());
            updateButtonStates.run();
        };
        ships.valueProperty().addListener((obs, old, value) -> refresh.run());
        materials.valueProperty().addListener((obs, old, value) -> refresh.run());
        fuelMaterials.valueProperty().addListener((obs, old, value) -> refresh.run());
        unloadAmount.valueProperty().addListener((obs, old, value) -> updateButtonStates.run());
        loadAmount.valueProperty().addListener((obs, old, value) -> updateButtonStates.run());
        storeFuelAmount.valueProperty().addListener((obs, old, value) -> updateButtonStates.run());
        refuelAmount.valueProperty().addListener((obs, old, value) -> updateButtonStates.run());
        unload.setOnAction(event -> {
            if (submitTransfer(new UnloadShipToAsteroidMiningBaseCommand(base.ownerEntityId(),
                    ships.getValue().id(), base.id(), materials.getValue(), value(unloadAmount)), state, current,
                    controller, feedback, LocalizationCatalog.text("ui.asteroid_base.unload_stock_queued"))) {
                unload.setDisable(true); load.setDisable(true);
            }
        });
        load.setOnAction(event -> {
            if (submitTransfer(new LoadShipFromAsteroidMiningBaseCommand(base.ownerEntityId(),
                    ships.getValue().id(), base.id(), materials.getValue(), value(loadAmount)), state, current,
                    controller, feedback, LocalizationCatalog.text("ui.asteroid_base.transfer.load_queued"))) {
                unload.setDisable(true); load.setDisable(true);
            }
        });
        storeFuel.setOnAction(event -> submitTransfer(new StoreAsteroidMiningBaseFuelCommand(base.ownerEntityId(),
                ships.getValue().id(), base.id(), fuelMaterials.getValue(), value(storeFuelAmount)), state, current,
                controller, feedback, LocalizationCatalog.text("ui.asteroid_base.transfer.fuel_queued")));
        refuel.setOnAction(event -> submitTransfer(new RefuelShipFromAsteroidMiningBaseCommand(base.ownerEntityId(),
                ships.getValue().id(), base.id(), value(refuelAmount)), state, current, controller, feedback,
                LocalizationCatalog.text("ui.asteroid_base.transfer.refuel_queued")));
        refresh.run();
        section.getChildren().addAll(line(LocalizationCatalog.text("ui.asteroid_base.transfer_help"),
                        "asteroid-base-transfer-help"), ships,
                new HBox(7, materials, unloadAmount, unload), new HBox(7, loadAmount, load),
                new HBox(7, fuelMaterials, storeFuelAmount, storeFuel), new HBox(7, refuelAmount, refuel));
        if (ships.getItems().isEmpty()) section.getChildren().add(line(
                LocalizationCatalog.text("ui.asteroid_base.transfer.no_ship"), "asteroid-base-no-ships"));
        return section;
    }

    private static VBox inventory(OreInventory inventory, AsteroidMiningBase base) {
        var section = new VBox(3);
        section.getChildren().add(line(LocalizationCatalog.text("ui.asteroid_base.inventory.heading"),
                "asteroid-base-inventory-heading"));
        var materials = inventory.lots().stream().map(com.spaceconquest.engine.industry.OreLot::materialId).distinct().sorted().toList();
        if (materials.isEmpty()) section.getChildren().add(line(
                LocalizationCatalog.text("ui.asteroid_base.inventory.empty"), "asteroid-base-empty"));
        for (String material : materials) {
            double quantity = inventory.massKg(material);
            var assay = inventory.assay(material, quantity);
            section.getChildren().add(line(LocalizationCatalog.format("ui.asteroid_base.inventory.row",
                    MaterialDisplayNames.name(material), formatNumber(quantity, 0),
                    new TreeMap<>(assay.massPercent())), "asteroid-base-stock-" + safeId(material)));
        }
        return section;
    }

    private static VBox fuelInventory(AsteroidMiningBase base) {
        var section = new VBox(3);
        section.getChildren().add(line(LocalizationCatalog.text("ui.asteroid_base.fuel.heading"),
                "asteroid-base-fuel-heading"));
        if (base.fuelInventoryKg().isEmpty()) section.getChildren().add(line(
                LocalizationCatalog.text("ui.asteroid_base.fuel.empty"), "asteroid-base-fuel-empty"));
        base.fuelInventoryKg().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry ->
                section.getChildren().add(line(LocalizationCatalog.format("ui.asteroid_base.fuel.row",
                        MaterialDisplayNames.name(entry.getKey()), formatNumber(entry.getValue(), 0)),
                        "asteroid-base-fuel-" + safeId(entry.getKey()))));
        return section;
    }

    private static List<String> fuelMaterialOptions(GameState state, ShipInstance ship, AsteroidMiningBase base) {
        if (ship == null) return List.of();
        var design = FleetSupplySimulation.design(state, ship);
        var drive = design == null ? null : PropulsionCatalog.mainDrive(design.equippedModuleIds());
        if (drive == null) return List.of();
        var options = new TreeSet<String>();
        var compatible = new HashSet<>(drive.propellantMaterials(1).keySet());
        PropulsionCatalog.reactorFuels(drive.moduleId(), design).stream()
                .map(PropulsionCatalog.ReactorFuel::materialId).forEach(compatible::add);
        compatible.stream().filter(id -> ship.storedCargoKg().getOrDefault(id, 0.0)
                - ship.oreInventory().massKg(id) > 1e-6).forEach(options::add);
        base.fuelInventoryKg().keySet().stream().filter(compatible::contains).forEach(options::add);
        return List.copyOf(options);
    }

    private static javafx.util.StringConverter<String> materialConverter(ComboBox<String> choices) {
        return new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return MaterialDisplayNames.name(id); }
            @Override public String fromString(String name) { return choices.getItems().stream()
                    .filter(id -> MaterialDisplayNames.name(id).equals(name)).findFirst().orElse(null); }
        };
    }

    private static List<String> materialOptions(GameState state, ShipInstance ship, AsteroidMiningBase base) {
        var options = new TreeSet<String>();
        if (ship != null) {
            var depositIds = new HashSet<String>();
            state.geologicalDeposits().stream().filter(item -> base.beltId().equals(item.planetId()))
                    .forEach(item -> depositIds.add(item.id()));
            ship.oreInventory().lots().stream().filter(lot -> depositIds.contains(lot.originId()))
                    .map(com.spaceconquest.engine.industry.OreLot::materialId).forEach(options::add);
            ship.storedCargoKg().keySet().stream().filter(material ->
                    ship.storedCargoKg().getOrDefault(material, 0.0)
                            - ship.oreInventory().massKg(material) > 1e-6)
                    .forEach(options::add);
        }
        base.oreInventory().lots().stream().map(com.spaceconquest.engine.industry.OreLot::materialId).forEach(options::add);
        base.storedMaterialsKg().keySet().forEach(options::add);
        return List.copyOf(options);
    }

    private static TransferLimits transferLimits(GameState state, AsteroidMiningBase base, ShipInstance ship,
            String material, String fuelMaterial) {
        if (ship == null) return new TransferLimits(0, 0, 0, 0);
        var design = FleetSupplySimulation.design(state, ship);
        if (design == null) return new TransferLimits(0, 0, 0, 0);
        double freeCargo = Math.max(0, design.maxCargoMassKg() - cargoMassKg(ship));
        double unload = 0;
        double load = 0;
        if (material != null) {
            double eligibleOre = eligibleBeltOreKg(state, ship, base, material);
            double ordinaryCargo = Math.max(0, ship.storedCargoKg().getOrDefault(material, 0.0)
                    - ship.oreInventory().massKg(material));
            unload = Math.min(base.remainingCapacityKg(), eligibleOre + ordinaryCargo);
            load = Math.min(freeCargo, base.materialKg(material) + base.storedMaterialKg(material));
        }
        double storeFuel = 0;
        if (fuelMaterial != null) {
            double fuelCargo = Math.max(0, ship.storedCargoKg().getOrDefault(fuelMaterial, 0.0)
                    - ship.oreInventory().massKg(fuelMaterial));
            storeFuel = Math.min(base.remainingCapacityKg(), fuelCargo);
        }
        double missingFuel = Math.max(0, design.fuelCapacityKg() - ship.currentFuelKg());
        var refuelPlan = AsteroidMiningBaseFueling.plan(state, base.id(), ship.id(), missingFuel);
        double refuel = refuelPlan == null ? 0 : refuelPlan.propellantKg();
        return new TransferLimits(unload, load, storeFuel, refuel);
    }

    private static Spinner<Double> transferQuantity(String id) {
        var amount = new Spinner<Double>();
        amount.setId(id);
        amount.setValueFactory(new SpinnerValueFactory.DoubleSpinnerValueFactory(0, 1.0e12, 1, 100));
        amount.setEditable(true);
        return amount;
    }

    private static void setMaximum(Spinner<Double> amount, double maximum) {
        var factory = (SpinnerValueFactory.DoubleSpinnerValueFactory) amount.getValueFactory();
        factory.setMax(maximum);
        double current = value(amount);
        if (current > maximum || current <= 0 && maximum > 0) factory.setValue(Math.min(1, maximum));
    }

    private static double value(Spinner<Double> amount) {
        return amount.getValue() == null ? 0 : amount.getValue();
    }

    private static double eligibleBeltOreKg(GameState state, ShipInstance ship, AsteroidMiningBase base,
            String material) {
        var deposits = new HashSet<String>();
        state.geologicalDeposits().stream().filter(item -> base.beltId().equals(item.planetId()))
                .map(com.spaceconquest.engine.industry.GeologicalDeposit::id).forEach(deposits::add);
        return ship.oreInventory().lots().stream().filter(lot -> material.equals(lot.materialId())
                && deposits.contains(lot.originId()))
                .mapToDouble(com.spaceconquest.engine.industry.OreLot::massKg).sum();
    }

    private static double cargoMassKg(ShipInstance ship) {
        return ship.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum()
                + ship.passengerCount() * 80.0;
    }

    private static VBox storedMaterialInventory(AsteroidMiningBase base) {
        var section = new VBox(3);
        section.getChildren().add(line(LocalizationCatalog.text("ui.asteroid_base.stored_materials_heading"),
                "asteroid-base-stored-materials-heading"));
        if (base.storedMaterialsKg().isEmpty())
            section.getChildren().add(line(LocalizationCatalog.text("ui.asteroid_base.stored_materials_empty"),
                    "asteroid-base-stored-materials-empty"));
        base.storedMaterialsKg().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry ->
                section.getChildren().add(line(LocalizationCatalog.format("ui.asteroid_base.inventory.material_row",
                        MaterialDisplayNames.name(entry.getKey()), String.format(Locale.getDefault(), "%,.0f", entry.getValue())),
                        "asteroid-base-stored-material-" + safeId(entry.getKey()))));
        return section;
    }

    private static boolean submitTransfer(com.spaceconquest.control.command.GameCommand command, GameState displayed,
                                       Supplier<GameState> current, HumanController controller, Label feedback, String message) {
        GameState latest = current.get();
        if (controller == null || latest == null || latest != displayed || !command.validate(latest)) {
            feedback.setText(LocalizationCatalog.text("ui.asteroid_base.transfer.invalid"));
            return false;
        }
        controller.stageCommand(command);
        feedback.setText(LocalizationCatalog.format("ui.asteroid_base.transfer.recheck", message));
        return true;
    }

    private static FleetContext beltContext(GameState state, Fleet fleet) {
        if (state == null || fleet == null || fleet.location().current().kind() != FleetLocation.Kind.DEEP_SPACE) return null;
        var belt = AsteroidBeltFrontier.belt(state, fleet.location().current().entityId());
        if (belt == null) return null;
        String system = state.solarSystems().stream().filter(item -> item.asteroidBelts().stream().anyMatch(candidate -> candidate.id().equals(belt.id())))
                .map(com.spaceconquest.engine.SolarSystem::id).findFirst().orElse(null);
        return system == null || belt.distanceKm() == null ? null : new FleetContext(belt.id(), system,
                AsteroidBeltDisplayNames.name(belt), belt.distanceKm());
    }
    private record FleetContext(String beltId, String systemId, String name, double distanceKm) {}
    private static ShipDesign design(GameState state, ShipInstance ship) {
        return state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId())).findFirst().orElse(null);
    }
    private static ShipInstance ship(Fleet fleet, String shipId) {
        return fleet.ships().stream().filter(item -> item.id().equals(shipId)).findFirst().orElse(null);
    }
    private static ShipInstance ship(GameState state, String shipId) {
        var fleetShip = state.fleets().stream().flatMap(fleet -> fleet.ships().stream())
                .filter(item -> item.id().equals(shipId)).findFirst().orElse(null);
        return fleetShip != null ? fleetShip : state.independentShips().stream()
                .filter(item -> item.id().equals(shipId)).map(IndependentShip::ship).findFirst().orElse(null);
    }
    private static double mass(Map<String, Double> quantities) { return quantities.values().stream().mapToDouble(Double::doubleValue).sum(); }
    private static String safeId(String value) { return value.replaceAll("[^A-Za-z0-9_-]", "_"); }
    private static String formatNumber(double value, int decimals) {
        return String.format(Locale.getDefault(), "%,." + decimals + "f", value);
    }
    private static String formatSignedNumber(double value, int decimals) {
        return String.format(Locale.getDefault(), "%+,." + decimals + "f", value);
    }
    private static Label line(String value, String id) {
        var label = new Label(value); label.setId(id); label.setWrapText(true); return label;
    }
}
