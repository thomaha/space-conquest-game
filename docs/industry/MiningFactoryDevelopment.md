# Mining factory development

Chromite and zinc sources now have 500 t/day, 1,000-worker size-one baselines and 5,000 t installed machinery. A dedicated manganese source has the same baseline. Existing site rules are preserved for the recalibrated sources. See [Alloying metals and zinc](AlloyingAndZinc.md). The earlier results below retain their recorded baseline.

Uranium and thorium ore mining now also use generation 1 machinery and shared sizes. Their finite deposits supply actual paid refining and fission fuel use across reload. See [Radioactive ore mining development](RadioactiveMiningDevelopment.md).

Nitrate, phosphate and potash mining now also use generation 1 machinery and shared sizes. Their finite-source and paid nutrient-to-food lifecycle is recorded in [Fertilizer mining development](FertilizerFactoryDevelopment.md).

## Implemented scope

Iron ore, copper ore, aluminum ore, silicates and carbon extraction use application-defined generation 1 factories and shared sizes 1 through 10. Iron ore and carbon use industrial size-one baselines with 1,000 miners each. Copper ore has its own industrial baseline; see [Copper industry](CopperIndustry.md). Bauxite, furnace quartz, rock salt, metallurgical coal and thermal coal have distinct application-defined sources. Generic silicates retain their earlier provisional baseline and cannot substitute for furnace quartz. Higher generations remain undefined; use generic metalworking tools as construction placeholders rather than adding specialized equipment families. See [Fossil energy and chemical feedstocks](FossilEnergyAndChemistry.md) for coal-grade roles.

| Application | Material extracted per batch | Electricity per batch |
| --- | --- | --- |
| `mining_outpost` | 1,370,000 kg iron ore | 140,000 kWh |
| `copper_ore_mining` | About 10,518,598 kg 1% copper ore | 120,000 kWh |
| `aluminum_ore_mining` | 450,000 kg bauxite | 50,000 kWh |
| `quartz_rock_mining` | 280,000 kg furnace quartz | 30,000 kWh |
| `rock_salt_mining` | 17,550 kg rock salt | 10,000 kWh |
| `metallurgical_coal_mining` | 780,000 kg metallurgical coal | 60,000 kWh |
| `thermal_coal_mining` | 780,000 kg thermal coal | 60,000 kWh |
| `silicates_mining` | 1,000 kg silicates | 50 kWh |
| `carbon_mining` | 177,500 kg carbon | 17,750 kWh |

Iron and carbon applications define one rated batch per day at full size-one staffing. Iron extraction supplies one matching smelter's 1,370 tonnes of daily ore demand. Mined graphite and hydrocarbon-derived synthetic carbon both enter the same `carbon` market stock; the model does not impose a natural-to-synthetic share. Automatic procurement ranks supplier offers by coverage first and price next, so cheaper supply is preferred when stock coverage is comparable while shortages can still justify a costlier route. Graphite extraction is retained for other carbon consumers; it does not supply ironmaking or steelmaking. Metallurgical coal mining and limestone quarrying now supply the corrected [integrated steel route](IntegratedSteelmaking.md). These capacity relationships precede deposit shortages, staffing, electricity, transport and technology improvements. Every application retains its explicit `DEPOSIT` input and produces only from that physical source. Ratings are provisional game-balance assumptions rather than empirical mine estimates.

## Graphite market reference

The supplied contemporary reference is about **1.8 million tonnes/year of mined graphite** and **4.0 million tonnes/year of synthetic graphite**, or approximately **4,930 and 10,960 tonnes/day** respectively. Combined use is about **5.7 million tonnes/year**. The reported end-use estimates are:

| End use | Approximate annual graphite use |
| --- | ---: |
| Batteries and energy storage | 2.68 million tonnes |
| Graphite electrodes | 1.31 million tonnes |
| Recarburizing and metallurgy | 0.51 million tonnes |
| Refractories | 0.42 million tonnes |
| Foundries, shapes and other uses | 0.78 million tonnes |

These values are calibration references, not fixed game quotas or source-specific material IDs. Current size-one supply recipes are 177.5 t/day from `carbon_mining` and 10 t/day of carbon from `anode_carbon_feedstocks`. At the shared size multiplier, a size-6 mine is close to the natural-graphite reference rate, while roughly four size-10 synthetic-feedstock facilities would cover the synthetic reference rate. This comparison assumes full staffing and inputs and ignores deposit limits, byproduct value and changes in demand. Consumer recipes draw from the same `carbon` stock; total market scale should be adjusted by changing end-use demand and supply capacity together.

Current use coverage is partial. The LCO electrode-assembly recipe consumes `carbon` for battery electrodes, but there is no separate graphite-anode product or annual battery-graphite demand target. Graphite-electrode manufacturing feeds electric-arc steelmaking at 2 t per 1,000 t crude steel. Matching the reference 1.31 million t/year of graphite electrodes at that rate would require about 655 million t/year of EAF crude-steel output. Blast-furnace ironmaking instead consumes metallurgical coke, which is a distinct material and route. Other recipes use carbon for activated carbon, isotopic graphite, tooling and several chemical or carbothermal processes. The model has no dedicated steel recarburizing input, graphite-refractory production or demand route, and only partial coverage of foundry and specialty uses. These omissions mean the end-use table is not yet represented as a complete market demand profile.

## Construction and size

Each application owns its complete size-one bill. Industrial mine requirements are:

| Quantity | Iron-ore mine | Carbon mine |
| --- | --- | --- |
| Operating workforce | 1,000 miners | 1,000 miners |
| Installed level 0 or higher metalworking equipment | 10,000 tonnes | 5,000 tonnes |
| Structural refined iron | 10,000 tonnes | 5,000 tonnes |
| Structural refined aluminum | 200 tonnes | 100 tonnes |
| Structural refined copper | 100 tonnes | 50 tonnes |
| Structural silicon | 5 tonnes | 2 tonnes |
| Construction work | 2,000,000 | 1,500,000 |
| Cumulative expansion work | 1,000,000 | 750,000 |

Both applications declare a shared 1,000-person construction crew with 100 tonnes of reusable tools and 10,000 work units daily. Size-one new builds require 200 and 150 fully supplied crew-days respectively, extended by contention or shortages. Reusable construction equipment is separate from installed mining machinery.

Aluminum ore and silicates retain provisional size-one bills of 200 kg installed tools, 500 kg refined iron, 150 kg refined aluminum, 50 kg refined copper and 10 kg silicon, with 500 construction work and 200 cumulative expansion work. Construction quantities belong to the receiving application and are not inferred from tool-production batches.

The shared multiplier `1.9^(size - 1)` scales production capacity, installed equipment, structural materials and work equally. Expansion to size 2 adds 90% of the base physical bill and cumulative expansion work. An iron-ore mine adds 9,000 tonnes machinery and 900,000 work; a carbon mine adds 4,500 tonnes machinery and 675,000 work. Size 10 has 322,688 reference miners. Installed tools remain assets rather than consumable extraction inputs. Existing grouped opening units retain their unit count and supply the complete bill for every unit. Normal new construction starts with the application's base unit count.

Player and corporate construction, size expansion, machinery procurement and the generation panel consume the same application data. Research alone creates no machinery or deposits. Partial construction and installed assets survive current-format save/load. Older development saves are not migrated.

## Finite resource limits

Size increases possible extraction capacity without increasing underground resources. The existing generic source processor bounds actual batches by discovered deposits of the declared material at the same body. Hidden deposits, another material and another body cannot supply the process. Depletion is based on actual completed batches and actual electricity consumption. Once the eligible deposits are exhausted, extraction stops and retains its installed machinery.

No replacement veins, opening loose tools, new survey rules or additional resource-ownership rules were introduced. Existing survey discoveries still open the same finite source path. Imported construction goods may establish a mine without a local machinery industry, but extraction still needs an eligible deposit.

## Verification

The industrial recalibration passed one focused `MiningIndustrialScaleTest` check covering both applications across all ten sizes, construction and expansion bills, staff, output, electricity and iron-ore demand. Graphite is checked as separate from the integrated route. It consumes one full and one quarter batch from finite local deposits, verifies exhaustion and confirms that hidden, unrelated and offworld deposits remain untouched. No full suite or campaign was run. Historical results below predate the industrial quantities and do not establish updated lifecycle fixtures or economic balance.

`MiningDevelopmentLifecycleTest` checks all five mining applications after paid construction, size expansion and disk reload. A finite-source check extracts exactly 1.25 batches from a size-two mine, leaves hidden and unrelated deposits intact, consumes the corresponding electricity and verifies that further extraction stops after exhaustion and reload.

A separate 60-day normal engine campaign builds all five mines and the iron, steel, copper, aluminum and silicon producers, then expands the mines to size 2. Opening feedstock and leftover construction metals are cleared before the campaign so recorded material production follows actual extraction. Finite deposits supply the chain. Buyer-funded contracts use current supplier quotes rather than assuming one fixed profitable price throughout the chain. All ten applications record production and paid sales; wages, electricity and refinery input costs are positive. A day-15 checkpoint retains deposits, contracts, receipts and inventories. Cumulative extraction equals the decrease in each deposit's remaining quantity.

The regression set also covers all ten sizes, research and machinery gates, corporate ownership and payment, opening assets in all three starting eras, generic JavaFX controls, the repaired two-system economy, survey discoveries and paid offworld supply development. The interactive fixture explicitly supplies the machinery required by its new mine. An obsolete ship-investment assertion now verifies rejection of a request lacking a buildable blueprint; funded ship investment remains covered by CorporateProcessorTest.

On JDK 27, 199 focused tests across 37 engine, control and frontend suites passed with no failures, errors or skips. Production coverage and physical settlement reports were regenerated. The full repository suite was not run.

## Remaining work

Other extraction applications still await migration. Higher sophistication, specialized mining machinery, economic balancing, longer campaigns and broader transport logistics remain future work. The bounded campaign does not establish equilibrium prices or long-term profitability.
