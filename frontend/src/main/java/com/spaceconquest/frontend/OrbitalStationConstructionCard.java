package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.BuildOrbitalStationCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.control.Control;
import javafx.scene.layout.VBox;

/** Queued construction at a real selected planetary or lunar parking altitude. */
final class OrbitalStationConstructionCard {
    private record Body(String systemId, String bodyId, String name) {
        @Override public String toString() { return name; }
    }
    private record BlueprintChoice(String id, String name) {
        @Override public String toString() { return name; }
    }
    private record ArmorChoice(String id, String name) {
        @Override public String toString() { return name; }
    }
    private record StructuralChoice(String id, String name, double integrity) {
        @Override public String toString() {
            return LocalizationCatalog.format("ui.stations.structural_choice", name, integrity);
        }
    }
    private record ConstructorChoice(String shipId, String name) {
        @Override public String toString() { return name; }
    }
    private record DeliveryChoice(ConstructionDeploymentProject.ConstructorDeliveryOrder order, String name) {
        @Override public String toString() { return name; }
    }
    private OrbitalStationConstructionCard() {}
    static VBox create(GameState state, String owner, HumanController controller) {
        return create(state, owner, controller, null);
    }
    static VBox create(GameState state, String owner, HumanController controller, String systemFilter) {
        var box = new VBox(5);
        AccessibleUi.apply(box);
        if (state == null || owner == null) return box;
        String[] constructionOwner = {owner};
        var ownerChoice = new ComboBox<String>(); ownerChoice.setId("station-construction-owner");
        ownerChoice.getItems().add(owner);
        var parentEmpire = com.spaceconquest.engine.economy.EconomicOwnership.empireFor(state, owner);
        if (com.spaceconquest.engine.economy.EconomicOwnership.corporationsAllowed(parentEmpire)) {
            state.corporations().stream().filter(corporation -> owner.equals(corporation.empireId()))
                    .map(com.spaceconquest.engine.Corporation::id).sorted().forEach(ownerChoice.getItems()::add);
        }
        ownerChoice.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return FacilityOwnerDisplayNames.name(state, id); }
            @Override public String fromString(String value) { return ownerChoice.getItems().stream()
                    .filter(id -> FacilityOwnerDisplayNames.name(state, id).equals(value)).findFirst().orElse(null); }
        });
        ownerChoice.setValue(owner);
        var bodies = new ComboBox<Body>(); bodies.setId("station-parking-body");
        loadAccessibleBodies(state, constructionOwner[0], systemFilter).forEach(bodies.getItems()::add);
        var altitude = new Spinner<Double>(1, 1e9, 500, 500); altitude.setId("station-parking-altitude");
        altitude.setEditable(true);
        var blueprints = new ComboBox<BlueprintChoice>(); blueprints.setId("station-blueprint");
        com.spaceconquest.engine.ship.ShipyardTechnology.allStationBlueprints().forEach((id, blueprint) ->
                blueprints.getItems().add(new BlueprintChoice(id, LocalizationCatalog.textOr(
                        "station_blueprint." + id + ".name", blueprint.name()))));
        var frameSlots = new Spinner<Integer>(1, Integer.MAX_VALUE, 40, 1);
        frameSlots.setEditable(true);
        frameSlots.setId("station-frame-slot-count");
        var structure = new ComboBox<StructuralChoice>(); structure.setId("station-structural-material");
        var armor = new ComboBox<ArmorChoice>(); armor.setId("station-armor-material");
        com.spaceconquest.engine.ArmorRating.knownMaterialIds().forEach(materialId ->
                armor.getItems().add(new ArmorChoice(materialId, MaterialDisplayNames.name(materialId))));
        var thickness = new Spinner<Double>(0.5, 10, 5, 0.5); thickness.setId("station-armor-thickness");
        thickness.setEditable(true);
        var armorDetails = new Label(); armorDetails.setId("station-armor-details");
        armorDetails.setWrapText(true);
        var constructors = new ComboBox<ConstructorChoice>(); constructors.setId("station-constructor-ship");
        constructors.getItems().add(new ConstructorChoice("", LocalizationCatalog.text("ui.stations.constructor_auto")));
        var delivery = new ComboBox<DeliveryChoice>(); delivery.setId("station-constructor-order");
        delivery.getItems().addAll(
                new DeliveryChoice(ConstructionDeploymentProject.ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY,
                        LocalizationCatalog.text("ui.stations.constructor_required_only")),
                new DeliveryChoice(ConstructionDeploymentProject.ConstructorDeliveryOrder.UNLOAD_ALL_AND_RELEASE,
                        LocalizationCatalog.text("ui.stations.constructor_unload_release")),
                new DeliveryChoice(ConstructionDeploymentProject.ConstructorDeliveryOrder.UNLOAD_ALL_AND_CONSUME,
                        LocalizationCatalog.text("ui.stations.constructor_unload_consume")));
        delivery.setValue(delivery.getItems().getFirst());
        var name = new TextField(LocalizationCatalog.text("ui.stations.default_station_name"));
        var feedback = new Label(LocalizationCatalog.text("ui.stations.construction.instructions"));
        feedback.setWrapText(true);
        if (bodies.getItems().isEmpty()) {
            feedback.setText(LocalizationCatalog.text("ui.stations.no_accessible_bodies"));
        }
        var slotLimit = new Label();
        slotLimit.setWrapText(true);
        var constructionSupport = new Label(); constructionSupport.setId("station-construction-support");
        constructionSupport.setWrapText(true);
        var materialBill = new VBox(2); materialBill.setId("station-construction-material-bill");
        materialBill.getChildren().add(new Label(LocalizationCatalog.text("ui.stations.construction_material_heading")));
        var preview = new Label();
        preview.setWrapText(true);
        var build = new Button(LocalizationCatalog.text("ui.stations.construction.queue")); build.setId("queue-altitude-station");
        Runnable[] updateStructureChoices = new Runnable[1];
        Runnable refresh = () -> {
            var body = bodies.getValue();
            var blueprint = blueprints.getValue();
            var selectedArmor = armor.getValue();
            var selectedStructure = structure.getValue();
            updateArmorDetails(armorDetails, selectedArmor, blueprint, frameSlots.getValue(), thickness.getValue());
            constructionSupport.setText(constructionSupportText(state, constructionOwner[0], body));
            updateMaterialBill(materialBill, state, constructionOwner[0], body, name.getText(), frameSlots.getValue(),
                    altitude.getValue(), blueprint, selectedArmor, thickness.getValue(), selectedStructure,
                    constructors.getValue(), delivery.getValue());
            if (blueprint != null && selectedStructure != null) {
                var definition = com.spaceconquest.engine.ship.ShipyardTechnology.stationBlueprint(blueprint.id());
                preview.setText(LocalizationCatalog.format("ui.stations.construction.frame_preview",
                        selectedStructure.name(), definition.structuralMaterialKgPerSlot() * frameSlots.getValue(),
                        frameSlots.getValue(), com.spaceconquest.engine.ship.ShipyardTechnology.maximumStationFrameSlots(
                                state, constructionOwner[0], blueprint.id(), selectedStructure.id())));
            } else preview.setText(LocalizationCatalog.text("ui.stations.construction.no_qualifying_material"));
            build.setDisable(controller == null || body == null || blueprint == null || selectedArmor == null
                    || selectedStructure == null
                    || !command(constructionOwner[0], body, name.getText(), frameSlots.getValue(), altitude.getValue(), blueprint.id(),
                    selectedArmor.id(), thickness.getValue(), selectedStructure.id(), constructors.getValue(),
                    delivery.getValue()).validate(state));
        };
        Runnable updateSlotRange = () -> {
            BlueprintChoice selected = blueprints.getValue();
            if (selected == null) return;
            var definition = com.spaceconquest.engine.ship.ShipyardTechnology.stationBlueprint(selected.id());
            int technologyLevel = Math.max(1, assemblyLevel(state, constructionOwner[0], selected.id()));
            int technologyLimit = definition.maximumFrameSlots(technologyLevel);
            var armorRange = (javafx.scene.control.SpinnerValueFactory.DoubleSpinnerValueFactory) thickness.getValueFactory();
            double maxArmor = definition.maximumArmorThicknessCm(technologyLevel);
            armorRange.setMax(maxArmor);
            thickness.getValueFactory().setValue(Math.clamp(thickness.getValue(), 0.5, maxArmor));
            var range = (javafx.scene.control.SpinnerValueFactory.IntegerSpinnerValueFactory) frameSlots.getValueFactory();
            range.setMin(definition.occupiedSlots());
            range.setMax(Math.max(definition.occupiedSlots(), technologyLimit));
            frameSlots.getValueFactory().setValue(Math.clamp(frameSlots.getValue(), definition.occupiedSlots(),
                    Math.max(definition.occupiedSlots(), technologyLimit)));
            slotLimit.setText(technologyLimit < definition.occupiedSlots()
                    ? LocalizationCatalog.text("ui.stations.construction.research_frame_generation")
                    : LocalizationCatalog.format("ui.stations.construction.frame_limit", technologyLimit));
            if (updateStructureChoices[0] != null) updateStructureChoices[0].run();
            refresh.run();
        };
        updateStructureChoices[0] = () -> {
            BlueprintChoice selected = blueprints.getValue();
            if (selected == null) return;
            var definition = com.spaceconquest.engine.ship.ShipyardTechnology.stationBlueprint(selected.id());
            int level = assemblyLevel(state, constructionOwner[0], selected.id());
            updateStructureChoices(definition, level, frameSlots.getValue(), structure, refresh);
        };
        bodies.valueProperty().addListener((observable, old, selected) -> {
            updateConstructors(state, constructionOwner[0], selected, constructors);
            refresh.run();
        });
        altitude.valueProperty().addListener((observable, old, selected) -> refresh.run());
        blueprints.valueProperty().addListener((observable, old, selected) -> updateSlotRange.run());
        frameSlots.valueProperty().addListener((observable, old, selected) -> updateStructureChoices[0].run());
        structure.valueProperty().addListener((observable, old, selected) -> refresh.run());
        armor.valueProperty().addListener((observable, old, selected) -> refresh.run());
        thickness.valueProperty().addListener((observable, old, selected) -> refresh.run());
        name.textProperty().addListener((observable, old, selected) -> refresh.run());
        constructors.valueProperty().addListener((observable, old, selected) -> {
            boolean assigned = selected != null && !selected.shipId().isBlank();
            delivery.setDisable(!assigned);
            if (!assigned) delivery.setValue(delivery.getItems().getFirst());
            refresh.run();
        });
        delivery.valueProperty().addListener((observable, old, selected) -> refresh.run());
        build.setOnAction(event -> {
            controller.stageTrackedCommand(command(constructionOwner[0], bodies.getValue(), name.getText(), frameSlots.getValue(), altitude.getValue(),
                            blueprints.getValue().id(), armor.getValue().id(), thickness.getValue(), structure.getValue().id(),
                            constructors.getValue(), delivery.getValue()))
                    .whenComplete((outcome, failure) -> Platform.runLater(() -> feedback.setText(failure == null
                            ? LocalizationCatalog.format("ui.stations.construction.queued", outcome)
                            : LocalizationCatalog.text("ui.stations.construction.failed"))));
            build.setDisable(true);
        });
        ownerChoice.valueProperty().addListener((observable, old, selected) -> {
            if (selected == null) return;
            constructionOwner[0] = selected;
            bodies.getItems().setAll(loadAccessibleBodies(state, selected, systemFilter));
            bodies.setValue(bodies.getItems().stream().findFirst().orElse(null));
            updateConstructors(state, selected, bodies.getValue(), constructors);
            if (blueprints.getValue() != null) updateSlotRange.run(); else refresh.run();
        });
        box.getChildren().addAll(new Label(LocalizationCatalog.text("ui.stations.construction.heading")),
                new FlowPane(12, 6, field(LocalizationCatalog.text("ui.stations.field.construction_owner"), ownerChoice),
                        field(LocalizationCatalog.text("ui.stations.field.station_name"), name),
                        field(LocalizationCatalog.text("ui.stations.field.blueprint"), blueprints),
                        field(LocalizationCatalog.text("ui.stations.field.orbit"), bodies),
                        field(LocalizationCatalog.text("ui.stations.field.parking_altitude"), altitude)),
                new FlowPane(12, 6, field(LocalizationCatalog.text("ui.stations.field.total_slots"), frameSlots),
                        field(LocalizationCatalog.text("ui.stations.field.frame_material"), structure),
                        field(LocalizationCatalog.text("ui.stations.field.armor_material"), armor),
                        field(LocalizationCatalog.text("ui.stations.field.armor_thickness"), thickness)),
                armorDetails,
                new FlowPane(12, 6, field(LocalizationCatalog.text("ui.stations.constructor_ship"), constructors),
                        field(LocalizationCatalog.text("ui.stations.constructor_order"), delivery)),
                slotLimit, constructionSupport, materialBill, preview, build, feedback);
        if (!bodies.getItems().isEmpty()) {
            bodies.setValue(bodies.getItems().getFirst());
            updateConstructors(state, constructionOwner[0], bodies.getValue(), constructors);
        }
        blueprints.getItems().stream().filter(choice -> "standard_orbital_station".equals(choice.id()))
                .findFirst().ifPresent(blueprints::setValue);
        if (blueprints.getValue() == null && !blueprints.getItems().isEmpty())
            blueprints.setValue(blueprints.getItems().getFirst());
        var defaultArmorId = com.spaceconquest.engine.ArmorRating.defaultMaterialId();
        armor.getItems().stream().filter(choice -> defaultArmorId.equals(choice.id()))
                .findFirst().ifPresent(armor::setValue);
        if (armor.getValue() == null && !armor.getItems().isEmpty()) armor.setValue(armor.getItems().getFirst());
        refresh.run();
        return box;
    }

    private static java.util.List<Body> loadAccessibleBodies(GameState state, String owner, String systemFilter) {
        return state.solarSystems().stream()
                .filter(system -> systemFilter == null || systemFilter.equals(system.id()))
                .filter(system -> com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy
                        .canConstruct(state, owner, system.id()))
                .flatMap(system -> java.util.stream.Stream.concat(
                        system.planets().stream().map(body -> new Body(system.id(), body.id(),
                                LocalizationCatalog.format("ui.stations.location_choice",
                                        FleetDisplayNames.body(state, body.id()), FleetDisplayNames.system(state, system.id())))),
                        system.planets().stream().flatMap(parent -> parent.moons().stream().map(moon ->
                                new Body(system.id(), moon.id(), LocalizationCatalog.format("ui.stations.location_choice",
                                        FleetDisplayNames.body(state, moon.id()), FleetDisplayNames.body(state, parent.id())))))))
                .toList();
    }

    private static void updateArmorDetails(Label details, ArmorChoice armor, BlueprintChoice blueprint,
                                           int slots, double thicknessCm) {
        if (armor == null || blueprint == null) {
            details.setText(LocalizationCatalog.text("ui.stations.armor.select_to_preview"));
            return;
        }
        var blueprintData = com.spaceconquest.engine.ship.ShipyardTechnology.stationBlueprint(blueprint.id());
        double strength = com.spaceconquest.engine.ArmorRating.calculate(armor.id(), 1.0);
        double protectionRating = com.spaceconquest.engine.ArmorRating.calculate(armor.id(), thicknessCm);
        double armorMassKg = blueprintData.armorMassKg(slots, thicknessCm, armor.id());
        double addedWorkDays = armorMassKg * blueprintData.armorWorkDaysPerKg();
        String materialBill = LocalizationCatalog.format("ui.stations.armor.material_requirement",
                MaterialDisplayNames.name(armor.id()), String.format(java.util.Locale.getDefault(), "%,.0f", armorMassKg));
        details.setText(LocalizationCatalog.format("ui.stations.armor.details", strength, thicknessCm,
                protectionRating, String.format(java.util.Locale.getDefault(), "%,.0f", armorMassKg), materialBill,
                addedWorkDays, blueprintData.constructionWorkDays() + addedWorkDays));
    }

    private static int assemblyLevel(GameState state, String owner, String blueprintId) {
        String application = com.spaceconquest.engine.ship.ShipyardTechnology.stationBlueprintApplication(blueprintId);
        return application == null ? 0 : state.developmentKnowledge().level(state, owner, application);
    }

    private static String constructionSupportText(GameState state, String owner, Body body) {
        if (body == null) return LocalizationCatalog.text("ui.stations.constructor_site_unselected");
        var yard = com.spaceconquest.engine.ship.ShipyardTechnology.yard(
                com.spaceconquest.engine.ship.ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
        String mass = String.format(java.util.Locale.getDefault(), "%,.0f", yard == null ? 0 : yard.dryMassKg());
        if (com.spaceconquest.engine.ship.ShipyardTechnology.reusableConstructionModulePresentAtSite(
                state, owner, body.systemId(), body.bodyId()))
            return LocalizationCatalog.text("ui.stations.constructor_reusable_present");
        if (com.spaceconquest.engine.ship.ShipyardTechnology.oneShotConstructionPackagePresentAtSite(
                state, owner, body.systemId(), body.bodyId()))
            return LocalizationCatalog.format("ui.stations.constructor_one_shot_present", mass);
        return LocalizationCatalog.format("ui.stations.constructor_one_shot_required", mass);
    }

    private static void updateMaterialBill(VBox bill, GameState state, String owner, Body body, String name,
            int slots, double altitude, BlueprintChoice blueprint, ArmorChoice armor, double thickness,
            StructuralChoice structure, ConstructorChoice constructor, DeliveryChoice delivery) {
        var rows = new java.util.ArrayList<javafx.scene.Node>();
        rows.add(new Label(LocalizationCatalog.text("ui.stations.construction_material_heading")));
        if (body == null || blueprint == null || armor == null || structure == null) {
            rows.add(new Label(LocalizationCatalog.text("ui.stations.construction_material_unavailable")));
            bill.getChildren().setAll(rows);
            return;
        }
        var quote = command(owner, body, name, slots, altitude, blueprint.id(), armor.id(), thickness,
                structure.id(), constructor, delivery).materialQuote(state);
        if (quote.isEmpty()) rows.add(new Label(LocalizationCatalog.text("ui.stations.construction_material_unavailable")));
        quote.entrySet().stream().sorted(java.util.Map.Entry.comparingByKey()).forEach(entry -> {
            var line = new Label(LocalizationCatalog.format("ui.stations.construction_material_row",
                    MaterialDisplayNames.name(entry.getKey()), String.format(java.util.Locale.getDefault(),
                    "%,.0f", entry.getValue())));
            line.setId("station-construction-material-" + entry.getKey()
                    .replaceAll("[^a-zA-Z0-9_-]", "_"));
            rows.add(line);
        });
        bill.getChildren().setAll(rows);
    }

    static VBox field(String title, Control control) {
        var label = new Label(title);
        label.setLabelFor(control);
        return new VBox(2, label, control);
    }
    private static BuildOrbitalStationCommand command(String owner, Body body, String name, int totalSlots, double altitude,
                                                      String blueprintId, String armorMaterialId, double armorThicknessCm,
                                                      String structuralMaterialId, ConstructorChoice constructor,
                                                      DeliveryChoice delivery) {
        return new BuildOrbitalStationCommand(name, body.systemId(), body.bodyId(), owner,
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, totalSlots, armorMaterialId, armorThicknessCm,
                altitude, blueprintId, structuralMaterialId,
                constructor == null ? "" : constructor.shipId(),
                delivery == null ? ConstructionDeploymentProject.ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY
                        : delivery.order());
    }

    private static void updateConstructors(GameState state, String owner, Body body,
            ComboBox<ConstructorChoice> choices) {
        String selectedId = choices.getValue() == null ? "" : choices.getValue().shipId();
        choices.getItems().setAll(new ConstructorChoice("", LocalizationCatalog.text("ui.stations.constructor_auto")));
        if (body != null) state.fleets().stream().filter(fleet -> owner.equals(fleet.ownerEntityId())
                && com.spaceconquest.engine.ship.FleetPositioning.atSpaceConstructionSite(state, fleet,
                body.systemId(), body.bodyId())).forEach(fleet -> fleet.ships().stream()
                .filter(ship -> com.spaceconquest.engine.ship.ShipCapabilities.cargo(state.shipDesigns().stream()
                        .filter(design -> design.id().equals(ship.designId())).findFirst().orElse(null)))
                .forEach(ship -> {
                    var design = state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId()))
                            .findFirst().orElse(null);
                    if (design != null) choices.getItems().add(new ConstructorChoice(ship.id(),
                            constructorDisplayName(state, fleet.name(), ship.id())));
                }));
        if (body != null) state.independentShips().stream()
                .filter(ship -> owner.equals(ship.ownerEntityId())
                        && com.spaceconquest.engine.ship.FleetPositioning.atSpaceConstructionSite(state,
                        ship.asFleetProxy(), body.systemId(), body.bodyId()))
                .filter(ship -> com.spaceconquest.engine.ship.ShipCapabilities.cargo(state.shipDesigns().stream()
                        .filter(design -> design.id().equals(ship.ship().designId())).findFirst().orElse(null)))
                .forEach(ship -> choices.getItems().add(new ConstructorChoice(ship.id(),
                        FleetDisplayNames.ship(state, ship.id()))));
        choices.getItems().stream().filter(choice -> selectedId.equals(choice.shipId())).findFirst()
                .ifPresentOrElse(choices::setValue, () -> choices.setValue(choices.getItems().getFirst()));
    }

    static String constructorDisplayName(GameState state, String fleetName, String shipId) {
        return LocalizationCatalog.format("ui.stations.constructor_ship", fleetName,
                FleetDisplayNames.ship(state, shipId));
    }

    private static void updateStructureChoices(
            com.spaceconquest.engine.macrostructure.OrbitalStationBlueprint blueprint, int technologyLevel,
            int slots, ComboBox<StructuralChoice> choices, Runnable refresh) {
        var eligible = com.spaceconquest.engine.ship.StationStructuralMaterial
                .eligibleFor(blueprint, technologyLevel, slots);
        String prior = choices.getValue() == null ? blueprint.defaultStructuralMaterialId() : choices.getValue().id();
        choices.getItems().setAll(eligible.stream().map(material ->
                new StructuralChoice(material.id(), MaterialDisplayNames.name(material.id()),
                        material.structuralIntegrity())).toList());
        choices.getItems().stream().filter(choice -> prior.equals(choice.id())).findFirst()
                .or(() -> choices.getItems().stream().findFirst()).ifPresent(choices::setValue);
        refresh.run();
    }
}
