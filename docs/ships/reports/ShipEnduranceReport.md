# Ship endurance balance report

## Reproduce the report

From the repository root with JDK 27 selected:

```powershell
mvn --% -q -pl control -am -Dtest=ShipEnduranceAuditTest -Dsurefire.failIfNoSpecifiedTests=false test
```

The default output is `control/target/ship-endurance-report.md`. Add `-Dendurance.report=../docs/ships/reports/ShipEnduranceReport.md` to refresh this checked-in report. Rows and arithmetic are deterministic; there is no wall-clock timestamp.

## Scope and assumptions

All blueprints pass the normal catalog builder with unoptimized steel hulls, a 500 kWh fully charged battery, a 15,000 kg full propulsion tank and the workbench cargo vault. Fueled sources use a full dedicated compartment except the explicitly under-supplied row. Food loads start at 1,000 kg except the 30,000 kg full-hold row; empty holds use standby draw. Stasis rows use one occupied 100-seat pod and a tier 3 manufacturing fixture. Solar stasis requires two panels to pass the builder's 1 AU static power check. Passenger counts are fixed electrical load probes; nutritional consumption, casualties and ticket economics are excluded. No simulation runs on the UI thread.

Local transfers use physical Earth parking orbits at 500 and 1,000 km with funded departure and capture. Atmospheric landing retains its one-day abstract phase. The recovery diagnostic separately forces a straight powered-flight plan to test electrical interruption and resupply. Stellar strength uses the existing mass-to-luminosity relation. Crossings marked synthetic span 5 billion metres, far shorter than actual star separation. All cases exceeding 180 days remain bounded analytic plan-only probes; no arrival or daily endurance is asserted for them.

Rejected short scenarios are deliberately forced through engine tick processing to diagnose depletion. Normal commands still reject them. Readiness includes a separate 48-hour essential and cargo reserve. Known local arrivals use destination sunlight with an initial eclipse; interstellar and unknown arrivals assume darkness. Forecast fuel use describes the journey alone; checking the reserve consumes no actual stock.

## Journey outcomes

| Scenario | Planned days | Sunlit solar kW | Essential / cargo / drive kW | Command ready | Actual outcome |
| --- | ---: | ---: | --- | --- | --- |
| RP-1/LOX | 1.00 | 0.00 | 2.0 / 3.9 / 20.0 | true | Arrived + reserve |
| Methane/LOX | 1.00 | 0.00 | 2.0 / 3.9 / 22.0 | true | Arrived + reserve |
| Hydrogen/LOX | 1.00 | 0.00 | 2.0 / 3.9 / 25.0 | true | Arrived + reserve |
| Chemical under-supplied | 1.00 | 0.00 | 2.0 / 3.9 / 20.0 | true | Arrived + reserve |
| Solar at 0.5 AU | 1.00 | 480.00 | 2.0 / 3.9 / 20.0 | true | Arrived + reserve |
| Solar at 1.0 AU | 1.00 | 120.00 | 2.0 / 3.9 / 20.0 | true | Arrived + reserve |
| Solar at 2.0 AU | 1.00 | 30.00 | 2.0 / 3.9 / 20.0 | true | Arrived + reserve |
| Solar at 5.0 AU | 1.00 | 4.80 | 2.0 / 3.9 / 20.0 | true | Arrived + reserve |
| Solar at 2 AU, empty hold | 1.00 | 30.00 | 2.0 / 3.0 / 20.0 | true | Arrived + reserve |
| Solar at 2 AU, full food hold | 1.00 | 30.00 | 2.0 / 30.0 / 20.0 | false | Unfinished |
| Solar around 0.5 solar masses | 1.00 | 10.61 | 2.0 / 3.9 / 20.0 | true | Arrived + reserve |
| Solar around 2 solar masses at 5 AU | 1.00 | 54.31 | 2.0 / 3.9 / 20.0 | true | Arrived + reserve |
| Solar during atmospheric landing | 1.00 | 0.00 | 2.0 / 3.9 / 20.0 | false | Power interruption |
| Solar with 100 conscious passengers | 1.00 | 120.00 | 102.0 / 3.9 / 20.0 | false | Unfinished |
| Two solar arrays with 100 stasis passengers at 0.5 AU | 1.00 | 960.00 | 82.0 / 3.9 / 20.0 | true | Arrived + reserve |
| Two solar arrays with 100 stasis passengers at 1 AU | 1.00 | 240.00 | 82.0 / 3.9 / 20.0 | true | Arrived + reserve |
| Chemical with 100 conscious passengers | 1.00 | 0.00 | 102.0 / 3.9 / 20.0 | true | Arrived + reserve |
| Chemical with 100 stasis passengers | 1.00 | 0.00 | 82.0 / 3.9 / 20.0 | true | Arrived + reserve |
| Chemical with 10 conscious passengers | 1.00 | 0.00 | 12.0 / 3.9 / 20.0 | true | Arrived + reserve |
| Chemical with 10 stasis passengers | 1.00 | 0.00 | 11.8 / 3.9 / 20.0 | true | Arrived + reserve |
| Fission synthetic crossing | 36.00 | 0.00 | 2.0 / 3.9 / 100.0 | true | Arrived + reserve |
| Chemical synthetic crossing | 133.00 | 0.00 | 2.0 / 3.9 / 20.0 | false | Power interruption |
| Fission at 1 light-year | 67557724.00 | 0.00 | 2.0 / 3.9 / 100.0 | false | Plan only |
| Chemical at 1 light-year | 251185157.00 | 0.00 | 2.0 / 3.9 / 20.0 | false | Plan only |

## Actual resource changes

Fuel columns separate main propellant from electrical generator mixtures or refined electrical reactor feed. Battery delta is final minus initial. Plan-only rows have no tick measurements.

| Scenario | Main fuel used kg | Electrical fuel used kg | Arrival/end battery kWh | Battery delta kWh | Food lost kg |
| --- | ---: | ---: | ---: | ---: | ---: |
| RP-1/LOX | 5061.250 | 140.637601 | 500.000 | +0.000 | 0.000 |
| Methane/LOX | 4681.283 | 153.435106 | 500.000 | +0.000 | 0.000 |
| Hydrogen/LOX | 3924.294 | 83.406867 | 500.000 | +0.000 | 0.000 |
| Chemical under-supplied | 3857.754 | 20.000000 | 378.436 | -121.564 | 0.000 |
| Solar at 0.5 AU | 3534.976 | 0.000000 | 488.200 | -11.800 | 0.000 |
| Solar at 1.0 AU | 3534.976 | 0.000000 | 488.200 | -11.800 | 0.000 |
| Solar at 2.0 AU | 3534.976 | 0.000000 | 488.200 | -11.800 | 0.000 |
| Solar at 5.0 AU | 3534.976 | 0.000000 | 454.286 | -45.714 | 0.000 |
| Solar at 2 AU, empty hold | 3454.635 | 0.000000 | 490.000 | -10.000 | 0.000 |
| Solar at 2 AU, full food hold | 0.000 | 0.000000 | 332.000 | -168.000 | 0.000 |
| Solar around 0.5 solar masses | 3534.976 | 0.000000 | 488.200 | -11.800 | 0.000 |
| Solar around 2 solar masses at 5 AU | 3534.976 | 0.000000 | 488.200 | -11.800 | 0.000 |
| Solar during atmospheric landing | 0.000 | 0.000000 | 0.000 | -500.000 | 0.000 |
| Solar with 100 conscious passengers | 0.000 | 0.000000 | 203.300 | -296.700 | 0.000 |
| Two solar arrays with 100 stasis passengers at 0.5 AU | 4474.958 | 0.000000 | 328.200 | -171.800 | 0.000 |
| Two solar arrays with 100 stasis passengers at 1 AU | 4474.958 | 0.000000 | 328.200 | -171.800 | 0.000 |
| Chemical with 100 conscious passengers | 5700.881 | 2521.610479 | 500.000 | +0.000 | 0.000 |
| Chemical with 100 stasis passengers | 5797.908 | 2045.423077 | 500.000 | +0.000 | 0.000 |
| Chemical with 10 conscious passengers | 5125.213 | 378.734889 | 500.000 | +0.000 | 0.000 |
| Chemical with 10 stasis passengers | 5221.628 | 373.976059 | 500.000 | +0.000 | 0.000 |
| Fission synthetic crossing | 14250.000 | 0.000850 | 500.000 | +0.000 | 0.000 |
| Chemical synthetic crossing | 7125.000 | 15000.000000 | 0.000 | -500.000 | 671.299 |
| Fission at 1 light-year | — | — | — | — | — |
| Chemical at 1 light-year | — | — | — | — | — |

## Preview agreement

Only completed, uninterrupted journeys compare final battery and journey fuel use. A negative preview is allowed to finish the journey if its arrival reserve is insufficient. Missing values mean that comparison does not apply. Each simulated row asserts readiness matches the actual journey and reserve outcome.

| Scenario | Forecast journey kWh | Forecast reserve kWh | Battery error kWh | Electrical fuel error kg |
| --- | ---: | ---: | ---: | ---: |
| RP-1/LOX | 141.76 | 283.20 | 0.000000 | 0.000000 |
| Methane/LOX | 141.77 | 283.20 | 0.000000 | 0.000000 |
| Hydrogen/LOX | 141.79 | 283.20 | 0.000000 | 0.000000 |
| Chemical under-supplied | 141.72 | 283.20 | 0.000000 | 0.000000 |
| Solar at 0.5 AU | 141.71 | 283.20 | 0.000000 | 0.000000 |
| Solar at 1.0 AU | 141.71 | 283.20 | 0.000000 | 0.000000 |
| Solar at 2.0 AU | 141.71 | 283.20 | 0.000000 | 0.000000 |
| Solar at 5.0 AU | 141.71 | 283.20 | 0.000000 | 0.000000 |
| Solar at 2 AU, empty hold | 120.11 | 240.00 | 0.000000 | 0.000000 |
| Solar at 2 AU, full food hold | 768.19 | 1536.00 | — | — |
| Solar around 0.5 solar masses | 141.71 | 283.20 | 0.000000 | 0.000000 |
| Solar around 2 solar masses at 5 AU | 141.71 | 283.20 | 0.000000 | 0.000000 |
| Solar during atmospheric landing | 621.60 | 283.20 | — | — |
| Solar with 100 conscious passengers | 2541.73 | 5083.20 | — | — |
| Two solar arrays with 100 stasis passengers at 0.5 AU | 2061.74 | 4123.20 | 0.000000 | 0.000000 |
| Two solar arrays with 100 stasis passengers at 1 AU | 2061.74 | 4123.20 | 0.000000 | 0.000000 |
| Chemical with 100 conscious passengers | 2541.78 | 5083.20 | 0.000000 | 0.000000 |
| Chemical with 100 stasis passengers | 2061.79 | 4123.20 | 0.000000 | 0.000000 |
| Chemical with 10 conscious passengers | 381.76 | 763.20 | 0.000000 | 0.000000 |
| Chemical with 10 stasis passengers | 376.97 | 753.60 | 0.000000 | 0.000000 |
| Fission synthetic crossing | 5102.59 | 283.20 | 0.000000 | 0.000000 |
| Chemical synthetic crossing | 18797.86 | 283.20 | — | — |
| Fission at 1 light-year | 9566173720.41 | 283.20 | — | — |
| Chemical at 1 light-year | 35567818151.75 | 283.20 | — | — |

## Emergency resupply and recovery

Three unpowered days spoil 97.5 kg from 1,000 kg of food. A stationary donor transfers 4,000 kg of RP-1/LOX from cargo, then a new physical local recovery completes in 1 scheduled days. Arrival retains 902.5 kg of food, 3861.09 kg of generator supplies and 750.00 kg of main propellant. Main propellant is consumed during the actual recovery burns.

## Tuning candidates

- Local arrival reserves now use eclipse-first destination illumination and include cargo preservation. Interstellar arrivals retain darkness. Continue testing weak stars and long nights when tuning storage.
- Cargo demand now uses 10% standby plus 90% times vulnerable-mass utilization. Food weight is 1, biomass 0.5 and cryogenic liquids 2; stable freight stays at standby. Keep the full rated load as the ceiling.
- Stasis now uses 2 kW per occupied pod plus 0.78 kW per passenger: 9.8 kW for 10 seats and 80 kW for a full 100-seat pod. Empty pods remain off. Sparse one-seat pods still have overhead.
- Chemical sources should remain useful locally. Their electrical stores and modest exhaust velocities do not establish viable 1-light-year endurance. Fission electricity does not improve the thermal drive's exhaust velocity.
- Revisit food grace and loss rates alongside recovery delays. This example loses 9.75% over three fully unpowered days; restoring power prevents additional loss.

These are provisional gameplay coefficients. The audit reports the implemented reserve and occupancy adjustments; executing it changes no game state outside its fixtures.
