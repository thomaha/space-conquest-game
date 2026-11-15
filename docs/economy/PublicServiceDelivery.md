# Material-limited public service delivery

Municipal material settlement now records each sector's daily requirement and the portion purchased from paid local supply. The resulting coverage limits the material-dependent part of public service delivery. Financial spending indices, budget settings, staffing targets and salaries remain separate from delivered service levels.

## Coverage and delivery

For each sector, the material requirement is its share of the eligible non-payroll allocation after selected industry subsidies but before unpayable debt is removed. Actual purchases remain bounded by funded cash and local stock. The saved `MunicipalMaterials.ServiceCoverage` records required credits and purchased credits.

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

The existing conditional baskets remain in force. Specialist materials without matching researched local installations do not enter the requirement. Purchases still debit actual available funds, remove local inventory and credit market accounts. Missing goods refund unused material allowances through the existing ledger. Unfunded debt does not become spendable cash, and an unpaid material requirement records zero fulfillment rather than creating a service benefit.

Coverage is recorded per sector and body alongside municipal custody. Repeating the material processor for the same turn retains the existing settled record. Fresh paid supply can restore fulfillment on the next processed day. Current-format save/load retains the coverage record and effective service queries; old development-save migration is not required.

The celestial-body economy ledger displays each planet or moon's latest daily service-supply percentages, including an unassessed message before the first settlement. It reads immutable municipal snapshots. Labels wrap with available width and use the shared accessible stylesheet: foreground `#f5f7fa` on background `#101b30`, with approximately 16:1 contrast.

## Limits and focused verification

This is a daily procurement-coverage model. Existing durable assets remain physically owned and retire under the previous rules, but they do not yet provide a separate service buffer against today's supply failure. Installed school/hospital capacity, differentiated consumable lifetimes, repair scheduling and service-specific quality remain further work. This pass also retains the existing exclusion of Hive communal procurement and the absence of equivalent station/belt municipal maintenance. It does not certify sustained fiscal or industrial balance.

Eighteen focused checks pass across service delivery, municipal materials, system economy and crime. They cover partial sector-specific shortages, full fulfillment, debt-limited purchases, recovery from fresh supply, body locality, scientist output, actual crime leakage, new militia investment, non-compounding queries, conservation, repeated-pass protection and current-format save/load. Engine, control and frontend compilation passes. No full repository suite or long simulation was run.
