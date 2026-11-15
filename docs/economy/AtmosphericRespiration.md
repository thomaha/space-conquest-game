# Species respiration and ambient supply

## Shared data and demand

Implemented on 21 October 2026. `respiration_policy.json` defines breathing-gas quantities, compatible surface atmosphere labels and the native atmosphere selected for each respiration profile. Each race selects a profile through its existing data-defined `breathingAtmosphere` field. Recognized aliases are also data; unsupported profile names fail explicitly rather than silently granting free respiration.

| Profile | Current species | Gas per 1,000 residents/day | Compatible ambient labels | Generated native atmosphere |
| --- | --- | ---: | --- | --- |
| Oxygen | Human and Vulkan | 840 kg oxygen | `nitrogen_oxygen`, `breathable` | `nitrogen_oxygen` |
| Nitrogen | Ammonia entity | 50 kg nitrogen | `nitrogen`, `nitrogen_rich`, `nitrogen_methane` | `nitrogen_methane` |
| None | Silicon core, synthetic machine and plasma anomaly | No respiration gas | No gas supply required | `none` |

The oxygen and carbon-dioxide exchange rates use NASA's reference human life-support mass balance: 0.84 kg oxygen consumed and 1 kg carbon dioxide produced per person-day. The nitrogen-breather rate remains a provisional game value. Compatibility categories are not a full atmospheric chemistry model. A vacuum-compatible species can still need pressure, temperature control, radiation protection or other habitat services; absence of breathing demand does not prove a site habitable.

`PopulationProcessor.calculateDailyNutrientRequirements` combines existing food and structural nutrients with the selected respiration profile. Its surface market query subtracts only the respiration amount when the local atmosphere is compatible. Food, potable water and industrial materials are separate needs. A gas used as food is not automatically free merely because a species does not breathe: the plasma anomaly's existing hydrogen and helium inputs remain nutrients, for example. Nitrogen breathers still purchase their methane food.

Household purchases, market forecasts, opening market stocks, starting workforce planning and the replacement-industry planner already use this shared surface query. They therefore agree about free ambient respiration. Generic market stockpiles and industrial recipes remain separate sources of demand; an oxygen order at a hub is not by itself evidence that residents are buying breathing gas.

Generated homeworld selection and fallback homeworld creation now use the selected species' native atmosphere from the same profile. The old oxygen-only homeworld override is removed. Other generation properties such as temperature, liquid chemistry, gravity and geology remain separate work under [starting conditions](../world/StartingConditions.md).

## Native planets, compatible colonies and sealed habitats

Native populations receive their breathing gases free from a functioning native atmosphere. Compatible surface colonies receive the same ambient supply. There is no origin-based exemption that grants usable gas after the local atmosphere becomes unsuitable.

Orbital stations and inhabited belts continue to use an airless context for their household demand. A compatible planet below an orbital station does not supply that station's atmosphere. The orbital life-support module captures CO₂ from respiration in proportion to oxygen supplied and its data-defined capacity; captured gas uses the station's cargo buffer and can be transferred to external storage. Conscious ship passengers use the full nutrient and respiration query and must carry actual supplies. Existing stasis behavior is unchanged. No remote planetary inventory counts as onboard or orbital supply without transportation.

The existing oxygen-only helper remains for classifying terrestrial atmospheric composition and biomes. Household respiration now uses the species-aware policy instead; the biome helper is not a general alien life-support decision.

## Severe disasters and recovery

The severe-disaster system is not implemented in this pass. Its required integration path is:

1. A severe event makes the affected body's effective atmosphere unavailable or incompatible with the affected species through a tick-coordinated state change.
2. Household shopping, forecasts and emergency planning use that changed effective atmosphere and restore the species' breathing-gas requirement.
3. Emergency gases and habitat services require actual local supply, transport, funding and capacity. Native status does not create free bottled gas or emergency inventory.
4. Once recovery restores a compatible usable atmosphere, the same shared query removes the purchased respiration requirement again. Existing industrial gas requirements remain.

Current consumers read the body's atmosphere label. A future disaster that changes only a separate detailed composition, pressure or contamination record must explicitly feed the resulting usability into this shared decision; modifying an unrelated record alone will not switch household billing. Toxic and trace labels already fail the compatibility check, but that does not constitute a disaster simulation.

## Verification and limits

Thirty-three focused checks pass across `RespirationPolicyTest`, `HouseholdEconomyProcessorTest`, `PopulationProcessorTest`, `OpeningSteelIndustryTest` and three affected methods in `MarketDemandProcessorTest`. They cover every catalog species, free native gas, incompatible and trace atmospheres, nitrogen purchases and forecasts, finite starting stock, retained methane-food demand, orbital isolation, paid conscious passenger supplies and existing human household behavior. Engine, control and frontend compile.

An additional run of the complete market-demand test class still encounters its existing unresearched thorium-fuel fixture: `shipsAtAHubCreatePropellantAndReactorReplenishmentDemand` expects a thorium order without the required compatibility research. Ship fuel selection is unchanged and that unrelated fixture remains outside this scope. No full repository suite or campaign simulation was run.

No saved fields or development-save migration are added. Species and policy remain catalog data while body atmosphere, household custody and ship stores keep their existing current-format state representation. Detailed partial pressures, atmospheric depletion, native-origin history and disaster event generation remain future work.

With JDK 27, focused verification uses `mvn -pl frontend -am -Dtest=RespirationPolicyTest,HouseholdEconomyProcessorTest,PopulationProcessorTest,OpeningSteelIndustryTest,MarketDemandProcessorTest#producingGoodsCreatesInputDemandWithoutInventingBuyersForItsOutputs+populationGrowthChangesFoodAndConsumerDemandAndMarketShortage+stationResidentsCreateOrbitalConsumerDemand -Dsurefire.failIfNoSpecifiedTests=false test`.
