# Synthetic polymers and rubber

## Process and evidence

The chain distinguishes virgin polyethylene (PE), polypropylene (PP), uncured styrene-butadiene rubber (SBR), cured industrial rubber and segregated recovered streams. Existing biopolymers remain separate. Equal elemental ratios do not permit substitution between monomers or polymers.

[BASF](https://www.basf.com/global/en/who-we-are/organization/locations/europe/german-sites/ludwigshafen/the-site/production/the-production-verbund/Steamcracker) describes naphtha cracking and the separated ethylene, propylene, butadiene, aromatic and hydrogen products. The [European Commission polymers reference](https://bureau-industrial-transformation.jrc.ec.europa.eu/sites/default/files/2019-11/pol_bref_0807.pdf) describes industrial polymer processes and butadiene/styrene rubber families. [BASF's recycling description](https://plastics-rubber.basf.com/global/en/plastics-hub/recycle_keeping_plastics_in_the_loop/recycling_technologies_overview/mechanical_recycling) establishes mechanical recycling of suitable sorted streams. [USTMA](https://www.ustires.org/advocacy/tire-recycling-markets) identifies recovered-rubber applications rather than assuming all scrap becomes virgin elastomer.

These sources establish process families. All numerical bills, mixtures, yields, electricity, machinery and staffing below are explicit game calibrations, not industry-wide averages or complete plant specifications. Definitions reside in [technologies.json](../../engine/src/main/resources/technologies.json) and [materials.json](../../engine/src/main/resources/materials.json). Generic extraction, refinery recovery, work and paid settlement consume that data without new named Java factory behavior.

## Reference production

Quantities are per full size-one daily batch. All applications in this section and the updated hydrocarbon source have 1,000 operators.

| Application | Inputs or finite source | Market products | Owned residue | Electricity |
| --- | --- | --- | --- | ---: |
| `hydrocarbons_mining` | Discovered hydrocarbon deposits | 500 t assayed hydrocarbons | None | 20 MWh |
| `petrochemical_naphtha_preparation` | 500 t hydrocarbons | 400 t naphtha at the reference assay | Remaining fractions | 75 MWh |
| `catalytic_naphtha_reforming` | 100 t naphtha | 88 t reformate, 4 t hydrogen and 8 t light hydrocarbon gases | None at reference assay | 25 MWh |
| `reformate_aromatics_recovery` | 100 t reformate | 10.375 t benzene, 27.5 t toluene, 27.5 t mixed xylenes and 5 t C9+ aromatics | 29.625 t reformate raffinate | 75 MWh |
| `toluene_c9_transalkylation` | 43.7 t toluene and 56.3 t C9+ aromatics | 100 t mixed xylenes | None at reference assay | 75 MWh |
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

Hydrocarbon lots carry an elemental C/H assay, PONA family shares by volume, density, a cumulative distillation volume curve, a cumulative elemental mass curve and cumulative family volumes by boiling point. Narrow-fraction analysis reports paraffin content decreasing and naphthene/aromatic content increasing with higher boiling points in its tested crude oils ([study](https://repository.uobaghdad.edu.iq/articles/ijcpe-432)). The source curves therefore let a cut’s PONA mix differ from the whole feed, while each source retains its own data-defined assay. The numerical curves here are provisional game profiles, not digitized laboratory curves. The elemental curve assigns C and H to each boiling cut, so the refinery can only produce material from atoms present in the selected feed fraction; unmatched atoms remain in owned tailings. Elemental curves blend by mass while family and distillation volume curves blend by volume when both lot densities are known and use mass as a fallback proxy. The naphtha reference uses aggregate shares of 55% paraffins, 0% olefins, 33% naphthenes and 12% aromatics, matching one published industrial feed sample rather than a universal grade ([study](https://nopr.niscair.res.in/bitstream/123456789/32134/1/IJCT%2021%285-6%29%20309-320.pdf)); its provisional game split is 40% normal paraffins and 15% iso-paraffins. The subfamily split in all source profiles is a provisional allocation because the underlying PONA assays only report aggregate paraffins. New hydrocarbon deposits choose from three data-defined assay profiles, varying PONA mix, density, distillation volume and elemental distribution while retaining the current overall C/H ratio. Naphtha preparation takes its cut from 32°C to 193°C and applies equal 80% recovery to each family in that cut.

The reference curve yields 90.67% naphtha by volume within the cut. Combined with the reference feed density of 0.85 kg/L and naphtha density of 0.75 kg/L, that produces 400 t by mass from 500 t feed; its reference C/H distribution places exactly 340 t C and 60 t H in the cut. Other deposit curves and densities change output mass, while their elemental curves constrain the recoverable naphtha assay and leave unmatched elements in refinery tailings. Cut boundaries and recovery efficiency are application data, not Java rules. The cut points follow published light and heavy naphtha ranges; the numerical deposit curves, densities and elemental-by-cut distributions are provisional game profiles, not measured crude assays ([Penn State distillation-cut ranges](https://courses.ems.psu.edu/fsc432/book/export/html/524)). The process linearly interpolates cumulative volume, elemental mass and family volume at cut points and treats the separation as sharp. The assay-to-reformate check verifies that the resulting PONA profile continues to affect downstream reformate yield. Steam cracking has provisional data-defined responses: normal paraffins raise the ethylene recovery signal, iso-paraffins raise the propylene signal and naphthenes raise butadiene recovery. Model-compound work reports these family-to-product directions, but the numerical curves remain game calibrations ([steam-cracking feed-family study](https://www.sciencedirect.com/science/article/pii/S0920410509000746)). This model still omits distillation efficiency, reflux, compound-specific boiling behavior and furnace severity responses.

### Experimental steam-cracking benchmark

A published petroleum naphtha case pairs PIONA assay and cracking results at specified pilot conditions. Its reported assay is 12.3 wt% paraffins, 21.6 wt% iso-paraffins, 0.0 wt% olefins, 50.8 wt% naphthenes and 15.8 wt% aromatics. These rounded values sum to 100.5%. The measured listed products include 21.2 wt% ethylene, 13.5 wt% propylene, 6.1 wt% butadiene and 6.9 wt% benzene; the complete listed slate sums to 78.9 wt%, so it cannot replace the current full recipe’s mass balance. The study reports inlet/outlet temperatures of 873/1118 K, inlet/outlet pressures of 0.23/0.17 MPa and 0.5 kg steam per kg feed ([experimental naphtha cracking data, tables 4.3–4.4](https://libstore.ugent.be/fulltxt/RUG01/000/974/532/RUG01-000974532_2010_0001_AC.pdf)).

A separate pilot campaign reports renewable naphtha with 32.6 wt% normal paraffins, 60.0 wt% iso-paraffins, 0.3 wt% olefins, 6.3 wt% naphthenes and 0.8 wt% aromatics. At 850°C, 1.7 bar coil outlet pressure, 0.45 kg steam per kg hydrocarbon and 0.4 s residence time, it reports 31 wt% ethylene and 17.5 wt% propylene; pyrolysis gasoline is about 15 wt% and pyrolysis fuel oil is below 1 wt% ([Pyl et al.](https://www.sciencedirect.com/science/article/pii/S1385894711006012), [AIChE campaign summary and conditions](https://proceedings.aiche.org/videos/biomass-ethylene-steam-cracking-bio-synfined-naphtha)). A related patent gives two renewable-naphtha severity cases with product totals of 99.3% and 100%: at 850°C and 835°C respectively, ethylene is 30.92% and 30.13%, propylene 17.59% and 18.94%, butadiene 5.165% and 5.282%, pyrolysis gasoline 14.79% and 14.65% and pyrolysis fuel oil 0.438% and 0.359% ([patent example 4, table 5](https://patents.justia.com/patent/20110308142)). This gives a more complete coproduct check and evidence that severity changes the product split, but the patent runs are on the same renewable feed family rather than an independent assay/yield pair.

The cracker now represents coil outlet temperature as an application-defined operating condition, separate from feed-family responses. A pilot campaign reports a same-feed COT sweep at 820, 835, 850 and 865°C with fixed 0.55 kg steam/kg hydrocarbon, 1.7 bar outlet pressure and about 0.40 s residence time. Reported ethylene yields are 27.26%, 29.87%, 30.85% and 32.02%; propylene 19.51%, 18.85%, 17.59% and 16.39%; butadiene 5.80%, 5.33%, 5.42% and 5.13%; benzene 3.18%, 4.42%, 5.58% and 6.02% ([Pyl et al.](https://doi.org/10.1016/j.cej.2011.04.062), [paper tables reproduced by the authors](https://www.slideshare.net/slideshow/biomass-to-olefins-cracking-of-renewable-naphtha/243598456)). The game interpolates these measurements and normalizes each product to its 850°C value, preserving the current recipe output at that reference point. An owner can choose one of the four measured temperatures in the refinery panel; production remains automatic, and values outside the measured range are rejected. The 850°C and 0.45 dilution summary reports 31% ethylene rather than the 30.85% at 0.55 dilution, illustrating why conditions must stay attached to the data ([AIChE campaign summary](https://proceedings.aiche.org/videos/biomass-ethylene-steam-cracking-bio-synfined-naphtha)). This remains a simplified response: it does not model steam dilution, pressure, residence time, coking, methane or the complete product slate as dynamic variables.

The reference and renewable cases support qualitative family-response directions and provide validation targets. They do not isolate each PIONA family's effect: feed, residence time, steam dilution, pressure and severity differ, while the renewable campaign is a single paraffin-rich feed. Do not fit assay-response slopes from cross-study yield differences. Both the family curves and the temperature response remain provisional until multiple feeds are cracked under matched conditions with complete product balances.

Ethylene, propylene, butadiene, benzene and styrene use C2H4, C3H6, C4H6, C6H6 and C8H8 mass ratios. PE and PP share a reference C/H ratio but keep separate identities and specified monomers. SBR uses a 75/25 butadiene/styrene mixture. Styrene synthesis aggregates benzene ethylation and ethylbenzene dehydrogenation.

Industrial rubber includes aggregate mixing, forming and curing. It is not a complete tire with steel cords or a medical-grade product. Carbon black is a distinct reinforcing filler from a simplified electric thermal route, not arbitrary graphite or a conventional oil/air furnace-black recipe. Native sulfur requires a finite discovered source; sulfur cannot appear from the sulfur-free reference hydrocarbon feed. Existing zinc extraction and refining supply the ZnO application and retain their older scale definitions.

Electricity ratings include provisional process heat and auxiliaries. The cracker rating equals 10.8 GJ/t naphtha feed, with no additional hidden fuel bill. Actual assays constrain conforming recovery and retain impurities in finite owned residue. Elemental balance alone does not establish molecular separation or thermodynamic feasibility. Catalysts, emulsifiers, accelerators, detailed solvents, cooling circuits and mechanical properties remain uncalibrated. Natural rubber cultivation, PVC, PET and other polymer families require separate applications.

The naphtha-to-reformate reference split uses a published illustrative catalytic-reforming mass balance of 88% reformate, 4% hydrogen and 8% C1-C4 gases. Actual yields depend on feed composition and severity. Reformate aromatics recovery uses midpoints of a published aromatics-complex range: 500 t naphtha to 400 t reformate, 38–45 t benzene, 100–120 t toluene and 100–120 t xylenes, with 240–290 t total extracted aromatics. The C9+ fraction uses a separate representative reformate assay, reported at 4 volume percent by EPA and converted to a provisional 5% mass share for this game recipe. The remaining raffinate is retained. The transalkylation recipe links the separated toluene and C9+ streams to additional mixed xylenes using a simplified reference assay; commercial process descriptions confirm that both feeds can be upgraded to benzene and xylenes, while exact selectivity and recycle remain abstracted. These are provisional reference yields, not universal refinery assays ([catalytic reforming mass balance and operating dependence](https://nopr.niscpr.res.in/bitstream/123456789/17620/1/JSIR%2062%2810%29%20963-978.pdf), [JICA aromatics-complex flow scheme](https://openjicareport.jica.go.jp/pdf/10749638.pdf), [EPA reformate aromatic composition](https://nepis.epa.gov/Exe/ZyPURL.cgi?Dockey=P100N6ZG.TXT), [TATORAY commercial process summary](https://www.jstage.jst.go.jp/article/jpi1959/13/1/13_1_116/_article), [European Commission refinery process description](https://bureau-industrial-transformation.jrc.ec.europa.eu/sites/default/files/2020-03/superseded_ref_bref-0203.pdf)).

The reforming, recovery and transalkylation applications use shared balanced-assay execution. Off-reference C/H feeds change quantities while named products retain their declared assays and excess material remains in residue. Catalytic reforming also applies an application-defined response to the feed's `N + 2A` signal. Its curve uses published modeled C5+ yields of 78.3%, 81.9% and 85% at signal values 50, 60 and 70, under a fixed 200 psig / RON 96 case. The game scales its existing 88 t reformate reference by the ratio between the interpolated yield at the actual signal and at the reference profile's signal of 57; it clamps the curve to the cited 50–70 range. This uses the published relationship as a relative yield response, not as an absolute plant yield or a complete kinetic model; the patent describes a yield-model result, not a controlled plant trial ([patent example and yield table](https://patents.google.com/patent/US20130109894A1/en)). The model does not yet vary hydrogen production, gas composition, individual BTX selectivity, boiling range or catalyst severity. Hydrogen already has consumers across liquefaction, ammonia, refining and chemical synthesis. Toluene and C9+ aromatics feed transalkylation. Light hydrocarbon gas and reformate raffinate are retained and marketable, but do not yet have dedicated downstream consumers in the production catalog.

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

`PolymerRubberIndustryTest` covers all 14 affected applications, elemental conservation, default/generation agreement, finite extraction, energy, size-10 bills, water charges, paid monomer shortages, missing sulfur, incompatible monomers, contaminated scrap, opening suppliers and cut-specific PONA assay tracking from hydrocarbon input through naphtha sale. `ThermalProtectionMaterialProductionTest` checks the reformate response at paraffinic and rich `N + 2A` inputs with exact C/H conservation. A quarter ethylene supply yields quarter PE output, energy and input cost. Granulation never yields fresh SBR. Both municipal checks also pass with explicit PE, PP and rubber scrap assertions. `OreAssayTest` verifies family-volume blending, inventory withdrawal and current-format save/load. No full suite or long simulation ran.

Operating-reserve caps, long-term profitability, market demand and detailed chemistry remain unbalanced or simplified. The larger hydrocarbon capacity changes availability for other fuel consumers; wider scenario balancing is not established. See [Remaining factory work](FactoryRemainingWork.md). [Alloying metals and zinc](AlloyingAndZinc.md) now add those chains and additional construction-grade requirements for the petrochemical cracker.
