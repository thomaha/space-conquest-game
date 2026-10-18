# Food and cultivation development

## Implemented scope

The nitrate, phosphate and potash suppliers now also use application-defined generation 1 machinery and shared sizes. A finite paid source-to-food campaign is recorded in [Fertilizer mining development](FertilizerFactoryDevelopment.md).

Four cultivation applications, food processing and biomass processing now define generation 1 construction machinery and shared sizes 1 to 10. Cultivation retains its farming definition and biological cycle; it uses the same physical construction and installed-equipment model as processing facilities. The existing process coefficients remain provisional.

| Application | Size-one metalworking equipment | Growing cycle | Size-one construction work | Cumulative expansion work |
| --- | ---: | ---: | ---: | ---: |
| `industrial_soil_cultivation` | 100 kg | 120 days | 500 | 200 |
| `industrial_biomass_cultivation` | 100 kg | 120 days | 500 | 200 |
| `hydroponic_growth_arrays` | 100 kg | 28 days | 1,000 | 400 |
| `automated_biosphere_macro_farms` | 400 kg | 42 days | 4,000 | 1,600 |
| `food_processing` | 100 kg | Per processing batch | 500 | 200 |
| `biomass_processing` | 100 kg | Per processing batch | 500 | 200 |

Equipment must provide metalworking capability at level 0 or higher. Each application declares industrial production level 1 and its existing supporting technologies separately for research, construction and operation. Higher engineering generations are outside this migration.

## Physical size and construction

Each application owns its complete size-one structural bill in `technologies.json`. Outdoor cultivation and the two processors require 500 kg refined iron, 150 kg refined aluminum, 50 kg refined copper and 10 kg silicon in addition to machinery. Hydroponics requires 2,000 kg steel, 1,000 kg refined aluminum, 250 kg refined copper, 100 kg silicon, 500 kg bio-polymers, 2,000 kg purified water and 400 kg oxygen. Macro farms require four times that structural and enclosure-fill bill.

The common multiplier `1.5^(size - 1)` scales materials, machinery, work and possible production together. Size 2 is 1.5 times the base and size 10 is approximately 38.44 times. Expansion purchases the positive difference between cumulative bills. Installed machinery is retained rather than consumed as a daily input. Crew requirements round up to whole workers.

Growing area, ground footprint, enclosure volume, working water and station slots follow installed capacity. Size expands concurrent biological capacity while retaining the application's growing period. Outdoor cultivation still requires liquid water and the declared atmosphere. Hydroponics can occupy station space; macro farms retain their ground-only restriction. Controlled water makeup and nutrient purchases scale with actual growing progress.

Construction checks full target-size site requirements. Pending projects reserve their target land or station space before completion and retain those reservations through reload. Active crops block equipment changes until harvest. Shared corporate forecasts use target machinery, crew, electricity and construction quantities. Pending larger equipment reserves its target electrical capacity. Automatic corporate expansion waits for its complete material bill so it does not pause an essential supplier while waiting for its own chain's products.

## Verification and limits

`FoodDevelopmentLifecycleTest` checks every size for all six applications, machinery shortages, supporting prerequisites, paid construction, partial expansion and current-format reload. It also checks finite land and station slots, pending reservations, active-crop protection and reduced growing or processing throughput under nutrient, water and electrical shortages.

A 135-day normal engine campaign constructs all six applications at size 2. It starts without market food, crops, agricultural biomass or processor products, with finite startup inputs and funded accounts. All six applications reach actual production and paid sales through ordinary payroll, input procurement and electricity settlement. An independent path loaded after day 45 matches industry receipts, hub inventories, corporate balances, market accounts, business ledgers and power grids through day 135. No recurring grants or replacement feedstock are used.

The generic frontend generation panel discovers all six applications from catalog data. Older direct-execution fixtures now explicitly commission their machinery. Outdoor water remains an environmental presence condition rather than a purchased or finite hydrological resource. Construction labor retains its existing provisional allowance. Long-term profitability and biological or chemical coefficient calibration remain unsettled. Older development-save migration is outside scope. The full repository test suite was not run.

Verification on JDK 27 passed 278 focused tests across 55 engine, control and frontend suites with no failures, errors or skips. The checks include machinery, mining, metals, water, power, research, corporate investment, paid supply chains, current-format saves and queued frontend controls.
