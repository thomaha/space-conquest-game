# Fluorspar, hydrogen fluoride and elemental fluorine

The subsequent [fluoride financing review](../economy/FluorideSupplyFinancing.md) verifies this chain over seven days and corrects quote quantities, oxygen procurement and application-defined working capital. Its campaign observations supersede the earlier verification limits below.

## Industrial routes and corrected balances

Implemented on 21 October 2026. Existing fluorite extraction and hydrogen fluoride production now supply cryolite through HF and alumina. Four further applications cover captured fertilizer FSA recovery, potassium fluoride preparation, elemental fluorine electrolysis and anhydrite conditioning. All recipes, research gates, installed charges, equipment, construction bills and process work are application data. Shared execution is unchanged.

The principal reaction is `CaF2 + H2SO4 -> 2 HF + CaSO4`. [Eurofluor](https://www.eurofluor.org/hf-production/) describes the acid-grade fluorspar and sulfuric acid route. [EPA's hydrogen fluoride process description](https://www.epa.gov/system/files/documents/2024-04/ap42_4thed_orig.pdf) distinguishes anhydrite from the acid product and describes externally heated kilns. These sources establish process context rather than universal input or energy coefficients.

The catalog uses approximate atomic weights and existing coarse water composition. On its 100-tonne fluorine-content basis:

| Route | Purchased inputs per reference batch | Principal outputs |
| --- | --- | --- |
| Primary HF | 205.263 t recovered fluorite and 270 t sulfuric acid | 105.263 t HF, 357.895 t anhydrite and 12.105 t retained excess-acid residue |
| FSA recovery | 126.316 t pure-equivalent captured FSA, 32 t water and 2 t net sulfuric acid makeup | 105.263 t HF, 52.632 t precipitated silica and 2.421 t retained residue |
| Elemental fluorine | 105.263 t HF, 0.2 t KF replacement and 0.1 t carbon-anode replacement | 100 t F2, 5.263 t hydrogen and 0.3 t retained cell residue |

`fluorite` remains the existing recovered CaF2 mineral proxy, not a claim that every tonne of mined rock is pure concentrate. Its 205.263 t pure equivalent corresponds to about 211.6 t of 97% concentrate before additional recovery losses. Raw mine-rock footprint depends on actual deposit grade. Finite extraction preserves actual assays and downstream recovery cannot manufacture missing fluorine. Separate acid-grade beneficiation is not introduced in this pass.

FSA recovery follows the aggregate balance `H2SiF6 + 2 H2O -> 6 HF + SiO2`. Recovering 100 t F therefore yields approximately 52.6 t silica rather than 26 t and needs about 126.3 t pure FSA before losses. Aqueous FSA solution has additional carrier water; the traded game commodity remains a pure-equivalent reference. The 32 t process-water input accommodates the existing water assay and all excess elements remain in residue.

[BUSS ChemTech's FSA-to-AHF process](https://www.buss-ct.com/wp-content/uploads/2024/06/BCT_FactSheet_07_FL_AHF_fromFSA.pdf) provides industrial context for the alternative route. The existing wet phosphoric acid application already captures a finite `fluorosilicic_acid` stream. Recovery consumes that stock; it neither creates free FSA nor repeats the phosphate mine footprint as a second mine. `precipitated_silica` is a separate commodity. Particle morphology and premium tire-reinforcement suitability are not inferred from elemental purity and automatic downstream rubber substitution is not implemented.

## Cryolite and the opening supply chain

The reference cryolite batch now consumes 1,142.857 kg HF, 1,142.857 kg caustic soda and 485.714 kg alumina to make 2,000 kg cryolite. It returns about 770.465 kg water and retains about 0.963 kg hydrogen-equivalent process residue. Small differences from ideal molecular water quantities reflect the existing water commodity's 11% H and 89% O convention; no elements are deleted.

This removes refined aluminum metal and rare-earth fluoride feed from the recipe. Alumina comes from the existing Bayer chain, so primary cryolite supply no longer requires its own finished aluminum output. Cryolite remains a fluoride salt; HF, fluoride-equivalent feed and F2 are separate commodities with separate permitted inputs.

The Contemporary Terran opening supplier mapping now selects `hydrogen_fluoride_production` and `fluorite_extraction`. The old rare-earth fluoride recovery plant is no longer installed to feed cryolite. The existing optional recovery application and its finite residue remain available elsewhere rather than being renamed as a fluorspar process. The modeled `fluoride_equivalent` output is an accounting abstraction for recovered fluorine content, not a claim that the feedstock is a conventional commercial fluorine source. EPA describes recovered fluorosilicic acid from wet-process phosphate fertilizer production as a captured byproduct route; it does not validate this specific rare-earth-fluoride split ([EPA supply-chain profile](https://www.epa.gov/system/files/documents/2023-03/Fluorosilicic%20Acid%20Supply%20Chain%20Profile.pdf)).

The special 30-day cryolite bootstrap reserve is removed. The ordinary supplier plan now provides its normal finite two-day cryolite input buffer along with HF, acid and mineral supplier inputs. Existing treasury funds the added suppliers and market working cash; no recurring stock or money grant is added. Optional FSA recovery and elemental gas electrolysis are not granted at this start. See [starting conditions](../world/StartingConditions.md) for future area, geology, race and randomness requirements.

## Circulation, energy and usable byproducts

FSA recovery captures a 400 t sulfuric acid dehydration charge in its size-one installation bill and consumes 2 t net makeup per operating batch. The charge is distinct from gross circulation or net consumption. Its internal reconcentration is an aggregate process abstraction rather than a separately simulated acid loop. Makeup and water losses remain in a retained residue; no acid is regenerated without represented work.

Elemental gas electrolysis captures 10 t KF, 5 t HF, 2 t carbon anodes and 5 t nickel in its size-one construction bill in addition to normal machinery and structure. KF and anode makeup are physical operating inputs. The new potassium fluoride application consumes potassium chloride-equivalent `potash` and HF and retains HCl and residual reagents. The existing potash composition is approximate; balanced assays retain the difference rather than asserting an exact pure KCl molecular grade.

The elemental reaction is `2 HF -> F2 + H2`. Carbon anodes and steel cathodes are described in this [European Patent Office process document](https://data.epo.org/publication-server/rest/v1.2/patents/EP0565330NWA1/document.pdf). The supplied description reverses the usual carbon-electrode role. Gas segregation, drying, passivation, corrosion and plant safety systems remain aggregate equipment capabilities rather than a detailed hazard simulation. This adds no uranium isotope-processing mechanics or new nuclear-fuel shortcut.

Provisional electrical ratings are 175 MWh per primary HF batch, 175 MWh for FSA recovery and 2,000 MWh additional for F2 electrolysis. KF preparation uses 50 MWh per 100 t KF. Cryolite retains its 10 MWh per 2 t batch. These are game calibrations, not verified all-in energy inventories. External kiln fuel and detailed heat recovery are not separate flows in this implementation.

Anhydrite is not automatically credited as construction-grade gypsum. A separate paid conditioning application consumes 100 t anhydrite, 27 t water and 1 t hydrated lime to produce a 126 t gypsum proxy and retain 2 t residue using 10 MWh. Actual contamination affects output and stays in the residue. Detailed product certification is outside the current model. Uncommitted byproducts do not earn speculative quote revenue or force a factory to run merely to fill waste stock.

Every application owns size-one equipment and materials. Sizes 1 through 10 continue to use the shared `1.9^(size - 1)` policy for capacity, equipment, construction materials, installed charges and work. Actual purchases, local inventory, paid energy, staffing, storage and research still constrain operation.

## Focused verification and remaining limits

Six checks pass across `FluorineIndustryTest`, `AluminumSiliconIndustryTest` and `OpeningSteelIndustryTest`. They cover six fluoride processing applications, current catalog validation, actual input and energy debits, elemental conservation across sold and retained custody, low-grade mineral recovery, missing FSA, absent acid, zero working cash, research and energy gating, size-scaled bills and funded finite opening suppliers. The aluminum fixture now declares production demand and the new HF prerequisites explicitly. Engine, control and frontend compile.

Run with JDK 27: `mvn -pl frontend -am -Dtest=FluorineIndustryTest,AluminumSiliconIndustryTest,OpeningSteelIndustryTest -Dsurefire.failIfNoSpecifiedTests=false test`.

No seven-day audit, full repository suite or longer simulation was run for this change. The preceding [copper and demand review](../economy/CopperAndDemandReview.md) used the former fluoride supply chain; its prices are historical rather than predictions for this implementation. Revised market prices, sustained operating cash, oxygen costs and matched household supplier capacity still need the next economic check. This pass does not recalibrate the common application reserve caps or claim long-term profitability.
