# Aluminum industry

The [fluorine industry follow-up](FluorineIndustry.md) replaces cryolite's rare-earth fluoride and refined-metal inputs with HF and alumina. It installs a finite primary fluorspar/HF supplier chain and removes the special 30-day cryolite bootstrap reserve. Earlier fluoride-route descriptions below are historical; the electrolysis and anode recipes remain unchanged.

The [pricing and utilization review](../economy/PricingAndUtilization.md) traces the paid electrolysis bill and corrects shared capital revaluation and quote feedback. Aluminum falls from roughly 23,443 to 34.90 credits/kg in the bounded opening comparison. Chemistry and construction quantities remain unchanged; local capacity and electrolyte financing still need work.

Trace gallium and optional physical co-recovery routes are now documented in [Gallium co-production and recovery](GalliumIndustry.md). The baseline host facilities remain available; the opening prerequisite limitation is recorded there.

## Process and evidence

Primary aluminum now requires bauxite mining, Bayer alumina refining and Hall–Héroult electrolysis. Scrap remelting is a separate application. Direct ore-to-metal production has been removed from `aluminum_refining`.

The [Aluminum Association](https://www.aluminum.org/primary-production-101) describes the Bayer-to-electrolysis sequence and consumed carbon anodes. The [International Aluminium Institute](https://international-aluminium.org/landing/aluminium-carbon-footprint-faqs/) gives an approximate 4–6 tonnes bauxite to 2 tonnes alumina to 1 tonne aluminum relationship, varying by location. This is not an exact stoichiometric identity. The numerical bills below are a conserved game calibration based on the supplied reference data, not independently verified universal plant averages.

## Reference primary route

Quantities are per full size-one daily batch. Each application has 1,000 operators and one rated batch/day. Deposit assays determine actual recovery rather than multiplying nominal output without physical inputs.

| Application | Purchased or extracted inputs | Market products | Retained refinery residue | Electricity |
| --- | --- | --- | --- | --- |
| `aluminum_ore_mining` | 450 t discovered local bauxite | 450 t assayed bauxite | None | 50 MWh |
| `bayer_alumina_refining` | 450 t bauxite and 12 t caustic makeup | 200 t alumina and 90 t recovered water | 172 t red-mud equivalent | 100 MWh |
| `aluminum_refining` | 200 t alumina, 45 t carbon anodes and 2 t cryolite-equivalent makeup | 100 t refined aluminum, 40 t CO and 90 t CO2 | 17 t electrolyte, unrecovered metal and carbon equivalent | 1,450 MWh |

The reference bauxite contains 25% Al, 10% Fe, 5% Si, 5% H and 55% O. Alumina uses the Al2O3 elemental ratio. Bayer recovery retains about 94.118% of the available aluminum in alumina; the remainder stays in red mud. The electrolysis profile retains all represented losses and bath constituents in its residue. Makeup cryolite also contains aluminum, which participates in the generic elemental balance.

Across the two processing stages, 450 + 12 + 45 + 2 = 509 tonnes of represented inputs become 100 t metal, 90 t recovered water, 130 t gases, 172 t Bayer residue and 17 t electrolysis residue. This explicitly closes the mass missing from a simple 4:2:1 ratio. Residues are immutable, facility-owned elemental lots in RefineryState. They are not saleable reference-composition commodities or disappearing waste. Their finite storage can limit operation.

The Bayer electrical rating is provisional auxiliary energy. Steam, calcination heat and thermal-fuel requirements are not separately calibrated. The 1,450 MWh electrolysis benchmark does not claim to cover the entire primary supply chain.

## Consumable production

| Application | Reference inputs | Reference products |
| --- | --- | --- |
| `rock_salt_mining` | 17.55 t finite rock-salt deposit | 17.55 t salt |
| `caustic_soda_production` | 17.55 t salt and about 5.393 t purified water | 12 t caustic soda, 10.65 t chlorine and about 0.293 t hydrogen |
| `anode_carbon_feedstocks` | 50 t hydrocarbons | 25 t petroleum coke, about 8.333 t pitch, 10 t separated carbon and about 6.667 t hydrogen |
| `carbon_anode_manufacturing` | About 36.735 t coke and 9.184 t pitch | 45 t anodes and about 0.918 t hydrogen |
| `fluoride_recovery` | 10 t rare-earth fluoride feed | 1.979 t fluoride-equivalent stock plus retained elemental residue |
| `cryolite_synthesis` | About 1.143 t caustic soda, 0.257 t aluminum and 1.086 t fluoride equivalent | 2 t bath makeup, about 0.260 t water and 0.226 t oxygen |

The [IAI raw-materials overview](https://alustory.international-aluminium.org/primary-production/raw-materials/) identifies caustic soda, anode carbon and fluoride inputs. The particular supplier splits, electrical ratings and simplified compositions above are game assumptions. Coke is represented as a carbon equivalent and pitch as 90% C and 10% H. Cryolite synthesis aggregates intermediate chemistry. Fluoride-equivalent stock does not mean that arbitrary raw fluorides can be placed directly into a real smelter.

Rare-earth and precious-metal elements left by fluoride recovery remain in owned residue. Neither rare earths nor fluorine appear for free. Caustic and electrolyte makeup are net represented consumption; internal liquor recovery is included in the aggregate process rather than consuming the full circulating liquor every batch.

## Secondary route

`aluminum_scrap_refining` consumes 108 t of reference clean aluminum scrap to produce 100 t refined aluminum and retain 8 t unrecovered aluminum-equivalent residue. Its electrical rating is 72.5 MWh, 5% of the primary electrolysis rating. This is a game calibration, not a verified total-energy comparison including furnace fuels.

Reference scrap is pure-Al equivalent. Actual contaminated scrap carries its assay, changes recovery and retains contaminants. The current residue is not modeled oxidized salt dross: oxygen, flux salts, coatings and their treatment need explicit future input and recovery definitions. There is no automatic scrap generation. Hull retirement applications now map recovered aluminum hardware to composition-preserving `aluminum_scrap`; ordinary cargo keeps its own identity.

## Construction, sizes and opening supply

All quantities reside in researchable application generations. Size levels 1–10 use the common `1.9^(size - 1)` multiplier for production, machinery, materials and work.

Size-one structural bills contain 10,000 t steel, 200 t refined aluminum, 100 t refined copper and 5 t electronic-grade silicon. Installed metalworking equipment is 5,000 t for bauxite mining, 10,000 t for Bayer refining, 20,000 t for electrolysis and 5,000 t for recycling. Supporting chemical plants declare their own equipment quantities. Construction requires 2,000,000 work, with 1,000,000 cumulative expansion work at size one and a shared 1,000-person construction crew retaining 100 t reusable tools.

Electrolysis additionally requires a 20 t installed cryolite-equivalent bath charge in its construction bill. This is distinct from the 2 t daily makeup. The charge scales with installed size. Internal circulating chemicals are represented as installed process materials, not an independently tradable runtime reservoir.

The Contemporary Terran opening district now includes the primary route and its suppliers. Old local bauxite/refining assets are replaced by the declared commissioned units. The aluminum/cryolite dependency starts with a finite 30-day bath-makeup reserve and a cryolite-producing plant. Other inputs receive normal finite startup buffers and deposits. Startup funding still debits the treasury. Recycling has no invented opening scrap supply. Other eras and empires retain their legacy setup.

## Validation and remaining limits

AluminumSiliconIndustryTest passed one focused check covering all 15 affected applications, elemental conservation, actual output and residue, 1,000-worker baselines, size-10 bills, richer bauxite, hardware-to-scrap mapping and the generated opening district. A carbon-anode shortage limits paid electrolysis to 25% output and electricity; bauxite cannot substitute for missing alumina. No full suite or long simulation ran.

Thermal chemistry, mineral phases, detailed liquor circulation, bath condition and actual dross treatment remain provisional. Operating-reserve policies still inherit a 50,000-credit cap and have not been calibrated against these larger daily bills. Opening funds do not establish sustained operation; reserve caps, intermediate prices and margins need a separate economic pass. Older development saves are not migrated.
