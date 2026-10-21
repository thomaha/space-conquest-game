package com.spaceconquest.frontend;

import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.logistics.LaunchService;
import com.spaceconquest.engine.ship.ShipyardTechnology;
import com.spaceconquest.engine.technology.ApplicationProduction;
import javafx.scene.control.Button;
import javafx.scene.layout.VBox;
import java.util.*;
import java.util.function.*;

/** Surface transport construction follows the application's existing service or yard capabilities. */
final class TransportFacilityCard {
    private TransportFacilityCard() {}
    static List<FactoryBuildBrowser.Choice> choices(GameState state, String owner, String site, TechnicalApplication app) {
        var types = new ArrayList<String>(); var service = app.infrastructureService();
        if (service != null && service.mode() != LaunchService.Mode.SPACE_ELEVATOR) types.add(service.facilityType());
        if (app.shipyardTechnology() != null) app.shipyardTechnology().yards().forEach((type, yard) -> { if (yard.surface()) types.add(type); });
        var empire = state.empires().stream().filter(e -> e.id().equals(owner)).findFirst().orElse(null);
        boolean researched = ApplicationProduction.isAvailable(empire, app.id());
        String system = ConstructionMaterials.systemForBody(state, site);
        boolean controlled = empire != null && system != null && empire.controlledSystemIds().contains(system);
        var hub = state.commercialHubs().stream().filter(h -> h.entityId().equals(site)).findFirst().orElse(null);
        var rows = new ArrayList<FactoryBuildBrowser.Choice>();
        for (String type : types) {
            var command = command(owner, site, app, type); var bill = ConstructionMaterialCatalog.facility(state, owner, type, 1);
            boolean eligible = researched && controlled && command.validate(state);
            boolean stocked = eligible && hub != null && bill.entrySet().stream().allMatch(e -> hub.activeOrders().containsKey(e.getKey()) && hub.activeOrders().get(e.getKey()).supplyKg() + 1e-6 >= e.getValue());
            rows.add(new FactoryBuildBrowser.Choice(app, !researched ? "Research required" : !eligible ? "Construction site unavailable"
                    : stocked ? "Stock ready" : "Construction materials needed", researched, stocked, type));
        }
        return List.copyOf(rows);
    }
    static void render(VBox box, GameState state, String owner, String site, Supplier<GameState> current,
                       Consumer<GameCommand> submit, FactoryBuildBrowser.Choice choice) {
        var app = choice.application(); var command = command(owner, site, app, choice.facilityType());
        box.getChildren().addAll(FactoryBuildBrowser.label(app.name() + " | Transport | " + site), FactoryBuildBrowser.label(choice.status()),
                FactoryBuildBrowser.label("Reference crew: " + command.allocatedWorkers() + " " + command.workerProfessionId().replace('_', ' ')),
                FactoryBuildBrowser.label("Construction materials (required / at site / missing):"));
        var hub = state.commercialHubs().stream().filter(h -> h.entityId().equals(site)).findFirst().orElse(null);
        new TreeMap<>(ConstructionMaterialCatalog.facility(state, owner, choice.facilityType(), 1)).forEach((id, kg) -> {
            double stock = hub == null || !hub.activeOrders().containsKey(id) ? 0 : hub.activeOrders().get(id).supplyKg();
            box.getChildren().add(FactoryBuildBrowser.label(String.format(Locale.ROOT, "%s: %,.2f / %,.2f / %,.2f kg", id.replace('_', ' '), kg, stock, Math.max(0, kg - stock))));
        });
        var build = new Button("Queue construction"); build.setId("transport-facility-build"); build.setDisable(!choice.stocked());
        build.setOnAction(event -> { if (current.get() == state) { submit.accept(command); build.setDisable(true); } });
        box.getChildren().add(build);
    }
    private static BuildFacilityCommand command(String owner, String site, TechnicalApplication app, String type) {
        var service = app.infrastructureService(); var yard = app.shipyardTechnology() == null ? null : app.shipyardTechnology().yards().get(type);
        return new BuildFacilityCommand(site, type, owner, IndustrialFacility.PUBLIC_STATE,
                yard == null ? service.workers() : yard.workers(), yard == null ? service.professionId() : yard.professionId());
    }
}
