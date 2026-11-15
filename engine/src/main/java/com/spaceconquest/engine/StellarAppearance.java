package com.spaceconquest.engine;

/** Classification helpers based on the generated star's data properties. */
public final class StellarAppearance {
    private static final String BLACK_HOLE_COLOR = "#000000";

    public enum StellarClass { MAIN_SEQUENCE, GIANT, WHITE_DWARF, NEUTRON_STAR, BLACK_HOLE, OTHER }

    private StellarAppearance() {}

    /** Black holes use the unique black color defined by {@code star_properties.json}. */
    public static boolean isBlackHole(SolarSystem system) {
        return classify(system) == StellarClass.BLACK_HOLE;
    }

    /** Matches the unique palette values defined by {@code star_properties.json}. */
    public static StellarClass classify(SolarSystem system) {
        if (system == null || system.sunColor() == null) return StellarClass.OTHER;
        return switch (system.sunColor().toLowerCase(java.util.Locale.ROOT)) {
            case BLACK_HOLE_COLOR -> StellarClass.BLACK_HOLE;
            case "#ffffff" -> StellarClass.WHITE_DWARF;
            case "#ff5a00", "#00d2ff" -> StellarClass.GIANT;
            case "#bce6ff" -> StellarClass.NEUTRON_STAR;
            case "#9bb0ff", "#aabfff", "#cad7ff", "#f8f7ff", "#fff4ea", "#ffd2a1", "#ff5200", "#701c1c" -> StellarClass.MAIN_SEQUENCE;
            default -> StellarClass.OTHER;
        };
    }
}
