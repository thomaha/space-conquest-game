# Industrial glass

## Process and evidence

Ordinary soda-lime glass now has application-defined silica preparation, natural soda ash supply, carbonate extraction, electric melting and cullet remelting. `industrial_glass` is a formed and annealed glazing proxy. It does not represent electronic-grade silicon, optical glass, armored glazing or a certified pressure hull.

[Glass Alliance Europe](https://glassallianceeurope.eu/the-world-of-glass/) identifies silica sand, soda ash, limestone, dolomite and recycled glass as common inputs. [Glass for Europe](https://glassforeurope.com/from-sand-to-flat-glass/) describes soda-lime glass composition and the use of cullet. [USGS soda ash information](https://www.usgs.gov/centers/national-minerals-information-center/soda-ash-statistics-and-information) distinguishes natural trona-derived sodium carbonate from synthetic production. [Sisecam's natural soda ash description](https://www.sisecamusa.com/en/products/soda-ash) establishes an actual mine-to-refinery supply route.

Those references establish the process families. The exact compositions, quantities, energy, staffing, machinery and rejection rates below are explicit game calibrations rather than universal industrial averages. The chosen glass is a simplified 72% SiO2, 14% Na2O, 10% CaO and 4% MgO oxide-equivalent mixture. Minor constituents, color, fining agents and optical defects are not resolved.

For contemporary demand calibration, see the provisional [global glass reference](../economy/MaterialDemandAccounting.md#glass-pilot) and [`glass_demand_reference.json`](../../engine/src/main/resources/glass_demand_reference.json). Current estimates vary significantly by year and whether figures mean actual production, product output or installed furnace capacity. The reference does not change the existing factory recipes or imply that all glass types can use this industrial-glass route.

Definitions reside in [technologies.json](../../engine/src/main/resources/technologies.json) and [materials.json](../../engine/src/main/resources/materials.json). Existing generic extraction, refinery recovery, construction and market execution implement the chain. No named glass behavior was added to Java consumers.

## Mineral and chemical suppliers

Quantities are per full size-one daily batch. Every new application has 1,000 operators.

| Application | Inputs or finite source | Products | Electricity |
| --- | --- | --- | ---: |
| `glass_sand_preparation` | 100 t existing furnace quartz | 98.571429 t glass sand and 1.428571 t owned residue | 4 MWh |
| `dolomite_quarrying` | Discovered dolomite deposit | 100 t assayed dolomite | 3 MWh |
| `trona_mining` | Discovered trona deposit | 100 t assayed trona | 3 MWh |
| `soda_ash_refining` | 100 t trona | 70.353982 t soda ash, 9.734513 t CO2 and 19.911504 t water vapor | 40 MWh |

Glass sand is a pure-SiO2-equivalent reference commodity. The existing quartz assay contains 46% Si, 53.5% O and 0.5% Fe. Generic recovery therefore rejects iron and excess oxygen into finite owned residue. The preparation application aggregates crushing and beneficiation; it does not claim that elemental balance alone proves a viable mineral separation. Actual feed assays determine conforming output. Construction aggregate and generic silicates cannot replace the declared quartz input automatically.

Dolomite uses the CaMg(CO3)2 reference ratio Ca40 Mg24 C24 O96. Trona uses a sodium sesquicarbonate dihydrate equivalent. For conservation with the game's existing 11% H water assay, its reference mass units are Na69 C24 H4.95 O128.05. Calcination produces 159 mass units sodium carbonate, 22 CO2 and 45 water vapor per 226 mass units trona. Soda ash uses Na46 C12 O48, distinct from caustic soda and rock salt.

The 40 MWh soda ash rating includes provisional electric process heat and auxiliaries. Detailed dissolution, crystallization, circulating liquor, wash-water makeup and mineral-dependent treatment are not calibrated. This initial natural-trona application does not implement the synthetic Solvay ammonia circuit. Undeclared impurities remain in refinery residue rather than becoming saleable reference-grade product.

## Primary glass production

The following reference bill is per **100 t gross melted glass**, yielding 95 t finished industrial glass and 5 t recoverable offcuts:

| Input | Tonnes |
| --- | ---: |
| Prepared glass sand | 72.000000 |
| Soda ash | 23.935484 |
| Dolomite | 18.400000 |
| Limestone | 7.857143 |
| Total | 122.192627 |

| Product | Tonnes |
| --- | ---: |
| Industrial glass | 95.000000 |
| Glass cullet | 5.000000 |
| Carbon dioxide | 22.192627 |
| Total | 122.192627 |

`industrial_glass_manufacturing` processes five reference batches per rated size-one day: 500 t gross glass becomes 475 t finished glass and 25 t cullet. Its actual work definition contains one daily batch at these combined quantities. Carbonate carbon leaves as approximately 110.963 t CO2/day rather than disappearing or remaining in the reference glass. Production offcuts have the same reference elemental composition as the finished material.

The electric heat allowance is provisionally 5 GJ/t gross glass, plus 100 kWh/t auxiliary electricity. Together these require 744.444 MWh per full size-one day. The rating includes electric process heat; there is no additional hidden fuel bill. It is not a measured fleet-wide glass-industry average. Gas-fired furnaces, combustion oxygen and nitrogen, continuous-furnace heat retention and restart costs would need additional definitions.

Forming, annealing and trimming are included in the reference process. A float-tin bath, forming-line atmosphere, tempering, lamination and certified optical or mechanical quality are not separately simulated. Actual assay recovery retains contaminants and constrains conforming product. Extra elements do not provide permission to substitute unrelated input commodities or bypass sand preparation.

## Finite cullet recycling

`glass_cullet_remelting` consumes 510 t actual cullet to produce 500 t industrial glass daily. Its provisional reference recovery is 500/510; the remaining 10 t stays in owned refinery residue even for clean reference cullet. This residue is not automatically returned as new market cullet.

The remelter uses 4 GJ/t product of electric heat plus 100 kWh/t auxiliaries, totaling 605.556 MWh per full size-one day. The lower heat allowance is a game assumption informed by avoiding raw-batch carbonate decomposition; it is not a universal recycling saving.

No scrap appears for free. Primary production supplies finite offcuts through normal stock and sales. Retired public assets, photovoltaic panels and collected discarded household goods can also provide glass cullet from their actual recorded material. Household policy currently sends 22% of retired goods to collection; this is a provisional global proxy, not a glass-specific collection rate. Consumer-goods refurbishment returns 10% of collected mass for reuse and sends 90% to the material sorter. For each tonne of that residue, `consumer_goods_scrap_sorting` recovers 102 kg glass cullet, or 85% of its modeled 120 kg glazing content. This equals 91.8 kg cullet per tonne of original discarded goods before collection losses. The remaining glass and mixed materials stay in the owned dismantling residue. Thus the 85% is a process yield after collection, not a worldwide recycling share. This route does not represent glass packaging, which has no separate household product stream yet.

A 2025 global beverage-container study estimates that 44% of glass bottles placed on the market were collected for recycling and 41.5% were recycled. Direct country data represented 84.1% of the glass-bottle market; regional estimates raised the coverage to 88.7%. The study applies estimated sorting losses for countries without a measured recycling rate and notes data-quality gaps. These bottle-specific figures are a better baseline for a future packaging-return stream than the generic household durable proxy, but they do not cover flat glass, fiberglass or specialty glass. [International Aluminium Institute and Eunomia global beverage-container dataset](https://international-aluminium.org/resources/global-beverage-container-recycling-dataset/)

The Contemporary output target currently allocates 23% of industrial-glass production to the cullet remelting route, based on the global recycled-content benchmark. The opening plan seeds a finite 30-day cullet input reserve; this is initial stock, not a continuing source. Primary manufacturing offcuts and modeled end-of-life flows must cover the remelter after that reserve is consumed. Since container packaging is not represented and household durable glass is only a limited feed, long-run coverage of the 23% share has not been established. Treat the share as a calibration target until the modeled waste streams and return routes balance it; do not interpret the opening stock as recurring imported scrap. The scenario's startup funding should also be reviewed to confirm how this initial stock is financed. Missing cullet stops remelting. Contaminated cullet retains its assay: 2% Fe contamination lowers the reference 500 t recovered glass to 490 t, retaining all 10.2 t iron and unrecovered glass constituents in residue. Only declared conforming glass is sold as the standard product.

## Construction and size scaling

All new generation-1 applications retain a 1,000-person size-one crew. Sizes 1 to 10 use `1.9^(size - 1)` for capacity, machinery, construction materials and work. Each size-one plant requires 10,000 t steel, 200 t aluminum, 100 t copper and 5 t electronic-grade silicon, plus the concrete below. Installed machinery is additional.

| Application | Installed metalworking machinery | Additional precast concrete |
| --- | ---: | ---: |
| Glass sand preparation | 3,000 t | 2,000 t |
| Dolomite quarry | 3,000 t | None |
| Trona mine | 3,000 t | None |
| Soda ash refinery | 5,000 t | 3,000 t |
| Primary glassworks | 15,000 t | 12,000 t |
| Cullet remelter | 8,000 t | 8,000 t |

Size-one construction requires 2,000,000 work with 1,000,000 cumulative expansion work. Shared construction crews retain 100 t reusable tools, 1,000 workers and 10,000 work/day. New plants require gravity of at least 0.01 m/s2. Generation prerequisites include industrial production and electricity. Primary glassmaking additionally requires sand preparation and soda ash refining; remelting requires primary glassmaking research.

Hydroponic growth arrays now require 2.5 t industrial glass per size-one construction bill and biosphere macro farms require 20 t. These are enclosure and equipment glazing allowances, not exposure-rated pressure hulls. They scale with factory size and are additional to existing structural, polymer and working-fluid requirements. Existing growing recipes and operating energy are unchanged. Broader application to habitation, solar equipment and electronics remains separate content work.

## Opening supply and verification

The Contemporary Terran [opening profile](../../engine/src/main/resources/opening_industry.json) targets 24.096 kg of industrial glass per resident annually, the midpoint of the provisional 190–210 Mt global range at 8.3 billion people. It plans 77% of this output through primary glassworks and 23% through cullet remelting. A 30-day finite opening cullet reserve represents legacy post-consumer material; it is not a recurring source. Existing bounded planning derives sand preparation, quartz, trona, soda ash, dolomite, limestone and electricity supply, using finite deposits, startup buffers and treasury-funded operating accounts. Other opening scenarios retain their existing setup.

The 23% recycled-output share is an opening calibration target, not a guaranteed operating rate. The model can now recover glass from retired buildings, panels and household durables, but has no dedicated container-glass product or its post-consumer discard flow. Actual recovered supply therefore depends on the finite stock, age and replacement of represented assets and may fall below the target. The midpoint and split can be revised when a consistent global production series is available.

`GlassIndustryTest` passed one focused check covering all six applications, reference elemental conservation, finite extraction, actual energy, paid input shortages, contaminated cullet, size-10 material and machinery bills, cultivation glazing requirements and opening suppliers. A quarter soda ash supply yields a quarter primary output, offcuts and electricity. Untreated quartz cannot bypass prepared sand and an empty cullet market cannot produce recycled glass. No full suite or long simulation ran.

Operating-reserve caps, absolute prices, ongoing profitability, optical quality and long-term market demand remain unbalanced or unmodeled. See [Remaining factory work](FactoryRemainingWork.md). Synthetic polymers and rubber now have [separate documented chains](PolymersAndRubber.md), including utility materials in primary-glassworks construction. Steel alloying and corrosion protection are the next material group.
