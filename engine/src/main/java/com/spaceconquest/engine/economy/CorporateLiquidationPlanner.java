package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.ShipInstance;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Builds an auditable proposed distribution of a corporation's currently valued assets and claims. */
public final class CorporateLiquidationPlanner {
    private CorporateLiquidationPlanner() {}

    public record Plan(String corporationId, List<String> unrecordedClaimIds,
                       List<String> contractsToCancel,
                       List<String> unpricedAssetIds,
                       CorporateLiquidationAllocator.Plan distribution) {
        public Plan {
            unrecordedClaimIds = List.copyOf(unrecordedClaimIds);
            contractsToCancel = List.copyOf(contractsToCancel);
            unpricedAssetIds = List.copyOf(unpricedAssetIds);
        }

        public boolean creditorClaimsComplete() { return unrecordedClaimIds.isEmpty(); }
        public boolean pricesComplete() { return unpricedAssetIds.isEmpty(); }
        public boolean readyForTransfer() {
            return creditorClaimsComplete() && contractsToCancel.isEmpty()
                    && distribution.undistributedAssetIds().isEmpty();
        }
        public double recoveredClaimCredits() {
            return distribution.allocations().stream()
                    .mapToDouble(CorporateLiquidationAllocator.Allocation::claimCreditCredits).sum();
        }
        public double outstandingClaimCredits() {
            return distribution.remainingClaimsCredits().values().stream()
                    .mapToDouble(Double::doubleValue).sum();
        }
        public double allocatedRealizableValueCredits() {
            return distribution.allocations().stream()
                    .mapToDouble(CorporateLiquidationAllocator.Allocation::assetValueCredits).sum();
        }
    }

    public static Plan plan(GameState state, String corporationId) {
        Corporation corporation = state.corporations().stream()
                .filter(value -> corporationId.equals(value.id())).findFirst().orElse(null);
        if (corporation == null) return new Plan(corporationId, List.of("corporation"), List.of(), List.of(),
                CorporateLiquidationAllocator.allocate(List.of(), List.of()));
        List<CorporateLiquidationAllocator.Claim> claims = new ArrayList<>();
        List<String> unrecorded = new ArrayList<>();
        List<String> unpriced = unpricedAssets(state, corporationId);
        List<String> contractsToCancel = openContractIds(state, corporationId);
        addLoanClaims(state, corporationId, claims, unrecorded);
        addTaxClaim(state, corporation, claims, unrecorded);
        addOperatingClaims(state, corporationId, claims, unrecorded);
        List<CorporateLiquidationAllocator.Asset> assets = assets(state, corporation);
        return new Plan(corporationId, unrecorded, contractsToCancel, unpriced,
                CorporateLiquidationAllocator.allocate(assets, claims));
    }

    private static List<String> openContractIds(GameState state, String corporationId) {
        return state.businessLedger().contracts().stream()
                .filter(contract -> corporationId.equals(contract.supplierOwnerId())
                        && com.spaceconquest.engine.market.SupplyContract.OPEN.equals(contract.status()))
                .map(com.spaceconquest.engine.market.SupplyContract::id).sorted().toList();
    }

    private static List<String> unpricedAssets(GameState state, String corporationId) {
        List<String> unvalued = new ArrayList<>();
        state.orbitalStations().stream().filter(asset -> corporationId.equals(asset.ownerEntityId()))
                .forEach(asset -> unvalued.add("station:" + asset.id()));
        state.asteroidMiningBases().stream().filter(asset -> corporationId.equals(asset.ownerEntityId()))
                .forEach(asset -> unvalued.add("mining-base:" + asset.id()));
        state.spaceElevators().stream().filter(asset -> corporationId.equals(asset.ownerEntityId()))
                .forEach(asset -> unvalued.add("space-elevator:" + asset.id()));
        state.shipConstructionOrders().stream().filter(order -> corporationId.equals(order.ownerEntityId()))
                .forEach(order -> unvalued.add("ship-construction:" + order.id()));
        state.expansionProjects().stream().filter(project -> state.industrialFacilities().stream()
                        .anyMatch(facility -> facility.id().equals(project.facilityId())
                                && corporationId.equals(facility.ownerEntityId())))
                .forEach(project -> unvalued.add("facility-expansion:" + project.projectId()));
        addUnpricedFacilityStock(state, corporationId, unvalued);
        addUnpricedRouteCargo(state, corporationId, unvalued);
        addUnpricedReservedFuel(state, corporationId, unvalued);
        return List.copyOf(unvalued);
    }

    private static void addUnpricedFacilityStock(GameState state, String corporationId, List<String> unvalued) {
        Map<String, IndustryAccount> accounts = indexIndustryAccounts(state.industryAccounts());
        Map<String, com.spaceconquest.engine.CommercialHub> hubs = indexHubs(state);
        for (IndustrialFacility facility : state.industrialFacilities()) {
            if (!IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())
                    || !corporationId.equals(facility.ownerEntityId())) continue;
            IndustryAccount account = accounts.get(facility.id());
            var hub = hubs.get(facility.planetId());
            if (account == null) continue;
            account.unsoldStockKg().forEach((material, amount) -> {
                if (amount > 1e-9 && (hub == null || !hub.activeOrders().containsKey(material)))
                    unvalued.add("facility-stock:" + facility.id() + ":" + material);
            });
        }
    }

    private static void addUnpricedRouteCargo(GameState state, String corporationId, List<String> unvalued) {
        Map<String, ShipInstance> ships = new HashMap<>();
        for (Fleet fleet : state.fleets()) for (ShipInstance ship : fleet.ships()) ships.put(ship.id(), ship);
        for (var route : state.tradeRoutes()) {
            if (!corporationId.equals(route.ownerEntityId()) || route.cargoManifest().isEmpty()) continue;
            String carrierId = route.assignedFreighterIds().isEmpty() ? "" : route.assignedFreighterIds().getFirst();
            if (carrierId.isBlank() || !ships.containsKey(carrierId))
                unvalued.add("route-cargo:" + route.id() + ":carrier");
        }
    }

    private static void addUnpricedReservedFuel(GameState state, String corporationId, List<String> unvalued) {
        for (var hub : state.commercialHubs()) for (var entry : hub.reservedTradeFuel().entrySet()) {
            if (!corporationId.equals(entry.getValue().ownerEntityId())) continue;
            entry.getValue().materialsKg().forEach((material, amount) -> {
                if (amount > 1e-9 && !hub.activeOrders().containsKey(material))
                    unvalued.add("reserved-fuel:" + hub.id() + ":" + material);
            });
        }
    }

    private static void addLoanClaims(GameState state, String corporationId,
            List<CorporateLiquidationAllocator.Claim> claims, List<String> unrecorded) {
        for (var debt : state.financialDebtLedger().instruments()) {
            double due = debt.principalCredits() + debt.accruedInterestCredits();
            if (!"CORPORATION".equals(debt.borrowerType()) || !corporationId.equals(debt.borrowerId())
                    || due <= 1e-9) continue;
            boolean creditorExists = switch (debt.creditorType()) {
                case "EMPIRE" -> state.empires().stream().anyMatch(empire -> empire.id().equals(debt.creditorId()));
                case "CORPORATION" -> state.corporations().stream()
                        .anyMatch(corporation -> corporation.id().equals(debt.creditorId()));
                default -> false;
            };
            if (!creditorExists) unrecorded.add("loan-creditor:" + debt.id());
            else claims.add(new CorporateLiquidationAllocator.Claim(debt.creditorType(), debt.creditorId(), due));
        }
    }

    private static void addTaxClaim(GameState state, Corporation corporation,
            List<CorporateLiquidationAllocator.Claim> claims, List<String> unrecorded) {
        for (CorporateTaxAccount account : state.corporateTaxAccounts()) {
            if (!corporation.id().equals(account.corporationId()) || account.unpaidTaxCredits() <= 1e-9) continue;
            double remaining = account.unpaidTaxCredits();
            for (var entry : new java.util.TreeMap<>(account.unpaidTaxByBody()).entrySet()) {
                double amount = Math.min(remaining, Math.max(0.0, entry.getValue()));
                if (amount <= 1e-9) continue;
                if (knownTaxBody(state, entry.getKey())) {
                    claims.add(new CorporateLiquidationAllocator.Claim("BODY", entry.getKey(), amount));
                    remaining -= amount;
                }
            }
            if (remaining > 1e-6) {
                String taxCreditorEmpireId = account.taxCreditorEmpireId();
                boolean knownEmpire = state.empires().stream()
                        .anyMatch(empire -> empire.id().equals(taxCreditorEmpireId));
                if (knownEmpire) claims.add(new CorporateLiquidationAllocator.Claim(
                        "EMPIRE", taxCreditorEmpireId, remaining));
                else unrecorded.add("corporate_tax_recipients:" + corporation.id());
            }
        }
    }

    private static boolean knownTaxBody(GameState state, String bodyId) {
        if (state.orbitalStations().stream().anyMatch(station -> station.id().equals(bodyId))) return true;
        for (var system : state.solarSystems()) {
            for (var planet : system.planets()) {
                if (planet.id().equals(bodyId) || planet.moons().stream().anyMatch(moon -> moon.id().equals(bodyId)))
                    return true;
            }
            if (system.asteroidBelts().stream().anyMatch(belt -> belt.id().equals(bodyId))) return true;
        }
        return false;
    }

    private static void addOperatingClaims(GameState state, String corporationId,
            List<CorporateLiquidationAllocator.Claim> claims, List<String> unrecorded) {
        String prefix = BusinessServices.ownerPrefix(corporationId);
        for (var expense : state.businessLedger().unpaidExpenses().entrySet()) {
            if (!expense.getKey().startsWith(prefix) || expense.getValue() <= 1e-9) continue;
            BusinessCreditor creditor = BusinessCreditorResolver.resolve(state, corporationId,
                    expense.getKey()).orElse(null);
            if (creditor == null) unrecorded.add(expense.getKey());
            else claims.add(new CorporateLiquidationAllocator.Claim(creditor.accountType(),
                    creditor.accountId(), expense.getValue()));
        }
    }

    private static List<CorporateLiquidationAllocator.Asset> assets(GameState state, Corporation corporation) {
        List<CorporateLiquidationAllocator.Asset> assets = new ArrayList<>();
        List<CorporateMarketInventory.Holding> inventory = new ArrayList<>();
        addCashAsset(corporation, assets);
        addReplacementReserveAsset(state, corporation, assets);
        Map<String, IndustryAccount> accounts = indexIndustryAccounts(state.industryAccounts());
        Map<String, com.spaceconquest.engine.CommercialHub> hubs = indexHubs(state);
        addOrbitalAssets(state, corporation, hubs, assets, inventory);
        addMiningBaseAssets(state, corporation, hubs, assets, inventory);
        addElevatorAssets(state, corporation, assets);
        addFacilityAssets(state, corporation, accounts, assets, inventory);
        inventory.addAll(CorporateShipScrapInventory.holdings(state, corporation.id()));
        CorporateFreightInventory.Inventory freight = CorporateFreightInventory.collect(state, corporation.id());
        addShipCargoHoldings(freight, hubs, inventory);
        inventory.addAll(CorporateShipScrapInventory.independentCargoHoldings(state, corporation.id()));
        addRouteCargoHoldings(state, freight, inventory);
        addReservedFuelHoldings(state, corporation, hubs, inventory);
        addWorkInProgressAssets(state, corporation, assets);
        Map<String, Double> scrapValues = addMarketInventoryAssets(inventory, hubs, assets);
        applyScrapValues(assets, scrapValues);
        addShipAssets(state, corporation, scrapValues, assets);
        return List.copyOf(assets);
    }

    private static void addCashAsset(Corporation corporation,
            List<CorporateLiquidationAllocator.Asset> assets) {
        double cash = Math.max(0.0, corporation.liquidCapitalReserves());
        if (cash > 1e-9) assets.add(new CorporateLiquidationAllocator.Asset(
                "cash:" + corporation.id(), cash, true, cash));
    }

    private static void addReplacementReserveAsset(GameState state, Corporation corporation,
            List<CorporateLiquidationAllocator.Asset> assets) {
        double reserve = state.businessLedger().account(corporation.id()).replacementReserveCredits();
        if (reserve > 1e-9) assets.add(new CorporateLiquidationAllocator.Asset(
                "replacement-reserve:" + corporation.id(), reserve, true, reserve));
    }

    private static void addFacilityAssets(GameState state, Corporation corporation,
            Map<String, IndustryAccount> accounts, List<CorporateLiquidationAllocator.Asset> assets,
            List<CorporateMarketInventory.Holding> inventory) {
        for (IndustrialFacility facility : state.industrialFacilities()) {
            if (!IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())
                    || !corporation.id().equals(facility.ownerEntityId())) continue;
            addAsset(assets, "facility:" + facility.id(), 0.0, false);
            if (accounts.containsKey(facility.id())) addInventoryHoldings(inventory,
                    "facility-stock:" + facility.id(), accounts.get(facility.id()).unsoldStockKg(), facility.planetId());
        }
        inventory.addAll(CorporateScrapInventory.facilityHoldings(state, corporation.id()));
    }

    private static void addOrbitalAssets(GameState state, Corporation corporation,
            Map<String, com.spaceconquest.engine.CommercialHub> hubs,
            List<CorporateLiquidationAllocator.Asset> assets,
            List<CorporateMarketInventory.Holding> inventory) {
        for (var station : state.orbitalStations()) {
            if (!corporation.id().equals(station.ownerEntityId())) continue;
            addAsset(assets, "station:" + station.id(), 0.0, false);
            var hub = hubs.get(station.id());
            addInventoryHoldings(inventory, "station-cargo:" + station.id(), station.storedCargoKg(),
                    hub == null ? "" : hub.entityId());
            addInventoryHoldings(inventory, "station-fuel:" + station.id(), station.storedFuelKg(),
                    hub == null ? "" : hub.entityId());
        }
    }

    private static void addMiningBaseAssets(GameState state, Corporation corporation,
            Map<String, com.spaceconquest.engine.CommercialHub> hubs,
            List<CorporateLiquidationAllocator.Asset> assets,
            List<CorporateMarketInventory.Holding> inventory) {
        for (var base : state.asteroidMiningBases()) {
            if (!corporation.id().equals(base.ownerEntityId())) continue;
            addAsset(assets, "mining-base:" + base.id(), 0.0, false);
            var hub = hubs.getOrDefault(base.id(), hubs.get(base.beltId()));
            String hubId = hub == null ? "" : hub.entityId();
            addInventoryHoldings(inventory, "mining-base-stock:" + base.id(), base.storedMaterialsKg(), hubId);
            addInventoryHoldings(inventory, "mining-base-fuel:" + base.id(), base.fuelInventoryKg(), hubId);
            Map<String, Double> oreMassKg = new HashMap<>();
            base.oreInventory().lots().forEach(lot -> oreMassKg.merge(lot.materialId(), lot.massKg(), Double::sum));
            addInventoryHoldings(inventory, "mining-base-ore:" + base.id(), oreMassKg, hubId);
        }
    }

    private static void addElevatorAssets(GameState state, Corporation corporation,
            List<CorporateLiquidationAllocator.Asset> assets) {
        for (var elevator : state.spaceElevators()) {
            if (!corporation.id().equals(elevator.ownerEntityId())) continue;
            addAsset(assets, "space-elevator:" + elevator.id(), 0.0, false);
        }
    }

    private static void addAsset(List<CorporateLiquidationAllocator.Asset> assets, String id,
            double value, boolean divisible) {
        if (Double.isFinite(value))
            assets.add(new CorporateLiquidationAllocator.Asset(id, Math.max(0.0, value), divisible));
    }

    private static void applyScrapValues(List<CorporateLiquidationAllocator.Asset> assets,
            Map<String, Double> scrapValues) {
        for (int index = 0; index < assets.size(); index++) {
            var asset = assets.get(index);
            double value = scrapValues.getOrDefault(asset.assetId(), 0.0);
            if (value > 1e-9) assets.set(index, new CorporateLiquidationAllocator.Asset(
                    asset.assetId(), value, asset.divisible(), asset.quantity()));
        }
    }

    static double marketableValue(double amountKg, com.spaceconquest.engine.MarketOrder order) {
        if (order == null || amountKg <= 0.0 || order.pricePerKg() <= 0.0) return 0.0;
        double unmetDemand = Math.max(0.0, order.demandKg() - order.supplyKg());
        return Math.min(amountKg, unmetDemand) * order.pricePerKg();
    }

    static double marketableInventoryValue(Map<String, Double> inventoryKg,
            com.spaceconquest.engine.CommercialHub hub) {
        if (hub == null) return 0.0;
        return inventoryKg.entrySet().stream().mapToDouble(entry -> marketableValue(entry.getValue(),
                hub.activeOrders().get(entry.getKey()))).sum();
    }

    private static void addInventoryHoldings(List<CorporateMarketInventory.Holding> inventory, String holderId,
            Map<String, Double> stockKg, String hubId) {
        stockKg.forEach((material, amount) -> inventory.add(new CorporateMarketInventory.Holding(
                holderId, hubId, material, amount)));
    }

    private static void addShipAssets(GameState state, Corporation corporation,
            Map<String, Double> scrapValues, List<CorporateLiquidationAllocator.Asset> assets) {
        java.util.Set<String> added = new java.util.HashSet<>();
        for (Fleet fleet : state.fleets()) for (ShipInstance ship : fleet.ships()) {
            if (!corporation.id().equals(ship.ownerEntityId())) continue;
            addAsset(assets, "ship:" + ship.id(), scrapValues.getOrDefault(ship.id(), 0.0), false);
            added.add(ship.id());
        }
        for (var independent : state.independentShips()) {
            ShipInstance ship = independent.ship();
            if (corporation.id().equals(ship.ownerEntityId()) && added.add(ship.id()))
                addAsset(assets, "ship:" + ship.id(), scrapValues.getOrDefault(ship.id(), 0.0), false);
        }
    }

    private static com.spaceconquest.engine.CommercialHub localCargoHub(Fleet fleet,
            Map<String, com.spaceconquest.engine.CommercialHub> hubs) {
        if (fleet.location().inTransit()) return null;
        var site = fleet.location().current();
        if (site.kind() != com.spaceconquest.engine.ship.FleetLocation.Kind.DOCKED
                && site.kind() != com.spaceconquest.engine.ship.FleetLocation.Kind.SURFACE) return null;
        return hubs.get(site.entityId());
    }

    private static void addShipCargoHoldings(CorporateFreightInventory.Inventory freight,
            Map<String, com.spaceconquest.engine.CommercialHub> hubs,
            List<CorporateMarketInventory.Holding> inventory) {
        freight.residualCargoByShipId().forEach((shipId, cargo) -> {
            var hub = localCargoHub(freight.fleetByShipId().get(shipId), hubs);
            addInventoryHoldings(inventory, "ship-cargo:" + shipId, cargo,
                    hub == null ? "" : hub.entityId());
        });
    }

    private static void addRouteCargoHoldings(GameState state, CorporateFreightInventory.Inventory freight,
            List<CorporateMarketInventory.Holding> inventory) {
        Map<String, String> destinationByRoute = new HashMap<>();
        state.tradeRoutes().forEach(route -> destinationByRoute.put(route.id(), route.destinationEntityId()));
        freight.cargoByRouteId().forEach((routeId, cargo) -> addInventoryHoldings(inventory,
                "route-cargo:" + routeId, cargo, destinationByRoute.getOrDefault(routeId, "")));
    }

    private static void addReservedFuelHoldings(GameState state, Corporation corporation,
            Map<String, com.spaceconquest.engine.CommercialHub> hubs,
            List<CorporateMarketInventory.Holding> inventory) {
        for (var hub : hubs.values()) for (var fuel : hub.reservedTradeFuel().values()) {
            if (!corporation.id().equals(fuel.ownerEntityId())) continue;
            addInventoryHoldings(inventory, "reserved-fuel:" + hub.id(), fuel.materialsKg(), hub.entityId());
        }
    }

    private static Map<String, Double> addMarketInventoryAssets(List<CorporateMarketInventory.Holding> holdings,
            Map<String, com.spaceconquest.engine.CommercialHub> hubs,
            List<CorporateLiquidationAllocator.Asset> assets) {
        var allocation = CorporateMarketInventory.allocate(holdings, hubs);
        Map<String, Double> scrapValues = new HashMap<>();
        for (var entry : allocation.slices().entrySet()) {
            var key = entry.getKey();
            var slice = entry.getValue();
            if (key.holderId().startsWith("ship-scrap:")) {
                String shipId = key.holderId().substring("ship-scrap:".length());
                scrapValues.merge("ship:" + shipId, slice.valueCredits(), Double::sum);
                continue;
            }
            if (key.holderId().startsWith("scrap:facility:")) {
                String facilityId = key.holderId().substring("scrap:facility:".length());
                scrapValues.merge("facility:" + facilityId, slice.valueCredits(), Double::sum);
                continue;
            }
            String assetPrefix = key.holderId() + ":" + key.hubEntityId() + ":";
            if (slice.marketableKg() > 1e-9)
                assets.add(new CorporateLiquidationAllocator.Asset(assetPrefix + "marketable:" + key.materialId(),
                        slice.valueCredits(), true, slice.marketableKg()));
            if (slice.unmarketableKg() > 1e-9)
                assets.add(new CorporateLiquidationAllocator.Asset(assetPrefix + "unmarketable:" + key.materialId(),
                        0.0, true, slice.unmarketableKg()));
        }
        return Map.copyOf(scrapValues);
    }

    private static void addWorkInProgressAssets(GameState state, Corporation corporation,
            List<CorporateLiquidationAllocator.Asset> assets) {
        state.shipConstructionOrders().stream()
                .filter(order -> corporation.id().equals(order.ownerEntityId()))
                .forEach(order -> addAsset(assets, "ship-construction:" + order.id(), 0.0, false));
        state.expansionProjects().stream().filter(project -> state.industrialFacilities().stream()
                        .anyMatch(facility -> facility.id().equals(project.facilityId())
                                && corporation.id().equals(facility.ownerEntityId())))
                .forEach(project -> addAsset(assets, "facility-expansion:" + project.projectId(), 0.0, false));
    }

    private static Map<String, IndustryAccount> indexIndustryAccounts(List<IndustryAccount> accounts) {
        Map<String, IndustryAccount> indexed = new HashMap<>();
        for (IndustryAccount account : accounts) indexed.put(account.facilityId(), account);
        return indexed;
    }

    private static Map<String, com.spaceconquest.engine.CommercialHub> indexHubs(GameState state) {
        Map<String, com.spaceconquest.engine.CommercialHub> indexed = new HashMap<>();
        for (var hub : state.commercialHubs()) indexed.put(hub.entityId(), hub);
        return indexed;
    }
}
