# Autonomous backhaul audit

Selected depot-market; 2500 kg; quote profit 755.20047; actual voyage profit 2572.56351; consumed supplies 427.43649; days 7.

## Repeated autonomous return-cargo chain

Moon aluminum costs 0.8 credits/kg, the Earth depot posts 2.5 and Earth 500 km posts 5. Every autonomous decision uses current stock and paid next-leg or staging previews. Outbound goods and lunar fuel supply remain explicitly dispatched. Only the lunar return and Earth handling service are autonomous.

| Cycle | Day | Lunar return quote profit | Earth handling quote profit | Cumulative low-Earth aluminum kg | Chain consumption result |
|---|---:|---:|---:|---:|---:|
| 1 | 108 | 755.20047 | 2176.75938 | 2500 | 4154.96 |
| 2 | 196 | 755.95086 | 2177.32866 | 5000 | 10534.13 |
| 3 | 284 | 752.68663 | 2173.15343 | 7500 | 16860.25 |

Autonomous choices at the first lunar arrival (isolated price probes):

| Shipment cap kg | Depot posted price | Selected port | Quote profit |
|---|---:|---|---:|
| 500 | 1.00 | Waiting | 0.00000 |
| 500 | 1.25 | Waiting | 0.00000 |
| 500 | 1.50 | Waiting | 0.00000 |
| 500 | 2.00 | Waiting | 0.00000 |
| 500 | 2.50 | Waiting | 0.00000 |
| 500 | 3.00 | Waiting | 0.00000 |
| 1250 | 1.00 | Waiting | 0.00000 |
| 1250 | 1.25 | Waiting | 0.00000 |
| 1250 | 1.50 | Waiting | 0.00000 |
| 1250 | 2.00 | Waiting | 0.00000 |
| 1250 | 2.50 | Waiting | 0.00000 |
| 1250 | 3.00 | Waiting | 0.00000 |
| 2500 | 1.00 | Waiting | 0.00000 |
| 2500 | 1.25 | Waiting | 0.00000 |
| 2500 | 1.50 | Waiting | 0.00000 |
| 2500 | 2.00 | Waiting | 0.00000 |
| 2500 | 2.50 | depot-market | 755.20047 |
| 2500 | 3.00 | depot-market | 1755.20047 |

Direct loaded Moon-to-Earth-500 km readiness: Waiting: Main propellant cannot fund departure and capture with protected reserve; Burn exceeds the provisional 10% parking-period impulse limit


All actual ticks preserve fuel, money, cargo and electricity. Every selected return, empty handling climb and loaded handling leg survives reload. A selected route is deactivated after loaded departure to bound the experiment; its committed shipment still completes. No downstream purchase or sale is reserved by a lunar quote. Each handler rechecks live depot markets on actual staging arrival. Source production, surface lift, capital, overhead and autonomous upstream supply remain excluded.

Current-model audit refreshed on 18 October 2026. Selection surplus includes business reserves; the consumption ledger counts actual materials spent. See [Active backhaul recovery](ActiveBackhaulRecoveryReport.md) and [Regression verification](../../development/RegressionVerification.md).
