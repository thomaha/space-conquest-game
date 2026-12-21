package com.spaceconquest.engine;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.spaceconquest.engine.industry.FacilityManufacturingCapacity;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreAssayDeserializer;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loads the static game data model from the JSON property files in the resources folder.
 * Loaded lists are cached, since the property files are immutable during a game session.
 */
public class DataModelLoader {

    private static final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new SimpleModule().addDeserializer(OreAssay.class, new OreAssayDeserializer()))
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private static final Map<String, List<?>> cache = new ConcurrentHashMap<>();
    private static volatile List<Technology> technologies;
    private static volatile com.spaceconquest.engine.combat.SpaceDebrisPolicy spaceDebrisPolicy;
    private static volatile com.spaceconquest.engine.market.MarketStockpileConfiguration marketStockpileConfiguration;
    private static volatile com.spaceconquest.engine.industry.IndustryInputBufferConfiguration industryInputBufferConfiguration;
    private static volatile com.spaceconquest.engine.industry.ConstructionMaterialMaintenanceConfiguration constructionMaterialMaintenanceConfiguration;

    private DataModelLoader() {
    }

    public static List<SolarSystem> loadSolarSystems() throws IOException {
        return load("scenarios/sol/solar_systems.json", new TypeReference<>() {});
    }

    public static List<Race> loadRaces() throws IOException {
        return load("races.json", new TypeReference<>() {});
    }

    public static List<Material> loadMaterials() throws IOException {
        return load("materials.json", new TypeReference<>() {});
    }

    public static List<AtmosphericProfile> loadAtmosphericProfiles() throws IOException {
        return load("atmosphere_profiles.json", new TypeReference<>() {});
    }

    public static com.spaceconquest.engine.market.MarketStockpileConfiguration loadMarketStockpileConfiguration() throws IOException {
        var loaded = marketStockpileConfiguration;
        if (loaded != null) return loaded;
        synchronized (DataModelLoader.class) {
            if (marketStockpileConfiguration == null) {
                try (InputStream input = DataModelLoader.class.getClassLoader()
                        .getResourceAsStream("market_stockpile_policy.json")) {
                    if (input == null) throw new IOException("Resource not found: market_stockpile_policy.json");
                    marketStockpileConfiguration = objectMapper.readValue(input,
                            com.spaceconquest.engine.market.MarketStockpileConfiguration.class);
                }
            }
            return marketStockpileConfiguration;
        }
    }

    public static com.spaceconquest.engine.industry.ConstructionMaterialMaintenanceConfiguration loadConstructionMaterialMaintenanceConfiguration()
            throws IOException {
        var loaded = constructionMaterialMaintenanceConfiguration;
        if (loaded != null) return loaded;
        synchronized (DataModelLoader.class) {
            if (constructionMaterialMaintenanceConfiguration == null) {
                try (InputStream input = DataModelLoader.class.getClassLoader()
                        .getResourceAsStream("construction_material_maintenance_policy.json")) {
                    if (input == null) throw new IOException("Resource not found: construction_material_maintenance_policy.json");
                    constructionMaterialMaintenanceConfiguration = objectMapper.readValue(input,
                            com.spaceconquest.engine.industry.ConstructionMaterialMaintenanceConfiguration.class);
                }
            }
            return constructionMaterialMaintenanceConfiguration;
        }
    }

    public static com.spaceconquest.engine.industry.IndustryInputBufferConfiguration loadIndustryInputBufferConfiguration()
            throws IOException {
        var loaded = industryInputBufferConfiguration;
        if (loaded != null) return loaded;
        synchronized (DataModelLoader.class) {
            if (industryInputBufferConfiguration == null) {
                try (InputStream input = DataModelLoader.class.getClassLoader()
                        .getResourceAsStream("industry_input_buffer_policy.json")) {
                    if (input == null) throw new IOException("Resource not found: industry_input_buffer_policy.json");
                    industryInputBufferConfiguration = objectMapper.readValue(input,
                            com.spaceconquest.engine.industry.IndustryInputBufferConfiguration.class);
                }
            }
            return industryInputBufferConfiguration;
        }
    }

    public static List<Technology> loadTechnologies() throws IOException {
        List<Technology> loaded = technologies;
        if (loaded != null) return loaded;
        synchronized (DataModelLoader.class) {
            loaded = technologies;
            if (loaded == null) {
                List<JsonNode> definitions = load("technologies.json", new TypeReference<>() {});
                com.spaceconquest.engine.technology.TechnologyDataCompression.expand(definitions);
                var combined = new java.util.ArrayList<>(definitions.stream()
                        .map(DataModelLoader::flattenApplications).toList());
                combined.addAll(load("ship_equipment_technologies.json", new TypeReference<>() {}));
                combined.addAll(load("geoengineering_technologies.json", new TypeReference<>() {}));
                loaded = List.copyOf(combined);
                technologies = loaded;
            }
        }
        return loaded;
    }

    public static com.spaceconquest.engine.combat.SpaceDebrisPolicy loadSpaceDebrisPolicy() throws IOException {
        var loaded = spaceDebrisPolicy;
        if (loaded != null) return loaded;
        synchronized (DataModelLoader.class) {
            if (spaceDebrisPolicy == null) {
                try (InputStream input = DataModelLoader.class.getClassLoader().getResourceAsStream("space_debris_policy.json")) {
                    if (input == null) throw new IOException("Resource not found: space_debris_policy.json");
                    spaceDebrisPolicy = objectMapper.readValue(input, com.spaceconquest.engine.combat.SpaceDebrisPolicy.class);
                }
            }
            return spaceDebrisPolicy;
        }
    }

    private static Technology flattenApplications(JsonNode definition) {
        try {
            Technology technology = objectMapper.treeToValue(definition, Technology.class);
            var applications = new java.util.ArrayList<TechnicalApplication>();
            JsonNode entries = definition.path("applications");
            if (entries.isArray()) for (JsonNode entry : entries) flattenApplication(entry, applications);
            return new Technology(technology.id(), technology.name(), technology.description(), technology.complexity(),
                    technology.requiredTechnologies(), applications, technology.researchPoints(), technology.development(),
                    technology.baselineApplications());
        } catch (IOException exception) {
            throw new java.io.UncheckedIOException("Cannot load technology application tree", exception);
        }
    }

    private static void flattenApplication(JsonNode definition, List<TechnicalApplication> result) throws IOException {
        result.add(objectMapper.treeToValue(definition, TechnicalApplication.class));
        JsonNode nested = definition.path("applications");
        if (nested.isArray()) for (JsonNode application : nested) flattenApplication(application, result);
    }

    public static List<FacilityManufacturingCapacity.Limit> loadFacilityManufacturingLimits() throws IOException {
        return load("facility_manufacturing_limits.json", new TypeReference<>() {});
    }

    public static List<com.spaceconquest.engine.industry.ProductionWork.Definition> loadProductionWork() throws IOException {
        return loadTechnologies().stream().flatMap(t -> t.applications().stream())
                .filter(a -> a.productionRecipe() != null && a.productionRecipe().work() != null)
                .map(a -> a.productionRecipe().work()).toList();
    }

    public static List<StarProperty> loadStarProperties() throws IOException {
        return load("star_properties.json", new TypeReference<>() {});
    }

    public static List<Profession> loadProfessions() throws IOException {
        return load("professions.json", new TypeReference<>() {});
    }

    public static List<Empire> loadEmpires() throws IOException {
        return load("scenarios/sol/empires.json", new TypeReference<>() {});
    }

    public static List<Corporation> loadCorporations() throws IOException {
        return load("scenarios/sol/corporations.json", new TypeReference<>() {});
    }

    public static List<com.spaceconquest.engine.espionage.PirateBase> loadPirateBases() throws IOException {
        return load("scenarios/sol/pirate_bases.json", new TypeReference<>() {});
    }

    public static List<MinistryPortfolio> loadMinistries() throws IOException {
        return load("ministries.json", new TypeReference<>() {});
    }

    public static Empire loadEmpire(String id) throws IOException {
        return loadEmpires().stream()
                .filter(e -> e.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new IOException("Empire not found: " + id));
    }

    public static Corporation loadCorporation(String id) throws IOException {
        return loadCorporations().stream()
                .filter(c -> c.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new IOException("Corporation not found: " + id));
    }

    public static MinistryPortfolio loadMinistry(String id) throws IOException {
        return loadMinistries().stream()
                .filter(m -> m.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new IOException("Ministry portfolio not found: " + id));
    }

    public static SolarSystem loadSolarSystem(String id) throws IOException {
        return loadSolarSystems().stream()
                .filter(ss -> ss.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new IOException("Solar system not found: " + id));
    }

    /**
     * Clears the resource cache. Intended for tests and for reloading modified data files.
     */
    public static void clearCache() {
        cache.clear();
        marketStockpileConfiguration = null;
        constructionMaterialMaintenanceConfiguration = null;
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> load(String resource, TypeReference<List<T>> type) throws IOException {
        List<?> cached = cache.get(resource);
        if (cached != null) {
            return (List<T>) cached;
        }
        try (InputStream is = DataModelLoader.class.getClassLoader().getResourceAsStream(resource)) {
            if (is == null) {
                throw new IOException("Resource not found: " + resource);
            }
            List<T> values = objectMapper.readValue(is, type);
            cache.put(resource, values);
            return values;
        }
    }
}
