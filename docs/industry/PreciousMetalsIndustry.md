# Gold, silver and platinum-group recovery

Implemented reference scope on 20 October 2026: fifteen new applications and four replacements separate finite ore extraction, precious-metal recovery, host-metal co-production, finishing and collected-material recycling. All process definitions are application data; shared factory execution is unchanged.

## Reference basis and corrections

The [EPA gold and silver processing summary](https://semspub.epa.gov/work/HQ/189773.pdf) describes multiple recovery routes, intermediate bullion and carbon regeneration. Heap leaching, carbon-in-pulp, precipitation, chemical parting and electrolytic finishing are alternatives or combinations rather than one mandatory universal sequence. The game represents aggregate stages without specifying operating conditions or certifying analytical purity.

The [USGS platinum-group overview](https://www.usgs.gov/publications/platinum-group-elements) describes naturally associated PGMs and combined ore grades. A grade quoted for total PGMs cannot be treated as a platinum-only grade. The [USGS commodity summaries](https://pubs.usgs.gov/periodicals/mcs2026/mcs2026.pdf) distinguish mine output, co-production and recycling; fixed annual percentages from the supplied comparison are not encoded.

Ore throughput is distinct from excavated overburden and waste rock. Tailings and smelter slags are also different streams. Added water and reagents must be included in residue accounting rather than subtracting only the target metal from the ore. A retained residue may be wet or contain dissolved chemicals; its mass is not automatically dry solid waste.

Recycling depends on feed grade and recovery. One million tonnes of scrap yielding 100 t Au implies an average recoverable loading of 100 g/t; it is not a universal composition of all phones or circuit boards. No universal 98% energy saving or fixed lifecycle carbon factor is encoded. [Heraeus distinguishes clean precious-metal articles from mixed industrial recycling feed](https://shop.heraeus-precious-metals.com/store/hpm/en/EUR/faq), which require different treatment.

All energy and chemical quantities below are provisional game references. Purity, emissions, toxicity, detoxification, solvent selectivity and safe discharge are not independently certified by an elemental balance.

## Bulk ore and finite extraction

The old direct gold extraction and 40%-Ag and 50%-Pt ore references are replaced:

| Application | Finite local extraction batch | Nominal assay | Electricity |
| --- | --- | --- | ---: |
| `gold_mining` | 1 million t gold ore | 3 g/t Au and 0.5 g/t Ag | 10,000 MWh |
| `silver_ore_mining` | 100,000 t base-metal ore | 100 g/t Ag with Zn, Pb and Cu | 2,000 MWh |
| `platinum_ore_mining` | 1 million t PGM sulfide ore | 3 g/t Pt and 5.9 g/t combined PGMs | 10,000 MWh |

Gold is now a refined commodity rather than a natural deposit feed. Existing scenario gold resources are changed to `gold_ore`. Earth has undiscovered finite gold, silver-bearing base-metal and PGM resources. Extraction requires discovered local inventory and cannot create ore after exhaustion.

## Gold recovery and finishing

`gold_primary_recovery` consumes **50 million t ore**, 22,000 t cyanide reagent, 6 t capture-carbon makeup and 30 million t water. At 750,000 MWh it produces:

- 130 t dore containing 110 t Au and 20 t Ag.
- 27 million t collected process water.
- 6 t spent capture carbon.
- 53,021,870 t retained wet tailings and reagent-bearing material.

The feed contains 150 t Au and 25 t Ag. Unrecovered metal remains in residue. Dore retains actual assay, so a feed lacking silver does not require silver contamination to recover gold. Likewise, gold-free ore cannot create Au from a material label.

`gold_refining` consumes 130 t dore, 100 t nitric acid and 50 t HCl reference at 500 MWh. It yields **100 t gold**, 18 t silver and 162 t retained residue, including 10 t Au and 2 t Ag. Acid washing and finishing are aggregate process allowances rather than a claim that every gold plant uses an identical aqua-regia/Wohlwill sequence.

The unlocking application owns **600 t installed capture carbon**. Batch makeup is separate. `activated_carbon_preparation` converts 10 t carbon into 9.5 t activated reference at 20 MWh; `precious_capture_carbon_regeneration` converts 6 t collected carbon into 5.4 t reusable reference at 10 MWh, retaining loss rather than regenerating everything freely.

`sodium_cyanide_manufacturing` provides a paid conserved reagent supply from existing caustic soda, ammonia and carbon, with condensate and hydrogen co-products. It is an aggregate chemical application rather than a synthesis procedure. Cyanide speciation and destruction are not simulated.

For 100 t finished Au, the nominal ore extraction and recovery stages require about **1,250,500 MWh**, excluding reagent supply, water treatment and carbon preparation. This deliberately distinguishes the mining/milling load from final refining electricity. It is not a validated lifecycle-energy estimate.

## Silver as a base-metal co-product

`silver_base_metal_co_recovery` consumes **1.2 million t silver-bearing base-metal ore**, 40,000 t acid, 100,000 t oxygen and 1 million t water at 200,000 MWh. It produces:

- 22,000 t argentiferous lead bullion containing 110 t Ag and 21,890 t Pb.
- 30,000 t refined zinc and 5,000 t refined copper.
- 900,000 t collected water and 1,383,000 t retained material.

The ore contains 120 t Ag. Silver is physically carried in lead bullion rather than independently mined from an artificial 40% silver feed. This mixed-host application is an aggregate reference and does not assert that every deposit combines these base metals or uses the same metallurgy.

`silver_parkes_recovery` processes the 22,000 t bullion with 15 t zinc makeup at 1,500 MWh. Outputs are 21,500 t lead, 105 t crude silver, 14 t recovered zinc and 396 t residue. The application separately owns **150 t installed zinc**. Gross circulating zinc and paid makeup are different quantities.

`silver_refining` consumes 105 t crude Ag and 150 t nitric-acid reference at 300 MWh. It yields **100 t silver** and 155 t residue containing the unrecovered 5 t Ag. The 300 MWh finishing figure excludes mining and host-metal processing. Gold dore also supplies a smaller silver co-product stream.

## PGM concentration, matte and separation

`pgm_concentration` consumes **40 million t ore**, 100 million t water and 100 t collector at 600,000 MWh. It produces 20,000 t mixed concentrate, 90 million t collected water and 49,980,100 t wet retained material. Input Pt is 120 t; concentrate Pt is 108 t. The concentrate also carries Pd, Rh, Ir, Ru, Os and base metals, retaining actual feed assays.

`pgm_smelting` consumes the concentrate, 1,000 t carbon and 2,000 t oxygen at 40,000 MWh. It yields 1,000 t matte, 3,666.667 t explicit CO2 and 18,333.333 t retained material. Matte retains actual metal content rather than conforming to a fixed platinum percentage.

The legacy `zero_g_platinum` ID now names **PGM matte separation and metal finishing**. Its old zero-gravity whole-ore conversion is replaced by a surface processing definition. It consumes 1,000 t matte, 3,000 t HCl reference, 1,000 t chlorine, 10 t extractant makeup and 20 t carrier at 5,000 MWh. Products are:

| Product | Tonnes |
| --- | ---: |
| Platinum | 100 |
| Palladium | 65 |
| Rhodium | 13 |
| Iridium | 6.5 |
| Ruthenium | 6.5 |
| Osmium | 3 |
| Copper | 280 |
| Nickel | 90 |
| Retained process material | 4,466 |

The application owns 150 t installed extractant and 300 t carrier separately from makeup. The existing organophosphorus reagent is an aggregate separation-medium proxy rather than a universal validated PGM solvent system.

Ore extraction adds 400,000 MWh for the 40 reference mining batches. Thus the nominal ore-to-finished-PGM route totals **1,045,000 MWh**, excluding supplier and water-treatment energy. The supplied 4,500–6,000 MWh is represented only at finishing scope; it would conceal most mining and milling energy if labelled the entire primary route. These totals are shared co-production burdens without an imposed allocation to platinum alone.

## Water recovery and physical recycling

`precious_process_water_recovery` treats 10 million t collected water with 20 t lime at 10,000 MWh. It returns 9.9 million t water reference and retains 100,020 t material. This paid mass-recovery proxy does not certify cyanide destruction, chemical purity or discharge quality.

`precious_contact_manufacturing` uses 1 t gold, 10 t silver and 89 t copper to produce 100 t contact assemblies at 50 MWh. Its matching collected feed is a separate material. Recycling 100 t collected contacts with 20 t nitric acid and 20 t HCl at 100 MWh yields 0.95 t Au, 9.5 t Ag, 84 t copper scrap and 45.55 t retained material.

`pgm_catalyst_manufacturing` uses 1 t Pt, 1 t Pd, 0.1 t Rh, 900 t alumina and 97.9 t steel to make 1,000 t supported catalyst units at 100 MWh. Recycling the corresponding collected material with 100 t HCl and 20 t chlorine at 200 MWh yields 0.9 t Pt, 0.9 t Pd, 0.09 t Rh, 810 t alumina, 88 t steel scrap and 220.11 t retained material.

The infrastructure basket now purchases both products with existing public funds. Shared finite retirement retains custody and routes 80% into the matching collected material. This is not an immediate scrap grant or 100% recovery promise. The shared infrastructure service-life setting remains an uncalibrated proxy for these components. Mixed unsorted electronics cannot substitute for the named collected streams.

## Application ownership and opening integration

All nineteen affected applications own reference input/output quantities, machinery, construction materials, research requirements, work and power. Shared sizes 1 to 10 apply `1.9^(size - 1)` to capacity, equipment, construction material and work. Operations remain automatic and body-local. No named precious-metal execution branch or manual batch-order flow was added.

Opening supplier mappings now follow metal products through their physical intermediates, reagents and finite mines. They do not automatically provision a profitable precious-metals district. Existing metamaterial and plasmonic-alloy applications continue consuming gold or silver; catalysts provide a new physical PGM consumer.

## Verification and remaining work

Four focused `PreciousMetalsIndustryTest` checks pass across the nineteen applications. They verify catalog validity, reference receipts, elemental conservation, charged inputs and energy, common capital scaling, real primary receipts through downstream processing, independent PGM assays, gold-free feed, exhausted deposits and finite collected-material recovery. No full suite or long simulation was run.

Earlier broad regression failures remain unresolved. The previously identified thorium/rare-earth opening research-prerequisite failure has not been repaired here. Detailed ore mineralogy, heat allocation, chemical hazards, residue storage and treatment, high-purity certification, emissions accounting, copper-anode-slime recovery and opening-economy calibration remain future work.
