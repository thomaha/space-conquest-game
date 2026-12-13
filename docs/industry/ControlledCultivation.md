# Controlled cultivation

Hydroponics and macro farms now use application-defined generation 1 machinery and shared sizes 1 to 10. The same multiplier scales production, enclosure materials, growing area, footprint, volume and station slots. References to the original tier model below describe the earlier implementation. See [Food and cultivation development](FoodFactoryDevelopment.md).

Implemented on 16 October 2026. Hydroponic growth arrays and automated biosphere macro farms now have researchable, application-owned farming definitions. They share cultivation, construction, work, power and marketplace settlement with outdoor farming. Food processing remains a separate factory operation. No named farm behavior is selected in the production executor.

The baseline hydroponic application supplies 25% autonomous work and can be staffed for the remainder. The `fully_automated_hydroponic_growth_arrays` application raises that share to 100%; it requires both hydroponic growth arrays and supply-chain automation, which itself requires robotics and electricity. Its crop yields, input recipe, growing time, enclosure and utility use match the baseline plant. Full automation removes the operator requirement only: it still needs funded inputs, electricity, water recovery equipment and the complete growth cycle.

## Applications and space

| Requirement per installed line at tier 1 | Hydroponic growth arrays | Automated biosphere macro farms |
| --- | ---: | ---: |
| Growing cycle | 28 days | 42 days |
| Growing area | 1,000 m² | 4,000 m² |
| Ground footprint | 250 m² | 2,000 m² |
| Enclosed volume | 2,000 m³ | 12,000 m³ |
| Orbital station slots | 4 | Ground only |
| Reference operators | 4 farmers | 4 farmers |
| Autonomous share of rated work | 25% | 75% |
| Work units per full batch | 1,000 | 1,000 |
| Working water charged during construction | 2,000 kg | 8,000 kg |

These controlled-environment lines are a separate machinery case from field farms. They do not use combines or potato harvesters: crops grow in a fixed enclosure and can be harvested in staggered batches. A baseline hydroponic line covers 0.1 ha of growing area and declares 500 kg of generic `machinery`. The supplied reference puts modular stationary seeding, transplanting, harvesting and washing lines at roughly 500–3,000 kg, so the baseline allowance is plausible at the low end for crop handling. The fully automated application already doubles this to 1,000 kg while raising autonomous work from 25% to 100%; that is within the cited stationary-line range and the increment is also comparable in mass to a small picking robot. These comparisons do not establish equivalent throughput or validate the whole installation: racks, lighting, pumps, climate control and nutrient delivery have separate construction and operating requirements. Vine-crop picking robots (about 150–800 kg and 15–30 kg/hour) and high-throughput fodder systems describe different crop layouts and should not be used as universal hydroponic coefficients. The game currently folds automation hardware into generic machinery rather than identifying robots or control equipment separately. Calibrate hydroponic machinery separately from the seasonal shared fleet for outdoor crops.

The current installation bills imply 5,000 kg of generic machinery per growing hectare for baseline hydroponics and biosphere farms, and 10,000 kg/ha for fully automated hydroponics. At 5% annual replacement, these generic-machinery amounts are 250 and 500 kg/ha/year, or 685 and 1,369 g/ha per day using the configured 365.25-day year. The application bills also include typed metalworking tools: 100 kg for each hydroponic line and 400 kg for each biosphere line. Including those raises total installed equipment to 6,000 kg/ha for baseline hydroponics and biosphere farms and 11,000 kg/ha for fully automated hydroponics; their respective replacement flows are 300, 300 and 550 kg/ha/year, or about 821, 821 and 1,506 g/ha per day. Facility maintenance includes both generic and typed installed equipment. These are derived game values, not equipment-weight benchmarks: the cited 500–3,000 kg stationary processing line is one part of a controlled farm and its throughput has not been matched to a game production line. Growing area is used here, not the smaller building footprint.

Hydroponics requires electricity research. Biosphere farming also requires robotics and hydroponics. Both accept application-declared solid surface types without an outdoor atmosphere or local liquid water. Unknown bodies and gas giants are rejected. Construction consumes the declared enclosure materials and initial water and oxygen charges. Dry sites therefore need deliveries of real goods before commissioning.

Parallel lines and tier capacity scale the reserved footprint and station slots. Pending farms and expansions reserve space immediately. Ordinary pending station modules share the same slot budget, so command order cannot double-book the station. Station access follows ownership or corporate affiliation. Slots are the existing coarse station-capacity measure; the enclosure volume is application data rather than a universal volume assigned to every station slot. These reservations do not yet provide a general volume model for every kind of station equipment.

Equipment and operator skill determine the cultivated fraction, with the declared growing interval as an independent rate limit. Autonomous work still needs the same proportional utilities and growing time. No production requirement is measured in person hours.

## Inputs, harvests and recovery

| Commodity per complete growing cycle | Hydroponic growth arrays | Automated biosphere macro farms |
| --- | ---: | ---: |
| Purchased purified water | 2,000 kg | 6,000 kg |
| Purchased carbon dioxide | 2,970 kg | 11,880 kg |
| Purchased ammonium nitrate fertilizer | 285.714 kg | 1,142.857 kg |
| Purchased phosphates | 20 kg | 80 kg |
| Purchased potash | 20 kg | 80 kg |
| Food matrix output | 1,000 kg | 4,000 kg |
| Harvested crops output | 500 kg | 2,000 kg |
| Agricultural biomass output | 300 kg | 1,200 kg |
| Recovered carbon dioxide output | 116.111 kg | 464.444 kg |
| Oxygen output | 2,266.046 kg | 9,064.185 kg |
| Cultivation residue output | 40 kg | 160 kg |
| Unrecovered environmental water loss | 1,020.779 kg | 2,083.117 kg |

These recipes balance every element against the catalog material compositions, including the declared environmental water loss. The carbon carried in urea fertilizer that does not enter biomass returns as carbon dioxide; oxygen output is reduced to keep the elemental ledger balanced. Both gases are recovered products, while the residue retains salts and nutrient constituents that do not enter the harvested products. Environmental water losses never enter producer or market stock.

Hydroponics internally circulates 100,000 kg of water per cycle with 98% recovery. Biosphere farming circulates 400,000 kg with 98.5% recovery. Only unrecovered makeup water is purchased each cycle. Recovered circulation is internal reuse and creates neither market water nor sales revenue. Initial working inventory is purchased once through construction and scales with installed capacity. Makeup water also supplies hydrogen and oxygen incorporated into the harvest; it is not all discarded water. The remaining loss closes the elemental balance.

Each hydroponic line therefore needs a delivered 2,000 kg purified-water charge to commission its working loop, then another 2,000 kg per 28-day batch before external recovery is counted. A food module that houses three lines represents 6,000 kg of startup water and up to 6,000 kg of makeup water each full cycle. The life-support module treats station wastewater in cooperation with an installed food module. The engine now reads treatment rates, outputs and farm-residue recipes from the life-support module's researchable application data and processes only material physically present in that station's commercial hub or farm inventory. The wastewater return enters the hub as purified water, so it can be purchased locally by the farm on a later production cycle. Recovery does not replace the initial working charge.

Water brought in by freighter can be sold into the orbital station's local commercial hub. The sale adds the delivered mass to that hub's purified-water stock, subject to local storage and buyer funds; it does not create an empire-wide stockpile. A 30-day engine-tick audit confirms that recovery slows depletion but ongoing deliveries remain necessary.

### Reference orbital recovery capacity

Use one 600-resident life-support module with one three-line food module as the initial capacity reference. The current household water policy assigns 0.2 kg of water per resident per day and converts 80% of purchased water into wastewater. At full habitation, this produces 120 kg/day household water demand and 96 kg/day wastewater. Rate the module to treat 100 kg/day and recover 98% of its actual feed: the reference station returns up to 94.08 kg/day as purified water and retains 1.92 kg/day as treatment loss or residue. The 98% rate follows NASA's demonstrated ISS water-recovery milestone; the 100 kg/day rating gives modest headroom over this game's current 600-resident water stream.

Three hydroponic lines need 214.286 kg/day makeup water at full operation. The recovered household stream can therefore offset at most 43.9% of that demand in this reference case. The remaining 120.206 kg/day of farm makeup water still needs delivery, in addition to 25.92 kg/day of resident water not recovered from their wastewater. The 6,000 kg farm startup charge remains a delivered construction input.

The three farm lines produce 1,020 kg of `agricultural_biomass` and `cultivation_residue` per 28-day cycle, or 36.429 kg/day averaged across the cycle. Size the cooperating life-support treatment path for 40 kg/day of these outputs, providing about 10% capacity margin. Recovered nutrient outputs target 50% of the configured N, P and K in each treatment feed batch. Actual returns remain bounded by the elemental assays, treatment capacity and available stock.

These capacities define the reference case, not a universal station ratio. Larger farms and populations need proportionally more treatment capacity. Recovery runs automatically when the station is operational, the recovery and food modules are online and the life-support module has paid workers. Its daily capacity scales with the staffed fraction. Large orbital life-support modules specify 100 kg/day wastewater treatment at 98% water recovery and 40 kg/day organic processing capacity. Organic processing consumes 300 kg biomass and 40 kg cultivation residue per reference batch and returns 17.143 kg ammonium nitrate fertilizer, 10 kg phosphates and 10 kg potash; remaining mass is retained as assayed biological residue. Outputs are bounded by actual input inventories and local hub storage. See [NASA's ISS water-recovery milestone](https://www.nasa.gov/missions/station/nasa-achieves-water-recovery-milestone-on-international-space-station/) and [NASA's crop-residue recycling study](https://ntrs.nasa.gov/search.jsp?R=20040089205).

`agricultural_biomass` and `cultivation_residue` are not automatically nutrient credits. The life-support module processes those stocks with biological treatment, then returns the declared ammonium nitrate, phosphate and potash products to local hub inventory. NASA crop-residue studies reported aerobic bioreactor effluent meeting at least half of crop elemental demand, while direct leachate retained soluble organics that harmed plant growth until biological treatment reduced them. The engine checks the feed's elemental assay before recovering nutrients and preserves the remaining mass as a separate assayed residue. The current implementation does not return recovered farm nutrients directly to farm stock; farms can obtain them through local market supply in a later production cycle. See [NASA's crop-residue recycling study](https://ntrs.nasa.gov/search.jsp?R=20040089205) and [ESA's MELiSSA compartment overview](https://www.esa.int/Enabling_Support/Space_Engineering_Technology/Melissa/Closed_Loop_Compartments).

Advanced recovery reduces makeup demand from 2,000 to 1,500 kg per hydroponic-equivalent output basket. The biosphere application defines that improvement explicitly. Water loss and energy requirements are fixed application values; variable contamination, equipment degradation and recovery research on existing hardware remain future work.

## Energy and marketplace delivery

| Electricity per complete growing cycle | Hydroponic growth arrays | Automated biosphere macro farms |
| --- | ---: | ---: |
| Lighting | 44,800 kWh | 134,400 kWh |
| Climate control | 8,400 kWh | 50,400 kWh |
| Pumping | 2,800 kWh | 16,800 kWh |
| Water recovery | 2,800 kWh | 16,800 kWh |
| Total | 58,800 kWh | 218,400 kWh |

The utility breakdown must sum to the recipe's operating energy. Finite generation and the normal billing path constrain actual work. Missing water, carbon dioxide, nutrients or energy prevent further paid cultivation. Saved partial cultivation cannot produce more than its funded fraction. Crop survival during prolonged outages is not yet simulated.

Harvests are released after the growing interval and offered through ordinary funded wholesale settlement. Cash, demand and storage constrain sales. A food processor purchases actual delivered crops. When a market opens with no crops, the processor receives power against the newly available stock on the following tick; no same-tick forecast stock is fabricated. Legacy station hydroponic modules no longer advertise a free fixed food and oxygen yield in the macrostructure result. Operational orbital food production uses these paid cultivation facilities.

## Cost scale and real-world comparisons

At baseline game prices, hydroponics purchases 10,270 credits of materials per cycle and 1,176 credits of electricity. Selling every output at the standard 80% wholesale share returns about 8,636.51 credits: a loss of about 2,809.49 credits before wages, maintenance, construction, transport and tax. Biosphere farming purchases 38,080 credits of materials and 4,368 credits of electricity against about 34,546.05 credits of wholesale revenue: a loss of about 7,901.95 credits before those additional costs. These optimistic sales totals include all oxygen and residue. A local market may buy much less.

The recipes establish finite physical supply, not baseline profitability. The subsequent [agricultural economics review](../economy/AgricultureEconomics.md) compares finite household demand, local food costs and actual offworld freight. It corrects self-generated output demand and low-gravity launch units and identifies destination pricing and energy-provider funding gaps. Global food and gas prices were not increased to force a profit. The repeatable [production catalog audit](reports/ProductionCatalogAudit.md) reports the underlying material and revenue assumptions. Credits have no defined conversion to real currency.

[NASA's controlled-environment agriculture overview](https://ntrs.nasa.gov/citations/20205008832) supports treating electrical power, growing volume and resource recycling as explicit constraints. [NASA's indoor-farming account](https://www.nasa.gov/technology/tech-transfer-spinoffs/nasa-research-launches-a-new-generation-of-indoor-farming/) describes lighting and water/nutrient delivery as core engineered systems. A [NASA hydroponic lettuce study](https://osdr.nasa.gov/bio/repo/data/studies/OSD-723) uses a 28-day growth period, providing a reference for the shorter cycle. These sources inform the shape of the model; they do not validate the game's yields, nutrient composition, labor rates or capital costs.

The game harvest is a coarse dry-food basket under existing material assays, not wet lettuce. The recipes do not claim to model a balanced diet, complete habitat atmosphere, life-support pressure, heat rejection, radiation protection, disease, seed propagation or alien biochemistry. Biosphere farming is ground-only until orbital structure and capacity requirements are defined. Existing starting-world and AI behavior is not proof of a self-sustaining orbital agricultural economy.

## Verification

Tests cover all-element accounting, dry-site and orbital placement, automation with finite energy, shared station reservations and queued commands. Funded research-to-harvest scenarios purchase construction goods, generator fuel and daily farm inputs, pay actual generators, preserve total cash and save/load both growing and harvested current-format state. Missing-input and energy checks preserve paid growth. Delivered crops feed the real food-processing factory on the following tick. Cargo sale tests verify that docked freighter water enters station-local stock, while a 30-day engine-tick audit checks recovery, farm production and the need for continued water deliveries. Frontend checks render enclosure, recovery, utilities and station reservations from an immutable snapshot.

Scoped verification passed 260 tests across 49 engine, control and frontend suites with no failures, errors or skipped tests. This includes generated-economy first-month checks, research, manufacturing, market and power settlement, stations and current-format saves. The full Maven suite was not run.
