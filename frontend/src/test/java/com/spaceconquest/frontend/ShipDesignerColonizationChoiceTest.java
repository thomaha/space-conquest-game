package com.spaceconquest.frontend;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.ShipComponentCatalog;
import com.spaceconquest.engine.ship.ShipDesignDesignation;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.layout.HBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.concurrent.FutureTask;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShipDesignerColonizationChoiceTest {
    @BeforeAll
    static void initializeJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // The JavaFX toolkit may already be running in the test process.
        }
    }

    @Test
    void colonizationModuleIsHiddenUntilItsApplicationIsResearched() throws Exception {
        onFxThread(() -> {
            var unavailable = designer(List.of("rocketry", "rocket_structural_materials"));
            assertFalse(colonizationRow(unavailable).isVisible());
            assertFalse(colonizationRow(unavailable).isManaged());

            var researched = designer(List.of("rocketry", "rocket_structural_materials",
                    "planetary_colonization", "planetary_colonization_module_production"));
            assertTrue(colonizationRow(researched).isVisible());
            assertTrue(colonizationRow(researched).isManaged());
        });
    }

    @Test
    void designerExposesCivilianOrMilitaryDesignationBeforeBuildQueueing() throws Exception {
        onFxThread(() -> {
            var view = designer(List.of("rocketry"));
            var choice = designationChoice(view);
            assertEquals(List.of(ShipDesignDesignation.CIVILIAN, ShipDesignDesignation.MILITARY),
                    choice.getItems());
            assertEquals(ShipDesignDesignation.CIVILIAN, choice.getValue());
        });
    }

    @Test
    void civilianWeaponLimitDiagnosticIsLocalized() {
        assertEquals("A civilian design can install at most 2 weapon modules.",
                ShipDesignValidationText.translate("Civilian designs may install at most 2 weapon modules"));
    }

    @Test
    void moduleAppearsInTheInstalledListAfterAddingAndDisappearsAfterRemoval() throws Exception {
        onFxThread(() -> {
            String module = ShipComponentCatalog.BATTERY_ID;
            var editor = ShipModuleSelectionEditor.create(List.of(module), Map.of(), id -> 3, () -> {});
            assertTrue(editor.installedCounts().isEmpty());
            var addRow = (HBox) editor.node().getChildren().getLast();
            @SuppressWarnings("unchecked")
            var choices = (ComboBox<String>) addRow.getChildren().getFirst();
            choices.setValue(module);
            ((Button) addRow.getChildren().getLast()).fire();
            assertEquals(1, editor.installedCounts().get(module).getValue());
            var installedRow = (HBox) editor.node().getChildren().getFirst();
            ((Button) installedRow.getChildren().getLast()).fire();
            assertTrue(editor.installedCounts().isEmpty());
            assertTrue(choices.getItems().contains(module));
        });
    }

    private ShipDesignerView designer(List<String> research) {
        var empire = new Empire("owner", "Owner", "human", "Individualist", 0, 0,
                List.of(), List.of(), Map.of(), research, List.of());
        var view = new ShipDesignerView(null);
        view.setPlayerEmpireId("owner");
        view.initializeAfterConstruction();
        view.updateData(GameState.builder().empires(List.of(empire)).build());
        view.show();
        return view;
    }

    private HBox colonizationRow(ShipDesignerView view) {
        try {
            Field field = ShipDesignerView.class.getDeclaredField("colonizationModuleRow");
            field.setAccessible(true);
            return (HBox) field.get(view);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    @SuppressWarnings("unchecked")
    private ComboBox<ShipDesignDesignation> designationChoice(ShipDesignerView view) {
        try {
            Field field = ShipDesignerView.class.getDeclaredField("designationChoice");
            field.setAccessible(true);
            return (ComboBox<ShipDesignDesignation>) field.get(view);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private void onFxThread(Runnable assertions) throws Exception {
        var task = new FutureTask<Void>(() -> {
            assertions.run();
            return null;
        });
        Platform.runLater(task);
        task.get();
    }
}
