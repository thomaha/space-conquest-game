# Carbon monoxide utilization

Captured carbon monoxide is a reactive chemical feedstock. The initial game route converts it into methanol rather than burning it for grid electricity. Industrial syngas methanol synthesis uses the reaction `CO + 2H₂ ⇌ CH₃OH`; the U.S. Department of Energy's NETL handbook describes this as the main methanol synthesis reaction and notes that the feed gas needs an appropriate hydrogen-to-CO ratio. See the [NETL gasification handbook](https://netl.doe.gov/sites/default/files/2026-02/Gasification%20Handbook.pdf).

## Current game route

The researched `carbon_monoxide_methanol_synthesis` application requires `pyro_iron_smelting` and combines **875 kg carbon monoxide gas** with **125 kg hydrogen gas** to produce **1,000 kg methanol**. This is the exact mass ratio for the balanced reaction using the game's integer atomic-mass convention. The size-one factory has 1,000 workers and uses 1,000 kWh per reference batch; these are provisional game operating values, not a validated commercial energy-intensity estimate.

The factory automatically purchases inputs from its local market and produces through the shared application-defined production system. The material `carbon_monoxide_gas` is a pure-CO elemental proxy for the recoverable ironmaking gas stream. The game does not yet model gas cleanup, nitrogen and carbon-dioxide dilution, syngas ratio adjustment, recycle loops or a methanol customer. Methanol can enter local market settlement, but production alone does not create demand or guarantee a sale.

## Follow-up opportunities

Methanol provides a practical first chemical outlet for captured CO and hydrogen. Later applications could use CO and hydrogen for Fischer-Tropsch liquid fuels, ferment CO-rich steelmaking gas into ethanol, carbonylate methanol into acetic acid or use metal carbonyl chemistry in selected metal-refining routes. Each route needs its own research gate, input quality, catalyst and energy requirements, material balance and funded buyer. The game should not treat these products as automatic coproducts of methanol synthesis.
