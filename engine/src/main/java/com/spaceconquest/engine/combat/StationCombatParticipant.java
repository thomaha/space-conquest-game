package com.spaceconquest.engine.combat;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Converts an armed orbital station to a temporary participant in the shared fleet combat flow. */
final class StationCombatParticipant {
    static final String PREFIX = "__station_combat__";
    record Prepared(GameState state, Fleet fleet, ShipDesign design) {}
    private StationCombatParticipant() {}

    static boolean isProxy(String fleetId) { return fleetId != null && fleetId.startsWith(PREFIX); }
    static String stationId(String fleetId) { return fleetId.substring(PREFIX.length()); }

    static List<ShipDesign> designs(GameState state) {
        return state.orbitalStations().stream().filter(StationCombatParticipant::armed)
                .map(station -> design(state, station)).toList();
    }

    static List<Fleet> fleets(GameState state) {
        return state.orbitalStations().stream().filter(StationCombatParticipant::armed)
                .map(station -> fleet(state, station, design(state, station))).toList();
    }

    static GameState prepareForCombat(GameState state, String stationId) {
        OrbitalStation station = state.orbitalStations().stream()
                .filter(item -> item.id().equals(stationId)).findFirst().orElse(null);
        if (station == null) return state;
        var priorGrid = state.powerGrids().stream().filter(grid -> grid.entityId().equals(stationId))
                .findFirst().orElse(null);
        boolean industryOnline = station.modules().stream().anyMatch(module -> module.isOnline() && isIndustry(module));
        double normalDemandKw = station.currentPowerDemandKw();
        if (industryOnline && priorGrid != null)
            normalDemandKw = Math.max(normalDemandKw, priorGrid.totalDemandKw());
        double weaponLoadKw = station.modules().stream().filter(module -> module.isOnline()
                && module.combatModule() != null).mapToDouble(StationCombatPowerDemand::moduleLoadKw).sum();
        double offlineCombatLoadKw = station.modules().stream().filter(module -> !module.isOnline()
                && module.combatModule() != null).mapToDouble(module -> module.powerDrawKw()
                + StationCombatPowerDemand.moduleLoadKw(module)).sum();
        double combatDemandKw = normalDemandKw + weaponLoadKw + offlineCombatLoadKw;
        double generationKw = station.currentPowerGenerationKw();
        if (combatDemandKw <= generationKw + 1e-9)
            return withCombatBrownout(resumeModulesWithinGeneration(state, station, weaponLoadKw, true),
                    station, false);

        boolean generationLost = generationKw <= 1e-9;
        double storedKwh = state.powerGrids().stream().filter(grid -> grid.entityId().equals(stationId))
                .mapToDouble(com.spaceconquest.engine.industry.PowerGridState::currentStoredKwh).findFirst().orElse(0);
        List<StationModule> modules = station.modules().stream().map(module -> {
            boolean essential = essentialForCombat(module);
            boolean industry = module.productionApplicationId() != null
                    || StationModule.TYPE_ORBITAL_FACTORY.equalsIgnoreCase(module.type());
            boolean online = module.isOnline();
            if (industry || generationLost && (!essential || storedKwh <= 1e-9
                    && !StationModule.TYPE_POWER.equalsIgnoreCase(module.type()))) online = false;
            return withOnline(module, online);
        }).toList();
        double demandKw = modules.stream().filter(StationModule::isOnline)
                .mapToDouble(StationModule::powerDrawKw).sum();
        var updated = new OrbitalStation(station.id(), station.name(), station.systemId(), station.planetOrbitId(),
                station.ownerEntityId(), station.ownershipType(), station.totalSlots(), modules,
                station.storedCargoKg(), generationKw, demandKw, station.currentShieldHealth(), station.maxShieldHealth(),
                station.currentHullHealth(), station.maxHullHealth(), station.armorMaterialId(), station.armorThicknessCm(),
                station.isOperational(), station.populations(), station.parkingAltitudeKm(), station.orbitalPhaseRadians(),
                station.storedOreInventory(), station.storedFuelKg(), station.fuelPreservation(), station.structuralMaterialId(), station.constructionMaterialSourcesKg(), station.cabinAtmosphereByProfile());
        var grids = new ArrayList<>(state.powerGrids());
        boolean suspended = priorGrid != null && priorGrid.combatIndustrySuspended()
                || station.modules().stream().anyMatch(module -> module.isOnline() && isIndustry(module));
        double storageCapacity = station.modules().stream()
                .mapToDouble(StationModule::powerStorageCapacityKwh).sum();
        var combatGrid = new com.spaceconquest.engine.industry.PowerGridState(stationId,
                generationKw, demandKw, generationKw - demandKw, storageCapacity,
                Math.min(storageCapacity, priorGrid == null ? 0 : priorGrid.currentStoredKwh()), true,
                priorGrid == null ? 0 : priorGrid.lastCombatBatteryDrawKwh(), suspended, true);
        if (priorGrid == null) grids.add(combatGrid);
        else grids.replaceAll(grid -> grid.entityId().equals(stationId) ? combatGrid : grid);
        GameState shedState = state.toBuilder().orbitalStations(state.orbitalStations().stream()
                .map(item -> item.id().equals(stationId) ? updated : item).toList()).powerGrids(grids).build();
        GameState prepared = generationLost ? shedState : resumeModulesWithinGeneration(shedState, updated,
                modules.stream().filter(module -> module.isOnline() && module.combatModule() != null)
                        .mapToDouble(StationCombatPowerDemand::moduleLoadKw).sum(), true);
        return withCombatBrownout(prepared, station, true);
    }

    private static GameState withCombatBrownout(GameState state, OrbitalStation station, boolean active) {
        OrbitalStation current = state.orbitalStations().stream()
                .filter(item -> item.id().equals(station.id())).findFirst().orElse(station);
        double capacity = current.modules().stream().mapToDouble(StationModule::powerStorageCapacityKwh).sum();
        var grids = state.powerGrids().stream().map(grid -> {
            if (!grid.entityId().equals(current.id())) return grid;
            double stored = Math.min(capacity, grid.currentStoredKwh());
            if (grid.isDeficitBrownoutActive() == active && grid.batteryCapacityKwh() == capacity
                    && grid.currentStoredKwh() == stored) return grid;
            return new com.spaceconquest.engine.industry.PowerGridState(grid.entityId(),
                    current.currentPowerGenerationKw(), current.currentPowerDemandKw(),
                    current.currentPowerGenerationKw() - current.currentPowerDemandKw(), capacity, stored,
                    active, grid.lastCombatBatteryDrawKwh(), grid.combatIndustrySuspended(), active);
        }).toList();
        return grids.equals(state.powerGrids()) ? state : state.toBuilder().powerGrids(grids).build();
    }

    private static GameState resumeModulesWithinGeneration(GameState state, OrbitalStation station,
                                                            double weaponLoadKw, boolean combatActive) {
        var modules = new ArrayList<>(station.modules());
        double spareKw = station.currentPowerGenerationKw() - station.currentPowerDemandKw() - weaponLoadKw;
        boolean changed = false;
        var order = new ArrayList<Integer>();
        for (int index = 0; index < modules.size(); index++) order.add(index);
        if (combatActive) order.sort(java.util.Comparator.comparingInt(index -> combatResumePriority(modules.get(index))));
        boolean suspended = combatActive && state.powerGrids().stream()
                .anyMatch(grid -> grid.entityId().equals(station.id()) && grid.combatIndustrySuspended());
        for (int index : order) {
            StationModule module = modules.get(index);
            double additionalCombatKw = combatActive && module.combatModule() != null
                    ? StationCombatPowerDemand.moduleLoadKw(module) : 0;
            double activationLoadKw = module.powerDrawKw() + additionalCombatKw;
            if (module.isOnline() || module.effectivePowerOutputKw() > 0 || suspended && isIndustry(module)
                    || activationLoadKw > spareKw + 1e-9) continue;
            modules.set(index, withOnline(module, true));
            spareKw -= activationLoadKw;
            changed = true;
        }
        if (!changed) return state;
        double demandKw = modules.stream().filter(StationModule::isOnline)
                .mapToDouble(StationModule::powerDrawKw).sum();
        var updated = copyWithPowerAndModules(station, demandKw, modules);
        var grids = state.powerGrids().stream().map(grid -> grid.entityId().equals(station.id())
                ? new com.spaceconquest.engine.industry.PowerGridState(grid.entityId(),
                station.currentPowerGenerationKw(), demandKw, station.currentPowerGenerationKw() - demandKw,
                grid.batteryCapacityKwh(), grid.currentStoredKwh(), false,
                grid.lastCombatBatteryDrawKwh(), grid.combatIndustrySuspended(), grid.combatPowerDispatchActive()) : grid).toList();
        return state.toBuilder().orbitalStations(state.orbitalStations().stream()
                .map(item -> item.id().equals(station.id()) ? updated : item).toList()).powerGrids(grids).build();
    }

    private static int combatResumePriority(StationModule module) {
        if (StationModule.TYPE_LIFE_SUPPORT.equalsIgnoreCase(module.type())) return 0;
        if (module.combatModule() != null
                || com.spaceconquest.engine.ship.SensorModuleCatalog.module(module.type()) != null) return 1;
        if (StationModule.TYPE_CONTROL.equalsIgnoreCase(module.type())
                || StationModule.TYPE_POWER.equalsIgnoreCase(module.type())
                || StationModule.TYPE_SOLAR_ARRAY.equalsIgnoreCase(module.type())) return 2;
        return 3;
    }

    private static OrbitalStation copyWithPowerAndModules(OrbitalStation station, double demandKw,
                                                            List<StationModule> modules) {
        boolean operational = station.isOperational() || modules.stream().anyMatch(module -> module.isOnline()
                && StationModule.TYPE_CONTROL.equalsIgnoreCase(module.type()));
        return new OrbitalStation(station.id(), station.name(), station.systemId(), station.planetOrbitId(),
                station.ownerEntityId(), station.ownershipType(), station.totalSlots(), modules,
                station.storedCargoKg(), station.currentPowerGenerationKw(), demandKw,
                station.currentShieldHealth(), station.maxShieldHealth(), station.currentHullHealth(),
                station.maxHullHealth(), station.armorMaterialId(), station.armorThicknessCm(), operational,
                station.populations(), station.parkingAltitudeKm(), station.orbitalPhaseRadians(),
                station.storedOreInventory(), station.storedFuelKg(), station.fuelPreservation(), station.structuralMaterialId(), station.constructionMaterialSourcesKg(), station.cabinAtmosphereByProfile());
    }

    static Prepared prepareParticipant(GameState state, String stationId) {
        GameState prepared = prepareForCombat(state, stationId);
        OrbitalStation station = prepared.orbitalStations().stream()
                .filter(item -> item.id().equals(stationId)).findFirst().orElse(null);
        if (station == null || !armed(station)) return new Prepared(prepared, null, null);
        ShipDesign design = design(prepared, station);
        return new Prepared(prepared, fleet(prepared, station, design), design);
    }

    static GameState resumeAfterCombat(GameState state, String stationId) {
        OrbitalStation station = state.orbitalStations().stream()
                .filter(item -> item.id().equals(stationId)).findFirst().orElse(null);
        if (station == null) return state;
        GameState resumed = resumeModulesWithinGeneration(state, station, 0, false);
        OrbitalStation recovered = resumed.orbitalStations().stream()
                .filter(item -> item.id().equals(stationId)).findFirst().orElse(station);
        var grid = resumed.powerGrids().stream().filter(item -> item.entityId().equals(stationId))
                .findFirst().orElse(null);
        if (grid == null) return resumed;
        double capacity = recovered.modules().stream()
                .mapToDouble(StationModule::powerStorageCapacityKwh).sum();
        double storedKwh = Math.min(capacity, Math.max(0, grid.currentStoredKwh()));
        double dischargeKw = recovered.modules().stream().filter(StationModule::isOnline)
                .mapToDouble(StationModule::powerStorageDischargeKw).sum();
        double batteryKw = Math.min(dischargeKw, storedKwh / 24);
        boolean deficit = recovered.currentPowerDemandKw()
                > recovered.currentPowerGenerationKw() + batteryKw + 1e-9;
        GameState balanced = withCombatBrownout(resumed, recovered, deficit);
        return balanced.toBuilder().powerGrids(balanced.powerGrids().stream().map(item ->
                item.entityId().equals(stationId) ? new com.spaceconquest.engine.industry.PowerGridState(
                        item.entityId(), item.totalGenerationKw(), item.totalDemandKw(), item.netBalanceKw(),
                        item.batteryCapacityKwh(), item.currentStoredKwh(), item.isDeficitBrownoutActive(),
                        item.lastCombatBatteryDrawKwh(), false, false) : item).toList()).build();
    }

    static GameState restore(GameState state, List<Fleet> participants) {
        var stations = new ArrayList<OrbitalStation>(state.orbitalStations());
        var grids = new ArrayList<>(state.powerGrids());
        for (OrbitalStation original : state.orbitalStations().stream().filter(StationCombatParticipant::armed).toList()) {
            Fleet participant = participants.stream().filter(item -> item.id().equals(PREFIX + original.id())).findFirst().orElse(null);
            if (participant == null || participant.ships().isEmpty()) {
                stations.replaceAll(item -> item.id().equals(original.id())
                        ? item.withCombatState(0, 0, item.storedCargoKg(), item.modules()) : item);
                grids.removeIf(grid -> grid.entityId().equals(original.id()));
                continue;
            }
            ShipInstance ship = participant.ships().getFirst();
            var modules = new ArrayList<StationModule>(original.modules());
            int mount = 0;
            for (int i = 0; i < modules.size(); i++) {
                StationModule module = modules.get(i);
                ShipModule equipment = equipment(module);
                if (!module.isOnline() || equipment == null) continue;
                if (module.combatModule() != null) {
                    ShipModuleDamage damage = new ShipModuleDamage(ship.moduleDamage().damageByMount().containsKey(mount)
                            ? Map.of(0, ship.moduleDamage().damageByMount().get(mount)) : Map.of());
                    modules.set(i, module.withCombatDamage(damage));
                }
                mount++;
            }
            stations.replaceAll(item -> item.id().equals(original.id())
                    ? item.withCombatState(ship.currentHullHealth(), ship.currentShieldHealth(), ship.storedCargoKg(), modules) : item);
            var grid = grids.stream().filter(item -> item.entityId().equals(original.id())).findFirst().orElse(null);
            double moduleCapacity = original.modules().stream()
                    .mapToDouble(StationModule::powerStorageCapacityKwh).sum();
            double capacity = moduleCapacity;
            if (ship.powerState() != null && (capacity > 0 || grid != null)) {
                double storedKwh = Math.min(capacity, ship.powerState().batteryChargeKwh());
                double previousKwh = grid == null ? 0 : grid.currentStoredKwh();
                double accumulatedDrawKwh = (grid == null ? 0 : grid.lastCombatBatteryDrawKwh())
                        + Math.max(0, previousKwh - storedKwh);
                var updatedGrid = new com.spaceconquest.engine.industry.PowerGridState(original.id(),
                        original.currentPowerGenerationKw(), original.currentPowerDemandKw(),
                        original.currentPowerGenerationKw() - original.currentPowerDemandKw(), capacity,
                        storedKwh, grid != null && grid.isDeficitBrownoutActive(), accumulatedDrawKwh,
                        grid != null && grid.combatIndustrySuspended(), true);
                if (grid == null) grids.add(updatedGrid);
                else grids.replaceAll(item -> item.entityId().equals(original.id()) ? updatedGrid : item);
            }
        }
        return state.toBuilder().orbitalStations(stations).powerGrids(grids).build();
    }

    static boolean isIndustry(StationModule module) {
        return module.productionApplicationId() != null
                || StationModule.TYPE_ORBITAL_FACTORY.equalsIgnoreCase(module.type());
    }

    private static boolean essentialForCombat(StationModule module) {
        return StationModule.TYPE_CONTROL.equalsIgnoreCase(module.type())
                || StationModule.TYPE_LIFE_SUPPORT.equalsIgnoreCase(module.type())
                || module.combatModule() != null
                || com.spaceconquest.engine.ship.SensorModuleCatalog.module(module.type()) != null
                || StationModule.TYPE_POWER.equalsIgnoreCase(module.type())
                || StationModule.TYPE_SOLAR_ARRAY.equalsIgnoreCase(module.type());
    }

    private static StationModule withOnline(StationModule module, boolean online) {
        return new StationModule(module.id(), module.name(), module.type(), module.slotSize(), module.dryMassKg(),
                module.powerDrawKw(), module.powerOutputKw(), module.powerStorageCapacityKwh(), module.materialInputs(),
                module.workforceProfessionId(), module.requiredWorkers(), online, online ? module.paidWorkers() : 0,
                online ? module.dailyWageCostsCredits() : 0, module.cargoCapacityKg(), module.fuelStorageCapacityKg(),
                module.habitationSupportCapacity(), module.foodProductionCapacityKgPerDay(),
                module.cultivationFacilityCapacitySlots(), module.resourceRecovery(), module.combatModule(),
                module.combatDamage(), module.powerFuelMaterialId(), module.powerFuelKgPerDay(),
                module.productionApplicationId(), module.powerStorageChargeKw(), module.powerStorageDischargeKw(),
                module.powerOutputMaterialGradeFamilyId(), module.powerOutputKwByMaterialGrade(),
                module.installedMaterialGradeMassKg(), module.installedMaterialSourcesKg(), module.constructionApplicationIds(),
                module.productionSophistication(), module.productionSize(), module.habitationAtmosphereProfileId())
                .withShipBerthCapacitySlots(module.shipBerthCapacitySlots()).withServiceRates(module.serviceRates());
    }

    private static boolean armed(OrbitalStation station) {
        return station.currentHullHealth() > 0
                && station.modules().stream().anyMatch(module -> module.combatModule() != null
                && usable(module.combatModule()));
    }

    private static boolean usable(ShipModule module) {
        return CombatModuleCatalog.application(module.id()) != null;
    }

    private static ShipModule equipment(StationModule module) {
        if (module.combatModule() != null && usable(module.combatModule())) return module.combatModule();
        return com.spaceconquest.engine.ship.SensorModuleCatalog.module(module.type());
    }

    private static ShipDesign design(GameState state, OrbitalStation station) {
        List<ShipModule> modules = station.modules().stream().filter(StationModule::isOnline)
                .map(StationCombatParticipant::equipment).filter(java.util.Objects::nonNull).toList();
        var moduleIds = modules.stream().map(ShipModule::id).toList();
        double mass = Math.max(1_000, station.modules().stream().mapToDouble(StationModule::dryMassKg).sum());
        double maximumCargo = Math.max(0, station.storedCargoMassKg());
        ShipPowerProfile captured = ShipPowerProfile.capture(modules);
        double moduleBatteryKwh = station.modules().stream()
                .mapToDouble(StationModule::powerStorageCapacityKwh).sum();
        double batteryKwh = captured.batteryKwh() + moduleBatteryKwh;
        double moduleDischargeKw = station.modules().stream().filter(StationModule::isOnline)
                .mapToDouble(StationModule::powerStorageDischargeKw).sum();
        double moduleChargeKw = station.modules().stream().filter(StationModule::isOnline)
                .mapToDouble(StationModule::powerStorageChargeKw).sum();
        double batteryPowerKw = captured.dischargeKw() + moduleDischargeKw;
        double additionalCombatDrawKw = station.modules().stream().filter(StationModule::isOnline)
                .filter(module -> module.combatModule() != null)
                .mapToDouble(module -> Math.max(0, module.combatModule().powerDrawKw() - module.powerDrawKw())).sum();
        double requiredServiceLoadKw = captured.serviceLoadsKw().values().stream()
                .mapToDouble(Double::doubleValue).sum();
        double stationHotelLoadKw = Math.max(requiredServiceLoadKw,
                station.currentPowerDemandKw() + additionalCombatDrawKw);
        var profile = new ShipPowerProfile(station.currentPowerGenerationKw(), captured.chemicalKw(), captured.fissionKw(),
                batteryKwh, captured.chargeKw() + moduleChargeKw, batteryPowerKw, captured.generatorTankKg(),
                captured.reactorTankKg(), stationHotelLoadKw,
                captured.driveKw(), captured.cargoKw(), captured.electricDriveEfficiency(), captured.fuels(), captured.serviceLoadsKw());
        return new ShipDesign(PREFIX + station.id(), station.name(), station.ownerEntityId(), ShipRole.COMBAT_SHIP,
                "steel", moduleIds, station.armorMaterialId(), station.armorThicknessCm(), mass,
                maximumCargo, 0, station.currentPowerGenerationKw() - station.currentPowerDemandKw(),
                Math.max(1, station.maxHullHealth() / 100), 0, 0, false, false,
                ShipManufacturingProfile.baseline(), profile, ShipSensorProfile.capture(modules),
                CombatModuleCatalog.capture(modules));
    }

    private static Fleet fleet(GameState state, OrbitalStation station, ShipDesign design) {
        var damage = new HashMap<Integer, Double>();
        int mount = 0;
        for (StationModule module : station.modules()) {
            ShipModule equipment = equipment(module);
            if (!module.isOnline() || equipment == null) continue;
            if (module.combatModule() != null) {
                double points = module.combatDamage().damageByMount().getOrDefault(0, 0.0);
                if (points > 0) damage.put(mount, points);
            }
            mount++;
        }
        double storedCharge = state.powerGrids().stream().filter(grid -> grid.entityId().equals(station.id()))
                .mapToDouble(com.spaceconquest.engine.industry.PowerGridState::currentStoredKwh).findFirst().orElse(0);
        double charge = Math.min(design.powerProfile().batteryKwh(), storedCharge);
        ShipPowerState empty = ShipPowerState.empty();
        var initialPower = new ShipPowerState(empty.generatorMaterialsKg(), empty.chemicalMixture(), empty.reactorFuel(),
                charge, empty.arraysDeployed(), empty.arrayCondition(), empty.orientationFraction(),
                empty.unmetEssentialHours(), empty.unmetDriveKwh(), empty.unmetCargoKwh(), empty.lastUnmetEssentialKwh(),
                empty.chargedInputKwhToday(), empty.cargoPreservation(), empty.rescueStatus(), empty.shedServices());
        var ship = new ShipInstance(PREFIX + station.id(), design.id(), station.ownerEntityId(),
                station.currentHullHealth(), station.currentShieldHealth(), 0, station.storedCargoKg())
                .withPowerState(initialPower).withModuleDamage(new ShipModuleDamage(damage));
        return new Fleet(PREFIX + station.id(), station.name(), station.ownerEntityId(), station.systemId(),
                "", 0, 0, 0, false, "AGGRESSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.docked(station.id())));
    }
}
