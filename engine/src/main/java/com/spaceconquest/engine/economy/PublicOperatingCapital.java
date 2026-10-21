package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import java.util.*;

/** Tick-owned, application-opted-in working capital transfers from an existing owner's treasury. */
public final class PublicOperatingCapital {
    private PublicOperatingCapital() {}
    public static GameState prepare(GameState state) {
        var candidates = state.industrialFacilities().stream()
                .filter(f -> IndustrialFacility.PUBLIC_STATE.equals(f.ownershipType()))
                .filter(f -> { var p = OperatingReservePolicy.forApplication(f.applicationId()); return p != null && p.automaticFunding(); })
                .sorted(Comparator.comparing((IndustrialFacility f) -> PowerPlantCatalog.forFacility(f) == null)
                        .thenComparing(IndustrialFacility::id)).toList();
        for (var facility : candidates) {
            var quote = FacilityOperatingReadiness.inspect(state, facility.ownerEntityId(), facility.id());
            if (quote.status() != FacilityOperatingReadiness.Status.CASH_LOW) continue;
            var accounts = new ArrayList<>(state.industryAccounts());
            var old = accounts.stream().filter(a -> a.facilityId().equals(facility.id())).findFirst().orElse(IndustryAccount.empty(facility.id()));
            accounts.removeIf(a -> a.facilityId().equals(facility.id()));
            accounts.add(old.withSubsidy(quote.transferCredits()));
            state = BusinessCash.change(state, facility.ownerEntityId(), -quote.transferCredits()).withIndustryAccounts(accounts);
        }
        return state;
    }
}
