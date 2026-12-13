# Steelmaking routes

The later [phosphorus and slag-recovery chain](PhosphorusIndustry.md) adds a P-bearing ore assay and transports actual phosphorus through hot metal into steel slag. Standard reference throughput is unchanged. Slag separation, leaching and selective iron reduction use actual lots rather than granting a fixed phosphate byproduct.


## Application-defined production

Two separate researched routes now produce crude steel: integrated blast-furnace/basic oxygen steelmaking (BF-BOF) and coal-based direct-reduced-iron/electric arc steelmaking (DRI-EAF). Casting and rolling are a separate application. All factory names, process inputs, products, sources, equipment, construction bills and gates reside in `technologies.json`; material compositions reside in `materials.json`.

Every plant has an application-defined 1,000-worker size-one baseline. Machinery, physical construction quantities, work and rated capacity scale through sizes 1 to 10 with `1.9^(size - 1)`. Sophistication remains independent of size. Existing blast-furnace, BOF and supplier machinery bills are retained; new plants install 12,000 tonnes machinery for DRI, 15,000 tonnes for EAF, 1,000 tonnes for electrode manufacturing and 10,000 tonnes for finishing at size 1.

## Assay-dependent recovery

Blast-furnace ironmaking, coal-based DRI, BOF, EAF, pure-iron refining and casting/rolling now declare balanced assay policies in both the default and generation recipes. The shared engine reads these policies without named factory branches. All reference input and output quantities below remain unchanged.

The policy declares which charged feeds can vary, how each element reaches product streams, which consumables scale and which products must retain their reference composition. BF and DRI accept the ore's actual composition; BOF and EAF jointly account for their metal feed and scrap. Unknown elements remain in the declared residue. Finished steel, crude steel, finishing scrap, pig iron, DRI and refined iron retain their specified product grades. A missing constituent limits conforming output and the excess material remains in residue rather than becoming free alloying material.

The current provisional consumable rules are:

| Process | Quantity basis relative to its reference batch |
| --- | --- |
| BF | Coke and limestone scale with charged ore iron; atmospheric oxygen scales with charged ore oxygen |
| Coal-based DRI | Coal scales with charged ore iron; atmospheric oxygen scales with charged ore oxygen |
| BOF | Limestone scales with total charged metal-feed iron; purchased oxygen scales with total charged metal-feed carbon |
| EAF | Limestone and graphite electrodes scale with total charged metal-feed iron; purchased oxygen scales with total charged metal-feed carbon |
| Pure-iron refining | Purchased oxygen scales with charged pig-iron carbon |
| Casting and rolling | Fixed bulk input capacity; conforming steel and scrap depend on available iron and carbon |

These factors and their basis materials reside in application data. Dynamic quotes and actual purchases use the same scaled quantities, retaining cash, local stock and source limits. Work and electrical ratings remain per baseline feed batch, with shared size scaling unchanged. Higher ore grade does not grant additional downstream work capacity.

`iron_process_residue` retains impurities and off-grade material where the reference recipe has no existing residue stream. Its material template is only a reference proxy; actual generated residue retains its elemental assay. Existing slag and oxide-dust streams can also acquire changed assays. Saleable steel remains the existing 98% Fe and 2% C game proxy, so downstream construction and manufacturing do not receive unaccounted impurities.

The current routing preserves elemental mass rather than resolving mineral phases, oxidation states or complete reaction thermodynamics. Consumable factors are explicit game assumptions, not validated universal steelmaking laws. Slag, ash and exhaust are assayed aggregate streams; their nominal molecular compositions need not remain unchanged off the reference route. Detailed mineral-based flux, reductant and oxygen optimisation remains future application work.

## Route benchmarks

The following user-supplied raw-material benchmarks were verified against [World Steel Association route averages](https://worldsteel.org/about-steel/raw-materials/). The implemented stage recipes now reproduce these whole-route totals per 100 tonnes of crude steel. They are not direct furnace charges or finished-product yields.

| Primary input per 100 tonnes crude steel | BF-BOF | Average scrap/DRI EAF route |
| --- | --- | --- |
| Iron ore | 137 tonnes | 58.6 tonnes |
| Coal | 78 tonnes | 15 tonnes |
| Limestone | 27 tonnes | 8.8 tonnes |
| Steel scrap | 12.5 tonnes | 71 tonnes |
| Listed solids | 254.5 tonnes | 153.4 tonnes |
| Electricity | Provisional stage ratings, not verified by this source | 230 GJ, approximately 63,889 kWh |

The user's 1,500 GJ BF-BOF total-energy estimate remains unverified and is not imposed as an electricity requirement. Coal and coke are consumed once through physical stages. Their chemical energy must not also become a second grid charge. Current BF-BOF grid ratings remain provisional rather than a validated total-energy model. Oxygen, hot-blast air and EAF electrodes are additional explicit inputs beyond the listed primary solids.

## Integrated route

A size-one coal mine supplies 780 tonnes coal daily. Coke ovens consume that coal and produce 585 tonnes coke, 117 tonnes retained coke-oven gas and 78 tonnes ash. The ore mine supplies 1,370 tonnes ore and the quarry supplies 270 tonnes limestone daily.

The blast furnace consumes the ore, coke and 240 tonnes limestone with atmospheric hot blast. It produces about 998.958 tonnes of 4% carbon pig iron, lime-rich slag and retained CO and CO2. The BOF consumes that pig iron, 125 tonnes actual scrap, 30 tonnes limestone and purchased oxygen to produce 1,000 tonnes crude steel, oxide dust, slag and gases. Neither stage consumes mined graphite. `carbon_monoxide_gas` is a simplified pure-CO elemental proxy for recoverable ironmaking gas, not a full blast-furnace or BOF mixture. Captured CO can feed the researched methanol synthesis application; gas cleaning and mixed-stream composition remain future work.

The separate pig-iron refining application remains available for consumers requiring pure refined iron. It competes with steelmaking for actual pig iron rather than receiving a duplicate output grant. Its independent rating remains 980 tonnes pure iron per supplied size-one batch.

## Electric arc route

The new coal-based DRI application consumes 586 tonnes ore and 150 tonnes coal daily, with atmospheric combustion oxygen. It supplies about 418.571 tonnes carbon-bearing DRI, retaining ash, water and process gases. The EAF consumes that DRI, 710 tonnes recovered scrap, 88 tonnes limestone, 2 tonnes manufactured graphite electrodes and purchased oxygen. It produces 1,000 tonnes crude steel plus retained oxide dust, slag and gases. Raw ore is never charged directly to the EAF.

DRI and EAF together consume approximately 638.889 MWh per size-one daily batch, corresponding to the benchmark 2.3 GJ per tonne crude steel. The modeled allocation is 100 MWh to DRI and approximately 538.889 MWh to EAF. This split is a game assumption, not a separately verified process measurement. Electricity for mining, oxygen supply, electrode production and finishing is metered separately. Thermal chemistry and atmospheric nitrogen are simplified.

Graphite electrode manufacturing converts 20 tonnes graphite into 20 tonnes electrodes daily using 40 MWh. The EAF consumes electrodes as physical goods; this use of graphite is distinct from the removed graphite-to-pig-iron shortcut. Binder chemistry and electrode-production losses remain simplified.

## Finishing and physical scrap

Steel casting and rolling consume 1,000 tonnes crude steel and 100 MWh to produce 924.654 tonnes finished `steel` and 75.346 tonnes `steel_scrap` daily. The 7.5346% mill-return fraction is calibrated to about 140 Mt/year at the contemporary steel target, within the supplied 130–150 Mt/year home-scrap reference. Scrap cannot appear without consuming actual crude steel and funded operating resources. Primary-route benchmarks apply before this finishing step.

Ship dismantling now maps recovered steel hardware to scrap through immutable `recoveredMaterialIds` in the hull application's retirement capability. Generic recovery applies that mapping to frame, armor and components, retaining condition and recovery fractions. Cargo, supplies and fuels retain their existing commodity identities. Catalog validation rejects mappings that change elemental composition. Captured retirement rules retain the mapping through current-format serialization.

Recovered goods enter a local market through the existing finite-storage, priced and funded salvage sale. Cargo or scrap elsewhere does not become local factory inventory without transport. No opening scrap or standing daily scrap grant was added. Both BOF and EAF require actual available scrap; finishing offcuts alone cannot supply their full benchmark demand. A new-world startup therefore still needs explicit physical scrap provisioning, existing assets to dismantle or a future separately defined scrap-free starting route.

## Conservation and remaining limits

Every represented element is conserved across the new and adjusted recipes. The fixed catalog ore contains 70% iron; matching whole-route average inputs with that proxy leaves substantial iron-bearing process loss. This is retained as `iron_oxide_dust`, not silently deleted. Dust yields are conservation closures rather than measured plant-loss estimates. Slag is a simplified lime-rich residue; trace impurities and individual volatile species remain unmodeled. Coke, coal and aggregate gas compositions are also simplified.

Crude steel and scrap retain the existing commodity's 98% iron and 2% carbon composition. This preserves downstream balances but does not represent a normal low-carbon grade. Grade-specific chemistry, gas-energy recovery, dust reprocessing, scrap sorting and alternate DRI routes remain future application work.

Blast furnaces and coal-based DRI require an atmosphere through the existing generic source check. It does not resolve atmospheric oxygen concentration or pressure. Purchased oxygen retains its water-electrolysis supply path; industrial oxygen calibration and air separation remain future work. Coal and limestone mines require finite discovered local deposits.

The Contemporary industry Terran homeworld now uses a data-defined opening district with the BF-BOF suppliers, finishing, pure-iron refining, additional power and fuel, local deposits and finite startup scrap. See [Opening steel industry](OpeningSteelIndustry.md). Other eras, empires and most unrelated opening factories retain the legacy seeder. Existing development saves are not migrated. Neither rated setup capacity nor catalog reachability establishes a balanced campaign or unlimited scrap supply.

## Focused verification

One Maven invocation ran seven checks in `IntegratedSteelRouteTest`, `SteelRouteBenchmarkTest`, `MetalIndustrialScaleTest`, `MiningIndustrialScaleTest` and `ShipScrapRecoveryTest`. They passed with no failures or errors. Coverage includes both benchmark totals, elemental conservation for ten route applications, all ten sizes, affected construction and expansion bills, finite deposits, paid local scrap recovery, unchanged cargo identity and immutable retirement-rule serialization. Standalone executions consume supplied inputs through BF-BOF and DRI-EAF to crude steel and physical finishing, retain residues and reject missing scrap or insufficient electricity. No full suite or long simulation was run. Historical fixtures and coverage counts outside this scope were not broadly updated.

The assay extension was checked separately by `IronSteelAssayTest`: one focused check passed in 0.557 seconds. It verifies all six reference recipes, all represented elements at 45%, 70% and 85% ore iron, both steelmaking routes, contaminated scrap, finishing and pure-iron residues, conforming product grades, scaled consumables, iron-content pricing and actual paid production limited to 25% by available oxygen. It also checks that the reference copper flotation path remains unchanged. The same check was rerun after correcting generated 100% routing roundoff and a missing research prerequisite in its fixture; no broader suite or long simulation was run.
