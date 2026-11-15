package com.spaceconquest.frontend;

/** Resolves race and profession names through stable locale field IDs. */
public final class PeopleDisplayNames {
    private PeopleDisplayNames() {}

    public static String race(String id) {
        return name("race", id);
    }

    public static String profession(String id) {
        return name("profession", id);
    }

    private static String name(String kind, String id) {
        if (id == null || id.isBlank()) return "";
        String unknown = LocalizationCatalog.text("ui.people.unknown_" + kind);
        return LocalizationCatalog.textOr(kind + "." + id + ".name", unknown);
    }
}
