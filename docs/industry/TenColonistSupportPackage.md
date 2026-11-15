# Ten-colonist support package

## Draft scope

This is a provisional game design bill for ten human residents using imported automated support equipment. It makes the [micro-industry proposal](ColonyMicroIndustry.md) concrete without granting a colony an industrial district. It is not implemented deployment behavior or a validated real-world mission design. Equipment masses, utility allowances and service hours below are new game assumptions awaiting application definitions.

Plan deliveries every 90 days with another 90 days of consumable margin. The baseline assumes an enclosed habitat on an airless site, eight available adults and no credited local water, food or manufacturing. Local resources can replace particular imports only after a surveyed source and its processing equipment exist. See [Homeworld industrial depth](../world/HomeworldIndustrialDepth.md).

The solar version requires five usable peak-sun hours per day, a maximum uninterrupted dark interval of 18 hours and a thermal environment compatible with the stated habitat load. Those are site requirements rather than universal planetary averages. An ordinary long lunar night requires a different power package. Transport vehicles, propellant, people, site works and local radiation shielding are outside this cargo bill.

## Current needs and draft utilities

The current [population processor](../../engine/src/main/java/com/spaceconquest/engine/PopulationProcessor.java) requires 100 kg of food and 50 kg of oxygen per 1,000 humans per day. Ten humans therefore require **1 kg of food and 0.5 kg of oxygen per day** without breathable ambient oxygen. These are existing game values rather than realistic human diet measurements; this package does not silently recalibrate them.

Current [household electricity](../../engine/src/main/java/com/spaceconquest/engine/industry/PowerBillingProcessor.java) is only 0.00012 kWh/day for ten residents when the owner has electricity and industrial production. It does not cover an enclosed habitat. Drinking water, wastewater, exhaled carbon dioxide and habitat environmental control are not currently complete population utility streams.

| Draft capability | Operating allowance | Rated capacity or boundary |
| --- | --- | --- |
| Water recovery | 200 kg/day gross circulation at 95% recovery | 250 kg/day treatment capacity; 190 kg returned and 10 kg/day net loss at the operating allowance |
| Oxygen production | 0.5 kg/day matching current population needs | 0.75 kg/day to allow replenishment and operating margin |
| Atmosphere control | Capture exhaled gases and maintain enclosure conditions | Cartridge chemistry, carbon dioxide load, pressure and leakage require explicit definitions before implementation |
| Repair workshop | Four powered machine-hours/day when work is needed | Only declared machining and repair processes using compatible stock; no ore-to-arbitrary-component conversion |

Water circulation is a new provisional allowance of 20 kg/person/day. The 10 kg/day loss must be retained in identified waste or other output streams; it is not a license to delete material. Recovery requires captured wastewater, not an unlimited environmental input.

The existing `water_electrolysis` application in [technology data](../../engine/src/main/resources/technologies.json) consumes 1,000 kg water and 6,100 kWh to produce 890 kg oxygen and 110 kg hydrogen. Reusing that reference chemistry at normal demand requires 0.561798 kg water/day, produces 0.061798 kg hydrogen/day and uses 3.426966 kWh/day. At the proposed oxygen rating those values are 0.842697 kg water, 0.092697 kg hydrogen and 5.140449 kWh/day. The hydrogen remains a handled stock; no unimplemented gas-to-water recovery is credited.

## Imported equipment

All masses are packed dry equipment. Initial water and gases appear separately in the stores table. These are proposed manufactured assemblies rather than existing commodity IDs or completed manufacturing recipes.

| Assembly | Quantity or rating | Dry mass, kg |
| --- | --- | ---: |
| Habitat, thermal equipment and airlocks | One ten-resident set | 18,000 |
| Solar array and conversion equipment | 100 kWp | 6,000 |
| Battery and power conditioning | 500 kWh nominal | 4,000 |
| Water recovery and treatment | 250 kg/day | 1,500 |
| Atmosphere management and electrolysis | 0.75 kg oxygen/day plus enclosure controls | 1,500 |
| Automated repair workshop | One process-limited set | 4,000 |
| Storage and waste containers | One segregated set | 2,000 |
| Control and communications | One set | 500 |
| Handling and commissioning tools | One retained set | 1,500 |
| Total hardware | | **39,000** |

Deployment volume, tank geometry, radiation protection and full thermal performance remain unresolved. Mass alone cannot approve a transport manifest or establish a habitable site. Replacement parts are imported until researched local processes can actually manufacture them.

## Initial stores and recurring supplies

| Store | Landed mass, kg | Accounting and coverage |
| --- | ---: | --- |
| Food | 210 | 210 days at current game consumption |
| Purified water | 2,500 | 500 kg working charge plus 2,000 kg makeup reserve |
| Oxygen | 45 | 30 kg working atmosphere allowance plus 15 kg backup; backup alone covers 30 days without production at current demand |
| Nitrogen | 110 | 100 kg working atmosphere allowance plus 10 kg makeup; leakage is not yet calibrated |
| Filter and sorbent cartridges | 200 | Draft 1 kg/day replacement allowance, giving 200 days; chemical capacity still needs definition |
| Replacement component packs | 100 | Draft 0.5 kg/day allowance, giving 200 days; physical component contents still need definition |
| Repair stock and cutting tools | 1,460 | Inventory below; finite stock rather than an automatic daily input |
| Medical supplies | 50 | Provisional initial pack; no certified treatment coverage |
| Total stores | **4,675** | |
| Transport packaging | **1,000** | Separate landed allowance |
| Total landed cargo | **44,675** | **44.675 tonnes**, including hardware |

The initial atmosphere masses are allowances rather than proof of a safe pressure or mixture for an unspecified enclosure volume. Working charges are unavailable as routine makeup without reducing operating capability. Cartridge and replacement packs need application-defined production bills and retained spent outputs; they are not existing generic market materials.

At rated oxygen output the water makeup demand is 10 + 0.842697 = **10.842697 kg/day**. A 180-day interval requires **1,951.685393 kg**. The 2,000 kg reserve covers approximately **184.46 days** while the working charge remains intact. This assumes the recovery system works; failure of recovery sharply reduces endurance. Food, filters and routine component allowances exceed the 180-day target. Oxygen backup covers a shorter production outage and is not a six-month independent air supply.

The repair inventory is 500 kg `metalworking_tools_l1`, 300 kg `refined_iron`, 200 kg `steel`, 200 kg `refined_aluminum`, 50 kg each of `refined_copper`, `polyethylene`, `polypropylene`, `industrial_rubber` and `industrial_glass` plus 10 kg `radiation_hardened_semiconductors`. Tools are retained assets with wear rather than entirely consumed on every job. Machining must retain chips and reject incompatible feedstock. Bearings, motors and precision assemblies remain imported unless separately supported.

## Power and operating priority

| Load | Draft duty | Electricity, kWh/day |
| --- | --- | ---: |
| Habitat and thermal control | 8 kW continuous | 192 |
| Water processing | 0.1 kW standby plus 0.05 kWh/kg over 200 kg | 12.4 |
| Atmosphere and electrolysis | 0.1 kW standby plus electrolysis at rated oxygen output | 7.540449 |
| Control and communications | 1 kW continuous | 24 |
| Cold storage and medical equipment | 1 kW continuous | 24 |
| Workshop | 0.2 kW standby plus 2 kW for four hours | 12.8 |
| Package total | Excludes the existing 0.00012 kWh/day household term | **272.740449** |

At normal oxygen demand the package total is 271.026966 kWh/day. The 100 kWp solar array yields 500 usable kWh/day under the stated five-hour site assumption, measured after site and conversion losses but before battery losses. This is an energy budget, not a dispatch simulation. Charging limits, instantaneous loads, weather and degradation still require application data and generic power/storage accounting.

At 80% permitted discharge and 90% delivery efficiency, the battery supplies **360 kWh**. Critical habitat, controls and cold/medical loads total **10 kW**, giving **36 hours** of critical-only endurance. Suspend the workshop and water/oxygen production during that interval and draw down stored water and oxygen. The 18-hour site darkness limit leaves a provisional reserve; it does not establish arbitrary weather endurance. Consumable endurance and electrical endurance are separate constraints.

## Shared service work and commissioning

Eight available adults with six scheduled hours each provide a provisional shared budget of 48 person-hours/day. Two residents must be cross-trained for technical cover. No colonist may supply full-time labor independently to every support unit.

| Work | Draft person-hours/day |
| --- | ---: |
| Routine technical checks | 2 |
| Preventive maintenance allowance | 2 |
| Habitat care and waste handling | 2 |
| Medical, administration and communications | 1 |
| Baseline total | **7** |
| Optional workshop supervision | Up to 2 additional hours |
| Optional site construction | Up to 12 additional hours when staffing permits |

Machine operating hours and person-hours differ. Maintenance needs task intervals, skill requirements, actual consumed spares and service deadlines in each application; the averaged allowance does not define those tasks. Missing staff, overdue service or faults must reduce capability. A high `autonomousFraction` alone cannot provide this behavior.

Use 24 person-hours as an initial commissioning allowance: two trained residents working six hours/day for two days. Independent lander life support and power must cover those first 48 hours. The lander is outside this bill and that independence must be checked separately before deployment. This allowance is a draft setup target, not an existing construction capability.

## Implementation boundary and next work

Before this package can become a deployable option:

1. Define researched support assemblies and their manufacturing inputs, packed properties, site limits, capabilities, working charges and maintenance. Keep every named capability in application data rather than adding factory-ID branches in Java. Micro applications need their own small construction crew and size-one baseline; apply the common size factor to capacity and equipment through sizes 1 to 10.
2. Add shared finite service work, wear, spent consumables and saved maintenance condition to generic execution. Model captured utility waste before crediting recovery and define enclosure power and storage behavior.
3. Make colony deployment validate and consume delivered residents, assemblies and reserves. The current [colonization processor](../../engine/src/main/java/com/spaceconquest/engine/combat/ColonizationProcessor.java) deploys the module-defined population capacity and consumes the host ship; it does not deploy this manifest. Small-population public jobs also need adjustment before ten residents can staff a settlement sensibly.
4. Specify a separate long-night power variant and a useful industrial-outpost bill. Specialized industry must add its own workforce, power, inputs, construction and transport rather than multiplying this survival package into a homeworld economy.

Prepared on 19 October 2026. Verification is limited to source inspection, bill arithmetic and documentation links. No simulation, mission validation or campaign balance result is claimed.
