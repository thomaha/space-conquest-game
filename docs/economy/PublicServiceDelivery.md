# Material-limited public service delivery

Municipal material settlement now records each sector's daily requirement and the portion purchased from paid local supply. The resulting coverage limits the material-dependent part of public service delivery. Aggregate service-sector coverage also adjusts public-sector effectiveness using the shared service-efficiency policy: unmet general and operating-support service demand reduces delivery while genuine surplus can raise it within the configured cap. Financial spending indices, budget settings, staffing targets and salaries remain separate from delivered service levels.

## Budget requirements and sliders

The public budget is calculated from explicit daily costs: full-target teacher and scientist payroll, police payroll, medical-worker payroll, full eligible welfare claims, the public share of resident general-service demand, engineer and technician payroll, soldier payroll and sector-specific service-sector support costs. Support costs cover services such as cleaning, janitorial work and security for public operations. They are calculated from the relevant public workforce and the data in `public_sector_service_policy.json`, then charged to that workforce's sector allocation. Staffing targets come from `public_sector_staffing_policy.json` and the teacher/scientist and medical staffing policies, while wages come from the profession catalog. There is no flat per-resident budget default, education surcharge or equal-share reference value. Health services, welfare transfers and general services have separate allocations.

Each sector slider is an independent funding percentage from 0 to 100. Its funded amount is that percentage of the calculated requirement for that sector. The total budget shown is the sum of those funded amounts; changing one slider does not redistribute funding from another sector. Funded staffing levels and public payroll follow their service-sector staffing targets. Household pensions and basic-needs payments scale with welfare funding, while their full eligible claims remain the basis for the next budget calculation. Medical staffing, healthcare delivery and health-sector service support scale with health funding; school support is charged to education and other public operations charge their support to the matching sector. Resident-facing public service transfers apply both the resident public-funding share and the general-services allocation; they cannot consume funds reserved for other sectors. Infrastructure upkeep scales with infrastructure funding and material replacement purchases are limited by each asset sector's own allocation. Unused appropriations return to local reserves rather than being recorded as automatic spending.

The state-aware requirement also includes the existing daily infrastructure upkeep charge for each populated body and replacement of recorded municipal assets at their material-specific service lives. Replacement is priced against local buyer quotes (or the existing base price when no local quote exists). Assets without a recorded inventory do not create an invented maintenance bill. Welfare need uses the full eligible household claim, separately retained from the slider-limited payout, and general public-service need comes from the configured share of modeled resident service demand. Healthcare staffing remains its own health requirement.

## Coverage and delivery

For each sector, the daily material requirement combines its budget-funded investment basket with replacement of recorded assets. Each asset lot contributes `mass × 0.05 / 365.25` at the configured 5% annual replacement rate. The budget basket is valued against current local market prices. Actual purchases remain bounded by available cash and local stock. The saved `MunicipalMaterials.ServiceCoverage` records the combined required credits and purchased credits.

Coverage is `purchasedCredits / requiredCredits`, bounded to 0–1. This is cost-weighted fulfillment of the selected daily basket at local procurement prices. It is not a mass-weighted average where tonnes of concrete can hide the absence of small equipment. A zero requirement has neutral coverage. Until a municipality has a recorded settlement, material coverage is unassessed and service queries retain the existing baseline.

The policy separately defines how much service depends on material fulfillment:

| Sector | Material-dependent share | Delivery factor with no material fulfillment |
| --- | ---: | ---: |
| Education | 40% | 0.60 |
| Law | 25% | 0.75 |
| Health | 50% | 0.50 |
| Infrastructure | 65% | 0.35 |
| Militia | 50% | 0.50 |

`deliveryFactor = 1 - serviceMaterialDependence × (1 - coverage)`

`deliveredLevel = spendingIndex × deliveryFactor`

These provisional dependence values reside in `municipal_material_policy.json`. They are independent of purchasing shares and retirement lifetimes. Abstract non-material service activity remains available rather than treating a missing spare as a complete shutdown. Full material fulfillment restores the original spending-derived level; it does not grant a new bonus.

`PublicServiceDelivery.forBody` returns an immutable effective economy copy for the selected body's services. It does not overwrite the original spending indices, reduce paid worker counts or compound yesterday's multiplier. `forSystem` and `systemFactor` provide population-weighted summaries across populated planets, moons, asteroid belts and orbital stations. Those summaries never permit one body's inventory to satisfy another body's requirement.

## Integrated consumers

- Local paid scientists retain their actual headcount but their training/output factor now includes their body's education-material coverage. Scientists on another body keep that body's factor.
- Crime processing applies the hub body's law-delivery factor before calculating suppression and leakage. The hub's controlling empire and system are resolved from its body, including moons, instead of selecting the first empire in the state.
- The system-economy turn result uses delivered sector levels in its happiness summary. That result is not a new household happiness mechanic.
- New militia investment is limited by the system's population-weighted militia-delivery factor. Existing investment follows its existing decay; shortage does not destroy the whole accumulated pool.
- A snapshot-aware administrative-allocation query accepts delivered local levels for education, law, health, infrastructure and militia. The context-free funding quote remains available. No new health mortality, construction-speed or other previously unimplemented effect is invented by this pass.

Consumers use the latest recorded municipal settlement at their normal tick phase. The daily system funding/militia calculation occurs before that day's procurement and therefore uses the preceding settlement. Crime runs after procurement and sees the newly recorded coverage. Research queries use the latest settlement in their supplied snapshot. A status query or render performs no procurement and mutates no state.

## Accounting and persistence

Investment and replacement purchases debit actual available funds, remove local inventory and credit market accounts. Purchased basket materials become recorded public assets; unavailable stock is not created. Missing replacement stock remains an unmet physical need. Unfunded debt does not become spendable cash, and an unpaid material requirement records no coverage. Material baskets define the recurring investment mix, while the separate 5% annual rate determines replacement quantities from installed stock.

Coverage is recorded per sector and body alongside municipal custody. Repeating the material processor for the same turn retains the existing settled record. Fresh paid supply can restore fulfillment on the next processed day. Current-format save/load retains the coverage record and effective service queries; old development-save migration is not required.

The celestial-body economy ledger displays each planet or moon's latest daily service-supply percentages, including an unassessed message before the first settlement. It reads immutable municipal snapshots. Labels wrap with available width and use the shared accessible stylesheet: foreground `#f5f7fa` on background `#101b30`, with approximately 16:1 contrast.

## Limits and focused verification

This is a daily procurement-coverage model. Existing durable assets remain physically owned and retire under the configured material service lives, but they do not yet provide a separate service buffer against today's supply failure. Installed school/hospital capacity, differentiated consumable lifetimes, repair scheduling and service-specific quality remain further work. This pass also retains the existing exclusion of Hive communal procurement. It does not certify sustained fiscal or industrial balance.

Focused verification for allocation behavior passes 24 checks across household demand, municipal materials, public-sector budget requirements and system staffing. The checks include half-funded health payouts, zero-funded sector material procurement and funded staffing changes. No full repository suite or long simulation was run.
