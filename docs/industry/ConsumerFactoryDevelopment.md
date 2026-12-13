# Rare-earth and consumer factory development

Historical implementation report. The fluoride-to-mixed-metal separator and its machinery, throughput and precious-metal recovery figures below are superseded by [Rare-earth separation and yttrium](RareEarthIndustry.md). The current `rare_earth_refining` blends separately produced La/Ce/Nd metals for existing consumers. Current shared sizing uses `1.9^(size - 1)`; the older factor and campaign results below describe their original baseline rather than the current rare-earth chain.

## Implemented scope

Rare-earth fluoride mining, rare-earth separation, consumer-goods manufacturing and luxury-goods manufacturing now define generation 1 machinery and shared sizes 1 to 10 in their unlocking applications. Each separately declares industrial production level 1 for research, construction and product operation.

| Application | Size-one metalworking equipment | Construction work | Cumulative expansion work |
| --- | ---: | ---: | ---: |
| `rare_earth_fluorides_mining` | 200 kg at level 0 or higher | 500 | 200 |
| `rare_earth_refining` | 100 kg at level 0 or higher | 500 | 200 |
| `consumer_goods_mfg` | 100 kg at level 0 or higher | 500 | 200 |
| `luxury_goods_mfg` | 100 kg at level 0 or higher | 500 | 200 |

Each application's size-one structural bill remains 500 kg refined iron, 150 kg refined aluminum, 50 kg refined copper and 10 kg silicon. The common multiplier `1.5^(size - 1)` scales construction materials, installed equipment, work and possible production together. Expanding from size 1 to size 2 purchases half the base structural bill and another 100 kg of tools for the mine or 50 kg for each other process. The added construction work is 100. Grouped opening equipment retains proportional machinery for every installed unit.

These quantities belong to the consuming factory application and are independent of the machinery producer's batch size. The coefficients remain provisional and can be changed separately for each application. No named runtime factory branch was added.

## Process quantities and constraints

Existing process coefficients are retained:

| Process | Size-one batch | Baseline reference crew | Electricity per batch |
| --- | --- | ---: | ---: |
| Rare-earth extraction | 25 kg discovered local fluoride minerals | 100 miners | 200 kWh |
| Rare-earth separation | 1,000 kg minerals, 100 kg water and 5 kg carbon yield 800 kg refined rare earths plus recovered silver, gold and retained tailings | 10 industrial workers | 6,000 kWh |
| Consumer goods | 400 kg biomass-derived polymers and fibers, 250 kg steel, 120 kg industrial glass, 80 kg polypropylene, 80 kg aluminum, 49 kg copper, 20 kg silicon and 1 kg Sn-Cu solder yield 1,000 kg goods | 10 industrial workers | 60,000 kWh |
| Luxury goods | 500 kg consumer goods, 180 kg biopolymers, 90 kg copper, 15 kg glass, 10 kg precious-metal contacts, 2 kg solder, 1 kg refined rare earths, 0.2 kg gold and 1.8 kg silver yield 800 kg luxury goods | 10 industrial workers | 120,000 kWh |

Base equipment can complete one baseline batch per day at size 1 before research, input, workforce, power and storage limits. Electricity and material costs remain authoritative. Larger mines consume the same finite deposit faster; hidden deposits and deposits at other bodies cannot supply them.

Separation explicitly captures its baseline work and equipment from the existing recovery definition. Recovery research retains the same installed machinery and uses its declared reagents, work and energy. Baseline silver recovery is 0.5 kg per full batch. Improved recovery yields 1.5 kg per batch but requires 1,200 work instead of 1,000 and 7,500 kWh instead of 6,000. Size-two equipment therefore completes 1.25 improved batches per day, recovering 1.875 kg of silver. All recovered elements and remaining tailings are accounted for.

Tailings storage scales with installed effective lines: a size-two base separator has 150,000 kg of storage. Existing feedstock and owned-tailings selection, reagent purchase, recovery profiles and current-format persistence remain operational. Paid construction and expansion use shared developed quotes, including partial projects, local machinery stock and corporate affiliation.

## Paid campaign and AI expansion

`ConsumerChainDevelopmentTest` covers every size and its machinery, structural materials, work, production, electricity and separator storage. It checks missing research or tools, unsupported sizes, corporate construction payment, paused expansions and retained installed machinery after reload. Finite extraction tests bound output by actual power and local discovered ore. Recovery tests preserve chemistry and retained material through larger equipment, improved recovery and disk reload.

Public AI tests expand each of the four applications with target machinery, crew and funded operating resources. Missing tools and stale requests are rejected. Existing public investment, corporate investment, construction commands, scenario opening assets and the generic generation UI consume application definitions.

A 60-day normal-engine campaign builds all four factories at size 2 and an existing protected-semiconductor process. It starts with no fluoride ore, refined rare earths, consumer goods, luxury goods or protected semiconductors in market inventory. A finite 5,000 kg deposit supplies the mine. Other feedstocks, construction stock, market accounts, treasury and operating accounts start with finite quantities. An explicitly commissioned solar pool supplies real electricity. Public operating-capital commands transfer treasury money and buyer-funded contracts pay current supplier offers. No recurring inventory grants are used.

The campaign requires actual paid output at all five stages, positive wages and electricity costs, purchased processing inputs and household purchases of both consumer and luxury goods. Protected electronics consume the application-declared 10 kg of rare earths per tonne. Cumulative fluoride extraction matches deposit depletion.

A day-15 checkpoint continues independently to day 60 with matching physical inventories, deposits, household accounts, market accounts, treasury, grid state and business settlement. Installed assets and existing tailings lot IDs survive the save. Newly produced tailings receive independent UUIDs in the two runs, so refinery replay compares their element inventories and receipt quantities while ordinary account fields are compared directly.

Verification on JDK 27 passes 153 tests across 32 engine, control and frontend suites with no failures, errors or skips. Coverage includes the new consumer-chain lifecycle, the previous factory migrations, research and machinery gates, paid market settlement, refinery recovery, public AI, generated opening assets, a four-month generated economy and generic JavaFX controls. Catalog coverage and physical settlement reports were refreshed for the four generation-1 labels with unchanged baseline process quantities. The full repository suite was not run.

## Limits

This verifies paid physical operation with finite resources and explicit funded buyers. It does not establish equilibrium prices, profitable household production or a balanced long-term campaign. Higher sophistication, specialized separation machinery and standalone computer assembly remain future work. Older development saves are not migrated.

## Contemporary opening capacity

The contemporary opening profile now defines `householdProductionCapacityMultiplierByMaterial` separately from `householdProductionFractions`. For consumer goods, the current value is 4.5: the opening-industry planner sizes the consumer-goods line and recursively plans its recipe suppliers to 4.5 times the baseline replacement demand. This changes installed opening capacity, not household demand or the amount of goods the market must buy. The multiplier is scenario data so it can be tuned without adding product-specific behavior to shared production code.

The opening reference prices for graphite electrodes and tin-copper solder now reflect their material and processing costs. The public graphite-electrode, hydrochloric-acid and solder suppliers also have application-defined automatic working-capital support, drawn from the empire treasury and capped by their operating-reserve policies. In the focused 40-day audit, planned consumer-goods capacity was about 238.5 million kg per day. Cumulative production reached about 3.665 billion kg, sales about 3.422 billion kg and market stock grew from about 1.884 billion kg to 2.045 billion kg. Silicon production averaged about 4.93 million kg per day, meeting the recipe's full-capacity requirement of 4.77 million kg per day. Solder production averaged about 143,000 kg per day, below the full-capacity requirement of 239,000 kg per day, while local solder stock grew to about 2.65 million kg and covered observed consumer-goods output. Household ordinary-goods ownership remained between 98.5% and 99.7% across the three strata at day 40. These results resolve the immediate feedstock stockout in this bounded run, but 40 days do not establish long-term equilibrium or affordability for all household demand.

Opening power is recalculated after the expanded industry plan is built. In this audit, industrial electricity demand was about 57.4 billion kWh per day and the opening planner added about 99.6 billion kWh per day of generation capacity. This confirms the capacity increase is reflected in the opening power setup; the reserve margin and source mix still need calibration against actual concurrent load and the contemporary generation reference.

## Aggregate consumer-goods routes

`consumer_goods` is an aggregate of household furnishings and everyday products rather than one appliance recipe. The factory application therefore offers automatic, mass-balanced bills for timber housewares, steel household products, glassware, polypropylene goods and biofiber products. These routes can operate from one local material and do not require the full electronics and solder-heavy appliance bill. The line selects a route supported by local market stock; it does not reserve or count inventory from another body. The standard appliance route remains available when its full input basket is stocked. Grain-based household consumables remain a small optional route and do not grant a higher factory throughput than other routes.
