# Iron and steel factory development

## Implemented scope

`pyro_iron_smelting` and `alloy_steel` now define researchable generation 1 factories using the shared development model. Their existing production recipes, elemental balances, work, electricity and site constraints are retained. No additional sophistication generations or electronics thresholds have been invented.

| Application | Supporting levels for research, construction and production | Size-one installed machinery |
| --- | --- | --- |
| Iron smelting | Industrial production 1 | 200 kg metalworking equipment at capability level 0 or higher |
| Steel alloying | Industrial production 1 and iron smelting 1 | 100 kg metalworking equipment at capability level 0 or higher |

The machinery quantities are provisional application-owned coefficients. Both size-one structural bills retain 500 kg refined iron, 150 kg refined aluminum, 50 kg refined copper and 10 kg silicon. Machinery is additional to these bills. Each application declares 500 construction work and 200 cumulative expansion work at size one. Research alone supplies no physical assets.

## Construction and operation

Both applications offer sizes 1 through 10 under the shared `FactorySizing` policy: capacity, machinery, structural quantities and work scale by `1.5^(size - 1)`. Size expansion buys the positive difference and retains qualified installed tools. It also preserves captured equipment work ratings, skill and automation. Legacy capacity tier remains 1 after completion. Higher sophistication is unavailable until defined by an application.

Player construction, tile placement, explicit corporate construction and legacy expansion controls use the shared quote. The generation panel discovers both applications from data and exposes generation 1 and all ten sizes. Existing machinery stock requests use the selected size and subtract qualifying installed machinery for expansion.

Public investment previews now include the developed factory's actual machinery bill when checking combined construction and operating funds. Corporate investment already uses the shared developed quote. Missing tools block eligibility; missing structural inputs after queuing pause construction. Partial purchases and target equipment survive current-format save/load. Only completed construction installs the target assets. Unequipped factories cannot produce or use legacy tier expansion to bypass requirements, and recipe changes cannot grant a developed factory for free.

Generated opening factories receive explicit installed assets through `ScenarioFactoryAssets`. This scenario-only endowment reads the application's tool types, qualifications and quantities, preserves grouped parallel units and maps the former tier to a supported size. Every unit receives its full machinery bill. It is not used by construction commands and adds no loose tools to market stock. Opening application knowledge still follows the existing prerequisite ordering. Older development saves are not migrated. Copper, aluminum and silicon refineries now use the same model; see [Copper, aluminum and silicon factory development](NonferrousFactoryDevelopment.md).

## Verification and remaining work

`ProductionWorkLifecycleTest` follows paid research, machinery-funded public construction, mining, iron smelting and steel delivery through disk reload. `MetalFactoryDevelopmentTest` checks all ten sizes, independent knowledge and physical-stock gates, corporate ownership and payment, expansion differences, structural shortages and retained receipts after reload. `ScenarioFactoryAssetsTest` checks opening machinery and knowledge in all three starting eras. JavaFX checks verify the two applications appear through generic data-driven controls.

The initial migration passed 115 focused tests across 24 engine, control and frontend suites on JDK 27. Production coverage and physical settlement reports were regenerated. The previously failing wider `MultiSystemEconomyTest` is now repaired with persistent funded buyers, a physical solar shortfall and readiness checks for funded spare generation; see [Multi-system economy probe](MultiSystemEconomy.md). The full repository suite was not run.

The remaining factory catalog still uses its existing tier model until migrated. Further sophistication generations, specialized furnace equipment, advanced electronics requirements and economic balancing remain future work. The shared 1.5 growth factor remains provisional.
