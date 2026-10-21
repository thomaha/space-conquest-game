package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.Population;
import java.io.*;
import java.util.*;

/** Shared desired household consumption; wallets and local stock still bound actual purchases. */
public record HouseholdDemandPolicy(String defaultStratum, Map<String, Rates> strata,
                                    Map<String, String> professionStrata, Map<String, DurableRule> durables) {
    public record DurableRule(double serviceLifeDays, double acquisitionDays, double collectionFraction, String discardedMaterialId) {
        public DurableRule {
            if (!Double.isFinite(serviceLifeDays) || serviceLifeDays < 1 || !Double.isFinite(acquisitionDays) || acquisitionDays < 1
                    || !Double.isFinite(collectionFraction) || collectionFraction < 0 || collectionFraction > 1
                    || discardedMaterialId == null || discardedMaterialId.isBlank())
                throw new IllegalArgumentException("Invalid household durable policy");
        }
    }
    public record Rates(double consumerKgPerPersonDay, double luxuryKgPerPersonDay, double durableUseMultiplier) {
        public Rates {
            if (!Double.isFinite(consumerKgPerPersonDay) || consumerKgPerPersonDay <= 0
                    || !Double.isFinite(luxuryKgPerPersonDay) || luxuryKgPerPersonDay < 0
                    || !Double.isFinite(durableUseMultiplier) || durableUseMultiplier < 1)
                throw new IllegalArgumentException("Invalid household demand rates");
        }
    }

    public record Needs(double consumerKg, double luxuryKg) {
        public Needs plus(Needs other) { return new Needs(consumerKg + other.consumerKg, luxuryKg + other.luxuryKg); }
        public Map<String, Double> materialsKg() { return Map.of("consumer_goods", consumerKg, "luxury_goods", luxuryKg); }
    }

    public HouseholdDemandPolicy {
        strata = Map.copyOf(strata); professionStrata = Map.copyOf(professionStrata);
        durables = Map.copyOf(durables);
        if (!durables.keySet().equals(Set.of("consumer_goods", "luxury_goods")))
            throw new IllegalArgumentException("Missing household durable policy");
        if (!strata.containsKey(defaultStratum) || !strata.keySet().containsAll(professionStrata.values()))
            throw new IllegalArgumentException("Unknown household consumption stratum");
    }

    public String stratum(String professionId) {
        return professionId == null ? defaultStratum : professionStrata.getOrDefault(professionId, defaultStratum);
    }

    /** Ownership reference quantities; longer use does not enlarge the household's desired possessions. */
    public Needs needs(String professionId, long headcount) {
        var rates = strata.get(stratum(professionId));
        return new Needs(Math.max(0, headcount) * rates.consumerKgPerPersonDay(),
                Math.max(0, headcount) * rates.luxuryKgPerPersonDay());
    }

    public double durableUseMultiplier(String profession) { return strata.get(stratum(profession)).durableUseMultiplier(); }
    public double serviceLifeDays(String material, String profession) {
        return durables.get(material).serviceLifeDays() * durableUseMultiplier(profession);
    }
    public Needs replacementNeeds(String profession, long headcount) {
        var reference = needs(profession, headcount); double use = durableUseMultiplier(profession);
        return new Needs(reference.consumerKg() / use, reference.luxuryKg() / use);
    }

    public Needs purchases(String profession, long headcount, HouseholdDurables goods) {
        var daily = needs(profession, headcount);
        return new Needs(purchase("consumer_goods", daily.consumerKg(), goods, profession),
                purchase("luxury_goods", daily.luxuryKg(), goods, profession));
    }
    private double purchase(String material, double daily, HouseholdDurables goods, String profession) {
        var rule = durables.get(material);
        double target = daily * rule.serviceLifeDays(), held = goods.assets().massKg(material);
        double retired = goods.retiredKg().getOrDefault(material, 0.0);
        double gap = Math.max(0, target - held);
        return Math.min(gap, retired + Math.max(0, target - held - retired)
                / (rule.acquisitionDays() * durableUseMultiplier(profession)));
    }
    public double fulfillment(String material, double daily, HouseholdDurables goods) {
        double target = daily * durables.get(material).serviceLifeDays();
        return target <= 0 ? 1 : Math.clamp(goods.assets().massKg(material) / target, 0, 1);
    }

    /** Reference replacement capacity, separate from temporary household acquisition/backlog demand. */
    public Needs replacementResidents(String bodyId, List<Population> populations) {
        return new HouseholdJobMobility().populationCohorts(bodyId, "", populations, Map.of()).stream()
                .map(c -> replacementNeeds(c.professionId(), c.headcount())).reduce(new Needs(0, 0), Needs::plus);
    }

    /** Uses current profession shares, or the same balanced fallback used to initialize households. */
    public Needs residents(String bodyId, String systemId, List<Population> populations,
                           List<HouseholdAccount> accounts) {
        var previous = new HashMap<String, HouseholdAccount>();
        accounts.forEach(a -> previous.put(a.key(), a));
        var cohorts = new HouseholdJobMobility().populationCohorts(bodyId, systemId, populations, previous);
        var counts = new TreeMap<String, Long>();
        cohorts.forEach(c -> counts.merge(bodyId + "/" + c.raceId() + "/" + c.professionId(), c.headcount(), Long::sum));
        var custody = HouseholdDurableCustody.allocate(bodyId, counts, previous);
        return counts.entrySet().stream().map(e -> {
            String profession = e.getKey().substring(e.getKey().lastIndexOf('/') + 1);
            var goods = custody.getOrDefault(e.getKey(), HouseholdDurables.empty());
            return purchases(profession, e.getValue(), goods.retire(goods.lastRetirementTurn() + 1, profession));
        }).reduce(new Needs(0, 0), Needs::plus);
    }

    public static HouseholdDemandPolicy load() { return Loaded.VALUE; }
    private static final class Loaded {
        static final HouseholdDemandPolicy VALUE = read();
        private static HouseholdDemandPolicy read() {
            try (var input = HouseholdDemandPolicy.class.getResourceAsStream("/household_demand_policy.json")) {
                if (input == null) throw new IOException("Missing household demand policy");
                return new ObjectMapper().readValue(input, HouseholdDemandPolicy.class);
            } catch (IOException failure) { throw new UncheckedIOException(failure); }
        }
    }
}
