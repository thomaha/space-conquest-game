# Titanium dioxide and titanium metal

## Separate products with shared preparation

Titanium dioxide and titanium metal now have distinct commodities, processing routes, consumers and recycling. The chloride routes share ore preparation and purified TiCl4, then diverge:

- Oxidation produces bulk industrial TiO2 and returns chlorine. Pigment compounding purchases the oxide for white polypropylene.
- Magnesium reduction produces titanium sponge and MgCl2. Vacuum melting produces refined titanium for parts and alloys.

Neither refined metal nor packaged pigment is a mandatory intermediate for the other. The high-grade ore concentrate contains TiO2-equivalent titanium and oxygen but is not finished pigment. The [EPA chloride-process description](https://archive.epa.gov/epawaste/hazard/web/pdf/tio2-bd.pdf) supports converting rutile/high-grade ilmenite to TiCl4 before pigment oxidation. The [USGS recycling study](https://pubs.usgs.gov/circ/circ1196-Y/pdf/Circ1196-Y.pdf) describes Kroll reduction of TiCl4 with magnesium to sponge and MgCl2. These references support the stage distinctions, not the exact provisional game bills below.

Twelve applications are added and three existing applications are recalibrated: titanium mining, `titanium_refining` and titanium aluminide manufacture. Named behavior, construction bills, research and process capabilities remain application data. No titanium-specific execution branch is added to Java. The old direct ore-to-titanium/iron shortcut is removed.

## Ore and chemical preparation

The existing `titanium_ore` reference remains 30% Ti, 35% Fe and 35% O. New `rutile_concentrate` is 57% Ti, 38% O and 5% Fe, equivalent to 95% TiO2 plus an aggregate iron impurity. Actual lots preserve their elemental assays; these are not complete mineral-phase descriptions.

| Application | Daily inputs | Reference products | Electricity |
| --- | --- | --- | ---: |
| `titanium_ore_mining` | Finite discovered local deposit | 500 t actual ore | 20 MWh |
| `titanium_ore_beneficiation` | 400 t existing ore | 180 t high-grade concentrate and 220 t assayed tailings | 50 MWh |
| `titanium_chlorination` | 180 t concentrate, 50 t petroleum coke and 320 t chlorine | 403.75 t crude TiCl4 equivalent, 100 t CO, 15 t CO2 and 31.25 t retained residue | 400 MWh |
| `titanium_chloride_distillation` | 403.75 t crude TiCl4 equivalent | 399.792 t purified TiCl4 and 3.958 t retained reject | 100 MWh |

The 400 t ore contains 120 t Ti. Concentrate carries 102.6 t Ti, crude chloride carries 102 t and purified chloride carries 101 t. Iron, unrecovered titanium, coke and excess chlorine remain in owned tailings/rejects rather than yielding free refined iron. Chlorination conserves coke carbon in its declared exhaust and retained residue. Coke is a physical reducing input alongside the electrical process allowance.

Crude and purified TiCl4 use molecular Ti/Cl references to distinguish their process stages. Impurity volatility, separate iron chlorides, moisture, corrosion controls and distillation specifications are not individually simulated. In particular the pure-TiCl4 reference is a conserved processing proxy rather than certification of product purity.

## Kroll sponge, melting and regeneration

| Application | Daily inputs | Reference products | Electricity |
| --- | --- | --- | ---: |
| `argon_gas_extraction` | Finite declared argon deposit | 1 t argon | 2 MWh |
| `titanium_refining` | 399.792 t TiCl4, 115 t magnesium and 1 t argon | 101 t sponge, 399.792 t anhydrous MgCl2, 14 t recovered excess magnesium, 0.95 t recovered argon and 0.05 t retained argon | 300 MWh |
| `titanium_sponge_melting` | 101 t sponge | 100 t refined titanium and 1 t titanium scrap | 250 MWh |
| Existing `magnesium_chloride_electrolysis`, at the required fractional throughput | 399.792 t MgCl2 | 96.190 t Mg, 298.792 t chlorine and 4.810 t Mg-equivalent retained residue | 1,154.286 MWh |

Reduction consumes 101 t magnesium chemically and returns the remaining 14 t excess charge. The salt feeds the **existing** magnesium electrolysis application; the titanium chain does not invent another free recovery mechanism. Its inherited 95.238% magnesium recovery means that the next batch needs approximately **4.810 t makeup magnesium**. Relative to the chlorinator's gross 320 t charge, regenerated chlorine leaves approximately **21.208 t makeup chlorine**. Retained purification and chlorinator waste accounts for the chlorine not circulated back. The next reduction batch also needs 0.05 t makeup argon under this reference.

The requested approximately 2,200 MWh is represented by **2,204.286 MWh per 100 t metal**, from prepared concentrate through chlorination, purification, reduction, melting and MgCl2 electrolysis. Beneficiation adds 50 MWh; mining, gas extraction, makeup chemicals, electricity generation and transportation add their own requirements. This scope avoids counting gross magnesium and chlorine circulation as fresh primary production every batch.

These are physical market flows between automatically operating facilities. Startup still requires the full initial magnesium, chlorine and argon charges. Recovery needs installed equipment, power, workers and money and competes for actual local salt stock. No instantaneous internal teleportation or permanent perfect closed loop is added. Recovered argon and excess magnesium are physical outputs rather than credits that bypass input procurement.

Equipment work and aggregate electricity represent heating, separation and vacuum service. Detailed retort cycles, gas leakage, vacuum dynamics, melt contamination, electrodes and heat partition remain uncalibrated. No medical, aerospace or pressure-vessel qualification is inferred from the pure-metal reference.

## Titanium dioxide branch and consumers

`titanium_dioxide_oxidation` purchases **399.792 t purified TiCl4 and 67.333 t oxygen**, producing **166.667 t bulk industrial TiO2**, **298.792 t chlorine** and **1.667 t retained oxide residue**, using **200 MWh**. It consumes no magnesium and produces no refined titanium. A 100 t TiO2 batch is 60% of this reference throughput; the metal and oxide figures are not equal-mass products of the same feed.

`titanium_pigment_compounding` purchases **98 t polypropylene and 2 t TiO2** to make **100 t titanium-pigmented polypropylene** using **20 MWh**. The product contains titanium bound in oxide, not structural titanium metal. Infrastructure budgets purchase this grade and finite retirement returns 80% as matching segregated polymer scrap. Remelting **105 t** of this scrap yields **100 t matching polymer and 5 t retained residue** using **20 MWh**. Recycling the polymer does not yield pure titanium or free purified pigment.

This implements a bulk chloride-process oxide and one physical pigment consumer. Sulfate-route oxide manufacture, paint binders, paper, pigment milling/coatings, rutile/anatase selection, UV/cosmetic grades and consumer qualification remain separate work. No current global production percentages or fixed 94/6 allocation are encoded; actual local demand and supply govern the two branches.

## Structural consumers and sorted recycling

`titanium_parts_machining` consumes **110 t refined titanium**, producing **100 t finished parts and 10 t physical machining scrap** using **50 MWh**. Infrastructure purchases the parts and finite retirement returns 80% to titanium scrap. This provides industrial scrap from a paid physical producer rather than a daily unlimited swarf grant.

The existing `alloy_titanium_aluminide` now purchases **65 t Ti and 35 t Al** for **100 t alloy** using **150 MWh**, with industrial capital and staffing. Public militia material demand purchases this grade and finite retirement returns matching alloy scrap. Remelting **105 t** alloy scrap yields **100 t alloy and 5 t retained alloy residue**, using **450 MWh**. It cannot turn the alloy mass into pure titanium.

| Application | Daily inputs | Reference products | Electricity |
| --- | --- | --- | ---: |
| `titanium_scrap_preparation` | 108 t sorted pure-Ti-equivalent scrap | 105 t clean swarf and 3 t retained cleaning/screening residue | 50 MWh |
| `titanium_scrap_remelting` | 105 t clean swarf and 1.2 t explicit oxygen allowance | 100 t Ti, 3 t TiO2-equivalent dross and 3.2 t returned titanium scrap | 400 MWh |

The oxygen allowance represents aggregate surface-scale formation before vacuum melting, not oxygen furnace inerting or a free atmosphere. The reference is not a detailed surface chemistry or gas-control model. The full **108 t scrap plus 1.2 t oxygen** balances to metal, dross, returned scrap and preparation residue; the supplied 2–4 t dross does not account for all non-product mass by itself. No residue is deleted to force the desired 100 t product.

Preparation and remelting use **450 MWh**, approximately 79.6% below the stated primary chloride-to-metal electrical reference. Collection, transport, cleaning consumables and upstream oxygen production are outside this comparison. Pure-metal, alloy and pigmented-polymer recycling require their declared sorted input compositions; incompatible assayed scrap is rejected rather than silently separated into pure titanium. Mixed post-consumer scrap, detailed cleaning liquids and oxygen/nitrogen embrittlement remain future work.

## Capital, resources and verification

All fifteen affected applications declare 1,000 size-one workers, construction materials/work and installed machinery. Machine-tool equivalents range from 3,000 t for the small reference argon source to 30,000 t for Kroll reduction. They remain provisional equipment equivalents rather than individually modeled retorts or VAR furnaces. Shared sizes 1 to 10 scale materials, equipment, construction work and production with `1.9^(size - 1)`. Primary titanium construction bills do not require the titanium they are intended to bootstrap.

The Sol scenario declares finite undiscovered Earth titanium ore and argon sources. Existing offworld titanium resources remain; argon is not granted wherever titanium ore occurs. Local supplies or physical transport are still necessary. Opening industrial districts, detailed gas extraction, installed bath charges, operating-reserve caps and sustained profitability are not calibrated here.

`TitaniumIndustryTest` passed three focused checks across all fifteen affected applications and the reused magnesium regenerator. Checks cover funded reference output, elemental conservation, size-scaled capital, finite deposits, actual lean/rich ore, separate oxide/metal consumers, makeup chemistry, regeneration electricity, missing gas/feed/energy and rejection of incompatible alloy scrap. No full suite or long economic simulation was run. Pure chromium now has a separate [oxide/metal chain](ChromiumIndustry.md); see [Remaining factory work](FactoryRemainingWork.md).
