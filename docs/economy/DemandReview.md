# Household and planetary demand review

The [refreshed seven-day needs audit](reports/HouseholdNeedsStartupReport.md) verifies subsistence and sanitation in each stratum, adds a funded local basic/exclusive food chain and retains zero deprivation deaths. Before revisiting affordability, finalize which manufactured goods households and planetary services require and close their supporting-industry chains. See the [manufactured goods catalog review](ManufacturedGoodsCatalogReview.md).

[Household requirement groups](HouseholdNeeds.md) now separate survival nutrition/water, basic food and exclusive food. Lower strata keep durables longer and severe subsistence shortages cause saved daily mortality. The previous startup audit below predates these changes; the 10% production fraction now follows lower stratum-specific replacement demand.

[Household replacement supply at startup](HouseholdSupplyStartup.md) records the earlier 5.753 million kg/day target. The refreshed audit now uses 3.657 million kg/day for a 10% ordinary replacement target, adds a funded local basic and exclusive food chain and retains full sanitation. Remaining replacement demand, luxury production and declining savings remain for later review after the manufactured-goods catalog is settled.

[Species respiration](AtmosphericRespiration.md) now provides free compatible surface gases through one data-defined policy shared by household purchases, market forecasts and startup planning. Orbital and conscious passenger supply remains explicit. Severe-disaster interruption and recovery are documented integration requirements rather than an implemented event system.

Household breathing gases are free when supplied by a usable native atmosphere; exclude them from routine purchased consumer demand. Severe atmospheric disasters can create temporary emergency requirements. Compatible surface colonies can likewise use ambient gases while sealed habitats require explicit life support. Industrial gas demand remains separate. See [the native-atmosphere rule](../world/StartingConditions.md#research-and-physical-capability) for the design requirement and implementation gaps.

[Basic sanitation](BasicSanitation.md) now funds finite collection and containment. The [follow-up](reports/SanitationStartupReport.md) keeps sanitation at 100% over seven days and traces the remaining affordability problem to upstream material prices, capital replacement quotations and marginal pricing when finite offers do not fill demand.

The [seven-day opening review](reports/OpeningDemandReport.md) now records the paid post-change baseline: basic goods stay supplied but household savings disappear by day three, sanitation reaches zero on day four and welfare creates substantial municipal debt. Starting sanitation services and supplier cost/throughput are the next priorities.

[Household durables and finite recycling](HouseholdDurables.md) implements private ownership, wear-driven replacement, demographic custody and paid local recycling. [Drinking water and sanitation](HouseholdWater.md) adds species policy, paid local demand, conserved wastewater, researchable reuse and sanitation stress. Public-sector Machinery now has funded local demand, pooled replacement and sorting into the existing scrap-recycling streams; housing capacity, household coverage, maintenance and starting stock remain open.

Reviewed on 20 October 2026 against household settlement, market demand, application recipes and municipal procurement policy. The findings below record the pre-change baseline. The shared profession-based consumption policy is described in [Household consumption strata](HouseholdDemand.md). Distinct luxury recipes, simpler ordinary goods and conditional public baskets follow in [Household goods and conditional upkeep](HouseholdGoodsAndUpkeep.md). [Material-limited service delivery](PublicServiceDelivery.md) now adds saved daily fulfillment and effective public-service factors. Installed service capacity and the remaining demand loops stay draft. Earlier economic campaign reports do not establish balance after the recent material-chain changes.

## Current household demand

Luxury goods already exist as a separate manufactured commodity. Their catalog base price is 24 credits/kg compared with 12 for consumer goods. These are price references, not guaranteed profitable selling prices; local prices and supplier replacement costs still matter.

| Area | Current behavior | Gap |
| --- | --- | --- |
| Ordinary goods | Every resident requests 0.005 kg/day | One aggregate electronics-heavy basket for every species and income group |
| Luxury goods | Every resident requests 0.001 kg/day | No distinct requirement for higher population strata |
| Purchasing | Species basics precede optional goods; electricity money is reserved; consumer goods precede luxury goods | Income constrains purchases but does not change desired quantities |
| Welfare | Intended to cover available basics and electricity | Luxury expectations must stay separate from basic support |
| Wellbeing | Consumer and luxury fulfillment contribute 10% and 5% of the daily wellbeing target | Everyone has the same luxury expectation, including poor households |
| Household grouping | Body, race and profession with income, savings and employment accounts | No explicit social or consumption stratum field |
| Locality | Shopping withdraws local inventory and pays local market accounts | Preserve this constraint when adding baskets |

Household settlement, market forecasts and starting reserves share the demand policy. The opening supplier planner and market buffers read manufacturing inputs from the current application recipes, so recipe changes update their material requirements without a manually copied input list.

Current application-defined batches are:

| Product | Purchased inputs per batch | Output | Electricity |
| --- | --- | ---: | ---: |
| Consumer goods | 400 kg biomass-derived polymers and fibers, 250 kg steel, 120 kg industrial glass, 80 kg polypropylene, 80 kg aluminum, 49 kg copper, 20 kg silicon and 1 kg Sn-Cu solder | 1,000 kg | 60,000 kWh |
| Luxury goods | 500 kg consumer goods, 180 kg biopolymers, 90 kg copper, 15 kg industrial glass, 10 kg precious-metal contacts, 2 kg Sn-Cu solder, 1 kg mixed rare earths, 0.2 kg gold and 1.8 kg silver | 800 kg | 120,000 kWh |

Luxury assembly includes 0.5 kg of mixed rare earths embedded in its consumer-goods input plus 1 kg of direct rare-earth feed per batch. Its contacts and additional gold and silver are all purchased inputs; their embedded metal content is not charged a second time.

Ordinary consumer goods no longer depend on the rare-earth chain. Luxury goods and advanced electronics retain specialized rare-earth requirements. Starting refined-rare-earth stocks remain finite and do not establish a self-sustaining luxury supply chain.

## Draft household model

Use a shared data-defined household demand policy for shopping, market forecasts, wellbeing expectations and opening reserves. Keep physical manufacturing recipes in researchable technological applications. Household preferences do not define factory behavior.

The initial design should distinguish three consumption strata:

| Stratum | Ordinary goods | Luxury expectation |
| --- | --- | --- |
| Basic | Essential household goods and replacement items | No required luxury fulfillment; optional purchases may be permitted |
| Comfortable | A larger basket with better household equipment | A modest required luxury basket |
| Affluent | Higher-quality household equipment and replacement | A substantially larger required luxury basket |

These are consumption standards rather than biological requirements. Unmet luxuries reduce the affected stratum's satisfaction, not food coverage or survival. A household with no luxury requirement receives full coverage for that category rather than a penalty for buying none. Higher strata still buy ordinary goods.

Profession may supply an initial configured classification, but profession is not identical to wealth. Actual earnings, household savings and dependency burdens matter. A later refinement can use sustained disposable resources and gradual changes in expectations so a short unemployment spell neither erases a lifestyle nor immediately grants a new one. Exact classification thresholds and quantities remain draft; do not embed another profession-to-factory or profession-to-luxury table in Java.

Species and society policies must modify suitable products and expectations. Silicon-based residents need not share organic textiles or food preferences. Hive allocation needs an explicit communal path rather than silently inheriting individual wallets or remaining permanently outside material consumption. The selected starting era determines available manufacturing knowledge; preferences alone must not grant advanced applications or free substitutes.

## Draft ordinary and luxury production

Retain two aggregate household commodities initially to avoid unnecessary player-facing item management. Give them distinct researchable application recipes and retain their material compositions. Introduce more detailed product families when they create useful economic choices.

- Ordinary goods should represent clothing equivalents, furnishings, utensils and basic appliances. Base-era recipes should favor widely available polymers or biological materials, glass, common metals and modest electrical components. Review the universal mixed-rare-earth and 10% silicon requirement before calling this a basic basket.
- Luxury goods should represent premium furnishings, personal devices, decorative goods and specialist leisure equipment. Appropriate small inputs include precious-metal contacts, gold or silver decoration and rare-earth-bearing components. Specialized gallium electronics should enter through a functional device/component recipe when that exists.
- Advanced luxury generations may require better displays, magnets, electronics or precision parts. Improved goods should follow actual research and capability data rather than adding every new metal to the baseline recipe.
- Beryllium, nuclear materials and specialized sodium cooling are not generic luxury ingredients. Platinum-group catalysts belong to appropriate equipment or processes rather than mandatory jewelry-like demand in every premium product.
- Calculate feed quantities, retained scrap, energy and replacement-cost prices together. A higher reference price alone does not guarantee an affordable demand pool or a viable producer margin.

The current consumer and luxury bills now identify their complete inputs, derive finished elemental compositions and feed the opening supplier planner. Embedded rare earths, precious metals and solder are covered by their purchased input lines.

## Planetary maintenance findings

The current `municipal_material_policy.json` has 64 sector-basket entries: infrastructure 18, education 11, health 14, law 9 and militia 12. The 20 experimental conditional specialist supplements remain removed. The [current maintenance audit](reports/PlanetMaintenanceMaterialsAudit.md) finds that all entries have production applications and that every sector's steel-family purchases exceed its aluminum content. Machinery now has a 10-year pooled replacement lifetime in infrastructure, health and militia. The older findings below predate recent basket and service-delivery changes.

Procurement uses a funded fraction of non-payroll public spending. It pays for actual local stock, retains assayed assets, retires a fraction of those assets and offers finite recovered scrap for paid local sale. Those mechanisms should be retained.

| Finding | Consequence | Proposed adjustment |
| --- | --- | --- |
| All sectors use fixed baskets without installed-service or technology selection | General infrastructure seeks beryllium parts, boron nitride, sodium cooling units and other specialist products regardless of local equipment | Separate common upkeep from conditional equipment/service baskets |
| Raw metals and finished products share baskets | Nickel, cobalt, chromium or tin can become public inventory without an identified fabrication step | Prefer finished maintenance goods; keep raw stocks only where an actual workshop consumes them |
| One service life applies to an entire sector | Concrete, batteries, tools and consumables wear at the same pooled rate | Separate structures, durable equipment and consumables |
| Purchasing follows spending allowances rather than asset condition or service workload | More spending can continually accumulate stock without a target installed capacity | Distinguish expansion projects from wear replacement and operating consumption |
| Material shortages do not independently reduce current service bonuses | Schools and hospitals can retain benefits while missing physical requirements | Connect relevant material and equipment coverage to delivered service |
| Public material assets start without invented historical inventories | Existing public services have no matching opening wear/scrap base | Define finite installed assets as scenario endowments when the service model is introduced |
| Municipal material processing currently covers populated planets and moons | Stations and inhabited belts do not use this same upkeep path | Add explicit habitat maintenance with appropriate life-support and pressure-system requirements |

Generic structural maintenance should use construction goods, cables, pipes, coatings and ordinary replacement equipment. Hospitals can create demand for suitable stainless equipment, medical consumables and selected diagnostic components. Labs, power plants or specialist military facilities may justify shielding, high-temperature alloys, catalysts or other advanced materials. The need should follow the installed facility and its researchable capability.

Do not count the same equipment simultaneously as a construction bill, a raw-metal upkeep allowance and an independent finished-product purchase for one replacement event. Distinct construction, operation and retirement events can each generate legitimate demand.

## Other missing or weak demand loops

| Priority | Area | Review finding and next boundary |
| --- | --- | --- |
| High | Household durables and recovery | Households own finite consumer-goods stocks spanning textiles, household products, appliances, electronics, vehicles and other goods, with one average assay and retirement proxy. The former 4.56–9.13 kg/person target was too low for this range. A separate 730-day stock target now yields provisional references of 182.5–365 kg/person while a five-year base life reduces annual replacement. Keep one market item; split internal asset components only if later calibration needs more detail on materially different lifetimes or scrap streams. |
| High | Drinking water and sanitation | The organic household nutrient function includes food and conditional oxygen but no explicit drinking water. Industrial/farm water demand does not represent household water or wastewater service. Define species-appropriate water needs, treatment and bounded recovery. |
| High | Detailed machinery asset scope | Infrastructure, health and militia purchase aggregate Machinery as durable local assets with a 10-year pooled lifetime. Retired equipment sorts into the existing metal and material scrap cycles; installed unit counts remain abstracted. |
| Medium | Industrial agriculture machinery | Soil cultivation, biomass cultivation, managed pasture, livestock and controlled-growing facilities now include application-defined Machinery in their size-one installed bills. The shared 5% annual replacement rule creates upkeep demand; keep this separate from precision machine tools. These are calibration estimates and should be checked against the opening economy once farm capacity is finalized. |
| High | Housing and habitat support | The [planetary housing draft](Housing.md) supports research-gated build orders, timber and non-timber material options, local purchases, daily work progression, completed capacity, scenario starting stock, occupancy and material upkeep. Residential housing materials use a 1/60 annual replacement rate with local recovery. Orbital habitation modules remain separate. |
| Medium | Healthcare, hygiene and clothing | The current baskets do not provide separate pharmaceutical, medical-consumable or textile product chains. Keep a clear aggregate allowance initially or add explicit useful products; structural metals alone are not healthcare. |
| Medium | Civilian electronics | Standalone ordinary computer/device assembly is still missing; household goods absorb electronics while advanced research names do not automatically supply executable products. Define functional intermediate components before routing every exotic metal directly to households. |
| High | Planetary transport equipment | The transport reference already covers passenger travel, including household travel, and freight fuel/electricity. The model does not turn that activity into installed cars, buses, trucks, trains, aircraft, ships or cargo-handling equipment, so their equipment production and replacement are missing. This includes household-funded private transport as well as public passenger and business freight transport. Add a data-defined aggregate stock or capacity by mode and payer, then calculate replacement from the corresponding equipment bill. Preserve the current payer split and do not add a second fuel charge. |
| Medium | Collection and disposal | Municipal recovery conserves retained material but lacks collection capacity and disposal constraints. Household recovery needs those same paid boundaries rather than an unlimited recycling outlet. |

Fertilizer, industrial reagents, reactor fuel and manufacturing inputs already have demand mechanisms through executable processes. Review their quantities and downstream consumers before adding parallel population charges. A resource can remain a specialist or optional co-product; every refined element does not need a compulsory household sink.

## Recommended implementation order

1. Introduce the shared household demand policy and explicit consumption strata. Reconcile forecasts, paid purchases, coverage and starting reserves while retaining current recipes initially.
2. Rebalance ordinary and luxury application recipes together with material compositions, research availability and cost quotes. Add a few justified luxury inputs rather than a universal rare-material shopping list.
3. Split municipal common upkeep from researched service/equipment requirements. Separate consumables from long-lived assets and expose material-limited service delivery.
4. Close the next product boundaries: finished Electronics, ground-defense weapons and ammunition-use rules. Keep full housing and transport simulation as separately scoped work.
5. Run the short paid opening-economy check after these demand changes settle. Measure unmet demand, household affordability, supplier replacement costs and inventory/cash changes; startup success alone is insufficient.

Focused verification should cover different strata at equal headcount, zero luxury expectation for the basic stratum, affordability without luxury welfare, forecasts matching shopping quantities, conditional service demand, no double material counting, finite local supply and current-format save/load for any new persistent fields. No full repository suite or long simulation was run for this review.

Starting asset and consumption variation must remain consistent with the [starting-condition design](../world/StartingConditions.md): chosen era and area, seeded variation, planetary geology and race type. Scarce local resources may require transport or a different researched production route; missing resources must not create free supply or automatic discoveries.

### Transport equipment calibration

Fuel and electricity use are activity flows; they do not by themselves account for the vehicles and infrastructure that make transport possible. The transport reference currently models the former only. A separate stock-and-replacement path is needed for household cars and motorcycles, public buses and rail, freight vehicles, ships, aircraft and cargo-handling equipment. Keep it aggregate by mode rather than creating individual vehicles.

For a contemporary calibration, the Japan Automobile Manufacturers Association's [*Motor Industry of Japan 2025*](https://www.jama.or.jp/english/reports/docs/MIoJ2025_e.pdf) reports about 1.656 billion motor vehicles in use worldwide in 2023, excluding motorcycles: about 1.175 billion passenger cars and 482 million commercial vehicles. Its worldwide new-registration total is about 95.3 million vehicles in 2024. This is roughly 5.8% of the 2023 road-vehicle stock, but it is a combined replacement-and-growth flow, not a pure annual replacement rate. The report also shows materially different service lives by vehicle type in Japan (about 13.3 years for passenger cars, 16.1 for trucks and 19.2 for buses), supporting separate mode lifetimes rather than applying the building-maintenance rate to complete vehicles. The [IRF World Road Statistics 2026 vehicle-stock dataset](https://portal.transport-data.org/@international%20road%20federation%20(irf)/vehicles-irf-wrs-2026) provides contemporary categories for private cars, buses, vans, lorries and motorcycles across more than 200 territories.

These references establish that household transport is a substantial asset stock and that road fleets turn over faster than buildings. They do not provide a defensible conversion from a vehicle count or transport-energy use into kilograms of the game's aggregate `machinery` commodity. Do not silently treat each vehicle as Machinery or apply 5.8% to the 5% building-material rule. Before adding market demand, define a data-driven equipment bill for each transport mode (including its actual material composition) and a separate annual renewal fraction; use the source ratios as calibration bounds, then ensure the same installed stock is not charged again through infrastructure upkeep. Agriculture has the same missing-asset issue: the current farm equipment field names precision metalworking tools, which make machinery, rather than the general machinery used by tractors and harvesters.

FAO's [2022 mechanization review](https://www.fao.org/4/cb9479en/online/sofa-2022/trends-drivers-motorized-mechanization.html) explains why a precise global agricultural equipment mass cannot be inferred from tractor counts: machinery use data are sparse and only regularly reported through 2009; the available tractor-per-arable-area proxy omits tractor size and accessory equipment. It also distinguishes engine-driven equipment (tractors, pumps and harvesters) from implements and irrigation systems. The open-field calibration assigns 500 kg Machinery to a 5.7-hectare soil-cultivation line, 1,750 kg to a 20-hectare biomass-cultivation line and 400 kg to a 4.5-hectare pasture line, each about 88 kg/ha. The livestock facility has a 500 kg size-one Machinery bill because it has no land-area capacity field. Controlled-growing installations use a separate, more equipment-intensive estimate: 500 kg per 0.1-hectare hydroponic array, 2,000 kg per 0.4-hectare macro-farm and 1,000 kg per 0.1-hectare automated array. These are explicit estimates for aggregate equipment stock, not direct global measurements. The common 5% annual replacement policy generates daily upkeep demand. Forestry still needs a separate equipment estimate; its machinery should not be inferred from crop-field area. Do not count precision machine tools as a substitute for the machinery an operation uses.

## Implementation references

- [Household purchases](../../engine/src/main/java/com/spaceconquest/engine/economy/HouseholdEconomyProcessor.java), [coverage](../../engine/src/main/java/com/spaceconquest/engine/economy/HouseholdWellbeing.java) and [market forecasts](../../engine/src/main/java/com/spaceconquest/engine/market/MarketDemandProcessor.java).
- [Population nutrients](../../engine/src/main/java/com/spaceconquest/engine/PopulationProcessor.java) and [starting markets](../../engine/src/main/java/com/spaceconquest/engine/scenario/StartingEconomySeeder.java).
- [Municipal policy](../../engine/src/main/resources/municipal_material_policy.json), [physical settlement](../../engine/src/main/java/com/spaceconquest/engine/economy/MunicipalMaterialProcessor.java) and [existing public material limits](PublicMaterialUse.md).
- [Rare-earth demand and missing computer production](../industry/RareEarthDemand.md), [application data](../../engine/src/main/resources/technologies.json) and [opening district funding](../industry/OpeningSteelIndustry.md).
