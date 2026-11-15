package com.spaceconquest.frontend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.text.MessageFormat;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Resolves stable UI and data field IDs through an external locale JSON catalog. */
public final class LocalizationCatalog {
    private static final String DEFAULT_LOCALE = "en";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Map<String, String> FIELDS = loadFields(Locale.getDefault().getLanguage());

    private LocalizationCatalog() {}

    public static String text(String fieldId) {
        return FIELDS.getOrDefault(fieldId, "⟦" + fieldId + "⟧");
    }

    public static String format(String fieldId, Object... values) {
        return MessageFormat.format(text(fieldId), values);
    }

    public static String textOr(String fieldId, String sourceValue) {
        return FIELDS.getOrDefault(fieldId, sourceValue == null ? "⟦" + fieldId + "⟧" : sourceValue);
    }

    private static Map<String, String> loadFields(String requestedLocale) {
        Map<String, String> fields = new HashMap<>();
        String locale = requestedLocale == null || requestedLocale.isBlank() ? DEFAULT_LOCALE : requestedLocale;
        loadLocale(locale, fields);
        if (!DEFAULT_LOCALE.equals(locale)) loadLocale(DEFAULT_LOCALE, fields);
        return Map.copyOf(fields);
    }

    private static void loadLocale(String locale, Map<String, String> fields) {
        loadResource("/localization/" + locale + ".json", fields);
        loadResource("/localization/" + locale + "_materials.json", fields);
        loadResource("/localization/" + locale + "_technologies.json", fields);
        loadResource("/localization/" + locale + "_people.json", fields);
    }

    private static void loadResource(String resource, Map<String, String> fields) {
        try (InputStream input = LocalizationCatalog.class.getResourceAsStream(resource)) {
            if (input == null) return;
            JsonNode root = JSON.readTree(input).path("fields");
            root.fields().forEachRemaining(entry -> {
                if (entry.getValue().isTextual()) fields.putIfAbsent(entry.getKey(), entry.getValue().asText());
            });
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to load localization catalog " + resource, exception);
        }
    }
}
