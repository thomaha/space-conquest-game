# Copper, aluminum and silicon factory development

## Current scope

The former single-step copper, aluminum and silicon migrations have now been superseded by separate process chains. Current process quantities, elemental balances, supplier requirements, installed charges and assumptions are documented in [Copper industry](CopperIndustry.md), [Aluminum industry](AluminumIndustry.md) and [Silicon industry](SiliconIndustry.md).

| Production stage | Size-one reference output/day | Operators | Installed metalworking equipment |
| --- | --- | --- | --- |
| Copper electro-refining | 100 t refined copper | 1,000 | 5,000 t |
| Bayer alumina refining | 200 t alumina plus recovered water | 1,000 | 10,000 t |
| Aluminum electrolysis | 100 t refined aluminum | 1,000 | 20,000 t |
| Aluminum scrap remelting | 100 t refined aluminum | 1,000 | 5,000 t |
| Metallurgical silicon smelting | 100 t MG-Si equivalent | 1,000 | 15,000 t |
| Polysilicon purification | 100 t electronic-grade silicon | 1,000 | 20,000 t |

All factory-specific requirements belong to researchable technological applications. Engine, control and frontend consume shared development and recovery capabilities. Applications retain finite inputs, paid procurement, electricity, machinery, research and local supply requirements. No manual factory production or supply-contract orders are required.

## Construction and sizes

Generation 1 declares each plant's complete size-one construction materials and machinery. Size levels 1–10 use the common `1.9^(size - 1)` multiplier for production capacity, installation quantities, materials and work. Higher sophistication is separate. Machinery is purchased for installation rather than consumed again in ordinary batches.

The aluminum and silicon stages declare 10,000 t structural steel, 200 t aluminum, 100 t copper and 5 t electronic-grade silicon at size one. Hall–Héroult additionally installs 20 t cryolite-equivalent bath charge. Polysilicon purification additionally installs 200 t HCl equivalent and 1 t hydrogen. Installed charges are separate from daily makeup consumption. Detailed supplier and construction-team bills remain in application data.

Opening records can pool parallel production units. Each pooled unit receives its own size-scaled machinery and structural capacity; expansion charges the corresponding material and work difference. Scenario commissioning is an explicit initial asset endowment and does not replenish loose market goods during play.

## Local supply and retained materials

Ore and intermediate assays survive mining, storage, transport and processing. Generic recovery calculates products from actual elements and retains every represented loss. Refineries hold residue in finite owned lots. Returned water, carbon, gases and market products retain physical quantities. Missing chemicals or electrical work reduce actual production rather than providing free material.

The Contemporary Terran opening profile provisions the copper, aluminum and silicon chains through declared local supplier pools, power, finite deposits and startup buffers. Cryolite and biomass have finite 30-day startup reserves. Existing silicon consumers require the electronic-grade commodity; accepting MG-Si in appropriate industrial recipes remains future application tuning.

## Focused verification and limits

The current aluminum/silicon change used one focused AluminumSiliconIndustryTest check covering 15 applications, all represented elements, reference output, actual residues, size-10 bills, changed assays, paid partial production and the generated opening district. It passed in 0.681 seconds after correcting fractional recovery serialization in the data-generation script. No full suite or long simulation ran.

Earlier migration test totals and long campaign probes are historical evidence rather than validation of the new process quantities. Energy, chemical makeup, exact mineral chemistry and long-term economic balance remain provisional. Older development saves are not migrated.
