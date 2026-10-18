# Machine-tool development

## Implemented scope

Uranium and thorium ore mining now also declare generation 1 machinery and shared sizes. See [Radioactive ore mining development](RadioactiveMiningDevelopment.md).

Methane-ice extraction and methane liquefaction now also declare generation 1 machinery and shared sizes. See [Methane fuel factory development](MethaneFuelDevelopment.md).

Uranium refining, thorium refining and isotope separation now declare their own level-1 tool quantities at generation 1 and shared sizes. See [Nuclear fuel factory development](NuclearFuelDevelopment.md).

Hydrocarbon extraction, RP-1 refining and hydrogen and oxygen liquefaction now also declare generation 1 machinery and shared sizes. See [Fuel factory development](FuelFactoryDevelopment.md).

Rare-earth mining and separation plus consumer-goods and luxury-goods manufacturing now also declare generation 1 machinery under the shared size policy. See [Rare-earth and consumer factory development](ConsumerFactoryDevelopment.md).

Nitrate, phosphate and potash extraction also declare generation 1 machinery under the shared size policy. See [Fertilizer mining development](FertilizerFactoryDevelopment.md).

`machine_tool_manufacturing` defines a complete initial chain with generations 0, 1 and 2. These are explicit engineering generations rather than repeated refinement results. No global maximum development level has been selected. Iron smelting, steel alloying and copper, aluminum and silicon refining also implement generation 1 under the shared size policy; see [Iron and steel factory development](MetalFactoryDevelopment.md) and [Copper, aluminum and silicon factory development](NonferrousFactoryDevelopment.md). The five core mining applications also use generation 1; see [Mining factory development](MiningFactoryDevelopment.md). All eight grid power applications also use generation 1; see [Power factory development](PowerFactoryDevelopment.md). The four core water-chain applications use generation 1; see [Water factory development](WaterFactoryDevelopment.md). The four cultivation applications, food processing and biomass processing also use generation 1; see [Food and cultivation development](FoodFactoryDevelopment.md). Other catalog applications retain their existing discovery and tier behavior until explicitly migrated.

| Generation | Research | Construction machinery at size 1 | Product |
| --- | --- | --- | --- |
| 0 | None | No prior tools; the workshop still requires structural materials and construction work | Bootstrap metalworking tools |
| 1 | Application discovery and industrial production level 1 | 100 kg of metalworking equipment at level 0 or higher | Generation 1 metalworking tools |
| 2 | Generation 1 knowledge and electronic computers level 1 | 100 kg of metalworking equipment at level 1 or higher | Generation 2 metalworking tools |

Generation 2 also declares electronic computers level 1 independently for construction and product manufacturing. This uses an existing catalog application for the initial controlled-equipment example. It does not settle a general electronics progression or the proposed advanced machine-tool bands. Work, electricity, material quantities and research costs are provisional application data.

The bootstrap is a research-free workshop, not a level 0 research project. It requires actual construction materials and work before producing tools from purchased inputs with paid operators and a finite electrical budget. Research alone creates neither tools nor factories. No opening tool stock was added.

## Development schema

Foundations and applications can carry a `DevelopmentDefinition` containing explicit generations. Each generation separates research requirements, construction requirements and product requirements, expressed as minimum levels of named foundations or applications. Factory generations additionally own their complete recipe, construction infrastructure and typed equipment requirements. The default recipe for a developed factory must match generation 1.

The application technology that unlocks a factory level owns that level's size-one construction quantities. Each generation declares `sizes.1` with `materialsKg`, typed `equipment` requirements with `minimumLevel` and `quantityKg`, `constructionWork` and cumulative `expansionWork`. Materials can include manufactured machines and components. Size 1 agrees with the legacy recipe factory bill. Tool-producing applications own their production recipes, not the receiving factory's construction bill. Neither the L - 1 qualification rule nor a producer's output batch determines construction quantities.

`FactorySizing` defines the shared growth factor, initially 1.5, and maximum size 10. Every factory generation derives sizes 1 through 10 with multiplier `1.5^(size - 1)`. The same multiplier applies to physical bills, construction work, rated production capacity and processing concurrency. Reference staffing rounds up to whole workers and electricity and feedstock demand follow actual batches. Thus sizes 1, 2, 3, 4 and 10 represent 1, 1.5, 2.25, 3.375 and approximately 38.44 times the base. A factor of 2 would make size 10 reach 512 times the base, so 1.5 is the initial gentler balancing choice. Changing the single policy factor updates the derived bills and capacities together after restart. Sizes outside 1 to 10 are rejected.

The initial application's size-one structural bill is 100 kg steel and 20 kg refined copper. Generations 1 and 2 require 100 kg of qualifying tools; generation 0 needs none. Construction work is 200 and cumulative expansion work is 100. These base quantities remain provisional application data.

`DevelopmentKnowledge` stores immutable per-empire researched levels in `GameState`. Existing discovered catalog IDs supply level 1; they do not imply higher levels. Corporations use affiliated empire knowledge. A project captures its target generation, whether it develops or refines that generation and its quoted research cost. Daily progression uses the existing authoritative paid scientist capacity. Assignments, pausing, cancellation, shortages, completion and current-format persistence retain the target.

Research development proceeds through declared consecutive generations. Factory construction does not require constructing earlier factories. An owner with generation 2 knowledge and suitable delivered machinery can build a generation 2 factory directly at a controlled offworld site with no local tool-producing industry.

Refinement modifies its quoted generation and cannot raise a material's tool qualification, satisfy a higher knowledge threshold or advance factory sophistication. Existing generation modifiers remain separate after a higher generation is learned. The initial controls refine the currently researched generation; pending outcomes must be resolved before starting another cycle or generation. Generation projects receive neither opening exchange grants nor exchange speed bonuses until sharing can express the source's qualified level.

## Size and installed machinery

`FactoryInstallation` records sophistication, size level, active machinery and retained replaced machinery within captured `ProductionEquipment`. Size selects a geometric capacity multiplier rather than an integer line count. Equipment retains its base parallel lines and reports effective equivalent lines after sizing. Developed factories retain legacy capacity tier 1; tier is not reinterpreted as sophistication. Increasing size selects the target size's scaled bill at the retained sophistication. Structural purchases are positive differences between cumulative bills and machinery purchases fill shortfalls after qualifying installed machines are retained. Expansion work is the difference between scaled cumulative expansion work values. A sophistication upgrade retains size and supplies the full target generation's bill for that size.

Each material can declare an `EquipmentCapability` with an equipment type and level. Construction selects actual qualifying stock at the site, using lower qualified levels first. Higher equipment of the same type can qualify; unrelated equipment cannot substitute. The first chain measures equipment quantities in kg. This is separate from research knowledge and is not a generic tool-level score.

Quotes name equipment shortfalls and capture concrete material bills and target machinery. Queued commands recalculate eligibility against the current tick state. Shared construction purchases finite stock with actual owner funds and retains partial paid materials in the project. Missing stock pauses construction. Machinery is recorded as installed only when the complete bill and work are fulfilled; pending target receipts do not grant operating assets.

Size expansion retains existing active machines and adds purchased machines. Sophistication upgrades move old active machines into retained replaced machinery and install purchased qualified equipment. Neither completion nor reload returns these assets to market stock. Recovery, resale and reuse of replaced machinery remain future work. Ordinary production consumes its recipe inputs rather than repeatedly consuming the installed tools.

Player construction, tile construction and legacy expansion commands route developed applications through the shared quote. Recipe changes cannot turn existing equipment into another developed factory for free. Explicit corporate orders use the same knowledge and physical requirements with company funds and ownership records. Legacy corporate investment checks the shared generation 1 quote before committing; autonomous bootstrap planning and selection of higher generations remain future work.

Construction work still uses the application's existing daily allowance. This slice does not add a measured construction-crew or construction-equipment scheduling simulation.

## Controls and verification

The industry page has a **Factory generations and installed equipment** panel. It offers a site, application, new or existing facility, sophistication, size and scientist assignment. Construction previews show the physical bill or blocker. Research and construction actions stage commands for the next tick. Catalog loading and stock quotes run outside the JavaFX application thread; stale snapshots cannot submit actions through this panel.

Use **Request machinery stock** for the target generation to create an explicit hub inventory target, including goods not previously listed at any market. For example, a generation 1 construction request asks for bootstrap tools which the workshop can sell to the funded local hub. Generation 2 requests generation 1 tools. This does not grant goods or buying capital: actual production or imports and real hub funds remain necessary. The ordinary hub stock controls can revise or remove the resulting targets. Production alone does not create a buyer.

Lifecycle tests cover bootstrap production, funded research, paused and unfunded research, generation-specific refinement, direct offworld construction from supplied destination stock, size expansion, sophistication replacement, actual tool production, resource shortages and disk reload during construction. The offworld fixture supplies delivered stock explicitly; it does not claim a new audited transport voyage. A generated-world test checks actual coordinated payroll and tick completion, snapshot publication, reload and reset. Corporate construction checks affiliated knowledge, company payment and owned-facility records.

A separate market lifecycle starts with tool goods absent from every hub. Bootstrap output remains unsold until an explicit machinery request creates demand. A cashless buyer still purchases nothing; a funded buyer pays for the retained physical output and the inventory target survives reload.

Schema checks cover distinct equipment types, data-edited qualifications, independent construction and product requirements, immutable knowledge and elemental conservation for every tool generation. Geometric sizing is checked across all ten sizes for material and equipment quantities, production, electricity, staffing, expansion differences and bounds. JavaFX checks verify asynchronous construction previews, size choices and queued generation and size targets. Production coverage and physical settlement audits now include all defined generation recipes, while legacy investment discovery retains one default recipe per application.

The catalog currently has 31 foundations, 189 applications, 127 materials and 103 recipe definitions across 101 production applications. Under the coverage audit's assumptions, 111 materials have industrial paths and 120 have paths when declared natural goods are additionally available to mining ships. Antimatter fuel remains outside those paths; this work does not add an antimatter source or revise the wider prerequisite tree.

Targeted verification on JDK 27 passed 180 tests across 36 engine, control and frontend suites with no failures, errors or skips. This includes the corrected foundation-count and propulsion-damage fixtures, existing research and exchange regressions, production and market accounting, stock-target controls, current-format persistence and the new lifecycle and JavaFX checks. The full repository suite was not run.

After introducing the shared geometric sizing policy, 57 focused tests across 15 engine, control and frontend suites passed with no failures, errors or skips. The policy is active for factories using development generations; other catalog factories retain their existing tier behavior until migrated.
