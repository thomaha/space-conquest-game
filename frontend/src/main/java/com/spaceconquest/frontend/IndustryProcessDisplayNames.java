package com.spaceconquest.frontend;

import com.spaceconquest.engine.industry.ProcessInput;
import java.util.Locale;

/** Resolves data-defined process and input-source codes to locale catalog labels. */
public final class IndustryProcessDisplayNames {
    private IndustryProcessDisplayNames() {}

    public static String type(String processType) {
        if (processType == null || processType.isBlank()) return LocalizationCatalog.text("ui.industry.process.unknown");
        return LocalizationCatalog.textOr(fieldId(processType), LocalizationCatalog.text("ui.industry.process.unknown"));
    }

    public static String fieldId(String processType) {
        String key = processType.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
        return "industry.process_type." + key;
    }

    public static String source(ProcessInput.Source source) {
        if (source == null) return LocalizationCatalog.text("ui.industry.process.unknown_source");
        return LocalizationCatalog.textOr("industry.process_source." + source.name().toLowerCase(Locale.ROOT),
                LocalizationCatalog.text("ui.industry.process.unknown_source"));
    }
}
