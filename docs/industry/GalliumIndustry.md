# Gallium co-production and recovery

Implemented reference scope on 20 October 2026: eight new applications and replacement of the old gallium refinery. The dedicated `gallium_bearing_ore_extraction` application and fictitious 1%-Ga ore commodity are removed. Optional alumina and zinc co-production routes now supply physical gallium-bearing streams. Existing baseline alumina and zinc facilities remain available. Shared factory execution is unchanged.

## Source basis and corrections

[USGS Mineral Commodity Summaries 2026](https://pubs.usgs.gov/periodicals/mcs2026/mcs2026.pdf) identifies bauxite processing as the predominant primary source, with zinc processing another source. It distinguishes new-scrap recovery from old-scrap recovery. Gallium-bearing minerals do exist; the commercial byproduct model does not require claiming that no gallium mineral exists.

The [NALCO ion-exchange study](https://icsoba.org/assets/files/publications/2022/Shorts/AA30S%20-%20Selective%20Extraction%20of%20Gallium%20from%20Bayer%20Liquor%20with%20Ion-Exchange%20Resin.pdf) reports bauxite concentrations of 20 to 80 ppm, accumulation in recycled Bayer liquor and partition into both solution and red mud. It supports an optional recovery circuit within the host refinery rather than an independent gallium mine.

At **50 ppm**, 400,000 t bauxite contains only **20 t Ga before losses**. Even at 80 ppm, 500,000 t contains only 40 t Ga. At ideal recovery, 100 t Ga therefore requires 1.25 to 3.333 million tonnes of bauxite across the user's 80 to 30 ppm range. Practical losses increase those values. Circulation can concentrate gallium but cannot increase its total inventory.

Likewise, 400 million litres at 100 mg/L contains 40 t Ga, while 600 million litres at 300 mg/L contains 180 t. Volume and concentration alone do not establish a guaranteed 100 t recovery. The game accounts for physical solution mass and actual assays rather than treating all circulated volume as newly mined feed. Solution density and gross hydraulic recirculation are not resolved.

The supplied **10,200 MWh per 100 t finished Ga** is retained as a provisional processing reference, not verified as a universal plant intensity. The same applies to reagent allowances, resin capacity and the split between process stages. Neither elemental composition nor a finishing application certifies 4N or 6N analytical purity.

## Host feeds and optional co-production

The existing bauxite and zinc-concentrate references now contain **50 ppm Ga**, displacing an equal mass of oxygen or sulfur. Baseline Bayer recovery still produces its existing alumina and water amounts; its water-recovery fraction is recalibrated for the changed trace assay. Trace gallium remains in its retained refinery residue. The existing zinc roaster retains trace Ga in its generic residue and its nominal sulfur-dioxide output changes from 66 t to 65.990 t per 100 t feed.

The new optional routes provide marketable recovery streams:

| Application | Paid feed per reference batch | Products | Electricity |
| --- | --- | --- | ---: |
| `bayer_gallium_co_recovery` | 450 t bauxite, 12 t caustic soda and 100 t water | 200 t alumina, 90 t water, 100 t exported Bayer side-stream and 172 t retained residue | 120 MWh |
| `zinc_gallium_co_recovery` | 160 t zinc concentrate, 80 t oxygen and 1 t sulfuric acid | 100 t zinc, 105.584 t SO2, 5 t gallium-bearing residue and 30.416 t retained residue | 550 MWh |

The Bayer feed contains 22.5 kg Ga. Its exported side-stream contains **15.75 kg Ga**, while 6.75 kg remains in host residue. The zinc feed contains 8 kg Ga, of which 6.4 kg enters the separately collected 5 t recovery residue. These are co-products of actual metal production, not additional outputs from a duplicated ore entitlement.

The integrated zinc application is an aggregate alternative to the existing roasting and electrowinning chain. It does not consume the same concentrate twice. Detailed zinc metallurgy, impurity partition and thermal calibration remain provisional.

## Gallium recovery and finishing

| Application | Feed | Products | Electricity |
| --- | --- | --- | ---: |
| `gallium_bayer_adsorption` | 800,000 t exported side-stream, 500 t sulfuric acid and 5 t resin makeup | 366.857 t gallium sulfate containing 120 t Ga, 799,880 t depleted return liquor, 5 t spent resin and 253.143 t retained reagent residue | 3,000 MWh |
| `gallium_refining` | 366.857 t gallium sulfate and 1,350 t caustic soda | 105 t primary Ga reference and 1,611.857 t retained residue | 6,000 MWh |
| `gallium_high_purity_refining` | 105 t primary Ga | 100 t refined Ga reference and 5 t segregated process scrap | 1,200 MWh |

The adsorption feed contains 126 t Ga. Of that, 120 t enters sulfate and 6 t remains in the return liquor. Electrowinning retains 15 t Ga with its other process residue; finishing separates a further 5 t into recoverable clean scrap. These losses cannot be removed from the mass balance by allocating host red mud to the aluminum producer. Some retained streams are liquids or sludge rather than dry solid slag.

One paid host batch supports only **12.5 kg finished Ga** through the complete primary sequence. At the nominal assay, 100 t finished Ga requires 8,000 host batches: **3.6 million tonnes of bauxite**, simultaneously producing **1.6 million tonnes of alumina**. The 10,200 MWh applies to the three gallium stages above and excludes host refining, resin manufacture and return-liquor treatment.

Exported and depleted liquors retain actual assays. Lower gallium grades reduce gallium recovery while alumina remains available. Ga-free bauxite cannot yield Ga merely because a material is labelled Bayer liquor. The sulfate feed is an aggregate stripping/conversion intermediate; acid speciation, selective neutralization and sodium gallate chemistry are not separately resolved.

## Installed resin and return liquor

`gallium_capture_resin_manufacturing` converts 10 t polypropylene, 1 t industrial ammonia and 1 t oxygen into 12 t functionalized-resin reference at 30 MWh. Its composition is a conserved industrial proxy rather than a validated chelating formulation.

The adsorption application owns **100 t installed resin** in its size-one construction bill. Its 5 t batch makeup is paid separately and produces a real spent-resin stream. Installed inventory is not consumed afresh every batch. Regeneration performance, fouling and spent-resin treatment remain future work.

`bayer_return_liquor_reconditioning` consumes 100 t depleted liquor and 20 MWh to recover 8 t caustic soda, 50 t water and 4.5 t alumina, retaining 37.5 t material as residue. Outputs re-enter the ordinary local markets. This provides paid physical recycling with losses rather than a cost-free perfect loop. It does not reconstruct a gallium-rich side-stream from depleted liquid or create fresh Ga.

## Zinc residue and clean scrap

`gallium_zinc_residue_recovery` consumes 1,000 t co-produced zinc residue, 100 t sulfuric acid and 100 t caustic soda at 200 MWh. It transfers 1.024 t Ga into gallium sulfate and retains the rest in residue. One actual 5 t zinc-host receipt therefore supplies only **5.12 kg Ga in sulfate**, before common electrowinning and finishing losses.

`gallium_clean_scrap_recovery` accepts 105 t segregated gallium process scrap to produce 100 t primary-Ga reference and 5 t retained residue at 100 MWh. A real 5 t finishing receipt supports only a partial recovery batch. This clean industrial scrap is distinct from mixed chips, LEDs or other end-of-life electronics. No universal 53 t waste per kg recovery factor or blanket statement that all gallium recycling is infeasible is encoded.

The existing radiation-hardened semiconductor application already consumes `refined_gallium`, so the recovered grade has a physical downstream consumer. Its electronics composition and end-of-life collection are not recalibrated here.

## Ownership, operation and opening supply

All nine new or replaced application definitions own their reference work, energy, size-one construction materials and typed machine-tool quantities. Shared sizes 1 to 10 use `1.9^(size - 1)` consistently. Local automatic procurement pays for inputs and power; no manual batch order, remote stock shortcut or gallium-specific Java branch was added.

The opening supplier map follows refined Ga through finishing, electrowinning, adsorption, Bayer co-production and the existing bauxite supplier. Resin also has a supplier. These mappings do not automatically add an opening gallium district or promise profitability at the very different host and recovery batch scales. The optional zinc route remains a separate investment choice.

## Verification and remaining work

Four `GalliumIndustryTest` checks pass. They cover catalog validation, reference receipts, elemental conservation, charged inputs and energy, common capital scaling, real host receipts through partial downstream batches, depleted-liquor recovery, zero and lean Ga assays, zinc co-products and finite clean scrap. The same focused run included `AluminumSiliconIndustryTest`: its chemistry checks pass after the water-fraction correction, but its opening-scenario check fails because existing thorium and rare-earth opening factories lack research prerequisites. That prerequisite failure was not repaired as part of this gallium change.

No full repository suite or long simulation was run. Earlier broader regression failures remain unresolved. Detailed Bayer circulation, purity qualification, gallate chemistry, resin lifetime, spent-resin recovery, end-of-life electronics and opening-economic calibration remain future work.
