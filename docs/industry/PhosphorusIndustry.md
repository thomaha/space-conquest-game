# Phosphorus chemicals and slag recovery

Implemented reference scope on 19 October 2026: twenty new applications, replacement of the direct `phosphorus_refining` shortcut and impurity-routing updates to three existing iron/steel applications. Wet-process acid, purified acid, elemental white phosphorus, red phosphorus, fertilizer phosphate and recovered slag fractions have separate material custody. Shared execution consumes application-defined recipes without phosphorus-specific Java branches.

## Product basis

The [EPA process description](https://www.epa.gov/sites/default/files/2020-11/documents/ap42_phs_1968.pdf) distinguishes sulfuric-acid digestion for fertilizer acid from furnace production of elemental phosphorus and subsequent thermal acid manufacture. Its [phosphoric-acid background document](https://www.epa.gov/sites/default/files/2020-09/documents/final_background_document_for_phosphoric_acid_section_8.9.pdf) discusses concentration and purity requirements. Wet acid does not become food-grade simply by being filtered. Market shares are not fixed production rules in the game.

The supplied 316 t acid figure is approximately the **pure H3PO4 equivalent**, not the mass of an unspecified acid solution. Using rounded atomic masses, 100 t P requires 316.129 t pure H3PO4. The reference wet solution is 50% H3PO4, so its physical output is **632.258 t solution containing 100 t P**. The purified solution is 85% H3PO4. Pure elemental phosphorus is a nonmetal and remains distinct from acid or oxide-equivalent accounting.

`phosphate_rock_concentrate` represents marketable rock at **32% P2O5 equivalent**, corresponding to **13.9718% elemental P**. It includes Ca, Si, Fe, F, oxygen and trace U/Ra. Actual deposit assays are retained, including a lean option. This is a marketable-rock reference rather than a complete run-of-mine beneficiation model.

## Wet acid and fertilizer

| Application | Reference feed | Products | Electricity |
| --- | --- | --- | ---: |
| `phosphate_rock_mining` | Finite discovered local deposit | 500 t marketable rock | 20 MWh |
| `wet_phosphoric_acid_production` | 770 t rock, 720 t sulfuric acid and 2,500 t water | 632.258 t wet acid, 1,180 t phosphogypsum, 19.453 t fluorosilicic-acid reference, 1,900 t process water and 258.289 t retained wet residue | 50 MWh |
| `phosphate_process_water_recovery` | 1,900 t process water | 1,881 t purified-water reference and 19 t residue | 19 MWh |
| `phosphoric_acid_purification` | 632.258 t wet acid, 100 t water, 5 t hydrocarbon solvent and 2 t carbon | 353.321 t 85% acid containing 95 t P and 385.937 t retained residue | 100 MWh |
| `phosphate_fertilizer_granulation` | 632.258 t wet acid and 320 t lime | 527.778 t existing phosphate fertilizer feed containing 95 t P and 424.480 t residue | 50 MWh |

The 770 t rock reference contains 107.583 t P before processing losses. Lean rock reduces recovered acid phosphorus rather than manufacturing the nominal 100 t. Water recovery requires its own funded process. Gypsum, dissolved salts, purchased water and retained impurities remain physical mass; a dry-rock waste estimate cannot describe this entire wet balance.

The existing `phosphates` commodity retains its 18% P nutrient proxy and existing agricultural consumers. Acid-derived fertilizer and recovered-slag fertilizer supply this same declared grade. Existing direct mineral-phosphate mining remains a legacy supplier, so this change does not establish the global dominance of wet-acid fertilizer or recalibrate every farming bill.

Phosphogypsum is separate from ordinary `gypsum`. The reference captures **73.15 kg U and 0.7623 g Ra** in its phosphogypsum; uncaptured trace material stays in the other residue. These are provisional elemental quantities rather than isotope activities. The [EPA phosphogypsum overview](https://www.epa.gov/radiation/phosphogypsum) describes the actual radionuclide and engineered-stack issues. The game retains assayed waste but does not yet simulate decay, radon, exposure, stacks or approved disposal. Pure-product routing retains unaccepted impurities in residue rather than granting certified food or agricultural purity.

## Elemental phosphorus

`phosphorus_refining` now consumes **810 t marketable rock, 280 t prepared silica sand, 140 t coke, 5 t manufactured graphite electrodes and 100 t water**. At **1,400 MWh**, it produces:

- 100 t technical white phosphorus.
- 40 t ferrophosphorus containing 30 t Fe and 10 t P.
- 650 t calcium-silicate slag reference.
- 225.806 t carbon monoxide.
- 95 t process containment water.
- 224.194 t retained residue.

The feed contains 113.172 t P, allowing 100 t white phosphorus, 10 t P in ferrophosphorus and retained losses. The supplied 750 t slag quantity is not imposed: with this ore and silica bill, separate declared products plus retained residue preserve every element. Carbon monoxide is a physical gas output rather than an automatic energy refund. The [EPA elemental-phosphorus report](https://archive.epa.gov/epawaste/nonhaz/industrial/special/web/pdf/part5.pdf) describes furnace reduction, vapor condensation and CO production.

| Finishing application | Feed | Product | Electricity |
| --- | --- | --- | ---: |
| `white_phosphorus_finishing` | 100 t white phosphorus | 99 t existing technical elemental reagent and 1 t retained P residue | 20 MWh |
| `red_phosphorus_conversion` | 100 t white phosphorus | 98 t red phosphorus and 2 t retained P residue | 100 MWh |
| `thermal_phosphoric_acid_production` | 100 t white phosphorus, 129.032 t oxygen and 200 t water | 371.917 t 85% acid containing 100 t P and 57.116 t residue | 50 MWh |

The existing rare-earth extractant application continues to consume `refined_phosphorus`, now supplied through thermal production and explicit finishing. White/red handling applications include 250 t water in their size-one construction bills and condensation water is purchased during production. This records physical installed materials rather than an active water-cover safety model. Ignition, inert gas, furnace continuity, condensation heat, allotrope kinetics and containment integrity remain unresolved. Black phosphorus and certified semiconductor dopant production remain future work. Red phosphorus has a separate product but no dedicated new downstream consumer in this change.

The 1,400 MWh furnace figure excludes rock extraction, upstream silica, coke, electrode manufacture, water, construction and later finishing. It is not the total supply-chain energy footprint.

## Actual phosphorus through steelmaking

The standard `iron_ore`, `pig_iron` and `steelmaking_slag` reference compositions remain unchanged. In particular, untracked standard slag contains **no P or Fe**. A new iron-ore deposit assay contains 69.5% Fe, 0.2% P, 0.3% Si and 30% O.

Application-defined blast-furnace recovery routes 95% of actual ore P to assayed hot metal and leaves 5% in ironmaking slag. Hot metal is no longer forced back to the P-free reference grade. Existing oxygen steelmaking and electric-arc steelmaking route actual incoming P into their assayed steelmaking slag, while conforming crude steel retains its declared grade. The standard recipes keep their previous reference throughput and outputs.

This tracks elemental custody. It does not resolve every oxidation state, calcium-silicate crystal, oxygen-potential requirement, steel grade or residual-phosphorus tolerance. The existing coarse steel chemistry and detailed dephosphorization heat/flux balance remain calibration gaps.

## Slag recovery alternatives

Slag recovery templates use a **specified actual lot containing 3% P2O5 equivalent, 30% Ca, 17% Fe, 10% Si and balancing oxygen**. One thousand tonnes contains **13.099 t P**, not 30 t P. This richer calibration differs from the canonical P-free slag. Runtime recovery always uses actual owned lots. A P-free lot cannot grant a phosphate product merely because the nominal template lists one, and Fe-free slag cannot grant recovered iron.

| Application | Rich-lot reference | Products | Electricity |
| --- | --- | --- | ---: |
| `steel_slag_phase_sorting` | 1,000 t slag | 200 t P-rich fraction, 350 t iron-rich fraction and 450 t retained residue | 100 MWh |
| `steel_slag_selective_leaching` | 1,000 t slag, 150 t HCl and 500 t water | 400 t leachate containing 10.937 t P and 1,250 t retained residue including all 170 t Fe | 80 MWh |
| `steel_slag_phosphate_precipitation` | 400 t reference leachate and 60 t hydrated lime | 51.952 t calcium phosphate containing 10.390 t P and 408.048 t residue | 30 MWh |
| `steel_slag_selective_iron_reduction` | 1,000 t slag, 100 t coke and 50 t lime | 153 t iron, 76.5 t CO, 800 t phosphate-bearing reduced slag and 120.5 t residue | 500 MWh |
| `slag_iron_fraction_reduction` | 350 t sorted iron-rich fraction and 40 t coke | 125 t iron, 62.5 t CO and 202.5 t residue | 300 MWh |

The supplied **83.5%** is used as a provisional reference leaching factor; subsequent precipitation recovers 95% of leached P, giving **79.325% overall** for that reference. The [selective-leaching study](https://www.sciencedirect.com/science/article/pii/S0304386X19300908) supports the separate leaching/precipitation route, not a universal recovery guarantee. Actual grade, reagent availability and conforming-product constraints remain authoritative.

The sorted fraction retains 95% of feed P and 10% of feed Fe. Its iron-rich co-product contains 80% of feed Fe. Separate acid-leaching applications can treat the sorted phosphate fraction or the selectively reduced slag, producing the same actual-assay leachate intermediate. They consume their own acid, water and, for the sorted feed, lime. Fractions, unrecovered Fe/P and gangue remain in custody.

Selective carbothermal recovery is calibrated to recover iron while retaining oxidized phosphate in a separate slag fraction. It does not claim that fully reduced phosphorus is automatically trapped by lime. The [high-temperature reduction study](https://www.jstage.jst.go.jp/article/tetsutohagane/97/8/97_8_416/_article/-char/en) illustrates condition-dependent Fe/P reduction. Furnace temperature, basicity, gas-phase phosphorus and metal/slag equilibrium are not simulated, so the process numbers remain a reference rather than an industrial design guarantee.

`ferrophosphorus_oxidative_recovery` separately treats 40 t furnace ferrophosphorus with 30 t lime and 20 t oxygen, yielding 28.5 t iron, 45 t calcium phosphate containing 9 t P and 16.5 t residue at 60 MWh. `recovered_phosphate_acidulation` converts 100 t calcium phosphate with 100 t sulfuric acid and 200 t water into wet acid containing 19 t P, 160 t gypsum, 50 t process water and retained residue at 30 MWh. This closes a physical route back into the acid/fertilizer chain without treating phosphate as elemental phosphorus.

## Soil amendment and aggregate

`thomas_slag_grinding` yields 198 t actual-assay soil amendment and 2 t residue from 200 t sorted phosphate fraction at 10 MWh. This concentrated slag is not interchangeable by mass with the 18% P farm commodity. `slag_fertilizer_blending` consumes 100 t amendment, 20 t wet acid and 10 t water to produce 50 t conforming farm phosphate plus 80 t residue at 20 MWh. Purchased acid also contributes real P, so the output is not credited entirely to recycled slag.

`steel_slag_aggregate_aging` consumes 1,000 t slag and 50 MWh loading/crushing work, holding 950 t aggregate and 50 t residue for **90 days** through the existing saved residence mechanism. Output retains actual assays. Public infrastructure has a small aggregate purchase entry. The delay does not certify weathering, volume stability, leachability, radionuclide content or suitability for a particular construction use. No direct substitution into concrete, clinker or blast-furnace flux is granted.

## Construction and focused verification

All twenty-one phosphorus/recovery process applications own their size-one machinery, construction materials, work and supporting research. Sizes 1 to 10 use the shared `1.9^(size - 1)` policy. Operation remains automatic and body-local with paid inputs, finite discovered deposits and power constraints. The rare-earth and cultivation consumers retain their existing product compositions. Opening districts, reserve caps, detailed chemistry, process control, certified end uses and sustained economic calibration remain outstanding.

The focused command `mvn -q -pl engine -Dtest=PhosphorusIndustryTest,IntegratedSteelRouteTest,IronSteelAssayTest test` passed **six checks** on JDK 27. They cover the twenty-one process definitions, application-owned scaling, conserved elemental flows, solution strength, U/Ra custody, lean ore, missing chemicals/power, coke limits, finite local geology, real ore-to-hot-metal-to-slag P, P-free slag, actual recovery and unchanged standard iron/steel operation.

The integrated check exposed a null byproduct in the older compatibility projection when a declared residue had no output. `FactoryDefinition.refinement` now skips absent output entries, allowing that check to pass. No full suite or long simulation was run. The fourteen broader failures previously recorded in [Lithium industry](LithiumIndustry.md) were not rerun and remain unresolved.
