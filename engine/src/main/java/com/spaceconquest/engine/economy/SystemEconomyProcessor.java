package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.scenario.SocietalEconomicOwnershipPolicy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Simulates turn-based system economic public sector spending, efficiency indices,
 * dynamic employee quotas, happiness modifiers, and accumulated militia investments.
 */
public class SystemEconomyProcessor {
    private static final HealthWorkforcePolicy HEALTH_WORKFORCE_POLICY = HealthWorkforcePolicy.load();
    private static final PublicSectorStaffingPolicy STAFFING = PublicSectorStaffingPolicy.load();
    private static final SocietalEconomicOwnershipPolicy OWNERSHIP = SocietalEconomicOwnershipPolicy.load();

    public static final double MILITIA_INVESTMENT_DECAY = 0.95;
    public static final double STANDARD_MILITIA_INVESTMENT_CAP = 10000.0;

    /**
     * Calculates dynamic militia conscription efficiency (0.30 to 0.90) from accumulated militia investment.
     *
     * @param accumulatedMilitiaInvestment historical militia funding with decay
     * @return militia combat power factor (0.30 to 0.90)
     */
    public double calculateMilitiaCombatEfficiency(double accumulatedMilitiaInvestment) {
        double ratio = Math.clamp(accumulatedMilitiaInvestment / STANDARD_MILITIA_INVESTMENT_CAP,
                0.0, 1.0);
        return 0.30 + (ratio * 0.60);
    }

    /**
     * Updates a single system economy snapshot for a turn.
     *
     * @param current current system economy record
     * @param systemPopulation total population in the system
     * @param isHiveMind whether the empire is a Hive Mind (immune to currency, fixed 1.0 baseline)
     * @return updated system economy record
     */
    public SystemEconomy processSystemEconomy(SystemEconomy current, long systemPopulation, boolean isHiveMind) {
        return processSystemEconomy(current, systemPopulation, -1L, isHiveMind);
    }

    /**
     * Updates a single system economy snapshot for a turn, incorporating bureaucrat fragment availability.
     *
     * @param current              current system economy record
     * @param systemPopulation     total population in the system
     * @param availableBureaucrats available bureaucrat cohort fragment headcount (-1 for unconstrained baseline)
     * @param isHiveMind           whether the empire is a Hive Mind (immune to currency, fixed 1.0 baseline)
     * @return updated system economy record
     */
    public SystemEconomy processSystemEconomy(
            SystemEconomy current,
            long systemPopulation,
            long availableBureaucrats,
            boolean isHiveMind
    ) {
        return processSystemEconomy(current, systemPopulation, availableBureaucrats, isHiveMind, 1.0);
    }

    /** Applies the societal public-service share to public infrastructure engineering positions. */
    public SystemEconomy processSystemEconomy(
            SystemEconomy current,
            long systemPopulation,
            long availableBureaucrats,
            boolean isHiveMind,
            double publicServiceDeliveryShare
    ) {
        if (current == null) {
            return null;
        }
        if (!Double.isFinite(publicServiceDeliveryShare) || publicServiceDeliveryShare < 0
                || publicServiceDeliveryShare > 1) {
            throw new IllegalArgumentException("Invalid public-service delivery share");
        }

        if (isHiveMind) {
            return new SystemEconomy(
                    current.systemId(),
                    current.empireId(),
                    0.20, 0.20, 0.20, 0.20, 0.20,
                    0.0,
                    5000.0,
                    1.0, 1.0, 1.0, 1.0, 1.0,
                    staff(systemPopulation, WorkforceSkillPolicy.teacherTargetPerResident()),
                    staff(systemPopulation, WorkforceSkillPolicy.scientistTargetPerResident()),
                    staff(systemPopulation, STAFFING.policePerResident()),
                    staff(systemPopulation, HEALTH_WORKFORCE_POLICY.requiredWorkersPerResident()),
                    staff(systemPopulation, STAFFING.engineersPerResident()), staff(systemPopulation, STAFFING.techniciansPerResident()),
                    staff(systemPopulation, STAFFING.soldiersPerResident()), staff(systemPopulation, STAFFING.recruitableSoldiersPerResident()),
                    current.taxRate(),
                    current.empireContributionRate(), 0.0,
                    current.householdServiceRequirementShare(), current.welfareAllocation(),
                    current.publicServicesAllocation(), current.publicTransportShare(), current.transportBiofuelShare()
            ).withPersonalTaxRates(current.taxRate(), current.middleTaxRate(), current.highTaxRate());
        }

        double totalBudget = current.budgetAtPopulation(systemPopulation);
        double eduIndex = current.educationAllocation();
        double lawIndex = current.lawAndOrderAllocation();
        double healthIndex = current.healthAndWelfareAllocation();
        double infraIndex = current.infrastructureAllocation();
        double militiaIndex = current.planetaryMilitiasAllocation();
        double adminEfficiency = PublicAdministrationCapacity.efficiencyMultiplier(availableBureaucrats,
                PublicAdministrationCapacity.targetWorkers(systemPopulation, current));
        eduIndex *= adminEfficiency;
        lawIndex *= adminEfficiency;
        healthIndex *= adminEfficiency;
        infraIndex *= adminEfficiency;
        militiaIndex *= adminEfficiency;

        double turnMilitiaSpending = current.sectorBudgetAtPopulation(systemPopulation, "militia");
        double updatedMilitiaInvestment = (current.accumulatedMilitiaInvestment() * MILITIA_INVESTMENT_DECAY) + turnMilitiaSpending;

        long teachers = staff(systemPopulation, WorkforceSkillPolicy.teacherTargetPerResident() * eduIndex);
        long scientists = staff(systemPopulation, WorkforceSkillPolicy.scientistTargetPerResident() * eduIndex);
        long police = staff(systemPopulation, STAFFING.policePerResident() * lawIndex);
        long medicalWorkers = staff(systemPopulation,
                HEALTH_WORKFORCE_POLICY.requiredWorkersPerResident() * healthIndex);
        long engineers = staff(systemPopulation,
                STAFFING.engineersPerResident() * infraIndex * publicServiceDeliveryShare);
        long technicians = staff(systemPopulation,
                STAFFING.techniciansPerResident() * infraIndex * publicServiceDeliveryShare);
        long soldiers = staff(systemPopulation, STAFFING.soldiersPerResident() * militiaIndex);
        long recruitable = staff(systemPopulation, STAFFING.recruitableSoldiersPerResident() * militiaIndex);
        double taxRate = current.taxRate();

        return new SystemEconomy(
                current.systemId(),
                current.empireId(),
                current.educationAllocation(),
                current.lawAndOrderAllocation(),
                current.healthAndWelfareAllocation(),
                current.infrastructureAllocation(),
                current.planetaryMilitiasAllocation(),
                totalBudget,
                updatedMilitiaInvestment,
                eduIndex,
                lawIndex,
                healthIndex,
                infraIndex,
                militiaIndex,
                teachers,
                scientists,
                police,
                medicalWorkers,
                engineers,
                technicians,
                soldiers,
                recruitable,
                taxRate,
                current.middleTaxRate(),
                current.highTaxRate(),
                current.empireContributionRate(), systemPopulation <= 0 ? 0.0 : totalBudget / systemPopulation,
                current.householdServiceRequirementShare(), current.welfareAllocation(),
                current.publicServicesAllocation(), current.publicTransportShare(), current.transportBiofuelShare()
        );
    }

    private long staff(long population, double share) {
        return Math.max(0, Math.round(Math.max(0, population) * share));
    }

    /**
     * Computes the net happiness modifier generated by the 5 public sectors in a solar system.
     *
     * @param economy system economy record
     * @return net happiness modifier (e.g. +0.05 per well-funded sector, negative for austerity)
     */
    public double calculateHappinessModifier(SystemEconomy economy) {
        if (economy == null) return 0.0;
        double sum = (economy.educationLevel() - 1.0)
                + (economy.lawAndOrderLevel() - 1.0)
                + (economy.healthAndWelfareLevel() - 1.0)
                + (economy.infrastructureLevel() - 1.0)
                + (economy.planetaryMilitiaLevel() - 1.0);
        return sum * 0.05;
    }

    /**
     * Processes all system economies in the current game state.
     *
     * @param state simulation game state
     * @return result containing updated system economies and unchanged empire treasuries;
     * municipal accounting settles the public budget and transfers later in the turn
     */
    public SystemEconomyTurnResult processSystemEconomies(GameState state) {
        if (state == null) {
            return new SystemEconomyTurnResult(List.of(), Map.of(), List.of());
        }

        Map<String, Long> systemPopulations = new HashMap<>();
        for (SolarSystem sys : state.solarSystems()) {
            long total = 0;
            if (sys.planets() != null) {
                for (Planet p : sys.planets()) {
                    total += population(p.populations());
                    if (p.moons() != null) {
                        for (Moon m : p.moons()) {
                            total += population(m.populations());
                        }
                    }
                }
            }
            if (sys.asteroidBelts() != null) {
                for (var belt : sys.asteroidBelts()) total += population(belt.populations());
            }
            systemPopulations.put(sys.id(), total);
        }
        for (var station : state.orbitalStations())
            systemPopulations.merge(station.systemId(), population(station.populations()), Long::sum);

        Map<String, Empire> empireMap = new HashMap<>();
        for (Empire emp : state.empires()) {
            empireMap.put(emp.id(), emp);
        }
        Map<SystemEmpireKey, Long> bureaucratsBySystem = new HashMap<>();
        Map<SystemEmpireKey, Boolean> householdRecordsBySystem = new HashMap<>();
        for (var account : state.householdAccounts()) {
            SystemEmpireKey key = new SystemEmpireKey(account.systemId(), account.empireId());
            householdRecordsBySystem.put(key, true);
            if ("bureaucrat".equals(account.professionId()) && account.employment() != null) {
                bureaucratsBySystem.merge(key, account.employment().publicWorkers(), Long::sum);
            }
        }

        List<SystemEconomy> updatedEconomies = new ArrayList<>();
        Map<String, Double> happinessBySystem = new HashMap<>();

        for (SystemEconomy economy : state.systemEconomies()) {
            long pop = systemPopulations.getOrDefault(economy.systemId(), 0L);
            Empire emp = empireMap.get(economy.empireId());
            boolean isHiveMind = emp != null && ("Hive Mind".equalsIgnoreCase(emp.societyStructure()) || "Hive mind".equalsIgnoreCase(emp.societyStructure()));
            double publicServiceShare = emp == null ? 1.0
                    : OWNERSHIP.forSociety(emp.societyStructure()).publicServiceDeliveryShare();

            SystemEmpireKey key = new SystemEmpireKey(economy.systemId(), economy.empireId());
            long availableBureaucrats = householdRecordsBySystem.containsKey(key)
                    ? bureaucratsBySystem.getOrDefault(key, 0L) : -1L;
            SystemEconomy updated = processSystemEconomy(economy, pop, availableBureaucrats, isHiveMind,
                    publicServiceShare);
            if (!isHiveMind) updated = updated.withCurrentBudget(state);
            if (!isHiveMind) updated = updated.withAccumulatedMilitiaInvestment(
                    economy.accumulatedMilitiaInvestment() * MILITIA_INVESTMENT_DECAY
                    + Math.max(0, updated.sectorBudget(state, "militia"))
                    * PublicServiceDelivery.systemFactor(state, updated, "militia"));
            updatedEconomies.add(updated);

            happinessBySystem.put(updated.systemId(), calculateHappinessModifier(PublicServiceDelivery.forSystem(state, updated)));
        }
        return new SystemEconomyTurnResult(updatedEconomies, happinessBySystem, state.empires());
    }

    private long population(List<Population> populations) {
        return populations == null ? 0 : populations.stream().mapToLong(Population::totalCount).sum();
    }

    private record SystemEmpireKey(String systemId, String empireId) {}

    public record SystemEconomyTurnResult(
            List<SystemEconomy> updatedEconomies,
            Map<String, Double> happinessModifiersBySystem,
            List<Empire> updatedEmpires
    ) {}
}
