# Cement and construction minerals

## Process and evidence

The construction-mineral chain separates limestone and clay extraction, clinker burning, dry cement grinding and precast concrete manufacture. Gypsum has its own extraction, calcination and casting applications. Cement is a binder; concrete also contains aggregate and water. Gypsum castings represent molds and interior components rather than structural concrete or paper-faced plasterboard.

The [American Cement Association manufacturing description](https://www.cement.org/cement-concrete/how-cement-is-made/) establishes the limestone, clay and corrective-mineral kiln route followed by clinker grinding with gypsum. Its [cement and concrete explanation](https://www.cement.org/cement-concrete/cement-concrete-faq/) distinguishes binder from aggregate-containing concrete. The [IEA cement review](https://www.iea.org/reports/cement-3) reports kiln thermal energy intensity around 3.6 GJ per tonne of clinker. These sources establish process context. The exact mineral compositions, staffing, machinery, electricity and mixture quantities below are explicit game calibrations rather than universal plant averages.

All behavior resides in researchable applications in [technologies.json](../../engine/src/main/resources/technologies.json). Material compositions reside in [materials.json](../../engine/src/main/resources/materials.json). The chain uses existing generic extraction, refinery recovery, construction and automatic market execution without named Java factory branches.

## Extraction and composition

| Application | Size-one daily extraction | Reference material |
| --- | --- | --- |
| Existing `limestone_quarrying` | 270 t | Calcite equivalent: 40% Ca, 12% C and 48% O |
| `cement_clay_quarrying` | 300 t | Kaolinite equivalent, represented by Al54 Si56 O144 H4 mass units |
| `gypsum_quarrying` | 100 t | Calcium sulfate dihydrate equivalent |
| `construction_aggregate_quarrying` | 1,000 t | Graded quartz-equivalent crushed aggregate |

Quarries require finite discovered local deposits and retain their actual elemental assays. An extraction concentration modifier is distinct from chemical richness. Existing furnace-quartz and iron-ore applications supply kiln correction minerals. Aggregate grading does not qualify the separate `construction_aggregate` commodity as furnace quartz.

Gypsum represents anhydrous CaSO4 with two waters of crystallization. Gypsum plaster represents the hemihydrate. Their bound-water compositions use the existing game water assay of 11% H and 89% O so calcination and rehydration conserve the same represented elements. Detailed mineral phases, moisture, aggregate grading and physical quality are not independently simulated.

## Clinker burning

The size-one kiln produces 1,000 t clinker per full day with 1,000 operators. The following smaller reference bill is per **100 t clinker**, not per 100 t cement or concrete:

| Input | Tonnes |
| --- | ---: |
| Limestone | 116.071429 |
| Cement clay | 20.235294 |
| Furnace quartz | 13.785166 |
| Iron ore | 3.901535 |
| Metallurgical coal | 14.400000 |
| Ambient oxygen from air | 35.035510 |
| Total | 203.428934 |

| Output or retained residue | Tonnes |
| --- | ---: |
| Conforming clinker | 100.000000 |
| Carbon dioxide | 93.311429 |
| Kiln water vapor | 9.397504 |
| Owned refinery residue | 0.720000 |
| Total | 203.428934 |

The clinker proxy contains oxide equivalents of 65% CaO, 23% SiO2, 8% Al2O3 and 4% Fe2O3. Reference clay supplies alumina and some silica; quartz and iron ore complete the blend. Approximately 51.071 t CO2 comes from limestone and 42.240 t from fuel per 100 t clinker. Coal's represented silicon remains in residue. Exhaust and residue remain physical material rather than disappearing mass. Carbon capture equipment, atmospheric venting, gas purification and exhaust-market profitability are not established by this route.

Coal supplies a provisional 3.6 GJ/t clinker thermal requirement using an assumed 25 MJ/kg coal heating value. Auxiliary electricity is separately 60 kWh/t clinker, or 60 MWh per size-one day. This is not a combined electrical and thermal rating. Combustion oxygen is taken from a usable local atmosphere and is not a market purchase. This reference does not model nitrogen in the exhaust or atmospheric air-separation equipment; an airless kiln would need a separately defined oxygen supply route.

Generic recovery reads actual assays from every purchased input, constrains conforming clinker by its available elements and retains excess constituents in finite owned refinery residue. For example, limestone containing 30% Ca rather than the reference 40% limits the fixed reference blend to 75% clinker yield. The application does not automatically redesign the raw mix or infer fuel heating value from elemental grade. Thermodynamics, mineral suitability and pollutant chemistry remain calibration limits.

## Cement, concrete and plaster

Quantities below are per full size-one daily batch. Every application has 1,000 operators.

| Application | Inputs | Products | Electricity |
| --- | --- | --- | ---: |
| `cement_grinding` | 950 t clinker and 50 t gypsum | 1,000 t dry Portland cement | 40 MWh |
| `precast_concrete_manufacturing` | 150 t cement, 75 t purified water and 775 t aggregate | 1,000 t precast concrete | 5 MWh |
| `gypsum_calcination` | 100 t gypsum | 84.302326 t plaster and 15.697674 t water vapor | 19.7 MWh |
| `gypsum_casting` | 84.302326 t plaster and 15.697674 t purified water | 100 t set gypsum castings | 2 MWh |

The cement definition is a 95/5 clinker/gypsum reference. It does not prescribe that ratio for all cement types. Slag cement, limestone-blended cement and calcined-clay blends would require researched application definitions and suitable assayed inputs; arbitrary slag cannot substitute automatically.

Precast concrete retains its water in the represented final product. A nominal production day aggregates forming and curing so the market trades manufactured units rather than perishable ready-mixed concrete. Actual curing time, reinforcement, strength classes, drying and frost resistance remain future work. The water/cement mass ratio is 0.5. Missing cement blocks production even when raw limestone is available.

Gypsum calcination uses electric heat. Its 19.7 MWh reference contains provisional process heat and auxiliary demand rather than an unrecorded fuel bill. `kiln_water_vapor` has the existing water elemental composition but remains a separate commodity. It cannot directly substitute for purified water without a condensation/treatment application. All five processing applications use generic assay-dependent recovery and retain impurities in owned residue.

## Machinery, sizes and construction consumers

All construction requirements belong to application generation 1. Sizes 1 to 10 scale production, installed machinery, construction materials and work by the shared `1.9^(size - 1)` policy. A size-one plant has 1,000 operators; size 10 has a reference crew of about 322,688.

| Application | Size-one installed metalworking machinery | Additional precast concrete in construction |
| --- | ---: | ---: |
| Cement clay quarry | 3,000 t | None |
| Gypsum quarry | 3,000 t | None |
| Aggregate quarry | 5,000 t | None |
| Clinker kiln | 15,000 t | 20,000 t |
| Cement mill | 5,000 t | 10,000 t |
| Precast concrete yard | 3,000 t | None |
| Gypsum calciner | 5,000 t | 5,000 t |
| Gypsum casting works | 3,000 t | 5,000 t |

Each plant also requires 10,000 t steel, 200 t aluminum, 100 t copper and 5 t electronic-grade silicon. Installed machinery is additional to these structural materials. Construction requires 2,000,000 work at size one and 1,000,000 cumulative expansion work. Shared construction crews have 1,000 workers, 10,000 work/day and 100 t reusable tools. Generation prerequisites include industrial production and electricity; cement grinding additionally requires clinker production, concrete manufacture requires cement grinding and gypsum casting requires gypsum calcination.

New facilities require gravity of at least 0.01 m/s2, excluding orbital construction. Quarries and concrete yards deliberately use metal-built structures without requiring their own concrete output. Initial cement can be imported to commission a yard and supply construction of later kiln and milling capacity. Existing factories retain their previous construction bills; global adoption of concrete in existing planetary infrastructure remains separate work.

## Opening supply and verification

The population-scaled cement benchmark, composite-material accounting and missing whole-economy construction flows are reviewed in [Material demand accounting](../economy/MaterialDemandAccounting.md#cement-and-aggregates-pilot). Cement demand should ultimately be allocated through concrete, mortar and other final-use products without duplicating the opening's current aggregate cement target.

The Contemporary Terran opening profile in [opening_industry.json](../../engine/src/main/resources/opening_industry.json) now selects one precast concrete yard and one gypsum casting works. Existing bounded supply planning derives the kiln, mill, quarries, correction minerals, coal, water and power capacity. Initial assets are commissioned scenario endowments; subsequent builds pay their full application-defined bills. Inputs have finite startup buffers, deposits are finite and operating funds debit the treasury. Other opening scenarios retain their existing setup.

`ConstructionMineralsTest` passed one focused check covering all eight applications, elemental conservation, finite quarry depletion, reference output, actual energy, size-10 material and equipment bills, gravity placement and opening supplier provisioning. A quarter fuel supply limits paid kiln production and electricity to one quarter. The kiln operates without a market oxygen order when local atmospheric oxygen is available. Missing cement blocks concrete manufacture and impure limestone lowers conforming clinker while retaining its extra silicon. No full suite or long simulation ran.

The inherited 50,000-credit operating-reserve caps, material prices and sustained demand remain unbalanced. Gypsum castings are available as products but are not yet required by habitation construction. Mechanical quality, recycling, chemical optimization, curing and broader construction adoption remain explicit gaps. See [Remaining factory work](FactoryRemainingWork.md).
