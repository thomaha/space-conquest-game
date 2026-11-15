# Copper industry

The [copper cost and demand review](../economy/CopperAndDemandReview.md) adds a provisional bulk-ore reference and records current working-capital and supplier-capacity constraints. The primary recipe and its conservation remain unchanged.

## Industrial routes

Copper now has separate application-defined mining, flotation, smelting, electro-refining, water recovery and scrap-refining stages. Each stage has a size-one reference crew of 1,000 workers, installed machinery, construction materials, work and electrical demand. Shared sizes 1 through 10 use `1.9^(size - 1)`. No named copper behavior was added to the execution code.

The primary process follows the sulfide-ore concentrating, smelting and refining distinction described by the [US EPA](https://www.epa.gov/radiation/tenorm-copper-mining-and-production-wastes) and [International Copper Association](https://copperalliance.org/wp-content/uploads/2023/05/ICA-LCI-GlobalSummary-202305-F.pdf). Those references establish process context, not the exact coefficients below. User-supplied quantities are illustrative calibration inputs rather than verified universal industry averages.

## Primary mass balance

At 1% copper, 10,000 tonnes ore contain only 100 tonnes copper before any losses. The supplied 350 tonnes of 30% concentrate would contain 105 tonnes copper, so it cannot be produced from that ore quantity without another copper input. The implemented chain instead uses provisional copper recoveries of 97% in flotation, 99% in smelting and 99% in electro-refining. Overall recovery is 95.0697%.

| Size-one stage | Daily principal input | Daily principal product |
| --- | --- | --- |
| Copper-ore mining | Finite discovered local copper deposit | About 10,518.598 tonnes 1% copper ore |
| Milling and flotation | Matching ore plus 3,500 tonnes water circulation | About 340.101 tonnes 30% concentrate |
| Smelting and converting | Concentrate plus flux and oxygen | About 102.548 tonnes 98.5% blister copper |
| Electro-refining | Matching blister copper | 100 tonnes refined copper cathode |

The reference ore commodity represents 1% Cu, 1% Fe, 2% S, 48% Si and 48% O. Each finite deposit records its own assay, selected reproducibly from the material's possible deposit compositions. That assay travels with the ore through stock, transport and processing. Recipe coefficients describe the process and recovery limits; actual feed composition determines product quantities, coproducts and residues. A richer source can therefore produce more copper and greater sale value from the same ore mass, while changing the amounts of gangue and trace elements sent to other streams. See [Ore composition](OreComposition.md). The reference concentrate is nominally about 30% Cu, 30% Fe and 30% S, with silicate and oxygen-bearing gangue. Blister copper retains the assay produced by smelting instead of being forced to a fixed impurity profile. The anode-slime reference combines an established average base-metal assay with Atlantic Copper's published normal Pt and Pd grades, so it is a composite game assay rather than a complete assay from one refinery. The existing pure `refined_copper` commodity remains an ideal cathode proxy.

Flotation retains about 10,528.497 tonnes wet tailings, including unrecovered copper, gangue, sulfides and 350 tonnes entrained water. Smelting retains about 194.190 tonnes copper-bearing oxide slag plus sulfur dioxide and carbon dioxide. Electro-refining routes trace silver, gold, selenium, tellurium, lead, platinum and palladium to anode slime while retaining iron-rich residue. The slime recovery application produces copper, silver, gold, selenium, tellurium, lead, platinum and palladium, with unrecovered elements retained in process residue.

## Anode slime and platinum group metals

The reference anode-slime profile uses 10 g/t Pt and 60 g/t Pd, the normal grades published by [Atlantic Copper](https://atlantic-copper.es/en/what-we-do/precious-metals/). Those values fall within the much wider Pt and Pd ranges compiled across more than 100 smelters in a [review of copper anode slime](https://www.mdpi.com/2227-9737/12/12/2686), which supports treating them as refinery-specific values rather than universal slime grades. The other slime constituents use the previously documented average profile.

PGM recovery uses 95.1% Pt and 97.1% Pd factors from a [copper anode-slime leaching study](https://www.ijmmm.org/index.php?a=show&c=index&catid=67&id=570&m=content). That study reports results for its tested pretreatment and leaching conditions; the game factors are process-specific reference assumptions, not guarantees across refineries. The blister-copper, slime and retained-residue assays balance those trace quantities through electro-refining and recovery.

## Staged slime pretreatment

The researchable `copper_anode_slime_decopperization` application adds an alternative first stage. It routes 91% of Cu, 100% of Ni, 89% of As and 65% of Te into a metal-bearing leach-values stream, leaving the rest of those elements and the other constituents in decopperized solids. These are extraction results from experimental pressure-leach condition 12, not universal plant yields; the study found that extraction responds to acid concentration, temperature and oxygen pressure, and Te response was not statistically conclusive. The model aggregates acid and water circulation. ([Seisko et al., 2016](https://doi.org/10.1051/e3sconf/20160801006))

For a 100-tonne batch of the composite PGM-bearing slime assay, the reference split is 26.131 tonnes of leach values and 73.869 tonnes of decopperized slime. The decopperized solids feed the downstream recovery application for silver, gold, selenium, tellurium, lead, platinum, palladium and remaining copper. The leach-values application recovers copper and cements tellurium as `copper_telluride`, while nickel and arsenic remain together as a metal-equivalent stream. Copper solvent extraction and electrowinning are conventional leach-solution routes, and copper telluride cementation is reported in copper-anode-slime processing. ([Canada base-metals refinery overview](https://www.canada.ca/en/environment-climate-change/services/canadian-environmental-protection-act-registry/publications/code-practice-base-metals-smelters/chapter-2.html), [copper anode-slime processing review](https://www.mdpi.com/2071-9737/18/12/6273))

The `copper_telluride_oxidative_leaching` application now models pressure alkaline leaching and tellurium-dioxide precipitation. Its 98% copper-oxide and 91% tellurium-dioxide recoveries follow a published experimental route; the study reported about 98% overall Cu recovery and 91% Te recovery. Oxygen is a stoichiometric donor proxy, and alkali, acid and process-water circulation are not inventoried. The size-one batch energy is a provisional 250 MWh. ([Xu et al., 2020](https://doi.org/10.1016/j.hydromet.2020.105436)) The first pressure-leach factory's 400 MWh batch energy is also a provisional game-balance value, not an energy figure reported by its study.

The `copper_anode_slime_nickel_arsenic_recovery` application models nickel recovery from the separated Ni-As values and arsenic stabilization as scorodite. Experimental work on scrap copper anode slime reports Cu, Ni and As leaching into a solution that can be treated by existing copper-electrolyte purification; separate scorodite research demonstrates arsenic precipitation from acidic sulfate solutions using iron and oxidation. The game's 98% nickel recovery, 99% arsenic capture, iron, water and oxygen requirements are provisional assay-based balance assumptions, not yields measured for this exact feed. The metal-equivalent feed omits electrolyte and acid circulation, and the process records those unit operations as one generic factory. ([integrated anode-slime separation study](https://www.sciencedirect.com/science/article/abs/pii/S1383586622009352), [atmospheric scorodite process study](https://www.sciencedirect.com/science/article/abs/pii/S0304386X08000686))

Smelting consumes 20 tonnes limestone and 15 tonnes silicate flux daily. Its 27.5 tonnes purchased oxygen are enrichment, not total oxygen: about 106.998 tonnes additional oxygen enter through the explicit atmospheric hot-blast source. Sulfur and iron oxidation need more oxygen than the supplied purchased-oxygen figure alone. The existing atmosphere availability check does not resolve oxygen concentration or pressure, and vacuum cannot supply that source. Matte conversion and anode preparation are included in the smelting stage.

## Water and energy

The 3,500 tonnes water figure is gross circulation. Flotation returns 3,150 tonnes as process water requiring actual treatment; 350 tonnes remain in wet tailings. The water-recovery application processes the returned water into usable water. Net fresh makeup is therefore 350 tonnes per fully supplied matched batch under the provisional 90% recovery assumption. A plant still needs its full initial circulating inventory and actual local recovery or replacement supply. Treatment does not grant water or recover the water retained in tailings.

Provisional electricity ratings per size-one day are 120 MWh for mining, 250 MWh for flotation, 200 MWh for smelting, 30 MWh for electro-refining and 3.15 MWh for water recovery. These are game-balance assumptions rather than a validated total-energy model. Frothers, binders, electrolyte circulation and replacement, heat recovery and trace treatment reagents are not yet separate material inventories. The numerical energy-saving claim of up to 85% has not been imposed as a verified route guarantee.

## Secondary route and physical recovery

Copper scrap refining consumes 103 tonnes segregated `copper_scrap` daily to produce 100 tonnes refined copper and 3 tonnes retained copper process residue, using a provisional 100 MWh. The scrap and residue are pure-copper proxies. The residue preserves unrecovered copper; it is not a modeled oxide dross, brass separation or mixed-electronics residue. Clean and contaminated scrap need further application definitions before their different recoveries can be represented faithfully.

The hull application's existing immutable recovery mapping now converts recovered `refined_copper` hardware into `copper_scrap`. Hardware condition and recovery fractions still apply, cargo retains its existing identity and the existing funded local salvage sale transfers actual goods. No scrap deposit, opening scrap reserve or recurring scrap grant was added. A recycling factory without supplied scrap cannot operate.

## Factory assets and opening scenario

Installed machinery is 15,000 tonnes for ore mining, 12,000 tonnes for flotation, 15,000 tonnes for smelting, 5,000 tonnes for electro-refining, 1,000 tonnes for water recovery and 4,000 tonnes for recycling. Each application owns its structural steel, aluminum, copper and silicon quantities. Size-one construction requires 2,000,000 work and cumulative expansion work is 1,000,000. Shared construction crews and reusable tools remain separate from installed production machinery.

The Contemporary industry Terran opening definition now includes primary copper refining and process-water recovery as roots. Supplier choices provision ore, concentrate, blister copper, flux, oxygen, water and additional power through the existing bounded planner. Legacy copper mine/refinery opening entries are replaced. No new factory-name branches were added to Java. Startup input buffers and deposits are finite scenario endowments. The planner conservatively provides gross water demand without subtracting recovered coproduct water from fresh-source nameplate capacity.

This is an opening industrial district, not a recalibration of the whole homeworld's consumer economy. Other scenarios, historical lifecycle fixtures, working-capital policy caps, market profitability, sustained waste handling and matching all household-driven demand remain separate work. Older development saves are not migrated.

## Focused verification

One `CopperIndustryScaleTest` run passed two checks. They cover elemental conservation for all six applications, finite ore depletion, full reference crews and size-scaled machinery, construction materials, production and electricity across all ten sizes. Standalone primary processing reaches 100 tonnes cathode with retained water and residues; secondary processing consumes real scrap and rejects substituting finished copper. The Contemporary scenario also starts with the new supplied stages and no free copper scrap. No full suite or long simulation was run.
