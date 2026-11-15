package com.spaceconquest.frontend;

/** Builds collision-free keys for unordered combat participant pairs. */
final class CombatEncounterIdentity {
    private CombatEncounterIdentity() {}

    static String pair(String first, String second) {
        String left = first.compareTo(second) <= 0 ? first : second;
        String right = first.compareTo(second) <= 0 ? second : first;
        return left.length() + "#" + left + right.length() + "#" + right;
    }
}
