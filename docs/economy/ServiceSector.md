# Service sector abstraction

## Draft purpose

The service sector represents economic activity that does not need a separate factory, material recipe or stock ledger for every provider. It covers commerce, transport, hospitality, finance, communications, personal and professional services and private care or education. The model should create a meaningful source of employment and income in an advanced society while leaving individual providers outside the simulation. Its aggregate output is a non-material `service` requirement for population groups. Service coverage contributes to happiness and has no direct starvation or mortality effect.

## Scale evidence

The World Bank reports services at 58% of global employment in 2023 and 63.3% of world value added in 2024. Its advanced Europe and Central Asia grouping reports 66% of employment in services. The employment share is an industry classification spanning public and private employers; it is not a private-sector-only figure. Employment share and value-added share measure different things and should remain separate inputs in scenario data. [World Bank sector snapshot](https://documents1.worldbank.org/curated/en/099239310092529746/pdf/IDU-7f68e220-ba29-46de-9415-b2a64afac4ee.pdf) [World Bank services value added](https://data.worldbank.org/indicator/NV.SRV.TOTL.ZS?locations=1W)

The World Bank service definition includes trade, transport, communications, finance, business activities, public administration, education, health and personal services. The public contribution is material. ILO estimates that 11% of global employment is in the public sector; 52% of those public-sector jobs are in non-market services and another 20% are in market services. As a rough directional calculation, those shares imply public service jobs are about 8% of all jobs, or around 14% of the 58% global service-employment share. This is not a precise subtraction: classifications and survey bases differ and public-sector employment also includes agriculture and manufacturing. For high-income countries, ILO reports 16% of employment is public and 72% of public employment is in non-market services. OECD separately reports general-government employment averaging 18.4% of total employment across OECD countries in 2023; the estimate varies substantially by country and includes directly employed workers, while private or nonprofit providers may deliver publicly funded services. [World Bank indicator definition](https://databank.worldbank.org/metadataglossary/world-development-indicators/series/NV.SRV.TOTL.ZS) [ILOSTAT public-sector employment](https://ilostat.ilo.org/blog/who-powers-the-public-sector/) [OECD general-government employment](https://www.oecd.org/en/publications/2025/06/government-at-a-glance-2025_70e14c6c/full-report/employment-in-general-government_dafcfac5.html)

For the game, the contemporary 58% benchmark should cover the combined service workforce. Scenario data should split direct public provision, privately delivered provision and publicly funded contracts. Existing teacher, medic, police and other public payroll groups count toward the public workforce and service capacity where they actually provide a modeled service; do not add those same workers again as aggregate service employees. Public funding may buy service coverage from an aggregate provider account, but contracted capacity and public employees must remain distinct to avoid double-counting.

## Public and private funding policy

The share of education, healthcare and general services paid by government varies by society and country. Use separate policy settings for each need rather than applying one public/private split to all services. A scenario establishes initial policy values and an empire or independent polity may change them. A local override can be considered later for bodies with distinct institutions.

Each setting represents the intended share of that need publicly financed. The remaining share is privately financed by households. Funding source is separate from provider ownership: a public budget can pay a private or nonprofit provider, and a public provider may receive both public funding and optional private payments. Therefore, policy data should separately describe the funding split and the provider/employment split where the simulation needs both.

These policy settings can later feed political agendas in democracies and republics. Parties or candidates can campaign to raise, lower or preserve public financing shares for general services, education and healthcare. Society and constitutional rules should define the legal range and any approval process; an agenda cannot promise a policy change outside those limits. Election results may create a mandate or pressure to change the setting, while actual delivery remains bounded by the public budget and provider capacity. Campaign promises should therefore distinguish a legal policy target from a funded and delivered service level.

The public share is a budget commitment, not automatic free coverage. Actual public coverage is bounded by appropriated credits, available workforce, consumer-goods operating inputs and any modeled physical supplies. Households may buy privately funded coverage for the private share when they can afford it. Any unserved portion remains unmet; the system must not grant service units or wages without a payer. Education and healthcare should use their own existing public payroll and capacity accounting, with the policy determining the public financing target and preventing the same workers or coverage from being counted twice.

Suggested initial policy dimensions are separate public financing shares for general services, education and healthcare. The UI should show the selected share, estimated public cost at current population and actual funded coverage. Policy changes affect later budget allocation and settlement; they should not instantly alter existing staff, provider capacity or household service history. Scenario defaults should be data-defined and may reflect the chosen country or society profile.

These financing shares are distinct from the existing system-budget sliders. The system budget sets the total public spending envelope and its allocation among education, health and welfare, infrastructure and other public sectors. A service financing share states the government's intended portion of the population's service bill within that envelope; it does not create additional credits. If the public commitment exceeds the relevant allocation, actual public coverage is limited by available funds and the household may privately purchase additional service when able. The economy view should therefore distinguish policy target, appropriation, amount paid and resulting coverage.

For education and healthcare, the policy's financing target should be reconciled with the current public staffing system. Existing teacher and medic wages count as public expenditure and contribute to the publicly funded capacity they provide. Any future public purchase of additional education or healthcare must account for that capacity and expense before buying aggregate coverage. This gives the player a coherent financing control while keeping modeled public staff, contracted providers and private household purchases on one need ledger.

### Stability safeguards

- Keep the policy target separate from the daily payment and delivered coverage. A target change does not immediately hire or dismiss workers, add household money or guarantee provision.
- Apply approved changes through bounded budget reviews. Large election promises should move toward their new target over time rather than causing a one-day spending shock; emergency decrees, if added, need their own explicit rule.
- Calculate the public commitment from forecast cost, then cap settlement by the existing appropriation and available credits. Do not borrow automatically to satisfy the target unless a separate debt policy authorizes it.
- Keep a fiscal deadband and bounded adjustment steps for any automatic budget response. Otherwise rising unmet service can trigger higher appropriations, higher taxes, lower private spending and further unmet service in a reinforcing loop.
- Recalculate cost from current population, prices and service capacity at each review. Do not continue spending a stale amount after population or provider costs change.
- Keep each need on one coverage ledger. Public payroll, public contracts and private purchases can contribute to the same need, but one worker or payment must only create coverage once.
- Report the funding gap and projected household-paid remainder before applying a policy change so users can see when a nominal public share is unaffordable.

## Proposed simulation boundary

- Keep one aggregate service account for each inhabited economic body. Do not create individual service companies, factory facilities, service inventories or service recipes.
- Keep `consumer_goods` as a separate household durable requirement. It represents owned physical goods with a tracked replacement cycle; service is recurring intangible provision. The service sector also consumes `consumer_goods` as a real operating input, with the quantity defined by data per unit of service output.
- Measure service output in service units rather than kilograms. Do not put service units into physical resource inventory. Daily need and received coverage are calculated by population group and body.
- Record privately purchased service as distinct household spending and service-sector receipts. Household purchases use local service demand and available household funds.
- Fund service payroll from settled service receipts and any explicit public service spending. Cap paid service work at available cash and qualified working-age labor.
- Derive service job demand from funded service turnover and data-defined output per worker. Population alone creates potential workers and demand; it does not create wages or employer cash.
- Record service payroll, receipts and retained operating surplus in the body balance sheet. Include realized service income in local value added and taxable corporate or personal income according to the selected ownership abstraction.
- Let public-sector funding purchase service output for residents according to the need-specific public financing policy and declared appropriations. Publicly funded service coverage is included in the same household need as privately purchased coverage and the payment is recorded as a real public expenditure.
- Keep currently modeled teachers, medics, police, engineers and other public positions on their existing budget and payroll path. Public service purchases cover shared or contracted provision; they do not create a second set of teacher, medic or police wages.
- Treat potable water as a physical household requirement. Public health or utility funding may buy locally available purified water and deliver it in kind against household shortfalls. The purchase uses real hub stock and public funds; water is never created by service coverage.
- Use profession and scenario data for wage, participation, turnover, output per worker and employment shares split by public and private provision. Keep measured contemporary employment and value-added shares as calibration references rather than universal constants.

## Settlement and timing

Service demand should be settled after current household cash income and essential purchases are known. Buyers pay from available savings and current income. Public buyers spend only their current appropriation and any recorded reserve. The body service account receives those exact credits, buys the required consumer-goods input locally and pays the supported service workforce. Service coverage is limited by available workers, consumer-goods stock and settled funds. Wages are credited to household accounts on settlement and become available for purchases on the following tick. Unfunded service demand remains unmet and does not support payroll. Any surplus remains in the service account until spent or distributed through a defined ownership rule.

Monthly hiring reviews can change service staffing in line with funded demand. Existing staff may remain employed while the account can pay them. A revenue shortfall reduces new hiring first and can reduce existing payroll at a later review, following the slower recovery and faster contraction rules used elsewhere in the workforce model.

## Accounting checks

- Service-sector receipts equal the household and public payments actually debited.
- Consumer-goods inputs for service production are bought from local physical stock and their costs are included in service-sector accounts.
- Public water deliveries equal purified water actually purchased from local market stock.
- Household service coverage combines actual private purchases and actual publicly funded deliveries.
- Service wages and retained surplus never exceed available receipts and opening service-account funds.
- Household service expenditure appears separately from commodity purchases and contributes to total household spending.
- Taxes apply to realized service-sector income and wages through existing settlement rules.
- Adding services must not increase total credits without an identified payer or opening balance.
- Reports should show service demand, paid service workers, receipts, payroll and unfilled demand so low income can be distinguished from low wages and weak employment.

## Implementation sequence

1. Add the aggregate account and data policy for service need, input intensity, output per worker, wages and hiring cadence.
2. Add household service spending as a distinct payment and connect the same funds to local service receipts and consumer-goods purchases.
3. Route declared public service appropriations into service output and add public water procurement against real household shortages.
4. Allocate funded payroll among eligible working-age residents without double-counting public or industrial jobs.
5. Include service accounts in save/load, balance sheets, income tax and economic overview snapshots.
6. Calibrate the contemporary profile against the World Bank employment and value-added benchmarks and observed household affordability.

The exact household service budget, service input intensity, productivity, society-specific public financing shares, provider mix and retained-profit rules remain unsettled. Until those values are set, no service income should be added as a population-only stipend.

