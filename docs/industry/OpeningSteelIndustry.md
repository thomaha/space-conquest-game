# Opening steel industry

Future starting setups must account for the chosen era and area, seeded variation, local geology and race type. This Terran district is one current scenario profile rather than a universal starting template. See [Starting conditions and variation](../world/StartingConditions.md).

The same data-defined profile now also provisions the aluminum and silicon districts. Bayer refining, electrolysis, anodes, chloralkali/fluoride suppliers, MG-Si, polysilicon purification, quartz, chips, electrodes and power use ordinary declared supplier pools. Cryolite and biomass have finite 30-day startup reserves; cryolite synthesis supplies the aluminum/bath dependency after startup. See [Aluminum industry](AluminumIndustry.md) and [Silicon industry](SiliconIndustry.md). This remains initial scenario endowment rather than recurring free supply or a proof of long-term economic balance.

## Scenario scope

The data-defined district now also includes primary copper electro-refining and process-water recovery roots with their upstream suppliers. See [Copper industry](CopperIndustry.md). Legacy copper mine/refinery entries are replaced as well. The detailed steel requirements below still apply; this addition does not assert that one size-one copper chain meets the whole homeworld's consumer demand.

The Contemporary industry scenario now provisions a complete BF-BOF district on the Terran Confederation's populated homeworld. The selection resides in `engine/src/main/resources/opening_industry.json`, not another Java table of named factory behavior. Other starting eras and empires retain their existing setup. Most opening industries still come from the legacy seeder; this is a focused data-driven district rather than a migration of every starting asset.

The scenario selects one size-one steel casting and rolling plant and one pure-iron refining plant as roots. It chooses upstream suppliers and the power technology. The planner derives supplier pools, workforce and installed machinery from each application's generation-one recipes and capabilities. The old opening smelter and steelworks are replaced so they do not become a second unsupported demand. Corporate ownership lists are updated when those assets are removed. Other existing industries remain in place.

## Capacity and physical assets

`OpeningIndustryPlan` accumulates physical input demand and rounds supplier pools up to complete size-one plants. It sizes installed capacity to cover demand but propagates only the required production flow upstream, rather than budgeting every supplier at full nameplate output. Explicit root facilities remain planned at full rated output. Shared suppliers cover the combined demand of all roots. External scrap is a deliberate stop in the supplier graph, preventing finishing scrap from being treated as an unlimited self-supplying loop. Cycles, missing providers, unavailable environments, excessive unit counts and nonconvergent power plans are rejected within explicit bounds.

The added district includes ore, coal and limestone mining, coke production, blast-furnace ironmaking, oxygen steelmaking, casting and rolling and separate pure-iron refining. Electrolysis and surface-water treatment supply oxygen; nitrogen extraction and ammonia synthesis support chemical suppliers. Application-defined uranium refining and mining supply additional fission generation. All added facilities retain actual installed machinery and their full application-defined reference crews. Supplier pools keep their unit counts; each parallel line receives its share of the size-one construction materials and equipment rather than being compressed into a larger size above the supported range.

Additional electricity capacity covers the added district with the scenario's 20% reserve. It does not duplicate the legacy opening power system for existing industries. Planning iterates through the additional generator's fuel suppliers until capacity converges. This is a rated-capacity setup calculation, not measured dispatch or a profitability forecast.

## Finite reserves and funding

The scenario endows two rated days of local process inputs and generator fuel. Scrap has a separate 30-day reserve, calculated from actual BOF scrap demand. Nothing replenishes it automatically. Crop scrap and funded dismantling remain the physical ongoing scrap sources. Finishing scrap alone cannot sustain the benchmark BOF mix forever.

Mining receives explicit discovered local deposits sized for 3,650 rated operating days. These are finite scenario assets with stored remaining quantities; they are not created in response to shortages. Construction machinery is installed, not loose marketplace stock. Input buffers are explicit one-time scenario endowments, not operating production receipts.

Added public facilities receive application-derived working capital for one day of input, electricity and reference-crew wage costs. The local buyer receives a corresponding one-day finite purchase budget. Physical input buffers still cover two rated days. Both cash transfers debit the existing empire treasury and leave at least the configured 25% treasury reserve. Inadequate scenario capital is rejected with the requested amount, available allocation and largest facility reserves. Household payroll, dispatch, procurement and settlement remain the normal tick's responsibility. This does not guarantee long-term financial balance.

The October 2026 startup check requested about 2.567 billion credits for two days of operating cash against an available allocation of 1.839 billion. Uranium refining alone requested about 431 million in facility cash because supplier planning provisions complete application-defined plants. The buyer reserve added about 1.275 billion across all district inputs. Selecting one day of operating cash reduces the combined transfer to about 1.283 billion and leaves about 1.169 billion in the existing treasury. This changes the current profile's liquidity buffer rather than adding treasury funds, altering recipes or removing supplier capacity. Daily sales and paid settlement must replenish that cash; sustained economic balance remains to be assessed separately.

## Initialization and persistence

The district is added during initial game-state construction after legacy market alignment. Opening application knowledge is resolved through the existing prerequisite mechanism. The initializer detects its installed facility identities and does not replay deposits, stock or cash transfers. Other eras do not apply this definition. Facilities, installed machinery, stocks, deposits and accounts use existing current-format state records; no new recurring production-order controls or save migration are introduced.

## Focused verification

`OpeningSteelIndustryTest` generates the Contemporary industry scenario and checks application knowledge, full reference crews, installed assets, physical readiness, active supplier capacity, two-day input buffers, the exact finite scrap reserve, discovered deposits, funded accounts and dedicated power headroom. Optional supplier mappings do not automatically grant a factory. It checks exact cash conservation across reserve transfers, the treasury floor, rejection of insufficient capital and absence of thorium fuel capabilities. It also checks that initialization cannot replay and that the definition does not apply to Advanced rocketry. The aluminum/silicon route check also passes through actual startup generation. No full suite or long simulation is part of this change. These setup checks do not establish profitable operation, sustained scrap availability or a balanced campaign.
