# Borates, elemental boron and recovery

Implemented reference scope on 19 October 2026: thirteen new applications and three recalibrated applications separate colemanite ore, boric acid, borax, oxide, crude reduction cake, industrial amorphous powder and elemental process grade. Magnet feed, boron nitride, borosilicate glass and carbide/polymer compounds provide physical consumers. Shared execution is unchanged and all process definitions belong to researchable applications.

## Product basis and corrections

The [USGS boron overview](https://www.usgs.gov/centers/national-minerals-information-center/boron-statistics-and-information) distinguishes boron-oxide reporting from the various commercial compounds. [Eti Maden's product overview](https://www.etimaden.gov.tr/index.php/en/boron-in-turkey) lists commercial borates, boric acid and oxide as distinct products. The simulation does not impose current country shares or a fixed primary/secondary global split.

The game uses rounded atomic masses B = 11, Mg = 24, O = 16 and H = 1. Thus 100 t contained B corresponds to **563.636 t H3BO3**, while the supplied roughly 572 t is consistent with more precise real atomic weights. Compound tonnes, B2O3-equivalent tonnes and elemental-boron tonnes are separate accounting bases. Boron is not a metal.

For the rounded model, ideal `B2O3 + 3 Mg -> 2 B + 3 MgO` requires 318.182 t oxide and 327.273 t Mg per 100 t B reduced, producing 545.455 t MgO. Washing that MgO completely requires approximately **995.455 t pure HCl** before excess magnesium or processing losses. A 400 t HCl allowance cannot dissolve that full reference oxide load.

The supplied 95–99% powder is also distinct from 100% elemental product. The implemented amorphous powder contains **98% B and 2% MgO-equivalent impurity**. A separate washing/annealing application produces the elemental mass-reference grade. Neither grade certifies semiconductor purity, isotope enrichment or crystal structure.

## Commercial borate route

`boron_ore` now represents **14% elemental B colemanite-bearing ore** rather than the former 21% B sodium-borate proxy. Its composition is a rounded Ca2B6O11·5H2O/quartz mixture. A separate lean assay contains 7% B. Actual local finite deposits retain those assays; Earth has a discoverable source without an opening inventory grant. Separate tincal/ulexite extraction remains future work.

| Application | Reference feed | Products | Electricity |
| --- | --- | --- | ---: |
| `boron_ore_extraction` | Finite discovered local deposit | 500 t actual ore | 20 MWh |
| `boric_acid_refining` | 780 t ore, 480 t sulfuric acid, 3,000 t water and 2,000 t delivered process steam | 563.636 t acid containing 100 t B, 550 t gypsum, 3,000 t process water, 1,800 t water vapor and 346.364 t retained wet residue | 100 MWh |
| `borate_process_water_recovery` | 3,000 t process water | 2,970 t purified-water reference and 30 t residue | 60 MWh |
| `borax_crystallization` | 563.636 t acid, 240.909 t soda ash and 170 t water | 868.182 t borax decahydrate containing 100 t B, 100 t CO2 and 6.364 t residue | 150 MWh |

Reference ore contains 109.2 t B before acid-route losses. Lean feed cannot yield the same nominal acid output. Gypsum and insoluble clay/quartz residue remain distinct physical streams. The 550 t gypsum reference is constrained by actual calcium and sulfate rather than imposed as a fixed 600 t waste multiplier.

The existing physical steam supplier purchases its own water, fuel, oxygen and power. Steam and liquid water both enter material custody, explaining why the complete wet balance exceeds the nominal ore/acid inputs. Steam quantity is a provisional process allowance rather than a verified heat balance. Water recovery pays separately; vapor is not returned as free purified water. Detailed mother-liquor circulation and crystallization thermodynamics remain unresolved.

## Elemental process route

| Application | Reference feed | Products | Electricity |
| --- | --- | --- | ---: |
| `boric_acid_dehydration` | 648.182 t boric acid containing 115 t B | 350 t oxide containing 110 t B, 282.273 t condensate and 15.909 t residue | 200 MWh |
| `boron_magnesium_reduction` | 350 t oxide, 380 t Mg and 1 t argon | 730 t mixed reduction cake, 0.99 t returned argon and 0.01 t residue | 100 MWh |
| `boron_cake_acid_washing` | 730 t cake, 1,200 t HCl and 3,000 t water | 107.143 t 98% powder containing 105 t B, 3,747.693 t magnesium-chloride liquor, 1.667 t hydrogen, 269.036 t condensate, 500 t process water and 304.461 t retained residue | 300 MWh |
| `boron_powder_purification` | 107.143 t powder, 5 t HCl, 20 t water and 1 t argon | 100 t elemental grade, 12.723 t chloride liquor, 0.964 t condensate, 0.99 t argon and 18.465 t residue | 700 MWh |

The cake contains 110 t B, 600 t MgO-equivalent and 20 t excess Mg. Its acid-wash bill covers both oxide dissolution and excess-metal attack. Hydrogen is an explicit output. Actual feed elements stay in powder, liquor, gas or retained residue; magnesium oxide is not declared removed by an insufficient acid bill. The [magnesiothermic processing study](https://jmmab.com/download/2024/2/1450-53392400022L.pdf) supports reduction followed by chemical impurity removal, while these game quantities and recovery factors remain provisional.

The four stages use **1,300 MWh** per nominal 100 t elemental grade, excluding upstream acid production, steam, magnesium, argon, water recovery and chloride regeneration. Producing the required 115 t contained B in boric acid scales the commercial reference by 1.15, requiring **897 t ore**, 552 t sulfuric acid and proportional water/steam. The complete mine-to-element footprint therefore exceeds the nominal electrical finishing figure.

The material model preserves 98% powder as a different commodity from elemental grade. Additional B lost during washing and final purification remains in assayed residue. It is not silently converted to pure product or deleted. Reaction heat, vacuum hardware, oxide/boride side phases, furnace kinetics and analytical impurity qualification remain calibration gaps.

## Paid magnesium and chloride recovery

Wash liquor is **40% MgCl2 equivalent and 60% water**, rather than free anhydrous salt straight from an aqueous bath. `boron_magnesium_chloride_recovery` processes 3,747.693 t reference liquor at 250 MWh, producing **1,469.096 t anhydrous salt, 2,226.130 t process water and 52.468 t retained residue**. It retains 98% of liquor magnesium in the salt.

That real salt can feed the existing paid `magnesium_chloride_electrolysis` application, returning magnesium and chlorine with its existing recovery, energy and residue requirements. Existing chlorine/hydrogen acid synthesis can supply HCl through normal procurement. No magnesium or acid regeneration occurs merely because a wash was performed. The smaller final-purification liquor is a separate finite quantity of the same grade. Detailed dehydration chemistry and hydrolysis control remain unresolved.

## Consumers and corrected existing shortcuts

`magnet_boron_oxide_preparation` now prepares 9.8 t existing magnet oxide feed from 10 t common boron trioxide at 20 MWh, retaining 0.2 t residue. It no longer extracts nominal oxide directly from raw ore. The existing aluminothermic `magnet_boron_reduction` remains an alternative alloy-feed supplier with purchased aluminum and retained alumina/residue. `boron_magnet_feed_preparation` additionally grades 1 t elemental process material into 1 t existing magnet feed at 10 MWh. Nd-Pr-Dy magnet composition remains unchanged.

`synthesis_boron_nitride` now consumes **140 t oxide and 68 t ammonia**, producing **98 t BN, 108 t condensate and 2 t residue** at 400 MWh. Its material assay is corrected from the old 50:50 proxy to **44% B and 56% N**, using the rounded BN formula. There are no other application recipes consuming this material in the current catalog. [Nitridation research](https://pmc.ncbi.nlm.nih.gov/articles/PMC6021499/) supports oxide/borate plus ammonia as a route; the game does not resolve crystal polymorph, cubic conversion or final mechanical qualification.

`borosilicate_glass_manufacturing` uses **80 t silica, 13 t B2O3, 6.839 t soda ash and 3 t alumina** to yield **95 t glass, 5 t sorted cullet and 2.839 t CO2** at 180 MWh. The glass represents 80% SiO2, 13% B2O3, 4% Na2O and 3% Al2O3. It remains separate from ordinary soda-lime glass and its cullet.

`boron_carbide_synthesis` uses **250 t oxide and 150 t carbon** to yield **100 t B4C and 300 t CO** at 1,500 MWh. `borated_polyethylene_compounding` combines **6.364 t carbide and 93.636 t polyethylene** into **100 t compound containing 5 t B**, using 50 MWh. This is an absorber-material reference, not certified nuclear shielding, a reactor part or an isotope-enrichment process. Public infrastructure purchases small amounts of glass, nitride and absorber compound. Dedicated borax/detergent and boric-acid agricultural consumers remain future work.

## Limited secondary recovery

“0% feasible” and “consumed entirely” are too absolute. The [2022 USGS commodity summary](https://pubs.usgs.gov/periodicals/mcs2022/mcs2022_bef2024May10.pdf) describes boron recycling as insignificant, which is different from physical impossibility. Dilute, dispersed and chemically mixed end uses remain difficult to recover as elemental boron.

Here public retirement returns 85% of owned borosilicate glazing as matching cullet, and manufacturing produces finite offcuts. `borosilicate_cullet_remelting` processes **105 t sorted cullet** into **100 t glass and 5 t residue** at 100 MWh. It preserves B in the glass rather than producing pure B, boric acid or an unlimited recycling feed. It rejects ordinary soda-lime cullet and incompatible assays. Existing magnet recycling also retains its small B content within the alloy; it does not separate elemental boron.

No generic collection or elemental-recovery credit is granted for fertilizer, detergents, mixed consumer glass or dispersed borated polymers. Waste containing B remains in physical custody where a process retains it; unimplemented separation does not make the element chemically disappear.

## Construction and focused verification

All sixteen affected applications own their size-one equipment, construction materials, work and supporting research. Shared sizes 1 to 10 apply `1.9^(size - 1)` equally to output capacity and capital. Factories operate automatically against local inventory, finite discovered deposits, paid reagents and actual power. Opening districts, reserve caps, detailed thermal/chemical work and sustained economic calibration remain outstanding. Older development saves are not migrated.

The focused command `mvn -q -pl engine -Dtest=BoronIndustryTest,RareEarthIndustryTest test` passed **eight checks** on JDK 27. Four boron checks cover the sixteen affected applications plus the reused aluminothermic magnet supplier, paid output, elemental conservation, actual lean ore, finite local deposits, missing acid/power, HCl constraints, boron grade distinctions, actual intermediate-lot transfers through elemental finishing, paid magnesium-salt recovery, existing electrolysis, finite public cullet and incompatible-glass rejection. Four rare-earth checks pass after the magnet-feed update.

No full suite or long simulation was run. The fourteen broader failures previously recorded in [Lithium industry](LithiumIndustry.md) were not rerun and remain unresolved.
