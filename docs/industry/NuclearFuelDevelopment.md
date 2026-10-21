# Nuclear fuel factory development

Historical thorium balances below are superseded by [Thorium co-recovery and oxide preparation](ThoriumIndustry.md). The current chain separates co-products, crude cake, oxide and abstract usable fuel; the earlier campaigns have not been rerun.

Historical uranium balances below are superseded by [Uranium recovery and fuel preparation](UraniumIndustry.md). The current chain separates yellowcake and abstract usable fuel; the earlier campaign results have not been rerun for these new bills.

Uranium and thorium ore mining subsequently adopted generation 1 machinery and shared sizes. A finite paid campaign now covers deposits through refining and fission fuel use. See [Radioactive ore mining development](RadioactiveMiningDevelopment.md).

## Implemented scope

Uranium refining, thorium refining and water isotope separation now define generation 1 machinery and shared sizes 1 to 10 in their unlocking applications. Higher sophistication and fusion-pellet manufacturing remain separate work. Radioactive ore extraction is covered by the subsequent mining migration linked above. Existing recovery chemistry, work, electricity, improvements and process yields are preserved.

| Application | Size-one metalworking tools | Supporting levels | Baseline process | Electricity per batch |
| --- | --- | --- | --- | --- |
| `uranium_refining` | 100 kg, minimum level 1 | Industrial production 1, electricity 1 and nuclear fission 1 | 1,000 kg uranium ore yield 100 kg refined uranium with retained residue | 6,000 kWh |
| `thorium_refining` | 100 kg, minimum level 1 | Industrial production 1, electricity 1 and nuclear fission 1 | 1,000 kg thorium ore yield 80 kg refined thorium with retained residue | 5,600 kWh |
| `water_isotope_separation` | 200 kg, minimum level 1 | Industrial production 1, electricity 1 and nuclear fusion 1 | 1,000 kg purified water yield 0.15 kg deuterium, 109.85 kg hydrogen and 890 kg oxygen | 192,000 kWh |

These are provisional construction quantities owned by the consuming applications. The isotope separator's larger precision-tool bill is independent of its very small deuterium yield. Each application declares separate research, construction and product supporting-level maps. Installed equipment cannot replace missing product knowledge. Level-0 tools cannot satisfy level-1 equipment requirements.

Each size-one structural bill is 500 kg refined iron, 150 kg refined aluminum, 50 kg refined copper and 10 kg silicon with 500 construction work and 200 cumulative expansion work. The common `1.5^(size - 1)` multiplier scales machinery, structural materials, work and rated production together. Size 1 to size 2 therefore adds 50 kg of tools for either refinery or 100 kg for isotope separation plus half the structural bill and 100 expansion work. Each base process has 10 industrial workers; larger reference crews round upward.

Existing generic construction, execution, AI investment, scenario commissioning and UI consumers read these definitions. No named nuclear-factory Java execution branch was added.

## Physical production and consumers

Refineries purchase finite local ore and retain the elemental residue that is not recovered as reactor fuel. Existing tailings capacity and recovery profiles still constrain production. Isotope separation purchases purified water and retains all three product streams. The isotope composition audit continues to normalize isotope keys to their parent element; it is not a nuclear reaction simulator.

Grid reactors and ships buy actual market fuel with existing money. Uranium and thorium remain alternate feeds for the fission thermal drive. Deuterium remains a fusion-drive feed while ordinary hydrogen supplies its main propulsion tank. Electrical reactor reserves remain distinct from both main propellant and drive-feed cargo. The current grid fission application consumes uranium and the fusion application consumes deuterium; this migration adds no thorium grid-reactor capability.

## Verification

`NuclearFuelDevelopmentTest` checks all three applications at all ten sizes, physical tools, supporting knowledge, structural bills, work, capacity and electricity. Corporate construction and a machinery-starved size expansion retain paid assets across reload. Finite-input and electricity probes produce partial batches before exhausting their feedstock. Public AI quotes the actual size-two machinery and rejects unavailable tools, duplicate requests and missing power. Separate checks remove product knowledge from an installed factory and verify that it cannot produce or consume stock.

A 40-day normal-engine campaign builds size-two uranium and thorium refineries and a size-five isotope separator using finite construction stock. All refined uranium, refined thorium, deuterium, hydrogen and oxygen market stocks start at zero. Ore and water stocks, owner funds, household funds, buyer accounts and installed solar capacity are explicit finite opening assets. Public operating-capital commands and funded supply contracts support paid inputs, wages, electricity and actual sales. Contract quantities follow process yield rather than assuming every product is made in tonne-sized batches. Nothing replenishes the inventories externally during the campaign.

A day-10 checkpoint continues independently to day 40 with matching stock, money, production, households, grid and business settlement. Refinery tailings are compared by retained elements and receipt quantities because independently executed batches receive distinct lot IDs. Each refinery receipt conserves intake mass between its product and residue; isotope output ratios match all three declared yields.

Separate branches purchase the resulting fuel into catalog-evaluated ship blueprints. Uranium and thorium branches buy 15,000 kg of main hydrogen propellant with their measured drive-feed quantities. The deuterium branch buys 1,000 kg hydrogen and 20 kg deuterium, preserving the ordinary contingency reserve of its larger tank. Each branch purchases uranium for its separate electrical reactor, pays for orbital delivery and completes a normal move to a 1,000 km parking orbit. Missing drive feed blocks refuelling. Reloading after departure preserves the voyage and the resulting consumed main propellant, drive feed and electrical fuel.

Separate rated-capacity grid probes purchase the produced uranium and deuterium. Measured generation follows the fuel actually consumed, including a partial day when fuel is insufficient. Empty fuel stock prevents output. These probes disable demand dispatch to measure fuel limits; the production campaign uses the normal simulation pipeline.

On JDK 27, the focused regression selection passes 200 tests across 38 engine, control and frontend suites with no failures, errors or skips. This includes all six nuclear development checks, prior factory migrations, physical catalog settlement, nuclear residue accounting, public AI expansion, grid generation, trade propulsion, shipyards, early rockets and generic JavaFX controls. Generated production coverage and catalog audit reports now identify all three generation-1 recipes with unchanged process quantities. The full repository suite was not run.

## Resolved conservation audit mismatch

The original broader run failed on `synthesis_boron_nitride`: its declared inputs contain 525 kg boron while its product contains 500 kg. Subsequent work retains the full ore remainder through application-defined recovery rather than changing the product composition or weakening the assertion. The complete audit also identified and corrected unrecorded carbon-process and RP-1 remainders. See [Retained production residue](ProcessResidue.md) for the corrected accounting and full-audit verification.

## Limits

This migration verifies machinery, finite production, paid settlement and bounded fuel-consuming voyages. It does not establish balanced prices, profitable nuclear industries, radiation handling, enriched fuel grades, isotope physics or interstellar logistics. Ships and the design yard used by the voyage probes are explicit opening assets; these probes do not demonstrate paid ship construction. Higher generations and older-save migration are outside this work.
