#### Planetary power generation (facility infrastructure)

On planetary surfaces, power generation scales dynamically with the planet's unique physical attributes (atmosphere, climate and liquid water status) as mapped in the celestial entity databases. To construct and operate a power facility, the colony must possess the correct type of production facility capable of matching the design's underlying **complexity rating**:

- **Solar power facilities:** Use photovoltaic panels to harvest starlight without fuel. Installed panel grades determine the plant's rated output: higher-grade panels can satisfy lower-grade construction requirements and improve output in proportion to their share of installed panel mass. Stellar distance and atmospheric transmission then scale that output for the local site.
- **Hydropower facilities:** Harnesses liquid water currents to spin massive kinetic turbines.
- **Wind power facilities:** Converts atmospheric currents into electrical energy.
- **Fossil fuel power facilities:** Utilizes fossil fuel reserves to generate electricity from burning fossil fuels.
- **Thermoelectric power facilities:** Extracts geothermal energy directly from tectonic friction inside a planet's crust. They provide steady, baseline grid power regardless of atmospheric or orbital conditions, matching well with tectonic variables on active rocky or molten worlds.
- **Nuclear fission power facilities:** Utilizes centralized ground reactors to split heavy radioactive atoms, outputting heavy baseline electrical energy independent of planetary climate or atmosphere variables.
- **Nuclear fusion power facilities:** Represents a monumental energy leap, running ground-based magnetic confinement fields to fuse light hydrogen and helium isotopes.

#### Deep-space station and starship power alternatives

Unlike planetary surface nodes, space stations and spaceships cannot exploit wind or water currents. They must balance mobile logistics between high-yield fuel consumption and passive renewable collection:

- **Solar power arrays (the fuel alternative):** Spaceships and space stations can deploy external photovoltaic wings to capture ambient starlight without consuming fuel cells. While solar power provides an exceptional baseline survival net for scouts, stations and cargo transports, it cannot generate the massive energy spikes required to fire anti-ship weaponry or recharge heavy combat shield grids. Its yield drops to zero in the interstellar void between star systems.

Solar array modules use the same panel-grade output data as surface plants. Construction records the grades actually purchased at the build site, so imported or locally stocked high-grade panels improve the completed plant or module. Plants without a recorded panel source use their application's reference-grade output.
- **Nuclear fission power (early interstellar tier):** Utilizes controlled nuclear fission to output heavy baseline electrical energy.
- **Fusion power (advanced mid-game tier):** Houses controlled magnetic confinement fields to fuse heavy hydrogen isotopes.
- **Antimatter power (end-game hyper-tech tier):** Harnesses total mass-energy conversion by colliding matter and antimatter streams inside magnetic vacuum rings.

#### The turn-based energy balancing pass

During every game turn-update loop, the engine runs an automated energy balancing pass across the space entity or starship frame. This ledger calculates the net energy balance ($E_{\text{net}}$):

$$E_{\text{net}} = \sum \text{Facility / Module Electrical Outputs} - \sum \text{Attached Module Energy Demands}$$

- **The connected grid:** Every active installation assigned to a planet or module slotted into a hull frame possesses a static, turn-by-turn energy demand rating. Intellectual arrays like *Science Laboratories* or digital systems like *Commerce Modules* run a continuous, passive energy draw. Heavy industrial modules—such as *Metallurgy Foundries* or *Electronics Matrices*—spike their energy draw exponentially when actively processing materials or fabricating high-complexity items.
- **Batteries (energy storage linkage):** If a spaceship, base or space station is equipped with a *Batteries Module/Facility*, any positive surplus ($E_{\text{net}} > 0$) is converted into stored electricity. These battery banks act as localized buffer pools, allowing a ship to sustain operations if its primary fuel reserves run out or if an active system temporarily spikes past its base generator outputs.
- **Component disablement matrix:** When a grid deficit triggers, the engine automatically disables non-essential attached structures to protect core functionality. Industrial processing foundries go cold, freezing manufacturing and refining progress loops. Digital commerce exchanges shut down completely, pausing private corporate B2B trading and stopping all public tax harvesting.
- **The habitation emergency:** If the energy deficit is severe enough to starve local *Atmospheric Recycling Arrays*, life support metrics drop instantly. The enclosed living environment loses temperature control and gas scrubbing capability, triggering rapid population decay and severe happiness penalties across all biological worker cohorts.
- **The technician safeguard:** The rate of power module decay and the speed at which a grid deficit can be manually rerouted or repaired scales directly based on the allocation and training efficiency of the local `technician` profession. A high headcount of master technicians can prevent total system brownouts by dynamically overclocking reactors or shedding localized grid loads safely.
## Current implementation

On each daily turn, staffed and researched power plants generate electricity on their own planetary body's grid. Solar, wind, hydro and thermoelectric plants need no purchased fuel. Combustion plants buy `hydrocarbons`, coke-oven gas plants buy `coke_oven_gas`, uranium fission plants buy `refined_uranium`, thorium fission plants buy `refined_thorium`, fusion plants buy `fusion_fuel_pellets` and antimatter plants buy `antimatter_containment_cell` from the local hub using their owner's credits. Coke-oven gas generation requires research into coke production and its own generator application. Without enough fuel, cash or eligible workers, generation falls or stops. Solar output responds to orbital distance and atmosphere, wind needs an atmosphere and hydro needs liquid water. The grid measures generation and actual consumption over a 24-hour day, charges or discharges batteries and reduces powered industrial shifts during a brownout, protecting households and food production first. The planet industry list shows each plant's daily generated kWh, electricity sales and operating costs.

Electricity is a metered local service at an initial fixed price of 0.02 credits per kWh, not a kilogram-based hub commodity. Populations whose empire has both `electricity` and `industrial_production` research need it as a tier 1 good. After buying food, households reserve enough credits for electricity before optional goods. Their accounts record electricity spending and unmet basic kWh separately from unmet food kilograms. Industrial facilities pay for powered shifts before material production; unaffordable shifts cannot produce. Payments go to generating plants on the same body in proportion to their daily output and enter each plant's realized profit. Stored battery electricity has no attributable current-day generator and is supplied without a charge for now. Dynamic tariffs, grid ownership, detailed connections, environmental variability, fuel refining chains and the more elaborate behavior below remain design work.

### Orbital station batteries

Orbital station generation uses the output available from online modules after solar distance, staffing and available reactor fuel are applied. Installed battery capacity comes from the station's physical battery modules. Stored charge is capped to that capacity; an offline battery retains its charge but cannot charge or discharge. During a normal daily update, batteries charge only from generation surplus and discharge only to cover a load deficit. Both flows are limited by their installed transfer rates and charging applies the shared 90% efficiency. A day with generation covering active loads causes no battery discharge.

During combat, the daily station pass leaves battery charge unchanged. The combat simulation accounts for actual minute-scale upkeep and paid weapon or defense energy. Combat startup sheds industry when weapon and defense loads exceed generation; batteries support the station's essential combat load, including life support. Combat recovery clamps saved charge to installed capacity and recalculates brownout from current loads, generation and available battery discharge. The power grid is derived from installed modules so removing or replacing a battery cannot leave usable cached capacity behind.

If the control module is offline, daily dispatch can restart it from available generation or stored battery power when the available power covers its load. An underpowered reactor startup does not consume fuel. The station becomes operational again after control returns; combat suspension still keeps industry offline until the battle ends.

When combat demand shuts down industry, a saved suspension keeps it offline until the last battle ends, even if generation recovers. Daily updates and save/load preserve the suspension. Once combat ends, available generation determines which modules can resume.
