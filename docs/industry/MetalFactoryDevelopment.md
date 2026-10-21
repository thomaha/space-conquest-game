# Iron and steel factory development

## Implemented scope

`pyro_iron_smelting` and `alloy_steel` now implement blast-furnace pig iron and oxygen steelmaking. See [Integrated steelmaking](IntegratedSteelmaking.md) for the corrected coal, coke, flux, oxygen, slag and process-gas chain. They define researchable generation 1 factories using the shared development model. Their size-one plants now use 1,000 workers with industrial machinery, construction quantities, daily production and electricity ratings. The former direct graphite recipes are replaced by the conserved integrated route; research gates and gravity constraints are retained, with an additional atmospheric hot-blast source requirement. No additional sophistication generations or electronics thresholds have been added. Quantities are provisional game-balance assumptions rather than empirical plant estimates.

| Application | Supporting levels for research, construction and production | Size-one installed machinery |
| --- | --- | --- |
| Iron smelting | Industrial production 1 | 20,000 tonnes metalworking equipment at capability level 0 or higher |
| Steel alloying | Industrial production 1 and iron smelting 1 | 15,000 tonnes metalworking equipment at capability level 0 or higher |

All quantities belong to the unlocking application. Size-one requirements are:

| Quantity | Iron smelting | Steel alloying |
| --- | --- | --- |
| Operating workforce | 1,000 | 1,000 |
| Daily inputs | 1,370 tonnes ore, 585 tonnes coke, 240 tonnes limestone and atmospheric hot blast | About 998.958 tonnes pig iron, 125 tonnes recovered scrap, 30 tonnes limestone and purchased oxygen |
| Daily output | About 998.958 tonnes pig iron plus slag, CO and CO2 | 1,000 tonnes crude steel plus slag, oxide dust, CO and CO2 |
| Daily electricity | 2,400 MWh | 600 MWh |
| Structural refined iron | 30,000 tonnes | 20,000 tonnes |
| Structural refined aluminum | 500 tonnes | 300 tonnes |
| Structural refined copper | 500 tonnes | 300 tonnes |
| Structural silicon | 10 tonnes | 10 tonnes |
| Construction work | 3,000,000 | 2,000,000 |
| Cumulative expansion work | 1,500,000 | 1,000,000 |

Installed machinery is additional to structural materials. Both applications declare a shared 1,000-person construction crew with 100 tonnes of reusable tools and 10,000 work units daily, giving base new-build durations of 300 and 200 fully supplied crew-days respectively. Missing supplies and crew contention extend completion. Reusable construction tools are separate from installed production machinery. Research alone supplies no physical assets.

One fully staffed blast furnace supplies the pig iron required by one fully staffed steel plant of the same size. Pure refined iron now comes from the separate pig-iron refining application. Transport, procurement, power and paid operation still constrain actual production; this pairing is a capacity relationship, not a guarantee of daily delivery.

## Construction and operation

Both applications offer sizes 1 through 10 under the shared `FactorySizing` policy: capacity, machinery, structural quantities and work scale by `1.9^(size - 1)`. Size 10 supports 322,688 workers at full staffing. Size expansion buys the positive difference and retains qualified installed tools. It also preserves captured equipment work ratings, skill and automation. Legacy capacity tier remains 1 after completion. Higher sophistication is unavailable until defined by an application.

Player construction, tile placement, explicit corporate construction and legacy expansion controls use the shared quote. The generation panel discovers both applications from data and exposes generation 1 and all ten sizes. Existing machinery stock requests use the selected size and subtract qualifying installed machinery for expansion.

Public investment previews now include the developed factory's actual machinery bill when checking combined construction and operating funds. Corporate investment already uses the shared developed quote. Missing tools block eligibility; missing structural inputs after queuing pause construction. Partial purchases and target equipment survive current-format save/load. Only completed construction installs the target assets. Unequipped factories cannot produce or use legacy tier expansion to bypass requirements, and recipe changes cannot grant a developed factory for free.

Generated opening factories receive explicit installed assets through `ScenarioFactoryAssets`. This scenario-only endowment reads the application's tool types, qualifications and quantities, preserves grouped parallel units and maps the former tier to a supported size. Every unit receives its full machinery bill. It is not used by construction commands and adds no loose tools to market stock. Opening application knowledge still follows the existing prerequisite ordering. Older development saves are not migrated. Copper, aluminum and silicon refineries now use the same model; see [Copper, aluminum and silicon factory development](NonferrousFactoryDevelopment.md).

## Verification and remaining work

The earlier industrial calibration uses `MetalIndustrialScaleTest`; current route benchmarks, separate finishing and physical scrap are recorded in [Steelmaking routes](IntegratedSteelmaking.md): all ten sizes cover construction quotes, positive expansion differences, workforce, machinery, daily output, electricity and zero-paid-worker capacity. A standalone physical recipe execution passes one pig-iron batch into one oxygen-steelmaking batch, checks elemental conservation including atmospheric oxygen and rejects missing inputs or insufficient power. The corrected route also passes IntegratedSteelRouteTest; see its focused results in IntegratedSteelmaking.md. No full suite or long simulation is part of this change. Historical lifecycle results below predate this recalibration; they do not establish current economic balance or updated large-plant fixtures.

`ProductionWorkLifecycleTest` follows paid research, machinery-funded public construction, mining, iron smelting and steel delivery through disk reload. `MetalFactoryDevelopmentTest` checks all ten sizes, independent knowledge and physical-stock gates, corporate ownership and payment, expansion differences, structural shortages and retained receipts after reload. `ScenarioFactoryAssetsTest` checks opening machinery and knowledge in all three starting eras. JavaFX checks verify the two applications appear through generic data-driven controls.

The initial migration passed 115 focused tests across 24 engine, control and frontend suites on JDK 27. Production coverage and physical settlement reports were regenerated. The previously failing wider `MultiSystemEconomyTest` is now repaired with persistent funded buyers, a physical solar shortfall and readiness checks for funded spare generation; see [Multi-system economy probe](../economy/MultiSystemEconomy.md). The full repository suite was not run.

The remaining catalog already uses the shared development and size model, but most size-one baselines still need industrial calibration. Further sophistication generations, specialized furnace equipment, advanced electronics requirements and economic balancing remain future work. The shared 1.9 growth factor remains provisional.
