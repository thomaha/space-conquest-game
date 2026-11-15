package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.DataModelLoader;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.stream.Collectors;

/** Resolves housing capabilities from their researchable application definitions. */
public final class ResidentialBuildingCatalog {
    private static final Map<String, ResidentialBuildingCapability> CAPABILITIES = loadCapabilities();

    private ResidentialBuildingCatalog() {}

    public static ResidentialBuildingCapability find(String applicationId) {
        return applicationId == null ? null : CAPABILITIES.get(applicationId);
    }

    private static Map<String, ResidentialBuildingCapability> loadCapabilities() {
        try {
            var capabilities = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                    .filter(application -> application.residentialBuildingCapability() != null)
                    .collect(Collectors.toUnmodifiableMap(application -> application.id(),
                            application -> application.residentialBuildingCapability()));
            var knownAtmospheres = com.spaceconquest.engine.RespirationPolicy.load().profiles().keySet();
            if (capabilities.values().stream().map(ResidentialBuildingCapability::artificialAtmosphereProfileId)
                    .filter(profile -> !profile.isBlank()).anyMatch(profile -> !knownAtmospheres.contains(profile)))
                throw new IllegalArgumentException("Housing capability references an unknown artificial atmosphere profile");
            return capabilities;
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
