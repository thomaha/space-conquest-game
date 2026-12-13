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
        if (service != null) types.add(service.facilityType());
        if (app.shipyardTechnology() != null) app.shipyardTechnology().yards().forEach((type, yard) -> { if (yard.surface()) types.add(type); });
        var empire = state.empires().stream().filter(e -> e.id().equals(owner)).findFirst().orElse(null);
        boolean researched = ApplicationProduction.isAvailable(empire, app.id());
        String system = ConstructionMaterials.systemForBody(state, site);
        boolean constructionAccess = empire != null && system != null
                && com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy
                .canConstruct(state, owner, system);
        var hub = state.commercialHubs().stream().filter(h -> h.entityId().equals(site)).findFirst().orElse(null);
        var rows = new ArrayList<FactoryBuildBrowser.Choice>();
        for (String type : types) {
            var command = command(owner, site, app, type); var bill = materials(state, owner, type);
            boolean eligible = researched && constructionAccess && command.validate(state);
            boolean stocked = eligible && hub != null && bill.entrySet().stream().allMatch(e -> hub.activeOrders().containsKey(e.getKey()) && hub.activeOrders().get(e.getKey()).supplyKg() + 1e-6 >= e.getValue());
            rows.add(new FactoryBuildBrowser.Choice(app, LocalizationCatalog.text(!researched ? "ui.industry.build.choice.research_required"
                    : !eligible ? "ui.industry.build.choice.construction_site_unavailable"
                    : stocked ? "ui.industry.build.choice.stock_ready" : "ui.industry.build.choice.materials_needed"), researched, stocked, type));
        }
        return List.copyOf(rows);
    }
    static void render(VBox box, GameState state, String owner, String site, Supplier<GameState> current,
                       Consumer<GameCommand> submit, FactoryBuildBrowser.Choice choice) {
        var app = choice.application(); var command = command(owner, site, app, choice.facilityType());
        var service = app.infrastructureService();
        var yard = app.shipyardTechnology() == null ? null : app.shipyardTechnology().yards().get(choice.facilityType());
        int workers = service == null ? yard.workers() : service.workers();
        String profession = service == null ? yard.professionId() : service.professionId();
        box.getChildren().addAll(FactoryBuildBrowser.label(LocalizationCatalog.format("ui.industry.transport.title",
                        TechnologyDisplayNames.application(app.id(), app.name()), CorporateDisplayNames.headquarters(state, site))),
                FactoryBuildBrowser.label(choice.status()),
                FactoryBuildBrowser.label(LocalizationCatalog.format("ui.industry.factory_spec.reference_crew",
                        workers, PeopleDisplayNames.profession(profession))),
                FactoryBuildBrowser.label(LocalizationCatalog.text("ui.industry.factory_spec.construction_requirements")));
        var hub = state.commercialHubs().stream().filter(h -> h.entityId().equals(site)).findFirst().orElse(null);
        new TreeMap<>(materials(state, owner, choice.facilityType())).forEach((id, kg) -> {
            double stock = hub == null || !hub.activeOrders().containsKey(id) ? 0 : hub.activeOrders().get(id).supplyKg();
            box.getChildren().add(FactoryBuildBrowser.label(LocalizationCatalog.format("ui.industry.factory_spec.stock_line",
                    MaterialDisplayNames.name(id), kg, stock, Math.max(0, kg - stock))));
        });
        var build = new Button(LocalizationCatalog.text("ui.industry.factory_card.queue_construction"));
        build.setId("transport-facility-build"); build.setDisable(!choice.stocked());
        build.setOnAction(event -> {
            GameState latest = current.get();
            if (latest == state && choice.stocked() && command.validate(latest)) {
                submit.accept(command);
                build.setDisable(true);
            }
        });
        box.getChildren().add(build);
    }
    private static GameCommand command(String owner, String site, TechnicalApplication app, String type) {
        var service = app.infrastructureService(); var yard = app.shipyardTechnology() == null ? null : app.shipyardTechnology().yards().get(type);
        if (service != null && service.mode() == LaunchService.Mode.SPACE_ELEVATOR)
            return new BuildSpaceElevatorCommand(site, owner, service.capacityKgPerTier());
        return new BuildFacilityCommand(site, type, owner, IndustrialFacility.PUBLIC_STATE,
                yard == null ? service.workers() : yard.workers(), yard == null ? service.professionId() : yard.professionId());
    }
    private static Map<String, Double> materials(GameState state, String owner, String type) {
        var service = com.spaceconquest.engine.logistics.InfrastructureService.find(type);
        return service != null && service.capability().mode() == LaunchService.Mode.SPACE_ELEVATOR
                ? ConstructionMaterialCatalog.spaceElevator()
                : ConstructionMaterialCatalog.facility(state, owner, type, 1);
    }
}
