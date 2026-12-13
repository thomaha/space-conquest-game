package com.spaceconquest.engine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Applies credited deliveries when courier ships complete their travel. */
public final class CourierArrivalProcessor {
    public record Result(List<CourierShip> couriers, List<Empire> empires, List<Corporation> corporations) {
        public Result {
            couriers = List.copyOf(couriers);
            empires = List.copyOf(empires);
            corporations = List.copyOf(corporations);
        }
    }

    public Result advance(List<CourierShip> couriers, List<Empire> empires, List<Corporation> corporations) {
        if (couriers == null || couriers.isEmpty()) return new Result(List.of(), empires, corporations);
        List<CourierShip> remaining = new ArrayList<>();
        Map<String, Double> empireCredits = new HashMap<>();
        Map<String, Double> corporationCredits = new HashMap<>();
        for (CourierShip ship : couriers) {
            CourierShip advanced = ship.withReducedTravel();
            if (advanced.hasArrived()) creditOwner(ship, empires, corporations, empireCredits, corporationCredits);
            else if (!advanced.isIntercepted()) remaining.add(advanced);
        }
        return new Result(remaining, creditEmpires(empires, empireCredits),
                creditCorporations(corporations, corporationCredits));
    }

    private void creditOwner(CourierShip ship, List<Empire> empires, List<Corporation> corporations,
            Map<String, Double> empireCredits, Map<String, Double> corporationCredits) {
        if (empires.stream().anyMatch(empire -> empire.id().equals(ship.ownerEmpireId())))
            empireCredits.merge(ship.ownerEmpireId(), ship.credits(), Double::sum);
        else if (corporations.stream().anyMatch(corporation -> corporation.id().equals(ship.ownerEmpireId())))
            corporationCredits.merge(ship.ownerEmpireId(), ship.credits(), Double::sum);
    }

    private List<Empire> creditEmpires(List<Empire> empires, Map<String, Double> credits) {
        if (credits.isEmpty()) return empires;
        return empires.stream().map(empire -> {
            double amount = credits.getOrDefault(empire.id(), 0.0);
            return amount == 0 ? empire : new Empire(empire.id(), empire.name(), empire.raceId(),
                    empire.societyStructure(), empire.treasuryCredits() + amount, empire.corporateTaxRate(),
                    empire.controlledSystemIds(), empire.ministries(), empire.systemGovernorAssignments(),
                    empire.unlockedTechIds(), empire.activeShipDesignIds(), empire.corporateInterestExpenseDeductibility());
        }).toList();
    }

    private List<Corporation> creditCorporations(List<Corporation> corporations, Map<String, Double> credits) {
        if (credits.isEmpty()) return corporations;
        return corporations.stream().map(corporation -> {
            double amount = credits.getOrDefault(corporation.id(), 0.0);
            return amount == 0 ? corporation : new Corporation(corporation.id(), corporation.name(),
                    corporation.empireId(), corporation.headquartersEntityId(), corporation.marketOrientation(),
                    corporation.liquidCapitalReserves() + amount, corporation.ownedFacilityIds(),
                    corporation.ownedShipIds(), corporation.claimedVeinIds(), corporation.controlledSystemIds());
        }).toList();
    }
}
