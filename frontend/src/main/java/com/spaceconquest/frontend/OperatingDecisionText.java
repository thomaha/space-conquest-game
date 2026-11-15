package com.spaceconquest.frontend;

/** Resolves localized operating-decision IDs while preserving existing diagnostic text. */
public final class OperatingDecisionText {
    private OperatingDecisionText() {}

    public static String reason(String value) {
        if (value == null) return "";
        if (value.startsWith("ui.")) return LocalizationCatalog.text(value);
        String key = switch (value) {
            case "Local electricity service" -> "local_electricity";
            case "No available local electricity sales" -> "no_electricity_sales";
            case "No funded profitable demand or available inputs" -> "no_profitable_demand";
            case "Fulfilling funded contract; current margin below target" -> "funded_contract";
            case "Funded target margin" -> "funded_margin";
            case "Reduced to funded profitable capacity" -> "reduced_capacity";
            case "Expected receipts do not cover costs, tax and replacement" -> "receipts_short";
            default -> "unavailable";
        };
        return LocalizationCatalog.text("ui.industry.operating.decision." + key);
    }
}
