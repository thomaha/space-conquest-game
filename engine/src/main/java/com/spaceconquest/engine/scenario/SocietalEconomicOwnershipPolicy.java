package com.spaceconquest.engine.scenario;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Locale;

/** Data-driven opening public ownership, public-private service delivery and funding by society type. */
public final class SocietalEconomicOwnershipPolicy {
    public record Profile(String societyStructure, double publicIndustryFacilityShare,
                          double publicServiceDeliveryShare, double publicEducationFundingShare,
                          double publicHealthFundingShare, double publicWelfareFundingShare,
                          String privateIndustryCorporationRole) {
        public Profile {
            if (societyStructure == null || societyStructure.isBlank()
                    || !fraction(publicIndustryFacilityShare) || !fraction(publicServiceDeliveryShare)
                    || !fraction(publicEducationFundingShare) || !fraction(publicHealthFundingShare)
                    || !fraction(publicWelfareFundingShare)
                    || privateIndustryCorporationRole == null || privateIndustryCorporationRole.isBlank())
                throw new IllegalArgumentException("Invalid societal economic ownership profile");
        }
    }

    private record Configuration(Profile fallback, List<Profile> profiles,
                                 List<String> publicOnlyApplications) {}

    private final Profile fallback;
    private final List<Profile> profiles;
    private final List<String> publicOnlyApplications;

    private SocietalEconomicOwnershipPolicy(Configuration configuration) {
        fallback = configuration.fallback();
        profiles = List.copyOf(configuration.profiles());
        publicOnlyApplications = List.copyOf(configuration.publicOnlyApplications());
    }

    public Profile forSociety(String societyStructure) {
        if (societyStructure == null) return fallback;
        String normalized = societyStructure.trim().toLowerCase(Locale.ROOT);
        return profiles.stream().filter(profile -> profile.societyStructure().toLowerCase(Locale.ROOT)
                        .equals(normalized)).findFirst().orElse(fallback);
    }

    public boolean isPublicIndustry(String societyStructure, String applicationId) {
        Profile profile = forSociety(societyStructure);
        if (applicationId == null || applicationId.isBlank()) return false;
        if (publicOnlyApplications.contains(applicationId)) return true;
        int mixedHash = applicationId.hashCode();
        mixedHash ^= mixedHash >>> 16;
        mixedHash *= 0x7feb352d;
        mixedHash ^= mixedHash >>> 15;
        mixedHash *= 0x846ca68b;
        mixedHash ^= mixedHash >>> 16;
        int sample = Math.floorMod(mixedHash, 10_000);
        return sample < Math.round(profile.publicIndustryFacilityShare() * 10_000);
    }

    public double householdServiceRequirementShare(String societyStructure) {
        return 1.0 - forSociety(societyStructure).publicServiceDeliveryShare();
    }

    public static SocietalEconomicOwnershipPolicy load() {
        return Loaded.POLICY;
    }

    private static SocietalEconomicOwnershipPolicy read() {
        try (var input = SocietalEconomicOwnershipPolicy.class
                .getResourceAsStream("/societal_economic_ownership_policy.json")) {
            if (input == null) throw new IOException("Missing societal economic ownership policy");
            return new SocietalEconomicOwnershipPolicy(new ObjectMapper().readValue(input,
                    new TypeReference<>() {}));
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static final class Loaded {
        private static final SocietalEconomicOwnershipPolicy POLICY = read();
    }

    private static boolean fraction(double value) {
        return Double.isFinite(value) && value >= 0 && value <= 1;
    }
}
