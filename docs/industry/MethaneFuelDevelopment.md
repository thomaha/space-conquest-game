# Methane fuel factory development

## Implemented scope

Methane-ice extraction and methane liquefaction declare generation 1 machinery and shared sizes 1 to 10 in their unlocking applications. The planetary route consumes methane ice directly. An orbital route now converts Sabatier-produced methane gas into liquid methane at the station, using a separate microgravity-capable cryogenic line.

| Application | Size-one metalworking tools | Supporting levels | Baseline process | Electricity per batch |
| --- | --- | --- | --- | --- |
| `methane_ice_extraction` | 200 kg, minimum level 0 | Industrial production 1 and electricity 1 | Extract 1,000 kg methane ice from a discovered local deposit | 12,000 kWh |
| `methane_liquefaction` | 100 kg, minimum level 0 | Industrial production 1, electricity 1 and methalox propulsion 1 | Convert 1,000 kg purchased methane ice into 1,000 kg liquid methane | 84,000 kWh |
| `orbital_methane_gas_liquefaction` | 100 kg, minimum level 0 | Industrial production 1, electricity 1, methalox propulsion 1 and orbital Sabatier water recovery 1 | Convert 1,000 kg station-local methane gas into 1,000 kg liquid methane | 1,000 kWh |

Separate research, construction and product supporting-level maps belong to each generation. Knowing the unlocking application does not supply tools or supporting knowledge. Actual construction consumes the declared machinery and structural quantities.

Each size-one structural bill is 500 kg refined iron, 150 kg refined aluminum, 50 kg refined copper and 10 kg silicon with 500 construction work and 200 cumulative expansion work. Shared `1.5^(size - 1)` scaling applies equally to machinery, structural materials, work and production capacity. Size 1 to size 2 therefore buys another 100 kg of tools for extraction or 50 kg for liquefaction plus half the structural bill and 100 expansion work. Baseline crews retain the existing application professions: 100 industrial workers for extraction and 10 industrial workers for liquefaction. Reference crews scale and round upward.

The quantities and existing energy allowances are provisional game data. They are not calibrated engineering requirements. No named methane-factory runtime branch was added; construction, execution, scenario commissioning, AI expansion and the generic UI consume the application definitions.

## Physical limits and paid delivery

Extraction consumes only discovered deposits on the facility's own body. Hidden and remote deposits remain untouched. Exhausted deposits stop output. The surface liquefaction facility buys methane ice, while orbital liquefaction consumes methane gas produced by the Sabatier route; both require paid workers and metered electricity. Neither route models cryogenic boiloff losses during long-term storage.

Orbital station tanks preserve cryogenic propellant according to the ship cargo rules: six hours of grace then 2% daily loss for liquid methane and oxygen or 3% for liquid hydrogen. Online station modules condition fuel up to their combined tank capacity while the station can meet its active electrical demand. Fuel beyond that capacity accumulates equivalent unconditioned exposure. Boiled-off mass becomes its catalog-defined gas product and stays in station fuel storage. When local cargo and commercial-hub storage capacity is available the gas moves through those inventories and becomes available to orbital factories at that station. Full or absent storage leaves the gas in the fuel tanks; no stock on another body is implied.

The ship's methane/oxygen mixture still comes from the propulsion catalog. Missing either component blocks the entire refuelling transaction without spending money or loading a partial mixture. Orbital delivery also requires a researched launch terminal with paid crew, actual service capacity and finite launch fuel. Main propellant and generator reserves remain separate inventories.

## Verification

`MethaneFuelDevelopmentTest` covers both applications at every size, including the actual tool bill, structural materials, construction work, process capacity and electricity. It rejects size 11, missing machinery and missing supporting knowledge. Corporate construction and a tool-starved size expansion retain purchased assets across current-format save/load. Half-energy and finite-source probes produce bounded batches before exhausting local methane ice or purchased feedstock. Product knowledge removed from an equipped facility prevents production and source consumption. Public AI quotes actual size-two machinery and rejects unavailable equipment, missing power and stale expansion requests. `OrbitalFuelLoopIntegrationTest` carries liquid-methane boiloff through fuel, cargo and local hub storage, saves and reloads the inventory, then verifies a station factory consumes it while a factory cannot draw gas from a remote hub.

A 30-day normal-engine campaign constructs both methane factories plus surface-water treatment, electrolysis and oxygen liquefaction at size 2. Initial market stocks of methane ice, liquid methane, purified water, hydrogen gas, oxygen gas and liquid oxygen are zero. A discovered 50,000 kg methane-ice deposit is finite. Water treatment uses the existing water-bearing-body source model. Solar capacity, construction stock, owner and household money, buyer funds and operating reserves are explicit opening assets. Treasury-funded operating-capital commands and finite buyer-funded contracts support actual input purchases, wages, electricity and sales. No external replenishment supplies the inventories during the run.

All five stages must produce and sell output. Cumulative extraction equals the reduction in the deposit. A day-10 disk checkpoint continues independently to day 30 with matching physical stock, production, money, households, deposits, grid and business settlement.

A catalog-evaluated methalox ship then buys a full main tank using the produced methane and oxygen, pays for orbital delivery and buys auxiliary generator fuel into its separate reserve. It completes a normal move to a 1,000 km parking orbit with ordinary contingency policy. A checkpoint after departure preserves the voyage and resulting consumption of propulsion and electrical fuel. Missing methane or oxygen rejects refuelling without changing state. The ship, design capacity, launch terminal and finite RP-1 auxiliary and launch fuel are explicit opening assets; this campaign does not manufacture the ship or its auxiliary fuel.

On JDK 27, the final focused regression selection passes 210 tests across 40 engine, control and frontend suites with no failures, errors or skips. It includes all six methane development checks, previous factory migrations, the other fuel campaigns, complete metallurgical conservation, physical catalog settlement, public AI, power, shipyards, trade propulsion and generic JavaFX controls. Generated production coverage and catalog audit reports now identify both methane generation-1 definitions. The full repository suite was not run.

## Limits

This verifies paid methane supply, station cryogenic storage and a bounded physical voyage on a synthetic low-gravity body. It does not establish profitable operations, balanced prices, calibrated cryogenic processing, waste handling or interstellar logistics. Higher sophistication and older-save migration remain outside this work.
