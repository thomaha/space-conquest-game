# Vanadium industry

## Scope

The initial data path mines vanadium-bearing magnetite, recovers vanadium pentoxide from the ore and reduces that oxide to vanadium metal. A follow-on path uses that metal to make Ti-6Al-4V titanium alloy and finished armor plate. These routes are data-defined by the `vanadium_metallurgy` technology and its applications.

USGS describes titaniferous magnetite as a principal vanadium source and reports common grades of about 0.2–1% V2O5. The reference ore uses 0.5% V2O5-equivalent vanadium, with lower and higher deposit assays so the ore lot controls oxide output. USGS describes both direct salt-roast and leach recovery from ore and recovery from vanadium-rich slag made during ironmaking. This first route uses direct ore recovery; the slag route is a separate future coproduct chain ([USGS, *Geology and resources of vanadium deposits*](https://pubs.usgs.gov/pp/0926b/report.pdf)).

## Production path

1. `vanadium_magnetite_mining` extracts local vanadium-bearing magnetite.
2. `vanadium_oxide_recovery` models salt roasting, leaching and precipitation as one factory process. It routes 85% of the feed assay's vanadium and the matching oxygen into V2O5. The iron-, silica- and oxygen-rich tailings retain unextracted vanadium. The 85% recovery, work and energy costs are provisional game assumptions, not measured plant values.
3. `vanadium_pentoxide_aluminothermic_reduction` reduces V2O5 with aluminum to produce vanadium metal and alumina. A one-percent oxide return models incomplete conversion and remains available as recyclable feed. Aluminum demand scales with the actual vanadium pentoxide assay, and excess aluminum is returned to inventory.

The reduction products follow the balanced reaction `3 V2O5 + 10 Al -> 6 V + 5 Al2O3`. Actual factory batches use elemental mass routing so a changed oxide assay changes recovered metal and reagent quantities.

## Ti-6Al-4V alloy and plate

The alloying application blends 945 kg of refined titanium, 63 kg of aluminum and 42 kg of vanadium into 1,000 kg of nominal 90/6/4 alloy. The additional 50 kg is clean segregated scrap from the simplified forming allowance. The catalog uses 4.43 g/cm³ density and a provisional strength value of 100, inherited by grade-one armor plate from the alloy stock; neither value is a calibrated ballistic specification.

Armor plate forming consumes 1,050 kg of alloy stock and yields 1,000 kg of plate plus 50 kg of composition-matched clean scrap. The separate recycling application recovers 950 kg of alloy from 1,000 kg of clean chips or offcuts and routes the remaining 50 kg to a composition-matched residue. These yields are provisional game assumptions. The route intentionally accepts only clean sorted scrap: oxidation and foreign tool contamination can lower real titanium scrap quality and are not modeled yet. Ti-6Al-4V plate is one available armor material; its strength and mass are compared against other plate products by the ship designer.

The alloy composition is a nominal mass-balance abstraction for Ti-6Al-4V and the process bills are not intended as a complete industrial plant design. Published studies establish wrought Ti-6Al-4V plate and examine its ballistic behavior, while NASA materials references provide alloy properties; they do not validate this game's plate strength rating or recovery yield ([Ti-6Al-4V plate ballistic study](https://journals.sagepub.com/doi/10.1080/02670836.2023.2229175); [NASA materials handbook](https://standards.nasa.gov/sites/default/files/standards/NASA/Baseline-w/CHANGE-1/1/nasa-hdbk-6025_w_change_1.pdf)). Research on Ti-6Al-4V chip recycling highlights the need to sort and control contamination before returning scrap to high-grade stock ([PNNL friction-based recycling evaluation](https://www.pnnl.gov/publications/friction-based-recycling-evaluation-friction-extrusion-fabricating-ti-6al-4v-wire); [titanium machining-scrap review](https://www.sciencedirect.com/science/article/pii/S0007850624000647)).

## Recovery and recycling gaps

Vanadium retained in steel scrap is normally recovered by remelting that scrap into new steel, while secondary vanadium can also come from slag, petroleum residues, coal ash and spent catalysts. The game currently has a primary ore-to-metal path. It does not yet define separate vanadium-bearing steel-scrap, slag or spent-catalyst recovery applications. Scrap produced from future titanium-vanadium alloy forming should preserve its complete alloy assay and return through a dedicated remelting route rather than be treated as pure vanadium scrap ([USGS, *Flow studies for recycling metal commodities in the United States*](https://pubs.usgs.gov/circ/circ1196-S/pdf/FINAL4WEB_CIRC1196-S_Ver1_1.pdf); [USGS, *Ferroalloys 2019*](https://pubs.usgs.gov/myb/vol1/2019/myb1-2019-ferroalloys.pdf)).
