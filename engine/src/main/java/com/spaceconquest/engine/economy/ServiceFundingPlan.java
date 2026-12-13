package com.spaceconquest.engine.economy;

/** One tick's service-requirement funding quote, capped by each payer's own available funds. */
public record ServiceFundingPlan(double householdRequiredCredits,
                                 double publicRequiredCredits,
                                 double factoryRequiredCredits,
                                 double householdFundedCredits,
                                 double publicPayrollAlreadyFundedCredits,
                                 double publicAdditionalFundingCredits,
                                 double factoryFundedCredits) {
    public ServiceFundingPlan(double householdRequiredCredits, double publicRequiredCredits,
                              double householdFundedCredits, double publicPayrollAlreadyFundedCredits,
                              double publicAdditionalFundingCredits) {
        this(householdRequiredCredits, publicRequiredCredits, 0.0, householdFundedCredits,
                publicPayrollAlreadyFundedCredits, publicAdditionalFundingCredits, 0.0);
    }

    public ServiceFundingPlan {
        if (!valid(householdRequiredCredits) || !valid(publicRequiredCredits)
                || !valid(factoryRequiredCredits)
                || !valid(householdFundedCredits) || !valid(publicPayrollAlreadyFundedCredits)
                || !valid(publicAdditionalFundingCredits) || !valid(factoryFundedCredits)
                || householdFundedCredits > householdRequiredCredits + 1e-9
                || publicFundedCredits() > publicRequiredCredits + 1e-9
                || factoryFundedCredits > factoryRequiredCredits + 1e-9) {
            throw new IllegalArgumentException("Invalid service funding plan");
        }
    }

    static ServiceFundingPlan settle(ServiceSectorPolicy.FundingSplit required,
                                     double householdFundsCredits,
                                     double remainingPublicAppropriationCredits,
                                     double publicPayrollAlreadyFundedCredits) {
        return settle(required, householdFundsCredits, remainingPublicAppropriationCredits,
                publicPayrollAlreadyFundedCredits, 0.0);
    }

    static ServiceFundingPlan settle(ServiceSectorPolicy.FundingSplit required,
                                     double householdFundsCredits,
                                     double remainingPublicAppropriationCredits,
                                     double publicPayrollAlreadyFundedCredits,
                                     double factoryFundsCredits) {
        if (!valid(householdFundsCredits) || !valid(remainingPublicAppropriationCredits)) {
            throw new IllegalArgumentException("Invalid service funding source");
        }
        if (!valid(publicPayrollAlreadyFundedCredits) || !valid(factoryFundsCredits)) {
            throw new IllegalArgumentException("Invalid service funding source");
        }
        double publicPayrollCoverage = Math.min(required.publicRequirementCredits(),
                publicPayrollAlreadyFundedCredits);
        double remainingRequirement = required.publicRequirementCredits() - publicPayrollCoverage;
        return new ServiceFundingPlan(required.householdRequirementCredits(), required.publicRequirementCredits(),
                required.factoryRequirementCredits(),
                Math.min(required.householdRequirementCredits(), householdFundsCredits), publicPayrollCoverage,
                Math.min(remainingRequirement, remainingPublicAppropriationCredits),
                Math.min(required.factoryRequirementCredits(), factoryFundsCredits));
    }

    public double householdUnfundedCredits() {
        return householdRequiredCredits - householdFundedCredits;
    }

    public double publicUnfundedCredits() {
        return publicRequiredCredits - publicFundedCredits();
    }

    public double factoryUnfundedCredits() {
        return factoryRequiredCredits - factoryFundedCredits;
    }

    public double publicFundedCredits() {
        return publicPayrollAlreadyFundedCredits + publicAdditionalFundingCredits;
    }

    public double totalFundedCredits() {
        return householdFundedCredits + publicFundedCredits() + factoryFundedCredits;
    }

    public double totalUnfundedCredits() {
        return householdUnfundedCredits() + publicUnfundedCredits() + factoryUnfundedCredits();
    }

    public double householdFundingFraction() {
        return fraction(householdRequiredCredits, householdFundedCredits);
    }

    public double publicFundingFraction() {
        return fraction(publicRequiredCredits, publicFundedCredits());
    }

    public double factoryFundingFraction() {
        return fraction(factoryRequiredCredits, factoryFundedCredits);
    }

    public double overallFundingFraction() {
        return fraction(householdRequiredCredits + publicRequiredCredits + factoryRequiredCredits,
                totalFundedCredits());
    }

    private static double fraction(double required, double funded) {
        return required <= 0.0 ? 1.0 : Math.clamp(funded / required, 0.0, 1.0);
    }

    private static boolean valid(double amount) {
        return Double.isFinite(amount) && amount >= 0.0;
    }
}
