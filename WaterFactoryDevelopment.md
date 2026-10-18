# Water factory development

The paid methane campaign also constructs water treatment, electrolysis and oxygen liquefaction to supply actual methalox oxidizer. See [Methane fuel factory development](MethaneFuelDevelopment.md).

Water isotope separation now separately defines generation 1 precision-tool requirements and shared sizes, retaining hydrogen and oxygen byproducts alongside deuterium. See [Nuclear fuel factory development](NuclearFuelDevelopment.md).

Hydrogen and oxygen liquefaction now also define generation 1 machinery and shared sizes. A finite paid water-to-propellant campaign supplies actual ship voyages across reload. See [Fuel factory development](FuelFactoryDevelopment.md).

## Implemented scope

Ice mining, surface-water treatment, ice treatment and water electrolysis now use application-defined generation 1 machinery bills and shared sizes 1 to 10. Their existing source bindings, process yields, electricity costs, work, operator professions and improvements remain unchanged. Higher generations remain outside this migration. Water-isotope separation is covered by the subsequent nuclear fuel migration linked above.

| Application | Input per batch | Output per batch | Electricity per batch | Size-one machinery |
| --- | --- | --- | --- | --- |
| `water_ice_mining` | 1,000 kg discovered deposit ice | 1,000 kg water ice | 50 kWh | 200 kg metalworking equipment |
| `surface_water_treatment` | 1,000 kg surface-water equivalent | 1,000 kg purified water | 0.4 kWh | 100 kg metalworking equipment |
| `ice_water_treatment` | 1,000 kg purchased ice | 950 kg purified water and 50 kg recoverable ice | 150 kWh | 100 kg metalworking equipment |
| `water_electrolysis` | 1,000 kg purchased purified water | 890 kg oxygen and 110 kg hydrogen | 6,100 kWh | 100 kg metalworking equipment |

These are existing provisional process coefficients rather than a new physical calibration. Every application declares industrial production level 1 separately for research, construction and operation. Electrolysis also declares electricity level 1 in each group. Supporting requirements are no longer duplicated in the production recipe's legacy prerequisite list.

## Construction and size

Each receiving application owns its actual size-one bill. All four require 500 kg refined iron, 150 kg refined aluminum, 50 kg refined copper and 10 kg silicon in addition to the machinery listed above. Metalworking equipment must have capability level 0 or higher. Initial construction work is 500 and cumulative expansion work is 200.

The shared multiplier `1.5^(size - 1)` scales rated production, installed machinery, structural materials and work equally. Crew requirements scale with installed capacity. Size 2 has 1.5 times size-one capacity; size 10 has approximately 38.44 times. Expanding from size 1 to size 2 purchases another half of the base structural and machinery bill and requires 100 work. Equipment remains installed and does not become a recurring process input.

Public construction, corporate construction, tile placement, investment quotes, expansion and the generic generation panel consume these definitions. Wrapper construction commands capture the application's actual profession and crew rather than using arbitrary caller-supplied jobs. Partial projects, active machinery and target equipment survive current-format save/load. Generated opening facilities receive explicit machinery endowments for every grouped unit.

## Source, electricity and storage limits

Larger ice mines consume only discovered matching deposits at the same body. Hidden and remote deposits cannot supply them. Exhaustion stops output; size expansion does not add underground resources.

Surface treatment requires the existing liquid-water presence flag. A dry body blocks both new construction and operation after reload. The flag does not represent a finite reservoir, recharge or hydrological flow. Surface-water depletion remains undefined.

Ice treatment purchases actual local ice and returns the declared recoverable portion. Electrolysis purchases actual purified water. Partial feedstock or electricity scales both products and energy to actual completed batches. Research and installed capacity do not supply missing water or free power.

Hub storage limits physical deliveries. Output that cannot fit remains in the facility's unsold inventory and survives reload. No finite factory tank or pressure-storage model is introduced by this migration.

## Verification and limits

`WaterDevelopmentLifecycleTest` checks all ten sizes, complete bills, independent research and supporting-level gates, machinery shortages, corporate construction, paused expansion, finite feedstock, limited electricity, discovered ice depletion, surface-water availability and retained output when hub storage is constrained.

A 25-day normal engine campaign builds all four plants at size 2 and starts with zero market ice, purified water, oxygen and hydrogen. A finite 50,000 kg discovered ice deposit and the surface-water flag supply the chain. Funded contracts pay actual suppliers; generation, payroll, water purchases and electricity follow ordinary daily settlement. All four applications record paid production and sales. An independent path loaded after day 10 matches hub inventories, industry receipts, deposits, corporations, market accounts, business ledgers, treasury and power grids through day 25. Extraction matches actual deposit depletion. No recurring grants or replacement feedstock are used.

Existing water lifecycle checks still cover funded discovery, source-aware corporate selection, public and tile construction and disk reload. Frontend checks discover all four applications through the generic generation panel. The migration needs no additional runtime Java factory behavior. Construction labor retains the existing provisional daily work allowance and long-term campaign profitability is not established.

Verification on JDK 27 passed 257 focused tests across 49 engine, control and frontend suites with no failures, errors or skips. This includes the water chain, machinery, mining and metal lifecycles, all power applications, research, generated opening assets, market settlement, current-format saves and frontend command staging. The full repository suite was not run.
