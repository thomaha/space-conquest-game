package com.spaceconquest.engine.economy;

import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** Keeps existing household cash with people when their profession group changes locally. */
public final class HouseholdSavingsCustody {
    private HouseholdSavingsCustody() {}

    public static Map<String, Double> allocate(String body, Map<String, Long> counts,
                                               Map<String, HouseholdAccount> previous) {
        return allocate(body, counts, previous,
                ArtisanLabourPolicy.load().artisanEntrySavingsRetentionFraction());
    }

    static Map<String, Double> allocate(String body, Map<String, Long> counts,
                                        Map<String, HouseholdAccount> previous,
                                        double artisanEntrySavingsRetentionFraction) {
        if (!Double.isFinite(artisanEntrySavingsRetentionFraction)
                || artisanEntrySavingsRetentionFraction < 0 || artisanEntrySavingsRetentionFraction > 1)
            throw new IllegalArgumentException("Invalid artisan savings retention fraction");
        var result = new TreeMap<String, Double>();
        var races = new TreeSet<String>();
        previous.values().stream().filter(account -> account.bodyId().equals(body))
                .forEach(account -> races.add(account.raceId()));
        counts.keySet().forEach(key -> races.add(raceFromKey(body, key)));
        for (String race : races) allocateRace(body, race, counts, previous, result,
                artisanEntrySavingsRetentionFraction);
        reconcileRounding(body, previous, result);
        return Map.copyOf(result);
    }

    private static void reconcileRounding(String body, Map<String, HouseholdAccount> previous,
                                          Map<String, Double> allocated) {
        var keys = new TreeSet<String>();
        previous.values().stream().filter(account -> account.bodyId().equals(body))
                .map(HouseholdAccount::key).forEach(keys::add);
        allocated.keySet().stream().filter(key -> key.startsWith(body + "/")).forEach(keys::add);
        for (int attempt = 0; attempt < 3; attempt++) {
            double inflow = 0.0, outflow = 0.0, largestInflow = 0.0, largestOutflow = 0.0;
            String inflowKey = null, outflowKey = null;
            for (String key : keys) {
                double before = previous.containsKey(key) ? previous.get(key).savingsCredits() : 0.0;
                double after = allocated.getOrDefault(key, before);
                double change = after - before;
                if (change > 1e-8) {
                    inflow += change;
                    if (change > largestInflow) { largestInflow = change; inflowKey = key; }
                } else if (change < -1e-8) {
                    outflow -= change;
                    if (-change > largestOutflow) { largestOutflow = -change; outflowKey = key; }
                }
            }
            double residual = inflow - outflow;
            if (Math.abs(residual) <= 1e-12) return;
            double grossFlow = Math.max(inflow, outflow);
            double tolerance = Math.max(1e-3, Math.max(grossFlow * 1e-9,
                    Math.ulp(grossFlow) * (keys.size() + 2.0)));
            if (Math.abs(residual) > tolerance)
                throw new IllegalStateException("Household savings custody changed local cash by " + residual);
            String key = residual > 0.0 ? inflowKey : outflowKey;
            if (key == null) throw new IllegalStateException("Cannot reconcile household savings rounding residue");
            double before = previous.containsKey(key) ? previous.get(key).savingsCredits() : 0.0;
            double after = allocated.getOrDefault(key, before) - residual;
            if (after < 0.0) throw new IllegalStateException("Cannot reconcile household savings rounding residue");
            allocated.put(key, after);
        }
    }

    private static void allocateRace(String body, String race, Map<String, Long> counts,
                                     Map<String, HouseholdAccount> previous, Map<String, Double> result,
                                     double artisanEntrySavingsRetentionFraction) {
        String prefix = body + "/" + race + "/";
        var surplus = new TreeMap<String, Double>();
        var growing = new TreeMap<String, Long>();
        double leaving = 0.0;
        double entering = 0.0;
        double pool = 0.0;
        double artisanSavingsHeldBack = 0.0;
        for (HouseholdAccount old : previous.values()) {
            if (!old.key().startsWith(prefix)) continue;
            long current = counts.getOrDefault(old.key(), 0L);
            if (current == 0) {
                result.put(old.key(), old.savingsCredits());
                continue;
            }
            double fraction = old.headcount() == 0 ? 1.0
                    : Math.min(1.0, (double) current / old.headcount());
            result.put(old.key(), old.savingsCredits() * fraction);
            if (fraction < 1.0) {
                double leavingCredits = old.savingsCredits() * (1.0 - fraction);
                surplus.put(old.key(), leavingCredits);
                pool += leavingCredits;
                leaving += old.headcount() - current;
            }
        }
        for (var entry : counts.entrySet()) {
            if (!entry.getKey().startsWith(prefix)) continue;
            HouseholdAccount old = previous.get(entry.getKey());
            long extra = Math.max(0L, entry.getValue() - (old == null ? 0 : old.headcount()));
            if (extra > 0) {
                growing.put(entry.getKey(), extra);
                entering += extra;
            }
        }
        double denominator = Math.max(leaving, entering);
        if (denominator <= 0.0) return;
        for (var entry : growing.entrySet()) {
            double transferredSavings = pool * entry.getValue() / denominator;
            if (isArtisanKey(entry.getKey())) {
                double allowed = transferredSavings * artisanEntrySavingsRetentionFraction;
                artisanSavingsHeldBack += transferredSavings - allowed;
                transferredSavings = allowed;
            }
            result.merge(entry.getKey(), transferredSavings, Double::sum);
        }
        double retainedShare = Math.max(0.0, 1.0 - entering / denominator)
                + (pool <= 0 ? 0 : artisanSavingsHeldBack / pool);
        if (retainedShare > 0.0) surplus.forEach((key, credits) ->
                result.merge(key, credits * retainedShare, Double::sum));
    }

    private static boolean isArtisanKey(String key) {
        return key.contains("/artisan/");
    }

    private static String raceFromKey(String body, String key) {
        int start = body.length() + 1;
        int end = key.indexOf('/', start);
        if (!key.startsWith(body + "/") || end <= start)
            throw new IllegalArgumentException("Household key does not match body: " + key);
        return key.substring(start, end);
    }
}
