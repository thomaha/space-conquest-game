# Fossil energy and chemical feedstocks

This note maps the current hydrocarbon, methane and coal systems and records the next design boundary for resource-specific extraction and industrial transport. Application definitions live in `technologies.json`; natural-resource presence comes from each body's resource list and finite deposits are seeded locally.

## Current resource and factory coverage

| Resource or stream | Current extraction and use | Current limits |
| --- | --- | --- |
| `hydrocarbons` | `hydrocarbons_mining` extracts 500 t/day from finite local deposits. Crude can fuel `combustion_power`, feed RP-1, naphtha and chemical-reagent applications, then steam cracking supplies polymer feedstocks. | One simplified liquid C/H feed covers crude oil and similar deposits. Oil, condensate and natural gas are not separate resources. |
| `methane_ice` and `methane_gas` | Methane ice can be extracted and liquefied on a planetary body. Orbital Sabatier processing consumes captured carbon dioxide and hydrogen to produce methane gas and water; orbital cryogenic liquefaction can then make liquid-methane propellant. | The current data do not define methane-gas extraction from a natural-gas deposit or a methane-to-chemicals chain. |
| `metallurgical_coal` | `metallurgical_coal_mining` extracts 780 t/day. Coke ovens make coke, coke-oven gas and ash. It remains the feed for coke-making, coal-based DRI and silicon reduction. | Its grade and reductant performance are provisional. |
| `thermal_coal` | `thermal_coal_mining` extracts 780 t/day. Clinker production, Pidgeon magnesium reduction and nickel process-steam generation consume it for heat. | Heating value and combustion efficiencies are provisional. There is not yet a coal-fired grid plant or general boiler application. |
| `coke_oven_gas` | Captured as a coke-making co-product and sold to `coke_oven_gas_power` for electricity generation. | Gas composition, cleaning, storage and pipeline infrastructure are abstracted. |

The petrochemical chain includes naphtha preparation, steam cracking, ethylene and propylene polymerization, styrene and SBR, carbon black, rubber compounding and mechanical recycling. The existing combustion generator burns liquid hydrocarbons; there is currently no coal-fired grid application or general industrial boiler service. Clinker and magnesium buy thermal coal and oxygen directly and account for heat in their recipes, while nickel uses the coal-fired steam supplier.

This coverage is not yet a full primary-energy model. Generator fuel and selected industrial heat inputs are consumed by concrete applications; civilian transport, space heating, cooking and much of industry still have no recurring direct-fuel demand. Fuel used to make electricity must be counted once as primary input, then electricity is counted at the end-use meter. Fuels burned directly by a vehicle or boiler belong in the direct-use ledger and do not appear as electricity generation.

## World support and local supply

Extractors require a discovered finite deposit of their exact resource on the same planetary body. The Sol scenario tags methane ice on several outer-system bodies and now tags liquid hydrocarbons, metallurgical coal and thermal coal on Earth. Generated starting economies still receive a provisional hydrocarbon deposit through the home-start reserve table. That starter shortcut is not a geology model and should be replaced by body resource data when the starting-area selection work is implemented.

Keep these resource families distinct as world generation develops: liquid hydrocarbons for oil-bearing reservoirs and lakes, gaseous hydrocarbons for gas-bearing deposits, methane ice for frozen volatile deposits and coal for sedimentary deposits. A world should only expose an extractor for resources supported by its geology. The selected start area, local randomness, planetary geology and race-specific suitability should shape which reserves are available; this is a design constraint, not yet implemented for fossil resources.

Industry inputs are local to a planetary body. The current local market provides automatic commodity settlement but does not simulate physical pipelines, gathering systems, long-distance commodity transport or interplanetary fuel delivery as a shared network. A future pipeline or utility network should move actual local inventories and preserve body boundaries rather than making empire-wide stock fungible.

## Next design steps

1. The coking and thermal coal commodities and extractors are now separate. Keep the same provisional assay and reference extraction scale until grade-specific geological data and heating values are defined.
2. Add researchable, application-defined extraction routes only for resource types that body geology can support. A natural-gas route should produce a gas commodity with handling and treatment requirements instead of treating gas as liquid hydrocarbons.
3. Represent thermal energy as an explicit usable service or process output for boilers, kilns and generators. This allows coal, hydrocarbons and captured coke-oven gas to supply heat or electricity through their own applications.
4. Add carrier-specific direct-use demand for transport, building heat and cooking, with application-defined efficiencies and technology-enabled transitions to electric alternatives. Keep non-energy petrochemical feedstock demand separate from fuel combustion.
5. Define surface gathering, storage and pipeline installations as reusable infrastructure with capacity, maintenance, construction bills and local throughput. Avoid adding named factory behavior to engine code; the application data should describe each facility and generic execution should process it.
6. Revisit the provisional homeworld hydrocarbon reserve when start-area and geology-driven startup selection is implemented. Do not guarantee coal or hydrocarbons on every species' homeworld by default.

These entries are design direction and do not imply that the future resource grades, pipeline rules or energy balances are finalized.
