# Lithium chemicals and recovery

Implemented reference scope on 19 October 2026. Lithium carbonate, purified battery-feed carbonate, lithium hydroxide monohydrate and lithium metal are separate commodities. Spodumene and salar brines have application-defined extraction and processing. Existing finite LCO battery recycling supplies recovered carbonate. Twelve new applications and three recalibrated applications replace the direct ore-to-metal shortcut.

## Reference basis

The [USGS lithium chapter](https://pubs.usgs.gov/sir/2017/5118/elements/Lithium/Li_txt.html) describes spodumene and brine sources. The [USGS brine study](https://www.usgs.gov/publications/lithium-brines-a-global-perspective) describes the geological and climatic setting of brine deposits. These support the route distinctions. Batch quantities, recovery factors, electricity and installed equipment remain provisional game calibration.

The model uses rounded atomic masses: 100 t lithium carbonate contains 18.919 t lithium. LCE is an accounting basis rather than an additional physical product. The supplied 6,500 t ore at 1.4% Li2O contains about 224.47 t LCE before losses. Likewise 120,000 t brine at 0.1% lithium contains about 634.29 t LCE. The implemented reference uses 3,500 t ore or 24,000 t brine to allow realistic material losses while producing 100 t purified carbonate. Raw ore and concentrated feed remain distinct.

## Spodumene reference

| Application | Feed | Products | Electricity |
| --- | --- | --- | ---: |
| `lithium_ore_mining` | Finite discovered local deposit | 500 t actual ore | 20 MWh |
| `spodumene_beneficiation` | 3,500 t ore | 800 t SC6 concentrate and 2,700 t tailings | 70 MWh |
| `spodumene_activation` | 800 t concentrate, 50 t hydrocarbons and 174.015 t oxygen | 800 t activated feed, 155.833 t CO2 and 68.182 t water vapor | 100 MWh |
| `spodumene_acid_leaching` | 800 t activated feed, 150 t acid, 90 t limestone and 1,000 t water | 165 t lithium sulfate, 39.6 t CO2 and 1,835.4 t retained wet residue | 80 MWh |
| `lithium_refining` | 165 t sulfate and 155 t soda ash | 105 t carbonate, 201.486 t sodium sulfate and 13.514 t residue | 50 MWh |
| `lithium_carbonate_purification` | 105 t carbonate and 4,000 t water | 100 t purified carbonate and 4,005 t wash residue | 50 MWh |

Reference ore contains 1.4% Li2O equivalent. Beneficiation preserves the actual input assay; lean feed cannot acquire the reference concentrate's lithium for free. Processing uses 350 MWh plus purchased thermal fuel. Supplying the raw ore adds 140 MWh at the reference mine throughput. Upstream chemicals, oxygen and fuel have their own physical production costs. The fuel bill does not establish a resolved kiln heat balance or certify a particular temperature.

## Salar brine reference

| Application | Feed | Products | Electricity |
| --- | --- | --- | ---: |
| `lithium_brine_extraction` | Finite discovered local deposit | 24,000 t raw brine | 20 MWh |
| `lithium_brine_evaporation` | 24,000 t raw brine | 2,400 t concentrate and 21,600 t water vapor after residence | 10 MWh loading work |
| `lime_hydration` | 56 t lime and 18.182 t water | 74 t hydrated lime and 0.182 t retained residue | 10 MWh |
| `lithium_brine_cleanup` | 2,400 t concentrate and 150 t hydrated lime | 127.5 t lithium chloride, 58 t magnesium hydroxide and 2,364.5 t retained wet residue | 40 MWh |
| `lithium_brine_carbonation` | 127.5 t chloride and 160 t soda ash | 105 t carbonate, 166.014 t salt and 16.486 t residue | 50 MWh |

The common purification stage then yields 100 t purified carbonate. Extraction through purification uses 170 MWh, excluding upstream lime and chemical suppliers. Reference brine contains 0.1% Li and 0.1% Mg with sodium, chloride and water. Wet residue includes purchased reagents and retained liquid; it cannot be compared directly with a dry salt-cake estimate. Evaporated mineralized water and purchased freshwater remain separate flows.

### Passive residence and custody

The evaporation application declares `residenceDays: 540`. Generic production pays for inputs and loading work immediately, holds outputs and actual elemental lots in immutable `PendingProduction` records and delivers them when their saved maturity turn arrives. Each admitted charge occupies its fraction of a process line until delivery. New charges cannot reuse occupied capacity. Partial charges started on different days retain separate maturity dates. Machinery scales occupied capacity with the shared 1.9 sizing policy.

Residence completion needs no second purchase of inputs or electricity. Ordinary facility upkeep remains separate. Output is unavailable for local sale or consumption before maturity. Current-format save/load preserves the queue and assays. Factory specifications show residence and the resulting average line throughput. This is a fixed reference delay; weather, evaporation area, salar ecology and climate-dependent siting are not simulated.

## Product branches and battery recovery

`lithium_hydroxide_conversion` consumes 100 t carbonate, 100 t hydrated lime and 50 t water to produce 111.243 t hydroxide monohydrate, 135.135 t limestone and 3.622 t residue using 100 MWh. The hydrate contains approximately 98 t LCE. Its mass is not an equivalent quantity of lithium metal or carbonate. Additional downstream hydroxide consumers remain future work.

Metal has an explicit smaller branch: chloride preparation consumes 52.857 t carbonate and 52.143 t HCl to produce 60.714 t chloride with paid CO2/condensate outputs at 30 MWh. Electrolysis produces 9.5 t lithium metal, 50.714 t chlorine and 0.5 t lithium-bearing residue at 300 MWh. Battery cathode manufacture no longer requires this metal detour.

`lco_cathode_manufacturing` now consumes 68.983 t purified carbonate, 110 t cobalt and 44.746 t oxygen, producing 182.712 t LCO and 41.017 t CO2 at 150 MWh. Electrode composition and existing finite retirement/shredding remain unchanged.

Existing `lco_black_mass_leaching` recovers 52.857 t industrial carbonate alongside 100 t cobalt from 400 t high-cobalt LCO black mass with paid acid, reductants, water and neutralizers. Approximately 756.757 t of this specific black mass supplies 100 t industrial carbonate; approximately 794.595 t supplies the 105 t carbonate needed for 100 t purified product. These are joint recovered outputs from the same feed. Lithium recovery is not a second independent consumption of that feed. Generic EV black-mass estimates cannot be imposed on this different LCO composition. New NMC or LFP recycling is outside this change.

## Spacecraft battery materials

The grade 1 spacecraft pack consumes 490 kg of modeled lithium-ion electrolyte and 140 kg of separator film per 500 kWh module. The electrolyte is a provisional 1 M LiPF6 salt in a 1:1 ethylene carbonate/dimethyl carbonate blend. Argonne describes common lithium-ion electrolytes as LiPF6 in carbonate solvents, and its GREET work uses an 80/20 PP/PE separator assumption ([Argonne electrolyte overview](https://www.aps.anl.gov/APS-Science-Highlight/2019-03-05/unexpected-nanoclusters-in-lithium-ion-battery-electrolytes), [Argonne GREET report](https://publications.anl.gov/anlpubs/2012/06/73645.pdf)). These are reference material choices, not a cell qualification claim.

| Application | Daily inputs | Products | Electricity |
| --- | --- | --- | ---: |
| `battery_separator_film_manufacturing` | 800 kg polypropylene and 200 kg polyethylene | 1,000 kg microporous separator-film proxy | 1.2 MWh |
| `battery_electrolyte_manufacturing` | 22.237 kg lithium fluoride, 26.513 kg refined phosphorus, 81.25 kg fluorine gas, 138.409 kg ethylene, 430.167 kg carbon dioxide, 79.091 kg oxygen and 309.333 kg methanol | 1,000 kg electrolyte proxy and 87 kg purified water | 10 MWh |

The electrolyte application is a conserved aggregate synthesis proxy for LiPF6 and carbonate solvents; it does not model solvent purification, concentrated-salt handling, cell filling or certification. The separator model abstracts pore formation, thickness and shutdown behavior. The battery module declares `spent_lco_battery_packs` as its retirement feedstock; ship retirement emits this mass-accounted composite using the captured module bill and existing condition-sensitive component recovery factor.

`lco_battery_pack_recycling` accepts the composite feedstock and returns separated spent-electrode feed, electrolyte, separator film and metal-scrap fractions. The recovered spent electrodes can enter the existing `lco_electrode_shredding` and `lco_black_mass_leaching` chain. The application tracks unrecovered material as assayed refinery tailings. Its single factory application abstracts the order of operations: real processes discharge and safely handle packs, remove electrolyte before further mechanical processing, then separate electrode material from current collectors. Argonne and ORNL describe those separation steps and electrolyte recovery as active process-development areas ([U.S. DRIVE 2019 battery report](https://www.energy.gov/eere/vehicles/downloads/2019-annual-progress-report-batteries), [U.S. DRIVE 2021 accomplishments](https://www.energy.gov/sites/default/files/2022-05/2021_U.S._DRIVE_Accomplishments_Report__1.pdf), [Argonne electrolyte recovery](https://www.anl.gov/amd/article/recovering-and-purifying-lithium-electrolyte-salts-from-battery-waste)). The game's recovery fractions, one-day throughput and 1 MWh per 1,000 kg are provisional calibration, not reported industrial yields or a certified safety process. Recovered electrolyte and separator are process stocks, not automatically qualified for reuse in new cells.

| Application | Feed per batch | Products | Electricity |
| --- | --- | --- | ---: |
| `lco_battery_pack_recycling` | 1,000 kg spent LCO spacecraft packs | Spent LCO electrode feed, recovered electrolyte and separator film, steel, aluminum and copper scrap; assay remainder retained as tailings | 1 MWh |

## Construction and remaining calibration

Every affected application owns its size-one equipment, construction materials and work requirements. Shared sizes 1 to 10 scale production and installed capital by `1.9^(size - 1)`. Processes operate automatically against local inputs and finite deposits; there are no manual batch orders. Earth has discoverable spodumene and salar-brine resource definitions rather than unlimited opening stock.

Purified carbonate is a distinct feed grade, not analytical battery-grade certification. Detailed solution chemistry, water treatment, ammonia-free purification alternatives, internal chemical circulation, deposit climate and thermal balances remain unresolved. Opening districts, the inherited operating-reserve caps and sustained economic calibration remain outstanding. All elements not captured in products remain in owned assayed residue.

## Focused verification

`LithiumIndustryTest` passed four checks covering the fifteen affected applications, reference mass/element conservation, actual lean feed, missing inputs/energy, local finite brine deposits, application-owned capital, finite recycling, carbonate cathode feed, line occupancy, staggered maturity and current-format disk save/load. `CobaltIndustryTest` passed both checks after the cathode feed update. Engine, control and frontend compile successfully.

A separate focused regression run of `ProductionWorkTest`, `IndustryMarketProcessorTest` and `ControlledCultivationTest` returned fourteen failures/errors among twenty-nine checks. Several fixtures assert older iron/steel recipes, machinery or ore throughput. The cultivation capacity failure also remains unresolved. These failures were not repaired or established against a pre-change baseline. No full repository suite or long simulation was run.

Rare-earth separation now has its own [phosphate, oxide, metal and magnet routes](RareEarthIndustry.md). Minor-metal refining and fuel preparation remain follow-up work; see [Remaining factory work](FactoryRemainingWork.md).
