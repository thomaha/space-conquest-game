# Replacement pricing and attainable factory staffing

The subsequent [copper and demand capacity review](CopperAndDemandReview.md) adds a bulk ore reference correction, extends attainable staffing to public commodity suppliers and bounds further production by local replenishment. The observations below describe the preceding implementation.

## Changes

Factory engineering replacement values now use application-owned construction bills and captured installed machinery at commodity reference prices. Temporary spot inflation no longer immediately revalues factories and raises their replacement allowance again. Grid quotes, factory allowances and factory business-asset values share this basis. The 3,600-day recovery period is unchanged.

This is an engineering valuation rather than a historical invoice or an executable construction quote. Actual construction, operating inputs, electricity, wages and tax still settle against current local conditions. Carrier valuation retains its existing local-price convention. No money, goods, research or opening stocks are added.

An incomplete daily replenishment basket now uses the volume-weighted ask of its finite offered quantities. The unfilled remainder is not priced at the last small supplier's ask. Complete baskets retain the marginal-price rule and ordinary scarcity pricing remains a floor. A single expensive supplier can still quote an expensive product. Individual supplier quotes and funded contracts retain their own terms.

Private typed factories now derive prospective crew from attainable work, bounded by inputs, deposits, allocated energy, retained-output space, installed machinery, research, operator skill and automation. Quotes and the automatic operating plan share this calculation. Actual household payroll pays the resulting requested workers. Configured staffing and installed machinery remain intact, allowing increased operation when supply improves. Public assigned-service staffing is unchanged.

The complete installed-capital allowance remains in each quote even when its private crew shrinks. Existing profit checks can still pause production or select smaller funded operation. No named factory behavior or new recipe table is introduced.

## Seven-day comparison

Recorded on 21 October 2026 using the bounded Contemporary scenario: 7.8 billion residents, two generated systems and no AI empires. The latest observed body is `meissa_prime`. Generation is not seeded, so these are scenario observations rather than identical checkpoint replays. No test-injected money, inventory, research or orders are added.

| Metric | Previous observation | After corrections |
| --- | ---: | ---: |
| Aluminum credits/kg | 23,443.47 | 34.90 |
| Potable water credits/kg | 16.51 | 0.60 |
| Ordinary goods credits/kg | 9,030.93 | 208.47 |
| Closing consumer factory paid crew | 883,025 | 20 |
| Household savings exhausted | Day three | Day five |
| Day-seven municipal debt | 111.750 billion credits | 4.684 billion credits |
| Minimum sanitation coverage | 100% | 100% |

Basic material needs remain fully supplied during these seven days. Containment processes each day's 1.248 billion kg of wastewater and no household backlog remains at day seven. These results retain the sanitation expense and do not grant advanced potable reuse.

After the capital correction alone, aluminum falls to roughly 34.90 credits/kg but ordinary goods remain near 7,509 credits/kg: actual payroll still includes 883,025 workers despite inputs and power permitting only a few batches. Correcting both quoted and paid crew is necessary to remove that overhead concentration.

## Aluminum cost trace

The final electrolysis day pays 2,150,635.69 credits for actual materials, 381,953.37 for electricity and 25,000 for 1,000 workers. Rated capacity remains one batch/day with 1,450,000 kWh per batch. The recipe still consumes 200,000 kg alumina, 45,000 kg carbon anodes and 2,000 kg cryolite-equivalent makeup. Chemistry, recovery and retained residue are unchanged.

Closing input prices are approximately 7.9407 credits/kg for alumina, 12.3220 for anodes and 4.0000 for cryolite. Those quantities explain the paid input bill. Forward offers use a fresh grid quote, so their electricity estimate need not equal the just-completed day's settled charge.

Over seven days, electrolysis produces and sells 617,196.68 kg of aluminum. Its sales receipts of 20,181,375.95 credits exceed recorded operating expenses of 17,847,158.89 by about 2.334 million before the replacement allowance. Bayer refining and anode manufacture also record positive receipts less operating expenses. This does not establish long-term profitability for every supplier.

Electrolysis's quoted daily reference capital allowance is 84,236.11 credits. Industrial water's allowance falls from about 2.564 billion credits/day in the prior observation to about 99.562 million, retaining the cost of its large installed estate without immediate spot revaluation.

## Remaining limits

The opening is still not balanced. Ordinary-goods production totals only 434,624.92 kg over seven days while closing desired demand is about 212.1 million kg/day. Copper remains near 856.43 credits/kg. Nominal aluminum demand is about 31.8 million kg/day against a quoted local electrolysis capacity of 100,000 kg/day. Supported supplier capacity remains a major constraint.

Cryolite manufacture ends without operating cash while opening reserves still cover consumption. Electrolyte replacement is therefore not yet self-sustaining. Luxury output still lacks precious contacts and mixed rare earths. No food harvest occurs during this short window. Savings still disappear by day five and municipal debt persists.

Next, reconcile retained household-industry demand with funded local supply, starting with copper and attainable consumer output. Review public working-capital distribution and electrolyte replacement before extending any campaign claim. Keep [area, race, geology and variation](../world/StartingConditions.md) in future startup choices rather than inserting free money or materials.

## Focused verification

Forty-two checks pass across `SupplyPricingTest`, `FactoryStaffingTest`, `AluminumSiliconIndustryTest`, `BusinessSettlementTest`, `HouseholdEconomyProcessorTest`, `PublicIndustryFundingTest` and the seven-day `OpeningDemandAuditTest`. They cover stable reference valuation under spot inflation, actual operating-input costs, complete and incomplete baskets, shared quote/payroll crew, real wage debit, paid energy, elemental conservation, tax and reserve settlement, public financing and sanitation. Engine, control and frontend compile.

An additional `ProductionWorkTest` run reports eight older alloy-work fixture failures: three assertions and five missing-output errors. These fixtures assume earlier alloy inputs, equipment and residence values; even their direct `ProductionWork.quote` assertions disagree with the current catalog. `ProductionWork` and those fixtures remain unchanged. This is separate from the current passing checks and previously recorded thorium/rare-earth fixture gaps. No full suite or longer simulation was run.

With JDK 27, reproduce the bounded observation using `mvn -pl engine -Dtest=OpeningDemandAuditTest test`; details are generated at `engine/target/opening-demand-audit.md`. Focused pricing and staffing checks use `mvn -pl engine -Dtest=SupplyPricingTest,FactoryStaffingTest test`.
