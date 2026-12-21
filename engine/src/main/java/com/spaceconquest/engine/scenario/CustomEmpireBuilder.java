package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MinistryAssignment;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.industry.IndustrialFacility;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Builds validated custom sovereign empires and races from a CustomEmpireProfile.
 */
public class CustomEmpireBuilder {

    public static final int MAX_TRAIT_POINTS = 5;

    public boolean validateProfile(CustomEmpireProfile profile) {
        if (profile == null) return false;
        if (profile.empireId() == null || profile.empireId().trim().isEmpty()) return false;
        if (profile.empireName() == null || profile.empireName().trim().isEmpty()) return false;

        // Validate ethics points
        if (profile.ethics() != null && !profile.ethics().isValid()) {
            return false;
        }

        // Validate trait points
        int pointsSpent = calculateTraitPointsSpent(profile.selectedTraitIds());
        return pointsSpent <= MAX_TRAIT_POINTS;
    }

    public int calculateTraitPointsSpent(List<String> traitIds) {
        if (traitIds == null) return 0;
        int total = 0;
        Map<String, SpeciesTrait> traitMap = getTraitMap();
        for (String id : traitIds) {
            SpeciesTrait t = traitMap.get(id);
            if (t != null) {
                total += t.pointCost();
            }
        }
        return total;
    }

    public Race buildRace(CustomEmpireProfile profile) {
        if (profile == null) profile = CustomEmpireProfile.createDefault();

        double intel = 1.0;
        double strength = 1.0;
        int lifespan = 80;
        int fertileStart = 16;
        int fertileEnd = 50;

        String nutrientType = "Organic";
        String atmosphere = "Oxygen";
        String chem = "Carbon";

        if (CustomEmpireProfile.BIO_SILICON_LITHOVORE.equalsIgnoreCase(profile.biochemicalType())) {
            chem = "Silicon";
            nutrientType = "Rock";
            atmosphere = "Nitrogen";
            intel = 1.1;
            strength = 1.4;
            lifespan = 250;
        } else if (CustomEmpireProfile.BIO_GASEOUS_BREATHER.equalsIgnoreCase(profile.biochemicalType())) {
            chem = "Hydrogen-Methane";
            nutrientType = "Gas";
            atmosphere = "Methane";
            intel = 1.2;
            strength = 0.6;
            lifespan = 120;
        }

        Map<String, SpeciesTrait> traitMap = getTraitMap();
        for (String tId : profile.selectedTraitIds()) {
            SpeciesTrait t = traitMap.get(tId);
            if (t != null) {
                intel += t.researchModifier();
                strength += t.defenseModifier() + (t.productionModifier() * 0.5);
            }
        }

        String society = switch (profile.governmentForm()) {
            case CustomEmpireProfile.GOV_HIVE_MIND -> "Hive mind";
            case CustomEmpireProfile.GOV_AUTOCRACY, CustomEmpireProfile.GOV_CORPORATE_OLIGARCHY -> "Collectivist";
            default -> "Individualist";
        };

        return new Race(
                profile.speciesId(),
                profile.speciesName(),
                "Custom biological phenotype created via imperial species bio-architect.",
                Math.max(0.5, intel),
                Math.max(0.5, strength),
                society,
                profile.optimalGravity(),
                profile.optimalTemperatureKelvin(),
                chem,
                atmosphere,
                fertileStart,
                fertileEnd,
                nutrientType,
                "Diverse",
                lifespan
        );
    }

    public Empire buildEmpire(CustomEmpireProfile profile) {
        if (profile == null) profile = CustomEmpireProfile.createDefault();

        double startingTreasury = 50000.0 + profile.startingTreasuryBonus();
        double corporateTax = switch (profile.governmentForm()) {
            case CustomEmpireProfile.GOV_CORPORATE_OLIGARCHY -> 0.05;
            case CustomEmpireProfile.GOV_AUTOCRACY -> 0.20;
            case CustomEmpireProfile.GOV_HIVE_MIND -> 0.0;
            default -> 0.12;
        };

        String society = switch (profile.governmentForm()) {
            case CustomEmpireProfile.GOV_HIVE_MIND -> "Hive Mind";
            case CustomEmpireProfile.GOV_AUTOCRACY -> "Authoritarian";
            case CustomEmpireProfile.GOV_CORPORATE_OLIGARCHY -> "Corporate Oligarchy";
            default -> "Individualist";
        };

        List<MinistryAssignment> ministries = List.of(
                new MinistryAssignment("portfolio_research", "Dr. " + profile.speciesName() + " Lead", 0.90),
                new MinistryAssignment("portfolio_economy", "Director of Treasury", 0.85),
                new MinistryAssignment("portfolio_defense", "Grand Marshal", 0.90)
        );

        return new Empire(
                profile.empireId(),
                profile.empireName(),
                profile.speciesId(),
                society,
                startingTreasury,
                corporateTax,
                List.of(),
                ministries,
                Map.of(),
                List.of("tech_fission", "tech_sublight_navigation"),
                List.of("design_pioneer_scout")
        );
    }

    public GameState applyToGameState(GameState state, CustomEmpireProfile profile) {
        if (state == null || profile == null) return state;

        Empire customEmpire = buildEmpire(profile);
        Empire startingEmpire = state.empires().stream()
                .filter(empire -> "terran_confederation".equals(empire.id())).findFirst().orElse(null);
        if (startingEmpire != null) {
            customEmpire = inheritStartingAssets(customEmpire, startingEmpire, profile.startingTreasuryBonus());
            if (!startingEmpire.id().equals(customEmpire.id()))
                state = transferStartingOwnership(state, startingEmpire.id(), customEmpire.id());
        }
        Empire empireToInstall = customEmpire;
        List<Empire> updatedEmpires = new ArrayList<>(state.empires());

        if (startingEmpire != null && !startingEmpire.id().equals(empireToInstall.id()))
            updatedEmpires.removeIf(empire -> empire.id().equals(startingEmpire.id()));
        updatedEmpires.removeIf(e -> e.id().equals(empireToInstall.id()));
        updatedEmpires.add(empireToInstall);

        GameState updated = state.withEmpires(updatedEmpires);
        return applySocietalEconomyProfile(updated, empireToInstall,
                startingEmpire == null ? empireToInstall.id() : startingEmpire.id());
    }

    private GameState applySocietalEconomyProfile(GameState state, Empire empire, String formerEmpireId) {
        var policy = SocietalEconomicOwnershipPolicy.load();
        var societyProfile = policy.forSociety(empire.societyStructure());
        double householdShare = policy.householdServiceRequirementShare(empire.societyStructure());
        var economies = state.systemEconomies().stream().map(value -> empire.id().equals(value.empireId())
                ? value.withHouseholdServiceRequirementShare(householdShare)
                        .withSocietalFundingShares(societyProfile.publicEducationFundingShare(),
                                societyProfile.publicHealthFundingShare(),
                                societyProfile.publicWelfareFundingShare(),
                                com.spaceconquest.engine.economy.SystemEconomyPopulation.count(state,
                                        value.systemId()))
                : value).toList();
        Set<String> corporateOwners = state.corporations().stream()
                .filter(corporation -> empire.id().equals(corporation.empireId()))
                .map(com.spaceconquest.engine.Corporation::id).collect(java.util.stream.Collectors.toSet());
        boolean hive = empire.societyStructure() != null
                && empire.societyStructure().toLowerCase(java.util.Locale.ROOT).contains("hive");
        String privateOwner = privateOwnerId(state, empire.id(), formerEmpireId,
                policy.forSociety(empire.societyStructure()).privateIndustryCorporationRole());
        var facilities = state.industrialFacilities().stream().map(facility -> {
            if (!empire.id().equals(facility.ownerEntityId())
                    && !corporateOwners.contains(facility.ownerEntityId())) return facility;
            boolean publicOwned = policy.isPublicIndustry(empire.societyStructure(), facility.applicationId());
            String ownerId = hive ? empire.id() : publicOwned || privateOwner == null ? empire.id() : privateOwner;
            String ownership = hive ? IndustrialFacility.HIVE_GRID
                    : publicOwned || privateOwner == null ? IndustrialFacility.PUBLIC_STATE
                    : IndustrialFacility.PRIVATE_CORPORATE;
            return new com.spaceconquest.engine.industry.IndustrialFacility(facility.id(), facility.planetId(),
                    facility.applicationId(), ownerId, ownership, facility.tier(), facility.allocatedWorkers(),
                    facility.workerProfessionId(), facility.isUndergoingExpansion(), facility.expansionProgress(),
                    facility.productionEquipment());
        }).toList();
        var corporations = state.corporations().stream().map(corporation -> {
            var owned = facilities.stream().filter(facility -> corporation.id().equals(facility.ownerEntityId()))
                    .map(com.spaceconquest.engine.industry.IndustrialFacility::id).toList();
            return new com.spaceconquest.engine.Corporation(corporation.id(), corporation.name(),
                    corporation.empireId(), corporation.headquartersEntityId(), corporation.marketOrientation(),
                    corporation.liquidCapitalReserves(), owned, corporation.ownedShipIds(),
                    corporation.claimedVeinIds(), corporation.controlledSystemIds());
        }).toList();
        return state.withSystemEconomies(economies).toBuilder().industrialFacilities(facilities)
                .corporations(corporations).build();
    }

    private String privateOwnerId(GameState state, String empireId, String formerEmpireId, String role) {
        String suffix = "_" + role;
        return state.corporations().stream().filter(corporation -> empireId.equals(corporation.empireId()))
                .filter(corporation -> corporation.id().endsWith(suffix)).map(com.spaceconquest.engine.Corporation::id)
                .findFirst().orElseGet(() -> state.corporations().stream()
                        .filter(corporation -> empireId.equals(corporation.empireId()))
                        .filter(corporation -> corporation.id().contains(formerEmpireId))
                        .map(com.spaceconquest.engine.Corporation::id).findFirst().orElse(null));
    }

    private Empire inheritStartingAssets(Empire custom, Empire starting, double treasuryBonus) {
        var technologies = new java.util.LinkedHashSet<>(starting.unlockedTechIds());
        technologies.addAll(custom.unlockedTechIds());
        var designs = new java.util.LinkedHashSet<>(starting.activeShipDesignIds());
        designs.addAll(custom.activeShipDesignIds());
        return new Empire(custom.id(), custom.name(), custom.raceId(), custom.societyStructure(),
                starting.treasuryCredits() + treasuryBonus, custom.corporateTaxRate(), starting.controlledSystemIds(),
                custom.ministries(), starting.systemGovernorAssignments(), List.copyOf(technologies),
                List.copyOf(designs), custom.corporateInterestExpenseDeductibility());
    }

    private GameState transferStartingOwnership(GameState state, String oldId, String newId) {
        var updated = state.toBuilder();
        updated.systemEconomies(state.systemEconomies().stream().map(value -> value.empireId().equals(oldId)
                ? new com.spaceconquest.engine.economy.SystemEconomy(value.systemId(), newId,
                value.educationAllocation(), value.lawAndOrderAllocation(), value.healthAndWelfareAllocation(),
                value.infrastructureAllocation(), value.planetaryMilitiasAllocation(), value.totalBudgetCredits(),
                value.accumulatedMilitiaInvestment(), value.educationLevel(), value.lawAndOrderLevel(),
                value.healthAndWelfareLevel(), value.infrastructureLevel(),
                value.planetaryMilitiaLevel(), value.employedTeachers(), value.employedScientists(),
                value.employedPolice(), value.employedMedicalWorkers(), value.employedEngineers(), value.employedTechnicians(),
                value.employedSoldiers(), value.recruitableSoldiers(), value.taxRate(), value.empireContributionRate(),
                value.budgetCreditsPerResident(), value.householdServiceRequirementShare(), value.welfareAllocation(),
                value.publicServicesAllocation()).withPersonalTaxRates(value.taxRate(), value.middleTaxRate(), value.highTaxRate())
                : value).toList());
        updated.householdAccounts(state.householdAccounts().stream().map(account -> account.empireId().equals(oldId)
                ? new com.spaceconquest.engine.economy.HouseholdAccount(account.bodyId(), account.systemId(), newId,
                account.raceId(), account.professionId(), account.headcount(), account.savingsCredits(),
                account.wageIncomeCredits(), account.welfareIncomeCredits(), account.incomeTaxPaidCredits(),
                account.marketSpendingCredits(), account.serviceSpendingCredits(), account.unmetBasicKg(), account.secondaryNeedsMetFraction(),
                account.luxuryNeedsMetFraction(), account.electricitySpendingCredits(), account.unmetBasicElectricityKwh(),
                account.wellbeing(), account.employment(), account.durables(), account.water(), account.skills(),
                account.welfareClaimCredits(), account.transportSpendingCredits(),
                account.selfEmploymentIncomeCredits(), account.foodPantry(), account.artisanInventory(),
                account.incomeStatus()) : account).toList());
        updated.industrialFacilities(state.industrialFacilities().stream().map(facility -> facility.ownerEntityId().equals(oldId)
                ? new com.spaceconquest.engine.industry.IndustrialFacility(facility.id(), facility.planetId(),
                facility.applicationId(), newId, facility.ownershipType(), facility.tier(), facility.allocatedWorkers(),
                facility.workerProfessionId(), facility.isUndergoingExpansion(), facility.expansionProgress(),
                facility.productionEquipment()) : facility).toList());
        updated.corporations(state.corporations().stream().map(corporation -> oldId.equals(corporation.empireId())
                ? new com.spaceconquest.engine.Corporation(corporation.id(), corporation.name(), newId,
                corporation.headquartersEntityId(), corporation.marketOrientation(), corporation.liquidCapitalReserves(),
                corporation.ownedFacilityIds(), corporation.ownedShipIds(), corporation.claimedVeinIds(), corporation.controlledSystemIds()) : corporation).toList());
        return updated.build();
    }

    private Map<String, SpeciesTrait> getTraitMap() {
        return SpeciesTrait.getStandardTraits().stream()
                .collect(java.util.stream.Collectors.toMap(SpeciesTrait::id, t -> t));
    }
}
