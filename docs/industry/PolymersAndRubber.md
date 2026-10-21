# Synthetic polymers and rubber

## Process and evidence

The chain distinguishes virgin polyethylene (PE), polypropylene (PP), uncured styrene-butadiene rubber (SBR), cured industrial rubber and segregated recovered streams. Existing biopolymers remain separate. Equal elemental ratios do not permit substitution between monomers or polymers.

[BASF](https://www.basf.com/global/en/who-we-are/organization/locations/europe/german-sites/ludwigshafen/the-site/production/the-production-verbund/Steamcracker) describes naphtha cracking and the separated ethylene, propylene, butadiene, aromatic and hydrogen products. The [European Commission polymers reference](https://bureau-industrial-transformation.jrc.ec.europa.eu/sites/default/files/2019-11/pol_bref_0807.pdf) describes industrial polymer processes and butadiene/styrene rubber families. [BASF's recycling description](https://plastics-rubber.basf.com/global/en/plastics-hub/recycle_keeping_plastics_in_the_loop/recycling_technologies_overview/mechanical_recycling) establishes mechanical recycling of suitable sorted streams. [USTMA](https://www.ustires.org/advocacy/tire-recycling-markets) identifies recovered-rubber applications rather than assuming all scrap becomes virgin elastomer.

These sources establish process families. All numerical bills, mixtures, yields, electricity, machinery and staffing below are explicit game calibrations, not industry-wide averages or complete plant specifications. Definitions reside in [technologies.json](../../engine/src/main/resources/technologies.json) and [materials.json](../../engine/src/main/resources/materials.json). Generic extraction, refinery recovery, work and paid settlement consume that data without new named Java factory behavior.

## Reference production

Quantities are per full size-one daily batch. All 13 new applications and the updated hydrocarbon source have 1,000 operators.

| Application | Inputs or finite source | Market products | Owned residue | Electricity |
| --- | --- | --- | --- | ---: |
| `hydrocarbons_mining` | Discovered hydrocarbon deposits | 500 t assayed hydrocarbons | None | 20 MWh |
| `petrochemical_naphtha_preparation` | 500 t hydrocarbons | 400 t naphtha | 100 t remaining fractions | 75 MWh |
| `petrochemical_steam_cracking` | 1,000 t naphtha and 10 t water makeup | 300 t ethylene, 150 t propylene, 50 t butadiene, 80 t benzene, 350 t heavy fraction, 39 t hydrogen and 10 t water vapor | 31 t carbon-rich remainder | 3,000 MWh |
| `styrene_synthesis` | 75 t benzene and 26.923077 t ethylene | 100 t styrene and 1.923077 t hydrogen | None at reference assay | 150 MWh |
| `polyethylene_polymerization` | 102 t ethylene | 100 t virgin PE | 2 t unrecovered feed | 150 MWh |
| `polypropylene_polymerization` | 102 t propylene | 100 t virgin PP | 2 t unrecovered feed | 180 MWh |
| `sbr_polymerization` | 76.5 t butadiene, 25.5 t styrene and 1 t water makeup | 100 t uncured SBR and 1 t water vapor | 2 t polymer equivalent | 200 MWh |
| `thermal_carbon_black` | 50 t cracker heavy fraction | 30 t carbon black and 5 t hydrogen | 15 t carbon-rich remainder | 100 MWh |
| `native_sulfur_extraction` | Discovered native sulfur deposit | 100 t assayed sulfur | None | 5 MWh |
| `zinc_oxide_production` | 8.024691 t refined zinc and 1.975309 t oxygen | 10 t zinc oxide | None at reference assay | 15 MWh |
| `industrial_rubber_compounding` | 70 t SBR, 25 t carbon black, 2 t sulfur and 3 t zinc oxide | 100 t industrial rubber | None at reference assay | 50 MWh |

Hydrocarbons and naphtha use the existing 85% C / 15% H reference. Preparation qualifies a distinct feed commodity; its remaining fractions keep their atoms in owned residue rather than disappearing or becoming free market fuel. The cracker heavy fraction is 90% C / 10% H. Its retained 31 t remainder contains approximately 30.994505 t C and 0.005495 t H. Products and residue close the 1,010 t cracker input mass.

Ethylene, propylene, butadiene, benzene and styrene use C2H4, C3H6, C4H6, C6H6 and C8H8 mass ratios. PE and PP share a reference C/H ratio but keep separate identities and specified monomers. SBR uses a 75/25 butadiene/styrene mixture. Styrene synthesis aggregates benzene ethylation and ethylbenzene dehydrogenation.

Industrial rubber includes aggregate mixing, forming and curing. It is not a complete tire with steel cords or a medical-grade product. Carbon black is a distinct reinforcing filler from a simplified electric thermal route, not arbitrary graphite or a conventional oil/air furnace-black recipe. Native sulfur requires a finite discovered source; sulfur cannot appear from the sulfur-free reference hydrocarbon feed. Existing zinc extraction and refining supply the ZnO application and retain their older scale definitions.

Electricity ratings include provisional process heat and auxiliaries. The cracker rating equals 10.8 GJ/t naphtha feed, with no additional hidden fuel bill. Actual assays constrain conforming recovery and retain impurities in finite owned residue. Elemental balance alone does not establish molecular separation or thermodynamic feasibility. Catalysts, emulsifiers, accelerators, detailed solvents, cooling circuits and mechanical properties remain uncalibrated. Natural rubber cultivation, PVC, PET and other polymer families require separate applications.

## Water circuits, machinery and sizes

Construction contains installed water charges of 500 t for the cracker, 100 t for SBR polymerization and 20 t for each PE/PP recycler. These differ from daily makeup. Internal circulation is aggregated rather than represented as independent runtime tanks. Makeup exits as `kiln_water_vapor`, which cannot replace purified water without a treatment application.

Every size-one bill contains 10,000 t steel, 200 t aluminum, 100 t copper and 5 t electronic-grade silicon. Machinery, concrete and water charges are additional. Sizes 1 to 10 scale capacity, materials, machinery and work by `1.9^(size - 1)`.

| Application | Installed metalworking machinery | Additional precast concrete |
| --- | ---: | ---: |
| Hydrocarbon extraction | 5,000 t | None |
| Naphtha preparation | 10,000 t | 10,000 t |
| Steam cracking | 25,000 t | 20,000 t |
| Styrene synthesis | 8,000 t | 5,000 t |
| PE polymerization | 10,000 t | 8,000 t |
| PP polymerization | 10,000 t | 8,000 t |
| SBR polymerization | 12,000 t | 8,000 t |
| Thermal carbon black | 8,000 t | 5,000 t |
| Native sulfur extraction | 5,000 t | None |
| Zinc oxide production | 5,000 t | 3,000 t |
| Rubber compounding | 8,000 t | 8,000 t |
| PE recycling | 5,000 t | 5,000 t |
| PP recycling | 5,000 t | 5,000 t |
| Rubber granulation | 4,000 t | 5,000 t |

Size-one construction requires 2,000,000 work and 1,000,000 cumulative expansion work. Shared construction crews have 1,000 workers and retain 100 t tools. New plants require gravity of at least 0.01 m/s2; hydrocarbon extraction preserves its previous environment rule. Research and construction prerequisites follow the declared upstream monomer and process applications.

## Recycling and material use

| Application | Daily inputs | Product | Other retained material | Electricity |
| --- | --- | --- | --- | ---: |
| `polyethylene_recycling` | 100 t PE scrap and 2 t water makeup | 90 t recycled PE | 2 t water vapor and 10 t residue | 50 MWh |
| `polypropylene_recycling` | 100 t PP scrap and 2 t water makeup | 90 t recycled PP | 2 t water vapor and 10 t residue | 50 MWh |
| `rubber_granulation` | 100 t actual rubber scrap | 95 t granulate | 5 t residue | 20 MWh |

Recyclers require actual segregated stock. Recycled PE and PP are separate grades and do not automatically qualify for virgin uses. A reference feed with 2% Fe contamination yields 88.2 t recycled PE/PP or 93.1 t granulate while all 2 t Fe stays in residue. Rubber granulation retains sulfur, zinc oxide and carbon filler; it does not reverse cross-links or produce uncured SBR. No free scrap, chemical recycling or devulcanization shortcut is added.

| Size-one construction consumer | PE | PP | Industrial rubber |
| --- | ---: | ---: | ---: |
| Hydroponic arrays | 0.25 t | 0.10 t | 0.05 t |
| Biosphere macro farms | 1.00 t | 0.40 t | 0.20 t |
| Primary glassworks | 50 t | 20 t | 10 t |

These bills represent general utility, conduit, enclosure and equipment allowances. They do not certify hot-furnace contact or exposed pressure service. Existing biopolymers remain required where already specified; no global substitution rule is added.

All public sectors now purchase PE, PP and industrial rubber through the [municipal material loop](../economy/PublicMaterialUse.md). Infrastructure additionally purchases recycled PE, recycled PP and granulate for noncritical aggregate uses; education also purchases recycled PP. Recovery returns 80% of retired PE/PP material to its own scrap stream and 75% of retired rubber or granulate to rubber scrap. Actual assays survive and all uncollected elements remain municipal waste. Repeated recycling retains physical losses and finite market funding.

## Opening supply and verification

The Contemporary Terran [opening profile](../../engine/src/main/resources/opening_industry.json) selects virgin PE, PP and industrial rubber production. Bounded planning derives naphtha, monomers, heavy fractions, sulfur, zinc, oxygen, water and power supply. Previous hydrocarbon assets are replaced by the calibrated source. Deposits, startup buffers and treasury-funded operating accounts remain finite. Other scenarios keep their asset selection while reading the changed hydrocarbon application. Recycling capacity can be built when actual scrap exists.

`PolymerRubberIndustryTest` passed one focused check covering all 14 affected applications, elemental conservation, default/generation agreement, finite extraction, energy, size-10 bills, water charges, paid monomer shortages, missing sulfur, incompatible monomers, contaminated scrap and opening suppliers. A quarter ethylene supply yields quarter PE output, energy and input cost. Granulation never yields fresh SBR. Both municipal checks also pass with explicit PE, PP and rubber scrap assertions. No full suite or long simulation ran.

Operating-reserve caps, long-term profitability, market demand and detailed chemistry remain unbalanced or simplified. The larger hydrocarbon capacity changes availability for other fuel consumers; wider scenario balancing is not established. See [Remaining factory work](FactoryRemainingWork.md). [Alloying metals and zinc](AlloyingAndZinc.md) now add those chains and additional construction-grade requirements for the petrochemical cracker.
