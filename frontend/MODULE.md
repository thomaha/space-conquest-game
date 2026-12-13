# Frontend module

Planet navigation labels, filters, sort options, selector accessibility strings, body and system names, material names and technology/application names resolve through the JSON localization catalog using stable field IDs. See [UI localization](../docs/ui/Localization.md).

The diplomacy view lets the player request a construction license from an independent corporation and shows its effective sovereign systems from the current snapshot. Pending requests appear in the shared proposal list and the corporate AI resolves them through the normal command queue.

Read-only frontend previews and diagnostics use a dedicated worker pool rather than the engine common pool. Workers consume immutable game-state snapshots and return data; fleet and independent-ship map coordinates are projected off-thread and coalesced to the latest viewport. All JavaFX control and canvas updates remain on the application thread. The pool is sized to leave processor capacity for simulation and rendering. Set `-Dspaceconquest.frontend.parallelism=N` to tune its worker count for the host.

The normal star-system map renders each currently visible orbital station and individual spacecraft from the immutable game-state snapshot. Live markers are removed when the corresponding asset leaves the snapshot. A destruction effect is shown only when a matching wreck record is known to the player, while the debris marker uses the wreck's saved origin.

The system map gives stars, black holes, planets and moons layered JavaFX vector treatments with lighting, atmosphere and restrained surface detail. It draws planet and moon orbit tracks and refreshes their positions from each immutable game snapshot. Moving ship and station markers interpolate between snapshot positions for presentation, and ship markers point along their recent movement; simulation snapshots remain authoritative. These are deterministic presentation details based on existing body data and do not claim extra simulation properties. Orbital stations and spacecraft use silhouettes that remain legible across zoom levels.

Celestial map palette, atmosphere colors, surface styles and detail strengths are tunable in `celestial_appearance.json`; the renderer consumes that catalog instead of embedding those appearance values in Java.

The selected body's People panel separates subsistence, basic and luxury fulfillment, finer and exclusive food and daily subsistence deaths. Durable ownership remains independently visible. It reads immutable household wellbeing snapshots through existing shared accessible styling and adds no commands or direct state mutation. Missing food-fulfillment snapshots show as not recorded rather than fully met. Unemployment percentages are omitted when no working-age population exists. See [Household requirement groups](../docs/economy/HouseholdNeeds.md).

Industry line summaries show factory installation size separately from production-equipment line scale. Standard line scale is linear from 1 to 100; scenario aggregates can exceed that standard range when representing world-scale capacity.

The People panel shows attained education and job proficiency for each recorded household group. Average attained education is weighted by household headcount and appears once every populated group has a skills record. Local teaching capacity shows paid teachers, the population requirement and coverage adjusted for teacher qualifications.

Household water, sanitation and durable summaries require saved settlement markers for every household group. The panel does not interpret unprocessed defaults as 100% fulfillment or zero inventory.

Planet surface maps assign and label mineral veins from discovered deposits only. Tiles without a known deposit are labelled as unmapped rather than asserted to have no vein.

The empire treasury overview shows treasury credits from the empire record and only shows net flow and debt when an imperial balance sheet exists. Missing ledger values are stated as unrecorded instead of rendered as zero.

The market hub capital card offers a confirmed loan when an owner increases working capital beyond available cash. Lenders are limited to eligible empire and corporation accounts with enough funds and proceeds transfer directly into the selected hub account.

System economy summaries state how many saved municipal body balance sheets their financial totals aggregate. This keeps the scope of a partial set of recorded body ledgers visible beside the totals.

The planetary body selector uses a clamped proportional width so names and controls remain usable at narrow window sizes. Imperial and system revenue and expense cards stack below 900 pixels and return to side-by-side layout when space permits.

The system fiscal workbench wraps its budget, status, preset and action controls and divides policy sliders into proportional label, slider and value columns for narrow layouts.

The system-economy selector wraps its system picker and concise policy description on narrow layouts. Its helper text describes the controls without implying continuous real-time settlement.

National colony and corporation ledger rows wrap their real snapshot fields onto additional lines when the available width is too small for a single horizontal row.

Planetary body selector entries show the snapshot population beside body and system names, and expose the same population in their accessible description.

The planet sidebar uses a virtualized list for body entries so large body catalogs create controls only for visible rows while the list grows with the available viewport. When the view is rebuilt, it restores selection and scrolls the selected body into view.

The planet overview stacks its power and local economy cards below a 760-pixel detail viewport and places the surface map beneath them at full width. Wider views show the cards side by side.

Imperial and system economy contrast checks resolve the card backgrounds and text colors after JavaFX styling, then verify normal text against WCAG AA's 4.5:1 minimum.

Planet overview and People page contrast checks use rendered JavaFX colors on their composited surfaces. The selected-body system name and unmapped surface-vein labels use white text to maintain contrast on highlighted backgrounds.

Planet detail rows allocate label width proportionally to their available row width and allow long labels and values to wrap at narrow view sizes.

Planet and orbital station power summaries display the saved posted electricity tariff from each grid snapshot, so the UI reports the rate used by settlements rather than a separate estimate. Stations without a saved grid show the localized unrecorded state.

The system economy body ledger links each planet or moon to its matching entry on the planet view. Navigation selects the body from the same system before opening the detail page.

Opening a body from the system economy ledger switches the planet view to all bodies first, so uncolonized destinations remain visible and selected even when the previous view used a narrower filter.

The system economy body ledger uses proportional columns with wrapped headers and values, keeping its population and financial fields within the available view width.

Missing body output and tax values are labeled as not recorded and explain the missing balance sheet on hover. Public material totals identify how many saved body balance sheets they include.

Imperial and system revenue cards handle missing ledgers themselves. Even if a future view opens them before settlement, they show the missing-record state instead of formatting placeholder zeros.

Public facility cards show operating cash only when a facility account is present. Before its first recorded operating day, the balance is marked unavailable rather than assumed to be zero.

The selected body's People panel now shows drinking-water fulfillment, sanitation coverage, uncollected wastewater and collection receipts through immutable household snapshots and the shared accessible stylesheet. See [Drinking water and sanitation](../docs/economy/HouseholdWater.md).

The selected body's People panel now reports household goods ownership, collected stock awaiting sale and daily recycling receipts from immutable snapshots. It uses shared accessible styling and adds no manual household orders. See [Household durables and finite recycling](../docs/economy/HouseholdDurables.md).

The celestial-body economy ledger displays each body's settled daily service-supply percentages from immutable municipal snapshots. It uses wrapping labels and the shared accessible stylesheet without adding purchasing controls. See [Material-limited public service delivery](../docs/economy/PublicServiceDelivery.md).

Factory specifications display application-defined passive residence and cap average line throughput accordingly. This calculation is a cosmetic preview; the engine owns paid charges, occupied lines and delivery timing. See [Lithium industry](../docs/industry/LithiumIndustry.md).

The system economy's celestial-body ledger displays public material purchases, recovered tonnes and recycling sales from immutable municipal snapshots. It adds no purchasing controls or state mutations. See [Public material spending and recovery](../docs/economy/PublicMaterialUse.md).

Local commodities displays market composition and credits/kg from the immutable snapshot. Ship previews preserve captured ore lots when constructing cosmetic state copies. See [Ore composition](../docs/industry/OreComposition.md).

The planet Industries page now has a Supply chain tab and a facility-detail link. Immutable background-built diagnostics follow application-defined local producers, display baseline capacities, recorded blockers and stock coverage and compare local production with all-consumer demand. Commodity and facility navigation remain read-only. See [Industry browser](../docs/industry/IndustryBrowser.md).

Factory specifications show application-defined construction crews and reusable team equipment. Pending facility status reads the team's saved allocation or blocker from the snapshot. Team preparation, purchases and payroll remain automatic engine work. See [Shared factory construction](../docs/industry/SharedFactoryConstruction.md).

Refinery operation and supply-contract progress are read-only diagnostics. Manual refinery input selection and supply-contract cancellation controls have been removed; factory production is automatic. Infrastructure decisions and explicit ship and rocket ordering remain available. See [Automatic factory operation](../docs/industry/AutomaticFactoryOperation.md).

Local commodity selection shows a scrollable producer panel with application-defined output capabilities, recorded output and operating status. Producer links open the matching local facility and commodity focus persists across snapshot refreshes. Receipt-only output is distinguished from configured outputs and remote producers are excluded. See [Industry browser](../docs/industry/IndustryBrowser.md).

Recorded input shortages link to an exact material filter in the selected body's Local commodities tab. Commodity focus and return navigation persist across snapshot refreshes. Returning preserves facility filters unless they would hide the originating facility. Zero-stock source materials and generator fuel remain visible, with no procurement commands staged. See [Industry browser](../docs/industry/IndustryBrowser.md).

Public and hive production capacity reports now feed the same facility status and attention display as corporate reports. Hive staffing is described as assigned labor rather than treated as unpaid employees. Reported capacity limits remain separate from settled production receipts and current local stock. See [Industry browser](../docs/industry/IndustryBrowser.md).

The planet facility list combines status, type and search filters. Needs attention uses recorded constraints, paused decisions and staffing shortages; missing reports remain separate. Group attention counts follow the visible rows and refresh with the immutable snapshot. See [Industry browser](../docs/industry/IndustryBrowser.md).

Planet facility entries now show operating status from published receipts, staffing and recorded constraints. Selected details separate the last recorded day's output and blockers from current body-local market stock. Crop growth and unreported transport activity are distinguished from missing production. No forecasts or state mutations run in the view. See [Industry browser](../docs/industry/IndustryBrowser.md).

Industry lists now group application-defined factories, farms, mines, power plants and transport facilities. Percentage columns and viewport-based height expand the lists with resolution. AccessibleUi provides shared control styling across registered overlays and the menu bar; resolved-color checks cover commodity headers, ordinary text, hover and selection. See [Industry browser](../docs/industry/IndustryBrowser.md).

The planet Industries page in EmpireView now embeds PlanetIndustryPanel with existing factories, a body-locked build catalog and local commodities. Factory detail cards retain their realized finances and existing controls. Market stock, factory-held stock and last-day production and sales are distinct; other planets and orbital markets are excluded. Per-body selections survive snapshot refreshes. The standalone IndustryView remains an unlinked legacy shell; navigation uses the planet page. See [Industry browser](../docs/industry/IndustryBrowser.md).

Planet Industries includes a body-local Transportation tab. It shows surface-to-orbit providers and capacity from infrastructure and paid-work snapshots, places direct surface mass-driver freight controls there and offers space-elevator construction through the transport catalog. Launch-service build choices require their matching researched application and local construction materials. See [Industry browser](../docs/industry/IndustryBrowser.md).

Industry cards distinguish factory generation from size and include the common size multiplier in displayed capacity. Rendering continues to consume immutable snapshots. See [Regression verification](../docs/development/RegressionVerification.md).

The generic generation selector exposes uranium and thorium ore mining at generation 1 with sizes 1 to 10. Actions continue through shared queued commands. See [Radioactive ore mining development](../docs/industry/RadioactiveMiningDevelopment.md).

The generic generation selector exposes methane-ice extraction and methane liquefaction at generation 1 with sizes 1 to 10. Actions continue through shared queued commands. See [Methane fuel factory development](../docs/industry/MethaneFuelDevelopment.md).

The generic generation selector exposes uranium refining, thorium refining and water isotope separation at generation 1 and sizes 1 to 10. Actions continue through shared queued commands. See [Nuclear fuel factory development](../docs/industry/NuclearFuelDevelopment.md).

The generic generation selector exposes hydrocarbon extraction, RP-1 refining and hydrogen and oxygen liquefaction at generation 1 with sizes 1 to 10. Actions continue to queue shared commands. See [Fuel factory development](../docs/industry/FuelFactoryDevelopment.md).

The generic generation selector exposes rare-earth mining and separation plus consumer-goods and luxury-goods manufacturing at generation 1 with sizes 1 to 10. Actions remain queued through shared commands. See [Rare-earth and consumer factory development](../docs/industry/ConsumerFactoryDevelopment.md).

The existing generation selector exposes nitrate, phosphate and potash mining at generation 1 with sizes 1 to 10 through application data. Construction continues to queue shared commands. See [Fertilizer mining development](../docs/industry/FertilizerFactoryDevelopment.md).

The generic generation panel discovers all four cultivation applications, food processing and biomass processing at generation 1 and sizes 1 to 10. Actions remain queued against snapshots. See [Food and cultivation development](../docs/industry/FoodFactoryDevelopment.md).

The generic generation panel discovers ice mining, surface-water treatment, ice treatment and electrolysis at generation 1 and sizes 1 to 10. Actions remain queued against snapshots. See [Water factory development](../docs/industry/WaterFactoryDevelopment.md).

The generic generation panel discovers developed power capabilities alongside material recipes and offers all eight grid power applications at generation 1 and sizes 1 to 10. Actions remain queued commands against snapshots. See [Power factory development](../docs/industry/PowerFactoryDevelopment.md).

The generic generation panel discovers iron ore, copper ore, aluminum ore, silicates and carbon mining from application data and exposes generation 1 at sizes 1 to 10. See [Mining factory development](../docs/industry/MiningFactoryDevelopment.md).

The generic generation panel also discovers copper, aluminum and silicon refining, with generation 1 and sizes 1 to 10. See [Copper, aluminum and silicon factory development](../docs/industry/NonferrousFactoryDevelopment.md).

The generic generation panel discovers iron smelting and steel alloying from application data and offers their generation 1 factories at sizes 1 to 10. See [Iron and steel factory development](../docs/industry/MetalFactoryDevelopment.md).

DevelopedFactoryCard provides snapshot-only generation, size, research and construction controls in the industry page. Catalog loading and stock quotes run asynchronously. Actions stage commands and stale snapshots cannot submit through the panel. See [Machine-tool development](../docs/industry/MachineToolDevelopment.md).

Standing geological surveys now repeat paid fieldwork and automated orbital mapping. Research defines equipment and work, explorers use normal travel and electrical reserves and finite hidden deposits are seeded during galaxy generation. Teams, coverage and blockers survive current-format saves. See [Continuous geological surveying](../docs/industry/GeologicalProspecting.md).

Fleet management lists asteroid belts as local destinations. At a belt, the belt logistics card reads discovered finite lots, mining-order progress, base capacity, assayed ore and fuel reserves from the immutable snapshot. Mining-order diagnostics show the active deposit or prospecting target, planned return service while extracting, route destination, cargo, protected fuel reserve and specific service wait reasons. The belt economics summary groups realized direct miner sales and estimated miner fuel by resource alongside realized base-freight route results. Mining orders run autonomously after assignment: ships move between physical lots, then use the nearest owned base with capacity or a commercial hub able to buy their ore and refuel from compatible local stock. Players can order their own installed mining ships to search for any resource or prefer a specific resource; corporate extraction ships receive orders from the corporate simulation and favor belts with owned bases when available. Base fuel deposit and ship refueling controls stage commands and reject stale snapshots. See [Continuous geological surveying](../docs/industry/GeologicalProspecting.md).

Public AI can now develop a source on another controlled world when local production is unavailable. Saved plans fund source-market procurement once, guide research and construction and reserve or request transport. Exhausted extraction jobs can move to viable local machinery through ordinary payroll. The industry inspector shows plan blockers. See [AI supply-chain investment](../docs/ai/AISupplyChains.md).

Public AI can now expand undersized suppliers and choose another local application when a feedstock path is exhausted. A paid offworld production-to-sale campaign crosses a transit save/reload. The industry page exposes investment blockers through asynchronous snapshot inspection. The corporate investment lifecycle regression is fixed without balancing profitability. See [AI supply-chain investment](../docs/ai/AISupplyChains.md).

Launch services and shipyard discovery now consume researchable infrastructure capabilities, construction bills and application gates. Paid crew work, skill and automation now limit service throughput. Quotes include payroll, maintenance, tax and replacement reserves. Paid launch resources and delivered cargo survive current-format saves. The orbital refuelling preflight regression is fixed. See [Infrastructure applications](../docs/industry/InfrastructureApplications.md).

All 100 material-production recipes now own their process, equipment, construction and operating definitions on researchable applications. Catalog checks cover material paths, elemental conservation and physical market delivery. See [Production coverage review](../docs/industry/reports/ProductionCoverageReview.md).

Operating decisions now retain measured resource constraints for immutable rendering. Procurement includes upstream process delays and funded byproduct inputs. Seasonal receipts and actual offworld return voyages are audited without tuning profitability. See [Supply-chain diagnostics](../docs/economy/SupplyChainDiagnostics.md).

Daily business settlement now pays maintenance and carrier services, tracks unpaid invoices and holds replacement cash separately. Private operating decisions and funded local supply contracts use actual resources and buyer money. Three-year probes expose continuing losses and enclosed-food shortages. See [BusinessOperations.md](../docs/economy/BusinessOperations.md) and [BusinessEconomicsReport.md](../docs/economy/reports/BusinessEconomicsReport.md).

Existing market views render the supply-aware prices published in immutable tick snapshots. Plant cards show recorded generation and actual sales revenue without inferring sold kWh from the old fixed tariff. Pricing and route forecasting remain engine work. See [SupplyPricing.md](../docs/economy/SupplyPricing.md).

FarmingProductionCard also renders application-defined enclosure volume, footprint, water recovery, utility energy, environmental losses and reserved station slots from the injected snapshot. See [ControlledCultivation.md](../docs/industry/ControlledCultivation.md).

FarmingProductionCard displays application-defined land use, saved growing progress and site availability from the injected snapshot. Farm products and factory inputs remain visible through the shared industry cards. See [FarmingProduction.md](../docs/industry/FarmingProduction.md).

Industry cards show declared local source inputs, pooled equipment capacity and installed line count. Fractional process energy remains visible for water treatment. Refineries display finite storage for their captured line count. Rendering reads application data and immutable equipment snapshots. See [ProcessSources.md](../docs/industry/ProcessSources.md).

Migrated factory names and required operator professions come from application data. Typed process construction choices are discovered from the catalog and construction progress displays work units. Legacy construction choices remain migration gaps recorded in [FactoryApplications.md](../docs/industry/FactoryApplications.md).

RefineryRecoveryCard renders active recovery costs, products and elemental tailings from immutable snapshots. Fresh-input and retained-lot choices use tracked commands with stale-snapshot guards. The construction selector includes rare-earth separation. See [RefineryRecovery.md](../docs/industry/RefineryRecovery.md).

DevelopedFactoryCard shows a selected-body recovery quote with saleable stock and disposal residue for owned facilities and stages feasible decommissioning through the command queue. Quotes run in the background and reject stale snapshots. See [FactoryApplications.md](../docs/industry/FactoryApplications.md).

Empire industry cards render captured process capacity, baseline recipe work and energy, operator proficiency and automation. The industry construction selector includes iron smelting and steel alloying with their required professions. Actions remain queued and rendering uses immutable facility records. See [ProductionWork.md](../docs/industry/ProductionWork.md).

ShipRefitCard now exposes the Ship upgrades and retirement panel with tracked cancellation and saved consumed-input and fee details. ShipRetirementCard computes guarded background recovery quotes and stages paid retirement through the command queue. Rendering uses immutable snapshots and rejects stale selections, snapshots and completion results. See [ShipRetirement.md](../docs/ships/ShipRetirement.md).

ShipRefitCard stages individual or fleet refits through HumanController's tracked command queue after a background quote. When an explicit preview finds an unaffordable refit, it computes eligible lender offers in the background and presents the existing loan confirmation on Start. Fleet loans cover the aggregate bill and save escrow separately on each ship's order. Snapshot and selection guards invalidate outdated actions. The card renders saved escrow progress and cancellation returns unused funds. See [ShipRefits.md](../docs/ships/ShipRefits.md).

ShipRefitCard adds a current-yard upgrade preview to the fleet view with owned ship/model selectors, component changes, separate work and cost estimates and preparation requirements. Quotes run off the JavaFX thread and reject stale requests or snapshots. ShipRefitCardTest covers rendering, ownership and asynchronous result guards. See [ShipRefits.md](../docs/ships/ShipRefits.md).

ShipDesignerView preserves matching installation identities when editing a blueprint and renders separate frame, armor, equipment and installation work from immutable captured receipts. Ordinary design commands still commit changes at the tick. Installation IDs are internal identity metadata rather than class-specific hardpoints. See [ShipAssembly.md](../docs/ships/ShipAssembly.md).

ShipDesignerView exposes freely selected hull capacity with its current research limit. Cargo-hold, tank, battery and combat equipment counts use the available general capacity rather than class-specific mounts. Registration and updates stage immutable specifications through existing commands. Model names and roles do not impose hull sizes. See [ShipDesign.md](../docs/ships/ShipDesign.md).

ShipyardEconomyCard displays saved pending deployment purpose and preparation status from ShipyardLedger and ShipyardDiagnostics includes build purpose. Rendering does not purchase supplies, rank targets or modify mission state. See [AIShipDeployment.md](../docs/ai/AIShipDeployment.md).

The empire economy view includes ShipyardEconomyCard with affiliated queue progress, fees, saved blockers, completed work history and current operator profit tax. ShipyardDiagnostics supplies immutable snapshot-only rows using settled capacity. Display counts are bounded and no purchase, travel forecast or mutation runs in the card. ShipyardEconomyCardTest checks owner filtering and receipt and blocker rendering. See [ShipyardAccounting.md](../docs/ships/ShipyardAccounting.md).

TradeLegStatusCard displays the saved facility supply staging explanation and recognizes the source hub as the next empty-trip port. Diagnostics remain cosmetic and asynchronous; the view performs no state mutation. TradeLegStatusCardTest covers the staging explanation.

Current save and load actions use the reset version 1 format through SaveGameManager. Earlier development formats are rejected by the manager. See [SaveFormat.md](../docs/development/SaveFormat.md).

The weapon service panel labels current recovery requirements and renders specific paid staffing, station power, material, ammunition and component damage explanations from control quotes. Existing background snapshot guards remain authoritative. Tactical playback receives expanded TARGET_SELECTION descriptions, including single-target and fallback choices, through existing detailed actions.

CombatTargetingHistoryCard shows the selected owned fleet's latest three encounters and the last twelve saved targeting decisions per encounter. Formatting reads bounded immutable receipts without forecasting or simulation on the JavaFX thread. Older records explain the absent trace. Owner and participant filters exclude unrelated history; expansion survives snapshot refresh through the existing fleet panel keys.

FleetServiceStatusCard shows paused mission, service destination, readiness blockers and the latest eight owned fleet service events. Inspection runs lazily in the background and rejects stale snapshot results. Receipts show actual resources, grid input and net spending. FleetServiceStatusCardTest checks rendering, stale results and failures. See [CombatModules.md](../docs/combat/CombatModules.md#fleet-readiness-and-resupply).

FleetInterceptCard labels saved weapon resupply waits and returns using immutable recovery snapshots. Existing queued cancellation removes saved pursuit intent while committed travel continues. See [CombatModules.md](../docs/combat/CombatModules.md#fleet-readiness-and-resupply).

SurfaceCombatHistoryRows shows up to five recent owned-participant surface encounters in the planet battery panel, including actual paid shots, stores spent, damage and funded withdrawal. Historical battery receipts survive dismantling and legacy entries explain missing details. Formatting and inspection run in the existing background path and expose no mutation. See [CombatModules.md](../docs/combat/CombatModules.md).

PlanetDetailView adds a lazy Surface batteries panel using the selected body and player owner. Shared AuxiliarySupplyCard and AuxiliaryBuildRows overloads offer diagnostics, tracked purchases, dismantling and battery construction without a landed fleet. Charging still requires an actual owned surface ship. Owner, body and snapshot guards reject stale background results and actions while expansion persists per body. Carrier craft remain fleet controls. PlanetBatteryPanelTest verifies access, physical sources and command revalidation. See [CombatModules.md](../docs/combat/CombatModules.md#auxiliary-weapon-supplies).

BatteryStatusRows formats immutable firing and repair diagnostics within AuxiliarySupplyCard's existing lazy background inspection. The surface panel shows funded shots, range, upkeep, condition, projected restoration and blockers with first-job shortages. It labels range and live contact as combat gates and next-tick paid staffing as authoritative. Existing snapshot guards prevent stale background results from reaching the current panel. See [CombatModules.md](../docs/combat/CombatModules.md#auxiliary-weapon-supplies).

AuxiliarySupplyCard explains automatic paid surface-yard repairs and stages tracked DismantleBatteryCommand actions. Buttons state permanent removal with discarded stores and no refund. Destroyed batteries expose dismantling instead of resupply. Slot release is reported only after command execution; existing snapshot and duplicate-click guards remain in use. See [CombatModules.md](../docs/combat/CombatModules.md#auxiliary-weapon-supplies).

AuxiliarySupplyCard reads saved wing and battery supplies, captured storage limits, battery damage and pending build progress from snapshots. AuxiliaryBuildRows quotes researched one-unit surface-yard orders in the background. Tracked commands stage construction and paid resupply; changed snapshots reject old actions and duplicate clicks are disabled. Order acceptance does not claim completed construction. The generic designer exposes application-defined military hangars. See [CombatModules.md](../docs/combat/CombatModules.md#auxiliary-weapon-supplies).

ShipDesignerView reads WeaponSalvo round energy from application-derived modules, including every configured projectile launch. Application descriptions distinguish per-launch and per-salvo costs. See [CombatModules.md](../docs/combat/CombatModules.md#weapon-consumer-audit).

FleetWeaponStatusCard adds lazy background readiness and local resupply quotes to fleet cards. It preserves expansion, rejects stale results and purchase clicks and stages tracked one-round cargo commands. Larger purchases retain existing supply controls. See [CombatModules.md](../docs/combat/CombatModules.md#fleet-readiness-and-resupply).

Existing snapshot-backed fleet round counts and application-driven designer descriptions show cannon ammunition. Queued cargo commands purchase and load finite stock; views do not create rounds. See [CombatModules.md](../docs/combat/CombatModules.md#cannon-ammunition).

New particle-beam and ion weapon modules use the existing application ownership, immutable blueprint and queued design paths. Pulse-laser descriptions and previews read captured application data. Tactical visuals distinguish immediate delivery from projectiles using immutable engine output. See [CombatModules.md](../docs/combat/CombatModules.md#per-weapon-delivery-and-impact).

ShipDesignerView derives combat descriptions and numerical previews from application-defined optimized hardware. FleetManagementView derives ammunition resource names and whole cartridge counts from saved combat modules. Both use snapshots and ordinary queued commands. Weapon-specific numbers are not duplicated in the UI. See [CombatModules.md](../docs/combat/CombatModules.md#application-defined-capabilities).

ShipDesignerView exposes researched ion point-defense counts through the existing snapshot and queued design flow. Its tooltip explains particle-beam development, defensive range, whole capacity, idle demand and paid shot energy. Generic previews include installed ion electrical demand. The view supplies no interception or free power. See [CombatModules.md](../docs/combat/CombatModules.md#ion-point-defense).

ShipDesignerView adds researched mass-driver point defense through ordinary component counts and typed defensive energy previews. Its tooltip explains matching development, shorter range, finite cartridge use and paid work. FleetManagementView shows whole kinetic cartridges from snapshots. Existing queued cargo supplies purchase and load manufactured stock without frontend mutations. See [CombatModules.md](../docs/combat/CombatModules.md#kinetic-point-defense).

ShipDesignerView exposes researched laser point-defense mounts through ordinary component counts. Normal power includes defensive idle draw and full combat power includes maximum active defensive shots. The tooltip identifies matching laser development, range, whole capacity, paid energy, damage and operation while evading. Saving uses existing queued design commands and views supply no free defense. See [CombatModules.md](../docs/combat/CombatModules.md#weapon-specific-point-defense).

ShipDesignerView exposes the researched guided missile launcher through ordinary component counts and includes idle and full launch power in previews. Its tooltip explains whole cargo cartridges, delayed impacts and live guidance. FleetManagementView displays whole carried missile rounds from snapshots. Existing queued cargo supplies purchase and load manufactured stock; the view never creates ammunition or spends energy. See [CombatModules.md](../docs/combat/CombatModules.md#missile-weapons).

FleetInterceptCard explains funded firing offsets with matched arrival velocity for detected coasts around the same body. The tooltip stages no extra mutation and planning remains tick-owned. See [InterceptOrders.md](../docs/combat/InterceptOrders.md#moving-stand-off-around-a-body).

FleetInterceptCard explains that a range advantage may use a funded stand-off parking orbit around the same body. Planning and payment remain on the engine tick. See [InterceptOrders.md](../docs/combat/InterceptOrders.md#funded-stand-off-parking).

ShipDesignerView weapon tooltips show provisional maximum range and distinguish live sensor contact from actual firing separation. FleetInterceptCard explains engagement before rendezvous, avoiding new approaches within reach and continued physical motion after commitment. These are snapshot descriptions; range, payment and travel decisions remain on the engine tick. See [CombatModules.md](../docs/combat/CombatModules.md#weapon-engagement-ranges).

FleetShieldPolicyCard offers automatic, always charge and conserve energy choices and stages SetFleetShieldPolicyCommand. It shows the authoritative snapshot's current policy and recharge eligibility reason from a background query with stale-response guards. Local selection does not change charging before tick execution. The card explains reserve and power limits plus combat conservation. SensorContactCard attributes remembered-threat recharge eligibility only to automatic policy. See [CombatModules.md](../docs/combat/CombatModules.md#fleet-shield-policy).

SensorContactCard adds expandable read-only contact panels to fleet cards and the galaxy map's selected system or fleet. Immutable presentation records distinguish live detections from stored lost contacts with observation day, age, system coordinates and uncertainty radius. Only live detections resolve current fleet names and positions. Fleet panels explain remembered-threat power priorities and blocked escape return. Coverage and safety queries run off the FX thread with request and snapshot guards; expansion survives tick refreshes. The panel stages no commands and existing interception choices still validate live coverage. See [SensorModules.md](../docs/ships/SensorModules.md#contact-display).

ShipPowerCard separates critical upkeep from equipment idle load and displays services switched off by authoritative power allocation. FleetRepairStatus reports workshop shedding as a provider blocker. The UI reads immutable power snapshots without switching hardware or allocating energy. See [ShipRepairs.md](../docs/ships/ShipRepairs.md#power-load-shedding).

FleetRepairStatusCard adds a read-only expandable panel to each fleet card. Immutable FleetRepairStatus diagnostics show damage, per-recipient priorities, workshop capacity, actual current-store funded work, first-recipe shortages, power or freight blockers, physically docked first-job base quotes and saved recovery missions. Calculations run off the JavaFX thread only for expanded panels. Expansion survives tick refreshes and request and snapshot identity guards reject stale results. No action mutates stores, orders or repairs. FleetRepairStatusCardTest checks rendering, lazy evaluation, expansion persistence, stale responses and failure feedback. See [ShipRepairs.md](../docs/ships/ShipRepairs.md#fleet-repair-status).

ShipDesignerView shows normal-operation kW and daily kWh, powered-travel demand, full-combat kW and energy per current tactical round. The combat requirement includes all healthy weapon salvos and maximum shield recharge; a separate combined figure adds propulsion. Rated fueled generation, solar at Earth flux and battery discharge appear alongside demand. These light local previews use selected optimized module stats and captured electrical profiles, remain available when physics validation rejects a draft and update with module choices. They assume full preserved cargo, healthy hardware and no passengers; occupancy adds upkeep and full shields stop optional charging. No preview spends energy or changes design validity. See [CombatModules.md](../docs/combat/CombatModules.md#designer-power-requirements).

ShipDesignerView shows each weapon's salvo kWh, continuous maintenance distinction and combat power priority in researched weapon tooltips. It explains that limited power reduces firing and shield recharge follows funded shots. These are snapshot-backed descriptions; only engine combat accounting consumes stores. See [CombatModules.md](../docs/combat/CombatModules.md#funded-weapon-firing).

ShipDesignerView explains shield capacity, damaged recharge rate, electrical cost, reserve priority and quiet-travel energy saving in the emitter tooltip. This is snapshot guidance only; authoritative charging runs through engine power accounting. See [CombatModules.md](../docs/combat/CombatModules.md#powered-shield-recharge).

FleetGuardCard and FleetEscortCard show assignments paused for repair and keep validated cancellation controls available. FleetInterceptCard shows onboard or base repair recovery separately from an active pursuit. These snapshot-backed controls stage existing commands; no view repairs ships or changes paid travel. See [FleetProtection.md](../docs/combat/FleetProtection.md).

OrbitalStationView offers a snapshot-validated base repair workshop build button with shared capacity, labor and material guidance. The action stages AddStationModuleCommand. Repairs and all payment or inventory changes remain on the engine tick. See [BaseRepairs.md](../docs/ships/BaseRepairs.md).

ShipDesignerView offers researched repair workshop counts alongside combat equipment. Its tooltip explains self-first fleet repair, host materials, daily capacity and protection of trade-assigned freight. Installed counts remain visible when editing unused designs. Snapshot-based previews include mass and power while saving stages existing design commands. Execution stays on the engine tick. See [ShipRepairs.md](../docs/ships/ShipRepairs.md).

ShipDesignerView offers researched cannon, laser, mass-driver and shield-emitter counts from the injected snapshot. Local previews include their module costs and electrical demand. Existing counts remain visible when editing unused designs and saving stages the ordinary design or update command. The UI does not add equipment directly to ships. See [CombatModules.md](../docs/combat/CombatModules.md).

DiplomacyView adds a snapshot-only SensorSharingCard with imperial proposal, acceptance, rejection, withdrawal and revocation controls. Corporation partners use the same explicit agreement flow. All actions stage commands. The galaxy map continues to consume the empire's common current fog-of-war contacts, now including authorized corporate and diplomatic sensor contributors. SensorSharingCardTest verifies queued changes.

FleetInterceptCard reads the injected snapshot to offer currently detected hostile fleet targets and stages intercept or cancellation commands. Physical travel planning stays on the simulation tick. Its tooltip identifies supported straight-line, stellar and same-body planetary or lunar coast rendezvous, waiting for other moving targets and ending pursuit on lost contact. See [InterceptOrders.md](../docs/combat/InterceptOrders.md).
## Frontend module rules

OrbitalTravelCard identifies orbital phasing in direct and saved post-capture station approach previews. The label derives from the saved short burns and longer coast; numerical planning stays on the existing asynchronous preview worker.

OrbitalTravelCard's asynchronous local departure preview accepts completed circular body recovery. Existing local destination controls can queue docking or same-body parking transfers. The asynchronous preview identifies both direct and post-capture station rendezvous, its duration and position and velocity matching. Other drifting fleets remain blocked. Orbital status reads saved sourceMotion directly, avoiding numerical propagation on the JavaFX thread. Waiting cancellation and failed approach feedback describe the retained physical coast rather than a fictitious return to a departure base.

The intercept tooltip identifies stellar-coast support. The shared recovery controls offer radius in AU for stellar flights or parking altitude in km for planetary and lunar flights, plus current phase. They read immutable physical initial state without converting the injected snapshot. Funded previews run asynchronously and stale results are discarded. RecoverOrbitalTravelCommand captures the expected gravity frame and recomputes readiness on execution. Immediate thrust cancellation also stages a tracked command. Completion remains a moving circular coast and docking requires a separate maneuver. OrbitalControlsTest verifies queued cancellation, failed-capture controls, Earth and Moon altitude units and preserved physical state. FleetManagementView labels body-relative velocity with the saved frame.

Fleet and power cards identify system-space vector maneuvers and drift without describing their projected progress as an actual on-route position. The intercept tooltip includes sideways deep-space approaches. Physical vector state is an immutable engine snapshot record; assignment still queues a command.
- This package is purely responsible for rendering the UI.
- All structural player assignments must be backed by actual game data. You are forbidden from allowing a player to assign more resources (e.g., scientists) than are actively available in the empire data model.

This module serves as the entry point and user interface for the Space Conquest Game, powered by the FXGL game engine.
All data presented must be tied to the actual data in the game world. Such that the number of total scientists shown in the Technology view must reflect the number of actual scientists available in the empire and the data in the economy view must reflect the actual production and consumption of resources in the empire.
All assignments made must be backed by actual data in the game world. Example: you cannot assign more scientists to perform research than available in the empire.

## Key components

- ShipDesignerView offers researched sensor modules and preserves installed sensor choices during blueprint editing. OrbitalStationView queues catalog sensor construction. GalaxyCanvasView renders and selects only owned fleets or current detected foreign contacts. These controls use snapshots and staged commands. See [SensorModules.md](../docs/ships/SensorModules.md).

- `FleetEscortCard` stages attachment of an idle owned military fleet to a co-located owned convoy or detachment of its surviving escort ships. The protected fleet retains its identity and route while all ships share actual travel and combat. Controls read snapshots and use existing validated formation commands on the tick.

- `FleetGuardCard` offers guard and cancellation commands for owned military fleets and valid objects at their current site. Controls read the injected snapshot and stage commands for the next tick. Existing travel controls move a ship to an object before guarding; the card performs no pathfinding or movement.

- `HubStockTargetCard` adds per-material reorder and target quantities to controlled commercial hub cards. It displays persisted refill intent and queues validated settings for the next tick without mutating the injected snapshot. See [HubStockTargets.md](../docs/economy/HubStockTargets.md).

- `HubFuelStockSuggestionCard` offers editable departure, demand, supplier cycle and delay inputs. Snapshot demand uses the higher of modeled demand and rolling withdrawals with stockout warnings. Estimation runs asynchronously with stale-response guards. A reviewed mixture queues one atomic command and combined storage overcommitment disables application. Planning records are immutable and never modify simulation state.

- `HubFuelCoverageCard` displays usable fuel, limiting ingredients, actual paid inbound, requests and source stock from immutable `HubFuelCoverage` records. Ingredient history shows rolling withdrawals, deliveries, observed days and stockout days over the last 30 completed days. Background responses cannot replace a newer selection and per-hub selection survives tick refreshes. Directed suppliers are separated from potential roaming routes; warnings remain advisory rather than promising safe funded delivery. The card has no mutation controls.

- Fleet cards show interrupted physical local flight and actual drift velocity from immutable location snapshots. Recovery controls stage the same validated command and distinguish newly funded local braking from older prepaid resumption. Physical forecasts remain bounded engine calculations; UI controls do not mutate trajectory or reserves. See [LocalTravel.md](../docs/travel/LocalTravel.md).
- The commercial hub workbench offers optional roaming trade and disables predefined destination and material selection in that mode. Route rows identify their mode, display every carried manifest material and quantity and show tick-owned profit estimates or waiting messages. The kg/load setting caps the whole shipment, including mixed baskets. Candidate sizing and trade simulations run on the engine tick rather than the JavaFX application thread.
- `TradeLegStatusCard` calculates next-leg blockers and compatible destination refill stock asynchronously from the injected snapshot. It stages no purchases and leaves authoritative decisions to the trade tick. Return readiness remains an optional advisory preview.
- `TankerDesignCard` previews researched tanker presets off the FX thread and stages authoritative blueprint registration. `ShipSupplyStorageCard` displays inventory and receipts, loads paid fuel and appends electrical, propellant or reactor feed deliveries. Each pending order can be cancelled separately. `FleetDeparturePreviewCard` calculates combined schedules, destination stores and immediate return reserves asynchronously from immutable snapshots. See [FleetSupply.md](../docs/ships/FleetSupply.md).
- `FleetFuelSharingCard` selects supplier and receiver ships, supply type, target fill and supplier reserve. Preview calculations run off the JavaFX thread; tracked commands report actual execution or rejection. See [FleetSupply.md](../docs/ships/FleetSupply.md).
- `FleetOrganizationCard` provides snapshot-based fleet and ship selection, transfers, merges, named detachments and renaming. It stages tracked commands and reports actual next-tick execution or rejection. It accepts combat and civilian ship roles and only offers the player's fleets.
- `RescueFeedbackCard` displays the latest persisted rescue status on donor and receiver cards, including planned contact time during approach and distinct delivery, missed contact, changed-stock and power-failure results. `ShipPowerCard` shows authoritative recovery blockers or readiness after delivery.
- `RescueRendezvousCard` offers donor selection and a requested supply transfer for disabled sublight ships. It reads the injected snapshot and stages `RescueFleetCommand`. Fleet status distinguishes rescue approach from destination recovery; existing supply controls also work at matched coasting contact.
- Fleet ship power cards display per-material equivalent unpowered cargo hours and cargo lost on the last tick from the injected snapshot.
- `ShipSupplyTransferCard`: Fleet ship cards offer same-owner emergency resupply from nearby ship cargo or compatible tanks. Controls select the donor, supply, source and total mixture mass and stage the validated transfer for the next tick. Legacy electrical designs can still receive recognized main-drive supplies.
- `FleetDeparturePreviewCard`: Shows snapshot-based travel times, speed, propellant, drive reactor fuel, surface launch charges and electrical energy and arrival reserves. Electrical failures retain their explanation while disabling departure. Legacy electrical behavior is identified explicitly.
- `ShipPowerCard`: Displays battery charge, separate generator materials, active loads, solar output, relative stellar illumination and outage history. Local solar output uses the transfer illumination envelope. Arrays can change while traveling in space; atmospheric transfers reject deployment. Interrupted fleets show coasting or paused progress with snapshot-validated recovery controls. Missing booked passenger supplies disable recovery and display a restocking or valid-stasis requirement. Resupply, charging, deployment and recovery stage commands.
- `StationsTab` in the Empire orbital assets page and `OrbitalStationView` display station power, relative stellar illumination and stored battery charge from the injected snapshot. Power module construction choices come from researched application data, including solar arrays, batteries and fueled reactors. Stored charge contributes to station module availability during daily power deficits. Solar output uses the same illumination factor as ships and planetary solar plants.
- The ship designer defaults to solar arrays when electricity and solar power are researched, otherwise chemical generation. Fission reactors require nuclear fission research. Workbench designs include a battery and the selected fueled source's dedicated storage. Power selection changes snapshot previews and is retained when editing an existing design.
- Ship designer calculations use `ShipBlueprintFactory` on the injected snapshot. Registration and editing commands carry immutable component choices; calculated stats are previews. Designs used by ships or active construction orders cannot be edited.
- `Main`: The FXGL entry point. It starts with an empty world and open game menu, then renders a generated or loaded campaign. Express Terran launch generates 50 systems with three distinct non-human starting empires on separate homeworlds.
- `GameHud`: Builds and positions all UI overlays (menubar, zoom controls, goto, page overlays).
- `Menubar`: Top bar with the sector buttons, the time view and the game pause/resume handling for pages.
- `CameraController`: Zoom, focus and goto navigation on the galaxy map.
- `SolarSystemRenderer` / `GalaxyRegistry`: Renders solar systems and keeps track of rendered entities.
- `TechnologyView`, `GalaxyListView`, `GameMenuView`: The base page overlays opened from the menubar.
- The technology page displays pending application outcomes and resolved refinement cycles. It stages refinement research, path choices and prototype acceptance or discard through commands. Industry cards show required and available manufacturing complexity and identify paused production. Ship designer previews show captured stasis capacity alongside manufacturing quotes.
- `EmpireView`: Modular tabbed management hub featuring Imperial economy, Imperial cabinet governance, a planetary body explorer with overview, people and industries pages, sovereign orbital stations and shipyards, private corporation registry and imperial megastructures.
- Ship and orbital station cards include read-only atmosphere resupply outlooks derived from the current game snapshot and application-defined fill, leakage and resident breathing requirements. Docked ships can load station cargo through staged transfer commands.
- `PlanetaryBodyEntry`: Adapter model encapsulating planetary and moon characteristics, colonization status, habitability and sorting attributes.
- `CorporateView`: UI panel displaying registered private corporations, liquid capital, shortcomings and fleets.
- `DiplomacyView`: UI panel displaying galactic diplomatic relations, treaties, influence values and bilateral stances.
- `CommercialHubView`: UI panel displaying active commercial hubs, commodity spot prices, supply-demand bars, shortcoming scores and trade routes assigned to real available cargo ships with paid cargo cost and modeled trading results.
- `FleetManagementView` and `GalaxyCanvasView`: Show exact fleet sites and travel progress; the canvas places markers at system, body, moon or station positions and interpolates journeys.
- `ShipDesignerView`: UI panel providing an overview of registered blueprints, editing for empire-owned designs, researched propulsion choices, a propellant tank, module slots, live physics validation, estimated material requirements and standardized shipyard labor-hours. Registration and edits are staged as commands with explicit execution receipts. Snapshot refreshes read completed receipts without blocking and show confirmation, rejection, cancellation or failure. Blueprint contents and turn changes alone do not confirm a submission.
- `FleetManagementView`: UI panel showing live empire designs by name and role in the ship construction selector, selected-yard material stock and price readiness, estimated bill cost and minimum work time, ship construction progress, paid cargo loading, drive-specific propellant and reactor-fuel choices and explicit offworld passenger bookings on surface ships. Yard status includes actual paid workers, technology-adjusted orbital worker requirements and daily wage costs. Newly registered or edited designs are available for construction immediately. During total war it can also load public soldiers onto troop transports and stage an invasion after arrival.
- `PlanetDetailView`: UI panel displaying celestial prospecting data, mineral veins, power grid balances and local megastructures.
- `IndustryView`: UI panel displaying facilities, tier scaling work and consumed construction materials, active recipes and the refinement catalog. Surface shipyard cards include allocated jobs, actual payroll hires and wage costs, local staffing capacity and controls for changing the persistent allocation.

Planetary industry entry and transport-facility construction choices use the shared territorial-access policy, so accepted construction licenses and declared total war expose the same options as direct system control. Market assignment and terraforming remain governed by their own access rules. ConstructionSiteAccessTest covers the factory browser's license and wartime site filters.
- `ColonyManagementView`: UI panel displaying planetary demographics and a snapshot-backed mass-driver freight form for real orbital ships and local market stock.
- `CampaignManagerView`: UI panel providing campaign initialization, galaxy size customization, live file saving, quick-saving and save/load management.
- `CombatResolutionView`: UI panel displaying tactical space battle after-action reports, orbital bombardment logs and ground siege outcomes.
- `OrbitalStationView`: UI panel displaying orbital space stations, modular station facilities, technology-adjusted yard workforce requirements, power grids and space elevator tethers. Its orbital process selector derives the build label from the application-selected module template, including orbital gas recovery modules, and stages construction through `AddStationModuleCommand`.
- `EspionageView`: UI panel displaying sleeper operatives, covert intelligence missions and syndicate pirate bases.
- `RefinementView`: UI panel displaying chemical and metallurgical refinement recipes and living standard satisfaction.
- `TerraformingView`: UI panel displaying planetary atmospheric composition meters, geoengineering project queues and biomes.
- `MegastructureView`: UI panel displaying stellar megastructures, construction stages, Dyson power output and gateways.
- `GalacticSenateView`: UI panel displaying Galactic Senate legislative assemblies, voting results, charters and sanctions.
- `GalaxyCanvasView`: Interactive 2D visual canvas rendering stars, orbital planet paths, hyperlane links, transit vectors and megastructures.
- `ScenarioEditorView`: UI panel customizing campaign scenarios, starting eras, galaxy scale, AI distributions and victory conditions during new game setup.
- `VictoryDefeatView`: UI panel displaying victory and defeat outcome modals with summary statistics.
- `TutorialOnboardingView`: UI panel providing guided tutorial campaign onboarding player rulers across science, industry, naval engineering and diplomacy.
- `EmpireCreationWizardView`: Multi-step interactive wizard for designing custom sovereign empires, species traits, physiology and ideological ethics during new game creation.
- `AudioSettingsView`: UI panel accessed from the game menu for configuring audio volume levels, mute preferences and testing synthesized acoustic cues.
- `AudioPlaybackManager`: Coordinates UI acoustic feedback, combat sound effects and procedural synthesized audio playback.
- `ScreenSettingsView`: UI panel accessed from the game menu for configuring screen resolution and display options.
- `ScreenSettingsManager`: Manages persistence and loading of screen resolution and display preferences.
- `ScreenSettings`: Models display dimensions, fullscreen preferences and proportional UI scaling calculations.

> Note: all JavaFX nodes must be created inside `build()`/`initUI()` and never in static or field
> initializers, otherwise FXGL fails at startup with `Toolkit not initialized`.

## Display
### Galaxy view
Displays the galaxy map, allowing players to explore and manage their space empire.
- Has a menubar with options to change game speed and technology view.
- Has a goto in the top right corner where the user can type name and navigate to the corresponding entity, setting it as focus with zoom level 1.
- On select should focus on the selected entity.
- Goto should be slightly below the menubar.
- Stars, planets, planetoids and moons are all searchable and each search result shows an indicator of the body type.
- The select option should show what kind of entity it is.
- Zoom in and out buttons. Using these should alter the zoom level and retain the current focus. 
- Mousewheel zooming should be supported.
- Should be slightly below the menubar.
- Shown entities should use their respective sizes and distances.
- Entity names are shown as a tooltip when the mouse pointer hovers over it.
- For solar systems, a small label with the system name is displayed. These labels remain at a constant screen size as seen by the user regardless of the zoom level. This means the actual size must be recalculated when altering zoom level.
- Clicking on the map should focus on that point.
- Double-clicking on an entity should focus on that entity with zoom level 1.
- When focusing on an entity:
  - A panel should show information about the entity in the right part of the screen, under the goto.
  - The information panel should have a close button that removes the panel when clicked.
  - A slightly colored background with contrast to the text. 
  - The panel should also have some level of transparency, so parts of the galaxy can be seen in the background.
  - The center of the entity should be used as the focus point for the display.
- The color of a star is decided by the mass of the star. We have a property file based on the Hertzsprung-Russel diagram that specifies the relationship. 
- The visual look of a planet or moon is decided by a combination of the planet type, any atmosphere present and how much surface water is present. What resources are present on the planet may also affect the visual look. For instance, a dry planet with much iron should be redish.

### Menubar
Displays buttons with information about the different sectors of the game. Opening the corresponding page for a button should pause the game. Closing that page should resume the game, at the game speed it was before the page opened.
- When a page is selected, the tab should display in a selected state.
- Empire button. Opens the consolidated Empire view containing the Economy tab, Imperial cabinet tab, Planets tab, Orbital stations and shipyards tab, Corporation registry tab and Megastructures tab.
- Diplomacy button. On button it displays diplomatic status. At war or at peace. On click of button opens the diplomacy page which will provide detailed information on all diplomatic relations between the empire and other empires. Will also show detailed information about the other empires.
- Technology button. 
  - On button displays information about the progress of the currently researched technology. 
  - On click of the button opens the technology page which will show the entire technology tree, as far as the empire is aware of it. 
  - Provides detailed information on all technologies researched by the empire.
  - Total assigned and unassigned scientists for research are displayed.
  - When a technology or application is selected, immediately update the list of active research projects in the page.
  - It should be possible to change a started research project, keeping the progress for later.
  - Exiting tech level and already researched bonus should be displayed for each technology and application.
  - Technologies and applications that are not researchable should be hidden from the list.
  - Displays scientific progression, weighted variance breakthrough rolls, dual-path optimization and salvage reverse engineering.
  - Shows bilateral technology sharing routes and scientist training speed bonuses from technology exchange accords.
  - Provides detailed breakdown of aggregate speed multipliers from diplomatic accords, imperial ministers and covert intelligence.
  - Allows selecting optimization paths for technical applications based on breakthrough outcomes.
  - Displays progress of reverse engineering missions on salvaged components from derelict starships and precursor ruins.
- Spaceships and star bases button. On the button displays information about the current spaceship and starbase count. On click opens the spaceship and starbase page which will provide detailed information on all spaceships and starbases in the empire.
- Fleets button. Opens the fleet management interface for organizing combat task forces and orbital stances.
- Commercial hub button. Opens the galactic market and trade route logistics exchange.
- Espionage button. Opens the covert intelligence and sleeper operative command center.
- Galactic Senate button. Opens the Galactic Senate legislative floor for voting on pan-galactic resolutions.
- Tactical canvas button. Opens the interactive 2D galaxy canvas rendering stars, orbital links, fleets and megastructures.
- Tutorial button. Opens the strategic command onboarding guide.
- Galaxy view. Opens a display listing all (later will only list the entities known to the player) space entities in the galaxy grouped by star, then planet.
  - The listing should have a visual representation of each space entity, along with name, type and known resources.  
  - The visual representation for star should be based on the star size. For planet and moon it should be based on type and atmosphere.
- Current time view. Displays the current time in the game and game speed. Include controls to adjust the game speed.
- Game menu button. At extreme right position. Opening it gives options for New game, Save, Campaign saves, Audio settings, Screen settings and Exit.
- New game offers a starting date / technology preset: 2027 contemporary industry by default, 2050 advanced rocketry or 2200 basic warp. Each selection sets the calendar and opening technology together.

### Empire view and planetary management
- Central imperial administration hub organized into an extensible tabbed structure.
- On first open, the Economy tab selects Empire treasury and budget. Its sub-view switcher offers Empire treasury and budget and System budget and taxes.
- Imperial economy displays liquid treasury credits, recorded central receipts and expenditures for the last processed day, net treasury flow, outstanding imperial debt and principal repayment. Colony ledgers show engine municipal figures and debt. Corporate tariff entries remain estimates and are labeled accordingly.
- System economy provides a workbench for selecting controlled systems, inspecting local balance-sheet revenues, expenditures and aggregate local debt and adjusting five nonnegative public-budget shares plus a nonnegative tax rate. The fourth share is labeled Municipal infrastructure and industry; it pays public engineer and technician wages and caps support for selected state-owned facilities. The final slider is signed from -100% to +100% of the public budget: positive requests an empire contribution and negative requests a system subsidy. Allocation shares, estimated taxes and the transfer target appear in credits per day; the last local transfer appears separately. Positive transfers may still be in courier transit. Commands take effect on the next simulation day.
- Hovering over buttons, tab switches and interactive controls displays a responsive hand pointer cursor. Tab button styling maintains consistent font size and layout geometry on hover without shrinking.
- Imperial cabinet tab displays sovereign empire governance, leader details, ministerial portfolios (Interior, Defense, Science, Treasury, Diplomacy), governor planetary assignments and public treasury metrics.
- Planets tab unifies all planetary bodies (planets and moons) across all star systems in the galaxy owned by the player's empire. Its overview shows terrain, resources and operations; its people page shows race and age groups, need coverage, wellbeing, employment and household finances; its industries page shows facility production and realized operating results. The page reads the latest immutable game-state snapshot on tick refresh.
  - Reactive filtering controls support Colonized (default), Uncolonized, Colonizable, All planetary bodies, Only planets, and Only moons.
  - Multi-attribute sorting controls support alphabetical name, star system name, population count, diameter/size, surface gravity, and resource vein count.
  - Contextual technology-gated operations matrix updates on selecting any celestial body to display and stage available actions unlocked by current imperial research:
  - Planetary survey and prospecting missions.
  - Surface biome grid facility placement and power grid connectivity.
  - Colony transport missions and civil governance decrees.
  - Atmospheric terraforming and geoengineering projects.
  - Local megastructures under construction or operational in the system.
  - Orbital stations and shipyards tab displays orbital space stations, attached starframe modules, shipyard slipways, station power balances, and planetary space elevators filtered strictly for selected planet.
  - When a colonized planet is selected, a detailed display of the population should be shown, including population demographics, workforce specialization, resource consumption, production, and trade.
  - The industries page for the selected planet or moon lists every hosted facility with its application, tier, effective throughput, assigned worker count and profession, owner, recipe inputs and configured products. After the first daily turn, material facilities show actual production, sales, unsold stock, credits spent on inputs, electricity bills, wages and pretax realized profit or loss. Power plants show measured daily generation, billed kWh, sales and costs. Cargo-terminal services and map locations remain future work.
- Orbital stations and shipyards tab displays orbital space stations, attached starframe modules, shipyard slipways, station power balances and planetary space elevators filtered strictly for the player's empire.
- Corporation registry tab displays private commercial corporations, market orientations, cash reserves and estimated book net worth from the injected game-state snapshot, filtered to the player's empire. The estimate counts tracked facilities, ships, priced unsold facility stock and paid cargo aboard assigned routes and deducts unpaid corporate tax.
- Megastructures tab displays all imperial megastructures (Dyson swarms, Dyson spheres, star lifters, ringworlds, orbital habitats and hyperlane gateways) under construction or complete, energy outputs and housing capacity with a commissioning workbench gated by the researched Stellar megastructures technology.
- Consolidates separate planetary operations, orbital station, corporate registry, refinement and megastructure views to keep the top navigation menubar lean and focused.

### Randomized galaxy
Generate a new random galaxy with a given number of solar systems and starting scenario from the game menu. Solar systems have random planets, can have random moons and will have randomized resources. Some planets might be inhabited. The galaxy data is in memory until game is saved, following the same structure as the JSON files.  
Make a property file based on the Hertzsprung–Russell diagram to specify the relation between star mass and star color. Use these properties to decide what colors stars are presented with on the galaxy map and in other places. Also use the diagram to specify a distribution of star masses to use when generating random galaxies.

### Screen settings and UI scaling
- Supports persistent screen resolutions and fullscreen display options.
- Automatically computes proportional UI scaling factors for high-resolution displays such as 1440p and 4K UHD.
- Dynamically scales menubar buttons, time controls, dialogue overlays and HUD panels so on-screen text remains readable across all screen settings.

### Dialogue and UI event isolation
- Configures mouse event interception and pick-on-bounds property across all dialogue overlays, HUD panels and menubar containers.
- Consumes mouse press, release, click, drag and scroll events on UI components to prevent clicks inside open dialogues from propagating through to the galaxy map.

### Surface biome grid and gas giant handling
- Dynamically scales surface sector grid dimensions based on celestial diameter with variable row lengths (from 2 rows for asteroids up to 6 rows for massive worlds and super-earths).
- Planets view keeps a readable minimum width for its body sidebar. Full-width body entries use compact two-line rows with tooltips for full names. Compact biome tiles place the tile number and terrain on separate lines and the surface grid scrolls horizontally when space is limited.
- Simulates spherical planetary geometry by allocating fewer sector places in top and bottom polar rows compared to equatorial bands.
- Accurately models terrestrial Earth-like biome coverage with approximately 5% permanent polar ice, 5% equatorial desert, 70% oceanic shelf water and 20% temperate and tectonic landmass.
- Detects gas giants and ice giants, preventing generation of false solid rock tiles and presenting an informative gaseous status card with disabled ground facility placement.

### Full viewport dialogue overlays
- Dialogue overlays opened from the top menubar dynamically expand to cover the entire game viewport beneath the navigation bar.
- Uses proportional UI scaling factors to ensure dialogue windows and internal containers utilize available screen real estate across standard, 1440p and 4K UHD resolutions.

### Physical unit display and SI standardization
- Displays all physical quantities using standard SI notation across panels and overview cards:
- Surface and preferred gravity in meters per second squared (m/s²)
- Temperatures in Kelvin (K)
- Vessel, cargo, storage and material weights in kilograms (kg)
- Thruster outputs in Newtons (N)
- Power generation and consumption in kilowatts (kW)
- Celestial body diameters and distances in kilometers (km)

### Galaxy generation and view state synchronization
- When generating a new random galaxy or loading a campaign save, the new game state is applied to the central simulation engine.
- Staged player commands from empire creation are processed and updated galaxy solar systems and celestial bodies are rendered on the map.
- Menubar propagates live game state updates across all dialogue views, resetting stale celestial selections and refreshing empire overview, planets, orbital stations and corporate registries.

### Screen components
- When using a filtered list to select an item and having an information display linked to it, the first item in the list is automatically selected and displayed.

## Architecture and performance decisions
### Framework choice
- The project utilizes FXGL (built on JavaFX) to leverage its superior UI capabilities for complex strategy management screens.
- Development priority is given to UI productivity and layout flexibility over the raw sprite-rendering performance of lower-level frameworks like libGDX.

### Tiered rendering strategy
- To support high entity counts (e.g., thousands of moving ships) while maintaining 60 FPS, a tiered approach is mandatory:
  - **Galaxy and system navigation:** Use direct `GraphicsContext` drawing on a `Canvas` to render massed icons, dots and hyperlanes. This bypasses JavaFX Scene Graph overhead for non-interactive or high-density elements.
  - **Tactical and focused views:** Utilize full FXGL `Entity` objects only for elements within the immediate player viewport where rich animations, particle effects and individual interactivity are required.
- Optimization of the JavaFX rendering pipeline must focus on minimizing Scene Graph node counts by preferring canvas drawing for background starfields, orbital paths and massed fleet indicators.

### Threading and synchronization
- All simulation logic and pathfinding must remain in the `engine` package, decoupled from the JavaFX application thread.
- The UI must only ingest immutable `GameState` snapshots during the coordinated simulation tick to ensure thread safety and predictable performance.

## Current integration gaps

- `MenubarClockController` emits a real-time pulse once per second and displays the engine clock. Daily turns and save/load IO are serialized on the simulation worker, then JavaFX receives a world snapshot for rendering. High speed can create a processing backlog if daily turns take longer than the requested real-time rate.

Before each daily turn, `Menubar` stages empire AI, independent-corporation research and diplomacy decisions through the shared `CommandQueue`. Corporate research planning runs on the simulation worker; JavaFX only renders the resulting immutable snapshot.
- The FXGL entity map and `GalaxyCanvasView` are parallel map implementations. Standalone corporate, industry, refinement, orbital station and megastructure views also coexist with corresponding `EmpireView` tabs; some standalone views are instantiated but are not reached through normal navigation.
- Tick refresh reaches only part of the UI. `CorporateView` reads corporation data from the current snapshot and `DiplomacyView` reads diplomatic tiers and tariff discounts from its current relations. `EmpireEconomyCalculator` uses authoritative local sheets for system reports and the imperial balance sheet for central cash flow. Corporate registry tariff figures remain estimates.
- `Main` restores the saved calendar and speed, then applies the complete persisted `SaveGame` snapshot including system economies, courier ships and local and imperial balance sheets. Other live fields may still be missing from the save format.
- `GameState` defensively copies its collection containers, but contained model objects may still be mutable and some views read the engine directly. The snapshot boundary remains incomplete even though the renderer now sorts a local copy of the planet list. The threading and snapshot rules above remain the target.

ShipPowerOption exposes researched solar-only, generator-only and combined solar with chemical or fission generation in the designer. Editing matches the full electrical equipment set. Previews and staged commands share the catalog module construction path, including batteries and compatible tank slots.

## Chemical freighter preset

ChemicalFreighterDesignCard provides researched chemical presets with a compact mixed hold, conditioned main tank, solar array and battery. Blueprint previews run asynchronously and registration stages a tracked command. ShipDesignerView preserves the preset tank and hold when editing. UI tests verify queued registration and retained equipment. Orbital navigation is still provisional. See [ChemicalFreighterDraft.md](../docs/ships/ChemicalFreighterDraft.md).

## Orbital travel controls

OrbitalTravelCard runs local departure previews asynchronously and displays waiting, coast, capture or failure state. Cancellation stages a tracked command. OrbitalStationConstructionCard stages construction at a validated selected planetary altitude. Station cards distinguish configured orbital endpoints from legacy compatibility sites. OrbitalControlsTest verifies queued construction and waiting cancellation. See [OrbitalTransfers.md](../docs/travel/OrbitalTransfers.md).

FleetManagementView retains waiting ships in the paid main-fuel controls and resolves their actual station hub. ShipPowerCard exposes electrical resupply and grid charging while waiting. Queued purchases change neither the injected snapshot nor stored grid energy before execution. After escape the port controls are unavailable. OrbitalControlsTest covers the waiting purchase path and coasting exclusion.

Orbital station cards show installed battery capacity and current stored charge alongside active charge and discharge limits. These diagnostics use installed module data and ignore stale grid capacity; combat power diagnostics only count online battery rates. OrbitalBatteryStatusTest and OrbitalCombatPowerStatusTest cover the displayed limits.

OrbitalJourneyDiagram renders a responsive canvas with moving endpoint envelopes, the planned coast, the full ballistic ellipse and the fleet's actual saved position. Failed orders use a red fleet ring and unexecuted maneuvers remain labelled. OrbitalJourneySnapshot sampling runs asynchronously; drawing consumes only immutable presentation data. The diagram labels omitted parking motion and station phasing and never grants capture or docking. OrbitalJourneyDiagramTest covers async publication, missed capture, accessibility text and narrow layout.

Parking journeys label the parent planet at the diagram center and distinguish departure and arrival orbit markers. One-event equal-altitude approaches show their single funded maneuver without a fictitious transfer arc. Local previews distinguish parking transfers from interplanetary orders and use the actual coast duration. Exact station phasing remains explicitly omitted.

OrbitalStationConstructionCard also offers moons with parent labels and validates lunar parking altitudes before staging construction. OrbitalTravelCard identifies lunar transfers and OrbitalJourneyDiagram reads the saved gravity frame to distinguish parent-centered lunar coast from Moon-centered parking. The lunar transfer envelope omits local parking motion and exact station phasing. See [LunarTransfers.md](../docs/travel/LunarTransfers.md).


ShipPowerCard reads condition-scaled electrical capability from the injected ship snapshot for battery capacity, generation and charging limits. Designer demand and supply previews retain healthy blueprint ratings. This adds no direct mutation or heavy FX-thread computation. See [ShipRepairs.md](../docs/ships/ShipRepairs.md#electrical-damage-and-recovery).


The fleet repair priority explanation now includes useful electrical restoration after disabled workshops, then funded mobility restoration. Mount lists and first-job quotes come from the shared engine ordering with actual fleet illumination and carried reserves; the UI does not calculate or commit repairs. See [ShipRepairs.md](../docs/ships/ShipRepairs.md#useful-power-restoration).

TechnologyView reads paid scientist capacity, requested assignments, project progress and research quotes from its snapshot and catalog. Existing-project controls stage assignment updates, pause and cancellation through commands even when all workers are reserved. Sharing and route termination also stage commands; displayed path modifiers come from the resource policy. Unsupported salvage is disabled and no fixed progress or generic technology bonus is advertised. TechnologyResearchViewTest verifies queued controls and funded capacity. See [TechnologyMechanics.md](../docs/research/TechnologyMechanics.md).

TechnologyView displays available, partial or planned application support from ApplicationIntegration, including the supported subset and an explicit future-work explanation. Affected factors are labeled as design factors rather than promised live bonuses. TechnologyResearchViewTest checks planned battery effects and partial solar support using immutable snapshots. See [ApplicationIntegrationAudit.md](../docs/research/reports/ApplicationIntegrationAudit.md).

TechnologyView shows blocked foundations and applications with named missing prerequisites, reserved or unfunded staffing, existing-project instructions and pending-outcome reasons. ResearchBenefitText names actual recipe outputs, power plants and linked ship hardware from operational catalogs. Current funded points and conditional days remaining come from the shared ResearchFunding quote using the injected snapshot and cached static data. Preview calculations are cosmetic and actions remain queued; no simulation is advanced by rendering. TechnologyResearchViewTest checks estimates, concrete benefits and disabled actions.

ResearchHistoryCard renders the owner's latest 12 saved events and separates original active-project reasons from current needs. Its read-only developer empire selector is gated by the JVM property spaceconquest.debug.research; normal rendering does not expose foreign research. The inspector contains no mutation controls and reads only injected snapshots. TechnologyResearchViewTest checks owner filtering, changed conditions, preserved explanations and read-only inspection.

Orbital station views report application-defined automatic debris recovery capacity, staffing-adjusted throughput, material recovery fraction, potential foreign-technology insight, nearby wreckage and available cargo space. Foreign insight is banked per application until matching research starts; TechnologyView displays the saved balance with the catalog application name and ID. The display is read-only; yards salvage automatically and cargo capacity remains the limiting factor. StationDebrisSalvageCardTest and TechnologyResearchViewTest check the snapshot-based diagnostics.

OrbitalStationView exposes per-station frame expansion through a queued command. The card previews blueprint selection and additional slot count from the injected snapshot, capped by the owner's researched orbital station assembly generation; the engine purchases and consumes construction materials on simulation ticks, increases frame and hull capacity on completion, and preserves installed modules and existing damage. Command and processor tests cover validation, cost scaling and completion.

The explored-system map action opens the orbital station construction view and filters its destination selector to that system. Station construction therefore uses the full researched blueprint, frame material, armor and construction validation flow rather than immediately queuing an unconfigured station command.

Planetary facility recipe controls list data-defined recipes supported by the selected facility. The action is enabled only when the owner has the recipe's research and all installation requirements pass against the injected game snapshot; the command revalidates before applying.

Facility product summaries now show recipe outputs from the application catalog. Legacy applications without a production definition display an unavailable state instead of a code-owned output list.

The system map opens planet details for its selected planet. Planet details link to the selected body's industry builder when the player has construction access through control, an accepted license or total war; quick actions no longer submit a fixed fusion reactor, and tile-facility placement reports construction validation failures instead of claiming every click succeeded.

Map colonization selects an owned, linked fleet that already carries a colony ship and is orbiting the selected uninhabited planet. It stages the real system, planet and fleet IDs. The legacy colony panel with fixed planet/race choices and a no-op martial-law action is removed.
Research projects save percentage allocations and funding recalculates their scientist equivalent from current funded workforce. The UI restores saved percentages. Fixed headcount assignments remain supported for existing AI callers. Total allocations are validated by the command at the simulation tick.


The research chooser lists only currently available research according to shared ResearchFeedback eligibility. Applications appear independently of their parent technology card. Active projects remain in allocation controls and pending outcomes remain in a separate decision section.

Research chooser refresh checks cover releasing staff, hiding locked or completed targets and retaining pending outcome decisions. Research optimization and history templates use valid two-part signed number patterns.

Research allocation summaries display saved committed and available percentages alongside funded headcounts. New-project controls use remaining percentage reservations directly, avoiding over-allocation from whole-person rounding. The workforce explanation describes population, education funding and paid staffing.

Active-project allocation controls show the percentage available to that project and disable updates exceeding it. Pausing remains available even if fixed assignments exceed the current workforce.

Allocation updates, pauses and cancellations report tracked command outcomes after simulation processing. Only the latest research-control request for the selected empire may update the feedback, preventing older completions from replacing newer feedback.

Starting foundational or application research uses tracked outcomes too. If staffing disappears between selection and simulation processing, the chooser reports rejection rather than leaving a queued message. Earlier allocation callbacks cannot overwrite a newer research-start request.

The eligible research chooser supports localized name and description search with a visible result count. Search text persists across snapshot refreshes. Filtering retains existing choice cards and their allocation inputs; active projects and pending outcomes remain outside the filter.

Research choice filters distinguish foundational technologies and practical applications. Category and search persist across snapshot refreshes and a reset action restores all available choices. Filter controls wrap with viewport width.

The research view places workforce allocation, active projects and selectable research before secondary information. Banked insights, history, exchange accords and salvage are collapsible sections below the chooser. Their expansion state persists across snapshot refreshes; pending outcome decisions remain expanded in the main flow.

Research choice cards keep allocation controls, costs and application benefits visible while placing descriptions and requirements in expandable details. Detail expansion is retained across refreshes. Descriptive text wraps to the available detail width.

Research choice headers, allocation actions, optimization choices and outcome decisions wrap into additional rows as space narrows. Technology and application names wrap with the viewport, progress bars expand to their card width and the main scroll area grows with the view.

Selectable research is grouped by subject and sorted by localized name within each group. The research-groups.properties resource defines technology groups and application overrides. Search and category filters omit empty groups.
# Ship-build financing interaction

The shipyard queue runs a full-cost and lender preview only after the player requests a build. Readiness may validate against a temporary cash buffer so an unaffordable external-yard fee does not disable the button before financing can be offered; this check does not price the material bill. The full preview runs on the frontend worker pool and a confirmed investment loan reserves its funds in the saved construction order.
