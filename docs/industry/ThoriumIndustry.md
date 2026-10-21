# Thorium co-recovery and oxide preparation

Implemented reference scope on 19 October 2026: eight new applications and two replacements remove the direct bulk-ore-to-usable-thorium shortcut. Monazite concentration, acid and alkaline co-recovery, phosphate recovery, rare-earth finishing, existing sludge recovery and oxide preparation have separate physical stages. Existing engine execution remains generic and factories operate automatically from local stocks.

## Product basis and corrections

Using rounded masses Th = 232 and O = 16, **100 t contained Th corresponds to 113.793 t ThO2**. This is an oxide mass conversion rather than a guarantee of analytical purity or usable reactor fuel. At 8% ThO2, 1,400 t concentrate contains only 98.424 t Th before any recovery loss, so that feed cannot yield 100 t Th. The game uses an explicitly richer 10% ThO2-equivalent concentrate and retains process losses.

The [IAEA mineral-resource presentation](https://conferences.iaea.org/event/44/contributions/7797/) identifies monazite as a source from which thorium can be recovered as a byproduct. Monazite is not exclusively a heavy-rare-earth feed. Rare-earth elements, oxides and solution intermediates have different masses and cannot be used interchangeably when reporting a co-product yield.

The [IAEA thorium fuel-cycle review](https://www-pub.iaea.org/mtcd/publications/pdf/te_1450_web.pdf) distinguishes fertile thorium from fissile fuel and discusses the need for a fissile component in thorium-based systems. Avoiding enrichment of thorium does not make all recovered thorium immediately active fuel, guarantee complete utilization or establish a universal advantage over a uranium fuel cycle. The simulation does not model breeding, isotope separation, seed design or fissile-material recovery.

Acid cracking changes phosphate chemistry rather than destroying phosphorus atoms. In the acid route phosphorus remains in tracked cake and residue. In the alkaline route a portion becomes a separate recovered phosphate product. Neither a chemical formula nor elemental separation certifies nuclear-grade purity or absence of problematic radionuclides.

## Finite ore and concentration

The retained `thorium_ore` ID now describes **bulk monazite-bearing mineral ore**, not a pure thorium mineral or concentrate. Its reference is 2% of the new monazite-concentrate mixture dispersed in a silica-rich host. The concentrate contains 10% ThO2 equivalent, 50% rare-earth elements, phosphorus, oxygen and trace uranium.

`thorium_ore_mining` co-extracts 80,000 t from a finite discovered local deposit at 300 MWh. `monazite_concentration` uses that ore, 30,000 t water and 25 t collector at 400 MWh to produce 1,400 t concentrate, 27,000 t collected water and 81,625 t retained wet tailings/reagent material. This is one provisional mineral-sands reference rather than a universal geological grade or mining intensity. Concentrate lots retain their actual assays.

Earth has an undiscovered finite deposit. No remote deposit or inventory counts as local feed without transport. The historical application ID is retained for catalog references but its name, bill and function now describe co-extraction.

## Acid and alkaline co-products

All quantities below are tonnes per size-one reference batch. Water is a collected process intermediate rather than certified clean discharge.

| Application | Purchased feed | Products | Electricity |
| --- | --- | --- | ---: |
| `monazite_acid_co_recovery` | 1,400 concentrate, 2,200 sulfuric acid, 150 hydrated lime and 12,000 water | 150 crude thorium cake, 1,374.982 mixed rare-earth sulfates, 11,400 collected water and 2,825.018 residue | 350 MWh |
| `monazite_alkali_co_recovery` | 1,400 concentrate, 1,500 caustic soda, 800 HCl reference and 12,000 water | 150 crude cake, 916.452 mixed rare-earth hydroxides, 400 trisodium phosphate, 11,400 collected water and 2,833.548 residue | 350 MWh |
| `monazite_hydroxide_sulfation` | 916.452 mixed hydroxides and 750 sulfuric acid | 1,374.982 mixed sulfates and 291.470 residue | 100 MWh |

Either co-recovery route transfers **120 t Th into the reference crude cake and 665 t rare-earth elements into a mixed intermediate**. The concentrate originally contains about 123.030 t Th and 700 t rare-earth elements; the balance remains in residue. Acid-route phosphate remains physically tracked. The 400 t anhydrous Na3PO4-equivalent alkaline co-product contains 75.610 t P and paid sodium from caustic soda. Dedicated detergent and water-treatment demand is not yet configured for this product.

Both routes supply the existing `rare_earth_solvent_separation` application through its mixed-sulfate feed. The alkaline hydroxide intermediate requires the separate paid sulfation step rather than receiving sulfur for free. Separated oxide and metal yields are governed by the existing downstream applications, not by calling all 665 t recovered elements finished metal.

Crude cakes retain their actual elemental assays. A cleaner feed does not need uranium contamination to produce a thorium-bearing cake. Lean thorium feed reduces recovered thorium while available rare earths can still enter their own co-product stream.

## Purification, solvents and water

`industrial_nitric_acid_synthesis` consumes 170 t existing industrial ammonia and 640 t oxygen to yield 630 t nitric-acid reference and 180 t condensate at 150 MWh. It is an aggregate conserved process rather than a catalyst, concentration or operating-condition model.

`thorium_refining` now purchases 150 t crude cake, 500 t nitric acid, 5 t existing organophosphorus reagent, 10 t hydrocarbon carrier and 200 t water. At 250 MWh it produces **113.793 t thorium dioxide containing 100 t Th**, 150 t collected water and 601.207 t retained residue. The reference residue retains 20 t Th and the cake's 0.15 t uranium. Actual impurity content follows incoming lots.

The existing P507-type reagent is an aggregate separation-medium proxy, not TBP with a different name or a qualified nuclear separation system. The size-one installed bill includes 120 t extractant and 300 t carrier. Ongoing 5 t reagent and 10 t carrier losses are separate paid inputs retained in residue. Installed inventory is not consumed anew on every batch. Detailed solvent stages, oxalate precipitation, heat, impurity limits and nuclear-grade certification remain outside the model.

Collected water uses the existing `rare_earth_process_water` commodity and paid `rare_earth_process_water_recovery` application. Recovery has losses and retained residue. No output label certifies environmental release or permanent containment.

## Recovery from existing retained sludge

The existing rare-earth chain already produces real assayed sludge. Two optional processing applications now accept it:

- `thorium_rare_earth_sludge_recovery`: 250 t rare-earth sludge, 500 t nitric acid and 200 t water yield 150 t crude cake, 150 t collected water and 650 t residue at 200 MWh.
- `thorium_yttrium_sludge_recovery`: 600 t yttrium-route sludge with the same acid and water allowances yields 150 t crude cake, 150 t collected water and 1,000 t residue at 200 MWh.

These reference batches require accumulated physical sludge and cannot generate thorium without a thorium-bearing feed. A single existing 5 t rare-earth sludge receipt supports only a partial batch recovering 2.4 t Th in crude cake. Uranium, unrecovered thorium and other elements remain tracked in products or residue; no recovered stream is assumed harmless.

## Fuel service and application ownership

`thorium_fuel_preparation` consumes 113.793 t oxide and 250 MWh to provide 100 t `refined_thorium` bookkeeping stock plus 13.793 t retained oxygen-bearing material. The stock is now named **Prepared thorium fuel (game abstraction)**. This preserves existing ship-consumer integration while explicitly abstracting fuel preparation and reactor compatibility. It does not imply that pure ThO2 independently sustains fission. The existing grid uranium-fuel definition remains uranium-only. A separate `thorium_power_app` now provides a research-gated thorium-compatible grid application.

The opening supplier map follows abstract thorium fuel through oxide, crude cake, monazite concentrate and finite co-extraction, with a paid nitric-acid supplier. Optional alkaline and sludge recovery routes are not forced into every opening district. Opening profitability and reactor consumption rates have not been recalibrated.

Each of the ten applications owns its size-one materials, typed machinery, research prerequisites, work and energy. Shared sizing applies `1.9^(size - 1)` to capacity, equipment, construction materials and work for sizes 1 to 10. No named factory branch, manual order screen or engine state mutation was added.

## Verification and remaining work

Four focused `ThoriumIndustryTest` checks cover catalog validation, every reference receipt, elemental conservation, paid power and materials, capital scaling, both co-product routes into existing rare-earth finishing, real cake-to-oxide-to-fuel transfer, lean and uranium-free feed, finite extraction and limited recovery from existing sludge. No full suite or long simulation was run. Earlier broader regression failures remain unresolved.

Historical radioactive-mining and nuclear-fuel reports describe the superseded thorium shortcut. Their old campaigns have not been rerun for these new balances. Detailed mineral chemistry, thermal calibration, radiological custody, waste-storage limits, dedicated phosphate-product demand and reactor engineering remain future work.

## Research progression and starting availability

The Contemporary start intentionally does not know thorium fuel preparation or thorium-compatible power systems. Starting assets no longer include a thorium refinery and the starting market no longer receives prepared thorium fuel. Raw monazite/thorium-bearing resources and basic extraction can still exist without unlocking proper fuel use. No research prerequisites were weakened to make advanced thorium processing available at game start.

The reachable application path is monazite concentration and co-recovery, thorium oxide purification, abstract thorium fuel preparation and finally **Thorium fuel power systems** (`thorium_power_app`). Supporting chemical applications must also be researched. The final power application requires both `nuclear_power_app` and `thorium_fuel_preparation`; it has its own 2,000-point application/generation research cost, construction requirements and machinery bill.

The new plant consumes local `refined_thorium` through the generic paid generator system. Its provisional size-one reference copies the existing 10 MW fission rating and 10 kg/day fuel bookkeeping rate rather than claiming a physical thorium fuel-cycle efficiency. Basic uranium generation remains unchanged. Missing plant research or local thorium fuel prevents power generation. This is a separate game capability, not a real reactor design or fissile-material production model. Ship research and captured compatibility are implemented across electrical and thermal-drive use, paid local refuelling, transfer, planning and UI choices. Sixteen focused progression and integration checks pass. See the [research/startup review](../research/IndustryStartupReview.md).

`ThoriumResearchProgressionTest` checks opening assets and fuel stock directly, traverses actual prerequisite research calls from Contemporary starting knowledge and verifies paid grid generation only after the final application is researched. The later research/startup review resolves the rare-earth prerequisite mismatch while retaining a separate opening working-capital failure. No long campaign was run.
The focused progression and industry run passed seven checks (three progression checks and four processing checks). No full suite or long campaign was run.
