package com.spaceconquest.engine.economy;

import java.util.*;

/** Reassigns only existing custody when local profession shares change; no inter-body transfers. */
public final class HouseholdDurableCustody {
    private HouseholdDurableCustody() {}
    public static Map<String, HouseholdDurables> allocate(String body, Map<String, Long> counts,
                                                         Map<String, HouseholdAccount> previous) {
        var result = new TreeMap<String, HouseholdDurables>();
        var races = new TreeSet<String>();
        previous.values().stream().filter(a -> a.bodyId().equals(body)).forEach(a -> races.add(a.raceId()));
        counts.keySet().forEach(key -> races.add(key.substring(body.length() + 1, key.lastIndexOf('/'))));
        for (String race : races) {
            String prefix = body + "/" + race + "/";
            var surplus = new TreeMap<String, HouseholdDurables>();
            var growing = new TreeMap<String, Long>();
            double leaving = 0, entering = 0;
            var pool = HouseholdDurables.empty();
            for (var old : previous.values()) {
                if (!old.key().startsWith(prefix)) continue;
                long current = counts.getOrDefault(old.key(), 0L);
                double fraction = old.headcount() == 0 ? 1 : Math.min(1, (double) current / old.headcount());
                result.put(old.key(), old.durables().scale(fraction));
                if (fraction < 1) {
                    var extra = old.durables().scale(1 - fraction);
                    surplus.put(old.key(), extra); pool = pool.plus(extra);
                    leaving += old.headcount() - current;
                }
            }
            for (var entry : counts.entrySet()) {
                if (!entry.getKey().startsWith(prefix)) continue;
                var old = previous.get(entry.getKey());
                long extra = Math.max(0, entry.getValue() - (old == null ? 0 : old.headcount()));
                if (extra > 0) { growing.put(entry.getKey(), extra); entering += extra; }
            }
            double denominator = Math.max(leaving, entering);
            if (denominator > 0) {
                for (var entry : growing.entrySet()) result.merge(entry.getKey(), pool.scale(entry.getValue() / denominator), HouseholdDurables::plus);
                double remaining = 1 - entering / denominator;
                if (remaining > 0) for (var entry : surplus.entrySet())
                    result.merge(entry.getKey(), entry.getValue().scale(remaining), HouseholdDurables::plus);
            }
        }
        return Map.copyOf(result);
    }
}
