# Sanitation startup and cost follow-up

The later [pricing and utilization review](../PricingAndUtilization.md) corrects capital spot revaluation, incomplete-basket pricing and attainable private staffing. It records aluminum near 34.90 credits/kg, ordinary goods near 208.47 and lower seven-day debt while retaining startup supply gaps. The figures below preserve the preceding baseline.

Recorded on 21 October 2026 after adding funded basic containment and resident-aware water planning. The same bounded `OpeningDemandAuditTest` runs seven ordinary ticks without test-injected cash, materials, research or orders. This observed Contemporary start has 7.8 billion people, 113 opening facilities and body ID `saiph_1`. World generation is not seeded, so this is a scenario comparison rather than a deterministic replay of the [earlier observation](OpeningDemandReport.md).

## Service result

| Metric | Earlier observation | Follow-up observation |
| --- | ---: | ---: |
| Minimum daily sanitation coverage | 0% | 100% |
| Household wastewater remaining at day seven | 8.736 billion kg | 0 kg |
| Cumulative live water production | 0.433 billion kg | 10.714 billion kg |
| Closing potable hub stock | 10.540 billion kg | 20.817 billion kg |
| Household collection receipts | 0 | 0 |
| Household savings exhausted | Day three | Day three |
| Day-seven municipal debt | 114.089 billion credits | 111.750 billion credits |

There are no unmet basic material needs in this window. The containment plant processes all 8.736 billion kg of generated sewage by day seven. A temporary household backlog peaks at 459.318 million kg on day five, within the existing sanitation buffer. Its actual daily bills and budget transfers remain finite; it is not a free disposal sink.

Collection transfers zero-value sewage into a funded public process. It gives households no recycling income. The public service's storage retains the resulting contained effluent. No advanced treatment or potable reuse is granted by the starting profile.

## Affordability remains unresolved

Water and sanitation coverage do not establish a balanced economy. Savings still disappear on day three. Ordinary goods ownership stalls near 0.56% and the day-seven ordinary-goods price is approximately 9,030.93 credits/kg. Basic-needs welfare then creates substantial public debt.

The closing finite offers locate two significant cost mechanisms:

| Supplier | Offered kg/day | Offered credits/kg | Operating cost | Daily capital reserve |
| --- | ---: | ---: | ---: | ---: |
| Industrial surface water | 1,760,000,000 | 2.0378 | 17,760,955.84 | 2,564,494,199.00 |
| Copper process-water recovery | 3,150,000 | 14.0533 | 31,525,799.83 | 347,038.20 |
| Ordinary goods assembly | 607,313.96 | 6,692.0027 | 2,762,690,967.99 | 90,200,650.39 |

These are conditional quotes from the closing state, not realized sales or the exact earlier daily quotations. The hub's closing water price is 16.5102 credits/kg. Its forecast water demand is 2.831 billion kg/day, which exceeds the quoted industrial water capacity. The current price rule walks finite offers and uses the last marginal quotation even when the combined offered quantities cannot fill desired demand. A small expensive recovery stream can therefore set the floor charged on a much larger existing inventory. This mechanism requires review alongside actual shortages; changing household allowances would leave it intact.

The industrial water quote's daily capital reserve is over 144 times its operating cost. Construction and machinery replacement are valued using current local input prices. That connects upstream price inflation to future supply quotations. A sustainable capital basis or a change to marginal-price selection must preserve actual material costs, scarcity and finite production rather than introducing an arbitrary free supply or price cap.

Ordinary assembly's closing input prices are:

| Input | Credits/kg |
| --- | ---: |
| Biopolymers | 28.2202 |
| Industrial glass | 699.2085 |
| Aluminum | 23,443.4735 |
| Copper | 3,151.8251 |
| Silicon | 127.3317 |
| Sn-Cu solder | 347.1345 |

In this earlier audit's recipe, 180 kg aluminum per 1,000 kg ordinary-goods batch added about 4,220 credits per batch. The recipe has since changed to include steel and polypropylene and reduce aluminum to 80 kg per batch, so these cost observations describe the earlier input mix. They identified an upstream cost/price issue at that time; output compared with assigned capacity and idle or underutilized equipment also remain relevant.

Luxury output is still zero and local precious contacts and mixed rare earths remain unavailable. Food sales still come from opening reserves during this short window. Those are unresolved supply-chain and lead-time questions.

## Verification and next work

The seven-day sanitation assertion passes. The focused selection records 82 passing checks across funding, households, conserved production, assays, markets and startup. One older ship-thorium fixture errors because it expects demand without compatible captured ship fuel capability; it remains unchanged. All three production modules compile. No full suite or longer campaign was run.

Next, inspect aluminum's actual input, energy, utilization and capital costs and the price-selection rule for insufficient finite offers. Keep basic sanitation's funded service boundary and finite custody intact. Avoid another increase in free opening money or welfare to conceal the cost feedback.

Reproduce the bounded observation with JDK 27: `mvn -pl engine -Dtest=OpeningDemandAuditTest test`. Detailed output is `engine/target/opening-demand-audit.md`. [Basic sanitation](../BasicSanitation.md) records the application and budget rules.
