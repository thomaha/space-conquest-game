# Sodium metal and chlorine recovery

Implemented reference scope on 19 October 2026: seven new applications and replacement of the nitrate-to-sodium shortcut. Prepared dry salt, blanket gas, Downs electrolysis, spent-bath recovery, chlorine liquefaction and sodium cooling equipment have separate application-owned process bills. Existing halite extraction, calcium-chloride preparation, chloralkali chemistry and HCl synthesis are reused. Shared execution is unchanged.

## Reference basis and corrections

The [EPA inorganic-chemical process document](https://nepis.epa.gov/Exe/ZyPURL.cgi?Dockey=91022TYE.TXT) identifies Downs-cell sodium manufacture. Its [chloralkali emissions report](https://nepis.epa.gov/Exe/ZyPURL.cgi?Dockey=9100JLN0.TXT) describes molten-salt cells and product separation. The game distinguishes this dry metal route from aqueous chloralkali, which produces caustic soda, hydrogen and chlorine rather than sodium metal.

Using the existing rounded atomic masses Na = 23 and Cl = 35.5, **254.348 t NaCl supplies 100 t Na and 154.348 t Cl2** at ideal conversion. The reference cell purchases 260 t prepared salt and retains its unconverted portion. Calcium-chloride bath makeup, graphite wear and gas losses are additional physical inputs; the complete process cannot have zero residue if those inputs are consumed.

The [RSC sodium data](https://periodic-table.rsc.org/element/11/Sodium) gives a melting point near 98°C and boiling point near 883°C. Pure NaCl melting near 801°C is below sodium's normal boiling point, though high temperature and evaporation still matter. The bath additive lowers the required operating temperature; a specific 580°C eutectic is not certified by a mass allowance alone.

The existing sodium density reference is about 0.97 t/m³. Thus 100 t requires roughly **103 m³ of sodium alone** near that density, with larger requirements at other temperatures and additional headspace. A 30 m³ tank cannot contain the entire batch. The simulation currently constrains mass storage rather than tank geometry or liquid level. Annual global capacity and a fixed share per batch are not simulated.

## Paid feed and gas preparation

| Application | Feed | Products | Electricity |
| --- | --- | --- | ---: |
| Existing `rock_salt_mining` | Finite discovered local halite | Existing 17.55 t reference salt batch | Existing application bill |
| `sodium_salt_preparation` | 270 t rock salt and 500 t water | 260 t prepared dry NaCl, 495 t process water and 15 t retained residue | 40 MWh |
| `sodium_process_water_recovery` | 495 t process water | 490.05 t purified-water reference and 4.95 t residue | 10 MWh |
| `nitrogen_blanket_gas_preparation` | 10 t nitrogen and 0.05 t alumina | 9.9 t prepared nitrogen and 0.15 t retained residue | 5 MWh |

Earth has discoverable finite halite. Actual incoming salt assays affect conforming NaCl recovery; calcium/sulfate impurities remain in residue. Salt preparation uses water, while the electrolysis recipe accepts the separate dry feed and requires no liquid-water input. Salt moisture, dissolved impurities and drying heat are aggregate process references rather than resolved chemical specifications.

Nitrogen drying requires paid gas, power and adsorbent wear. Its size-one construction bill includes 5 t alumina. Raw `nitrogen_gas` cannot replace the required `dry_nitrogen` commodity merely because both have an elemental N assay. The model does not measure dew point, oxygen ingress or blanket pressure.

## Downs cell and installed bath

`sodium_separation` now consumes **260 t prepared NaCl, 1.5 t anhydrous CaCl2 makeup, 12 t manufactured graphite electrodes and 1 t dry nitrogen** per reference batch. At **1,100 MWh**, it produces:

- 100 t existing `liquid_sodium` metal.
- 154.348 t chlorine gas.
- 0.99 t returned dry nitrogen.
- 19.162 t assayed spent salt, bath additive, carbon wear and gas residue.

The size-one construction bill additionally includes **150 t CaCl2, 100 t prepared NaCl, 2 t dry nitrogen and 24 t graphite electrodes** as installed bath/blanket/anode charges. The starting NaCl/CaCl2 inventory is a provisional 40:60 mass mixture. These are captured construction materials, separate from the smaller per-batch makeup. The existing physical calcium-chloride supplier consumes limestone and HCl with paid dehydration work; bath material is not granted for free.

The 12 t graphite allowance follows the supplied provisional wear scale. Graphite is not a stoichiometric reactant in the ideal NaCl split, so its carbon remains in owned residue rather than disappearing or becoming unsupported CO2. Calcium chloride is retained as a bath additive in this reference, with no free calcium-metal co-product.

Product sodium uses the existing elemental mass grade. Its 100% Na assay does not certify the supplied 99.8% analytical purity, calcium removal or nuclear-coolant specification. Installed bath inventory is recorded in construction, not a dynamically simulated molten tank with changing composition.

## Salt recovery and chlorine handling

| Application | Feed | Products | Electricity |
| --- | --- | --- | ---: |
| `downs_bath_salt_recovery` | 19.162 t reference cell residue | 5.5 t prepared NaCl, 1.4 t CaCl2 and 12.262 t retained residue | 15 MWh |
| `chlorine_liquefaction` | 154.348 t chlorine gas | 152.804 t liquefied chlorine and 1.543 t returned chlorine gas | 20 MWh |

The bath-recovery residue retains all 12 t electrode carbon, unrecovered salts and nitrogen. With this separately paid recovery, net makeup for an equivalent subsequent cell charge can approach **254.5 t NaCl and 0.1 t CaCl2**, but returned material must actually reach local stock and be purchased. No automatic procurement discount or free regenerated bath is applied.

Chlorine is gaseous at the cell outlet. Liquefaction pays additional work and power; the phase-grade commodity is separate from `chlorine_gas`. Returned gas can feed the existing paid `hydrogen_chloride_synthesis` application with its real hydrogen requirement. Sale revenue requires a funded buyer and local market access; chlorine is not an automatic cash credit. Aqueous caustic-soda production retains its existing salt/water inputs and never grants sodium metal.

The 1,100 MWh figure covers the cell reference only. Salt/gas preparation, water polishing, bath recovery, liquefaction, extraction, upstream chemicals and installed construction add costs. No physical gas loss, residue or upstream cost is hidden inside a claim of ideal 100% transformation.

## Cooling equipment and finite recovery

`sodium_cooling_unit_assembly` consumes **100 t sodium metal, 50 t steel, 1 t industrial glass, 1 t industrial rubber and 1 t dry nitrogen**, producing **153 t sealed cooling-equipment reference** at 50 MWh. Glass also contains chemically bound sodium, which remains part of the component assay; it is separate from the 100 t metallic coolant charge. This material bill does not establish a qualified reactor, spacecraft thermal system or measured heat-transfer capability.

Public infrastructure buys a small quantity and retirement collects 80% into matching spent units. `sodium_cooling_unit_recovery` consumes **153 t matching spent equipment plus 1 t dry nitrogen**, yielding **95 t sodium, 45 t steel scrap, 0.9 t glass cullet, 0.9 t rubber granulate, 1.9 t dry nitrogen and 10.3 t residue** at 100 MWh. Component nitrogen and newly purchased blanket gas are both counted. Collected units are finite and incompatible assays are rejected; arbitrary salt or mixed scrap cannot become recovered metal.

## Limits and focused verification

All eight affected applications own their size-one manufactured equipment, construction materials, work and supporting research. Sizes 1 to 10 apply shared `1.9^(size - 1)` scaling to capacity and installed capital. Factories operate automatically against selected-body supply, actual power, paid chemicals and finite deposits. No manual batch controls were added.

Daily energy settlement does not model DC waveform, continuous furnace operation, salt freezing during outages, active inert-gas circulation, tank level, pressure, ignition, release control or emergency shutdown. Detailed calcium co-deposition, filtration, impurity assays, drying heat and reactor qualification remain outstanding. Opening districts, operating-reserve caps, market prices and sustained economic calibration remain unresolved. Older development saves are not migrated.

`SodiumIndustryTest` passed four focused checks across the eight affected applications and four reused suppliers. Coverage includes catalog validity, paid reference output, elemental conservation, installed bath versus makeup, shared size scaling, impure salt, required dry gas/electrodes/CaCl2, absent or partial power, finite local geology, actual feed-lot transfers, paid bath recovery, retained carbon, chlorine phase processing, existing HCl/chloralkali distinctions, component-bound sodium and finite compatible coolant recovery.

Command: `mvn -q -pl engine -Dtest=SodiumIndustryTest test` on JDK 27. No full suite or long simulation was run. The fourteen broader failures previously recorded in [Lithium industry](LithiumIndustry.md) were not rerun and remain unresolved.
