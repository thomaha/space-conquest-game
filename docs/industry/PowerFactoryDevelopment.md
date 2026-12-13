# Power factory development

## Implemented scope

All ten grid power applications define installations at sizes 1 through 10: solar, combustion, coke-oven gas, uranium fission, thorium fission, hydro, wind, thermoelectric, fusion and antimatter. A development generation carries its actual power capability rather than an artificial material recipe. Every grid power application now has ten sophistication generations.

| Application | Size-one rated output | Full-load fuel per day | Size-one crew |
| --- | --- | --- | --- |
| `solar_power` | 6,000 kW before sunlight and atmosphere | None | 100 technicians |
| `combustion_power` | 4,500 kW | 100 kg hydrocarbons | 100 technicians |
| `coke_oven_gas_power` | 4,500 kW | 20,000 kg coke-oven gas | 100 technicians |
| `thorium_power_app` | 10,000 kW | 10 kg refined thorium | 100 technicians |
| `nuclear_power_app` | 10,000 kW | 10 kg refined uranium | 10 technicians |
| `hydropower` | 5,000 kW with liquid water | None | 100 technicians |
| `wind_power` | 3,500 kW with atmosphere | None | 100 technicians |
| `thermoelectric_power` | 4,500 kW | None | 100 technicians |
| `fusion_power_app` | 25,000 kW | 5 kg fusion fuel pellets | 100 technicians |
| `antimatter_power_app` | 50,000 kW | 1 kg contained antimatter | 100 technicians |

Generation 1 output, fuel and environmental coefficients retain their existing values. Coke-oven gas power is a separate researchable application requiring the existing `coke_production` application; it buys captured gas through the local market and draws only against local grid demand. Its 20 t/day size-one fuel allowance is a provisional game calibration, not a measured heat-rate claim. Every generation declares electricity and industrial production level 1 separately for research, construction and operation. Uranium and thorium fission also declare nuclear fission level 1, fusion declares nuclear fusion level 1 and antimatter declares antimatter level 1. Ratings and quantities remain provisional balance data. Thermoelectric generation retains its existing unrestricted environment and fuel-free model; no new thermal-gradient simulation is implied.

## Fission and fusion power generations

`nuclear_power_app` and `fusion_power_app` now have ten sequential generations. Their rated output stays at the existing 10 MW and 25 MW per tier respectively; each generation improves the fuel required for that output. Uranium fission falls from 10 kg per day at level 1 to 7.6 kg at level 7 and 6.4 kg at level 10. Fusion pellets fall from 5 kg to 4 kg and 3.1 kg at those same levels. Levels 8–10 extend beyond the level 7 practical-frontier reference point. These are provisional game curves; the fuel masses are application balance values, not directly comparable physical energy densities.

The level 1 fission plant's reference crew is now 10 technicians for 10 MW. This is a coarse game abstraction calibrated against the IAEA's reported staffing of roughly one person per MW for large single-unit plants and about 0.7 per MW at multi-unit sites. Real staffing totals include more than control-room operators and do not scale linearly to a 10 MW installation, so this is a provisional operating-workforce figure rather than a plant staffing design. [IAEA-TECDOC-1193](https://www-pub.iaea.org/MTCD/Publications/PDF/te_1193_prn.pdf)

Level 7 represents the practical best considered attainable today, while level 1 is the contemporary baseline and level 10 is the long-horizon target. For fission, the reference is informed by reported conversion heat rates: the U.S. Energy Information Administration gives 33% efficiency as an example for a 10,500 Btu/kWh heat rate. The game's fuel-rate values do not claim an exact conversion to that figure. Commercial fusion electricity is not yet demonstrated, so the fusion level 7 rate is a forward-looking design assumption rather than an observed plant benchmark. [EIA power plant efficiency and heat rates](https://www.eia.gov/tools/faqs/faq.php?id=107&t=10) and [DOE fusion energy overview](https://www.energy.gov/topics/fusion-energy).

Research proceeds sequentially through each application's prior generation. Construction and operation require the researched generation, and a level N installation requires metalworking tools of at least level N−1. Research cost rises at a different pace for each application, with fusion taking longer to develop than fission.

## Other grid plant generations

Hydro rises from 5,000 kW per tier at level 1 to 5,600 kW at level 7 and 6,200 kW at level 10. Wind rises from 3,500 kW to 4,700 kW and 5,800 kW; thermoelectric rises from 4,500 kW to 5,700 kW and 6,750 kW. Combustion keeps 4,500 kW while fuel falls from 100 kg per tier-day to 57 kg and 42 kg. Coke-oven gas keeps 4,500 kW while gas falls from 20,000 kg to 14,000 kg and 9,500 kg. Thorium fission keeps 10,000 kW while fuel falls from 10 kg to 8.2 kg and 7 kg. Each curve places level 7 at a practical current benchmark and lets levels 8–10 extend beyond it as a provisional future progression. These ratings describe game plant capabilities; they do not assert that unlike energy sources or different fuel masses are directly comparable.

For the real-world calibration behind the reference, DOE reports modern wind rotors commonly capture about 48–50% of available wind power, below the 59.3% Betz limit; DOE's hydropower program reports tested turbine-generator hydraulic efficiencies approaching 90%. These measurements inform application-specific reference points, not direct multipliers on the game's per-tier kW ratings. Gas turbine combined-cycle systems have surpassed 60% efficiency in DOE's advanced turbine program. [DOE wind technology overview](https://www.energy.gov/sites/prod/files/2015/05/f22/Enabling%20Wind%20Power%20Nationwide_18MAY2015_FINAL.pdf), [DOE hydropower results](https://www.energy.gov/documents/wpto-yess-hydro-brochure-2021v2pdf) and [DOE advanced gas turbine results](https://www.energy.gov/hgeo/doe-technology-successes-breakthrough-gas-turbines).

## Antimatter reactor generations

The `antimatter_power_app` has levels 1 through 10. Each level delivers the same 50 MW per tier and reduces antimatter use by 5% relative to the previous level, so the level 10 rate is about 0.645 kg per tier per day compared with 1 kg at level 1. This is a provisional game efficiency curve, not a measured reactor performance claim. CERN describes annihilation energy as emerging mainly in photons and pions and notes that converting it into useful power is difficult. [CERN antimatter overview](https://home.cern/science/physics/antimatter/)

Each reactor tier requires 25 kg per level of matching-grade electronics and 10 kg per level of matching-grade electronic computers. Higher grades satisfy lower-grade bills through the shared material-grade rule. All levels also require an empty 1,000 kg antimatter containment cell, superconducting cuprates, radiation-hardened semiconductors and refined tungsten. Cuprate and tungsten quantities rise with level; radiation-hardened semiconductor quantities rise by 25 kg per level. Construction machinery follows the existing rule and requires metalworking tools at level N−1 for reactor generation N.

Antimatter generation still requires actual charged fuel. Empty containment cells provide no energy; the separate orbital accelerator application supplies fuel through its own power-intensive production recipe. A campaign must research and construct that facility, provide its power and transport its output before the generator can run. See [Antimatter fuel boundary](AntimatterFuel.md).

## Antimatter production accelerator

The separate `antimatter_production_app` has ten generations and is an orbital accelerator and capture complex, not a power plant. At a fixed 10 GW process load, generation 1 produces `0.0000005 kg` of contained antimatter per daily batch, generation 3 produces `0.0000125 kg` and generation 4 produces `0.0000625 kg`. Later gains taper to keep the energy conversion below the theoretical mass-energy limit. The yield curve is a game-balance assumption and is not extrapolated directly from CERN's current microscopic output.

The installation is a microgravity-native orbital factory module. Its 1.8 million kg size-one application bill includes structural stock, empty containment hardware, superconducting cuprates, radiation-hardened semiconductors and tungsten. Each generation raises those exotic-material quantities and requires matching-grade electronics and computers. Its installed metalworking capability follows the shared generation N requires grade N−1 machinery rule. The module can use any adequate orbital power source. Close-in solar sites such as Mercury are advantageous because existing station solar output follows the shared inverse-square sunlight model. See [Antimatter fuel boundary](AntimatterFuel.md).

## Solar power generations

The `solar_panel_manufacturing` application now has ten generations and produces a distinct grade of photovoltaic panel stock. The provisional thousand-year panel-efficiency ladder is 20%, 28%, 38%, 48%, 56%, 63%, 68%, 76%, 84% and 90%. Grade 7 reaches the current idealized 68% limit for unlimited-junction cells under unconcentrated sunlight; grades 8–10 represent future conversion architectures beyond today's photovoltaic limit. Grade 10 remains below the broader 93.3% Landsberg limit for conversion of solar radiation to work. [NASA solar power technology report](https://science.nasa.gov/wp-content/uploads/2023/09/Solar_Power_Tech_Report_FINAL.pdf) and [thermodynamic limit analysis](https://pmc.ncbi.nlm.nih.gov/articles/PMC5910829/)

Both surface solar plants and orbital solar arrays require panel stock of their generation's grade, so the panel grade determines their rated output. Plant output also follows local inverse-square sunlight. The existing atmosphere transmission factor reduces surface output to 85% of the same installation in vacuum; atmospheric attenuation is provisional and is not yet differentiated by atmospheric composition, cloud cover or weather. A plant's generation requires grade-matched panel manufacturing research, electronics and computers and higher-level metalworking tools. Orbital arrays follow the same grade progression and stations can install multiple arrays.

At one AU an orbital array produces 500 kW at grade 1 and 2.25 MW at grade 10. At Mercury's current Sol distance, that is about 3.3 MW and 15 MW respectively. A continuous 10 GW load therefore needs about 3,000 grade-one arrays or 667 grade-ten arrays there. These values are provisional game balance data; the upper grades intentionally exceed today's cell-level ideal while remaining below the stated radiation-to-work limit.

## Construction and size

Each application declares a size-one bill of 200 kg metalworking equipment at capability level 0 or higher, 500 kg refined iron, 150 kg refined aluminum, 50 kg refined copper and 10 kg silicon. Initial construction work is 500 and cumulative expansion work is 200. The receiving application owns these quantities.

The shared multiplier `1.5^(size - 1)` scales rated electricity, full-load fuel, required machinery, structural materials and work together. Crew requirements scale with the same multiplier and round up to whole people. Actual output remains bounded by paid staffing, proficiency, available fuel, cash, environment and local dispatch. Size does not create fuel or guarantee sales.

Expanding one unit from size 1 to size 2 requires another 100 kg of qualified tools, half the base structural bill and 100 work. Completed machinery remains installed. Partial projects retain their purchased materials and target equipment across current-format save/load. An unequipped facility cannot bypass machinery requirements through the older expansion command.

Public and corporate construction share the same quote and purchase actual goods with their own funds. The generation panel discovers these applications and supports research, machinery stock requests, size selection and queued construction. Generated opening assets receive explicit machinery endowments; grouped generators retain the full number of units and pay the corresponding expansion bill for every unit.

## Automatic investment and settlement

Power investment quotes use actual added capacity, target staffing, full-load fuel and the complete construction bill. An installed size-10 unit cannot expand further. After construction enlarges equipment, another project waits until payroll reaches the newly required crew; yesterday's smaller crew must not trigger a duplicate plant while the completed expansion is taking effect.

Fuel demand, maintenance and operating reserve forecasts use effective installed capacity. Electricity prices recover structural and installed machinery capital. Installed generations select their own capabilities and research modifiers. Material production skips generators with no material recipe.

Opening scenario facilities receive generator operators from the application’s `powerPlant.requiredWorkers` value for each installed line. Generator staffing cannot be inferred from a recipe because power applications have no production recipe. This ensures a commissioned power plant is actually staffed and able to dispatch; its delivered output still depends on paid workers, maintenance, fuel, research, site conditions and grid demand.

## Verification and limits

`PowerDevelopmentLifecycleTest` checks all ten sizes for all ten applications, actual full-load output and fuel, partial staffing, scarce fuel, absent crews, research and machinery gates, corporate purchases, grouped opening units and paused expansion through disk reload. Twelve normal daily ticks per application settle paid payroll, actual fuel and electricity sales, with an uninterrupted comparison after a day-six checkpoint. Environmental checks reject hydro construction without liquid water and wind construction without atmosphere and verify zero generation and unchanged stock at unsuitable sites after reload. Each declared construction supporting level is tested independently.

Automatic investment tests construct and expand each of the five later-migrated applications with purchased machinery. Frontend checks discover all ten applications through the shared generation panel. Construction and operation require no additional runtime behavior. Generic research selection now checks declared generation prerequisites and prioritizes missing supporting foundations before submitting an application research command.

The two-system economy campaign retains 59 production days, expands the existing poor-world solar plant to size 2 and matches the uninterrupted path after a day-30 checkpoint. Other focused coverage includes grid billing, tariffs, public recovery, scenario assets, machinery and material chains and frontend command staging. Full-repository verification and campaign profitability balancing remain outside this change.

The initial solar, combustion and fission migration passed 231 focused tests across 45 suites on JDK 27. Fixtures explicitly commission generator machinery; the research-to-ammunition fixture uses a size-one solar asset matching its original 100-technician workforce.

The completed eight-application migration passes 248 focused tests across 47 engine, control and frontend suites on JDK 27 with no failures, errors or skips. This includes automatic construction and expansion for the remaining five plants, independent supporting-level checks, prerequisite-aware AI research, finite antimatter boundaries, normal-tick settlement and current-format disk reload. The full repository suite was not run.

Construction labor retains the existing provisional daily work allowance. Specialized generator equipment families, higher sophistication generations, orbital generating installations and older development-save migration remain undefined.
