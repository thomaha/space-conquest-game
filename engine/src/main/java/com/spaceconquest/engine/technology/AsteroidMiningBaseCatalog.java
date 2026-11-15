package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.DataModelLoader;
import java.io.IOException;
import java.io.UncheckedIOException;

/** Research application data for belt mining base construction and local ore capacity. */
public final class AsteroidMiningBaseCatalog {
    public static final String APPLICATION_ID = "asteroid_mining_bases";
    private AsteroidMiningBaseCatalog() {}

    public static AsteroidMiningBaseCapability capability() {
        try {
            return DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                    .filter(application -> APPLICATION_ID.equals(application.id()))
                    .map(application -> application.asteroidMiningBase()).filter(java.util.Objects::nonNull)
                    .findFirst().orElse(null);
        } catch (IOException failure) { throw new UncheckedIOException(failure); }
    }
}
