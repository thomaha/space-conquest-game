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

## Follow-up diagnosis from the year-long checkpoint

The later one-year campaign confirmed that the opening staple-food stock is a finite buffer, not a sustainable production plan. In the saved first-day decision, the public food processor requested all 570,380 assigned workers even though its operating account had 128.5 million credits available against an estimated 58.7 billion needed for the assigned capacity. It paid the full 14.26 million credit payroll, spent 114.24 million on crops and produced only 88,805 kg of food. By day 271 the facility had no operating cash and no paid crew. Its staffed capacity was therefore far above both the day's replenishment order and its available working capital.

Under the default state-industry `follow_orders` policy, work-based commodity factories now size paid staffing from local stock replenishment, available inputs and forecast power. They stop hiring when existing output stock is above its refill target and can restart as the local order gap returns. Public services whose application data says they should remain staffed through a brownout retain their assigned crew. This changes daily payroll demand without changing installed factory capacity or creating operating funds.

The same 10-system, 366-day headless campaign was rerun after the staffing change with monthly save/load checkpoints. It completed in 75 seconds and preserved five assigned scientists with `space_mining` at 34.63% progress. Population still fell to about 3.404 billion by turn 367. At turn 241, staple-food hub stock was exhausted, the public processor had no paid workers and roughly 353,000 credits left, while the public farm had no cash and had not harvested since turn 22. Order-based staffing prevents the earlier full-capacity payroll, but it cannot create the working capital or crop flow needed to feed the population.

This does not solve the food chain on its own. The initial food buffer is exhausted after roughly 210 days, the processor's crop input price is far above the staple-food sale price and local farming is not producing a stable replenishment flow. Food affordability, working-capital scale and farm/processor coordination remain separate issues to resolve before another long campaign can establish population sustainability.

The next checkpoint exposed an additional operating failure. On turn 121 the farm still had 9.06 million assigned workers and the public food processor had 570,380, but both had zero paid workers and zero operating cash. The farm also could not draw meaningful power: its recorded daily work requirement was about 226 million kWh while only about 777,000 kWh was available. Public fission plants had large installed capacity but their opening accounts were not eligible for the infrastructure subsidy mechanism. The system already directs 20% of its 15.6 million credit daily budget to infrastructure, so a 25% share of that allocation is now declared for nuclear power operation, alongside the existing 75% share for sanitation. Opening public plant accounts now opt into that funding only when their application declares a share. Subsidies remain limited to the system's actual infrastructure budget; this is not a treasury or credit creation rule. A further campaign checkpoint is needed to see whether power allocation and paid staffing now sustain crop production.

The one-year rerun confirms that power funding improved generation at first but did not fix food sustainability. On turn 1, public fission capacity supplied about 18.5 million kW and the grid was not in brownout. By turn 121, generation was about 11.1 million kW and the food processor had no paid staff or cash. The processor's 570,380 assigned jobs are not the same as paid jobs; at turn 1 it paid 77,001 and produced about 6.16 million kg of food. The farm's 9.06 million assigned jobs remained unpaid. By turn 241, grid generation had collapsed to about 38,900 kW. The campaign completed at turn 367 with only 135,960 population remaining. The hub still showed about 36.2 billion kg of food at that point because demand had collapsed along with population. Therefore the factories have both a capacity mismatch and a working-capital mismatch: the assigned workforce is enormous, yet funded production is far below population demand. Increasing headcount or adding plants alone would not solve it. The next fix should size staple-food production against actual local demand and give state food production an explicit, bounded funding source drawn from an existing public appropriation or owner treasury.

The following campaign tested the coproduct staffing correction. The food processor had been starting production to fill agricultural-biomass demand even while staple food was far above its 30-day refill target. It sold the biomass but retained the unsold food, draining its cash. Production staffing now compares saleable coproduct value per kg at wholesale bid prices against primary-output value per kg; lower-value coproduct demand cannot start the process, while a primary-food shortage still can. A 366-day headless run completed with about 1.12 billion population remaining, compared with 136 thousand in the previous run. Food still ran out and power generation later collapsed, so this fixes wasteful coproduct-driven operation but does not complete the population-scale food supply or financing work.

The subsequent market-pricing change compares stock against the local refill target, including production lead time, rather than one day's demand alone. The existing startup buffer was not absent: on day 1 the hub held about 173.8 billion kg of staple food (roughly 211 days of demand) and 8.56 billion kg of harvested crops (150 days of the food processor's rated input). Food prices rose as the inventory fell below its replacement horizon. A fresh 366-day run completed in 74 seconds, but population fell to 22.8 million by day 367. The crop reserve remained untouched and the hub still held 33.2 billion kg of food because demand had collapsed.

This run points to water as the nearer survival bottleneck, not a missing pre-harvest food stock. Day 1 purified-water inventory was about 45.2 billion kg against 3.69 billion kg/day of demand, or about 12 days. At day 91 it was about 5.0 billion kg against 5.0 billion kg/day. Population then fell from 7.8 billion to 3.19 billion by day 121 while staple-food stock was still 87.2 billion kg, over 240 days of then-current food demand. The opening surface-water treatment facility was producing about 1.55 billion kg at day 121, only around half of the 3.26 billion kg/day water demand after the population decline. Its assigned crew was 646. This is a production-capacity and initial-water-buffer mismatch; simply adding more food or crop stock would delay a different failure. The next survival correction should bring ordinary water production closer to local demand and provide a bounded startup buffer while checking the required crew and power against the rest of the economy.

## Market delivery saturation checkpoint

The next fresh 10-system campaign disproved the missing-opening-stock hypothesis. It began with about 174 billion kg of staple food and 8.6 billion kg of harvested crops. On day 121, the local hub held 78.9 billion kg of food and 8.6 billion kg of crops, but the market storage was effectively full: 485.35 billion kg used of 485.35 billion kg capacity. Low-priority construction aggregate alone occupied about 241.9 billion kg. The water treatment facility held about 135.6 billion kg of unsold water while the hub was short by about 1.84 billion kg against that day's water demand. Food and water output was therefore being stranded behind the common storage limit.

Industrial sales now have a one-day cross-dock allowance equal to the unmet certified demand for that resource. It lets the next household or industry settlement withdraw the delivered quantity without expanding the hub's permanent warehouse. A full-year rerun retained water supply near daily demand and ended at about 4.97 billion residents instead of 46 thousand. Food later became the limiting good: by day 301, the hub had only about 46 million kg of food against 1.23 billion kg of demand. The farm and food processor then had long periods without paid workers, so sustained food production and its operating finance remain unresolved. Opening fission plants also now use a provisional 10 technicians per 10 MW rather than 100, based on IAEA large-plant staffing averages; this reduced an unrealistic crew burden but did not alone stabilize the campaign.

A trial that included full staple-food demand in the opening supplier target estimated 1,032,038 size-one food-processing units and was rejected by the opening capital guard: the setup required about 5.78 billion credits against 2.87 billion available. The guard correctly prevents silently creating funds. A sustainable food plan therefore needs a staged capacity ramp or explicit reallocation of the existing opening capital and food stock; simply marking the whole demand as an opening factory target is not affordable under current scenario data.

This is a single Contemporary Terran setup. Starting area, local geology, race and reproducible randomness must eventually influence ownership, target fractions and supporting resources as recorded in [Starting conditions](../../world/StartingConditions.md). These targets and crop endowments must not become universal defaults for every planet.

## Focused verification

Six focused checks pass across `OpeningHouseholdIndustryTest`, `OpeningSteelIndustryTest`, `FoodQualityIndustryTest` and `OpeningDemandAuditTest`. They cover joint household/industrial food targets, local input and power coverage, finite crop inventory without deposits, reachable research, adult workforce by profession, funded startup and treasury conservation, insufficient-budget rejection, application-defined food production and the seven-day accounting invariants. Engine, control and frontend compile.

Run the bounded audit with JDK 27 using `mvn -pl engine -Dtest=OpeningDemandAuditTest test`. Full day-by-stratum diagnostics are written to `engine/target/opening-demand-audit.md`. No full repository suite or longer simulation ran.

## Opening capacity correction

The opening industry planner now credits nominal output already installed on the selected inhabited body when sizing additional supply for materials listed as resident-demand goods. This avoids planning a second full resident-demand production chain on top of local facilities already present in the scenario. The credit is material based and uses the facility's recipe and installed work capacity; it does not add output from other bodies or change a facility's ownership, funding or tick operation. Existing output capacity is only a planning estimate and still needs a campaign check against actual paid work and market settlement.

The focused opening-capacity test passes with the new offset. The broader `OpeningSteelIndustryTest` currently has three failures: the funded opening plan exceeds its test treasury by about 8.6 billion credits, the conditional ferrite facility does not record output on its first tick and the steel-scrap reserve assertion is short. These remain visible for the next economy pass; no treasury or inventory was created to silence them.

Public soil cultivation and food processing now opt into the existing demand-checked operating-capital mechanism. When a facility has viable output demand but its working cash falls below policy reserve, the transfer comes from the owning empire treasury and is recorded in the financial ledger. The transfer is limited by the reserve policy and available treasury; it does not create market stock or credits. A focused food-processing checkpoint now verifies the funded plant buys crops during the replenishment phase, turns those inputs into food on the following day and retains its operating cash, transactions and output across save/load. This addresses a cash-refill gap but does not establish that the empire treasury can sustainably finance the modeled food volume. The funding tests distinguish treasury operating cash from municipal subsidies and scale test staffing with installed capacity. The scale case also fills the configured stock target except for a small remaining shortage. All seven tests in `PublicOperatingCapitalTest` pass.

## Forty-day household cash-flow checkpoint

A fresh 40-day `OpeningDemandAuditTest` run on seed 42 kept the generated homeworld population at 7.8 billion with no recorded deaths. Water and essential supplies remained fully covered; by day 40, basic requirements were at 92.5% and luxury requirements at 91.8%. The local food stocks remained available, so the opening food chain was not the immediate short-run survival blocker in this run.

Household finances are still unstable. Combined household savings fell from 8.43 trillion credits on day 1 to 1.98 trillion on day 40. On day 40, the strata received about 51.4 billion credits in net wages and spent about 195.5 billion credits, with household-funded services included in spending. Paid employment was about 2.19 billion of 4.71 billion working-age residents: roughly 1.36 billion service workers, 626 million industry workers and 204 million public workers. Local market debt reached 990 billion credits while the municipal balance remained positive by about 25.5 billion credits that day.

The next stabilization work should explain the household income and employment gap and the growing market liability before increasing consumption or production targets. This one generated starting world and 40-day window provide a diagnostic, not universal workforce quotas or a long-term equilibrium. Reproduce with JDK 27 using `mvn -pl engine '-Dtest=OpeningDemandAuditTest' '-DopeningDemandAudit.days=40' test`; output is `engine/target/opening-demand-audit.md`.
