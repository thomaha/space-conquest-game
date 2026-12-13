package com.spaceconquest.frontend.empire;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.frontend.LocalizationCatalog;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Button;
import javafx.scene.control.Slider;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

public class EconomyCards {
    private static String text(String fieldId) { return LocalizationCatalog.text(fieldId); }
    private static String format(String fieldId, Object... values) { return LocalizationCatalog.format(fieldId, values); }
    private static String currencyAmount(String value) {
        return LocalizationCatalog.format("ui.economy.currency_amount", value);
    }

    public static VBox createEconomyOverviewCard(EmpireEconomyReport report, Empire empire) {
        VBox box = new VBox(10);
        box.setPadding(new Insets(14));
        box.setStyle("-fx-background-color: rgba(30, 50, 90, 0.7); -fx-background-radius: 8; " +
                "-fx-border-color: #f39c12; -fx-border-width: 1.5; -fx-border-radius: 8;");

        HBox topRow = new HBox(12);
        topRow.setAlignment(Pos.CENTER_LEFT);

        Text empireName = new Text(LocalizationCatalog.format("ui.economy.overview.title", empire.name()));
        empireName.setFill(Color.GOLD);
        empireName.setFont(Font.font("Verdana", FontWeight.BOLD, 18));

        Label structureBadge = new Label(com.spaceconquest.frontend.SocietyDisplayNames.name(empire.societyStructure()));
        structureBadge.setStyle("-fx-background-color: #2c3e50; -fx-text-fill: #00cec9; " +
                "-fx-font-weight: bold; -fx-padding: 3 8 3 8; -fx-background-radius: 4; -fx-font-size: 11;");

        Label raceBadge = new Label(LocalizationCatalog.format("ui.economy.overview.primary_race",
                com.spaceconquest.frontend.PeopleDisplayNames.race(empire.raceId())));
        raceBadge.setStyle("-fx-background-color: #34495e; -fx-text-fill: #dfe6e9; " +
                "-fx-padding: 3 8 3 8; -fx-background-radius: 4; -fx-font-size: 11;");

        topRow.getChildren().addAll(empireName, structureBadge, raceBadge);

        GridPane metricsGrid = new GridPane();
        metricsGrid.setHgap(20);
        metricsGrid.setVgap(8);

        Label treasuryLbl = new Label(format("ui.economy.overview.liquid_treasury", String.format("%,.0f", report.treasuryCredits())));
        treasuryLbl.setTextFill(Color.GOLD);
        treasuryLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 13));

        boolean positiveNet = report.netBudgetBalance() >= 0;
        Label netLbl = new Label(format("ui.economy.overview.net_treasury_flow", String.format("%+,.0f", report.netBudgetBalance())));
        netLbl.setTextFill(positiveNet ? Color.LIGHTGREEN : Color.LIGHTCORAL);
        netLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 13));

        Label incomeLbl = new Label(format("ui.economy.overview.receipts", String.format("+%,.0f", report.totalIncome())));
        incomeLbl.setTextFill(Color.LIGHTGREEN);
        incomeLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 12));

        Label costLbl = new Label(format("ui.economy.overview.expenditures", String.format("-%,.0f", report.totalCosts())));
        costLbl.setTextFill(Color.LIGHTCORAL);
        costLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 12));

        Label systemsLbl = new Label(format("ui.economy.overview.systems", report.controlledSystemCount()));
        systemsLbl.setTextFill(Color.WHITE);
        systemsLbl.setFont(Font.font("Verdana", 11));

        Label coloniesLbl = new Label(format("ui.economy.overview.colonies", report.colonizedWorldCount()));
        coloniesLbl.setTextFill(Color.LIGHTCYAN);
        coloniesLbl.setFont(Font.font("Verdana", 11));

        Label popLbl = new Label(format("ui.economy.overview.population", String.format("%,d", report.totalPopulation())));
        popLbl.setTextFill(Color.LIGHTYELLOW);
        popLbl.setFont(Font.font("Verdana", 11));

        Label taxLbl = new Label(format("ui.economy.overview.corporate_tax_rate", String.format("%.1f", report.corporateTaxRate() * 100.0)));
        taxLbl.setTextFill(Color.LIGHTSKYBLUE);
        taxLbl.setFont(Font.font("Verdana", 11));

        metricsGrid.add(treasuryLbl, 0, 0);
        if (report.hasBalanceSheet()) {
            Label debtLbl = new Label(format("ui.economy.overview.debt", String.format("%,.0f", report.outstandingDebtCredits())));
            debtLbl.setTextFill(Color.LIGHTCORAL);
            metricsGrid.add(netLbl, 1, 0);
            metricsGrid.add(debtLbl, 2, 0);
            metricsGrid.add(incomeLbl, 0, 2);
            metricsGrid.add(costLbl, 1, 2);
        } else {
            metricsGrid.add(new Label(text("ui.economy.no_imperial_balance_sheet")), 1, 0);
        }

        metricsGrid.add(systemsLbl, 0, 1);
        metricsGrid.add(coloniesLbl, 1, 1);
        metricsGrid.add(popLbl, 2, 1);
        metricsGrid.add(taxLbl, 3, 1);

        box.getChildren().addAll(topRow, metricsGrid);
        return box;
    }

    public static VBox createIncomesAndRevenuesCard(EmpireEconomyReport report) {
        VBox box = new VBox(10);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: rgba(20, 45, 35, 0.7); -fx-background-radius: 8; " +
                "-fx-border-color: #2ecc71; -fx-border-width: 1.5; -fx-border-radius: 8;");

        Text title = new Text(text("ui.economy.receipts.title"));
        title.setFill(Color.LIGHTGREEN);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 14));

        Text subtitle = new Text(text("ui.economy.receipts.subtitle"));
        subtitle.setFill(Color.LIGHTGRAY);
        subtitle.setFont(Font.font("Verdana", 10));

        if (!report.hasBalanceSheet()) {
            Text unavailable = new Text(text("ui.economy.no_imperial_balance_sheet"));
            unavailable.setFill(Color.LIGHTGRAY);
            box.getChildren().addAll(title, subtitle, unavailable);
            return box;
        }

        VBox list = new VBox(8);
        list.getChildren().add(createEconomyLineItem(text("ui.economy.receipts.actual"), currencyAmount(String.format("+%,.0f", report.totalIncome())), text("ui.economy.receipts.actual_detail"), Color.LIGHTGREEN));

        HBox totalRow = new HBox(8);
        totalRow.setAlignment(Pos.CENTER_RIGHT);
        totalRow.setPadding(new Insets(6, 0, 0, 0));
        Label totalLbl = new Label(format("ui.economy.receipts.total", String.format("+%,.0f", report.totalIncome())));
        totalLbl.setTextFill(Color.LIGHTGREEN);
        totalLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 13));
        totalRow.getChildren().add(totalLbl);

        box.getChildren().addAll(title, subtitle, list, totalRow);
        return box;
    }

    public static VBox createExpensesAndCostsCard(EmpireEconomyReport report) {
        VBox box = new VBox(10);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: rgba(45, 20, 25, 0.7); -fx-background-radius: 8; " +
                "-fx-border-color: #e74c3c; -fx-border-width: 1.5; -fx-border-radius: 8;");

        Text title = new Text(text("ui.economy.expenditures.title"));
        title.setFill(Color.TOMATO);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 14));

        Text subtitle = new Text(text("ui.economy.expenditures.subtitle"));
        subtitle.setFill(Color.LIGHTGRAY);
        subtitle.setFont(Font.font("Verdana", 10));

        if (!report.hasBalanceSheet()) {
            Text unavailable = new Text(text("ui.economy.no_imperial_balance_sheet"));
            unavailable.setFill(Color.LIGHTGRAY);
            box.getChildren().addAll(title, subtitle, unavailable);
            return box;
        }

        VBox list = new VBox(8);
        list.getChildren().add(createEconomyLineItem(text("ui.economy.expenditures.actual"), currencyAmount(String.format("-%,.0f", report.totalCosts())), text("ui.economy.expenditures.actual_detail"), Color.TOMATO));
        list.getChildren().add(createEconomyLineItem(text("ui.economy.expenditures.debt_principal"), currencyAmount(String.format("-%,.0f", report.debtRepaidCredits())), text("ui.economy.expenditures.debt_principal_detail"), Color.TOMATO));

        HBox totalRow = new HBox(8);
        totalRow.setAlignment(Pos.CENTER_RIGHT);
        totalRow.setPadding(new Insets(6, 0, 0, 0));
        Label totalLbl = new Label(format("ui.economy.expenditures.total", String.format("-%,.0f", report.totalCosts())));
        totalLbl.setTextFill(Color.TOMATO);
        totalLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 13));
        totalRow.getChildren().add(totalLbl);

        box.getChildren().addAll(title, subtitle, list, totalRow);
        return box;
    }

    public static VBox createColonyLedgerCard(EmpireEconomyReport report) {
        VBox box = new VBox(10);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: rgba(20, 35, 60, 0.7); -fx-background-radius: 8; " +
                "-fx-border-color: #3498db; -fx-border-width: 1.5; -fx-border-radius: 8;");

        Text title = new Text(format("ui.economy.colonies.title", report.colonyEntries().size()));
        title.setFill(Color.LIGHTSKYBLUE);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 14));
        box.getChildren().add(title);

        if (report.colonyEntries().isEmpty()) {
            Text empty = new Text(text("ui.economy.colonies.empty"));
            empty.setFill(Color.LIGHTGRAY);
            box.getChildren().add(empty);
        } else {
            VBox list = new VBox(6);
            for (ColonyEconomyEntry entry : report.colonyEntries()) {
                FlowPane row = new FlowPane(Orientation.HORIZONTAL, 12, 6);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setPadding(new Insets(6, 10, 6, 10));
                row.setMaxWidth(Double.MAX_VALUE);
                row.setStyle("-fx-background-color: rgba(15, 25, 45, 0.6); -fx-background-radius: 4;");

                String bodyName = LocalizationCatalog.textOr("body." + entry.bodyId() + ".name", entry.bodyName());
                Text name = new Text(entry.isMoon()
                        ? LocalizationCatalog.format("ui.planet.body.name_with_moon", bodyName) : bodyName);
                name.setFill(Color.WHITE);
                name.setFont(Font.font("Verdana", FontWeight.BOLD, 12));
                name.setWrappingWidth(130);

                String systemName = LocalizationCatalog.textOr("system." + entry.systemId() + ".name", entry.systemName());
                Text sys = new Text(LocalizationCatalog.format("ui.planet.body.system_label", systemName));
                sys.setFill(Color.LIGHTGRAY);
                sys.setFont(Font.font("Verdana", 11));
                sys.setWrappingWidth(110);

                Text pop = new Text(format("ui.economy.colonies.population", String.format("%,d", entry.population())));
                pop.setFill(Color.LIGHTYELLOW);
                pop.setFont(Font.font("Verdana", 11));
                pop.setWrappingWidth(110);

                Text tax = new Text(format("ui.economy.colonies.taxes", String.format("+%,.0f", entry.taxCollectedCredits())));
                tax.setFill(Color.LIGHTGREEN);
                tax.setFont(Font.font("Verdana", 11));
                tax.setWrappingWidth(120);

                Text gov = new Text(format("ui.economy.colonies.governance", String.format("-%,.0f", entry.localGovernanceCostCredits())));
                gov.setFill(Color.TOMATO);
                gov.setFont(Font.font("Verdana", 11));
                gov.setWrappingWidth(110);

                boolean positive = entry.netContributionCredits() >= 0;
                Text net = new Text(format("ui.economy.colonies.net", String.format("%+,.0f", entry.netContributionCredits())));
                net.setFill(positive ? Color.LIGHTGREEN : Color.LIGHTCORAL);
                net.setFont(Font.font("Verdana", FontWeight.BOLD, 11));
                net.setWrappingWidth(140);

                Text debt = new Text(format("ui.economy.colonies.debt", String.format("%,.0f", entry.outstandingDebtCredits())));
                debt.setFill(Color.LIGHTCORAL);
                debt.setWrappingWidth(110);

                row.getChildren().addAll(name, sys, pop);
                if (entry.hasBalanceSheet()) row.getChildren().addAll(tax, gov, net, debt);
                else row.getChildren().add(new Label(text("ui.economy.colonies.no_balance_sheet")));
                list.getChildren().add(row);
            }
            box.getChildren().add(list);
        }

        return box;
    }

    public static VBox createCorporateEconomyCard(EmpireEconomyReport report) {
        VBox box = new VBox(10);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: rgba(20, 35, 60, 0.7); -fx-background-radius: 8; " +
                "-fx-border-color: #f1c40f; -fx-border-width: 1.5; -fx-border-radius: 8;");

        Text title = new Text(format("ui.economy.corporations.title", report.corporateEntries().size()));
        title.setFill(Color.GOLD);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 14));
        box.getChildren().add(title);

        if (report.corporateEntries().isEmpty()) {
            Text empty = new Text(text("ui.economy.corporations.empty"));
            empty.setFill(Color.LIGHTGRAY);
            box.getChildren().add(empty);
        } else {
            VBox list = new VBox(6);
            for (CorporateEconomyEntry entry : report.corporateEntries()) {
                FlowPane row = new FlowPane(Orientation.HORIZONTAL, 12, 6);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setPadding(new Insets(6, 10, 6, 10));
                row.setMaxWidth(Double.MAX_VALUE);
                row.setStyle("-fx-background-color: rgba(15, 25, 45, 0.6); -fx-background-radius: 4;");

                Text name = new Text(entry.corporationName());
                name.setFill(Color.WHITE);
                name.setFont(Font.font("Verdana", FontWeight.BOLD, 12));
                name.setWrappingWidth(180);

                Label orientationBadge = new Label(com.spaceconquest.frontend.MarketOrientationDisplayNames.name(entry.marketOrientation()));
                orientationBadge.setStyle("-fx-background-color: #2c3e50; -fx-text-fill: #f1c40f; -fx-padding: 2 6 2 6; -fx-background-radius: 3; -fx-font-size: 10;");

                Text hq = new Text(format("ui.economy.corporations.headquarters", entry.headquartersName()));
                hq.setFill(Color.LIGHTGRAY);
                hq.setFont(Font.font("Verdana", 11));
                hq.setWrappingWidth(100);

                Text cap = new Text(format("ui.economy.corporations.capital", String.format("%,.0f", entry.liquidCapital())));
                cap.setFill(Color.GOLD);
                cap.setFont(Font.font("Verdana", 11));
                cap.setWrappingWidth(130);

                Text fac = new Text(format("ui.economy.corporations.facilities", entry.ownedFacilitiesCount()));
                fac.setFill(Color.LIGHTCYAN);
                fac.setFont(Font.font("Verdana", 11));

                Text tariff = new Text(entry.profitTaxPaid() == null ? text("ui.economy.corporations.no_profit_tax")
                        : format("ui.economy.corporations.profit_tax_paid", String.format("%,.0f", entry.profitTaxPaid())));
                tariff.setFill(Color.LIGHTGREEN);
                tariff.setFont(Font.font("Verdana", FontWeight.BOLD, 11));
                tariff.setWrappingWidth(150);

                row.getChildren().addAll(name, orientationBadge, hq, cap, fac, tariff);
                list.getChildren().add(row);
            }
            box.getChildren().add(list);
        }

        return box;
    }

    public static VBox createSystemEconomyOverviewCard(SystemEconomyReport report) {
        VBox box = new VBox(10);
        box.setPadding(new Insets(14));
        box.setStyle("-fx-background-color: rgba(30, 50, 90, 0.7); -fx-background-radius: 8; " +
                "-fx-border-color: #3498db; -fx-border-width: 1.5; -fx-border-radius: 8;");

        HBox topRow = new HBox(12);
        topRow.setAlignment(Pos.CENTER_LEFT);

        String systemName = LocalizationCatalog.textOr("system." + report.systemId() + ".name", report.systemName());
        Text title = new Text(format("ui.economy.system.title", systemName));
        title.setFill(Color.GOLD);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 18));

        Label ledgerScope = new Label(format("ui.economy.system.ledger_scope", report.municipalBalanceSheetCount()));
        ledgerScope.setTextFill(Color.LIGHTGRAY);
        ledgerScope.setWrapText(true);

        Label empBadge = new Label(format("ui.economy.system.empire", report.empireName()));
        empBadge.setStyle("-fx-background-color: #2c3e50; -fx-text-fill: #00cec9; -fx-font-weight: bold; -fx-padding: 3 8 3 8; -fx-background-radius: 4; -fx-font-size: 11;");

        topRow.getChildren().addAll(title, empBadge);

        if (!report.fromBalanceSheets()) {
            GridPane basicMetrics = new GridPane();
            basicMetrics.setHgap(20);
            basicMetrics.setVgap(8);
            basicMetrics.add(new Label(format("ui.economy.system.population", String.format("%,d", report.systemPopulation()))), 0, 0);
            basicMetrics.add(new Label(format("ui.economy.system.colonies", report.colonizedBodiesCount())), 1, 0);
            Label unavailable = new Label(text("ui.economy.system.no_balance_sheets"));
            unavailable.setWrapText(true);
            box.getChildren().addAll(topRow, unavailable, basicMetrics);
            return box;
        }

        GridPane metricsGrid = new GridPane();
        metricsGrid.setHgap(20);
        metricsGrid.setVgap(8);

        Label popLbl = new Label(format("ui.economy.system.population", String.format("%,d", report.systemPopulation())));
        popLbl.setTextFill(Color.LIGHTYELLOW);
        popLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 13));

        Label grossLbl = new Label(format("ui.economy.system.gross_output", String.format("%,.0f", report.grossSystemOutput())));
        grossLbl.setTextFill(Color.LIGHTCYAN);
        grossLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 12));

        Label revLbl = new Label(format("ui.economy.system.revenues", String.format("+%,.0f", report.totalRevenues())));
        revLbl.setTextFill(Color.LIGHTGREEN);
        revLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 12));

        Label expLbl = new Label(format("ui.economy.system.expenditures", String.format("-%,.0f", report.totalExpenditures())));
        expLbl.setTextFill(Color.LIGHTCORAL);
        expLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 12));

        boolean positiveNet = report.netSystemBalance() >= 0;
        Label netLbl = new Label(format("ui.economy.system.net_balance", String.format("%+,.0f", report.netSystemBalance())));
        netLbl.setTextFill(positiveNet ? Color.LIGHTGREEN : Color.LIGHTCORAL);
        netLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 13));

        Label bodiesLbl = new Label(format("ui.economy.system.colonies", report.colonizedBodiesCount()));
        bodiesLbl.setTextFill(Color.WHITE);
        bodiesLbl.setFont(Font.font("Verdana", 11));

        var economy = report.economy();
        double basicTax = economy == null ? report.taxRate() : economy.taxRate();
        double middleTax = economy == null ? basicTax : economy.middleTaxRate();
        double highTax = economy == null ? basicTax : economy.highTaxRate();
        Label taxLbl = new Label(format("ui.economy.system.tax_rate",
                String.format("%.1f", basicTax * 100.0), String.format("%.1f", middleTax * 100.0),
                String.format("%.1f", highTax * 100.0)));
        taxLbl.setTextFill(Color.GOLD);
        taxLbl.setFont(Font.font("Verdana", 11));

        Label budgetLbl = new Label(format("ui.economy.system.public_spending", String.format("%,.0f", report.publicSectorFunding())));
        budgetLbl.setTextFill(Color.LIGHTSKYBLUE);
        budgetLbl.setFont(Font.font("Verdana", 11));

        Label debtLbl = new Label(format("ui.economy.system.local_debt", String.format("%,.0f", report.outstandingDebtCredits())));
        debtLbl.setTextFill(Color.LIGHTCORAL);
        Label reserveLbl = new Label(format("ui.economy.system.local_reserves",
                String.format("%,.0f", report.municipalReserveCredits())));
        reserveLbl.setTextFill(Color.LIGHTGREEN);

        metricsGrid.add(popLbl, 0, 0);
        metricsGrid.add(grossLbl, 1, 0);
        metricsGrid.add(revLbl, 2, 0);
        metricsGrid.add(expLbl, 3, 0);

        metricsGrid.add(netLbl, 0, 1);
        metricsGrid.add(bodiesLbl, 1, 1);
        if (report.economy() != null) metricsGrid.add(taxLbl, 2, 1);
        metricsGrid.add(budgetLbl, 3, 1);
        metricsGrid.add(debtLbl, 0, 2);
        metricsGrid.add(reserveLbl, 1, 2);

        box.getChildren().addAll(topRow, ledgerScope, metricsGrid);
        if (report.outstandingDebtCredits() > 0.0) {
            Label debtAlarm = new Label(text("ui.economy.system.debt_alarm"));
            debtAlarm.setWrapText(true);
            debtAlarm.setTextFill(Color.web("#7f1d1d"));
            debtAlarm.setStyle("-fx-background-color: #ffe4e6; -fx-padding: 8; -fx-background-radius: 4;");
            box.getChildren().add(debtAlarm);
        }
        return box;
    }

    public static VBox createSystemRevenuesCard(SystemEconomyReport report) {
        VBox box = new VBox(8);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: rgba(20, 45, 30, 0.7); -fx-background-radius: 8; -fx-border-color: #2ecc71; -fx-border-width: 1; -fx-border-radius: 8;");

        Text header = report.fromBalanceSheets()
                ? new Text(format("ui.economy.system_revenues.title", String.format("+%,.0f", report.totalRevenues())))
                : new Text(text("ui.economy.system_revenues.no_ledger_title"));
        header.setFill(Color.LIGHTGREEN);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 14));
        box.getChildren().add(header);

        if (!report.fromBalanceSheets()) {
            Text unavailable = new Text(text("ui.economy.system_revenues.unavailable"));
            unavailable.setFill(Color.LIGHTGRAY);
            box.getChildren().add(unavailable);
            return box;
        }

        VBox itemsBox = new VBox(6);
        itemsBox.getChildren().add(createEconomyLineItem(text("ui.economy.system_revenues.income_tax"), currencyAmount(String.format("+%,.0f", report.colonialTaxes())), text("ui.economy.system_revenues.income_tax_detail"), Color.LIGHTGREEN));
        itemsBox.getChildren().add(createEconomyLineItem(text("ui.economy.system_revenues.corporate_tax"), currencyAmount(String.format("+%,.0f", report.corporateProfitTax())), text("ui.economy.system_revenues.corporate_tax_detail"), Color.LIGHTGREEN));
        itemsBox.getChildren().add(createEconomyLineItem(
                text(report.fromBalanceSheets() ? "ui.economy.system_revenues.docking_fees" : "ui.economy.system_revenues.elevator_fees"),
                currencyAmount(String.format("+%,.0f", report.spaceElevatorFees())),
                text(report.fromBalanceSheets() ? "ui.economy.system_revenues.docking_fees_detail" : "ui.economy.system_revenues.elevator_fees_detail"),
                Color.LIGHTGREEN));
        if (!report.fromBalanceSheets()) {
            itemsBox.getChildren().add(createEconomyLineItem(text("ui.economy.system_revenues.mining_royalties"), currencyAmount(String.format("+%,.0f", report.miningRoyalties())), text("ui.economy.system_revenues.mining_royalties_detail"), Color.LIGHTGREEN));
            itemsBox.getChildren().add(createEconomyLineItem(text("ui.economy.system_revenues.industry_dividends"), currencyAmount(String.format("+%,.0f", report.stateIndustryIncome())), text("ui.economy.system_revenues.industry_dividends_detail"), Color.LIGHTGREEN));
        }

        box.getChildren().add(itemsBox);
        return box;
    }

    public static VBox createSystemExpensesCard(SystemEconomyReport report) {
        VBox box = new VBox(8);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: rgba(35, 20, 40, 0.7); -fx-background-radius: 8; -fx-border-color: #e74c3c; -fx-border-width: 1; -fx-border-radius: 8;");

        Text header = report.fromBalanceSheets()
                ? new Text(format("ui.economy.system_expenses.title", String.format("-%,.0f", report.totalExpenditures())))
                : new Text(text("ui.economy.system_expenses.no_ledger_title"));
        header.setFill(Color.TOMATO);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 14));
        box.getChildren().add(header);

        if (!report.fromBalanceSheets()) {
            Text unavailable = new Text(text("ui.economy.system_expenses.unavailable"));
            unavailable.setFill(Color.LIGHTGRAY);
            box.getChildren().add(unavailable);
            return box;
        }

        VBox itemsBox = new VBox(6);
        itemsBox.getChildren().add(createEconomyLineItem(text("ui.economy.system_expenses.public_spending"), currencyAmount(String.format("-%,.0f", report.publicSectorFunding())), text("ui.economy.system_expenses.public_spending_detail"), Color.TOMATO));
        itemsBox.getChildren().add(createEconomyLineItem(
                text(report.fromBalanceSheets() ? "ui.economy.system_expenses.workforce_salaries" : "ui.economy.system_expenses.administration"),
                currencyAmount(String.format("-%,.0f", report.governorAdministration())),
                text(report.fromBalanceSheets() ? "ui.economy.system_expenses.workforce_salaries_detail" : "ui.economy.system_expenses.administration_detail"),
                Color.TOMATO));
        itemsBox.getChildren().add(createEconomyLineItem(
                text(report.fromBalanceSheets() ? "ui.economy.system_expenses.local_upkeep" : "ui.economy.system_expenses.station_maintenance"),
                currencyAmount(String.format("-%,.0f", report.stationMaintenance())),
                text(report.fromBalanceSheets() ? "ui.economy.system_expenses.local_upkeep_detail" : "ui.economy.system_expenses.station_maintenance_detail"),
                Color.TOMATO));

        box.getChildren().add(itemsBox);
        return box;
    }

    public static VBox createSystemCelestialBodiesLedgerCard(SystemEconomyReport report, EmpireView parent) {
        VBox box = new VBox(8);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: rgba(20, 30, 50, 0.7); -fx-background-radius: 8; -fx-border-color: #3498db; -fx-border-width: 1; -fx-border-radius: 8;");

        String systemName = LocalizationCatalog.textOr("system." + report.systemId() + ".name", report.systemName());
        Text header = new Text(format("ui.economy.system.bodies_title", systemName));
        header.setFill(Color.LIGHTSKYBLUE);
        header.setFont(Font.font("Verdana", FontWeight.BOLD, 14));
        box.getChildren().add(header);

        SolarSystem system = parent.getSystems().stream()
                .filter(s -> s.id().equals(report.systemId()))
                .findFirst()
                .orElse(null);

        if (system != null) {
            VBox list = new VBox(6);
            var municipalSheets = parent.getPlanetaryBalanceSheets().stream()
                    .filter(s -> s.systemId().equals(report.systemId()) && report.empireId().equals(s.empireId())).toList();
            double materialPurchases = municipalSheets.stream().mapToDouble(s -> s.municipalMaterials().purchaseCredits()).sum();
            double scrapSales = municipalSheets.stream().mapToDouble(s -> s.municipalMaterials().recyclingSalesCredits()).sum();
            double recoveredTonnes = municipalSheets.stream().flatMap(s -> s.municipalMaterials().recoveredKg().values().stream())
                    .mapToDouble(Double::doubleValue).sum() / 1000;
            String materialSummaryField = municipalSheets.size() == 1
                    ? "ui.economy.system.public_materials.one_sheet" : "ui.economy.system.public_materials.many_sheets";
            Label materials = new Label(format(materialSummaryField, municipalSheets.size(),
                    String.format("%,.0f", materialPurchases), String.format("%,.2f", recoveredTonnes), String.format("%,.0f", scrapSales)));
            materials.setTextFill(Color.WHITE); materials.setWrapText(true); materials.setMaxWidth(Double.MAX_VALUE);
            if (!municipalSheets.isEmpty()) list.getChildren().add(materials);
            var bodyNames = new java.util.HashMap<String, String>();
            system.planets().forEach(p -> {
                bodyNames.put(p.id(), LocalizationCatalog.textOr("body." + p.id() + ".name", p.name()));
                p.moons().forEach(m -> bodyNames.put(m.id(), LocalizationCatalog.textOr("body." + m.id() + ".name", m.name())));
            });
            system.asteroidBelts().forEach(belt -> bodyNames.put(belt.id(),
                    LocalizationCatalog.textOr("body." + belt.id() + ".name", belt.name())));
            parent.getOrbitalStations().stream().filter(station -> report.systemId().equals(station.systemId()))
                    .forEach(station -> bodyNames.put(station.id(),
                            LocalizationCatalog.textOr("body." + station.id() + ".name", station.name())));
            for (var sheet : municipalSheets) {
                Label coverage = new Label(PublicServiceStatusText.describe(
                        bodyNames.getOrDefault(sheet.planetId(), sheet.planetId()), sheet.municipalMaterials()));
                coverage.setWrapText(true); coverage.setMaxWidth(Double.MAX_VALUE); list.getChildren().add(coverage);
            }
            com.spaceconquest.frontend.AccessibleUi.apply(box);
            GridPane ledger = new GridPane();
            ledger.setHgap(16);
            ledger.setVgap(6);
            ledger.setMaxWidth(Double.MAX_VALUE);
            for (double width : new double[]{36, 16, 24, 24}) {
                ColumnConstraints column = new ColumnConstraints();
                column.setPercentWidth(width);
                column.setHgrow(Priority.ALWAYS);
                ledger.getColumnConstraints().add(column);
            }
            ledger.addRow(0, ledgerHeader(text("ui.economy.system.body_column"), false),
                    ledgerHeader(text("ui.economy.system.residents_column"), true),
                    ledgerHeader(text("ui.economy.system.gross_output_column"), true),
                    ledgerHeader(text("ui.economy.system.income_tax_column"), true));
            for (Planet planet : system.planets()) {
                addBodySettlement(ledger, bodyNames.getOrDefault(planet.id(), planet.name()),
                        planet.id(), report.systemId(), false,
                        planet.populations(), municipalSheets, parent,
                        () -> parent.getAllPlanetaryBodies().stream()
                                .filter(body -> planet.id().equals(body.id()) && report.systemId().equals(body.systemId()))
                                .findFirst().ifPresent(parent::showPlanetaryBody));
                for (var moon : planet.moons())
                    addBodySettlement(ledger, bodyNames.getOrDefault(moon.id(), moon.name()),
                            moon.id(), report.systemId(), true,
                            moon.populations(), municipalSheets, parent,
                            () -> parent.getAllPlanetaryBodies().stream()
                                    .filter(body -> moon.id().equals(body.id()) && report.systemId().equals(body.systemId()))
                                    .findFirst().ifPresent(parent::showPlanetaryBody));
            }
            for (var belt : system.asteroidBelts()) if (belt.populations().stream()
                    .mapToLong(Population::totalCount).sum() > 0)
                addBodySettlement(ledger, bodyNames.getOrDefault(belt.id(), belt.name()), belt.id(),
                        report.systemId(), false, belt.populations(), municipalSheets, parent, null);
            for (var station : parent.getOrbitalStations()) {
                if (!report.systemId().equals(station.systemId()) || station.populations().stream()
                        .mapToLong(Population::totalCount).sum() == 0) continue;
                var stationView = parent.getMenubar() == null ? null
                        : parent.getMenubar().getOrbitalStationView();
                Runnable openStationView = stationView == null ? null
                        : () -> stationView.showForSystem(report.systemId());
                addBodySettlement(ledger, bodyNames.getOrDefault(station.id(), station.name()), station.id(),
                        report.systemId(), false, station.populations(), municipalSheets, parent, openStationView);
            }
            list.getChildren().add(ledger);
            box.getChildren().add(list);
        }

        return box;
    }

    private static Label ledgerHeader(String text, boolean numeric) {
        Label header = new Label(text);
        header.setWrapText(true);
        header.setMaxWidth(Double.MAX_VALUE);
        header.setAlignment(numeric ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
        header.setTextFill(Color.WHITE);
        return header;
    }

    public static VBox createSovereignEmpireCard(Empire empire) {
        VBox box = new VBox(10);
        box.setPadding(new Insets(14));
        box.setStyle("-fx-background-color: rgba(30, 50, 90, 0.7); -fx-background-radius: 8; " +
                "-fx-border-color: #f1c40f; -fx-border-width: 1.5; -fx-border-radius: 8;");

        HBox topRow = new HBox(12);
        topRow.setAlignment(Pos.CENTER_LEFT);

        Text empireName = new Text(empire.name());
        empireName.setFill(Color.GOLD);
        empireName.setFont(Font.font("Verdana", FontWeight.BOLD, 17));

        Label structureBadge = new Label(com.spaceconquest.frontend.SocietyDisplayNames.name(empire.societyStructure()));
        structureBadge.setStyle("-fx-background-color: #2c3e50; -fx-text-fill: #00cec9; " +
                "-fx-font-weight: bold; -fx-padding: 3 8 3 8; -fx-background-radius: 4; -fx-font-size: 11;");

        Label raceBadge = new Label(format("ui.economy.overview.primary_race",
                com.spaceconquest.frontend.PeopleDisplayNames.race(empire.raceId())));
        raceBadge.setStyle("-fx-background-color: #34495e; -fx-text-fill: #dfe6e9; " +
                "-fx-padding: 3 8 3 8; -fx-background-radius: 4; -fx-font-size: 11;");

        topRow.getChildren().addAll(empireName, structureBadge, raceBadge);

        GridPane grid = new GridPane();
        grid.setHgap(20);
        grid.setVgap(8);

        grid.add(createMetricItem(text("ui.economy.sovereign.treasury_reserves"),
                format("ui.economy.sovereign.credits", String.format("%,.0f", empire.treasuryCredits())), Color.GOLD), 0, 0);
        grid.add(createMetricItem(text("ui.economy.sovereign.corporate_tax_rate"),
                format("ui.economy.sovereign.percent", String.format("%.1f", empire.corporateTaxRate() * 100.0)), Color.LIGHTSKYBLUE), 1, 0);
        grid.add(createMetricItem(text("ui.economy.sovereign.controlled_systems"),
                String.valueOf(empire.controlledSystemIds().size()), Color.LIGHTGREEN), 2, 0);
        grid.add(createMetricItem(text("ui.economy.sovereign.ministries"),
                String.valueOf(empire.ministries().size()), Color.WHITE), 3, 0);

        box.getChildren().addAll(topRow, grid);
        return box;
    }

    public static VBox createEconomyLineItem(String title, String amount, String description, Color amountColor) {
        VBox box = new VBox(2);
        HBox top = new HBox(8);
        top.setAlignment(Pos.CENTER_LEFT);

        Text t = new Text(title);
        t.setFill(Color.WHITE);
        t.setFont(Font.font("Verdana", FontWeight.BOLD, 11));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Text a = new Text(amount);
        a.setFill(amountColor);
        a.setFont(Font.font("Verdana", FontWeight.BOLD, 12));

        top.getChildren().addAll(t, spacer, a);

        Text d = new Text(description);
        d.setFill(Color.LIGHTGRAY);
        d.setFont(Font.font("Verdana", 10));

        box.getChildren().addAll(top, d);
        return box;
    }

    public static VBox createMetricItem(String label, String value, Color valueColor) {
        VBox box = new VBox(2);
        Label l = new Label(label);
        l.setTextFill(Color.LIGHTGRAY);
        l.setFont(Font.font("Verdana", 10));

        Label v = new Label(value);
        v.setTextFill(valueColor);
        v.setFont(Font.font("Verdana", FontWeight.BOLD, 12));

        box.getChildren().addAll(l, v);
        return box;
    }
    private static void addBodySettlement(GridPane ledger, String name, String id, String systemId, boolean isMoon,
                                          java.util.List<Population> residents,
                                          java.util.List<com.spaceconquest.engine.economy.PlanetaryBalanceSheet> sheets,
                                          EmpireView parent, Runnable onOpen) {
        var sheet = sheets.stream().filter(item -> id.equals(item.planetId())).findFirst();
        long population = residents.stream().mapToLong(Population::totalCount).sum();
        String localizedBodyName = LocalizationCatalog.textOr("body." + id + ".name", name);
        String displayName = isMoon
                ? LocalizationCatalog.format("ui.planet.body.name_with_moon", localizedBodyName) : localizedBodyName;
        javafx.scene.Node bodyControl;
        if (onOpen == null) {
            Label bodyLabel = new Label(displayName);
            bodyLabel.setWrapText(true);
            bodyControl = bodyLabel;
        } else {
            Button bodyLink = new Button(displayName);
            bodyLink.setMaxWidth(Double.MAX_VALUE);
            bodyLink.setMinWidth(0);
            bodyLink.setAlignment(Pos.CENTER_LEFT);
            bodyLink.setTooltip(new javafx.scene.control.Tooltip(LocalizationCatalog.format(
                    "ui.economy.body.open_tooltip", displayName)));
            bodyLink.setAccessibleText(LocalizationCatalog.format("ui.economy.body.open_accessible", displayName));
            bodyLink.setOnAction(event -> onOpen.run());
            bodyControl = bodyLink;
        }
        String notRecorded = text("ui.economy.system.not_recorded");
        String grossOutput = sheet.map(item -> String.format("%,.0f", item.grossPlanetaryProduct())).orElse(notRecorded);
        String incomeTax = sheet.map(item -> String.format("%,.0f", item.incomeTaxRevenue())).orElse(notRecorded);
        Label grossCell = ledgerValue(grossOutput);
        Label taxCell = ledgerValue(incomeTax);
        if (sheet.isEmpty()) {
            String explanation = text("ui.economy.system.body_ledger_unavailable");
            grossCell.setTooltip(new javafx.scene.control.Tooltip(explanation));
            taxCell.setTooltip(new javafx.scene.control.Tooltip(explanation));
        }
        ledger.addRow(ledger.getRowCount(), bodyControl, ledgerValue(String.format("%,d", population)),
                grossCell, taxCell);
    }

    private static Label ledgerValue(String value) {
        Label cell = new Label(value);
        cell.setMaxWidth(Double.MAX_VALUE);
        cell.setMinWidth(0);
        cell.setWrapText(true);
        cell.setAlignment(Pos.CENTER_RIGHT);
        return cell;
    }

    public static VBox createEmpireTreasuryCard(Empire empire, EmpireEconomyReport report) {
        VBox box = new VBox(10);
        box.setPadding(new Insets(14));
        box.setStyle("-fx-background-color: rgba(30, 50, 90, 0.7); -fx-background-radius: 8; " +
                "-fx-border-color: #f39c12; -fx-border-width: 1.5; -fx-border-radius: 8;");

        HBox topRow = new HBox(12);
        topRow.setAlignment(Pos.CENTER_LEFT);

        Text empireName = new Text(format("ui.economy.overview.title", empire.name()));
        empireName.setFill(Color.GOLD);
        empireName.setFont(Font.font("Verdana", FontWeight.BOLD, 18));

        Label structureBadge = new Label(com.spaceconquest.frontend.SocietyDisplayNames.name(empire.societyStructure()));
        structureBadge.setStyle("-fx-background-color: #2c3e50; -fx-text-fill: #00cec9; " +
                "-fx-font-weight: bold; -fx-padding: 3 8 3 8; -fx-background-radius: 4; -fx-font-size: 11;");

        topRow.getChildren().addAll(empireName, structureBadge);

        GridPane metricsGrid = new GridPane();
        metricsGrid.setHgap(20);
        metricsGrid.setVgap(8);

        Label treasuryLbl = new Label(format("ui.economy.overview.liquid_treasury", String.format("%,.0f", report.treasuryCredits())));
        treasuryLbl.setTextFill(Color.GOLD);
        treasuryLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 13));

        metricsGrid.add(treasuryLbl, 0, 0);
        if (report.hasBalanceSheet()) {
            boolean positiveNet = report.netBudgetBalance() >= 0;
            Label netLbl = new Label(format("ui.economy.overview.net_treasury_flow", String.format("%+,.0f", report.netBudgetBalance())));
            netLbl.setTextFill(positiveNet ? Color.LIGHTGREEN : Color.LIGHTCORAL);
            netLbl.setFont(Font.font("Verdana", FontWeight.BOLD, 13));
            Label debtLbl = new Label(format("ui.economy.overview.debt", String.format("%,.0f", report.outstandingDebtCredits())));
            debtLbl.setTextFill(Color.LIGHTCORAL);
            metricsGrid.add(netLbl, 1, 0);
            metricsGrid.add(debtLbl, 2, 0);
        } else {
            metricsGrid.add(new Label(text("ui.economy.no_imperial_balance_sheet")), 1, 0);
        }

        box.getChildren().addAll(topRow, metricsGrid);
        return box;
    }

    public static VBox createMacroFiscalPolicyCard(Empire playerEmpire, EmpireEconomyReport report, EmpireView parent) {
        VBox box = new VBox(8);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: rgba(20, 35, 65, 0.65); -fx-background-radius: 8; " +
                "-fx-border-color: rgba(120, 170, 255, 0.4); -fx-border-width: 1; -fx-border-radius: 8;");
        Text title = new Text(text("ui.economy.macro_fiscal.title"));
        title.setFill(Color.AQUA);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 14));
        Text businessTaxInfo = new Text(text("ui.economy.macro_fiscal.business_tax_help"));
        businessTaxInfo.setFill(Color.LIGHTGRAY);
        businessTaxInfo.setWrappingWidth(900);
        Slider businessTax = new Slider(0, 50, playerEmpire.corporateTaxRate() * 100.0);
        businessTax.setShowTickMarks(true);
        businessTax.setMajorTickUnit(10);
        businessTax.setBlockIncrement(1);
        businessTax.setMaxWidth(Double.MAX_VALUE);
        Label rate = new Label();
        rate.setTextFill(Color.GOLD);
        rate.setFont(Font.font("Verdana", FontWeight.BOLD, 12));
        Runnable showRate = () -> rate.setText(format("ui.economy.workbench.proposed_tax",
                String.format(java.util.Locale.getDefault(), "%.1f", businessTax.getValue())));
        businessTax.valueProperty().addListener((observable, oldValue, newValue) -> showRate.run());
        showRate.run();
        Button applyTax = new Button(text("ui.economy.macro_fiscal.apply_business_tax"));
        applyTax.setOnAction(event -> {
            var controller = parent.getHumanController();
            if (controller != null) controller.stageCommand(
                    new com.spaceconquest.control.command.SetEmpireCorporateTaxRateCommand(
                            playerEmpire.id(), businessTax.getValue() / 100.0));
        });
        box.getChildren().addAll(title, businessTaxInfo, businessTax, rate, applyTax);
        return box;
    }

    public static VBox createRevenuesAndIncomesCard(EmpireEconomyReport report) {
        return createIncomesAndRevenuesCard(report);
    }
}
