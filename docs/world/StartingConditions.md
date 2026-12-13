# Starting conditions and variation

Design direction recorded on 20 October 2026. This is a future design requirement, not a claim that the current generator implements it fully.

## Inputs to the starting setup

Starting research, infrastructure, workforce, inventories and industrial specialization should depend on a combination of:

- The chosen starting era and starting area or location.
- Seeded randomness, allowing variation within the selected start's intended development range.
- The starting planet's actual geology, including available resources, deposit grades and finite reserves.
- Race type and its defined traits, needs and operating capabilities.

These inputs should produce different viable starting economies. A single fixed contemporary planetary industrial profile must not become the universal starting template. Random choices should be reproducible from the generation seed and constrained by the selected start rather than independently granting arbitrary advanced capabilities.

## Population profile and generated-world variation

The contemporary human opening uses a present-day global population pattern as a reference for one populated world. It is not a recreation of Earth, its countries or its exact history, and it should not make every generated human civilization demographically identical.

Treat the reference single-year age distribution and broad age-band disability rates as source data for generating a population, not as fixed population counts or a universal demographic outcome. A generated start should derive its own profile by combining:

- The player's selected civilization traits, such as fertility, longevity, health access and migration preferences when those traits are modeled.
- The starting planet's habitability and physical conditions, including gravity, atmosphere, climate, usable surface area and local resources.
- The civilization's starting era and its history on that world, including time since settlement and the development of food, healthcare and housing systems.
- Bounded random variation from the galaxy generation seed, so the same seed and setup reproduce the same starting conditions.

The generated profile should preserve a plausible age distribution and total population while allowing different worlds and societies to have distinct starting points. Do not apply planet traits as arbitrary multipliers without a declared demographic effect. Keep population's internal ages detailed enough to age annually, but aggregate workforce assignments and routine UI summaries into a small set of meaningful bands. Disability prevalence remains distinct from annual disability incidence; healthcare access affects future outcomes through the health policy rather than silently rewriting the opening population.

The current generator still uses the reference population profile directly for a contemporary human homeworld. This is one populated-world starting example inspired by present-day global demographics, not an Earth simulation. `GalaxyGenerator` now accepts an explicit seed so generated star systems can be reproduced; its default constructor chooses a random seed. The seed is not yet exposed as a player setting or stored in the game state. Trait-driven demographic derivation, player-selected starting traits and variation of the opening profile remain future work.

Households should begin with an appropriate existing stock of possessions, reflecting a society already living before the campaign. Current initialization grants finite assayed ordinary goods and strata-appropriate luxuries at their normal ownership targets and sizes opening market buffers for replacement wear. The data-defined ownership fractions are currently shared defaults; variation by the inputs above remains future work. This endowment applies only at campaign creation and does not refill possessions during play.

The contemporary profile separately declares household production fractions and plans the local supply chain within its existing treasury budget. It also starts with operating machine-tool, ship-alloy, formed-structure and solar-panel factories because these are established industrial capabilities needed to expand production and build early spacecraft, orbital infrastructure and power installations. The opening electricity mix includes a working solar plant, which creates a continuing demand for replacement panels. All constructed facilities require replacement of 5% of each material in their construction bill per year. The opening industry planner totals the installed factories' application-defined machine-tool maintenance requirements and provisions enough parallel machine-tool production lines to cover that replacement flow plus one data-defined production batch for initial stock accumulation. Higher tool grades can satisfy lower-grade equipment requirements. The seeded market reserve remains available for construction, while continuing maintenance purchases are supported by automatic local production. These are finite industrial assets that consume local materials, power and labor; they are not free recurring material grants. The stockpile policy maintains starter reserves for the machine tools and structural materials so those automatic producers can respond to physical demand. This lineup is specific to the contemporary start and must not become a universal profile. Its provisional 10% ordinary-durable target, zero luxury-durable target and full finer/exclusive food targets must not become universal assumptions for other starts or reduce household requirements. The latest [household needs startup review](../economy/reports/HouseholdNeedsStartupReport.md) records its finite 120-day crop bridge, supporting research and remaining income and expansion needs.

The contemporary opening profile also has a separate, data-defined multiplier for production capacity intended to meet household replacement demand. Consumer-goods capacity currently uses a 4.5 multiplier because household consumer-goods need has increased since the original opening setup. The opening planner propagates this target through the recipe suppliers and then recalculates power capacity for the resulting industry plan. Current reference prices for graphite electrodes and tin-copper solder account for their material costs, and essential public opening suppliers use capped, application-defined working capital from the existing empire treasury. The 40-day audit produced more consumer goods than it sold and ended with a larger market stock, but this remains a provisional opening balance rather than proof of long-term equilibrium.

The contemporary orbital prototype starts with a small research station and a physical resupply shuttle. The station has a limited docking vent but no market or hangar, so it cannot refuel the shuttle on arrival. Its solar array and power storage can recharge a docked shuttle from stored grid energy or current generation surplus when its departure forecast requires it. A delivery mission must leave its planetary source with enough propellant for the loaded outbound flight and the return flight. Source-side refueling, charging and provisions are handled before freight consumes the shuttle's shared hold.

## Settlement hazards and resource opportunities

Active volcanism is both a heat resource and a settlement hazard. The current body-level active-volcanism flag and geothermal index support world generation and geothermal power, but the settlement model does not yet represent volcanic danger. The boolean flag cannot distinguish rare, localized eruptions from frequent, widespread or planet-altering volcanism. When surface settlement hazards are implemented, add a separate data-defined intensity or activity profile and include eruption frequency and severity, local variation in safe settlement areas, damage risk to population and infrastructure, and the cost or effectiveness of monitoring and mitigation. Rampant volcanism should make settlement more difficult and risky, not automatically make an entire planet unusable. Geothermal development may benefit from the same internal heat, so site planning must weigh power access against exposure. Keep this hazard assessment separate from the geothermal power index: one describes usable heat, the other describes danger to settlements.

## Research and physical capability

Native populations obtain their breathing gases free from their native planet's functioning atmosphere. Normal household demand, opening inventories, life-support infrastructure and economic balancing must not charge them for that ambient supply. A severe disaster that makes the atmosphere unable to support their respiration is the exception and can create temporary emergency gas and habitat demand. Native status alone must not grant usable air after such a disaster.

Apply this principle to each race's required breathing gases rather than assuming every species breathes oxygen. Compatible surface colonies can also use a suitable ambient atmosphere. Ships, orbital habitats and bodies without a compatible usable atmosphere need explicit life support. Industrial gas consumption remains a separate physical process requirement.

The [species respiration implementation](../economy/AtmosphericRespiration.md) now supplies compatible surface breathing gases free through shared data used by purchases, forecasts and startup planning. Generated native atmosphere labels use that same policy. Native-origin history and severe-disaster events remain future work; future disasters must invalidate the effective atmospheric supply rather than relying on origin identity.

Distinguish researched knowledge, installed facilities and available local materials. A civilization can know a process without possessing its required resources or infrastructure. A local resource can exist before the civilization knows how to use it. Missing local feed may justify specialization or an explicitly supported transport dependency rather than inventing a deposit.

Later applications must have reachable research paths without being automatically granted at startup. Whether thorium processing, thorium-compatible power or another advanced industry is initially available should ultimately follow the selected start and these generation inputs. The current Contemporary thorium restriction is a scoped starting choice rather than a rule for every future era, location or race.

Starting facilities must be consistent with their researched capabilities, environmental requirements and physical supply arrangements. Power viability must be checked using effective generation after local insolation or atmospheric factors, available fuel and funded operating capacity rather than generator nameplate ratings alone. An unavailable prerequisite should prompt a correction to the selected asset mix or an explicitly intended scenario endowment. It should not automatically cause every prerequisite to be granted to every starting civilization.

## Guidance for current adjustments

Keep immediate fixes focused on the current scenario and preserve room for this variation. Do not implement the whole starting-condition system as a side effect of repairing one industry. Prefer scenario and application data over new factory-specific or race-specific execution branches.

Starting reserves and installed assets represent finite prior investment. Randomness and race traits must not become recurring free material supply, remote inventory counted as local stock or automatic replenishment after a deposit is exhausted.

The precise generation rules, trait effects, randomness ranges and viability checks remain to be designed. Existing hardcoded starting assets and the focused contemporary homeworld opening-industry profile are implementation gaps, not the final model.
