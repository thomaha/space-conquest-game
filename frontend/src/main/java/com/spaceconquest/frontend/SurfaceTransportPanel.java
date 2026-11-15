package com.spaceconquest.frontend;

import com.spaceconquest.control.command.GameCommand;
import com.spaceconquest.control.command.LoadOrbitalCargoCommand;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.logistics.InfrastructureService;
import com.spaceconquest.engine.logistics.LaunchService;
import com.spaceconquest.engine.logistics.LaunchServiceWork;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import javafx.beans.binding.Bindings;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Body-local surface-to-orbit providers and freight transfer actions. */
public final class SurfaceTransportPanel {
    private SurfaceTransportPanel() {}

    public static VBox create(GameState state, String owner, String body, Supplier<GameState> current,
                              Consumer<GameCommand> submit) {
        var root = new VBox(10);
        root.setId("planet-surface-transport");
        AccessibleUi.apply(root);
        root.getChildren().add(FactoryBuildBrowser.label(
                LocalizationCatalog.text("ui.planet.transport.introduction")));
        if (state == null) {
            root.getChildren().add(FactoryBuildBrowser.label(LocalizationCatalog.text("ui.planet.transport.no_snapshot")));
            return root;
        }
        List<IndustrialFacility> providers = state.industrialFacilities().stream()
                .filter(facility -> body.equals(facility.planetId()))
                .filter(facility -> InfrastructureService.find(facility.applicationId()) != null)
                .sorted(Comparator.comparing(IndustrialFacility::applicationId).thenComparing(IndustrialFacility::id))
                .toList();
        if (providers.isEmpty()) {
            root.getChildren().add(FactoryBuildBrowser.label(
                    LocalizationCatalog.text("ui.planet.transport.no_providers")));
        }
        for (IndustrialFacility provider : providers) {
            var service = InfrastructureService.find(provider.applicationId()).capability();
            double capacity = remainingWorkCapacity(state, provider.id());
            var card = new VBox(6);
            card.setId("surface-transport-provider-" + provider.id());
            card.getChildren().addAll(
                    FactoryBuildBrowser.label(TechnologyDisplayNames.application(provider.applicationId())),
                    FactoryBuildBrowser.label(LocalizationCatalog.format("ui.planet.transport.provider_status",
                            modeName(service.mode()), capacity > 0
                                    ? LocalizationCatalog.format("ui.planet.transport.capacity_remaining",
                                    String.format(Locale.getDefault(), "%.0f", capacity))
                                    : LocalizationCatalog.text("ui.planet.transport.capacity_exhausted"))));
            if (service.mode() == LaunchService.Mode.MASS_DRIVER && capacity > 0)
                card.getChildren().add(massDriverFreight(state, provider, owner, current, submit));
            AccessibleUi.apply(card);
            root.getChildren().add(card);
        }
        VBox.setVgrow(root, Priority.ALWAYS);
        return root;
    }

    private static VBox massDriverFreight(GameState state, IndustrialFacility driver, String owner,
                                          Supplier<GameState> current, Consumer<GameCommand> submit) {
        var box = new VBox(6);
        box.setId("mass-driver-freight-" + driver.id());
        double capacity = Math.floor(remainingWorkCapacity(state, driver.id()));
        int maxKg = (int) Math.min(Integer.MAX_VALUE, Math.max(0, capacity));
        if (maxKg < 1) {
            box.getChildren().add(FactoryBuildBrowser.label(
                    LocalizationCatalog.text("ui.planet.transport.mass_driver_unavailable")));
            return box;
        }
        var hub = state.commercialHubs().stream().filter(item -> driver.planetId().equals(item.entityId()))
                .findFirst().orElse(null);
        var materials = new ComboBox<String>();
        materials.setId("mass-driver-material-" + driver.id());
        if (hub != null) hub.activeOrders().entrySet().stream().filter(entry -> entry.getValue().supplyKg() > 0)
                .map(java.util.Map.Entry::getKey).sorted().forEach(materials.getItems()::add);
        materials.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return id == null ? "" : MaterialDisplayNames.name(id); }
            @Override public String fromString(String value) {
                return materials.getItems().stream().filter(id -> MaterialDisplayNames.name(id).equals(value))
                        .findFirst().orElse(null);
            }
        });
        materials.setPromptText(LocalizationCatalog.text("ui.planet.transport.local_cargo_prompt"));
        var ships = new ComboBox<String>();
        ships.setId("mass-driver-ship-" + driver.id());
        ships.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return id == null ? "" : FleetDisplayNames.ship(state, id); }
            @Override public String fromString(String value) {
                return state.fleets().stream().flatMap(fleet -> fleet.ships().stream())
                        .filter(ship -> FleetDisplayNames.ship(state, ship.id()).equals(value))
                        .map(ShipInstance::id).findFirst().orElse(null);
            }
        });
        state.fleets().stream().filter(fleet -> fleet.location().isAt(FleetLocation.Site.orbit(driver.planetId())))
                .filter(fleet -> fleet.ships().stream().anyMatch(ship -> ownedBy(state, owner, ship)))
                .flatMap(fleet -> fleet.ships().stream().filter(ship -> ownedBy(state, owner, ship)))
                .map(ShipInstance::id).sorted().forEach(ships.getItems()::add);
        ships.setPromptText(LocalizationCatalog.text("ui.planet.transport.owned_ship_prompt"));
        var kilograms = new Spinner<Integer>(1, maxKg, Math.min(100, maxKg), 10);
        kilograms.setEditable(true);
        var feedback = new Label(materials.getItems().isEmpty()
                ? LocalizationCatalog.text("ui.planet.transport.no_local_stock")
                : LocalizationCatalog.text("ui.planet.transport.select_cargo_and_ship"));
        feedback.setWrapText(true);
        var launch = new Button(LocalizationCatalog.text("ui.planet.transport.launch_button"));
        launch.setId("mass-driver-launch-" + driver.id());
        launch.disableProperty().bind(Bindings.createBooleanBinding(
                () -> !validLaunch(state, driver, materials.getValue(), ships.getValue(),
                        kilograms.getValue(), current.get()), materials.valueProperty(), ships.valueProperty(),
                kilograms.valueProperty()));
        launch.setTooltip(new Tooltip(LocalizationCatalog.text("ui.planet.transport.launch_tooltip")));
        launch.setOnAction(event -> {
            GameState latest = current.get();
            if (validLaunch(state, driver, materials.getValue(), ships.getValue(), kilograms.getValue(), latest)) {
                submit.accept(command(driver, materials.getValue(), ships.getValue(), kilograms.getValue()));
                feedback.setText(LocalizationCatalog.text("ui.planet.transport.launch_queued"));
            } else {
                feedback.setText(LocalizationCatalog.text("ui.planet.transport.launch_unavailable"));
            }
        });
        box.getChildren().addAll(FactoryBuildBrowser.label(LocalizationCatalog.text("ui.planet.transport.cargo_heading")),
                new FlowPane(8, 8, materials, ships, kilograms, launch), feedback);
        VBox.setVgrow(box, Priority.NEVER);
        return box;
    }

    private static boolean ownedBy(GameState state, String owner, ShipInstance ship) {
        return owner.equals(ship.ownerEntityId()) || state.corporations().stream()
                .filter(corporation -> owner.equals(corporation.empireId()))
                .map(Corporation::id).anyMatch(ship.ownerEntityId()::equals);
    }

    private static boolean validLaunch(GameState displayed, IndustrialFacility driver, String material,
                                      String ship, Integer kilograms, GameState current) {
        return current == displayed && material != null && ship != null && kilograms != null
                && command(driver, material, ship, kilograms).validate(current);
    }

    private static LoadOrbitalCargoCommand command(IndustrialFacility driver, String material,
                                                   String ship, int kilograms) {
        return new LoadOrbitalCargoCommand(ship, driver.planetId(), material, kilograms,
                LaunchService.Mode.MASS_DRIVER, driver.id());
    }

    private static double remainingWorkCapacity(GameState state, String providerId) {
        return Math.max(0.0, LaunchServiceWork.capacity(state, providerId)
                - state.launchUsageKg().getOrDefault(providerId, 0.0));
    }

    private static String modeName(LaunchService.Mode mode) {
        return switch (mode) {
            case MASS_DRIVER -> LocalizationCatalog.text("ui.planet.transport.mode.mass_driver");
            case SPACE_ELEVATOR -> LocalizationCatalog.text("ui.planet.transport.mode.space_elevator");
            case ROCKET -> LocalizationCatalog.text("ui.planet.transport.mode.rocket");
        };
    }
}
