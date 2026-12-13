# Funded basic sanitation

## Implemented service

`household_sewage_containment` is a researchable application for automatic collection and sealed storage. Its generation-one recipe consumes 1,000,000 kg of actual local household wastewater and produces 1,000,000 kg of contained domestic effluent using 500 kWh and a reference crew of ten industrial workers. The effluent keeps the water reference assay and is neither potable water nor an environmental discharge.

The size-one construction bill declares 25,000,000 kg of precast concrete, 2,000,000 kg of steel, 5,000 kg of copper and 100 kg of installed level-zero metalworking equipment. Construction work and construction equipment remain explicitly application-owned. Sizes 1 to 10 use the shared `1.9^(size - 1)` policy for output, equipment, construction and retained storage.

Each effective line has 365,000,000 kg of retained output storage. Generic processing and demand forecasting stop new intake when unsold output or pending work fills that space. Selling stock to an actual downstream customer can release capacity; unsold material is never erased. A route that treats the contained grade and permanent disposal management remain future work. Additional storage alone does not make waste disappear.

## Startup and financing

The Contemporary Terran scenario now declares a resident waste service with its own 1.6 capacity factor. The general 1.25 resident service factor continues to size household water demand and local industrial inputs. Organic household water policy sizes the required sewage flow. This start receives the basic containment application and installed public capacity through the existing prerequisite-checked endowment mechanism. It still receives neither the wastewater treatment application nor potable-water polishing.

No sewage is invented in opening stocks. Households transfer only actual wastewater, against local demand and available hub storage. Wastewater and contained effluent have zero commodity reference value in `commodity_reference_prices.json`; transfer does not invent household income. Workers, energy and maintenance still require real operating funds.

The application declares an infrastructure funding share of 0.75. When public support is enabled, that share of the existing local infrastructure appropriation is reserved before public engineer and technician payroll is allocated. It is a standing service allocation rather than a forecast that vanishes whenever the service temporarily has cash. Actual replenishment targets three days of declared operation, is capped by the application reserve limit and shares the existing available public-industry budget. Unused material funds remain public. The system's overall budget and treasury are not increased.

The contemporary industrial surface-water treatment application uses a separate 0.25 share of that same infrastructure appropriation. Water treatment is public utility operation, so its staffing, process power and working cash must be funded even when the hub has already sold its opening stock. The reserve cap is sized above one day of its wages and rated process energy; this prevents a first-day cash drain from leaving the homeworld without an operating water supplier. Shared public funding still limits the combined support available to sanitation and water treatment.

Opening operating reserves are debited from the existing treasury. This service receives three days of operating cash rather than the district's default one-day reserve. Application data also protects it from ordinary industrial brownout shedding. Adequate appropriation, cash, workers, power and storage still bound actual service.

## Water supplier sizing

The opening district previously replaced the household-sized water supplier while planning only the district's own water inputs. `residentDemandMaterials` adds selected household demand and demand from retained local facilities when sizing replacement suppliers. The configured 1.25 resident service factor scales household water demand and the full installed input demand of planned local facilities before supplier capacity is calculated. Installed facility recipes use the shared production-work quote so staffing and equipment capacity match the production model. These external consumers are not charged again to the district's input-reserve bill or given duplicate opening stocks.

Grid dispatch includes developed application recipes when it forecasts industrial loads. Loads whose application data says they are protected from ordinary brownout shedding are forecast from their installed staffing capacity even when the previous turn could not pay or power their workers. This lets generators ramp up to start essential services such as water treatment instead of remaining stuck at yesterday's low load.

This corrects the lost household demand. It does not prove that every later technology-dependent process demand or price signal has reached equilibrium. The [follow-up observations](reports/SanitationStartupReport.md) retain the remaining capacity and affordability gaps.

## Verification and boundaries

The bounded seven-day opening now asserts full sanitation coverage on each day. Actual production, bills, subsidies and retained output are recorded. Focused tests cover zero-value local transfer, partial demand with proportional assays, finite storage, startup capacity and funding, prerequisite gates, generic factory conservation, appropriation limits and unchanged treasury during municipal support settlement. All three production modules compile.

A tiny-stock assay correction retains positive untracked reference quantities instead of dropping them below `1e-9` kg. This prevents valid residual inventory from losing part of its elemental balance. No mass is normalized into existence and genuine overdrafts remain invalid.

The latest focused selection records 82 passing checks and one obsolete ship-thorium demand fixture error. That fixture requests thorium without the now-required captured ship fuel capability. It was left unchanged. The earlier rare-earth fixture failures remain a separate recorded gap. No full suite or long simulation was run.

This is a public homeworld service endowment for the configured Contemporary profile. Other eras, selected areas, race types, geology and seeded startup variation still need the policy choices described in [starting conditions](../world/StartingConditions.md). It does not silently equip every inhabited body with a sewer system.
