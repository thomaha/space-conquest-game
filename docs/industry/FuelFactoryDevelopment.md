# Fuel factory development

Hydrocarbon extraction has subsequently been recalibrated to 500 t/day with 1,000 operators and 5,000 t installed machinery at size one. Its site environment is preserved and existing fuel refineries keep their previous process definitions. See [Synthetic polymers and rubber](PolymersAndRubber.md) and the current [fossil energy and chemical feedstock map](FossilEnergyAndChemistry.md).

Methane-ice extraction and methane liquefaction have subsequently migrated to generation 1 machinery and shared sizes, with a paid methane-and-oxygen campaign and methalox voyage. See [Methane fuel factory development](MethaneFuelDevelopment.md).

RP-1 refining now retains its 150 kg-per-batch hydrocarbon remainder through an application-defined recovery profile. Its generation, machinery, saleable yield and energy costs remain unchanged. Independent campaign replay compares retained elements and receipt quantities. See [Retained production residue](ProcessResidue.md).

Uranium refining, thorium refining and water isotope separation have subsequently migrated to generation 1 machinery and shared sizes. See [Nuclear fuel factory development](NuclearFuelDevelopment.md).

## Implemented scope

Hydrocarbon extraction, RP-1 refining, hydrogen liquefaction and oxygen liquefaction now define generation 1 machinery and shared sizes 1 to 10 in their unlocking applications. Existing process quantities and energy requirements are retained.

| Application | Size-one metalworking equipment | Research, construction and product supporting levels | Baseline batch | Electricity per batch |
| --- | ---: | --- | --- | ---: |
| `hydrocarbons_mining` | 5,000,000 kg at level 0 or higher | Industrial production 1 | Extract 500,000 kg of hydrocarbons | 20,000 kWh |
| `rp1_refining` | 100 kg at level 0 or higher | Industrial production 1, rocketry 1 and electricity 1 | 1,000 kg hydrocarbons yield 850 kg RP-1 | 36,000 kWh |
| `hydrogen_liquefaction` | 100 kg at level 0 or higher | Industrial production 1, hydrolox propulsion 1 and electricity 1 | 1,000 kg hydrogen gas yield 1,000 kg liquid hydrogen | 144,000 kWh |
| `oxygen_liquefaction` | 100 kg at level 0 or higher | Industrial production 1, rocketry 1 and electricity 1 | 1,000 kg oxygen gas yield 1,000 kg liquid oxygen | 72,000 kWh |

The three supporting-level maps are declared independently on each generation. Application discovery and supporting knowledge do not supply physical machinery. The mine's reference crew is 100 miners; each processor has 10 industrial workers. Base equipment supports one baseline batch per day before other constraints and research effects.

Each size-one structural bill remains 500 kg refined iron, 150 kg refined aluminum, 50 kg refined copper and 10 kg silicon, with 500 construction work and 200 cumulative expansion work. The shared multiplier `1.5^(size - 1)` scales equipment, construction materials, work and possible production together. Expanding from size 1 to size 2 purchases another 100 kg of tools for extraction or 50 kg for processing plus half the structural bill and 100 work. Reference crew rounds upward to whole workers. Installed machinery pools retain proportional requirements for every unit.

These quantities belong to the factory-unlocking applications and are independent of the machinery producer's batch size. They remain provisional balancing data. Shared construction, investment, execution and UI consumers read the definitions; no named fuel-factory execution branch was added.

## Physical limits and operating consumers

Hydrocarbon extraction consumes only discovered local deposits. Hidden deposits and deposits at other bodies remain untouched. Processed fuel requires purchased feedstock, paid operators, electricity and available storage. Exhausted deposits or missing ingredients stop production while preserving installed machinery. Started expansions can pause when their remaining construction inputs disappear and resume after current-format save/load.

Hydrocarbons remain a real combustion-generator feedstock. A focused check extracts and sells hydrocarbons into the local market, then verifies that an operating generator purchases and consumes its application-defined fuel quantity while generating electricity.

RP-1 and hydrolox drives retain their existing application-defined fuel and oxidizer mixtures. Generator reserves remain separate from propulsion tanks. Surface-to-orbit deliveries require an operating launch provider and consume its real fuel and paid service capacity. Existing propulsion, power and cryogenic conditioning rules remain authoritative.

## Verification

`FuelFactoryDevelopmentTest` checks all four applications at every size, including actual machinery quantities, structural materials, work, rated production and process electricity. It rejects missing tools, supporting knowledge and size 11. Corporate construction and paused size expansion pay for retained machinery and survive reload. Finite-source, ingredient and electricity probes verify partial output followed by exhaustion. Public AI expands each supplier using target equipment and rejects missing machinery, unavailable power and stale requests.

A 30-day normal-engine campaign builds the four fuel factories plus surface-water treatment and electrolysis at size 2. Initial hydrocarbon, purified-water, hydrogen-gas, oxygen-gas and finished-propellant market stocks are cleared. A finite 50,000 kg hydrocarbon deposit supplies the mine while the measured water-bearing body supplies the water process. Construction inventory, market accounts, owner money and operating reserves are finite. Commissioned solar equipment supplies real electricity and public operating-capital commands transfer treasury money. Buyer-funded contracts pay current supplier offers; goods are not replenished externally.

All six stages must produce and sell actual output, pay wages and electricity and pay for their purchased ingredients. Cumulative extraction matches the reduction in the deposit. A day-10 checkpoint continues independently to day 30 with matching physical stock, industrial receipts, households, market accounts, treasury, deposits, grid state and business settlement.

Separate RP-1 and hydrolox voyage branches then buy the generated fuel into blueprint-defined propulsion tanks, buy generator fuel into its dedicated reserve and pay for orbital delivery through a researched launch provider with paid crew. A missing oxidizer blocks refuelling. Each normal local-travel command reaches a higher parking orbit using real propulsion and generator reserves. A checkpoint taken after departure preserves the voyage and its resulting fuel state. The synthetic low-gravity world keeps this a bounded local-flight check while retaining physical geometry and ordinary contingency policy.

The trade-propulsion audit also uses researched fuel applications, their declared operator professions and commissioned machinery. Its six 360-day probes retain finite input and buyer accounts, planned production outages and real material settlement. Powered workers are fixture inputs in that separate audit; wages and grid generation are covered by the normal-engine campaign.

On JDK 27, the final focused regression set passes 194 tests across 40 engine, control and frontend suites with no failures, errors or skips. This includes the chemical-refuelling case from ShipCommandTest and three fuel and conditioning cases from ChemicalFreighterLifecycleTest. Coverage also includes the previous factory migrations, catalog conservation, physical market settlement, public AI, generated opening assets, a four-month generated economy and generic JavaFX controls. Production coverage and catalog audit reports were refreshed for the four generation-1 labels with unchanged baseline process quantities.

## Resolved ship-test regressions

A wider regression run found seven failures outside the fuel migration. All seven reproduced with reconstructed pre-migration definitions for the four fuel applications. Investigation resolved them by bringing test expectations and opening assets into line with the current rules:

| Suite and test | Resolution |
| --- | --- |
| `ChemicalFreighterLifecycleTest.constructionRequiresLiveOrbitalYardAndCurrentResearch` | Compare the order with the blueprint's captured assembly bill and work rather than obsolete fixed totals |
| `ShipCommandTest.corporateBlueprintUsesPaidPublicYardAndRetainsOwnership` | Allow the intentional shared-yard service, verify actual provider fees and customer material purchases and preserve blueprint and ship ownership checks |
| `ShipCommandTest.fissionRefuelingAlsoBuysRadioactiveReactorFuel` | Supply paid launch-terminal crew before departure; retain real propellant, launch-stock and reactor-fuel consumption assertions |
| `ShipCommandTest.orbitalShipyardCapacityIncludesInstalledModulesAndTheirStaffing` | Expect the aggregate orbital-yard label while retaining installed-module and paid-capacity checks |
| `ShipCommandTest.orbitalShipyardLifecycleRequiresResearchCargoAndPaidStaffing` | Isolate the orbital yard so the faster paid surface yard cannot satisfy the request; unpaid and offline orbital construction still pauses |
| `ShipCommandTest.testMoveFleetAndSetStanceCommands` | Supply paid launch-terminal crew and explicitly verify that an unpaid terminal rejects departure without changing state |
| `ShipCommandTest.warpResearchChoosesWarpAndStasisPodRequiresSeparateResearch` | Supply paid launch-terminal crew; retain warp duration and separate stasis-research checks |

The baseline comparison replaced only generated build-resource fuel definitions, verified that they remained in use during the run and restored the current resource bytes afterward. The current source catalog was preserved.

Broader shipyard verification also exposed an opening power plant without installed machinery in the shared AI logistics fixture. Explicitly commissioning its application-defined equipment restores paid electricity, carrier delivery and downstream ammunition production. The shared fixture's logistics and transport-construction suites are included in follow-up verification. No runtime validation or production rule was relaxed.

The follow-up JDK 27 run passes 173 tests across 33 engine, control and frontend suites with no failures, errors or skips. It runs both previously failing ship suites in full, shared and corporate shipyards, AI logistics and transport construction, early rocket voyages, local travel, warp, contingency policy, the fuel campaign and earlier factory migrations. The full repository suite was not run.

## Limits

This verifies paid physical fuel supply and bounded voyages. It does not establish equilibrium prices, profitable fuel industries or a balanced interstellar logistics network. Higher factory sophistication remains future work. Methane processing, nuclear fuel processing and water isotope separation are covered by the subsequent migrations linked above. Older development saves are not migrated.
