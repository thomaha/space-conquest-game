package com.spaceconquest.engine.economy;

import java.util.Map;

/** Carries a household's income tier and history across profession changes. */
public final class HouseholdIncomeStatusInheritance {
    private HouseholdIncomeStatusInheritance() {}

    private record Source(String key, long residents, HouseholdIncomeStatus status) { }

    public static HouseholdIncomeStatus forNewProfession(String professionId, String targetStratum,
            Map<String, Long> sourceProfessionHeadcounts,
            Map<String, HouseholdIncomeStatus> sourceStatuses) {
        if (professionId == null || professionId.isBlank())
            throw new IllegalArgumentException("Missing target profession");
        if (sourceProfessionHeadcounts == null || sourceStatuses == null)
            throw new IllegalArgumentException("Missing income-status sources");
        var sources = sourceProfessionHeadcounts.entrySet().stream()
                .filter(entry -> entry.getValue() != null && entry.getValue() > 0
                        && sourceStatuses.containsKey(entry.getKey()))
                .map(entry -> new Source(entry.getKey(), entry.getValue(), sourceStatuses.get(entry.getKey())))
                .toList();
        if ("artisan".equals(professionId))
            return mergeSources(sources).withStratum("artisan");
        Source retained = sources.stream()
                .filter(source -> targetStratum.equals(source.status().stratumId()))
                .sorted((left, right) -> {
                    int tier = Integer.compare(rank(right.status().stratumId()), rank(left.status().stratumId()));
                    if (tier != 0) return tier;
                    int size = Long.compare(right.residents(), left.residents());
                    return size != 0 ? size : left.key().compareTo(right.key());
                })
                .findFirst().orElse(null);
        if (retained != null) return retained.status();
        Source artisanSource = sources.stream().filter(source -> "artisan".equals(source.status().stratumId()))
                .sorted((left, right) -> Long.compare(right.residents(), left.residents()))
                .findFirst().orElse(null);
        return artisanSource == null ? HouseholdIncomeStatus.starting(professionId, targetStratum)
                : artisanSource.status().withStratum(targetStratum);
    }

    private static HouseholdIncomeStatus mergeSources(java.util.List<Source> sources) {
        if (sources.isEmpty()) return HouseholdIncomeStatus.starting("artisan");
        long lastTurn = sources.stream().mapToLong(source -> source.status().lastRecordedTurn()).max().orElse(-1);
        return new HouseholdIncomeStatus("artisan",
                mergeHistory(sources, HouseholdIncomeStatus::recentDailyIncomePerResidentCredits),
                mergeHistory(sources, HouseholdIncomeStatus::recentDailyTaxableArtisanIncomePerResidentCredits),
                mergeHistory(sources, HouseholdIncomeStatus::recentDailyPreWelfareIncomePerResidentCredits),
                lastTurn, sources.stream().mapToDouble(source -> source.status().dividendIncomeCredits()).sum());
    }

    private static java.util.List<Double> mergeHistory(java.util.List<Source> sources,
            java.util.function.Function<HouseholdIncomeStatus, java.util.List<Double>> history) {
        int days = sources.stream().mapToInt(source -> history.apply(source.status()).size()).max().orElse(0);
        var merged = new java.util.ArrayList<Double>(days);
        for (int day = 0; day < days; day++) {
            double credits = 0;
            long residents = 0;
            for (Source source : sources) {
                var values = history.apply(source.status());
                int index = day - (days - values.size());
                if (index < 0) continue;
                credits += values.get(index) * source.residents();
                residents += source.residents();
            }
            merged.add(residents == 0 ? 0 : credits / residents);
        }
        return java.util.List.copyOf(merged);
    }

    private static int rank(String stratum) {
        return switch (stratum) {
            case "affluent" -> 2;
            case "comfortable" -> 1;
            default -> 0;
        };
    }
}
