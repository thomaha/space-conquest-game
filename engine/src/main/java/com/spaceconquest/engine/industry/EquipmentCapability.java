package com.spaceconquest.engine.industry;

/** Material catalog qualification for physical production machinery; unrelated types cannot substitute. */
public record EquipmentCapability(String type, int level) {
    public EquipmentCapability {
        if (type == null || type.isBlank() || level < 0) throw new IllegalArgumentException("Invalid equipment capability");
    }
}
