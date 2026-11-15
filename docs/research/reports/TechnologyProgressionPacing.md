# Technology progression pacing

Reviewed on 30 October 2026. Scope: application-generation research costs and the propulsion progression ladders.

## Findings

The catalog contains 508 application development ladders with a combined 1,439,850 research points across their declared generations. Foundational technology research is additional. At a sustained empire-wide output of 5 research points per day, completing every listed application generation sequentially would take about 789 game years. Parallel project assignment changes how work is distributed but does not change total time when the empire-wide research output remains fixed.

The application-only workload reaches 1,000 years at an average net output of about 3.95 points per day. This is a workload estimate, not a promise that every optional application will be researched in a campaign. Population growth, education, funding, scientist availability and competing priorities change the actual output.

## Paid-workforce progression check

`ResearchEraProgressionTest` uses the normal research and payroll path for 130 days in each of the three starting eras. On the current catalog it completed 6 new discoveries and 5 improvements from the Contemporary start, 1 new discovery and 1 improvement from Advanced Rocketry and 83 new discoveries and 73 improvements from Basic Warp. The late-era start therefore catches up on immediately available application discoveries much faster in this bounded run. These results show that a static catalog point total alone does not predict the player's campaign timeline. They do not measure completion of all application grades or establish a 1,000-year campaign duration.

Summing the least expensive valid research quote for each logged completion gives a lower bound on completed research work. It is 2,800 points for Contemporary, 300 for Advanced Rocketry and 45,500 for Basic Warp over the 130-day runs. That corresponds to at least 21.5, 2.3 and 350 completed points per day respectively; points earned on unfinished projects are excluded. The roughly 150-fold difference between the Contemporary and Basic Warp samples shows that start-era throughput must be measured separately when setting the long-term schedule.

## Propulsion costs

Research points are application data captured when a generation project begins. Propulsion costs now follow comparable existing application schedules:

- Chemical engines retain the established 500 to 5,000 point ladder.
- Fission engines follow the nuclear-power application cost curve.
- Fusion engines follow the fusion-power application cost curve.
- Ion drives follow the solar-panel-manufacturing cost curve.
- Antimatter engines follow the antimatter-production cost curve.

This makes advanced families more expensive to advance without deriving a universal cost multiplier or hardcoding research behavior. Grades 1–7 can represent progress toward the practical frontier; grades 8–10 carry the future progression where the family curve supports it. These costs do not define performance changes or assign calendar years to individual grades.

## Limitations

The 1,439,850-point total is a snapshot of currently declared application generations and excludes foundational technology costs. It assumes catalog generations are researched once and does not model project selection, prerequisites, funding interruptions or unlock effects. Research now uses settled paid scientist capacity, species intelligence, local education and proportional assignment across active projects. A useful next audit should record actual research points per day alongside generation completions over longer campaigns, then compare those results with the 1,000-year target before changing costs globally. The 130-day results are not sufficient to justify a universal cost multiplier.
