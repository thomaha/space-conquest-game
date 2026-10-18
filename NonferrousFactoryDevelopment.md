# Copper, aluminum and silicon factory development

## Implemented scope

`copper_refining`, `aluminum_refining` and `silicon_refining` now define generation 1 factories through the shared development model. Each application declares industrial production level 1 separately for research, construction and production. Existing process recipes, site constraints, electricity, work and elemental balances are retained. No higher sophistication generations or additional electronics thresholds have been added.

Each application's size-one construction bill declares 100 kg of metalworking equipment at capability level 0 or higher, plus 500 kg refined iron, 150 kg refined aluminum, 50 kg refined copper and 10 kg silicon. Construction work is 500 and cumulative expansion work is 200. Tool quantities are provisional declarations in each receiving application rather than universal defaults or quantities inferred from tool-production batches.

| Application | Inputs per batch | Outputs per batch | Electricity per batch |
| --- | --- | --- | --- |
| Copper refining | 1,000 kg copper ore | 600 kg refined copper and 400 kg sulfur | 3,000 kWh |
| Aluminum refining | 1,000 kg aluminum ore | 500 kg refined aluminum and 500 kg aluminum tailings | 7,500 kWh |
| Silicon refining | 1,000 kg silicates and 187.5 kg carbon | 500 kg silicon and 687.5 kg carbon dioxide | 6,500 kWh |

## Construction and size

The common size policy offers levels 1 through 10. Production capacity, required machinery, structural materials and work scale together by `1.5^(size - 1)`. Expanding a single unit from size 1 to size 2 therefore adds 50 kg of tools and half of the size-one structural bill, with 100 construction work. Existing qualified tools remain installed. Research does not supply goods and ordinary batches do not consume installed machinery again.

The existing construction, expansion, procurement and generation controls discover these definitions from application data. Public and corporate commands use the same physical requirements. Missing structural inputs pause queued projects; partial purchases and target machinery survive current-format save/load. Installed machinery changes only on completion.

## Grouped opening factories

Starting-world records already group many parallel production units into a single facility entry. A group can exceed one unit's size-10 capacity. The migration preserves its existing parallel-unit count and maps its former tier to a size level, so it retains its opening capacity without inventing size 11 or discarding production lines.

Every unit in that group receives the full application-defined machinery for its size. For example, three size-one units require 300 kg of tools. Expanding that group to size 2 requires another 150 kg of tools and three times one unit's structural and work difference. Operation and procurement check the same total. Replaced machinery remains retained when sophistication changes. This is an explicit scenario endowment, separate from constructing new factories: a normal new build starts with the application's base unit count and must buy its entire bill. No loose machinery is added to opening market stock.

## Verification and remaining work

Research and finite-deposit lifecycle tests now cover copper, aluminum and silicon through actual construction, market settlement and reload. A 20-day coordinated engine test constructs all three refineries and accepts buyer-funded supply contracts. Recorded production pays wages, inputs and electricity and records actual sales; contracts, financial receipts and installations survive a day-10 reload. The agreed contract prices and opening wealth are fixture inputs, not a profitability or equilibrium finding.

Shared checks cover all ten sizes, construction research and machinery gates, corporate ownership and payment, expansion shortages, grouped-unit machinery and work, procurement differences and all three opening eras. JavaFX checks verify generic discovery of the new applications. The repaired two-system economy probe remains part of the regression set.

Verification on JDK 27 passed 136 focused tests across 29 engine, control and frontend suites with no failures, errors or skips. Production coverage and physical settlement reports were regenerated. The two-system probe retains 59 production days and funded expansion to plant tier 2. The full repository suite was not run.

Further factory migrations, higher sophistication generations, specialized equipment families and economic balancing remain future work. Older development saves are not migrated.
