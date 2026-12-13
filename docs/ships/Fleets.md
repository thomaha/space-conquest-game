# Fleets

A fleet is a named collection of ships that travel and operate together. Fleets can combine combat ships with designated support such as resupply vessels. Civilian cargo ships, passenger transports, miners, explorers and construction ships normally operate independently unless an order or mission calls for them to join a fleet. A single ship must be able to travel, receive orders and fight without being represented as a fleet.

Civilian status does not make a ship immune to attack. Any ship may be attacked by a hostile combatant; a civilian ship can defend itself only with the weapons and other systems on its design. Resupply ships assigned to fleets travel and fight as fleet members.

Ship construction currently creates a one-ship fleet. A stationary ship can be detached into saved independent-ship state, assigned a subsystem targeting priority, attacked as an individual combatant, given local or cross-system travel orders, refitted or retired at a suitable paid shipyard, repaired at an accessible orbital repair workshop and rejoined to a colocated fleet. The AI lifecycle planner also considers eligible independent ships for paid refit or replacement. Independent ships contribute their own sensor coverage and appear on the system map when owned or detected. Their travel uses the same launch, fuel, power and daily movement rules as fleets. Independent ships can deploy solar arrays and buy electrical generator fuel or stored grid electricity at a local source. They can also buy and load local cargo at surface launch sites and docked orbital hubs, including ammunition for installed weapons. Independent ships can exchange cargo, electrical fuel and propellant with a co-located ship under the same ownership. Independent cargo ships can carry automated trade routes, and mining ships can receive mining orders and progress through the shared daily industry pipeline. At an asteroid belt, an independent ship can transfer assayed ore and fuel through a suitably equipped orbital station or deploy a station from an unlocked construction blueprint if it is a construction ship. Single ships in fleets also fight individually. Fleet behavior must not be treated as a requirement for ship combat.

## Travel and operation

- Movement orders apply to the whole fleet. Ships share the fleet's site, itinerary, progress and stance.
- Physical sublight departures use the lowest loaded acceleration and the lowest fuel-supported peak speed among all members. Loaded mass includes propellant, generator stores, cargo and passengers. Faster ships throttle their travel to remain with the fleet.
- Each ship supplies its own propulsion fuel, reactor feed and electricity. Adding an escort does not fill a freighter's tanks or improve its endurance. Every member must pass departure checks; a power failure stops shared thrust at the first failing ship.
- At a loading port, an automated freighter replenishes its working propulsion and electrical stores and must pass a departure readiness check before buying or loading route freight. Readiness is checked again with the loaded cargo because the added mass can make a route unsafe. A ship collecting freight from a surface hub while in orbit cannot refuel from that hub, so it must arrive with enough working stores for the loaded leg. Route cargo cannot be used to bootstrap the ship's own departure.
- A freighter may complete onboard repairs from owner cargo while its route is still loading and no freight is aboard. Once freight is aboard, onboard repairs pause so the shipment remains intact.
- General cargo remains distinct from internal ship stores. Trade freight and owner cargo occupy the same general cargo hold and both count against the ship's cargo capacity; manifest reservation does not create extra space or a second capacity allowance. A cargo manifest recorded by a trade route is committed freight: it cannot be transferred into internal stores, donated to another ship or counted as drive reactor feed until delivered or released by the route. Other cargo belongs to the ship owner and can be used for onboard needs or moved into a compatible supply compartment. A data-defined general supply hold accepts any material and shares its capacity across the stored goods; specialized tanks still accept only their declared materials. Fleet sharing and autonomous support use only owner cargo left after trade-manifest reservations.
- Warp currently uses the owner's researched four-day corridor model. Recognized local space journeys use frozen representative distance and the slowest loaded acceleration with funded acceleration, coasting and braking. Main propellant burns during powered phases; scheduled arrivals round up to daily ticks. Surface transfers and older prepaid local itineraries retain their abstract rules. See [LocalTravel.md](../travel/LocalTravel.md). Per-ship warp speeds and exact orbital motion remain future rules.
- Trade and passenger assignments refer to ship IDs and remain attached to those ships. A route carrier's escorts travel with it. A fleet can have at most one active trade route so separate automated routes cannot issue conflicting fleet orders.
- Creating or cancelling an automated trade route requires a live command link to each surviving assigned carrier. A disconnected freighter continues its saved route and can only receive a new assignment or cancellation after a link is restored. Routes whose assigned ships are lost can still be cleared.

## Organizing ships

The fleet page provides an Organize fleets panel:

1. Choose a source fleet and select one or more ships.
2. Choose a destination and move the selection into it or merge the whole source into it.
3. Detach selected ships to operate independently. Select several ships to split a fleet into two groups.
4. Rename a fleet without changing its ID or orders.

Selection shows blueprint name, ship role and ship ID when the blueprint is available. Ctrl or Shift selects several ships and Select all ships selects the entire fleet. Controls stage commands for the next tick and report completed, rejected or cancelled execution from command receipts. They do not alter the snapshot directly.

## Joining fleets

Ships can join another fleet when both fleets have the same owner and physical location:

- Idle fleets must share the same system and exact surface, orbit, dock or named space site.
- Traveling fleets must have identical itinerary, progress and physical motion. This allows split groups to rejoin while they still travel together and prevents teleporting ships between unrelated journeys.
- Disabled coasting fleets may join after their corridor, position and velocity meet the existing rescue contact tolerances.

The destination keeps its ID, name, stance and travel progress. Empty source fleets are removed. Multiple active trade-route carriers cannot be combined; cancel a conflicting route first or move only escorts. Active rescue approaches lock the membership of both rescue and target fleets until the approach finishes or is interrupted. Names may still change during a rescue.

## Splitting fleets

A split requires at least one selected ship and at least one ship left in the original fleet. The new fleet starts at the same site or flight position, velocity and progress. It inherits the original stance and current itinerary.

Splitting during local travel, warp, sublight travel, recovery or drift preserves existing motion and paid travel commitments. Main propellant budgets are partitioned by ship ID. Actual cargo, hull and shield health, passengers, generator materials, battery charge, outage history and rescue results remain unchanged. Splitting does not repeat a launch payment, propulsion commitment or fuel burn.

An inherited journey retains its existing speed and trajectory. A later departure or validated recovery computes the new fleet's capabilities from its current members. This avoids introducing free acceleration by dropping a slow ship partway through an already funded maneuver.

## Persistence and provisional limits

Save version 39 adds physical local geometry, motion and per-ship propulsion commitments to fleet location state. Organization commands partition these commitments and inherit the shared motion. Compatible joins combine their per-ship budgets. Save/load tests retain actual local drift and controlled trajectories; older prepaid local journeys continue without another departure charge.

Role combinations and all travel coefficients remain subject to tuning. Fleet organization currently requires a shared owner; allied fleets and mixed empire/corporation command arrangements need separate rules. Formation geometry, fleet officers, ship-to-ship towing and in-flight trajectory changes after a split remain future work.

## Fleet supplies

Plan the next leg through the destination port by default. Return planning is optional and ships may choose their next trade after selling cargo and checking local resupply. Compatible destination stock is advisory until a paid local purchase succeeds. Automated trade retains approach fuel and an electrical arrival reserve. See [FleetSupply.md](FleetSupply.md) for the implemented checks.

Booked passenger ships must carry their own species supplies for each issued local or crossing order. Recovery checks only the remaining itinerary against current stores; waiting passengers continue to consume. Valid stasis requires research and pod capacity and retains its electrical demand. The detailed rules are in [FleetSupply.md](FleetSupply.md).

When a member exhausts propulsion fuel, the fleet cannot continue shared acceleration or powered braking. Its actual velocity persists as ballistic drift; there is no fuel-free reduced-speed travel mode. A new feasible recovery plan or assistance is required to regain controlled motion.

## Orbital itinerary preservation

Orbital fleets share frozen launch timing, coast and maneuver events limited by every member's funded burn capability. Splits retain the same motion and partition saved per-ship budgets; merges require identical orbital itineraries and cursors. Membership changes never repeat a paid burn or rewrite the epoch. Parking altitude survives all copies and save/load. See [OrbitalTransfers.md](../travel/OrbitalTransfers.md).
