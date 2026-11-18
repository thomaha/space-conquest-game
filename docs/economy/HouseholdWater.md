# Drinking water and sanitation

[Funded basic sanitation](BasicSanitation.md) now provides a separate Contemporary collection-and-containment endowment. Advanced treatment and polishing remain research-gated. The [follow-up check](reports/SanitationStartupReport.md) maintains full sanitation over seven days while retaining the unresolved affordability findings below.

## Implemented scope

Organic households now purchase a distinct potable-water grade from their own body's hubs. The same species policy drives household shopping, market forecasts and opening reserves. Starting water staffing includes household demand alongside farm and industrial inputs. Households never draw stock from another body or substitute untreated or reclaimed water.

`household_water_policy.json` defines an initial planetary organic requirement of 0.2 kg per person per day. This is an abstract game coefficient, not a physiological estimate. Orbital stations and ships use a separate 2.6 kg per person per day water allowance for consumption and hygiene, based on NASA's 2.6 L per crewmember per mission day minimum. Water is approximately 1 kg/L. Rock, metal, gas and electricity nutrient types default to zero; explicit race overrides are supported. Carbon-based biology follows the existing organic-first classification. Unknown races retain the existing food-only fallback. Hive communal allocation remains separate.

Orbital wastewater capture applies to the complete consumed water stream. A 98% life-support recovery rate means that 98% of captured wastewater becomes potable water again and 2% remains lost or as process residue. It does not mean only the 2% loss enters treatment. The planetary 0.2 kg coefficient remains separate from the orbital allowance.

On planets and moons with natural liquid water, purified water is treated as a daily throughput good. The market requests and accepts the current daily shortfall instead of accumulating a multi-day warehouse reserve; the opening market carries a one-day buffer. Water fetched from ice, orbital or other off-world sources remains subject to the site's physical storage.

Water now belongs to the separate [subsistence group](HouseholdNeeds.md). Available purchases use income and savings before means-tested support. Missing water remains unmet physical demand rather than a cash entitlement. Overall material coverage cannot exceed potable-water fulfillment, so plentiful food cannot hide complete water deprivation. Severe sustained deprivation now uses saved daily mortality exposure instead of duplicating that effect in annual shortage stress.

## Finite custody and collection

On planets, actual purchased assayed lots become the configured 80% household wastewater and 20% recorded released elements. Unmet demand creates neither wastewater nor recoverable material. Released elements remain a cumulative loss ledger rather than a free environmental resource deposit. Wastewater is an abstract water-only stream; food-derived organics, pathogens and nutrient recovery are not modeled. Orbital households use a separate configured capture fraction of 100% because their water remains in the closed station life-support system; the installed module's recovery fraction determines how much returns as potable water and how much remains as residue.

Collection is automatic but requires an existing local demand order, available hub cash and storage. It purchases no more than unmet demand and transfers actual lots and credits. Receipts return to household savings. Unsold wastewater remains in saved private custody. A market purchase represents safe collection into hub storage; further treatment still requires physical inputs and energy. Collected hub stock does not count as exposed household backlog.

Wastewater stays on its original body when professions change or people leave. Zero-person estate accounts preserve unpaid stock and released-element records and can sell remaining wastewater. Account copies for troop boarding, invasion, electricity settlement and annual stress reset retain this custody. No interbody sewage transport is inferred from passenger movement.

## Researchable reuse

Both applications define generation-one equipment, construction materials, machine tools, work and energy. They use shared sizes 1 to 10 and the common `1.9^(size - 1)` policy. There are no named runtime factory branches or manual batch orders.

| Application | Inputs per batch | Outputs per batch | Electricity |
| --- | --- | --- | ---: |
| Domestic wastewater treatment | 1,000 kg household wastewater, 2 kg activated carbon and 1 kg hydrated lime | 950 kg reclaimed household water and 53 kg retained residue | 200 kWh |
| Reclaimed domestic water polishing | 1,000 kg reclaimed household water and 1 kg activated carbon | 990 kg purified water and 11 kg retained residue | 400 kWh |

Treatment requires industrial production and electricity. Polishing additionally requires the treatment application. Contemporary starting knowledge grants neither application nor a reuse plant. Existing water suppliers can meet drinking demand; sanitation capacity must be researched and built through the automatic local industrial system. Era, selected area, seeded variation, geology and race should inform future starting choices as recorded in [starting conditions](../world/StartingConditions.md).

Residue compositions balance input elements against recovered water. Fixed-reference processes reject incompatible assays instead of manufacturing missing elements. The maximum potable return is 75.24% of original household water after consumption losses and both treatment stages. Reagents, power and paid processing are still required on every pass.

## Sanitation and wellbeing

Exposure aggregates unsold household wastewater across the same body, including estates. The first two days of expected wastewater fit the configured buffer. Coverage then falls linearly to zero at four days of backlog. Planetary buffers use the planetary capture fraction; orbital station buffers use the full closed-loop capture fraction. Different bodies have independent exposure. Populations with no drinking-water requirement receive no sanitation penalty from this policy.

At zero sanitation coverage the daily wellbeing target loses 0.1 and accumulated annual shortage stress gains 0.25 days. Water shortages also add stress through basic coverage. Existing electricity settlement and annual demographic processing consume these values; this adds no separate disease or medical treatment model.

The People panel shows drinking-water fulfillment, sanitation coverage, uncollected wastewater and daily collection receipts from immutable snapshots. Shared accessible label colors are `#f5f7fa` on `#101b30`, approximately 16.02:1 contrast.

## Focused verification and limits

Focused checks cover species defaults and overrides, local paid purchases, rejection of remote and reclaimed water, actual-assay conservation, finite collection, backlog exposure, estate custody, current-format save/load, both application bills and paid sequential reuse. Existing household, opening-industry, research-path, passenger and invasion checks cover adjacent behavior. All three production modules compile. No full suite or long simulation is part of this change.

These coefficients and treatment costs remain provisional. The [baseline opening review](reports/OpeningDemandReport.md) recorded absent collection and declining sanitation. [Basic containment and financing](BasicSanitation.md) now address that startup gap. Permanent disposal, treatment of the contained grade, contaminant chemistry and broader scenario endowments remain future work. Household affordability still fails in the follow-up; startup funding alone does not establish a healthy operating economy.
