# Manufactured goods catalog review

This review sets the order for finalizing household and planetary manufactured goods before returning to household income or affordability. It records the current catalog and open design decisions; it does not add new goods, requirements or production capabilities.

## Current coverage

The game data has 31 technology foundations, 499 technological applications and 680 unique material IDs. A material definition does not necessarily represent a finished good: the catalog also contains ores, process intermediates, equipment, fuels, scrap and retained residues. The older [production catalog audit](../industry/reports/ProductionCatalogAudit.md) reports 189 applications and 127 materials, so its counts and graph summary need regeneration before they can guide final catalog decisions.

| Demand area | Current goods and supporting industries | Status |
| --- | --- | --- |
| Subsistence | `food_matrix` and `purified_water`; staple food processing and local water collection or treatment | Separate survival requirements; native compatible breathing gases remain free on the surface unless a severe disaster interrupts the atmosphere |
| Basic comfort | `fine_food` (displayed as Basic food) and `consumer_goods`; food processing, basic-food preparation and consumer-goods manufacturing | Implemented as aggregate goods. The consumer-goods bill includes steel, biomass-derived fiber/polymer, polypropylene, glass, aluminum and modest electronics materials; detailed clothing, paper and appliance products remain abstracted |
| Exclusive | `exclusive_food` and `luxury_goods`; exclusive-food preparation and luxury-goods manufacturing | Separate exclusive requirements exist; the luxury good is still one aggregate product |
| Public services and planet upkeep | Construction materials plus aggregate Machinery in infrastructure, health and militia baskets | Machinery purchases are locally funded, held as sector assets and replaced on a 10-year pooled lifetime. Installed machine counts and Electronics, medical-device, ground-weapon and ammunition routes remain open |
| Industrial equipment and spares | Application-defined factory equipment and construction bills; generic Machinery has manufacturing and scrap-sorting applications | Public-sector replacement demand exists; retired Machinery sorts into the existing steel, aluminum, copper, polymer, rubber and glass recycling routes |
| Transport and defense | Ships, fuels, ammunition and strategic materials | Existing specialized demand and production; keep distinct from household quality-of-life goods |

Household goods and the public baskets are documented in [household goods and conditional upkeep](HouseholdGoodsAndUpkeep.md), [household requirements](HouseholdNeeds.md) and [public material spending](PublicMaterialUse.md). The [planet maintenance audit](reports/PlanetMaintenanceMaterialsAudit.md) checks the public steel/aluminum mix and defines functional product needs for infrastructure, health and militia. Broad Electronics and Electronic computers goods now have leveled factory applications under Electricity and are used by ship systems. Planet-maintenance electronics and medical-device demand remain open; specific chips and boards are still future products. The broader production graph is described by [production coverage](../industry/ProductionCoverage.md), subject to the stale report counts above.

## Decisions needed to close the catalog

1. Define the boundary of the aggregate household goods. Decide explicitly whether clothing, furnishings, personal care and basic household devices are represented by `consumer_goods`, or warrant separate demand because they create distinct supply choices.
2. Define the premium basket. Confirm that `luxury_goods` and `exclusive_food` cover the intended higher-stratum demand, then decide whether premium apparel, entertainment or specialist electronics need their own goods and supporting recipes.
3. Define planetary upkeep as structures, generic reusable machinery, operating consumables and replacement spares. Represent bulldozers, trucks, power tools, X-ray machines and similar examples within aggregate `machinery` instead of creating a product for each machine. Keep generic machine tools distinct as production equipment used to build machinery and parts; include them in a specialized machinery application's equipment bill when required. Decide which finished maintenance goods should replace direct purchases of raw metals or feedstocks.
4. Close the supporting-industry map for each retained good. Every product should identify its manufacturing application, input chain, research gate, co-product or recycling route where applicable, and the actual household, public-service or industrial consumer that creates demand.
5. Separate products from industrial intermediates and wastes. The large material catalog should not imply that every ore, acid, residue or alloy is a household good or needs independent consumer demand. When metals such as cobalt or gallium are recovered as co-products, show their parent-process recovery route rather than assuming a separate primary mine and refinery.

The first pass should keep the starting profile species- and planet-neutral except for the already documented atmospheric respiration rule. Race preferences, geology-dependent availability, start-area variation and randomness can modify a later starting scenario after the base goods and supporting industries are settled.

## Recommended order

First settle the household and planet-upkeep product families and their boundaries. Then audit each retained finished good against its production chain and consumer, and decide which unsupported specialist materials remain strategic, conditional or unused. Regenerate the production coverage and recipe audit from the current application catalog. Only after those decisions should the game revisit household income, replacement affordability and long-run balance.

Household income and savings remain an important later review. This catalog pass intentionally does not use the opening-week savings decline to change wages, prices or population strata while the products households and planetary services are expected to buy are still under review.
