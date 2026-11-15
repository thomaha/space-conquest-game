# Public material spending and recovery

The [household goods and conditional upkeep pass](HouseholdGoodsAndUpkeep.md) defines common public baskets and removes unsupported specialist materials pending finished product routes and matching local installations. It also removes unassigned raw specialty purchases. [Material-limited public service delivery](PublicServiceDelivery.md) records local daily procurement coverage and applies it to delivered service queries and existing research, crime and militia consumers. The historical descriptions below predate those passes. Separate consumable lifetimes and installed service capacity remain draft.

The [planet maintenance materials audit](reports/PlanetMaintenanceMaterialsAudit.md) confirms that current public baskets already favor steel-family materials over aluminum and maps the remaining gap between specialist spare definitions and installed equipment.

## Purpose and implementation

Public economic allocations now purchase physical materials for infrastructure, education, health, law and order and militia support. These represent aggregate construction, equipment and maintenance assets for services such as schools, hospitals, utilities and public buildings. They do not create individually simulated buildings or claim that every material purchase completes a project.

`MunicipalMaterialProcessor` runs in the coordinated economy tick after municipal finances. It redirects a configurable part of the already-charged non-payroll public allocation into purchases at the same body's commercial hubs. Wages and welfare retain their existing settlement. No manual purchasing or production-order controls are added.

Assumptions reside in [municipal_material_policy.json](../../engine/src/main/resources/municipal_material_policy.json). They are provisional game balancing values, not surveyed public procurement percentages, real building lifetimes or technical recycling guarantees. Factory recipes, machinery and capabilities remain owned by researched applications.

## Budget allocation

| Slider sector | Material share of its eligible allocation | Structure service life | Typical materials |
| --- | ---: | ---: | --- |
| Infrastructure | 45% | 30 years | Concrete, steel, sawn timber, copper, aluminum and glass |
| Education | 20% | 20 years | Concrete, steel, glass, gypsum components and copper |
| Health and welfare | 25% | 15 years | Concrete, steel, glass, gypsum components, copper and aluminum; researched medical electronics and cryogen are added conditionally |
| Law and order | 10% | 20 years | Concrete, steel, glass and copper |
| Planetary militias | 20% | 10 years | Concrete, steel, aluminum, copper and glass |

Eligible funding is the non-payroll public allocation remaining after welfare coverage, reduced by outstanding municipal debt and industry subsidies already drawing from that allocation. A debt entry does not supply purchasing cash. Eligible funds are distributed using the current slider weights, then each sector's material share applies. These are not percentages of the entire original slider budget before wages.

Each sector declares a relative mass basket. Infrastructure includes 100 kg of sawn timber and 50 kg of Machinery per reference basket; health includes 35 kg of Machinery and militia 50 kg. These provisional coefficients are not installed vehicle or device counts; they allocate a relative share of each sector's existing funded procurement. Timber represents aggregate use in public structures and repair stocks, not measured housing starts. Local prices determine basket cost and how much the material allowance can buy. A shortage can leave part of the basket unfilled; the state records actual material assets rather than awarding complete school or hospital units. Unfulfilled quantities enter local market demand. More distant markets and orbital stock do not become available without ordinary transport.

When an empire has researched electronics, electronic computers and superconducting cuprates and local industry has installed machinery, the health basket adds electronics, computers and liquid helium. This represents diagnostic equipment and cryogenic replenishment for conventional superconducting medical imaging magnets at an aggregate level. Liquid helium retires with the health sector's pooled 15-year service life; the requirement does not apply to every medical device or to newer helium-reduced designs.

Purchases withdraw actual local stock, preserve its assay and pay the hub's market account. They are a component of public-sector expenditure, not an additional duplicate charge. Unused funded material allowances reduce recorded public expenditure and remain in local reserves or reduce local debt. Purchases cannot exceed their eligible allowance, including when several local hubs offer different prices.

The remainder of the non-payroll allocation retains the existing abstract service-spending treatment. Public staffing, welfare and the existing slider-derived service levels are unchanged. This implementation adds physical expenditure and custody; material shortages do not yet independently scale education, health, infrastructure or other service bonuses.

## Physical ownership and retirement

Each planet or moon's immutable `PlanetaryBalanceSheet` contains `MunicipalMaterials`:

- Assayed material assets separated by public sector.
- Recovered stock awaiting a buyer.
- Cumulative unrecovered elemental waste.
- Daily purchased and recovered quantities, purchase costs and recycling sales receipts.
- The last processed turn so repeating the material pass cannot settle it twice.

For each sector, a daily fraction `1 / serviceLifeDays` retires from its existing asset pool. A material-specific lifetime overrides the sector default: Machinery has a mean 3,650-day lifetime in infrastructure, health and militia. Buildings and other basket goods retain their current sector lifetimes. New purchases join after retirement and cannot immediately generate recovered material. This is a pooled constant-rate wear model, not a schedule that demolishes each building at a precise age. Previously commissioned public buildings have no invented opening material inventory and therefore generate no unsupported retirement.

For approximately constant funded purchases, the pooled model tends toward an asset quantity where annual replacement matches retirement. That provides a recurring material demand mechanism without requiring endless factory expansion. It does not prove that prices, employment, demand or the overall game economy reach a stable equilibrium. No long-run economic simulation has been performed for this change.

## Recovery and market settlement

| Retired material | Recoverable commodity | Recovered mass fraction |
| --- | --- | ---: |
| Steel | Steel scrap | 85% |
| Refined aluminum | Aluminum scrap | 80% |
| Refined copper | Copper scrap | 80% |
| Industrial glass | Glass cullet | 85% |
| Precast concrete | Construction aggregate | 60% |
| Gypsum castings | Gypsum | 70% |
| Machinery | Mixed machinery scrap | 90% |
| Sawn timber | Wood chips | 70% |

Recovery changes commodity identity while preserving the retired material's actual elemental composition. For example, recovered concrete aggregate still contains its calcium, binder and water constituents; it is not silently converted into pure quartz-equivalent virgin aggregate. Refining or manufacture must accept and process that assay through its declared application rules. Recovery fractions are aggregate collection/sorting assumptions, not claims that all collected material meets every end-use specification.

The durable-metal audit checked every current public-sector basket material against its recovery mapping and every mapped scrap output against a declared production input. All metal-bearing basket goods have a mapped stream with a corresponding researched processing route. The sole unmapped basket entry is `aged_steel_slag_aggregate`, a calcium-oxide aggregate outside the metal-scrap cycle. Replaced factory-installed metalworking tools can now enter the same-body steel-scrap market after a successful sophistication upgrade, using the recovery profile captured in their receipt. Advanced tool grades without a defined conserving route remain held. Full facility closure and recovery of construction or other installed materials remain future work.

Retired Machinery enters the local market as `machinery_scrap` at a 90% collection fraction. The researchable Machinery scrap sorting application separates that assay into steel, aluminum and copper scrap plus polymer, rubber and glass scrap. Each stream then enters its existing recycling route; Machinery is not rebuilt directly. The uncollected 10% stays in the conserved elemental-waste ledger. This follows the same finite, local-market recovery loop as ship retirement and other major metal assets, while using a separate sorting factory for Machinery's mixed aggregate composition. Recovery percentages remain asset-specific. See [Machinery manufacturing and scrap sorting](../industry/MachineryIndustry.md) and [ship retirement](../ships/ShipRetirement.md).

Manganese alloy steel, ferritic stainless and galvanized steel now have separate public purchases and composition-preserving scrap. Municipal collection fractions are 85%, 90% and 85% respectively, with application-defined remelting or zinc-coating recovery. See [Alloying metals and zinc](../industry/AlloyingAndZinc.md).

Every unrecovered element remains in the municipal waste ledger. This records conservation but does not yet impose landfill capacity, hazardous-waste handling or collection-work costs. PE, PP and industrial rubber now enter public baskets through their [application-defined supply chains](../industry/PolymersAndRubber.md). Infrastructure also uses recycled PE, recycled PP and rubber granulate, while education uses some recycled PP. The policy recovers 80% of retired virgin/recycled PE and PP into their separate polymer scrap streams and 75% of retired industrial rubber or granulate into rubber scrap. Actual assays and all unrecovered waste remain conserved. These general maintenance uses do not certify medical or pressure-service quality.

Recovered stock can sell only to a hub on the same body. Sales require real market-account cash and free hub storage, use the existing wholesale share and price the incoming assay. Unsold stock remains municipally owned across turns and saves. Sales become municipal revenue, first reduce local debt and then increase local reserves. They do not create treasury grants or recurring free scrap. A material's recycling factory must still buy and process the resulting stock normally.

## Display and verification

The system economy's celestial-body ledger card shows public material purchases, tonnes recovered and recycling sales from the immutable snapshot. Local market withdrawal and receipt history includes these transactions. Municipal assets remain separate from market availability and factory stock.

Two focused `MunicipalMaterialProcessorTest` checks cover local purchases, budget settlement without duplicate charging, unused-allowance retention, unfunded-debt rejection, proportional retirement, retained waste, composition-preserving aggregate, cash-limited scrap sales, elemental conservation, repeated-pass protection and current-format save/load. The existing ten municipal finance checks also passed. Repeated pure-metal purchases exposed a floating-point boundary in generic assay blending; the shared blend now bounds roundoff at 100% and its existing focused checks pass. Engine, control and frontend compilation passed. No full suite or long simulation ran.

Further work includes public-building inventories, material-dependent service delivery, project work and labor, collection capacity, disposal constraints and calibration of purchasing shares, service lives and recovery rates. See [Supply-chain diagnostics](SupplyChainDiagnostics.md) and [Remaining factory work](../industry/FactoryRemainingWork.md).

### Planet and system overviews

Planet overviews show local grid readings, mapped deposits and the selected body's municipal balance sheet. System reports aggregate the empire's recorded municipal accounts. Income tax shown for a planet comes from its settlement. A missing account is shown separately from a recorded zero. The budget editor shows proposed allocations alongside the last settled balance.
