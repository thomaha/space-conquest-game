# Regression verification

Verification uses JDK 27 and current-format saves. Factory coefficients and weapon capabilities remain application data.

## Corrections

Factory fixtures now install their declared machinery and provide supporting research, construction inventory and actual staffing. Size expansions buy the additional equipment required by the target size. Optimization changes structural costs without reducing the physical machinery requirement.

Station modules with declared jobs now enter ordinary payroll even when they provide no ship-construction capability. A funded workshop receives paid workers and wages; an unfunded workshop loses its previous payroll headcount. The combat campaign verifies paid repair and ammunition resupply before restoring a saved guard mission.

Developed factories in the industry inspector show generation and size separately. Their displayed capacity includes the common size multiplier.

Orbital previews use a bounded per-thread cache of 32 complete immutable input combinations. Changed fuel and station phase are revalidated. The tanker audit evaluates independent quotes on at most four workers and reduces them in their original order. Its complete payload grid, actual voyages and conservation checks remain in place.

Unpowered elliptic coasts use a closed-form two-body solution only when the whole orbit stays inside the existing gravity domain and speed limit. Thrust, unbound motion and unsafe ellipses retain bounded numerical propagation. Independent circular and inclined-ellipse ephemerides check position and velocity agreement; the entire ship test package passes.

Trade fixtures fund the round trip, maintenance and capital requirements used by shipment selection. Measured consumption profit is reported separately from the planner's surplus after business reserves. The current empty-return tanker fixtures remain loss-making; larger tanks improve their measured result without establishing profitability.

## Verification status

The subsequent [factory development completion](../industry/FactoryDevelopmentCompletion.md) migrates the remaining 62 production applications. Twelve focused tests pass across four classes; no full-suite or long simulation run was added for that change.

Completed checks pass for 764 control tests, 143 frontend tests, 391 ship tests and all seven lunar round-trip tests. Focused checks also pass for factory construction, solar output, ammunition data, activity power, orbital preview invalidation, trade priority, depot replenishment and autonomous lunar backhaul. The full reactor sweep and the measured and threshold supply audits were stopped at the user's request to limit testing cost. Full-suite verification remains incomplete.

Use focused checks for the code changed. Full-suite and long simulation audits require an explicit user request.

Run `mvn test` with JDK 27. Each module writes its test receipts to `target/surefire-reports`.
