package com.spaceconquest.engine;

import com.spaceconquest.engine.community.GalacticCommunity;
import com.spaceconquest.engine.combat.FleetEngagementRecord;
import com.spaceconquest.engine.economy.PlanetaryBalanceSheet;
import com.spaceconquest.engine.economy.ImperialBalanceSheet;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.economy.CorporateTaxAccount;
import com.spaceconquest.engine.economy.SystemEconomy;
import com.spaceconquest.engine.espionage.EspionageOperation;
import com.spaceconquest.engine.espionage.PirateBase;
import com.spaceconquest.engine.espionage.SleeperAgent;
import com.spaceconquest.engine.galaxy.FogOfWarState;
import com.spaceconquest.engine.governance.WarDeclarationRecord;
import com.spaceconquest.engine.governance.DiplomaticProposal;
import com.spaceconquest.engine.habitation.PassengerManifest;
import com.spaceconquest.engine.industry.FacilityExpansionProject;
import com.spaceconquest.engine.industry.GeologicalDeposit;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.PowerGridState;
import com.spaceconquest.engine.logistics.TradeRoute;
import com.spaceconquest.engine.logistics.LaunchServiceActivity;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.SpaceElevator;
import com.spaceconquest.engine.megastructure.Megastructure;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipConstructionOrder;
import com.spaceconquest.engine.technology.ResearchProject;
import com.spaceconquest.engine.technology.ApplicationOptimization;
import com.spaceconquest.engine.technology.TechnologyExchangeRoute;
import com.spaceconquest.engine.terraforming.AtmosphericComposition;
import com.spaceconquest.engine.terraforming.GeoengineeringProject;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Snapshot of the complete simulation state at a specific turn. Its collection components and
 * collection-valued model components are immutable defensive copies.
 */
public record GameState(
        long turn,
        String status,
        List<SolarSystem> solarSystems,
        List<Empire> empires,
        List<Corporation> corporations,
        List<CommercialHub> commercialHubs,
        List<ShadowSyndicate> shadowSyndicates,
        List<DiplomaticRelation> diplomaticRelations,
        List<SystemGovernor> systemGovernors,
        List<ResearchProject> researchProjects,
        List<TechnologyExchangeRoute> technologyExchangeRoutes,
        List<ShipDesign> shipDesigns,
        List<ShipConstructionOrder> shipConstructionOrders,
        List<Fleet> fleets,
        List<PassengerManifest> passengerManifests,
        List<GeologicalDeposit> geologicalDeposits,
        List<com.spaceconquest.engine.ecology.WildResourceStock> wildResourceStocks,
        List<AsteroidMiningBase> asteroidMiningBases,
        List<PowerGridState> powerGrids,
        List<IndustrialFacility> industrialFacilities,
        Map<String, String> facilityMarketHubIds,
        List<FacilityExpansionProject> expansionProjects,
        List<OrbitalStation> orbitalStations,
        List<SpaceElevator> spaceElevators,
        List<ConstructionDeploymentProject> constructionProjects,
        List<SleeperAgent> sleeperAgents,
        List<EspionageOperation> espionageOperations,
        List<PirateBase> pirateBases,
        List<GeoengineeringProject> terraformingProjects,
        List<Megastructure> megastructures,
        GalacticCommunity galacticCommunity,
        List<TradeRoute> tradeRoutes,
        List<FogOfWarState> fogOfWarStates,
        List<SystemEconomy> systemEconomies,
        List<CourierShip> courierShips,
        List<PlanetaryBalanceSheet> planetaryBalanceSheets,
        List<ImperialBalanceSheet> imperialBalanceSheets,
        List<HouseholdAccount> householdAccounts,
        List<MarketAccount> marketAccounts,
        List<IndustryAccount> industryAccounts,
        List<CorporateTaxAccount> corporateTaxAccounts,
        Map<String, Double> launchUsageKg,
        List<LaunchServiceActivity> launchActivities,
        List<WarDeclarationRecord> warDeclarations,
        List<DiplomaticProposal> diplomaticProposals,
        List<FleetEngagementRecord> fleetEngagements,
        List<ApplicationOptimization> applicationOptimizations,
        com.spaceconquest.engine.combat.AuxiliaryForces auxiliaryForces,
        List<com.spaceconquest.engine.ship.FleetServiceEvent> fleetServiceEvents,
        List<com.spaceconquest.engine.technology.ResearchEvent> researchHistory,
        com.spaceconquest.engine.ship.ShipyardLedger shipyardLedger,
        com.spaceconquest.engine.ship.ShipMiningState shipMiningState,
        com.spaceconquest.engine.economy.BusinessLedger businessLedger,
        List<com.spaceconquest.engine.logistics.SupplyDevelopmentPlan> supplyDevelopmentPlans,
        List<com.spaceconquest.engine.industry.SurveyTeam> surveyTeams,
        com.spaceconquest.engine.technology.DevelopmentKnowledge developmentKnowledge,
        List<com.spaceconquest.engine.ship.IndependentShip> independentShips,
        List<com.spaceconquest.engine.ship.ShipSalvageOrder> shipSalvageOrders,
        List<com.spaceconquest.engine.technology.ResearchInsight> researchInsights,
        List<com.spaceconquest.engine.governance.EmpirePolicySetting> empirePolicySettings,
        List<com.spaceconquest.engine.logistics.OrbitalFreightOrder> orbitalFreightOrders,
        List<com.spaceconquest.engine.ship.StationServiceOrder> stationServiceOrders,
        Map<String, String> corporateMilitaryShipbuildingLicenses,
        com.spaceconquest.engine.economy.FinancialDebtLedger financialDebtLedger
) {
    public GameState {
        if (developmentKnowledge == null) developmentKnowledge = com.spaceconquest.engine.technology.DevelopmentKnowledge.empty();
        supplyDevelopmentPlans = immutableList(supplyDevelopmentPlans);
        independentShips = immutableList(independentShips);
        shipSalvageOrders = immutableList(shipSalvageOrders);
        researchInsights = immutableList(researchInsights);
        empirePolicySettings = immutableList(empirePolicySettings);
        orbitalFreightOrders = immutableList(orbitalFreightOrders);
        stationServiceOrders = immutableList(stationServiceOrders);
        corporateMilitaryShipbuildingLicenses = immutableMap(corporateMilitaryShipbuildingLicenses);
        if (financialDebtLedger == null) financialDebtLedger = com.spaceconquest.engine.economy.FinancialDebtLedger.empty();
        validateStationServiceOrders(stationServiceOrders);
        surveyTeams = immutableList(surveyTeams);
        if (businessLedger == null) businessLedger = com.spaceconquest.engine.economy.BusinessLedger.empty();
        solarSystems = immutableList(solarSystems);
        empires = immutableList(empires);
        com.spaceconquest.engine.governance.EmpirePolicyCatalog.validateSettings(empirePolicySettings,
                empires.stream().map(Empire::id).collect(java.util.stream.Collectors.toSet()));
        corporations = immutableList(corporations);
        commercialHubs = immutableList(commercialHubs);
        shadowSyndicates = immutableList(shadowSyndicates);
        diplomaticRelations = immutableList(diplomaticRelations);
        systemGovernors = immutableList(systemGovernors);
        researchProjects = immutableList(researchProjects);
        technologyExchangeRoutes = immutableList(technologyExchangeRoutes);
        shipDesigns = immutableList(shipDesigns);
        shipConstructionOrders = immutableList(shipConstructionOrders);
        fleets = immutableList(fleets);
        passengerManifests = immutableList(passengerManifests);
        geologicalDeposits = geologicalDeposits == null ? List.of() : List.copyOf(geologicalDeposits);
        wildResourceStocks = immutableList(wildResourceStocks);
        var wildStockIds = wildResourceStocks.stream().map(com.spaceconquest.engine.ecology.WildResourceStock::id)
                .collect(java.util.stream.Collectors.toSet());
        if (wildStockIds.size() != wildResourceStocks.size())
            throw new IllegalArgumentException("Duplicate renewable wild resource stock id");
        asteroidMiningBases = immutableList(asteroidMiningBases);
        powerGrids = immutableList(powerGrids);
        industrialFacilities = immutableList(industrialFacilities);
        var marketAssignments = new LinkedHashMap<String, String>();
        if (facilityMarketHubIds != null) marketAssignments.putAll(facilityMarketHubIds);
        var facilityIds = industrialFacilities.stream().map(IndustrialFacility::id)
                .collect(java.util.stream.Collectors.toSet());
        marketAssignments.keySet().retainAll(facilityIds);
        for (var facility : industrialFacilities) if (!marketAssignments.containsKey(facility.id())) {
            commercialHubs.stream().filter(hub -> facility.planetId().equals(hub.entityId())).findFirst()
                    .ifPresent(hub -> marketAssignments.put(facility.id(), hub.id()));
        }
        facilityMarketHubIds = Collections.unmodifiableMap(marketAssignments);
        expansionProjects = immutableList(expansionProjects);
        orbitalStations = immutableList(orbitalStations);
        spaceElevators = immutableList(spaceElevators);
        constructionProjects = immutableList(constructionProjects);
        sleeperAgents = immutableList(sleeperAgents);
        espionageOperations = immutableList(espionageOperations);
        pirateBases = immutableList(pirateBases);
        terraformingProjects = immutableList(terraformingProjects);
        megastructures = immutableList(megastructures);
        tradeRoutes = immutableList(tradeRoutes);
        fogOfWarStates = immutableList(fogOfWarStates);
        systemEconomies = immutableList(systemEconomies);
        courierShips = immutableList(courierShips);
        planetaryBalanceSheets = immutableList(planetaryBalanceSheets);
        imperialBalanceSheets = immutableList(imperialBalanceSheets);
        householdAccounts = immutableList(householdAccounts);
        marketAccounts = immutableList(marketAccounts);
        industryAccounts = immutableList(industryAccounts);
        corporateTaxAccounts = immutableList(corporateTaxAccounts);
        launchUsageKg = PhysicalUnitRounding.kilograms(launchUsageKg);
        launchActivities = immutableList(launchActivities);
        warDeclarations = immutableList(warDeclarations);
        diplomaticProposals = immutableList(diplomaticProposals);
        fleetEngagements = immutableList(fleetEngagements);
        applicationOptimizations = immutableList(applicationOptimizations);
        fleetServiceEvents = immutableList(fleetServiceEvents);
        researchHistory = immutableList(researchHistory);
        if (shipyardLedger == null) shipyardLedger = com.spaceconquest.engine.ship.ShipyardLedger.empty();
        if (shipMiningState == null) shipMiningState = com.spaceconquest.engine.ship.ShipMiningState.empty();
        if (auxiliaryForces == null) auxiliaryForces = com.spaceconquest.engine.combat.AuxiliaryForces.empty();
    }

    private static <T> List<T> immutableList(List<T> values) {
        return values == null ? List.of() : List.copyOf(values);
    }

    private static void validateStationServiceOrders(
            List<com.spaceconquest.engine.ship.StationServiceOrder> orders) {
        var orderIds = new java.util.HashSet<String>();
        var shipIds = new java.util.HashSet<String>();
        for (var order : orders) {
            if (!orderIds.add(order.id()))
                throw new IllegalArgumentException("Duplicate station service order id: " + order.id());
            if (!shipIds.add(order.shipId()))
                throw new IllegalArgumentException("Ship already has a station service order: " + order.shipId());
        }
    }

    private static <K, V> Map<K, V> immutableMap(Map<K, V> values) {
        return values == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    public GameState() {
        this(new Builder());
    }

    private GameState(Builder builder) {
        this(
                builder.turn, builder.status, builder.solarSystems, builder.empires,
                builder.corporations, builder.commercialHubs, builder.shadowSyndicates, builder.diplomaticRelations,
                builder.systemGovernors, builder.researchProjects, builder.technologyExchangeRoutes, builder.shipDesigns,
                builder.shipConstructionOrders, builder.fleets, builder.passengerManifests,
                builder.geologicalDeposits, builder.wildResourceStocks, builder.asteroidMiningBases, builder.powerGrids, builder.industrialFacilities,
                builder.facilityMarketHubIds,
                builder.expansionProjects, builder.orbitalStations, builder.spaceElevators, builder.constructionProjects,
                builder.sleeperAgents, builder.espionageOperations, builder.pirateBases, builder.terraformingProjects,
                builder.megastructures, builder.galacticCommunity, builder.tradeRoutes, builder.fogOfWarStates,
                builder.systemEconomies, builder.courierShips, builder.planetaryBalanceSheets, builder.imperialBalanceSheets,
                builder.householdAccounts, builder.marketAccounts, builder.industryAccounts,
                builder.corporateTaxAccounts, builder.launchUsageKg, builder.launchActivities,
                builder.warDeclarations, builder.diplomaticProposals, builder.fleetEngagements,
                builder.applicationOptimizations, builder.auxiliaryForces, builder.fleetServiceEvents, builder.researchHistory, builder.shipyardLedger, builder.shipMiningState, builder.businessLedger, builder.supplyDevelopmentPlans, builder.surveyTeams, builder.developmentKnowledge, builder.independentShips, builder.shipSalvageOrders, builder.researchInsights, builder.empirePolicySettings, builder.orbitalFreightOrders, builder.stationServiceOrders, builder.corporateMilitaryShipbuildingLicenses, builder.financialDebtLedger
        );
    }

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        return new Builder(this);
    }

    public static final class Builder {
        private long turn;
        private String status = "INITIALIZING";
        private List<SolarSystem> solarSystems;
        private List<Empire> empires;
        private List<Corporation> corporations;
        private List<CommercialHub> commercialHubs;
        private List<ShadowSyndicate> shadowSyndicates;
        private List<DiplomaticRelation> diplomaticRelations;
        private List<SystemGovernor> systemGovernors;
        private List<ResearchProject> researchProjects;
        private List<TechnologyExchangeRoute> technologyExchangeRoutes;
        private List<ShipDesign> shipDesigns;
        private List<ShipConstructionOrder> shipConstructionOrders;
        private List<Fleet> fleets;
        private List<PassengerManifest> passengerManifests;
        private List<GeologicalDeposit> geologicalDeposits;
        private List<com.spaceconquest.engine.ecology.WildResourceStock> wildResourceStocks;
        private List<AsteroidMiningBase> asteroidMiningBases;
        private List<PowerGridState> powerGrids;
        private List<IndustrialFacility> industrialFacilities;
        private Map<String, String> facilityMarketHubIds;
        private List<FacilityExpansionProject> expansionProjects;
        private List<OrbitalStation> orbitalStations;
        private List<SpaceElevator> spaceElevators;
        private List<ConstructionDeploymentProject> constructionProjects;
        private List<SleeperAgent> sleeperAgents;
        private List<EspionageOperation> espionageOperations;
        private List<PirateBase> pirateBases;
        private List<GeoengineeringProject> terraformingProjects;
        private List<Megastructure> megastructures;
        private GalacticCommunity galacticCommunity;
        private List<TradeRoute> tradeRoutes;
        private List<FogOfWarState> fogOfWarStates;
        private List<SystemEconomy> systemEconomies;
        private List<CourierShip> courierShips;
        private List<PlanetaryBalanceSheet> planetaryBalanceSheets;
        private List<ImperialBalanceSheet> imperialBalanceSheets;
        private List<HouseholdAccount> householdAccounts;
        private List<MarketAccount> marketAccounts;
        private List<IndustryAccount> industryAccounts;
        private List<CorporateTaxAccount> corporateTaxAccounts;
        private Map<String, Double> launchUsageKg;
        private List<LaunchServiceActivity> launchActivities;
        private List<WarDeclarationRecord> warDeclarations;
        private List<DiplomaticProposal> diplomaticProposals;
        private List<FleetEngagementRecord> fleetEngagements;
        private List<ApplicationOptimization> applicationOptimizations;
        private com.spaceconquest.engine.combat.AuxiliaryForces auxiliaryForces;
        private List<com.spaceconquest.engine.ship.FleetServiceEvent> fleetServiceEvents;
        private List<com.spaceconquest.engine.technology.ResearchEvent> researchHistory;
        private com.spaceconquest.engine.ship.ShipyardLedger shipyardLedger;
        private com.spaceconquest.engine.economy.BusinessLedger businessLedger;
        private List<com.spaceconquest.engine.logistics.SupplyDevelopmentPlan> supplyDevelopmentPlans;
        private List<com.spaceconquest.engine.industry.SurveyTeam> surveyTeams;
        private com.spaceconquest.engine.technology.DevelopmentKnowledge developmentKnowledge;
        private com.spaceconquest.engine.ship.ShipMiningState shipMiningState;
        private List<com.spaceconquest.engine.ship.IndependentShip> independentShips;
        private List<com.spaceconquest.engine.ship.ShipSalvageOrder> shipSalvageOrders;
        private List<com.spaceconquest.engine.logistics.OrbitalFreightOrder> orbitalFreightOrders;
        private List<com.spaceconquest.engine.ship.StationServiceOrder> stationServiceOrders;
        private Map<String, String> corporateMilitaryShipbuildingLicenses;
        private com.spaceconquest.engine.economy.FinancialDebtLedger financialDebtLedger;
        private List<com.spaceconquest.engine.technology.ResearchInsight> researchInsights;
        private List<com.spaceconquest.engine.governance.EmpirePolicySetting> empirePolicySettings;

        public Builder() {}

        private Builder(GameState state) {
            this.turn = state.turn();
            this.status = state.status();
            this.solarSystems = state.solarSystems();
            this.empires = state.empires();
            this.corporations = state.corporations();
            this.commercialHubs = state.commercialHubs();
            this.shadowSyndicates = state.shadowSyndicates();
            this.diplomaticRelations = state.diplomaticRelations();
            this.systemGovernors = state.systemGovernors();
            this.researchProjects = state.researchProjects();
            this.technologyExchangeRoutes = state.technologyExchangeRoutes();
            this.shipDesigns = state.shipDesigns();
            this.shipConstructionOrders = state.shipConstructionOrders();
            this.fleets = state.fleets();
            this.independentShips = state.independentShips();
            this.shipSalvageOrders = state.shipSalvageOrders();
            this.orbitalFreightOrders = state.orbitalFreightOrders();
            this.stationServiceOrders = state.stationServiceOrders();
            this.corporateMilitaryShipbuildingLicenses = state.corporateMilitaryShipbuildingLicenses();
            this.financialDebtLedger = state.financialDebtLedger();
            this.researchInsights = state.researchInsights();
            this.empirePolicySettings = state.empirePolicySettings();
            this.passengerManifests = state.passengerManifests();
            this.geologicalDeposits = state.geologicalDeposits();
            this.wildResourceStocks = state.wildResourceStocks();
            this.asteroidMiningBases = state.asteroidMiningBases();
            this.powerGrids = state.powerGrids();
            this.industrialFacilities = state.industrialFacilities();
            this.facilityMarketHubIds = state.facilityMarketHubIds();
            this.expansionProjects = state.expansionProjects();
            this.orbitalStations = state.orbitalStations();
            this.spaceElevators = state.spaceElevators();
            this.constructionProjects = state.constructionProjects();
            this.sleeperAgents = state.sleeperAgents();
            this.espionageOperations = state.espionageOperations();
            this.pirateBases = state.pirateBases();
            this.terraformingProjects = state.terraformingProjects();
            this.megastructures = state.megastructures();
            this.galacticCommunity = state.galacticCommunity();
            this.tradeRoutes = state.tradeRoutes();
            this.fogOfWarStates = state.fogOfWarStates();
            this.systemEconomies = state.systemEconomies();
            this.courierShips = state.courierShips();
            this.planetaryBalanceSheets = state.planetaryBalanceSheets();
            this.imperialBalanceSheets = state.imperialBalanceSheets();
            this.householdAccounts = state.householdAccounts();
            this.marketAccounts = state.marketAccounts();
            this.industryAccounts = state.industryAccounts();
            this.corporateTaxAccounts = state.corporateTaxAccounts();
            this.launchUsageKg = state.launchUsageKg();
            this.launchActivities = state.launchActivities();
            this.warDeclarations = state.warDeclarations();
            this.diplomaticProposals = state.diplomaticProposals();
            this.fleetEngagements = state.fleetEngagements();
            this.applicationOptimizations = state.applicationOptimizations();
            this.auxiliaryForces = state.auxiliaryForces();
            this.fleetServiceEvents = state.fleetServiceEvents();
            this.researchHistory = state.researchHistory();
            this.shipyardLedger = state.shipyardLedger();
            this.businessLedger = state.businessLedger();
            this.supplyDevelopmentPlans = state.supplyDevelopmentPlans();
            this.surveyTeams = state.surveyTeams();
            this.developmentKnowledge = state.developmentKnowledge();
            this.shipMiningState = state.shipMiningState();
        }

        public Builder turn(long value) { this.turn = value; return this; }
        public Builder status(String value) { this.status = value; return this; }
        public Builder solarSystems(List<SolarSystem> value) { this.solarSystems = value; return this; }
        public Builder empires(List<Empire> value) { this.empires = value; return this; }
        public Builder corporations(List<Corporation> value) { this.corporations = value; return this; }
        public Builder commercialHubs(List<CommercialHub> value) { this.commercialHubs = value; return this; }
        public Builder shadowSyndicates(List<ShadowSyndicate> value) { this.shadowSyndicates = value; return this; }
        public Builder diplomaticRelations(List<DiplomaticRelation> value) { this.diplomaticRelations = value; return this; }
        public Builder systemGovernors(List<SystemGovernor> value) { this.systemGovernors = value; return this; }
        public Builder researchProjects(List<ResearchProject> value) { this.researchProjects = value; return this; }
        public Builder technologyExchangeRoutes(List<TechnologyExchangeRoute> value) { this.technologyExchangeRoutes = value; return this; }
        public Builder shipDesigns(List<ShipDesign> value) { this.shipDesigns = value; return this; }
        public Builder shipConstructionOrders(List<ShipConstructionOrder> value) { this.shipConstructionOrders = value; return this; }
        public Builder fleets(List<Fleet> value) { this.fleets = value; return this; }
        public Builder independentShips(List<com.spaceconquest.engine.ship.IndependentShip> value) { this.independentShips = value; return this; }
        public Builder shipSalvageOrders(List<com.spaceconquest.engine.ship.ShipSalvageOrder> value) { this.shipSalvageOrders = value; return this; }
        public Builder orbitalFreightOrders(List<com.spaceconquest.engine.logistics.OrbitalFreightOrder> value) { this.orbitalFreightOrders = value; return this; }
        public Builder stationServiceOrders(List<com.spaceconquest.engine.ship.StationServiceOrder> value) { this.stationServiceOrders = value; return this; }
        public Builder corporateMilitaryShipbuildingLicenses(Map<String, String> value) { this.corporateMilitaryShipbuildingLicenses = value; return this; }
        public Builder financialDebtLedger(com.spaceconquest.engine.economy.FinancialDebtLedger value) { this.financialDebtLedger = value; return this; }
        public Builder researchInsights(List<com.spaceconquest.engine.technology.ResearchInsight> value) { this.researchInsights = value; return this; }
        public Builder empirePolicySettings(List<com.spaceconquest.engine.governance.EmpirePolicySetting> value) { this.empirePolicySettings = value; return this; }
        public Builder passengerManifests(List<PassengerManifest> value) { this.passengerManifests = value; return this; }
        public Builder geologicalDeposits(List<GeologicalDeposit> value) { this.geologicalDeposits = value; return this; }
        public Builder wildResourceStocks(List<com.spaceconquest.engine.ecology.WildResourceStock> value) { this.wildResourceStocks = value; return this; }
        public Builder asteroidMiningBases(List<AsteroidMiningBase> value) { this.asteroidMiningBases = value; return this; }
        public Builder powerGrids(List<PowerGridState> value) { this.powerGrids = value; return this; }
        public Builder industrialFacilities(List<IndustrialFacility> value) { this.industrialFacilities = value; return this; }
        public Builder facilityMarketHubIds(Map<String, String> value) { this.facilityMarketHubIds = value; return this; }
        public Builder expansionProjects(List<FacilityExpansionProject> value) { this.expansionProjects = value; return this; }
        public Builder orbitalStations(List<OrbitalStation> value) { this.orbitalStations = value; return this; }
        public Builder spaceElevators(List<SpaceElevator> value) { this.spaceElevators = value; return this; }
        public Builder constructionProjects(List<ConstructionDeploymentProject> value) { this.constructionProjects = value; return this; }
        public Builder sleeperAgents(List<SleeperAgent> value) { this.sleeperAgents = value; return this; }
        public Builder espionageOperations(List<EspionageOperation> value) { this.espionageOperations = value; return this; }
        public Builder pirateBases(List<PirateBase> value) { this.pirateBases = value; return this; }
        public Builder terraformingProjects(List<GeoengineeringProject> value) { this.terraformingProjects = value; return this; }
        public Builder megastructures(List<Megastructure> value) { this.megastructures = value; return this; }
        public Builder galacticCommunity(GalacticCommunity value) { this.galacticCommunity = value; return this; }
        public Builder tradeRoutes(List<TradeRoute> value) { this.tradeRoutes = value; return this; }
        public Builder fogOfWarStates(List<FogOfWarState> value) { this.fogOfWarStates = value; return this; }
        public Builder systemEconomies(List<SystemEconomy> value) { this.systemEconomies = value; return this; }
        public Builder courierShips(List<CourierShip> value) { this.courierShips = value; return this; }
        public Builder planetaryBalanceSheets(List<PlanetaryBalanceSheet> value) { this.planetaryBalanceSheets = value; return this; }
        public Builder imperialBalanceSheets(List<ImperialBalanceSheet> value) { this.imperialBalanceSheets = value; return this; }
        public Builder householdAccounts(List<HouseholdAccount> value) { this.householdAccounts = value; return this; }
        public Builder marketAccounts(List<MarketAccount> value) { this.marketAccounts = value; return this; }
        public Builder industryAccounts(List<IndustryAccount> value) { this.industryAccounts = value; return this; }
        public Builder corporateTaxAccounts(List<CorporateTaxAccount> value) { this.corporateTaxAccounts = value; return this; }
        public Builder launchUsageKg(Map<String, Double> value) { this.launchUsageKg = value; return this; }
        public Builder launchActivities(List<LaunchServiceActivity> value) { this.launchActivities = value; return this; }
        public Builder warDeclarations(List<WarDeclarationRecord> value) { this.warDeclarations = value; return this; }
        public Builder diplomaticProposals(List<DiplomaticProposal> value) { this.diplomaticProposals = value; return this; }
        public Builder fleetEngagements(List<FleetEngagementRecord> value) { this.fleetEngagements = value; return this; }
        public Builder applicationOptimizations(List<ApplicationOptimization> value) { this.applicationOptimizations = value; return this; }
        public Builder auxiliaryForces(com.spaceconquest.engine.combat.AuxiliaryForces value) { this.auxiliaryForces = value; return this; }
        public Builder fleetServiceEvents(List<com.spaceconquest.engine.ship.FleetServiceEvent> value) { this.fleetServiceEvents = value; return this; }
        public Builder researchHistory(List<com.spaceconquest.engine.technology.ResearchEvent> value) { this.researchHistory = value; return this; }

        public Builder shipMiningState(com.spaceconquest.engine.ship.ShipMiningState value) { this.shipMiningState = value; return this; }
        public Builder shipyardLedger(com.spaceconquest.engine.ship.ShipyardLedger value) { this.shipyardLedger = value; return this; }
        public Builder surveyTeams(List<com.spaceconquest.engine.industry.SurveyTeam> value) { this.surveyTeams = value; return this; }
        public Builder developmentKnowledge(com.spaceconquest.engine.technology.DevelopmentKnowledge value) { this.developmentKnowledge = value; return this; }
        public Builder supplyDevelopmentPlans(List<com.spaceconquest.engine.logistics.SupplyDevelopmentPlan> value) { this.supplyDevelopmentPlans = value; return this; }
        public Builder businessLedger(com.spaceconquest.engine.economy.BusinessLedger value) { this.businessLedger = value; return this; }
        public GameState build() {
            return new GameState(this);
        }
    }

    public GameState withTurn(long value) {
        return toBuilder().turn(value).build();
    }

    public GameState withStatus(String value) {
        return toBuilder().status(value).build();
    }

    public GameState withSolarSystems(List<SolarSystem> value) {
        return toBuilder().solarSystems(value).build();
    }

    public GameState withEmpires(List<Empire> value) {
        return toBuilder().empires(value).build();
    }

    public GameState withCorporations(List<Corporation> value) {
        return toBuilder().corporations(value).build();
    }

    public GameState withCommercialHubs(List<CommercialHub> value) {
        return toBuilder().commercialHubs(value).build();
    }

    public GameState withShadowSyndicates(List<ShadowSyndicate> value) {
        return toBuilder().shadowSyndicates(value).build();
    }

    public GameState withDiplomaticRelations(List<DiplomaticRelation> value) {
        return toBuilder().diplomaticRelations(value).build();
    }

    public GameState withSystemGovernors(List<SystemGovernor> value) {
        return toBuilder().systemGovernors(value).build();
    }

    public GameState withResearchProjects(List<ResearchProject> value) {
        return toBuilder().researchProjects(value).build();
    }

    public GameState withResearchInsights(List<com.spaceconquest.engine.technology.ResearchInsight> value) {
        return toBuilder().researchInsights(value).build();
    }

    public GameState withEmpirePolicySettings(List<com.spaceconquest.engine.governance.EmpirePolicySetting> value) {
        return toBuilder().empirePolicySettings(value).build();
    }

    public GameState withTechnologyExchangeRoutes(List<TechnologyExchangeRoute> value) {
        return toBuilder().technologyExchangeRoutes(value).build();
    }

    public GameState withShipDesigns(List<ShipDesign> value) {
        return toBuilder().shipDesigns(value).build();
    }

    public GameState withShipConstructionOrders(List<ShipConstructionOrder> value) {
        return toBuilder().shipConstructionOrders(value).build();
    }

    public GameState withFleets(List<Fleet> value) {
        return toBuilder().fleets(value).build();
    }

    public GameState withIndependentShips(List<com.spaceconquest.engine.ship.IndependentShip> value) {
        return toBuilder().independentShips(value).build();
    }

    public GameState withShipSalvageOrders(List<com.spaceconquest.engine.ship.ShipSalvageOrder> value) {
        return toBuilder().shipSalvageOrders(value).build();
    }
    public GameState withOrbitalFreightOrders(List<com.spaceconquest.engine.logistics.OrbitalFreightOrder> value) {
        return toBuilder().orbitalFreightOrders(value).build();
    }

    public GameState withStationServiceOrders(List<com.spaceconquest.engine.ship.StationServiceOrder> value) {
        return toBuilder().stationServiceOrders(value).build();
    }

    public GameState withApplicationOptimizations(List<ApplicationOptimization> value) {
        return toBuilder().applicationOptimizations(value).build();
    }

    public GameState withGeologicalDeposits(List<GeologicalDeposit> value) {
        return toBuilder().geologicalDeposits(value).build();
    }

    public GameState withPowerGrids(List<PowerGridState> value) {
        return toBuilder().powerGrids(value).build();
    }

    public GameState withIndustrialFacilities(List<IndustrialFacility> value) {
        return toBuilder().industrialFacilities(value).build();
    }

    public GameState withExpansionProjects(List<FacilityExpansionProject> value) {
        return toBuilder().expansionProjects(value).build();
    }

    public GameState withOrbitalStations(List<OrbitalStation> value) {
        return toBuilder().orbitalStations(value).build();
    }

    public GameState withSpaceElevators(List<SpaceElevator> value) {
        return toBuilder().spaceElevators(value).build();
    }

    public GameState withConstructionProjects(List<ConstructionDeploymentProject> value) {
        return toBuilder().constructionProjects(value).build();
    }

    public GameState withSleeperAgents(List<SleeperAgent> value) {
        return toBuilder().sleeperAgents(value).build();
    }

    public GameState withEspionageOperations(List<EspionageOperation> value) {
        return toBuilder().espionageOperations(value).build();
    }

    public GameState withPirateBases(List<PirateBase> value) {
        return toBuilder().pirateBases(value).build();
    }

    public GameState withTerraformingProjects(List<GeoengineeringProject> value) {
        return toBuilder().terraformingProjects(value).build();
    }

    public GameState withMegastructures(List<Megastructure> value) {
        return toBuilder().megastructures(value).build();
    }

    public GameState withGalacticCommunity(GalacticCommunity value) {
        return toBuilder().galacticCommunity(value).build();
    }

    public GameState withTradeRoutes(List<TradeRoute> value) {
        return toBuilder().tradeRoutes(value).build();
    }

    public GameState withFogOfWarStates(List<FogOfWarState> value) {
        return toBuilder().fogOfWarStates(value).build();
    }

    public GameState withSystemEconomies(List<SystemEconomy> value) {
        return toBuilder().systemEconomies(value).build();
    }

    public GameState withCourierShips(List<CourierShip> value) {
        return toBuilder().courierShips(value).build();
    }

    public GameState withPlanetaryBalanceSheets(List<PlanetaryBalanceSheet> value) {
        return toBuilder().planetaryBalanceSheets(value).build();
    }

    public GameState withImperialBalanceSheets(List<ImperialBalanceSheet> value) {
        return toBuilder().imperialBalanceSheets(value).build();
    }

    public GameState withHouseholdAccounts(List<HouseholdAccount> value) {
        return toBuilder().householdAccounts(value).build();
    }

    public GameState withMarketAccounts(List<MarketAccount> value) {
        return toBuilder().marketAccounts(value).build();
    }

    public GameState withIndustryAccounts(List<IndustryAccount> value) {
        return toBuilder().industryAccounts(value).build();
    }

    public GameState withCorporateTaxAccounts(List<CorporateTaxAccount> value) {
        return toBuilder().corporateTaxAccounts(value).build();
    }

    public List<AtmosphericComposition> atmosphericCompositions() {
        return solarSystems.stream()
                .flatMap(system -> system.planets().stream())
                .map(planet -> {
                    boolean breathable = PopulationProcessor.hasAmbientBreathableOxygen(planet.atmosphere());
                    Map<String, Double> gasRatios = breathable
                            ? Map.of("oxygen_gas", 0.21, "nitrogen_gas", 0.78, "carbon_dioxide", 0.01)
                            : Map.of("nitrogen_gas", 0.60, "carbon_dioxide", 0.30, "toxic_aerosols", 0.10);
                    return new AtmosphericComposition(planet.id(), gasRatios,
                            breathable ? 1.0 : 0.4, breathable ? 288.0 : 220.0,
                            1.0, 10.0,
                            breathable ? AtmosphericComposition.BIOME_BREATHABLE_TERRESTRIAL
                                    : AtmosphericComposition.BIOME_BARREN,
                            breathable);
                })
                .toList();
    }
}
