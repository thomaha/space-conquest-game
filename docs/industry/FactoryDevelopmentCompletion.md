# Factory development completion

## Implemented scope

All 103 material-production and cultivation applications now declare their factory development in technology data. The remaining 64 applications have joined the 39 previously migrated applications. There are 105 generation-specific production recipes because machine-tool manufacturing retains its bootstrap generation 0 and researched generations 1 and 2. The eight grid power applications already use the same size and installed-equipment model.

The newly migrated applications comprise 21 extraction processes, 21 refinery or recovery processes and 20 other manufacturing processes. They include the remaining ores and metals, industrial gases, advanced alloys, electronics, fusion pellets, ammunition and advanced materials. Antimatter-cell manufacturing still produces empty containment hardware; it does not produce contained antimatter.

## Application-owned requirements

Each migrated application explicitly defines generation 1 research, construction and product prerequisites plus its physical size-one construction bill. Existing prerequisite discoveries are retained, including its parent foundation. Required machine-tool quantities belong to the consuming application:

| Factory process | Size-one machinery | Minimum equipment level |
| --- | ---: | ---: |
| Deposit extraction | 200 kg metalworking tools | 0 |
| Refining, separation and manufacturing | 100 kg metalworking tools | 0 |

These are provisional baseline bills consistent with the earlier migrations. Advanced scientific prerequisites remain required even where the factory's first engineering generation is generation 1. Specialized equipment families and additional sophistication generations require further application definitions.

The shared size range is 1 to 10. Materials, installed machinery, work and available production capacity scale by `1.9^(size - 1)`. Size 2 requires 1.9 times the size-one bill; size 3 requires 3.61 times. Expanding from size 1 to size 2 buys the additional 0.9 of the base bill. The provisional 200 kg extraction and 100 kg processing machinery bills therefore add 180 kg and 90 kg respectively; the separately calibrated machine-tool plants use their own larger application bills. Higher-qualified tools can satisfy the declared minimum through the existing generic equipment rules.

Construction transfers purchased equipment into installed assets. Ordinary production does not consume those tools again. Installed machinery and expanded size survive current-format saves. Existing player commands, corporate construction, AI quotes, scenario commissioning and factory UI consume the application definitions.

Legacy minimum factory tiers are normalized to 1 in these definitions. Size now measures capacity independently of sophistication. The old per-tier capacity multiplier is disabled for migrated recipes so the shared size multiplier is applied once. Scientific prerequisites, per-batch material quantities, electricity, work, equipment ratings, recovery profiles, byproducts and source restrictions are retained.

## Focused verification

Twelve focused tests pass across four classes covering development definitions, catalog material paths, physical factory-to-market settlement and construction lifecycle. `FactoryDevelopmentCoverageTest` checks definitions for all 101 applications, all ten sizes for the 62 migrated factories, positive production, proportional electricity, machinery shortfalls, research gates, paid construction, incremental expansion and disk reload. Construction tests use short project-processing steps rather than long economic simulations. The generation-0 machine-tool bootstrap remains exempt from installed tool requirements.

The full repository suite and long simulation audits are outside this change's verification scope. Existing economic reports retain their stated historical assumptions; these changes do not establish profitability or balanced campaign access to every resource.
