# Machinery manufacturing

## Product scope

`machinery` is one aggregate finished good representing reusable machine equipment. It abstracts construction and transport machinery, powered tools, medical machinery and technical installations. These examples are not individual material IDs or factory outputs.

`machine_tools` is a separate production-equipment category. The current tiered `metalworking_tools_l0`, `metalworking_tools_l1` and `metalworking_tools_l2` materials are installed in factories; they are not recurring inputs to every machinery batch. A specialized machine application may also include machine tools in its own installed component bill when the design calls for it.

## Generation 1 application

`machinery_manufacturing` is a researchable, instantiable factory application under Industrial production. Generation 1 requires Industrial production level 1. The size-one factory installs **1,000 kg of level-0 metalworking tools** as production equipment and uses the standard shared size factor of `1.9^(size - 1)` for its capacity, construction materials, installed equipment and work.

| Input per 1,000 kg batch | Quantity |
| --- | ---: |
| Steel | 670 kg |
| Refined aluminum | 100 kg |
| Refined copper | 80 kg |
| Polypropylene | 80 kg |
| Industrial rubber | 50 kg |
| Industrial glass | 20 kg |
| **Aggregate Machinery output** | **1,000 kg** |

The reference batch uses 1,000 industrial workers, 50,000 kWh and 1,000 units of processing work over at least one day. Its input mass and elemental assay are retained completely in the finished `machinery` commodity. These are provisional game coefficients for a broad machinery basket, not a bill for each real machine design.

The size-one factory construction bill is 10,000 kg steel, 500 kg aluminum, 500 kg copper, 100 kg industrial glass and 1,000 kg of installed level-0 metalworking tools. The tools remain installed; they are not consumed in each output batch. The application declares all production, construction, research, energy and equipment data used to instantiate and operate the factory.

## Demand and remaining boundaries

Public procurement now creates demand for generic Machinery in infrastructure, health and militia. The policy's relative basket coefficients are 50 kg, 35 kg and 50 kg respectively. Purchases are local and funded by the existing public budgets; they become sector-owned assets and retire at `1 / 3650` per day, a pooled 10-year replacement life. This creates replacement demand without enumerating individual machine models or starting with free Machinery inventory. These coefficients are provisional basket shares, not counts of vehicles or devices.

## End-of-life sorting and material recovery

Machinery uses the same durable-asset recovery loop as retired ships and other major metal users: retirement creates a finite recovered-material lot, the lot is offered through the local market, and a researched recycling application must process it before its constituents can return to production. Market capacity and real buyer funds gate the sale. Machinery's retirement trigger remains pooled public-asset wear; ship recovery uses a paid dismantling order. Machinery is not repaired, refurbished or recycled directly into new Machinery.

Municipal retirement collects 90% of Machinery as `machinery_scrap`; the remaining 10% stays in the conserved elemental-waste ledger. The collected feed preserves the complete Machinery assay. Because Machinery is an aggregate mixed asset, its scrap is sorted in a separate factory step. Ship retirement can route known frame, armor and component materials directly to their corresponding scrap identities using captured design data; both paths then depend on finite local stock and paid recycling processes. Recovery fractions remain specific to each asset and condition model rather than being forced to one universal percentage.

The researchable `machinery_scrap_sorting` generation 1 application processes 1,000 kg of mixed scrap into 670 kg steel scrap, 100 kg aluminum scrap, 80 kg copper scrap, 80 kg polypropylene scrap, 50 kg rubber scrap and 20 kg glass cullet. The outputs match the Machinery reference composition and feed existing metal, polymer, rubber and glass recycling applications. Sorting uses 1,000 workers, 5,000 kWh and 1,000 work per batch. Its size-one installation, construction materials and shared size scaling are application-defined.

This is a provisional composition-preserving sorting abstraction. It does not recover whole Machinery as a product or create free scrap: the feed comes only from retired local assets and passes through the paid market and factory cycle. Electronics remains a separate missing finished product and factory application. Weapons and ammunition remain separate products, and ammunition requires an operational-consumption or readiness model rather than durable-equipment retirement.

Consumed one-shot orbital construction packages follow the same generic factory pattern through `orbital_construction_scrap_sorting`. Its research, construction and operating requirements include `orbital_station_assembly`, so it only becomes available once the one-shot construction package exists. It is marked `MICROGRAVITY_NATIVE` and installs through the shared `ORBITAL_FACTORY` module, so an orbital base can operate it. Its 1,000 kg reference batch produces 569.76 kg aluminum scrap, 154 kg copper scrap, 244 kg steel scrap, 27.672 kg metallurgical silicon, 0.36 kg titanium scrap, 1.08 kg zirconium scrap and 3.128 kg orbital construction trace residue. The fixed outputs conserve the package's declared elemental assay exactly at the data precision. Aluminum scrap feeds `aluminum_scrap_refining`, copper scrap feeds `copper_scrap_refining`, steel scrap feeds `electric_arc_steelmaking`, metallurgical silicon feeds `polysilicon_refining`, titanium scrap feeds `titanium_scrap_preparation` and zirconium scrap feeds `zirconium_scrap_remelting`. These routes require research and locally available facilities; stock can be transported to a suitable facility if the orbital base does not have one. The mixed trace residue has no current recovery route and remains stored for future processing rather than being discarded or silently converted into useful metals.

Finished Electronics is still a separate missing product and factory application. Healthcare controls and advanced machinery may use Electronics when that product chain is defined. LCO electrode assemblies are not direct machinery or sector-maintenance goods.
