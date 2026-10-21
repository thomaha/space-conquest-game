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
            result.add(new Producer(facility.id(), IndustryRecipeCatalog.applicationName(facility.applicationId()),
                    FacilityOperatingStatus.summarize(state, facility).status(), output, configured));
        }
        result.sort(Comparator.comparing(Producer::name).thenComparing(Producer::facility));
        return List.copyOf(result);
    }
    static void render(VBox panel, GameState state, String body, String material, Consumer<String> openFacility) {
        panel.getChildren().clear();
        if (material == null) {
            panel.getChildren().add(FactoryBuildBrowser.label("Select a commodity to see its local producers.")); return;
        }
        var producers = rows(state, body, material);
        panel.getChildren().add(FactoryBuildBrowser.label("Local producers of " + material.replace('_', ' ') + " (" + producers.size() + ")"));
        if (producers.isEmpty()) {
            panel.getChildren().add(FactoryBuildBrowser.label("No existing facility on this body declares this output or recorded producing it last day."));
            return;
        }
        panel.getChildren().add(FactoryBuildBrowser.label("Output figures are last-day receipts, not rated capacity. Construction and expansion status are shown for planned capacity."));
        for (var producer : producers) {
            String text = producer.name() + " | " + producer.facility() + "\n" + producer.status() + " | "
                    + (producer.outputKg() == null ? "No output report" : String.format(Locale.ROOT, "%,.2f kg last day", producer.outputKg()))
                    + (producer.configured() ? "" : " | Last-day output only; current recipe does not list this commodity");
            if (openFacility == null) panel.getChildren().add(FactoryBuildBrowser.label(text));
            else {
                var link = new Hyperlink(text); link.setId("commodity-producer-" + producer.facility()); link.setWrapText(true);
                link.setOnAction(event -> openFacility.accept(producer.facility())); panel.getChildren().add(link);
            }
        }
    }
}
