# Supply costs and business margins

The [fluoride financing follow-up](FluorideSupplyFinancing.md) now quotes the whole finite replenishment quantity, supports explicit funded byproduct work and prioritizes stock coverage in bounded automatic procurement. Selected public suppliers use application-opted-in, capacity-scaled working capital transferred from existing treasury cash at business close.

The [copper and demand capacity follow-up](CopperAndDemandReview.md) now bounds commodity quotes and typed execution by outstanding local replenishment. Attainable staffing also applies to public commodity suppliers; applications with declared infrastructure funding retain assigned public service staffing. Bulk copper ore has a provisional data-defined reference rather than the generic ore fallback.

The [replacement pricing and staffing review](PricingAndUtilization.md) updates the capital basis, incomplete-basket rule and attainable private crew calculation. Its seven-day comparison records lower aluminum and household-goods prices while retaining startup supply and affordability gaps. Earlier campaign results below describe their dated models.

Implemented on 16 October 2026. The live daily market update reads local production offers and a bounded set of physical import offers. Market inventory is converted to a daily supply signal by dividing stock by the shared `priceTargetDays` horizon before comparing it with current demand. At the configured 10-day horizon, ten days of stock matches one day of demand and maps to the commodity reference price. `refillDays` separately controls the inventory target and does not directly set the scarcity signal. Prices can move well above the commodity reference price when buyers face a real shortage. The policy caps that signal at 20 times reference price; an attainable supplier cost floor can still set a higher price. Electricity settlement also uses local generator costs rather than assuming every provider can sell sustainably at 0.02 credits/kWh.

Each independent producer or carrier quotes a tax-aware cost-cover floor for operating expenses and capital reserves. The profit target does not set supplier or market prices. Market demand and scarcity can lift the price above that floor. Purchased inputs enter once at the local market price, which already contains upstream margins and the existing wholesale spread. There is no extra markup added for every earlier step in the supply chain.

## Economic policy and taxes

The shared [pricing policy](../../engine/src/main/resources/supply_pricing.json) keeps a 10% margin for corporate investment appraisal and 3,600 operating days for capital recovery. The margin does not set prices. A supplier replacement-cost quote influences market pricing in proportion to the share of replenishment that its finite offer can actually cover; a tiny, high-cost residual offer cannot set the price for billions of kilograms of unmet restocking. Full attainable coverage still uses the marginal supplier ask and ordinary scarcity prices can rise above it. Transport additionally pays 25 credits/day for general operation and 0.01% of its quoted construction-material value per day for maintenance. These are provisional economic assumptions, not measured crew counts or factory-specific properties. Names, recipes, equipment and construction specifications continue to come from application data.

For operating costs `O` including paid maintenance and carrier services, replacement-capital allowances `K` and corporate profit-tax rate `t`, the tax-aware cost-cover floor is:

`R = O + K / (1 - t)`

At this floor, `R - O - t × (R - O) - K = 0`. The current corporate tax ledger taxes realized operating profit and does not deduct these capital reserves. Treating reserves as a tax deduction would understate the cost-cover quote. At a 100% tax rate, a positive capital reserve cannot be funded through operating receipts.

Corporate rates come from the owner's affiliated empire. Public facilities have no corporate profit tax and use the same cost-cover calculation without a tax uplift. Quotes use the normal statutory rate instead of spending an existing loss carryforward in advance. Actual assessment, loss carryforwards, payment constraints and unpaid liabilities remain with `CorporateProfitTaxProcessor`. Transit tariffs are separate from profit tax and are included in carrier operating costs.

The producer's required receipts are converted to a retail offer through the existing 80% wholesale settlement share. That spread remains the marketplace convention; a complete retailer expense and tax model is not introduced here.

## Local production offers

`FacilitySupplyPricing` reads installed capacity, captured equipment, operator work rates, research, site constraints, finite input stock and available electricity. It caps output by the shared power forecast and current funding. A farm or factory without available process energy cannot advertise that output as currently supportable supply.

Daily cost includes bought inputs, attainable private staffing, electricity, declared upkeep and a replacement-capital allowance. Public assigned-service staffing remains explicit. Factory structure and captured equipment use stable commodity reference values for that allowance; actual construction and operating purchases still pay local prices. Application investment credits are included where defined. This is an engineering replacement allowance, not a historical invoice or a completed capital-depreciation ledger.

For mixed output, the complete bill is allocated once across demanded primary products using fixed baseline-value weights. Each product does not receive the full bill independently. Declared byproducts receive no speculative revenue credit unless supported by a funded contract or explicitly requested while validating a funded buyer. Actual sales of useful byproducts still earn money through ordinary settlement. Output without a buyer does not create its own demand.

Recipes still awaiting application migration use their existing generic catalog batching, power and construction conventions. No new named factory branch or hardcoded process table was added. Those quotes remain limited by the accuracy of the legacy definitions; moving the remaining definitions onto researchable applications is still necessary.

Maintenance and carrier services now settle from actual cash before profit tax. Replacement funding moves available after-tax earnings into a separate held balance and catches up accumulated unfunded daily targets. See [BusinessOperations.md](BusinessOperations.md) for invoices, operating decisions, reserve release and funded local contracts.

Offers express daily supportable capacity and a first-delivery delay. Farm delay reflects its growing period and any saved paid growth. The quote is not a sale, deposited inventory or a guaranteed future harvest. Continuing inputs, funding, staffing and utility supply remain necessary until actual completion.

## Import offers and commercial decisions

`TradeSupplyPricing` uses discarded, paid shipment previews against real source stock, a compatible idle carrier, carrier money, buyer money and storage. It includes purchased cargo, consumed working fuel, launch service, the quoted empty return and the carrier's own operating and capital reserves. Unused fuel reserves remain assets rather than being charged again as consumed voyage expense.

Import capacity is the shipment quantity divided by the complete outward-and-return duration. A 2,500 kg delivery is therefore not treated as 2,500 kg of daily supply. The offer retains the outward delivery delay. The model currently assumes an empty return; profitable backhaul could improve a real route's result.

Automatic market pricing checks up to two import candidates per short-stocked hub, in deterministic commodity-priority order, within the same star system. Explicit quote functions retain the existing route model's broader capabilities. This bound prevents ordinary market refresh from becoming an unbounded route search. Discovery of unbuilt carriers and automatic interstellar supply-price discovery remain future work.

Below the configured stockpile refill horizon plus the available local first-delivery delay, market pricing sorts available local and delivered daily capacities by price. A complete replenishment basket uses the marginal quoted ask; an incomplete basket uses the volume-weighted ask of attainable quantities. This is a replacement-cost signal before stocks are exhausted, not a claim that today's buyers face an immediate physical shortage. Ample stock allows the ordinary price to fall. No supplier offer means the existing spot calculation remains a fallback; it does not manufacture a viable supply chain.

Investment scoring uses the local electricity quote, declared upkeep, capital recovery, corporate tax and investment target margin. Expected sales are also bounded by available market cash and the proposed input purchases. Shipment sizing, mixed-load selection and corporate facility supply use a surplus after their quoted return costs, taxes and target reserves. A positive gross trading spread alone is no longer enough. This investment hurdle is separate from daily operating quotes and market prices.

These are nonbinding forecasts. Multiple offers can compete for the same cash, inputs or carrier. Commands and ordinary settlement revalidate the chosen action. No goods, workers, fleet movement, money or tax payment is committed by merely inspecting an offer.

## Price movement and stockpile demand

Each local hub creates replenishment demand for a finite stock target for every catalog material. The default target and material-specific overrides are in `engine/src/main/resources/market_stockpile_policy.json`; the current default is 100 kg and the refill horizon is 30 days. Existing population, production, maintenance and construction demand is added separately. Reaching a stock target clears the stockpile refill demand until local use draws stock down again, so the stockpile is a recurring sink rather than unlimited storage.

The daily market refresh recalculates a target price from local supply and demand then moves the posted price 10% of the remaining distance toward it. The ordinary target is bounded by the minimum and maximum spot-price multipliers in `supply_pricing.json`. When local stocks are below the replenishment buffer, supportable production and import offers can establish a replacement-cost floor above that ordinary target. Ore assay value can also adjust price by the quality of the local blend. These adjustments are signals based on local data; they do not guarantee a sale or create missing stock, cash, inputs or transport.

State industry can follow requested replenishment or contract output without passing the funded-profitability test when its empire policy allows it. Private corporations retain their profitability rule. In either case, local stock targets, available materials, power, workforce, working capital and storage limit actual production. See [BusinessOperations.md](BusinessOperations.md) for the state-industry policy.

## Electricity through the supply chain

`GridSupplyPricing` forecasts funded local generation and demand. Plants with the same economic owner form one supplier: their costs and generation are pooled before pricing. The cost baseline covers wages, fuel, upkeep, material replacement, capital reserves and the applicable tax, divided by generated kWh for each supplier. A low-output plant does not independently dictate the tariff for its owner's entire generating portfolio. A data-defined premium then raises the rate in proportion to unmet local demand, so an otherwise identical provider receives a lower target tariff when supply covers demand than when the grid has a deficit. Because the baseline uses generated energy while customer receipts depend on energy actually sold, underused generation can fail to recover all provider costs. The tariff has no fixed per-kWh floor; the posted rate moves toward its daily cost-and-scarcity target by the configured adjustment fraction and is saved with the local grid. If there is no funded generation, there is no local electricity offer or charge, while the saved tariff gradually moves toward zero. Same-day household, factory freight and public transport payments use the posted rate rather than forecasting a second price. A separate data-defined estimate seeds opening household and factory working reserves before any local tariff has been calculated; it is not used to bill electricity. This is not a merit-order dispatch optimizer; an expensive independent provider can still raise the local tariff.

Normal generation follows demand and finite battery headroom, scaling fuel consumption with dispatch. Unfueled capacity cannot curtail available generation. Actual billing uses that day's generated quantities and paid operators. Typed work carries the quoted tariff in its immutable daily energy budget and pays only for work actually done. Household basic-needs budgeting, operating readiness, launch-service quotes, factory investment and ship battery charging read the same local price convention. Stored electrical energy retains its existing unpriced draw policy. The billing API can settle an explicitly supplied quote for isolated settlement checks; ordinary campaign billing uses the cost-derived forecast and saved posted tariff.

Expected sales can fall short if customers lack money, inputs disappear or generation changes. Higher asks do not guarantee profitable operation. Existing funded purchases, unsold stock, growing time, storage, tax collection and owner cash constraints continue to determine actual results. Public subsidies remain explicit.

## Verification and limits

Validation on JDK 27 passed 188 focused tests across 23 suites: 174 tests in the final engine, control and frontend run plus the separately completed 14-test generated-startup suite. This includes current-format save/load, funded logistics, tax settlement, utility billing, production and immutable UI rendering. The entire repository test suite was not run.

Tests check the tax equation against actual corporate tax assessment and collection, loss carryforwards, one-time upstream input pricing, joint-output cost allocation, no speculative residue income, missing resources, unfunded or unpowered offers and prices above the former food cap. Actual grid billing checks that metered receipts cover quoted costs, tax and reserves at the tested funded load. Import checks cover real carrier constraints, return costs, buyer liquidity and inspection without stock creation.

Generated campaign checks retain basic goods, electricity and paid physical production checks. Optional purchases must be paid and manufactured goods must actually reach the market; universal daily luxury consumption is not guaranteed. The non-human fiscal test checks conservation of local cash and explicit debt across ticks rather than assuming every opening budget balances. Government budget calibration remains separate from the corporate investment hurdle.

The new [360-day operating report](reports/SupplyPricingEconomyReport.md) records repeated soil, hydroponic and biosphere harvests with active supply pricing and metered utility costs. The generator gains operating cash in these funded examples. Farms can still lose money because seasonal receipts, underused processing capacity and unsold products are real constraints. The earlier [agricultural economics review](AgricultureEconomics.md) remains a historical baseline with its original fixed-tariff cost figures.

The [40-day contemporary electricity audit](reports/ElectricityTariffStartupAudit.md) compares the saved posted tariff with actual household charges and plant receipts from the settlement journal. It records a move from grid deficit to surplus and declining tariffs afterward. Its annualized output also exceeds the supplied global electricity-generation reference, so starting generation scale needs separate calibration.

The investment target margin, asset life, operating allowances and legacy recipe scales remain provisional. Financing interest, competitive wage formation, retailer operating costs, dedicated crew accounts, detailed depreciation and binding multi-party procurement contracts are not yet modeled. An offer is a conditional operating estimate rather than proof of a self-starting or indefinitely profitable campaign.
