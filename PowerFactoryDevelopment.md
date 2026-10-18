# Power factory development

## Implemented scope

All eight grid power applications now use application-defined generation 1 installations at sizes 1 through 10: solar, combustion, fission, hydro, wind, thermoelectric, fusion and antimatter. A development generation carries its actual power capability rather than an artificial material recipe. Higher generations remain undefined.

| Application | Size-one rated output | Full-load fuel per day | Size-one crew |
| --- | --- | --- | --- |
| `solar_power` | 6,000 kW before sunlight and atmosphere | None | 100 technicians |
| `combustion_power` | 4,500 kW | 100 kg hydrocarbons | 100 technicians |
| `nuclear_power_app` | 10,000 kW | 10 kg refined uranium | 100 technicians |
| `hydropower` | 5,000 kW with liquid water | None | 100 technicians |
| `wind_power` | 3,500 kW with atmosphere | None | 100 technicians |
| `thermoelectric_power` | 4,500 kW | None | 100 technicians |
| `fusion_power_app` | 25,000 kW | 5 kg fusion fuel pellets | 100 technicians |
| `antimatter_power_app` | 50,000 kW | 1 kg contained antimatter | 100 technicians |

Existing output, fuel and environmental coefficients are retained. Every generation declares electricity and industrial production level 1 separately for research, construction and operation. Fission also declares nuclear fission level 1, fusion declares nuclear fusion level 1 and antimatter declares antimatter level 1. Ratings and quantities remain provisional balance data. Thermoelectric generation retains its existing unrestricted environment and fuel-free model; no new thermal-gradient simulation is implied.

Antimatter generation still requires actual charged fuel. Empty containment cells provide no energy and no acquisition, production or charging path was added. Tests explicitly endow finite charged stock to verify consumption; ordinary campaigns cannot currently obtain it. See [Antimatter fuel boundary](AntimatterFuel.md).

## Construction and size

Each application declares a size-one bill of 200 kg metalworking equipment at capability level 0 or higher, 500 kg refined iron, 150 kg refined aluminum, 50 kg refined copper and 10 kg silicon. Initial construction work is 500 and cumulative expansion work is 200. The receiving application owns these quantities.

The shared multiplier `1.5^(size - 1)` scales rated electricity, full-load fuel, required machinery, structural materials and work together. Crew requirements scale with the same multiplier and round up to whole people. Actual output remains bounded by paid staffing, proficiency, available fuel, cash, environment and local dispatch. Size does not create fuel or guarantee sales.

Expanding one unit from size 1 to size 2 requires another 100 kg of qualified tools, half the base structural bill and 100 work. Completed machinery remains installed. Partial projects retain their purchased materials and target equipment across current-format save/load. An unequipped facility cannot bypass machinery requirements through the older expansion command.

Public and corporate construction share the same quote and purchase actual goods with their own funds. The generation panel discovers these applications and supports research, machinery stock requests, size selection and queued construction. Generated opening assets receive explicit machinery endowments; grouped generators retain the full number of units and pay the corresponding expansion bill for every unit.

## Automatic investment and settlement

Power investment quotes use actual added capacity, target staffing, full-load fuel and the complete construction bill. An installed size-10 unit cannot expand further. After construction enlarges equipment, another project waits until payroll reaches the newly required crew; yesterday's smaller crew must not trigger a duplicate plant while the completed expansion is taking effect.

Fuel demand, maintenance and operating reserve forecasts use effective installed capacity. Electricity prices recover structural and installed machinery capital. Installed generations select their own capabilities and research modifiers. Material production skips generators with no material recipe.

## Verification and limits

`PowerDevelopmentLifecycleTest` checks all ten sizes for all eight applications, actual full-load output and fuel, partial staffing, scarce fuel, absent crews, research and machinery gates, corporate purchases, grouped opening units and paused expansion through disk reload. Twelve normal daily ticks per application settle paid payroll, actual fuel and electricity sales, with an uninterrupted comparison after a day-six checkpoint. Environmental checks reject hydro construction without liquid water and wind construction without atmosphere and verify zero generation and unchanged stock at unsuitable sites after reload. Each declared construction supporting level is tested independently.

Automatic investment tests construct and expand each of the five later-migrated applications with purchased machinery. Frontend checks discover all eight applications through the shared generation panel. Construction and operation require no additional runtime behavior. Generic research selection now checks declared generation prerequisites and prioritizes missing supporting foundations before submitting an application research command.

The two-system economy campaign retains 59 production days, expands the existing poor-world solar plant to size 2 and matches the uninterrupted path after a day-30 checkpoint. Other focused coverage includes grid billing, tariffs, public recovery, scenario assets, machinery and material chains and frontend command staging. Full-repository verification and campaign profitability balancing remain outside this change.

The initial solar, combustion and fission migration passed 231 focused tests across 45 suites on JDK 27. Fixtures explicitly commission generator machinery; the research-to-ammunition fixture uses a size-one solar asset matching its original 100-technician workforce.

The completed eight-application migration passes 248 focused tests across 47 engine, control and frontend suites on JDK 27 with no failures, errors or skips. This includes automatic construction and expansion for the remaining five plants, independent supporting-level checks, prerequisite-aware AI research, finite antimatter boundaries, normal-tick settlement and current-format disk reload. The full repository suite was not run.

Construction labor retains the existing provisional daily work allowance. Specialized generator equipment families, higher sophistication generations, orbital generating installations and older development-save migration remain undefined.
