# Industry research and startup review

Status recorded on 20 October 2026. This review implements the four research/startup follow-ups within the current scenarios. The wider [starting-condition design](../world/StartingConditions.md), including geological specialization, race traits and seeded variation, remains deferred.

## Rare-earth starter mismatch

`StartingApplicationKnowledge.supportedAssets` selects legacy starting facilities whose applications can be discovered from the selected empire's starting knowledge and other selected facilities. It does not invent missing supporting research. Unsupported facilities are removed before commissioning and corporation ownership references are filtered to the retained asset set.

The unsupported legacy rare-earth refinery is no longer created merely to make starting research appear complete. Raw materials and finite explicit stock endowments remain separate from manufacturing knowledge. The subsequent strict starting-knowledge check remains in place for intentionally provisioned assets and data-defined districts.

This resolves the recorded rare-earth prerequisite mismatch. The subsequent working-capital failure is now resolved by selecting one day of operating cash in the current Terran district profile. Physical inputs retain their two-day buffers and complete supplier facilities remain installed. The combined cash transfer falls from about 2.567 billion to 1.283 billion credits within the existing 1.839 billion allocation. No extra treasury funds, recurring supply or relaxed funding check was introduced. See [Opening steel industry](../industry/OpeningSteelIndustry.md#finite-reserves-and-funding) for the cost breakdown and remaining economic limits.

## Reachable research paths

`IndustryResearchAvailabilityTest` checks every catalog foundation, application and positive engineering generation against its parent, direct research prerequisites, generation-specific supporting levels and preceding generation. From Contemporary starting foundations, all audited nodes are reachable. This is a static prerequisite check rather than a long research or economic simulation, a guarantee of research affordability or a grant of those discoveries at startup.

The existing thorium grid progression remains available through processing, fuel preparation and the dedicated power application. Ship thorium compatibility has a separate application with its own prerequisites rather than being implied by basic fission.

## Starting material grants

`starting_material_endowments.json` now owns the existing industrial stock multipliers and their knowledge requirements. `GalaxyGenerator` supplies the selected empire's actual starting knowledge when creating inhabited-body markets. The legacy convenience overload uses the Contemporary baseline.

Unconditional deuterium and fusion-pellet grants are removed from the Contemporary setup. These stocks remain permitted for a start that actually knows nuclear fusion, including the current Basic warp preset. Prepared thorium is not an automatic stock endowment. This is a small data policy for finite initial inventories, not implementation of the full future startup generator.

The audit distinguishes finite starting commodities from the ability to manufacture them. An initial imported stock does not automatically unlock its producer. Existing population-needs and basic industrial reserves remain subject to future scenario, geology and race calibration.

## Ship thorium capability and integrated fuel use

`ship_thorium_fuel_systems` requires thorium fuel preparation, fission-reactor and fission-engine research. Its application data owns electrical fuel identity, energy reference, compatible modules and the thermal-drive reactor-feed coefficients. New or refitted blueprints capture electrical compatibility only when the owner knows the application and its prerequisites and the design includes compatible hardware.

Basic electrical profiles and context-free thermal-drive catalogs no longer grant thorium by default. Existing blueprints do not gain a retrofit merely because a new discovery completes. Captured electrical compatibility persists through current-format save/load. New design-aware propulsion APIs read the captured compatibility and application data; the existing uranium path remains available.

The [applied wiring patch](ShipThoriumFuelWiring.patch) passes the blueprint to these APIs through 21 engine call-site files and two UI files covering flight, refuelling, transfer, planning, market demand and fuel selection. Electrical consumption and thermal-drive execution now use the captured compatibility. Basic blueprints reject thorium even when their owner subsequently researches the capability; newly created or refitted compatible blueprints can use it.

The patch was initially held for approval. The user approved it and updated `AGENTS.md` to permit bulk replacements before application. Its artifact is retained as an implementation record, not an unapplied change. All affected modules compile. No large class split was needed.

## Verification

Sixteen focused checks pass across the affected modules:

- Three catalog/startup checks cover generation reachability, supported starting assets, ownership consistency and knowledge-gated stock endowments.
- Six ship checks cover researched hardware capture, denial before research, electrical consumption, design-aware reactor-feed selection, current-format save/load and actual local refuelling, transfer and travel.
- Three existing thorium progression checks remain green.
- Four local-travel regression checks remain green, including uranium reactor-feed consumption.

The integrated checks verify paid local hydrogen/thorium purchases, finite donor-to-receiver transfer, exact thorium and propellant consumption during a maneuver and denial for a basic blueprint. All affected engine, control and frontend modules compile in the focused Maven reactor run.

The follow-up focused run passes two opening-district checks and the aluminum/silicon route check. These verify generated startup readiness, conserved reserve transfers, treasury protection, insufficient-budget rejection and continued thorium gating. The supplier check covers active supply requirements rather than treating every optional supplier mapping as a starting factory grant. Earlier unrelated broader regression failures remain unresolved. No full repository suite or long simulation was run.
