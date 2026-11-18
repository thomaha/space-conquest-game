# Automatic factory operation

## Player responsibility

Factories, farms, mines and power plants operate automatically. Players make infrastructure decisions such as construction, expansion and financing and inspect supply and operating problems. Explicit ship and rocket production orders remain player-controlled. Factory batches, feedstock selections and local supply contracts require no player production orders.

## Daily execution audit

The existing daily path in `SpaceConquestEngine.updateMarketsAndEconomy` refreshes market demand, prepares funded local procurement, advances investment and logistics, prepares operating decisions, pays workers and runs industry and power settlement. `SupplyProcurement.prepare` automatically creates affordable forward contracts and expires invalid commitments. `BusinessOperatingPlan` supplies corporate commercial staffing decisions and public capacity reports. `HouseholdEconomyProcessor` settles payroll.

`IndustryMarketProcessor` buys local physical inputs, limits work by paid staffing, funds and electricity, advances timed cultivation, consumes finite deposits and sells available products against local demand and hub settlement funds. Local stockpile targets now provide a general demand backstop for every catalog material; the target quantities and overrides are defined in `market_stockpile_policy.json`. Product delivery requires physical storage space or an unmet certified-demand cross-dock allowance. `PowerGenerationProcessor` dispatches researched plants against local demand and buys physical fuel. These paths already execute without factory production-order commands. Blocked output remains visible through operating diagnostics.

When a hub's physical storage is full, a supplier may still deliver up to the currently unmet certified demand for that resource. This is a one-day cross-dock allowance for goods expected to be bought and consumed on the next household or industry settlement; it does not let surplus stock bypass storage limits. Hub purchases continue to use available cash and demand-backed credit, and buyer settlement remains the step that pays for and withdraws the goods.

## Removed manual dependencies

Refinery source selection previously allowed an exhausted tailings selection to block later processing until a player selected another source. Source planning now falls back to usable application-defined fresh feedstocks or recoverable retained lots using only the selected body's market inventory. Each completed operation clears the source hint so the next operation can reconsider available inputs. Recoverable full storage can release space through ordinary paid recovery and fresh processing can resume afterward. Selection alone does not consume inventory or manufacture products.

The refinery card now shows automatic operation, application-defined recovery costs and published intake, recovered products and residue. Its input picker and Queue refinery input action are removed. Supply-contract progress remains visible, while manual contract creation and cancellation controls are absent. Construction, expansion and financial infrastructure controls remain available.

## Physical constraints

Automatic selection retains application-defined feedstocks, research gates, recovery fractions, work, reagent purchases, energy budgets, funding limits and elemental conservation. Unrecoverable full storage still blocks processing. Automatic operation does not remove the need for suitable sites, discovered deposits, local inputs, transportation or staffing. Private market-oriented factories pause when expected receipts do not cover modeled costs; public production retains its explicit funding policy. No goods are credited before actual production and delivery.

## Focused verification

Eight focused checks pass: stale-input recovery and automatic recovery from full storage, paid input and electricity settlement, physical shortage and storage blocking, save/load followed by automatic reprocessing, retained-grade conservation and source reconsideration, automatic affordable forward procurement, read-only refinery UI and supply-contract receipts without order controls. These use bounded processor calls and existing save/load fixtures. No full suite or long simulation was run. Ship and rocket production-order code was unchanged.
