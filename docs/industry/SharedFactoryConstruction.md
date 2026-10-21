# Shared factory construction capacity

## Implemented scope

Planetary factory builds and expansions now share construction teams by owner, body and worker profession. The simulation creates crew jobs automatically; players continue choosing infrastructure projects. Public teams are paid from their owner's treasury and corporate teams from corporate funds through ordinary household payroll. Construction jobs use separate payroll IDs and cannot reuse wages or workers already assigned to factory operation.

All 111 current facility-generation definitions declare their construction capability in technology data. The capability specifies the worker profession, reference crew, rated work and reusable equipment bill. The initial baseline is ten industrial workers and 50 kg of bootstrap metalworking tools, with the application's declared work rate. The generation-0 workshop explicitly uses manual construction without a machine-tool requirement, preserving the bootstrap path. These coefficients remain provisional application data.

## Physical equipment and shared work

The team buys equipment from its own body's physical market using owner funds. Bought tools are retained in an immutable `ConstructionTeam` asset record inside `BusinessLedger`; they are not repurchased every day or credited to factory production inventory. Equipment on another planet or in orbit cannot supply the team without delivery. Partial purchases remain retained assets while missing equipment blocks affected work.

Each active team requests the maximum crew required by one of its current projects. Simultaneous projects share that crew's available work proportionally, capped by their remaining work. Two otherwise identical projects sharing ten workers receive half of the work each; queuing another project does not create another complete crew. Projects whose equipment requirements are unmet do not claim crew capacity. Material purchases and the existing incremental construction bills still limit actual progress.

The team records its latest labor, allocated capacity and blocker. A saved last-worked tick prevents using the same crew-day twice. Equipment remains owned when the team becomes idle and the payroll job disappears when no eligible project needs it. Hive construction is cash-free but uses only physical working-age population left after assigned industrial positions and shares that labor between construction teams.

## Integration and display

Household payroll prepares construction teams and their equipment before hiring. The engine preserves the resulting equipment assets and finances in its tick snapshot. `IndustryProcessor` applies only the construction work supported by this tick's construction workforce. Missing payroll does not grant free surface-factory construction. New installations and expanded equipment still become available only through ordinary project completion.

Factory specifications show the shared reference crew and reusable equipment bill. Pending facility details show the team's latest allocation or its equipment and staffing blocker. Crew equipment is separate from the installed production machinery in the factory's size-scaled bill.

## Boundaries

This is the first local factory implementation: one internal team per owner, body and profession, with proportional allocation. Multiple independent teams, contractor markets, equipment wear and rescheduling unused capacity after material shortages remain future extensions. Construction work remains abstract work units rather than person-hours. Ship orders, orbital projects and service-construction paths retain their existing execution models.

Current-format saves retain equipment, crew receipts and partial projects. Older development-save migration is outside scope. Direct processor fixtures must now supply known local sites, construction equipment and explicit paid crew results for surface-factory work.

## Focused verification

Seven focused checks pass across `FactoryConstructionTest` and the affected specification case in `IndustryViewTest`. They cover two competing projects, actual public and corporate wages, distinct operating and construction workers, expansion equipment retention, unavailable local equipment, unfunded crews, hive population limits, prevention of duplicate same-tick work, current-format disk reload, persistent assets through business settlement, all 111 application capabilities and the displayed crew and equipment requirements.

The initial four construction checks passed, then the remaining ownership and preview cases passed in targeted runs after correcting the corporate test setup. Existing technology definitions were compared with the pre-change file after removing the new construction fields; all other definitions were unchanged. No full suite, broad fixture cleanup or long simulation was run.
