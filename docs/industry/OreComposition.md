# Ore composition

## Deposit assays

Each deposit carries an immutable elemental mass-percent assay. Percentages must be finite, positive and sum to 100. Grade is independent of extraction speed. Discovery, finite depletion and current-format saves retain the assay.

Material data can declare alternative deposit assays. Copper currently provides provisional 0.5%, 1%, 5% and 25% Cu choices, with the remaining reference constituents scaled to preserve total mass. Geological generation selects deterministically from those choices. These are game geology assumptions rather than universal deposit frequencies. Opening-industry deposits explicitly retain the 1% reference assay.

Source constructors without an explicit assay use the material's reference composition. Older development saves do not require migration.

## Physical inventory and transport

OreLot retains commodity identity, origin, kilograms and assay. OreInventory stores immutable lots alongside the existing bulk quantity views in MarketOrder, ShipInstance and IndustryAccount. Untracked quantities explicitly mean reference-composition stock; custom assays must always arrive as lots. Inventory validation rejects tracked quantities exceeding their physical bulk mass.

Mixing and withdrawals use actual mass. Three tonnes at 1% Cu plus one tonne at 25% Cu contain 280 kg copper in four tonnes, a 7% blend. A 250 kg withdrawal contains 17.5 kg copper. Remaining stock retains the same blended grade. Different origins remain in the inventory; repeated receipts from one origin are coalesced by mass and composition.

Industrial and ship mining retain deposit assays. Market purchases and deliveries, surface and orbital cargo loading, automatic trade routes, partial cargo sales and retirement salvage transfer the corresponding composition. Ordinary ship updates, travel, repair, refits, ownership changes and market repricing preserve lots. Local storage, actual cargo mass, buyer funding, purchase costs and tariffs remain authoritative.

## Application-defined processing

AssayProcess defines the feedstock, elemental routing into product streams and retained residue in the technological application. Fixed reagent contributions come from the balanced reference recipe. Changing the feedstock assay changes product stream masses and compositions while conserving every element. Undeclared feedstock elements remain in residue.

Copper flotation, smelting, electro-refining and scrap refining declare these rules in both their default and generation recipes. Reference yields remain unchanged. Processing the same ore bulk at 25% rather than 1% Cu contains 25 times the recoverable copper under the declared 97%, 99% and 99% stage recoveries. Each stage still has its own bulk throughput, work, electricity and staffing limits; additional concentrate does not grant free downstream plant capacity.

Ironmaking, DRI, BOF, EAF, pure-iron refining and finishing now use the optional BalancedAssay policy. It supports multiple charged feed assays, composition-based consumable quantities and specified product grades. Nonconforming material remains in residue. Quotes and settlement use the same dynamic source bill. See [Steelmaking routes](IntegratedSteelmaking.md#assay-dependent-recovery) for the application-owned factors and their calibration limits.

Existing RefineryProcess applications also read the actual purchased blend for recovery, reagent accounting and retained elemental tailings. Other fixed recipes reject incompatible input compositions until their applications declare suitable recovery rules. Work previews report that blocker. Nonstandard direct geological inputs can only use unchanged bulk extraction unless a compatible process is defined.

Bayer alumina refining, aluminum electrolysis, aluminum scrap remelting, metallurgical silicon and polysilicon purification now use generic refinery recovery. The ore and intermediate assays determine output, contaminants remain in finite owned residue and MG-Si is a separate commodity from electronic-grade silicon. Installed chemical charges and consumed makeup are distinct application-defined bills. See [Aluminum industry](AluminumIndustry.md) and [Silicon industry](SiliconIndustry.md).

Elemental accounting does not yet model mineral phases, oxidation states, detailed mineral-based reagent optimisation or atmospheric oxygen concentration. Named slag and exhaust commodities are nominal process streams whose retained assays can vary. Fixed consumers cannot silently turn these streams into reference-composition products.

## Prices and diagnostics

Market pricing scales the existing local commodity baseline by recoverable-content value relative to the reference assay. Recovery paths come from AssayProcess routing and the baseline RefineryProcess profile. Actual local product prices value recovered metals, including declared valuable secondary products. Unsupported or retained elements do not gain invented sale value. Applications without recovery definitions retain reference pricing.

The existing supply and demand adjustment still applies. A hub's posted price describes its physical blended stock. Incoming cargo is quoted for its own assay, with the same grade used for settlement and the subsequent blend price. Automatic route selection, sizing and profit estimates use the incoming grade too.

These are grade premiums within the existing game price model, not a completed net-smelter-return model. Absolute base prices, treatment charges, energy ratings and long-term industrial profitability still need economic calibration. Ordinary processing and transport costs remain paid physical operations.

The planet Industries page's Local commodities table displays market composition and credits/kg beside local stock and recorded flows. Factory-held stock remains separately counted; remote and orbital stock does not become local supply.

## Focused verification

OreAssayTest checks validation, weighted mixing, discovery, depletion and persistence. OreHandlingTest checks partial withdrawals, grade and secondary-metal valuation, every element across copper processing at four grades, paid automatic mining and flotation and retained unsold stock. The focused logistics route check verifies loaded and delivered assay mass and grade-based payment. AssayedCargoCommandTest checks paid loading, remote-sale rejection, reload, partial sale, retained stock and conserved money. CopperIndustryScaleTest and ShipScrapRecoveryTest retain reference-route and hardware recovery checks.

Eleven focused checks passed across these selections. No full suite or long simulation audit was run. A cargo fixture initially requested more than its hold capacity and was corrected before its focused rerun.
