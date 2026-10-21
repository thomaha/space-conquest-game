# Lead industry

## Scope and reference basis

Lead now has application-defined bulk mining, flotation, roasting, bullion smelting, refining, battery manufacture and separate secondary recovery. The former direct 85%-Pb ore separation is replaced. All named requirements and capabilities live in [technology data](../../engine/src/main/resources/technologies.json); execution uses generic sources, assay routing and refinery recovery. No lead-specific Java factory branch is added.

The user's 100 t refined-lead figures are provisional game calibration rather than verified universal averages. The [EPA primary-smelting process description](https://www3.epa.gov/ttnchie1/ap42/ch12/final/c12s06.pdf) supports the distinction between sintering, reduction and refining. [Battery Council International](https://batterycouncil.org/battery-facts-and-applications/essential-applications/lead-battery-recycling/) describes separating lead, electrolyte and plastic. Its reported U.S. battery collection/recycling rate is not a universal metallurgical yield and does not establish that 99% of every battery's lead is recovered.

Two supplied quantities require adjustment for conservation: 150 t concentrate at 65% Pb contains only 97.5 t Pb, and 3,000 t ore at 2.5% Pb contains only 75 t Pb. Neither can produce 100 t metal. The reference below uses 3,000 t ore at 4% Pb and 170 t concentrate at 65% Pb. Leaner sources retain their own assay and yield less lead for the same processing intake.

## Ore and intermediate custody

The `lead_ore` bulk reference contains 4% Pb, 1% Zn, 0.005% Ag, approximately 1.11068% S, 10% Fe, 20% Si, 55% O and the remaining approximately 8.88432% Mg. It represents galena-bearing rock, not almost-pure galena. Deposits can be richer or leaner, including offworld sources. Mineral phases and moisture are not independently resolved by these elemental percentages.

Reference concentrate contains 65% Pb, 2% Zn, 0.08% Ag, approximately 11.03292% S, 5% Fe, 4% Si and the remaining oxygen. Flotation uses elemental routing rather than demanding that every actual deposit supply the reference silver content. Its concentrate and 2,830 t tailings preserve their actual assays. Very low silver therefore does not block lead concentration or manufacture silver to match a fixed product grade.

Roasted `lead_calcine` is a PbO-equivalent commodity. Other feed constituents remain in owned roasting residue. `lead_bullion` is a crude lead-equivalent intermediate whose current elemental proxy is Pb. The proxy does not certify actual bullion purity: upstream impurities are retained in earlier residues and finishing retains a separate lead loss. Detailed impurity partition, drossing, silver and bismuth recovery remain uncalibrated.

Generic ore valuation now traverses both assay-routing and refinery stages when valuing recoverable feed elements. This allows raw ore to receive a positive value through concentrate, oxide, bullion and refined metal, with a higher grade factor for richer lead content. Existing path guards bound cyclic routes. This is recoverable-content valuation rather than a calibrated net smelter return; absolute prices, treatment charges and reagent costs remain separate work. See [Ore composition](OreComposition.md).

## Primary reference route

All daily reference plants have 1,000 operating workers at size one.

| Application | Daily feed | Declared products | Electricity |
| --- | --- | --- | ---: |
| `lead_ore_extraction` | Finite discovered local deposit | 500 t actual ore | 20 MWh |
| `lead_ore_flotation` | 3,000 t reference ore | 170 t concentrate and 2,830 t assayed tailings | 30 MWh |
| `lead_concentrate_roasting` | 170 t concentrate and 27.297 t purchased oxygen | 119.041 t PbO equivalent and 37.512 t SO2 | 25 MWh |
| `lead_bullion_smelting` | 119.041 t calcine, 14 t coke, 10 t limestone, 2 t iron ore and 7.926 t purchased oxygen | 105 t crude lead equivalent, 32.667 t CO and 4.4 t CO2 | 100 MWh |
| `lead_refining` | 105 t crude lead equivalent | 100 t refined lead | 20 MWh |

Concentration transfers 110.5 t of the ore's 120 t Pb, approximately 92.08%. The reference oxide stage retains that lead. Smelting transfers 105 t and finishing yields 100 t, giving approximately 83.33% overall ore-to-metal recovery. All unrecovered elements remain physical rather than being deleted.

Reference retained material is 2,830 t flotation tailings, approximately 40.744 t roasting residue, 10.9 t smelting residue and 5 t finishing residue. The roasting residue retains gangue, zinc and silver rather than awarding pure coproducts. The user's approximate 25 t slag figure is not forced onto these different stage balances. SO2, CO and CO2 are retained declared outputs, not automatically released or treated.

Total purchased oxygen is approximately **35.223 t**. The roasting allowance covers sulfide oxidation while retaining gangue oxygen; the smelter additionally purchases oxygen needed by its declared carbon gas outputs. This exceeds the supplied 15–20 t estimate rather than borrowing unpurchased atmospheric oxygen or losing elements. All sites use the purchased gas route at this scope.

Primary processing electricity totals **175 MWh** per 100 t metal. Six size-one mine units supply the reference 3,000 t ore and add 120 MWh. Upstream oxygen, coke, flux and power supply add their own requirements. Processing energy includes aggregate electrical heat allowances alongside the physical coke input; furnace thermal partition, heat recovery and process optimization remain provisional. Flotation water circulation and reagent makeup still need calibration and no free treated-water output is claimed.

## Battery manufacture and composition

`lead_dioxide_manufacturing` purchases 51 t lead and approximately 7.884 t oxygen to produce 58.884 t PbO2 equivalent using 20 MWh. `lead_acid_battery_manufacturing` then makes 170 t wet assemblies from:

| Input | Mass |
| --- | ---: |
| Refined lead metal | 51 t |
| PbO2 equivalent containing another 51 t Pb | 58.884 t |
| Polypropylene | 10.2 t |
| Sulfuric acid equivalent | 9.435 t |
| Purified water | 40.481 t |
| Total assembly | **170 t** |

Assembly uses another 20 MWh. This explicit reference contains **102 t elemental Pb**, or 60% of its wet mass, and 6% PP. Its oxide oxygen and water are additional physical constituents. The electrolyte is approximately 49.916 t with 18.902% acid equivalent. These are provisional bulk assembly assumptions, not a claim that a real car battery has this precise formulation. In particular, the user's approximate 60% lead-component fraction and 15% acid-liquid fraction are not simultaneously treated as 60% pure elemental Pb and 15% pure acid.

Electrode geometry, separators, antimony/tin additives, formation energy, charge-state chemistry and impurity certification remain uncalibrated. Batteries are manufactured material assets at this scope; no electrical capacity, grid storage behavior or free stored energy is added by producing them.

## Secondary reference route

| Application | Daily feed | Declared products | Electricity |
| --- | --- | --- | ---: |
| `lead_battery_dismantling` | 170 t actual spent whole batteries | 109.884 t plates/paste, 10.2 t PP scrap and 49.916 t electrolyte | 5 MWh |
| `secondary_lead_smelting` | 109.884 t plates/paste, 4 t coke and 6 t soda ash | 100 t lead, 9.333 t CO and 2.491 t CO2 | 40 MWh |
| `lead_battery_electrolyte_recovery` | 49.916 t electrolyte | 9.246 t acid equivalent and 38.457 t purified water | 2 MWh |
| `lead_scrap_remelting` | 102 t clean segregated metal scrap | 100 t lead | 10 MWh |

The secondary smelter recovers **100/102, approximately 98.04%**, of the whole-battery reference's contained Pb, retaining 2 t Pb within approximately 8.060 t total smelting residue. Remaining sodium, oxygen and impurities stay there. Electrolyte recovery retains approximately 2.213 t spent acid/water material. The plastic output is PP scrap requiring the existing [polymer recycling route](PolymersAndRubber.md), not a free virgin polymer product.

The 6 t soda ash is the secondary furnace's provisional flux allowance. It is not claimed to neutralize an entire battery acid inventory: the electrolyte is separated and treated in its own application. The 47 MWh combined dismantling, smelting and electrolyte electricity is approximately 73% below the 175 MWh primary processing reference. This comparison excludes upstream supplies, collection, transport and polymer reprocessing; coke and chemical bills remain physical.

Actual contamination limits conforming recovery. Whole batteries, separated plates and clean lead scrap are different feedstocks. Empty scrap markets stop production. No smelter receives an infinite battery stream and dismantling cannot manufacture pure lead or fresh acid without the later stages.

## Recurring demand and collection

[Public material spending](../economy/PublicMaterialUse.md) now includes battery assemblies in infrastructure and health baskets, plus small refined-lead allowances representing general shielding and other material uses. Sector retirement collects 95% of retired batteries as `spent_lead_acid_batteries` and 90% of retired lead metal as `lead_scrap`. These are provisional game collection fractions, separate from metallurgical recovery.

At reference composition, 95% collection followed by 98.04% Pb recovery returns approximately 93.14% of originally installed battery lead as metal; the balance remains uncollected waste or process residue. Actual municipal custody preserves assay and finite mass. Aggregate public service lives remain sector policy rather than battery-specific failure or replacement schedules.

## Capital and size scaling

Each size-one plant requires 10,000 t steel, 200 t aluminum, 100 t copper and 5 t silicon. Processors additionally require 20 t industrial glass, 20 t PE, 10 t PP and 10 t industrial rubber. Machinery and concrete are additional.

| Application | Installed machinery | Concrete |
| --- | ---: | ---: |
| Mine | 5,000 t | None |
| Flotation | 10,000 t | 10,000 t |
| Roasting | 10,000 t | 10,000 t |
| Bullion smelting | 12,000 t | 12,000 t |
| Refining | 10,000 t | 8,000 t |
| Active-material manufacture | 8,000 t | 8,000 t |
| Battery assembly | 10,000 t | 10,000 t |
| Dismantling | 8,000 t | 8,000 t |
| Electrolyte recovery | 6,000 t | 6,000 t |
| Secondary smelting | 10,000 t | 8,000 t |
| Clean scrap remelting | 6,000 t | 5,000 t |

Sizes 1 to 10 apply the common `1.9^(size - 1)` factor equally to capacity, crew, equipment, construction materials and work. Size-one construction requires 2,000,000 work and 1,000,000 cumulative expansion work. Shared construction uses 1,000 workers and retains 100 t tools. All affected plants require gravity of at least 0.01 m/s2. Research prerequisites and every bill belong to the unlocking application.

## Opening supply and verification

The Contemporary Terran [opening profile](../../engine/src/main/resources/opening_industry.json) selects battery manufacture and derives the primary lead, active-material, PP, acid, water, oxygen, coke, flux and power suppliers. Old lead mining/refining assets are replaced. Deposits, startup stocks and funded operating accounts remain finite. Recycling receives no free spent batteries. This is opening scenario configuration rather than proof of a profitable operating district.

`LeadIndustryTest` passed one focused check across all eleven affected applications: reference paid production, conservation, electricity, default/generation agreement, size-10 equipment and materials, finite extraction, lean/rich ore with very low silver, actual concentrate roasting, richness-dependent prices, partial soda supply, empty scrap streams, rejected direct ore refining and opening suppliers. Both municipal checks passed with finite battery/lead collection assertions and current-format persistence. The existing copper custody/pricing check and iron/steel assay check also passed after the generic valuation traversal change. No full suite or long simulation ran.

Nine new applications and ten new materials are added, with two existing lead applications recalibrated. Remaining work includes chemical/thermal calibration, finite flotation utility bills, actual bullion impurity partition, battery electrical capability, absolute prices, funding caps and sustained profitability. Tin is now covered in [Tin industry](TinIndustry.md). See [Remaining factory work](FactoryRemainingWork.md).
