# Application generation coverage (Draft)

## Scope

This inventory counts application definitions in `technologies.json` and the generations currently declared in each application's development data. It distinguishes missing development data from an explicit generation 1 definition. Generation counts are catalog coverage, not a judgment about balance or whether a generation has meaningful differences.

## Current coverage

The catalog contains 583 applications:

| Declared development generations | Applications |
| --- | ---: |
| None | 53 |
| Level 1 only | 472 |
| Levels 1–10 | 57 |
| Levels 0–10 | 1 |

The complete ten-level ladders are `methalox_rocket_engines`, `hydrolox_rocket_engines`, `electronics`, `solar_power`, `solar_panel_manufacturing`, `ship_solar_array_assembly`, `hydropower`, `wind_power`, `thermoelectric_power`, `combustion_power`, `coke_oven_gas_power`, `thorium_power_app`, `nuclear_power_app`, `fusion_power_app`, `antimatter_power_app`, `batteries`, `civilian_sensor_arrays`, `machinery_manufacturing`, `ship_cannons`, `orbital_coal_direct_reduced_iron`, `orbital_electric_arc_steelmaking`, `orbital_copper_flotation`, `orbital_copper_smelting`, `orbital_copper_refining`, `guided_missile_weapons`, `torpedo_weapons`, `rocket_engines`, `rocket_propellant_tanks`, `methalox_propellant_tanks`, `hydrolox_propellant_tanks`, `fission_engines`, `fusion_engines`, `pressurized_cargo_holds`, `mpd_ion_drives`, `electronic_computers`, `shields`, `scanners`, `mass_drivers`, `pd_mass_drivers`, `particle_beams`, `ion_weapons`, `pd_ion_beams`, `laser_weapons`, `pd_lasers`, `antimatter_production_app`, `antimatter_engines`, `military_hangar`, `ship_targeting_systems`, `ship_structure_forming`, `uncrewed_control_module_production`, `crewed_command_capsule_production`, `steel_armor_plate_forming`, `reusable_silica_tps_tile_forming`, `carbon_fiber_composite_forming`, `carbon_fiber_cnt_composite_forming`, `aluminum_lithium_2195_machining` and `aluminum_lithium_2195_near_net_forming`. `machine_tool_manufacturing` declares a level 0 bootstrap plus levels 1–10.

## Design direction

Ten levels should be the default for applications. Simpler applications may reach level 10 sooner in the campaign than complex applications; simplicity alone is not a reason to remove levels. Use fewer levels only when a ten-step progression would be illogical for that specific application and record the reason.

A generation must represent a useful change in capability, cost, efficiency, quality, scale, supporting requirements or another declared application property. Do not fill the ladder by copying generation 1 ten times or applying one universal multiplier. Application data remains authoritative for each generation's research requirements, construction bill, equipment, recipe and output capability.

The 472 generation-1-only definitions and 53 definitions without development data are catalog gaps against this direction, not approved exceptions. Review applications in coherent groups, define their per-level progression and prerequisites, then validate coverage with shared application-level checks. Keep genuine exceptions explicit and narrow.

## Suggested implementation sequence

1. Extend applications with clear performance or product-grade progression, such as energy conversion, storage, propulsion, weapons, sensors and ship components. All grid power applications now have ten generation entries; their application-specific curves use level 7 as the current-practical reference and label unsupported future performance as provisional.
2. Extend industrial processes and supporting technologies where successive generations can credibly improve recovery, purity, yield, energy use, work or automation.
3. Review one-off, speculative and narrowly defined unlocks individually to decide whether they warrant ten generations or a documented exception.
4. Add generic coverage validation that reports undeveloped applications and incomplete ladders while recognizing the explicit exception list.

The sequence groups work by shared capability and validation needs; it does not imply that a generation in one application must unlock at the same time or outperform the same-numbered generation in another application. See [Technology mechanics](TechnologyMechanics.md#development-levels-and-supporting-capabilities-draft) for the shared progression and pacing rules.
