# Seven-day household needs startup review

## Scope and findings

This 21 October 2026 review covers the Contemporary Terran opening after slower durable use by lower strata and the new subsistence, basic and luxury food groups. It records seven ordinary daily ticks with 7.8 billion residents, two generated systems and no AI empires. Automatic investment remains active. No test-injected research, facilities, cash, stock or orders are added after scenario creation.

The baseline home is `kitalpha_ab_prime` with 112 facilities. The revised home is `achernar_1` with 115 facilities. World generation is unseeded and combat uses seed 42, so the observations compare scenario settings rather than replaying an identical saved world. No longer campaign or full repository suite was run.

Every stratum retains full staple-food, drinking-water and sanitation coverage on all seven days. Minimum household subsistence coverage remains 100%, both severe-shortage counters remain zero and there are no subsistence deaths. This verifies a supplied opening, not survival after a future supply interruption. Shortage mortality is covered separately by focused household tests.

The baseline reveals a food-quality cliff: finer and exclusive food are fully purchased from their seven-day opening stocks, both stocks reach zero and neither preparation application is known or installed. Food processing is researchable but also absent. This does not cause starvation while subsistence is supplied, but basic and luxury satisfaction would lose their quality-food component after those buffers are spent.

## Scenario correction

`OpeningIndustryPlan` now includes eligible household food requests alongside durable replacement requests when applying `householdProductionFractions`. The Contemporary Terran profile selects 100% finer-food demand and 100% exclusive-food demand, with the existing 10% ordinary-durable replacement target and zero luxury-durable production target unchanged.

Supplier selection stays in scenario data and every process capability remains technological application data. The planner recursively includes the shared finer-food feed used by exclusive meals, upstream staple-food processing, crop stock, crews, installed equipment, power, fuel and working cash. Research for the three prebuilt applications is granted through the existing reachable-knowledge planner, without granting precious-metal luxury-durable or advanced nuclear applications. Other starts have no new matching profile.

| Process | Installed batches/day | Rated output kg/day | Assigned crew |
| --- | ---: | ---: | ---: |
| Food processing | 57,038 | 45,630,400 staple food plus 11,407,600 biomass | 570,380 |
| Fine food preparation | 45,630 | 45,630,000 finer food | 456,300 |
| Exclusive food preparation | 3,900 | 3,900,000 exclusive food | 117,000 |

Direct household finer-food demand is 41,730,000 kg/day. Exclusive preparation consumes another 3,900,000 kg/day of finer food, so the shared supplier is sized for both uses. Whole-line rounding accounts for the small upstream staple-food excess.

The finite harvested-crop endowment is 6,844,560,000 kg: 120 days of the food processor's rated inputs. It bridges the existing growing-season horizon and is represented as market inventory, never a geological deposit or recurring refill. The generic scenario unit ceiling rises from 10,000 to 100,000 to accommodate these numerous small application-defined processing lines. Factory size scaling is unchanged.

The complete revised district transfers about 2.154 billion credits from the existing startup treasury: 1.173 billion to facility reserves and 981.410 million to additional market working cash. It leaves 1.644 billion credits in treasury and preserves the configured 25% startup treasury floor. The approximately 690 million additional allocation is a real treasury debit. Pre-existing market cash is separate from this district's transfer.

Rated district industry requires 454.810 million kWh/day with 546 million kWh/day of additional installed generation. The district assigns 3,551,090 jobs and all local industry assigns 32,858,882. Focused checks verify that jobs fit the initial working-age population by profession. The setup still rejects an unaffordable district without mutating its input.

## Observed production and stocks

| Metric | Before food-chain correction | Revised food chain |
| --- | ---: | ---: |
| Finer food produced over seven days | 0 kg | 319,410,000 kg |
| Exclusive food produced | 0 kg | 27,300,000 kg |
| Closing finer-food hub stock | 0 kg | 299,910,000 kg |
| Closing exclusive-food hub stock | 0 kg | 27,300,000 kg |
| Closing finer-food price | 8.00 credits/kg | 3.20 credits/kg |
| Closing exclusive-food price | 24.00 credits/kg | 9.60 credits/kg |
| Ordinary goods produced | 25,592,623 kg | 25,599,000 kg |
| Closing household savings | 134.584 billion credits | 135.074 billion credits |
| Welfare paid | 0 | 0 |
| Municipal debt | 0 | 0 |
| Recorded operating transfers | 199.125 million credits | 196.801 million credits |

Both quality-food plants produce their full chosen rate every audited day. Their closing stocks match the revised opening stocks, rather than concealing consumption with a new daily grant. Finer-food opening stock includes its additional two-day industrial input buffer for the exclusive-food plant. Quality production receives no additional operating transfers in this window.

Fine food records 613.189 million credits in input, wage, power and maintenance expenses against 919.092 million in sales receipts. Exclusive food records 128.191 million in expenses against 218.993 million in receipts. Those are positive operating margins before replacement funding and tax, not a long-term profitability guarantee.

The upstream food processor remains intentionally idle: existing staple-food stocks exceed local replenishment targets throughout the window. Its retained cash and crop reserve are finite and no processing output or farm harvest is inferred from its installed nameplate. Staple-food hub stock falls from 175.097 billion to 169.318 billion kg as households and finer-food preparation consume the buffer. Future harvest and replenishment operation remain unverified beyond seven days.

## Household income and affordability

Every stratum retains 100% subsistence, finer-food and applicable exclusive-food coverage, with normal durable ownership preserved over the window. Nevertheless, spending far exceeds recorded wages.

| Stratum | Residents | Initial savings | Closing savings | Seven-day net wages | Seven-day spending |
| --- | ---: | ---: | ---: | ---: | ---: |
| Basic | 2.340 billion | 46.800 billion credits | 42.885 billion credits | 1.373 billion credits | 5.373 billion credits |
| Comfortable | 3.510 billion | 70.200 billion credits | 61.053 billion credits | 0.263 billion credits | 9.737 billion credits |
| Affluent | 1.950 billion | 39.000 billion credits | 31.137 billion credits | 0.036 billion credits | 8.459 billion credits |

Net wages deduct income tax and spending includes electricity. Recycling receipts also contribute to savings. The table does not equate profession-based consumption strata with measured personal wealth.

Total savings decline from 156 billion to 135.074 billion credits, a loss of about 20.926 billion over seven days. Better food supply improves the ending balance by about 491 million relative to the baseline but does not solve the income gap. The installed employment base is small relative to the resident population and higher profession-based expectations are not matched by broad paid employment.

The revised opening records 196.801 million credits of operating transfers: approximately 117.204 million to ordinary assembly, 51.347 million to copper refining, 23.328 million to polysilicon refining, 2.018 million to cryolite and 2.904 million through the existing sanitation appropriation. These transfers include next-day cash reserves rather than only losses.

Ordinary assembly receipts of 501.674 million remain below operating expenses of 503.794 million before replacement and tax. Its operation is still treasury-supported. No money creation or automatic wage inflation was added to conceal the affordability result.

## Remaining supply limits and next step

The lower durable-use rates reduce ordinary replacement demand to 36,562,500 kg/day and luxury-durable replacement to 7,605,000 kg/day. Installed ordinary assembly is 3,657,000 kg/day and reaches that whole-line capacity on all seven revised days. Its local input suppliers meet that selected target. This still covers only about 10% of total ordinary replacement requirements.

Ordinary hub stock falls from 452,156,250 to 221,817,750 kg. Luxury-durable stock reaches zero with no replacement production. Their existing owned goods soften later utility losses but do not remove those requirements. Agricultural biomass, crop inputs and staple food still rely on finite opening buffers over the observed window.

The next priority is the population-scale income and employment model: explain the gap between household expenditure and paid jobs before increasing discretionary requirements or expanding more plants. A separate funded luxury-durable path also remains future work. The current result establishes seven-day subsistence coverage and local quality-food replacement, not a sustainable overall economy.

This is a single Contemporary Terran setup. Starting area, local geology, race and reproducible randomness must eventually influence ownership, target fractions and supporting resources as recorded in [Starting conditions](../../world/StartingConditions.md). These targets and crop endowments must not become universal defaults for every planet.

## Focused verification

Six focused checks pass across `OpeningHouseholdIndustryTest`, `OpeningSteelIndustryTest`, `FoodQualityIndustryTest` and `OpeningDemandAuditTest`. They cover joint household/industrial food targets, local input and power coverage, finite crop inventory without deposits, reachable research, adult workforce by profession, funded startup and treasury conservation, insufficient-budget rejection, application-defined food production and the seven-day accounting invariants. Engine, control and frontend compile.

Run the bounded audit with JDK 27 using `mvn -pl engine -Dtest=OpeningDemandAuditTest test`. Full day-by-stratum diagnostics are written to `engine/target/opening-demand-audit.md`. No full repository suite or longer simulation ran.
