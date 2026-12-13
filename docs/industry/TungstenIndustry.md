# Tungsten powder, sintered parts and carbide recovery

## Scope and reference basis

Tungsten now has application-defined bulk extraction, gravity/flotation concentration, paid water recovery, alkaline digestion, APT crystallization/calcination, hydrogen reduction, pure-metal powder metallurgy, carbide manufacture and segregated recycling. Thirteen applications are added and two are recalibrated: `tungsten_ore_extraction` and `tungsten_refining`. The old direct ore-to-tungsten/iron/manganese shortcut is removed. Named processes, inputs, equipment and construction remain application data; no tungsten-specific Java execution branch is added.

The [USGS tungsten assessment](https://pubs.usgs.gov/publication/ofr20251032/full) distinguishes WO3 units from contained tungsten, approximately 79.3% of oxide mass. The [International Tungsten Industry Association process overview](https://www.itia.info/wp-content/uploads/2023/07/ITIA_Newsletter_2018_05.pdf) distinguishes APT, oxides, metal powder, carbide and manufactured first-use products. Its [recycling overview](https://www.itia.info/wp-content/uploads/2023/07/ITIA_Newsletter_2019_08.pdf) distinguishes direct zinc recovery from chemical recycling through APT and oxide/reduction routes. These support route identities rather than certifying the selected game quantities, energy allowances or equipment bills.

The resulting powder, solid tungsten parts and cobalt-bound carbide tools are separate commodities. Powder sintering is not a conventional metal-remelting recipe. Direct carbide recycling retains WC and cobalt together rather than yielding pure tungsten or pure cobalt.

## Corrected tungsten-unit accounting

Rounded molecular references use W184, O16, N14 and H1. WO3 therefore contains **79.3103% W**. A **150 t concentrate at 65% WO3 contains only 77.328 t W before losses**; it cannot yield 100 t tungsten metal. Likewise **126 t WO3 contains about 99.931 t W**, leaving no allowance for the stated metal yield plus process losses.

The reference instead uses **35,000 t ore at 0.45% WO3 equivalent**, containing approximately **124.914 t W**. Beneficiation yields **220 t concentrate at 65% WO3 equivalent**, containing approximately **113.414 t W**. Subsequent stages carry 110 t W in sodium tungstate, 108 t in APT and 107 t in oxide, then produce 100 t metal powder plus 7 t recoverable pure-W-equivalent scrap.

The existing `tungsten_ore` changes from 60% elemental W to bulk rock. Its reference contains approximately **0.356897% W, 2% Fe, 1% Mn, 1% Ca, 30% Si and the balance O**. A declared calcium-rich alternative has less Fe/Mn and more Ca at the same W grade. These represent wolframite/scheelite-bearing feed assays, not independently simulated mineral phases. Different assays retain their actual elements and may change concentrate grade and downstream yield.

`artisanal_tungsten_ore_extraction` feeds this same finite `tungsten_ore` market and the same beneficiation process. Its global reference is 75,000 miners extracting about 3.09 million tonnes/year of standard-assay ore, which yields approximately 10,000 tonnes/year contained W after the reference beneficiation recovery. The supplied worldwide ASM estimates are 50,000–100,000 miners and 8,000–12,000 tonnes contained W/year. These are provisional global capacity calibrations; actual local ore assays, deposits and market demand determine realized output. The artisanal and industrial routes must not be summed as independent fixed global production totals.

## Beneficiation and water custody

| Application | Reference inputs | Reference products | Electricity |
| --- | --- | --- | ---: |
| `tungsten_ore_extraction` | Finite discovered local deposit | 500 t actual ore | 20 MWh |
| `fatty_acid_collector_synthesis` | 12 t hydrocarbons and 1.44 t oxygen | 12 t collector and 1.44 t retained residue | 20 MWh |
| `tungsten_beneficiation` | 35,000 t ore, 30,000 t water and 12 t collector | 220 t concentrate, 27,000 t process water and 37,792 t retained wet tailings | 700 MWh |
| `tungsten_process_water_recovery` | 27,000 t process water | 26,730 t treated water and 270 t retained recovery residue | 270 MWh |

The collector is a conserved fatty-acid-type proxy rather than a specific certified flotation formulation. Concentrate is **65% WO3 equivalent plus declared Fe, Mn, Ca, Si and O gangue**. It is not 65% elemental tungsten.

Water starts as physical purchased inventory. Beneficiation returns process water to a separate stock, and a funded recovery plant treats it for reuse. No free water is created on dry bodies. The reference needs a **30,000 t initial charge**, with **3,270 t net replacement** after the stated recovery, excluding digestion/crystallization water. Returned water needs physical local procurement or transport and does not appear instantaneously inside the next batch.

The 37,792 t beneficiation residue includes unrecovered water and purchased reagent mass. Together with concentrate and process-water outputs it balances the 65,012 t total feed. It is not forced to equal the supplied dry-rock tailings estimate. Settling, dissolved impurities, slurry density, separation suitability and detailed treatment quality remain uncalibrated.

## Concentrate to APT and oxide

Caustic soda is **NaOH**; soda ash is **Na2CO3**. They are not interchangeable names or equal-mass substitutes. The implemented reference chooses a caustic-soda digestion circuit and separately purchases hydrochloric acid for subsequent purification/crystallization.

| Application | Inputs | Products | Electricity |
| --- | --- | --- | ---: |
| `tungsten_alkaline_digestion` | 220 t concentrate, 120 t NaOH and 200 t water | 175.761 t sodium tungstate and 364.239 t retained liquor/residue | 150 MWh |
| `apt_crystallization` | 175.761 t sodium tungstate, 35 t ammonia, 45 t HCl and 50 t water | 153.293 t APT and 152.467 t retained mother liquor/residue | 100 MWh |
| `apt_calcination` | 153.293 t APT | 134.913 t WO3, 8.315 t recovered ammonia, 8.804 t condensate and 1.261 t retained oxide-equivalent residue | 100 MWh |

APT uses the explicit tetrahydrate reference **(NH4)10[H2W12O42]·4H2O**, containing approximately 70.4531% W. Its calcination retains nitrogen/hydrogen in declared ammonia and water outputs. Iron, manganese, calcium, sodium, chloride and unrecovered tungsten remain in their actual owned residues rather than becoming free refined metals or disappearing.

The existing caustic-soda, industrial-ammonia and hydrogen-chloride suppliers provide physical inputs with their own costs and electricity. Recovered ammonia is a market stock requiring real delivery/procurement; no perfect free internal chemical loop is assumed. Condensate is an untreated molecular-water commodity rather than a direct usable-water grant.

The process references aggregate digestion, ion/solution purification, crystallization and calcination work. Individual mineral-phase reactions, extractants, filtration consumables, reagent recirculation and product impurity specifications remain unresolved. Retained chemical liquor does not establish environmental treatment or profitable disposal.

## Metal powder and solid parts

`tungsten_refining` consumes **134.913 t WO3 and 3.5 t hydrogen** to produce **100 t refined W powder**, **7 t pure-W-equivalent scrap**, **31.402 t process condensate** and **10.870 kg recovered hydrogen**, using **650 MWh**. Net hydrogen consumption is approximately 3.489 t. This is a chemical-charge reference, not the full circulating hydrogen inventory, gas pressure or furnace-flow rate.

Digestion through powder consumes **1,000 MWh**: 150 MWh digestion, 100 MWh crystallization, 100 MWh calcination and 650 MWh reduction. This excludes the 700 MWh beneficiation circuit, 270 MWh water recovery, mining and upstream reagent/hydrogen supply. Mining 35,000 t at the current 500 t/20 MWh baseline adds 1,400 MWh. The user's approximately 1,000 MWh is therefore not presented as the entire geological supply-chain requirement.

| Powder-metallurgy application | Feed | Products | Electricity |
| --- | --- | --- | ---: |
| `tungsten_powder_compaction` | 100 t W powder | 98 t green compacts and 2 t manufacturing scrap | 50 MWh |
| `tungsten_powder_sintering` | 98 t green compacts and 1 t hydrogen | 97 t solid parts, 1 t scrap, 0.95 t returned hydrogen and 0.05 t retained gas | 200 MWh |

The reference produces **97 t finished solid parts from 100 t powder**, retaining the other 3 t as scrap. Geometric shrinkage during densification does not delete mass. Press pressure, furnace temperatures, porosity, dimensional shrinkage and final density qualification are not separately simulated. The pure-W composition is an elemental reference rather than certification of 99.95% purity or an assumption that every W powder is a finished solid component.

## Carbide manufacture and finite zinc recycling

`tungsten_carbide_synthesis` combines **100 t W powder and 6.522 t carbon** into **106.522 t WC powder**, using **100 MWh**. `cemented_carbide_sintering` purchases **90 t WC, 10 t cobalt and 1 t hydrogen**, producing **100 t cobalt-bound tools**, **0.95 t returned hydrogen** and **0.05 t retained gas**, using **150 MWh**.

The hardmetal reference is **90% WC and 10% Co**: approximately **84.4898% W, 5.5102% C and 10% Co**. Thus 100 t tools is not 100 t tungsten. Cobalt is a required physical binder supplied through the existing copper/nickel co-production chains, not generated during toolmaking.

| Recovery application | Inputs | Products | Electricity |
| --- | --- | --- | ---: |
| `cemented_carbide_zinc_recycling` | 105 t sorted hardmetal scrap and 5 t zinc | 100 t reclaimed WC/Co powder, 4.9 t returned zinc and 5.1 t retained residue | 200 MWh |
| `reclaimed_carbide_sintering` | 100 t reclaimed powder and 1 t hydrogen | 98 t matching tools, 2 t matching scrap, 0.95 t returned hydrogen and 0.05 t retained gas | 100 MWh |
| `tungsten_scrap_oxidation` | 105 t sorted pure-W-equivalent scrap and 27.391 t oxygen | 132.391 t WO3 | 100 MWh |

Direct carbide recovery retains WC and Co together; it produces neither pure tungsten nor pure cobalt. Zinc is a circulating physical agent with a **5 t initial charge and 0.1 t makeup** at the reference. Retained residue contains 5 t of actual hardmetal constituents plus 0.1 t zinc, including W rather than pretending all losses are cobalt/carbon dross. Direct recycling avoids chemical reduction of WC, but resintering still purchases atmosphere gas and consumes power.

The 105 t scrap/100 t recovered-powder reference returns **84.490 t W contained in powder**, alongside carbon and cobalt. The downstream 98 t tool output contains approximately 82.8 t W. A universal 80% energy saving per 100 t W is not imposed across these unequal product grades and process boundaries. Chemical recycling of mixed carbide scrap through APT, contaminated/coated tools and specific binder grades remain additional work.

Pure-W scrap follows oxidation to oxide and the existing paid hydrogen-reduction plant instead of conventional remelting. Carbide scrap is rejected by that pure-W route. Infrastructure purchases solid tungsten parts and hardmetal tools through the existing paid material mechanism; finite retirement returns 80% of solid parts to W scrap and 85% of tools to matching carbide scrap. Manufacturing stages add finite scrap from their actual purchased feeds. No unlimited daily recovery supply is granted.

## Capital, resources and verification

All fifteen affected applications declare 1,000 size-one workers, construction materials/work and installed machine-tool equivalents, ranging from 5,000 t for collector supply to 30,000 t for beneficiation. Shared sizes 1 to 10 scale equipment, materials, construction work and capacity with `1.9^(size - 1)`. These are provisional installed-equipment equivalents rather than individually specified presses, autoclaves or sintering furnaces. Production capital does not require the tungsten it must bootstrap.

The Sol scenario declares finite undiscovered Earth tungsten ore. Geological data provides Fe/Mn-rich and calcium-rich reference assays; it does not grant refined metals simply because those elements occur in gangue. The bulk-ore change is current development data without old-save migration. Opening industry districts, water/chemical operating reserves, reagent and intermediate prices, detailed thermal balances and sustained profitability remain outstanding.

`TungstenIndustryTest` passed three focused checks across all fifteen applications. Checks cover catalog validity, paid reference output, elemental conservation, actual lean/rich feed, both deposit choices, paid water recovery, APT chemistry, separate powder/parts/carbide identity, finite scrap, zinc/energy limits, incompatible-carbide rejection, public recovery links and application-owned size scaling. No full suite or long economic simulation was run. Lithium now has a separate [chemical production and recovery chain](LithiumIndustry.md); see [Remaining factory work](FactoryRemainingWork.md).
