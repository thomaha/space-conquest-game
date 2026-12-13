# Machine-tool development

## Implemented scope

Uranium and thorium ore mining now also declare generation 1 machinery and shared sizes. See [Radioactive ore mining development](RadioactiveMiningDevelopment.md).

Methane-ice extraction and methane liquefaction now also declare generation 1 machinery and shared sizes. See [Methane fuel factory development](MethaneFuelDevelopment.md).

Uranium refining, thorium refining and isotope separation now declare their own level-1 tool quantities at generation 1 and shared sizes. See [Nuclear fuel factory development](NuclearFuelDevelopment.md).

Hydrocarbon extraction, RP-1 refining and hydrogen and oxygen liquefaction now also declare generation 1 machinery and shared sizes. See [Fuel factory development](FuelFactoryDevelopment.md).

Rare-earth mining and separation plus consumer-goods and luxury-goods manufacturing now also declare generation 1 machinery under the shared size policy. See [Rare-earth and consumer factory development](ConsumerFactoryDevelopment.md).

Nitrate, phosphate and potash extraction also declare generation 1 machinery under the shared size policy. See [Fertilizer mining development](FertilizerFactoryDevelopment.md).

`machine_tool_manufacturing` defines a research-free level-0 workshop and researched levels 1 through 10. Each higher level is an explicit engineering generation rather than a repeated refinement result. Levels 3 through 10 use the same generic materials and production process as level 2 but output their own tool grade. Each level requires the previous tool level for research and construction; level 2 also requires electronic computers level 1. The generation selector shows the next level and disables research with a clear missing-prerequisite explanation when a declared gate is not met. Iron smelting, steel alloying and copper, aluminum and silicon refining also implement generation 1 under the shared size policy; see [Iron and steel factory development](MetalFactoryDevelopment.md) and [Copper, aluminum and silicon factory development](NonferrousFactoryDevelopment.md). The five core mining applications also use generation 1; see [Mining factory development](MiningFactoryDevelopment.md). All ten grid power applications also use generation 1; see [Power factory development](PowerFactoryDevelopment.md). The four core water-chain applications use generation 1; see [Water factory development](WaterFactoryDevelopment.md). The four cultivation applications, food processing and biomass processing also use generation 1; see [Food and cultivation development](FoodFactoryDevelopment.md). Other catalog applications retain their existing discovery and tier behavior until explicitly migrated.

| Generation | Research | Construction machinery at size 1 | Product |
| --- | --- | --- | --- |
| 0 | None | No prior tools; the workshop still requires structural materials and construction work | Bootstrap metalworking tools |
| 1 | Application discovery and industrial production level 1 | 5,000 tonnes of metalworking equipment at level 0 or higher | Generation 1 metalworking tools |
| 2 | Generation 1 knowledge and electronic computers level 1 | 8,000 tonnes of metalworking equipment at level 1 or higher plus 1 tonne of radiation-hardened control semiconductors | Generation 2 metalworking tools |
| 3–10 | Previous tool level | Generic level `N - 1` tools at the declared size-one quantity | Corresponding generic metalworking-tool level |

Levels 3 through 10 reuse the level-2 steel, copper and silicon inputs and 30-tonne batch capacity as placeholder production definitions. They increase research cost by level and output a separately graded, recoverable generic tool material. Additional prerequisites can be declared at a selected generation without hiding that generation from the selector.

Generation 2 also declares electronic computers level 1 independently for construction and product manufacturing. This uses an existing catalog application for the initial controlled-equipment example. It does not settle a general electronics progression or the proposed advanced machine-tool bands. Work, electricity, material quantities and research costs are provisional application data.

The bootstrap is a research-free workshop, not a level 0 research project. It requires actual construction materials and work before producing tools from purchased inputs with paid operators and a finite electrical budget. Research alone creates neither tools nor factories. No opening tool stock was added.

## Development schema

Foundations and applications can carry a `DevelopmentDefinition` containing explicit generations. Each generation separates research requirements, construction requirements and product requirements, expressed as minimum levels of named foundations or applications. Factory generations additionally own their complete recipe, construction infrastructure and typed equipment requirements. The default recipe for a developed factory must match generation 1.

The application technology that unlocks a factory level owns that level's size-one construction quantities. Each generation declares `sizes.1` with `materialsKg`, typed `equipment` requirements with `minimumLevel` and `quantityKg`, `constructionWork` and cumulative `expansionWork`. Materials can include manufactured machines and components. Size 1 agrees with the legacy recipe factory bill. Tool-producing applications own their production recipes, not the receiving factory's construction bill. Neither the L - 1 qualification rule nor a producer's output batch determines construction quantities.

`FactorySizing` defines the shared growth factor of 1.9 and maximum size 10. Every factory generation derives its physical bills, construction work and rated capacity with multiplier `1.9^(size - 1)`. Staffing rounds up to whole workers. A plant with 1,000 workers at size 1 therefore has 1,900 at size 2, 3,610 at size 3 and 322,688 at size 10. Changing the single policy factor updates all derived requirements and capacities after restart. Sophistication remains independent of size.

The bootstrap remains a small manual workshop with 10 workers, 100 kg daily output, 100 kg structural steel and 20 kg copper, without installed prior tools. Researched generations use a size-one industrial baseline of 1,000 workers. Generation 1 installs 5,000 tonnes of qualifying machinery and requires 10,000 tonnes steel plus 200 tonnes copper. It consumes 18 tonnes steel and 2 tonnes copper per day to produce 20 tonnes of tools, using 240 MWh. Generation 2 installs 8,000 tonnes of machinery and requires 15,000 tonnes steel, 400 tonnes copper and 1 tonne control semiconductors. It consumes 24 tonnes steel, 3 tonnes copper and 3 tonnes silicon per day to produce 30 tonnes of tools, using 360 MWh. Recipes retain elemental conservation. These are provisional game-balance assumptions for contemporary-style plants, not empirical engineering estimates.

All industrial quantities scale with size. For example, generation 2 at size 3 installs 28,880 tonnes of machinery and supports 3,610 workers producing 108.3 tonnes daily. Expansion from size 2 to size 3 buys only the additional bill: 13,680 tonnes machinery, 25,650 tonnes steel, 684 tonnes copper and 1.71 tonnes control semiconductors. Size-one construction work is 2,000,000 with cumulative expansion work 1,000,000. A shared 1,000-person construction crew provides 10,000 work units daily with 100 tonnes of reusable tools, giving a 200-day new build before shortages or crew contention. Crew equipment is separate from installed machinery. Other applications retain their existing size-one baselines pending later calibration.

`DevelopmentKnowledge` stores immutable researched levels in `GameState`. Existing discovered catalog IDs supply level 1; they do not imply higher levels. Affiliated corporations use their parent empire's knowledge. Independent corporations resolve only levels stored under their own ID; the research command and daily progression still support empire-owned projects only, so independent corporations do not yet gain new levels through campaign research. A project captures its target generation, whether it develops or refines that generation and its quoted research cost. Daily progression uses the existing authoritative paid scientist capacity. Assignments, pausing, cancellation, shortages, completion and current-format persistence retain the target.

Research development proceeds through declared consecutive generations. Factory construction does not require constructing earlier factories. An owner with generation 2 knowledge and suitable delivered machinery can build a generation 2 factory directly at a controlled offworld site with no local tool-producing industry.

Refinement modifies its quoted generation and cannot raise a material's tool qualification, satisfy a higher knowledge threshold or advance factory sophistication. Existing generation modifiers remain separate after a higher generation is learned. The initial controls refine the currently researched generation; pending outcomes must be resolved before starting another cycle or generation. Generation projects receive neither opening exchange grants nor exchange speed bonuses until sharing can express the source's qualified level.

## Size and installed machinery

`FactoryInstallation` records sophistication, size level, active machinery and retained replaced machinery within captured `ProductionEquipment`. Size selects a geometric capacity multiplier rather than an integer line count. Equipment retains its base parallel lines and reports effective equivalent lines after sizing. Developed factories retain legacy capacity tier 1; tier is not reinterpreted as sophistication. Increasing size selects the target size's scaled bill at the retained sophistication. Structural purchases are positive differences between cumulative bills and machinery purchases fill shortfalls after qualifying installed machines are retained. Expansion work is the difference between scaled cumulative expansion work values. A sophistication upgrade retains size and supplies the full target generation's bill for that size.

Each material can declare an `EquipmentCapability` with an equipment type and level. Construction selects actual qualifying stock at the site, using lower qualified levels first. Higher equipment of the same type can qualify; unrelated equipment cannot substitute. The first chain measures equipment quantities in kg. This is separate from research knowledge and is not a generic tool-level score.

Quotes name equipment shortfalls and capture concrete material bills and target machinery. Queued commands recalculate eligibility against the current tick state. Shared construction purchases finite stock with actual owner funds and retains partial paid materials in the project. Missing stock pauses construction. Machinery is recorded as installed only when the complete bill and work are fulfilled; pending target receipts do not grant operating assets.

Size expansion retains existing active machines and adds purchased machines. Sophistication upgrades move old active machines into retained replaced machinery and install purchased qualified equipment. Ordinary production consumes its recipe inputs rather than repeatedly consuming the installed tools.

## End-of-life equipment recovery

Completed sophistication upgrades now recover factory-installed production machines and machine tools through the same finite, local-market scrap sale used by ship hardware. Replaced equipment is never returned as reusable machinery or machine tools.

The equipment-producing application generation declares its scrap outputs per input kilogram. Catalog validation checks that each source is an equipment product and that the output materials preserve its complete assay. Each installed-machine receipt captures that profile at construction so later recipe edits cannot rewrite recovery.

The current `metalworking_tools_l0` grade maps at 100% by mass to `steel_scrap`, which has the same Fe/C composition. This output can enter existing steel scrap recycling. Higher tool grades have no retirement profile yet; their installed receipts remain held until their metal and silicon constituents have a defined scrap route. No wear-based percentage is invented because installed equipment has no saved condition model.

Only successfully replaced machinery is eligible. Quotes, queued projects, partial work and cancellation do not retire the active installation. Size expansion retains active machines. Each turn, the engine offers captured retired receipts to the same-body market; it removes them only after a valid order, storage capacity and real buyer funds permit the complete sale. Otherwise, the receipts stay at the facility for a later attempt. Full-facility closure and replaced construction-crew tools remain future work because neither has a lifecycle operation yet.

Player construction, tile construction and legacy expansion commands route developed applications through the shared quote. Recipe changes cannot turn existing equipment into another developed factory for free. Explicit corporate orders use the same knowledge and physical requirements with company funds and ownership records. Legacy corporate investment checks the shared generation 1 quote before committing; autonomous bootstrap planning and selection of higher generations remain future work.

Construction work uses shared paid crews and retained construction equipment declared by the application. These reusable crew tools are separate from machinery installed in the completed factory. See [Shared factory construction](SharedFactoryConstruction.md).

## Controls and verification

The industry page has a **Factory generations and installed equipment** panel. It offers a site, application, new or existing facility, sophistication, size and scientist assignment. Construction previews show the physical bill or blocker. Research and construction actions stage commands for the next tick. Catalog loading and stock quotes run outside the JavaFX application thread; stale snapshots cannot submit actions through this panel.

Use **Request machinery stock** for the target generation to create an explicit hub inventory target, including goods not previously listed at any market. For example, a generation 1 construction request asks for bootstrap tools which the workshop can sell to the funded local hub. Generation 2 requests generation 1 tools. This does not grant goods or buying capital: actual production or imports and real hub funds remain necessary. The ordinary hub stock controls can revise or remove the resulting targets. Production alone does not create a buyer.

Lifecycle tests cover bootstrap production, funded research, paused and unfunded research, generation-specific refinement, direct offworld construction from supplied destination stock, size expansion, sophistication replacement, actual tool production, resource shortages and disk reload during construction. The offworld fixture supplies delivered stock explicitly; it does not claim a new audited transport voyage. A generated-world test checks actual coordinated payroll and tick completion, snapshot publication, reload and reset. Corporate construction checks affiliated knowledge, company payment and owned-facility records.

A separate market lifecycle starts with tool goods absent from every hub. Bootstrap output remains unsold until an explicit machinery request creates demand. A cashless buyer still purchases nothing; a funded buyer pays for the retained physical output and the inventory target survives reload.

Schema checks cover distinct equipment types, data-edited qualifications, independent construction and product requirements, immutable knowledge and elemental conservation for every tool generation. Geometric sizing is checked across all ten sizes for material and equipment quantities, production, electricity, staffing, expansion differences and bounds. JavaFX checks verify asynchronous construction previews, size choices and queued generation and size targets. Production coverage and physical settlement audits now include all defined generation recipes, while legacy investment discovery retains one default recipe per application.

The historical coverage count below predates the aggregate Machinery manufacturing and scrap sorting applications. The current catalog has two additional technological applications, two additional materials and two additional generation-specific factory recipes. The prior industrial-path closure figures have not been regenerated. Antimatter fuel remains outside those paths; this work does not add an antimatter source or revise the wider prerequisite tree. See [Machinery manufacturing and scrap sorting](MachineryIndustry.md).

Targeted verification on JDK 27 passed 180 tests across 36 engine, control and frontend suites with no failures, errors or skips. This includes the corrected foundation-count and propulsion-damage fixtures, existing research and exchange regressions, production and market accounting, stock-target controls, current-format persistence and the new lifecycle and JavaFX checks. The full repository suite was not run.

After introducing the shared geometric sizing policy, 57 focused tests across 15 engine, control and frontend suites passed with no failures, errors or skips. The policy is active for factories using development generations; other catalog factories retain their existing tier behavior until migrated.
