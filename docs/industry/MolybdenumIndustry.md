# Molybdenum oxide, metal and copper co-production

## Scope and reference basis

Molybdenum now has bulk ore extraction, differential copper/molybdenite flotation, oxide roasting, actual-feed rhenium capture, ammonia purification, hydrogen reduction, direct oxide-to-steel alloying and finite segregated recycling. Eight applications are added and two are recalibrated: `molybdenum_ore_mining` and `molybdenum_refining`. The old direct sulfide-to-metal/sulfur shortcut is removed. Named processes, inputs, equipment and construction remain application data; no molybdenum-specific Java execution branch is added.

The [International Molybdenum Association process overview](https://www.imoa.info/molybdenum-media-centre/facts-and-figures.php) distinguishes concentrate roasting to technical oxide from two-stage hydrogen reduction to metal powder. Its [metallurgical process study](https://www.imoa.info/download_files/HSE/LCI/IMOA_LCI_SUMMARY_Report_2024-MoMetallurgicalProducts-_FINAL-19Nov24.pdf) describes technical oxide as a final product or an intermediate for further processing and identifies sulfuric-acid recovery from roasting gases. The [USGS rhenium report](https://pubs.usgs.gov/myb/vol1/2019/myb1-2019-rhenium.pdf) describes rhenium oxidation and volatilization with roaster gases. These support route distinctions rather than certifying the user's provisional batch quantities or the selected game calibration.

No fixed global byproduct/primary-production percentage is imposed. Geological data declares copper-bearing and copper/rhenium-free primary assays, and production follows the elements actually present.

## Bulk ore and flotation

The existing `molybdenum_ore` material is changed from a nearly pure 60%-Mo sulfide into bulk reference rock: **0.12% Mo, 0.8% Cu, 1% Fe, 1% S, 40% Si, 1 ppm Re and 57.0799% O**. A **100,000 t** batch therefore contains **120 t Mo, 800 t Cu and 100 kg Re** before recovery. The declared primary assay retains 0.12% Mo but has no Cu or Re, replacing their mass with oxygen-bearing gangue.

`molybdenum_ore_mining` supplies **500 t actual ore per reference day** using **20 MWh**, with finite discovered local deposits. The same application can extract either assay; it is not a second unpurchased source of copper or rhenium.

| Flotation input | Reference quantity |
| --- | ---: |
| Bulk ore | 100,000 t |
| Kerosene-equivalent collector | 20 t |
| Industrial frother | 7.5 t |
| Existing process lime, CaO equivalent | 75 t |
| Purchased process-water makeup | 1,000 t |
| Electricity | 2,000 MWh |

`molybdenite_flotation` produces **180 t molybdenite concentrate**, **2,400 t copper concentrate** and **98,522.5 t retained wet tailings** from the copper-bearing reference. Molybdenite concentrate contains **108 t Mo, 71.8 t S, 100 kg Re and 100 kg O**. Copper concentrate matches the existing 30%-Cu reference, containing **720 t Cu**, and can feed the existing paid copper-smelting/refining chain. It is not already refined copper.

Collectors, frother, lime and water remain in the physical balance. Consequently the wet tailings do not equal ore mass minus molybdenite concentrate alone; both copper co-product and purchased process inputs matter. Ore-to-concentrate Mo recovery is 90% and copper recovery is 90% at the reference. Lean/rich assays preserve their actual concentrate composition rather than being upgraded to a fixed grade. Mineral liberation, moisture and phase suitability remain uncalibrated.

The frother has its own supplier: **10 t hydrocarbons plus 1 t oxygen** yield **10 t industrial frother and 1 t retained residue**, using **20 MWh**. It is a conserved synthetic frother proxy, not a certified pine-oil formulation. Collector uses the existing kerosene producer, and lime uses the existing CaO supplier from the magnesium chain. The 1,000 t purchased water is a provisional makeup allowance; an internal circulation volume and water-treatment loop are not modeled.

## Roasting, sulfur and rhenium

`molybdenite_roasting` consumes **180 t reference concentrate and 130 t oxygen**, using **100 MWh**, and produces:

- **157.5 t technical MoO3 equivalent**, containing **105 t Mo**.
- **143.6 t captured SO2**, containing the concentrate's **71.8 t sulfur**.
- **117.097 kg captured Re2O7-equivalent dust**, containing **90 kg Re**.
- **8.783 t retained residue**, including remaining Mo, Re and oxygen.

The supplied 65–70 t SO2 undercounts the oxygen added to sulfide sulfur: SO2 is half sulfur by this reference. The model therefore retains about 144 t gas instead. Similarly 170 t concentrate at 54% Mo contains only 91.8 t Mo, and even 60% contains just 102 t before losses. The selected 180 t/60% reference allows physical roasting, purification and metal-recovery losses.

SO2 is a physical stock available to the **existing** `sulfuric_acid_production` application. At its reference conversion, this gas could supply approximately **219.888 t sulfuric acid** with additional purchased oxygen, water, electricity, workers and sufficient plant capacity. It is not converted to free acid inside the roaster or credited as an automatic sale.

Rhenium output depends on actual Re in the feed. Copper-free primary ore does not create copper concentrate; Re-free concentrate does not create rhenium dust. The dust is an intermediate rather than refined rhenium metal. Scrubbing chemistry, perrhenate purification, rhenium-metal reduction, specialized downstream consumers and trace-product pricing remain separate work.

The technical oxide uses a conserved MoO3-equivalent composition, not a guarantee of commercial impurity specifications. Roaster heat recovery and detailed sulfur abatement are not separately modeled. Captured products and retained residue do not establish profitable or complete environmental treatment.

## Technical oxide for steel

`molybdenum_steelmaking` purchases **98 t existing steel, 3 t technical oxide and 0.75 t coke**, producing **100 t molybdenum alloy steel** plus **1.75 t CO**, using **80 MWh**. The oxide contributes **2 t Mo**; the alloy retains 98% of the base steel reference and 2% Mo. Purchased carbon accounts for oxygen removal rather than silently adding pure metal to steel.

This gives technical oxide a physical steelmaking consumer without requiring electronics-grade pure-metal production first. Existing nickel-chromium superalloy manufacture separately consumes refined molybdenum through its unchanged physical input bill. Ferromolybdenum production, individual steel specifications and certified high-temperature properties remain further content/calibration work.

## Pure metal powder

| Application | Inputs | Products | Electricity |
| --- | --- | --- | ---: |
| `industrial_ammonia_synthesis` | 41.176 t nitrogen and 8.824 t hydrogen | 50 t ammonia | 100 MWh |
| `molybdic_oxide_purification` | 157.5 t technical oxide and 50 t ammonia | 153 t purified oxide and 54.5 t retained liquor/residue | 300 MWh |
| `molybdenum_refining` | 153 t purified oxide and 6.5 t hydrogen | 100 t refined Mo, 2 t pure-Mo-equivalent scrap, 57.375 t process condensate and 0.125 t recovered hydrogen | 1,100 MWh |

Purification carries **102 t Mo** into the reduction circuit; the remaining 3 t Mo and all ammonia remain in retained purification residue. Reduction consumes **6.375 t net hydrogen**, forming water from the oxide oxygen. The unused 0.125 t hydrogen is a physical returned product. Process condensate uses a separate molecular-water commodity and is not delivered as potable purified water.

The selected **1,400 MWh** covers purification and hydrogen reduction only. It does not cover excavating and concentrating 100,000 t rock, roasting, upstream hydrogen/ammonia production or transportation. Flotation alone adds 2,000 MWh, and mining at the current 500 t/20 MWh baseline adds 4,000 MWh for the full ore reference. These boundaries prevent presenting 1,400 MWh as the full primary supply-chain requirement.

Ammonia has a paid synthesis source, but pressure vessels, synthesis catalysts, internal ammonia recovery, hydrogen pressure/circulation inventories, separate reduction-furnace stages and heat efficiencies remain unresolved. The 6.5 t hydrogen bill is the gross chemical charge for this reference, not a claim about total circulating gas volume. The pure-Mo product is a metal/powder equivalent used by current consumers; it does not confer powder-size, purity or electronics qualification.

## Finite demand and recycling

Infrastructure purchases molybdenum alloy steel and a small direct refined-Mo allowance through the existing paid public-material mechanism. Finite retirement returns 85% of the alloy as matching steel scrap and 80% of pure Mo as matching metal scrap; uncollected elements remain in public waste custody. Reduction's 2 t scrap output also provides a finite industrial recovery stream.

| Application | Input | Products | Electricity |
| --- | --- | --- | ---: |
| `molybdenum_scrap_remelting` | 105 t sorted pure-Mo-equivalent scrap | 100 t Mo and 5 t retained residue | 250 MWh |
| `molybdenum_steel_remelting` | 105 t matching alloy scrap | 100 t matching alloy and 5 t retained alloy residue | 80 MWh |

These are provisional recovery allowances rather than universal energy-saving guarantees. Missing scrap stops production. Pure-metal recovery rejects an incompatible assayed steel feed, and alloy remelting preserves the alloy rather than turning its contained Mo into pure metal. Collection, powder oxidation, melt atmospheres, mixed-scrap sorting and specific manufacturing scrap grades remain additional work.

## Capital, resources and verification

All ten new/recalibrated applications declare 1,000 size-one workers, construction materials/work and installed machinery. Machine-tool equivalents range from 5,000 t for frother supply to 40,000 t for differential flotation. Shared sizes 1 to 10 scale materials, equipment, construction work and capacity with `1.9^(size - 1)`. These are provisional equipment equivalents rather than individually specified flotation cells, roasters and reduction furnaces. Molybdenum production capital does not require the Mo it must bootstrap.

The Sol scenario declares finite undiscovered molybdenum ore on Earth; shared geological data can choose copper-bearing or copper/rhenium-free primary assays. No fixed 60/40 global distribution is encoded. Opening industrial districts, deposit-grade calibration, operating-reserve caps, prices and sustained profitability remain outstanding. The changed bulk-ore definition is current development data, without old-save migration.

`MolybdenumIndustryTest` passed three focused checks across all ten affected applications and the reused acid plant. Checks cover catalog validity, paid output, element conservation, copper co-products, actual lean/rich and primary feed, conditional rhenium capture, sulfur-to-acid conversion, physical hydrogen/ammonia requirements, separate oxide/metal consumers, finite deposits and scrap, alloy identity and size-scaled capital. No full suite or long economic simulation was run. Tungsten now has a separate [APT/powder/carbide chain](TungstenIndustry.md); lithium now has a separate [chemical production and recovery chain](LithiumIndustry.md); see [Remaining factory work](FactoryRemainingWork.md).
