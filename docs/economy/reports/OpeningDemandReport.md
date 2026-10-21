# Seven-day opening demand review

This records the baseline before basic containment. The [sanitation startup follow-up](SanitationStartupReport.md) now keeps sanitation at 100% across seven days and substantially improves live water replenishment. Household affordability remains unresolved.

## Result

The Contemporary Terran opening is not economically or sanitarily balanced after the recent demand changes. Seven ordinary ticks keep basic goods supplied but exhaust household cash, accumulate substantial public debt and leave all household wastewater uncollected. Opening reserves conceal weak replenishment.

Recorded on 21 October 2026 using `OpeningDemandAuditTest`: two generated systems, no AI empires and 7.8 billion residents on `thuban_1`, with 112 opening facilities. The test injects no additional knowledge, assets, money, inventory or supply orders. Ordinary automatic investment and settlement remain active. World generation is not seeded; these figures describe this observed start rather than every possible generated world.

## Household observations

Money columns are billions of credits. Coverage is weighted by household headcount. Wastewater is billions of kg still held by households.

| Day | Water coverage | Sanitation coverage | Wastewater | Savings | Daily welfare | Municipal debt |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| 1 | 100% | 100% | 1.248 | 132.459 | 0 | 0 |
| 2 | 100% | 100% | 2.496 | 104.139 | 0 | 0 |
| 3 | 100% | 50% | 3.744 | 0 | 0 | 0 |
| 4 | 100% | 0% | 4.992 | 0 | 25.108 | 24.657 |
| 5 | 100% | 0% | 6.240 | 0 | 38.837 | 62.962 |
| 6 | 100% | 0% | 7.488 | 0 | 25.777 | 86.390 |
| 7 | 100% | 0% | 8.736 | 0 | 27.763 | 114.089 |

There is no unmet basic material demand during these seven days. This is supply supported by initial savings and then welfare rather than evidence that wages cover daily needs. Local market cash rises from 60.065 billion after day one to 275.382 billion after day seven while private household savings disappear. That transfer alone does not establish an accounting error: purchases pay hubs and suppliers, while public support can create municipal obligations.

Ordinary durable ownership coverage reaches only about 0.58% and stalls after day three. Low initial ownership is intentional because households start with cash rather than free durable goods. Stalling as savings disappear is the affordability problem. Weighted luxury coverage reaches about 30.38%; this includes full coverage for basic households that have no luxury requirement and must not be read as 30% luxury ownership by everyone.

Households purchase 10.920 billion kg of potable water. The configured 80% wastewater fraction explains the entire 8.736 billion kg backlog. Collection receipts are zero. No wastewater demand, treatment capacity or reagent stocks exist in this opening. The two-day buffer therefore expires as designed; the startup endowment does not yet support the new service requirement.

## Replenishment and prices

| Commodity | Opening hub stock kg | Closing hub stock kg | Live production kg over seven days | Closing credits/kg |
| --- | ---: | ---: | ---: | ---: |
| Purified water | 21,283,169,679.80 | 10,540,227,918.01 | 432,510,440.65 | 17.0762 |
| Food | 175,006,000,000.00 | 169,546,000,000.00 | 0 | 1.6000 |
| Ordinary goods | 1,422,785,000.00 | 1,179,163,022.18 | 437,725.93 | 10,568.4529 |
| Luxury goods | 196,560,000.00 | 140,451,287.67 | 0 | 9.6000 |
| Nitrates | 633,966,977.00 | 932,840,511.00 | 298,873,800.00 | 3.5712 |

Water production replaces less than 4% of household water consumption alone. Industrial users also require water. Although the start has funded water suppliers, this run does not demonstrate sustainable daily water delivery. Closing water demand is approximately 3.117 billion kg/day and closing hub stock covers about 3.4 days at that demand.

Food coverage is entirely from opening stock during this window. Growing time and intentionally delayed purchases can explain zero first-week harvests; seven days cannot prove agricultural failure or eventual success. Ordinary manufacturing runs only partially. Its closing retail price is far above the reference price, so cost quotations and reachable supplier throughput need investigation before increasing household allowances.

Luxury manufacture produces nothing. Precious-metal contacts and mixed rare-earth stock both remain zero despite positive local recipe demand. This is a concrete upstream availability gap. The presence of a luxury factory and a large initial luxury inventory does not provide a working replacement chain.

## Correction and verification

The first probe stopped on day four when an inventory assay quoted a pure element just above 100% because proportionally retained lots summed a few floating-point units above recorded bulk mass. `OreInventory.assay` now bounds that percentage at 100%, matching the existing blend behavior. Bulk-overdraw checks and invalid-assay validation remain intact. A regression uses the reproducible `0.1 + 0.2 > 0.3` case and checks that genuine overdraw still fails.

The seven-day audit passes physical stock, hub capacity, finite nonnegative household/corporate/market cash and deposit-depletion checks. Four assay tests and four current household production tests also pass. These nine passing checks do not certify economic balance.

An additional attempted `RefineryProcessTest` run reports nine errors in old rare-earth fixtures. They expect `rare_earth_refining` to be the former ore refinery with precious-metal byproducts. The current application has an assay process blending already refined rare-earth metals and no `refineryProcess`; `RefineryProcess.plan` consequently returns null before the changed inventory-assay code is reached. Those obsolete fixtures were left unchanged. The full repository suite was not run.

Reproduce the bounded audit with JDK 27 using `mvn -pl engine -Dtest=OpeningDemandAuditTest test`. Its detailed generated output is `engine/target/opening-demand-audit.md`. The numerical fix is covered by `mvn -pl engine -Dtest=OreAssayTest,HouseholdGoodsRecipeTest test`.

## Next work

1. Define a funded starting sanitation service and its construction, collection throughput, operating inputs and disposal or reuse route. Separate basic sewage handling from advanced potable reuse so a Contemporary population does not immediately require new research simply to remain sanitary.
2. Trace water and ordinary-goods supply quotations against installed capacity, paid staffing, electricity, working capital and actual supplier delivery. Correct the limiting process or cost feedback before considering larger welfare allowances or opening cash.
3. Complete a reachable luxury feed chain or choose a supported opening product mix. Preserve research gates, actual assays and paid local transportation; do not insert free scarce components.
4. Recheck a similarly bounded opening after those corrections. Longer replacement and agricultural checks require their own explicit scope.

Starting services must eventually vary with selected era and area, randomness, geology and race as recorded in [starting conditions](../../world/StartingConditions.md). This audit does not replace that design with one universal inventory grant.
