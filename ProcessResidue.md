# Retained production residue

## Corrected accounting

Five application recipes now declare recovery profiles using the existing generic refinery mechanism. Purchased inputs, saleable product quantities, product compositions, equipment, work and electricity remain unchanged. Previously unrecorded process remainders become facility-owned elemental residue rather than disappearing.

| Application | Baseline inputs | Saleable product | Retained residue |
| --- | --- | --- | --- |
| `synthesis_boron_nitride` | 2,500 kg boron ore and 500 kg nitrogen | 1,000 kg crystalline boron nitride | 2,000 kg: 25 kg boron, 300 kg sodium, 1,375 kg oxygen and 300 kg hydrogen |
| `graphite_purification` | 1,000 kg carbon | 990 kg isotopic graphite | 10 kg carbon |
| `graphene_fabrication` | 1,000 kg carbon | 990 kg graphene | 10 kg carbon |
| `nanotube_fabrication` | 1,000 kg carbon | 990 kg carbon nanotubes | 10 kg carbon |
| `rp1_refining` | 1,000 kg hydrocarbons | 850 kg RP-1 | 150 kg: 127.5 kg carbon and 22.5 kg hydrogen |

Boron nitride retains the catalog's provisional 50% boron and 50% nitrogen product composition. Nitrogen is an application-defined purchased reagent. Its baseline quantity limits the 525 kg of available boron to 500 kg in the saleable product. The remaining boron and every other ore constituent stay in residue. This correction accounts for the entire input mass and does not claim calibrated chemistry.

The three carbon processes declare 99% recovery and RP-1 declares 85% recovery. RP-1's generation-1 recipe and its default recipe both contain the recovery definition. Existing shared sizes and machinery requirements remain authoritative.

## Storage and execution

Each application declares 100,000 kg of residue storage per effective equipment line, consistent with the existing refinery convention. Generic recovery scales actual purchased inputs, products, elemental residue, work and electricity together. Insufficient nitrogen, feedstock, electricity or money prevents unsupported output. Full residue storage stops processing before inputs are bought. The existing generic refinery controls can select stored residue for reprocessing according to its retained assay.

Residue stays in `IndustryAccount.refineryState`; it is not delivered to the marketplace as saleable product. Current-format saves preserve its lot identities, elemental quantities and latest receipt. Independently continued simulations create distinct new lot IDs, so replay checks compare actual retained elements and receipt quantities as well as financial and product accounts.

No new material identity, saved field or factory-specific runtime branch was added. Radioactive and rare-earth refinery recovery continues through the same mechanism. These declarations do not add waste disposal, transport, storage construction or handling costs. Storage quantities remain provisional balancing data.

## Verification

`MetalApplicationDataTest` runs its complete metallurgical elemental-conservation check without exclusions. It now collects all mismatches in one assertion group so one application cannot hide a second failure. Assertions still require equality for every declared element, including retained residue.

`ProcessResidueTest` verifies unchanged yields and elemental conservation for all five applications. Paid boron-nitride production buys real ore and nitrogen, uses a half-batch electricity budget, delivers the product and retains the measured residue. A disk checkpoint preserves that inventory before the remaining ingredients are processed. Exhausted ingredients, missing nitrogen and full residue storage produce no output and consume no process electricity or inputs.

The existing fuel campaign now compares retained RP-1 elements and receipt quantities across independent checkpoint replay while preserving its stock, monetary, payroll, grid, settlement and voyage checks. No conservation assertion was weakened.

On JDK 27, the final regression selection passes 204 tests across 39 engine, control and frontend suites with no failures, errors or skips. It includes every method in the metallurgical conservation suite, the new residue checks, physical catalog settlement, previous factory migrations, both fuel campaigns, trade propulsion, power, public AI, shipyards and generic JavaFX controls. Generated production coverage and catalog audit reports were refreshed. The full repository suite was not run.
