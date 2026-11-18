package com.spaceconquest.frontend;

import com.spaceconquest.engine.ship.ShipComponentCatalog;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipModule;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import java.util.ArrayList;

/** Shows installed equipment and provides an explicit action for adding another module. */
final class ShipModuleSelectionEditor {
    record Editor(VBox node, Map<String, Spinner<Integer>> installedCounts) {}

    private ShipModuleSelectionEditor() {}

    static Editor create(List<String> availableIds, Map<String, Integer> initialCounts,
                         ToIntFunction<String> capacityForModule, Runnable changed) {
        VBox content = new VBox(6);
        Map<String, Spinner<Integer>> counts = new LinkedHashMap<>();
        ComboBox<String> addChoice = new ComboBox<>();
        addChoice.getItems().setAll(availableIds.stream().filter(id -> ShipComponentCatalog.module(id) != null)
                .filter(id -> !initialCounts.containsKey(id)).toList());
        addChoice.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) {
                ShipModule module = ShipComponentCatalog.module(id);
                return module == null ? "" : ShipModuleDisplayNames.name(module);
            }
            @Override public String fromString(String value) {
                return addChoice.getItems().stream().filter(id -> toString(id).equals(value)).findFirst().orElse(null);
            }
        });
        Button add = new Button(LocalizationCatalog.text("ui.ship_designer.add_module"));
        add.setDisable(addChoice.getItems().isEmpty());
        HBox addRow = new HBox(8, addChoice, add);
        content.getChildren().add(addRow);

        initialCounts.forEach((id, count) -> addInstalledRow(content, counts, id, count,
                capacityForModule.applyAsInt(id), addChoice, add, changed));
        add.setOnAction(event -> {
            String selected = addChoice.getValue();
            if (selected == null) return;
            addInstalledRow(content, counts, selected, 1, capacityForModule.applyAsInt(selected),
                    addChoice, add, changed);
            addChoice.getItems().remove(selected);
            addChoice.setValue(null);
            add.setDisable(addChoice.getItems().isEmpty());
            changed.run();
        });
        return new Editor(content, counts);
    }

    static Editor combat(GameState snapshot, String empireId, ShipDesign editing,
                         List<String> technologies, Runnable changed) {
        var available = new ArrayList<>(com.spaceconquest.engine.ship.CombatModuleCatalog.IDS);
        available.add(com.spaceconquest.engine.ship.ShipRepairModuleCatalog.WORKSHOP);
        available.addAll(com.spaceconquest.engine.ship.ShipMiningModuleCatalog.ids());
        Map<String, Integer> installed = installedCounts(available, editing);
        List<String> researched = available.stream().filter(id -> installed.containsKey(id)
                || moduleResearched(id, technologies)).toList();
        return create("ui.ship_designer.combat_modules", researched, installed,
                id -> moduleCapacity(snapshot, empireId, id), changed);
    }

    static Editor equipment(GameState snapshot, String empireId, ShipDesign editing,
                            String cargoId, String tankId, Runnable changed) {
        var available = new ArrayList<String>();
        available.add(cargoId);
        available.add(tankId);
        available.add(ShipComponentCatalog.BATTERY_ID);
        if (editing != null) editing.equippedModuleIds().stream()
                .filter(id -> com.spaceconquest.engine.ship.ShipApplicationProduction.tankCapability(id) != null
                        || "pressurized_cargo_holds".equals(
                        com.spaceconquest.engine.ship.ShipApplicationProduction.applicationId(id)))
                .forEach(available::add);
        Empire owner = snapshot == null ? null : snapshot.empires().stream()
                .filter(empire -> empireId.equals(empire.id())).findFirst().orElse(null);
        if (owner != null) com.spaceconquest.engine.ship.ShipApplicationProduction.technologyModuleIds().stream()
                .filter(id -> !com.spaceconquest.engine.ship.SensorModuleCatalog.IDS.contains(id)
                        && !com.spaceconquest.engine.ship.ShipApplicationProduction.controlModuleIds().contains(id)
                        && ShipComponentCatalog.module(id) != null
                        && ShipComponentCatalog.module(id).operationalStats().getOrDefault("colonizationCapacity", 0.0) <= 0)
                .filter(id -> com.spaceconquest.engine.technology.ApplicationProduction.isAvailable(owner,
                        com.spaceconquest.engine.ship.ShipApplicationProduction.applicationId(id)))
                .forEach(available::add);
        Map<String, Integer> installed = installedCounts(available, editing);
        if (editing == null) {
            installed.put(cargoId, 1);
            installed.put(tankId, 1);
            installed.put(ShipComponentCatalog.BATTERY_ID, 1);
        }
        int capacity = com.spaceconquest.engine.ship.HullTechnology.maximumCapacity(snapshot, empireId);
        return create("ui.ship_designer.equipment_modules", available.stream().distinct().toList(), installed,
                id -> moduleCapacity(capacity, id), changed);
    }

    private static Editor create(String titleKey, List<String> availableIds, Map<String, Integer> initialCounts,
                                 ToIntFunction<String> capacityForModule, Runnable changed) {
        Editor editor = create(availableIds, initialCounts, capacityForModule, changed);
        editor.node().getChildren().addFirst(new Label(LocalizationCatalog.text(titleKey)));
        return editor;
    }

    private static Map<String, Integer> installedCounts(List<String> available, ShipDesign editing) {
        Map<String, Integer> installed = new LinkedHashMap<>();
        if (editing != null) editing.equippedModuleIds().stream().filter(available::contains)
                .forEach(id -> installed.merge(id, 1, Integer::sum));
        return installed;
    }

    private static boolean moduleResearched(String id, List<String> technologies) {
        String application = com.spaceconquest.engine.ship.ShipApplicationProduction.applicationId(id);
        return (application == null || technologies.contains(application))
                && com.spaceconquest.engine.ship.CombatModuleCatalog.researched(List.of(id), technologies)
                && com.spaceconquest.engine.ship.ShipRepairModuleCatalog.researched(List.of(id), technologies)
                && com.spaceconquest.engine.ship.ShipMiningModuleCatalog.researched(List.of(id), technologies);
    }

    private static int moduleCapacity(GameState snapshot, String empireId, String id) {
        return moduleCapacity(com.spaceconquest.engine.ship.HullTechnology.maximumCapacity(snapshot, empireId), id);
    }

    private static int moduleCapacity(int capacity, String id) {
        ShipModule module = ShipComponentCatalog.module(id);
        return module == null ? 1 : capacity / module.slotCost();
    }

    private static void addInstalledRow(VBox content, Map<String, Spinner<Integer>> counts, String id,
                                        int installed, int maximum, ComboBox<String> addChoice, Button add,
                                        Runnable changed) {
        ShipModule module = ShipComponentCatalog.module(id);
        if (module == null || installed < 1 || counts.containsKey(id)) return;
        Spinner<Integer> count = new Spinner<>(1, Math.max(installed, maximum), installed);
        count.setEditable(true);
        count.setPrefWidth(86);
        Button remove = new Button(LocalizationCatalog.text("ui.ship_designer.remove_module"));
        HBox row = new HBox(8, new Label(ShipModuleDisplayNames.name(module)), count, remove);
        counts.put(id, count);
        content.getChildren().add(content.getChildren().size() - 1, row);
        count.valueProperty().addListener((observable, oldValue, newValue) -> changed.run());
        remove.setOnAction(event -> {
            counts.remove(id);
            content.getChildren().remove(row);
            if (!addChoice.getItems().contains(id)) addChoice.getItems().add(id);
            add.setDisable(false);
            changed.run();
        });
    }
}
