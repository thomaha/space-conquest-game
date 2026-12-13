# Electricity tariff startup audit

## Setup

Recorded on 5 December 2026 using the 40-day `OpeningDemandAuditTest` run with JDK 27. The test generates a Contemporary start with seed 42, two systems and no AI empires, then advances forty normal daily turns without injecting additional money, goods or research. Tariffs are read from each saved grid snapshot. Household charges and power-plant receipts come from the balanced `POWER_MARKET_SETTLEMENT` journal entry for that turn.

## Grid observations

| Day | Generation kW | Demand kW | Posted tariff credits/kWh | Household electricity charges | Power-plant receipts | Net kW | Stored kWh | Brownout |
| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | --- |
| 1 | 0.00 | 3,116,270,122.13 | 0.0709 | 0.00 | 0.00 | -3,116,270,122.13 | 0.00 | Yes |
| 2 | 3,979,762,845.06 | 4,756,693,725.32 | 0.0704 | 1,411,747,000.28 | 1,506,565,828.66 | -776,930,880.26 | 0.00 | Yes |
| 3 | 5,680,971,661.32 | 4,532,290,715.55 | 0.0718 | 1,439,359,042.22 | 1,536,032,410.73 | 1,148,680,945.77 | 10,000.00 | No |
| 5 | 5,250,026,609.69 | 4,275,807,147.01 | 0.0705 | 1,412,119,160.66 | 1,506,962,984.88 | 974,219,462.68 | 10,000.00 | No |
| 10 | 6,424,949,307.35 | 5,021,974,724.70 | 0.0592 | 1,185,992,561.49 | 1,265,648,778.30 | 1,402,974,582.64 | 10,000.00 | No |
| 15 | 6,589,117,526.80 | 5,526,567,050.78 | 0.0508 | 1,017,687,212.87 | 1,086,039,339.10 | 1,062,550,476.01 | 10,000.00 | No |
| 20 | 6,431,213,221.45 | 5,769,207,428.63 | 0.0513 | 1,029,197,525.89 | 1,098,322,732.85 | 662,005,792.82 | 10,000.00 | No |
| 30 | 6,392,698,857.08 | 5,840,145,242.41 | 0.0487 | 975,587,759.62 | 1,041,112,310.64 | 552,553,614.67 | 10,000.00 | No |
| 40 | 5,780,488,464.28 | 5,160,809,206.91 | 0.0460 | 854,348,721.52 | 916,337,290.95 | 619,679,257.37 | 10,000.00 | No |

## Findings and limits

The posted rate and actual settlements are changing during the campaign. On days 2 and 3, household electricity payments were about 94.8 million and 96.7 million credits below total plant receipts; other billed consumers account for the difference in this grid settlement. By day 40 that gap was about 62.0 million credits. The first day had no generated electricity, so it had no household bill or plant receipt.

The rate rose from 0.0704 to 0.0718 credits/kWh as the grid moved from deficit to surplus between days 2 and 3. A controlled test holding provider output and costs constant confirms that the shortage premium lowers the tariff when supply moves from deficit to surplus. During this run, the posted rate then declined to 0.0460 as the system remained in surplus. This supports the intended price response over the observed window; the rate is still moving on day 40 and has not reached a demonstrated steady state.

The day-40 generation rate, if annualized, is about 50,637 TWh. That is roughly 59% above the supplied 2025 global generation reference of 31,747 TWh. Day-40 demand annualizes to about 45,215 TWh. This one scenario has more grid output than the real-world calibration, so the opening generation and load scale still need review separately from tariff behavior.

The application-level day-40 output mix also differs from the configured reference. Annualizing the observed daily output gives:

| Application | Observed annualized output | Observed share | Reference share |
| --- | ---: | ---: | ---: |
| Thermoelectric | 21,156.7 TWh | 41.8% | 33.1% |
| Natural gas | 8,125.4 TWh | 16.0% | 21.8% |
| Hydropower | 5,218.5 TWh | 10.3% | 14.0% |
| Nuclear fission | 5,688.7 TWh | 11.2% | 8.9% |
| Solar | 4,821.9 TWh | 9.5% | 8.8% |
| Wind | 5,433.6 TWh | 10.7% | 8.5% |
| Geothermal | 192.2 TWh | 0.4% | 0.3% |
| Combustion | 0.0 TWh | 0.0% | 2.6% |
| Biomass | 0.0 TWh | 0.0% | 2.2% |

The source shares above total to approximately 100% of observed generation. The reference shares also include 2.6% combustion and 2.2% biofuels, but the corresponding facilities are idle on day 40: each has no paid workers and zero maintenance coverage. Gas and hydro are still below target while thermoelectric is above target. Removing legacy power plants from the opening economy eliminated duplicate nuclear capacity and moved the mix closer to the reference, but the remaining gap points to dispatch, staffing and operating-fund behavior rather than the configured reference shares alone. The next calibration should establish why these facilities lose staffing and maintenance coverage before adjusting source capacities.

These measurements are one seeded starting-world observation, not universal campaign targets. The UI shows the saved posted tariff and does not forecast a future rate. Reproduce the 40-day observation with `mvn -pl engine '-DopeningDemandAudit.days=40' '-Dtest=OpeningDemandAuditTest#contemporaryOpeningRecordsPaidDemandSupplySanitationAndCash' test`.
