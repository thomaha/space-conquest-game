package com.spaceconquest.engine.ship;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;

/** Shared, data-defined limits for legal ship blueprint configurations. */
public record ShipDesignPolicy(int maximumCivilianWeaponModules) {
    public ShipDesignPolicy {
        if (maximumCivilianWeaponModules < 0 || maximumCivilianWeaponModules > 100)
            throw new IllegalArgumentException("Invalid civilian weapon limit");
    }

    public boolean allowsWeapons(ShipDesignDesignation designation, int installedWeaponModules) {
        if (designation == null || installedWeaponModules < 0) return false;
        return designation == ShipDesignDesignation.MILITARY
                || installedWeaponModules <= maximumCivilianWeaponModules;
    }

    public boolean allowsDesign(ShipDesignDesignation designation, java.util.List<String> moduleIds) {
        if (moduleIds == null) return false;
        int weapons = Math.toIntExact(moduleIds.stream().filter(id -> ShipCapabilities.combat(
                ShipComponentCatalog.module(id))).count());
        return allowsWeapons(designation, weapons);
    }

    private static final class Loaded {
        private static final ShipDesignPolicy VALUE = read();
        private static ShipDesignPolicy read() {
            try (var input = ShipDesignPolicy.class.getResourceAsStream("/ship_design_policy.json")) {
                if (input == null) throw new IOException("Missing ship design policy");
                return new ObjectMapper().readValue(input, ShipDesignPolicy.class);
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }

    public static ShipDesignPolicy current() { return Loaded.VALUE; }
}
