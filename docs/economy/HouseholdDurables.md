# Household durables and finite recycling

Ordinary and luxury purchases now become private physical assets. They retain the actual elemental assays withdrawn from local market stock rather than disappearing after shopping. Ownership, collected discarded goods, unrecovered elemental waste and daily recycling receipts persist inside the immutable household account snapshot.

The aggregate consumer-goods category covers clothing and textiles, furnishings, utensils, appliances, small electronics, personal products, private vehicles and some short-lived goods such as beverages. These remain one market commodity with alternative production routes and an average material assay. The account's retirement clock is therefore an aggregate residence-time proxy, not the physical lifetime of every product.

The former ownership rates seeded only 4.56 kg per basic resident, 6.84 kg per comfortable resident and 9.13 kg per affluent resident across this entire range. Those amounts were far too small even before accounting for private vehicles. The revised rates are 0.25, 0.375 and 0.5 kg per resident per day. A separate 730-day stock target sets ownership references to 182.5, 273.75 and 365 kg per resident; this remains independent of the five-year base service life. Stratum use multipliers extend effective residence time to fifteen, ten and five years. The resulting steady replacement flows are about 12.2, 27.4 and 73.1 kg per resident per year. The longer life increases possessions only if the stock target is separately raised; it does not do so automatically. These are provisional game-wide proxies for the full consumer-goods range, not direct estimates for one product type.

Artisan households have a provisional 0.5 multiplier for ordinary consumer goods because they are not equipped for industrial work and should carry a lighter durable-goods package. This scales their reference stock from 182.5 kg to 91.25 kg per resident and replacement flow from about 12.2 kg to 6.1 kg per resident per year. They remain in the basic income stratum; food, services and luxury-goods rules are unaffected. The multiplier is defined in `household_demand_policy.json` and can be rebalanced independently.

For context, a 2026 global stock-flow study covers buildings, transport, electricity infrastructure, vehicles, machinery, furniture and appliances together. It estimates 81 tonnes of in-use materials per person across those categories and reports 5-to-25-year lifetimes for machinery, appliances and furniture. That broad stock total is not a consumer-goods target, but it confirms that a single-digit kilogram household stock was implausible and that a single average lifetime must remain an abstraction. [van Engelenburg et al., “Material circularity strategies in the stock-flow-service nexus”](https://link.springer.com/article/10.1007/s44498-026-00055-7)

## Ownership and replacement demand

The stratum quantities in `household_demand_policy.json` define stock references. Each commodity separately declares a stock-target period, base service life, acquisition period, collection fraction and discarded-material identity. Affluent households retain the base service life; comfortable and basic strata use goods for two and three times as long respectively. A longer service life reduces replacement flow for a fixed target stock. See [Household requirement groups](HouseholdNeeds.md) for the current rates and purchase priority.

| Commodity | Base service life | Stock target | Acquisition period | Collected retirement fraction |
| --- | ---: | ---: | ---: | ---: |
| Consumer goods | 1,826.25 days (5 years) | 730 days | 365 days | 22% |
| Luxury goods | 1,095 days | 1,095 days | 365 days | 22% |

The 22% value is a provisional low-recovery contemporary proxy, anchored to the Global E-waste Monitor's 22.3% formally documented collection-and-recycling rate in 2022. E-waste is only one part of the broad consumer-goods basket, so this is not a claim that all household products share the same measured rate. It represents the share of retired goods entering the modeled collected-material stream; it does not mean all collected material becomes usable feedstock. Sorting and refining yields apply afterward. [Global E-waste Monitor 2024](https://ewastemonitor.info/wp-content/uploads/2024/12/GEM_2024_EN_11_NOV-web.pdf)

The opening luxury-goods recipe keeps its existing mixed rare-earth input. A second recipe option uses 1 kg of NdFeB magnets per 800 kg batch plus separate lanthanum and cerium inputs. The factory selects that option only when all of its inputs are locally available. The magnet-bearing variant is represented by its own output assay. On retirement, collection extracts the component only from lots whose actual assay contains it and sends the remaining collected mass to `discarded_luxury_goods`; uncollected mass remains in the elemental waste ledger. Legacy products do not generate a fictitious magnet component.

The `household_ndfeb_magnet_preparation` application sorts the separately collected magnet assemblies into `sorted_ndfeb_scrap`, which can feed the existing NdFeB hydrogen-decrepitation route. Its 98% prepared-feed yield and 2% same-assay residue are provisional game assumptions, not an industrial recovery benchmark. The Contemporary luxury-goods recipe defaults to its aggregate rare-earth input, but the generated opening assets do not include producers for separated lanthanum, cerium, neodymium, praseodymium, dysprosium, magnet-grade boron or NdFeB magnets. The magnet-bearing bill only becomes usable when those inputs are supplied locally. Actual household recycling depends on collection and this preparation stage; mixed luxury-goods residue is not treated as rare-earth feed.

Refurbishment of the collected luxury-goods remainder needs fresh NdFeB magnets for the returned product. Those magnets are an explicit paid input; the separated old magnet assemblies remain available to the preparation and recycling route rather than being counted twice.

Target ownership equals the stratum's daily reference quantity multiplied by the separately configured `stockTargetDays`, not by product service life. For example, an affluent group of 1,000 people targets 365,000 kg of ordinary goods and 3,285 kg of luxuries. A basic group of 1,000 people targets 182,500 kg of ordinary goods and has no luxury ownership requirement. These quantities are provisional aggregate game assumptions rather than inventories of individual products.

Each processed day retires `1 / (serviceLifeDays * durableUseMultiplier)` of existing assets. Purchase demand replaces that retirement and gradually fills any remaining target shortfall over the acquisition period multiplied by the same use factor. Purchases are capped at the actual ownership gap. At full ownership, demand equals wear replacement. Population growth or a higher consumption standard adds acquisition demand; surplus ownership after population decline suppresses new purchases until there is a gap. Existing possessions are never destroyed merely to resize a population group.

Owned usable goods are measured against the ownership target, not just today's purchases. Households retain utility from existing goods during a temporary shopping shortage. Overall basic and luxury fulfillment now also include their respective quality-food coverage, shown separately from ownership in the People panel. A household with no luxury target receives full luxury coverage without shopping. Subsistence and essential services precede these comfort purchases.

New purchases join assets after retirement and cannot produce collected goods immediately. A saved turn marker prevents the retirement step from replaying on the same state day. Market forecasts preview the next retirement and acquisition requirement without modifying state. They still include separate stockpile, industry and other demand where applicable.

## Startup and demographic custody

Scenario households begin with existing ordinary possessions and strata-appropriate luxuries. `starting_household_endowment.json` currently sets ownership to 100% of each normal target. These finite assayed lots represent goods acquired before the campaign, not purchases charged against opening savings or withdrawals from market stock. Basic strata receive no unnecessary luxuries. Initial ownership fulfillment matches those possessions.

Opening market demand and buffers preview wear against the same endowed household accounts. At normal ownership the first day's shopping therefore covers replacement, without an artificial acquisition backlog. Prebuilt assembly still uses steady replacement demand. Existing possessions wear normally, retain their elements through collection and waste and persist through saves. Ongoing purchases remain paid and local; population growth receives no repeated startup endowment.

The current ownership fractions are a shared default. Future scenario selection must vary appropriate ownership with starting area, planet geology, race and reproducible randomness as described in [Starting conditions](../world/StartingConditions.md). This change does not implement that generator variation or grant food, emergency gases, cash or additional manufacturing knowledge.

The Contemporary Terran profile now separately selects a funded fraction of replacement production and sizes its actual supplier chain. This does not reduce household ownership targets or ordinary and luxury requirements. See [Household replacement supply at startup](HouseholdSupplyStartup.md) for capacity, treasury support and remaining buffer dependence.

When local profession groups change, custody follows only the transferred headcount within the same body and race. Retained groups keep their proportional holdings and growing groups receive the corresponding existing assets. Surplus custody after a net population decline stays with its original group. Empty groups with property remain as estate accounts so assets, scrap and waste cannot vanish when the last citizen leaves.

Boarding and deployment preserve goods at their existing body. Passenger or troop movement does not teleport household possessions into ship cargo or onto the destination. Explicit baggage/property transport and individual inheritance are future work. Classification by profession remains an aggregate approximation; this pass does not implement personal wealth strata.

## Collection and paid local sale

Retired goods split into collected discarded goods and unrecovered waste. Collected consumer and luxury streams remain distinct. Every collected lot retains the retired lot's actual elemental composition. Uncollected elements remain in the household waste ledger, including gold or silver that is not collected. Population totals alone never create scrap.

The Contemporary starting value is 22% collected for both durable categories. This is a provisional baseline, not a rate directly set by government. During a campaign, technology and economic conditions should influence the collection rate while governments may affect it indirectly through incentives, penalties or collection infrastructure. Those mechanics are not implemented yet. The 85% glass sorting yield is conditional on glass already reaching the sorter and is not the household collection rate.

### Campaign model to add later

The player should choose policy instruments, not command a target recycling percentage. Candidate instruments include funding public collection access, deposit-and-refund schemes, producer take-back obligations, recycling subsidies and landfill charges. Each should have a real payer and recipient; public programs spend from an authorized budget while private schemes change producer or household costs. Penalties must not create recycling by themselves if no collection or processing route exists.

The resulting flow should be calculated in distinct stages for each discard stream:

| Stage | Determines | Main influences |
| --- | --- | --- |
| Discard generation | Material retired from households, industry, buildings and infrastructure | Installed stock, service life, damage and production history |
| Collection | Share delivered into a recovery route | Collection access and capacity, logistics cost, material value, incentives and penalties |
| Sorting and processing | Usable recovered output and residue | Researched applications, equipment, contamination and process inputs |
| Reuse or sale | Whether recovered stock is actually consumed or sold | Local buyers, prices, storage and transport |

Technology should improve specific capabilities such as eligible material types, collection cost, sorting quality, energy use or recovery yield. It should not award an arbitrary global recycling-rate bonus. Glass, metals, electronics and mixed consumer goods need separate collection and process data because their value, contamination and routes differ. The 22% opening value is only a provisional aggregate for household durable discards; it is not a universal rate for all municipal or industrial waste.

Glass packaging needs its own end-use stream before its return can be simulated. The global glass-bottle study estimates 44% collected for recycling and 41.5% recycled, with country-level data representing 84.1% of the market and regional estimates extending coverage to 88.7%. These rates apply to beverage bottles, not all container or flat glass. A future flow should record glass containers actually purchased and paid for, discard them after use, collect a policy- and market-influenced share, apply the sorting losses separately, then offer the assayed cullet to local remelters. The current Contemporary glass output target already represents total production and sits alongside recipe demand; adding container purchases without allocating that total would double count use. First reconcile the aggregate glass target with explicit household, factory, building and power-sector use. [International Aluminium Institute and Eunomia global beverage-container dataset](https://international-aluminium.org/resources/global-beverage-container-recycling-dataset/)

Households automatically offer collected goods to local commercial hubs. A sale requires real market-account cash and free hub storage. It uses the existing wholesale bid and assay valuation, transfers the actual lot and credits private savings. Unsold material stays in household custody. Receipts may fund normal shopping but are not wages, welfare or a public treasury grant. No manual household supply contracts are introduced.

## Researchable refurbishment

Two new technological applications define ordinary and luxury refurbishment. They require electricity and the corresponding original manufacturing application. Construction bills, installed machinery, work, size scaling and process quantities belong to their application definitions.

| Application | Finite input | Finished output | Residual output | Electricity |
| --- | ---: | ---: | ---: | ---: |
| Consumer goods refurbishment and recycling | 1,000 kg discarded consumer goods | 100 kg consumer goods | 900 kg | 5,000 kWh |
| Luxury goods refurbishment | 1,000 kg discarded luxury goods | 900 kg luxury goods | 100 kg | 8,000 kWh |

The consumer-goods sorter processes refurbishment residue, recovering glass cullet and assay-preserving steel, aluminum and copper scrap while retaining mixed-material residue. Separate luxury-goods sorting also produces a gold-and-silver scrap stream. A downstream precious-metal refining application models upgrading and separate gold and silver refining and retains the unrecovered fraction as assay-preserving residue. Its current 95% recovery is a provisional data-defined game assumption, not a claimed industrial recovery rate. The opening mixed rare-earth luxury-goods recipe retains its aggregate assay and does not imply a recoverable magnet. A second recipe option explicitly uses a small NdFeB magnet component; only goods made with that option yield separately collected magnet assemblies, which require preparation before entering the existing recycling loop. Published WEEE recovery yields rely on prepared magnet-rich feeds and should not be copied to generic household residue. See [Metal recycling](../industry/MetalRecycling.md) and [Rare-earth industry](../industry/RareEarthIndustry.md). Reference compositions of discarded goods and sorting residue match the corresponding goods, while actual lots retain their assays. Shared fixed-recipe compatibility checks reject incompatible feed rather than manufacturing absent polymers, gold or other elements.

Both processes require purchased local input, staffed equipment and real energy. Actual production follows available collected feedstock, local buyers and the selected recycling applications. The consumer-goods sorter converts refurbishment residue into useful material streams and a further mixed-material waste stream rather than treating the residue as recovered goods.

## Material options for consumer goods

Aggregate consumer goods should not require wood by default. When a goods application supports multiple manufacturing routes, define complete material bill options in application data. One route may use wood or timber products while another may use metals, glass, polymers or other materials. The selected route's inputs are mandatory for that route; materials from other options are not. Automatic production chooses a route from local supply and cost. These options do not replace actual local supply checks or assay preservation.

The shared recipe model supports mutually exclusive market-input bills and resolves a route from the selected body's current supply and prices. Consumer-goods manufacturing now offers polymer furnishings and a timber furnishings route. Timber replaces part of the biopolymer bill rather than becoming a mandatory input. Since the routes produce goods with different elemental makeup, each option declares its own output assay in application data. The selected assay follows the goods through market stock, household ownership and discard. Refurbishment recovers material according to the actual lot assay, preserving the route-specific composition. The selected bill is applied to a batch at execution; it is not an order that the player has to maintain.

## Display and persistence

The selected body's People panel reports ordinary and luxury ownership coverage, owned kilograms, collected goods awaiting sale and daily recycling receipts from the immutable snapshot. Wrapping labels use the shared accessible stylesheet, whose normal label colors provide approximately 16:1 contrast. There are no manual retirement, collection or household production orders.

Current-format save/load retains owned lots, collection, waste, retirement markers, receipts and matching replacement forecasts. Electricity settlement, annual wellbeing resets, troop boarding and deployment copies preserve the durable state. Older development saves do not require migration.

## Focused verification and remaining work

Forty-eight focused checks pass across household lifecycle, stratum demand, production recipes, payroll, startup, research reachability, passenger commands and invasion commands. Six lifecycle checks cover owned purchases, actual assay conservation, finite retirement, repeated-turn protection, replacement and growth, profession transfer, extinct-group custody, cash-limited local sale and current-format save/load. Production checks execute both refurbishment applications with paid finite input, verify conservation and reject missing or incompatible discarded feed.

Engine, control and frontend compile. No full repository suite or long simulation was run. This does not establish long-term prices, household affordability, a calibrated initial ownership profile or steady campaign balance.

Collection fractions currently model only the share entering recovered custody; they do not model trucks, labor, fees or capacity. The 22% contemporary proxy is fixed data for now. A future model should derive actual collection from recycling technology, economics and available infrastructure, with government incentives or penalties influencing private and public participation rather than directly dictating a percentage. Detailed disposal, paid collection services, repair quality and rare-earth separation remain future work. Starting ownership should eventually follow the [starting-condition design](../world/StartingConditions.md), including chosen era and area, seeded variation, geology and race type. Drinking water and sanitation remain the next independent demand gap.
