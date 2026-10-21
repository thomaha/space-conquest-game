# Planet maintenance materials audit

Reviewed the current `municipal_material_policy.json` baskets and the application material assays on 21 October 2026. The main finding is that planetary maintenance does not repeat the household recipe's aluminum-heavy, steel-free mix. The baskets already favor steel and iron-bearing finished alloys.

## Steel and aluminum balance

The table groups steel, galvanized steel, stainless steels, manganese-alloy steel and tinplate as the steel family. “Assayed iron” and “assayed aluminum” include the trace elements in all basket materials, including concrete; they are not independent purchase quantities.

| Sector | Steel-family products (kg) | Direct refined aluminum (kg) | Assayed iron (kg) | Assayed aluminum (kg) |
| --- | ---: | ---: | ---: | ---: |
| Infrastructure | 115 | 10 | 115.24 | 16.03 |
| Education | 50 | 0 | 48.70 | 3.02 |
| Health | 55 | 10 | 50.16 | 13.02 |
| Law | 45 | 0 | 43.86 | 1.81 |
| Militia | 105 | 20 | 103.81 | 23.02 |

Every sector purchases substantially more iron-bearing material than aluminum. Education and law have no direct aluminum purchase. There is no reason to change the maintenance aluminum/steel proportions based on the household recipe review.

## Production coverage and limits

The five sector baskets now contain 64 material entries in total: the 61 common entries plus Machinery in infrastructure, health and militia. All 64 have at least one production application in the current catalog. The 20 conditional specialist entries remain removed because their producer applications did not establish finished assets or a matching installed sector asset.

Electronics is already a researchable application nested under Electricity and should be treated as a leveled capability. That research tier does not yet provide a finished electronics commodity or an instantiable factory application for producing it. A finished electronics product or a battery/backup-power unit should consume LCO electrode assemblies before those assemblies can create sector maintenance demand.

### Review of removed specialist entries

The following audit covers all 20 former sector entries, including repeated LCO entries. The recommendations record how an item could return if a real asset and production route justify it. None currently creates municipal demand.

| Sector | Supplement material | Product role | Recommendation |
| --- | --- | --- | --- |
| Infrastructure | `aluminum_magnesium_alloy` | Specialty alloy stock | Defer direct upkeep demand; route through a defined structural part or repair product |
| Infrastructure | `lco_electrode_assemblies` | Battery-manufacturing intermediate | Removed from the policy; only reintroduce through a finished battery, backup-power unit or electronics good if infrastructure assets require it |
| Infrastructure | `titanium_pigmented_polypropylene` | Compounded polymer stock | Defer; identify a finished panel, enclosure or coating product that consumes it |
| Infrastructure | `finished_titanium_parts` | Machined component | Reconsider only for infrastructure assets with titanium parts; define that asset and installation path first |
| Infrastructure | `molybdenum_alloy_steel` | Alloy steel stock | Defer direct upkeep demand; use in a specified high-temperature or corrosion-resistant component |
| Infrastructure | `cemented_tungsten_carbide` | Cemented-carbide tooling material/product | Remove from general infrastructure upkeep; reconsider as industrial machine-tool replacement stock |
| Infrastructure | `solid_tungsten_parts` | Sintered specialty parts | Defer until a specific installed infrastructure asset uses tungsten parts |
| Infrastructure | `ndfeb_magnets` | Magnet component | Reconsider within a finished motor or generator route; do not treat magnets as the maintained asset |
| Infrastructure | `beryllium_structural_parts` | Specialty structural component | Defer; identify a plausible planetary infrastructure asset before adding demand |
| Infrastructure | `copper_beryllium_alloy` | Specialty alloy stock | Defer direct upkeep demand; route through a specified spring, contact or precision part |
| Infrastructure | `borosilicate_glass` | Finished specialty glass material | Reconsider for specified heat-resistant infrastructure; define the installed asset |
| Infrastructure | `borated_polyethylene` | Radiation-shielding compound stock | Defer; use in a defined shielding panel or enclosure product |
| Infrastructure | `crystalline_boron_nitride` | Advanced ceramic stock | Defer; define a finished thermal or electrical component and its asset |
| Infrastructure | `sodium_cooling_units` | Assembled equipment unit | Reconsider only for a specified sodium-cooled installation and its construction bill |
| Infrastructure | `precious_metal_contacts` | Finished electrical subassembly | Fold into finished electronics or control equipment for a specified asset |
| Infrastructure | `pgm_catalyst_units` | Process catalyst unit | Keep out of general infrastructure upkeep; model as a process input for a specific industrial plant if needed |
| Education | `lco_electrode_assemblies` | Battery-manufacturing intermediate | Removed from the policy; define a finished education electronics or backup-power asset before adding demand |
| Health | `lco_electrode_assemblies` | Battery-manufacturing intermediate | Removed from the policy; represent medical electronics or backup power with a finished product |
| Militia | `titanium_aluminide` | Specialty alloy stock | Removed from the policy; use as an input to a defined weapon or machinery product if appropriate |
| Militia | `inconel_alloy` | Superalloy stock | Removed from the policy; use as an input to a defined weapon or machinery product if appropriate |

The material catalog has production applications for these items, but several are terminal because no later factory application consumes them. The current application graph identifies `precious_metal_contacts` as an input to luxury-goods manufacture and `inconel_alloy` as an input to antimatter-cell manufacture. It does not identify an electronics or battery product that consumes `lco_electrode_assemblies`. LCO therefore cannot stand in for electronics.

### Functional demand targets

| Sector | Appropriate demand categories | Current support and design boundary |
| --- | --- | --- |
| Infrastructure | Construction materials and generic `machinery`; electronics and controls where maintained assets use them | Bulldozers, transport trucks and power tools are represented by aggregate Machinery. The reference basket allocates 50 kg and retires that equipment over 10 years. Machine tools remain separate production equipment |
| Health | Construction materials, generic `machinery` and healthcare electronics | X-ray machines are within aggregate Machinery. The reference basket allocates 35 kg with a 10-year replacement life. Electronics remains a leveled research application under Electricity without a finished electronics good or production application |
| Militia | Construction materials, generic `machinery`, durable weapons and ammunition | Camp and fortification equipment use aggregate Machinery. The reference basket allocates 50 kg with a 10-year replacement life. Ground-defense applications and ammunition demand rules remain undefined |

Use generic goods for the machinery categories rather than adding an individual product for every bulldozer, truck, power tool, X-ray machine or subway-control installation. The `machinery` good represents reusable machine equipment as an aggregate. `machine_tools` is a distinct generic category of equipment used to make machinery and machine parts. The machinery factory's application declares its production tools in its own construction and installed-equipment bill. A specialized machinery application may also declare machine tools as components of the finished machine when the design incorporates them. Neither category should expand into a separate SKU for each example machine.

The current catalog already produces generation 0 to 2 metalworking tools for factory construction; see [machine-tool development](../../industry/MachineToolDevelopment.md). These tiered metalworking-tool materials remain distinct from generic Machinery. The new [Machinery manufacturing application](../../industry/MachineryIndustry.md) produces the aggregate Machinery good. Finished Electronics and ground-defense products still need instantiable applications.

The active policy retains its common baskets and adds aggregate Machinery to infrastructure, health and militia. Its provisional 50 kg, 35 kg and 50 kg basket coefficients are relative to each sector's existing reference basket; actual purchases continue to scale with local prices and funded public allocations. Machinery uses a 10-year pooled service life in all three sectors, equivalent to 1/3,650 of held Machinery retiring per day. Other materials retain their sector lifetimes. These coefficients do not specify counts of installed vehicles or devices, which remain abstracted. Retirement collects 90% as mixed machinery scrap; the researchable sorting application separates it into the existing metal, polymer, rubber and glass scrap streams. The remaining 10% enters unrecovered elemental waste.

Electronics, healthcare device production, ground weapons and ammunition still need finished-product applications and demand rules.

The base baskets mix structural products such as precast concrete and steel with formed glass, gypsum products, copper and aluminum, plastics, rubber, batteries and tinplate. This is workable as a broad sector upkeep proxy, but the basket remains a relative mass template. It is not a component bill tied to counted schools, hospitals, utilities or installed equipment.

None of the 20 removed specialist materials appeared in any current factory construction-material bill. As documented in [household goods and conditional upkeep](../HouseholdGoodsAndUpkeep.md), a future conditional spare should match equipment that is actually installed locally. Intermediate materials must feed a finished product or represent a defined installed component before sector maintenance should buy them.

The health basket covers facilities and equipment materials such as concrete, glass, batteries and alloys. It does not represent medicines, clinical consumables or delivered treatment supplies. Housing capacity and household shelter are also outside these municipal maintenance baskets. Those are separate demand design questions rather than evidence of an aluminum/steel imbalance.

## Follow-up

Keep the current aluminum/steel mix. Next define the functional infrastructure, healthcare and militia product families above, with researchable factory applications and installed-asset links. Then set their quantities and separate durable replacement from operational consumption such as ammunition. Apply the same finished-good check to future sector goods, then decide whether health or shelter need additional finished goods and supporting industries. See the [manufactured goods catalog review](../ManufacturedGoodsCatalogReview.md) for the broader product sequence.
