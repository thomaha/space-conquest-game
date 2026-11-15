package com.spaceconquest.engine.governance;

/** One empire's selected option for a data-defined government policy. */
public record EmpirePolicySetting(String empireId, String policyId, String optionId) {
    public EmpirePolicySetting {
        if (empireId == null || empireId.isBlank() || policyId == null || policyId.isBlank()
                || optionId == null || optionId.isBlank())
            throw new IllegalArgumentException("Empire policy setting requires IDs");
    }
}
