# Ferrite magnet production

## Market role

The supplied 2025–2026 estimates put permanent-magnet output at about 1.65–1.75 million tonnes per year. Ferrite magnets account for roughly 1.35–1.45 million tonnes, around 82–85% by weight. They are the mass-market choice for automotive auxiliaries, home appliances, speakers, industrial motors and magnetic separators. NdFeB is a smaller share by weight but serves compact high-force applications. These external estimates provide context; they are not production quotas in the simulation.

## Data-defined production route

The `ferrite_magnet_production` discovery groups nine applications: a five-application barite-to-barium-ferrite chain and a four-application celestite-to-strontium-ferrite chain. The applications own their recipes, work, equipment, construction costs and material requirements. Shared industry code executes them.

The reference feed models a 70% barite ore with silicate gangue. It is a starting assay for the recipe, not a claim that every deposit has that grade. The mining application extracts finite local deposits. A 300 t beneficiation batch converts the reference ore into 210 t barite concentrate and 90 t silicate gangue. A reduction batch uses 350 t concentrate and 72.049 t metallurgical coke, producing about 254.028 t barium sulfide and 167.950 t carbon monoxide. The large intermediate batch can supply multiple downstream conversion batches.

The chemical steps use the industrial black-ash route:

1. `BaSO4 + 4 C → BaS + 4 CO`
2. `BaS + Na2CO3 → BaCO3 + Na2S`
3. `BaCO3 + 6 Fe2O3 → BaFe12O19 + CO2`

The first step represents barite reduction with metallurgical coke as the carbon feed. The second uses soda ash and retains sodium sulfide as an actual co-product. The final step uses iron ore as an Fe2O3-equivalent feed and draws a small amount of oxygen from the local atmosphere to account for the existing 70% Fe / 30% O iron-ore assay. Reference batches use rounded game quantities and are checked for elemental conservation. The route is an aggregate industrial model: water circulation, washing, filtration, drying, furnace heat and impurity removal are not yet itemized.

For a 100 t barium-ferrite batch, the reference recipe consumes about 17.755 t barium carbonate and 86.135 t iron ore, draws 72.9 kg atmospheric oxygen and produces about 3.962 t carbon dioxide. The strontium conversion batch consumes 350 t celestite concentrate and 202.391 t soda ash to produce 281.263 t assay-balanced strontium carbonate and 271.127 t sodium sulfate. Its declared carbonate output assay absorbs the small feed-composition discrepancy rather than creating oxygen. A 100 t strontium-ferrite batch consumes about 13.904 t strontium carbonate and 90.167 t iron ore, draws 76.3 kg atmospheric oxygen and captures about 4.148 t carbon dioxide. Ferrite output compositions follow BaFe12O19 and SrFe12O19. These aggregate recipes are not calibrated to commercial plant yield or energy benchmarks.

The simplified barite ore and concentrate assays use barium sulfate and silica mass fractions. Real deposits have variable gangue, and an ore assay should determine actual concentrate production as the deposit model gains chemical assay support. No barium or ferrite is created from an inventory name alone. Starting geology seeds a finite homeworld barite reserve only when that body's resource list already includes barite. The Contemporary opening industry also installs the ferrite chain only on a barite-bearing homeworld and plans the supporting local suppliers and operating stock. It uses the existing geology reserve rather than adding another reserve for its extractor. Worlds without barite do not gain a deposit or a stranded ferrite plant.

The existing consumer-goods factory accepts a ferrite-bearing appliance bill as an optional recipe: 1 kg of barium ferrite replaces 1 kg of biopolymer in a 1,000 kg batch of the existing `consumer_goods` product. The existing luxury-goods recipe also has a ferrite option that replaces 1 kg of blended rare-earth feed with 6 kg of barium ferrite while reducing biopolymer by 5 kg, preserving the 800 kg batch bill and conserving its elemental assay. General machinery now also has optional magnet-free, ferrite-assisted and NdFeB-assisted input bills; see [Rare-earth separation and magnet use](RareEarthIndustry.md). These bills are aggregate motor-drive proxies and do not imply that every machine contains a permanent magnet. The 6:1 ferrite-to-NdFeB ratio used in the luxury-goods bill is a provisional broad-product assumption. Comparative generator designs report ferrite magnet mass about 5.2 to 6.9 times NdFeB mass for similar generator performance, depending on ferrite grade; the ratio is not universal across products or motor topologies. Automatic local-stock selection uses a complete locally available bill, with the lower-cost choice preferred when both are available. These recipes add no separate household-goods product or processing stage.

## Alternatives and boundaries

These routes cover barium and strontium ferrite. Alnico and samarium-cobalt serve smaller specialized markets. Motor and generator applications must also allow induction, wound-field and synchronous-reluctance designs that avoid permanent magnets, or ferrite-assisted designs where greater size is acceptable. Avoid making every motor recipe consume NdFeB. The generic machinery input variants are an initial abstract demand path; dedicated motor and generator products and architecture choices remain future work.

## Strontium ferrite route

Strontium ferrite is represented as a second ceramic-magnet product in the same research bundle. Its chain does not seed a mine or factory in the Contemporary start. The mineral route uses celestite (`SrSO4`), not a generic strontium deposit, because celestite is the commercially mined sulfate feed. A geological occurrence feeds beneficiation before strontium chemistry.

Two conversion routes are supported by the sources:

| Route | Main stages | Product and coproducts | Modeling implication |
| --- | --- | --- | --- |
| Soda ash conversion | Finely grind celestite, react with aqueous soda ash and steam near 95–100°C, then separate solids and solution | Technical-grade strontium carbonate (reported at about 95–97% purity) and sodium sulfate | Fewer industrial stages and lower energy demand; good candidate for a broad early production route |
| Black ash | Reduce celestite with metallurgical coke at roughly 1,100–1,300°C, leach strontium sulfide in hot water, then carbonate using soda ash or captured CO2 | Higher-grade strontium carbonate, sodium sulfide when soda ash is used and carbon-bearing process gas | More energy and process handling, but supports high-purity chemical feed |

The magnet-forming stage combines strontium carbonate and iron-oxide feed in the SrFe12O19 ratio, then calcines, mills, presses and sinters the powder. Iron ore is an aggregate proxy for the iron-oxide feed; a dedicated iron-oxide intermediate would improve consistency across both routes later. The implemented soda-ash route preserves sodium sulfate as a coproduct and keeps celestite composition tied to each deposit assay. Sodium sulfide belongs to the separate, possible black-ash route.

The implemented baseline uses the soda-ash route: celestite extraction and beneficiation feed a carbonate-conversion application that produces technical strontium carbonate and sodium sulfate. Magnet forming consumes strontium carbonate and iron-oxide feed to produce SrFe12O19. Ore availability is limited to terrestrial, desert and ocean geology and follows deposit generation. The game treats carbonate as the separated technical product; impurity handling is not itemized. Black ash remains a possible later higher-purity application only if a downstream product creates a reason to pay for it.

There is no separate motor or generator commodity chain yet. The current wind-power application abstracts its generator in the plant construction data and does not require permanent magnets. This is a generic magnet-free baseline, not a declared choice of generator design. NREL reports that gearbox doubly-fed induction generators, which do not use rare-earth magnets, are common in land-based wind turbines while direct-drive permanent-magnet synchronous generators are used in some offshore turbines. The DOE also identifies induction motors as an alternative to permanent-magnet motors. These support keeping magnet use as an architecture choice rather than a universal input.

Iron-nitride magnets and high-temperature superconducting generators are later research. They are not included in the Contemporary opening capability by this change.

The discovery is included in the Contemporary start's known technology. When the starting body has a barite deposit, the opening-industry planner commissions the complete local chain and reserves the inputs and operating funds it needs. The chain does not appear on worlds without barite, and it uses the existing finite deposit rather than creating an additional reserve. This opening setup is scenario data; later construction still depends on local materials, workers, power and an available facility.

## Reference sources

- The [USGS barite report](https://pubs.usgs.gov/publication/pp1802D) describes barite as barium sulfate and identifies sedimentary deposits as an important source.
- The [USITC barium-carbonate report](https://www.usitc.gov/publications/701_731/pub4518.pdf) describes the industrial sequence from barite reduction to barium sulfide, followed by carbonation and drying.
- The [OECD barium-carbonate assessment](https://hpvchemicals.oecd.org/UI/handler.axd?id=7618b672-b87f-4cb7-b7ed-1e3a268d16e0) documents the soda-ash route and its sodium-sulfide co-product.
- The research article on [strontium hexaferrite synthesis](https://www.mdpi.com/1996-1944/16/1/347) uses carbonate and iron oxide precursors for hexaferrite formation. The barium recipe here applies the corresponding BaFe12O19 stoichiometry.
- The [USGS 2025 mineral summary](https://pubs.usgs.gov/periodicals/mcs2025/mcs2025.pdf) identifies celestite as the raw material for strontium carbonate and reports ceramic ferrite magnets among strontium end uses.
- The [EPA strontium processing background](https://archive.epa.gov/epawaste/nonhaz/industrial/special/web/pdf/part8.pdf) describes soda-ash conversion to technical-grade strontium carbonate and sodium sulfate, and the higher-purity black-ash alternative.
- The [SCRREEN strontium factsheet](https://scrreen.eu/wp-content/uploads/2023/03/SCRREEN2_factsheets_STRONTIUM.pdf) summarizes the direct celestite/soda-ash reaction, the black-ash route and their energy/purity distinction.
- A [comparative generator study](https://onlinelibrary.wiley.com/doi/10.1155/2014/567896) estimates ferrite magnet mass at 6.9 times NdFeB for Y30 and 5.2 times for Y40 for its designs. The game's 6:1 aggregate luxury-goods substitution is a provisional midpoint, not a universal conversion ratio.
- A [U.S. Department of Energy motor research report](https://www.energy.gov/eere/vehicles/downloads/electric-drive-technologies-2015-annual-progress-report) discusses ferrite motor designs needing substantially thicker magnets than comparable rare-earth designs, while emphasizing topology and magnetic-path effects.
- The [NREL wind recycling report](https://docs.nrel.gov/docs/fy25osti/87970.pdf) distinguishes common geared induction wind generators from rare-earth permanent-magnet direct-drive designs.
- The [DOE advanced motor research page](https://www.energy.gov/cmei/vehicles/research-and-development-advanced-motors-and-electric-drives) identifies induction and permanent-magnet-assisted reluctance motor approaches as alternatives that can reduce rare-earth use.

## Focused verification

`FerriteMagnetProductionTest` checks the five-application barium route and the four-application celestite route, material references and elemental conservation across each recipe, including oxygen drawn from the atmosphere. The reference assays are rounded game compositions; its conservation tolerance allows small assay-rounding residuals. `HouseholdGoodsRecipeTest` checks the consumer-goods ferrite appliance bill and luxury-goods ferrite substitution, including availability-based selection and elemental conservation. `OpeningSteelIndustryTest#contemporaryFerriteProductionUsesOnlySupportedLocalBariteGeology` checks conditional startup, reuse of the finite geology deposit and production on the first daily tick. `IndustryResearchAvailabilityTest#baselineBundlesUnlockTheirFacilitiesAtGenerationOne` confirms that the discovery and its applications are reachable from their declared prerequisites.

The focused command `scripts\mvn27.cmd -pl engine "-Dtest=FerriteMagnetProductionTest" test` passed on JDK 27 after adding the celestite route. It validates all nine applications and elemental balances, allowing small assay-rounding residuals. The separate consumer substitution checks remain as previously verified.


