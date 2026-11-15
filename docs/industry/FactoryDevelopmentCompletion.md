# Factory development completion

## Implemented scope

All 103 material-production and cultivation applications now declare their factory development in technology data. The remaining 64 applications have joined the 39 previously migrated applications. There are 113 generation-specific production recipes because machine-tool manufacturing retains its bootstrap generation 0 and researched levels 1 through 10. The ten grid power applications already use the same size and installed-equipment model.

The newly migrated applications comprise 21 extraction processes, 21 refinery or recovery processes and 20 other manufacturing processes. They include the remaining ores and metals, industrial gases, advanced alloys, electronics, fusion pellets, ammunition and advanced materials. Antimatter-cell manufacturing still produces empty containment hardware; it does not produce contained antimatter.

Forty-four additional legacy factory-backed production applications now have level-1 development definitions. These preserve each existing process recipe, construction-material bill and work quantity while adding the baseline installed metalworking-tool requirement. Their existing technology prerequisites are represented as research, construction and product requirements. Every construction material in every declared factory generation now has an assay-validated recovery route. Where a compatible route already existed it was reused; otherwise a material-specific route was added. This migration does not invent higher process generations or adjust yields. `managed_forestry` remains without a factory development definition because its production recipe has no factory infrastructure data.

The added recovery assumptions are provisional. They include 80% same-material recovery for containment-cell alloy and superconducting cuprates, 95% tungsten recovery as tungsten-powder scrap, and 90% timber and seedling recovery as wood chips, with the balance represented as residual material. Higher machine-tool grades recover as 90% steel scrap and 10% copper scrap at grade 1 and as 80% steel scrap, 10% copper scrap and 10% silicon at grades 2 through 10. These yields and scrap destinations are data that can be revised as the material processes are calibrated. Construction receipts record the actual material stock consumed. They use its exact recovery route when declared and may use the required material's route only when both material assays match; a different assay cannot silently inherit an incompatible recovery yield. Catalog validation checks every eligible grade substitute and requires an exact route whenever its assay differs from the required material.

## Application-owned requirements

Each migrated application explicitly defines its research, construction and product prerequisites plus its physical size-one construction bill. Existing prerequisite discoveries are retained, including its parent foundation. Required machine-tool quantities belong to the consuming application:

| Factory process | Size-one machinery | Minimum equipment level |
| --- | ---: | ---: |
| Deposit extraction | 200 kg metalworking tools | 0 |
| Refining, separation and manufacturing | 100 kg metalworking tools | 0 |

These are provisional baseline bills consistent with the earlier migrations. Advanced scientific prerequisites remain required even where the factory's first engineering generation is generation 1. More complex factories use higher levels of the same generic metalworking tools rather than separate specialist equipment. The machine-tool application now defines levels 1 through 10; higher sophistication generations for orbital processes and other factory applications remain to be defined.

Radiation-hardened semiconductor fabrication now uses 100 kg of level-1 metalworking tools as its generic construction-equipment placeholder. It does not add a dedicated equipment supply chain or a new manufactured equipment category.

The shared size range is 1 to 10. Materials, installed machinery, work and available production capacity scale by `1.9^(size - 1)`. Size 2 requires 1.9 times the size-one bill; size 3 requires 3.61 times. Expanding from size 1 to size 2 buys the additional 0.9 of the base bill. The provisional 200 kg extraction and 100 kg processing machinery bills therefore add 180 kg and 90 kg respectively; the separately calibrated machine-tool plants use their own larger application bills. Higher-qualified tools can satisfy the declared minimum through the existing generic equipment rules.

Daily construction progress records both the required-material totals and the actual resource IDs purchased to satisfy them. When the last work step completes, commissioning must use that updated project record so newly purchased material can receive its matching recovery receipt. Reusing the previous day's project snapshot can complete the factory while losing the final day's material-source record.

Each developed factory generation also carries its construction crew capability in application data. The shared baseline is 10 industrial workers, 100 rated work units per day and 50 kg of level-0 metalworking tools. This is reusable equipment for the construction crew; it is separate from the installed production machinery and material bill in the size definition. Applications can specify a different crew or equipment bill when their construction process warrants it.

Construction transfers purchased equipment into installed assets. Ordinary production does not consume those tools again. Installed machinery and expanded size survive current-format saves. Existing player commands, corporate construction, AI quotes, scenario commissioning and factory UI consume the application definitions.

Legacy minimum factory tiers are normalized to 1 in these definitions. Size now measures capacity independently of sophistication. The old per-tier capacity multiplier is disabled for migrated recipes so the shared size multiplier is applied once. Scientific prerequisites, per-batch material quantities, electricity, work, equipment ratings, recovery profiles, byproducts and source restrictions are retained.

## Focused verification

`FactoryDevelopmentCoverageTest` checks factory-backed development definitions, all ten size calculations for the migrated applications, positive production, proportional electricity, tool-grade substitution, research gates and persistence of a queued construction bill through save and reload. `EquipmentRecoveryCatalog` checks that each factory generation has recovery routes for every size-one construction material and that declared recovery profiles conserve the source assay. One production application remains without a factory development definition: `managed_forestry`, which has no factory infrastructure data.

A factory with no captured route for an embodied material cannot be decommissioned; those materials are not silently credited as recovered stock. Current factory construction definitions satisfy the recovery-route coverage rule.

The full repository suite and long simulation audits are outside this change's verification scope. Existing economic reports retain their stated historical assumptions; these changes do not establish profitability or balanced campaign access to every resource.
