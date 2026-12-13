package com.spaceconquest.frontend.empire;
import com.spaceconquest.engine.industry.FacilityManufacturingCapacity;
import com.spaceconquest.frontend.Menubar;
import com.spaceconquest.frontend.PostConstructionInitializer;
import com.spaceconquest.frontend.PlanetaryBodyEntry;
import com.spaceconquest.frontend.LocalizationCatalog;
import com.spaceconquest.frontend.TechnologyDisplayNames;
import com.spaceconquest.frontend.components.SurfaceBiomeGridView;
import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.PlaceFacilityOnTileCommand;
import com.spaceconquest.control.command.SetPublicIndustrySubsidyCommand;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.SystemGovernor;
import com.spaceconquest.engine.economy.PlanetaryBalanceSheet;
import com.spaceconquest.engine.economy.ImperialBalanceSheet;
import com.spaceconquest.engine.economy.SystemEconomy;
import com.spaceconquest.engine.economy.CorporateTaxAccount;
import com.spaceconquest.engine.industry.FacilityExpansionProject;
import com.spaceconquest.engine.industry.GeologicalDeposit;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.industry.PowerGridState;
import com.spaceconquest.engine.industry.PowerPlantCatalog;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.SpaceElevator;
import com.spaceconquest.engine.megastructure.Megastructure;
import com.spaceconquest.engine.technology.ResearchProject;
import com.spaceconquest.engine.terraforming.GeoengineeringProject;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
/**
 * Interactive imperial administration and planetary management hub.
 * Features a modular tabbed interface supporting the Imperial Cabinet overview,
 * planetary bodies exploration across all star systems, multi-attribute filtering/sorting
 * and technology-gated contextual operations.
 */
public class EmpireView {
    private VBox root;
    private HBox tabHeaderBar;
    private final Map<Tab, Button> tabButtons = new HashMap<>();
    private final com.spaceconquest.frontend.ScrollPositionMemory scrollMemory =
            new com.spaceconquest.frontend.ScrollPositionMemory();
    private final com.spaceconquest.frontend.ControlStateMemory controlStateMemory =
            new com.spaceconquest.frontend.ControlStateMemory();
    private Tab renderedTab;
    private List<Object> renderedFingerprint = List.of();
    private VBox tabContentContainer;
    private Label feedbackLabel;
    private final Menubar menubar;
    private GameState latestGameState;
    private final Map<String, com.spaceconquest.frontend.PlanetIndustryPanel.Selection> industrySelections = new java.util.HashMap<>();
    private Tab currentTab = Tab.ECONOMY;
    private EconomySubView currentEconomySubView = EconomySubView.IMPERIAL;
    private String selectedEconomySystemId = null;
    private FilterCategory currentFilter = FilterCategory.COLONIZED;
    private SortOption currentSort = SortOption.NAME_AZ;
    private PlanetaryBodyEntry selectedBody = null;
    private HumanController humanController;
    private String playerEmpireId = "terran_confederation";
    private final List<SolarSystem> solarSystems = new ArrayList<>();
    private final List<Empire> empires = new ArrayList<>();
    private final List<SystemGovernor> systemGovernors = new ArrayList<>();
    private final List<GeologicalDeposit> deposits = new ArrayList<>();
    private final List<IndustrialFacility> facilities = new ArrayList<>();
    private final List<IndustryAccount> industryAccounts = new ArrayList<>();
    private final List<CorporateTaxAccount> corporateTaxAccounts = new ArrayList<>();
    private final List<OrbitalStation> orbitalStations = new ArrayList<>();
    private final List<SpaceElevator> spaceElevators = new ArrayList<>();
    private final List<Corporation> corporations = new ArrayList<>();
    private final List<ResearchProject> researchProjects = new ArrayList<>();
    private final List<Megastructure> megastructures = new ArrayList<>();
    private final List<SystemEconomy> systemEconomies = new ArrayList<>();
    private final List<PlanetaryBalanceSheet> planetaryBalanceSheets = new ArrayList<>();
    private final List<ImperialBalanceSheet> imperialBalanceSheets = new ArrayList<>();
    private final List<PowerGridState> powerGrids = new ArrayList<>();
    private final List<FacilityExpansionProject> expansionProjects = new ArrayList<>();
    private final List<GeoengineeringProject> terraformingProjects = new ArrayList<>();
    private final List<ConstructionDeploymentProject> constructionProjects = new ArrayList<>();
    private EconomyTab economyTab;
    private CabinetTab cabinetTab;
    private PlanetsTab planetsTab;
    private StationsTab stationsTab;
    private CorporationsTab corporationsTab;
    private MegastructuresTab megastructuresTab;
    private PoliciesTab policiesTab;
    public EmpireView(Menubar menubar) {
        this.menubar = menubar;
    }
    public void initializeAfterConstruction() {
        economyTab = new EconomyTab(this);
        policiesTab = new PoliciesTab(this);
        cabinetTab = new CabinetTab(this);
        planetsTab = new PlanetsTab(this);
        stationsTab = new StationsTab(this);
        corporationsTab = new CorporationsTab(this);
        megastructuresTab = new MegastructuresTab(this);
        build();
    }
    public List<SystemGovernor> getSystemGovernors() { return systemGovernors; }
    public List<GeologicalDeposit> getDeposits() { return deposits; }
    public List<IndustrialFacility> getFacilities() { return facilities; }
    public List<OrbitalStation> getOrbitalStations() { return orbitalStations; }
    public List<SpaceElevator> getSpaceElevators() { return spaceElevators; }
    public List<Corporation> getCorporations() { return corporations; }
    public GameState getLatestGameState() { return latestGameState; }
    public List<ResearchProject> getResearchProjects() { return researchProjects; }
    public List<Megastructure> getMegastructures() { return megastructures; }
    public List<SolarSystem> getSystems() { return solarSystems; }
    public List<Empire> getEmpires() { return empires; }
    public List<PowerGridState> getPowerGrids() { return powerGrids; }
    public List<FacilityExpansionProject> getExpansionProjects() { return expansionProjects; }
    public List<GeoengineeringProject> getTerraformingProjects() { return terraformingProjects; }
    public List<ConstructionDeploymentProject> getConstructionProjects() { return constructionProjects; }
    public List<SystemEconomy> getSystemEconomies() { return systemEconomies; }
    public List<SystemEconomy> getSystemEconomiesList() { return systemEconomies; }
    public List<PlanetaryBalanceSheet> getPlanetaryBalanceSheets() { return planetaryBalanceSheets; }
    public List<ImperialBalanceSheet> getImperialBalanceSheets() { return imperialBalanceSheets; }
    public List<CorporateTaxAccount> getCorporateTaxAccounts() { return corporateTaxAccounts; }
    public String getPlayerEmpireId() { return playerEmpireId; }
    public Menubar getMenubar() { return menubar; }
    public HumanController getHumanController() { return humanController; }
    public void setHumanController(HumanController controller) {
        this.humanController = controller;
    }
    public void setPlayerEmpireId(String empireId) {
        if (empireId != null && !empireId.isEmpty()) {
            this.playerEmpireId = empireId;
        }
    }

    public Tab getCurrentTab() { return currentTab; }
    public EconomySubView getEconomySubView() { return currentEconomySubView; }
    public void setEconomySubView(EconomySubView subView) { this.currentEconomySubView = subView; }
    public String getSelectedEconomySystemId() { return selectedEconomySystemId; }
    public void setSelectedEconomySystemId(String systemId) {
        setSelectedEconomySystemId(systemId, true);
    }

    public void setSelectedEconomySystemId(String systemId, boolean shouldRender) {
        if (systemId != null && (this.selectedEconomySystemId == null || !this.selectedEconomySystemId.equals(systemId))) {
            this.selectedEconomySystemId = systemId;
            if (shouldRender) {
                renderCurrentTab();
            }
        }
    }
    public FilterCategory getCurrentFilter() { return currentFilter; }
    public void setCurrentFilter(FilterCategory filter) {
        setCurrentFilter(filter, true);
    }

    public void setCurrentFilter(FilterCategory filter, boolean shouldRender) {
        if (filter != null && this.currentFilter != filter) {
            this.currentFilter = filter;
            this.selectedBody = null;
            if (shouldRender) renderCurrentTab();
        }
    }
    public SortOption getCurrentSort() { return currentSort; }
    public void setCurrentSort(SortOption sort) {
        if (sort != null && this.currentSort != sort) {
            this.currentSort = sort;
            this.selectedBody = null;
            renderCurrentTab();
        }
    }
    public PlanetaryBodyEntry getSelectedBody() { return selectedBody; }
    public void setSelectedBody(PlanetaryBodyEntry entry) {
        setSelectedBody(entry, true);
    }

    public void setSelectedBody(PlanetaryBodyEntry entry, boolean shouldRender) {
        if (entry != null && (this.selectedBody == null || !this.selectedBody.id().equals(entry.id()))) {
            this.selectedBody = entry;
            if (shouldRender) {
                renderCurrentTab();
            }
        }
    }

    public void showPlanetaryBody(PlanetaryBodyEntry entry) {
        if (entry == null) return;
        setCurrentFilter(FilterCategory.ALL_BODIES, false);
        setSelectedBody(entry, false);
        show(Tab.PLANETS);
    }

    public VBox createBodyCard(PlanetaryBodyEntry entry) {
        VBox card = new VBox(8);
        card.setPadding(new Insets(12));
        card.setStyle("-fx-background-color: rgba(30, 50, 90, 0.7); -fx-background-radius: 8; -fx-border-color: #3498db; -fx-border-width: 1; -fx-border-radius: 8;");
        String bodyType = entry.isMoon() ? LocalizationCatalog.text("ui.planet.body.type.moon.name")
                : PlanetaryBodyEntry.typeName(entry.getBodyType());
        Label name = new Label(LocalizationCatalog.format("ui.planet.body.name_with_type", entry.localizedName(), bodyType));
        name.setTextFill(Color.GOLD);
        name.setFont(Font.font("Verdana", FontWeight.BOLD, 16));
        name.setWrapText(true);
        Label details = new Label(LocalizationCatalog.format("ui.planet.body.system_population_details",
                entry.localizedSystemName(), String.format("%,d", entry.totalPopulation())));
        details.setTextFill(Color.WHITE);
        details.setWrapText(true);
        card.getChildren().addAll(name, details);
        return card;
    }

    public VBox createPopulationDemographicsSection(PlanetaryBodyEntry body) {
        VBox box = new VBox(8);
        box.setPadding(new Insets(10));
        box.setStyle("-fx-background-color: rgba(20, 35, 65, 0.6); -fx-background-radius: 6;");
        Text title = new Text(LocalizationCatalog.text("ui.planet.population.title"));
        title.setFill(Color.AQUA);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 12));
        box.getChildren().add(title);
        if (body.isColonized()) {
            box.getChildren().add(createDetailRow(LocalizationCatalog.text("ui.planet.population.total"),
                    String.format(java.util.Locale.getDefault(), "%,d", body.totalPopulation())));
        } else {
            Label empty = new Label(LocalizationCatalog.text("ui.planet.population.empty"));
            empty.setTextFill(Color.LIGHTGRAY);
            empty.setFont(Font.font("Verdana", 11));
            box.getChildren().add(empty);
        }
        return box;
    }

    public VBox createIndustrySection(PlanetaryBodyEntry body) {
        return com.spaceconquest.frontend.PlanetIndustryPanel.create(latestGameState, playerEmpireId, body.id(), () -> latestGameState,
                command -> { if (humanController != null) humanController.stageCommand(command); }, this::createIndustryCard,
                industrySelections.computeIfAbsent(body.id(), id -> new com.spaceconquest.frontend.PlanetIndustryPanel.Selection()));
    }

    private VBox createIndustryCard(IndustrialFacility facility) {
        VBox card = new VBox(5);
        card.setPadding(new Insets(8));
        card.setStyle("-fx-background-color: rgba(30, 50, 90, 0.7); -fx-background-radius: 5;");
        Text name = new Text(com.spaceconquest.frontend.IndustrialFacilityDisplayNames.name(latestGameState, facility.id()));
        name.setFill(Color.GOLD);
        name.setFont(Font.font("Verdana", FontWeight.BOLD, 12));
        card.getChildren().add(name);
        var installation = com.spaceconquest.engine.industry.DevelopedFactory.installation(facility);
        String level = installation == null
                ? industryCardText("tier", facility.tier())
                : industryCardText("generation_size", installation.sophistication(), installation.size());
        String size = industryCardText("effective_throughput", level,
                String.format(java.util.Locale.getDefault(), "%.2f", facility.getEffectiveThroughputMultiplier() * (installation == null ? 1
                        : com.spaceconquest.engine.industry.FactorySizing.multiplier(installation.size()))),
                facility.isUndergoingExpansion() ? industryCardText("during_expansion") : "");
        card.getChildren().add(createIndustryDetailRow(industryCardText("label.size"), size));
        card.getChildren().add(createIndustryDetailRow(industryCardText("label.manufacturing_complexity"), industryCardText(
                "manufacturing_complexity", FacilityManufacturingCapacity.required(latestGameState, facility.ownerEntityId(), facility.applicationId()),
                FacilityManufacturingCapacity.available(facility.applicationId(), facility.tier()),
                FacilityManufacturingCapacity.canOperate(latestGameState, facility) ? "" : industryCardText("production_paused"))));
        if (facility.tier() == 0) {
            card.getChildren().add(createIndustryDetailRow(industryCardText("label.construction"),
                    industryCardText("construction_progress", String.format(java.util.Locale.getDefault(), "%.0f", facility.expansionProgress() * 100.0))));
        }
        card.getChildren().add(createIndustryDetailRow(industryCardText("label.workers"), industryCardText("workers",
                String.format(java.util.Locale.getDefault(), "%,d", facility.allocatedWorkers()),
                com.spaceconquest.frontend.PeopleDisplayNames.profession(facility.workerProfessionId()))));
        card.getChildren().add(createIndustryDetailRow(industryCardText("label.owner"), readableIndustryName(facility.ownerEntityId())));
        card.getChildren().add(createIndustryDetailRow(industryCardText("label.configured_products"), configuredProducts(facility.applicationId())));
        addProductionWorkRows(card, facility);
        card.getChildren().add(new com.spaceconquest.frontend.FarmingProductionCard(latestGameState, facility));
        card.getChildren().add(new com.spaceconquest.frontend.BusinessFinanceCard(latestGameState, facility, playerEmpireId, humanController, () -> latestGameState));
        card.getChildren().add(new com.spaceconquest.frontend.RefineryRecoveryCard(latestGameState, facility, playerEmpireId, humanController, () -> latestGameState));
        IndustryRecipeCatalog.Recipe recipe = IndustryRecipeCatalog.forFacility(latestGameState, facility);
        PowerPlantCatalog.Plant plant = PowerPlantCatalog.find(facility.applicationId());
        if (recipe != null) {
            card.getChildren().add(createIndustryDetailRow(industryCardText("label.recipe_inputs"),
                    recipe.inputsKg().isEmpty() ? industryCardText("none_purchased") : formatIndustryQuantities(recipe.inputsKg())));
            var localInputs = recipe.inputSources().stream().filter(input -> input.source() != com.spaceconquest.engine.industry.ProcessInput.Source.MARKET)
                    .map(input -> industryCardText("local_input", com.spaceconquest.frontend.IndustryProcessDisplayNames.source(input.source()),
                            String.format(java.util.Locale.getDefault(), "%,.2f", input.kgPerBatch()),
                            com.spaceconquest.frontend.MaterialDisplayNames.name(input.materialId())))
                    .collect(java.util.stream.Collectors.joining(LocalizationCatalog.text("ui.material.quantity_separator")));
            if (!localInputs.isEmpty()) card.getChildren().add(createIndustryDetailRow(industryCardText("label.local_inputs"), localInputs));
        }
        card.getChildren().add(createIndustryDetailRow(industryCardText("label.required_technology"), recipe == null
                ? (plant == null ? industryCardText("no_recipe") : TechnologyDisplayNames.technology(plant.requiredTechnology()))
                : recipe.requiredTechnologies().stream().map(TechnologyDisplayNames::technology)
                        .collect(java.util.stream.Collectors.joining(LocalizationCatalog.text("ui.material.quantity_separator")))));
        if (recipe != null) {
            String ownerEmpireId = facility.ownerEntityId();
            if (IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())) {
                ownerEmpireId = corporations.stream().filter(corp -> corp.id().equals(facility.ownerEntityId()))
                        .map(Corporation::empireId).findFirst().orElse(ownerEmpireId);
            }
            String empireId = ownerEmpireId;
            empires.stream().filter(empire -> empire.id().equals(empireId)).findFirst().ifPresent(empire ->
                    card.getChildren().add(createIndustryDetailRow(industryCardText("label.technology_output"),
                            industryCardText("technology_output", String.format(java.util.Locale.getDefault(), "%.0f",
                                    recipe.technologyMultiplier(empire) * 100.0)))));
        }
        IndustryAccount account = industryAccounts.stream()
                .filter(item -> item.facilityId().equals(facility.id())).findFirst().orElse(null);
        if (account != null) {
            if (PowerPlantCatalog.find(facility.applicationId()) != null) {
                card.getChildren().add(createIndustryDetailRow(industryCardText("label.generated"),
                        industryCardText("energy_amount", String.format(java.util.Locale.getDefault(), "%,.0f", account.generatedKwh()))));
            }
            card.getChildren().add(createIndustryDetailRow(industryCardText("label.produced"), formatIndustryQuantities(account.producedKg())));
            if (plant == null) card.getChildren().add(createIndustryDetailRow(industryCardText("label.sold"), formatIndustryQuantities(account.soldKg())));
            if (!account.capturedKg().isEmpty()) card.getChildren().add(createIndustryDetailRow(industryCardText("label.captured_stock"),
                    formatIndustryQuantities(account.capturedKg())));
            card.getChildren().add(createIndustryDetailRow(industryCardText("label.unsold_stock"), formatIndustryQuantities(account.unsoldStockKg())));
            card.getChildren().add(createIndustryDetailRow(industryCardText("label.input_costs"), industryCardText("credits", money(account.inputCostsCredits()))));
            card.getChildren().add(createIndustryDetailRow(industryCardText("label.maintenance"), industryCardText("credits", money(account.maintenanceCostsCredits()))));
            card.getChildren().add(createIndustryDetailRow(industryCardText("label.electricity"), industryCardText("credits", money(account.powerCostsCredits()))));
            card.getChildren().add(createIndustryDetailRow(industryCardText("label.wages"), industryCardText("credits", money(account.wageCostsCredits()))));
            card.getChildren().add(createIndustryDetailRow(industryCardText("label.sales"), industryCardText("credits", money(account.salesCredits()))));
            card.getChildren().add(createIndustryDetailRow(industryCardText("label.pretax_result"), industryCardText("credits", money(account.realizedResultCredits()))));
        } else {
            card.getChildren().add(createIndustryDetailRow(industryCardText("label.sales"), industryCardText("unavailable_before_first_day")));
            card.getChildren().add(createIndustryDetailRow(industryCardText("label.pretax_result"), industryCardText("unavailable_before_first_day")));
        }
        if (IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) {
            card.getChildren().add(createIndustryDetailRow(industryCardText("label.operating_balance"),
                    account == null ? industryCardText("unavailable_before_first_day") : industryCardText("credits", money(account.operatingCashCredits()))));
            card.getChildren().add(createIndustryDetailRow(industryCardText("label.local_support"),
                    industryCardText(account != null && account.publicSubsidyEnabled() ? "enabled" : "disabled")));
            if (account != null && account.subsidyCredits() > 0.0) {
                card.getChildren().add(createIndustryDetailRow(industryCardText("label.local_subsidy"),
                        industryCardText("last_day_credits", money(account.subsidyCredits()))));
            }
            if (playerEmpireId.equals(facility.ownerEntityId()) && humanController != null) {
                boolean enabled = account != null && account.publicSubsidyEnabled();
                Button support = new Button(industryCardText(enabled ? "stop_local_support" : "start_local_support"));
                support.setOnAction(event -> humanController.stageCommand(
                        new SetPublicIndustrySubsidyCommand(playerEmpireId, facility.id(), !enabled)));
                card.getChildren().add(support);
            }
        }
        return card;
    }

    private static String industryCardText(String field, Object... values) {
        String fieldId = "ui.planet.industry.card." + field;
        return values.length == 0 ? LocalizationCatalog.text(fieldId) : LocalizationCatalog.format(fieldId, values);
    }

    private static String money(double value) { return String.format(java.util.Locale.getDefault(), "%,.2f", value); }

    private String formatIndustryQuantities(Map<String, Double> quantities) {
        if (quantities.isEmpty()) return LocalizationCatalog.text("ui.material.none");
        return quantities.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(entry -> industryCardText("quantity", com.spaceconquest.frontend.MaterialDisplayNames.name(entry.getKey()),
                        String.format(java.util.Locale.getDefault(), "%,.1f", entry.getValue())))
                .collect(java.util.stream.Collectors.joining(LocalizationCatalog.text("ui.material.quantity_separator")));
    }

    private void addProductionWorkRows(VBox card, IndustrialFacility facility) {
        var equipment = facility.productionEquipment();
        if (equipment == null) return;
        var work = com.spaceconquest.engine.industry.ProductionWork.definition(facility.applicationId());
        card.getChildren().add(createIndustryDetailRow(industryCardText("label.process"),
                com.spaceconquest.frontend.IndustryProcessDisplayNames.type(equipment.processType())));
        if (work != null) card.getChildren().add(createIndustryDetailRow(industryCardText("label.base_recipe_work"),
                industryCardText("base_recipe_work", String.format(java.util.Locale.getDefault(), "%,.0f", work.workPerBatch()),
                        String.format(java.util.Locale.getDefault(), "%,.3f", work.energyKwhPerBatch()))));
        card.getChildren().add(createIndustryDetailRow(industryCardText("label.equipment_capacity"), industryCardText("equipment_capacity",
                String.format(java.util.Locale.getDefault(), "%,.0f", equipment.ratedWorkPerDay() * facility.getEffectiveThroughputMultiplier()),
                String.format(java.util.Locale.getDefault(), "%,.3f", equipment.effectiveLines()))));
        card.getChildren().add(createIndustryDetailRow(industryCardText("label.operator_skill"), industryCardText("operator_skill",
                String.format(java.util.Locale.getDefault(), "%.0f", equipment.operatorSkill() * 100))));
        card.getChildren().add(createIndustryDetailRow(industryCardText("label.automation"), industryCardText("automation",
                String.format(java.util.Locale.getDefault(), "%.0f", equipment.autonomousFraction() * 100))));
    }

    private HBox createIndustryDetailRow(String heading, String value) {
        HBox row = new HBox(8);
        Label label = new Label(heading);
        label.setTextFill(Color.LIGHTBLUE);
        label.setMinWidth(130);
        Label detail = new Label(value);
        detail.setTextFill(Color.WHITE);
        detail.setWrapText(true);
        HBox.setHgrow(detail, Priority.ALWAYS);
        row.getChildren().addAll(label, detail);
        return row;
    }

    private String configuredProducts(String applicationId) {
        if (PowerPlantCatalog.find(applicationId) != null) return industryCardText("electricity_product");
        var liveRecipe = IndustryRecipeCatalog.find(applicationId);
        if (liveRecipe != null) return liveRecipe.outputsKg().entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(output -> industryCardText("configured_product_per_recipe", com.spaceconquest.frontend.MaterialDisplayNames.name(output.getKey()),
                        String.format(java.util.Locale.getDefault(), "%,.6g", output.getValue())))
                .collect(java.util.stream.Collectors.joining(LocalizationCatalog.text("ui.material.quantity_separator")));
        return LocalizationCatalog.text("ui.industry.product_definition_unavailable");
    }

    private String readableIndustryName(String id) {
        if (id == null || id.isBlank()) return LocalizationCatalog.text("ui.industry.unknown_owner");
        return corporations.stream().filter(corporation -> corporation.id().equals(id)).map(Corporation::name).findFirst()
                .orElseGet(() -> empires.stream().filter(empire -> empire.id().equals(id)).map(Empire::name).findFirst()
                        .orElse(LocalizationCatalog.text("ui.industry.unknown_owner")));
    }

    public VBox createSurfaceBiomeSection(PlanetaryBodyEntry body) {
        VBox box = new VBox(8);
        box.setPadding(new Insets(10));
        box.setStyle("-fx-background-color: rgba(20, 35, 65, 0.6); -fx-background-radius: 6;");
        Text title = new Text(LocalizationCatalog.text("ui.planet.surface.telemetry_title"));
        title.setFill(Color.AQUA);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 12));
        box.getChildren().add(title);
        String type = PlanetaryBodyEntry.typeName(body.getBodyType());
        box.getChildren().add(createDetailRow(LocalizationCatalog.text("ui.planet.body.type_label"), type));
        box.getChildren().add(createDetailRow(LocalizationCatalog.text("ui.planet.body.gravity_label"),
                String.format("%.2f m/s²", body.gravity())));
        box.getChildren().add(createDetailRow(LocalizationCatalog.text("ui.planet.body.diameter_label"),
                String.format("%,.0f km", body.diameter())));
        box.getChildren().add(createDetailRow(LocalizationCatalog.text("ui.planet.body.atmosphere_label"),
                body.localizedAtmosphere()));
        box.getChildren().add(createDetailRow(LocalizationCatalog.text("ui.planet.body.liquid_water_label"),
                LocalizationCatalog.text(body.hasLiquidWater()
                        ? "ui.planet.body.liquid_water_present" : "ui.planet.body.liquid_water_none")));
        SurfaceBiomeGridView biomeGrid = PostConstructionInitializer.initialize(
                new SurfaceBiomeGridView(body, humanController, playerEmpireId, (id, tileIdx) -> {
            if (humanController != null) {
                humanController.stageCommand(new PlaceFacilityOnTileCommand(
                        id, tileIdx, "solar_power_array", playerEmpireId, "PUBLIC_STATE", 50, "technician"
                ));
                setFeedback(LocalizationCatalog.format("ui.planet.surface.facility_built_feedback",
                        tileIdx, body.localizedName()), true);
            }
        }), SurfaceBiomeGridView::initializeAfterConstruction);
        biomeGrid.setPrefHeight(520);
        box.getChildren().add(biomeGrid);
        return box;
    }

    public VBox createPowerAndDepositsSection(PlanetaryBodyEntry body) {
        VBox box = new VBox(8);
        box.setPadding(new Insets(10));
        box.setStyle("-fx-background-color: rgba(20, 35, 65, 0.6); -fx-background-radius: 6;");
        Text title = new Text(LocalizationCatalog.text("ui.planet.body.power_section.title"));
        title.setFill(Color.AQUA);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 12));
        box.getChildren().add(title);
        if (latestGameState != null) {
            var grid = latestGameState.powerGrids().stream().filter(g -> body.id().equals(g.entityId())).findFirst();
            if (grid.isPresent()) {
                var g = grid.get();
                box.getChildren().add(createDetailRow(LocalizationCatalog.text("ui.planet.body.power_balance_label"),
                        String.format("%+,.1f kW", g.netBalanceKw())));
                box.getChildren().add(createDetailRow(LocalizationCatalog.text("ui.planet.body.power_generation_demand_label"),
                        String.format("%,.1f / %,.1f kW", g.totalGenerationKw(), g.totalDemandKw())));
            } else box.getChildren().add(new Label(LocalizationCatalog.text("ui.planet.body.no_grid_report")));
            long surveyed = latestGameState.geologicalDeposits().stream()
                    .filter(d -> body.id().equals(d.planetId()) && d.isDiscovered()).count();
            box.getChildren().add(createDetailRow(LocalizationCatalog.text("ui.planet.body.mapped_deposits_label"),
                    String.format("%,d", surveyed)));
        }
        if (!body.getResources().isEmpty()) {
            box.getChildren().add(createDetailRow(LocalizationCatalog.text("ui.planet.body.detected_resources_label"),
                    String.join(", ", body.localizedResources())));
        }
        return box;
    }

    public VBox createTechnologyGatedOperationsSection(PlanetaryBodyEntry body) {
        VBox box = new VBox(8);
        box.setPadding(new Insets(10));
        box.setStyle("-fx-background-color: rgba(45, 55, 80, 0.7); -fx-background-radius: 8;");
        Text title = new Text(LocalizationCatalog.text("ui.planet.body.economy_section.title"));
        title.setFill(Color.GOLD);
        box.getChildren().add(title);
        var sheet = getPlanetaryBalanceSheets().stream().filter(s -> body.id().equals(s.planetId())
                && body.systemId().equals(s.systemId()) && playerEmpireId.equals(s.empireId())).findFirst();
        if (sheet.isPresent()) {
            var ledger = sheet.get();
            box.getChildren().add(createDetailRow(LocalizationCatalog.text("ui.planet.body.gross_output_label"),
                    LocalizationCatalog.format("ui.economy.currency_amount",
                            String.format("%,.0f", ledger.grossPlanetaryProduct()))));
            box.getChildren().add(createDetailRow(LocalizationCatalog.text("ui.planet.body.receipts_spending_label"),
                    LocalizationCatalog.format("ui.economy.currency_amount_pair",
                            String.format("%,.0f", ledger.totalRevenueCredits()),
                            String.format("%,.0f", ledger.totalExpenditureCredits()))));
            box.getChildren().add(createDetailRow(LocalizationCatalog.text("ui.planet.body.settled_balance_label"),
                    LocalizationCatalog.format("ui.economy.currency_amount",
                            String.format("%+,.0f", ledger.netBalanceCredits()))));
        } else box.getChildren().add(new Label(LocalizationCatalog.text("ui.planet.body.no_municipal_balance_sheet")));
        return box;
    }

    private HBox createDetailRow(String label, String value) {
        HBox row = new HBox(10);
        row.setMaxWidth(Double.MAX_VALUE);
        Label lbl = new Label(label);
        lbl.setTextFill(Color.LIGHTBLUE);
        lbl.setFont(Font.font("Verdana", 11));
        lbl.setMinWidth(0);
        lbl.setMaxWidth(Double.MAX_VALUE);
        lbl.setWrapText(true);
        lbl.prefWidthProperty().bind(row.widthProperty().multiply(0.38));
        Label val = new Label(value);
        val.setMinWidth(0);
        val.setMaxWidth(Double.MAX_VALUE);
        val.setTextFill(Color.WHITE);
        val.setFont(Font.font("Verdana", FontWeight.BOLD, 11));
        val.setWrapText(true);
        HBox.setHgrow(val, Priority.ALWAYS);
        row.getChildren().addAll(lbl, val);
        return row;
    }

    private void build() {
        root = new VBox(12);
        root.setPadding(new Insets(16));
        root.setStyle("-fx-background-color: rgba(10, 18, 38, 0.97); " +
                "-fx-border-color: #78aaff; -fx-border-width: 2; " +
                "-fx-border-radius: 10; -fx-background-radius: 10;");
        root.setPrefSize(960, 720);
        com.spaceconquest.frontend.AccessibleUi.apply(root);
        HBox topBar = new HBox(12);
        topBar.setAlignment(Pos.CENTER_LEFT);
        Text title = new Text(LocalizationCatalog.text("ui.empire.view.title"));
        title.setFill(Color.WHITE);
        title.setFont(Font.font("Verdana", FontWeight.BOLD, 20));
        tabHeaderBar = new HBox(8);
        tabHeaderBar.setAlignment(Pos.CENTER_LEFT);
        for (Tab tab : Tab.values()) {
            Button tabBtn = new Button(tab.getDisplayName());
            tabBtn.setFont(Font.font("Verdana", FontWeight.BOLD, 12));
            tabBtn.setPrefHeight(32);
            tabBtn.setCursor(javafx.scene.Cursor.HAND);
            tabBtn.setOnAction(e -> selectTab(tab));
            tabButtons.put(tab, tabBtn);
            tabHeaderBar.getChildren().add(tabBtn);
        }
        updateTabButtonStyles();
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button closeButton = new Button(LocalizationCatalog.text("ui.empire.view.close"));
        closeButton.setStyle("-fx-background-color: #c0392b; -fx-text-fill: white; -fx-font-weight: bold; -fx-background-radius: 4; -fx-cursor: hand;");
        closeButton.setCursor(javafx.scene.Cursor.HAND);
        closeButton.setOnAction(e -> hide());
        topBar.getChildren().addAll(title, tabHeaderBar, spacer, closeButton);
        feedbackLabel = new Label(LocalizationCatalog.text("ui.empire.view.ready"));
        feedbackLabel.setTextFill(Color.LIGHTCYAN);
        feedbackLabel.setFont(Font.font("Verdana", 11));
        tabContentContainer = new VBox(10);
        VBox.setVgrow(tabContentContainer, Priority.ALWAYS);
        root.getChildren().addAll(topBar, feedbackLabel, tabContentContainer);
        root.setVisible(false);
    }

    public VBox getRoot() {
        return root;
    }

    public void selectTab(Tab tab) {
        if (tab == null) return;
        this.currentTab = tab;
        updateTabButtonStyles();
        renderCurrentTab();
    }

    private void updateTabButtonStyles() {
        for (Map.Entry<Tab, Button> entry : tabButtons.entrySet()) {
            Button btn = entry.getValue();
            boolean isSelected = (entry.getKey() == currentTab);
            btn.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("current-page"), isSelected);
            String bg = isSelected ? "#2980b9" : "rgba(25, 45, 80, 0.7)";
            String border = isSelected ? "#78aaff" : "rgba(120, 170, 255, 0.4)";
            String textFill = isSelected ? "white" : "#b0c4de";
            double borderWidth = isSelected ? 1.5 : 1.0;
            String baseStyle = String.format(
                    "-fx-background-color: %s; -fx-text-fill: %s; -fx-font-family: 'Verdana'; -fx-font-size: 12px; " +
                    "-fx-font-weight: bold; -fx-border-color: %s; -fx-border-width: %.1f; " +
                    "-fx-border-radius: 4; -fx-background-radius: 4; -fx-padding: 6 14 6 14; -fx-cursor: hand;",
                    bg, textFill, border, borderWidth
            );
            btn.setStyle(baseStyle);
            btn.setCursor(javafx.scene.Cursor.HAND);
            btn.setOnMouseEntered(e -> {
                if (entry.getKey() != currentTab) {
                    btn.setStyle(
                            "-fx-background-color: rgba(45, 75, 120, 0.9); -fx-text-fill: white; -fx-font-family: 'Verdana'; " +
                            "-fx-font-size: 12px; -fx-font-weight: bold; -fx-border-color: #78aaff; -fx-border-width: 1.0; " +
                            "-fx-border-radius: 4; -fx-background-radius: 4; -fx-padding: 6 14 6 14; -fx-cursor: hand;"
                    );
                }
            });
            btn.setOnMouseExited(e -> {
                if (entry.getKey() != currentTab) {
                    btn.setStyle(baseStyle);
                }
            });
        }
    }

    public void updateData(GameState gameState) {
        if (gameState == null) return;
        latestGameState = gameState;
        industryAccounts.clear();
        industryAccounts.addAll(gameState.industryAccounts());
        corporateTaxAccounts.clear();
        corporateTaxAccounts.addAll(gameState.corporateTaxAccounts());
        if (gameState.planetaryBalanceSheets() != null) {
            planetaryBalanceSheets.clear();
            planetaryBalanceSheets.addAll(gameState.planetaryBalanceSheets());
        }
        imperialBalanceSheets.clear();
        imperialBalanceSheets.addAll(gameState.imperialBalanceSheets());
        updateData(
                gameState.solarSystems(),
                gameState.empires(),
                gameState.systemGovernors(),
                gameState.researchProjects(),
                gameState.geologicalDeposits(),
                gameState.powerGrids(),
                gameState.industrialFacilities(),
                gameState.expansionProjects(),
                gameState.terraformingProjects(),
                gameState.orbitalStations(),
                gameState.spaceElevators(),
                gameState.constructionProjects(),
                gameState.corporations(),
                gameState.megastructures(),
                gameState.systemEconomies()
        );
    }

    public void updateData(
            List<SolarSystem> systems,
            List<Empire> newEmpires,
            List<SystemGovernor> governors,
            List<ResearchProject> research,
            List<GeologicalDeposit> newDeposits,
            List<PowerGridState> grids,
            List<IndustrialFacility> newFacilities,
            List<FacilityExpansionProject> expansions,
            List<GeoengineeringProject> terraform
    ) {
        updateData(systems, newEmpires, governors, research, newDeposits, grids, newFacilities, expansions, terraform, null, null, null, null, null, null);
    }

    public void updateData(
            List<SolarSystem> systems,
            List<Empire> newEmpires,
            List<SystemGovernor> governors,
            List<ResearchProject> research,
            List<GeologicalDeposit> newDeposits,
            List<PowerGridState> grids,
            List<IndustrialFacility> newFacilities,
            List<FacilityExpansionProject> expansions,
            List<GeoengineeringProject> terraform,
            List<OrbitalStation> newStations,
            List<SpaceElevator> newElevators,
            List<ConstructionDeploymentProject> newProjects,
            List<Corporation> newCorps
    ) {
        updateData(systems, newEmpires, governors, research, newDeposits, grids, newFacilities, expansions, terraform, newStations, newElevators, newProjects, newCorps, null, null);
    }

    public void updateData(
            List<SolarSystem> systems,
            List<Empire> newEmpires,
            List<SystemGovernor> governors,
            List<ResearchProject> research,
            List<GeologicalDeposit> newDeposits,
            List<PowerGridState> grids,
            List<IndustrialFacility> newFacilities,
            List<FacilityExpansionProject> expansions,
            List<GeoengineeringProject> terraform,
            List<OrbitalStation> newStations,
            List<SpaceElevator> newElevators,
            List<ConstructionDeploymentProject> newProjects,
            List<Corporation> newCorps,
            List<Megastructure> newMegastructures
    ) {
        updateData(systems, newEmpires, governors, research, newDeposits, grids, newFacilities, expansions, terraform, newStations, newElevators, newProjects, newCorps, newMegastructures, null);
    }

    public void updateData(
            List<SolarSystem> systems,
            List<Empire> newEmpires,
            List<SystemGovernor> governors,
            List<ResearchProject> research,
            List<GeologicalDeposit> newDeposits,
            List<PowerGridState> grids,
            List<IndustrialFacility> newFacilities,
            List<FacilityExpansionProject> expansions,
            List<GeoengineeringProject> terraform,
            List<OrbitalStation> newStations,
            List<SpaceElevator> newElevators,
            List<ConstructionDeploymentProject> newProjects,
            List<Corporation> newCorps,
            List<Megastructure> newMegastructures,
            List<SystemEconomy> newEconomies
    ) {
        solarSystems.clear();
        if (systems != null) solarSystems.addAll(systems);
        empires.clear();
        if (newEmpires != null) empires.addAll(newEmpires);
        systemGovernors.clear();
        if (governors != null) systemGovernors.addAll(governors);
        researchProjects.clear();
        if (research != null) researchProjects.addAll(research);
        deposits.clear();
        if (newDeposits != null) deposits.addAll(newDeposits);
        powerGrids.clear();
        if (grids != null) powerGrids.addAll(grids);
        facilities.clear();
        if (newFacilities != null) facilities.addAll(newFacilities);
        expansionProjects.clear();
        if (expansions != null) expansionProjects.addAll(expansions);
        terraformingProjects.clear();
        if (terraform != null) terraformingProjects.addAll(terraform);
        orbitalStations.clear();
        if (newStations != null) orbitalStations.addAll(newStations);
        spaceElevators.clear();
        if (newElevators != null) spaceElevators.addAll(newElevators);
        constructionProjects.clear();
        if (newProjects != null) constructionProjects.addAll(newProjects);
        corporations.clear();
        if (newCorps != null) corporations.addAll(newCorps);
        megastructures.clear();
        if (newMegastructures != null) megastructures.addAll(newMegastructures);
        systemEconomies.clear();
        if (newEconomies != null) systemEconomies.addAll(newEconomies);
        // Keep selection if it's still valid
        if (selectedBody != null) {
            String currentId = selectedBody.id();
            this.selectedBody = getAllPlanetaryBodies().stream()
                    .filter(b -> b.id().equals(currentId))
                    .findFirst()
                    .orElse(null);
        }
        if (root != null && root.isVisible()) {
            renderCurrentTab();
        }
    }

    public void show() {
        show(currentTab);
    }

    public void show(Tab tab) {
        if (tab != null) {
            this.currentTab = tab;
            updateTabButtonStyles();
        }
        renderCurrentTab();
        if (root != null) {
            root.setVisible(true);
            root.toFront();
        }
    }

    public void hide() {
        if (root != null) {
            root.setVisible(false);
        }
        if (menubar != null) {
            menubar.closePage();
        }
    }

    public void renderCurrentTab() {
        if (tabContentContainer == null) return;
        List<Object> fingerprint = renderFingerprint();
        if (renderedTab == currentTab && renderedFingerprint.equals(fingerprint)) return;
        if (renderedTab != null) {
            scrollMemory.remember(renderedTab, tabContentContainer);
            controlStateMemory.remember(renderedTab, tabContentContainer);
        }
        tabContentContainer.getChildren().clear();
        switch (currentTab) {
            case ECONOMY -> {
                VBox content = economyTab.buildEconomyTabContent();
                if (content != null) tabContentContainer.getChildren().add(content);
            }
            case POLICIES -> tabContentContainer.getChildren().add(policiesTab.buildPoliciesTabContent());
            case CABINET -> {
                VBox content = cabinetTab.buildCabinetTabContent();
                if (content != null) tabContentContainer.getChildren().add(content);
            }
            case PLANETS -> {
                HBox content = planetsTab.buildPlanetsTabContent();
                if (content != null) tabContentContainer.getChildren().add(content);
            }
            case STATIONS -> {
                VBox content = stationsTab.buildStationsTabContent();
                if (content != null) tabContentContainer.getChildren().add(content);
            }
            case CORPORATIONS -> {
                VBox content = corporationsTab.buildCorporationsTabContent();
                if (content != null) tabContentContainer.getChildren().add(content);
            }
            case MEGASTRUCTURES -> {
                VBox content = megastructuresTab.buildMegastructuresTabContent();
                if (content != null) tabContentContainer.getChildren().add(content);
            }
        }
        renderedTab = currentTab;
        renderedFingerprint = fingerprint;
        scrollMemory.restore(currentTab, tabContentContainer);
        controlStateMemory.restore(currentTab, tabContentContainer);
    }

    private List<Object> renderFingerprint() {
        List<Object> values = new ArrayList<>();
        values.add(currentTab);
        values.add(currentEconomySubView);
        values.add(selectedEconomySystemId);
        values.add(currentFilter);
        values.add(currentSort);
        values.add(selectedBody == null ? null : selectedBody.id());
        values.add(industrySelections.toString());
        switch (currentTab) {
            case ECONOMY -> values.addAll(List.of(systemEconomies, industryAccounts, corporateTaxAccounts,
                    planetaryBalanceSheets, imperialBalanceSheets, corporations, powerGrids));
            case POLICIES -> values.addAll(List.of(systemGovernors, empires, solarSystems));
            case CABINET -> values.addAll(List.of(empires, researchProjects, corporations));
            case PLANETS -> values.addAll(List.of(solarSystems, empires, systemGovernors, deposits, facilities,
                    industryAccounts, researchProjects, orbitalStations, expansionProjects, terraformingProjects,
                    planetaryBalanceSheets, powerGrids, constructionProjects));
            case STATIONS -> values.addAll(List.of(orbitalStations, solarSystems, constructionProjects, facilities));
            case CORPORATIONS -> values.addAll(List.of(corporations, empires, industryAccounts, facilities));
            case MEGASTRUCTURES -> values.addAll(List.of(megastructures, solarSystems, empires));
        }
        return values;
    }

    public Empire getPlayerEmpire() {
        return empires.stream()
                .filter(e -> e.id().equalsIgnoreCase(playerEmpireId))
                .findFirst()
                .orElse(empires.isEmpty() ? null : empires.getFirst());
    }

    public List<OrbitalStation> getOrbitalStationsForPlayerEmpire() {
        return orbitalStations.stream()
                .filter(s -> s.ownerEntityId().equalsIgnoreCase(playerEmpireId))
                .toList();
    }

    public List<SpaceElevator> getSpaceElevatorsForPlayerEmpire() {
        return spaceElevators.stream()
                .filter(e -> e.ownerEntityId().equalsIgnoreCase(playerEmpireId))
                .toList();
    }

    public List<Corporation> getCorporationsForPlayerEmpire() {
        return corporations.stream()
                .filter(c -> c.empireId().equalsIgnoreCase(playerEmpireId))
                .toList();
    }

    public List<Megastructure> getMegastructuresForPlayerEmpire() {
        return megastructures.stream()
                .filter(m -> m.ownerEmpireId().equalsIgnoreCase(playerEmpireId))
                .toList();
    }

    public List<PlanetaryBodyEntry> getAllPlanetaryBodies() {
        List<PlanetaryBodyEntry> list = new ArrayList<>();
        Empire playerEmpire = getPlayerEmpire();
        List<String> controlledSystemIds = playerEmpire != null ? playerEmpire.controlledSystemIds() : List.of();
        for (SolarSystem system : solarSystems) {
            boolean isSystemControlled = controlledSystemIds.isEmpty() || controlledSystemIds.contains(system.id());
            if (system.planets() == null) continue;
            for (Planet p : system.planets()) {
                boolean playerHasAssets = false;
                if (facilities != null) {
                    playerHasAssets = facilities.stream()
                            .anyMatch(f -> f.planetId().equals(p.id()) && f.ownerEntityId().equalsIgnoreCase(playerEmpireId));
                }
                if (!playerHasAssets && orbitalStations != null) {
                    playerHasAssets = orbitalStations.stream()
                            .anyMatch(s -> s.planetOrbitId() != null && s.planetOrbitId().equals(p.id()) && s.ownerEntityId().equalsIgnoreCase(playerEmpireId));
                }
                if (isSystemControlled || playerHasAssets) {
                    PlanetaryBodyEntry planetEntry = PlanetaryBodyEntry.fromPlanet(p, system, deposits);
                    if (planetEntry != null) {
                        list.add(planetEntry);
                    }
                    if (p.moons() != null) {
                        for (Moon m : p.moons()) {
                            PlanetaryBodyEntry moonEntry = PlanetaryBodyEntry.fromMoon(m, p, system, deposits);
                            if (moonEntry != null) {
                                list.add(moonEntry);
                            }
                        }
                    }
                }
            }
        }
        return list;
    }

    public List<PlanetaryBodyEntry> getFilteredAndSortedPlanetaryBodies() {
        List<PlanetaryBodyEntry> all = getAllPlanetaryBodies();
        List<PlanetaryBodyEntry> filtered = all.stream().filter(entry -> switch (currentFilter) {
            case COLONIZED -> entry.isColonized();
            case UNCOLONIZED -> !entry.isColonized();
            case COLONIZABLE -> entry.isColonizable();
            case ALL_BODIES -> true;
            case ONLY_PLANETS -> !entry.isMoon();
            case ONLY_MOONS -> entry.isMoon();
        }).toList();
        List<PlanetaryBodyEntry> sorted = new ArrayList<>(filtered);
        Comparator<PlanetaryBodyEntry> comparator = switch (currentSort) {
            case NAME_AZ -> Comparator.comparing(PlanetaryBodyEntry::name, String.CASE_INSENSITIVE_ORDER);
            case SYSTEM_NAME -> Comparator.comparing(PlanetaryBodyEntry::systemName, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(PlanetaryBodyEntry::name, String.CASE_INSENSITIVE_ORDER);
            case POPULATION_DESC -> Comparator.comparingLong(PlanetaryBodyEntry::totalPopulation).reversed()
                    .thenComparing(PlanetaryBodyEntry::name, String.CASE_INSENSITIVE_ORDER);
            case SIZE_DESC -> Comparator.comparingDouble(PlanetaryBodyEntry::diameter).reversed()
                    .thenComparing(PlanetaryBodyEntry::name, String.CASE_INSENSITIVE_ORDER);
            case GRAVITY_DESC -> Comparator.comparingDouble(PlanetaryBodyEntry::gravity).reversed()
                    .thenComparing(PlanetaryBodyEntry::name, String.CASE_INSENSITIVE_ORDER);
            case RESOURCES_DESC -> Comparator.comparingInt(PlanetaryBodyEntry::resourceCount).reversed()
                    .thenComparing(PlanetaryBodyEntry::name, String.CASE_INSENSITIVE_ORDER);
        };
        sorted.sort(comparator);
        return sorted;
    }

    public boolean isTechnologyUnlocked(String techId) {
        if (techId == null || techId.isEmpty()) return true;
        Empire playerEmpire = empires.stream()
                .filter(e -> e.id().equalsIgnoreCase(playerEmpireId))
                .findFirst()
                .orElse(null);
        if (playerEmpire != null && playerEmpire.unlockedTechIds() != null && !playerEmpire.unlockedTechIds().isEmpty()) {
            if (playerEmpire.unlockedTechIds().contains(techId)) {
                return true;
            }
        }
        for (ResearchProject rp : researchProjects) {
            if (rp.ownerType() == com.spaceconquest.engine.technology.ResearchOwnerType.EMPIRE
                    && rp.empireId().equalsIgnoreCase(playerEmpireId) &&
                    rp.targetTechOrAppId().equalsIgnoreCase(techId) &&
                    rp.isComplete()) {
                return true;
            }
        }
        if (playerEmpire == null || playerEmpire.unlockedTechIds().isEmpty()) {
            Set<String> defaultStarters = Set.of("electricity", "industrial_production", "rocketry", "geological_prospecting");
            return defaultStarters.contains(techId);
        }
        return false;
    }

    public EmpireEconomyReport calculateEmpireEconomyReport() {
        return EmpireEconomyCalculator.calculateEmpireEconomyReport(this);
    }

    public SystemEconomyReport calculateSystemEconomyReport(String systemId) {
        return EmpireEconomyCalculator.calculateSystemEconomyReport(this, systemId);
    }

    public void setFeedback(String message, boolean success) {
        if (feedbackLabel != null) {
            feedbackLabel.setText(message);
            feedbackLabel.setTextFill(success ? Color.LIGHTGREEN : Color.LIGHTCORAL);
        }
    }

    public static String formatTitle(String id) {
        if (id == null || id.isEmpty()) return "";
        String[] parts = id.split("_");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].isEmpty()) continue;
            if (i > 0) sb.append(" ");
            sb.append(Character.toUpperCase(parts[i].charAt(0)))
                    .append(parts[i].substring(1).toLowerCase());
        }
        return sb.toString();
    }
}
