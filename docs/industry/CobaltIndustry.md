# Cobalt co-production and recovery

## Scope

Cobalt is recovered within copper and nickel processing rather than through a standalone cobalt mine/refinery chain. The old `cobalt_ore_extraction` and `cobalt_refining` applications are removed. Twelve new application-defined stages cover copper-cobalt ore, integrated metal recovery, nickel/cobalt HPAL, recovery from the existing nickel MHP stream, LCO electrode manufacture and finite recycling. Shared execution consumes application data without cobalt-specific Java branches.

The [USGS supply study](https://pubs.usgs.gov/sir/2011/5084/) describes cobalt supply as linked to copper and nickel extraction and processing. The [Tenke project assessment](https://www3.dfc.gov/environment/eia/tenke/Volume%20E%20General%20Appendices.pdf) describes cobalt hydroxide as an intermediate and sulfuric acid/SO2 infrastructure. The [EPA recycling description](https://www.epa.gov/hw/lithium-ion-battery-recycling) distinguishes electrode black mass from downstream recovery of cobalt, nickel and lithium. These sources support the route distinctions; the user's supplied batch figures remain provisional game calibration. Current global market shares are not simulated or treated as fixed production ratios.

Separate physical recovery and finishing operations still exist within integrated processing. They do not grant a generic cobalt refinery that accepts arbitrary ore. Purchased acid, reducing agents, electricity, steam, money and actual local feedstocks constrain output. All remaining elements stay in owned assayed residues rather than disappearing into a prescribed waste percentage.

## Copper-cobalt reference

| Application | Daily feed | Products | Electricity |
| --- | --- | --- | ---: |
| `copper_cobalt_mining` | Finite local discovered deposit | 500 t actual ore | 20 MWh |
| `copper_cobalt_concentration` | 50,000 t ore | 5,000 t concentrate and 45,000 t tailings | 50 MWh |
| `copper_cobalt_leaching` | 5,000 t concentrate, 1,500 t sulfuric acid, 125 t SO2 and 1,000 t limestone | 100 t Co, 2,100 t copper-equivalent cathode feed, 4.5 t arsenic, 440 t CO2 and 4,980.5 t retained residue | 700 MWh |
| `copper_cobalt_electrowinning` | 2,100 t cathode feed | 2,000 t copper and 100 t retained residue | 150 MWh |

Reference ore contains 4.5% Cu, 0.25% Co and 0.01% As, alongside iron, sulfur, silicon and oxygen. Its 50,000 t contains 2,250 t copper and 125 t cobalt before losses. Concentration retains 2,137.5 t copper and 117.5 t cobalt in the concentrate. Overall final recoveries are approximately 88.89% for copper and 80% for cobalt. Different assays retain their actual elemental grades through concentration and subsequent recovery.

The processing route uses **900 MWh per 100 t Co plus 2,000 t Cu**, excluding extraction and upstream chemical/power supply. One hundred reference mine units supply the daily ore and add 2,000 MWh. The supplied 47,500 t tailings estimate is not imposed: retained solids across concentration and processing total **50,080.5 t**, including purchased reagent mass. The feed and reagent totals equal metals, declared CO2 and residues.

Arsenic no longer depends on the removed cobalt-arsenide refinery: this copper-cobalt circuit recovers 4.5 t from 5 t physically present, retaining the remainder in residue. Arsenic handling and sale do not imply environmental treatment or a certified purity. The old `cobalt_ore` material remains an unprocessed legacy mineral definition rather than a current standalone industrial route.

The cathode feed is a copper-equivalent process proxy, not a resolved dissolved electrolyte. Metal finishing, solution purification and aggregate electrical process work are included in the integrated bills. Water circulation, individual redox steps, flotation makeup, organic extractants, electrode wear and detailed heat balances remain uncalibrated.

## Nickel-cobalt HPAL reference

The existing `nickel_limonite_ore` contains 1.2% Ni and 0.1% Co. The cobalt-focused reference uses **110,000 t ore**, containing 1,320 t Ni and 110 t Co, so a 100 t cobalt product allows physical losses.

| Application | Daily feed | Products | Electricity |
| --- | --- | --- | ---: |
| `cobalt_hpal_leaching` | 110,000 t limonite, 32,000 t sulfuric acid, 25,000 t limestone and 20,000 t physical process steam | 2,625 t cobalt-rich MHP, 11,000 t CO2 and 173,375 t retained wet residue | 22,000 MWh |
| `cobalt_mhp_separation` | 2,625 t cobalt-rich MHP | 1,000 t Ni, 100 t Co and 1,525 t retained residue | 1,500 MWh |

This MHP is a separate reference containing 40% Ni and 4% Co, with Mg, H and O retained in its composition. It carries 1,050 t Ni and 105 t Co into joint finishing. The remaining metals stay in leach or finishing residues. The route does not silently turn the existing nickel-oriented 40% Ni/1% Co MHP into this different grade.

The **23,500 MWh** electrical allowance is provisional calibration derived from the scale of the existing nickel process. The user supplied no numeric HPAL energy total. Physical steam is an additional purchased input supplied by the existing steam application with its own water, fuel, oxygen and electricity costs. Neither electricity nor a quantity of steam independently certifies a 250°C autoclave heat balance.

The supplied 95,000 t waste figure cannot describe this complete wet mass flow. Acid, limestone and steam also enter physical custody; retained wet residues across the two stages total **174,900 t**, with a separate 11,000 t carbonate CO2 output. Dry solids, entrained water, dissolved salts and circulating liquor are not independently resolved. No free regenerated acid or purified-water output is granted.

## Recovery from existing nickel industry

`nickel_mhp_cobalt_separation` is an alternative integrated nickel finishing application using the existing **250 t nickel MHP** and its existing **166.951 t acid** bill. It preserves **263.543 t nickel sulfate** for the existing nickel metal-finishing route and adds **2.375 t refined cobalt** from the feed's 2.5 t Co, consuming 332.5 MWh.

This extends the physical use of the existing MHP commodity without changing the existing HPAL or nickel-sulfate recipes. Both processing alternatives consume their purchased feed; the same MHP cannot yield nickel through one route and a second unpurchased cobalt batch through another. Legacy nickel finishing can still retain cobalt in its residue if that application is selected. Opening scenario facilities are not automatically switched or expanded by this work.

## Electrode demand and finite recycling

`lco_cathode_manufacturing` now physically combines **110 t cobalt**, **68.983 t purified lithium carbonate** and **44.746 t oxygen** into **182.712 t LiCoO2** and **41.017 t CO2** using 150 MWh. This carbonate feed replaces the earlier elemental-lithium reference; see [Lithium industry](LithiumIndustry.md). `lco_electrode_assembly` combines this cathode material with **200 t carbon, 40 t copper, 40 t aluminum and 37.288 t polypropylene** into **500 t electrode assemblies** using 50 MWh.

These assemblies model electrode material custody, not complete usable batteries. Electrolytes, separators, battery management, cell qualification and energy-storage capabilities are not granted. Health, education and infrastructure budgets buy the assemblies through the existing paid public-material mechanism. Finite asset retirement returns 80% as composition-matching spent electrodes; uncollected elements remain in public waste custody. No battery capacity or new ship battery technology is inferred from these commodities.

| Application | Daily inputs | Products | Electricity |
| --- | --- | --- | ---: |
| `lco_electrode_shredding` | 500 t spent sorted electrodes | 400 t LCO black mass, 36 t copper scrap, 36 t aluminum scrap and 28 t polypropylene scrap | 20 MWh |
| `lco_black_mass_leaching` | 400 t black mass, 400 t acid, 50 t SO2, 100 t limestone, 100 t water and 3.559 t hydrogen | 100 t Co, 52.857 t lithium carbonate, 3.5 t each copper/aluminum scrap, 190 t carbon and 703.702 t retained residue | 240 MWh |
| `cobalt_scrap_remelting` | 105 t sorted pure-Co-equivalent scrap | 100 t cobalt and 5 t retained residue | 50 MWh |

The selected LCO black mass contains **110 t Co** and **13.051 t Li** before losses. Its lithium carbonate product contains 10 t Li and is not refined lithium metal. Other metals and carbon remain separate products or residue. Hydrogen is a physical paid finishing/reduction input; without it the integrated recycling recipe stops.

Shredding and black-mass treatment consume **260 MWh**, approximately 71.1% below the copper-cobalt processing electrical allowance. This comparison excludes upstream hydrogen/chemical production, collection and transport. It is not a universal energy or lifecycle-emissions saving. Lower-cobalt NMC chemistry, complete battery manufacturing/dismantling and mixed-chemistry sorting remain separate work rather than accepting arbitrary battery scrap at the LCO grade.

## Capital, availability and verification

Every new application declares 1,000 reference operating workers, physical construction materials and work, installed machinery and research requirements. Size-one installed machine-tool equivalents range from 6,000 t for sorted scrap remelting to 60,000 t for HPAL. HPAL additionally declares 500 t titanium and 20,000 t water in its capital bill. These are application-owned provisional machinery equivalents; shared sizes 1 to 10 scale equipment, construction, work and capacity with `1.9^(size - 1)`.

The Sol scenario declares a finite undiscovered Earth copper-cobalt resource through the shared geological seeder. Extraction requires discovery, site access and funded equipment. Resource richness and available production capacity are independent. Opening districts, alternate nickel finishing selection, sustained procurement, chemical circulation, funding caps and profitability remain uncalibrated.

`CobaltIndustryTest` passed two focused checks covering all twelve applications, element conservation, paid production, copper/nickel co-products, actual lean/rich feed, finite deposits and scrap, steam/hydrogen/electricity limits, public recovery links and application-owned size scaling. It also asserts that the old standalone cobalt applications are absent. The unchanged nickel recipes were read but no full suite or long campaign simulation was run. Titanium dioxide and metal now have [separate industrial routes](TitaniumIndustry.md). Pure chromium now has a separate [oxide/metal chain](ChromiumIndustry.md); see [Remaining factory work](FactoryRemainingWork.md).
