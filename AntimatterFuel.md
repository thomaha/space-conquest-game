# Antimatter fuel boundary

## Implemented correction

Antimatter generators and main drives require `contained_antimatter`. The existing `antimatter_containment_cell` remains empty hardware manufactured from superconducting cuprates, Inconel and tungsten. Manufacturing that hardware supplies neither generator fuel nor propulsion fuel.

The generator's `powerPlant.fuelMaterialId` selects the charged inventory from application data. The existing provisional drive catalog selects the same material for the antimatter main tank. Shared generator settlement and ship fueling buy actual finite stock with existing owner funds. No factory-specific Java branch or new saved state was added.

`contained_antimatter` represents actual antihydrogen fuel mass rather than the mass of empty cells. Its `AntiH` composition key remains distinct from ordinary hydrogen in elemental accounting. This inventory identity does not model a charging installation, containment hardware mass, annihilation partners or containment losses. Generator output, consumption rates and drive exhaust velocity retain their existing provisional values; this correction does not establish their physical consistency or economic balance.

## Supply limitation

There is no implemented antimatter acquisition, production or charging process. The material is not natural, has no production recipe and receives no opening stock merely by being in the catalog. Ordinary campaigns therefore cannot currently supply antimatter generators or drives. Researching storage or manufacturing empty cells cannot remove that blocker.

A future application-owned supply chain must define the actual source, input and output inventories, energy and work requirements, containment equipment and losses. Any conversion between empty hardware and charged stores needs explicit accounting for both fuel and retained or replaced hardware. Adding a recipe that simply relabels ordinary manufactured cells would restore the original error.

Charged stock supplied explicitly by a scenario or test can be purchased and consumed. Generic liquid and reactor supply compartments do not gain antimatter storage compatibility from this change. Existing development saves are not migrated or reinterpreted.

Antimatter grid generation now also uses application-defined generation 1 machinery and shared factory sizes 1 to 10. This construction migration does not add charged fuel to campaign stock or establish a supply path. Generator fixtures explicitly commission installed machinery before testing paid fuel use. See [Power factory development](PowerFactoryDevelopment.md).

## Verification

`AntimatterFuelBoundaryTest` exercises real empty-cell manufacturing and market delivery followed by generator and ship refueling rejection across disk save/load. Separate checks cover finite paid charged-fuel generation, exhaustion, ship refueling, insufficient funds and preserved empty hardware and remaining fuel. Fixtures explicitly supply charged fuel; they do not demonstrate an antimatter production chain.

The focused engine selection passed 45 tests across 11 suites: antimatter boundaries, application-owned power data, generation, ship supply compartments, commissioning, production coverage, recipe settlement, recipe catalogs, industrial settlement, current-format saves and application integration. The rated-output power-data fixture now explicitly disables demand dispatch using the processor's existing probe mode.

A broader 62-test selection initially passed 60 tests and found two additional fixture failures: `DataModelLoaderTest.testLoadTechnologies` expected 30 foundations while the catalog had 31 and `PropulsionDamageTest.engineTargetingDamagesOnlyDriveMountsAndGeneralHitsIncludeDrives` expected damage without funded ammunition and electrical supply. The subsequent machine-tool work corrected both fixtures and their checks now pass. See [Machine-tool development](MachineToolDevelopment.md). The full Maven suite was not run.
