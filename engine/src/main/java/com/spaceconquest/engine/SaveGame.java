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
import com.spaceconquest.engine.terraforming.GeoengineeringProject;

import java.util.List;
import java.util.Map;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;

/**
 * A complete snapshot of a game session, as written to and read from a save file.
 */
public record SaveGame(
        int version,
        String savedAt,
        int gameSpeed,
        String gameTime,
        String campaignStartTime,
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
    public static final int CURRENT_VERSION = 6;

    public SaveGame {
        if (developmentKnowledge == null) developmentKnowledge = com.spaceconquest.engine.technology.DevelopmentKnowledge.empty();
        supplyDevelopmentPlans = supplyDevelopmentPlans == null ? List.of() : List.copyOf(supplyDevelopmentPlans);
        surveyTeams = surveyTeams == null ? List.of() : List.copyOf(surveyTeams);
        independentShips = independentShips == null ? List.of() : List.copyOf(independentShips);
        shipSalvageOrders = shipSalvageOrders == null ? List.of() : List.copyOf(shipSalvageOrders);
        researchInsights = researchInsights == null ? List.of() : List.copyOf(researchInsights);
        empirePolicySettings = empirePolicySettings == null ? List.of() : List.copyOf(empirePolicySettings);
        orbitalFreightOrders = orbitalFreightOrders == null ? List.of() : List.copyOf(orbitalFreightOrders);
        stationServiceOrders = stationServiceOrders == null ? List.of() : List.copyOf(stationServiceOrders);
        if (financialDebtLedger == null) financialDebtLedger = com.spaceconquest.engine.economy.FinancialDebtLedger.empty();
        if (corporateMilitaryShipbuildingLicenses == null) corporateMilitaryShipbuildingLicenses = Map.of();
        facilityMarketHubIds = facilityMarketHubIds == null ? Map.of() : Map.copyOf(facilityMarketHubIds);
        if (businessLedger == null) businessLedger = com.spaceconquest.engine.economy.BusinessLedger.empty();
        if (version != CURRENT_VERSION) throw new IllegalArgumentException("Unsupported save format version: " + version);
        if (solarSystems == null) solarSystems = List.of();
        if (empires == null) empires = List.of();
        if (corporations == null) corporations = List.of();
        if (commercialHubs == null) commercialHubs = List.of();
        if (shadowSyndicates == null) shadowSyndicates = List.of();
        if (diplomaticRelations == null) diplomaticRelations = List.of();
        if (systemGovernors == null) systemGovernors = List.of();
        if (researchProjects == null) researchProjects = List.of();
        if (technologyExchangeRoutes == null) technologyExchangeRoutes = List.of();
        if (shipDesigns == null) shipDesigns = List.of();
        if (shipConstructionOrders == null) shipConstructionOrders = List.of();
        if (fleets == null) fleets = List.of();
        if (passengerManifests == null) passengerManifests = List.of();
        if (geologicalDeposits == null) geologicalDeposits = List.of();
        if (wildResourceStocks == null) wildResourceStocks = List.of();
        if (asteroidMiningBases == null) asteroidMiningBases = List.of();
        if (powerGrids == null) powerGrids = List.of();
        if (industrialFacilities == null) industrialFacilities = List.of();
        if (expansionProjects == null) expansionProjects = List.of();
        if (orbitalStations == null) orbitalStations = List.of();
        if (spaceElevators == null) spaceElevators = List.of();
        if (constructionProjects == null) constructionProjects = List.of();
        if (sleeperAgents == null) sleeperAgents = List.of();
        if (espionageOperations == null) espionageOperations = List.of();
        if (pirateBases == null) pirateBases = List.of();
        if (terraformingProjects == null) terraformingProjects = List.of();
        if (megastructures == null) megastructures = List.of();
        if (tradeRoutes == null) tradeRoutes = List.of();
        if (fogOfWarStates == null) fogOfWarStates = List.of();
        if (systemEconomies == null) systemEconomies = List.of();
        if (courierShips == null) courierShips = List.of();
        if (planetaryBalanceSheets == null) planetaryBalanceSheets = List.of();
        if (imperialBalanceSheets == null) imperialBalanceSheets = List.of();
        if (householdAccounts == null) householdAccounts = List.of();
        if (marketAccounts == null) marketAccounts = List.of();
        if (industryAccounts == null) industryAccounts = List.of();
        if (corporateTaxAccounts == null) corporateTaxAccounts = List.of();
        launchUsageKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(launchUsageKg);
        if (launchActivities == null) launchActivities = List.of();
        if (warDeclarations == null) warDeclarations = List.of();
        if (diplomaticProposals == null) diplomaticProposals = List.of();
        if (fleetEngagements == null) fleetEngagements = List.of();
        if (applicationOptimizations == null) applicationOptimizations = List.of();
        fleetServiceEvents = fleetServiceEvents == null ? List.of() : List.copyOf(fleetServiceEvents);
        researchHistory = researchHistory == null ? List.of() : List.copyOf(researchHistory);
        if (shipyardLedger == null) shipyardLedger = com.spaceconquest.engine.ship.ShipyardLedger.empty();
        if (shipMiningState == null) shipMiningState = com.spaceconquest.engine.ship.ShipMiningState.empty();
        if (auxiliaryForces == null) auxiliaryForces = com.spaceconquest.engine.combat.AuxiliaryForces.empty();
        com.spaceconquest.engine.governance.EmpirePolicyCatalog.validateSettings(empirePolicySettings,
                empires.stream().map(Empire::id).collect(java.util.stream.Collectors.toSet()));
    }

    public static SaveGame fromGameState(GameState state, String savedAt, int gameSpeed, String gameTime) {
        return fromGameState(state, savedAt, gameSpeed, gameTime, GameClock.START_TIME.toString());
    }

    public static SaveGame fromGameState(GameState state, String savedAt, int gameSpeed,
                                         String gameTime, String campaignStartTime) {
        return new SaveGame(
                CURRENT_VERSION, savedAt, gameSpeed, gameTime, campaignStartTime,
                state.solarSystems(), state.empires(), state.corporations(), state.commercialHubs(),
                state.shadowSyndicates(), state.diplomaticRelations(), state.systemGovernors(), state.researchProjects(),
                state.technologyExchangeRoutes(), state.shipDesigns(), state.shipConstructionOrders(),
                state.fleets(), state.passengerManifests(), state.geologicalDeposits(), state.wildResourceStocks(), state.asteroidMiningBases(),
                state.powerGrids(), state.industrialFacilities(), state.facilityMarketHubIds(), state.expansionProjects(), state.orbitalStations(),
                state.spaceElevators(), state.constructionProjects(), state.sleeperAgents(), state.espionageOperations(),
                state.pirateBases(), state.terraformingProjects(), state.megastructures(), state.galacticCommunity(),
                state.tradeRoutes(), state.fogOfWarStates(), state.systemEconomies(), state.courierShips(),
                state.planetaryBalanceSheets(), state.imperialBalanceSheets(),
                state.householdAccounts(), state.marketAccounts(), state.industryAccounts(),
                state.corporateTaxAccounts(), state.launchUsageKg(), state.launchActivities(),
                state.warDeclarations(), state.diplomaticProposals(),
                state.fleetEngagements(), state.applicationOptimizations(), state.auxiliaryForces(), state.fleetServiceEvents(), state.researchHistory(), state.shipyardLedger(), state.shipMiningState(), state.businessLedger(), state.supplyDevelopmentPlans(), state.surveyTeams(), state.developmentKnowledge(), state.independentShips(), state.shipSalvageOrders(), state.researchInsights(), state.empirePolicySettings(), state.orbitalFreightOrders(), state.stationServiceOrders(), state.corporateMilitaryShipbuildingLicenses(), state.financialDebtLedger()
        );
    }

    public LocalDateTime resolvedCampaignStartTime() {
        if (campaignStartTime != null) {
            try {
                return LocalDateTime.parse(campaignStartTime);
            } catch (DateTimeParseException ignored) {
                // Missing or damaged optional metadata uses the current campaign calendar.
            }
        }
        return GameClock.START_TIME;
    }

    public GameState toGameState(long turn, String status) {
        return new GameState(
                turn, status, solarSystems, empires,
                corporations, commercialHubs, shadowSyndicates, diplomaticRelations,
                systemGovernors, researchProjects, technologyExchangeRoutes,
                shipDesigns,
                shipConstructionOrders,
                fleets, passengerManifests, geologicalDeposits, wildResourceStocks, asteroidMiningBases, powerGrids, industrialFacilities,
                facilityMarketHubIds,
                expansionProjects, orbitalStations, spaceElevators, constructionProjects,
                sleeperAgents, espionageOperations, pirateBases, terraformingProjects,
                megastructures, galacticCommunity, tradeRoutes, fogOfWarStates,
                systemEconomies, courierShips, planetaryBalanceSheets, imperialBalanceSheets,
                householdAccounts, marketAccounts, industryAccounts, corporateTaxAccounts,
                launchUsageKg, launchActivities, warDeclarations, diplomaticProposals,
                fleetEngagements, applicationOptimizations, auxiliaryForces, fleetServiceEvents, researchHistory, shipyardLedger, shipMiningState, businessLedger, supplyDevelopmentPlans, surveyTeams, developmentKnowledge, independentShips, shipSalvageOrders, researchInsights, empirePolicySettings, orbitalFreightOrders, stationServiceOrders, corporateMilitaryShipbuildingLicenses, financialDebtLedger
        );
    }
}
