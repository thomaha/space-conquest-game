# Silicon industry

## Two production grades

Silicon production now has a furnace route and a separate chemical-purification route. `silicon_refining` produces `metallurgical_silicon`; `polysilicon_refining` converts that feed into the existing `silicon` commodity used by electronics. Raw quartz, generic silicates and MG-Si cannot substitute for electronic-grade stock in existing recipes.

The new MG-Si commodity represents a distinct lower-purity process class. Its reference elemental accounting uses ideal Si equivalent, avoiding a requirement to add iron merely to satisfy an impurity percentage. Explicitly assayed contaminated lots retain their actual impurities and reduce subsequent pure-silicon yield. Electronic-grade silicon remains an ideal pure-Si proxy. The model does not numerically certify impurity concentrations at semiconductor parts-per-billion resolution.

The [Ferroglobe production overview](https://www.sec.gov/Archives/edgar/data/1639877/000155837022010638/tmb-20220712x6k.htm) identifies quartz, carbon-bearing reducers, wood chips and electrodes. [WACKER](https://reports.wacker.com/2023/annual-report/non-financial-report/production/integrated-production.html) describes integrated chlorine-containing intermediates and recovered material loops. The supplied mass and power ranges are used as provisional game benchmarks, not verified universal consumption figures.

## Metallurgical-grade furnace route

All quantities below are for one fully staffed size-one daily batch with 1,000 operators.

| Input | Quantity |
| --- | --- |
| Coarse furnace quartz rock | 280 t |
| Metallurgical coal reducer | 130 t |
| Prepared biomass furnace chips | 40 t |
| Graphite electrodes | 4 t |
| Electricity | 1,200 MWh |

Quartz is a separate natural material with a 46% Si, 53.5% O and 0.5% Fe reference assay. `quartz_rock_mining` extracts 280 t/day from finite discovered local deposits. There is no generic beach-sand substitution. The coal retains its existing elemental assay. Furnace chips are a composition-preserving proxy prepared from existing agricultural biomass, with 45% C, 6% H, 45% O and 4% N. Particle-size and furnace-bed gas circulation are represented by the required input identity, not a separate granular-flow simulation.

| Reference output | Quantity |
| --- | --- |
| MG-Si equivalent | 100 t |
| Captured silica fume | 8 t |
| Carbon monoxide stream | 180 t |
| Recovered water | About 80.909 t |
| Retained carbon equivalent | About 48.857 t |
| Silicon-rich furnace residue | About 36.234 t |

The solid inputs total 454 t. A 100 t metal output, 180 t gas and 8 t dust alone cannot close that balance. Water, remaining carbon and unrecovered silicon/impurities therefore remain explicit physical outputs. The additional quantities are conservation closures for the declared reference assays, not measured universal furnace yields. Carbon and residue do not vanish to force an incomplete loss table.

Generic elemental recovery reads actual quartz composition and all represented coal, chip and electrode elements. Product profiles and finite residue storage belong to the technological application. The energy rating and reagent amounts remain per nominal feed batch; detailed mineral-dependent reductant optimisation remains future work.

## Electronic-grade purification

| Requirement per reference size-one day | Quantity |
| --- | --- |
| MG-Si equivalent feed | 120 t |
| Consumed HCl-equivalent makeup | 1 t |
| Consumed hydrogen makeup | 0.1 t |
| Additional electricity | 7,000 MWh |
| Electronic-grade silicon output | 100 t |
| Retained purification residue | 21.1 t |

The nominal route retains 20 t unrecovered silicon plus the represented chemical makeup in owned residue. A real 99% Si / 1% Fe input lot produces 99 t of the ideal pure product at the same profile recovery, with all 1.2 t Fe retained. Inputs, work, electricity, storage and cash remain physical limits.

The application aggregates chlorosilane formation, distillation, conversion and Siemens deposition. It does not expose independently tradable trichlorosilane or silicon-tetrachloride stages. [Daqo's process disclosure](https://www.sec.gov/Archives/edgar/data/1477641/000110465920050556/tm206464-1_20f.htm) describes closed-loop hydrogen, HCl and chlorosilane handling. Internal recycling is represented here by an installed circuit charge and separately consumed makeup, not by discarding the full circulating quantity each batch.

The upstream methyl-chloride synthesis recipe also captures 0.2715 kg of `chemical_process_residue` per 1,000 kg of methyl chloride. This small output closes the elemental remainder left by the current rounded methanol, hydrogen-chloride, methyl-chloride and water assays. Its output assay comes from that recipe's residual elemental balance; it is not an additional saleable chemical product.

Construction includes a provisional 200 t HCl-equivalent charge and 1 t hydrogen charge. These are installed process materials with the factory's size-scaled construction bill. They are not a measured daily flow rate or an independently managed runtime tank. Daily makeup figures are explicit game assumptions; leakage, detailed chlorosilane equilibrium, acid dilution and pressure are not independently simulated. All represented makeup atoms remain in residue.

At reference yield, 100 t electronic-grade output requires 1.2 MG-Si batches. The upstream furnace uses 1,440 MWh and purification uses 7,000 MWh: 8,440 MWh combined, excluding mining, electrode manufacture and auxiliary supplier energy. The corresponding upstream inputs are 336 t quartz, 156 t coal, 48 t chips and 4.8 t electrodes. These follow the actual 120/100 feed ratio rather than rounded independent totals.

No silicon-recycling shortcut has been introduced. Future recovery of specific scrap streams would need separately researched inputs, quality and recovery rules.

## Suppliers, construction and opening supply

`wood_chip_preparation` consumes 40 t existing biomass to produce 40 t furnace chips without changing composition. Electrode manufacture uses its existing carbon-input application. Hydrocarbon carbon-feedstock preparation supplies separated carbon alongside anode coke and pitch. `hydrogen_chloride_synthesis` combines about 0.973 t chlorine and 0.027 t hydrogen into 1 t HCl equivalent. Chloralkali production and water electrolysis provide the declared upstream chemicals.

Each plant has an application-defined 1,000-worker size-one baseline. Installed metalworking equipment is 5,000 t for quartz mining, 1,000 t for chip preparation, 15,000 t for furnace processing and 20,000 t for purification. Size-one structural bills contain 10,000 t steel, 200 t aluminum, 100 t copper and 5 t electronic-grade silicon, plus the purification circuit charge where applicable. Shared size levels 1–10 scale production, installation quantities and work by `1.9^(size - 1)`.

The Contemporary Terran opening district now provisions MG-Si and electronic-grade production, quartz, electrodes, chemicals and actual power/fuel suppliers. Capacity planning adds parallel supplier units from their full declared bills. Biomass starts with a finite 30-day reserve rather than a recurring grant; continued cultivation and supplier economics remain subject to the existing planetary economy. Other eras and empires retain legacy provisioning.

Existing consumers of `silicon` continue to require the higher-grade product. Allowing suitable alloys and structural processes to use MG-Si instead remains application-data tuning; no global substitution rule has been added.

## Validation and remaining limits

AluminumSiliconIndustryTest passed one focused check covering all 15 affected applications, elemental balances, actual paid production, finite mining, size scaling, opening suppliers and purity separation. It verifies that furnace processing cannot directly provide electronic-grade silicon, an assayed MG feed changes purification yield and contaminants remain in owned residue. No full suite or long simulation ran.

Electrical ratings, chemical makeup, recovery fractions and carbon/waste splits remain explicit calibration assumptions. Operating-reserve policies still inherit a 50,000-credit cap that needs recalibration for the larger bills. Whole-campaign profitability, continued funding, supplier staffing, thermal-fuel demand and equilibrium are not established by this check. Older development saves are not migrated.
