# Rare-earth separation and yttrium

Retained radioactive-bearing sludge now has optional paid thorium recovery routes. Monazite acid and alkaline co-recovery also supply mixed feed to the existing separation chain. See [Thorium co-recovery and oxide preparation](ThoriumIndustry.md).

Implemented reference scope on 19 October 2026: twenty-four new applications and five recalibrated applications separate bulk phosphate ores, mixed sulfate intermediates, individual oxides, individual metals and magnet products. Shared execution reads application data; no rare-earth-specific Java behavior was added. Quantities below use tonnes and rounded atomic masses.

## Route basis and corrections

The [USGS deposit review](https://pubs.usgs.gov/publication/cir1454) distinguishes carbonatites, phosphate minerals, monazite/xenotime placers and ion-adsorption deposits. The [USGS processing discussion](https://pubs.usgs.gov/sir/2010/5220/pdf/SIR2010-5220.pdf) emphasizes deposit-specific treatment. The implemented references are light rare-earth phosphate ore and yttrium-rich phosphate ore. Separate bastnaesite, ion-adsorption clay and other rare-earth routes remain outside this change.

Not every rare-earth deposit contains the same thorium or uranium concentration. Actual feed assays control captured elements and retained residue. Neither radioactivity nor a fixed five-tonne radioactive-waste allowance is generated independently of ore composition.

The supplied figures mix metal, oxide and salt bases. One hundred tonnes of mixed metals needs more than 115 t of mixed chlorides, and the oxide requirement depends on the element mix. Here the light reference produces **100 t separate metals** from **105 t contained metals in 125.484 t separated oxides**. Its mixed sulfate intermediate is **248.117 t containing 120 t rare-earth metals**. These are successive stages, not extra metal output.

The model represents La, Ce, Nd, Pr, Dy and Y. It does not represent the complete distribution of all seventeen rare-earth elements or certify 99.999% purity. Named separated oxides are process grades. Aggregate energy, recovery, machinery and chemical quantities remain provisional game calibration.

## Mining and concentration

Both `neodymium_ore_extraction` and `yttrium_ore_mining` now extract 500 t bulk ore from finite discovered local deposits at 20 MWh. Their old rich-ore references are replaced. Earth has both resource types available for discovery rather than opening stock grants.

| Reference | La | Ce | Nd | Pr | Dy | Y | Th | U |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Light ore, mass percent | 0.42 | 0.42 | 0.35 | 0.07 | 0.028 | 0.112 | 0.03 | 0.003 |
| Yttrium-rich ore, mass percent | 0.10 | 0.10 | 0.14 | 0.03 | 0.05 | 0.98 | 0.005 | 0.0005 |

Each reference has 1.4% contained rare-earth metals, alongside phosphate, iron, silica and oxygen. This is approximately 1.67% TREO for the light mixture and 1.74% TREO for the yttrium-rich mixture. Mineral phases are not independently resolved. Lean deposit assays halve the rare-earth content and retain the balance as oxygen-equivalent gangue.

`rare_earth_concentration` processes **10,000 t light ore, 30,000 t water and 25 t fatty-acid collector** into **300 t concentrate, 27,000 t settled process water and 12,725 t wet tailings**, using 300 MWh. The concentrate contains 126 t rare-earth metals, approximately 150.581 t TREO. Purchased water and reagent mass explain why wet tailings exceed the ore-only waste estimate.

`yttrium_ore_concentration` uses the same feed mass and consumable bill but yields **315.229 t yttrium-rich concentrate**, 27,000 t process water and 12,709.771 t wet tailings. It retains **88.2 t Y** rather than forcing the light concentrate's composition. Its separate intermediate prevents a fixed light-element ratio from discarding most of the available yttrium downstream.

Actual concentrate grades follow actual input lots. `rare_earth_process_water_recovery` separately pays 270 MWh to recover 26,730 t purified-water reference from 27,000 t process water, retaining 270 t residue. Recovered water is not immediately returned for free to the flotation plant.

## Cracking and individual oxides

| Application | Feed in addition to concentrate | Products | Electricity |
| --- | --- | --- | ---: |
| `rare_earth_acid_cracking` | 250 t sulfuric acid, 100 t hydrated lime and 500 t water | 248.117 t mixed sulfates, 5 t radioactive-bearing sludge and 896.883 t wet residue | 200 MWh |
| `yttrium_phosphate_cracking` | Same chemical bill | 292.042 t yttrium-rich sulfates, 2 t radioactive-bearing sludge and 871.187 t wet residue | 200 MWh |
| `rare_earth_solvent_separation` | 248.117 t mixed sulfates, 800 t HCl, 100 t caustic soda, 5 t extractant, 10 t hydrocarbon carrier and 100 t water | Six separated oxides totaling 125.484 t and 1,137.633 t wet residue | 350 MWh |
| `yttrium_solvent_separation` | 292.042 t yttrium-rich sulfates and the same chemical bill | Six separated oxides totaling 130.518 t and 1,176.524 t wet residue | 350 MWh |

The light sludge contains **2.940 t Th and 0.294 t U**. The yttrium-rich sludge contains **0.49005 t Th and 0.049005 t U**. Uncaptured material remains in flotation or leaching residues. A feed without thorium or uranium cannot manufacture either element. Sludge is a separately owned material with an actual assay; the game does not yet implement engineered containment, radioactive decay, exposure or permanent entombment.

Each separation plant's size-one construction bill includes **150 t organophosphorus extractant and 300 t hydrocarbon carrier** as installed process charges. Routine operation separately purchases 5 t extractant and 10 t carrier per reference batch. `organophosphorus_extractant_synthesis` supplies a conserved C16H35O3P proxy from hydrocarbons, phosphorus and oxygen. Hundreds of solvent-extraction stages, individual stripping equilibria, solvent aging and active circulating inventories are not simulated. Installed startup charges are captured construction materials rather than a dynamically circulating tank model.

| Contained metal in separated oxides | Light reference | Yttrium-rich reference |
| --- | ---: | ---: |
| La | 31.5 t | 7.5 t |
| Ce | 31.5 t | 7.5 t |
| Nd | 26.25 t | 10.5 t |
| Pr | 5.25 t | 2.25 t |
| Dy | 2.1 t | 3.75 t |
| Y | 8.4 t | 73.5 t |

## Independent metal finishing

[DOE's metal-production topic](https://science.osti.gov/-/media/sbir/pdf/TechnicalTopics/FY2019_Phase_I_Release_2_Topics.pdf) distinguishes molten-halide electrowinning from metallothermic reduction. The [yttrium preparation report](https://www.osti.gov/servlets/purl/1671020) describes fluoride and calcium-based preparation. The game uses independent light-element electrolysis and separate fluoride/calcium branches for Y and Dy; one common oxide-to-metal recipe does not cover every element.

| Application | Main feed | Metal output | Electricity |
| --- | --- | --- | ---: |
| `light_rare_earth_electrolysis` | 36.939 t La oxide and 6.5 t carbon | 30 t La | 350 MWh |
| `cerium_electrolysis` | 38.7 t Ce oxide and 7.5 t carbon | 30 t Ce | 400 MWh |
| `neodymium_separation` | 30.625 t Nd oxide and 5 t carbon | 25 t Nd | 350 MWh |
| `praseodymium_electrolysis` | 6.144 t Pr oxide and 2 t carbon | 5 t Pr | 100 MWh |
| `yttrium_refining` | 13.780 t Y fluoride and 6 t calcium | 8 t Y and 11.043 t calcium fluoride | 100 MWh |
| `dysprosium_calcium_reduction` | 2.839 t Dy fluoride and 1 t calcium | 2 t Dy and 1.517 t calcium fluoride | 20 MWh |

The four light processes additionally purchase **0.1 t Nd fluoride and 0.02 t Li fluoride each** as bath makeup. Their individual startup bills include 10 t Nd fluoride and 2 t Li fluoride. The common bath composition is a provisional process proxy rather than a validated electrolyte formulation for every element. Input carbon totals 21 t; declared CO2 and remaining carbon/metal/salt residues conserve its actual mass.

`heavy_rare_earth_fluorination` prepares Y fluoride from 10.665 t Y oxide and 9 t HF using 65 MWh. `dysprosium_fluoride_preparation` independently prepares Dy fluoride from 2.411 t Dy oxide and 1 t HF using 15 MWh. Paid condensate and retained excess HF remain physical outputs. Independent preparation and finishing allow different ore element ratios without requiring an artificial fixed Y:Dy ratio.

Physical suppliers are included: fluorite plus sulfuric acid makes HF and anhydrous calcium sulfate; limestone plus HCl makes dehydrated calcium chloride, CO2 and condensate; calcium-chloride electrolysis supplies calcium and chlorine; carbonate plus HF supplies lithium-fluoride bath salt; separated Nd oxide plus HF supplies Nd-fluoride bath salt. Calcium production consumes 600 MWh per 38 t output. Returned calcium fluoride is a real product that can feed HF manufacture after transportation and procurement; no automatic regeneration credit is granted.

Light-reference finishing uses **1,400 MWh**, including Y/Dy fluorination. Flotation, cracking and separation add 850 MWh; paid water recovery adds 270 MWh and twenty reference ore-extraction batches add 400 MWh. Thus those stages alone use **2,920 MWh per reference 100 t separated metals**, before upstream reagents, calcium, electrolyte salts and installed construction. The supplied 1,400 MWh is not presented as the complete mine-to-metal footprint. Thermal duties, molten-bath internals and inert atmospheres remain aggregate calibration gaps.

## Products and finite magnet recovery

`rare_earth_refining` now blends **30 t La, 30 t Ce and 20 t Nd** into **80 t existing lanthanide feedstock**, using 20 MWh. Existing household, electronics, optical-alloy and quantum-material consumers retain their compositions. This is an explicitly paid blend from separate metals rather than direct ore separation. Y metal continues to supply the existing superconducting-material application. Dedicated oxide end uses remain future work.

`ndfeb_magnet_manufacturing` consumes **25 t Nd, 4 t Pr, 2 t Dy, 68 t iron and 1 t boron** to produce **98 t magnets and 2 t sorted manufacturing scrap** at 200 MWh. The later [boron chain](BoronIndustry.md) supplies shared oxide through colemanite acid processing. Existing aluminothermic alloy-feed reduction retains purchased aluminum and alumina/residue, while a separate finishing application can grade the elemental-boron product into the same magnet feed. Magnet composition is unchanged.

## Magnet market mix and technology alternatives

The supplied 2025–2026 market estimates put permanent-magnet output at roughly **1.65–1.75 million t/year**. Ferrite accounts for about **1.35–1.45 million t** (roughly 82–85% by mass), NdFeB about **220,000–250,000 t** (13–15%), Alnico about **10,000–15,000 t** and SmCo about **5,000–8,000 t**. These estimates vary by source and describe industrial output rather than a game production target.

The current NdFeB reference composition is in the range of the supplied industry breakdown: 29% Nd/Pr, 2% Dy, 68% iron and 1% boron. The 98% finished-product yield and 2% same-assay manufacturing scrap are game accounting parameters. Surface coating and product-specific grades are not yet represented.

Ferrite's much larger share by mass means the modeled NdFeB route is not a complete permanent-magnet industry. A barium-ferrite route now represents the broad-volume ceramic magnet family, using barite, metallurgical coke, soda ash and iron ore; see [Ferrite magnet production](FerriteMagnetIndustry.md). Strontium ferrite remains a separate possible route. Alnico and SmCo are smaller specialized routes with high-temperature, corrosion and weight constraints. They should be introduced when downstream applications need them.

Motor and generator applications must not universally require permanent magnets. Contemporary designs already include induction, wound-field and synchronous-reluctance machines, while ferrite-assisted designs trade size and torque density for lower rare-earth demand. The ordinary consumer-goods recipe has an optional ferrite-bearing appliance bill, and luxury goods can use ferrite magnets instead of blended rare-earth feed. Its 6:1 ferrite-to-rare-earth mass ratio is a provisional aggregate bill informed by comparative generator designs, not a universal motor conversion. A dedicated motor and generator commodity chain remains future work. The current wind-power application abstracts its generator and consumes no permanent magnets, so it represents a generic magnet-free baseline rather than a specified turbine design. NREL describes geared doubly-fed induction generators as common in land-based wind and direct-drive permanent-magnet generators as one alternative used in some offshore turbines. The [Ferrite magnet production notes](FerriteMagnetIndustry.md) record the distinction. Rare-earth-free iron-nitride magnets and high-temperature superconducting generators belong to later research rather than being treated as present-day universal substitutes.

General machinery now also has optional complete input bills for magnet-free construction, ferrite-assisted motor drives and compact NdFeB motor drives. Magnet-bearing bills replace an equal mass of polypropylene so each reference batch remains 1,000 kg; the provisional magnet contents are 6 kg ferrite or 1 kg NdFeB per tonne of machinery. These are aggregate market-demand proxies, not a claim that all machinery contains motors or that all motors use permanent magnets. When local stock permits, normal recipe selection chooses a complete affordable bill; magnet-free remains the recipe default when no alternative is selected. The selected machinery assay retains the magnet elements. Dedicated motor, generator and magnet-grade segmentation remain future work.

Public infrastructure buys a small quantity of these magnets and retires a finite fraction into `sorted_ndfeb_scrap`. One optional luxury-goods bill uses a small physical NdFeB component; another uses barium ferrite without rare-earth feed. The Contemporary luxury-goods recipe defaults to the legacy mixed rare-earth bill. Generated opening assets do not commission producers for separated lanthanides, Nd-Pr-Dy metals, magnet-grade boron or finished NdFeB magnets, so the NdFeB bill requires those products to be supplied locally before it can operate. Collection separates magnet assemblies only from goods made with the NdFeB-bearing bill, and `household_ndfeb_magnet_preparation` prepares them into `sorted_ndfeb_scrap` before they can enter this loop. Its 98% prepared yield is a provisional game parameter, separate from the hydrogen-recycling yield. Manufacturing scrap has the same declared uncoated alloy composition. `ndfeb_hydrogen_recycling` consumes **105 t sorted scrap and 1 t hydrogen**, producing **100 t reclaimed alloy powder, 0.95 t returned hydrogen and 5.05 t residue** at 150 MWh. `reclaimed_ndfeb_sintering` consumes **100 t reclaimed powder and 1 t hydrogen** to yield **98 t magnets, 2 t sorted scrap, 0.95 t hydrogen and 0.05 t residue** at 100 MWh.

This direct alloy recovery preserves Fe, B, Nd, Pr and Dy together. It rejects incompatible assays and does not claim pure rare-earth metal, recovered yttrium or 100 t contained rare earths from 100 t magnet scrap. Its 100 t reclaimed powder contains **31 t rare-earth metals**. The [DOE recycling overview](https://www.energy.gov/science/bes/articles/rare-earth-recycling) supports magnet recovery as a distinct secondary source. Mixed electronics, coatings, corrosion, separation into individual recycled oxides and chemistry-specific hydrometallurgical recycling remain outside this route.

## Construction and remaining work

All twenty-nine affected applications declare their own size-one manufactured equipment, construction materials, work and research requirements. Sizes 1 to 10 apply the shared `1.9^(size - 1)` policy equally to production and capital. Automatic operation uses local inventory, actual power, paid chemicals and finite discovered deposits. There are no manual factory batch orders.

The existing natural `rare_earth_fluorides` mineral and its mining/fluoride-recovery supplier remain separate legacy chemical feedstock. They no longer supply the mixed lanthanide blend through the removed separation shortcut. Historical precious-metal recovery research has no modifier on the phosphate routes; gold or silver are not granted from ore lacking those elements.

Opening industrial districts, realistic reserve caps, prices, sustained financing, detailed mineral phases, reagent circulation, waste treatment and economic equilibrium remain outstanding. Historical tests and reports for the former direct fluoride separator require revised expectations before they can describe these new routes. No broad fixture cleanup was performed.

## Focused verification

`RareEarthIndustryTest` passed four focused checks across all twenty-nine affected applications. They cover catalog validity, reference paid output, elemental conservation, actual lean and yttrium-rich feeds, intermediate-lot transfers through both complete oxide streams, thorium/uranium custody, radionuclide-free feed, missing chemicals or power, calcium constraints, finite compatible magnet scrap, public retirement links, startup charges and shared size scaling.

Command: `mvn -q -pl engine -Dtest=RareEarthIndustryTest test` on JDK 27. No full suite or long simulation was run. The fourteen older regression failures recorded in [Lithium industry](LithiumIndustry.md) remain unresolved and were not rerun for this data change.

Minor-metal refining and fuel preparation remain proposed follow-up work; see [Remaining factory work](FactoryRemainingWork.md).

Elemental phosphorus for extractant synthesis now comes through the separate [thermal phosphorus and finishing route](PhosphorusIndustry.md). The former direct phosphate-to-elemental shortcut is removed.
