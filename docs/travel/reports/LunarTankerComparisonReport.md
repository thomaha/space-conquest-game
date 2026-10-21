# Lunar tanker comparison

Bounded catalog fission comparison at fixed 5% tanker and 20% goods reserves. All designs retain 0.5 cm steel armor and the original research and prices. The payload grid uses 1,000 kg hydrolox increments, 1,000 kg return-hydrogen increments and 50 kg uranium. The selected payload minimizes projected consumed fuel value per kg of net hydrolox. Paid outward arrival, local sale, local return purchases and complete return readiness are projected on isolated snapshots. Every selected design then completes three actual goods cycles. The final tanker load and depot batches shrink to current requirements. All comparison fixtures start with 10,000,000 kg hydrogen gas and 20,000 kg uranium at the depot, enough for the inefficient compact-hold case. This shared scheduling policy also applies to the original design. No return cargo is sold.

| Design | Slots | Net hydrolox kg/trip | Return hydrogen kg/trip | Quote cost/kg | Tanker trips | All round trips | Days | Three-cycle consumption result |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| Original | 28 | 4000 | 19000 | 0.07027 | 69 | 96 | 1107 | -21003.85 |
| Larger hold only | 28 | 4000 | 19000 | 0.07027 | 69 | 96 | 1107 | -21003.85 |
| Two tanks without battery | 26 | 9000 | 17000 | 0.03028 | 29 | 55 | 576 | -8928.09 |
| Three tanks with battery | 32 | Rejected: exceeds hull slots | | | | | | |
| Three tanks and vault | 30 | 17000 | 11000 | 0.01894 | 16 | 41 | 362 | -5510.36 |
| Three tanks and large hold | 30 | 31000 | 18000 | 0.01174 | 9 | 35 | 260 | -4219.11 |
| Four tanks and compact hold | 29 | 2000 | 0 | 0.16620 | 129 | 155 | 1940 | -43850.31 |
| One tank and vault | 22 | No funded grid payload | | | | | | |

Source production, surface lift, initial nuclear stock lift to 2,000 km, capital and overhead remain excluded. The grid is bounded and does not prove global optimality. Quotes do not reserve supplies. Every committed flight survives reload; all actual ticks retain funded electricity, cargo preservation and maneuvers. Nuclear feed remains a paid requirement without a battery.

Current-model audit refreshed on 18 October 2026. See [Regression verification](../../development/RegressionVerification.md) for the fixture corrections and repository verification status.
