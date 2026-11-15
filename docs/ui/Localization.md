# UI localization

## Field IDs and catalogs

Visible labels and display names use stable field IDs. The frontend resolves those IDs from `frontend/src/main/resources/localization/<locale>.json`, keeping translated strings out of presentation code.

- UI text uses `ui.<view>.<field>.name` or a descriptive field such as `ui.planet.filter.accessible`.
- Planet names use `body.<body-id>.name`.
- Star system names use `system.<system-id>.name`.
- Planet type names use `planet.type.<type-id>.name`.
- Material names use `material.<material-id>.name`.
- Race and profession names use `race.<race-id>.name` and `profession.<profession-id>.name`.
- Technology and application names use `technology.<technology-id>.name` and `application.<application-id>.name`.
- Corporation market orientations use `market_orientation.<orientation-id>.name`.
- Ship roles use `ship_role.<role-id>.name`.
- Ministry portfolio names use `ministry.<portfolio-id>.name`.
- Megastructure types use `megastructure.type.<type-id>.name`.
- Parameterized text uses numbered placeholders such as `{0}` and `{1}`.

The English catalog is the fallback when the selected locale has no matching entry. When a field ID has no translation, `LocalizationCatalog.text` displays the field ID in brackets. Data names may use the source snapshot value as a fallback while a locale catalog is being completed.

## Current migration

Corporate registry labels and market orientation names use locale field IDs. Corporate headquarters identifiers are resolved to localized planetary body names or orbital station names before display. Commercial hub selectors, cargo summaries and hub headers likewise resolve location, material and hub labels before rendering. Asteroid mining diagnostics, resource preferences, inventory and discovered lot summaries display material and location names rather than internal identifiers.
System economy selectors display localized system names while keeping system IDs as internal selection values. System budget reports carry the empire display name separately from its ID. Fleet construction selectors and travel summaries likewise resolve system, body and station IDs to names. Fleet cargo, passenger and troop selectors display ship designs, materials and destinations by their localized names while retaining entity IDs as command values. Independent ship status, power, cargo and movement controls resolve ship, material, system and site identifiers before display.
Salvage order labels use localized field IDs and resolve ship designs, wrecks and delivery stations to display names instead of exposing entity IDs. Megastructure classifications use localized type names and their list resolves system IDs to localized names. Space elevator cards resolve the terminal planet name and omit the internal elevator ID.
Factory build and decommission selectors display application names and body names with a generated ordinal for duplicate facilities; site and facility IDs remain command values.
Industry overview cards also resolve facility identifiers to localized application and body names with an ordinal, without displaying the facility ID.
Industry facility lists and construction controls display body, profession, application and recipe names from the localization catalog while preserving facility, site and recipe IDs for game commands.
Research history inspection and technology exchange controls display empire, technology and application names instead of their internal identifiers.
Ship refit, retirement, rescue and fuel-sharing controls display ship design names with localized ordinals where same-owner ships share a design, while retaining ship instance IDs for selecting and executing orders.
Ship power and supply controls resolve local sources, fuel materials and transfer participants to display names; supply summaries retain raw IDs only in the underlying order data.
Commercial route selectors show ship design names, and route phase and activity states resolve through catalog fields.
Asteroid mining cargo, construction and transfer selectors display ship design names with ordinals for duplicate same-owner ships; material and location labels continue to use their display-name resolvers.
Fleet local movement, mass-driver freight and commercial hub stock controls display site, ship, facility and material names while retaining stable IDs for commands.
Fleet guard controls resolve guarded bodies, stations and fleets to display names in current-order status, repair status and queued feedback instead of showing target IDs.
Planet overview and explored system context now list orbital stations at the selected body or elsewhere in the system, including free-orbit locations, with station and location names from the snapshot.

Planet navigation labels, filters, sort options, body and system names, material names, race and profession names, society structures, biome names, atmosphere and body-type names, technology and application names, selector accessibility text, planet detail status and action text, galaxy list details, system economy selector labels, household report labels, treasury summaries, colony/corporate ledgers, public service statuses and system economy summaries resolve through field IDs. Material and technology/application labels also resolve in the migrated mining, industry, refinery, farming, ship logistics, construction and research summaries. Catalog entries for material, race, profession, technology and application names are generated from their source data JSON by stable ID. The celestial body adapter exposes its body and system name field IDs from the stable snapshot IDs.

This establishes the lookup contract. Other UI modules and display names in game data still need to migrate to the same field-ID catalog before the interface is fully localizable. Do not add new translated strings to enums or presentation code; add a field ID and catalog entry instead.
Ship designer role, structural material, armor material, return-protection material, mission-profile, sensor, control, propulsion and equipment choices display locale names while retaining their underlying values for blueprint commands. Module names use a module-specific locale field when present and otherwise use the localized name of the producing application.
