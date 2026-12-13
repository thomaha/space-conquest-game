# Opening steel industry

Future starting setups must account for the chosen era and area, seeded variation, local geology and race type. This Terran district is one current scenario profile rather than a universal starting template. See [Starting conditions and variation](../world/StartingConditions.md).

The same data-defined profile now also provisions the aluminum and silicon districts. Bayer refining, electrolysis, anodes, chloralkali/fluoride suppliers, MG-Si, polysilicon purification, quartz, chips, electrodes and power use ordinary declared supplier pools. Cryolite and biomass have finite 30-day startup reserves; cryolite synthesis supplies the aluminum/bath dependency after startup. See [Aluminum industry](AluminumIndustry.md) and [Silicon industry](SiliconIndustry.md). This remains initial scenario endowment rather than recurring free supply or a proof of long-term economic balance.

## Scenario scope

The data-defined district now also includes primary copper electro-refining and process-water recovery roots with their upstream suppliers. See [Copper industry](CopperIndustry.md). Legacy copper mine/refinery entries are replaced as well. The detailed steel requirements below still apply; this addition does not assert that one size-one copper chain meets the whole homeworld's consumer demand.

Opening industrial output targets are scaled to the actual homeworld population. The annual per-resident rates below divide the supplied 2025 global figures by 8.3 billion; the world is a calibration example, not a fixed map or population. This is aggregate output demand rather than a separate simulation of every end-use sector.

| Modeled output | Annual kg per resident | Source basis and main uses |
| --- | ---: | --- |
| Steel | 207 | 1,718 Mt finished steel; construction, equipment, vehicles and metal products |
| Cement | 458 | 3,800 Mt cement; construction |
| PE and PP polymers | 25.82 | About 214 Mt combined modeled virgin and post-consumer recycled output; excludes other polymer families and synthetic fibers |
| Refined aluminum | 13.7 | About 113.7 Mt total metal use: 74 Mt primary and 39.8 Mt recycled; transport, construction, electricity, packaging and machinery |
| Refined copper | 3.3 | 27.3 Mt refined copper; grids, buildings, machinery, transport and electronics |
| Refined manganese | 2.41 | 20 Mt contained manganese; mostly steel and alloys |
| Refined chromium | 1.87 | 15.5 Mt contained chromium; mostly stainless and alloy steels |
| Refined zinc | 1.66 | 13.8 Mt refined zinc; galvanizing, alloys and die casting |
| Refined lead | 1.63 | 13.5 Mt refined lead; mostly lead-acid batteries |
| Industrial titanium dioxide | 1.18 | 9.8 Mt TiO₂ equivalent; pigment, coatings, plastics and paper. This is a pigment product, not titanium metal. |
| Nickel | 0.427 | 3.54 Mt primary nickel; stainless steel, batteries and alloys |
| Refined magnesium | 0.133 | 1.1 Mt primary magnesium; aluminum alloys, die casting and steel treatment |
| Refined cobalt | 0.0373 | 310 kt cobalt; batteries, superalloys and tools |
| Lithium carbonate | 0.186 | 1.54 Mt lithium carbonate equivalent from the supplied 290 kt lithium-content figure |
| Refined tin | 0.0446 | 370 kt refined tin; solder, tinplate, chemicals and alloys |
| Refined molybdenum | 0.0313 | 260 kt molybdenum; structural, stainless and tool steels |
| Refined vanadium | 0.0133 | 110 kt vanadium; mostly steel and alloys |
| Refined tungsten | 0.0102 | 85 kt contained tungsten; mostly cutting tools and hardmetals |

Steel's benchmark is 1,718.2 Mt finished-product use in 2025; worldsteel reports 209 kg per person. This setup uses 207 kg per resident because it divides by the rounded 8.3 billion global population used for the other opening rates. The recent sector split is a cross-check for allocating the existing target, not extra demand to add on top. The shared denominator, sector categories and accounting boundary are documented in [Material demand accounting](../economy/MaterialDemandAccounting.md#steel-pilot). [worldsteel, World Steel in Figures 2026](https://worldsteel.org/data/world-steel-in-figures/world-steel-in-figures-2026/)

These are current setup targets, not a claim that all output can be sustained from primary mining. Aluminum, copper and lead have explicit primary/secondary production shares; steel has a scrap charge mix. The other target materials still need any relevant secondary flows allocated. Scrap remains a finite physical input and is not created as a geological resource. Niobium and antimony are not yet represented by material and production definitions. The supplied zirconium and rare-earth figures use oxide-equivalent units that do not match the current refined-metal products, so they are not converted into targets until those product bases are explicit.

The polymer line targets only the currently modeled PE and PP families. It funds virgin polymerization and separate mechanical-recycling routes from finite PE and PP scrap reserves; it does not imply that PVC, PET, polyurethane, polystyrene, synthetic fibers or the rest of the 430–460 Mt plastics benchmark are represented. The boundary and provisional allocation are recorded in [Material demand accounting](../economy/MaterialDemandAccounting.md#plastic-polymers-pilot).

The global recycled-output benchmarks and modeled scrap routes are recorded in [Metal recycling](MetalRecycling.md). Opening aluminum output now uses 35% secondary production, refined copper 16.6% and refined lead 67.5%. Their secondary routes are backed by finite 30-day legacy-scrap reserves. Steel remains a charge mix rather than an output split.

The Contemporary industry scenario now provisions a complete BF-BOF district on the Terran Confederation's populated homeworld. The selection resides in `engine/src/main/resources/opening_industry.json`, not another Java table of named factory behavior. Other starting eras and empires retain their existing setup. Most opening industries still come from the legacy seeder; this is a focused data-driven district rather than a migration of every starting asset.

Opening crude steel now uses a data-defined supplier mix: 64.74895% BF-BOF via `alloy_steel` and 35.25105% DRI-EAF via `electric_arc_steelmaking`. The EAF fraction is calibrated to the supplied global graphite-electrode use of 1.31 Mt/year: at the current recipe's 2 kg of electrodes per tonne of crude steel, it requires 655 Mt/year of EAF steel. The 207 kg finished-steel target per resident and 92.4654% finishing yield require about 1,858 Mt/year of crude steel; that throughput yields about 140 Mt/year of mill-return scrap. This is a setup calibration, not a claim that the real-world EAF share is exactly this value. `outputSupplierShares` is a generic opening-planner rule; each route still consumes its declared local inputs, and downstream production and market prices continue to govern normal operation.

The contemporary baseline also starts with level-one computers, robotics, artificial intelligence, battery technology, civilian sensor arrays, spacecraft control systems and rocket structural materials and the electronics, machinery, electronic-computer and machine-tool manufacturing applications researched. Their operating production roots are listed in the same opening-industry definition with local suppliers for each production input. Both lead-acid batteries and level-one lithium-ion ship battery packs have operating production routes. The lithium-ion route uses the declared spodumene, cobalt, electrolyte and separator processes with finite local mineral deposits and startup reserves for industrial gases. The ship-structure line now produces formed structural stock through aluminum-copper alloying with manganese, titanium and zirconium inputs. Civilian sensors, crewed command capsules, uncrewed control modules, chemical rocket engines and kerolox tank modules have operating production routes. The rocket chain includes local support for RP-1 refining, Inconel and austenitic stainless steel production and the magnesium process lime consumed by molybdenite flotation. The spacecraft components use local structural stock and electronics or computers where their recipes require them. Starting technology lists live in `starting_economy.json`; installed opening assets grant their own applications only through the regular prerequisite checks. This follows the baseline rule that current real-world capabilities begin at level one and that most established capabilities should have actual production, while future capabilities remain locked.

Weapon-grade lasers are not part of the contemporary researched baseline; they remain a near-term research option. The laser branch depends on electricity and industrial production, not `energy_fields`, which covers shields and scanners. Laser development requires same-level electronics for research and the product; the level-one module does not require a matching computer grade.


The scenario selects one size-one steel casting and rolling plant and one pure-iron refining plant as roots. It chooses upstream suppliers and the power technology. The planner derives supplier pools, workforce and installed machinery from each application's generation-one recipes and capabilities. The old opening smelter and steelworks are replaced so they do not become a second unsupported demand. Corporate ownership lists are updated when those assets are removed. Other existing industries remain in place.

## Capacity and physical assets

`OpeningIndustryPlan` accumulates physical input demand and rounds supplier pools up to complete size-one plants. It sizes installed capacity to cover demand but propagates only the required production flow upstream, rather than budgeting every supplier at full nameplate output. Explicit root facilities remain planned at full rated output. Shared suppliers cover the combined demand of all roots. External scrap is a deliberate stop in the supplier graph, preventing finishing scrap from being treated as an unlimited self-supplying loop. Cycles, missing providers, unavailable environments, excessive unit counts and nonconvergent power plans are rejected within explicit bounds.

The added district includes ore, coal and limestone mining, coke production, blast-furnace ironmaking, oxygen steelmaking, casting and rolling and separate pure-iron refining. A data-defined air-separation facility supplies industrial oxygen from ambient air and nitrogen as a byproduct; water electrolysis supplies hydrogen rather than industrial oxygen. Cement production draws oxygen from ambient atmosphere where the body supports combustion, so it does not buy oxygen as a routine feedstock. Nitrogen extraction and ammonia synthesis support other chemical suppliers. Application-defined uranium refining and mining supply additional fission generation. All added facilities retain actual installed machinery and their full application-defined reference crews. Supplier pools keep their unit counts; each parallel line receives its share of the size-one construction materials and equipment rather than being compressed into a larger size above the supported range.

Additional electricity capacity covers the added district with the scenario's 20% reserve. It does not duplicate the legacy opening power system for existing industries. Planning iterates through the additional generator's fuel suppliers until capacity converges. This is a rated-capacity setup calculation, not measured dispatch or a profitability forecast.

## Finite reserves and funding

The scenario endows two rated days of local process inputs and generator fuel. Scrap has a separate 30-day reserve, calculated from actual process demand. Contemporary municipal procurement also seeds a finite public legacy-asset stock from first-day purchases and data-defined service lives; its gradual retirement returns recoverable scrap to the local market. Crop scrap and funded dismantling provide additional physical sources. These flows have not been shown to sustain every benchmark secondary-metal share or the BOF scrap mix indefinitely. See [Metal recycling](MetalRecycling.md) for the source limits and calibration boundary.

One credit is currently treated as approximately one euro for scale-setting. Bulk-material reference prices now use sub-euro-per-kilogram values for steel, cement and common ores; high-value refined metals retain higher per-kilogram references. These are approximate starting-market references, not fixed transaction prices or a final wage, tax and household-income calibration. Market scarcity and hub policy still determine local prices.

Mining receives explicit discovered local deposits sized for 3,650 rated operating days. These are finite scenario assets with stored remaining quantities; they are not created in response to shortages. Construction machinery is installed, not loose marketplace stock. Input buffers are explicit one-time scenario endowments, not operating production receipts.

Added public facilities receive application-derived working capital for one day of input, electricity and reference-crew wage costs. The local buyer receives a corresponding one-day finite purchase budget. Physical input buffers still cover two rated days. Both cash transfers debit the existing empire treasury and leave at least the configured 25% treasury reserve. Inadequate scenario capital is rejected with the requested amount, available allocation and largest facility reserves. Household payroll, dispatch, procurement and settlement remain the normal tick's responsibility. This does not guarantee long-term financial balance.

The scenario calculates its starting buyer and facility cash from the planned inputs, reference prices, energy and wages, then debits that amount from the existing treasury while preserving the configured reserve fraction. The former fixed credit estimate is obsolete because bulk reference prices have been recalibrated to the provisional euro-scale convention. Daily sales and paid settlement must replenish the transferred cash; this startup calculation is not evidence of sustained economic balance.

## Initialization and persistence

The district is added during initial game-state construction after legacy market alignment. Opening application knowledge is resolved through the existing prerequisite mechanism. The initializer detects its installed facility identities and does not replay deposits, stock or cash transfers. Other eras do not apply this definition. Facilities, installed machinery, stocks, deposits and accounts use existing current-format state records; no new recurring production-order controls or save migration are introduced.

## Focused verification

`OpeningSteelIndustryTest` generates the Contemporary industry scenario and checks application knowledge, full reference crews, installed assets, physical readiness, active supplier capacity, two-day input buffers, the exact finite scrap reserve, discovered deposits, funded accounts and dedicated power headroom. A three-day normal tick check exercises the secondary aluminum, copper and lead routes and confirms that public-asset retirement begins returning those scrap streams. Optional supplier mappings do not automatically grant a factory. It checks exact cash conservation across reserve transfers, the treasury floor, rejection of insufficient capital and absence of thorium fuel capabilities. It also checks that initialization cannot replay and that the definition does not apply to Advanced rocketry. These focused checks do not establish profitable operation, long-run scrap sufficiency or a balanced campaign.
