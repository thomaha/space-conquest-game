package com.spaceconquest.frontend.empire;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.control.command.SetCorporateMilitaryShipbuildingLicenseCommand;
import com.spaceconquest.engine.economy.CorporateValuation;
import com.spaceconquest.frontend.CorporateDisplayNames;
import com.spaceconquest.frontend.LocalizationCatalog;
import com.spaceconquest.frontend.MarketOrientationDisplayNames;
import javafx.geometry.Insets;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Button;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

import java.util.List;

public class CorporationsTab {
    private final EmpireView parent;

    public CorporationsTab(EmpireView parent) {
        this.parent = parent;
    }

    public VBox buildCorporationsTabContent() {
        VBox container = new VBox(10);
        VBox.setVgrow(container, Priority.ALWAYS);

        ScrollPane scrollPane = new ScrollPane();
        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background: transparent; -fx-background-color: transparent;");
        scrollPane.setPadding(new Insets(6));
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        VBox content = new VBox(14);
        scrollPane.setContent(content);

        List<Corporation> corporations = parent.getCorporationsForPlayerEmpire();

        Text title = new Text(LocalizationCatalog.text("ui.corporations.tab_title"));
        title.setFill(Color.AQUA);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 16));
        content.getChildren().add(title);

        if (corporations.isEmpty()) {
            Text empty = new Text(LocalizationCatalog.text("ui.corporations.empty"));
            empty.setFill(Color.LIGHTGRAY);
            content.getChildren().add(empty);
        } else {
            for (Corporation corp : corporations) {
                content.getChildren().add(createCorporationCard(corp));
            }
        }

        container.getChildren().add(scrollPane);
        return container;
    }

    private VBox createCorporationCard(Corporation corp) {
        VBox card = new VBox(8);
        card.setPadding(new Insets(12));
        card.setStyle("-fx-background-color: rgba(45, 55, 65, 0.7); -fx-background-radius: 8; -fx-border-color: #f1c40f; -fx-border-width: 1;");
        
        Text name = new Text(corp.name() + " (" + MarketOrientationDisplayNames.name(corp.marketOrientation()) + ")");
        name.setFill(Color.GOLD);
        name.setFont(Font.font("Verdana", FontWeight.BOLD, 14));
        
        CorporateValuation.Valuation value = parent.getLatestGameState() == null ? null
                : CorporateValuation.value(parent.getLatestGameState(), corp);
        String worth = value == null ? LocalizationCatalog.text("ui.corporations.unavailable")
                : String.format("%.0f", value.netWorthCredits());
        Text details = new Text(LocalizationCatalog.format("ui.corporations.card_details",
                CorporateDisplayNames.headquarters(parent.getLatestGameState(), corp.headquartersEntityId()),
                String.format("%.0f", corp.liquidCapitalReserves()), worth));
        details.setFill(Color.WHITE);
        
        card.getChildren().addAll(name, details);
        GameState state = parent.getLatestGameState();
        if (state != null && parent.getHumanController() != null) {
            boolean active = parent.getPlayerEmpireId().equals(
                    state.corporateMilitaryShipbuildingLicenses().get(corp.id()));
            Text licenseStatus = new Text(LocalizationCatalog.text(active
                    ? "ui.corporations.military_shipbuilding_license.active"
                    : "ui.corporations.military_shipbuilding_license.unavailable"));
            licenseStatus.setFill(Color.WHITE);
            card.getChildren().add(licenseStatus);
            Button license = new Button(LocalizationCatalog.text(active
                    ? "ui.corporations.military_shipbuilding_license.revoke"
                    : "ui.corporations.military_shipbuilding_license.grant"));
            license.setOnAction(event -> parent.getHumanController().stageCommand(
                    new SetCorporateMilitaryShipbuildingLicenseCommand(parent.getPlayerEmpireId(), corp.id(), !active)));
            card.getChildren().add(license);
        }
        return card;
    }
}
