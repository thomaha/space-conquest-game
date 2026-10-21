# Beryllium metal and recovery

Implemented reference scope on 19 October 2026: fifteen new applications and two recalibrated applications replace the rich-beryl/direct-metal shortcut with bulk bertrandite leaching, hydroxide precipitation, fluoride preparation, paid reagent recovery, magnesium reduction and powder consolidation. Structural parts, copper-beryllium alloy and finite segregated recycling provide separate downstream paths. Shared execution is unchanged; process quantities and capabilities belong to application data.

## Reference basis and corrected quantities

The [USGS material-flow study](https://pubs.usgs.gov/circ/c1196p/c1196p.pdf) describes hydroxide conversion, fluoride reduction, pebble separation, casting and powder preparation. The [EPA primary-beryllium process document](https://nepis.epa.gov/Exe/ZyPURL.cgi?Dockey=P100NCS7.TXT) describes ammonium-fluoride process flows and hydroxide recovery. These support the route distinctions. Reference quantities, losses, electricity and equipment remain provisional game calibration rather than a validated plant design. Current global production shares are not fixed simulation rules.

Using rounded atomic masses Be = 9, Mg = 24 and F = 19:

- 100 t contained Be requires 477.778 t dry Be(OH)2. The supplied 420 t contains only 87.907 t Be; wet cake would contain still less per tonne.
- The corresponding ideal BeF2 mass is 522.222 t.
- Ideal reduction consumes 266.667 t Mg and produces 688.889 t MgF2 per 100 t Be reduced.
- `Be(OH)2 + 2 NH4HF2 -> (NH4)2BeF4 + 2 H2O` requires 1,266.667 t gross ammonium bifluoride per 100 t Be converted.
- Decomposition returns 822.222 t NH4F per 100 t Be in the intermediate before capture losses. It does not return all fluoride: two fluorine atoms per Be leave in BeF2 and ultimately MgF2.

These distinguish circulating reagent, fresh makeup, compound mass and contained metal. Reagent capture cannot supply new fluorine without an additional physical input. All actual elements not captured in conforming products remain in assayed residue.

## Bulk ore and hydroxide

`beryllium_ore` now represents bulk bertrandite-bearing rock with **0.35% Be**, 2% Al, 2% Fe, 30% Si and balancing oxygen. A lean deposit option contains 0.175% Be. The former 5% Be beryl reference is replaced; separate beryl processing and mineral-phase chemistry remain future work. Earth has discoverable finite ore rather than a free opening stock grant.

| Application | Feed | Products | Electricity |
| --- | --- | --- | ---: |
| `beryllium_ore_extraction` | Finite discovered local deposit | 500 t actual ore | 20 MWh |
| `bertrandite_acid_leaching` | 35,000 t ore, 1,350 t sulfuric acid, 150 t ammonia and 10,000 t water | 1,400 t sulfate intermediate containing 120 t Be, 9,000 t settled process water and 36,100 t retained wet tailings | 150 MWh |
| `beryllium_hydroxide_precipitation` | 1,400 t sulfate, 1,100 t caustic soda and 200 t water | 549.444 t hydroxide containing 115 t Be, 1,814.444 t sodium sulfate and 336.111 t residue | 50 MWh |
| `beryllium_process_water_recovery` | 9,000 t process water | 8,910 t purified-water reference and 90 t residue | 90 MWh |

The ore contains **122.5 t Be**, allowing physical losses before a 100 t consolidated-metal output. Overall reference recovery is approximately 81.63%. A 30,000 t charge at 0.35% would contain only 105 t before any losses. Lean feed reduces sulfate and later product availability; aluminum and silicon remain in residue instead of appearing as free refined co-products.

Ammonia is an impurity-cleanup allowance. A separate caustic precipitation bill replaces the implication that 120–180 t ammonia/water alone completes the entire hydroxide process. Sulfate, hydroxide and sodium sulfate are stoichiometric-equivalent intermediates; detailed aqueous speciation, solvent extraction, impurity selectivity and neutralization heat remain unresolved. The wet tailings figure includes purchased chemicals and retained water, so it cannot be compared directly with an ore-only dry-tailings estimate.

## Fluoride conversion and paid regeneration

| Application | Feed | Products | Electricity |
| --- | --- | --- | ---: |
| `ammonium_bifluoride_synthesis` | 447.368 t ammonia and 1,052.632 t HF | 1,500 t ammonium bifluoride | 150 MWh |
| `beryllium_fluoride_conversion` | 549.444 t hydroxide, 1,418.667 t bifluoride and 200 t water | 1,505.778 t ammonium tetrafluoroberyllate containing 112 t Be, 448 t condensate and 214.333 t residue | 150 MWh |
| `beryllium_fluoride_calcination` | 1,505.778 t intermediate salt | 574.444 t BeF2 containing 110 t Be, 902.471 t captured NH4F and 28.862 t residue | 300 MWh |
| `ammonium_bifluoride_regeneration` | 902.471 t captured NH4F and 487.822 t fresh HF | 1,362.487 t bifluoride and 27.806 t residue | 100 MWh |

Calcination captures 98% of the theoretical ammonium fluoride and regeneration retains 98% of its theoretical product. Regenerated bifluoride falls **56.179 t short** of the 1,418.667 t gross conversion charge. That shortfall needs new reagent, alongside the regeneration plant's fresh HF. The existing fluorite/sulfuric-acid supplier physically produces HF. Initial operation must supply a complete gross charge before any returned reagent becomes available.

Captured NH4F, regenerated bifluoride and returned gas are owned stock that must be processed, transported if necessary and purchased through normal local settlement. There is no free internal loop, automatic replacement of all fluoride or assumption that all MgF2 is regenerated. Condensate remains a separate material rather than a free grant of purified water.

## Metal reduction and consolidation

`beryllium_refining` now consumes **574.444 t BeF2, 300 t magnesium and 1 t argon**, using **1,200 MWh**. It produces **105 t Be pebbles, 757.778 t MgF2, 6.667 t returned magnesium, 0.99 t returned argon and 5.010 t retained residue**. All 110 t contained Be is accounted for between pebbles and residue. The magnesium bill covers reduction plus a physical excess; returned magnesium is not newly created metal.

The [USGS process description](https://pubs.usgs.gov/circ/c1196p/c1196p.pdf) describes a cooled mixed cake followed by crushing, leaching and separation. The application represents those aggregate steps rather than relying on the supplied simple molten-density split. Actual reduction temperature, kinetics and heat partition are not certified by its electrical allowance.

| Application | Feed | Products | Electricity |
| --- | --- | --- | ---: |
| `graphite_press_tooling_manufacture` | 10.5 t carbon | 10 t tooling and 0.5 t residue | 20 MWh |
| `beryllium_vacuum_casting` | 105 t pebbles, 1 t argon and 0.5 t tooling wear | 103 t ingots, 2 t sorted Be scrap, 0.99 t argon and 0.510 t residue | 200 MWh |
| `beryllium_powder_milling` | 103 t ingots and 1 t argon | 102 t powder, 1 t sorted Be scrap, 0.99 t argon and 0.010 t residue | 150 MWh |
| `beryllium_vacuum_hot_pressing` | 102 t powder, 1 t argon and 1 t tooling wear | 100 t consolidated metal, 2 t sorted Be scrap, 0.99 t argon and 1.010 t residue | 200 MWh |

Casting and pressing each declare **50 t graphite tooling** in their size-one construction bill, in addition to installed machinery. Tooling wear and gas makeup remain paid operational inputs. Milling represents enclosed machining/chipping and grinding, consistent with the material-flow reference; the implementation does not assert that gas atomization is necessary.

Leaching, precipitation, fluoride conversion, calcination, reduction, casting, milling and pressing together use **2,400 MWh** per nominal 100 t consolidated metal. This excludes upstream chemical, magnesium, gas and tooling suppliers, reagent regeneration, paid water polishing and ore extraction. Seventy reference mine batches add 1,400 MWh. The 2,400 MWh core figure is not a complete mine-to-product footprint.

## Physical demand and finite recovery

`beryllium_structural_manufacturing` turns 100 t consolidated Be into 98 t structural/optical-support parts and 2 t sorted scrap at 100 MWh. It does not certify a completed optical mirror or a nuclear component. `copper_beryllium_alloying` consumes 98 t copper and 2 t Be to make 100 t alloy at 100 MWh. The existing pure Be commodity is now the consolidated-metal output rather than direct ore reduction.

Public infrastructure buys small quantities of both products. Finite retirement recovers 80% of structural parts into pure Be scrap and 85% of alloy into copper-beryllium scrap. Process offcuts also enter the corresponding sorted stream.

`beryllium_scrap_remelting` uses 105 t pure scrap and 1 t argon to recover 100 t metal and 0.99 t argon, retaining 5.010 t residue at 200 MWh. `copper_beryllium_remelting` uses 105 t matching alloy scrap to recover 100 t alloy and retain 5 t residue at 70 MWh. The alloy still contains 2% Be; it does not produce pure beryllium. Incompatible or mixed assays are rejected by shared fixed-recipe checks.

## Limits and focused verification

Every affected application owns its size-one equipment, construction materials, work and supporting research. Shared sizes 1 to 10 apply `1.9^(size - 1)` to production and capital. Factories operate automatically against selected-body supply, finite discovered deposits, actual power and paid inputs. No manual batch controls were added.

Detailed heat balances, plant atmosphere control, dust capture, exposure, ventilation, chemical treatment and waste disposal are not simulated. Installed machinery and argon bills do not certify containment or occupational controls. BeO ceramics, beryl treatment, oxide/slag chemical recovery, detailed Cu-Be master-alloy production, opening districts, reserve caps and sustained economic calibration remain future work. Older development saves are not migrated.

`BerylliumIndustryTest` passed four focused checks across all seventeen affected applications. They verify catalog validity, paid reference production, elemental conservation, actual lean ore, finite local deposits, missing reagents/power, magnesium limits, gross versus regenerated reagent, required fresh HF, actual intermediate-lot transfers through consolidation, installed tooling, shared sizing, finite public recovery and segregated alloy recycling. Intermediate-transfer fixtures purchase full argon charges separately; returned gas is not mistaken for a complete next charge.

Command: `mvn -q -pl engine -Dtest=BerylliumIndustryTest test` on JDK 27. No full suite or long simulation was run. The fourteen broader failures previously recorded in [Lithium industry](LithiumIndustry.md) were not rerun and remain unresolved.
