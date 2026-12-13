# Copper costs and local demand capacity

The household consumer-goods policy was subsequently raised from 0.00625–0.0125 kg/person/day to 0.25–0.5 kg/person/day, its base service life increased from two to five years and its 730-day stock target was decoupled from that lifetime. The demand and production figures in this report predate those changes and must not be used as the current calibration; rerun the focused opening economy audit before relying on its capacity gaps or material forecasts.

The [fluoride financing follow-up](FluorideSupplyFinancing.md) subsequently restores copper process-water recovery, corrects quote quantities and activates funded oxygen production. The observations below describe the earlier supply and finance model.

The subsequent [fluorine industry implementation](../industry/FluorineIndustry.md) replaces the expensive opening cryolite feed with a fluorspar/HF chain. Prices and supplier observations below predate that change; a new sustained economic check remains outstanding.

## Changes

The 21 October 2026 follow-up traces the remaining copper cost, distinguishes household acquisition from total advertised demand and checks essential suppliers during seven ordinary daily ticks. The previous observation is recorded in [Pricing and utilization](PricingAndUtilization.md).

Bulk copper ore now has a provisional reference price of 0.05 credits/kg in `commodity_reference_prices.json`. The generic ore fallback of 2 credits/kg predates the bulk-ore recipe: a reference batch needs 10,518,598 kg of 1% copper ore for 100,000 kg of cathode. At the previous closing ore price of 1.93, flotation paid about 20.3 million credits for ore alone. The mining offer was about 0.0134 credits/kg.

The new reference is a game calibration, not a real-world price or a price ceiling. It values the ore below its roughly 0.095 credits/kg of recoverable copper at the existing 10-credit cathode reference while leaving room above the observed mining cost. Scarcity, local supplier costs and actual assay still determine posted prices. Other ores retain their references; this is not a completed commodity valuation review.

Commodity factories now calculate crew against attainable work and outstanding local replenishment. This includes public commodity producers as well as private factories. The shared calculation uses the existing 30-day demand buffer or an explicit local stock target and honors funded contracts. Own unsold output and paid pending production reduce further required work. Uncommitted byproducts do not trigger production merely to fill waste storage. Actual typed execution also respects this bound, including fully autonomous equipment.

Installed capacity and configured staffing remain available when demand returns. Public applications with a declared infrastructure funding share retain assigned service staffing; basic sewage containment therefore keeps its existing service and financing behavior. Hive production retains its existing allocation model. No new cash, inventory, deposits, research, subsidy or factory-specific execution branch is introduced. Opening supplier counts and household demand policy are unchanged.

## Seven-day observations

The before and after openings each have 7.8 billion residents and 113 facilities, two generated systems and no AI empires. The world generator is not seeded, so this is a scenario comparison rather than a replay of one checkpoint. The latest recorded home is `cor_caroli_ab_prime`.

| Metric | Before this follow-up | After corrections |
| --- | ---: | ---: |
| Copper credits/kg | 856.43 | 134.56 |
| Consumer goods credits/kg | 208.47 | 53.05 |
| Consumer goods produced across seven days | 434,625 kg | 737,456 kg |
| Day-seven household savings | 0 | 97.838 billion credits |
| Welfare paid across seven days | About 5.14 billion credits | 0 |
| Day-seven municipal debt | 4.684 billion credits | 0 |
| Minimum basic needs coverage | 100% | 100% |
| Minimum sanitation coverage | 100% | 100% |

Savings still decline and initial stocks finance much of consumption. No food harvest occurs in this window. These results do not establish a sustainable campaign or sufficient wages.

## Demand and installed supply

The closing direct household acquisition request is about 113.96 million kg/day of consumer goods. The balanced starting-strata steady replacement reference is 57.525 million kg/day. Closing advertised market demand is about 220.01 million kg/day because it also includes industrial inputs and stock replenishment. These are different quantities, not a kg/tonne conversion error.

Assembly has 88.303 million kg/day of installed capacity. Its supporting local suppliers are much smaller:

| Input | Required at full assembly kg/day | Supplier nameplate kg/day | Actual seven-day average kg/day |
| --- | ---: | ---: | ---: |
| Copper | 4,326,823 | 100,000 | 6,084 |
| Aluminum | 15,894,450 | 100,000 | 39,628 |
| Industrial glass | 13,245,375 | 475,000 | 363,275 |
| Silicon | 1,766,050 | 100,000 | 46,487 |
| Biopolymers | 52,981,500 | 55,917,000 | 55,917,000 |
| Tin-copper solder | 88,303 | 100,000 | 34,260 |

Nameplate assumes configured crews and research rather than funded inputs and power. Other factories also consume these materials. Even dedicating all actual copper output to consumer goods would support only about 124,155 kg/day; aluminum would support about 220,156 kg/day. Actual consumer output averages 105,351 kg/day.

The opening supplier planner currently sizes the replacement district and configured resident water/services. Most input demand from retained assembly plants is outside that plan. Simply enlarging assembly or lowering household demand would conceal this mismatch. The next capacity pass should choose an explicitly funded local production target and size its researched supplier chain together within workforce, energy, treasury and finite-resource limits.

## Global copper use benchmark

Use the common boundary in [Material demand accounting](MaterialDemandAccounting.md) when interpreting copper and calibrating other materials.

ICSG reports 28.201 million tonnes of refined copper usage in 2025 and forecasts 28.664 million tonnes for 2026. The 2025 figure is the best current measured benchmark for the contemporary opening. It covers refined copper, not the additional copper supplied directly from scrap without re-refining. The pasted estimate of 33–34 million tonnes includes that direct-use scrap and is a more complete estimate of total copper feed to fabrication. Keep the two streams distinct in the model: direct-use scrap is a supply route for final uses, not an additional use category to count twice. See the [ICSG 2026 market forecast](https://icsg.org/download/2026-04-23-press-release-icsg-copper-market-forecast-2026-2027/?filename=2026-04-23-ICSG-Forecast-Press-Release.pdf&ind=69ea529460d24&refresh=9a8e40d5&wpdmdl=9245).

For a 7.8 billion population in the game’s contemporary start, scaling the 2025 global average by population gives a provisional reference of about 26.8 million tonnes per year, or 73,500 tonnes per day of refined copper use. This calculation uses an approximately 8.2 billion 2025 world population, giving about 3.44 kg per person per year. Scaling the supplied 33–34 million tonnes total-feed estimate the same way gives about 31.4–32.3 million tonnes per year, or 86,000–88,600 tonnes per day including direct-use scrap. The pasted 3.2 kg/person figure is a rough estimate and should not be treated as an exact conversion. These are whole-economy calibration targets, not demand requests for one market hub or one planet in every generated scenario.

The pasted end-use ranges are useful to identify missing demand channels: electrical and power infrastructure, building construction, industrial equipment, transport and consumer/electronic goods. They are broad estimates whose independent ranges sum to 89–102%, so they are not an internally normalized allocation. The current ICSG/IWCC presentation also classifies end uses differently. Treat the ranges as a checklist and initial crosswalk, not fixed game percentages. The [ICSG Factbook](https://icsg.org/download/icsg-world-copper-factbook-2026/) and the [IWCC end-use data page](https://www.coppercouncil.org/iwcc-statistics-and-data) provide the primary reference series.

Current data-defined recipes make copper use explicit in electronics, consumer goods, solar panels and industrial capital. Computers inherit copper demand through electronics. They do not yet account for the full copper embodied in grid expansion, buildings, transport equipment and the broad industrial machinery stock. Those channels need to be represented as goods, construction inputs or annual capital replacement demand before the population-scaled target can be considered covered. Avoid adding a generic copper sink on top of recipes that already supply the same final use.

The opening 100,000 kg/day supplier nameplate recorded above is only about 0.14% of the 73,500 tonnes/day whole-economy reference. Its observed seven-day average of 6,084 kg/day is about 0.008%. These comparisons show a major supply and demand calibration gap; they do not justify multiplying mine and refinery output alone. First allocate copper use among represented sectors and omitted stock-building or replacement channels, then size funded mine, scrap, concentration, smelting and refining capacity to that demand while accounting for available scrap, workforce, power and working capital.

## Supplier finances and remaining costs

Cryolite production now survives the observation: its plant closes with about 344,776 credits instead of zero and supplies 1,123 kg across seven days instead of 59 kg. This is still below consumption: opening cryolite stock falls from 60,000 to 55,576 kg. Recovery is not self-sustaining yet.

Its fluoride input remains around 1,183 credits/kg. The currently selected process buys 10,000 kg of expensive rare-earth fluorides to recover 1,979 kg of fluoride. This route is physically defined but economically expensive. It needs a separate application/supplier review rather than treating recovered fluoride as free.

Cryolite's closing price consequently rises to about 1,073 credits/kg and aluminum rises from 34.90 to 71.65. The higher price exposes replacement costs previously hidden when the cryolite plant had no cash and no offer. Lower copper costs improve household goods overall, but they do not remove this electrolyte bottleneck.

Copper flotation now quotes concentrate near 11.26 rather than 92.01 credits/kg. Smelting still buys oxygen near 165 credits/kg and electro-refining remains constrained by working cash. Copper water recovery still closes without operating cash. The common 50,000-credit application reserve cap is below a full operating day for several industrial-scale applications. Automatic treasury transfers for these plants are not added by this change.

Keep future startup choices dependent on [starting area, geology, race and bounded variation](../world/StartingConditions.md). The current fixed Terran profile remains a scoped implementation, not the final generation policy.

## Verification

Forty-two focused checks pass across `FactoryStaffingTest`, `SupplyPricingTest`, `CopperIndustryScaleTest`, `PublicIndustryFundingTest`, `HouseholdEconomyProcessorTest`, the affected electrolysis check in `IndustryMarketProcessorTest` and `OpeningDemandAuditTest`. Coverage includes paid public crew pauses and automatic resumption, pending-stock accounting, autonomous execution, actual input payment and sales, copper conservation, household accounting and seven-day sanitation. Engine, control and frontend compile.

The wider `IndustryMarketProcessorTest` class exposes six older failures: smelter byproducts, gold mining, combined farming/assembly, stored mining output, mass-driver ammunition and cannon ammunition. All six reproduce with this turn's execution bound and copper reference removed. They are left outside this scope. The electrolysis fixture now declares its local hydrogen and oxygen demand explicitly because production without a primary output request or funded contract intentionally pauses. No full repository suite or longer simulation was run.

Run the bounded observation with JDK 27 using `mvn -pl engine -Dtest=OpeningDemandAuditTest test`. The detailed diagnostic output is `engine/target/opening-demand-audit.md`. Focused verification uses `mvn -pl frontend -am -Dtest=FactoryStaffingTest,SupplyPricingTest,CopperIndustryScaleTest,PublicIndustryFundingTest,HouseholdEconomyProcessorTest,IndustryMarketProcessorTest#waterElectrolysisProducesLifeSupportOxygenWithoutSmelting -Dsurefire.failIfNoSpecifiedTests=false test`.
