# Fertilizer mining development

The later [phosphorus chemical chain](PhosphorusIndustry.md) adds a distinct 32% P2O5-equivalent rock source, wet acid, fertilizer granulation and slag-derived fertilizer. The existing direct `phosphates_mining` nutrient proxy and farm consumption below remain in place; the new acid route does not revise their historical bills.

## Implemented scope

`nitrates_mining`, `phosphates_mining` and `potash_mining` define generation 1 machinery and shared sizes 1 to 10 in their own technological applications. Each retains its existing extraction recipe and structural bill. Research, construction and product requirements independently declare industrial production level 1. Application discovery alone does not supply physical machinery.

Each application declares these size-one requirements:

| Requirement | Quantity |
| --- | ---: |
| Metalworking equipment at level 0 or higher | 200 kg |
| Refined iron | 500 kg |
| Refined aluminum | 150 kg |
| Refined copper | 50 kg |
| Silicon | 10 kg |
| Construction work | 500 |
| Cumulative expansion work | 200 |
| Reference crew | 100 miners |
| Rated extraction | 1,000 kg/day |
| Process electricity at rated extraction | 50 kWh/day |

The shared multiplier is `1.5^(size - 1)`. It scales installed equipment, structural materials, construction work and production capacity together. Reference crew rounds upward to whole workers. A size-two mine retains its generation, requires 300 kg of installed metalworking equipment and can extract 1,500 kg/day using 150 miners and 75 kWh/day before other constraints. Expanding from size 1 to size 2 purchases another 100 kg of tools and half the base structural bill with 100 additional work. These coefficients remain provisional application data.

Player construction, public AI expansion, corporate investment, opening assets and the existing generation UI consume shared definitions. No fertilizer-specific execution branch or new sizing policy was added. Existing pooled opening equipment retains the matching machinery requirement for every unit.

## Physical limits and payment

Larger machinery does not increase underground reserves. Extraction consumes only discovered deposits of the application-declared material at the same body. Electricity limits completed work. Hidden deposits, unrelated materials and deposits at other bodies remain untouched. Exhaustion stops extraction while preserving installed machinery.

Ordinary construction purchases real machinery and structural goods. A started project can pause when its remaining materials disappear; its target equipment and partial receipts survive current-format save/load. Public AI forecasts target equipment, staffing, power and working capital and rejects missing equipment, exhausted sources and insufficient generation. Size 10 remains the shared maximum.

## Verification

`FertilizerDevelopmentLifecycleTest` covers all three applications at every size, including research and supporting-level gates, missing machinery and unsupported generations. It checks paid construction, paused size expansion, installed machinery receipts, power-limited extraction and matching deposit exhaustion after reload. Separate public AI checks apply tick-revalidated expansion requests and reject stale requests, missing machinery, unavailable power and exhausted sources.

A 140-day normal-engine campaign starts fertilizer, harvested-crop and food inventories at zero. Three finite deposits supply the mines. Funded market contracts pay for fertilizer, the soil farm's harvest and processed food. Public operating-capital decisions transfer existing treasury money; they do not replenish goods or add outside funds. A day-45 checkpoint runs independently through the remaining campaign with matching inventories, deposits, contracts, receipts, market accounts, treasury and grid state. Every stage must produce and sell actual output and cumulative mining must match finite deposit depletion. The biological growing cycle remains authoritative.

Verification on JDK 27 passes 125 tests across 28 engine, control and frontend suites with no failures, errors or skips. This includes the final 122-test regression set plus separate research-era, four-month generated economy and three-year business probes. The production coverage and physical settlement reports were refreshed; their three fertilizer rows now identify generation 1 while retaining the same process quantities. The full repository suite was not run.

This verifies physical production and settlement with finite starting accounts. It does not establish long-term profitability, balanced nutrient prices or an equilibrium campaign economy. Older development saves are not migrated.
