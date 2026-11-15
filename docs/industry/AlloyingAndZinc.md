# Alloying metals and zinc

Trace gallium and optional physical co-recovery routes are now documented in [Gallium co-production and recovery](GalliumIndustry.md). The baseline host facilities remain available; the opening prerequisite limitation is recorded there.

## Process and evidence

The chain adds dedicated manganese extraction, high-carbon ferroalloys, manganese alloy steel, ferritic stainless steel, zinc roasting, acid supply, galvanizing and segregated recycling. Chromite and zinc mines now have industrial baselines and zinc refining requires roasted calcine.

The [International Manganese Institute](https://www.manganese.org/en/manganese-steel) describes manganese additions through ferroalloys. [Worldstainless](https://worldstainless.org/about-stainless/what-are-stainless-steels/introduction-to-stainless-steels/) identifies chromium's role in stainless steel. The [International Zinc Association](https://www.zinc.org/coatings-2/) describes zinc coatings; its [production overview](https://zinc.org.in/why_zinc/production/) and the [EPA zinc-smelting description](https://www.epa.gov/sites/default/files/2020-11/documents/c12s07.pdf) establish roasting, subsequent refining and sulfur-dioxide recovery for acid production.

Those sources establish process families. All quantities, yields, gas splits, machinery and electricity below are conserved game calibrations rather than universal recipes or complete thermodynamic models. Definitions reside in [technologies.json](../../engine/src/main/resources/technologies.json) and [materials.json](../../engine/src/main/resources/materials.json). Existing generic execution consumes the data without new named Java factory behavior.

## Reference compositions

| Material | Mass-percent reference |
| --- | --- |
| Manganese ore | Mn40 Fe10 Si10 O40 |
| Existing chromite ore | Cr46 Fe25 O29 |
| Ferromanganese | Mn75 Fe18 C7 |
| Ferrochromium | Cr65 Fe28 C7 |
| Manganese alloy steel | Fe98.2 Mn1 C0.8 |
| Ferritic stainless steel | Fe80.92 Cr18 Mn1 C0.08 |
| Existing zinc ore | Zn67 S33 |
| Zinc calcine | Zn65 O16 mass ratio, normalized to 100% |
| Galvanized steel | 97% existing steel substrate and 3% zinc |

Deposits retain their actual assays. Manganese rail/wear steel is distinct from ordinary structural steel and Hadfield grades. Stainless is a nickel-free ferritic reference. Galvanized substrate retains the existing steel proxy's carbon allowance. Composition alone does not certify corrosion resistance, mechanical suitability or coating quality.

## Daily production

Every affected application has a 1,000-operator size-one baseline. Manganese, chromite and zinc mines each extract 500 t/day from finite discovered deposits using 20 MWh. Existing chromite/zinc site-environment rules are preserved.

| Application | Inputs in tonnes | Market outputs in tonnes | Owned residue in tonnes | Electricity |
| --- | --- | --- | --- | ---: |
| `ferromanganese_smelting` | 208.333333 Mn ore, 60 coke and 10 limestone | 100 FeMn, 90 CO and 4.4 CO2 | 83.933333 | 350 MWh |
| `ferrochromium_smelting` | 160 chromite, 40 coke and 10 limestone | 100 FeCr, 70 CO and 4.4 CO2 | 35.6 | 450 MWh |
| `manganese_steel_alloying` | 97.96 pure iron, 1.333333 FeMn and 0.706667 coke | 100 Mn alloy steel | None at reference assay | 80 MWh |
| `ferritic_stainless_steelmaking` | 72.926154 pure iron, 27.692308 FeCr, 1.333333 FeMn, 1 limestone and 5.204786 oxygen | 100 stainless and 7.596581 CO2 | 0.56 | 100 MWh |
| `zinc_ore_roasting` | 100 Zn ore and 49.492308 oxygen | 83.492308 calcine and 66 SO2 | None at reference assay | 30 MWh |
| Updated `zinc_refining` | 125.874126 calcine and 1 acid makeup | 100 zinc and 24.615385 oxygen | 2.258741 | 400 MWh |
| `sulfuric_acid_production` | 65.306122 SO2, 16.141002 oxygen and 18.552876 water | 100 acid equivalent | None at reference assay | 20 MWh |
| `galvanizing_flux_synthesis` | 0.477941 zinc and 0.536765 HCl | 1 flux and 0.014706 hydrogen | None at reference assay | 1 MWh |
| `hot_dip_galvanizing` | 97 steel, 3 zinc, 0.5 HCl makeup and 0.2 flux makeup | 100 galvanized steel | 0.7 | 30 MWh |

Coke supplies purchased reducing/alloying carbon. Electrical ratings include provisional process heat and auxiliaries. Gas splits and residual compositions do not model complete mineral phases or heat recovery. Actual assays constrain conforming product and retain impurities. Stainless requires oxygen to remove excess carbon from its ferroalloys; missing oxygen blocks operation.

Raw zinc sulfide cannot bypass roasting. Calcine is distinct from qualified ZnO activator stock. Zinc refining aggregates leaching, purification and electrowinning with an installed 20 t acid charge and separate daily makeup. The oxygen output is a conserved net-process proxy rather than a complete electrolyte simulation. Sulfuric acid uses an H2SO4 equivalent and the game's existing water assay; solution concentration and catalyst details remain uncalibrated.

Galvanizing construction includes a separate 50 t zinc bath, 10 t HCl charge and 5 t flux charge. Flux is a zinc-chloride equivalent. Ammonium salts, detailed cleaning chemistry and bath condition remain future work. Spent material stays in residue. Installed charges are construction materials rather than independently managed runtime tanks.

## Recovered zinc chloride

Photovoltaic silver recovery produces a secondary zinc chloride stream when zinc cementation is selected. The separate photovoltaic_zinc_chloride_electrolysis application now has ten researchable generations. The recipes vary the converted fraction, retained zinc chloride and energy requirement in application data. Level 7 is the provisional current-day benchmark. The 95% game yield is informed by Bureau of Mines cell results, not equated directly with current efficiency: one 360-amp run reached nearly 100%, while a different 1,500-amp run averaged 95%. Levels 8 to 10 are forward projections and level 10 exceeds current demonstrated recovery.

| Application level | Zinc chloride converted | Energy per 1,000 kg feed |
| ---: | ---: | ---: |
| 1 | 80% | 5,000 kWh |
| 2 | 82% | 4,500 kWh |
| 3 | 84% | 4,100 kWh |
| 4 | 87% | 3,700 kWh |
| 5 | 90% | 3,400 kWh |
| 6 | 93% | 3,000 kWh |
| 7 | 95% | 2,500 kWh |
| 8 | 97% | 2,350 kWh |
| 9 | 98.5% | 2,200 kWh |
| 10 | 99.5% | 2,000 kWh |

At level 7, 1,000 kg feed yields 455.81 kg refined zinc, 494.19 kg chlorine and 50 kg unconverted zinc chloride. At level 1, the same batch yields 383.84 kg zinc, 416.16 kg chlorine and 200 kg zinc chloride for a later pass. The full 1,000 kg zinc chloride recipe at level 7 uses 500 kg each of sodium chloride and lithium chloride as installed fused-salt bath inventory. Salt charge, energy values and efficiencies above are provisional game assumptions.

The Bureau of Mines investigated fused-salt electrolysis of purified zinc chloride to obtain molten zinc and chlorine for recycle. Its report notes that supporting alkali-metal chlorides are needed to improve conductivity and reduce fuming ([Bureau of Mines technical report](https://ntrl.ntis.gov/NTRL/dashboard/searchResults/titleDetail/PB252517.xhtml)). This is a secondary recycling route, not a replacement for the zinc ore roasting and calcine refining chain. Detailed bath purification, salt makeup and chlorine storage remain outside the current batch abstraction.

Photovoltaic recovery factories schedule from local demand for their useful outputs. The mechanical recycler treats glass cullet, cell recyclate and recovered metal scrap as saleable coproducts, so demand for any one stream can run the shared batch. Cell purification is scheduled by silicon demand; aluminum hydroxide, silver chloride and lead oxide are coproducts from that batch. These demand paths come from installed local consumer factories and require no manual batch orders.

The recovered-material route has production sources for its required feeds; no dedicated reagent factories are needed solely for photovoltaic recycling.

| Feedstock | Existing production route |
| --- | --- |
| Used photovoltaic panels | Solar-station decommissioning recovers installed panel stock for recycling |
| Caustic soda | `caustic_soda_production` |
| Nitric acid | `industrial_nitric_acid_synthesis` |
| Purified phosphoric acid | `phosphoric_acid_purification` or `thermal_phosphoric_acid_production` |
| Hydrochloric acid | `hydrogen_chloride_synthesis` |
| Refined zinc | `zinc_refining`; photovoltaic zinc chloride electrolysis also recovers reusable zinc |
| Carbon monoxide | Existing smelting and reduction applications, including `ferromanganese_smelting` |

Recovered cell recyclate, silver chloride and lead oxide are outputs of the photovoltaic recycling and purification applications themselves. Inputs and recovered stock remain local to each body's market until transported elsewhere.

Mechanical recycling outputs also reconnect to existing material loops:

| Recovered stream | Existing reuse application |
| --- | --- |
| Glass cullet | `glass_cullet_remelting` |
| Aluminum scrap | `aluminum_scrap_refining` |
| Copper scrap | `copper_scrap_refining` |
| Cell recyclate | `photovoltaic_cell_silicon_purification` |

The assay-matched vapor from photovoltaic aluminum-hydroxide calcination is typed as gas in material data so the existing orbital gas-reclamation capacity can capture it. Its composition and recipe yield are unchanged.

## Capital and construction

Each size-one application requires 10,000 t steel, 200 t aluminum, 100 t copper and 5 t electronic-grade silicon. Processing plants additionally require 20 t industrial glass, 20 t PE, 10 t PP and 10 t industrial rubber for utility equipment. Process charges and machinery are additional. Mines retain metal-based construction.

| Application | Installed metalworking machinery | Additional concrete |
| --- | ---: | ---: |
| Each ore mine | 5,000 t | None |
| Ferromanganese furnace | 15,000 t | 15,000 t |
| Ferrochromium furnace | 18,000 t | 15,000 t |
| Manganese steel works | 12,000 t | 10,000 t |
| Stainless works | 18,000 t | 15,000 t |
| Zinc roaster | 10,000 t | 10,000 t |
| Zinc refinery | 15,000 t | 12,000 t |
| Sulfuric acid plant | 8,000 t | 8,000 t |
| Flux synthesis | 3,000 t | 3,000 t |
| Galvanizing line | 12,000 t | 10,000 t |
| Each segregated steel recycler | 10,000 t | 8,000 t |

Sizes 1 to 10 scale capacity, crew, machinery, materials and work by `1.9^(size - 1)`. Size-one construction requires 2,000,000 work and 1,000,000 cumulative expansion work. Shared construction crews have 1,000 workers and retain 100 t tools. New applications require gravity of at least 0.01 m/s2. Prerequisites remain application-defined.

One ferrochromium plant therefore requires 43,365 t of declared materials and machinery before power-generation assets, supporting suppliers, construction-team equipment, shipping, wages and operating reserves. This is an application-bill requirement. See [Homeworld industrial depth](../world/HomeworldIndustrialDepth.md).

| Size-one construction consumer | Mn alloy steel | Stainless | Galvanized steel |
| --- | ---: | ---: | ---: |
| Primary glassworks | 500 t | 100 t | 200 t |
| Zinc oxide production | None | 100 t | 100 t |
| Hydroponic arrays | None | 0.25 t | 0.50 t |
| Biosphere macro farms | None | 1 t | 2 t |
| Petrochemical cracker | 1,000 t | 1,000 t | 500 t |

These are reference construction/equipment allowances, not certification for every thermal or chemical environment. Specialized materials supplement existing steel bills. Imported seed equipment may be needed before a new site's complete supplier network exists.

## Recycling and opening supply

Public maintenance purchases the distinct grades and returns 85% of retired manganese/galvanized steel and 90% of retired stainless as their own segregated scrap. Actual alloys and coating survive; uncollected elements stay in municipal waste. Municipal wear still follows sector policy without a corrosion-protection service-life bonus.

| Application | Actual daily feed | Products | Owned residue | Electricity |
| --- | --- | --- | --- | ---: |
| `stainless_steel_remelting` | 100 t stainless scrap | 98 t stainless | 2 t | 80 MWh |
| `manganese_steel_remelting` | 100 t Mn-steel scrap | 98 t Mn alloy steel | 2 t | 60 MWh |
| `galvanized_steel_recovery` | 100 t galvanized scrap | 95 t ordinary steel scrap and 2.7 t zinc | 2.3 t | 120 MWh |

Actual assays limit recovery and empty scrap markets stop production. De-coating, vapor capture and detailed residue treatment remain aggregated.

The Contemporary Terran [opening profile](../../engine/src/main/resources/opening_industry.json) selects manganese steel, stainless and galvanizing. Bounded planning derives physical iron, steel, ferroalloy, ore, coke, acid, flux, oxygen and power suppliers. Old chromite/zinc mines and zinc refining assets are replaced. Deposits, startup supplies and treasury-funded operating accounts remain finite. Other starting selections read the updated applications without a new district. Recyclers receive no free scrap.

## Verification and limits

One focused `AlloyingZincIndustryTest` check passed across all 15 affected definitions, conservation, finite extraction, electricity, size-10 bills, installed charges, paid shortages, missing oxygen, incompatible ore, lean chromite and opening suppliers. Quarter zinc supply gives quarter galvanizing output and energy. Both municipal checks pass with explicit segregated-alloy scrap assertions. No full suite or long simulation ran.

Pure chromium recovery and the tungsten-route manganese coproduct retain older definitions. This adds ferroalloy supply rather than recalibrating every pure-metal process. Mineral chemistry, absolute prices, operating-reserve caps, profit and a measured homeworld/colony cost gap remain outstanding. See [Remaining factory work](FactoryRemainingWork.md).
