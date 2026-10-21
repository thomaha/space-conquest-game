# Lunar round-trip audit

Three cycles use the same hydrolox freighter, RP-1 depot supplier and fission lunar tanker. All ships return physically. The Moon starts with no fuel. Each tanker delivery carries 3,000 kg hydrolox, 17,000 kg hydrogen for its own return and 50 kg uranium. Thirty tanker round trips precede each freight cycle. Finite hydrogen and uranium stocks start at Earth 2,000 km; hydrolox and goods start at Earth 500 km. Source production, surface lift, nuclear-supply lift to 2,000 km, capital and overhead are excluded. Contracts are explicitly dispatched through paid shipment previews; returns and refueling use route processing.

Source propellant costs 0.005 credits/kg, uranium costs 1 and goods cost 0.8. Moon goods pay 2.4 credits/kg after the existing wholesale share. Fuel resales are internal transfers. Retained inventory is valued at source cost.

| Cycle | Day | Completed round trips | Consumed fuel cost | Acquired inputs | Retained fuel value | Consumption result |
|---|---:|---:|---:|---:|---:|---:|
| 1 | 466 | 39 | 16861.01 | 20479.97 | 1618.96 | -12894.34 |
| 2 | 932 | 78 | 33814.33 | 40517.30 | 2702.97 | -25847.66 |
| 3 | 1398 | 117 | 50753.10 | 60647.86 | 3894.77 | -38786.43 |

Every flight survives save/load. Total money and per-material fuel conservation are checked. Electricity and cargo preservation remain funded throughout. No return cargo revenue is assumed.

| Material | Physically consumed kg | Source value |
|---|---:|---:|
| liquid_hydrogen | 91911.73 | 459.56 |
| liquid_oxygen | 1991422.74 | 9957.11 |
| hydrogen_gas | 6222788.71 | 31113.94 |
| rp1_kerosene | 599930.04 | 2999.65 |
| refined_uranium | 6222.83 | 6222.83 |

The separate depleted-port test retains the freighter at the Moon in RETURNING, survives reload and rejects unfunded local or inaccessible remote refills without changing market stock or cash. This fixture measures a feasible supply design rather than the optimal fleet. Return cargo, improved tanker designs or local fuel production require separate audits.

Current-model audit refreshed on 18 October 2026. See [Regression verification](../../development/RegressionVerification.md) for the fixture corrections and repository verification status.
