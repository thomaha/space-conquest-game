# Chromium metal, ferrochrome and alloy recovery

## Scope and separate products

Pure chromium now has application-defined chromite beneficiation, oxidative roasting/leaching, dichromate preparation, chromic oxide production, aluminothermic reduction and metal finishing. The old direct ore-to-chromium/iron refinery is replaced. Eight applications are added and two are recalibrated: `chromium_refining` and nickel-chromium superalloy manufacture.

The existing ferrochrome and stainless-steel routes remain separate and retain their reference calibration. Ferrochrome supplies chromium units to steelmaking; pure chromium supplies the existing superalloy commodity. Recycling stainless steel or superalloys retains the alloy identity rather than producing its entire chromium content as pure metal.

The [USGS chromium overview](https://www.usgs.gov/centers/national-minerals-information-center/chromium-statistics-and-information) distinguishes chromite, chromium oxide, ferrochromium and chromium metal, including aluminothermic metal production. The [EPA chromium-process description](https://nepis.epa.gov/Exe/ZyPURL.cgi?Dockey=10004N6N.TXT) describes chromate/dichromate chemical production and aluminothermic reduction of chromic oxide. These references support stage distinctions rather than certifying the provisional game bills. Current global production shares and geographical concentrations are not encoded as fixed industrial rules.

Every named process, input, product, work allowance, installed machine quantity and construction bill belongs to a researchable application. Shared execution handles payment, actual elemental assays, equipment capacity, energy and retained residue. No chromium-specific Java execution branch is added.

## Corrected chromium-unit accounting

Cr2O3 is approximately 68.421% elemental Cr using the rounded molecular references. Consequently **260 t ore at 40–45% Cr2O3 contains only 71.16–80.05 t Cr before losses**. It cannot yield 100 t Cr. The existing `chromium_ore` is a different, richer reference containing **46% elemental Cr**, equivalent to about 67.23% Cr2O3 by chromium content. Elemental assays do not independently establish mineral phases.

The new `bulk_chromite_ore` reference contains **28% Cr, 17% Fe, 40% O and 15% Si**, equivalent to approximately **40.92% Cr2O3**. A **380 t** reference batch contains **106.4 t Cr**. Beneficiation produces **230 t** of the existing high-grade ore commodity containing **105.8 t Cr**, with **150 t** assayed tailings. This high reference concentration recovery remains provisional pending mineral liberation and reagent calibration.

Likewise **146 t pure Cr2O3 contains about 99.895 t Cr**, insufficient for 100 t finished metal after losses. The chosen metal route starts with 105 t contained Cr and retains a 5 t finishing-scrap allowance. Its oxide and aluminum quantities are increased accordingly.

## Pure-chromium reference route

All quantities below are tonnes per reference day. Each new/recalibrated size-one facility has 1,000 operating workers.

| Application | Inputs | Products | Electricity |
| --- | --- | --- | ---: |
| `chromite_ore_mining` | Finite discovered local deposit | 500 t actual bulk ore | 20 MWh |
| `chromite_beneficiation` | 380 t bulk ore | 230 t high-grade ore and 150 t tailings | 30 MWh |
| `chromate_roasting_leaching` | 230 t high-grade ore, 214.038 t soda ash, 90 t oxygen and 100 t water | 327.115 t sodium chromate, 88.846 t CO2 and 218.077 t retained wet residue | 250 MWh |
| `chromate_acidification` | 327.115 t sodium chromate and 98.942 t sulfuric acid | 264.519 t sodium dichromate, 143.365 t sodium sulfate and 18.173 t process condensate | 50 MWh |
| `chromium_oxide_preparation` | 264.519 t sodium dichromate and 32.308 t sulfur | 153.462 t Cr2O3 and 143.365 t sodium sulfate | 80 MWh |
| `chromium_refining` | 153.462 t Cr2O3 and 55 t aluminum | 105 t crude chromium, 102.981 t alumina-equivalent slag and 0.481 t retained aluminum residue | 20 MWh |
| `chromium_metal_finishing` | 105 t crude chromium | 100 t refined chromium and 5 t physical chromium scrap | 30 MWh |

Soda ash, oxygen, acid, sulfur, water and aluminum are physical purchased inputs. Roasting and leaching retain iron, gangue, unrecovered chromium and excess process material. The oxide route separates chromium from iron rather than granting refined iron as a co-product. Acidification and reductive oxide preparation preserve sodium and sulfur in declared sulfate outputs.

The selected rounded references balance `2 Na2CrO4 + H2SO4 -> Na2Cr2O7 + Na2SO4 + H2O` and `Na2Cr2O7 + S -> Cr2O3 + Na2SO4`. Aluminothermic reduction balances `Cr2O3 + 2 Al -> 2 Cr + Al2O3`. These equations justify elemental routing; the model does not resolve ionic activity, solubility, chromium valence in every residue, separation purity or detailed thermal equilibria.

Direct reduction uses **20 MWh** for aggregate ignition/handling rather than a free zero-energy facility. Finishing adds 30 MWh. Beneficiation through finished metal totals **460 MWh**, excluding mining and the upstream energy embodied in aluminum, oxygen, chemicals, water and transport. The large upstream aluminum requirement prevents interpreting low ignition electricity as a low-energy primary chromium supply chain.

Crude metal uses a Cr-equivalent reference before finishing rather than a measured impurity specification. Alumina-equivalent slag is a distinct material, not merchant Bayer alumina; no direct electrolysis-grade reuse is granted. Condensate is a distinct untreated stream rather than potable water. Sodium sulfate remains a physical byproduct with no guaranteed market demand. Retained chemical residues do not imply detoxification, waste treatment or profitable disposal.

## Existing ferrochrome route

`ferrochromium_smelting` retains its current reference: **160 t high-grade ore, 40 t coke and 10 t limestone** yield **100 t ferrochrome**, **70 t CO**, **4.4 t CO2** and owned furnace residue using **450 MWh**. The alloy contains **65% Cr, 28% Fe and 7% C**, so that batch contains **65 t chromium units** rather than 100 t.

Normalized to **100 t contained Cr**, this existing route yields **153.846 t alloy**, consuming approximately **246.154 t high-grade ore, 61.538 t coke, 15.385 t limestone and 692.308 MWh**. Its calculated retained residue is approximately 54.769 t at that scale. These are the current richer-ore/coke/energy references, not the supplied 40–45%-Cr2O3 ore and 380 MWh claim. The new bulk beneficiation product can supply this existing high-grade ore commodity without changing the furnace definition.

Recalibrating the existing furnace, slag chemistry and steelmaking economics is separate work. The 100 t finished pure-metal reference is not substituted for a 100 t ferrochrome alloy batch. Both routes remain automatically funded and constrained by their purchased physical inputs.

## Consumers and finite recycling

The existing `alloy_inconel` application now uses an industrial reference of **60 t nickel, 20 t pure chromium, 15 t iron and 5 t molybdenum** for **100 t superalloy** using **100 MWh**. The existing 60/20/15/5 composition is retained. This is an illustrative material reference, not universal certification of a commercial alloy specification.

Militia material budgets purchase this superalloy through the existing public-material mechanism. Finite asset retirement returns 85% as composition-matching `inconel_scrap`. Infrastructure has a small direct chromium allowance whose retirement returns 80% as pure chromium scrap. Uncollected elements remain in public waste custody. Metal finishing also produces a finite 5 t chromium scrap stream from its paid feed.

| Recovery route | Reference feed | Product | Electricity |
| --- | --- | --- | ---: |
| `chromium_scrap_remelting` | 105 t sorted pure-Cr-equivalent scrap | 100 t Cr and 5 t retained residue | 50 MWh |
| `inconel_remelting` | 105 t matching superalloy scrap | 100 t matching superalloy and 5 t alloy residue | 80 MWh |
| Existing `stainless_steel_remelting` | 100 t matching stainless scrap | 98 t stainless and 2 t retained residue | 80 MWh |
| Existing `austenitic_stainless_remelting` | 100 t matching austenitic scrap | 98 t matching austenitic stainless and 2 t retained residue | 80 MWh |

The two stainless grades contain 18% Cr; the austenitic reference also retains 10% Ni. **550 t scrap contains only 99 t Cr before recovery**, and the existing 98% remelt yield returns **97.02 t Cr contained in alloy**. Approximately **566.893 t scrap** is required to return **100 t Cr in 555.556 t alloy**, consuming about **453.515 MWh** at the existing reference. Neither the 100 t chromium units nor the accompanying iron/nickel become pure chromium metal.

The supplied universal greater-than-70% energy saving is not applied to these existing reference bills. Comparable boundaries, alloy co-products, upstream mining/steelmaking and transportation matter. Electrolytic pure-chromium recovery from ferrochrome, chrome-plating baths, superalloy machining, mixed-scrap separation and specific low-carbon grades remain separate work. Missing scrap stops recovery and incompatible alloy assays are rejected by the pure-metal remelter.

## Capital, resources and verification

The ten new/recalibrated applications own size-one construction materials/work and installed machine-tool equivalents ranging from 6,000 t for pure scrap remelting to 25,000 t for chromate roasting/leaching. Shared sizes 1 to 10 use `1.9^(size - 1)` for materials, equipment, construction work and capacity. These are provisional machinery equivalents rather than modeled individual roasters or reaction vessels. Pure-chromium production capital does not require the chromium it is intended to bootstrap.

The Sol scenario declares a finite undiscovered bulk chromite resource on Earth through shared geological seeding. Existing high-grade chromium sources and opening ferrochrome suppliers remain. A new pure-chromium opening district, industrial funding caps, prices, startup chemical inventories and sustained profitability are not calibrated here.

`ChromiumIndustryTest` passed three focused checks across all ten affected applications and the three unchanged ferrochrome/stainless recovery routes. Checks cover catalog validity, paid reference production, element conservation, actual lean/rich feed, aluminum limits, missing inputs/power, finite deposits and scrap, alloy identity, public recovery links and application-owned size scaling. No full suite or long economic simulation was run. The listed bulk-material reference extensions are present; specialized semiconductor/advanced-electronics machinery and recorded chemical/thermal/economic gaps remain. See [Remaining factory work](FactoryRemainingWork.md).
