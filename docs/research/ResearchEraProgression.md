# Research era progression

Reviewed on 30 October 2026. Bounded 130-day runs use generated one-system campaigns, normal daily payroll and research commands. A version 1 disk checkpoint is reloaded on day 60. Research does not build facilities or retrofit existing ships.

| Starting era | Unknown usable applications | Immediately researchable | New discoveries | Resolved improvements |
| --- | --- | --- | --- | --- |
| Contemporary industry | 410 | 125 | 6 | 5 |
| Advanced rocketry | 492 | 188 | 1 | 1 |
| Basic warp technology | 489 | 203 | 83 | 73 |

## Findings and implemented changes

Every starting era retains useful research. Advanced starts open more immediate choices. The refreshed catalog has substantially more unknown operational applications than the earlier review. In the Basic Warp start, 83 new discoveries and 73 resolved improvements completed within 130 days, while the Contemporary and Advanced Rocketry starts completed fewer than 10 new discoveries. This is clear evidence that late-era backfill progresses much faster in the tested setup; it is not evidence that a full campaign's ten-grade ladders finish within a particular number of years. Resolved improvement counts include accepted outcomes from discoveries and refinements and vary with ordinary research outcomes.

AI selection now considers missing application discovery on existing public or corporate industry, controlled-body power deficits, empty inputs at paid factories, power-plant fuel shortages and application-defined ammunition shortages on living fleet ships. Installed generation can receive urgent paid refinement. New power choices use the authoritative generation environment query. Factory and fleet requirements resolve through their actual owners and captured hardware; descriptive affected factors are not treated as implemented bonuses.

Foundation candidates lead to usable applications through prerequisite paths. Unrelated cheap fields with no useful descendant are skipped. Urgent refinements can outrank general discoveries, while other refinements follow useful discovery opportunities. Outcome decisions retain current factory capacity: urgent performance paths must fit and ordinary improvements that would pause existing factories are discarded. War still raises combat applications. Research does not create missing funds, workers, materials or ships and existing hardware remains frozen.

The refreshed `ResearchEraProgressionTest` passed across all three 130-day campaign runs and disk reloads. It verifies funded progression in these starting conditions. It does not establish long-term economic sustainability, strategic optimality, a 1,000-year campaign duration or full research and weapon balance. Research staffing and available opportunities differ sharply by start era; campaign-scale pacing still needs a longer, measurable throughput audit.
