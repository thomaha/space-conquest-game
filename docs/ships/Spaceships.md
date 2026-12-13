#### Mission capabilities

Ship blueprints do not receive a role label. A completed ship can perform any mission supported by its installed modules, available resources and current orders. A single ship may combine cargo, sensors, weapons, troop capacity or other equipment and participate in every compatible activity. Fleet orders and mission commands select what the ship does at a given time; they do not change its design classification.

The current role vocabulary describes mission examples rather than exclusive ship classes:

- **Combat and escort:** weapons, point defense, sensors, power and propulsion determine whether a ship can engage, intercept or guard. Fighter and bomber describe short-range tactics and equipment, not a role-only bonus.
- **Survey:** installed sensors and the relevant survey application enable mapping. No explorer label is required.
- **Troop transport:** troop capacity and suitable passenger support enable troop movement and invasion actions.
- **Cargo transport:** installed cargo capacity enables freight, trade and supply work.
- **Mining:** installed extraction equipment enables asteroid mining.
- **Hangar host:** hangar capacity allows a station or larger ship to host smaller craft.
- **Colonization:** a researched and installed colonization module enables colonization on an otherwise suitable ship.
- **Construction logistics:** a ship with enough cargo capacity can deliver construction materials. A one-shot orbital construction package is consumed to establish a temporary yard for one project. With reusable construction research, a carrier must bring the complete reusable module and remain at the project site while work proceeds in orbit, at an asteroid belt or in deep space; another ship may carry it, so the material freighters can come and go independently. The reusable module stays aboard the carrier or installed at the station and is not consumed by each project. Freighters unload qualifying owner cargo into the active project itself, so a construction yard can accept materials without a commercial hub or station cargo capacity. Construction consumes staged stock as the matching bill items are needed, before purchasing any remaining inputs locally. Orbital freight manifests can contain multiple material types and share one cargo capacity and one launch settlement.
- **Passenger transport:** habitation, life support and cargo capacity support passenger movement. The passenger mission is distinct from troop deployment but does not require a role label.

The current capability inventory includes cargo, combat, troop transport, mining, survey, hangar, colonization and fuel storage. Construction logistics use cargo capacity and the actual project materials. Ship blueprints are registered with a neutral internal classification; most mission and logistics checks read installed capabilities. The saved design record still contains that internal field for now, and it should be removed after remaining serialization and fixture uses have been migrated.

Autonomous ships need a live communications path to receive new remote orders; when disconnected they continue their existing orders and behavior. A ship physically docked at an operational, staffed friendly station can receive local service and logistics orders through the docking connection without requiring a radio relay.
#### Ship modules
##### Baseline fission propulsion drive
- **Description:** Utilizes controlled nuclear fission to superheat a gas propellant, providing steady, long-range propulsion for early interstellar vessels.
- **Primary material inputs:** `steel`, `refined_iron` and `lead` (for reactor core containment shielding).
- **Fuel consumption:** Consumes `refined_uranium` or `refined_thorium` fuel allocations per transit leg.
- **Current implementation:** The propulsion tank consumes `hydrogen_gas` as heated propellant. Refined uranium or thorium is bought separately and carried as reactor fuel. Local maneuvers and sublight legs both require it; local fuel is committed at departure while interstellar propellant burns during travel. The fuel-use ratios are provisional.
- **Systemic factors:** A low-complexity (Level 4), high-mass engine variant. It is incredibly cheap to manufacture, but its heavy dry mass drastically increases the ship's planetary blast-off gravity tax.
- **Workforce requirement:** Operated and maintained by the `technician` profession.

##### Advanced fusion propulsion drive
- **Description:** Leverages high-energy magnetic fields to fuse hydrogen isotopes, unlocking exceptional thrust velocities and fuel efficiency.
- **Primary material inputs:** `inconel_alloy`, `superconducting_cuprates` and `refined_neodymium` (for magnetic plasma constriction nozzles).
- **Fuel consumption:** Uses hydrogen as reaction mass. Deuterium and dense fusion fuel pellets provide higher-performance reactor feed when available.
- **Current implementation:** The propulsion tank uses `hydrogen_gas` as reaction mass. Hydrogen alone gives the lowest exhaust speed; carried `deuterium_gas` improves it and `fusion_fuel_pellets` give the highest current performance. Local maneuvers and sublight legs consume their selected isotope feed at departure.
- **Systemic factors:** A high-complexity (Level 8) propulsion unit. It reduces overall transit travel times across solar systems and possesses a significantly lower dry mass footprint than fission drives, optimizing the ship for planetary launches.
- **Workforce requirement:** Supervised and calibrated exclusively by the `engineer` profession.

##### Spacetime deformation warp drive
- **Description:** Compresses the fabric of space in front of the vehicle and expands it behind, allowing the ship to travel between adjacent star systems inside a localized warp bubble.
- **Primary material inputs:** `graphene` (for gravitational stress dissipation), `titanium_aluminide` and hyper-advanced electronic control processors.
- **Systemic factors:** The ultimate late-game FTL mobility module (Complexity Level 9+). Activating the drive drains up to 80% of the ship's power grid capacity upon exiting warp space, leaving the vessel temporarily vulnerable to scanners and ambush unless optimized through efficiency research paths.
- **Workforce requirement:** Requires a specialized dual-allocation of the `engineer` and `scientist` professions to map subspace paths.

##### Continuous beam laser mount
- **Description:** Focuses highly concentrated light photons to melt enemy armor plating and slice through external structural components over sustained contact windows.
- **Primary material inputs:** `platinum` (for hyper-precise focusing lenses), `graphene` (for massive thermal dissipation arrays) and `silver` (for high-speed optical mirrors).
- **Systemic factors:** Fires instantly across medium ranges. It cannot be dodged or intercepted by point-defense systems. However, its effectiveness drops off dramatically inside planetary atmospheres due to photon scattering and it is easily dissipated by active energy shield grids.
- **Workforce requirement:** Controlled during tactical combat alerts by the `soldier` or `ship_crew` professions.

##### Kinetic mass driver mount
- **Description:** Employs parallel electromagnetic rail tracks to accelerate heavy, unguided solid slugs to hyper-velocities, shattering enemy shields through sheer kinetic momentum.
- **Primary material inputs:** `tungsten` (for high-density armor-piercing kinetic slugs), `superconducting_cuprates` (for electromagnetic rail charging) and heavy `steel` rail beds.
- **Systemic factors:** Operates at extreme long ranges. It deals devastating burst damage directly to energy shield grids but has a slow projectile travel time, allowing small, high-evasion tactical fighters or nimble scouts to dodge the slug at maximum distances.
- **Workforce requirement:** Calibrated by the `engineer` profession and operated by the `soldier` profession.

##### Point-defense laser grid
- **Description:** Rapid-tracking, low-yield laser arrays designed to intercept and vaporize incoming physical torpedoes, missiles and small enemy bomber wings before impact.
- **Primary material inputs:** `refined_silicon` (for target-tracking computers), `refined_copper` and `refined_aluminum` (for rapid turret rotation joints).
- **Systemic factors:** Functions as an automated tactical layer. It deals no damage to capital warships but selectively nullifies incoming projectile payloads and enemy strike crafts. It demands a constant, minor power draw from the ship's energy grid while active.
- **Workforce requirement:** Automated by local electronics, requiring overall system maintenance from the `technician` profession.

##### Ablative deflection plating
- **Description:** Layers of ultra-dense composite ceramics and structured carbon networks designed to absorb the thermal shock of lasers and deflect small mass driver fragments.
- **Primary material inputs:** `silicon_carbide` (outer protective tile array), `carbon_nanotubes` (internal tensile structure) and `lead` (for ambient cosmic radiation blocking).
- **Systemic factors:** Provides permanent passive structural protection to the ship's hull variables. It requires 0 energy from the ship's power grid to function, but its immense weight adds significantly to the ship's dry mass, heavily penalizing the vessel's sub-light acceleration curves and increasing its planetary launch cost.
- **Workforce requirement:** Patched and repaired in harbor zones by the `industrial_worker` or `engineer` professions.

##### Bulk cargo vault
- **Size profile:** 12 slots (Heavy Infrastructure)
- **Dry mass:** 25,000 kg
- **Primary material inputs:** `steel`, `refined_aluminum` and `aerogel` (for temperature-regulated storage seals).
- **Capacity:** 150,000 kg of bulk inventory capacity.
- **Systemic factors:** Sets the absolute cargo limit for carrying raw ores, refined metals, processed gasses or consumer goods. Its high mass when fully loaded directly adds to the launch gravity calculation, meaning a fully laden cargo hauler will pay an exponentially higher credit-per-kilogram tax to escape a planetary surface than an empty one.
- **Workforce requirement:** Maintained by the `technician` profession.

##### Cryogenic troop transport bay
- **Size profile:** 8 slots (Medium Utility)
- **Dry mass:** 12,000 kg
- **Primary material inputs:** `bio_polymers`, `lead` (for radiation safety during deep-space transit) and `water_ice`.
- **Capacity:** 5,000 active ground units (`soldier` or `police` professions) held in biometric stasis.
- **Systemic factors:** Allows the ship to transport planetary invasion or colony defense forces. Because troops are held in stasis chambers, their biological needs are frozen: they consume 0 food, 0 water and require 0 luxury consumer goods during transit, removing any weight-scaling life support bottlenecks.
- **Workforce requirement:** Monitored and calibrated by the `medical_worker` profession.

##### Planetary colonization module
- **Production application:** `planetary_colonization_module_production`, requiring `rocketry` and `rocket_structural_materials`.
- **Size profile:** 8 large-hull capacity units.
- **Dry mass:** 100,000 kg.
- **Production bill:** 80,000 kg `formed_ship_structure`, 6,000 kg each of `steel` and `refined_aluminum`, 2,000 kg `refined_copper` and 3,000 kg each of `electronics` and `electronic_computers`.
- **Capacity:** 1,000 colonists per installed module. Multiple modules add their capacities.
- **Manufacturing:** One batch produces one module after 100 minimum processing days at the defined reference production line; larger facilities may provide more parallel capacity.
- **Systemic factors:** Any ship can colonize if it carries this module and the production application is researched. The current colonization action consumes the host ship and deploys the capacity declared by its installed modules as a new population cohort. Surface shelter, agriculture and settlement infrastructure remain abstracted.
- **Environment limit:** Race data defines preferred gravity but not survivable gravity bounds. Atmosphere mismatch is handled by artificial-atmosphere housing rules. Colonization does not yet apply a data-defined gravity tolerance or provide initial housing; those need explicit capability data before they can become site restrictions.

##### Biometric passenger cabin array
- **Size profile:** 6 slots (Light Utility)
- **Dry mass:** 8,000 kg
- **Primary material inputs:** `bio_polymers`, `refined_aluminum` and `oxygen_gas`.
- **Capacity:** 1,200 conscious population cohorts (active workforce, migrants or specialists).
- **Systemic factors:** Used to ferry active workers between established colonies, space bases or space stations. Because passengers are fully conscious, they remain active economic consumers: they continuously deplete the ship's stored food and oxygen supplies every transit turn, requiring matching storage arrays for long trips.
- **Workforce requirement:** Managed by the `quartermaster` or `medical_worker` professions.

##### Electromagnetic RCS thruster array
- **Size profile:** 2 slots (Light Utility)
- **Dry mass:** 1,500 kg
- **Primary material inputs:** `refined_copper`, `refined_aluminum` (for rapid directional articulation joints) and basic `steel` nozzle housings.
- **Consumables:** Consumes compressed `hydrogen_gas` or compressed off-gasses harvested from `chemical and gas processing` operations.
- **Systemic factors:** Provides baseline sub-light rotational torque and lateral thrust vectors. It is highly effective in the vacuum of space for light and medium starframes. Its low thrust yield means its efficiency drops sharply inside dense planetary atmospheres, making it difficult for heavy, fully loaded ships to arrest their descent.
- **Workforce requirement:** Monitored and calibrated by the `technician` profession.

##### High-impulse magnetoplasmadynamic (MPD) thruster
- **Size profile:** 4 slots (Medium Utility)
- **Dry mass:** 4,500 kg
- **Primary material inputs:** `inconel_alloy`, `superconducting_cuprates` (for electromagnetic ionization fields) and `refined_neodymium` (for magnetic plasma acceleration tracks).
- **Consumables:** Utilizes ionized gas propellant loops derived directly from processed `ammonia_ice` or `methane_ice`.
- **Current implementation:** The MPD drive requires researched Superconductors and its tank uses `methane_ice`. The alternative ammonia propellant remains unimplemented.
- **Systemic factors:** A high-complexity (Level 7) maneuvering module. It generates extreme structural impulse vectors, allowing even heavy capital warships or dense cargo transports to execute tight tactical evasions and change headings rapidly in deep space. It produces enough raw force to actively counter heavy gravity wells during planetary landing runs.
- **Workforce requirement:** Supervised and calibrated exclusively by the `engineer` profession.

### Modular hull architecture and user-defined roles

Instead of selecting from rigid, predefined hull sizes (such as "Corvette" or "Cruiser"), empires construct spaceships by building custom configurations from scratch. The user dictates the ship's scale, classification and tactical role entirely through their choice of module combinations.

### Space station modules
Every module constructed on a space station requires a specific combination of refined materials, demands constant electrical power and relies on distinct professions to maintain peak operational efficiency.

#### Control module
- **Size profile:** 6 slots (Medium Infrastructure)
- **Dry mass:** 12,000 kg
- **Primary material inputs:** `refined_silicon`, `silver`, `gold` and `titanium_aluminide`.
- **Systemic factors:** Functions as an absolute baseline prerequisite; a space station structure cannot initialize or update its processing loops without a control module online. It determines the maximum number of individual modules the station can safely connect to its shared network before system automation degradation sets in.
- **Integrated systems:** Natively houses the space station's core **Sensor and Scanning Arrays**. The local logistics range, threat detection sweep speed and hidden celestial node mapping efficiency scale directly based on the electronic complexity tier of this module.
- **Workforce requirement:** Command, operations and sensor monitoring are managed by a combination of the `bureaucrat` and `technician` professions.

#### Multi-race habitation module
- **Size profile:** 8 slots (Medium Infrastructure)
- **Dry mass:** 15,000 kg.
- **Construction inputs:** 5,000 kg `formed_ship_structure`, 3,000 kg `steel`, 1,800 kg `refined_aluminum`, 700 kg `refined_copper`, 500 kg `electronics`, 250 kg `electronic_computers`, 500 kg `bio_polymers` and 500 kg `industrial_ceramics`.
- **Construction work:** 6 work days.
- **Systemic factors:** Provides six habitat slots for up to 600 residents. It needs online life support modules before residents can be transferred in; usable capacity is the lesser of habitat capacity and installed online life support capacity. Different races can share quarters only when their atmosphere requirements are compatible.
- **Workforce requirement:** 3 `technicians`; draws 30 kW.

#### Orbital life support module
- **Size profile:** 4 slots.
- **Dry mass:** 8,000 kg.
- **Construction inputs:** 2,500 kg `formed_ship_structure`, 1,200 kg `steel`, 800 kg `refined_aluminum`, 600 kg `refined_copper`, 1,000 kg `electronics`, 500 kg `electronic_computers`, 200 kg `bio_polymers` and 800 kg `industrial_ceramics`.
- **Construction work:** 4 work days.
- **Systemic factors:** Supports up to 600 residents while online. Additional habitat capacity requires additional life support capacity. The modeled system combines cabin air circulation, contaminant and carbon dioxide removal, oxygen generation and water recovery; consumables and detailed recycling throughput are not simulated yet.
- **Workforce requirement:** 6 `technicians`; draws 35 kW.

#### Power module
- **Size profile:** 10 slots (Heavy Infrastructure)
- **Dry mass:** 22,000 kg
- **Primary material inputs:** Early-game configurations require `refined_iron` and `industrial_ceramics`. Late-game arrays demand `inconel_alloy` and `superconducting_cuprates` to contain singularity or fusion systems.
- **Fuel consumption:** Consumes `fusion_fuel_pellets` or `refined_uranium` depending on the active technology level.
- **Workforce requirement:** Operated and maintained exclusively by the `technician` profession.

#### Storage modules (categorized by type)
- **Size profile:** 12 slots (Heavy Infrastructure)
- **Dry mass:** 25,000 kg
- **Primary material inputs:** Built primarily from heavy `steel` and insulated with `aerogel` to maintain strict temperature control for cryogenic gasses or biological foods.
- **Systemic factors:** Sets the absolute volume and weight limit (measured in kilograms) for item inventories held on the station. Sub-types include power storage (battery banks), food storage, ore storage, resource storage and industry storage.
- **Workforce requirement:** Administered and inventory-tracked by the `bureaucrat` profession.

#### Orbital commercial hub module
- **Size profile:** 8 slots.
- **Dry mass:** 14,000 kg.
- **Production inputs:** 3,000 kg `formed_ship_structure`, 1,600 kg `steel`, 900 kg `refined_aluminum`, 500 kg `refined_copper`, 300 kg `electronics` and 150 kg `electronic_computers`.
- **Construction work:** 4 work days.
- **Systemic factors:** Installs as part of an orbital station and operates that station's market and tariff service. It does not create a standalone station and has no cargo or fuel capacity. Market goods require a separate external storage module; a civilian hangar supports docked ship transfers.
- **Workforce requirement:** 3 `bureaucrats`; draws 20 kW.

#### Logistics module
- **Size profile:** 6 slots (Medium Utility)
- **Dry mass:** 10,000 kg
- **Primary material inputs:** `refined_silicon`, `refined_copper` and `graphene`.
- **Systemic factors:** Extends the station's logistics range across the galactic map, allowing private corporations to scan its inventories and identify local material shortcomings much faster.
- **Workforce requirement:** Optimized and managed by the `bureaucrat` profession.

#### Civilian hangar module
- **Size profile:** 12 slots (Heavy Infrastructure)
- **Dry mass:** 28,000 kg
- **Primary material inputs:** `steel`, `refined_aluminum` and `refined_copper`.
- **Systemic factors:** Provides docked civilian ship transfer capacity and refueling capacity. It does not provide market ware storage.
- **Workforce requirement:** Run and managed by the `technician` profession to oversee landing guidance arrays.

#### Military hangar module
- **Size profile:** 16 slots (Heavy Capital Infrastructure)
- **Dry mass:** 45,000 kg
- **Primary material inputs:** `titanium_aluminide`, `silicon_carbide` and `refined_neodymium`.
- **Systemic factors:** Provides hosted fighter and bomber capacity for launch, recovery and service, with capacity defined by its application data. It also supports military fleet basing. Warships docked at the station remain ordinary fleet vessels and are not counted against hosted craft capacity. It does not provide civilian trading infrastructure.
- **Workforce requirement:** Maintained by the `technician` profession and guarded by an active headcount of the `soldier` profession.

#### Ordnance and fuel resupply depot
- **Size profile:** 8 slots (Medium Utility)
- **Dry mass:** 18,000 kg
- **Primary material inputs:** Heavy `steel` plating, `lead` and `inconel_alloy`.
- **Consumables:** Consumes stored `fusion_fuel_pellets`, `deuterium_gas` or raw ammunition packages produced by local manufacturing lines.
- **Systemic factors:** Drastically reduces the time required to re-arm and re-fuel combat ships, mine ships or long-range explorers after an active deployment. It increases the local explosion hazard profile of the station and raises local crime metrics if left unpoliced.
- **Workforce requirement:** Managed by the `bureaucrat` and `technician` professions.

#### Tactical strike wing bay
- **Size profile:** 14 slots (Heavy Capital Infrastructure)
- **Dry mass:** 35,000 kg
- **Primary material inputs:** `titanium_aluminide`, `refined_aluminum` and `silver`.
- **Systemic factors:** Deploys autonomous screens of small, high-evasion combat crafts during an engagement. Fighters intercept incoming enemy bomber wings, while bombers launch heavy torpedo payloads to systematically dismantle enemy warship shield grids. Striking craft are rebuilt and replaced over time using the station's industrial storage assets.
- **Workforce requirement:** Maintained by the `technician` profession and piloted by an active headcount of the `soldier` or `ship_crew` professions.

#### Food production module (hydroponic / organic feed)
- **Size profile:** 12 slots.
- **Dry mass:** 24,000 kg.
- **Construction inputs:** 5,000 kg `formed_ship_structure`, 4,000 kg `steel`, 2,500 kg `refined_aluminum`, 1,200 kg `refined_copper`, 1,800 kg `bio_polymers`, 6,000 kg `industrial_glass`, 700 kg `electronics`, 350 kg `electronic_computers`, 500 kg `silicon`, 1,500 kg `stainless_steel`, 300 kg `industrial_rubber`, 1,000 kg `galvanized_steel` and 1,000 kg `industrial_ceramics`.
- **Construction work:** 30 work days for orbital integration, utility connections and commissioning of the enclosed grow systems.
- **Rated food capacity:** 90 kg of `food_matrix` per day, enough for the modeled daily demand of one 600-resident habitation module plus about 300 guest meal equivalents. This rating uses the game's current 0.1 kg per person daily food demand and is a planning target, not a guarantee of harvest.
- **Systemic factors:** Provides a dedicated enclosed grow area and 12 internal station slots for up to three hydroponic cultivation lines. Those facilities use the research-defined water, carbon dioxide, nitrate, phosphate and potash recipe, power and growing cycle; they sell harvested food automatically through the station market. The module does not create free food stock or double-charge station slots for cultivation facilities placed inside it.
- **Workforce requirement:** 4 `technicians` for station equipment; the cultivation facilities separately employ `farmers`. Draws 15 kW for the module support systems; crop lighting and cultivation energy are charged by the farm process.

#### Mineral synthesis module (lithotrophic / silicon feed)
- **Size profile:** 8 slots (Medium Production)
- **Dry mass:** 13,000 kg
- **Primary material inputs:** `silicates`, `limestone`, `refined_manganese` and `refined_iron`.
- **Consumables:** Consumes raw `potash` and `phosphates` as chemical catalysts to break down heavy minerals into a digestible form.
- **Workforce requirement:** Operated and optimized by the `industrial_worker` profession.

#### Gas condensation and enrichment module (gaseous feed)
- **Size profile:** 8 slots (Medium Production)
- **Dry mass:** 12,500 kg
- **Primary material inputs:** `refined_aluminum`, `refined_copper` and `refined_silicon`.
- **Consumables:** Consumes bulk feeds of raw `methane_ice`, `ammonia_ice`, `hydrogen_gas` and `nitrogen_gas` to blend the required atmospheric diets.
- **Workforce requirement:** Run by the `technician` profession to monitor pressure seals and blend ratios.

#### Bioreactor tissue printing module (cellular agriculture)
- **Size profile:** 12 slots (Heavy Production Matrix)
- **Dry mass:** 24,000 kg
- **Primary material inputs:** `bio_polymers`, `silver` and high-complexity electronic nanofabrication matrices.
- **Systemic factors:** A high-complexity module (Level 7+) that can be researched and re-tuned via *Xenobiologist* rules to print complex diets for *any* compatible race, maximizing nutrient spread requirements.
- **Workforce requirement:** Requires a highly trained headcount of the `medical_worker` or `scientist` professions to prevent cellular breakdown.

#### Metallurgy foundry module
- **Size profile:** 16 slots (Heavy Macro-Industrial)
- **Dry mass:** 48,000 kg
- **Primary material inputs:** `refined_iron`, `refined_nickel`, `refined_chromium` and `tungsten`.
- **Systemic factors:** Directly processes metalloid and elemental combinations into composite blocks (like `inconel_alloy` or `steel`).
- **Workforce requirement:** Operated by the `industrial_worker` profession.

#### Chemical and gas processing module
- **Size profile:** 12 slots (Heavy Production Matrix)
- **Dry mass:** 32,000 kg
- **Primary material inputs:** `refined_aluminum`, `lead` and `refined_sulfur`.
- **Consumables:** Consumes raw `water_ice`, `methane_ice`, `ammonia_ice` and `uranium_ore`.
- **Workforce requirement:** Maintained and run by the `technician` profession to monitor high-pressure chemical reactions.

#### Civilian consumer goods factory
- **Size profile:** 12 slots (Heavy Macro-Industrial)
- **Dry mass:** 38,000 kg
- **Primary material inputs:** `bio_polymers`, `refined_aluminum`, `refined_copper` and `refined_silicon`.
- **Systemic factors:** Directly fuels the *Private Economy* loops of individualist and collectivist societies. Citizens purchase these goods using their private salaries at local *Commercial Hubs*, directly multiplying local colony happiness metrics and mitigating crime growth. This module produces 0 value in a *Hive Mind* society.
- **Workforce requirement:** Run and optimized by the `industrial_worker` profession.

#### Advanced component assembly line
- **Size profile:** 14 slots (Heavy Macro-Industrial)
- **Dry mass:** 42,000 kg
- **Primary material inputs:** Heavy `steel` framing, `graphene` and `refined_neodymium`.
- **Systemic factors:** Functions as the primary assembly hub for spaceship and space station module items. Efficiency is capped by the lower of local engineering and worker training levels.
- **Workforce requirement:** Supervised and calibrated exclusively by the `engineer` profession.

#### Weapon systems foundry
- **Size profile:** 14 slots (Heavy Macro-Industrial)
- **Dry mass:** 46,000 kg
- **Primary material inputs:** `steel`, `lead`, `tungsten` and `refined_sulfur`.
- **Consumables:** Requires a continuous supply of `chemical and gas processing` byproducts to stabilize solid explosives and propellant mixtures.
- **Systemic factors:** Directly outputs tactical equipment for planetary ground defense forces, raising the operational combat strength of the `soldier` profession. This module functions as a prerequisite for assembling orbital drop pods or ground fortification nodes.
- **Workforce requirement:** Supervised and calibrated exclusively by the `engineer` profession, utilizing `industrial_workers` for general assembly line operations.

#### Advanced energy weapon lab
- **Size profile:** 12 slots (Heavy Production Matrix)
- **Dry mass:** 30,000 kg
- **Primary material inputs:** `graphene`, `titanium_aluminide`, `refined_neodymium` and `superconducting_cuprates`.
- **Systemic factors:** Functions as a highly specialized, high-complexity assembly matrix. It takes technologies discovered in the *Particle Weapons* and *Energy Weapons* branches and physically builds ship modules (like continuous beam lasers or mass driver mounts). Production output limits are directly bounded by the empire's current nanotechnology tech tier.
- **Workforce requirement:** Run by a dual-allocation of the `engineer` and `scientist` professions to calibrate electromagnetic containment fields.

#### Orbital shipyard assembly grid
- **Size profile:** 24 slots (Mega-Engineering Framework)
- **Dry mass:** 85,000 kg
- **Primary material inputs:** `refined_iron`, `titanium_aluminide` and `refined_neodymium`.
- **Systemic factors:** Restricts ship construction by scale and complexity. It can assemble eligible public blueprints and a corporation's own proprietary blueprints that do not exceed **50 total module slots** and a maximum dry mass threshold. The construction speed is modified by the active *Advanced Component Assembly Line* tech level. Private corporations use this module to construct their autonomously owned cargo transport and mine ship fleets.
- **Workforce requirement:** Calibrated and supervised by the `engineer` profession, utilizing `industrial_workers` for heavy structural welding loops.
- **Assembly cadence (Draft):** Each powered grid provides a finite number of effective work hours per game day. Its slipways advance compatible construction orders on daily turns; queued orders wait for an available slipway and stalled orders retain their completed work.

#### Capital mega-engineering slipway
- **Size profile:** 60 slots (Super-Heavy Structural Matrix)
- **Dry mass:** 280,000 kg
- **Primary material inputs:** `silicon_carbide`, `graphene` and advanced micro-thruster positioning grids.
- **Systemic factors:** Unlocks the physical capability to construct heavy class vessels (exceeding **50 to 150+ total module slots**). Because these massive hulls possess extreme dry mass profiles that carry crippling launch tax penalties on planetary surfaces, this orbital module functions as the primary, cost-effective manufacturing hub for an interstellar empire's capital fleet.
- **Workforce requirement:** Requires a high density of the `engineer` profession to manage the complex structural tolerances of heavy starframes.
- **Assembly cadence (Draft):** Capital slipways use the same daily construction-order progress model as orbital grids but support larger and more complex hulls. Capacity, assigned workforce and production technology affect the rate, while the blueprint determines total required work.

#### Theoretical physics lab
- **Size profile:** 10 slots (Heavy Research Array)
- **Dry mass:** 21,000 kg
- **Primary material inputs:** `superconducting_cuprates`, `platinum` and `gold`.
- **Systemic factors:** Generates specialized research progress points dedicated explicitly to the *Warp*, *Gravitational Engineering* and *Particle Weapons* technology branches.
- **Workforce requirement:** Requires a dedicated staff of high-intelligence individuals from the `scientist` profession.

#### Material science lab
- **Size profile:** 10 slots (Heavy Research Array)
- **Dry mass:** 19,500 kg
- **Primary material inputs:** `silicon_carbide`, `aerogel` and specialized laser optics components.
- **Systemic factors:** Accelerates breakthrough and optimization discoveries across all *Metallurgy*, *Manufacturing* and *Nanotechnology* applications.
- **Workforce requirement:** Staffed by the `scientist` profession, with minor training speed bonuses if an `engineer` is co-allocated.

#### Xenobiology lab
- **Size profile:** 12 slots (Heavy Research Array)
- **Dry mass:** 24,500 kg
- **Primary material inputs:** `bio_polymers`, `silver` and advanced environmental simulation capsules.
- **Systemic factors:** Unlocks multi-race nutrient spread formulas and alternative agricultural modules. Directs food trade translation through international trade treaties. Directly raises the overall effectiveness of the `medical_worker` profession.
- **Workforce requirement:** Requires the highest intelligence tier of the `scientist` profession to prevent dangerous biological containment failures.

#### Shield generator grid module
- **Size profile:** 14 slots (Heavy Capital Infrastructure)
- **Dry mass:** 40,000 kg
- **Primary material inputs:** `superconducting_cuprates`, `graphene` and `gold`.
- **Systemic factors:** Provides the station with an energy shield capacity layer. When hit, the module dissipates damage instantly at the cost of high electrical energy consumption, completely nullifying low-yield mass driver slugs and laser fire until depleted.
- **Workforce requirement:** Managed and calibrated by the `engineer` profession to prevent frequency modulation collapses.

#### Defensive weapon platform module
- **Size profile:** 8 slots (Medium Tactical Array)
- **Dry mass:** 22,000 kg
- **Primary material inputs:** `tungsten`, `silver` and `inconel_alloy`.
- **Systemic factors:** Operates as the station's primary point-defense layer. It actively shoots down incoming physical projectiles and deals defensive damage to hostile capital ships within its tactical tracking range.
- **Workforce requirement:** Calibrated by the `engineer` profession and operated during combat alerts by the `soldier` profession.

#### Heavy orbital battery module
- **Size profile:** 20 slots (Mega-Engineering Framework)
- **Dry mass:** 95,000 kg
- **Primary material inputs:** `tungsten`, `graphene`, `superconducting_cuprates` and `inconel_alloy`.
- **Systemic factors:** Serves as the station's heavy anti-ship combat layer. It bypasses small interceptor screens to deal massive structural and shield damage directly to hostile capital warships within the system. Its firing rate is capped by the station's available energy grid output per combat round.
- **Workforce requirement:** Calibrated by the `engineer` profession and commanded during combat alerts by the `soldier` profession.

### Draft: Station-wide armor setting
Armor is a property of the complete station hull, not a module or slot. A design selects one armor material and one plating thickness for the whole structure. The same model applies to ships.

Armor rating is plating thickness multiplied by the finished plating's effective strength relative to steel. One centimeter of steel-strength plating has a rating of 1. Grade 1 plating inherits its strength from its named base material; later grades follow that plating family's declared progression. Ship and orbital station combat use this rating for armor deflection and weapon-specific absorption or heavy-armor interactions.

Station construction scales the blueprint's finished plating quantity with total station slots and thickness. The current reference is the blueprint's listed kilograms per slot at 5 cm. The construction UI lists finished plating products, not raw base materials. The current catalog contains steel armor plate grades 1–10, titanium aluminide armor plate grade 1, nickel-chromium superalloy armor plate grade 1, aluminum-copper armor plate grade 1 and aluminum-lithium 2195 armor plate grade 1; steel grade 1 is explicitly marked as the default. Additional base materials need their own grade 1 plating products and production routes before they become selectable. Thickness is limited by the researched hull application.
