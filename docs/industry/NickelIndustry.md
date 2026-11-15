# Nickel industry

## Scope and reference basis

Nickel now has distinct laterite mining, RKEF ferronickel, HPAL mixed hydroxide, sulfate finishing, hydrogen reduction and segregated recycling applications. The previous direct 40%-Ni ore-to-nickel/iron/sulfur recipe is replaced. Named process behavior remains in [technology data](../../engine/src/main/resources/technologies.json), consumed by generic extraction and composition-aware refinery execution. See [Ore composition](OreComposition.md) and [Composition-aware refinery recovery](RefineryRecovery.md).

The user's supplied 100-tonne nickel benchmarks provide the reference ore, reagent and electricity allowances. These are provisional game calibration, not independently verified universal industrial averages. The [Nickel Institute's laterite smelting overview](https://nickelinstitute.org/en/blog/2024/august/nickel-industry-part-2-processing-nickel-laterites-and-smelting/) distinguishes saprolite smelting into iron-nickel alloys from limonite leaching. Its [HPAL overview](https://nickelinstitute.org/en/blog/2025/march/nickel-industry-part-3-processing-nickel-laterites-high-pressure-acid-leaching) describes mixed hydroxide or sulfide intermediates and further sulfate refining. Those sources support the route distinctions rather than certifying every game quantity below.

All daily reference plants use 1,000 operating workers at size one. The 100 t reference refers to **contained nickel**, not necessarily total product mass. Further finishing adds inputs and electricity. Product grades remain separate commodities.

## Ore and product composition

| Material | Reference composition by mass | Role |
| --- | --- | --- |
| `nickel_ore` | 1.5% Ni, 15% Fe, 12% Mg, 20% Si and 51.5% O | Saprolite RKEF feed |
| `nickel_limonite_ore` | 1.2% Ni, 0.1% Co, 35% Fe, 5% Si, 1% Mg and 57.7% O | HPAL feed |
| `ferronickel` | 20% Ni and 80% Fe | Stainless alloying addition |
| `nickel_mixed_hydroxide` | 40% Ni, 1% Co, 2% Mg, 53% O and 4% H | Wet MHP bulk proxy |
| `nickel_sulfate` | NiSO4 equivalent using relative masses 58.7:32:64 | Sulfate intermediate, separate from nickel metal |
| `nickel` | 100% Ni reference | Existing refined metal commodity |
| `austenitic_stainless_steel` | 70.92% Fe, 18% Cr, 10% Ni, 1% Mn and 0.08% C | New nickel-bearing steel grade |

The reference assays remain illustrative elemental compositions rather than resolved mineral phases. Both ores now also include a measured laterite profile from an XRF study: saprolite at 1.43% Ni and limonite at 1.61% Ni with distinct Fe, Mg, Co, Mn, Si, Al and Cr contents. The source does not report oxygen in its elemental table, so the model assigns the unreported remainder to oxygen to close the mass balance; this does not infer the real oxygen or water content. Actual discovered deposits retain their own composition and can be richer or leaner, including offworld sources. The default saprolite assay does not cap deposit richness. Composition-aware custody remains in use. Generic refinery valuation now includes declared reagents per unit of feed so an ore is not assigned zero recoverable product merely because the product requires an element supplied by acid or water. In particular, hydrogen-free limonite can have a positive MHP route value and richer limonite receives a higher grade factor. This remains gross recoverable-product valuation: absolute prices, reagent treatment charges and profitability are not calibrated here.

The existing `stainless_steel` remains a nickel-free ferritic grade. It is not silently converted into a nickel-bearing grade. Sulfide concentration and matte refining are separate future routes; laterite chemistry does not establish compatibility with arbitrary sulfide feed.

## RKEF route

| Daily input or output | Reference mass |
| --- | ---: |
| Saprolite feed | 8,000 t |
| Metallurgical coke | 600 t |
| Limestone | 150 t |
| Furnace quartz | 50 t |
| Ferronickel output | 500 t, containing 100 t Ni and 400 t Fe |
| Retained carbon monoxide | 1,400 t |
| Retained carbon dioxide | 66 t |
| Remaining owned residue | 6,834 t |
| Purchased electricity | 4,200 MWh |

Reference nickel recovery is 100/120, or approximately 83.33% of contained feed nickel. Actual feed assay limits the alloy yield and all unrecovered elements remain in owned residue. The carbon outputs use the declared feed compositions rather than an unbalanced fixed slag estimate. Coke is the combined fuel/reducer allowance; detailed kiln combustion, drying, furnace heat distribution and off-gas energy recovery remain aggregated. No extra unpurchased atmospheric oxygen or free recovered heat is credited.

`austenitic_stainless_steelmaking` consumes 50 t ferronickel per 100 t nickel-bearing steel, supplying 10 t Ni and 40 t Fe. Ferrochromium, ferromanganese and refined iron supply the remaining alloy constituents. Limestone and purchased oxygen support the declared net refining bill. Electricity including aggregate heat is 120 MWh per batch; excess carbon leaves as retained CO2. This is an illustrative grade rather than a certification of a specific stainless standard.

## HPAL and finishing

| Application | Daily feed | Declared product | Electricity |
| --- | --- | --- | ---: |
| `nickel_hpal_leaching` | 9,500 t limonite, 3,500 t acid, 3,000 t limestone and 2,000 t process steam | 250 t MHP containing 100 t Ni and 2.5 t Co, plus 1,320 t CO2 | 2,000 MWh |
| `nickel_sulfate_refining` | 250 t MHP and approximately 166.951 t acid | Approximately 263.543 t sulfate equivalent containing 100 t Ni | 300 MWh |
| `nickel_refining` | Approximately 263.543 t sulfate and 3.407 t purchased hydrogen | 100 t nickel plus approximately 166.951 t acid equivalent | 500 MWh |

HPAL reference nickel recovery into MHP is 100/114, approximately 87.72%. Cobalt is present in MHP and remains in owned finishing residue; no pure cobalt is granted without a defined recovery application. Finishing uses a net-process hydrogen-reduction proxy. It conserves elements but does not independently simulate purification circuits, pressure chemistry, hydration or battery-grade impurity certification. Nominal downstream nickel transfer is complete at the reference assay; actual contaminated feeds can reduce conforming output.

HPAL heat is a separate physical supply. `nickel_process_steam_generation` purchases 2,000 t purified water, 200 t thermal coal and approximately 487.576 t oxygen per day. It produces 2,000 t steam equivalent, approximately 586.667 t CO2 and 90.909 t combustion water vapor, retaining the remaining 10 t as residue. Auxiliary electricity is 40 MWh. Thermal coal is a provisional 5 TJ gross heat allowance at 25 MJ/kg. Steam pressure, efficiency, cooling, transport losses and heat decay are uncalibrated. Steam is a required industrial input rather than free heat.

The full HPAL-to-metal reference uses **2,840 MWh** including the steam supplier's auxiliary electricity, plus its coal heat. Mining and upstream acid, hydrogen and other suppliers add further energy. The user's 2,000 MWh HPAL figure is therefore retained for leaching/precipitation rather than presented as the entire finished-metal chain.

The HPAL application retains **16,430 t** of remaining input mass per reference batch after MHP and CO2 outputs. This includes water, neutralization products and gangue in one elemental residue inventory. It cannot be described as exactly 9,000 t dry tailings: distinguishing treated water, solids and dissolved salts requires further applications. No discharge route, environmental safety claim or free clean-water recovery is added. Retained storage is finite and can eventually stop production.

The finishing acid coproduct can enter ordinary funded local settlement and supply. It is not an automatic refund or an infinite chemical loop. The large HPAL acid consumption remains separate from this smaller finishing return.

## Recycling and recurring demand

`nickel_scrap_refining` consumes 103 t clean segregated nickel scrap for 100 t nickel output, retaining 3 t reference residue and using 800 MWh including aggregate heat. A 103 t load of 10%-Ni stainless scrap contains only 10.3 t nickel and cannot substitute for this feed.

`austenitic_stainless_remelting` instead consumes 100 t segregated nickel-bearing stainless scrap for 98 t conforming alloy at 80 MWh. Its 9.8 t nickel stays in the alloy and the remaining 0.2 t nickel stays in residue. Actual contamination limits recovery. Neither recycler receives free scrap.

[Public maintenance](../economy/PublicMaterialUse.md) now includes nickel metal in the infrastructure basket and the new stainless grade in health purchases. Half the previous 40-unit health basket allowance for ferritic stainless becomes nickel-bearing stainless. Retirement collects 90% of those assets into their distinct clean-nickel or nickel-bearing stainless scrap streams. Existing aggregate custody preserves actual assay and uncollected elements remain municipal waste.

## Capital and sizes

Every size-one plant declares 10,000 t steel, 200 t aluminum, 100 t copper and 5 t silicon. Processors additionally require 20 t glass, 20 t PE, 10 t PP and 10 t industrial rubber. Machinery, concrete and installed process charges are additional.

| Application | Installed machinery | Concrete |
| --- | ---: | ---: |
| Each ore mine | 5,000 t | None |
| RKEF smelter | 25,000 t | 20,000 t |
| Steam supplier | 8,000 t | 8,000 t |
| HPAL plant | 30,000 t | 25,000 t |
| Sulfate refinery | 15,000 t | 12,000 t |
| Hydrogen reduction | 18,000 t | 15,000 t |
| Clean nickel recycler | 10,000 t | 8,000 t |
| Nickel-bearing stainless works | 18,000 t | 15,000 t |
| Stainless remelter | 10,000 t | 8,000 t |
| Bulk surface-water utility | 5,000 t | 5,000 t |

HPAL additionally requires 500 t refined titanium for pressure/corrosion equipment, a 20,000 t initial water charge and 1,000 t installed acid charge. These are physical construction inputs, separate from daily chemical and steam consumption. Detailed circulation tanks and acid condition are not yet simulated. Titanium supply retains its older process calibration pending the remaining material work.

Sizes 1 to 10 use the common `1.9^(size - 1)` factor for capacity, crew, materials, machinery and work. Size-one construction work is 2,000,000 with 1,000,000 cumulative expansion work. Shared construction capability uses 1,000 workers and retains 100 t tools. All new/recalibrated plants require gravity of at least 0.01 m/s2. The complete bills and research prerequisites reside in applications rather than named Java factory branches.

## Opening supply and verification

The Contemporary Terran [opening profile](../../engine/src/main/resources/opening_industry.json) selects nickel-bearing stainless and derives saprolite mining, ferronickel and existing upstream suppliers. It replaces old nickel mining/refining assets. HPAL, sulfate and metal finishing have supplier mappings and researchable construction definitions but are not commissioned as opening roots: adding the full HPAL district exceeded the scenario's available working capital. Funding and prices must be calibrated before selecting it as another opening district. No treasury or planner limit was raised to bypass that failure.

The new `industrial_surface_water_treatment` application supplies 1,000 t/day from actual local surface liquid water, retaining the existing treatment rate of 0.4 kWh/t. It has a 1,000-worker baseline and the explicit capital bill above. The opening profile replaces small treatment units with this industrial supplier because the nickel expansion exceeded the planner's unit bound using one-tonne daily units. The small treatment application remains available. No dry-body water source is granted.

Opening assets are scenario endowments with finite deposits, supplies and funded accounts; they do not constitute ordinary construction or grant new colonies these plants. This opening selection establishes the ferronickel/stainless path, not a fully supplied pure-nickel economy.

`NickelIndustryTest` passed one focused check covering the eleven affected applications, reference paid production, elemental conservation, finite extraction, actual electricity, default/generation agreement, size-10 construction/equipment, lean and rich saprolite, missing or quarter steam, rejected direct ore refining, separate scrap identities and selected opening supplier availability. Both municipal checks passed, covering finite nickel/alloy scrap, conservation and current-format persistence. The existing copper custody/pricing check and iron/steel assay check also passed after the generic valuation change. No full suite, long simulation or campaign equilibrium result is claimed.

Absolute prices, operating-reserve caps, demand and profitability remain unbalanced. Mineral phases, thermal efficiency, continuous water/acid circuits, residue treatment and battery-grade qualification need further calibration. See [Remaining factory work](FactoryRemainingWork.md).
