package com.spaceconquest.engine.governance;

/** A typed sovereign actor participating in diplomacy. */
public record DiplomaticParticipant(Type type, String id) {
    public enum Type { EMPIRE, CORPORATION }

    public DiplomaticParticipant {
        if (type == null) throw new IllegalArgumentException("Diplomatic participant type is required");
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Diplomatic participant ID is required");
    }

    public static DiplomaticParticipant empire(String empireId) {
        return new DiplomaticParticipant(Type.EMPIRE, empireId);
    }

    public static DiplomaticParticipant corporation(String corporationId) {
        return new DiplomaticParticipant(Type.CORPORATION, corporationId);
    }
}
