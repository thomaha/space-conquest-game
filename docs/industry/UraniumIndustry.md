# Uranium recovery and abstract fuel preparation

Implemented reference scope on 19 October 2026: two recalibrated applications and four new applications separate conventional extraction, uranium-bearing fluid extraction, yellowcake recovery, collected-water treatment and an abstract usable-fuel service. Shared execution is unchanged. These are provisional game balances rather than plant designs or operating instructions.

## Product basis and corrections

Natural uranium and yellowcake are different mass bases. With the rounded elemental masses used here, U3O8 contains 714/842 uranium by mass: **100 t contained U corresponds to 117.927 t U3O8 equivalent**. Commercial yellowcake can contain other uranium compounds and moisture. The separate `uranium_yellowcake` commodity represents concentrate rather than refined uranium metal or finished reactor assemblies.

The [NRC recovery overview](https://www.nrc.gov/materials/uranium-recovery/extraction-methods) distinguishes conventional milling and in-situ recovery. Its [comparison of methods](https://www.nrc.gov/materials/uranium-recovery/extraction-methods/comparison) includes conventional tailings management and ISR groundwater restoration. An ISR route avoids excavating the ore body but does not imply zero waste, perfect fluid recovery or automatically acceptable reinjection quality. Pumped throughput also differs from net freshwater consumption. Tailings containment methods depend on the site rather than universally requiring permanent underwater storage.

The [IAEA fuel-cycle overview](https://www.iaea.org/sites/default/files/19/02/the-nuclear-fuel-cycle.pdf) separates recovery from downstream fuel manufacture. Some reactor types use natural uranium, so enrichment is not a universal requirement. National authorities regulate recovery facilities; IAEA safeguards and guidance are not a substitute for national operating regulation. Global production shares, a fixed reactor operating lifetime per batch and a universal downstream mass split are not game parameters.

## Application-owned reference balances

Each row is one size-one application batch. Quantities are illustrative, paid game references with elemental conservation. They are not calibrated reagent prescriptions, extraction conditions or aquifer models.

| Application | Inputs | Outputs | Electricity |
| --- | --- | --- | ---: |
| `uranium_ore_mining` | Finite discovered local ore deposit | 50,000 t bulk ore | 500 MWh |
| `uranium_groundwater_extraction` | Finite discovered local fluid deposit | 1,250,000 t uranium-bearing fluid | 100 MWh |
| `uranium_refining` | 50,000 t ore, 2,500 t acid, 120 t oxygen and 60,000 t water | 117.927 t yellowcake, 57,000 t collected water and 55,502.073 t retained residue | 1,000 MWh |
| `uranium_in_situ_recovery` | 1,250,000 t uranium-bearing fluid, 2,000 t acid and 100 t oxygen | 117.927 t yellowcake, 1,200,000 t collected water and 51,982.073 t retained fluid/sludge | 400 MWh |
| `uranium_process_water_treatment` | 10,000 t collected water and 20 t hydrated lime | 9,900 t water reference and 120 t retained treatment residue | 20 MWh |
| `uranium_fuel_preparation` | 117.927 t yellowcake | 100 t abstract usable-fuel inventory and 17.927 t retained oxygen-bearing material | 250 MWh |

Ore has a nominal **0.25% elemental U** assay, replacing the old 60% U bulk-ore reference. The fluid has a nominal **0.01% elemental U** assay. Either reference feed contains 125 t U, of which 100 t enters yellowcake and 25 t remains in residue. The conventional reference also retains its 5 t trace thorium. Actual lower-grade lots lower conforming yellowcake yield; host elements remain conserved. No isotope or radiological-dose calculation follows from an elemental U or Th entry.

Collected water is a separate intermediate. Treatment costs additional power and material, retains a physical waste stream and does not recreate uranium-bearing groundwater. Its purified-water output is an aggregate game grade, not certification of release or reinjection quality. Repeated pumping, aquifer restoration, resins, detailed contaminants, waste-storage capacity, transport classification and radiological containment remain unresolved. In particular, the ISR retained output is largely liquid and must not be described as excavated mine tailings.

## Fuel use and automatic local operation

Existing grid and ship fuel consumers retain the `refined_uranium` ID, now named **Prepared uranium fuel (game abstraction)**. It is contained-U bookkeeping inventory accepted by existing game reactors. The new application is an abstract industrial service with deliberately provisional energy and work. Its one-to-one contained-U accounting does not represent a real enrichment yield or specify fuel fabrication. There are no isotope-separation recipes, enrichment parameters or operational conversion instructions.

Factories automatically procure local feed and power. Neither remote stocks nor ordinary water substitute for the required resource. Earth has undiscovered finite ore and uranium-bearing fluid deposits. The Contemporary opening supplier map now follows `refined_uranium` through fuel preparation, yellowcake recovery and ore extraction. It does not assume an ISR resource on every uranium-bearing body.

All six applications own their process and size-one construction requirements, typed machine-tool quantities, research requirements and work. Shared sizes 1 to 10 apply `1.9^(size - 1)` to capacity, equipment, construction materials and work. No named uranium execution branch or manual batch order was added.

## Verification and remaining work

`UraniumIndustryTest` checks catalog validation, output receipts, elemental conservation, paid energy and inputs, common size scaling, lean feed recovery, trace-thorium retention, physical yellowcake-to-fuel transfer, water-treatment losses and finite local extraction. Historical nuclear-fuel and radioactive-mining reports describe the superseded direct ore-to-fuel chain; their long campaign results do not validate this replacement. No broad suite or long simulation was run. Earlier broader regression failures remain unresolved.

Fuel consumption and reactor performance still use existing game values and have not been recalibrated against this industrial batch. Waste custody, environmental restoration, resin replacement and end-of-life fuel management remain future work.
