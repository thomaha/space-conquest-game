# Fluoride supply and operating finance

The subsequent [household supply startup review](HouseholdSupplyStartup.md) sizes a complete chain for a funded ordinary replacement target and extends application-opted-in reserves to copper refining, polysilicon refining and ordinary assembly. Its newer observations include normal starting possessions. The baseline and results below describe the earlier supplier scale and household setup.

## Findings and corrections

The agreed seven-day review on 21 October 2026 found that the revised [fluorspar/HF route](../industry/FluorineIndustry.md) produced enough HF but cryolite exhausted its operating cash. Its small physical buffer then ran out and stopped aluminum. Oxygen electrolysis also remained idle despite local oxygen demand and available machinery.

Local production quotes previously bounded the offered quantity by one day's demand while including the cost of a larger replenishment run. Actual procurement could then buy that larger quantity at the inflated unit price. Quotes now divide the bill across the actual finite offered replenishment quantities, bounded by physical output, outstanding local stock targets, producer inventory and existing contracts. The full applicable capital allowance remains in the quoted bill. Unsupported coproduct sales still earn no forecast credit.

An explicit buyer request can now quote a declared byproduct even when primary-product stock is full. Once a funded contract exists, ordinary staffing and execution honor that work. The regression check pays for actual oxygen production and delivery while surplus hydrogen remains in producer custody. This does not let speculative byproduct demand start production without a funded commitment.

Automatic procurement retains its two-new-contract bound per hub and turn but ranks candidates by local stock coverage before unit price. A cheap, adequately stocked material no longer repeatedly displaces a near-empty oxygen or chemical supply merely because its price per kilogram is lower. Acceptance still reserves existing market cash and storage and revalidates supplier capacity.

Copper process water now has a provisional reference of 0.01 credits/kg in commodity data. The former generic 10-credit fallback priced this feed far above clean water, making paid recovery structurally loss-making. Actual supplier quotes, local scarcity and assays still apply. This is a game calibration for a segregated recoverable stream rather than a universal wastewater price or a free recovery allowance.

## Application-defined working capital

`OperatingReservePolicy.automaticFunding` defaults to false. HF production, cryolite synthesis, copper water recovery and water electrolysis opt in through application data. Their public facilities can automatically receive existing owner treasury cash when the shared readiness quote finds viable local work and a reserve shortfall. Private facilities retain their existing corporate cash arrangements and Hive allocation is unchanged.

| Application | Size-one maximum operating cash | Target reserve | Refill trigger |
| --- | ---: | ---: | ---: |
| HF production | 100 million credits | Three operating days | Below one operating day |
| Cryolite synthesis | 3 million credits | Three operating days | Below one operating day |
| Copper water recovery | 250,000 credits | Three operating days | Below one operating day |
| Water electrolysis | 50,000 credits | Three operating days | Below one operating day |

The maximum is a ceiling, not an automatic allocation. Commodity-factory ceilings now scale with actual installed size and parallel equipment pools through the existing shared sizing policy. Power plants retain their generation-capacity scaling. Requested cash uses attainable trained staffing, current local inputs, outstanding replenishment, available deposits, power, maintenance and the application's target days. Stocked, unresearched, physically blocked or treasury-constrained plants receive no transfer. The declared owner treasury floor remains enforced and sequential quotes revalidate available money.

Funding runs through the tick-owned business close after paid production, ordinary tax and replacement settlement. It prepares the next operating day and records the actual treasury debit and facility credit. It does not create goods, wages, profit, deposits or credit. Current-format save/load preserves the funded accounts and reloading does not repeat a transfer against the same unchanged target. The separate standing municipal sanitation appropriation is retained.

## Seven-day observations

Both observations use the Contemporary Terran opening with 7.8 billion residents, 113 facilities, two generated systems and no AI empires. The latest body is `curtiss_1`. The world generator is not seeded, so these are comparable scenario observations rather than an identical checkpoint replay. No test-injected cash, stocks, research or orders are added.

| Metric | Revised fluoride route before financing corrections | After corrections |
| --- | ---: | ---: |
| HF produced | 64,030 kg | 73,789 kg |
| Cryolite produced | 52 kg | 24,353 kg |
| Closing cryolite stock | 0 kg | 17,615 kg |
| Aluminum produced | 202,594 kg | 536,886 kg |
| Consumer goods produced | 620,029 kg | 1,521,450 kg |
| Copper process water recovered | 5,264,297 kg | 21,973,069 kg |
| Oxygen produced | 123,077 kg | 5,019,712 kg |
| Closing oxygen credits/kg | 172.77 | 3.28 |
| Closing household savings | 102.635 billion credits | 105.307 billion credits |
| Welfare paid | 0 | 0 |
| Closing municipal debt | 0 | 0 |
| Minimum basic needs and sanitation coverage | 100% | 100% |

Cryolite starts with 4,000 kg and closes above that buffer; aluminum produces on every audited day. Copper water recovery also produces every day. HF retains about 64,445 kg at the hub and intentionally pauses on some days when its replenishment need is covered. Full sanitation is retained throughout and household wastewater backlog closes at zero.

Posted prices do not all fall. Closing cryolite is about 457.17 credits/kg, HF 520.97, aluminum 35.93, copper 80.99 and consumer goods 43.20. Before corrections, an exhausted cryolite supplier had no offer and the posted 20-credit fallback did not buy sustainable replacement production. A low posted price alongside zero producible supply was not evidence of an inexpensive operating chain. Closing forward offers and the posted price can differ because they use different moments' stocks and tariffs.

## Financing evidence and remaining limits

The four opted-in applications receive about 16.091 million credits of actual treasury transfers across the window: 3.966 million for cryolite, 0.115 million for copper water recovery and 12.011 million for public water electrolysis. HF needs no additional transfer. These amounts include working cash held for subsequent days rather than only current operating expense.

Cryolite closes with about 3.901 million operating credits and water electrolysis with 15.960 million. Cryolite receipts of 4.238 million remain below operating expenses of 4.408 million before replacement allowances. Combined electrolysis receipts are about 11.150 million against 12.912 million of operating expenses. Continued operation is therefore supported by finite owner funding, not proven independent profitability. Copper water recovery records 11.448 million receipts against 0.401 million expenses and closes with 9.309 million cash. HF receipts exceed operating expense by about 0.387 million before replacement funding.

Savings still decline and initial food and durable stocks supply most household consumption. Consumer production averages about 217,350 kg/day while advertised demand remains around 220 million kg/day, including industrial demand and replenishment. Installed upstream capacity still does not match household replacement demand. Silicon prices, sulfuric-acid costs, procurement escrow and surplus output custody also remain relevant. No longer campaign, general equilibrium or full supplier-capacity expansion is claimed.

Next, select a funded local production target and size its researched suppliers, workforce, utilities and working capital together. Keep [starting area, geology, race and bounded randomness](../world/StartingConditions.md) as generation requirements rather than compensating for mismatches with recurring free supply.

## Focused verification

Thirty focused checks pass across `PublicOperatingCapitalTest`, `ReplenishmentQuoteTest`, `SupplyPricingTest`, `FactoryStaffingTest`, `FluorineIndustryTest`, `PublicIndustryFundingTest`, `BusinessSettlementTest` and `OpeningDemandAuditTest`. They cover exact treasury-to-facility conservation, blocked and repeated transfers, scaled ceilings, reduced replenishment requests, current-format reload, whole-quantity cost recovery, funded byproduct delivery, input and power debit, tax and replacement settlement and full seven-day sanitation. Engine, control and frontend compile. No full repository suite or longer simulation ran.

With JDK 27, run the bounded observation using `mvn -pl engine -Dtest=OpeningDemandAuditTest test`; output is `engine/target/opening-demand-audit.md`. Focused checks use `mvn -pl frontend -am -Dtest=PublicOperatingCapitalTest,ReplenishmentQuoteTest,SupplyPricingTest,FactoryStaffingTest,FluorineIndustryTest,PublicIndustryFundingTest,BusinessSettlementTest -Dsurefire.failIfNoSpecifiedTests=false test`.
