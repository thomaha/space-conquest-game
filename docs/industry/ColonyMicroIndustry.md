# Colony micro-industry

## Draft purpose

Starting colonies need a distinct class of compact, highly automated support equipment. Their purpose is to keep a small settlement functioning and reduce selected imports while a large homeworld supplies advanced machinery, electronics and specialist materials. See [Homeworld industrial depth](../world/HomeworldIndustrialDepth.md).

This is a design draft. No micro-industry applications, population changes or new automation behavior are implemented by this document. A ten-resident settlement is a provisional reference for preparing a first package, with five, twenty and one hundred residents useful comparison points. These are design cases rather than a fixed minimum colony size.

## Different operating conditions

A few residents must cover life support, operations, maintenance, construction and emergencies. A package cannot assign one full-time worker independently to every machine. Several automated units should share a small technical crew, with meaningful service work, skills and interruptions. Resident health, rest, absence and backup coverage matter when the whole settlement has only a handful of people.

High automation shifts part of the burden into imported capital: controllers, sensors, actuators, filters, tools, construction materials for replacements and reliable power. Small units have limited process capability and throughput. A colony can make useful repairs and simple components while continuing to import chips, precision assemblies and replacement machinery from established industry.

Support capacity should derive from the selected population's actual needs, the site's resources and a declared reserve margin. It should not inherit a 1,000-person industrial plant's operator requirement or construction team. Its power, feedstock, working fluids, wear and waste remain physical constraints.

## First package

| Support capability | Local role | Continued dependency |
| --- | --- | --- |
| Power and storage | Supply life support, communications and intermittent processing | Generator equipment, replacement components and any required fuel |
| Water recovery and treatment | Reuse recoverable water and process a declared local source | Finite startup water, filters, reagents and replacement equipment |
| Atmosphere management | Recover suitable gases and produce oxygen where the declared inputs permit it | Startup atmosphere, consumables, pressure equipment and power |
| Automated repair workshop | Repair supported equipment and fabricate simple parts from appropriate stock | Cutting tools, electronics, motors, bearings and qualified feedstock |
| Small resource preparation | Prepare a useful local source for a selected support process | Surveyed deposits, suitable tools and the next processing stage |
| Storage and waste handling | Retain supplies, recoverable scrap and residues | Containers, treatment consumables and transport capacity |

Initial food and critical spares should be delivered reserves. Controlled cultivation can be added when its lighting, climate control, nutrient supply, growing cycle and service work are affordable. Local ore availability alone does not supply a complete agricultural or industrial ecosystem.

The workshop is process-limited. Imported metal stock can support machining and repairs, but mixed regolith does not become arbitrary finished components. Additive manufacturing needs qualified material and researched equipment. Full machining, casting, polymer forming, refining and electronics manufacture require their own application capabilities.

## Automation and maintenance

A provisional 90–99% autonomous operating share is worth evaluating for selected support units, but it is not a universal property or evidence that an entire colony needs no staff. Applications must distinguish routine supervision, periodic service, fault recovery and work requiring a present specialist.

The first implementation should support:

- A shared finite operator/service budget so one colonist is not counted as working full time in several places.
- Scheduled maintenance using actual work, tools, consumables and replacement materials.
- A bounded unattended interval while maintenance is current, with defined failure or degraded-operation behavior afterward.
- Standby and working energy requirements, reserve stock and clear operational priority for life support.
- Local operation during communications loss; remote assistance must not supply physical repairs or replacement parts.
- Saved service state and immutable diagnostics explaining capacity, shortages and due maintenance.

The present [equipment model](../../engine/src/main/java/com/spaceconquest/engine/industry/ProductionEquipment.java) already has an `autonomousFraction`, but that field permits a fraction of rated work with zero operators. It does not represent technician hours, periodic service, spare-part consumption or an unattended deadline. Setting a high fraction alone would leave important parts of this design unimplemented.

## Application definitions and size

Micro support and bulk industrial plants should be different researched applications with their own processes and capabilities. A size-one micro unit has a small application-defined baseline. The existing [size policy](../../engine/src/main/java/com/spaceconquest/engine/industry/FactorySizing.java) can still scale its materials, equipment and capacity through sizes 1 to 10. Increasing size must not grant undeclared processes or remove upstream dependencies.

Each micro application needs explicit deployment mass and volume, installed equipment, research, site constraints, construction work, small-crew commissioning, outputs, inputs, power, working charges, maintenance and replacement needs. It must declare appropriate construction capability rather than inheriting the common 1,000-worker industrial construction team.

Imported kits are manufactured and transported assets. Their production and spare-part supply need researchable application definitions. A colony must not receive them simply because its population appears on a body. Initial commissioning can consume imported modules rather than requiring the colony to manufacture the same modules before it can survive.

## Development path

1. Deploy an imported habitat and support kit with finite reserves and a small actual resident cohort.
2. Use local water, gases or other suitable resources to replace specific recurring shipments.
3. Add repair capacity and simple local processing while maintaining a replacement-material supply route.
4. Establish a specialized pilot industry justified by local resources or strategic demand.
5. Develop larger production, supporting services and workforce as population and transport permit.

This makes a small colony viable without immediately reproducing the homeworld's integrated economy. Its automated support machines are valuable because a developed industrial base can manufacture, maintain and replace them.

## Next implementation scope

The [ten-colonist support package](TenColonistSupportPackage.md) now records a provisional 44.675-tonne imported bill, power budget, service workload and 180-day consumable target using current human food and oxygen demand. Its additional utility allowances remain Draft. Define its researched assemblies and generic maintenance behavior before deployment can use it. Compare survival support with a separate industrial-outpost package before tuning broad colony economics.

The current [colonization processor](../../engine/src/main/java/com/spaceconquest/engine/combat/ColonizationProcessor.java) deploys the population capacity declared by installed colonization modules and consumes the host ship. Deployment still does not validate an actual transported resident cohort or a funded support package, so this small-colony model remains a draft. No simulation or balance test was run for this draft.
