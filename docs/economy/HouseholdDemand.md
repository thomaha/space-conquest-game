# Household consumption strata

The first step of the [demand review](DemandReview.md) is implemented. `household_demand_policy.json` defines consumption strata and maps current profession groups to their expected household baskets. Shared policy queries serve household purchases, market demand and opening stock/capacity planning. The subsequent [household goods and conditional upkeep pass](HouseholdGoodsAndUpkeep.md) changes the production recipes and public purchase selection.

## Current quantities

The [durable-goods lifecycle](HouseholdDurables.md) uses these quantities as ownership references. Actual full-ownership replacement divides them by the stratum's use multiplier: basic 3, comfortable 2 and affluent 1. Actual shopping also accounts for wear and gradual acquisition. [Household requirement groups](HouseholdNeeds.md) separately define subsistence, finer basic food, exclusive luxury food and daily severe-shortage mortality.

| Consumption stratum | Consumer goods per 1,000 residents/day | Luxury goods per 1,000 residents/day |
| --- | ---: | ---: |
| Basic | 5 kg | 0 kg |
| Comfortable | 7.5 kg | 1 kg |
| Affluent | 10 kg | 3 kg |

Laborers, miners and farmers currently use the basic basket. Technicians, police, teachers, industrial workers, soldiers and ship crews use the comfortable basket. Engineers, medics, bureaucrats, scientists, ship captains and executives use the affluent basket. Unknown professions fall back to basic. These provisional assignments and quantities are data rather than Java profession branches.

This is a profession-based consumption standard, not a measurement of individual wealth. The group headcount includes its current dependents and retirees, matching the existing household accounting model. Unemployment does not immediately erase its profession-based expectations. Promotion based on sustained income or savings, richer dependency modeling, race-specific preferences and communal Hive allocation remain future work. Basic households currently have no optional luxury shopping allowance either.

## Payment and fulfillment

Shopping still pays for available species-specific basics first and reserves money for expected electricity. Ordinary consumer goods then precede luxury goods. Purchases require actual wallet credits and stock at a hub on the same body. Means-tested support covers available basics and electricity rather than the stratum's consumer or luxury allowance.

Market forecasts stay local to each body's hub. A populated asteroid belt can have its own hub, while an orbital station receives household demand at its own hub when it has a commercial hub module. A new station hub starts without copying another hub's demand; its orders are built from local residents, station industry and storage targets. The default opening working capital for a new hub is data-defined in `market_stockpile_policy.json`, then transferred from the hub owner. Owners can later increase or reduce the account through the hub view; a larger balance supports a larger stockpile at a busy location while a quiet hub can operate with less. The hub view compares account funds with the estimated value of missing target inventory at current local prices. The estimate subtracts paid inbound cargo and proportionally adjusts for available storage; owners can use the estimate to prefill the funding field before deciding whether to submit it. Funding cannot exceed the owner's available treasury or corporate reserves. A planet's hub does not absorb demand from its orbit, and a station's hub does not absorb demand from the planet below. Each hub combines only its local residents with local industrial inputs, construction demand and inventory targets.

Hub owners separately set the transaction profit margin. Positive margins are added to buyer prices and retained in hub working funds, while negative margins subsidize buyers from those funds. Government tariffs remain separate and are paid to the governing state. See [Market hub margins](MarketHubMargins.md) for the price and settlement rules.

All strata still require ordinary goods. A basic household with zero required luxury quantity receives full luxury coverage without buying anything. Comfortable and affluent households with unmet luxury demand receive lower luxury fulfillment and the existing wellbeing effect. The absence of luxury goods does not enter biological unmet kilograms or mortality stress.

## Forecasts and starting assets

`HouseholdJobMobility.populationCohorts` provides one shared calculation of current profession shares, population rescaling and the balanced fallback when no usable accounts exist. Actual household processing may then retrain citizens for current vacancies. Market forecasts use current shares without predicting that retraining or changing state; the next refreshed snapshot reflects any completed profession changes.

Market demand combines the resulting household quantities with industrial demand, projects, transport and existing stockpile replenishment. Consequently a market's total advertised demand can exceed daily household consumption. The strata do not imply that every advertised kilogram is already funded.

Opening households receive existing normal possessions and consumer/luxury market stock follows their actual replacement wear. District assembly and suppliers use the configured funded fraction of stratum-specific replacement demand. Starting input buffers read the current assembly recipes. Quality-food buffers remain separate finite consumable stocks. Broader legacy supplier/staffing tables remain a migration gap. Finite starting inventories do not unlock production knowledge or replenish themselves.

## Persistence and verification

Consumption classification derives from the persisted household profession and the shared policy. No saved stratum field or old-save migration is required. The subsequent durable-goods pass adds saved private material custody and retirement state. Current-format save/load retains credits, ownership, fulfillment and identical refreshed demand.

Thirty-five focused checks pass: six new policy/integration checks, 21 household accounting checks, one job-mobility check, two wellbeing checks, two opening-district checks and three population/station/belt market-demand checks. They cover different strata at equal population, paid local purchases, zero basic-stratum luxury expectation, wellbeing, basic-only welfare, remote-stock exclusion, opening basket consistency, save/load and existing payroll/startup behavior. Engine sources and tests compile. No full repository suite or long simulation ran.

Distinct luxury inputs, simpler ordinary-goods recipes and conditional public purchase selection are covered by the subsequent goods/upkeep pass. [Material-limited service delivery](PublicServiceDelivery.md) now applies daily public procurement coverage to effective service levels. The other physical demand loops remain outstanding. These changes do not establish household affordability or producer profitability over a sustained campaign.
