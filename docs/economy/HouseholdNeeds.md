# Household subsistence, basic requirements and luxuries

The subsequent [seven-day startup review](reports/HouseholdNeedsStartupReport.md) validates the new groups and adds a funded quality-food chain to the Contemporary Terran scenario. The process and household rules below remain shared; that profile's additional starting plants, research and finite crop reserve are scenario choices rather than universal grants.

## Requirement groups and purchase priority

Households now distinguish survival requirements from ordinary comfort and luxury consumption.

| Group | Requirements | Shortage consequence |
| --- | --- | --- |
| Subsistence | Species-appropriate staple nutrients and drinking water where required | Lower wellbeing; severe sustained shortages cause daily deaths |
| Basic requirements | Ordinary durable goods and finer prepared food for compatible species | Lower basic satisfaction; no starvation from missing these goods |
| Luxury requirements | Luxury durable goods and exclusive food for strata that expect them | Lower luxury satisfaction; no starvation from missing these goods |

Housing follows the separate [environmental housing rule](Housing.md#environmental-housing-need): completed ordinary housing is a basic good when the body's atmosphere matches the resident species; otherwise only housing with the resident's matching enclosed-atmosphere profile satisfies the required housing need. Opening inhabited bodies now receive declared historical housing stock. Existing capacity remains available during a material shortfall, while missing materials limit additional qualifying construction.

Respiration and electricity remain essential services. Compatible surface atmospheres still supply breathing gases free; sealed habitats must purchase their gases. Water and food quantities remain provisional game abstractions rather than physiological recommendations.

Households first pay for available subsistence and other physiological needs, with the existing means-tested support for available essential supplies and electricity. Electricity cash is reserved before optional shopping. Unmet physiological needs defer all finer-food, durable and luxury purchases even if wallet cash remains. Missing physical stock does not become an unrestricted cash entitlement.

Once essentials are covered, finer food precedes ordinary durable purchases. Exclusive food and luxury durables follow. Quality-food requests do not qualify for subsistence welfare. Actual purchases require money and inventory on the same body; forecasts remain desired requirements rather than proof of funded demand.

## Durable use by consumption stratum

`household_demand_policy.json` now declares `durableUseMultiplier` for each stratum. Only affluent households retain the earlier replacement pace. Lower strata use possessions longer and acquire missing durable stock more slowly.

| Stratum | Use multiplier | Ordinary service life | Luxury service life | Acquisition period |
| --- | ---: | ---: | ---: | ---: |
| Basic | 3 | 2,190 days / 6 years | No normal luxury target | 1,095 days |
| Comfortable | 2 | 1,460 days / 4 years | 2,190 days / 6 years | 730 days |
| Affluent | 1 | 730 days / 2 years | 1,095 days / 3 years | 365 days |

The base luxury life is also multiplied if a basic-stratum group retains luxury possessions after a profession change. This does not create a new luxury requirement for that group.

Daily retirement is `held mass / effective service life`. Existing ownership targets stay fixed: longer use does not grant larger possessions or increase the amount needed for full ownership satisfaction. At full ownership, replacement demand equals the old reference rate divided by the use multiplier. The same calculation serves actual retirement, forecasts, startup market buffers and district replacement-capacity planning.

These are profession-based consumption strata under the current model, not classifications recalculated from today's bank balance. Dynamic wealth classification and explicit repair labor or parts remain future work. Longer use is currently an aggregate behavioral coefficient, not a claim that all physical materials become intrinsically more durable.

## Food quality and production

`household_needs_policy.json` defines group membership, species eligibility, food rates and mortality settings. `food_matrix` is displayed as staple food. Its role and production recipes remain the subsistence supply route.

| Stratum | Finer food kg/person/day | Exclusive food kg/person/day |
| --- | ---: | ---: |
| Basic | 0.002 | 0 |
| Comfortable | 0.005 | 0 |
| Affluent | 0.010 | 0.002 |

Quality-food requests currently apply only where the species' physiological basket contains the configured organic staple grade. Rock, gas, electricity and metal consumers do not automatically demand human meals. Their existing nutrient requirements can still belong to their subsistence basket. Additional species-specific comfort foods remain future work.

Finer and exclusive foods are daily consumables, not durable holdings. Basic satisfaction combines ordinary ownership with finer-food coverage; luxury satisfaction combines luxury ownership with exclusive-food coverage. Owned durable quantities remain separately visible. Quality grades currently do not automatically substitute for the staple-food requirement.

Two researchable applications define automatic processing, construction equipment, materials, work and energy:

| Application | Paid input per batch | Output | Operators | Electricity |
| --- | --- | --- | ---: | ---: |
| Fine food preparation | 1,000 kg staple food | 1,000 kg finer food | 10 | 2,000 kWh |
| Exclusive food preparation | 1,000 kg finer food | 1,000 kg exclusive food | 30 | 10,000 kWh |

Their prerequisite path is food processing, fine food preparation then exclusive food preparation. The grades share a provisional aggregate elemental composition; quality is abstracted through processing, labor and cost rather than invented elements. Inputs and outputs conserve mass through shared execution. Provisional reference prices are 8 and 24 credits/kg respectively, before actual supplier pricing.

Opening market buffers include seven days of the eligible strata's desired quality foods. This is a finite scenario endowment, not a recurring refill. The requirements alone grant no preparation factory or research. The Contemporary Terran profile now explicitly selects a funded local preparation chain and reachable supporting knowledge; other starts retain their existing choices. Sustained production remains subject to research, investment and supply.

## Severe shortages and daily mortality

Saved `HouseholdSubsistence` snapshots track required and unmet subsistence kilograms, separate staple-food and water coverage, consecutive severe-shortage days, fractional expected deaths and the last mortality turn. Coverage uses the least-covered required nutrient or water group, so plentiful water cannot hide absent food and plentiful food cannot hide absent water.

Current provisional game settings define severe coverage as below 50%. Food shortages have a 14-day grace period and water shortages a two-day grace period. After the grace period, the maximum daily death fraction is 0.5% for food deprivation or 5% for water deprivation, scaled by severity below the threshold. When both apply the greater rate is used, avoiding duplicate deaths for the same people. Reaching the threshold resets the corresponding consecutive-shortage counter and stops that cause of daily mortality.

Fractional expected deaths carry forward inside the household group instead of being rounded away every day. Local profession moves inherit headcount-weighted average shortage exposure; changing jobs cannot reset a newly formed group's history to healthy. This remains an aggregate cohort approximation, not individual health tracking.

`SubsistenceMortality` runs on the coordinated simulation tick after household settlement and industry/power processing. It reduces actual resident populations on planets, moons, asteroid belts and orbital stations and updates household headcounts. Age losses are distributed proportionally with deterministic integer reconciliation. Deaths cannot exceed existing residents and the saved mortality marker prevents replay on the same turn or after reload.

Deaths leave private possessions, savings, collected scrap and wastewater in surviving or estate custody. Zero-person estate settlement clears the next day's subsistence exposure and death count. Household need-group snapshots survive normal account copies, electricity settlement, annual resets and current-format save/load.

Assessed subsistence shortages use this daily mortality path rather than being added again to the older annual shortage-mortality stress. Sanitation, electricity and other essential-service stress retain their existing annual effects. Collective Hive allocation and passenger life-support consequences remain separate systems; this pass covers settled resident household accounts.

## Visibility and verification

The selected body's People panel shows subsistence, basic and luxury fulfillment, finer and exclusive food coverage and subsistence deaths for the last day. Ordinary and luxury ownership remain separate metrics. The view reads immutable snapshots and reuses the shared accessible stylesheet; label text `#f5f7fa` on `#101b30` exceeds the normal-text contrast requirement.

Thirty-three distinct focused checks pass across `HouseholdNeedsTest`, `FoodQualityIndustryTest`, `HouseholdDemandPolicyTest`, `HouseholdDurablesTest`, `HouseholdWaterTest`, `HouseholdWellbeingTest`, `OpeningHouseholdIndustryTest` and `OpeningSteelIndustryTest`. They cover tier separation, basic-first payment, unequal durable use without ownership inflation, quality-food forecasts, finite paid processing, research/power/cash/input gates, conservation, grace periods, recovery, local profession-history transfer, normal daily-tick deaths, integer population reconciliation, preserved property and current-format reload. Engine, control and frontend compile.

The later [seven-day household needs audit](reports/HouseholdNeedsStartupReport.md) now records current subsistence, quality-food supply, savings and treasury support. The earlier [household supply startup observations](HouseholdSupplyStartup.md) predate these wear rates and food groups. The 10% ordinary production fraction now uses lower stratum-specific replacement demand; old absolute figures are historical comparisons rather than current balance guarantees.
