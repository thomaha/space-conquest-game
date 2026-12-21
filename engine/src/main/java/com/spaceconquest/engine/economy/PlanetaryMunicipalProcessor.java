package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.CourierShip;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.MinistryAssignment;
import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.Profession;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.FacilityPayroll;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.PowerGridState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Simulates authoritative turn-based municipal finances across all colonized celestial bodies.
 * Computes localized revenues, operating expenditures, liquid reserves, outstanding debt,
 * central subsidies and currency courier dispatches.
 */
public class PlanetaryMunicipalProcessor {

    public static final String TECH_SUBSPACE_BANKING = "tech_subspace_banking";

    /** Creates truthful zero-day accounts without charging the public budget before turn one. */
    public List<PlanetaryBalanceSheet> createOpeningBalanceSheets(GameState state) {
        return createOpeningBalanceSheets(state, null);
    }

    public List<PlanetaryBalanceSheet> createOpeningBalanceSheets(GameState state, GameStartScenario scenario) {
        List<PlanetaryBalanceSheet> opening = new ArrayList<>();
        for (SolarSystem system : state.solarSystems()) {
            Empire empire = findSystemEmpire(system.id(), state.empires());
            if (empire == null) continue;
            for (Planet planet : system.planets()) {
                if (countPopulation(planet.populations()) > 0) {
                    opening.add(PlanetaryBalanceSheet.createEmpty(planet.id(), system.id(), empire.id()));
                }
                for (Moon moon : planet.moons()) {
                    if (countPopulation(moon.populations()) > 0) {
                        opening.add(PlanetaryBalanceSheet.createEmpty(moon.id(), system.id(), empire.id()));
                    }
                }
            }
            for (var belt : system.asteroidBelts()) {
                if (countPopulation(belt.populations()) > 0)
                    opening.add(PlanetaryBalanceSheet.createEmpty(belt.id(), system.id(), empire.id()));
            }
            for (var station : state.orbitalStations()) {
                if (system.id().equals(station.systemId()) && countPopulation(station.populations()) > 0)
                    opening.add(PlanetaryBalanceSheet.createEmpty(station.id(), system.id(), empire.id()));
            }
        }
        return MunicipalLegacyAssetSeeder.seed(state, opening, scenario);
    }

    /**
     * Executes the municipal finance pass for the provided game state snapshot.
     *
     * @param state simulation game state
     * @return municipal turn result containing balance sheets, dispatched couriers, and updated empires
     */
    public MunicipalTurnResult processMunicipalFinances(GameState state) {
        return processMunicipalFinances(state, Map.of(), Map.of(), Map.of(), Map.of(), Map.of(),
                Map.of(), Map.of(), Map.of());
    }

    public MunicipalTurnResult processMunicipalFinances(GameState state,
            HouseholdEconomyProcessor.TurnResult households) {
        return processMunicipalFinances(state, households.incomeTaxByBody(),
                households.grossWagesByBody(), households.publicWagesByBody(),
                households.welfareByBody(), publicHealthWagesByBody(households),
                Map.of(), households.infrastructureWagesBySystem(), Map.of());
    }

    public MunicipalTurnResult processMunicipalFinances(GameState state,
            HouseholdEconomyProcessor.TurnResult households, Map<String, Double> corporateTaxByBody) {
        return processMunicipalFinances(state, households, corporateTaxByBody, Map.of());
    }

    public MunicipalTurnResult processMunicipalFinances(GameState state,
            HouseholdEconomyProcessor.TurnResult households, Map<String, Double> corporateTaxByBody,
            Map<String, Double> systemProceedsByBody) {
        return processMunicipalFinances(state, households.incomeTaxByBody(),
                households.grossWagesByBody(), households.publicWagesByBody(),
                households.welfareByBody(), publicHealthWagesByBody(households), corporateTaxByBody,
                households.infrastructureWagesBySystem(), systemProceedsByBody);
    }

    private Map<String, Double> publicHealthWagesByBody(HouseholdEconomyProcessor.TurnResult households) {
        Map<String, Double> wages = new HashMap<>();
        for (HouseholdAccount account : households.householdAccounts()) {
            if ("medical_worker".equals(account.professionId())) {
                wages.merge(account.bodyId(), account.employment().publicWorkers()
                        * Profession.getBaseWageForProfession("medical_worker"), Double::sum);
            }
        }
        return wages;
    }

    private MunicipalTurnResult processMunicipalFinances(GameState state,
            Map<String, Double> incomeTaxByBody, Map<String, Double> grossWagesByBody,
            Map<String, Double> publicWagesByBody, Map<String, Double> welfareByBody,
            Map<String, Double> publicHealthWagesByBody, Map<String, Double> corporateTaxByBody,
            Map<String, Double> infrastructureWagesBySystem, Map<String, Double> systemProceedsByBody) {
        if (state == null) {
            return new MunicipalTurnResult(List.of(), List.of(), List.of(), Map.of(), List.of(), Map.of());
        }

        Map<String, PlanetaryBalanceSheet> previousSheetMap = buildPreviousSheetMap(state.planetaryBalanceSheets());
        Map<String, SystemEconomy> systemEconomyMap = buildSystemEconomyMap(state.systemEconomies());
        Map<String, Double> treasuryDeltas = new HashMap<>();
        Map<String, IndustryAccount> industryAccounts = new HashMap<>();
        for (IndustryAccount account : state.industryAccounts()) industryAccounts.put(account.facilityId(), account);
        Map<String, Double> freightRatesByBody = FactoryFreightPolicy.ratesByBody(state);

        List<PlanetaryBalanceSheet> balanceSheets = new ArrayList<>();
        List<CourierShip> dispatchedCouriers = new ArrayList<>();

        for (SolarSystem sys : state.solarSystems()) {
            Empire systemEmpire = findSystemEmpire(sys.id(), state.empires());
            if (systemEmpire == null) continue;

            boolean isHiveMind = isHiveMindSociety(systemEmpire);
            SystemEconomy sysEconomy = systemEconomyMap.get(sys.id());
            if (sysEconomy != null && !systemEmpire.id().equals(sysEconomy.empireId())) {
                sysEconomy = null;
            }
            double financeMinistrySynergy = calculateFinanceMinistrySynergy(systemEmpire);

            long totalSystemPopulation = calculateSystemPopulation(sys, state);
            double systemBudget = sysEconomy == null ? 0.0 : Math.max(0.0, sysEconomy.budget(state));
            double infraCoverage = sysEconomy == null ? 1.0 : sysEconomy.infrastructureAllocation();
            double remainingPublicBudget = sysEconomy == null ? 0.0
                    : Math.max(0.0, systemBudget - publicWagesForSystem(sys, state, publicWagesByBody)
                    - infrastructureUpkeepForSystem(sys, state) * infraCoverage);
            Map<String, Double> publicIndustrySubsidiesByBody = new HashMap<>();
            if (sysEconomy != null && !isHiveMind && totalSystemPopulation > 0) {
                double available = Math.min(remainingPublicBudget,
                        Math.max(0.0, sysEconomy.sectorBudget(state, "infrastructure")
                                - infrastructureWagesBySystem.getOrDefault(sys.id(), 0.0)));
                double industrySubsidy = subsidizePublicIndustry(sys, systemEmpire.id(), state.industrialFacilities(),
                        industryAccounts, available, state, freightRatesByBody, publicIndustrySubsidiesByBody);
                remainingPublicBudget = Math.max(0.0, remainingPublicBudget - industrySubsidy);
            }
            double systemSubsidy = isHiveMind || totalSystemPopulation <= 0 ? 0.0
                    : reserveSystemSubsidy(systemEmpire, sysEconomy, state, totalSystemPopulation, treasuryDeltas);

            for (Planet planet : sys.planets()) {
                long planetPop = countPopulation(planet.populations());
                if (planetPop > 0) {
                    processBodyFinances(
                            planet.id(), sys.id(), systemEmpire, isHiveMind, planetPop, totalSystemPopulation,
                            financeMinistrySynergy,
                            sysEconomy, systemSubsidy, remainingPublicBudget,
                            publicIndustrySubsidiesByBody.getOrDefault(planet.id(), 0.0),
                            state, previousSheetMap, treasuryDeltas, balanceSheets,
                            dispatchedCouriers, incomeTaxByBody, grossWagesByBody, publicWagesByBody,
                            welfareByBody, publicHealthWagesByBody, corporateTaxByBody, systemProceedsByBody
                    );
                }

                if (planet.moons() != null) {
                    for (Moon moon : planet.moons()) {
                        long moonPop = countPopulation(moon.populations());
                        if (moonPop > 0) {
                            processBodyFinances(
                                    moon.id(), sys.id(), systemEmpire, isHiveMind, moonPop, totalSystemPopulation,
                                    financeMinistrySynergy,
                                    sysEconomy, systemSubsidy, remainingPublicBudget,
                                    publicIndustrySubsidiesByBody.getOrDefault(moon.id(), 0.0),
                                    state, previousSheetMap, treasuryDeltas, balanceSheets,
                                    dispatchedCouriers, incomeTaxByBody, grossWagesByBody, publicWagesByBody,
                                    welfareByBody, publicHealthWagesByBody, corporateTaxByBody, systemProceedsByBody
                            );
                        }
                    }
                }
            }
            processStationAndBeltFinances(sys, state, systemEmpire, isHiveMind, totalSystemPopulation,
                    financeMinistrySynergy, sysEconomy, systemSubsidy, remainingPublicBudget,
                    publicIndustrySubsidiesByBody, previousSheetMap,
                    treasuryDeltas, balanceSheets, dispatchedCouriers, incomeTaxByBody, grossWagesByBody,
                    publicWagesByBody, welfareByBody, publicHealthWagesByBody, corporateTaxByBody, systemProceedsByBody);
        }

        Set<String> processedBodies = new HashSet<>();
        for (PlanetaryBalanceSheet sheet : balanceSheets) processedBodies.add(sheet.planetId());
        for (PlanetaryBalanceSheet previous : state.planetaryBalanceSheets()) {
            if ((previous.outstandingDebtCredits() > 0 || previous.uncollectedLocalCredits() > 0 || previous.municipalMaterials().hasAssets())
                    && !processedBodies.contains(previous.planetId())) {
                balanceSheets.add(previous);
            }
        }

        List<Empire> updatedEmpires = applyTreasuryDeltas(state.empires(), treasuryDeltas);
        Map<String, Double> newImperialDebt = new HashMap<>();
        for (Empire empire : state.empires()) {
            double closingPosition = empire.treasuryCredits() + treasuryDeltas.getOrDefault(empire.id(), 0.0);
            if (closingPosition < 0.0) newImperialDebt.put(empire.id(), -closingPosition);
        }
        PublicServicePayments payments = publicServicePayments(balanceSheets, state);
        return new MunicipalTurnResult(balanceSheets, dispatchedCouriers, updatedEmpires,
                newImperialDebt, List.copyOf(industryAccounts.values()),
                payments.serviceByBody(), payments.transportByBody());
    }

    private PublicServicePayments publicServicePayments(List<PlanetaryBalanceSheet> sheets, GameState state) {
        ServiceSectorPolicy policy = ServiceSectorPolicy.load();
        Map<String, Double> electricityPrices = com.spaceconquest.engine.industry.GridSupplyPricing.postedTariffs(state);
        Set<String> planetarySurfaceBodies = PlanetaryTransportPolicy.planetarySurfaceBodyIds(state.solarSystems());
        Map<String, Long> populationByBody = new HashMap<>();
        Map<String, SystemEconomy> economiesBySystem = buildSystemEconomyMap(state.systemEconomies());
        for (SolarSystem system : state.solarSystems()) {
            for (Planet planet : system.planets()) {
                populationByBody.put(planet.id(), countPopulation(planet.populations()));
                for (Moon moon : planet.moons())
                    populationByBody.put(moon.id(), countPopulation(moon.populations()));
            }
            for (var belt : system.asteroidBelts())
                populationByBody.put(belt.id(), countPopulation(belt.populations()));
            for (var station : state.orbitalStations()) {
                if (system.id().equals(station.systemId()))
                    populationByBody.put(station.id(), countPopulation(station.populations()));
            }
        }
        Map<String, Double> payments = new TreeMap<>();
        Map<String, Double> transportPayments = new TreeMap<>();
        for (PlanetaryBalanceSheet sheet : sheets) {
            long population = populationByBody.getOrDefault(sheet.planetId(), 0L);
            SystemEconomy economy = economiesBySystem.get(sheet.systemId());
            double householdShare = economy == null ? policy.householdServiceRequirementShare()
                    : economy.householdServiceRequirementShare();
            double requirement = PublicSectorBudgetRequirements.residentPublicServiceRequirement(state,
                    sheet.planetId(), population, householdShare)
                    * (economy == null ? 1.0 : economy.publicServicesAllocation());
            if (economy != null) requirement += PublicSectorBudgetRequirements
                    .publicSectorServiceSupportNeed(state, sheet.planetId(), sheet.systemId(),
                            sheet.empireId(), economy);
            double serviceFunding = Math.max(0.0, sheet.publicSectorFundingCredits()
                    - sheet.publicIndustrySubsidiesCredits());
            double transportRequirement = planetarySurfaceBodies.contains(sheet.planetId())
                    ? population * PlanetaryTransportPolicy.fullTransportCostPerResidentDay(
                    sheet.planetId(), state.commercialHubs(), PlanetaryTransportPolicy.biofuelShare(state,
                            sheet.planetId()), electricityPrices.getOrDefault(sheet.planetId(), 0.0))
                    * PlanetaryTransportPolicy.effectivePublicTransportShare(state, sheet.planetId()) : 0.0;
            double transportPayment = Math.min(transportRequirement, serviceFunding);
            double payment = Math.min(requirement, serviceFunding - transportPayment);
            if (payment > 0) payments.put(sheet.planetId(), payment);
            if (transportPayment > 0) transportPayments.put(sheet.planetId(), transportPayment);
        }
        return new PublicServicePayments(Map.copyOf(payments), Map.copyOf(transportPayments));
    }

    private record PublicServicePayments(Map<String, Double> serviceByBody,
                                        Map<String, Double> transportByBody) {}

    private void processStationAndBeltFinances(SolarSystem system, GameState state, Empire empire,
            boolean hiveMind, long systemPopulation, double financeSynergy, SystemEconomy economy,
            double systemSubsidy, double remainingPublicBudget,
            Map<String, Double> publicIndustrySubsidiesByBody,
            Map<String, PlanetaryBalanceSheet> previousSheets, Map<String, Double> treasuryDeltas,
            List<PlanetaryBalanceSheet> balanceSheets, List<CourierShip> couriers,
            Map<String, Double> incomeTaxes, Map<String, Double> grossWages,
            Map<String, Double> publicWages, Map<String, Double> welfare,
            Map<String, Double> healthWages, Map<String, Double> corporateTaxes,
            Map<String, Double> systemProceedsByBody) {
        for (var belt : system.asteroidBelts()) {
            long population = countPopulation(belt.populations());
            if (population > 0) processBodyFinances(belt.id(), system.id(), empire, hiveMind, population,
                    systemPopulation, financeSynergy, economy, systemSubsidy, remainingPublicBudget,
                    publicIndustrySubsidiesByBody.getOrDefault(belt.id(), 0.0), state,
                    previousSheets, treasuryDeltas, balanceSheets, couriers, incomeTaxes, grossWages,
                    publicWages, welfare, healthWages, corporateTaxes, systemProceedsByBody);
        }
        for (var station : state.orbitalStations()) {
            if (!system.id().equals(station.systemId())) continue;
            long population = countPopulation(station.populations());
            if (population > 0) processBodyFinances(station.id(), system.id(), empire, hiveMind, population,
                    systemPopulation, financeSynergy, economy, systemSubsidy, remainingPublicBudget,
                    publicIndustrySubsidiesByBody.getOrDefault(station.id(), 0.0), state,
                    previousSheets, treasuryDeltas, balanceSheets, couriers, incomeTaxes, grossWages,
                    publicWages, welfare, healthWages, corporateTaxes, systemProceedsByBody);
        }
    }

    private double subsidizePublicIndustry(SolarSystem system, String empireId,
                                         List<IndustrialFacility> facilities,
                                         Map<String, IndustryAccount> accounts, double available, GameState state,
                                         Map<String, Double> freightRatesByBody,
                                         Map<String, Double> subsidyByBody) {
        if (available <= 0.0) return 0.0;
        Set<String> bodyIds = new HashSet<>();
        for (Planet planet : system.planets()) {
            bodyIds.add(planet.id());
            for (Moon moon : planet.moons()) bodyIds.add(moon.id());
        }
        system.asteroidBelts().forEach(belt -> bodyIds.add(belt.id()));
        state.orbitalStations().stream().filter(station -> system.id().equals(station.systemId()))
                .forEach(station -> bodyIds.add(station.id()));
        Map<String, Double> requests = new HashMap<>();
        for (IndustrialFacility facility : facilities) {
            if (!bodyIds.contains(facility.planetId()) || !empireId.equals(facility.ownerEntityId())
                    || !IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) continue;
            IndustryAccount account = accounts.get(facility.id());
            if (account == null || !account.publicSubsidyEnabled()) continue;
            double nextPayroll = FacilityPayroll.dailyCostCredits(facility, facility.allocatedWorkers());
            double request = Math.max(Math.max(0.0, -account.realizedResultCredits()),
                    Math.max(0.0, nextPayroll - account.operatingCashCredits()));
            request = Math.max(request, PublicIndustryFunding.request(state, facility, account, freightRatesByBody));
            if (request > 0.0) requests.put(facility.id(), request);
        }
        double requested = requests.values().stream().mapToDouble(Double::doubleValue).sum();
        double fraction = requested <= 0.0 ? 0.0 : Math.clamp(available / requested, 0.0, 1.0);
        double paid = 0.0;
        Map<String, IndustrialFacility> facilitiesById = new HashMap<>();
        for (IndustrialFacility facility : facilities) facilitiesById.put(facility.id(), facility);
        for (var request : new TreeMap<>(requests).entrySet()) {
            double subsidy = request.getValue() * fraction;
            accounts.put(request.getKey(), accounts.get(request.getKey()).withSubsidy(subsidy));
            IndustrialFacility facility = facilitiesById.get(request.getKey());
            if (facility != null) subsidyByBody.merge(facility.planetId(), subsidy, Double::sum);
            paid += subsidy;
        }
        return paid;
    }

    private void processBodyFinances(
            String bodyId,
            String systemId,
            Empire empire,
            boolean isHiveMind,
            long bodyPopulation,
            long systemPopulation,
            double financeMinistrySynergy,
            SystemEconomy sysEconomy,
            double systemSubsidy,
            double remainingPublicBudget,
            double publicIndustrySubsidy,
            GameState state,
            Map<String, PlanetaryBalanceSheet> previousSheetMap,
            Map<String, Double> treasuryDeltas,
            List<PlanetaryBalanceSheet> balanceSheets,
            List<CourierShip> dispatchedCouriers,
            Map<String, Double> incomeTaxByBody,
            Map<String, Double> grossWagesByBody,
            Map<String, Double> publicWagesByBody,
            Map<String, Double> welfareByBody,
            Map<String, Double> publicHealthWagesByBody,
            Map<String, Double> corporateTaxByBody,
            Map<String, Double> systemProceedsByBody
    ) {
        if (isHiveMind) {
            PlanetaryBalanceSheet previous = previousSheetMap.get(bodyId);
            double debt = previous != null ? previous.outstandingDebtCredits() : 0.0;
            balanceSheets.add(PlanetaryBalanceSheet.createEmpty(bodyId, systemId, empire.id())
                    .withUncollectedLocalCredits(previous == null ? 0.0 : previous.uncollectedLocalCredits())
                    .withOutstandingDebt(debt).withMunicipalMaterials(previous == null ? MunicipalMaterials.empty() : previous.municipalMaterials(), 0));
            return;
        }

        double previousUncollected = 0.0;
        double previousDebt = 0.0;
        PlanetaryBalanceSheet prev = previousSheetMap.get(bodyId);
        if (prev != null) {
            previousUncollected = prev.uncollectedLocalCredits();
            previousDebt = prev.outstandingDebtCredits();
        }

        // Revenues
        double totalCitizenWages = grossWagesByBody.getOrDefault(bodyId, 0.0);
        double incomeTax = incomeTaxByBody.getOrDefault(bodyId, 0.0);

        double corporateValue = calculateCorporateProductionValue(bodyId, state);
        double serviceValue = calculateServiceProductionValue(bodyId, state);
        double corporateTax = corporateTaxByBody.getOrDefault(bodyId, 0.0);
        double systemOwnedAssetProceeds = systemProceedsByBody.getOrDefault(bodyId, 0.0);

        double dockingFees = calculateDockingFees(bodyId, state.commercialHubs(), financeMinistrySynergy);
        double totalRevenue = incomeTax + corporateTax + dockingFees + systemOwnedAssetProceeds;
        double grossProduct = totalCitizenWages + corporateValue + serviceValue + (dockingFees * 5.0);

        // Operating Expenditures
        double stateSalaries = publicWagesByBody.getOrDefault(bodyId, 0.0);
        double facilityMaintenance = 0.0;
        double welfareExpenses = welfareByBody.getOrDefault(bodyId, 0.0);
        double infraCoverage = sysEconomy == null ? 1.0 : sysEconomy.infrastructureAllocation();
        double infraUpkeep = calculateInfrastructureUpkeep(bodyId, state.powerGrids()) * infraCoverage;
        double bodyShare = systemPopulation > 0 ? (double) bodyPopulation / systemPopulation : 0.0;
        double systemBudget = sysEconomy == null ? 0.0 : sysEconomy.budget(state);
        double welfareBudget = sysEconomy == null ? 0.0
                : sysEconomy.sectorBudget(state, "welfare") * bodyShare;
        double unspentWelfareBudget = welfareBudget;
        double availableFunding = Math.max(0.0, remainingPublicBudget * bodyShare);
        double fundedWelfare = Math.min(welfareExpenses, Math.min(unspentWelfareBudget, availableFunding));
        double publicDeliveryFunding = Math.min(availableFunding - fundedWelfare,
                PublicSectorBudgetRequirements.nonPayrollDeliveryNeed(state, bodyId, systemId,
                        empire.id(), bodyPopulation, sysEconomy));
        double publicFunding = publicDeliveryFunding + publicIndustrySubsidy;
        double totalExpenditures = stateSalaries + facilityMaintenance + welfareExpenses + infraUpkeep
                + publicFunding;

        double netBalance = totalRevenue - totalExpenditures;
        double centralSubsidy = systemSubsidy * bodyShare;
        double localPosition = previousUncollected - previousDebt + centralSubsidy + netBalance;
        double uncollected = Math.max(0.0, localPosition);
        double outstandingDebt = Math.max(0.0, -localPosition);
        double requestedContribution = sysEconomy != null
                ? Math.max(0.0, sysEconomy.empireContributionRate()) * systemBudget * bodyShare
                : 0.0;
        double empireTransfer = Math.min(uncollected, requestedContribution);
        uncollected -= empireTransfer;
        dispatchContribution(empireTransfer, bodyId, systemId, empire, treasuryDeltas, dispatchedCouriers);

        PlanetaryBalanceSheet sheet = new PlanetaryBalanceSheet(
                bodyId, systemId, empire.id(),
                grossProduct, incomeTax, corporateTax, dockingFees, totalRevenue,
                stateSalaries, facilityMaintenance, welfareExpenses, infraUpkeep, totalExpenditures,
                netBalance, uncollected, centralSubsidy, publicFunding,
                empireTransfer - centralSubsidy, outstandingDebt,
                prev == null ? MunicipalMaterials.empty() : prev.municipalMaterials(),
                prev == null ? ResidentialHousing.empty() : prev.residentialHousing(), publicIndustrySubsidy);
        balanceSheets.add(sheet);
    }

    private double publicWagesForSystem(SolarSystem system, GameState state, Map<String, Double> wagesByBody) {
        double wages = 0.0;
        for (Planet planet : system.planets()) {
            wages += wagesByBody.getOrDefault(planet.id(), 0.0);
            for (Moon moon : planet.moons()) wages += wagesByBody.getOrDefault(moon.id(), 0.0);
        }
        for (var belt : system.asteroidBelts()) wages += wagesByBody.getOrDefault(belt.id(), 0.0);
        for (var station : state.orbitalStations())
            if (system.id().equals(station.systemId())) wages += wagesByBody.getOrDefault(station.id(), 0.0);
        return wages;
    }

    private double reserveSystemSubsidy(Empire empire, SystemEconomy economy, GameState state, long systemPopulation,
                                        Map<String, Double> treasuryDeltas) {
        if (economy == null || economy.empireContributionRate() >= 0.0) return 0.0;
        double requested = -economy.empireContributionRate() * economy.budget(state);
        double available = Math.max(0.0, empire.treasuryCredits()
                + treasuryDeltas.getOrDefault(empire.id(), 0.0));
        requested = Math.min(requested, available);
        treasuryDeltas.merge(empire.id(), -requested, Double::sum);
        return requested;
    }

    private void dispatchContribution(double credits, String bodyId, String systemId, Empire empire,
                                      Map<String, Double> treasuryDeltas, List<CourierShip> couriers) {
        if (credits <= 0.0) return;
        if (empire.unlockedTechIds() != null && empire.unlockedTechIds().contains(TECH_SUBSPACE_BANKING)) {
            treasuryDeltas.merge(empire.id(), credits, Double::sum);
            return;
        }
        String destination = empire.controlledSystemIds().isEmpty() ? systemId : empire.controlledSystemIds().getFirst();
        couriers.add(new CourierShip("courier_tax_" + bodyId + "_" + java.util.UUID.randomUUID(),
                empire.id(), credits, systemId, destination, 2, false));
    }

    private double calculateCorporateProductionValue(String bodyId, GameState state) {
        double val = 0.0;
        Map<String, IndustrialFacility> facilities = new HashMap<>();
        for (IndustrialFacility facility : state.industrialFacilities()) facilities.put(facility.id(), facility);
        for (IndustryAccount account : state.industryAccounts()) {
            IndustrialFacility facility = facilities.get(account.facilityId());
            if (facility != null && bodyId.equalsIgnoreCase(facility.planetId())
                    && IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())) {
                val += account.salesCredits();
            }
        }
        return val;
    }

    private double calculateServiceProductionValue(String bodyId, GameState state) {
        var deliveryRecord = state.businessLedger().serviceDeliveryByBody().get(bodyId);
        if (deliveryRecord == null || deliveryRecord.lastSettledTurn() != state.turn()) return 0.0;
        var policy = ServiceCategoryPolicy.load();
        if (deliveryRecord.categoryResults().isEmpty())
            return deliveryRecord.deliveredServiceUnits() * ServiceSectorPolicy.load().serviceUnitCostCredits();
        return deliveryRecord.categoryResults().entrySet().stream().mapToDouble(entry -> {
            var category = policy.categories().get(entry.getKey());
            return category == null ? 0.0 : entry.getValue().deliveredUnits() * category.dailyUnitCostCredits();
        }).sum();
    }

    private double calculateDockingFees(String bodyId, List<CommercialHub> hubs, double financeSynergy) {
        if (hubs == null) return 0.0;
        for (CommercialHub h : hubs) {
            if (bodyId.equalsIgnoreCase(h.entityId())) {
                return 150.0 * h.transactionTariffRate() * 10.0 * financeSynergy;
            }
        }
        return 0.0;
    }

    private double calculateInfrastructureUpkeep(String bodyId, List<PowerGridState> grids) {
        if (grids == null) return 50.0;
        for (PowerGridState grid : grids) {
            if (bodyId.equalsIgnoreCase(grid.entityId())) {
                return 50.0 + (grid.batteryCapacityKwh() * 0.01);
            }
        }
        return 50.0;
    }

    private double infrastructureUpkeepForSystem(SolarSystem system, GameState state) {
        double total = 0;
        for (Planet planet : system.planets()) {
            if (countPopulation(planet.populations()) > 0) total += calculateInfrastructureUpkeep(planet.id(), state.powerGrids());
            for (Moon moon : planet.moons()) if (countPopulation(moon.populations()) > 0)
                total += calculateInfrastructureUpkeep(moon.id(), state.powerGrids());
        }
        for (var belt : system.asteroidBelts()) if (countPopulation(belt.populations()) > 0)
            total += calculateInfrastructureUpkeep(belt.id(), state.powerGrids());
        for (var station : state.orbitalStations()) if (system.id().equals(station.systemId())
                && countPopulation(station.populations()) > 0)
            total += calculateInfrastructureUpkeep(station.id(), state.powerGrids());
        return total;
    }

    private double calculateFinanceMinistrySynergy(Empire empire) {
        if (empire.ministries() == null) return 1.0;
        for (MinistryAssignment ma : empire.ministries()) {
            if ("ministry_finance_commerce".equalsIgnoreCase(ma.portfolioId())) {
                return Math.max(1.0, ma.calculatedEfficiencyModifier());
            }
        }
        return 1.0;
    }

    private boolean isHiveMindSociety(Empire empire) {
        if (empire.societyStructure() == null) return false;
        return empire.societyStructure().toLowerCase().contains("hive");
    }

    private long calculateSystemPopulation(SolarSystem sys, GameState state) {
        long pop = 0L;
        if (sys.planets() != null) {
            for (Planet p : sys.planets()) {
                pop += countPopulation(p.populations());
                if (p.moons() != null) {
                    for (Moon m : p.moons()) {
                        pop += countPopulation(m.populations());
                    }
                }
            }
        }
        for (var belt : sys.asteroidBelts()) pop += countPopulation(belt.populations());
        for (var station : state.orbitalStations())
            if (sys.id().equals(station.systemId())) pop += countPopulation(station.populations());
        return pop;
    }

    private long countPopulation(List<Population> populations) {
        if (populations == null) return 0L;
        long total = 0L;
        for (Population p : populations) {
            total += p.totalCount();
        }
        return total;
    }

    private Empire findSystemEmpire(String systemId, List<Empire> empires) {
        if (empires == null) return null;
        for (Empire emp : empires) {
            if (emp.controlledSystemIds() != null && emp.controlledSystemIds().contains(systemId)) {
                return emp;
            }
        }
        return null;
    }

    private Map<String, PlanetaryBalanceSheet> buildPreviousSheetMap(List<PlanetaryBalanceSheet> sheets) {
        Map<String, PlanetaryBalanceSheet> map = new HashMap<>();
        if (sheets != null) {
            for (PlanetaryBalanceSheet s : sheets) {
                map.put(s.planetId(), s);
            }
        }
        return map;
    }

    private Map<String, SystemEconomy> buildSystemEconomyMap(List<SystemEconomy> economies) {
        Map<String, SystemEconomy> map = new HashMap<>();
        if (economies != null) {
            for (SystemEconomy se : economies) {
                map.put(se.systemId(), se);
            }
        }
        return map;
    }

    private List<Empire> applyTreasuryDeltas(List<Empire> originalEmpires, Map<String, Double> treasuryDeltas) {
        if (treasuryDeltas.isEmpty()) {
            return originalEmpires;
        }
        List<Empire> updated = new ArrayList<>();
        for (Empire emp : originalEmpires) {
            double delta = treasuryDeltas.getOrDefault(emp.id(), 0.0);
            if (delta == 0.0) {
                updated.add(emp);
            } else {
                double newTreasury = Math.max(0.0, emp.treasuryCredits() + delta);
                updated.add(new Empire(
                        emp.id(), emp.name(), emp.raceId(), emp.societyStructure(),
                        newTreasury, emp.corporateTaxRate(), emp.controlledSystemIds(),
                        emp.ministries(), emp.systemGovernorAssignments(),
                        emp.unlockedTechIds(), emp.activeShipDesignIds(), emp.corporateInterestExpenseDeductibility()));
            }
        }
        return updated;
    }

    public record MunicipalTurnResult(
            List<PlanetaryBalanceSheet> balanceSheets,
            List<CourierShip> dispatchedCouriers,
            List<Empire> updatedEmpires,
            Map<String, Double> newImperialDebtCredits,
            List<IndustryAccount> industryAccounts,
            Map<String, Double> publicServicePaymentsByBody,
            Map<String, Double> publicTransportPaymentsByBody
    ) {
        public MunicipalTurnResult(List<PlanetaryBalanceSheet> balanceSheets,
                                   List<CourierShip> dispatchedCouriers,
                                   List<Empire> updatedEmpires,
                                   Map<String, Double> newImperialDebtCredits,
                                   List<IndustryAccount> industryAccounts,
                                   Map<String, Double> publicServicePaymentsByBody) {
            this(balanceSheets, dispatchedCouriers, updatedEmpires, newImperialDebtCredits,
                    industryAccounts, publicServicePaymentsByBody, Map.of());
        }
    }
}
