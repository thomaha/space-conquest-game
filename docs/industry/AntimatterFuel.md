# Antimatter fuel boundary

## Implemented correction

Antimatter generators and main drives require `contained_antimatter`. The existing `antimatter_containment_cell` remains empty hardware manufactured from superconducting cuprates, Inconel and tungsten. Manufacturing that hardware supplies neither generator fuel nor propulsion fuel.

The generator's `powerPlant.fuelMaterialId` selects the charged inventory from application data. The existing provisional drive catalog selects the same material for the antimatter main tank. Shared generator settlement and ship fueling buy actual finite stock with existing owner funds. No factory-specific Java branch or new saved state was added.

`contained_antimatter` represents actual antihydrogen fuel mass rather than the mass of empty cells. Its `AntiH` composition key remains distinct from ordinary hydrogen in elemental accounting. This inventory identity does not model a charging installation, containment hardware mass, annihilation partners or containment losses. Generator output, consumption rates and drive exhaust velocity retain their existing provisional values; this correction does not establish their physical consistency or economic balance.

## Supply limitation

`antimatter_production_app` now provides a researched, application-defined path to produce `contained_antimatter`. The process is an orbital accelerator and capture complex represented by the shared factory model; it produces fuel directly and does not relabel empty containment hardware. Campaigns still need to research and build the producer, supply its orbital power demand and deliver the produced fuel to generators or ships. No opening fuel stock is granted merely by adding the production application.

The production recipe has no purchased mass feed in this aggregate model. Its output is an energy-derived material validated against its process-energy budget. Accelerator targets, particle optics, positron handling and magnetic capture are represented by the facility's construction bill and work capability rather than separate operating inputs. Refining that abstraction into a staged accelerator chain remains future work.

## Production pathway evidence

Antimatter production is an accelerator process rather than ore extraction. CERN describes firing energetic protons into a metal target, then collecting, decelerating and cooling some of the resulting antiprotons. To make neutral antihydrogen, positrons and antiprotons are prepared separately and combined before trapping. Storage requires high vacuum and magnetic confinement; neutral antihydrogen is harder to trap than charged antiprotons. See CERN's [Antiproton Decelerator](https://home.cern/science/accelerators/antiproton-decelerator/) and [antimatter overview](https://home.cern/science/physics/antimatter/).

The scale does not support an ordinary industrial recipe today. CERN reports delivery of about 400 million antiprotons per hour, capture of roughly 10% by experiments and antihydrogen production at thousands of atoms per hour. Its stated full-year accumulation estimate is around `3 × 10⁻²⁰ kg` of antihydrogen. CERN also describes antimatter production and storage as extremely energy-inefficient, with only about one part in ten billion of invested energy recoverable through annihilation. These figures are facility-specific research limits, not proposed game yields. See CERN's [antimatter overview](https://home.cern/science/physics/antimatter/) and [antimatter transportation media kit](https://home.cern/press/media-kits/antimatter-transportation-media-kit/).

`antimatter_harvesting_storage` retains the technology description of the target, deceleration, cooling, antihydrogen assembly and trapping stages. The production application uses a provisional game-scale yield rather than treating current CERN output as an industrial rate. At a fixed `10 GW` batch load, generation 1 produces `0.0000005 kg`, generation 3 produces `0.0000125 kg` and generation 4 produces `0.0000625 kg` per day. Later gains taper; generation 10 produces `0.004 kg` per day. The curve stays below the theoretical energy required to create matter and antimatter pairs, but it is far beyond current production capability. Each generation raises the exotic-material bill and requires matching-grade electronics and computers.

The facility is a `MICROGRAVITY_NATIVE` orbital factory module. Any orbital site with sufficient power can operate it. Solar power increases with proximity to the star through the shared inverse-square model: Mercury receives about 6.68 times the one-AU reference flux in the Sol scenario, making close-in orbits attractive without hardcoding Mercury as the only valid site. This follows the strategic approach in [Terra Invicta's antimatter production design](https://wiki.hoodedhorse.com/Terra_Invicta/Antimatter_Mass_Production); the game's production yield remains its own explicit assumption.

Charged stock supplied explicitly by a scenario or test can be purchased and consumed. Generic liquid and reactor supply compartments do not gain antimatter storage compatibility from this change. Existing development saves are not migrated or reinterpreted.

The fuel-burning grid generator remains a separate application from this production accelerator. Both have ten material-cost generations; the generator improves fuel use while the accelerator improves production energy efficiency. Generator fixtures explicitly commission installed machinery before testing paid fuel use. See [Power factory development](PowerFactoryDevelopment.md).

## Verification

`AntimatterProductionApplicationDataTest` validates the ten-level orbital accelerator recipe, energy budget, efficiency progression, grade-matched electronics and computers, growing construction bills and orbital-factory environment. `AntimatterFuelBoundaryTest` separately exercises empty-cell manufacturing and market delivery followed by generator and ship refueling rejection across disk save/load. Its fixtures explicitly supply charged fuel; they do not run an end-to-end campaign production and delivery chain.

The focused engine selection passed 45 tests across 11 suites: antimatter boundaries, application-owned power data, generation, ship supply compartments, commissioning, production coverage, recipe settlement, recipe catalogs, industrial settlement, current-format saves and application integration. The rated-output power-data fixture now explicitly disables demand dispatch using the processor's existing probe mode.

A broader 62-test selection initially passed 60 tests and found two additional fixture failures: `DataModelLoaderTest.testLoadTechnologies` expected 30 foundations while the catalog had 31 and `PropulsionDamageTest.engineTargetingDamagesOnlyDriveMountsAndGeneralHitsIncludeDrives` expected damage without funded ammunition and electrical supply. The subsequent machine-tool work corrected both fixtures and their checks now pass. See [Machine-tool development](MachineToolDevelopment.md). The full Maven suite was not run.
