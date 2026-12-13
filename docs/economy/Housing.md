# Planetary housing

**Draft.** This document describes the first planetary housing model. The per-body storage record retains capacity by building application alongside occupancy, projects and installed material stock. Data-defined ambient and enclosed housing applications declare capacity, material bills, work rates, gravity limits and atmospheric profiles. A build command buys available materials at the selected body's market and the daily processor advances work only to the extent the project's local inputs and funding support. Opening inhabited bodies receive declared historical housing assets from the starting-housing policy; household need coverage is assessed once a body has declared housing capacity.

## Purpose and scope

Planetary residents need durable places to live. Housing should consume local construction materials when built and require replacement materials as it wears. Sawn timber can be one structural input alongside concrete, steel, glass and other materials declared for a building application. Housing capacity must come from recorded buildings rather than being inferred from population size or municipal material purchases.

This model covers surface housing on planets and moons and defines the shared compatibility rules for atmospheric housing. Habitation modules on orbital stations and ships are also intended to provide resident capacity for a declared atmospheric profile. Their capacity should feed the same profile-aware housing coverage rules rather than create a separate kind of housing need. Orbital construction costs and operating systems remain distinct from surface buildings.

## Housing stock

Track housing stock per celestial body with at least:

- Built and occupied capacity measured in residents supported.
- Construction projects in progress and their reserved local materials.
- Installed construction materials and their retirement or replacement state.
- Unhoused residents or housing-service coverage for the body.

The population model groups residents by race, age and profession rather than by family. The first pass should therefore use resident capacity, not invent household counts or family sizes. Housing shortage can affect a housing-service or wellbeing measure; it should not cause immediate deaths.

The starting-housing policy declares existing housing coverage for inhabited bodies in each start scenario and selects the appropriate housing application from the residents' atmosphere profiles. These are historical opening assets with their embodied materials recorded for upkeep. A new colony with no declared capacity must build it before the housing system counts residents as housed.

## Construction

Residential building applications must own their capacity, work-hour requirements, site restrictions and material bill options in data. The initial conventional housing application declares capacity for 100 residents and 250,000 worker-hours. It offers a timber-frame bill using 250 tonnes of sawn timber, 1,000 tonnes of precast concrete, 100 tonnes of steel and 30 tonnes of industrial glass, or a reinforced-concrete bill using 1,250 tonnes of precast concrete, 100 tonnes of steel and 30 tonnes of industrial glass. These are draft game values for broad construction routes, not a claim about a specific real building. The player selects one option when starting a project and it remains fixed for that project.

Material options are complete alternatives. A material listed in one option is required for that option but does not become mandatory across the application. This lets timber be a useful construction input without requiring it for every building. Use the same data-driven pattern for consumer goods and other products that can be made from different combinations of materials. Only include ingredients in a route when they are required by that route; do not make wood a universal input to consumer goods.

Construction consumes the selected option's listed quantities from the selected body's inventory and spends funded local credits. Inventory at another body or at an orbital market is not available without transport. The project records the selected option so its bill cannot change midway through construction. The builder records installed materials and capacity only after the project completes. Automatic population growth must not create a building or bypass the material and funding checks.

The first surface-building application should represent conventional inhabited-world construction. Host gravity and atmosphere constraints belong in its application data. Airless or extreme environments can later use distinct researchable applications with their own construction methods and material bills.

## Environmental housing need

Housing need is evaluated for each resident species against the body's atmosphere compatibility. Where the atmosphere matches the species' compatible environment, ordinary completed housing counts as a basic good. Where it does not match, only completed housing whose application provides an artificial atmosphere counts; that coverage is a required good. Do not count conventional open-environment buildings toward this requirement merely because they provide physical floor area.

Keep atmosphere compatibility and artificial-atmosphere capability in data. The species compatibility reuses its respiration/environment profile rather than hardcoding race IDs or inferring habitability from a planet type label. Every enclosed-housing application names the respiration profile it provides. The current race profiles have oxygen, nitrogen and vacuum variants and each has a distinct researchable housing application. Housing capacity retains the application that supplied it, so the system distinguishes regular housing from each artificial-atmosphere profile when it calculates need coverage. A shortage of required housing is represented as unmet housing need and constrains construction of additional qualifying capacity. It does not remove already completed capacity or make existing occupied housing unavailable. Empty housing ledgers remain unassessed until starting scenario housing assets are declared.

NASA habitat references treat the pressure shell and environmental-control/life-support systems as distinct components. A housing provider declares its resident capacity and interior atmosphere profile; the life-support system and household gas economy determine whether that profile can be sustained. Orbital station habitation and life-support modules retain profile IDs and expose capacity by profile; orbital population capacity and station household essential-need coverage use those limits. The crewed command capsule now declares a two-person oxygen-profile habitat and ship designs report their installed profile capacities. Passenger boarding does not yet enforce this housing capacity; passenger accommodation needs its own capacity-bearing module before that check can be enabled. The surface profile variants temporarily reuse the conventional structural material bills; exact pressure-shell, environmental-control equipment, power and construction-cost differences remain uncalibrated. See NASA's [Orion environmental control and life-support overview](https://www.nasa.gov/reference/crew-systems/) and [habitation systems development overview](https://ntrs.nasa.gov/api/citations/20230010776/downloads/habitationoverviewforNASEMv3.pdf?attachment=true).

## Upkeep and material recovery

Housing upkeep follows designed housing stock and its data-defined material service life. Each simulation day, a bounded share of installed materials wears out. The system buys replacement stock from the same body's market using the existing local funding rules. If stock or funds are unavailable, the physical deficit remains and later upkeep passes try to replace it. Retired timber enters the existing wood-chip recovery route while retaining its assay; recovered material is sold only against local storage and buyer funds. Unrecovered elemental mass is recorded as maintenance waste. A maintenance shortfall does not remove existing resident capacity or make occupied housing unavailable. Material and funding constraints instead limit how much additional housing construction can complete.

Residential housing uses a separate annual material replacement fraction of 1/60 (about 1.67%), representing a roughly 60-year replacement cycle. The shared 5% rule remains for machinery and other constructed goods. The default housing bill contains 100 tonnes of steel per 100 residents, so a fully housed population implies 1,000 kg of installed steel per resident. At the current 85% steel recovery fraction, housing yields about 14.17 kg of steel scrap per resident each year, or about 110.5 Mt/year at the Contemporary opening population of 7.8 billion (117.6 Mt/year at the 8.3 billion reference population), before adding other obsolete-scrap sources. This is a provisional scenario assumption, not an independent global target.

The municipal infrastructure basket already buys sawn timber as pooled public construction and replacement stock. That basket does not itself create housing capacity. Residential construction must record completed capacity separately, whether the eventual builder is public or private. The initial implementation should reuse the existing local market, finance and material-custody rules rather than make housing materials free.

## Implementation order

1. **Implemented:** add an immutable per-body housing stock record for capacity, occupancy, projects and installed material assets.
2. **Implemented:** add a data-defined conventional surface housing capability with resident capacity, timber and non-timber construction options, work and gravity limits. Its quantities and gravity envelope are initial draft values.
3. **Implemented:** add a construction command and daily progression through the existing local-market construction purchase path. The project reserves acquired material lots and adds resident capacity only after its full material bill and work hours are complete.
4. **Implemented:** wear completed housing stock, buy replacements locally, retain unpaid replacement deficits and recover retired material through local markets.
5. **Implemented:** connect declared housing capacity to household wellbeing using matching-environment basic coverage and profile-specific required coverage.
6. **Implemented:** seed historical opening housing stock from a scenario-declared capacity ratio, selecting ambient or profile-specific enclosed applications and retaining their embodied material stocks.
7. **Implemented:** station profiles govern orbital population limits and household essential-need coverage. The standard station blueprint is an ISS-class six-resident habitable base; larger orbital blocks provide capacity for 600 residents. Ships have separate four-resident small-craft and 250-resident large-ship accommodation and life-support sections for oxygen, nitrogen and vacuum-compatible profiles. Conscious passenger and troop boarding is limited by the lower installed capacity for the passenger's profile. Cryogenic passengers use stasis capacity instead. Module bills are mass-balanced game abstractions, not claimed spacecraft bills of materials. The two-person command capsule remains a distinct integrated crew and control module.
8. Define and calibrate the separate environmental-control equipment, power requirements and operating routes that sustain enclosed profiles.

Keep municipal housing versus private ownership, household-level unit quality and detailed dwelling types as later decisions. They are not required to establish a conserved, locally supplied housing capacity loop.

## Related systems

- [Public material spending and recovery](PublicMaterialUse.md) tracks publicly funded material assets and their retirement, but does not represent building counts or housing capacity.
- [Household durables](HouseholdDurables.md) tracks private consumer goods and their replacement; ordinary goods can include furnishings but are not residential structures.
- [Plant materials and forestry](../industry/PlantMaterials.md) defines roundwood, sawn timber, wood chips and current material uses.
- [Orbital habitation](../world/Habitation.md) covers life support and habitation modules in space.
