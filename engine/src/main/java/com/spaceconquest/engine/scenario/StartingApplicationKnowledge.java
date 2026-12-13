package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.technology.ApplicationProduction;
import java.util.*;

/** A generated empire already knows the catalog applications of its prebuilt opening industry. */
public final class StartingApplicationKnowledge {
    private StartingApplicationKnowledge() {}
    /** Select viable legacy endowments without inventing their missing supporting discoveries. */
    public static List<IndustrialFacility> supportedAssets(Empire empire, List<IndustrialFacility> facilities) {
        try {
            var catalog = DataModelLoader.loadTechnologies();
            var applications = new HashSet<String>();
            catalog.forEach(t -> t.applications().forEach(a -> applications.add(a.id())));
            var pending = new LinkedHashSet<String>();
            facilities.forEach(f -> { if (applications.contains(f.applicationId())) pending.add(f.applicationId()); });
            var knowledge = new LinkedHashSet<>(empire.unlockedTechIds());
            while (!pending.isEmpty()) {
                var current = withKnowledge(empire, knowledge);
                var available = pending.stream().filter(id -> ApplicationProduction.canResearch(current, id, true, catalog)).toList();
                if (available.isEmpty()) break;
                knowledge.addAll(available); pending.removeAll(available);
            }
            return facilities.stream().filter(f -> !applications.contains(f.applicationId()) || knowledge.contains(f.applicationId())).toList();
        } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
    }

    private static Empire withKnowledge(Empire empire, Collection<String> knowledge) {
        return new Empire(empire.id(), empire.name(), empire.raceId(), empire.societyStructure(), empire.treasuryCredits(),
                empire.corporateTaxRate(), empire.controlledSystemIds(), empire.ministries(), empire.systemGovernorAssignments(),
                List.copyOf(knowledge), empire.activeShipDesignIds(), empire.corporateInterestExpenseDeductibility());
    }
    public static Empire forAssets(Empire empire, List<IndustrialFacility> facilities, List<Corporation> corporations) {
        Set<String> owners = new HashSet<>(); owners.add(empire.id());
        corporations.stream().filter(corporation -> empire.id().equals(corporation.empireId()))
                .forEach(corporation -> owners.add(corporation.id()));
        try {
            var catalog = DataModelLoader.loadTechnologies(); var knowledge = new LinkedHashSet<>(empire.unlockedTechIds());
            var pending = new LinkedHashSet<String>();
            for (var facility : facilities) {
                if (!owners.contains(facility.ownerEntityId())) continue;
                boolean application = catalog.stream().flatMap(technology -> technology.applications().stream())
                        .anyMatch(value -> facility.applicationId().equals(value.id()));
                if (!application) continue;
                pending.add(facility.applicationId());
            }
            Empire current = empire;
            while (!pending.isEmpty()) {
                var available = new ArrayList<String>();
                for (String id : pending) if (ApplicationProduction.canResearch(current, id, true, catalog)) available.add(id);
                if (available.isEmpty()) throw new IllegalStateException("Opening industry lacks prerequisites for " + pending);
                knowledge.addAll(available); pending.removeAll(available);
                current = new Empire(empire.id(), empire.name(), empire.raceId(), empire.societyStructure(), empire.treasuryCredits(),
                        empire.corporateTaxRate(), empire.controlledSystemIds(), empire.ministries(), empire.systemGovernorAssignments(),
                        List.copyOf(knowledge), empire.activeShipDesignIds(), empire.corporateInterestExpenseDeductibility());
            }
            return new Empire(empire.id(), empire.name(), empire.raceId(), empire.societyStructure(), empire.treasuryCredits(),
                    empire.corporateTaxRate(), empire.controlledSystemIds(), empire.ministries(), empire.systemGovernorAssignments(),
                    List.copyOf(knowledge), empire.activeShipDesignIds(), empire.corporateInterestExpenseDeductibility());
        } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
    }
}
