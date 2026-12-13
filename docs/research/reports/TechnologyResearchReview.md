# Technology research review

Reviewed on 12 October 2026. Scope: research commands, daily progression, outcome decisions, AI selection, technology UI, catalog references, production integration and persistence. The original review made no production source changes. The findings below describe that reviewed state; subsequent fixes are recorded at the end.

## Findings

### High priority: Salvage grants repeatable unvalidated research

`ReverseEngineerSalvageCommand.validate` checks only the empire and positive component count. It does not verify catalog membership, prerequisites, physical salvage, ownership, location or previous consumption. Its compatibility constructor ignores the supplied debris ID. The command creates missing projects as foundational research with one scientist, including when the target is an application. `ResearchTickProcessor` later unlocks the project ID without revalidating it.

Reproduction using the actual command and tick processor: an empire with no salvage assets or scientist economies submitted the same intact component claim three times for `nonexistent_technology`. The project gained 1,050 points and the next research pass unlocked that unknown ID. The player technology page exposes this path through a button with a fixed debris identifier and target `energy_shielding`; that target is absent from the current catalog. The displayed salvage mission's 42% progress is also a constant.

Sources: [Salvage command](../../../control/src/main/java/com/spaceconquest/control/command/ReverseEngineerSalvageCommand.java), [Completion processing](../../../engine/src/main/java/com/spaceconquest/engine/technology/ResearchTickProcessor.java) and [Technology view](../../../frontend/src/main/java/com/spaceconquest/frontend/TechnologyView.java).

Recommendation: Disable unsupported salvage actions until an owned physical inventory and one-time consumption receipt exist. Validate target identity and prerequisites and preserve the actual application/foundation project type. Completion should independently reject invalid targets.

### High priority: Research output is disconnected from actual scientist work

Starting a project counts `SystemEconomy.employedScientists`, while household processing separately caps public scientist jobs by budget and actually fills profession vacancies. The system economy scientist quota has a minimum of ten even at zero population or zero education efficiency. Once research starts, each tick uses the saved assigned count without checking current staffing, payroll, population or ownership. Research runs before that day's economy processing. Training is passed as a constant 1 and species intelligence comes from the empire's primary race rather than its working scientist cohorts.

Reproduction: an empty default system economy reported ten scientists and accepted a five-scientist project without population or household payroll. Removing all system economies afterward still produced five research points in the next research pass.

Sources: [Assignment validation](../../../control/src/main/java/com/spaceconquest/control/command/StartResearchCommand.java), [Research output](../../../engine/src/main/java/com/spaceconquest/engine/technology/ResearchProcessor.java), [Economy quotas](../../../engine/src/main/java/com/spaceconquest/engine/economy/SystemEconomyProcessor.java), [Public job funding](../../../engine/src/main/java/com/spaceconquest/engine/economy/HouseholdEconomyProcessor.java) and [Daily turn order](../../../engine/src/main/java/com/spaceconquest/engine/SpaceConquestEngine.java).

Recommendation: Define one authoritative paid scientist capacity, allocate it across projects each tick and pause unfunded work while preserving requested assignments and progress. Align processing with the selected payroll timing. Actual training and species output can follow once that capacity contract is established.

### High priority: AI does not develop applications

`EmpireAIController.manageResearch` selects the first eligible unresearched foundational technology with five scientists. It never starts application research or refinement and never resolves pending outcomes. Because ship and weapon applications have separate research gates, unlocking their parent technology does not make them usable. Starting-era applications can mask this gap. The AI also has no fallback allocation when fewer than five scientists are available.

Source: [AI research selection](../../../control/src/main/java/com/spaceconquest/control/ai/EmpireAIController.java).

Recommendation: Plan foundations and applications together around current fleet and economic needs, allocate actual available scientists and consume pending research decisions through ordinary commands.

### Medium priority: Research difficulty is hardcoded

`StartResearchCommand` assigns every foundational project 1,000 points and every application or refinement 500 points. Foundational discovery complexity is never used to calculate research cost. Outcome probabilities and path modifiers are also constants in `ResearchProcessor`.

Reproduction: electricity at complexity 1 and warp at complexity 10 both require 1,000 points. Antimatter and gravitational engineering at complexity 9 do too.

Sources: [Project cost](../../../control/src/main/java/com/spaceconquest/control/command/StartResearchCommand.java), [Technology schema](../../../engine/src/main/java/com/spaceconquest/engine/Technology.java) and [Outcome policy](../../../engine/src/main/java/com/spaceconquest/engine/technology/ResearchProcessor.java).

Recommendation: Give technologies and applications explicit research costs and put shared outcome policy in resource data. Keep research cost separate from manufacturing complexity, then capture the quoted cost when a project starts.

### Medium priority: Scientists cannot be released from a project

The start/update command rejects zero scientists and no pause or cancellation command was found. The UI checks new counts against unassigned scientists without crediting the project's current allocation. With all scientists assigned, even reducing an existing project's count is blocked by the view, although the command's positive-count replacement logic can support a reduction.

Sources: [Assignment command](../../../control/src/main/java/com/spaceconquest/control/command/StartResearchCommand.java) and [Technology view](../../../frontend/src/main/java/com/spaceconquest/frontend/TechnologyView.java).

Recommendation: Add explicit paused assignments and cancellation through queued commands. Permit reassignment using the current project's reserved workers while retaining progress.

### Medium priority: Technology exchange is incomplete

Exchange records and the UI advertise prepopulated progress, but starting research always begins at zero and progression only reads the speed bonus. A route with 50% prepopulation yielded zero initial progress in the probe. No production command establishing exchange routes was found. Active bonuses are not checked against current diplomatic eligibility or whether the sender knows the shared target.

Sources: [Exchange record](../../../engine/src/main/java/com/spaceconquest/engine/technology/TechnologyExchangeRoute.java), [Project creation](../../../control/src/main/java/com/spaceconquest/control/command/StartResearchCommand.java) and [Route bonus use](../../../engine/src/main/java/com/spaceconquest/engine/technology/ResearchProcessor.java).

Recommendation: Treat exchange as unfinished until accord creation, eligibility checks and one-time progress grants are connected. Avoid advertising an applied grant when it has not been committed.

### Medium priority: The view advertises a nonexistent generic technology bonus

Every technology card displays a fixed +5% theoretical scientific progression efficiency. Research output does not consume that bonus and the message appears before research as well as afterward. This makes the visible benefit differ from the actual unlock and application mechanics.

Source: [Technology card](../../../frontend/src/main/java/com/spaceconquest/frontend/TechnologyView.java).

Recommendation: Display actual unlocked applications and implemented effects from authoritative data.

## Working foundations

- Ordinary research start validation checks parent technologies and application prerequisites and rejects unknown targets.
- Recorded application outcomes require decisions, cannot be consumed repeatedly and accumulate accepted multipliers. Complexity has a floor of one. Documented legacy path selection replaces the baseline variant rather than accumulating free upgrades.
- Application progression and pending decisions survive saves. New ship blueprints capture researched hardware and manufacturing modifiers while existing designs retain their captured values.
- Current integration tests exercise industrial output, manufacturing quotes and weapon application improvements.
- The catalog contains 30 technologies and 121 applications, with no duplicate IDs or unresolved prerequisite references in the combined technology/application namespace. This check does not establish that every application has a complete runtime consumer.

## Verification and recommended order

The existing focused suite passed all 21 tests: `ResearchProcessorTest`, `ResearchCommandTest`, `ApplicationRefinementIntegrationTest`, `ApplicationOptimizationIntegrationTest` and `WeaponApplicationOptimizationTest`. Passing tests do not cover the demonstrated funding, salvage or AI application gaps.

The additional read-only probe is [ResearchReviewProbe.java](../../../control/target/ResearchReviewProbe.java). It uses existing compiled classes and the real command and research processors; it does not modify the catalog or campaign saves.

Fix salvage validation and scientist funding first. Then connect AI application development, project reassignment and catalog research costs. Complete exchange only once the core lifecycle is reliable. Use bounded tests for repeated salvage, lost staffing, competing assignments, paused progress and AI application decisions before balancing research speed.

## Implemented fixes

Follow-up on 12 October 2026 addressed all seven findings:

- Disabled unsupported salvage claims and the misleading salvage controls. Completion independently rejects unknown targets and suspends targets with missing prerequisites.
- Moved research after daily payroll, removed empty-system scientist floors and introduced physical paid scientist capacity with proportional shortage allocation. Actual species and education levels affect output; Hive societies use physical scientist cohorts instead of currency payroll.
- Connected AI application discovery, paid refinement, paused-project resumption and one-time outcome decisions.
- Added explicit discovery and refinement costs throughout the catalog and a validated resource policy for fallback costs, outcome probabilities, path modifiers and exchange values. Existing project quotes remain fixed.
- Added queued assignment updates, zero-assignment pause and explicit cancellation with UI controls that remain usable when all workers are reserved.
- Added source-authorized sharing and revocation under existing eligible alliances, prerequisite and source-knowledge checks, a single opening grant and funded speed bonuses that suspend when eligibility is lost.
- Replaced the generic theoretical bonus and fixed progress claims with actual costs, unlocks and configured optimization values.

All 72 focused tests passed across commands, real payroll timing, shortages, mixed-species output, Hive capacity, persistence, exchange suspension and revocation, AI lifecycle, resource edits, JavaFX controls and existing application, economy and combat integrations. The final assignment-shortage adjustment also passed its 20-test command regression subset. Physical salvage recovery, paid exchange negotiation and full research balance remain future work. See [TechnologyMechanics.md](../TechnologyMechanics.md) for current behavior.

## Catalog coherence and development levels review

### Percentage based science allocation

Research projects can store an effort percentage that follows the empire's current funded scientist workforce. Each tick converts the saved percentage into scientist-equivalent effort, preserving fractional contributions so a fully allocated percentage pool uses the full funded workforce even when split across projects. If requested effort exceeds staffing, research output is scaled proportionally. A zero workforce produces no progress while preserving the percentage for later recovery. Fixed headcount assignments remain supported for existing callers. The research UI shows funded headcount, assigned and unassigned scientist-equivalent effort and current per-project funding estimates. Current-format save and reload preserves the effort percentage and accumulated progress. `ResearchEffortTest` covers workforce recovery, shared capacity, progress retention and save reload.

Reviewed on 17 October 2026 through catalog and source inspection. The current catalog has 31 foundations and 188 applications. Including each application's parent foundation, all 219 nodes are reachable with no duplicate IDs or missing prerequisite references. Structural reachability does not establish sensible progression or working application effects. The older counts and test results above describe their original review dates.

The foundation/application distinction, extensive material-production chains and captured hardware generations provide a useful base. However, 101 applications sit under industrial production while robotics, artificial intelligence and biological cloning have no applications directly attached. Some of those fields do enable applications elsewhere. Reorganizing and developing existing applications should precede adding large numbers of new research entries.

### Level-based interpretation (Draft)

Most technologies and applications should have discrete development levels. A possible 1 to 10 range is provisional; the maximum is undecided. Requirements should describe minimum supporting levels for a particular generation. Electronics is a central stepping stone for most equipment and can be needed both to build a factory and to manufacture its products. These are separate requirements. Laser level 4 requiring electronics level 4 and laser level 6 requiring electronics level 6 are illustrative examples, not a universal equality rule.

Machine tools support factory construction and expansion. Target factory level L requires generic metalworking tools level L - 1, such as level 1 tools for a level 2 factory or level 7 tools for a level 8 factory. Factory level means sophistication while size is separate. Sophistication upgrades check the resulting level and size expansion checks the retained level. This does not impose the same machine-tool requirement on ordinary operation or every manufactured product. Level 0 tools can be built without research and enable a level 1 machine-tool factory. Any supported factory level can be constructed directly using the required technology and resources, including transported tools off world. A researched tool level should expose the next generation as the next research target. Additional restrictions such as nanotechnology should apply only at explicitly selected levels. When a restriction is unmet, the next level stays visible and its research control is disabled with the missing prerequisites listed. See [Factory construction prerequisites](../../industry/FactoryApplications.md#factory-construction-prerequisites-draft) and [Machine-tool progression](../Technologies.md#machine-tool-progression). Physical equipment quantities and the mapping to current facility tiers remain implementation questions.

All factory machinery requirements use the same generic metalworking-tool family. Each application declares the minimum tool level and quantity; installed tools transfer from stock into the factory and remain reusable. Transport can supply those tools without local tool production, while research knowledge remains a separate prerequisite.

Refinement should improve a generation's performance, size or cost while preserving its supporting requirements. It should not bypass electronics thresholds or unlock a new generation implicitly. Manufacturing complexity, factory development level and installed production capacity must remain distinct. Current discovered-ID prerequisites and accumulated optimization multipliers do not implement this model. See [Technology mechanics](../TechnologyMechanics.md#development-levels-and-supporting-capabilities-draft).

### Prerequisite findings

| Area | Current catalog finding | Proposed direction |
| --- | --- | --- |
| Geological surveying | Surface seismic work and orbital mapping inherit energy fields and superconductors through geological prospecting | Enable early surface surveying through industrial capabilities and orbital mapping through suitable spacecraft and electronics; reserve advanced requirements for advanced generations |
| Cryogenic stasis | The foundation requires only electricity and its pod has no additional prerequisites | Distinguish industrial cryogenics from biological stasis and add appropriate biological, control and life-support requirements |
| Sensors and defensive guns | Scanners and flak inherit energy fields and superconductors | Distinguish basic optical or radar sensing and conventional defenses from advanced sensors and field-dependent weapons |
| Agriculture and air recycling | Aeroponics requires nanotechnology and algae carbon scrubbing requires energy fields | Use appropriate early pumping, electronics and biological capabilities for basic versions; advanced levels can add further dependencies |
| Genetics | Sequencing, editing and therapy are parallel applications without an explicit application progression | Define appropriate sequencing and treatment prerequisites by application generation |
| Automation | Automated assembly needs only industrial production while robotics and AI lack direct applications | Define mechanical, programmable, robotic and autonomous generations with useful operational consumers |
| Megastructures | Dyson swarms inherit gravitational engineering; space elevators require superconductors without a tether-material application gate | Consider conventional orbital engineering for swarms and explicit tether-material, manufacturing and deployment capabilities for elevators |

These findings recommend a progression review rather than asserting that every basic and advanced version needs a separate application ID. Level-specific capabilities can fill many apparent gaps within existing applications.

### Capability gaps and economic progression

- Thermal management: Define heat exchangers, cooling loops, radiators and advanced heat rejection where they create meaningful equipment constraints. NASA's [Orion overview](https://www.nasa.gov/missions/meet-nasas-orion-spacecraft/) describes radiators and heat exchangers as distinct spacecraft systems.
- Life support and habitation: Connect pressure control, carbon dioxide removal, water recovery and waste treatment into a coherent progression for ships and settlements. Existing industrial processes provide some pieces. NASA's [life-support overview](https://www.nasa.gov/reference/environmental-control-and-life-support-systems-eclss/) describes the related subsystems.
- Electronics, control and navigation: Develop semiconductor manufacturing, flight computers, guidance, communications and autonomous control. Existing electronics and computer applications should gain concrete consumers rather than remaining descriptive promises.
- Power storage and distribution: Connect the batteries application to actual hardware before extending storage, conversion and distribution capabilities.
- Precision manufacturing and maintenance: Define machine tools, precision measurement, equipment assembly and repair capabilities. Keep the proposed machine-tool construction gate distinct from product-specific electronics and manufacturing requirements.
- Research costs and refinement limits: 187 of 188 applications currently use 500 discovery points and 500 refinement points. Review difficulty and repeated improvement by generation while retaining distinct research, construction and operating costs.

### Antimatter fuel and scientific descriptions

The material `antimatter_containment_cell` is explicitly empty hardware containing no antimatter. Its manufacturing recipe consumes superconducting cuprates, Inconel and tungsten. Nevertheless, `antimatter_power_app` selects it as fuel and `PropulsionCatalog` selects it as antimatter-drive propellant. Separate empty hardware, actual antimatter acquisition or production and charged fuel inventory before treating this chain as coherent. Empty container manufacturing must not supply antimatter energy.

The quantum-computer description promises instant communications through entanglement. [IBM's quantum teleportation explanation](https://quantum.cloud.ibm.com/learning/en/modules/computer-science/quantum-teleportation) explicitly requires classical communication and excludes faster-than-light information transfer. If instant communications are intended gameplay, define a separate speculative foundation. Review other speculative descriptions such as near-infinite singularity power for explicit limits and resource costs.

### Recommended order and verification scope

Correct the empty-container fuel inconsistency and define the level and prerequisite data model using the agreed sophistication/size distinction, direct construction and level 0 tool bootstrap. Machine tools are consumed as components of the factory's installed machines; define application-owned quantities for construction, size expansion and sophistication upgrades and review the proposed machine-tool supporting thresholds. Then revise prerequisite placement and develop thermal management, life support and existing electronics, battery and automation applications. Assess progression through the resulting levels before enlarging the catalog.

This follow-up records design direction and source findings only. No Java, catalog data, research costs or simulation behavior changed and no new simulation or test run was performed for this documentation update.

### Antimatter fuel correction

The subsequent implementation separates `contained_antimatter` from empty containment hardware. Generators and drives require actual finite charged stock and cannot consume the empty-cell recipe's output as fuel. Acquisition and charging remain undefined, so ordinary campaign supply is blocked rather than manufactured from empty hardware. Five new boundary tests and the related focused engine checks pass. The broader selection also exposes two unresolved loader and combat test failures. See [Antimatter fuel boundary](../../industry/AntimatterFuel.md) for scope, evidence and remaining work. Development levels and the machine-tool lifecycle remain Draft and have not been implemented by this correction.

### Initial machine-tool implementation

The next implementation adds explicit generation definitions and minimum supporting levels, paid generation research, generation-specific refinement, distinct factory sophistication and size and typed physical machinery receipts. Machine-tool manufacturing defines a research-free level 0 workshop and researched levels 1 and 2 under one application. Direct offworld construction, expansion, sophistication replacement, partial paid construction and current-format reload are covered. The wider prerequisite tree and proposed advanced bands remain Draft. See [Machine-tool development](../../industry/MachineToolDevelopment.md).

The loader fixture now expects the existing 31 foundations and the propulsion-damage fixture supplies actual ammunition and electrical power. Both previously reported failures pass without changing combat behavior.
