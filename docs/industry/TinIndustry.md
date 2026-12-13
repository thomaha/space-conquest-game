# Tin industry

## Scope and reference basis

Tin now has application-defined bulk extraction, gravity/magnetic concentration, concentrate smelting, crude-metal refining, lead-free solder manufacture, tinplate manufacture and four segregated recycling routes. The old direct 78%-Sn ore separation is replaced. Named capabilities, research, inputs, energy and size-scaled capital remain in [technology data](../../engine/src/main/resources/technologies.json), consumed by generic execution. No named tin behavior is added to Java.

The user's 100 t refined-tin figures are provisional game calibration. The [EPA tin process description](https://archive.epa.gov/epawaste/nonhaz/industrial/special/web/pdf/id4-tin.pdf) supports separating concentration, carbon/flux smelting and thermal or electrolytic refining. The [International Tin Association recycling overview](https://www.internationaltin.org/recycling/) distinguishes manufacturing scrap, solder, tinplate and other alloy streams and describes recovery as dependent on economic and technological conditions. Those sources support the route distinctions rather than certifying the game quantities below.

The supplied 145 t concentrate at 70% Sn contains 101.5 t tin and cannot yield 103 t crude tin. Likewise, 10,000 t ore at 1% Sn contains exactly 100 t tin before losses. The reference therefore uses **10,000 t ore at 1.2% Sn**, yielding **150 t concentrate at 70% Sn**, then **103 t crude equivalent** and **100 t refined metal**. The universal 99% recycling-energy saving is not adopted: clean scrap, sorted solder and dilute tinplate have separate bills.

## Ore and intermediate composition

| Material | Reference elemental composition | Role |
| --- | --- | --- |
| `tin_ore` | 1.2% Sn, 40% Si, 3% Fe, 55% O and 0.8% Mg | Bulk cassiterite-bearing rock |
| `tin_concentrate` | 70% Sn, 25% O, 1% Fe and 4% Si | Physical-separation reference |
| `crude_tin` | Sn-equivalent proxy | Distinct processing stage before refining |
| `refined_tin` | 100% Sn reference | Existing refined metal commodity |
| `tin_copper_solder` | 99.3% Sn and 0.7% Cu | Lead-free assembly solder |
| `tinplate` | 99.5% existing steel and 0.5% tin | Coated steel rather than pure tin |

The default ore assay is bulk rock rather than almost-pure cassiterite. Deposits retain actual richness and can be much richer or leaner, including offworld sources. The elemental reference does not resolve mineral phases, moisture, liberation size or separation suitability. See [Ore composition](OreComposition.md).

Concentration routes each feed element into actual concentrate and tailings. Lean feed cannot manufacture the reference concentrate grade. Smelting uses the resulting assay and only recovers tin that is physically present. Feed impurities remain in owned smelter residue; the crude metal's pure-Sn proxy does not certify real crude purity or electronics-grade qualification. Finishing retains a further tin loss.

Existing generic ore valuation follows the concentration and refinery chain, so richer tin feed receives a higher grade factor. No tin-specific pricing branch is added. Absolute tin prices, reagent treatment charges and net smelter returns remain uncalibrated. The opening-economy audit found local solder supply below its nameplate demand, but this alone does not justify changing tin prices: production was constrained by input availability and the global reference-price table also contained duplicate keys for limestone, oxygen and nitrogen that are now removed.

## Primary reference route

All new/recalibrated tin plants use a size-one baseline of 1,000 operating workers.

| Application | Daily feed | Declared products | Electricity |
| --- | --- | --- | ---: |
| `tin_ore_extraction` | Finite discovered local deposit | 500 t actual ore | 20 MWh |
| `tin_ore_concentration` | 10,000 t reference ore | 150 t concentrate and 9,850 t assayed tailings | 50 MWh |
| `tin_concentrate_smelting` | 150 t concentrate, 16 t coke, 10 t limestone and 5 t furnace quartz | 103 t crude equivalent, 37.333 t CO and 4.4 t CO2 | 400 MWh |
| `tin_refining` | 103 t crude equivalent | 100 t refined tin | 50 MWh |

Reference concentration transfers 105 t of the ore's 120 t Sn, or 87.5%. Smelting transfers 103 t and finishing yields 100 t. Overall ore-to-metal tin recovery is approximately 83.33%. The remaining 20 t tin stays in tailings, smelting residue or finishing residue rather than disappearing.

Reference retained material is 9,850 t concentration tailings, approximately **36.267 t smelter residue** and **3 t finishing residue**. CO and CO2 are retained declared outputs. The slag mass follows the actual inputs and gases rather than being forced to the supplied approximate 30 t estimate. No unpurchased atmospheric oxygen is credited.

Concentration through refining consumes **500 MWh** per 100 t refined tin. The electricity allowances include aggregate electrical process heat; coke is also a physical reducer/fuel input. Detailed heat partition, slag cleaning, dross retreatment, electrode wear and impurity refining are not independently simulated. Twenty reference mine units supply 10,000 t ore and add 400 MWh. Upstream coke, flux, power and transport add their own requirements.

Gravity separation's internal water circuit and reagent/consumable makeup still require calibration. No free purified-water output or unlimited dry-body water source is granted by this definition.

## Solder manufacture and consumers

`tin_copper_solder_manufacturing` combines **99.3 t refined tin and 0.7 t copper** into **100 t solder**, using **10 MWh** including aggregate heat. The grade is an illustrative lead-free Sn-Cu alloy. Silver-bearing and lead-bearing solders remain separate future definitions; the application does not grant flux chemistry, solder-joint geometry or electronics certification.

`consumer_goods_mfg` now incorporates 1 kg solder per 1,000 kg finished goods, replacing equal copper mass. The output contains **0.993 kg tin**. `luxury_goods_mfg` incorporates another 2 kg solder per 800 kg output alongside its 500 kg consumer-goods input. The finished luxury output therefore contains **2.4825 kg tin**, including the tin already present in that input. Both output compositions are recalculated from the actual assembly bills and their generation definitions require the solder application for operation.

This adds physical solder to aggregate assembled goods rather than representing full circuit-board fabrication. Existing consumer-factory workforce, capital and energy baselines are unchanged. Household goods retirement and arbitrary end-of-life circuit-board disassembly are not added by these changes.

The downstream recycling and tinplate plants also carry a 2 t solder allowance in their construction/control-equipment bills. The primary mining, concentration, smelting and refining chain and the solder producer itself are excluded, allowing the tin/solder chain to be built before solder is available. Their other structural materials and machinery still require existing suppliers or imports.

## Tinplate manufacture and recovery

`tinplate_manufacturing` purchases **99.5 t steel, 0.5 t tin and 0.1 t caustic makeup** per daily 100 t tinplate batch, using **10 MWh**. The caustic becomes retained spent material. Construction separately requires a **20 t tin working charge and 10 t caustic charge**; these are not duplicated as daily consumption. Geometry, coating quality, bath condition and electrical circulation remain aggregate proxies.

`tinplate_stripping` treats **1,000 t actual tinplate scrap and 2 t caustic makeup** per day. Reference outputs are **4.75 t tin and 980 t steel scrap** at **80 MWh**, with **17.25 t** owned residue. Reference tin recovery is 95% of the coating's 5 t tin. The separated substrate is steel scrap requiring the existing steel recycling chain, not free finished steel.

At this 0.5% coating and 95% recovery, producing 100 t tin requires approximately **21,053 t tinplate scrap**, not 110–130 t. Electricity would be approximately **1,684 MWh** before upstream inputs, alongside more than 20,000 t steel scrap recovery. Comparing this dilute coproduct route to clean tin remelting without crediting the recovered steel would be misleading. The stripping/electrowinning definition is a conserved net process rather than a detailed electrolyte model.

## Other secondary routes

| Application | Daily feed | Declared products | Electricity |
| --- | --- | --- | ---: |
| `tin_scrap_remelting` | 102 t clean segregated tin scrap | 100 t refined tin | 20 MWh |
| `tin_copper_solder_remelting` | 100 t sorted Sn-Cu solder scrap | 98 t conforming solder | 30 MWh |
| `tin_solder_refining` | 103 t sorted Sn-Cu solder scrap, 0.5 t HCl and 0.5 t caustic makeup | 100 t tin and 0.7 t copper | 120 MWh |

Clean remelting retains 2 t metal/contamination residue. Alloy remelting retains 2 t residue and keeps **97.314 t tin inside the 98 t solder output**, rather than granting that mass as pure metal. Selective solder refining retains **3.3 t residue**, including 2.279 t unrecovered tin, 0.021 t copper and spent chemical material.

The selective-refining chemical bills and heat are provisional net allowances rather than a complete acid/alkali purification circuit. Its feed is sorted high-tin alloy scrap. Whole circuit boards or consumer goods cannot substitute: their solder is diluted by other material and needs a separate researched dismantling and separation chain.

Against the 500 MWh primary-processing reference, clean remelting uses 96% less electricity and selective solder refining uses 76% less. These game comparisons exclude collection, transport and upstream supplies and are not claimed as universal real-world savings. Alloy remelting yields alloy rather than an identical pure-metal product. All routes require actual paid scrap and stop when stock is absent.

## Recurring local demand and collection

[Public material spending](../economy/PublicMaterialUse.md) now purchases solder in infrastructure, health and education baskets, tinplate in infrastructure and health, and a small refined-tin allowance in infrastructure. Retirement collects 90% of the installed reference assets into separate `tin_copper_solder_scrap`, `tinplate_scrap` and `tin_scrap` streams. Actual assay survives custody; uncollected material remains municipal waste.

Collection fractions are separate from process yields. For example, 90% collection and 98% alloy remelting retain 88.2% of the original solder mass in usable alloy. Repeated recycling still loses finite material and consumes money, labor, chemicals and electricity. Public service lives remain aggregate sector policy rather than solder-joint or coating-specific durability.

## Capital and common sizes

Each size-one tin plant requires 10,000 t steel, 200 t aluminum, 100 t copper and 5 t silicon. Processors additionally require 20 t glass, 20 t PE, 10 t PP and 10 t industrial rubber. Machinery, concrete, the solder allowances and installed tinplate charges are additional.

| Application | Installed machinery | Concrete |
| --- | ---: | ---: |
| Mine | 5,000 t | None |
| Concentrator | 15,000 t | 15,000 t |
| Smelter | 15,000 t | 15,000 t |
| Refiner | 10,000 t | 10,000 t |
| Solder works | 8,000 t | 8,000 t |
| Clean tin remelter | 6,000 t | 5,000 t |
| Solder remelter | 8,000 t | 6,000 t |
| Selective solder refinery | 10,000 t | 8,000 t |
| Tinplate line | 10,000 t | 10,000 t |
| Detinning plant | 12,000 t | 10,000 t |

Sizes 1 to 10 apply the common `1.9^(size - 1)` factor equally to capacity, crew, machinery, construction materials and work. Size-one construction requires 2,000,000 work and 1,000,000 cumulative expansion work. Shared construction uses 1,000 workers and retains 100 t tools. All new/recalibrated tin plants require gravity of at least 0.01 m/s2. Every bill belongs to the application that unlocks the plant.

## Opening supply and verification

The Contemporary Terran [opening profile](../../engine/src/main/resources/opening_industry.json) selects solder and tinplate works and derives mining, concentration, smelting, refining and existing upstream suppliers. Copper is now explicitly mapped to its refinery for solder production. Old tin extraction/refining assets are replaced. Deposits, initial stocks and operating funds remain finite. Recyclers receive no free scrap. This establishes the selected opening supply path rather than sustained profitability.

`TinIndustryTest` passed one focused check across ten tin applications and the two changed consumer bills: paid reference production, conservation, actual electricity, default/generation agreement, size-10 materials/equipment, installed bath charges, finite extraction, lean/rich assays, actual concentrate smelting, grade-dependent ore valuation, partial caustic supply, empty scrap streams, rejected direct ore refining, missing consumer solder, retained alloy tin, rejected whole-goods substitution and opening suppliers. Both municipal checks passed with separate tin, solder and tinplate collection assertions, conservation and current-format persistence. No full suite or long simulation ran.

Eight applications and eight materials are added, two tin applications are recalibrated and two consumer assembly bills/compositions are updated. Remaining work includes thermal/chemical calibration, concentration water and consumables, actual crude impurity partition, full circuit-board recovery, absolute prices, funding caps and profitability. Magnesium now has a separate [industry chain](MagnesiumIndustry.md); cobalt now has [integrated co-production and recovery](CobaltIndustry.md). See [Remaining factory work](FactoryRemainingWork.md).
