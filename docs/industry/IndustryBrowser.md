# Industry browser

Factory operation is automatic. Industry controls support infrastructure decisions and diagnostics; explicit ship and rocket production orders remain separate. Refinery inputs and local supply commitments are managed by the simulation. See [Automatic factory operation](AutomaticFactoryOperation.md) for the audit and focused verification.

Open Empire view → Planets → select a planet or moon → Industries. Industry management is local to that body because commodities elsewhere require transport. The page separates existing facilities, build choices, local commodities, supply chains and transportation. The transportation tab lists local surface-to-orbit providers and their currently available capacity; direct mass-driver freight orders require local stock and a player or affiliated ship in orbit. Ordinary cargo delivery selects a viable local provider through shared launch-service logic. The standalone IndustryView container is not a navigation destination; its reusable construction browser is now embedded in the planet page.

## Existing facilities

Existing facility details include **View supply chain**, opening the same planet's **Supply chain** tab. The tab also has its own facility selector, retained per body across snapshot refreshes. This keeps chain diagnostics separate from the existing facility card and construction controls.

## Supply chain

The supply-chain browser follows application-defined material inputs to installed producers on the selected body. It includes local power plants and their fuel suppliers when an inspected stage uses electricity. Cycles such as finishing scrap returning to steelmaking list each facility once. Discovery is bounded to 80 stages; larger chains indicate that another upstream facility must be selected to continue. No named steel-process IDs are embedded in the browser.

The proportional layout places stages beside the selected stage's inputs and supplier links. Stages show their full-crew baseline daily capacity, electricity use and recorded operating status or decision. Market inputs show stage demand, local market stock and rated stock coverage; deposits show only discovered local reserves. Environmental sources are described separately rather than represented as finite market stock. Factory-held goods, remote planets and orbital stock are excluded from available market inputs.

Rated days divide available local stock by all local facilities' baseline demand for that material and source. They assume no replenishment and are not shutdown forecasts. For example, scrap output from local finishing contributes to the displayed local production rate but is not added to current market stock. The browser identifies when rated local production is below local demand. Supplier details show both totals, allowing a finite scrap reserve to be distinguished from a sustainable supply rate.

Recorded blockers remain separate from current inventory coverage. Full-crew baseline rates exclude research bonuses, dispatch, affordability and actual throughput losses, so they are capacity diagnostics rather than a prediction of the next tick. Refinery rates use their declared generation recipe. Installed generators show nameplate capacity rather than assuming environmental availability or fuel dispatch. Actual reported operation remains visible alongside these ratings.

Supplier and facility links open existing local facility details. Input links open the exact Local commodities filter and preserve return navigation to the originating stage. These actions update UI selection only. Chain calculation and catalog reads run off the JavaFX thread against the supplied snapshot and return immutable presentation records; superseded selector requests cannot replace newer results. The view uses the shared accessible stylesheet and percentage layout constraints.

One focused `LocalSupplyChainViewTest` passed, covering cyclic-chain discovery, remote and orbital exclusion, all-consumer scrap demand, local production deficits, current-stock refresh, recorded shortages and facility/commodity navigation without command submission. No full suite or simulation was run.

## Facility details

A searchable list shows factories on the selected body, including private operators. Selecting one displays its generation, size, staffing, ownership, capacity and recorded finances through the existing detail card. Construction and expansion status stay visible in the list. Each body's search, selected factory and subpage survive snapshot refreshes independently.

Both existing and build lists group their rows under Factories, Farms, Mines, Power plants and Transport, with counts and a type filter. Grouping comes from production, extraction, power and infrastructure capabilities rather than factory-ID tables. Surface transport services, space elevators and surface shipyards appear in the build catalog through their declared capabilities. Construction choices and their commands require the matching researched application; materials and site restrictions are checked separately.

The expand action opens the selected factory's construction controls with its current generation and next size selected. An active project or maximum size disables that action. Corporate facilities remain visible but retain their existing corporate investment path.

## Build facilities

A searchable catalog lists application-defined factories with the construction site locked to the selected body, including bodies without a local market yet. It never falls back to another planet's inventory. The initial filter shows researched factories, including the level-0 machine-tool bootstrap. Other filters show factories whose physical stock requirements are ready or all factory applications, including those requiring research. Search matches factory names, application IDs and products.

Availability labels refer to a new size-one factory at the known generation. Stock readiness includes the physical construction bill as well as qualified machinery. It is separate from funding and resource reservations; construction remains revalidated through existing queued commands.

Selecting an application shows only its construction controls and specification. Generation and size determine crew, rated production, batch inputs and outputs, local source requirements, electricity or generator fuel and the physical bill. Material rows show required, available and missing quantities. Expansion rows show additional structural materials and machinery, including pooled installed lines. Research, construction and product knowledge are shown separately. Changes retain the selected application, generation, size and build target across snapshot refreshes when available.

## Local commodities

Selecting a commodity shows its local producers below the table. The table and scrollable producer panel share the remaining height at 65% and 35%, so both scale with the viewport. Producer entries show the facility name and ID, operating status and recorded output of this material last day. Missing receipts remain distinct from zero output. Clicking an entry opens that facility, preserving facility filters unless they would hide it. Commodity selection survives snapshot refreshes and updates its producer list and quantities.

Producer discovery includes facilities whose captured application recipe declares the output and facilities with positive last-day receipts for it. Receipt-only producers are labelled separately from current recipe outputs. Under-construction facilities remain visible with their construction status. Other bodies and orbital facilities are excluded. An empty producer list states that no existing local facility declares or recorded this output; output receipts are not presented as rated capacity or proof of sufficient supply.

Three focused checks pass for local public and corporate producers, missing reports, construction, blocked operation, receipt-only output, empty producer lists, navigation through restrictive facility filters, retained commodity focus, refreshed output and the existing shortage-link return flow.

Confirmed material, deposit and generator-fuel shortages provide a View local stock link in the selected facility's status card. The link opens Local commodities on the same body with an exact material filter, replacing any earlier commodity search. Clearing or editing the search restores ordinary text filtering. Zero-stock recipe inputs, source materials, generator fuel and recorded shortage materials remain visible without requiring a marketplace order. Market stock does not represent geological reserves.

Back to selected facility returns to the originating facility and retains its existing filters when it still matches. If a snapshot update or changed filter would hide that facility, the return action clears the filters so the facility can be selected. Commodity search, exact material focus and the originating facility persist through snapshot refreshes per body. Navigation does not issue procurement commands.

Four focused checks pass for material-only link targets, exact local filtering, cached-tab replacement, return navigation and recovery after refresh, zero-stock fuel and source rows and exclusion of remote and orbital supply. No full test suite was run.

The commodity table includes only market orders at the selected body and accounts belonging to its factories. Market stock and factory-held unsold goods are separate columns. Last-day production, last-day sales and current local market demand use recorded quantities rather than empire-wide totals or forecasts. Input and output materials of local factories remain visible even when their stock is zero. Remote planets, orbital hubs, hypothetical imports and future production do not contribute to local availability.

Imperial production totals and graphical summaries remain future work. Existing planet overview controls remain available for infrastructure and surveys.

## Operating status

Daily capacity reports now cover commissioned public and hive facilities as well as corporate facilities, including factories, farms, mines and power plants. They reuse the operating-plan grid forecast and shared application-driven resource checks. Reports describe limits at assigned capacity before hiring; they are distinct from settled output receipts and do not change public staffing orders or production permissions. Hive facilities retain physical resource checks without cash-funding or unpaid-worker warnings.

Missing installed machinery is represented as a measurable capacity deficit. Research and capacity limits remain visible alongside a missing local marketplace rather than being replaced by that marketplace warning. The existing snapshot and save records carry these reports to the planet list, detail panel and Needs attention filter.

The operating-status filter offers All statuses, Needs attention and Awaiting reports. Needs attention includes recorded resource limits, paused operating decisions and paid staffing below requested or assigned positions, including facilities that still produce at limited capacity. Construction and expansion are excluded. Missing production receipts and unreported transport activity are separate from confirmed problems; a day without output alone does not establish a blocker.

Status filtering combines with type and search. Each visible group reports its filtered facility count and attention count. Per-body filter and selection state survives snapshot refreshes, while attention counts and membership are recalculated from the new snapshot. If no entries match, stale details are cleared.

Existing facility entries show recorded operating status alongside generation and size. Commodity output or electricity receipts establish production; recorded resource constraints identify input or power shortages and paid staffing is compared with requested workers or assigned positions. Construction and expansion take precedence. Active crop cultivation is shown separately from a day without output. Transport services without commodity receipts are marked as activity not reported rather than assumed stopped.

The selected detail panel shows the last recorded day's output, electricity generation, paid staffing and recorded decision or constraints. Current input stock comes only from marketplaces on the selected body and remains separate from historical availability, recipe quantities and production receipts. No output without a recorded reason is reported as such rather than assigned a speculative blocker. Facilities without receipts await their first report. The frontend reads snapshots without running forecasts or issuing commands.

Six focused checks cover producing and constrained facilities, recorded shortages, staffing, construction, expansion, paused decisions, active and stale crop growth, local-only input figures, list/detail presentation and initial list rendering.

Five focused attention-filter checks cover classification, combined filtering, group counts, selection persistence, recovery after a snapshot update, initial row layout and neutral group headings. No full repository suite or simulation audit was run.

Five focused report-coverage checks pass for all four public production categories, matching physical checks across ownership, hive exemptions, measurable capacity and missing-marketplace limits, existing diagnostic save/load behavior and frontend attention status. No full suite or long simulation was run.

Lists use JavaFX virtualized controls. Catalog availability and specification calculations run in the background against immutable snapshots and discard stale results. Actions continue through the command queue.

Overall tabs, filters and totals use “facilities”; “Factories” names only the production group alongside Farms, Mines, Power plants and Transport. The existing list reports the number of filtered entries listed and the total on the body, including entries available by scrolling. Grouped rows measure their height using the list width before virtualization assigns cell widths, so the initial viewport fills without repeated selection clicks.

## Responsive layout and text contrast

The planet sidebar uses 15% of the available width. Existing-factory browse/detail columns use 30%/70%; build columns use 34%/66%. Industry height follows 85% of the planet viewport, with remaining space distributed by JavaFX. A compact body heading replaces the full telemetry card on this subpage so more entries fit before scrolling. There is no fixed six-row list area.

The sidebar reserves its full proportional width even when overview details prefer more space. Its dropdowns, scroll area and planet buttons can shrink within that reserved column, preventing their content from overflowing behind the details. Two focused layout checks pass, including overview containment at widths of 800, 1,100 and 1,600 plus the existing industry viewport scaling check.

The shared accessible stylesheet is attached to the game menu bar and registered overlay roots as well as standalone industry components. Commodity headers use an explicit dark background with light text. Common labels, buttons, input prompts, tabs, selection and hover states use opaque foreground/background pairs targeting [WCAG 2.2 minimum text contrast](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html): at least 4.5:1 for normal text. This is a shared styling policy with focused resolved-color checks, not a claim that every rendered application state has undergone an exhaustive accessibility audit.

## Focused verification

Six focused tests pass across `PlanetIndustryPanelTest`, the planet-industry case in `EmpireViewTest` and `DevelopedFactoryCardTest`. They cover planet-only factory rows, retained subpage selection, body-locked construction without a local market, expansion targets and next size, exclusion of remote and orbital inventories, separate market and factory-held stock, existing financial receipts and queued actions with stale-snapshot guards. The earlier standalone browser checks remain historical verification. No full repository suite or long simulation audit was run.

The grouping and accessibility change passes ten focused checks across `AccessibleIndustryLayoutTest`, `PlanetIndustryPanelTest` and `IndustryViewTest`, with only the responsive-layout case repeated after replacing split panes with percentage columns. They cover all four application-derived groups, transport choices, type filtering, computed text/header contrast despite older inline styles, hover and navigation selection, increasing list height at larger resolutions and proportional sidebar and browse-column widths. No broad test sweep was added.

Group headings keep a neutral background when a facility is selected and do not select that facility when clicked. Only the facility entry receives the selection highlight. Farms are identified by application-owned farming capabilities in both existing and build lists. The manual funded supply-contract form is removed; automated procurement remains simulation work.

Four focused checks pass for heading and item selection colors, farm grouping and filtering, removal of manual contract fields and the initial list viewport. No full suite or long simulation was run.
