package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.ShipInstance;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Conservative realizable value of corporate assets and recorded liabilities. */
public final class CorporateValuation {
    private CorporateValuation() {}

    public record Valuation(double cashCredits, double facilitiesCredits, double shipsCredits,
                            double inventoryCredits, double structuresCredits, double liabilitiesCredits,
                            double netWorthCredits, double securedCollateralCredits) {}

    public static Valuation value(GameState state, Corporation corporation) {
        Map<String, CommercialHub> hubs = new HashMap<>();
        for (CommercialHub hub : state.commercialHubs()) hubs.put(hub.entityId(), hub);
        Map<String, IndustryAccount> accounts = new HashMap<>();
        for (IndustryAccount account : state.industryAccounts()) accounts.put(account.facilityId(), account);
        double facilities = 0.0;
        List<CorporateMarketInventory.Holding> inventoryHoldings = new java.util.ArrayList<>();
        for (IndustrialFacility facility : state.industrialFacilities()) {
            if (!IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())
                    || !corporation.id().equals(facility.ownerEntityId())) continue;
            IndustryAccount account = accounts.get(facility.id());
            CommercialHub hub = hubs.get(facility.planetId());
            if (account == null || hub == null) continue;
            addHoldings(inventoryHoldings, "facility-stock:" + facility.id(),
                    account.unsoldStockKg(), hub.entityId());
        }
        inventoryHoldings.addAll(CorporateScrapInventory.facilityHoldings(state, corporation.id()));
        inventoryHoldings.addAll(CorporateShipScrapInventory.holdings(state, corporation.id()));
        inventoryHoldings.addAll(CorporateShipScrapInventory.independentCargoHoldings(state, corporation.id()));
        double ships = 0.0;
        double structures = 0.0;
        CorporateFreightInventory.Inventory freight = CorporateFreightInventory.collect(state, corporation.id());
        for (var entry : freight.residualCargoByShipId().entrySet()) {
            String shipId = entry.getKey();
            Fleet fleet = freight.fleetByShipId().get(shipId);
            if (fleet == null || fleet.location().inTransit()) continue;
            var site = fleet.location().current();
            if (site.kind() != com.spaceconquest.engine.ship.FleetLocation.Kind.DOCKED
                    && site.kind() != com.spaceconquest.engine.ship.FleetLocation.Kind.SURFACE) continue;
            CommercialHub hub = hubs.get(site.entityId());
            addHoldings(inventoryHoldings, "ship-cargo:" + shipId, entry.getValue(),
                    hub == null ? "" : hub.entityId());
        }
        Map<String, String> destinationByRoute = new HashMap<>();
        state.tradeRoutes().stream().filter(route -> corporation.id().equals(route.ownerEntityId()))
                .forEach(route -> destinationByRoute.put(route.id(), route.destinationEntityId()));
        freight.cargoByRouteId().forEach((routeId, cargo) -> addHoldings(inventoryHoldings,
                "route-cargo:" + routeId, cargo, destinationByRoute.getOrDefault(routeId, "")));
        for (var station : state.orbitalStations()) {
            if (!corporation.id().equals(station.ownerEntityId())) continue;
            CommercialHub hub = hubs.get(station.id());
            String hubId = hub == null ? "" : hub.entityId();
            addHoldings(inventoryHoldings, "station-cargo:" + station.id(), station.storedCargoKg(), hubId);
            addHoldings(inventoryHoldings, "station-fuel:" + station.id(), station.storedFuelKg(), hubId);
        }
        for (var base : state.asteroidMiningBases()) {
            if (!corporation.id().equals(base.ownerEntityId())) continue;
            CommercialHub hub = hubs.getOrDefault(base.id(), hubs.get(base.beltId()));
            String hubId = hub == null ? "" : hub.entityId();
            addHoldings(inventoryHoldings, "mining-base-stock:" + base.id(), base.storedMaterialsKg(), hubId);
            addHoldings(inventoryHoldings, "mining-base-fuel:" + base.id(), base.fuelInventoryKg(), hubId);
            Map<String, Double> oreMassKg = new HashMap<>();
            base.oreInventory().lots().forEach(lot ->
                    oreMassKg.merge(lot.materialId(), lot.massKg(), Double::sum));
            addHoldings(inventoryHoldings, "mining-base-ore:" + base.id(), oreMassKg, hubId);
        }
        double liabilities = state.corporateTaxAccounts().stream()
                .filter(account -> corporation.id().equals(account.corporationId()))
                .mapToDouble(CorporateTaxAccount::unpaidTaxCredits).sum();
        liabilities += state.financialDebtLedger().instruments().stream()
                .filter(debt -> "CORPORATION".equals(debt.borrowerType())
                        && corporation.id().equals(debt.borrowerId()))
                .mapToDouble(debt -> debt.principalCredits() + debt.accruedInterestCredits()).sum();
        String ownerPrefix = BusinessServices.ownerPrefix(corporation.id());
        liabilities += state.businessLedger().unpaidExpenses().entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(ownerPrefix))
                .mapToDouble(Map.Entry::getValue).sum();
        for (var hub : state.commercialHubs()) for (var fuel : hub.reservedTradeFuel().values()) {
            if (!corporation.id().equals(fuel.ownerEntityId())) continue;
            addHoldings(inventoryHoldings, "reserved-fuel:" + hub.id(), fuel.materialsKg(), hub.entityId());
        }
        var allocatedInventory = CorporateMarketInventory.allocate(inventoryHoldings, hubs);
        double inventory = 0.0;
        for (var entry : allocatedInventory.slices().entrySet()) {
            String holderId = entry.getKey().holderId();
            if (!holderId.startsWith("scrap:facility:") && !holderId.startsWith("ship-scrap:"))
                inventory += entry.getValue().valueCredits();
            else if (holderId.startsWith("scrap:facility:")) facilities += entry.getValue().valueCredits();
            else ships += entry.getValue().valueCredits();
        }
        double cash = corporation.liquidCapitalReserves()
                + state.businessLedger().account(corporation.id()).replacementReserveCredits();
        double netWorth = cash + facilities + ships + inventory + structures - liabilities;
        double collateral = Math.max(0.0, netWorth);
        return new Valuation(cash, facilities, ships, inventory, structures, liabilities, netWorth, collateral);
    }

    private static void addHoldings(List<CorporateMarketInventory.Holding> holdings, String holderId,
            Map<String, Double> quantitiesKg, String hubId) {
        quantitiesKg.forEach((materialId, massKg) -> holdings.add(new CorporateMarketInventory.Holding(
                holderId, hubId, materialId, massKg)));
    }

}
