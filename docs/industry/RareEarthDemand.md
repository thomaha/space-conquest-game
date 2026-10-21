# Rare-earth demand

## Application-defined progression

Rare earths are production feedstocks for several electronics and advanced-component families. Each producing application owns its actual input quantity per batch. More complex products in the progression below require more refined rare earths for the same output mass. These are provisional game coefficients and can be balanced independently in application data.

| Producing application | Output family | Material complexity | Output per batch | Refined rare earths per batch | Mass fraction |
| --- | --- | ---: | ---: | ---: | ---: |
| `consumer_goods_mfg` | Household goods and basic electronics | 3 | 1,000 kg | 0 kg | 0% |
| `luxury_goods_mfg` | Premium household devices and decoration | 4 | 800 kg | 1 kg | 0.125% |
| `radiation_hardened_semiconductor_fabrication` | Protected electronics | 5 | 1,000 kg | 10 kg | 1% |
| `plasmonic_alloy_synthesis` | Advanced optical and energy-field material | 7 | 1,000 kg | 25 kg | 2.5% |
| `synthesis_quantum_spin_glass` | Quantum and precision-sensor material | 8 | 1,000 kg | 50 kg | 5% |

The protected-electronics recipe replaces 10 kg of its previous silicon input with refined rare earths. Optical alloys replace 25 kg of gold and quantum spin glass replaces 50 kg of iron. Each remains a 1,000 kg input-to-output batch. The products' elemental compositions now retain the purchased lanthanum, cerium and neodymium. These quantities describe the game's aggregate material model.

Input sources and purchased-input maps declare matching quantities. Generic work, electricity, stock limits, pricing, procurement and AI dependency discovery consume those declarations. No runtime formula derives ingredient quantities from a product's complexity number. Future application generations must explicitly define their own quantities for comparable output. Factory size scales the complete process through installed capacity under the shared sizing policy as each factory is migrated.

## Specialized and downstream uses

Superconducting cuprates already consume 250 kg of refined yttrium per 1,000 kg of product. Yttrium has its own ore and refining chain. The mixed lanthanide feedstock and this specialized yttrium input remain separate declared ingredients, each with its own composition and production requirements.

Ordinary consumer goods no longer require mixed rare earths. Luxury goods consume 500 kg of ordinary goods plus 1 kg of mixed rare earths directly per 800 kg batch. They also purchase precious contacts and small decorative gold/silver inputs. Their output composition retains every input element. See [Household goods and conditional upkeep](../economy/HouseholdGoodsAndUpkeep.md) for the complete bills.

Application-defined ship particle beams and ion weapons each require 50 kg of radiation-hardened semiconductors, embedding 0.5 kg of mixed rare earths through chip production. Ion point defense requires 25 kg of those semiconductors, embedding 0.25 kg. Their cuprate inputs also carry the separately declared yttrium requirement. Existing component bills continue to govern construction; the component producers create the associated upstream material demand.

The current catalog has no other bulk recipe consuming protected semiconductors, optical alloys or quantum spin glass as a purchased input. Some application metadata lists advanced materials for future equipment. Actual industrial demand requires an executable recipe or a quantitative construction capability.

## Planned computer production

Draft: `electronics`, `electronic_computers` and `quantum_computers` currently provide research or metadata rather than standalone computer production recipes. Household electronics are represented in the consumer-goods basket. A future computer assembly application must define its output, component quantities, physical production equipment and applicable development generations. Its component bill should carry increasing rare-earth demand for more advanced electronics, accounting for material already embedded in purchased components.

Rare-earth mine and separator machinery plus consumer-goods and luxury-goods manufacturing now use generation 1 and shared sizes. A finite paid campaign supplies both households and protected electronics using this demand map. See [Rare-earth and consumer factory development](ConsumerFactoryDevelopment.md). Higher sophistication and specialized electronics-manufacturing machinery remain future work.

## Verification

`RareEarthDemandTest` verifies the increasing rare-earth fraction across the four product families and matching purchased-source declarations. It checks exact elemental conservation, the existing cuprate yttrium requirement and rare earths embedded in an operational weapon's semiconductor bill.

Finite-stock probes use each of the three updated advanced-component processes. Electricity first limits production to half a batch. The remaining rare-earth stock then limits production to three quarters of a batch. Purchased inputs and funded sales settle through the shared market processor. Save/load preserves inventories, receipts, supplier money and buyer money; further production stops after the rare earths are exhausted. A funded product shortage makes AI dependency discovery request rare-earth separation through the recipe data.

These probes use explicit electricity budgets and commissioned facilities. They verify material demand and settlement rather than construction, grid investment or long-term profitability. Construction and shared machinery sizing are now covered separately by ConsumerChainDevelopmentTest.

On JDK 27, 104 tests across 22 engine, control and frontend suites pass with no failures, errors or skips. Coverage includes catalog conservation, actual market settlement, refinery recovery, AI supply discovery, component consumers and current-format reload. The refinery test's solar fixtures now explicitly commission the installed machinery required by the existing power model. The production catalog audit was refreshed for the changed ingredient costs. The full repository suite was not run.
