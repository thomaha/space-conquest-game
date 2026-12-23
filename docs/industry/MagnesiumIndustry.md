# Magnesium industry

## Scope and reference basis

Magnesium now has application-defined dolomite calcination, Pidgeon reduction and finishing, rich-brine precipitation, chloride preparation, electrolysis, magnesite processing, alloy manufacture and segregated recycling. Thirteen applications are added and the existing `magnesium_refining` application is replaced. The existing finite magnesite extraction remains available. No magnesium-specific execution branch is added to Java.

The user's 100 t magnesium figures are provisional game calibration. The [EPA process description](https://archive.epa.gov/epawaste/nonhaz/industrial/special/web/pdf/part6.pdf) supports distinguishing silicothermic reduction from chloride electrolysis. The [USGS resource description](https://www.usgs.gov/publications/mineral-month-magnesium) identifies magnesite, dolomite and brines as sources and gives ordinary seawater approximately 0.13% Mg. These references support route identities rather than certifying the chosen quantities, costs or electricity allowances.

All figures below use tonnes and MWh. Local discovered deposits, purchased inputs, operating money, workers and electricity constrain actual production. Residues and gases remain physical owned outputs with elemental assays; their creation does not establish a profitable disposal or reuse market.

## Pidgeon reference route

| Application | Daily inputs | Reference products | Electricity |
| --- | --- | --- | ---: |
| `magnesium_dolomite_calcination` | 1,100 t existing dolomite | 573.913 t calcined dolomite and 526.087 t CO2 | 300 MWh |
| `ferrosilicon_75_blending` | 82.5 t metallurgical silicon and 27.5 t refined iron | 110 t FeSi75 | 80 MWh |
| `magnesium_refining` | 573.913 t calcined dolomite, 110 t FeSi75, 4 t fluorite, 500 t thermal coal and 1,218.939 t oxygen | 100 t refined Mg, 1,466.667 t CO2, 227.273 t water vapor and 612.913 t retained residue | 1,100 MWh |

Dolomite uses the existing simplified CaMg(CO3)2 elemental reference. Calcined dolomite contains 25% Mg. Reduction and finishing recover 100 t of the available 143.478 t Mg; the rest stays in residue with calcium, silicon, iron, fluorine and retained oxygen. Purchased fluorite is retained rather than disappearing as a free catalyst. A new finite fluorite extraction application supplies 500 t per reference day using 20 MWh.

The explicit oxygen purchase supplies thermal-coal combustion. No atmosphere is silently credited. Fuel ash remains in residue. Calcination plus reduction consume the requested **1,400 MWh per 100 t Mg**, alongside the physical coal. Upstream ferrosilicon, mining, oxygen production and transport add their own costs and energy. Electrical allowances and physical fuel are separate declared costs; detailed heat partition, retort life, vacuum performance and thermal efficiency remain uncalibrated.

The supplied 850 t slag is not forced into the balance: after carbonate CO2 and fuel exhaust, the selected solids yield approximately 613 t residue. Direct declared CO2 is approximately **1,992.754 t per 100 t Mg**, before upstream production. Consequently the supplied 2.2 t CO2 per tonne of primary magnesium is not adopted. No generic lifecycle emissions multiplier is added.

## Brine reference route

The new `magnesium_brine` is a **0.6% Mg rich chloride brine** containing 120 t Mg in 20,000 t feed. It is not ordinary seawater: the same amount of 0.13% Mg seawater contains only 26 t Mg before losses. Brine extraction consumes a finite discovered local deposit rather than granting unlimited water or magnesium on arbitrary bodies. The Sol scenario declares Earth's dolomite, magnesite, fluorite and rich-brine resources; shared geological seeding creates finite undiscovered deposits. Further interplanetary distributions remain uncalibrated.

| Application | Daily inputs | Reference products | Electricity |
| --- | --- | --- | ---: |
| `magnesium_brine_extraction` | Finite local deposit | 20,000 t rich brine | 20 MWh |
| `magnesium_lime_calcination` | 437.5 t limestone | 245 t lime and 192.5 t CO2 | 100 MWh |
| `magnesium_brine_precipitation` | 20,000 t brine, 245 t lime and 80 t purified water | 253.75 t magnesium hydroxide and 20,071.25 t retained spent liquor | 80 MWh |
| `magnesium_chloride_preparation` | 253.75 t hydroxide and 319.375 t HCl equivalent | 415.625 t anhydrous MgCl2 and 157.5 t process condensate | 200 MWh |
| `magnesium_chloride_electrolysis` | 415.625 t MgCl2 | 100 t Mg, 310.625 t chlorine and 5 t Mg-equivalent finishing residue | 1,200 MWh |

The route consumes **1,600 MWh per 100 t Mg**, including the listed brine extraction and lime calcination. Limestone is raised above the supplied range because the precipitation bill must physically supply enough lime. Hydroxide captures 105 t Mg and the final stage retains a 5 t Mg finishing loss. The other 15 t brine magnesium remains in spent liquor. Simplified elemental references preserve mass without resolving individual dissolved ions, moisture specifications or certified metal purity.

Process condensate is a distinct untreated stream and is not delivered as potable purified water. Existing water references use 11% H and 89% O; precipitation retains the small excess caused by that approximation. Chloride-stage condensate uses the molecular water reference.

Chlorine remains a physical market product. The existing `hydrogen_chloride_synthesis` application can consume **310.625 t chlorine plus 8.75 t hydrogen** to regenerate the **319.375 t HCl** charge. Hydrogen, synthesis electricity, facilities, initial acid inventory and transportation remain paid requirements. No automatic free internal acid loop or water purification is introduced.

## Existing magnesite feed

The existing `magnesium_ore_extraction` supplies its original finite magnesite reference. New `magnesium_magnesite_calcination` consumes 500 t ore to yield 233.333 t magnesia, 256.667 t CO2 and 10 t retained residue using 250 MWh. This respects the existing approximate 28% Mg ore assay.

`magnesia_chlorination` consumes 175 t magnesia and 319.375 t HCl to yield 415.625 t MgCl2 and 78.75 t process condensate using 200 MWh. The chloride feeds the shared electrolytic stage. This is an alternative feed route with its own upstream requirements; the brine route's 1,600 MWh total does not describe it.

## Consumers and finite recycling

`aluminum_magnesium_alloying` purchases 95 t refined aluminum and 5 t magnesium for 100 t of an illustrative 95/5 alloy using 30 MWh. This is a physical alloy commodity rather than a universal certified casting grade. Public infrastructure purchases both the alloy and a small pure-magnesium allowance. Existing finite asset retirement returns 80% into composition-matching segregated scrap; remaining elements stay in the public waste balance.

Current direct consumers use that alloy at these recipe rates:

| Application | Aluminum-magnesium alloy input | Magnesium contained | Output basis |
| --- | ---: | ---: | ---: |
| `consumer_goods_mfg` | 25 kg | 1.25 kg | 1,000 kg consumer goods |
| `machinery_manufacturing` | 9,000 kg | 450 kg | 250,000 kg machinery |
| `ship_structure_forming` | 300 kg | 15 kg | 1,000 kg formed structure |

The separate `aluminum_lithium_2195_alloying` line uses 4 kg of magnesium per 1,000 kg alloy. Titanium Kroll refining takes 115,000 kg magnesium per 101,000 kg sponge output and returns 14,000 kg, leaving 101,000 kg net magnesium use. These are recipe inputs and coproducts; opening throughput of each line determines actual use. Steel desulfurization remains in the aggregate resident demand allowance until sulfur and magnesium-bearing slag can be represented as conserved flows.

| Application | Feed | Product | Electricity |
| --- | --- | --- | ---: |
| `magnesium_scrap_remelting` | 105 t sorted pure-Mg-equivalent scrap | 100 t Mg and 5 t retained residue | 70 MWh |
| `aluminum_magnesium_remelting` | 105 t sorted 95/5 alloy scrap | 100 t matching alloy and 5 t retained residue | 70 MWh |

Alloy recycling retains the alloy identity and cannot recover its full mass as pure magnesium. Missing scrap stops production. The 70 MWh pure-metal remelt is the chosen 5% of the Pidgeon electrical allowance, not a universal lifecycle-energy or emissions guarantee. Mixed castings, coating removal, protective melt atmospheres, flux makeup and separation of other alloy grades remain future calibration.

## Capital and verification

Every affected application declares a size-one baseline of 1,000 workers, a construction material bill, physical construction work and its own installed machine-tool quantity. Installed machinery is 10,000 t for new extraction, 8,000 t for FeSi blending/alloying, 20,000 t for dolomite calcination/precipitation, 30,000 t for Pidgeon reduction, 15,000 t for lime, 25,000 t for chloride preparation, 40,000 t for electrolysis, 18,000 t for magnesite calcination and 6,000 t for remelting. Shared sizes 1 to 10 use `1.9^(size - 1)` for equipment, material, work and capacity. These are provisional installed-equipment equivalents rather than separately modeled retort or cell machinery families.

`MagnesiumIndustryTest` verifies all 14 affected application definitions, paid reference production, element conservation, finite deposits, electricity limits, scarce coal, missing scrap, richer and leaner calcined feed, pure versus alloy recovery, public recovery links and size-scaled capital. No full suite or long economic simulation is run for this work.

Opening magnesium districts are not added to scenario configuration. Existing 50,000-credit reserve caps, prices, sustained profitability, deposit distributions, startup bath inventories, phase-specific chemistry and heat/chemical circulation remain outstanding. The focused checks establish funded reference execution rather than a self-sustaining campaign economy. Cobalt now has [integrated co-production and recovery](CobaltIndustry.md). Titanium dioxide and metal now have [separate industrial routes](TitaniumIndustry.md). Pure chromium now has a separate [oxide/metal chain](ChromiumIndustry.md); see [Remaining factory work](FactoryRemainingWork.md).
