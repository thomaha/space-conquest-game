# Radioactive ore mining development

Historical thorium balances below are superseded by [Thorium co-recovery and oxide preparation](ThoriumIndustry.md). The current chain separates co-products, crude cake, oxide and abstract usable fuel; the earlier campaigns have not been rerun.

Historical uranium balances below are superseded by [Uranium recovery and fuel preparation](UraniumIndustry.md). The current chain separates yellowcake and abstract usable fuel; the earlier campaign results have not been rerun for these new bills.

## Implemented scope

Uranium and thorium ore mining now declare generation 1 machinery and shared sizes 1 to 10 in their unlocking applications. Existing extraction quantities, source bindings, mineral compositions, electricity, work, professions and improvements are preserved.

| Application | Size-one metalworking tools | Supporting levels | Ore extracted per batch | Electricity per batch |
| --- | --- | --- | --- | --- |
| `uranium_ore_mining` | 200 kg, minimum level 0 | Industrial production 1 | 50 kg uranium ore | 200 kWh |
| `thorium_ore_mining` | 200 kg, minimum level 0 | Industrial production 1 | 40 kg thorium ore | 200 kWh |

Each application declares separate research, construction and product supporting-level maps. Its base crew remains 100 miners and one equipment line supports one baseline batch per day before research effects and resource limits. Discovery supplies knowledge; actual construction still purchases the machinery.

Each size-one structural bill remains 500 kg refined iron, 150 kg refined aluminum, 50 kg refined copper and 10 kg silicon with 500 construction work and 200 cumulative expansion work. The common `1.5^(size - 1)` multiplier scales machinery, structural materials, work and possible production together. Size 1 to size 2 adds 100 kg of tools, half the structural bill and 100 expansion work. Reference crews scale and round upward. Construction quantities remain provisional application data.

Generic construction, scenario commissioning, production, AI expansion and UI consumers read these definitions. No named radioactive-mine execution branch was added. Nuclear refineries retain their separate level-1 machinery requirements and existing recovery profiles. See [Nuclear fuel factory development](NuclearFuelDevelopment.md).

## Sources and physical accounting

Mines consume only discovered local deposits of the declared ore. Hidden deposits, deposits on other bodies and deposits of another material remain untouched. Partial electricity limits work and extraction together. Exhaustion prevents further production while preserving installed machinery.

The extracted inventory is the catalog's ore mixture. Refining purchases that actual ore, recovers the existing 100 kg uranium or 80 kg thorium per 1,000 kg intake and retains the remaining elemental mass. Construction scaling changes available capacity without increasing recovery fractions or deposit mass.

## Verification

`RadioactiveMiningDevelopmentTest` covers both applications at every size, including physical machinery, structural bills, work, capacity and electricity. It rejects size 11, unavailable tools and missing supporting knowledge. Higher-level tools remain valid substitutes for the declared minimum. Corporate construction and a tool-starved expansion preserve paid installed assets across disk reload. Removal of product knowledge blocks output and deposit consumption. Public AI quotes actual size-two requirements and rejects missing machinery, insufficient power and duplicate requests.

Finite-source probes install a size-two mine with only 1.25 batches of discovered local ore. A half-energy first batch and a reloaded continuation consume exactly that quantity, leaving hidden, remote and unrelated deposits unchanged. A further run produces nothing and consumes no process electricity.

A 40-day normal-engine campaign constructs both mines at size 2 and both refineries at size 1. Local market stocks of uranium ore, thorium ore, refined uranium and refined thorium start at zero. Each mine has a finite discovered 5,000 kg ore deposit. Construction stock, typed tools, solar capacity, owner funds, households, market buyer accounts and operating reserves are explicit finite opening assets. Operating-capital commands transfer real treasury money and funded mine contracts pay for extracted goods. Refineries purchase the mine deliveries within the tick and sell fuel to funded market buyers. They leave no spare ore for advance refinery quotes during this campaign. No external replenishment supplies the inventories.

All four stages must produce and sell output and pay wages and electricity. Refineries also pay for ore. Cumulative extraction equals deposit depletion. Extracted ore equals remaining market ore plus measured refinery intake. Refined fuel and retained residue account for that intake. Each recovery receipt conserves its full mass.

A day-10 disk checkpoint continues independently to day 40 with matching deposits, stock, production, money, households, grid, contracts and business settlement. New refinery lot IDs can differ between independent continuations; retained element masses and receipt quantities must match. A separate uranium grid-reactor probe purchases the resulting fuel and measures generation against actual consumption, including a fuel shortage and empty-stock rejection.

Separate uranium and thorium voyage branches buy their produced drive feed with a full 15,000 kg main hydrogen load and purchase produced uranium for the ship's separate electrical reactor. Orbital delivery consumes actual launch resources and paid service capacity. Each catalog-evaluated fission ship completes a normal move to a 1,000 km parking orbit under ordinary contingency policy, consuming propellant, drive feed and electrical fuel. Reloading after departure preserves the voyage and resulting fuel state. Missing drive feed blocks refuelling.

On JDK 27, the final focused regression selection passes 216 tests across 41 engine, control and frontend suites with no failures, errors or skips. It includes all six radioactive mining checks, previous factory migrations, the other fuel campaigns, complete metallurgical conservation, physical catalog settlement, public AI, power, shipyards, trade propulsion and generic JavaFX controls. Generated production coverage and catalog audit reports now identify both generation-1 mine definitions. The full repository suite was not run.

## Limits

The campaign verifies finite paid ore-to-fuel supply and bounded voyages on a synthetic low-gravity body. The ship, design yard, terminal, solar installation, hydrogen and chemical launch fuel are explicit opening assets. Ship manufacture and hydrogen production are covered separately. This migration adds no radiation handling, enrichment, waste disposal, thorium grid-reactor capability or calibrated isotope physics. It does not establish profitable operation, economic balance or interstellar logistics. Higher sophistication and older-save migration remain outside this work.
