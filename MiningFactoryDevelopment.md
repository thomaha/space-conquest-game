# Mining factory development

Uranium and thorium ore mining now also use generation 1 machinery and shared sizes. Their finite deposits supply actual paid refining and fission fuel use across reload. See [Radioactive ore mining development](RadioactiveMiningDevelopment.md).

Nitrate, phosphate and potash mining now also use generation 1 machinery and shared sizes. Their finite-source and paid nutrient-to-food lifecycle is recorded in [Fertilizer mining development](FertilizerFactoryDevelopment.md).

## Implemented scope

Iron ore, copper ore, aluminum ore, silicates and carbon extraction now use application-defined generation 1 factories and the shared sizes 1 through 10. Their existing extraction rates, electricity, work, professions, source bindings and process improvements are retained. Industrial production level 1 is declared separately for research, construction and production. Higher generations and specialized equipment families remain undefined.

| Application | Material extracted per batch | Electricity per batch |
| --- | --- | --- |
| `mining_outpost` | 100 kg iron ore | 12,000 kWh |
| `copper_ore_mining` | 1,000 kg copper ore | 50 kWh |
| `aluminum_ore_mining` | 1,000 kg aluminum ore | 50 kWh |
| `silicates_mining` | 1,000 kg silicates | 50 kWh |
| `carbon_mining` | 1,000 kg carbon | 50 kWh |

The different existing extraction and electricity coefficients remain provisional; this migration is not a balance pass. Every application retains its explicit `DEPOSIT` input quantity and produces only from that physical source.

## Construction and size

Each application declares its size-one bill: 200 kg of metalworking equipment at capability level 0 or higher, 500 kg refined iron, 150 kg refined aluminum, 50 kg refined copper and 10 kg silicon. Construction work is 500 and cumulative expansion work is 200. These quantities belong to the receiving mining application and are not inferred from tool-production batches.

The shared multiplier `1.5^(size - 1)` scales production capacity, installed equipment, structural materials and work equally. A single size-one mine expanding to size 2 buys another 100 kg of tools and half the base structural bill, with 100 work. Installed tools remain assets rather than consumable extraction inputs. Existing grouped opening units retain their unit count and supply the complete bill for every unit. Normal new construction starts with the application's base unit count.

Player and corporate construction, size expansion, machinery procurement and the generation panel consume the same application data. Research alone creates no machinery or deposits. Partial construction and installed assets survive current-format save/load. Older development saves are not migrated.

## Finite resource limits

Size increases possible extraction capacity without increasing underground resources. The existing generic source processor bounds actual batches by discovered deposits of the declared material at the same body. Hidden deposits, another material and another body cannot supply the process. Depletion is based on actual completed batches and actual electricity consumption. Once the eligible deposits are exhausted, extraction stops and retains its installed machinery.

No replacement veins, opening loose tools, new survey rules or additional resource-ownership rules were introduced. Existing survey discoveries still open the same finite source path. Imported construction goods may establish a mine without a local machinery industry, but extraction still needs an eligible deposit.

## Verification

`MiningDevelopmentLifecycleTest` checks all five mining applications after paid construction, size expansion and disk reload. A finite-source check extracts exactly 1.25 batches from a size-two mine, leaves hidden and unrelated deposits intact, consumes the corresponding electricity and verifies that further extraction stops after exhaustion and reload.

A separate 60-day normal engine campaign builds all five mines and the iron, steel, copper, aluminum and silicon producers, then expands the mines to size 2. Opening feedstock and leftover construction metals are cleared before the campaign so recorded material production follows actual extraction. Finite deposits supply the chain. Buyer-funded contracts use current supplier quotes rather than assuming one fixed profitable price throughout the chain. All ten applications record production and paid sales; wages, electricity and refinery input costs are positive. A day-15 checkpoint retains deposits, contracts, receipts and inventories. Cumulative extraction equals the decrease in each deposit's remaining quantity.

The regression set also covers all ten sizes, research and machinery gates, corporate ownership and payment, opening assets in all three starting eras, generic JavaFX controls, the repaired two-system economy, survey discoveries and paid offworld supply development. The interactive fixture explicitly supplies the machinery required by its new mine. An obsolete ship-investment assertion now verifies rejection of a request lacking a buildable blueprint; funded ship investment remains covered by CorporateProcessorTest.

On JDK 27, 199 focused tests across 37 engine, control and frontend suites passed with no failures, errors or skips. Production coverage and physical settlement reports were regenerated. The full repository suite was not run.

## Remaining work

Other extraction applications still await migration. Higher sophistication, specialized mining machinery, economic balancing, longer campaigns and broader transport logistics remain future work. The bounded campaign does not establish equilibrium prices or long-term profitability.
