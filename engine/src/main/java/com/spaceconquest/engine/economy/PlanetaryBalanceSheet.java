package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Objects;

/**
 * Immutable municipal balance sheet recording local public revenues, operating expenditures,
 * net fiscal balance, and uncollected treasury reserves for a single celestial body.
 *
 * @param planetId                       celestial body identifier (planet or moon)
 * @param systemId                       solar system identifier
 * @param empireId                       sovereign empire identifier
 * @param grossPlanetaryProduct          total economic value generated (wages + corporate output)
 * @param incomeTaxRevenue               personal income taxes collected from citizen cohorts
 * @param corporateProfitTaxRevenue      profit tax actually collected from local corporations
 * @param dockingFeeRevenue              commercial hub docking and spaceport handling fees
 * @param totalRevenueCredits            sum of all municipal public revenues
 * @param workforceSalaries              salaries paid to state personnel (police, soldiers, bureaucrats, medical workers, teachers, scientists)
 * @param facilityMaintenanceCosts       legacy municipal facility maintenance field; industry upkeep now belongs to facilities
 * @param publicWelfareExpenditures      pension payments for retired cohorts and unemployment relief
 * @param infrastructureUpkeepCosts      power grid and life-support maintenance costs
 * @param totalExpenditureCredits        sum of all municipal public expenditures
 * @param netBalanceCredits              net fiscal balance (totalRevenueCredits - totalExpenditureCredits)
 * @param uncollectedLocalCredits        liquid credits stored locally awaiting courier transport or electronic transfer
 * @param centralSubsidyReceivedCredits  central treasury subsidy granted under the signed system policy
 * @param empireTransferCredits           signed transfer sent to the empire (negative for a subsidy received)
 * @param outstandingDebtCredits          unpaid municipal obligations carried into the next day
 * @param residentialHousing               per-body residential capacity, projects and installed materials
 * @param publicIndustrySubsidiesCredits  subcomponent of public funding transferred to state facilities
 * @param publicSectorFundingCredits      non-payroll share of the daily public budget, including subsidies
 */
public record PlanetaryBalanceSheet(
        @JsonProperty("planetId") String planetId,
        @JsonProperty("systemId") String systemId,
        @JsonProperty("empireId") String empireId,
        @JsonProperty("grossPlanetaryProduct") double grossPlanetaryProduct,
        @JsonProperty("incomeTaxRevenue") double incomeTaxRevenue,
        @com.fasterxml.jackson.annotation.JsonAlias("corporateTariffRevenue")
        @JsonProperty("corporateProfitTaxRevenue") double corporateProfitTaxRevenue,
        @JsonProperty("dockingFeeRevenue") double dockingFeeRevenue,
        @JsonProperty("totalRevenueCredits") double totalRevenueCredits,
        @JsonProperty("workforceSalaries") double workforceSalaries,
        @JsonProperty("facilityMaintenanceCosts") double facilityMaintenanceCosts,
        @JsonProperty("publicWelfareExpenditures") double publicWelfareExpenditures,
        @JsonProperty("infrastructureUpkeepCosts") double infrastructureUpkeepCosts,
        @JsonProperty("totalExpenditureCredits") double totalExpenditureCredits,
        @JsonProperty("netBalanceCredits") double netBalanceCredits,
        @JsonProperty("uncollectedLocalCredits") double uncollectedLocalCredits,
        @JsonProperty("centralSubsidyReceivedCredits") double centralSubsidyReceivedCredits,
        @JsonProperty("publicSectorFundingCredits") double publicSectorFundingCredits,
        @JsonProperty("empireTransferCredits") double empireTransferCredits,
        @JsonProperty("outstandingDebtCredits") double outstandingDebtCredits,
        @JsonProperty("municipalMaterials") MunicipalMaterials municipalMaterials,
        @JsonProperty("residentialHousing") ResidentialHousing residentialHousing,
        @JsonProperty("publicIndustrySubsidiesCredits") double publicIndustrySubsidiesCredits
) {
    public PlanetaryBalanceSheet(String planetId, String systemId, String empireId,
            double grossPlanetaryProduct, double incomeTaxRevenue, double corporateProfitTaxRevenue,
            double dockingFeeRevenue, double totalRevenueCredits, double workforceSalaries,
            double facilityMaintenanceCosts, double publicWelfareExpenditures, double infrastructureUpkeepCosts,
            double totalExpenditureCredits, double netBalanceCredits, double uncollectedLocalCredits,
            double centralSubsidyReceivedCredits, double publicSectorFundingCredits, double empireTransferCredits,
            double outstandingDebtCredits, MunicipalMaterials municipalMaterials, ResidentialHousing residentialHousing) {
        this(planetId, systemId, empireId, grossPlanetaryProduct, incomeTaxRevenue, corporateProfitTaxRevenue,
                dockingFeeRevenue, totalRevenueCredits, workforceSalaries, facilityMaintenanceCosts,
                publicWelfareExpenditures, infrastructureUpkeepCosts, totalExpenditureCredits, netBalanceCredits,
                uncollectedLocalCredits, centralSubsidyReceivedCredits, publicSectorFundingCredits,
                empireTransferCredits, outstandingDebtCredits, municipalMaterials, residentialHousing, 0.0);
    }
    public PlanetaryBalanceSheet(String planetId, String systemId, String empireId, double grossPlanetaryProduct,
            double incomeTaxRevenue, double corporateProfitTaxRevenue, double dockingFeeRevenue,
            double totalRevenueCredits, double workforceSalaries, double facilityMaintenanceCosts,
            double publicWelfareExpenditures, double infrastructureUpkeepCosts, double totalExpenditureCredits,
            double netBalanceCredits, double uncollectedLocalCredits, double centralSubsidyReceivedCredits,
            double publicSectorFundingCredits, double empireTransferCredits, double outstandingDebtCredits,
            MunicipalMaterials municipalMaterials) {
        this(planetId, systemId, empireId, grossPlanetaryProduct, incomeTaxRevenue, corporateProfitTaxRevenue,
                dockingFeeRevenue, totalRevenueCredits, workforceSalaries, facilityMaintenanceCosts,
                publicWelfareExpenditures, infrastructureUpkeepCosts, totalExpenditureCredits, netBalanceCredits,
                uncollectedLocalCredits, centralSubsidyReceivedCredits, publicSectorFundingCredits,
                empireTransferCredits, outstandingDebtCredits, municipalMaterials, ResidentialHousing.empty());
    }
    public PlanetaryBalanceSheet(String planetId, String systemId, String empireId, double grossPlanetaryProduct,
            double incomeTaxRevenue, double corporateProfitTaxRevenue, double dockingFeeRevenue,
            double totalRevenueCredits, double workforceSalaries, double facilityMaintenanceCosts,
            double publicWelfareExpenditures, double infrastructureUpkeepCosts, double totalExpenditureCredits,
            double netBalanceCredits, double uncollectedLocalCredits, double centralSubsidyReceivedCredits,
            double publicSectorFundingCredits, double empireTransferCredits, double outstandingDebtCredits) {
        this(planetId, systemId, empireId, grossPlanetaryProduct, incomeTaxRevenue, corporateProfitTaxRevenue,
                dockingFeeRevenue, totalRevenueCredits, workforceSalaries, facilityMaintenanceCosts,
                publicWelfareExpenditures, infrastructureUpkeepCosts, totalExpenditureCredits, netBalanceCredits,
                uncollectedLocalCredits, centralSubsidyReceivedCredits, publicSectorFundingCredits,
                empireTransferCredits, outstandingDebtCredits, MunicipalMaterials.empty());
    }
    public PlanetaryBalanceSheet(
            String planetId, String systemId, String empireId, double grossPlanetaryProduct,
            double incomeTaxRevenue, double corporateProfitTaxRevenue, double dockingFeeRevenue,
            double totalRevenueCredits, double workforceSalaries, double facilityMaintenanceCosts,
            double publicWelfareExpenditures, double infrastructureUpkeepCosts,
            double totalExpenditureCredits, double netBalanceCredits, double uncollectedLocalCredits,
            double centralSubsidyReceivedCredits, double publicSectorFundingCredits, double empireTransferCredits
    ) {
        this(planetId, systemId, empireId, grossPlanetaryProduct, incomeTaxRevenue,
                corporateProfitTaxRevenue, dockingFeeRevenue, totalRevenueCredits, workforceSalaries,
                facilityMaintenanceCosts, publicWelfareExpenditures, infrastructureUpkeepCosts,
                totalExpenditureCredits, netBalanceCredits, uncollectedLocalCredits,
                centralSubsidyReceivedCredits, publicSectorFundingCredits, empireTransferCredits, 0.0);
    }

    public PlanetaryBalanceSheet(
            String planetId, String systemId, String empireId, double grossPlanetaryProduct,
            double incomeTaxRevenue, double corporateProfitTaxRevenue, double dockingFeeRevenue,
            double totalRevenueCredits, double workforceSalaries, double facilityMaintenanceCosts,
            double publicWelfareExpenditures, double infrastructureUpkeepCosts,
            double totalExpenditureCredits, double netBalanceCredits,
            double uncollectedLocalCredits, double centralSubsidyReceivedCredits
    ) {
        this(planetId, systemId, empireId, grossPlanetaryProduct, incomeTaxRevenue,
                corporateProfitTaxRevenue, dockingFeeRevenue, totalRevenueCredits, workforceSalaries,
                facilityMaintenanceCosts, publicWelfareExpenditures, infrastructureUpkeepCosts,
                totalExpenditureCredits, netBalanceCredits, uncollectedLocalCredits,
                centralSubsidyReceivedCredits, 0.0, 0.0, 0.0);
    }

    public PlanetaryBalanceSheet {
        Objects.requireNonNull(planetId, "planetId cannot be null");
        systemId = systemId != null ? systemId : "";
        empireId = empireId != null ? empireId : "";
        municipalMaterials = municipalMaterials == null ? MunicipalMaterials.empty() : municipalMaterials;
        residentialHousing = residentialHousing == null ? ResidentialHousing.empty() : residentialHousing;
        if (outstandingDebtCredits < 0.0) throw new IllegalArgumentException("Debt cannot be negative");
        if (!Double.isFinite(publicIndustrySubsidiesCredits) || publicIndustrySubsidiesCredits < 0)
            throw new IllegalArgumentException("Public industry subsidies cannot be negative");
    }

    /**
     * Checks if the municipality ran a fiscal deficit this turn.
     */
    public boolean isDeficit() {
        return netBalanceCredits < 0.0;
    }

    /**
     * Checks if the municipality achieved fiscal self-sufficiency or surplus this turn.
     */
    public boolean isSelfSufficient() {
        return netBalanceCredits >= 0.0;
    }

    public PlanetaryBalanceSheet withOutstandingDebt(double debtCredits) {
        return new PlanetaryBalanceSheet(planetId, systemId, empireId, grossPlanetaryProduct,
                incomeTaxRevenue, corporateProfitTaxRevenue, dockingFeeRevenue, totalRevenueCredits,
                workforceSalaries, facilityMaintenanceCosts, publicWelfareExpenditures,
                infrastructureUpkeepCosts, totalExpenditureCredits, netBalanceCredits,
                uncollectedLocalCredits, centralSubsidyReceivedCredits, publicSectorFundingCredits,
                empireTransferCredits, debtCredits, municipalMaterials, residentialHousing,
                publicIndustrySubsidiesCredits);
    }

    public PlanetaryBalanceSheet withUncollectedLocalCredits(double credits) {
        return new PlanetaryBalanceSheet(planetId, systemId, empireId, grossPlanetaryProduct,
                incomeTaxRevenue, corporateProfitTaxRevenue, dockingFeeRevenue, totalRevenueCredits,
                workforceSalaries, facilityMaintenanceCosts, publicWelfareExpenditures,
                infrastructureUpkeepCosts, totalExpenditureCredits, netBalanceCredits,
                credits, centralSubsidyReceivedCredits, publicSectorFundingCredits,
                empireTransferCredits, outstandingDebtCredits, municipalMaterials, residentialHousing,
                publicIndustrySubsidiesCredits);
    }

    public PlanetaryBalanceSheet withMunicipalMaterials(MunicipalMaterials materials, double salesCredits) {
        return withMunicipalMaterials(materials, salesCredits, 0);
    }

    public PlanetaryBalanceSheet withMunicipalMaterials(MunicipalMaterials materials, double salesCredits, double unspentCredits) {
        if (!Double.isFinite(unspentCredits) || unspentCredits < 0 || unspentCredits > publicSectorFundingCredits + 1e-6)
            throw new IllegalArgumentException("Invalid unused municipal appropriation");
        double position = uncollectedLocalCredits - outstandingDebtCredits + salesCredits + unspentCredits;
        return new PlanetaryBalanceSheet(planetId, systemId, empireId, grossPlanetaryProduct,
                incomeTaxRevenue, corporateProfitTaxRevenue, dockingFeeRevenue, totalRevenueCredits + salesCredits,
                workforceSalaries, facilityMaintenanceCosts, publicWelfareExpenditures, infrastructureUpkeepCosts,
                totalExpenditureCredits - unspentCredits, netBalanceCredits + salesCredits + unspentCredits, Math.max(0, position),
                centralSubsidyReceivedCredits, publicSectorFundingCredits - unspentCredits, empireTransferCredits,
                Math.max(0, -position), materials, residentialHousing, publicIndustrySubsidiesCredits);
    }

    public PlanetaryBalanceSheet withResidentialHousing(ResidentialHousing housing) {
        return new PlanetaryBalanceSheet(planetId, systemId, empireId, grossPlanetaryProduct,
                incomeTaxRevenue, corporateProfitTaxRevenue, dockingFeeRevenue, totalRevenueCredits,
                workforceSalaries, facilityMaintenanceCosts, publicWelfareExpenditures, infrastructureUpkeepCosts,
                totalExpenditureCredits, netBalanceCredits, uncollectedLocalCredits, centralSubsidyReceivedCredits,
                publicSectorFundingCredits, empireTransferCredits, outstandingDebtCredits, municipalMaterials, housing,
                publicIndustrySubsidiesCredits);
    }

    public PlanetaryBalanceSheet withLocalAssetSaleCredits(double credits) {
        if (!Double.isFinite(credits) || credits < 0) throw new IllegalArgumentException("Invalid local asset sale credits");
        double position = uncollectedLocalCredits - outstandingDebtCredits + credits;
        return new PlanetaryBalanceSheet(planetId, systemId, empireId, grossPlanetaryProduct,
                incomeTaxRevenue, corporateProfitTaxRevenue, dockingFeeRevenue, totalRevenueCredits + credits,
                workforceSalaries, facilityMaintenanceCosts, publicWelfareExpenditures, infrastructureUpkeepCosts,
                totalExpenditureCredits, netBalanceCredits + credits, Math.max(0, position), centralSubsidyReceivedCredits,
                publicSectorFundingCredits, empireTransferCredits, Math.max(0, -position), municipalMaterials,
                residentialHousing, publicIndustrySubsidiesCredits);
    }

    /**
     * Creates an empty zero-credit balance sheet for uncolonized worlds or hive mind command economies.
     */
    public static PlanetaryBalanceSheet createEmpty(String planetId, String systemId, String empireId) {
        return new PlanetaryBalanceSheet(
                planetId, systemId, empireId,
                0.0, 0.0, 0.0, 0.0, 0.0,
                0.0, 0.0, 0.0, 0.0, 0.0,
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0
        );
    }
}
