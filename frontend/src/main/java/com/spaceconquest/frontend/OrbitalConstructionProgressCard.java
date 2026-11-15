package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.ship.ShipyardTechnology;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

import java.util.Locale;

/** Shows active orbital construction projects from the current game snapshot. */
final class OrbitalConstructionProgressCard {
    private OrbitalConstructionProgressCard() {}

    static VBox create(GameState state, String systemFilter) {
        var section = new VBox(5);
        section.setId("orbital-construction-progress");
        AccessibleUi.apply(section);
        section.getChildren().add(new Label(LocalizationCatalog.text("ui.construction.active.heading")));
        if (state == null) {
            section.getChildren().add(new Label(LocalizationCatalog.text("ui.construction.active.empty")));
            return section;
        }
        var projects = state.constructionProjects().stream().filter(project -> !project.isCompleted())
                .filter(project -> supportedProject(project.targetStructureType()))
                .filter(project -> systemFilter == null || systemFilter.equals(project.targetSystemId())).toList();
        if (projects.isEmpty()) {
            section.getChildren().add(new Label(LocalizationCatalog.text("ui.construction.active.empty")));
            return section;
        }
        projects.forEach(project -> section.getChildren().add(projectCard(state, project)));
        return section;
    }

    private static VBox projectCard(GameState state, ConstructionDeploymentProject project) {
        var card = new VBox(3);
        card.setId("orbital-construction-" + project.projectId());
        double progress = project.requiredProgressTurns() <= 0 ? 100
                : 100 * Math.clamp(project.accumulatedProgressTurns() / project.requiredProgressTurns(), 0, 1);
        String name = project.structureName() == null || project.structureName().isBlank()
                ? LocalizationCatalog.text("ui.construction.active.unnamed") : project.structureName();
        String siteId = project.targetStationId() == null
                ? project.targetCelestialId() : project.targetStationId();
        var title = new Label(LocalizationCatalog.format("ui.construction.active.project",
                name, FleetDisplayNames.body(state, siteId)));
        title.setId("orbital-construction-project-title");
        card.getChildren().add(title);
        var progressLine = new Label(LocalizationCatalog.format("ui.construction.active.progress",
                number(progress, 0), number(remainingKg(project), 0)));
        progressLine.setId("orbital-construction-project-progress");
        card.getChildren().add(progressLine);
        addMaterialShortfalls(card, project);
        String yardStatus = yardStatus(state, project);
        if (!yardStatus.isBlank()) {
            var yardLine = new Label(yardStatus);
            yardLine.setId("orbital-construction-project-yard-status");
            card.getChildren().add(yardLine);
        }
        String carrierStatus = carrierStatus(state, project);
        if (!carrierStatus.isBlank()) {
            var carrierLine = new Label(carrierStatus);
            carrierLine.setId("orbital-construction-project-carrier-status");
            card.getChildren().add(carrierLine);
        }
        return card;
    }

    private static void addMaterialShortfalls(VBox card, ConstructionDeploymentProject project) {
        project.requiredMaterialsKg().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey())
                .map(entry -> new MaterialShortfall(entry.getKey(), Math.max(0, entry.getValue()
                        - project.consumedMaterialsKg().getOrDefault(entry.getKey(), 0.0))))
                .filter(item -> item.remainingKg() > 1e-6)
                .forEach(item -> {
                    var line = new Label(LocalizationCatalog.format("ui.construction.active.material_remaining",
                            MaterialDisplayNames.name(item.materialId()), number(item.remainingKg(), 0)));
                    line.setId("orbital-construction-material-" + safeId(item.materialId()));
                    card.getChildren().add(line);
                });
    }

    private record MaterialShortfall(String materialId, double remainingKg) {}

    private static String safeId(String value) {
        return value == null ? "unknown" : value.replaceAll("[^a-zA-Z0-9_-]", "_");
    }

    private static String carrierStatus(GameState state, ConstructionDeploymentProject project) {
        if (project.constructionShipId() == null || project.constructionShipId().isBlank()
                || project.constructorDeliveryOrder()
                == ConstructionDeploymentProject.ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY) return "";
        String siteId = project.targetStationId() == null
                ? project.targetCelestialId() : project.targetStationId();
        boolean inFleet = state.fleets().stream().anyMatch(fleet ->
                com.spaceconquest.engine.ship.FleetPositioning.atSpaceConstructionSite(state, fleet,
                        project.targetSystemId(), siteId) && fleet.ships().stream()
                        .anyMatch(ship -> project.constructionShipId().equals(ship.id())));
        boolean independent = state.independentShips().stream().anyMatch(ship ->
                project.constructionShipId().equals(ship.id())
                        && com.spaceconquest.engine.ship.FleetPositioning.atSpaceConstructionSite(state,
                        ship.asFleetProxy(), project.targetSystemId(), siteId));
        return LocalizationCatalog.text(inFleet || independent
                ? "ui.construction.active.carrier_ready" : "ui.construction.active.carrier_missing");
    }

    private static String yardStatus(GameState state, ConstructionDeploymentProject project) {
        if (project.orbitalYardMethod() == ConstructionDeploymentProject.OrbitalYardMethod.REUSABLE) {
            String siteId = project.targetStationId() == null
                    ? project.targetCelestialId() : project.targetStationId();
            boolean present = ShipyardTechnology.reusableConstructionModulePresentAtSite(state,
                    project.ownerEntityId(), project.targetSystemId(), siteId);
            return LocalizationCatalog.text(present ? "ui.construction.active.reusable_ready"
                    : "ui.construction.active.reusable_missing");
        }
        if (project.orbitalYardMethod() != ConstructionDeploymentProject.OrbitalYardMethod.ONE_SHOT)
            return "";
        var yard = ShipyardTechnology.yard(ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
        if (yard == null) return LocalizationCatalog.text("ui.construction.active.one_shot_definition_missing");
        double remaining = yard.materialsKg().entrySet().stream().mapToDouble(entry -> Math.max(0,
                entry.getValue() - project.consumedMaterialsKg().getOrDefault(entry.getKey(), 0.0))).sum();
        return remaining <= 1e-6
                ? LocalizationCatalog.text("ui.construction.active.one_shot_ready")
                : LocalizationCatalog.format("ui.construction.active.one_shot_missing", number(remaining, 0));
    }

    private static boolean supportedProject(String type) {
        return ConstructionDeploymentProject.TYPE_ORBITAL_STATION.equalsIgnoreCase(type)
                || ConstructionDeploymentProject.TYPE_STATION_FRAME_EXPANSION.equalsIgnoreCase(type)
                || ConstructionDeploymentProject.TYPE_STATION_MODULE.equalsIgnoreCase(type)
                || ConstructionDeploymentProject.TYPE_OUTPOST.equalsIgnoreCase(type);
    }

    private static double remainingKg(ConstructionDeploymentProject project) {
        return project.requiredMaterialsKg().entrySet().stream().mapToDouble(entry -> Math.max(0,
                entry.getValue() - project.consumedMaterialsKg().getOrDefault(entry.getKey(), 0.0))).sum();
    }

    private static String number(double value, int decimals) {
        return String.format(Locale.getDefault(), decimals == 0 ? "%,.0f" : "%,." + decimals + "f", value);
    }
}
