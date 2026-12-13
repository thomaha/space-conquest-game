# Station service capacity

## Purpose

Ship service at a station is a throughput process, not a fixed one-ship-per-day action. The station has a finite number of physical berths, but ships can use them sequentially during a simulation day when service demand and handling time allow.

## Service time

For each ship visit, calculate the required time from the actual service demand and the station capability:

- Add docking and undocking time. Ship size affects this time because larger ships take longer to position and secure.
- Calculate refueling time from the amount of propellant required and the hangar's fuel-transfer rate.
- Calculate restocking time from the cargo required and the berth's cargo-transfer rate. Hangar transfer capacity should improve with the hangar's researched technology level.
- Include repairs as their own work rate. Repair material and workshop capacity already limit repair progress.

The service schedule uses the available hours on each berth. Different berths can work in parallel. If fuel transfer and cargo handling share staff or equipment, their application data should express that shared capacity rather than allowing both rates to run at full strength simultaneously.

## Scheduling

- A ship must fit a hangar to receive hangar services. A docking port accepts one ship and permits charging; it does not provide refueling. Retain the starter port's explicitly limited cargo-transfer capability.
- Berth count controls concurrent docked ships. It is not a limit on the total ships that may receive service during one day.
- Schedule waiting fleet members in a deterministic, fair queue. Assign queued ships to the eligible hangar with the most available work time so separate hangars can service ships independently. Save the assigned module on the order so interrupted work resumes at its original berth. Each ship's work duration comes from its own size and requested service quantities, so small ships can complete service and release a berth sooner.
- Save each active service order and its progress in authoritative game state. Persist the target quantities, resources already transferred, elapsed docking and handling work, and the service phase so save/load cannot lose or repeat work.
- Apply partial transfer or repair when a tick ends before the requested service is complete. Keep the order active and resume automatically on a later tick without requiring per-ship player orders.
- Merge additional supply requests for the same ship and market source into its active restock order while it is still docked or transferring. Check ship supply-compartment capacity against current stock plus pending deliveries before accepting each addition. Divide limited transfer time proportionally among remaining requested materials so alphabetical resource IDs do not get priority; if one item is unavailable, reuse that share for the others.
- If service is interrupted by a ship leaving, a station becoming unavailable, or an outage, preserve the unfinished order and completed progress. Resume when the required conditions return; only an explicit cancellation may discard the remaining work.
- Deduct market stock, owner funds and station stores only for quantities actually transferred. Do not charge an orbital launch for resources already stored at the station.
- Power shortfalls reduce transfer rates in proportion to available generation and battery discharge. Paid module workers reduce service rates by the staffed share of the module's research-adjusted workforce requirement.
- Repair workshop output follows the same proportional power and staffing rules. A combat emergency that suspends station industry pauses workshop repairs until normal operation resumes.

The station power pass determines which modules remain online. Daily billing then settles the station battery against module loads, household use and actual orbital factory process energy with the installed charge and discharge limits. Production settlement does not replay the station battery cycle. During combat, minute-level combat dispatch remains authoritative and daily billing leaves its battery state untouched.

## Data requirements

Declare service rates and docking-time parameters in station-module application data. A hangar's actual technology generation should determine its transfer capability; module size determines installed capacity and physical ship fit. The runtime should use the installed module's captured generation so later research does not silently upgrade an existing hangar. Exact rate values remain a balance input and should be calibrated together against ship-size classes and typical fuel and cargo loads.

## Implementation status

The berth model captures which ships physically fit and assigns limited berths. A saved `StationServiceOrder` records target fuel and material quantities, completed transfer amounts, elapsed work, phase and interruption state in `GameState` and save format version 2. Progress is monotonic, paused orders require a reason and one ship cannot hold conflicting orders. Application data declares fuel and cargo transfer rates for the starter docking port and civilian hangars. These rates are copied onto installed station modules at construction and starting-station setup and survive module updates and serialization. Docking ports can transfer cargo but declare no refueling capability.

Refueling at a hangar and supply restocking at a service berth enqueue persistent orders. Each module has one 24-hour work budget per day. Orders consume docking time based on ship fit slots then transfer time based on the applicable module rate and use any remaining time for undocking. Queued ships are processed fairly and sequentially, so a berth can service multiple small requests during a day when time allows. A ship must physically fit the selected hangar. Docking ports can accept cargo restock but do not refuel.

Orders retain their physical service station, assigned berth module, selected market source, transferred amounts, elapsed docking, transfer and undocking time and current phase. Unfinished work resumes on later days at the same berth. Orders wait when the ship or berth is unavailable or market stock and funds are insufficient. Market purchases and station stores change only for quantities actually transferred. Fuel and cargo transfer rates are data captured on installed modules. Hangar rates use their researched generation; later research does not silently improve modules already installed. Partial grid power and partial paid staffing each scale transfer rates and proportionally increase docking and undocking time. Modules that declare no workforce requirement are treated as fully staffed for servicing.

The scheduler models servicing as a per-module work budget. Station module staffing uses the existing station payroll path: resident workers are hired for module jobs, wages are paid by the station owner and the module's captured `paidWorkers` count determines its staffed share. The requirement is adjusted by applicable workforce technology. Additional material requests from the same market can join an active restock order, allowing the ship to queue several supply types together. Limited cargo transfer time is divided proportionally among the remaining materials. Separate concurrent work crews within a hangar are not modeled.

Refueling, restocking and base repairs share one daily station power-availability calculation. It uses the grid's generation and demand plus battery discharge limited by installed output and stored energy. If no grid snapshot exists, station generation and demand provide the fallback. Combat industry suspension reduces optional service and repair work to zero; unfinished service orders resume when normal operation returns.
