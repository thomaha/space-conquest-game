package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.PhysicalUnitRounding;
import com.spaceconquest.engine.Population;
import java.io.*;
import java.util.*;

/** Shared household stock references and retirement rules; wallets and local stock bound purchases. */
public record HouseholdDemandPolicy(String defaultStratum, Map<String, Rates> strata,
                                    Map<String, String> professionStrata, Map<String, Double> professionConsumerGoodsMultipliers,
                                    Map<String, DurableRule> durables) {
    public record EmbeddedComponent(double kgPerKg, String discardedMaterialId, Double collectionFraction,
                                    String collectionApplicationId, Double collectionFractionPerLevel) {
        public EmbeddedComponent(double kgPerKg, String discardedMaterialId) {
            this(kgPerKg, discardedMaterialId, null, null, null);
        }
        public EmbeddedComponent {
            if (!Double.isFinite(kgPerKg) || kgPerKg <= 0 || kgPerKg >= 1
                    || discardedMaterialId == null || discardedMaterialId.isBlank()
                    || collectionFraction != null && (!Double.isFinite(collectionFraction)
                    || collectionFraction < 0 || collectionFraction > 1)
                    || collectionFractionPerLevel != null && (!Double.isFinite(collectionFractionPerLevel)
                    || collectionFractionPerLevel < 0 || collectionFractionPerLevel > 1))
                throw new IllegalArgumentException("Invalid embedded household component");
        }
        public double collectionFraction(double defaultFraction, Map<String, Integer> applicationLevels) {
            double base = collectionFraction == null ? defaultFraction : collectionFraction;
            if (collectionApplicationId == null) return base;
            int level = applicationLevels.getOrDefault(collectionApplicationId, 0);
            if (level <= 0) return 0;
            double improvement = collectionFractionPerLevel == null ? 0 : collectionFractionPerLevel;
            return Math.min(1, base + (level - 1) * improvement);
        }
    }
    public record DurableRule(double serviceLifeDays, double stockTargetDays, double acquisitionDays, double collectionFraction,
                              String discardedMaterialId, Map<String, EmbeddedComponent> embeddedComponents) {
        public DurableRule(double serviceLifeDays, double acquisitionDays, double collectionFraction, String discardedMaterialId) {
            this(serviceLifeDays, serviceLifeDays, acquisitionDays, collectionFraction, discardedMaterialId, Map.of());
        }
        public DurableRule(double serviceLifeDays, double acquisitionDays, double collectionFraction, String discardedMaterialId,
                           Map<String, EmbeddedComponent> embeddedComponents) {
            this(serviceLifeDays, serviceLifeDays, acquisitionDays, collectionFraction, discardedMaterialId, embeddedComponents);
        }
        public DurableRule {
            if (!Double.isFinite(serviceLifeDays) || serviceLifeDays < 1
                    || !Double.isFinite(stockTargetDays) || stockTargetDays < 1
                    || !Double.isFinite(acquisitionDays) || acquisitionDays < 1
                    || !Double.isFinite(collectionFraction) || collectionFraction < 0 || collectionFraction > 1
                    || discardedMaterialId == null || discardedMaterialId.isBlank())
                throw new IllegalArgumentException("Invalid household durable policy");
            embeddedComponents = embeddedComponents == null ? Map.of() : Map.copyOf(embeddedComponents);
            double componentFraction = embeddedComponents.values().stream().mapToDouble(EmbeddedComponent::kgPerKg).sum();
            if (!Double.isFinite(componentFraction) || componentFraction >= 1)
                throw new IllegalArgumentException("Invalid embedded household component total");
        }
        public double embeddedComponentFraction() {
            return embeddedComponents.values().stream().mapToDouble(EmbeddedComponent::kgPerKg).sum();
        }
        public com.spaceconquest.engine.industry.OreAssay remainderAssay(
                com.spaceconquest.engine.industry.OreAssay productAssay) {
            return remainderAssay(productAssay, embeddedComponents);
        }
        public com.spaceconquest.engine.industry.OreAssay remainderAssay(
                com.spaceconquest.engine.industry.OreAssay productAssay,
                Map<String, EmbeddedComponent> recoveredComponents) {
            if (recoveredComponents.isEmpty()) return productAssay;
            var remaining = new TreeMap<>(productAssay.elementsKg(1));
            for (var component : recoveredComponents.entrySet()) {
                var componentElements = com.spaceconquest.engine.industry.OreAssay.standard(component.getKey())
                        .elementsKg(component.getValue().kgPerKg());
                componentElements.forEach((element, kg) -> remaining.merge(element, -kg, Double::sum));
            }
            if (remaining.values().stream().anyMatch(kg -> kg < -1e-9))
                throw new IllegalArgumentException("Embedded components exceed household product assay");
            double recoveredFraction = recoveredComponents.values().stream()
                    .mapToDouble(EmbeddedComponent::kgPerKg).sum();
            double remainingMass = 1 - recoveredFraction;
            var percentages = new TreeMap<String, Double>();
            remaining.forEach((element, kg) -> { if (kg > 1e-12) percentages.put(element, kg / remainingMass * 100); });
            return new com.spaceconquest.engine.industry.OreAssay(percentages);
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
        professionConsumerGoodsMultipliers = professionConsumerGoodsMultipliers == null
                ? Map.of() : Map.copyOf(professionConsumerGoodsMultipliers);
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
        return needsForProfessionAndStratum(professionId, stratum(professionId), headcount);
    }

    public Needs needsForProfessionAndStratum(String professionId, String incomeStratum, long headcount) {
        var standard = needsForStratum(incomeStratum, headcount);
        return new Needs(standard.consumerKg() * consumerGoodsMultiplier(professionId), standard.luxuryKg());
    }

    private double consumerGoodsMultiplier(String professionId) {
        double multiplier = professionConsumerGoodsMultipliers.getOrDefault(professionId, 1.0);
        if (!Double.isFinite(multiplier) || multiplier < 0 || multiplier > 1)
            throw new IllegalArgumentException("Invalid profession consumer-goods multiplier: " + professionId);
        return multiplier;
    }

    public Needs needsForStratum(String stratum, long headcount) {
        var rates = strata.getOrDefault(stratum, strata.get(defaultStratum));
        return new Needs(Math.max(0, headcount) * rates.consumerKgPerPersonDay(),
                Math.max(0, headcount) * rates.luxuryKgPerPersonDay());
    }

    public double durableUseMultiplier(String profession) {
        return durableUseMultiplierForStratum(stratum(profession));
    }
    public double durableUseMultiplierForStratum(String stratum) {
        return strata.getOrDefault(stratum, strata.get(defaultStratum)).durableUseMultiplier();
    }
    public double serviceLifeDays(String material, String profession) {
        return serviceLifeDaysForStratum(material, stratum(profession));
    }
    public double serviceLifeDaysForStratum(String material, String stratum) {
        return durables.get(material).serviceLifeDays() * durableUseMultiplierForStratum(stratum);
    }
    public double stockTargetKg(String material, double dailyReferenceKg) {
        if (!Double.isFinite(dailyReferenceKg) || dailyReferenceKg < 0)
            throw new IllegalArgumentException("Invalid household stock reference");
        return dailyReferenceKg * durables.get(material).stockTargetDays();
    }
    public double stockTargetKgForStratum(String material, String stratum, long residents) {
        double daily = needsForStratum(stratum, residents).materialsKg().getOrDefault(material, 0.0);
        return stockTargetKg(material, daily);
    }
    public double stockTargetKgForProfession(String material, String profession, long residents) {
        return stockTargetKg(material, needs(profession, residents).materialsKg().getOrDefault(material, 0.0));
    }
    public double stockTargetKgForProfessionAndStratum(String material, String profession, String stratum,
                                                        long residents) {
        return stockTargetKg(material, needsForProfessionAndStratum(profession, stratum, residents)
                .materialsKg().getOrDefault(material, 0.0));
    }
    public Needs replacementNeeds(String profession, long headcount) {
        var reference = needs(profession, headcount); double use = durableUseMultiplier(profession);
        return new Needs(replacement("consumer_goods", reference.consumerKg(), use),
                replacement("luxury_goods", reference.luxuryKg(), use));
    }
    public Needs replacementNeedsForStratum(String stratum, long headcount) {
        var reference = needsForStratum(stratum, headcount); double use = durableUseMultiplierForStratum(stratum);
        return new Needs(replacement("consumer_goods", reference.consumerKg(), use),
                replacement("luxury_goods", reference.luxuryKg(), use));
    }
    private double replacement(String material, double dailyReference, double use) {
        var rule = durables.get(material);
        return stockTargetKg(material, dailyReference) / (rule.serviceLifeDays() * use);
    }

    public Needs purchases(String profession, long headcount, HouseholdDurables goods) {
        return purchasesForProfessionAndStratum(profession, stratum(profession), headcount, goods);
    }
    public Needs purchasesForProfessionAndStratum(String profession, String stratum, long headcount,
                                                   HouseholdDurables goods) {
        var daily = needsForProfessionAndStratum(profession, stratum, headcount);
        return new Needs(purchase("consumer_goods", daily.consumerKg(), goods, stratum),
                purchase("luxury_goods", daily.luxuryKg(), goods, stratum));
    }
    public Needs purchasesForStratum(String stratum, long headcount, HouseholdDurables goods) {
        var daily = needsForStratum(stratum, headcount);
        return new Needs(purchase("consumer_goods", daily.consumerKg(), goods, stratum),
                purchase("luxury_goods", daily.luxuryKg(), goods, stratum));
    }
    private double purchase(String material, double daily, HouseholdDurables goods, String stratum) {
        return purchase(material, daily, goods, stratum, 1.0);
    }

    private double purchase(String material, double daily, HouseholdDurables goods, String stratum,
                            double targetMultiplier) {
        return purchaseFromCustody(material, daily, goods.assets().massKg(material),
                goods.retiredKg().getOrDefault(material, 0.0), stratum, targetMultiplier);
    }

    private double purchaseFromCustody(String material, double daily, double held, double retired,
                                       String stratum, double targetMultiplier) {
        var rule = durables.get(material);
        double target = stockTargetKg(material, daily) * targetMultiplier;
        double gap = Math.max(0, target - held);
        return PhysicalUnitRounding.kilograms(Math.min(gap, retired + Math.max(0, target - held - retired)
                / (rule.acquisitionDays() * durableUseMultiplierForStratum(stratum))));
    }

    /** Demand-only equivalent of purchases after today's wear, without material recovery bookkeeping. */
    public Needs purchasesAfterDailyWear(String profession, long headcount, HouseholdDurables goods) {
        return purchasesAfterDailyWearForProfessionAndStratum(profession, stratum(profession), headcount, goods);
    }

    public Needs purchasesAfterDailyWearForProfessionAndStratum(String profession, String stratum,
                                                                  long headcount, HouseholdDurables goods) {
        var daily = needsForProfessionAndStratum(profession, stratum, headcount);
        return new Needs(projectedPurchase("consumer_goods", daily.consumerKg(), stratum, goods),
                projectedPurchase("luxury_goods", daily.luxuryKg(), stratum, goods));
    }

    private double projectedPurchase(String material, double daily, String stratum,
                                     HouseholdDurables goods) {
        double current = goods.assets().massKg(material);
        double wear = 1.0 / serviceLifeDaysForStratum(material, stratum);
        double remaining = wear < 1.0
                ? PhysicalUnitRounding.kilograms(current * (1.0 - wear)) : 0.0;
        double retired = PhysicalUnitRounding.kilograms(current * wear);
        return purchaseFromCustody(material, daily, remaining, retired, stratum, 1.0);
    }

    public double optionalConsumerGoodsPurchase(String profession, long residents, HouseholdDurables goods) {
        return optionalConsumerGoodsPurchaseForProfessionAndStratum(
                profession, stratum(profession), residents, goods);
    }

    public double optionalConsumerGoodsPurchaseForProfessionAndStratum(String profession, String stratum,
                                                                       long residents, HouseholdDurables goods) {
        var daily = needsForProfessionAndStratum(profession, stratum, residents).consumerKg();
        double targetRatio = ServiceSectorPolicy.load().fullSurplusCoverageRatio();
        return Math.max(0.0, purchase("consumer_goods", daily, goods, stratum, targetRatio)
                - purchase("consumer_goods", daily, goods, stratum));
    }

    public double optionalConsumerGoodsPurchaseForStratum(String stratum, long residents, HouseholdDurables goods) {
        var daily = needsForStratum(stratum, residents).consumerKg();
        double targetRatio = ServiceSectorPolicy.load().fullSurplusCoverageRatio();
        return Math.max(0.0, purchase("consumer_goods", daily, goods, stratum, targetRatio)
                - purchase("consumer_goods", daily, goods, stratum));
    }

    public double coverageRatio(String material, String profession, long residents, HouseholdDurables goods) {
        return coverageRatioForProfessionAndStratum(material, profession, stratum(profession), residents, goods);
    }
    public double coverageRatioForProfessionAndStratum(String material, String profession, String stratum,
                                                        long residents, HouseholdDurables goods) {
        double baseline = stockTargetKgForProfessionAndStratum(material, profession, stratum, residents);
        return baseline <= 0 ? 1.0 : goods.assets().massKg(material) / baseline;
    }
    public double coverageRatioForStratum(String material, String stratum, long residents, HouseholdDurables goods) {
        double baseline = stockTargetKgForStratum(material, stratum, residents);
        return baseline <= 0 ? 1.0 : goods.assets().massKg(material) / baseline;
    }
    public double fulfillment(String material, double daily, HouseholdDurables goods) {
        double target = stockTargetKg(material, daily);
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
        cohorts.forEach(c -> counts.merge(HouseholdAccount.key(bodyId, c.raceId(), c.professionId(),
                c.incomeStratumId()), c.headcount(), Long::sum));
        var custody = HouseholdDurableCustody.allocate(bodyId, counts, previous);
        Needs total = new Needs(0, 0);
        for (var entry : counts.entrySet()) {
            String[] keyParts = entry.getKey().split("/", 4);
            String profession = keyParts[2];
            HouseholdAccount account = previous.get(entry.getKey());
            String incomeStratum = account == null ? keyParts[3] : account.incomeStratum();
            var goods = custody.getOrDefault(entry.getKey(), HouseholdDurables.empty());
            total = total.plus(purchasesAfterDailyWearForProfessionAndStratum(
                    profession, incomeStratum, entry.getValue(), goods));
        }
        return total;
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
