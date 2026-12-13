# Production coverage and remaining gaps

Gold, silver and PGMs now have trace-grade bulk extraction, separate recovery and finishing, physical base-metal/PGM co-products and finite contact/catalyst recycling. Application data owns all nineteen affected processes. See [Gold, silver and platinum-group recovery](PreciousMetalsIndustry.md).

Gallium now comes from optional alumina and zinc co-production with actual trace assays, paid separation, depleted-liquor recovery and finite clean process scrap. The dedicated gallium mine and 1% ore shortcut are removed. See [Gallium co-production and recovery](GalliumIndustry.md).

Thorium now has application-defined monazite co-extraction, acid and alkaline co-recovery, phosphate co-product, recovery from existing rare-earth sludge and separate oxide preparation. Usable fuel remains an explicit game abstraction. See [Thorium co-recovery and oxide preparation](ThoriumIndustry.md).

Uranium now has application-defined conventional and in-situ recovery to separate yellowcake, finite local resources, retained residue and paid water treatment. A separate abstract fuel service supplies existing reactors without modeling isotope separation. See [Uranium recovery and fuel preparation](UraniumIndustry.md).

## Live catalog audit

As of 12 November 2026, the current catalog contains 663 technological applications, 1,489 unique material IDs and 1,063 generation-specific production recipes: 1,056 factory processes and seven cultivation processes. The detailed tables below remain a historical snapshot; the current test-generated report is written to `engine/target/production-coverage.md`.

The current catalog coverage check seeds graph closure from both opening industry reserves and scenario live-chain materials. It follows reachable ship, combat and mining module assemblies, drive assemblies, graded ship-component assemblies, station-template construction inputs, embedded durable-product components, optional recipe bills and one-shot construction-yard recyclable outputs. Factory-produced equipment becomes an installed ship or station module through shipyard assembly; module products are therefore treated as assembled outputs rather than market-sold bulk goods. Mass-driver equipment, ship solar-array mounting equipment and the reusable orbital construction module use elemental profiles derived from their balanced production bills. Rounded assays were normalized to 100% so they satisfy the ore assay validator. The focused catalog audit checks reachability and reports bulk elemental discrepancies while listing each biological growth recipe's net product nitrogen not supplied by its declared inputs. This is an accounting gap, not a fertilizer prescription or measured soil depletion: forest nutrient cycling and crop residue return are not simulated. Crop mineral-fertilizer quantities use the separate global nutrient-demand calibration in [material demand accounting](../economy/MaterialDemandAccounting.md#fertilizer-nutrients-pilot). Declared water loss from controlled cultivation is counted in its elemental ledger. Methyl-chloride synthesis captures its 0.2715 kg assay remainder per 1,000 kg output as assayed `chemical_process_residue`. The input-element review list still includes flows such as planetary water returned through evapotranspiration that do not have explicit output streams; review each result against its environmental boundary before changing a recipe. The generated report is written to `engine/target/production-coverage.md`.

`managed_forestry` is an environmentally sourced biological process, not a factory requiring purchased feedstocks: its data requires surface liquid water, a `nitrogen_oxygen` atmosphere, an eligible body type and compatible terrain. The terrain share comes from the generated biome grid, area-weighted by latitude and excluding water-covered or locked tiles. Its environmental water and CO2 inputs are included in the elemental audit for C, H and O. Nitrogen in forest, crop and nursery biomass is attributed to an abstract soil nutrient pool that includes fungal exchange, microbial fixation, deposition and litter recycling. The audit excludes N for `FORESTRY`, `SOIL_CULTIVATION` and `FIBER_CULTIVATION`; it does not treat atmospheric N2 as directly absorbed. Fertilizer inputs remain modeled purchases where declared, but soil stocks and nutrient turnover are not tracked. Recipe quantities account for the catalog's rounded 11% hydrogen / 89% oxygen purified-water assay. Forest cover, age, planting and soil nutrient stocks are not modeled. The elemental audit excludes assembled ship-module output IDs because those product IDs have no elemental assays; the separate reachability audit verifies their declared assembly materials are obtainable. The fission-reactor application's legacy `requiredMaterials` list was corrected to match its declared recipe inputs after the audit found invalid collection-property names. The duplicate `space_debris_salvage` foundation/application ID was resolved by renaming the application to `space_debris_salvage_systems`.

Market settlement now lets a byproduct's real market demand create replenishment demand; it still does not run a process solely to fill empty byproduct storage when no market order or contract exists. The inventory cutoff is now `1e-12 kg`, allowing trace outputs such as the level 1 antimatter batch to survive production and sale. The all-recipes market settlement audit passes for material outputs after excluding ship modules, which are assembled at shipyards rather than sold as bulk factory commodities. Assay-dependent checks compare against the output predicted from the input assay, including legitimate zero-yield products. Balanced assay projection now requires every element in a declared standard product's composition, so a process cannot produce a compound if the source assay lacks one of its elements.

The market settlement audit includes daily replacement withdrawals from the shared 5% annual construction-material rule. It applies per material to the facility's embodied construction materials and installed equipment, so a factory can consume some of its own output when that output is an eligible replacement grade. Station, asteroid-base, surface-defense battery and space-elevator upkeep use the same annual rate through their respective local-material or market-demand paths. Residential housing uses a separate 1/60 annual replacement rate. Surface batteries derive their upkeep bill from the application-defined chassis and weapon materials captured at construction.

Processing test fixtures now declare a buyer demand for their primary outputs. This matches normal market behavior: a factory quote describes capacity, while actual production is limited by funded input, power, staffing, storage and replenishment demand. Fixtures keep output demand separate from input stock so storage-capacity checks can test both without making a process run just because its recipe exists.

The standard steelmaking-slag profile contains only calcium and oxygen by design, so the selective iron-reduction recipe yields no iron from untracked reference stock. Real BOF slag can contain iron-bearing phases such as calcium ferrites and wüstite ([ACS Environmental Science & Technology](https://pubs.acs.org/doi/10.1021/acs.est.7b00874)). Phosphorus tests now seed output demand and include both factory-held and market-held lots; they verify phosphorus transfer through pig iron and steelmaking slag into recovery and confirm that phosphorus-free slag cannot make calcium phosphate. A forestry compatibility test verifies empty purchased inputs and zero capacity on bodies without compatible water, terrain proxy or atmosphere.

The `heavy_sands` resource now has a finite mining application and a mass-balanced beneficiation stage. Zircon concentrate feeds application-defined zirconium/hafnium chlorination and magnesium reduction. The volatile chain now mines ammonia ice, carbon-dioxide ice, carbon-monoxide ice and helium gas from finite local deposits. Processors feed existing ammonia chemistry, atmospheric cultivation, methanol synthesis, fusion-fuel production and a conditional cryogen requirement in the health basket. The latest ship-system bills also give the `electronics` and `electronic_computers` applications operational consumers, so the older no-consumer list below is stale for those two applications. See [Zirconium and hafnium](ZirconiumIndustry.md) and [Volatile resources](VolatileResources.md) for process scope and limitations.

Sodium now uses prepared salt and Downs electrolysis with installed bath charges, paid makeup, chlorine processing and finite coolant-equipment recovery. The historical nitrate-based `sodium_separation` entry below is obsolete. See [Sodium metal and chlorine recovery](SodiumIndustry.md) for current definitions and focused verification.

Boron now has colemanite acid digestion, commercial acid/borax, oxide, elemental powder processing and finite matching-glass recycling. Historical raw-ore nitride and magnet-oxide shortcuts are superseded and BN now has a 44% B/56% N reference assay. See [Borates, elemental boron and recovery](BoronIndustry.md) for current definitions and focused verification.

Beryllium now has bulk bertrandite leaching, hydroxide/fluoride preparation, magnesium reduction, powder consolidation and finite pure/alloy recycling. Historical `beryllium_ore_extraction` and `beryllium_refining` references below use obsolete rich-beryl/direct-metal assumptions. See [Beryllium metal and recovery](BerylliumIndustry.md) for current definitions and focused verification.

Phosphorus now separates wet acid/fertilizer from thermal elemental production, with actual-assay steel slag recovery and saved aggregate aging. The historical direct `phosphorus_refining` entry below is obsolete. See [Phosphorus chemicals and slag recovery](PhosphorusIndustry.md) for current definitions and verification.

Rare-earth and yttrium production now has light/heavy phosphate concentration, mixed sulfates, six separated oxides, independent metal finishing and finite magnet recycling. Historical direct `rare_earth_refining`, `neodymium_separation` and `yttrium_refining` references below are obsolete. See [Rare-earth separation and yttrium](RareEarthIndustry.md) for current data and focused verification.

Lithium now separates spodumene and salar-brine carbonate production, purification, hydroxide and metal. Saved passive residence constrains evaporation lines and existing LCO recovery supplies carbonate. Historical lithium entries below use obsolete rich-ore/direct-metal references. See [Lithium industry](LithiumIndustry.md) for current data and verification limits.

Tungsten now has bulk ore, paid water recovery, APT/oxide/powder preparation, sintered parts and finite carbide/metal recovery. Historical `tungsten_ore_extraction` and `tungsten_refining` entries below use obsolete rich-ore/direct-metal references. See [Tungsten industry](TungstenIndustry.md) for current data and focused verification.

Molybdenum now has bulk copper-bearing/primary ore, differential flotation, technical oxide, conditional rhenium capture, hydrogen-reduced metal and finite alloy recovery. Historical `molybdenum_ore_mining` and `molybdenum_refining` entries below use obsolete rich-ore/shortcut references. See [Molybdenum industry](MolybdenumIndustry.md) for current data and focused verification.

Pure chromium now has an oxide-preparation/aluminothermic route and finite metal/superalloy recovery. The historical `chromium_refining` and `alloy_inconel` entries below retain obsolete batch/capital assumptions; existing ferrochrome and stainless references are unchanged. See [Chromium metal, ferrochrome and alloy recovery](ChromiumIndustry.md) for current definitions and focused verification.

Titanium now separates Kroll metal from chloride-route TiO2, with physical magnesium/chlorine regeneration and sorted recycling. Its mining, refining and aluminide applications in the historical table below have new reference bills. See [Titanium dioxide and titanium metal](TitaniumIndustry.md) for current definitions and focused verification.

Cobalt now uses integrated copper/nickel co-production and finite LCO electrode recycling. The old `cobalt_ore_extraction` and `cobalt_refining` applications in the historical table below have been removed. See [Cobalt co-production and recovery](CobaltIndustry.md) for the current definitions and focused verification.

Tin subsequently adds eight production/recycling applications and recalibrates its mine and refiner. Eight new materials distinguish concentrate, tailings, crude metal, solder, tinplate and scrap. Consumer and luxury assembly bills incorporate solder with matching compositions. See [Tin industry](TinIndustry.md). The generated table below retains its historical baseline.

Lead subsequently adds nine processing, battery and recovery applications and recalibrates its mine and refinery. Ten new materials preserve distinct concentrate, oxide, crude metal, battery and recovered streams. See [Lead industry](LeadIndustry.md) for calibration and verification. The generated table below retains its historical baseline.

Nickel subsequently adds separate laterite routes, ferronickel, HPAL intermediates, finishing, nickel-bearing stainless, finite scrap recycling and a bulk water utility. Nine applications are added and two existing nickel applications recalibrated. See [Nickel industry](NickelIndustry.md) for implementation and opening-funding limits. The generated table below retains its historical baseline.

Alloying metals and zinc subsequently add 12 applications and recalibrate three sources/refineries. Dedicated manganese supply, ferroalloys, zinc roasting, acid, galvanizing and segregated recovery are documented in [Alloying metals and zinc](AlloyingAndZinc.md). The generated table below retains its historical baseline.

Synthetic polymers and rubber subsequently add 13 process applications and recalibrate hydrocarbon extraction. Construction and municipal budgets consume their products and return finite segregated scrap. See [Synthetic polymers and rubber](PolymersAndRubber.md). The generated table below predates these additions.

Industrial glass subsequently adds six supplier and processing applications, finite cullet remelting and glazing requirements in controlled-cultivation construction. See [Industrial glass](IndustrialGlass.md). The generated catalog table below predates this addition.

Cement and construction minerals subsequently add eight quarrying and processing applications with finite opening supply and selected concrete construction consumers. Their focused verification is recorded in [Cement and construction minerals](ConstructionMinerals.md). The generated catalog table below predates this addition and is retained as its recorded baseline.

All research, installed equipment, site access, discovered declared deposits, power, workers and cash are assumed for graph closure. A graph path is not proof of funded construction, resource discovery or profitable campaign operation. Every catalog recipe also runs through the physical market-settlement test in ProductionChainAuditTest. Separate command lifecycle tests cover research, material-funded construction, reload and actual delivered products.

| Application | Definition | Missing purchased inputs | Missing construction materials | Elemental check |
|---|---|---|---|---|
| aerogel_fabrication (generation 1) | Factory | [] | [] | Conserved |
| alloy_inconel (generation 1) | Factory | [] | [] | Conserved |
| alloy_steel (generation 1) | Factory | [] | [] | Conserved |
| alloy_titanium_aluminide (generation 1) | Factory | [] | [] | Conserved |
| aluminum_ore_mining (generation 1) | Factory | [] | [] | Conserved |
| aluminum_refining (generation 1) | Factory | [] | [] | Conserved |
| automated_biosphere_macro_farms (generation 1) | Cultivation | [] | [] | Conserved |
| beryllium_ore_extraction (generation 1) | Factory | [] | [] | Conserved |
| beryllium_refining (generation 1) | Factory | [] | [] | Conserved |
| biomass_processing (generation 1) | Factory | [] | [] | Conserved |
| boron_ore_extraction (generation 1) | Factory | [] | [] | Conserved |
| cannon_ammunition_mfg (generation 1) | Factory | [] | [] | Conserved |
| carbon_mining (generation 1) | Factory | [] | [] | Conserved |
| ceramic_synthesis (generation 1) | Factory | [] | [] | Conserved |
| chromium_ore_mining (generation 1) | Factory | [] | [] | Conserved |
| chromium_refining (generation 1) | Factory | [] | [] | Conserved |
| cobalt_ore_extraction (generation 1) | Factory | [] | [] | Conserved |
| cobalt_refining (generation 1) | Factory | [] | [] | Conserved |
| consumer_goods_mfg (generation 1) | Factory | [] | [] | Conserved |
| copper_ore_mining (generation 1) | Factory | [] | [] | Conserved |
| copper_refining (generation 1) | Factory | [] | [] | Conserved |
| cryogenic_insulator_fabrication (generation 1) | Factory | [] | [] | Conserved |
| food_processing (generation 1) | Factory | [] | [] | Conserved |
| fuel_fusion_pellets (generation 1) | Factory | [] | [] | Conserved |
| gallium_bearing_ore_extraction (generation 1) | Factory | [] | [] | Conserved |
| gallium_refining (generation 1) | Factory | [] | [] | Conserved |
| gold_mining (generation 1) | Factory | [] | [] | Conserved |
| graphene_fabrication (generation 1) | Factory | [] | [] | Conserved |
| graphite_purification (generation 1) | Factory | [] | [] | Conserved |
| guided_missile_mfg (generation 1) | Factory | [] | [] | Conserved |
| helium_3_extraction (generation 1) | Factory | [] | [] | Conserved |
| hydrocarbons_mining (generation 1) | Factory | [] | [] | Conserved |
| hydrogen_liquefaction (generation 1) | Factory | [] | [] | Conserved |
| hydroponic_growth_arrays (generation 1) | Cultivation | [] | [] | Conserved |
| ice_water_treatment (generation 1) | Factory | [] | [] | Conserved |
| industrial_biomass_cultivation (generation 1) | Cultivation | [] | [] | Conserved |
| industrial_soil_cultivation (generation 1) | Cultivation | [] | [] | Conserved |
| kinetic_pd_ammunition_mfg (generation 1) | Factory | [] | [] | Conserved |
| lead_ore_extraction (generation 1) | Factory | [] | [] | Conserved |
| lead_refining (generation 1) | Factory | [] | [] | Conserved |
| lithium_ore_mining (generation 1) | Factory | [] | [] | Conserved |
| lithium_refining (generation 1) | Factory | [] | [] | Conserved |
| luxury_goods_mfg (generation 1) | Factory | [] | [] | Conserved |
| machine_tool_manufacturing (generation 1) | Factory | [] | [] | Conserved |
| machine_tool_manufacturing (generation 0) | Factory | [] | [] | Conserved |
| machine_tool_manufacturing (generation 2) | Factory | [] | [] | Conserved |
| magnesium_ore_extraction (generation 1) | Factory | [] | [] | Conserved |
| magnesium_refining (generation 1) | Factory | [] | [] | Conserved |
| mass_driver_ammunition_mfg (generation 1) | Factory | [] | [] | Conserved |
| methane_ice_extraction (generation 1) | Factory | [] | [] | Conserved |
| methane_liquefaction (generation 1) | Factory | [] | [] | Conserved |
| mining_outpost (generation 1) | Factory | [] | [] | Conserved |
| molybdenum_ore_mining (generation 1) | Factory | [] | [] | Conserved |
| molybdenum_refining (generation 1) | Factory | [] | [] | Conserved |
| nanotube_fabrication (generation 1) | Factory | [] | [] | Conserved |
| neodymium_ore_extraction (generation 1) | Factory | [] | [] | Conserved |
| neodymium_separation (generation 1) | Factory | [] | [] | Conserved |
| nickel_ore_mining (generation 1) | Factory | [] | [] | Conserved |
| nickel_refining (generation 1) | Factory | [] | [] | Conserved |
| nitrates_mining (generation 1) | Factory | [] | [] | Conserved |
| nitrogen_gas_extraction (generation 1) | Factory | [] | [] | Conserved |
| oxygen_liquefaction (generation 1) | Factory | [] | [] | Conserved |
| phosphates_mining (generation 1) | Factory | [] | [] | Conserved |
| phosphorus_refining (generation 1) | Factory | [] | [] | Conserved |
| plasmonic_alloy_synthesis (generation 1) | Factory | [] | [] | Conserved |
| platinum_ore_mining (generation 1) | Factory | [] | [] | Conserved |
| potash_mining (generation 1) | Factory | [] | [] | Conserved |
| pyro_iron_smelting (generation 1) | Factory | [] | [] | Conserved |
| radiation_hardened_semiconductor_fabrication (generation 1) | Factory | [] | [] | Conserved |
| rare_earth_fluorides_mining (generation 1) | Factory | [] | [] | Conserved |
| rare_earth_refining (generation 1) | Factory | [] | [] | Conserved |
| rp1_refining (generation 1) | Factory | [] | [] | Conserved |
| silicates_mining (generation 1) | Factory | [] | [] | Conserved |
| silicon_carbide_synthesis (generation 1) | Factory | [] | [] | Conserved |
| silicon_refining (generation 1) | Factory | [] | [] | Conserved |
| silver_ore_mining (generation 1) | Factory | [] | [] | Conserved |
| sodium_separation (generation 1) | Factory | [] | [] | Conserved |
| superconducting_cuprates (generation 1) | Factory | [] | [] | Conserved |
| surface_water_treatment (generation 1) | Factory | [] | [] | Conserved |
| synthesis_antimatter_cells (generation 1) | Factory | [] | [] | Conserved |
| synthesis_boron_nitride (generation 1) | Factory | [] | [] | Conserved |
| synthesis_metallic_hydrogen (generation 1) | Factory | [] | [] | Conserved |
| synthesis_metamaterials (generation 1) | Factory | [] | [] | Conserved |
| synthesis_monomolecular_wire (generation 1) | Factory | [] | [] | Conserved |
| synthesis_quantum_spin_glass (generation 1) | Factory | [] | [] | Conserved |
| thorium_ore_mining (generation 1) | Factory | [] | [] | Conserved |
| thorium_refining (generation 1) | Factory | [] | [] | Conserved |
| tin_ore_extraction (generation 1) | Factory | [] | [] | Conserved |
| tin_refining (generation 1) | Factory | [] | [] | Conserved |
| titanium_ore_mining (generation 1) | Factory | [] | [] | Conserved |
| titanium_refining (generation 1) | Factory | [] | [] | Conserved |
| tungsten_ore_extraction (generation 1) | Factory | [] | [] | Conserved |
| tungsten_refining (generation 1) | Factory | [] | [] | Conserved |
| uranium_ore_mining (generation 1) | Factory | [] | [] | Conserved |
| uranium_refining (generation 1) | Factory | [] | [] | Conserved |
| water_electrolysis (generation 1) | Factory | [] | [] | Conserved |
| water_ice_mining (generation 1) | Factory | [] | [] | Conserved |
| water_isotope_separation (generation 1) | Factory | [] | [] | Conserved |
| yttrium_ore_mining (generation 1) | Factory | [] | [] | Conserved |
| yttrium_refining (generation 1) | Factory | [] | [] | Conserved |
| zero_g_platinum (generation 1) | Factory | [] | [] | Conserved |
| zinc_ore_extraction (generation 1) | Factory | [] | [] | Conserved |
| zinc_refining (generation 1) | Factory | [] | [] | Conserved |

## Materials without a bulk industrial market path

| Material | Natural source declared | Applications declaring the material |
|---|---|---|
| ammonia_ice | true | [] |
| carbon_dioxide_ice | true | [] |
| carbon_monoxide_ice | true | [] |
| contained_antimatter | false | [] |
| fluoride_equivalent | false | [fluoride_recovery] |
| heavy_sands | true | [] |
| helium_gas | true | [] |
| hyperdense_neutronium | false | [] |
| iridium | true | [] |
| limestone | true | [] |
| palladium | true | [] |
| platinum_group_metals | true | [] |
| polymorphic_nanofluid | false | [] |
| radioisotopic_thermoelectric_matrix | false | [] |
| tachyon_condensate | false | [] |

## Declared hardware and construction requirements without industrial supply

| Application | Missing materials |
|---|---|

## Applications with no operational consumer

- aeroponic_nutrient_misting
- algae_carbon_scrubbing
- antimatter_bombs
- antimatter_harvesting_storage
- artificial_gravity
- asteroid_capture_processing
- automated_cargo_route_freighters
- batteries
- bioreactor_tissue_printing
- centrifugal_isotope_separation
- chemical_leaching_hydrometallurgy
- crystal_lattice_tuning
- cybernetic_augmentation
- dyson_swarm_assembly
- electronic_computers
- electronics
- emp_weapons
- fission_weapons
- flak_cannons
- fusion_reactors
- fusion_weapons
- gas_capture_scrubbing
- hyperlane_gateway_construction
- inertial_dampeners
- interplanetary_rockets
- just_in_time_logistics_networks
- launch_facilities
- microgravity_foundry
- mind_uploading_digital_immortality
- nanofabrication_matrices
- orbital_drydocks
- orbital_rockets
- plasma_weapons
- quantum_computers
- radiation_ablative_shielding
- replicators_matter_synthesizers
- singularity_reactors
- slag_processing_molecular_reclaiming
- warp_drive

Fluoride recovery produces fluoride-equivalent feed from rare-earth fluoride stock; the material is an elemental-accounting proxy and not elemental fluorine or a specified chemical. Unrecovered rare-earth and precious-metal content remains in refinery residue. The optional output currently has no downstream recipe consumer. Programmable matter now has an application-defined silicon/gallium/gold fabrication route and an advanced-sensor component bill; its production coefficients remain provisional. Hyperdense neutronium, tachyon condensate, polymorphic nanofluid and radioisotopic matrices still need defined production processes or feedstocks. An antimatter containment cell is empty hardware and does not create antimatter. Generators and drives require separate contained_antimatter stock, which has no implemented acquisition or charging path. Power, shipyards and launch services use separate application capabilities. The named opening scenario lineup remains a migration gap. No profitability assertion is made.
