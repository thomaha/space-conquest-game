# Application-defined factories

Current unfinished work and its priority are consolidated in [Remaining factory work](FactoryRemainingWork.md), including the completed delivery evidence that should be reused.

Uranium and thorium ore mining now declare generation 1 machinery and shared sizes. Finite deposits supply paid refining and actual fission fuel use across reload. See [Radioactive ore mining development](RadioactiveMiningDevelopment.md).

Methane-ice extraction and methane liquefaction now declare generation 1 machinery with shared sizes and separate supporting-level maps. Finite deposits, purchased feedstock and paid electricity retain their limits. See [Methane fuel factory development](MethaneFuelDevelopment.md).

Boron-nitride, graphite, graphene, nanotube and RP-1 applications declare recovery profiles for retained process residue. Their saleable yields and existing work and energy costs remain unchanged. See [Retained production residue](ProcessResidue.md).

Uranium refining, thorium refining and water isotope separation now declare generation 1 machinery with shared sizes and separate supporting-level maps. Recovery, tailings and isotope byproducts retain their existing physical limits. See [Nuclear fuel factory development](NuclearFuelDevelopment.md).

The four basic fuel applications now use generation 1 machinery and shared sizes. Explicit propulsion and electricity supporting levels remain on each application generation. See [Fuel factory development](FuelFactoryDevelopment.md).

Rare-earth fluoride mining and separation plus consumer-goods and luxury-goods manufacturing now use generation 1 machinery and shared sizes. Recovery chemistry, finite deposits and funded component demand remain authoritative. See [Rare-earth and consumer factory development](ConsumerFactoryDevelopment.md).

Electronics and advanced-component recipes now declare increasing rare-earth quantities for comparable output. These production inputs and their conserved product compositions are separate from factory construction machinery. See [Rare-earth demand](RareEarthDemand.md).

Nitrate, phosphate and potash extraction now use application-defined generation 1 machinery and shared sizes 1 to 10. Paid construction, public AI expansion and finite nutrient delivery into cultivation and food processing are checked across reload. See [Fertilizer mining development](FertilizerFactoryDevelopment.md).

Four cultivation applications, food processing and biomass processing now also use application-owned generation 1 machinery and shared sizes 1 to 10. Cultivation keeps its distinct farming definition and biological cycle. See [Food and cultivation development](FoodFactoryDevelopment.md).

The current catalog has 1,063 generation-owned recipe definitions across 585 production applications: 1,056 factory processes and seven cultivation processes. Machine-tool manufacturing contributes three generations under one application. Machinery manufacturing, machinery scrap sorting and orbital construction scrap sorting are instantiable generation 1 applications. Propellant, consumer, advanced-synthesis and ammunition migrations are complete. See [Machine-tool development](MachineToolDevelopment.md), [Machinery manufacturing and scrap sorting](MachineryIndustry.md), [ProductionCoverageReview.md](reports/ProductionCoverageReview.md) and the generated [coverage report](ProductionCoverage.md). Earlier counts below describe historical migration stages.

Factories are generic input-processing-output facilities. Researchable applications own their specific capabilities. Completed migrations cover all existing extraction recipes, ordinary metal refining and alloys, rare-earth separation and four water-processing applications. Their recipes, installed equipment, work requirements, construction bills and scaling rules come from [technologies.json](../../engine/src/main/resources/technologies.json). [MetalProduction.md](MetalProduction.md) records the latest migration and calibration limits.

## Implemented iron chain

`mining_outpost` and `alloy_steel` are explicit researchable applications alongside `pyro_iron_smelting`. Steel alloying requires smelting discovery. Knowing the industrial production foundation alone does not unlock extraction or alloying. Generated opening industry receives prerequisite-checked knowledge of its prebuilt assets, including corporate assets. Older development-save compatibility is outside the current scope.

Each application's `productionRecipe` defines its input and output quantities, prerequisites, improvements, minimum tier and deposit-extraction requirement. Its `work` defines process identity, work per batch, energy, processing interval and initial equipment. Its `factory` defines:

- Construction work per tier, expansion work per added tier and construction work capacity per day
- Physical construction materials and the corporate investment charge
- Tier capacity growth and capacity retained during expansion
- Manufacturing complexity offset and capacity gained per tier
- Brownout shedding and process environment constraints
- Byproduct classification and eligible corporate business orientations

Application names supply the migrated factories' display names. Operator professions come from the equipment definition. Fixed recipes can consume and produce multiple materials; composition-aware recovery remains supported through the existing reusable `refineryProcess` definition. Common executors enforce finite stock, money, deposits and electricity rather than branching on iron or steel factory IDs.

The separate `production_work.json` file has been removed. `DataModelLoader.loadProductionWork()` now projects ordinary work definitions from applications. The older refinement API also projects the migrated smelting and alloying recipes from application data, including their names, byproducts and energy. It has no second Java definition of these processes.

## Construction and operation

### Factory construction prerequisites (Draft)

The technological application that makes a particular factory sophistication level available must specify its complete size-one physical construction bill. This includes the actual quantities of each required machine-tool type and every other required manufactured machine, component and material. A tool-producing application defines how tools are produced; it does not decide how many tools another factory requires. Factory sizes run from 1 to 10. A shared factor of 1.9 per size step scales production capacity, installed equipment, construction materials and work by `1.9^(size - 1)`. Size 2 is 1.9 times the base, size 3 is 3.61 times and size 10 is approximately 322.69 times. The factor is defined once for consistent later balancing. The L - 1 rule specifies minimum qualification, not quantity.

Factory construction and expansion should require both the electronics capability specified by the factory application and sufficient machine tools. These capabilities serve different purposes:

| Supporting capability | Factory construction and expansion | Ordinary production and products |
| --- | --- | --- |
| Machine tools | Supplies generic metalworking tools at the required capability level and quantity for the requested factory level and size | Installed tools support production; loose tools are not consumed again for every ordinary batch |
| Electronics | Enables the controls and equipment specified for the factory's requested generation | Also supports many manufactured products; each product application can require its own electronics level |

The machine-tool rule uses the target factory level: required machine-tool level = target factory level - 1. Building a level 2 factory requires level-1 tools. Building a level 8 factory or expanding a lower-level factory to level 8 requires level-7 tools. Current factory applications declare the physical quantity they need. All processes use the same generic metalworking-tool family.

Metalworking tools are reusable production equipment installed in a factory. Construction, size expansion and sophistication upgrades must supply the declared quantity at the required capability level. Transfer from available inventory installs the tools; it does not destroy them. The tools are not a universal ingredient consumed in every ordinary production batch. A completed factory still needs its installed tools, staff, inputs, maintenance, power and product-specific research. Electronics requirements for products remain separate from factory construction requirements.

Level 0 machine tools can be built without research, using basic resources and work. They provide the construction equipment needed to build a level 1 machine-tool factory. This is an explicit bootstrap exception, not a research project. Levels 1 through 10 form the intended researched tool ladder. Any additional prerequisite for a level must be declared in its application data and shown in the generation selector while research is disabled. See [machine-tool progression](../research/Technologies.md#machine-tool-progression).

Factory level measures manufacturing sophistication. Factory size, installed parallel lines and production capacity are separate properties. Increasing size does not raise sophistication. Adding capacity at an existing level uses that level's construction requirements; upgrading sophistication checks the requested new level. The current facility tier must not automatically stand for sophistication; its implementation mapping still needs review.

A factory can be built directly at any level for which its owner has the required technology and resources. No sequence of lower-level factories is required. For example, a level 10 factory can be built off world by transporting the necessary components and construction equipment, including machine tools of at least level 9, while satisfying its electronics, work and site requirements. Local production of those components or tools is not required. Available technology alone does not supply the physical equipment or materials.

Application data owns construction thresholds, required equipment types, capability levels, consumed quantities and product thresholds; player orders, public investment and corporate investment use the same authoritative eligibility rules. Their quotes expose target sophistication, requested size and missing supporting capabilities or resources, including each equipment shortfall. Installed factory machines retain captured, application-defined scrap recovery profiles and enter the local scrap market after completed replacement; see [machine-tool development](MachineToolDevelopment.md#end-of-life-equipment-recovery). Every current factory-generation construction bill declares an end-of-life route with a marketable recovery fraction and an explicit residue fraction. Recyclable metals and common construction materials use matching scrap products; recoverable intact fixtures or stable process stocks return in-kind at reduced yields. Corrosivity, gas phase or contamination alone does not make a stream unsaleable: captured acids and gases and treated process liquids can be marketable products when an application defines the recovery or conditioning route and product grade. The remaining uncollected, lost or irrecoverably contaminated fraction stays residue. The catalog validates recovered products plus residue against source mass and elemental assay. Decommission quotes show both the funded local-market sale and the residue sent to site disposal; the command removes the facility only after the complete recovered-material sale is funded. The factory-generation card queues decommissioning through the command queue. Facilities with unsold output, active crops or pending work must be cleared before closure. Existing industrial-symbiosis routes and gaps are recorded in [industrial byproduct markets](IndustrialByproductMarkets.md).

### Provisional recovery factors

Current factors are design estimates rather than measured plant data. They represent the share recovered as marketable material; the balance becomes residue and does not enter the market. The residue ledger retains the input's average elemental assay until typed disposal materials are modeled.

| Construction material class | Marketable recovery | Route |
| --- | ---: | --- |
| Structural steel | 92% | Steel scrap |
| Refined aluminum and copper | 95% | Aluminum or copper scrap |
| Galvanized, stainless and manganese alloy steel | 90% | Matching alloy scrap |
| Nickel, titanium, tin and tin-copper solder | 85–92% | Matching metal scrap |
| Industrial glass | 90% | Glass cullet |
| Polyethylene and polypropylene | 90% | Matching polymer scrap |
| Industrial rubber | 75% | Rubber scrap |
| Precast concrete | 70% | In-kind reuse of intact components |
| Refined iron, zinc and silicon | 70–90% | Sorted in-kind reuse pending dedicated scrap routes |
| Stable salts, fixtures and recoverable specialty stocks | 40–85% | In-kind reuse at reduced yield |
| Captured acids, process gases and recoverable process liquids | Route-specific | In-kind saleable feedstock or conditioned product; unrecovered fraction is residue |
| Process water and irrecoverably contaminated fluids | 0% | Residue for treatment or site disposal |

Recovered products and residue together retain one kilogram and its elemental composition for each kilogram in the construction receipt. The market pays only for the recovered portion.

All 103 material-production and cultivation applications now implement the shared generation, size and installed-equipment model. Machine-tool manufacturing retains bootstrap generation 0 and researched levels 1 through 10; many other factory applications still declare generation 1 only. All ten grid power applications also use shared sizes. Each application owns its machinery quantities, supporting knowledge and physical construction bill. See [Factory development completion](FactoryDevelopmentCompletion.md) and [Machine-tool development](MachineToolDevelopment.md).

### Generic tool qualification

Factory sophistication uses one generic machine-tool family. A higher-level factory requires a matching or better metalworking-tool level as a construction placeholder; it does not need a separate machinery product, supplier chain or equipment stock category. Radiation-hardened semiconductor fabrication is the first advanced consumer assigned level-1 metalworking tools.

Machine-tool levels 1 through 10 are produced by the shared machine-tool application, alongside its research-free generation-0 bootstrap. Researching level N exposes N+1 as the next target by default. The current level-2 definition also requires electronic computers level 1. Any additional gate belongs to that level's application data; the generation selector keeps it visible, disables research while blocked and explains its missing prerequisites. Higher factory generations outside the machine-tool application remain future work.

Construction eligibility checks the required metalworking-tool level and quantity at the build site. Increasing size requires additional tools for added capacity at the retained sophistication. Upgrading sophistication checks the new tool level; current construction and recovery rules handle retained or replaced equipment.

Research prerequisites govern the knowledge needed to construct the factory, operate it and manufacture its equipment under their respective applications. Importing suitable equipment can satisfy the physical requirement without a local equipment-producing industry. Importing equipment does not itself grant research knowledge and owning the research does not create equipment. Supply shortages can therefore block a factory even when its owner has the required knowledge and funding.

Installed tools retain their generic level and quantity through construction and factory operation. They remain reusable equipment and enter the existing equipment-retirement recovery flow when replaced.

### Current construction behavior

Public construction, tile placement, expansion and corporate investment read the migrated application requirements. Supplying an arbitrary expansion-work amount cannot reduce the declared work. Corporate construction and expansion now charge materials for the actual number of tiers being added. Paid pending projects retain their quoted work and material bills through saves; installed equipment retains its captured capacity, automation and proficiency.

Planetary factory construction now advances through shared paid local crews and retained construction equipment declared by application generations. Builds and expansions compete for crew capacity. Work remains abstract units rather than measured worker-hours. See [Shared factory construction](SharedFactoryConstruction.md). Fields named `requiredWorkHours` and `accumulatedWorkHours` still have their historical Java names but hold abstract construction work for migrated facilities. The UI labels these as work units. A later shared construction-equipment and staffing model can replace this allowance without redefining the task as person hours.

Placement and production enforce declared gravity constraints when a planetary, lunar or station measurement is available. Unknown-body compatibility fixtures retain the existing permissive placement behavior. The migrated smelter's inherited minimum is 1 m/s², not 1 g. Other environment properties such as atmosphere, temperature and pollution still need definitions and consumers.

The opening-economy setup commissions parallel application-defined equipment when its workforce plan exceeds one line's crew requirement. Captured `parallelLines` pools those installed lines in one facility record with proportional capacity, crew requirements and processing limits. Refinery storage scales by installed line count. Adding workers to an operating factory does not install more lines. This corrects the refinery bottleneck that otherwise exhausted the opening rare-earth reserve and stopped consumer-goods production.

## Remaining service and scenario exceptions

All material-production recipes now have complete application definitions. Java recipe tables and consumer-product mappings have been removed. The UI discovers factory processes and operator professions from application data.

| Location | Remaining exception | Migration needed |
|---|---|---|
| Launch services and yards | Paid work and service prices consume application capabilities | Complete network investment and detailed wear; see [Infrastructure applications](InfrastructureApplications.md) |
| StartingEconomySeeder | Named opening lineup and upstream staffing calculations | Scenario selection data and generic supply-chain planning |
| Future materials and planned applications | Undefined production or operational effects | Explicit feedstocks, process requirements and consumers before claiming support |

Power and shipyards use separate application capabilities. Installed generator pools preserve aggregate staffing, output, fuel, maintenance and capital. Expansion work and material bills scale with every captured equipment line.

## Verification and next migration

The iron lifecycle test now researches all three applications using funded scientists, builds material-funded facilities, removes opening iron stock and follows finite ore into market steel across disk reloads. It also verifies that an expansion command cannot override application work or replace captured equipment. New application-data tests cover an unrecognized process ID, declared power limits, gravity constraints, immutable construction data and order-independent starting prerequisites.

Broader regression covers material and market settlement, power, research, corporate investment, generated campaign starts, saved state and frontend views. The generated first-month checks exercise actual production after the short opening reserves run out. This remains scoped verification rather than a full campaign profitability audit.

The initial iron-chain scope passed 210 tests across 35 engine, control and frontend suites with no failures, errors or skipped tests. Subsequent water and source verification is recorded in [ProcessSources.md](ProcessSources.md). The full Maven suite was not run.

The propellant, advanced-synthesis and ammunition migration is complete. Current coverage, evidence and remaining service and material gaps are recorded in [ProductionCoverageReview.md](reports/ProductionCoverageReview.md). Physical coefficients remain provisional and profitability balancing is deferred.
