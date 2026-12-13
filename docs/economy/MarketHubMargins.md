# Market hub margins

## Purpose

Each commercial hub has an owner-set transaction profit margin, separate from the transaction tariff. The margin applies to buyer-facing market purchases. Positive margin adds to the commodity price and the proceeds remain in the hub's working account. Negative margin lowers the buyer's price and spends the hub's working funds to subsidize trade. This retained surplus gives a busy hub working capital to grow its stock over time. The hub's existing replenishment policy determines which materials it seeks and how much it targets; profit does not change those targets by itself. Accumulated funds can finance a larger inventory within the available physical storage capacity. Increasing that capacity remains a separate storage expansion decision.

The governing state receives transaction tariffs. When a tariff applies, it is calculated on the commodity price plus the hub margin and is transferred to the government, not retained by the hub. Hub ownership and the government collecting a tariff can be different entities.

## Policy data

`market_stockpile_policy.json` defines the default margin and slider limits. The current defaults are a 0.5% positive margin and a range from −100% to +100%. New hubs start at the configured default. Owners can change the margin through the commercial hub view; the setting is saved with hub state.

The buyer price for a listed price `P` and owner margin `m` is `P × (1 + m)`. Thus a 5% margin charges 105% of the listed price while −5% charges 95%. A government tariff is an additional charge on that buyer price where transaction tariff rules apply.

## Working capital effects

Buyer payments including the margin enter the hub's market account. Supplier payments, freight purchases and operating transactions continue to debit that account through their existing settlement paths. A negative margin does not mint credits; it reduces the amount credited to the hub and can draw down working funds against underlying purchases.

For goods with a posted, unmet demand, the hub can finance supplier purchases against a bounded credit line. The maximum outstanding market credit debt is the value of one day of the hub's posted demand at wholesale prices. A material's credit use is limited to its currently unmet daily demand, even when the normal stock target covers more days. Buyer receipts repay market credit debt before adding spendable cash to the hub account. This records a liability rather than creating unbacked working capital. Certified demand and delivery remain local to that hub; storage capacity still limits physical stock.

The owner also sets a retained working-capital target. At each daily business settlement, cash above that target is automatically returned to the hub owner after corporate tax at the rate of the empire governing the system. For an empire-owned hub, the after-tax surplus enters the empire treasury. For a corporation-owned hub, it enters that corporation's liquid reserves for its operating costs and investments; the empire receives only the tax. Planetary tax receipts use the local municipal path. A station market with no municipal balance sheet pays the tax directly to the system government's treasury. Lowering the target through the capital control returns the difference immediately; raising it transfers owner funds into the hub. This runs independently for every hub, without requiring per-market collection orders.

The UI estimate uses current local prices, stock targets, paid inbound cargo and free storage. It is a snapshot estimate; prices, demand, supply and transit may change before the hub completes replenishment. Owners can set a numeric target when they need a different reserve level.
