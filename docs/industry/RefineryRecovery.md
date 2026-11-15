# Composition-aware refinery recovery

Production applications can declare processes whose outputs depend on the elemental assay of the material actually consumed. `RefineryProcess` applies application-owned recovery fractions, reagents, work and operating conditions. `AssayProcess` routes the elements in one or more inputs into declared products and residue. Both use shared production, inventory, power and settlement code; neither names a specific factory in runtime behavior.

## Application-defined process data

Each application owns its feedstocks, products, recovery or routing rules, reagents, work, electricity and retained-residue capacity. The shared executor measures incoming elements, limits product recovery to the available elements and retains every unrouted element in residue. It scales inputs, products, residue, work and power together for partial batches.

The polyethylene recycler is one current `RefineryProcess` example. Its reference batch consumes 100,000 kg of polyethylene scrap and 2,000 kg of purified water. It produces 90,000 kg of recycled polyethylene and 2,000 kg of water vapor while retaining 10,000 kg of reference residue. The declared process uses 50,000 kWh. A feed containing 2% iron reduces conforming recycled-polyethylene output to 88,200 kg; the 2,000 kg iron remains in residue. These quantities describe the game application, not a calibrated industrial plant.

`rare_earth_refining` is currently an `AssayProcess`, not a rare-earth ore refinery. It blends 30,000 kg refined lanthanum, 30,000 kg refined cerium and 20,000 kg refined neodymium into 80,000 kg of mixed rare-earth feedstock. Off-grade inputs change the output quantity and composition and preserve nonconforming elements in the declared residue stream. Its chain and downstream consumers are documented in [Rare-earth separation and yttrium](RareEarthIndustry.md).

## Retained residue and reprocessing

`RefineryState` stores immutable residue lots with their remaining elemental quantities and a latest process receipt. Receipts include actual intake, purchased inputs, product quantities, residue and the application used. These records persist through current-format save/load and ownership changes. The history is bounded to the latest receipt rather than an accumulating transaction log.

Where a process supports residue reprocessing, the refinery can select an actual retained lot. Reprocessing uses that lot's remaining assay and buys only the declared reagents; it does not purchase fresh feedstock for the selected lot. Work, electricity, cash, reagent availability and application-defined storage constrain production. A depleted selected source blocks production until a valid source is selected. Residue capacity and recovery rules remain application data.

## Inventory and settlement

Untracked bulk stock uses the material's reference composition. `OreInventory` can also retain assayed lots from deposits, mining, cargo, marketplace transfer and recycling. The actual blended assay is supplied to assay-aware processes and follows stock through partial withdrawals, transport, sales and saves. Applications without compatible assay-processing data reject incompatible custom inputs instead of treating them as reference-grade material. See [Ore composition](OreComposition.md) for inventory and pricing behavior.

Production uses the shared work-capacity and finite-grid-energy model. Input purchases and electricity must fit available funding. Monetary electricity payments reach generators through ordinary settlement. Products enter factory inventory and move to local market stock only through funded transfer. Unsold products remain stock, and residue remains a separate facility-held inventory.

## Current scope and calibration

The simulation conserves elemental mass; it does not represent molecules, mineral phases or detailed reaction kinetics. Declared application recoveries and reference assays are game data and may be provisional. Refinery quantities, work, equipment prices and research costs need calibration against specified feeds and processes before they can support claims about real-world plant economics.

Separate elemental products or new end uses require material definitions, application routes and consumers. A residue may contain valuable elements without those elements becoming saleable automatically. It must be processed by a declared recovery route, and unsupported or retained elements do not gain invented market value.

## Verification

`RefineryProcessTest` uses the active polyethylene recycler to check elemental and mass conservation, contaminant retention in tailings, paid production and current-format save/load. `RareEarthIndustryTest` checks that off-grade lanthanide inputs change output quantity and composition while conserving elements. `RefineryLifecycleTest` follows funded research through saved-tailings reprocessing and checks queued ownership and source validation. `RefineryRecoveryCardTest` checks snapshot rendering, command staging and stale-selection protection.

Scoped verification previously passed 171 tests across 30 engine, control and frontend suites. The latest focused run passed the refinery, iron-assay and rare-earth industry selections. The full repository suite and campaign balance audit remain deferred.
