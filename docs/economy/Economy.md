#### Design and implementation status

The shared accounting boundary for material use, demand, asset stocks, maintenance and recycling is defined in [Material demand accounting](MaterialDemandAccounting.md). Contemporary benchmarks calibrate the full modeled economy at an abstract level; generated worlds scale from their own population, assets and development.

Tax policy direction and current gaps are recorded in [Personal and business taxation](PersonalAndBusinessTax.md).

One game credit is provisionally treated as about one euro for economic scale-setting. This is a reference convention rather than a claim that every commodity, wage or asset is fully calibrated to a real-world euro value. `commodity_reference_prices.json` stores approximate euro-per-kilogram reference values: common bulk materials such as steel, cement and ores are fractions of a credit per kilogram, while refined base metals and specialty materials cost more. Market spot prices continue to respond to local supply, demand and hub policy. The reference values use broad 2024–2025 commodity benchmarks, including the [World Bank Pink Sheet](https://thedocs.worldbank.org/en/doc/18675f1d1639c7a34d463f59263ba0a2-0050012025/related/CMO-Pink-Sheet-December-2025.pdf) and [USGS Mineral Commodity Summaries](https://pubs.usgs.gov/publication/mcs2025), rounded for game use. Several specialty-metal values remain provisional because the current model does not represent every metal in the supplied end-use table.

Household consumer and luxury quantities now follow the shared profession-based policy in [Household consumption strata](HouseholdDemand.md). Basic households have no required luxury purchase; comfortable and affluent groups have increasing expectations. Market forecasts and opening goods reserves use the same policy. Historical campaign results below predate this demand change.
Generated campaigns begin with mixed state-owned and corporate industry on each empire homeworld, opening credits for empires, corporations, population households and commercial hubs and stocked hubs on populated colonies. These opening balances are seeded without processing a day. System public budgets are recalculated from current population, staffing targets, service demand, welfare claims and recorded assets whenever the economy settles; the per-resident figure is a reporting value rather than a stored spending rate. A stale saved total must not continue public spending after population or requirements change. On later daily turns material facilities pay funded workers, pay for powered shifts, buy available inputs and sell produced goods to their assigned local commercial hub using its available trading cash. Facilities default to the first co-located hub when none is specified; the owner can choose another hub on the same body or disconnect the facility from market trade. A disconnected facility cannot buy market inputs or sell its output. Facilities do not automatically reach other bodies' or orbital markets. Producers receive 80% of the posted retail spot price and the hub retains 20% to finance inventory turnover. When hub cash is scarce, payments for existing unsold output are shared according to each material's fractional refill deficit and its market shortcoming score, rather than facility iteration order or raw kilograms. New output can use hub cash left after those existing stock claims. Unsold output stays in facility stock and unused hub cash remains in the hub account. This allocation moves existing credits only; it does not create market funds. The wholesale spread is distinct from the hub's owner-set transaction margin; both are separate from tax and transport costs. Player-facing purchase quotes and AI supply, construction and service budgets use the same margin-adjusted buyer price as actual purchases. Power plants buy distinct fuels where required and sell measured electricity to households and industries on their local grid. Built cargo terminals now offer rocket launches, built mass drivers launch goods and operating space elevators can carry goods or ships with passengers; interplanetary trade routes remain separate and their final scope is undecided. Assigned trade routes buy cargo from the origin hub and sell it to the destination hub after timed travel. Autonomous route selection remains disabled.

Profession base wages are configured by `baseWageCreditsPerTurn` in [professions.json](../../engine/src/main/resources/professions.json) and shared by household payroll, public staffing and facility cost estimates. Current values preserve the former wage scale and remain provisional. Income calibration should consider paid employment, profession wages and household costs together because wages also affect production costs.

The aggregate service sector is described in [Service sector abstraction](ServiceSector.md). Its output is a recurring population need that affects happiness, separate from the physical consumer goods households own. Service production consumes locally purchased consumer goods. Scenario and polity policy should set separate public financing shares for general services, education and healthcare because the public/private mix varies by society. Households, public budgets and facilities pay service workers directly in the same turn; the delivery record stores statistics and carries no provider cash balance. Public appropriations can fund service delivery and can buy real purified water from local stock for households that cannot afford their water requirement. Facility maintenance payments go directly to local service workers; associated replacement materials remain procured through the normal market queue.

An assigned route spends its corporation's reserves or its empire's treasury at the origin hub's buyer price when cargo is loaded: the posted price adjusted by the hub's owner-set margin. The origin hub receives those credits. Surface exports require an available launch provider. Rocket launches purchase and consume hydrocarbons from the local hub, while mass drivers and elevators require spare grid power. Each provider has a daily payload limit and receives a launch fee. A driver or elevator launch reserves one hour of electricity and prepays its provider's power bill; the daily grid pass transfers the delivered, generator-backed portion to local power plants and refunds any undelivered or battery-supplied portion. Manual orbital loading settles the same way. Purchase and launch costs stay with route cargo in transit, including partial loads. On arrival, the destination hub buys as much as its cash and storage allow at 80% of its then-current posted price. Where destination tariff rules apply, the tariff is calculated on the posted price plus the destination hub's margin and paid to the controlling empire. The route records daily and cumulative realized results after prorated cargo cost and tariff; unsold cargo and its cost remain aboard until the hub can buy it. Corporate launch fees and realized power costs enter facility or elevator profit tax. The carrier must have enough cash to load, and a hub with no trading cash cannot buy a delivery. The model does not yet charge crew wages or local-travel fuel.

Within one planetary body, local trade has no transport charge or gross industry-sale tariff. Construction materials and ship or station production materials, repairs, ship refueling, ammunition resupply, factory inputs, power-plant fuel and rocket launch propellant split purchase tariffs from hub proceeds and credit the controlling government when it differs from the buyer's empire. Operating and affordability previews use the same tariff-inclusive quote. Destination tariffs also apply to imported trade-route deliveries and salvage sales by foreign owners. Household purchases are domestic to their system government and do not incur import tariffs. Freight purchases are charged at the source with the source hub margin; the destination tariff is assessed when the destination hub accepts the imported goods. VAT remains unimplemented; its rate, input-credit treatment and taxable goods are not set. The live corporate profit-tax pass sums realized earnings and costs across each corporation's facilities, space elevators and assigned trade routes, offsets prior losses, assesses the empire's corporate tax rate and carries unpaid liability forward. Quoted net asteroid-mining returns are included; only sales with a cost quote contribute, using the quoted fuel cost estimate; sales without one are excluded. Ship-retirement salvage proceeds are recorded as owner cash income but are excluded from profit tax until the model tracks the retired ship's remaining book value and disposal costs; taxing the full recovered-material value as profit would overstate earnings. Other fleet income is not included yet. Actual payments reduce corporate reserves and enter municipalities hosting profitable facilities with populations, or another populated body in the empire if needed. Without a receiving municipality, tax assessed by this corporate profit-tax pass remains unpaid. Separately, daily market-hub surplus is returned above its configured working-capital target: corporate owners receive the after-tax profit in their reserves, the system government receives applicable tax and orbital tax is sent directly to the government when no municipal balance sheet exists.

The live corporate investment pass estimates operating profit from posted output prices, input prices, wages and electricity before automatically funding a shortage-driven factory. Supported factories use an unlocked recipe and extraction requires a local discovered deposit. A funded factory begins at tier zero with a 500-work-hour project. Daily work buys and consumes available structural materials from its local hub; partial supply permits partial progress and an unavailable remainder pauses work. Duplicate projects for the same corporation, body and application are blocked while one is pending. Corporations can explicitly place a funded ship order using their own proprietary blueprint; autonomous transport-fleet investment remains paused pending route-selection and investment rules. Ships commission only after their work and material bill are complete. Their material receipts preserve the actual material quantities and grades used, but not acquisition costs. Purchased materials reduce owner cash; staged materials have no tracked basis. Shipyard capacity, variable labor costs and cancellation refunds remain unmodeled. This means ship book value and net gain on later retirement salvage cannot yet be calculated reliably. The corporation registry shows estimated book net worth from cash, tracked facilities and ships, priced unsold facility stock, paid cargo aboard assigned routes, unpaid corporate tax, loan principal and accrued interest and unpaid operating invoices. Corporate loan limits use that total net worth, including cash, with existing liabilities deducted once. Loss carryforwards reduce future tax rather than counting as current cash or assets. Companies with persistent losses can run out of liquid cash, lose the ability to buy inputs or pay operating invoices and see activity stop or degrade; automatic bankruptcy, dissolution and asset liquidation are not implemented, so the company record and assets remain. The previous synthetic fleet income path was removed; assigned routes now record realized trading results, while mining income and unmodeled crew or fuel costs remain future work.

Draft: A later commercial-hub stock exchange may allow formation of new corporations and share issues by existing ones. Corporations, empires and population cohorts could hold equity and receive dividends from after-tax distributable earnings. Rules for issuance, retained earnings, dividend policy, share pricing and society-specific access remain undefined. Open commercial societies may support equity markets while closed communist or hive mind societies may fund production through public or collective budgets. No equity ledger or dividend transfer is implemented.

This file describes intended economic rules and UI behavior, including unmarked sections. At daily market opening, local demand is first forecast using currently posted prices, those prices move once toward the supply-and-demand target, then demand is refreshed against the new prices before procurement, logistics and production. This lets a newly cheaper recipe route affect the same day's market demand without repeatedly repricing within one tick. The market price target uses the local balance ratio `(demand - supply) / (demand + supply)`; when both are zero, the ratio is zero: positive values indicate a shortage, negative values indicate a surplus and zero indicates approximate balance. The ratio adjusts the resource reference price within configured limits; it is not a separate scarcity threshold. A separate shortage score measures the unmet demand share, weighted by the posted price relative to the reference price. The price-response curve is data-defined in [market_demand_price_response.json](../../engine/src/main/resources/market_demand_price_response.json): it scales household demand forecasts by the reference-price to buyer-price ratio raised to a resource-specific elasticity, clamped to configured limits. Certified basic food and water needs are inelastic so forecasts continue to cover the quantities households physically require; discretionary household goods can respond more strongly to price. Industrial recipe inputs, construction requirements and stockpile targets remain based on their own production, project and policy quantities. The intended scarcity rule is first-submitted at the posted price, with no auction or bidding war. The live daily `MarketPurchaseQueue` is one ordered queue for all hubs, with inventory tracked independently by `(hub ID, resource ID)` and each request naming the hub it buys from. It is shared across logistics, household and power purchases, industry and construction and now fleet return-fuel and repair recovery. This gives each hub independent stock while preserving one submission order for buyers that compete at the same hub. Queue-backed refueling preflights all required fuel ingredients and only charges for a complete bill; it makes one bounded attempt rather than repeatedly reserving stock while searching for a partial quantity. Prices remain fixed within the tick and can move again at the next daily market update.

Explicit player and AI commands execute before the daily queue opens. Any local purchases they make settle synchronously in command submission order; queue opening then captures the remaining hub stock and owner funds for daily buyers. This includes explicit ship supply and auxiliary ammunition resupply, so those orders do not compete against stale opening balances.

#### Live shared market purchase queue

The live daily `MarketPurchaseQueue` is one ordered queue for all hubs. Inventory remains independent by `(hub ID, resource ID)` and every request names the hub it buys from. Prices stay fixed during the daily clearing pass. Buyers compete for shared stock and available funds in submission order; there is no auction or bidding war. Explicit player and AI commands run before the daily queue opens, settle synchronously in command order and leave the queue to open against the resulting stock and balances.

The daily queue is passed through logistics, households, power generation, industry, construction, survey and municipal procurement, fleet return-fuel and repair recovery, and daily station repairs. Construction bills preflight all required resources together, including grade substitution, then commit only a complete bill. For production recipes, requirements with higher minimum grades are allocated first and the lowest qualifying stock grades are consumed before higher grades; actual stock prices and the buyer's tariff determine the cost. Other recurring requests settle in each processor's existing deterministic order. Rocket launch propellant for route candidates is evaluated on isolated candidate states; the selected candidate's hub stock and cash changes are registered with the shared queue before it is committed. Standalone orbital ship refueling and power-fuel resupply now register launch-provider propellant in the shared queue too. Their launch fee, fuel charge and resulting physical stock and buyer balance are reconciled together, so later daily buyers cannot spend those same funds or units again.

Industry status and supply-chain quantities are unreserved snapshots of the market assigned to each facility. Facilities default to the first co-located hub when no assignment is stored; players can select another hub on that body or disconnect the facility from market trade. A facility's purchases and sales use only that assigned hub. The shared ordered queue still arbitrates between buyers at each hub, so a later facility may not receive all of the stock shown in its snapshot. Ship refueling, dedicated supply loading, cargo loading and ammunition resupply controls likewise list individual local hubs and charge the selected hub, even when several hubs share one planet or station. Commands that still name a body retain the first co-located hub as their default source.

The queue sequence orders submitted purchases, not all game actions. Within a processor, requests follow its established facility, household, route, municipal-sector, construction-bill or launch order. Local purchases made through explicit commands before queue opening are not daily queue requests. Some direct construction and supply entry points still use a local queue when called outside a daily shared-queue phase. The queue cannot defer every purchase until the end of the day: launch fuel enables power generation and power output is needed before powered production can run.
The live turn then runs system budgets, household wages and purchases, power generation, material industry transactions, corporate profit tax and municipal accounting. The newer cohort model is derived from age-group populations for household accounting but is not yet used directly for industry staffing. Household accounts retain profession shares across daily turns, filled jobs, unemployment pressure, need coverage and rolling wellbeing. When funded vacancies exist, a small share of unemployed workers retrain each day. Detailed qualification rules and wage competition remain open. Unmet basic goods and electricity accumulate annual shortage stress that lowers survival and births at the year boundary. `PlanetaryMunicipalProcessor` computes local balance sheets, carries unpaid municipal obligations forward, settles signed system transfers and allocates opted-in industry support. The system view aggregates those sheets and the imperial view reports actual central treasury receipts and expenditures from the last processed day. Of the commands listed below, only `SetSystemEconomyBudgetCommand` exists under that name; the other five are proposed. `SetPublicIndustrySubsidyCommand` separately controls facility support. `ColonyLedgerView` and `CorporateGovernanceView` are also proposed. `tech_subspace_banking` is referenced by code but absent from the current technology catalog. Saves retain household, market, industry and corporate tax accounts, planetary and imperial balance sheets, courier ships and the contribution setting. The lifecycle order at the end of this file remains a design target beyond the new passes.

Households on known breathable planets and moons use ambient oxygen without a market purchase. Households on airless or hostile bodies still buy `oxygen_gas`. Water electrolysis can produce market oxygen where built and supplied, but generated enclosed settlements still rely on opening stock. This is a market-demand rule rather than a modeled atmospheric oxygen cycle.

Generated homeworlds have not yet demonstrated a stable economy. The recurring audit findings, reproduction commands and next checks are recorded in [Economic balance audit log](EconomicBalanceAudit.md). In one reproducible 120-day opening audit, paid industry employment fell from 1.102 billion on day 1 to 396 million on day 120, and producing facilities fell from 217 of 249 to 87 of 283. At day 120, 98 facilities reported no order-backed work and 41 reported no funded profitable demand or available inputs; seven more failed the expected-receipts test. Major household goods markets held about 21–25 days of demand. The same run recorded 840 million unemployed workers, 24.5% of a 3.431 billion active labor force. Employment totals were 419 million public, 396 million industry, 970 million service and 807 million artisan workers; 1.278 billion working-age residents were outside the labor force, including 689 million estimated unpaid domestic workers. The model does not yet separately record unpaid work performed at an employer. These are diagnostic observations, not evidence of equilibrium. Public job quotas are funding targets: teachers and scientists draw wages from education, police from law and order, medical workers from health services, engineers and technicians in public service from infrastructure and soldiers from the militia allocation. State-owned industry employees are separate from public service employees and are paid from the facility's operating balance. Municipal salaries and funded non-payroll public services are tracked separately from welfare transfers; unpaid expenses create local debt. Broad civilian employment and a perpetual economic balance remain unfinished.

#### Economic expansion and investment demand

Factory construction and facility expansion, residential construction and corporate investment already provide ways to add capacity or assets. Corporate investment is shortage-led: it requires local unmet demand and a profitable opportunity. These controls can add supply, but they do not create broad new demand on their own. The 120-day audit above shows why simply adding factories would worsen idle capacity while market stocks remain high.

The missing growth flow is funded capital formation that creates actual assets and purchases. Public or corporate investment should spend the investor's own available funds on a concrete project such as housing, infrastructure, production capacity or a space structure. Project material and labor orders then become real demand; the completed asset can create later operating, maintenance and replacement needs. Do not add a blanket multiplier to household consumption, factory output or market demand to simulate growth. A general automatic investment budget and project-priority policy are not implemented yet.

#### Universal credits
- All financial transactions use universal credits, representing the liquid fiat wealth or asset-backed reserves of an empire.
- Credits can be spent globally to subsidize planetary deficits, fund technology research or pay for ship module manufacturing.

#### Public economy
The public economy represents the liquid credit reserves controlled directly by the empire's central government.
- **State revenue:** Planetary income taxes, corporate profit-tax payments and docking fees first enter municipal accounts. They become imperial treasury receipts only when a contribution reaches the treasury. State-owned facility sales replenish that facility's operating balance, while delivered couriers enter the central treasury. Same-body industry sales do not pay a gross corporate sale tariff.
- **State expenditures:** The treasury pays for central projects and transfers opening working capital to new public facilities. Local public sector allocations fund service wages and other municipal spending. Each state-owned industry pays its own wages, inputs, power, fuel and maintenance from its operating balance; an unfunded operating balance can become negative through maintenance, recording facility-level debt.
- **Planetary subsidies:** If a frontier colony's localized public maintenance exceeds its tax collection, the state treasury can pump credits directly into the world to prevent structural decay, assuming a secure logistics network is active.

#### System economy and public sector allocation
Education, law and order, health services, welfare, general public services, infrastructure and planetary militias each receive an adjustable part of the system economy budget. The game calculates requirements for each of these areas from modeled payroll, claims, public demand, assets and population. The frontend displays current requirements and allocations so the user can make informed decisions.
- **Tax level:** Set per planetary system. Can be set by the governor of the system or directly by the player. Determines the income tax rate levied on private citizen wages and corporate activities in the system.
- **Education:** Funds teacher and scientist payroll plus service-sector support for education operations. Improves the intelligence level of people from the system, notably younger generations. High levels grant a positive happiness effect while low levels produce discontent. Functions as the primary driver for upward social mobility.
- **Law and order:** Funds police payroll plus service-sector support for law operations. Suppresses crime, safeguards commerce and audits corporate ledgers. High levels grant a positive happiness effect while low levels yield lawlessness.
- **Health services:** Funds medical staffing, healthcare delivery and service-sector support for health operations. The general-services allocation funds the public share of resident general-service demand; household shares are paid directly by households. Welfare transfers have their own funding slider.
- **Infrastructure and industry:** Funds public engineers and technicians and may support individually selected loss-making state-owned facilities from the remaining daily allocation. Transit and spaceport logistics are part of infrastructure. Other proposed throughput, ecological and wear effects remain design goals.
- **Military:** Provides a defensive militia for the system to deter invasions and suppress civil unrest. Functions as the primary recruitment ground for the imperial navy, scaling the pool of hireable soldiers and ship crew.
- **Empire contribution:** The only signed slider, from -100% to +100% of the daily public budget. Positive values request a transfer from local credits to the central treasury. Negative values request an empire subsidy for the system. All sector allocation and tax sliders remain nonnegative. The UI shows the requested transfer in credits per day and the last local transfer. A positive local transfer may still be aboard a courier before the imperial treasury receives it.

The seven sector sliders independently fund a selected percentage of each sector's calculated daily requirement. They do not divide a fixed total between sectors and are not normalized against one another. The daily budget is the sum of the funded requirements and changes with population, staffing targets, welfare claims, service demand and recorded assets. Public staffing targets scale with current population and do not impose minimum staff counts on a tiny colony. The municipal pass distributes system-level public costs across inhabited bodies in proportion to population. The infrastructure allocation also caps the pool available for selected state-owned facility subsidies after public engineer and technician wages. Losses and a shortfall in next-day payroll determine each selected facility's request; if requests exceed the pool, support is prorated. `publicIndustrySubsidiesCredits` is a separately reported subcomponent of `publicSectorFundingCredits`: it records the part transferred to state facilities, while the remainder funds delivered public services and material purchases. Unspent material purchasing allowance is returned before the municipal close is journaled, so the financial ledger records the final net public spending. Public service and transport payments are posted to service-sector accounts. The balance sheet, treasury ledger and economy overview count their combined amount once. The signed transfer target is `empireContributionRate * totalBudgetCredits` each day. A positive transfer is limited by available local credits after outstanding local debt is repaid. A negative transfer disburses the requested subsidy even when the imperial treasury is insufficient; the unfunded part becomes imperial debt. Zero requests no transfer. A system may run a daily deficit even after receiving a subsidy.

#### Education and public staffing after budget changes (Draft)

The budget command stores each sector's selected funding percentage. The engine recalculates daily requirements from current population, policy staffing targets, current welfare claims, general service demand and recorded municipal assets. The budget editor previews those calculated costs for the current snapshot. Applying a new percentage changes funded job targets and other sector spending; the household payroll pass caps jobs by sector funding and fills them from local workers. Education payroll also limits growth from the last recorded staffing. Research runs after the economy pass and uses the resulting scientist payroll.

Scenario setup, system staffing targets and municipal population shares use residents on planets, moons, asteroid belts and orbital stations in that system. Populated belts and stations receive local balance sheets, so their public wages, taxes, welfare, material purchases and industry subsidies settle locally. They can also receive corporate tax allocated to inhabited bodies. This keeps population-based staffing and budgets aligned with the bodies whose households can receive education services and enter those professions.

The economic overview's system population and inhabited-location count include asteroid belts and orbital stations. Its local settlement ledger shows populated belts and stations alongside planets and moons, with station rows opening the station view. The empire population total also includes residents on controlled-system belts and stations.

On the first day of each campaign calendar month, payroll can add up to 5% of funded scientist vacancies and 10% of funded teacher vacancies, with at least one opening at a positive rate. Local qualified workers and the sector wage budget still constrain the actual hires. Payroll settles daily and initial campaign payroll can establish baseline staffing. Funding cuts cap paid headcount at the next daily settlement. Education and on-the-job learning still accrue daily. Fractional recruitment and training progress across days and planned staff retention remain draft mechanics.

This makes staffing losses faster than recovery. When funding returns, paid positions reopen at successive monthly reviews. Workers retain their attained education and proficiency through a payroll cut, so people who are still qualified can return as positions reopen. Funded positions can guide daily retraining between reviews so newly qualified workers can be ready when hiring resumes.

Actual education expenditure should influence how quickly the population's education level changes over time. General education builds across younger cohorts and adults can improve their existing skills through continuing education. Sustained funding cuts can slow those gains and eventually lower the population average as cohorts are replaced. A slider change leaves the education and qualifications people have already earned in place.

Education expenditure should also influence the rate at which people train for any new profession. Define how strongly each profession responds in data. Scientist training should be much more sensitive to public education expenditure than miner training, where more of the relevant learning can happen on the job. Miners still benefit from general education and can receive vocational training. Use each profession's training sensitivity for both public and private employment.

Track attained education separately from proficiency in the current profession. When a group enters a profession, better attained education should give it higher starting proficiency. The size of that advantage should be defined per profession in data and can be larger for scientists than for miners. Workers then improve through experience and continuing education. Base starting proficiency on the group's education when it qualifies, so a budget change affects future learning without rewriting proficiency already earned.

The household payroll pass records average attained education and current proficiency by body, species and profession. It estimates missing values from the local education index at initialization. Retraining carries the worker's education into the new profession and uses the starting proficiency range in `workforce_skills.properties`. When workers join an existing group, the stored averages are weighted by headcount.

After daily payroll, learning uses the ratio of the system's allocated education budget to a daily per-resident funding requirement, capped at full coverage. This abstracts school equipment, infrastructure and building standards. Actual learning also depends on local paid teachers relative to a population-based requirement. Each paid teacher contributes according to their group's attained education and teaching proficiency. The teaching factor is capped at full coverage. Paid employment adds job experience in proportion to the share of the group working. Continuing education adds proficiency for working-age residents, weighted by profession. The rates and requirements in `workforce_skills.properties` are provisional. Gains slow as the group approaches full attainment or proficiency.

Research points per paid scientist now include a proficiency modifier shared by daily progress and research estimates. A proficiency of 50% gives baseline output. The provisional range is 90% to 110% of baseline. The modifier applies to scientist groups with recorded proficiency. Job output outside research and education changes from cohort turnover remain draft mechanics.

Daily retraining now applies two limits from `workforce_skills.properties`. A shared limit restricts departures from each source profession. A destination limit restricts entrants based on available workers and the same education funding and teaching coverage used for daily learning. The training pass uses the previous payroll because it runs before today's staff are assigned. Both public and private vacancies use the same destination rule.

Scientist qualifications average 0.1% of eligible workers per day at full education coverage and 0.0125% at baseline, subject to vacancies and the source limit. This represents completions from people already in training. A four-year bachelor's degree is a useful reference, and research professions can require further study. Small groups use reproducible fractional rounding instead of a guaranteed daily graduate. [EducationUSA on undergraduate education](https://educationusa.state.gov/your-5-steps-us-study/research-your-options/undergraduate/what-us-undergraduate-student) and [BLS on medical scientist qualifications](https://www.bls.gov/ooh/life-physical-and-social-science/medical-scientists.htm).

The system budget view shows funded positions, staff paid at the last payroll and vacancies separately for teachers and scientists. The funded figures use the applied budget and the same wage limits as payroll. When payroll has been recorded, the view can also show how many of those vacancies are eligible to open at the next monthly review. Actual hires depend on available qualified workers. Research effort percentages divide the paid scientist workforce. Recruitment and training rates, profession sensitivities, the timing of staffing reductions and the pace of general education gains are open balance decisions.

#### Recorded balances and debt ownership
`PlanetaryBalanceSheet` stores each body's daily revenue, daily expenditure, net balance, liquid reserve and outstanding municipal debt. A negative daily balance consumes that body's reserve first and any remaining shortfall increases its debt. Later surpluses or subsidies repay existing debt before a reserve can grow or a positive empire contribution can leave. System revenue, expenditure and debt are sums of these local sheets, not a second set of obligations. A depopulated body's debt and reserve remain on its last sheet until the body is processed again.

`ImperialBalanceSheet` stores the central treasury's last-day receipts, expenditures, outstanding debt and debt principal repaid. Receipts are counted when electronic contributions or couriers actually reach the treasury. State-owned industry sales remain in the facility account. Corporate profit tax remains municipal revenue until transferred. Expenditures include central subsidies, initial public facility capital and commands that spend central credits. Local service wages and optional industry support are municipal expenses. Subsidies may create imperial debt when the treasury cannot fund them. Later treasury cash repays this debt; principal repayment is shown separately from that day's operating expenditure. No interest, creditor market or debt-service penalty is implemented. Local debt is not copied to the imperial ledger.

#### System administrative pipeline and bureaucrat integration
Allocating liquid credits to system sectors is necessary but insufficient on its own. Every sector requires institutional oversight provided by the `bureaucrat` citizen strata. Without sufficient bureaucrats, funding suffers from administrative bottlenecks, corruption and clerical stagnation.

Draft:
- **Baseline sector spending:**
  $$S_i = \frac{B_i}{P_{\text{total}}}$$
  where $B_i$ is the credit allocation to sector $i$ and $P_{\text{total}}$ is the total system population headcount.

- **Baseline sector efficiency ($E_{\text{base}, i}$):**
  $$E_{\text{base}, i} = \min\left(1.50, \frac{S_i}{S_{\text{target}, i}}\right)$$
  where $S_{\text{target}, i}$ is the target per-capita spending baseline (standard default: 10.0 credits per citizen).

- **Sector administrative demand ($D_{\text{admin}, i}$):**
  $$D_{\text{admin}, i} = \text{ceil}(P_{\text{total}} \times \alpha_i \times E_{\text{base}, i})$$
  where $\alpha_i$ represents the bureaucrat demand coefficient:
  - Education: $\alpha_{\text{edu}} = 0.005$ (5 bureaucrats per 1,000 citizens at baseline)
  - Law and order: $\alpha_{\text{law}} = 0.008$ (8 bureaucrats per 1,000 citizens at baseline)
  - Health services: $\alpha_{\text{health}} = 0.006$ (6 bureaucrats per 1,000 citizens at baseline)
  - Infrastructure: $\alpha_{\text{infra}} = 0.004$ (4 bureaucrats per 1,000 citizens at baseline)
  - Military: $\alpha_{\text{mil}} = 0.005$ (5 bureaucrats per 1,000 citizens at baseline)

- **Total administrative demand and bureaucrat allocation:**
  $$D_{\text{admin}, \text{total}} = \sum_{i} D_{\text{admin}, i}$$
  If the available system bureaucrat headcount $B_{\text{available}}$ is less than $D_{\text{admin}, \text{total}}$, available personnel are distributed across sectors according to governor-assigned priority weights $w_i$ (defaulting to equal weighting):
  $$B_{\text{assigned}, i} = B_{\text{available}} \times \frac{w_i \cdot D_{\text{admin}, i}}{\sum_{j} w_j \cdot D_{\text{admin}, j}}$$

- **Administrative efficiency ratio ($A_i$):**
  $$A_i = \min\left(1.0, \frac{B_{\text{assigned}, i}}{D_{\text{admin}, i} + \epsilon}\right)$$

- **Effective sector efficiency ($E_{\text{eff}, i}$):**
  $$E_{\text{eff}, i} = E_{\text{base}, i} \times (0.35 + 0.65 \times A_i)$$
  A total deficit of bureaucrats ($A_i = 0$) caps effective efficiency at 35% of baseline funding due to unmanaged red tape, lost manifests and organizational paralysis.

#### Sector equations and downstream mechanics

##### 1. Education: upward social mobility and technological scaling
Education consolidates academic institutions, research laboratories and vocational retraining centers.

Draft:
- **Upward social mobility pass:**
  Every turn, the engine evaluates working-age cohorts in low-complexity strata (`laborer`, `miner` and `farmer`). A fraction of these cohorts is retrained into higher-complexity professions:
  $$\text{Strata Upgrade Rate} = \text{Base Mobility Rate} \times E_{\text{eff}, \text{edu}}$$
  where $\text{Base Mobility Rate} = 0.02$ (2% baseline per turn). People only retrain if they will earn better in other jobs. Lacking enough higher level jobs and given demand for simpler jobs, people can also change from a higher to a lower level.
  Retrained cohorts are distributed into higher strata according to systemic demand:
  - Up to 40% upgrade to `technician`
  - Up to 25% upgrade to `engineer`
  - Up to 20% upgrade to `teacher`
  - Up to 10% upgrade to `medical_worker`
  - Up to 5% upgrade to `scientist`

  Cohorts that do not have their needs met are more likely to retrain, either up or down according to system demand.

- **Local research generation:**
  Hired `scientist` cohorts generate raw research points for the global technology tree:
  $$\text{Tech Points per Turn} = N_{\text{scientist}} \times \beta_{\text{tech}} \times E_{\text{eff}, \text{edu}} \times (1.0 + M_{\text{tech}})$$
  where $\beta_{\text{tech}} = 1.0$ point per scientist and $M_{\text{tech}}$ represents imperial research multipliers.

- **Manufacturing complexity tolerance:**
  High education enables industrial facilities to manufacture complex component blueprints without defect backlogs:
  $$\text{Complexity Bonus} = \text{round}(2.0 \times E_{\text{eff}, \text{edu}})$$

##### 2. Law and order: customs auditing and crime suppression
Law and order consolidates planetary constabularies, orbital customs checkpoints, financial auditing bureaus and judicial tribunals.

Draft:
- **Smuggling detection rate ($D_{\text{smuggle}}$):**
  $$D_{\text{smuggle}} = \text{clamp}\left(0.05, 0.95, 0.15 + 0.70 \times E_{\text{eff}, \text{law}} - 0.20 \times \frac{\text{Hub Trade Volume}}{\text{Hub Capacity}}\right)$$
  When an autonomous corporate freighter attempts to evade tariffs through unpoliced channels, $D_{\text{smuggle}}$ determines interception probability. Caught freighters are assessed a fine equal to $2.5 \times \text{Cargo Value}$ deposited into the public treasury. Vessels with repeated infractions are impounded.

- **Systemic crime index:**
  $$\text{Crime Index} = \text{clamp}\left(0.0, 1.0, \frac{\text{Hub Trade Volume}}{10{,}000} \times (1.0 - E_{\text{eff}, \text{law}}) + (1.0 - \text{Happiness}) \times 0.50\right)$$

- **Downstream crime penalties:**
  - Worker absenteeism: $P_{\text{absent}} = 0.15 \times \text{Crime Index}$ (percentage reduction in industrial output).
  - Storage inventory shrinkage: $S_{\text{shrink}} = 0.05 \times \text{Crime Index}$ (percentage of commercial hub warehouse materials lost per turn).
  - Happiness penalty: $\Delta H_{\text{crime}} = -0.25 \times \text{Crime Index}$.

##### 3. Health and welfare: demographic resilience and social safety nets
Health services fund medical workers, healthcare delivery and health-sector service support such as cleaning and security. Education and the other public-sector sliders also include the service-sector costs of supporting their own operations. Welfare independently funds retirement pensions and means-tested basic-needs transfers. A separate general public-services allocation funds the public share of general resident services; households pay their private share directly. The system economy workbench has separate allocations for health services, welfare and general public services so reducing one does not directly reduce another sector's delivery. More detailed welfare eligibility and benefit policies remain future design work.

Draft:
- **Net population growth modifier ($\Delta g$):**
  $$\Delta g = (E_{\text{eff}, \text{health}} - 1.0) \times 0.015 - \text{Environmental Penalty} \times 0.01$$

- **Bio-resilience factor ($B_r$):**
  $$B_r = \text{clamp}(0.0, 1.0, 0.20 + 0.80 \times E_{\text{eff}, \text{health}})$$
  - Disease outbreak probability: $P_{\text{outbreak}} = P_{\text{base}} \times (1.0 - B_r)$
  - Epidemic mortality: $M_{\text{epidemic}} = M_{\text{base}} \times (1.0 - 0.75 \times B_r)$

- **Future welfare policy:** Eligibility, payment levels, healthcare coverage and how benefits respond to sector efficiency still need player-facing policy definitions. The live rule below guarantees purchasing power for available basic goods and expected electricity regardless of sector efficiency; any unfunded expense is recorded as municipal debt.

##### 4. Infrastructure: surface-to-orbit logistics and ecological baselines
Infrastructure funds spaceport maintenance, transport corridors, utility power grids, mass drivers and environmental life support scrubbers.

Draft:
- **Orbital lift cost subsidies:**
  High infrastructure funding reduces operational lift overhead:
  - Spaceport handling fee discount: $\text{Discount}_{\text{port}} = \min(0.80, 0.20 \times E_{\text{eff}, \text{infra}})$
  - Vehicle turnaround wear discount: $\text{Discount}_{\text{wear}} = \min(0.70, 0.30 \times E_{\text{eff}, \text{infra}})$

- **Ecological baseline and environmental penalty:**
  Hostile celestial environments have a native environmental penalty score ($P_{\text{env}}$):
  $$P_{\text{env}} = \max\left(0.0, \text{Radiation Level} \times 0.40 + \text{Atmospheric Toxicity} \times 0.40 + \frac{|\text{Surface Temp} - 288|}{100} \times 0.20\right)$$
  If $E_{\text{eff}, \text{infra}} < P_{\text{env}}$, the colony experiences an environmental deficit ($\Delta_{\text{env}} = P_{\text{env}} - E_{\text{eff}, \text{infra}}$):
  - Structural decay rate: $D_{\text{decay}} = \Delta_{\text{env}} \times 0.05$ per turn to all building durability.
  - Population mortality increase: $M_{\text{env}} = \Delta_{\text{env}} \times 0.02$ per turn.

- **Operational throughput bonus:**
  $$\text{Throughput Bonus} = 0.10 \times (E_{\text{eff}, \text{infra}} - 1.0)$$
  Applied as an efficiency multiplier to all active industrial processors and refineries.

##### 5. Military: recruitment pools and martial stabilization
Military coordinates planetary defense forces, naval conscription offices, fortification maintenance and orbital security garrisons.

Draft:
- **Recruitment yield coefficient ($Y_{\text{recruit}}$):**
  $$Y_{\text{recruit}} = \max(0.0, 0.01 \times P_{\text{eligible}} \times E_{\text{eff}, \text{mil}})$$
  where $P_{\text{eligible}}$ is the non-essential working-age population. Fresh recruits are transferred each turn to the empire's central recruitment reserves as `soldiers` and `ship_crew`.

- **Unrest index and garrison strike suppression:**
  $$\text{Unrest Index} = \text{clamp}(0.0, 1.0, (1.0 - \text{Happiness}) \times 0.70 + \text{Tax Rate} \times 0.30)$$
  If $\text{Unrest Index} > 0.60$, a worker strike triggers, halting local production. A stationed garrison suppresses the strike if:
  $$\frac{N_{\text{soldier}}}{P_{\text{total}}} \ge 0.02 \times \text{Unrest Index}$$
  Successful suppression breaks the strike and restores production, but inflicts a $-0.15$ happiness penalty and $-0.05$ trust penalty for 5 turns.

#### Planetary balance sheets and municipal finance
The design target gives every colony, outpost and space station an autonomous localized balance sheet. The current municipal pass calculates sheets for populated planets and moons. Space stations do not yet have their own public finance ledger.

##### Planetary balance sheet data structure
In the codebase, planetary balance sheets are represented by immutable records:

```java
public record PlanetaryBalanceSheet(
        String planetId,
        String systemId,
        String empireId,
        double grossPlanetaryProduct,
        double incomeTaxRevenue,
        double corporateProfitTaxRevenue,
        double dockingFeeRevenue,
        double totalRevenueCredits,
        double workforceSalaries,
        double facilityMaintenanceCosts,
        double publicWelfareExpenditures,
        double infrastructureUpkeepCosts,
        double totalExpenditureCredits,
        double netBalanceCredits,
        double uncollectedLocalCredits,
        double centralSubsidyReceivedCredits,
        double publicSectorFundingCredits,
        double empireTransferCredits,
        double outstandingDebtCredits
) {}
```

##### Revenue formulas and local tax collection
Income and corporate profit-tax collection run today; detailed docking charges remain draft.
- **Planetary income tax:**
  $$R_{\text{income}} = \sum_{\text{cohorts}} (N_{\text{cohort}} \times W_{\text{strata}} \times \tau_{\text{system}})$$
  where $W_{\text{strata}}$ is the wage rate of the profession and $\tau_{\text{system}}$ is the system income tax rate.
- **Corporate profit tax:**
  $$R_{\text{corporate}} = \min(\text{available corporate cash},\;\text{prior unpaid tax} + \tau_{\text{corporate}}\max(0,\text{realized profit} - \text{carried losses}))$$
  Realized profit sums the corporation's facility sales minus input costs and wages. Losses reduce later taxable profit, and assessed tax that cannot be paid remains a corporate liability. Only tax actually paid enters municipal revenue.
- **Commercial docking and handling fees:**
  $$R_{\text{docking}} = \sum_{\text{docked vessels}} \text{Spaceport Fee Credits}$$
- **Total localized revenue:**
  $$R_{\text{total}} = R_{\text{income}} + R_{\text{corporate}} + R_{\text{docking}}$$

##### Municipal expenditures and facility upkeep
Draft:
- **Workforce salaries (state personnel):**
  $$E_{\text{salaries}} = \sum_{\text{state employees}} (N_{\text{worker}} \times W_{\text{strata}})$$
  covers active `soldiers`, `scientists`, `bureaucrats`, `police`, `teachers` and `medical workers`.
- **Facility maintenance:**
  State-owned industry pays its own daily maintenance from its facility balance. Unpaid maintenance becomes facility-level debt rather than an automatic municipal expense.
- **Public welfare expenditures:**
  $$E_{\text{welfare}} = C_{\text{pension}} + \text{Means-tested Basic-needs Credits}$$
- **Infrastructure upkeep:**
  $$E_{\text{infra}} = \text{Grid Power Maintenance} + \text{Life Support Maintenance}$$
- **Total localized expenditures:**
  $$E_{\text{total}} = E_{\text{public payroll}} + E_{\text{funded public services}} + E_{\text{welfare paid}} + E_{\text{infra}}$$
  The current implementation distributes the daily public budget among inhabited bodies by population share. Public service salaries, selected industry support, health services and welfare transfers draw from their respective allocations. Unfunded welfare claims and other unpaid expenses become local debt. Infrastructure upkeep is an additional expense.

##### Deficit handling and emergency state bailouts
- **Net balance:** $\Delta B = R_{\text{total}} - E_{\text{total}}$.
- **Surplus resolution:** When $\Delta B > 0$, credits accumulate in `uncollectedLocalCredits`. A positive empire contribution setting remits up to its requested amount from available local credits; the rest remains local.
- **Deficit resolution:** When $\Delta B < 0$, the deficit is paid from local credit reserves. If local reserves are exhausted, the unpaid amount accumulates in `outstandingDebtCredits` on that body. An empire subsidy may reduce the body's debt while increasing imperial debt if central cash is insufficient. Service-collapse effects below are not yet modeled.
  - A separate emergency auto-subsidy setting is a design target, not current behavior.
  - If subsidies cannot reach the world (due to lack of couriers or trade route blockades), local municipal services collapse: facility efficiency drops by 25% per turn, crime spikes by +0.30 and citizen happiness drops by -0.35.

#### Private economy and civilian markets
The private economy governs capital generation, disposable income and daily consumer spending by citizens.

New campaigns begin with zero municipal balances; the first daily tick posts the first actual revenues and expenses.

Market purchases deplete available order supply. Before spot-price updates, desired household demand is rebuilt from the current population's compatible basic nutrients, required life support, industrial-level electricity and optional goods. Recipe input demand is also refreshed from operating facilities. A non-Hive hub purchases facility output only when one of these modeled demands exists and its stock is below 30 days of that demand; unsold output stays with the facility. These are desired quantities, not guaranteed purchases; household cash and available stock still limit actual consumption. A zero-demand commodity such as mined gold has no automatic hub buyer until a consumer or industrial use is modeled.

The household pass groups derived cohorts by body, race and profession. Working-age citizens (18 through 64) earn wages only when a public system job or a funded industrial facility job is available. Retired citizens receive a small fixed pension. Before shopping, each household applies its after-tax wages, pension and savings to the cost of its available species-specific basic goods and expected electricity. A means-tested welfare payment, controlled by the welfare allocation, covers a share of any remaining gap. It is not taxed and does not intentionally fund optional goods. When a basic good is out of stock, its unavailable quantity receives no cash top-up and remains an unmet need. Public service wages are limited by their corresponding sector allocation. State-owned facility wages reduce that facility's operating balance and corporate facility wages reduce the owner's reserves. The system income tax rate applies to wages actually paid, not pensions or welfare; each body's tax receipts enter its municipal balance sheet and therefore its system and empire reports. If its empire has `electricity` and `industrial_production`, electricity is also a tier 1 need; the household reserves its expected power bill before optional `consumer_goods` and `luxury_goods`. Electricity is billed on the grid at 0.02 credits per kWh and recorded as spending and unmet basic kWh. Material purchases reduce market stock and add credits to the hub's trading cash, which can buy facility output. The account separately reports unmet basic kilograms, unmet electricity kWh and secondary and luxury fulfillment. Existing savings are reassigned between profession groups in proportion to changing headcounts within the same local body and race, following the same custody rule used for household durable goods; reassignment is explicitly journaled and conserves cash. Savings for groups that disappear without a matching local group remain in their estate accounts.

##### Single-education cohort model and colony fragmentation
Every citizen cohort represents exclusively one education and profession profile (`miner`, `technician`, `engineer`, `medical_worker`, `bureaucrat`, `police`, `soldier`, `farmer`, `scientist`, `teacher`). Because skills cannot be arbitrarily mixed within a single cohort, colonies naturally operate as an ensemble of specialized cohort fragments:
- **Standard cohort unit:** $1.0\text{ standard cohort} = 100{,}000\text{ citizens}$.
- **Continuous fractional efficiency:** Partially filled fragments operate at linear fractional efficiency:
  $$\text{Cohort Fraction} = \frac{\text{Headcount}}{100{,}000}$$
  A fragment of 16,000 miners represents 0.16 cohorts and operates at continuous fractional capacity.
- **Facility staffing and multi-profession bottlenecks:** Facilities require specific profession quotas. When a colony lacks sufficient personnel in any required profession, operational output scales with the most severe bottleneck:
  $$\text{Facility Operational Efficiency} = \min_{p} \left( \frac{\text{Assigned Headcount}_p}{\text{Required Headcount}_p}, 1.0 \right)$$
- **Colony specialization profiles:** Frontier mining outposts, agricultural domes and industrial worlds maintain distinct cohort fragment distributions to satisfy technical and administrative quotas.

##### Citizen wage scales by profession complexity
Professions receive base credit compensation per turn according to technical complexity:

| Complexity tier | Professions | Base wage (credits/turn) |
| :--- | :--- | :--- |
| Low complexity | `laborer`, `miner`, `farmer` | 10.0 |
| Medium complexity | `technician`, `police`, `teacher` | 25.0 |
| High complexity | `engineer`, `medical_worker`, `bureaucrat` | 50.0 |
| Elite complexity | `scientist`, `ship_captain`, `executive` | 100.0 |

Draft:
- **Disposable income:**
  $$I_{\text{disp}} = W_{\text{strata}} \times (1.0 - \tau_{\text{system}})$$

##### Civilian purchasing and consumption loop
Every turn, employed citizens spend disposable income on biological and social necessities:
- **Nutrient purchasing:** Citizens buy compatible food from local commercial hubs:
  $$C_{\text{nutrient}} = \text{Daily Food Requirement} \times \text{Local Nutrient Spot Price}$$
- **Residential rent:** Housing upkeep paid to habitation module operators:
  $$C_{\text{rent}} = \text{Habitation Base Upkeep} \times \text{Zoning Multiplier}$$
- **Out-of-pocket healthcare:** If public health-service delivery is below 1.0, citizens pay private medical corporations:
  $$C_{\text{health}} = \max(0.0, 1.0 - E_{\text{eff}, \text{health}}) \times 8.0\text{ credits}$$

###### Every cohort has three levels of needs. 
  - Basic needs are what is needed for survival, typically food and housing. Not having basic needs met, means the citizen is in a state of starvation and will eventually die.
  - Secondary needs are what is needed for a satisfactory life style. Not having secondary needs met, means the citizen will have reduced happiness. 
  - Luxury needs are what is needed for comfort and luxury. Not having luxury needs met have no negative impact, but having them met increases happiness.

#####  Strategic interaction with society types
  - Individualist: The cohort uses its private wallet salary to purchase these tiers from the CommerceHub. If a corporation is hoarding goods or charging exorbitant prices, secondary and luxury tiers fail first.
  - Collectivist: The state can set price caps on basic goods to guarantee everyone survives, but this might lower corporate profits, meaning the state must step in with subsidies to keep secondary/luxury production alive.
  - Hive Mind: Money is bypassed entirely. The central engine allocates raw biomass and energy directly to the cohorts from central storage nodes. Tiers 2 and 3 are either completely deactivated or translated into raw "Drone Maintenance Processing Units" to optimize collective network throughput.

##### Private savings and demographic feedback
Draft:
- **Net turn savings:**
  $$\Delta \text{Savings} = I_{\text{disp}} - (C_{\text{nutrient}} + C_{\text{rent}} + C_{\text{health}})$$
- **Prosperity and happiness modifier:**
  If $\Delta \text{Savings} > 0$, accumulated savings increase citizen living standards, adding up to $+0.20$ to happiness.
  If $\Delta \text{Savings} < 0$, citizens deplete savings. Once depleted, citizens enter poverty, triggering food rationing, a $-0.35$ happiness penalty and an unrest surge.

#### Autonomous private corporations

##### Capital accumulation and shortcoming resolution
Profits generated from civilian transactions (food sales, residential rent, private clinics) aggregate into corporate investment pools.
- **Market shortcoming score ($S_m$):**
  The score is the unmet share of local demand multiplied by the posted spot-price modifier (posted price divided by reference price):
  It is zero when demand is zero or local supply meets demand. With no supply, the unmet share is 1 regardless of commodity quantity, keeping the score comparable across market sizes. The infrastructure investment threshold is data-defined in [corporate_investment_policy.json](../../engine/src/main/resources/corporate_investment_policy.json), currently 0.50; corporations also require a profitable opportunity before investing.
  $$S_m = \max(0, \frac{D - S}{D}) \times \frac{P_{spot}}{P_{reference}}$$
- **Autonomous investment action:** When $S_m$ meets or exceeds threshold $\theta_{\text{invest}}$, corporations allocate capital to build extraction sites, construct refineries or commission commercial freighters to exploit arbitrage opportunities.

##### State governance and corporate taxation
The sovereign empire regulates corporate behavior without micro-managing individual vessels:
- **Corporate profit tax ($\tau_{\text{corporate}}$):** Applies to positive realized earnings across a corporation's facilities and assigned trade routes after modeled costs and carried losses. Quoted net asteroid-mining returns are included; only sales with a cost quote contribute, using the quoted fuel cost estimate; sales without one are excluded. Ship-retirement salvage proceeds are excluded until the retired asset's book value and disposal costs are tracked; other fleet income is not included yet. Actual payments enter populated local municipal balances while unpaid assessed tax stays on the corporation's persistent tax account. A possible VAT on eligible purchases would be separate and its rules remain draft.
- **Sector subsidies:** State credit grants directed to specific corporate orientations (`EXTRACTION`, `MANUFACTURING`, `AGRICULTURE`, `TRANSPORT`) to guide investment toward strategic shortages.
- **Public zoning restrictions:** State zoning laws can reserve planetary slots exclusively for military shipyards or government research complexes, prohibiting private commercial construction.

##### Nationalization of corporate assets
In emergencies or wartime, the state can forcefully nationalize corporate assets (such as cargo freighters or mining platforms):
- Assets transfer immediately to the public sector.
- Inflicts a severe corporate trust penalty (-50 trust), raises private market prices by 30% and causes corporate capital flight to foreign systems.

#### The hive mind command economy
Current generated hive societies have no corporations or household accounts. Their industry uses allocated workers and actual local power and materials. Produced goods enter the local hub inventory without credit settlement, with excess held as facility stock. Hive population consumption and a unified state stockpile are not implemented.

Draft:
- **Zero-market mechanics:** Hive minds would collect no taxes, pay no wages and track no citizen happiness or commercial profits.
- **Unified command grid:** Extracted materials, energy and manufactured goods would flow into state stockpiles. Populations would consume food and life support as raw industrial maintenance.
- **Demographic trade-off:** Hive minds would avoid tax evasion, strikes, corporate monopolies and crime leakage. They would lack autonomous corporate initiative and require player-managed supply chains and facility expansion.

#### Currency logistics, courier ships and electronic banking

##### Physical currency latency and courier dispatch rules
Universal credits generated on distant colonies do not teleport instantly to the imperial treasury during early eras. Physical currency caches must be hauled across interstellar distances.
The current implementation dispatches a courier for each positive scheduled contribution when electronic banking is unavailable, even below the draft thresholds below. Negative subsidies credit local reserves immediately; outbound subsidy couriers and route blockade checks are not implemented yet.

Draft:
- **Courier dispatch trigger:**
  A colony dispatches an autonomous `CourierShip` when:
  1. `uncollectedLocalCredits` $\ge T_{\text{threshold}}$ (standard threshold: 10,000 credits); or
  2. Scheduled courier cycle elapsed (every 10 turns) with uncollected balance $\ge 1{,}000$ credits.
- **Transit route and cargo payload:**
  The courier ship loads the local credits into physical vaults and charts a course to the imperial capital or regional sector treasury.

##### Courier ship transit and piracy risk
- **Vulnerability:** Unescorted courier ships are prime targets for pirate raiders and shadow syndicates.
- **Interception probability ($P_{\text{intercept}}$):**
  $$P_{\text{intercept}} = \text{clamp}\left(0.0, 0.45, 0.50 \times \overline{\text{Crime Index}}_{\text{route}}\right)$$
  where $\overline{\text{Crime Index}}_{\text{route}}$ is the average crime metric along the systems traversed.
- **Looting consequence:** Intercepted couriers lose their stored credits, which are transferred directly into pirate shadow capital pools to fund rogue combat fleets.

##### Quantum sub-space electronic banking transition
- **Technology unlock:** Researching `tech_subspace_banking` (Quantum Sub-space Electronic Banking, tier 3 communications) unlocks instant digital capital synchronization.
- **Mechanical effect:** Eliminates physical currency latency. Planetary surpluses and central subsidies transfer instantaneously at the end of each turn with zero courier requirements and zero piracy vulnerability.

#### Control layer commands and player governance
The control module provides validated commands for managing the economy:
- `SetSystemEconomyBudgetCommand`: Sets five nonnegative sector shares, the daily public budget, the system income tax rate and the signed empire contribution percentage.
- `SetPlanetaryTaxRateCommand`: Sets localized income tax rate $\tau_{\text{system}}$ (valid bounds: 0.0 to 0.50).
- `SetEmpireCorporateTaxCommand`: Adjusts empire-wide corporate production tariff $\tau_{\text{corporate}}$ (valid bounds: 0.0 to 0.40).
- `SetPlanetarySubsidyCommand`: Authorizes central treasury credit disbursements to deficit worlds.
- `SubsidizeCorporateSectorCommand`: Issues targeted credit grants or tax abatements to specific corporate orientations.
- `NationalizeCorporateAssetCommand`: Authorizes emergency expropriation of corporate vessels or facilities.

#### Presentation layer and user interface requirements
- **Immutable snapshot consumption:** UI views read strictly from immutable `GameState` records (such as `PlanetaryBalanceSheet` and `SystemEconomy`). The frontend never computes synthetic economic values independently.
- **`SystemEconomyWorkbenchCard`:**
  - Five nonnegative sector allocation sliders, a nonnegative tax-rate slider and one signed empire contribution slider. Allocation shares, estimated tax receipts and the contribution target are shown in credits per day. The last local transfer is shown separately.
  - Live preview of administrative bureaucrat headcount versus demand.
  - Warning indicators for institutional bottlenecks, unrest risk and environmental deficits.
- **`ColonyLedgerView` in `EconomyTab`:**
  - Tabular breakdown of local revenues (income tax, tariffs and docking fees) and expenditures (salaries, facility upkeep, welfare and infrastructure).
  - Colony fiscal status indicator (surplus, self-sufficient or deficit).
  - Physical courier ship status (credits in transit, estimated arrival time and route risk).
- **`CorporateGovernanceView`:**
  - Corporate taxation controls, sector subsidy toggles and market shortcoming heatmaps.

#### Turn execution order and simulation lifecycle
During each simulation tick, economic systems execute in strict sequence:
1. **Private wage and consumption phase:** Citizens receive profession wages from employers, pay system income taxes and purchase food, rent and healthcare.
2. **Commercial market and freight phase:** `MarketProcessor` updates spot prices and the route processor moves assigned ships, pays for cargo at the origin and settles delivery against destination hub cash. Autonomous route selection and fleet arbitrage remain future work.
3. **Planetary balance sheet phase:** Municipal revenues and state expenditures are calculated, producing authoritative `PlanetaryBalanceSheet` snapshots.
4. **Administrative pipeline phase:** `SystemEconomyProcessor` computes sector administrative demand, allocates bureaucrats and determines effective efficiencies ($E_{\text{eff}, i}$).
5. **Downstream sector resolution phase:**
   - Education: runs social mobility retraining pass and adds scientist research points.
   - Law and order: computes crime index, runs smuggling audits and assesses fines.
   - Health services: computes health-service coverage and its demographic effects.
   - Welfare: disburses retirement pensions and funds means-tested basic needs.
   - Infrastructure: applies module throughput bonuses and evaluates environmental decay.
   - Military: replenishes recruitable personnel pool and evaluates strike suppression.
6. **Currency logistics and treasury phase:** Dispatches courier ships for surplus colonies (or executes instant quantum banking transfers if researched), routing net funds to the central treasury.
