# Household goods and conditional upkeep

The subsequent [household durables pass](HouseholdDurables.md) now retains purchased goods, derives replacement and acquisition demand and supplies finite discarded inputs to researchable refurbishment applications. Household retirement is no longer an unimplemented loop; water/sanitation is documented separately, while public Machinery now enters sorted scrap-recycling routes at retirement.

The second demand pass separates basic household manufacture from premium inputs and replaces universal specialist public purchases with conditional upkeep baskets. Household consumption strata remain as described in [Household demand](HouseholdDemand.md).

## Application-defined household recipes

| Product | Purchased inputs per batch | Finished output | Electricity per batch |
| --- | --- | ---: | ---: |
| Ordinary consumer goods | 400 kg biomass-derived polymers and fibers, 250 kg steel, 120 kg industrial glass, 80 kg polypropylene, 80 kg aluminum, 49 kg copper, 20 kg silicon and 1 kg Sn-Cu solder | 1,000 kg | 60,000 kWh |
| Luxury goods | 500 kg consumer goods, 180 kg biopolymers, 90 kg copper, 15 kg industrial glass, 10 kg precious-metal contacts, 2 kg Sn-Cu solder, 1 kg mixed rare earths, 0.2 kg gold and 1.8 kg silver | 800 kg | 120,000 kWh |

Ordinary goods represent furnishings, basic appliances and household equipment. The revised aggregate bill lowers aluminum from 18% to 8% and adds steel and a petrochemical polymer alongside biomass-derived material and glass. The biomass-derived material also acts as a coarse fiber proxy for paper and cotton textiles; polypropylene represents an oil-derived synthetic polymer. These are provisional aggregate game recipes rather than surveyed manufacturing bills. The finished assay is derived from the whole input bill and contains 24.5% iron, 8% aluminum and 4.9% copper by mass. The recipe does not model brass; tin remains limited to the small solder input. Electricity remains a separate paid production constraint.

Luxuries represent premium household devices and decorative products. Their purchased contact assemblies contain additional gold, silver and copper, which are incorporated alongside the direct decorative metals. The finished luxury assay therefore contains 0.3 kg gold and 2.8 kg silver per batch. There is no extra direct purchase for those already-embedded contact ingredients. The ordinary goods included in the luxury batch retain their own complete material composition, including steel and the lower aluminum share; the finished luxury assay contains 15.31% iron and 5% aluminum by mass.

Both the default application recipe and generation-one recipe declare the same quantities. Output compositions are recomputed from the complete bills. Luxury manufacturing requires the consumer-goods application; specialized input producers are not granted automatically. Components may arrive through paid trade without the assembler researching every producer. Consumer and luxury factory construction equipment, shared sizes and building bills are unchanged.

The existing startup planner reads consumer/luxury application inputs when sizing supplier demand. The ordinary-goods plan now includes steel and polypropylene production alongside biomass-derived polymer, aluminum, glass, copper and silicon. Initial polymer and mixed-rare-earth buffers use the same bills. This does not migrate all legacy suppliers into data or endow every newly required luxury component. Finite opening finished luxury stock may run out before a player establishes its premium supply chain. The current Terran opening district already includes an industrial-glass producer.

## Common and specialist public baskets

The municipality keeps common construction and service materials in its base baskets. Unassigned raw nickel, magnesium, cobalt, chromium, molybdenum, lead, tin and loose solder are removed from general public procurement. Raw specialty stock is not treated as completed hospital or infrastructure equipment. The health basket retains austenitic stainless instead of also requesting the ferritic stainless commodity for the same generic purpose.

The experimental specialist entries were removed from `municipal_material_policy.json` after review found no supporting installed-asset definitions and several entries represented production intermediates. The policy retains 61 common material-basket entries and now adds generic Machinery in infrastructure, health and militia. Future specialist spares can use `supplements` after a finished product or installed component, its production application and its local asset adoption are defined.

A future supplement should become eligible only when:

- The municipality's empire knows every declared supporting technology/application ID.
- An owned facility or affiliated corporate facility exists on the selected body.
- That facility has matching active machinery in its captured installation or matching material in its current installed generation/size construction bill.

Market inventory, a factory that merely produces the product, installations on another body, foreign facilities and retired machinery do not satisfy the installed-equipment condition. New facilities or future public service definitions must explicitly install specialist products before this policy can claim their upkeep. This pass does not invent equipment adoption merely to provide every refinery with demand.

The condition is a presence check, not a measured wear rate per kilogram of installed equipment. Eligible entries join the sector's existing relative basket within its existing funded material allowance. They do not receive a second appropriation or treasury grant. Quantitative installed-service capacity, public-project adoption and wear-based spare quantities remain follow-up work.

## Custody, settlement and limits

Purchases still withdraw actual local stock, retain its assay in municipal assets and credit the local seller account. Shortages leave unused allowances locally rather than fabricating goods. Existing retirement and recovery preserve all elements, including waste and unsold scrap. Removing a purchase entry does not erase previously owned material or disable its finite retirement/recovery mapping.

This conditional-basket pass introduced no persistent state fields. Conditional selection is derived from current knowledge and installations; existing municipal inventory and retirement state remain in current-format saves. The subsequent [material-limited service pass](PublicServiceDelivery.md) adds saved daily coverage and delivered service factors while retaining sector-wide service lives and purchasing shares. Household durable retirement, drinking-water/sanitation demand and the later machinery scrap-sorting route were added in separate passes.

## Focused verification

`HouseholdGoodsRecipeTest` validates the application catalog and executes both paid recipes with finite stock. It checks input withdrawal, operating-cash use, electricity, identical default/generation definitions, elemental conservation and denial of luxury output when each new precious feed is missing.

Three municipal checks cover conserved purchases and refunds, finite retirement and current-format save/load plus conditional spare demand. The conditional check rejects research-only, stock-only, remote, foreign, unresearched and retired installations, then verifies paid local purchase with a finite installed cooling accessory. The accessory is a test endowment rather than a new automatically installed game asset.

The six household-stratum checks and two opening-district checks also pass. No full repository suite or long simulation was run. These checks do not establish sustained affordability, profitable premium manufacture or balanced market prices.
