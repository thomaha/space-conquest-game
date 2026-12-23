package com.spaceconquest.engine;

import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.market.CorporateInvestmentProcessor;
import com.spaceconquest.engine.scenario.OpeningMarketSeeder;
import com.spaceconquest.engine.scenario.StartingEconomySeeder;
import com.spaceconquest.engine.scenario.StartingPopulationProfile;

import java.io.IOException;
import java.util.*;

public class GalaxyGenerator {

    private static final List<String> STAR_NAMES = List.of(
        "Alpha Centauri", "Sirius", "Canopus", "Arcturus", "Vega", "Capella", "Rigel", "Procyon", "Achernar", "Betelgeuse",
        "Hadar", "Altair", "Acrux", "Aldebaran", "Spica", "Antares", "Pollux", "Fomalhaut", "Deneb", "Mimosa",
        "Regulus", "Adhara", "Castor", "Gacrux", "Shaula", "Bellatrix", "Elnath", "Miaplacidus", "Alnilam", "Alnair",
        "Alioth", "Alnitak", "Dubhe", "Mirfak", "Wezen", "Sargas", "Kaus Australis", "Avior", "Alkaid", "Menkalinan",
        "Atria", "Alhena", "Peacock", "Alsephina", "Mirzam", "Alphard", "Algieba", "Hamal", "Diphda", "Nunki",
        "Menkent", "Mirach", "Alpheratz", "Saiph", "Kochab", "Ras Alhague", "Algol", "Almach", "Denebola", "Alphekka",
        "Aludra", "Gienah", "Markab", "Menkar", "Alnitak", "Mintaka", "Polaris", "Eltanin", "Kaus Media", "Schedar",
        "Naos", "Almuredin", "Kaus Borealis", "Kornephoros", "Zubeneschamali", "Caph", "Dschubba", "Muphrid", "Albireo", "Scheat",
        "Alnair", "Alcyone", "Alderamin", "Kraz", "Markab", "Menkar", "Algenib", "Alkarab", "Alsuhail", "Ankaa",
        "Arneb", "Ascella", "Aspidiske", "Asterope", "Atik", "Atlas", "Auva", "Azha", "Baten Kaitos", "Beid",
        "Botein", "Canes Venatici", "Celaeno", "Chara", "Cor Caroli", "Cujam", "Curtiss", "Dabih", "Deneb Algedi", "Dschubba",
        "Edasich", "Electra", "Enif", "Errai", "Fawaris", "Fulu", "Furud", "Gemma", "Gianfar", "Gomeisa",
        "Graffias", "Grumium", "Haedi", "Hamal", "Hassaleh", "Hatysa", "Helvetios", "Heze", "Homam", "Hyadum",
        "Iklil", "Imai", "Intercrus", "Izar", "Jabbah", "Kaffaljidhma", "Kajam", "Kaus Borealis", "Kaus Media", "Keid",
        "Kitalpha", "Kraz", "Kuma", "Kurhah", "La Superba", "Larawag", "Lesath", "Libertas", "Lich", "Lilii Borea",
        "Maia", "Marfik", "Matar", "Mebsuta", "Megrez", "Meissa", "Mekbuda", "Meleph", "Menkalinan", "Menkar",
        "Menkib", "Merak", "Merga", "Merope", "Mesarthim", "Miaplacidus", "Mimosa", "Minchir", "Minelauva", "Mintaka",
        "Mira", "Mirach", "Miram", "Mirfak", "Mirzam", "Misam", "Mizar", "Mothallah", "Muliphein", "Muphrid",
        "Muscida", "Nair al Saif", "Nan He", "Nashira", "Nekkar", "Nihal", "Nunki", "Nusakan", "Okab", "Paivine",
        "Pherkad", "Phurad", "Piautos", "Pikent", "Polaris Australis", "Polis", "Porrima", "Praecipua", "Prima Hyadum", "Propus",
        "Ran", "Rana", "Rasalas", "Rasalgethi", "Rasalhague", "Rastaban", "Regor", "Regulus", "Revati", "Rigel Kentaurus",
        "Rotanev", "Ruchbah", "Rukbat", "Sabik", "Sadachbia", "Sadalbari", "Sadalmelik", "Sadalsuud", "Sadr", "Saiph",
        "Salm", "Sargas", "Sarin", "Sceptrum", "Scheat", "Schedar", "Secunda Hyadum", "Segin", "Seginus", "Sham",
        "Shaula", "Shelyak", "Sheratan", "Sirius", "Situla", "Skat", "Spica", "Sualocin", "Subra", "Suhail",
        "Sulafat", "Syrma", "Tabit", "Taiyangshou", "Talitha", "Tania Borealis", "Tania Australis", "Tarazed", "Taygeta", "Tegmine",
        "Tejat", "Terebellum", "Theemin", "Thuban", "Tiaki", "Tianguan", "Tianyi", "Toliman", "Torcular", "Tureis",
        "Unukalhai", "Unurgunite", "Uruk", "Vega", "Veritate", "Vindemiatrix", "Wasat", "Wazn", "Wezen", "Xamidimura",
        "Yed Prior", "Yed Posterior", "Yildun", "Zaniah", "Zaurak", "Zavijava", "Zhang", "Zibal", "Zosma", "Zubenelgenubi",
        "Zubenelhakrabi", "Zubeneschamali"
    );

    private static final List<String> PLANET_TYPES = List.of(
        "terrestrial", "desert", "ocean", "lava", "ice", "gas_giant", "ice_giant", "dwarf_planet", "protoplanet",
        "barren", "toxic"
    );
    private static final double SOLAR_MASS = 1.989e30;

    private final List<Material> naturalMaterials;
    private final List<Race> races;
    private final List<StarProperty> starProperties;
    private final PlanetaryGeologyPolicy geologyPolicy;
    private final StellarAgePolicy stellarAgePolicy;
    private final StartingPopulationProfile startingPopulationProfile;
    private final Random random;
    private final long seed;

    public GalaxyGenerator() throws IOException {
        this(new Random().nextLong());
    }

    public GalaxyGenerator(long seed) throws IOException {
        this.seed = seed;
        this.random = new Random(seed);
        this.naturalMaterials = DataModelLoader.loadMaterials().stream()
                .filter(Material::foundInNature)
                .toList();
        this.races = DataModelLoader.loadRaces();
        this.starProperties = DataModelLoader.loadStarProperties();
        this.geologyPolicy = PlanetaryGeologyPolicy.load();
        this.stellarAgePolicy = StellarAgePolicy.load();
        this.startingPopulationProfile = StartingPopulationProfile.load();
    }

    public long generationSeed() {
        return seed;
    }

    public List<SolarSystem> generate(int numSystems) {
        return generate(numSystems, GameStartScenario.PRE_SPACE_FLIGHT);
    }

    public List<SolarSystem> generate(int numSystems, GameStartScenario scenario) {
        return setupScenario(generateRawSystems(numSystems),
                scenario != null ? scenario : GameStartScenario.PRE_SPACE_FLIGHT);
    }

    private List<SolarSystem> generateRawSystems(int numSystems) {
        List<SolarSystem> systems = new ArrayList<>();
        List<String> availableNames = new ArrayList<>(new LinkedHashSet<>(STAR_NAMES));
        Collections.shuffle(availableNames, random);

        for (int i = 0; i < numSystems; i++) {
            String name;
            if (i < availableNames.size()) {
                name = availableNames.get(i);
            } else {
                // Procedural fallback: e.g., HD 123456 or HIP 12345
                name = (random.nextBoolean() ? "HD " : "HIP ") + random.nextInt(1000, 999999);
            }
            systems.add(generateSolarSystem(name, i));
        }
        return systems;
    }

    public GameState generateGameState(int numSystems, GameStartScenario scenario) {
        return generateGameState(numSystems, 0, scenario);
    }

    public GameState generateGameState(int numSystems, int numAIEmpires, GameStartScenario scenario) {
        GameStartScenario activeScenario = scenario != null ? scenario : GameStartScenario.PRE_SPACE_FLIGHT;
        List<SolarSystem> rawSystems = generateRawSystems(numSystems);
        
        List<Empire> allEmpires = new ArrayList<>();
        List<Corporation> allCorporations = new ArrayList<>();
        List<CommercialHub> allHubs = new ArrayList<>();
        List<com.spaceconquest.engine.industry.GeologicalDeposit> allDeposits = new ArrayList<>();
        List<com.spaceconquest.engine.industry.PowerGridState> allGrids = new ArrayList<>();
        List<com.spaceconquest.engine.economy.SystemEconomy> allEconomies = new ArrayList<>();
        List<IndustrialFacility> allFacilities = new ArrayList<>();
        StartingEconomySeeder economySeeder = new StartingEconomySeeder(races);
        int maxAI = Math.min(numAIEmpires, rawSystems.size() - 1);
        Set<String> reservedHomes = rawSystems.stream().limit(maxAI + 1L)
                .map(SolarSystem::id).collect(java.util.stream.Collectors.toSet());
        Set<String> claimedSystems = new HashSet<>();

        // 1. Setup Player Empire
        Race humanRace = races.stream().filter(r -> r.id().equals("human")).findFirst().orElse(races.getFirst());
        SolarSystem playerHome = prepareHomeSystem(rawSystems.getFirst(), humanRace, activeScenario);
        
        // Replace raw home with configured home in systems list
        List<SolarSystem> systems = new ArrayList<>(rawSystems);
        systems.set(0, playerHome);

        Empire playerEmpire = createEmpireForGenerator(
                "terran_confederation", "Terran Confederation", humanRace, playerHome, systems,
                activeScenario, reservedHomes
        );
        allEmpires.add(playerEmpire);
        claimedSystems.addAll(playerEmpire.controlledSystemIds());
        populateClaimedExpansionSystems(systems, playerEmpire, humanRace, activeScenario);
        setupEmpireAssets(playerEmpire, playerHome, systems, activeScenario, economySeeder,
                allCorporations, allFacilities, allHubs, allDeposits, allGrids);

        // 2. Setup AI Empires
        List<Race> aiRaces = races.stream().filter(r -> !r.id().equals("human")).toList();
        if (aiRaces.isEmpty()) aiRaces = races;

        for (int i = 0; i < maxAI; i++) {
            SolarSystem rawAIHome = systems.get(i + 1);
            Race aiRace = aiRaces.get(i % aiRaces.size());
            
            SolarSystem aiHome = prepareHomeSystem(rawAIHome, aiRace, activeScenario);
            systems.set(i + 1, aiHome);

            String id = "ai_empire_" + (i + 1);
            String name = aiRace.name() + " Collective " + (i + 1);
            
            Set<String> unavailable = new HashSet<>(reservedHomes);
            unavailable.addAll(claimedSystems);
            Empire aiEmpire = createEmpireForGenerator(id, name, aiRace, aiHome, systems,
                    activeScenario, unavailable);
            allEmpires.add(aiEmpire);
            claimedSystems.addAll(aiEmpire.controlledSystemIds());
            populateClaimedExpansionSystems(systems, aiEmpire, aiRace, activeScenario);
            setupEmpireAssets(aiEmpire, aiHome, systems, activeScenario, economySeeder,
                    allCorporations, allFacilities, allHubs, allDeposits, allGrids);
        }

        // 3. Setup Economies for all controlled systems
        var societalPolicy = com.spaceconquest.engine.scenario.SocietalEconomicOwnershipPolicy.load();
        for (Empire emp : allEmpires) {
            var societyProfile = societalPolicy.forSociety(emp.societyStructure());
            for (String sysId : emp.controlledSystemIds()) {
                SolarSystem sys = systems.stream().filter(s -> s.id().equals(sysId)).findFirst().orElse(null);
                if (sys == null) continue;
                
                long sysPop = 0;
                for (Planet p : sys.planets()) {
                    for (Population pop : p.populations()) {
                        sysPop += pop.totalCount();
                    }
                    for (Moon moon : p.moons()) {
                        for (Population pop : moon.populations()) sysPop += pop.totalCount();
                    }
                }
                for (AsteroidBelt belt : sys.asteroidBelts())
                    for (Population pop : belt.populations()) sysPop += pop.totalCount();
                if (sysPop > 0) {
                    allEconomies.add(com.spaceconquest.engine.economy.SystemEconomy.createDefault(
                            sys.id(), emp.id(), sysPop,
                            societalPolicy.householdServiceRequirementShare(emp.societyStructure()))
                            .withSocietalFundingShares(societyProfile.publicEducationFundingShare(),
                                    societyProfile.publicHealthFundingShare(),
                                    societyProfile.publicWelfareFundingShare(), sysPop));
                }
            }
        }

        List<IndustryAccount> openingIndustryAccounts = fundOpeningIndustry(allEmpires, allCorporations, allFacilities);

        GameState initial = GameState.builder()
                .status("RUNNING")
                .solarSystems(systems)
                .empires(allEmpires.stream().map(empire -> com.spaceconquest.engine.scenario.StartingApplicationKnowledge
                        .forAssets(empire, allFacilities, allCorporations)).toList())
                .corporations(allCorporations)
                .commercialHubs(allHubs)
                .geologicalDeposits(allDeposits)
                .powerGrids(allGrids)
                .industrialFacilities(allFacilities)
                .industryAccounts(openingIndustryAccounts)
                .systemEconomies(allEconomies)
                .householdAccounts(economySeeder.createOpeningHouseholds(systems, allEmpires))
                .build();
        initial = recordOpeningIndustryCapital(initial, allFacilities, openingIndustryAccounts);
        initial = com.spaceconquest.engine.scenario.StartingResearchKnowledge.seedGenerations(initial, activeScenario);
        initial = com.spaceconquest.engine.industry.GeologicalSurveySeeder.seed(initial);
        initial = com.spaceconquest.engine.ecology.WildResourceStockSeeder.seed(initial);
        initial = new com.spaceconquest.engine.scenario.StartingOrbitalStationSeeder()
                .seed(initial, activeScenario, races);
        initial = new com.spaceconquest.engine.scenario.StartingResupplyVesselSeeder()
                .seed(initial, activeScenario);
        var openingMarket = new OpeningMarketSeeder();
        initial = openingMarket.align(initial, races);
        // Opening suppliers need the existing infrastructure and housing stock to size replacements.
        var municipalProcessor = new com.spaceconquest.engine.economy.PlanetaryMunicipalProcessor();
        initial = initial.withPlanetaryBalanceSheets(municipalProcessor.createOpeningBalanceSheets(initial, activeScenario));
        initial = new com.spaceconquest.engine.scenario.StartingResidentialHousingSeeder()
                .seed(initial, activeScenario);
        initial = com.spaceconquest.engine.scenario.OpeningIndustrySeeder.apply(initial, activeScenario);
        initial = new com.spaceconquest.engine.scenario.OpeningFarmSeeder().seed(initial);
        if (activeScenario != GameStartScenario.PRE_SPACE_FLIGHT) {
            CorporateInvestmentProcessor investments = new CorporateInvestmentProcessor();
            for (Corporation corporation : allCorporations) {
                if ("TRANSPORT".equals(corporation.marketOrientation())
                        || "EXTRACTION".equals(corporation.marketOrientation())) {
                    initial = investments.invest(initial, corporation.id(), corporation.headquartersEntityId(),
                            "FLEET", CorporateInvestmentProcessor.SHIP_PROCUREMENT_COST);
                }
            }
        }
        initial = openingMarket.settleOpeningPrices(openingMarket.alignStocks(initial, races));
        return com.spaceconquest.engine.economy.OpeningPublicFacilityCapitalSeeder.seed(initial);
    }

    private GameState recordOpeningIndustryCapital(GameState state, List<IndustrialFacility> facilities,
                                                    List<IndustryAccount> accounts) {
        Map<String, IndustryAccount> accountsByFacility = new HashMap<>();
        accounts.forEach(account -> accountsByFacility.put(account.facilityId(), account));
        var ledger = state.financialDebtLedger();
        for (IndustrialFacility facility : facilities) {
            if (IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())) continue;
            double capital = accountsByFacility.getOrDefault(facility.id(),
                    IndustryAccount.empty(facility.id())).operatingCashCredits();
            String ownerType = IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType()) ? "EMPIRE" : "CORPORATION";
            ledger = ledger.recordCashTransfer(ownerType, facility.ownerEntityId(), "CASH",
                    "INDUSTRY_ACCOUNT", facility.id(), "OPERATING_CASH", capital, state.turn(),
                    "OPENING_INDUSTRY_CAPITAL", facility.id());
        }
        return state.toBuilder().financialDebtLedger(ledger).build();
    }

    private List<IndustryAccount> fundOpeningIndustry(List<Empire> empires, List<Corporation> corporations,
                                                       List<IndustrialFacility> facilities) {
        List<IndustryAccount> accounts = new ArrayList<>();
        for (IndustrialFacility facility : facilities) {
            if (IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())) continue;
            var empireIndex = indexOfEmpire(empires, facility.ownerEntityId());
            var corporationIndex = indexOfCorporation(corporations, facility.ownerEntityId());
            if (empireIndex < 0 && corporationIndex < 0) continue;
            double available = empireIndex >= 0 ? empires.get(empireIndex).treasuryCredits()
                    : corporations.get(corporationIndex).liquidCapitalReserves();
            double desiredPayroll = com.spaceconquest.engine.industry.FacilityPayroll.dailyCostCredits(facility,
                    facility.allocatedWorkers());
            double cap = 50_000.0 * (com.spaceconquest.engine.industry.PowerPlantCatalog.find(facility.applicationId()) == null
                    ? 1 : com.spaceconquest.engine.industry.GenerationCapacity.units(facility));
            double capital = Math.clamp(Math.min(desiredPayroll, cap), 0.0, Math.max(0.0, available));
            var reservePolicy = com.spaceconquest.engine.industry.OperatingReservePolicy.forApplication(facility.applicationId());
            IndustryAccount account = IndustryAccount.empty(facility.id()).withOperatingCash(capital)
                    .withPublicSubsidy(reservePolicy != null && reservePolicy.infrastructureFundingShare() > 0);
            int paidWorkers = com.spaceconquest.engine.industry.FacilityPayroll.affordableWorkers(facility, capital);
            if (com.spaceconquest.engine.logistics.InfrastructureService.find(facility.applicationId()) != null)
                paidWorkers = facility.allocatedWorkers();
            accounts.add(account.withDailyPayroll(paidWorkers,
                    com.spaceconquest.engine.industry.FacilityPayroll.dailyCostCredits(facility, paidWorkers)));
            if (empireIndex >= 0) {
                Empire owner = empires.get(empireIndex);
                empires.set(empireIndex, new Empire(owner.id(), owner.name(), owner.raceId(),
                        owner.societyStructure(), owner.treasuryCredits() - capital,
                        owner.corporateTaxRate(), owner.controlledSystemIds(), owner.ministries(),
                        owner.systemGovernorAssignments(), owner.unlockedTechIds(), owner.activeShipDesignIds(), owner.corporateInterestExpenseDeductibility()));
            } else {
                Corporation owner = corporations.get(corporationIndex);
                corporations.set(corporationIndex, new Corporation(owner.id(), owner.name(), owner.empireId(),
                        owner.headquartersEntityId(), owner.marketOrientation(), owner.liquidCapitalReserves() - capital,
                        owner.ownedFacilityIds(), owner.ownedShipIds(), owner.claimedVeinIds(), owner.controlledSystemIds()));
            }
        }
        return accounts;
    }

    private int indexOfEmpire(List<Empire> empires, String id) {
        for (int i = 0; i < empires.size(); i++) if (empires.get(i).id().equals(id)) return i;
        return -1;
    }

    private int indexOfCorporation(List<Corporation> corporations, String id) {
        for (int i = 0; i < corporations.size(); i++) if (corporations.get(i).id().equals(id)) return i;
        return -1;
    }

    private Empire createEmpireForGenerator(String id, String name, Race race, SolarSystem home,
                                            List<SolarSystem> allSystems, GameStartScenario scenario,
                                            Set<String> unavailableSystems) {
        List<String> controlledIds = new ArrayList<>();
        controlledIds.add(home.id());

        if (scenario == GameStartScenario.BASIC_WARP) {
            List<SolarSystem> closest = allSystems.stream()
                    .filter(system -> !system.id().equals(home.id()))
                    .filter(system -> !unavailableSystems.contains(system.id()))
                    .sorted(Comparator.comparingDouble(system -> distance(home, system)))
                    .limit(2).toList();
            for (SolarSystem neighbor : closest) {
                controlledIds.add(neighbor.id());
            }
        }

        long homePopulation = home.planets().stream().flatMap(planet -> planet.populations().stream())
                .mapToLong(Population::totalCount).sum();
        double treasury = Math.max(0.0, homePopulation
                * com.spaceconquest.engine.scenario.StartingEconomySetup.load().empireTreasuryCreditsPerPerson()) * switch (scenario) {
            case PRE_SPACE_FLIGHT -> 1.0;
            case ADVANCED_ROCKETRY -> 1.5;
            case BASIC_WARP -> 2.5;
        };

        return new Empire(
                id, name, race.id(), race.societyStructure(), treasury, 0.15, controlledIds,
                List.of(
                        new MinistryAssignment("ministry_industry_refining", "industrial_worker", 1.25),
                        new MinistryAssignment("ministry_agricultural_biosphere", "farmer", 1.25),
                        new MinistryAssignment("ministry_technology_application", "scientist", 1.25),
                        new MinistryAssignment("ministry_defense_logistics", "soldier", 1.25),
                        new MinistryAssignment("ministry_finance_commerce", "bureaucrat", 1.10)
                ),
                Map.of(home.id(), "gov_" + home.id() + "_" + id),
                scenario.startingTechnologies(),
                scenario.startingShipDesigns()
        );
    }

    private void populateClaimedExpansionSystems(List<SolarSystem> systems, Empire empire,
                                                 Race race, GameStartScenario scenario) {
        if (scenario != GameStartScenario.BASIC_WARP) return;
        for (int index = 0; index < systems.size(); index++) {
            SolarSystem system = systems.get(index);
            if (empire.controlledSystemIds().contains(system.id())
                    && !empire.controlledSystemIds().getFirst().equals(system.id())) {
                systems.set(index, configureNeighborSystem(system, race));
            }
        }
    }

    private void setupEmpireAssets(Empire empire, SolarSystem homeSystem, List<SolarSystem> allSystems, GameStartScenario scenario, 
                                   StartingEconomySeeder economySeeder, List<Corporation> corps,
                                   List<IndustrialFacility> facilities, List<CommercialHub> hubs,
                                   List<com.spaceconquest.engine.industry.GeologicalDeposit> deposits, 
                                   List<com.spaceconquest.engine.industry.PowerGridState> grids) {
        
        Planet homePlanet = homeSystem.planets().stream()
                .filter(p -> !p.populations().isEmpty())
                .max(Comparator.comparingLong(p -> p.populations().stream()
                        .mapToLong(Population::totalCount).sum()))
                .orElse(homeSystem.planets().isEmpty() ? null : homeSystem.planets().getFirst());

        if (homePlanet != null) {
            CommercialHub openingHub = economySeeder.createOpeningHub("hub_" + homePlanet.id(),
                    homePlanet.id(), homePlanet.atmosphere(), homePlanet.populations(), 15.0,
                    empire.unlockedTechIds(), isHive(empire));
            if (empire.societyStructure() != null
                    && empire.societyStructure().toLowerCase().contains("hive")) {
                openingHub = new CommercialHub(openingHub.id(), openingHub.entityId(),
                        openingHub.transactionTariffRate(),
                        openingHub.storageCapacityKg() + Math.max(1_000_000.0,
                                openingHub.currentStoredWeightKg() * 0.25),
                        openingHub.currentStoredWeightKg(), openingHub.logisticsRangeUnits(),
                        openingHub.activeOrders(), openingHub.stockTargets(), openingHub.stockHistory(),
                        openingHub.reservedTradeFuel(), openingHub.transactionProfitMarginRate());
            }
            hubs.add(openingHub);
            
            var startingGeology = com.spaceconquest.engine.scenario.StartingGeologySetup.load();
            var ironDeposit = startingGeology.ironDeposit(homePlanet, empire);
            if (ironDeposit != null) deposits.add(ironDeposit);
            deposits.addAll(startingGeology.homeDeposits(homePlanet, empire));
            addIceDeposit(homePlanet, empire, deposits);

            grids.add(new com.spaceconquest.engine.industry.PowerGridState(
                    homePlanet.id(), 5000.0, 2500.0, 2500.0, 10000.0, 5000.0, false
            ));

            StartingEconomySeeder.HomeAssets assets = economySeeder.createHomeAssets(empire, homePlanet, scenario, deposits);
            corps.addAll(assets.corporations());
            facilities.addAll(assets.facilities());
        }

        if (scenario == GameStartScenario.ADVANCED_ROCKETRY || scenario == GameStartScenario.BASIC_WARP) {
            for (Planet p : homeSystem.planets()) {
                if (homePlanet != null && !p.id().equals(homePlanet.id()) && !p.populations().isEmpty()) {
                    hubs.add(economySeeder.createOpeningHub("hub_" + p.id(), p.id(), p.atmosphere(), p.populations(),
                            10.0, empire.unlockedTechIds(), isHive(empire)));
                    addIceDeposit(p, empire, deposits);
                }
            }
        }

        if (scenario == GameStartScenario.BASIC_WARP) {
            for (SolarSystem sys : allSystems) {
                if (!sys.id().equals(homeSystem.id()) && empire.controlledSystemIds().contains(sys.id())) {
                    for (Planet p : sys.planets()) {
                        if (!p.populations().isEmpty()) {
                            hubs.add(economySeeder.createOpeningHub("hub_" + p.id(), p.id(), p.atmosphere(), p.populations(),
                                    25.0, empire.unlockedTechIds(), isHive(empire)));
                            addIceDeposit(p, empire, deposits);
                            break;
                        }
                    }
                }
            }
        }
    }

    private void addIceDeposit(Planet body, Empire empire,
                               List<com.spaceconquest.engine.industry.GeologicalDeposit> deposits) {
        var deposit = com.spaceconquest.engine.scenario.StartingGeologySetup.load().iceDeposit(body, empire);
        if (deposit != null) deposits.add(deposit);
    }

    private boolean isHive(Empire empire) {
        return empire.societyStructure() != null
                && empire.societyStructure().toLowerCase(java.util.Locale.ROOT).contains("hive");
    }

    private SolarSystem generateSolarSystem(String name, int index) {
        Random random = this.random;
        
        // Coordinates in light-years, spread them out
        double x = random.nextDouble(-10, 10);
        double y = random.nextDouble(-10, 10);
        double z = random.nextDouble(-2, 2);

        // Weighted random selection for star type based on probability
        double p = random.nextDouble();
        double cumulativeProbability = 0.0;
        StarProperty selectedProp = starProperties.get(starProperties.size() - 1); // Default to M-type
        for (StarProperty prop : starProperties) {
            cumulativeProbability += prop.probability();
            if (p <= cumulativeProbability) {
                selectedProp = prop;
                break;
            }
        }

        double sunMass = random.nextDouble(selectedProp.minMassSolar(), selectedProp.maxMassSolar()) * SOLAR_MASS;
        double massRatio = sunMass / SOLAR_MASS;
        double ageBillionsOfYears = stellarAgePolicy.sampleAgeBillionsOfYears(selectedProp, massRatio, random);
        
        // Estimate luminosity (L ~ M^3.5 for main sequence)
        // For Giants and White Dwarfs this is a rough approximation, but good enough for a game
        double luminosity = Math.pow(massRatio, 3.5);
        if (selectedProp.spectralType().contains("Giant")) luminosity *= 100;
        if (selectedProp.spectralType().contains("White Dwarf")) luminosity *= 0.01;
        if (selectedProp.spectralType().contains("Black Hole")) luminosity = 0;

        // Habitable zone range (AU): sqrt(L) * 0.95 to sqrt(L) * 1.37
        // Convert to km (1 AU = 1.496e8 km)
        double hzInner = Math.sqrt(luminosity) * 0.95 * 1.496e8;
        double hzOuter = Math.sqrt(luminosity) * 1.37 * 1.496e8;
        
        // Adjust diameter and description for special star types
        String spectralType = selectedProp.spectralType();
        double sunDiameter;
        String description = "A randomly generated solar system.";
        
        if (spectralType.contains("Giant")) {
            // Giants are much larger than main sequence for same mass
            sunDiameter = 1.3927e6 * Math.pow(massRatio, 0.8) * random.nextDouble(10, 100);
            description = "A solar system with a massive " + spectralType + ".";
        } else if (spectralType.contains("White Dwarf")) {
            // White dwarfs are very small (~Earth size)
            sunDiameter = random.nextDouble(8000, 15000); // km
            description = "A solar system centered around a dense White Dwarf.";
        } else if (spectralType.contains("Black Hole")) {
            // Black hole "diameter" for visualization
            sunDiameter = random.nextDouble(20, 100); // Very small but detectable
            description = "A gravitational anomaly: a stellar-mass Black Hole.";
        } else {
            // Main sequence stars: R ~ M^0.8
            sunDiameter = 1.3927e6 * Math.pow(massRatio, 0.8);
            description = "A solar system with a " + spectralType + " star.";
        }

        String sunColor = selectedProp.color();
        
        // Handle double stars
        boolean isBinary = random.nextDouble() < selectedProp.isBinaryProbability();
        if (isBinary) {
            name += " AB"; // Convention for binary systems
            description += " This is a binary star system.";
        }

        List<Planet> planets = new ArrayList<>();
        // Only generate planets if probability allows
        if (random.nextDouble() < selectedProp.hasPlanetsProbability()) {
            int numPlanets = random.nextInt(1, 11);
            double currentDistance = 5.0e7 * Math.pow(massRatio, 0.5); 
            for (int i = 0; i < numPlanets; i++) {
                currentDistance *= random.nextDouble(1.3, 2.0); 
                planets.add(generatePlanet(name + " " + (i + 1), currentDistance, hzInner, hzOuter,
                        ageBillionsOfYears));
            }
        }

        String systemId = "sys_" + index;
        List<AsteroidBelt> asteroidBelts = AsteroidBeltGeneration.generate(systemId, sunMass, luminosity,
                planets, naturalMaterials, random);
        return new SolarSystem(
            systemId,
            name,
            description,
            x, y, z,
            sunMass,
            sunDiameter,
            sunColor,
            planets,
            asteroidBelts,
            ageBillionsOfYears
        );
    }

    private record PlanetDimensions(double diameter, double mass) {}
    private record PlanetAtmosphereInfo(String atmosphere, String description, boolean hasLiquidWater, double waterLevel) {}

    private PlanetDimensions calculatePlanetDimensions(String type, Random random) {
        double diameter;
        double mass;
        if (type.equals("gas_giant") || type.equals("ice_giant")) {
            diameter = random.nextDouble(30000, 150000);
            mass = random.nextDouble(1.0e26, 2.0e27);
        } else if (type.equals("dwarf_planet") || type.equals("protoplanet") || type.equals("barren")) {
            diameter = random.nextDouble(2000, 6000); 
            mass = random.nextDouble(1.0e23, 1.0e24); 
        } else {
            diameter = random.nextDouble(5000, 20000); 
            mass = random.nextDouble(3.0e24, 1.5e25); 
        }
        return new PlanetDimensions(diameter, mass);
    }

    private PlanetAtmosphereInfo determineAtmosphereAndDescription(String type, boolean hasLiquidWater, double initialWaterLevel, Random random) {
        String description = "A " + type.replace("_", " ") + " planet.";
        String atmosphere = "none";
        boolean liquidWater = hasLiquidWater;
        double waterLevel = initialWaterLevel;

        switch (type) {
            case "ocean" -> {
                description += " It is covered in vast oceans.";
                atmosphere = "nitrogen_oxygen";
            }
            case "desert" -> {
                description += " It is a dry, sandy world.";
                atmosphere = "thin_nitrogen_co2";
            }
            case "lava" -> {
                description += " Its surface is molten rock.";
                atmosphere = "trace_silicate";
            }
            case "ice" -> {
                description += " It is covered in thick layers of ice.";
                atmosphere = "thin_nitrogen";
            }
            case "barren" -> {
                description += " It is a desolate, airless world of rock and metal.";
                atmosphere = "none";
            }
            case "toxic" -> {
                description += " It is shrouded in a thick, noxious atmosphere and crushing heat.";
                atmosphere = "dense_co2";
                liquidWater = false;
            }
            case "terrestrial" -> atmosphere = random.nextDouble() < 0.5 ? "nitrogen_oxygen" : "nitrogen_argon";
            case "gas_giant", "ice_giant" -> {
                atmosphere = type.equals("gas_giant") ? "hydrogen_helium" : "hydrogen_helium_methane";
                liquidWater = false;
            }
            case "dwarf_planet", "protoplanet" -> {
                atmosphere = random.nextDouble() < 0.1 ? "trace_nitrogen" : "none";
                liquidWater = false;
            }
        }
        return new PlanetAtmosphereInfo(atmosphere, description, liquidWater, waterLevel);
    }

    private Planet generatePlanet(String name, double distance, double hzInner, double hzOuter,
                                  double ageBillionsOfYears) {
        Random random = this.random;
        String type = PLANET_TYPES.get(random.nextInt(PLANET_TYPES.size()));
        
        PlanetDimensions dims = calculatePlanetDimensions(type, random);
        double diameter = dims.diameter();
        double mass = dims.mass();

        double gravity = (6.674e-11 * mass) / Math.pow(diameter * 500, 2);
        double inclination = random.nextDouble(-5, 5);

        boolean inHabitableZone = distance >= hzInner && distance <= hzOuter;
        boolean enoughMass = mass >= 1.0e24;
        boolean hasLiquidWater = inHabitableZone && enoughMass;
        double waterLevel = 0.0;

        if (hasLiquidWater) {
            if (random.nextDouble() < 0.7) {
                type = random.nextBoolean() ? "terrestrial" : "ocean";
            }
            waterLevel = type.equals("ocean") ? random.nextDouble(0.8, 1.0) : random.nextDouble(0.2, 0.8);
        } else if (distance < hzInner && (type.equals("terrestrial") || type.equals("ocean") || type.equals("ice"))) {
            type = "lava";
        } else if (distance > hzOuter && (type.equals("terrestrial") || type.equals("ocean") || type.equals("lava"))) {
            type = "ice";
            if (type.equals("ice")) waterLevel = random.nextDouble(0.0, 0.2);
        }

        int numMoons = (type.equals("gas_giant") || type.equals("ice_giant")) ? random.nextInt(2, 12) : random.nextInt(0, 4);
        List<Moon> moons = new ArrayList<>();
        for (int i = 0; i < numMoons; i++) {
            moons.add(generateMoon(name + " " + (char)('a' + i), diameter * random.nextDouble(2, 10),
                    hzInner, hzOuter, type, mass, diameter, ageBillionsOfYears));
        }

        List<Population> populations = new ArrayList<>();
        if (List.of("terrestrial", "desert", "ocean").contains(type) && random.nextDouble() < 0.2 && hasLiquidWater) {
            populations.add(generatePopulation());
        }

        PlanetAtmosphereInfo atmoInfo = determineAtmosphereAndDescription(type, hasLiquidWater, waterLevel, random);
        List<String> resources = geologyPolicy.generateResources(type, random);
        var geothermal = geologyPolicy.geothermalProfile(type, mass, ageBillionsOfYears, random);

        return new Planet(
            name.toLowerCase().replace(" ", "_"),
            name,
            atmoInfo.description(),
            mass,
            gravity,
            distance,
            inclination,
            diameter,
            type,
            atmoInfo.atmosphere(),
            atmoInfo.hasLiquidWater(),
            atmoInfo.waterLevel(),
            resources,
            moons,
            populations,
            geothermal.geothermalPotentialIndex(),
            geothermal.activeVolcanism()
        );
    }

    private Moon generateMoon(String name, double distance, double hzInner, double hzOuter,
                              String parentType, double parentMass, double parentDiameter,
                              double ageBillionsOfYears) {
        Random random = this.random;
        double diameter = random.nextDouble(500, 4000);
        double mass = random.nextDouble(1.0e22, 1.0e23);
        double gravity = (6.674e-11 * mass) / Math.pow(diameter * 500, 2);
        List<String> resources = geologyPolicy.generateResources("moon", random);
        
        boolean hasLiquidWater = false; // Moons rarely have liquid water on surface unless massive or special
        double waterLevel = 0.0;
        // For gameplay, let's say very large moons in HZ can have it occasionally
        if (diameter > 3000 && distance >= hzInner && distance <= hzOuter && random.nextDouble() < 0.1) {
            hasLiquidWater = true;
            waterLevel = random.nextDouble(0.1, 0.5);
        }

        String atmosphere = "none";
        if (diameter > 3000 && random.nextDouble() < 0.1) {
            atmosphere = "trace_nitrogen";
        }
        var geothermal = geologyPolicy.moonGeothermalProfile(parentType, parentMass, parentDiameter,
                distance, ageBillionsOfYears, random);

        return new Moon(
            name.toLowerCase().replace(" ", "_"),
            name,
            "A moon.",
            mass,
            gravity,
            distance,
            diameter,
            atmosphere,
            hasLiquidWater,
            waterLevel,
            resources,
            List.of(),
            geothermal.geothermalPotentialIndex(),
            geothermal.activeVolcanism()
        );
    }

    private Population generatePopulation() {
        Random random = this.random;
        Race race = races.get(random.nextInt(races.size()));
        Map<Integer, Long> ageGroups = new HashMap<>();
        long totalPop = random.nextLong(100_000, 5_000_000_000L);
        // Distribute population across some age groups
        ageGroups.put(0, totalPop / 4);
        ageGroups.put(20, totalPop / 2);
        ageGroups.put(40, totalPop / 4);
        
        return new Population(race.id(), ageGroups);
    }

    private List<SolarSystem> setupScenario(List<SolarSystem> systems, GameStartScenario scenario) {
        if (systems.isEmpty()) {
            return systems;
        }

        Race primaryRace = races.stream().filter(r -> r.id().equals("human")).findFirst().orElse(races.getFirst());
        SolarSystem rawHome = systems.getFirst();
        SolarSystem configuredHome = prepareHomeSystem(rawHome, primaryRace, scenario);

        List<SolarSystem> result = new ArrayList<>();
        result.add(configuredHome);

        if (scenario == GameStartScenario.BASIC_WARP && systems.size() > 1) {
            List<SolarSystem> closest = findClosestNeighbors(rawHome, systems, 2);
            Set<String> closestIds = new HashSet<>();
            for (SolarSystem cs : closest) {
                closestIds.add(cs.id());
            }

            for (int i = 1; i < systems.size(); i++) {
                SolarSystem current = systems.get(i);
                if (closestIds.contains(current.id())) {
                    result.add(configureNeighborSystem(current, primaryRace));
                } else {
                    result.add(current);
                }
            }
        } else {
            for (int i = 1; i < systems.size(); i++) {
                result.add(systems.get(i));
            }
        }

        return result;
    }

    private SolarSystem prepareHomeSystem(SolarSystem home, Race primaryRace, GameStartScenario scenario) {
        List<Planet> planets = new ArrayList<>(home.planets());
        int homePlanetIndex = ensureHomePlanetIndex(planets, home, primaryRace, scenario);

        List<Planet> configuredPlanets = new ArrayList<>();
        for (int i = 0; i < planets.size(); i++) {
            Planet p = planets.get(i);
            boolean isHome = (i == homePlanetIndex);
            configuredPlanets.add(configurePlanetForScenario(p, isHome, primaryRace, scenario, configuredPlanets.size()));
        }

        List<AsteroidBelt> configuredBelts = configureAsteroidBeltsForScenario(home.asteroidBelts(), primaryRace, scenario);
        if (scenario == GameStartScenario.PRE_SPACE_FLIGHT && configuredBelts.isEmpty()) {
            AsteroidBelt outerBelt = AsteroidBeltGeneration.guaranteedOuterBelt(home.id(), home.sunMass(),
                    SolarRadiation.luminosity(home), configuredPlanets, naturalMaterials, random);
            if (outerBelt != null) configuredBelts = configureAsteroidBeltsForScenario(List.of(outerBelt), primaryRace, scenario);
        }

        return new SolarSystem(
                home.id(), home.name(), home.description(), home.x(), home.y(), home.z(),
                home.sunMass(), home.sunDiameter(), home.sunColor(), configuredPlanets, configuredBelts,
                home.ageBillionsOfYears()
        );
    }

    private int ensureHomePlanetIndex(List<Planet> planets, SolarSystem home, Race primaryRace,
                                     GameStartScenario scenario) {
        if (planets.isEmpty()) {
            planets.add(generateHomePlanet(home.name() + " Prime", primaryRace,
                    habitableOrbitDistance(home, 1.496e8), scenario, home.ageBillionsOfYears()));
            return 0;
        }

        for (int i = 0; i < planets.size(); i++) {
            Planet p = planets.get(i);
            if (p.hasLiquidWater() && (p.type().equals("terrestrial") || p.type().equals("ocean"))) {
                return i;
            }
        }

        Planet first = planets.getFirst();
        double homeDistance = first.distance();
        if (!inHabitableZone(home, homeDistance)) homeDistance = habitableOrbitDistance(home, homeDistance);
        planets.set(0, new Planet(
                first.id(), first.name(), "The cradle world of civilization.",
                5.97e24, 9.81, homeDistance, first.inclination(), 12742.0,
                "terrestrial", RespirationPolicy.load().forRace(primaryRace).nativeAtmosphere(), true, 0.71,
                geologyPolicy.generateResources("terrestrial", random), first.moons(),
                List.of(generateScenarioHomePopulation(primaryRace, 7_800_000_000L, scenario)), 1.0,
                true
        ));
        return 0;
    }

    private static boolean inHabitableZone(SolarSystem system, double distanceKm) {
        double luminosity = SolarRadiation.luminosity(system);
        if (luminosity <= 0 || !Double.isFinite(distanceKm)) return false;
        double root = Math.sqrt(luminosity);
        return distanceKm >= root * .95 * SolarRadiation.AU_KM
                && distanceKm <= root * 1.37 * SolarRadiation.AU_KM;
    }

    private static double habitableOrbitDistance(SolarSystem system, double fallbackKm) {
        double luminosity = SolarRadiation.luminosity(system);
        if (luminosity <= 0 || !Double.isFinite(luminosity)) return fallbackKm;
        return Math.sqrt(luminosity) * SolarRadiation.AU_KM;
    }

    private Planet configurePlanetForScenario(Planet p, boolean isHomePlanet, Race primaryRace, GameStartScenario scenario, int configuredPlanetCount) {
        if (isHomePlanet) {
            String atmosphere = RespirationPolicy.load().forRace(primaryRace).nativeAtmosphere();
            return new Planet(
                    p.id(), p.name(), p.description(), p.mass(), p.gravity(), p.distance(),
                    p.inclination(), p.diameter(), p.type(), atmosphere, p.hasLiquidWater(),
                    p.waterLevel(), p.resources(), p.moons(),
                    List.of(generateScenarioHomePopulation(primaryRace, 7_800_000_000L, scenario)),
                    p.geothermalPotentialIndex(), p.activeVolcanism()
            );
        }

        return switch (scenario) {
            case PRE_SPACE_FLIGHT -> {
                List<Moon> unpopulatedMoons = p.moons().stream()
                        .map(m -> new Moon(m.id(), m.name(), m.description(), m.mass(), m.gravity(), m.distance(), m.diameter(), m.atmosphere(), m.hasLiquidWater(), m.waterLevel(), m.resources(), List.of(), m.geothermalPotentialIndex(), m.activeVolcanism()))
                        .toList();
                yield new Planet(
                        p.id(), p.name(), p.description(), p.mass(), p.gravity(), p.distance(),
                        p.inclination(), p.diameter(), p.type(), p.atmosphere(), p.hasLiquidWater(),
                        p.waterLevel(), p.resources(), unpopulatedMoons, List.of(), p.geothermalPotentialIndex(), p.activeVolcanism()
                );
            }
            case ADVANCED_ROCKETRY -> {
                boolean isFriendly = List.of("terrestrial", "desert", "ocean", "ice", "barren").contains(p.type()) && !p.atmosphere().equals("dense_co2");
                List<Population> planetPops = (isFriendly && configuredPlanetCount <= 2)
                        ? List.of(generateColonyPopulation(primaryRace, 1_500_000L))
                        : List.of();

                List<Moon> moons = p.moons().stream()
                        .map(m -> (!m.resources().isEmpty() && m.diameter() > 1000)
                                ? new Moon(m.id(), m.name(), m.description(), m.mass(), m.gravity(), m.distance(), m.diameter(), m.atmosphere(), m.hasLiquidWater(), m.waterLevel(), m.resources(), List.of(generateColonyPopulation(primaryRace, 50_000L)), m.geothermalPotentialIndex(), m.activeVolcanism())
                                : new Moon(m.id(), m.name(), m.description(), m.mass(), m.gravity(), m.distance(), m.diameter(), m.atmosphere(), m.hasLiquidWater(), m.waterLevel(), m.resources(), List.of(), m.geothermalPotentialIndex(), m.activeVolcanism()))
                        .toList();

                yield new Planet(
                        p.id(), p.name(), p.description(), p.mass(), p.gravity(), p.distance(),
                        p.inclination(), p.diameter(), p.type(), p.atmosphere(), p.hasLiquidWater(),
                        p.waterLevel(), p.resources(), moons, planetPops, p.geothermalPotentialIndex(), p.activeVolcanism()
                );
            }
            case BASIC_WARP -> {
                boolean habitable = !p.type().equals("lava") && !p.type().equals("gas_giant") && !p.type().equals("ice_giant");
                List<Population> planetPops = habitable
                        ? List.of(generateColonyPopulation(primaryRace, 15_000_000L))
                        : List.of();

                List<Moon> moons = p.moons().stream()
                        .map(m -> new Moon(m.id(), m.name(), m.description(), m.mass(), m.gravity(), m.distance(), m.diameter(), m.atmosphere(), m.hasLiquidWater(), m.waterLevel(), m.resources(), List.of(generateColonyPopulation(primaryRace, 200_000L)), m.geothermalPotentialIndex(), m.activeVolcanism()))
                        .toList();

                yield new Planet(
                        p.id(), p.name(), p.description(), p.mass(), p.gravity(), p.distance(),
                        p.inclination(), p.diameter(), p.type(), p.atmosphere(), p.hasLiquidWater(),
                        p.waterLevel(), p.resources(), moons, planetPops, p.geothermalPotentialIndex(), p.activeVolcanism()
                );
            }
        };
    }

    private List<AsteroidBelt> configureAsteroidBeltsForScenario(List<AsteroidBelt> belts, Race primaryRace, GameStartScenario scenario) {
        return belts.stream()
                .map(ab -> {
                    if (scenario == GameStartScenario.PRE_SPACE_FLIGHT) {
                        return new AsteroidBelt(ab.id(), ab.name(), ab.description(), ab.resources(), List.of(), ab.distanceKm());
                    } else if (scenario == GameStartScenario.ADVANCED_ROCKETRY) {
                        return new AsteroidBelt(ab.id(), ab.name(), ab.description(), ab.resources(), List.of(generateColonyPopulation(primaryRace, 25_000L)), ab.distanceKm());
                    } else {
                        return new AsteroidBelt(ab.id(), ab.name(), ab.description(), ab.resources(), List.of(generateColonyPopulation(primaryRace, 100_000L)), ab.distanceKm());
                    }
                })
                .toList();
    }

    private SolarSystem configureNeighborSystem(SolarSystem system, Race primaryRace) {
        List<Planet> planets = new ArrayList<>();
        boolean outpostPlaced = false;

        if (system.planets().isEmpty()) {
            planets.add(new Planet(
                    system.id() + "_outpost",
                    system.name() + " Outpost",
                    "A frontier outpost planet in a neighboring star system.",
                    5.0e24,
                    8.5,
                    1.5e8,
                    0.0,
                    10000.0,
                    "terrestrial",
                    "nitrogen_oxygen",
                    true,
                    0.5,
                    List.of("iron_ore", "silicon"),
                    List.of(),
                    List.of(generateColonyPopulation(primaryRace, 500_000L)), 1.0
            ));
        } else {
            for (Planet p : system.planets()) {
                if (!outpostPlaced && !p.type().equals("lava") && !p.type().equals("gas_giant") && !p.type().equals("ice_giant")) {
                    planets.add(new Planet(
                            p.id(), p.name(), p.description(), p.mass(), p.gravity(), p.distance(),
                            p.inclination(), p.diameter(), p.type(), p.atmosphere(), p.hasLiquidWater(),
                            p.waterLevel(), p.resources(), p.moons(),
                            List.of(generateColonyPopulation(primaryRace, 500_000L)), p.geothermalPotentialIndex(), p.activeVolcanism()
                    ));
                    outpostPlaced = true;
                } else {
                    planets.add(p);
                }
            }
            if (!outpostPlaced) {
                Planet first = system.planets().getFirst();
                planets.set(0, new Planet(
                        first.id(), first.name(), first.description(), first.mass(), first.gravity(), first.distance(),
                        first.inclination(), first.diameter(), first.type(), first.atmosphere(), first.hasLiquidWater(),
                        first.waterLevel(), first.resources(), first.moons(),
                        List.of(generateColonyPopulation(primaryRace, 500_000L)), first.geothermalPotentialIndex(), first.activeVolcanism()
                ));
            }
        }

        return new SolarSystem(
                system.id(), system.name(), system.description(), system.x(), system.y(), system.z(),
                system.sunMass(), system.sunDiameter(), system.sunColor(), planets, system.asteroidBelts(),
                system.ageBillionsOfYears()
        );
    }

    private Planet generateHomePlanet(String name, Race race, double orbitalDistanceKm,
                                      GameStartScenario scenario, double ageBillionsOfYears) {
        List<String> moonResources = geologyPolicy.generateResources("moon", random);
        var moonGeothermal = geologyPolicy.moonGeothermalProfile("terrestrial", 5.97e24, 12_742.0,
                384_400.0, ageBillionsOfYears, random);
        Population homePopulation = generateScenarioHomePopulation(race, 7_800_000_000L, scenario);
        var geothermal = geologyPolicy.geothermalProfile("terrestrial", 5.97e24, ageBillionsOfYears, random);
        return new Planet(
                name.toLowerCase().replace(" ", "_"),
                name,
                "The cradle world of civilization.",
                5.97e24,
                9.81,
                orbitalDistanceKm,
                0.0,
                12742.0,
                "terrestrial",
                RespirationPolicy.load().forRace(race).nativeAtmosphere(),
                true,
                0.71,
                geologyPolicy.generateResources("terrestrial", random),
                List.of(new Moon("moon_" + name.toLowerCase().replace(" ", "_"), "Luna", "A natural satellite.", 7.34e22, 1.62, 384400.0, 3474.0, "none", false, 0.0, moonResources, List.of(),
                        moonGeothermal.geothermalPotentialIndex(), moonGeothermal.activeVolcanism())),
                List.of(homePopulation),
                geothermal.geothermalPotentialIndex(), geothermal.activeVolcanism()
        );
    }

    private Population generateScenarioHomePopulation(Race race, long count, GameStartScenario scenario) {
        if (scenario == GameStartScenario.PRE_SPACE_FLIGHT && "human".equals(race.id()))
            return startingPopulationProfile.createPopulation(race.id(), count);
        return generateColonyPopulation(race, count);
    }

    private Population generateColonyPopulation(Race race, long count) {
        Map<Integer, Long> ageGroups = new HashMap<>();
        ageGroups.put(0, (long) (count * 0.25));
        ageGroups.put(20, (long) (count * 0.50));
        ageGroups.put(40, (long) (count * 0.25));
        return new Population(race.id(), ageGroups);
    }

    private List<SolarSystem> findClosestNeighbors(SolarSystem origin, List<SolarSystem> systems, int count) {
        return systems.stream()
                .filter(s -> !s.id().equals(origin.id()))
                .sorted(Comparator.comparingDouble(s -> distance(origin, s)))
                .limit(count)
                .toList();
    }

    private double distance(SolarSystem a, SolarSystem b) {
        double dx = a.x() - b.x();
        double dy = a.y() - b.y();
        double dz = a.z() - b.z();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /**
     * Generates deep-space anomalies scattered across non-home solar systems.
     */
    public List<com.spaceconquest.engine.galaxy.Anomaly> generateAnomalies(List<SolarSystem> systems, int anomalyCount) {
        if (systems == null || systems.isEmpty() || anomalyCount <= 0) {
            return List.of();
        }

        List<com.spaceconquest.engine.galaxy.Anomaly> anomalies = new ArrayList<>();
        String[] types = {
                com.spaceconquest.engine.galaxy.Anomaly.TYPE_DERELICT_STARSHIP,
                com.spaceconquest.engine.galaxy.Anomaly.TYPE_ANCIENT_RUINS,
                com.spaceconquest.engine.galaxy.Anomaly.TYPE_UNSTABLE_WORMHOLE,
                com.spaceconquest.engine.galaxy.Anomaly.TYPE_STELLAR_PHENOMENON
        };

        for (int i = 0; i < anomalyCount; i++) {
            SolarSystem sys = systems.get(random.nextInt(systems.size()));
            String type = types[i % types.length];
            String id = "anomaly_" + (i + 1) + "_" + sys.id();
            String title = switch (type) {
                case com.spaceconquest.engine.galaxy.Anomaly.TYPE_DERELICT_STARSHIP -> "Derelict Alien Cruiser";
                case com.spaceconquest.engine.galaxy.Anomaly.TYPE_ANCIENT_RUINS -> "Precursor Megalith Ruins";
                case com.spaceconquest.engine.galaxy.Anomaly.TYPE_UNSTABLE_WORMHOLE -> "Subspace Rift Anomaly";
                default -> "High-Energy Coronal Loop";
            };
            String desc = "Subspace sensors detect unusual energy emissions originating within the " + sys.name() + " system.";
            double difficulty = 20.0 + (i * 10.0);
            String rewardType = switch (i % 3) {
                case 0 -> com.spaceconquest.engine.galaxy.Anomaly.REWARD_RESEARCH_POINTS;
                case 1 -> com.spaceconquest.engine.galaxy.Anomaly.REWARD_CREDITS;
                default -> com.spaceconquest.engine.galaxy.Anomaly.REWARD_TECH_UNLOCK;
            };
            double rewardAmt = rewardType.equals(com.spaceconquest.engine.galaxy.Anomaly.REWARD_CREDITS) ? 25000.0 : 500.0;
            String techId = rewardType.equals(com.spaceconquest.engine.galaxy.Anomaly.REWARD_TECH_UNLOCK) ? "quantum_communication" : "";

            anomalies.add(new com.spaceconquest.engine.galaxy.Anomaly(
                    id, sys.id(), type, title, desc, difficulty, false, rewardType, rewardAmt, techId
            ));
        }

        return anomalies;
    }

    /**
     * Generates the hyperlane warp network connecting all systems in the galaxy.
     */
    public List<com.spaceconquest.engine.galaxy.WarpLane> generateWarpNetwork(List<SolarSystem> systems) {
        return new com.spaceconquest.engine.galaxy.WarpNetwork().generateNetwork(systems, 80.0);
    }
}
