# Starting conditions and variation

Design direction recorded on 20 October 2026. This is a future design requirement, not a claim that the current generator implements it fully.

## Inputs to the starting setup

Starting research, infrastructure, workforce, inventories and industrial specialization should depend on a combination of:

- The chosen starting era and starting area or location.
- Seeded randomness, allowing variation within the selected start's intended development range.
- The starting planet's actual geology, including available resources, deposit grades and finite reserves.
- Race type and its defined traits, needs and operating capabilities.

These inputs should produce different viable starting economies. A single fixed Terran industrial profile must not become the universal starting template. Random choices should be reproducible from the generation seed and constrained by the selected start rather than independently granting arbitrary advanced capabilities.

Households should begin with an appropriate existing stock of possessions, reflecting a society already living before the campaign. Current initialization grants finite assayed ordinary goods and strata-appropriate luxuries at their normal ownership targets and sizes opening market buffers for replacement wear. The data-defined ownership fractions are currently shared defaults; variation by the inputs above remains future work. This endowment applies only at campaign creation and does not refill possessions during play.

The Contemporary Terran profile separately declares household production fractions and plans the local supply chain within its existing treasury budget. Its provisional 10% ordinary-durable target, zero luxury-durable target and full finer/exclusive food targets must not become universal assumptions for other starts or reduce household requirements. The latest [household needs startup review](../economy/reports/HouseholdNeedsStartupReport.md) records its finite 120-day crop bridge, supporting research and remaining income and expansion needs.

## Research and physical capability

Native populations obtain their breathing gases free from their native planet's functioning atmosphere. Normal household demand, opening inventories, life-support infrastructure and economic balancing must not charge them for that ambient supply. A severe disaster that makes the atmosphere unable to support their respiration is the exception and can create temporary emergency gas and habitat demand. Native status alone must not grant usable air after such a disaster.

Apply this principle to each race's required breathing gases rather than assuming every species breathes oxygen. Compatible surface colonies can also use a suitable ambient atmosphere. Ships, orbital habitats and bodies without a compatible usable atmosphere need explicit life support. Industrial gas consumption remains a separate physical process requirement.

The [species respiration implementation](../economy/AtmosphericRespiration.md) now supplies compatible surface breathing gases free through shared data used by purchases, forecasts and startup planning. Generated native atmosphere labels use that same policy. Native-origin history and severe-disaster events remain future work; future disasters must invalidate the effective atmospheric supply rather than relying on origin identity.

Distinguish researched knowledge, installed facilities and available local materials. A civilization can know a process without possessing its required resources or infrastructure. A local resource can exist before the civilization knows how to use it. Missing local feed may justify specialization or an explicitly supported transport dependency rather than inventing a deposit.

Later applications must have reachable research paths without being automatically granted at startup. Whether thorium processing, thorium-compatible power or another advanced industry is initially available should ultimately follow the selected start and these generation inputs. The current Contemporary thorium restriction is a scoped starting choice rather than a rule for every future era, location or race.

Starting facilities must be consistent with their researched capabilities, environmental requirements and physical supply arrangements. An unavailable prerequisite should prompt a correction to the selected asset mix or an explicitly intended scenario endowment. It should not automatically cause every prerequisite to be granted to every starting civilization.

## Guidance for current adjustments

Keep immediate fixes focused on the current scenario and preserve room for this variation. Do not implement the whole starting-condition system as a side effect of repairing one industry. Prefer scenario and application data over new factory-specific or race-specific execution branches.

Starting reserves and installed assets represent finite prior investment. Randomness and race traits must not become recurring free material supply, remote inventory counted as local stock or automatic replenishment after a deposit is exhausted.

The precise generation rules, trait effects, randomness ranges and viability checks remain to be designed. Existing hardcoded starting assets and the focused Terran opening-industry profile are implementation gaps, not the final model.
