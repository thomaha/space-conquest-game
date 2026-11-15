# Zirconium and hafnium

## Heavy-sands feed and beneficiation

The application-defined chain starts with finite local `heavy_sands` deposits. Its 100% elemental reference assay represents a blend of 40% rutile concentrate, 30% zircon, 20% ilmenite and 10% quartz gangue. Each tonne contains 291.104 kg Ti, 147.827 kg Zr, 2.957 kg Hf, 94.121 kg Fe, 91.511 kg Si and 372.480 kg O. The zircon fraction uses a 50:1 zirconium-to-hafnium mass ratio.

`heavy_sands_mining` extracts a finite deposit batch. `heavy_sands_beneficiation` processes one million kilograms into 400,000 kg rutile concentrate, 300,000 kg zircon concentrate, 200,000 kg ilmenite concentrate and 100,000 kg quartz gangue. The feed assay and product assays reconcile without adding oxygen or discarding elemental mass. Rutile and ilmenite continue to existing titanium applications; the zircon fraction enters the chain below.

## Chlorination and metal reduction

| Application | Inputs per reference batch | Products per reference batch | Electricity |
| --- | --- | --- | ---: |
| `zircon_chlorination` | 300,000 kg zircon concentrate, 461,919 kg chlorine and 77,779 kg carbon | 377,612 kg zirconium tetrachloride, 5,305 kg hafnium tetrachloride, 275,297 kg silicon tetrachloride and 181,483 kg carbon monoxide | 610 MWh |
| `zirconium_hafnium_reduction` | 377,612 kg zirconium tetrachloride, 5,305 kg hafnium tetrachloride, 79,577 kg magnesium and 1,000 kg argon | 147,827 kg zirconium, 2,957 kg hafnium, 310,602 kg magnesium chloride, 1,109 kg recovered magnesium, 950 kg recovered argon and 50 kg argon residue | 300 MWh |

The chlorination recipe accounts for oxygen from zircon as carbon monoxide and separates the silicon as silicon tetrachloride. Reduction retains hafnium as a salable co-product and routes chloride to magnesium chloride. Excess magnesium and argon are explicit recovered outputs. The recipe stages preserve elemental mass within the reference assays.

The references are game-scale industrial recipes, not plant engineering designs. They do not model moisture control, separate impurity rejection, fluoride-free zircon cracking options, nuclear-grade zirconium specifications or zirconium alloy manufacture. The USGS identifies zircon as the principal source of zirconium and hafnium and describes their close association; see the [USGS zirconium and hafnium overview](https://www.usgs.gov/centers/national-minerals-information-center/zirconium-and-hafnium-statistics-and-information).

## Scrap recovery

Zirconium fabrication scrap is sorted and remelted into reusable zirconium feed. The [IAEA metallurgy reference](https://www-pub.iaea.org/MTCD/Publications/PDF/PUB1943/Vol1/Pub1943-Vol1-Web.pdf) distinguishes contaminated light machining scrap from cleaner massive scrap and reports useful-product yields of roughly 60–75%. The game currently applies a provisional 70% recovery from retired refined zirconium stock into clean `zirconium_scrap`; `zirconium_scrap_remelting` returns the scrap to refined zirconium and retains its declared process residue. This is a bulk recovery abstraction, not a claim that every zirconium alloy or contaminated scrap lot can be remelted without sorting or assay control.
