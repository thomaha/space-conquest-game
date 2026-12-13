package com.spaceconquest.frontend.empire;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.WorkforceSkillPolicy;
import com.spaceconquest.frontend.PlanetaryBodyEntry;
import com.spaceconquest.frontend.LocalizationCatalog;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.TreeMap;

/** Snapshot-only demographic and household report for one planetary body. */
final class PlanetPeoplePanel {
    VBox build(PlanetaryBodyEntry body, GameState state) {
        VBox content = new VBox(12);
        com.spaceconquest.frontend.AccessibleUi.apply(content);
        List<Population> populations = body.isMoon()
                ? (body.moon() == null ? List.of() : body.moon().populations())
                : (body.planet() == null ? List.of() : body.planet().populations());
        List<HouseholdAccount> households = state == null ? List.of() : state.householdAccounts().stream()
                .filter(account -> body.id().equals(account.bodyId())).toList();
        content.getChildren().add(demographics(populations));
        content.getChildren().add(households(households));
        if (!households.isEmpty()) content.getChildren().add(householdGroups(households));
        return content;
    }

    private VBox demographics(List<Population> populations) {
        VBox card = card(text("demographics.title"));
        if (populations == null || populations.isEmpty()) {
            row(card, text("demographics.population"), text("demographics.no_residents"));
            return card;
        }
        long children = 0;
        long adults = 0;
        long elders = 0;
        long disabledChildren = 0;
        long disabledAdults = 0;
        long disabledElders = 0;
        for (Population population : populations) {
            if (population.ageGroups() == null) continue;
            long raceCount = population.totalCount();
            row(card, com.spaceconquest.frontend.PeopleDisplayNames.race(population.raceId()),
                    LocalizationCatalog.format("ui.planet.people.population_count", String.format("%,d", raceCount)));
            row(card, text("demographics.disabled_residents"), LocalizationCatalog.format(
                    "ui.planet.people.disabled_residents_value", String.format("%,d", population.disabledCount()),
                    percent(raceCount == 0 ? 0 : (double) population.disabledCount() / raceCount)));
            for (Map.Entry<Integer, Long> age : population.ageGroups().entrySet()) {
                long disabled = population.disabledAgeGroups().getOrDefault(age.getKey(), 0L);
                if (age.getKey() < 15) {
                    children += age.getValue();
                    disabledChildren += disabled;
                } else if (age.getKey() < 60) {
                    adults += age.getValue();
                    disabledAdults += disabled;
                } else {
                    elders += age.getValue();
                    disabledElders += disabled;
                }
            }
        }
        row(card, text("demographics.ages_0_14"), ageBandSummary(children, disabledChildren));
        row(card, text("demographics.ages_15_59"), ageBandSummary(adults, disabledAdults));
        row(card, text("demographics.ages_60_plus"), ageBandSummary(elders, disabledElders));
        return card;
    }

    private String ageBandSummary(long population, long disabled) {
        return LocalizationCatalog.format("ui.planet.people.age_group_population", String.format("%,d", population),
                String.format("%,d", disabled), percent(population == 0 ? 0 : (double) disabled / population));
    }

    private VBox householdGroups(List<HouseholdAccount> accounts) {
        VBox card = card(text("groups.title"));
        accounts.stream().filter(account -> account.headcount() > 0)
                .sorted(java.util.Comparator.comparing(HouseholdAccount::raceId)
                        .thenComparing(HouseholdAccount::professionId))
                .forEach(account -> {
                    String group = com.spaceconquest.frontend.PeopleDisplayNames.race(account.raceId()) + " / "
                            + com.spaceconquest.frontend.PeopleDisplayNames.profession(account.professionId());
                    row(card, group, LocalizationCatalog.format("ui.planet.people.group_summary",
                            String.format("%,d", account.headcount()), String.format("%,d", account.employment().publicWorkers()),
                            String.format("%,d", account.employment().industryWorkers()), String.format("%,d", account.employment().unemployedWorkers())));
                    row(card, text("groups.wellbeing_subsistence"), percent(account.wellbeing().wellbeingIndex())
                            + " / " + percent(account.wellbeing().subsistence().coverage()));
                    row(card, text("groups.education_service_satisfaction"),
                            percent(account.wellbeing().educationServiceSatisfaction()));
                    row(card, text("groups.health_service_satisfaction"),
                            percent(account.wellbeing().healthServiceSatisfaction()));
                    row(card, text("groups.general_service_satisfaction"),
                            percent(account.wellbeing().generalServiceSatisfaction()));
                    row(card, text("groups.consumer_goods_satisfaction"),
                            percent(account.wellbeing().consumerGoodsSatisfaction()));
                    row(card, text("groups.service_goods_happiness_modifier"),
                            signedPercent(serviceGoodsHappinessModifier(account)));
                    var skills = account.skills();
                    row(card, text("groups.education_proficiency"), skills == null
                            ? text("households.not_recorded_value")
                            : LocalizationCatalog.format("ui.planet.people.groups.education_proficiency_values",
                                    skills.education(), skills.proficiency()));
                    row(card, text("groups.wages_savings"), credits(account.wageIncomeCredits())
                            + " / " + credits(account.savingsCredits()));
                    row(card, text("groups.service_spending"), credits(account.serviceSpendingCredits()));
                });
        return card;
    }

    private VBox households(List<HouseholdAccount> accounts) {
        VBox card = card(text("households.title"));
        if (accounts.isEmpty()) {
            row(card, text("households.data"), text("households.unavailable"));
            return card;
        }
        long people = accounts.stream().mapToLong(HouseholdAccount::headcount).sum();
        long working = accounts.stream().mapToLong(a -> a.employment().workingAge()).sum();
        long publicJobs = accounts.stream().mapToLong(a -> a.employment().publicWorkers()).sum();
        long industryJobs = accounts.stream().mapToLong(a -> a.employment().industryWorkers()).sum();
        long unemployed = accounts.stream().mapToLong(a -> a.employment().unemployedWorkers()).sum();
        row(card, text("households.wellbeing"), weightedPercent(accounts, Metric.WELLBEING, people));
        row(card, text("households.education"), weightedPercent(accounts, Metric.EDUCATION, people));
        row(card, text("households.education_service_satisfaction"),
                weightedPercent(accounts, Metric.EDUCATION_SERVICE, people));
        row(card, text("households.health_service_satisfaction"),
                weightedPercent(accounts, Metric.HEALTH_SERVICE, people));
        row(card, text("households.general_service_satisfaction"),
                weightedPercent(accounts, Metric.GENERAL_SERVICE, people));
        row(card, text("households.consumer_goods_satisfaction"),
                weightedPercent(accounts, Metric.CONSUMER_GOODS, people));
        row(card, text("households.service_goods_happiness_modifier"),
                weightedPercent(accounts, Metric.SERVICE_GOODS_HAPPINESS, people));
        var teaching = WorkforceSkillPolicy.teachingService(accounts);
        if (teaching.requiredTeachers() > 0) {
            boolean recorded = accounts.stream().anyMatch(account -> account.headcount() > 0
                    && (account.skills() != null || account.employment().workingAge() > 0));
            row(card, text("households.teaching_coverage"), recorded
                    ? LocalizationCatalog.format("ui.planet.people.households.teaching_coverage_values",
                            teaching.paidTeachers(), teaching.requiredTeachers(), teaching.coverage())
                    : text("households.not_recorded_value"));
        }
        row(card, text("households.subsistence_met"), weightedPercent(accounts, Metric.SUBSISTENCE, people));
        row(card, text("households.essential_supplies_met"), weightedPercent(accounts, Metric.MATERIAL, people));
        row(card, text("households.basic_requirements_met"), weightedPercent(accounts, Metric.SECONDARY, people));
        row(card, text("households.luxury_requirements_met"), weightedPercent(accounts, Metric.LUXURY, people));
        row(card, text("households.finer_food_met"), weightedPercent(accounts, Metric.FINE_FOOD, people));
        row(card, text("households.exclusive_food_met"), weightedPercent(accounts, Metric.EXCLUSIVE_FOOD, people));
        row(card, text("households.subsistence_deaths"), String.format("%,d", accounts.stream()
                .mapToLong(a -> a.wellbeing().subsistence().deathsToday()).sum()));
        row(card, text("households.electricity_met"), weightedPercent(accounts, Metric.ELECTRICITY, people));
        if (hasWaterSettlements(accounts)) {
            row(card, text("households.drinking_water_met"), weightedPercent(accounts, Metric.WATER, people));
            row(card, text("households.sanitation_coverage"), weightedPercent(accounts, Metric.SANITATION, people));
            row(card, text("households.wastewater_waiting"), LocalizationCatalog.format("ui.planet.people.mass_kg",
                    String.format("%,.1f", accounts.stream()
                            .flatMap(a -> a.water().wastewater().lots().stream()).mapToDouble(l -> l.massKg()).sum())));
            row(card, text("households.wastewater_disposed"), LocalizationCatalog.format("ui.planet.people.mass_kg",
                    String.format("%,.1f", accounts.stream()
                            .mapToDouble(a -> a.water().unmanagedWasteDisposedKg()).sum())));
            row(card, text("households.wastewater_receipts"), credits(accounts.stream().mapToDouble(a -> a.water().salesCredits()).sum()));
        } else {
            row(card, text("households.water_data"), text("households.not_recorded"));
        }
        row(card, text("households.ordinary_goods_met"), weightedPercent(accounts, Metric.OWNED_ORDINARY, people));
        row(card, text("households.luxury_goods_met"), weightedPercent(accounts, Metric.OWNED_LUXURY, people));
        if (hasDurableSettlements(accounts)) {
            row(card, text("households.owned_goods"), LocalizationCatalog.format("ui.planet.people.mass_kg_pair",
                    String.format("%,.1f", accounts.stream().mapToDouble(a -> a.durables().assets().massKg("consumer_goods")).sum()),
                    String.format("%,.1f", accounts.stream().mapToDouble(a -> a.durables().assets().massKg("luxury_goods")).sum())));
            row(card, text("households.collected_goods"), LocalizationCatalog.format("ui.planet.people.mass_kg",
                    String.format("%,.1f", accounts.stream()
                            .flatMap(a -> a.durables().collected().lots().stream()).mapToDouble(l -> l.massKg()).sum())));
            row(card, text("households.recycling_sales"), credits(accounts.stream().mapToDouble(a -> a.durables().recyclingSalesCredits()).sum()));
        } else {
            row(card, text("households.durable_data"), text("households.not_recorded"));
        }
        row(card, text("households.working_age"), String.format("%,d", working));
        row(card, text("households.public_jobs"), String.format("%,d", publicJobs));
        row(card, text("households.industry_jobs"), String.format("%,d", industryJobs));
        row(card, text("households.unemployed"), working == 0 ? LocalizationCatalog.format("ui.planet.people.rate_unavailable", String.format("%,d", unemployed))
                : LocalizationCatalog.format("ui.planet.people.unemployed_rate", String.format("%,d", unemployed), String.format("%.1f", 100.0 * unemployed / working)));
        row(card, text("households.wages"), credits(accounts.stream().mapToDouble(HouseholdAccount::wageIncomeCredits).sum()));
        row(card, text("households.welfare"), credits(accounts.stream().mapToDouble(HouseholdAccount::welfareIncomeCredits).sum()));
        row(card, text("households.income_tax"), credits(accounts.stream().mapToDouble(HouseholdAccount::incomeTaxPaidCredits).sum()));
        row(card, text("households.goods_power_spending"), credits(accounts.stream().mapToDouble(
                a -> a.marketSpendingCredits() + a.electricitySpendingCredits()).sum()));
        row(card, text("households.service_spending"),
                credits(accounts.stream().mapToDouble(HouseholdAccount::serviceSpendingCredits).sum()));
        row(card, text("households.savings"), credits(accounts.stream().mapToDouble(HouseholdAccount::savingsCredits).sum()));
        Map<String, Double> unmet = new TreeMap<>();
        for (HouseholdAccount account : accounts) {
            account.unmetBasicKg().forEach((good, kg) -> unmet.merge(good, kg, Double::sum));
        }
        unmet.forEach((good, kg) -> {
            if (kg > 0.001) row(card, LocalizationCatalog.format("ui.planet.people.unmet_good",
                    com.spaceconquest.frontend.MaterialDisplayNames.name(good)),
                    LocalizationCatalog.format("ui.planet.people.kg_last_day", String.format("%,.1f", kg)));
        });
        return card;
    }

    private enum Metric { WELLBEING, EDUCATION, EDUCATION_SERVICE, HEALTH_SERVICE, GENERAL_SERVICE, CONSUMER_GOODS, SERVICE_GOODS_HAPPINESS, MATERIAL, ELECTRICITY, SECONDARY, LUXURY, WATER, SANITATION,
        SUBSISTENCE, FINE_FOOD, EXCLUSIVE_FOOD, OWNED_ORDINARY, OWNED_LUXURY }

    private boolean hasWaterSettlements(List<HouseholdAccount> accounts) {
        return accounts.stream().allMatch(account -> account.water().lastProcessedTurn() >= 0);
    }

    private boolean hasDurableSettlements(List<HouseholdAccount> accounts) {
        return accounts.stream().allMatch(account -> account.durables().lastRetirementTurn() >= 0);
    }

    private String weightedPercent(List<HouseholdAccount> accounts, Metric metric, long total) {
        if (total == 0) return text("households.not_recorded_value");
        double sum = 0.0;
        for (HouseholdAccount account : accounts) {
            if (account.headcount() <= 0) continue;
            Double value = switch (metric) {
                case WELLBEING -> account.wellbeing().wellbeingIndex();
                case EDUCATION -> account.skills() == null ? null : account.skills().education();
                case EDUCATION_SERVICE -> account.wellbeing().educationServiceSatisfaction();
                case HEALTH_SERVICE -> account.wellbeing().healthServiceSatisfaction();
                case GENERAL_SERVICE -> account.wellbeing().generalServiceSatisfaction();
                case CONSUMER_GOODS -> account.wellbeing().consumerGoodsSatisfaction();
                case SERVICE_GOODS_HAPPINESS -> serviceGoodsHappinessModifier(account);
                case MATERIAL -> account.wellbeing().materialCoverage();
                case ELECTRICITY -> account.wellbeing().electricityCoverage();
                case SECONDARY -> account.secondaryNeedsMetFraction();
                case LUXURY -> account.luxuryNeedsMetFraction();
                case WATER -> account.water().fulfillment();
                case SANITATION -> account.water().sanitationCoverage();
                case SUBSISTENCE -> account.wellbeing().subsistence().coverage();
                case FINE_FOOD -> account.wellbeing().foodFulfillment().get(
                        com.spaceconquest.engine.economy.HouseholdNeedsPolicy.load().basicFood().materialId());
                case EXCLUSIVE_FOOD -> account.wellbeing().foodFulfillment().get(
                        com.spaceconquest.engine.economy.HouseholdNeedsPolicy.load().luxuryFood().materialId());
                case OWNED_ORDINARY -> owned(account, false);
                case OWNED_LUXURY -> owned(account, true);
            };
            if (value == null) return text("households.not_recorded_value");
            sum += value * account.headcount();
        }
        return metric == Metric.SERVICE_GOODS_HAPPINESS ? signedPercent(sum / total) : percent(sum / total);
    }

    private Double owned(HouseholdAccount account, boolean luxury) {
        if (account.durables().lastRetirementTurn() < 0) return null;
        var policy = com.spaceconquest.engine.economy.HouseholdDemandPolicy.load();
        var reference = policy.needs(account.professionId(), account.headcount());
        return policy.fulfillment(luxury ? "luxury_goods" : "consumer_goods",
                luxury ? reference.luxuryKg() : reference.consumerKg(), account.durables());
    }

    private double serviceGoodsHappinessModifier(HouseholdAccount account) {
        return account.wellbeing().serviceAndConsumerGoodsHappinessModifier();
    }

    private VBox card(String title) {
        VBox box = new VBox(6);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: rgba(20, 35, 65, 0.6); -fx-background-radius: 6;");
        Label heading = new Label(title);
        heading.setTextFill(Color.AQUA);
        box.getChildren().add(heading);
        return box;
    }

    private void row(VBox card, String name, String value) {
        Label label = new Label(LocalizationCatalog.format("ui.common.label_value", name, value));
        label.setTextFill(Color.WHITE);
        label.setWrapText(true);
        card.getChildren().add(label);
    }

    private String percent(double fraction) {
        return LocalizationCatalog.format("ui.unit.percent_value", String.format("%.1f", fraction * 100.0));
    }

    private String credits(double amount) {
        return LocalizationCatalog.format("ui.planet.people.credits", String.format("%,.2f", amount));
    }

    private String signedPercent(double fraction) {
        return LocalizationCatalog.format("ui.unit.percent_value", String.format("%+.1f", fraction * 100.0));
    }

    private static String text(String field) { return LocalizationCatalog.text("ui.planet.people." + field); }
}
