package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.market.MarketProcessor;
import com.spaceconquest.engine.market.MarketHubPricing;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Converts the global transport reference into body-scaled daily carrier quantities. */
public final class PlanetaryTransportPolicy {
    public static final String PERSONNEL = "personnel";
    public static final String GOODS = "goods";
    private static final double DAYS_PER_YEAR = 365.0;
    private static final Reference REFERENCE = load();

    private PlanetaryTransportPolicy() {}

    public static Map<String, Double> dailyFuelDemandKg(long residents) {
        return dailyFuelDemandKg(residents, referenceBiofuelShare());
    }

    public static Map<String, Double> dailyFuelDemandKg(long residents, double biofuelShare) {
        if (residents < 0) throw new IllegalArgumentException("Negative resident count");
        requireFraction(biofuelShare, "Invalid transport biofuel share");
        var demand = new java.util.HashMap<String, Double>();
        REFERENCE.transportSectors().values().forEach(sector -> addFuelDemand(demand,
                sector.annualFuelMassMillionMetricTonnes(), residents, biofuelShare));
        return Map.copyOf(demand);
    }

    private static void addFuelDemand(Map<String, Double> demand, double annualMass, long residents,
                                      double biofuelShare) {
        demand.merge(resourceId("biofuel"), dailyKgPerResident(annualMass * biofuelShare) * residents, Double::sum);
        demand.merge(resourceId("fossilFuel"), dailyKgPerResident(annualMass * (1 - biofuelShare)) * residents,
                Double::sum);
    }

    public static double dailyFuelCostPerResident(String sectorId) {
        return dailyFuelCostPerResident(sectorId, null, java.util.List.of());
    }

    public static double dailyFuelCostPerResident(String sectorId, String bodyId,
                                                   java.util.Collection<CommercialHub> hubs) {
        return dailyFuelCostPerResident(sectorId, bodyId, hubs, referenceBiofuelShare());
    }

    public static double dailyFuelCostPerResident(String sectorId, String bodyId,
            java.util.Collection<CommercialHub> hubs, double biofuelShare) {
        requireFraction(biofuelShare, "Invalid transport biofuel share");
        Sector sector = REFERENCE.transportSectors().get(sectorId);
        if (sector == null) throw new IllegalArgumentException("Unknown transport sector: " + sectorId);
        double total = sector.annualFuelMassMillionMetricTonnes();
        return dailyKgPerResident(total * biofuelShare) * localPricePerKg(resourceId("biofuel"), bodyId, hubs)
                + dailyKgPerResident(total * (1 - biofuelShare))
                * localPricePerKg(resourceId("fossilFuel"), bodyId, hubs);
    }

    public static double referenceBiofuelShare() {
        double total = REFERENCE.transportSectors().values().stream()
                .mapToDouble(Sector::annualFuelMassMillionMetricTonnes).sum();
        double biofuel = REFERENCE.transportSectors().values().stream()
                .mapToDouble(sector -> sector.fuelMassByTypeMillionMetricTonnes().getOrDefault("biofuel", 0.0)).sum();
        return total <= 0 ? 0 : biofuel / total;
    }

    public static double biofuelShare(GameState state, String bodyId) {
        String systemId = systemIdForBody(state, bodyId);
        return state.systemEconomies().stream().filter(value -> value.systemId().equals(systemId))
                .mapToDouble(SystemEconomy::transportBiofuelShare).findFirst().orElse(referenceBiofuelShare());
    }

    public static double annualFuelMassMillionTonnes(String sectorId) {
        return sector(sectorId).annualFuelMassMillionMetricTonnes();
    }

    public static double publicTransportShare() {
        return REFERENCE.publicTransportShare();
    }

    public static double publicTransportCostPerResidentDay(String bodyId,
                                                            java.util.Collection<CommercialHub> hubs) {
        return publicTransportCostPerResidentDay(bodyId, hubs, publicTransportShare());
    }

    public static double publicTransportCostPerResidentDay(String bodyId,
            java.util.Collection<CommercialHub> hubs, double share) {
        return publicTransportCostPerResidentDay(bodyId, hubs, share, referenceBiofuelShare());
    }

    public static double publicTransportCostPerResidentDay(String bodyId,
            java.util.Collection<CommercialHub> hubs, double share, double biofuelShare) {
        if (!fraction(share)) throw new IllegalArgumentException("Invalid public transport share");
        return share * fullTransportCostPerResidentDay(bodyId, hubs, biofuelShare);
    }

    public static double fullTransportFuelCostPerResidentDay(String bodyId,
            java.util.Collection<CommercialHub> hubs) {
        return fullTransportFuelCostPerResidentDay(bodyId, hubs, referenceBiofuelShare());
    }

    public static double fullTransportFuelCostPerResidentDay(String bodyId,
            java.util.Collection<CommercialHub> hubs, double biofuelShare) {
        return java.util.stream.Stream.of(PERSONNEL, GOODS)
                .mapToDouble(sector -> dailyFuelCostPerResident(sector, bodyId, hubs, biofuelShare)).sum();
    }

    public static double dailyElectricityDemandKwh(String sectorId, long residents) {
        if (residents < 0) throw new IllegalArgumentException("Negative resident count");
        return dailyElectricityKwhPerResident(sectorId) * residents;
    }

    public static double dailyTransportCostPerResident(String sectorId, String bodyId,
            java.util.Collection<CommercialHub> hubs) {
        return dailyTransportCostPerResident(sectorId, bodyId, hubs, referenceBiofuelShare());
    }

    public static double dailyTransportCostPerResident(String sectorId, String bodyId,
            java.util.Collection<CommercialHub> hubs, double biofuelShare) {
        return dailyTransportCostPerResident(sectorId, bodyId, hubs, biofuelShare, 0.0);
    }

    public static double dailyTransportCostPerResident(String sectorId, String bodyId,
            java.util.Collection<CommercialHub> hubs, double biofuelShare, double electricityPricePerKwh) {
        return dailyFuelCostPerResident(sectorId, bodyId, hubs, biofuelShare)
                + electricityCostPerResidentDay(sectorId, electricityPricePerKwh);
    }

    public static double fullTransportCostPerResidentDay(String bodyId,
            java.util.Collection<CommercialHub> hubs) {
        return fullTransportCostPerResidentDay(bodyId, hubs, referenceBiofuelShare());
    }

    public static double fullTransportCostPerResidentDay(String bodyId,
            java.util.Collection<CommercialHub> hubs, double biofuelShare) {
        return fullTransportCostPerResidentDay(bodyId, hubs, biofuelShare, 0.0);
    }

    public static double fullTransportCostPerResidentDay(String bodyId,
            java.util.Collection<CommercialHub> hubs, double biofuelShare, double electricityPricePerKwh) {
        return fullTransportFuelCostPerResidentDay(bodyId, hubs, biofuelShare)
                + java.util.stream.Stream.of(PERSONNEL, GOODS)
                .mapToDouble(sector -> electricityCostPerResidentDay(sector, electricityPricePerKwh)).sum();
    }

    private static void requireFraction(double value, String message) {
        if (!fraction(value)) throw new IllegalArgumentException(message);
    }

    public static double effectivePublicTransportShare(GameState state, String bodyId) {
        String systemId = systemIdForBody(state, bodyId);
        var systemEconomy = state.systemEconomies().stream()
                .filter(value -> value.systemId().equals(systemId))
                .findFirst().orElse(null);
        double policyShare = systemEconomy == null ? publicTransportShare() : systemEconomy.publicTransportShare();
        double infrastructureAllocation = systemEconomy == null ? 1.0 : systemEconomy.infrastructureAllocation();
        return policyShare * Math.clamp(infrastructureAllocation, 0, 1);
    }

    public static double privateTransportShare(GameState state, String bodyId) {
        return 1.0 - effectivePublicTransportShare(state, bodyId);
    }

    public static double dailyElectricityKwhPerResident(String sectorId) {
        double transportTwh = REFERENCE.transportSectors().values().stream()
                .mapToDouble(Sector::annualElectricityTwh).sum();
        return com.spaceconquest.engine.industry.ElectricityDemandReference.load()
                .kwhPerPersonDay("transport") * sector(sectorId).annualElectricityTwh() / transportTwh;
    }

    public static long bodyPopulation(GameState state, String bodyId) {
        long population = 0;
        for (var system : state.solarSystems()) for (var planet : system.planets()) {
            if (planet.id().equals(bodyId)) population += people(planet.populations());
            for (var moon : planet.moons()) if (moon.id().equals(bodyId)) population += people(moon.populations());
            for (var belt : system.asteroidBelts()) if (belt.id().equals(bodyId)) population += people(belt.populations());
        }
        for (var station : state.orbitalStations())
            if (station.id().equals(bodyId)) population += people(station.populations());
        return population;
    }

    public static Set<String> planetarySurfaceBodyIds(Iterable<SolarSystem> systems) {
        var bodyIds = new java.util.HashSet<String>();
        for (SolarSystem system : systems) for (var planet : system.planets()) {
            bodyIds.add(planet.id());
            planet.moons().forEach(moon -> bodyIds.add(moon.id()));
        }
        return Set.copyOf(bodyIds);
    }

    public static Set<String> planetarySurfaceBodyIds(Iterable<SolarSystem> systems, String systemId) {
        var bodyIds = new java.util.HashSet<String>();
        for (SolarSystem system : systems) {
            if (!system.id().equals(systemId)) continue;
            for (var planet : system.planets()) {
                bodyIds.add(planet.id());
                planet.moons().forEach(moon -> bodyIds.add(moon.id()));
            }
            break;
        }
        return Set.copyOf(bodyIds);
    }

    public static long planetarySurfacePopulation(GameState state, String systemId) {
        for (SolarSystem system : state.solarSystems()) {
            if (!system.id().equals(systemId)) continue;
            long population = 0;
            for (var planet : system.planets()) {
                population += people(planet.populations());
                for (var moon : planet.moons()) population += people(moon.populations());
            }
            return population;
        }
        return 0;
    }

    public static double electricityCostPerResidentDay(String sectorId) {
        return electricityCostPerResidentDay(sectorId, 0.0);
    }

    public static double electricityCostPerResidentDay(String sectorId, double electricityPricePerKwh) {
        if (!Double.isFinite(electricityPricePerKwh) || electricityPricePerKwh < 0)
            throw new IllegalArgumentException("Invalid electricity tariff");
        return dailyElectricityKwhPerResident(sectorId)
                * electricityPricePerKwh;
    }

    public static String resourceId(String fuelType) {
        String resourceId = REFERENCE.carrierResourceMapping().get(fuelType);
        if (resourceId == null) throw new IllegalArgumentException("Unknown transport fuel type: " + fuelType);
        return resourceId;
    }

    private static Sector sector(String id) {
        Sector sector = REFERENCE.transportSectors().get(id);
        if (sector == null) throw new IllegalArgumentException("Unknown transport sector: " + id);
        return sector;
    }

    private static double dailyKgPerResident(double annualMillionTonnes) {
        return annualMillionTonnes * 1_000_000_000.0 / REFERENCE.population() / DAYS_PER_YEAR;
    }

    private static double localPricePerKg(String resourceId, String bodyId,
                                          java.util.Collection<CommercialHub> hubs) {
        if (bodyId == null || hubs == null) return MarketProcessor.basePricePerKg(resourceId);
        double lowest = hubs.stream().filter(hub -> bodyId.equals(hub.entityId()))
                .mapToDouble(hub -> buyerPrice(hub, resourceId)).filter(price -> price > 0)
                .min().orElse(0.0);
        if (lowest > 0) return lowest;
        return MarketProcessor.basePricePerKg(resourceId);
    }

    private static double buyerPrice(CommercialHub hub, String resourceId) {
        MarketOrder order = hub.activeOrders().get(resourceId);
        return order == null || order.supplyKg() <= 0 || !Double.isFinite(order.pricePerKg())
                ? 0 : MarketHubPricing.buyerPrice(hub, order.pricePerKg());
    }

    private static long people(java.util.List<com.spaceconquest.engine.Population> populations) {
        return populations == null ? 0 : populations.stream().mapToLong(
                com.spaceconquest.engine.Population::totalCount).sum();
    }

    private static String systemIdForBody(GameState state, String bodyId) {
        for (var system : state.solarSystems()) {
            if (system.planets().stream().anyMatch(planet -> planet.id().equals(bodyId)
                    || planet.moons().stream().anyMatch(moon -> moon.id().equals(bodyId)))
                    || system.asteroidBelts().stream().anyMatch(belt -> belt.id().equals(bodyId)))
                return system.id();
        }
        return state.orbitalStations().stream().filter(station -> station.id().equals(bodyId))
                .map(station -> station.systemId()).findFirst().orElse("");
    }

    private static Reference load() {
        try (var input = PlanetaryTransportPolicy.class.getResourceAsStream("/planetary_transport_reference.json")) {
            if (input == null) throw new IOException("Missing planetary transport reference");
            Reference value = new ObjectMapper().readValue(input, Reference.class);
            value.validate();
            return value;
        } catch (IOException exception) {
            throw new UncheckedIOException("Unable to load planetary transport reference", exception);
        }
    }

    private record Reference(int referenceYear, long population,
                             double annualFuelMassMillionMetricTonnes, double annualFuelEnergyEj,
                             double annualElectricityTwh, double publicTransportShare,
                             Map<String, String> carrierResourceMapping,
                             Map<String, Sector> transportSectors,
                             List<String> notes, List<String> sources) {
        private void validate() {
            if (referenceYear <= 0 || population <= 0 || !positive(annualFuelMassMillionMetricTonnes)
                    || !positive(annualFuelEnergyEj) || !positive(annualElectricityTwh)
                    || !fraction(publicTransportShare)
                    || carrierResourceMapping == null || transportSectors == null
                    || !transportSectors.containsKey(PERSONNEL) || !transportSectors.containsKey(GOODS)
                    || carrierResourceMapping.values().stream().anyMatch(value -> value == null || value.isBlank()))
                throw new IllegalArgumentException("Invalid planetary transport reference");
            for (Sector sector : transportSectors.values()) sector.validate(carrierResourceMapping);
            double fuelTotal = transportSectors.values().stream()
                    .mapToDouble(Sector::annualFuelMassMillionMetricTonnes).sum();
            double electricityTotal = transportSectors.values().stream()
                    .mapToDouble(Sector::annualElectricityTwh).sum();
            if (Math.abs(fuelTotal - annualFuelMassMillionMetricTonnes) > 1e-6
                    || Math.abs(electricityTotal - annualElectricityTwh) > 1e-6)
                throw new IllegalArgumentException("Planetary transport totals do not reconcile");
        }
    }

    private record Sector(double annualFuelMassMillionMetricTonnes, double annualElectricityTwh,
                          Map<String, Double> fuelMassByTypeMillionMetricTonnes) {
        private void validate(Map<String, String> mapping) {
            if (!positive(annualFuelMassMillionMetricTonnes) || !positive(annualElectricityTwh)
                    || fuelMassByTypeMillionMetricTonnes == null || fuelMassByTypeMillionMetricTonnes.isEmpty()
                    || fuelMassByTypeMillionMetricTonnes.keySet().stream().anyMatch(id -> !mapping.containsKey(id))
                    || fuelMassByTypeMillionMetricTonnes.values().stream().anyMatch(value -> !positive(value)))
                throw new IllegalArgumentException("Invalid transport sector reference");
            double sum = fuelMassByTypeMillionMetricTonnes.values().stream().mapToDouble(Double::doubleValue).sum();
            if (Math.abs(sum - annualFuelMassMillionMetricTonnes) > 1e-6)
                throw new IllegalArgumentException("Transport fuel totals do not reconcile");
        }
    }

    private static boolean positive(double value) {
        return Double.isFinite(value) && value > 0;
    }

    private static boolean fraction(double value) {
        return Double.isFinite(value) && value >= 0 && value <= 1;
    }
}
