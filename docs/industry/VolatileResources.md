# Volatile resources

## Local deposits and downstream demand

Four finite natural resources now have researchable extraction applications: ammonia ice, carbon-dioxide ice, carbon-monoxide ice and helium gas. The current Solar System body data already assigns these resources to cold bodies and gas giants. New-game geology turns those listed body resources into finite local deposits; mines consume the local deposits and factories buy local market stock.

The [NASA solar-system ice catalog](https://science.gsfc.nasa.gov/691/cosmicice/sol-sys.html) lists ammonia-bearing ice in outer-system bodies and carbon monoxide, carbon dioxide and ammonia among observed outer-system ices. NASA also documents seasonal and buried carbon-dioxide ice on Mars. The model treats each named ice as a reference feedstock, not a complete local mineral phase or purity assay.

## Extraction and processing recipes

| Application | Reference batch | Output | Electricity |
| --- | --- | --- | ---: |
| `ammonia_ice_mining` | 500 t finite deposit | 500 t ammonia ice | 50 MWh |
| `ammonia_ice_sublimation` | 500 t ammonia ice | 500 t `industrial_ammonia` | 25 MWh |
| `carbon_dioxide_ice_mining` | 500 t finite deposit | 500 t carbon-dioxide ice | 50 MWh |
| `carbon_dioxide_ice_sublimation` | 500 t carbon-dioxide ice | 500 t `carbon_dioxide_gas` | 25 MWh |
| `carbon_monoxide_ice_mining` | 500 t finite deposit | 500 t carbon-monoxide ice | 50 MWh |
| `carbon_monoxide_ice_sublimation` | 500 t carbon-monoxide ice | 500 t `carbon_monoxide_gas` | 25 MWh |
| `helium_gas_extraction` | 500 t finite deposit | 500 t isotopic helium gas | 50 MWh |
| `helium_gas_liquefaction` | 1 t helium gas | 1 t liquid helium | 20 MWh |
| `helium_3_isotope_separation` | 1,000 t helium gas | 125 kg He-3 and 999.875 t He-4 gas | 120 MWh |

Each mining process requires industrial production and electricity. Each ice processor additionally requires research into its matching mine. Helium isotope separation requires the helium-gas extraction application. Helium-3 remains available through the existing local regolith-extraction application as a separate route.

The ammonia-ice reference assay matches the existing industrial-ammonia composition. Carbon-monoxide ice now uses the exact C/O mass ratio for CO so sublimation conserves its elements. Helium gas uses a provisional 0.0125% He-3 mass fraction; Galileo measured a Jupiter atmospheric He-3/He-4 number ratio of `(1.66 ± 0.05) × 10⁻⁴`, which corresponds to roughly that mass fraction. The helium separator routes trace He-3 to the existing fusion-fuel commodity and returns the rest as He-4 gas. The [Galileo Probe measurement](https://ntrs.nasa.gov/citations/20040173217) anchors the isotope ratio; actual bodies and helium reservoirs can differ.

All recipes preserve their declared elemental or isotopic mass. Production and installed factory equipment are provisional game quantities. Atmospheric collection pressure, cryogenic energy, deposit grades, extraction equipment lifetime and gas purification are not simulated in detail.

## Existing consumers

- `industrial_ammonia` can feed nitric-acid, boron-nitride, APT, sodium-cyanide and other chemical production.
- `carbon_dioxide_gas` feeds hydroponic arrays and automated biosphere farms. It is also a coproduct of many industrial processes.
- `carbon_monoxide_gas` feeds methanol synthesis and remains a valuable coproduct in several metallurgical routes.
- Liquid helium is included in a conditional health-sector basket for superconducting medical imaging equipment. The supplement activates after electronics, computer and superconductor technologies are researched and machinery is installed locally. Its retirement follows the health sector's pooled 15-year service life and represents eventual cryogen replacement and loss from equipment stock; it does not represent every scanner or magnet design.
- He-3 feeds `fuel_fusion_pellets`, which existing fusion power plants consume through the fusion-fuel market.

The National Institutes of Health notes that liquid helium is used to cool superconducting magnets and describes helium recovery, liquefaction and return to service in its [cryogen safety guide](https://ors.nih.gov/sr/dohs/Documents/chemical-safety-guide.pdf) and [helium reclamation paper](https://orf.od.nih.gov/TechnicalResources/Bioenvironmental/Documents/Helium%20Reclamation%20System-%20White%20Paper-2._508.pdf). Some modern MRI designs reduce or contain their helium charge; the game uses a conventional replenished cryogen route as an aggregate reference.

No industry-specific execution branch was introduced. Facilities operate automatically and only buy material available at their own body's market.
