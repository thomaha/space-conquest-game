package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.*;
import javafx.scene.control.Hyperlink;
import javafx.scene.layout.VBox;
import java.util.*;
import java.util.function.Consumer;

/** Body-local producer discovery from captured application recipes and published output receipts. */
final class CommodityProducers {
    record Producer(String facility, String name, String status, Double outputKg, boolean configured) {}
    private CommodityProducers() {}
    static List<Producer> rows(GameState state, String body, String material) {
        if (state == null) return List.of();
        var accounts = new HashMap<String, IndustryAccount>();
        state.industryAccounts().forEach(a -> accounts.put(a.facilityId(), a));
        var result = new ArrayList<Producer>();
        for (var facility : state.industrialFacilities()) {
            if (!facility.planetId().equals(body)) continue;
            var recipe = DevelopedFactory.recipe(facility); var account = accounts.get(facility.id());
            boolean configured = recipe != null && recipe.outputsKg().getOrDefault(material, 0.0) > 0;
            Double output = account == null ? null : account.producedKg().getOrDefault(material, 0.0);
            if (!configured && (output == null || output <= 0)) continue;
            result.add(new Producer(facility.id(), TechnologyDisplayNames.application(facility.applicationId()),
                    FacilityOperatingStatus.summarize(state, facility).status(), output, configured));
        }
        result.sort(Comparator.comparing(Producer::name).thenComparing(Producer::facility));
        return List.copyOf(result);
    }
    static void render(VBox panel, GameState state, String body, String material, Consumer<String> openFacility) {
        panel.getChildren().clear();
        if (material == null) {
            panel.getChildren().add(FactoryBuildBrowser.label(
                    LocalizationCatalog.text("ui.planet.commodities.producers.select_prompt"))); return;
        }
        var producers = rows(state, body, material);
        var localFacilities = state == null ? List.<IndustrialFacility>of() : state.industrialFacilities().stream()
                .filter(facility -> facility.planetId().equals(body))
                .sorted(Comparator.comparing(IndustrialFacility::applicationId).thenComparing(IndustrialFacility::id)).toList();
        var facilityNames = LocalSupplyChain.facilityNames(localFacilities);
        panel.getChildren().add(FactoryBuildBrowser.label(LocalizationCatalog.format(
                "ui.planet.commodities.producers.heading", MaterialDisplayNames.name(material), producers.size())));
        if (producers.isEmpty()) {
            panel.getChildren().add(FactoryBuildBrowser.label(LocalizationCatalog.text(
                    "ui.planet.commodities.producers.empty")));
            return;
        }
        panel.getChildren().add(FactoryBuildBrowser.label(LocalizationCatalog.text(
                "ui.planet.commodities.producers.output_help")));
        for (var producer : producers) {
            String output = producer.outputKg() == null
                    ? LocalizationCatalog.text("ui.planet.commodities.producers.no_output")
                    : LocalizationCatalog.format("ui.planet.commodities.producers.output_last_day", producer.outputKg());
            String text = LocalizationCatalog.format("ui.planet.commodities.producers.row",
                    facilityNames.getOrDefault(producer.facility(), producer.name()), producer.status(), output)
                    + (producer.configured() ? "" : "\n" + LocalizationCatalog.text(
                            "ui.planet.commodities.producers.unlisted_output"));
            if (openFacility == null) panel.getChildren().add(FactoryBuildBrowser.label(text));
            else {
                var link = new Hyperlink(text); link.setId("commodity-producer-" + producer.facility()); link.setWrapText(true);
                link.setOnAction(event -> openFacility.accept(producer.facility())); panel.getChildren().add(link);
            }
        }
    }
}
