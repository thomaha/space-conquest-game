# Homeworld industrial depth

The initial industrial mix should vary with the chosen start, seeded randomness, planetary geology and race type. See [Starting conditions and variation](StartingConditions.md) for the recorded design direction and guidance for current adjustments.

## Design objective

A developed homeworld should remain overwhelmingly more valuable as a complete industrial and social base than a young space colony for a long period. Its accumulated mines, refineries, power, chemical suppliers, machinery, transport, services and trained workforce represent substantial prior investment. Reproducing that installed capacity elsewhere should require expensive shipments, local construction and sustained development.

This is a design objective, not a measured balance result. Current material chains establish parts of the mechanism but do not demonstrate a particular number of years or credits needed for a colony to approach homeworld capabilities.

## Development model

Small starting settlements need [highly automated micro-industry](../industry/ColonyMicroIndustry.md) for support. The draft defines compact, process-limited equipment with shared technical service work and continued imported-parts dependence. Its small-crew operating conditions differ from bulk industrial plants.

- Young settlements import machinery, specialized materials and consumables from established industry.
- Local investment starts with a few useful activities supported by deposits, people, power and transport.
- Imported seed equipment establishes suppliers that can gradually reduce dependence on later imports.
- New capacity requires actual delivered materials, work, labor, research and operating supplies.
- Utilities, life support and maintenance impose recurring demand; recycling recovers only part of already-owned assets.
- Skilled population, supporting services and research capacity require calibration alongside physical capital.

Rich deposits, propellant sources, transit positions and strategic locations can give colonies an early specialized role. The intended long-lived disparity concerns the cost of reproducing a broad integrated homeworld economy. Researched technology and transport improvements can gradually change that cost.

## Current foundations

Application-defined machinery, material bills, shared sizes, paid construction, local stock and actual cargo delivery already distinguish an installed facility from a research unlock. The growing process catalog adds physical upstream dependencies. Public material spending maintains asset pools and returns finite scrap.

For example, a size-one [ferrochromium plant](../industry/AlloyingAndZinc.md) requires 43,365 t of declared construction materials and installed machinery plus a 1,000-person operating crew. That excludes power plants, supporting mines, coke production, upstream manufacturing, construction tools, transport, wages and operating reserves. Recreating its whole supporting district costs more than delivering one furnace bill.

Opening homeworld assets are scenario endowments representing prior development. The Contemporary Terran district uses [opening industry data](../../engine/src/main/resources/opening_industry.json) and derives supplier capacity from applications. Ordinary colony deployment must not automatically receive that developed district.

## Observed gaps

The [colony deployment command](../../control/src/main/java/com/spaceconquest/control/command/ColonizePlanetCommand.java) updates population, fleet and empire control without invoking homeworld industry seeding. It does not clone those factories. The [colonization processor](../../engine/src/main/java/com/spaceconquest/engine/combat/ColonizationProcessor.java) deploys the capacity declared by installed colonization modules and consumes the host ship. Full material-funded settlement setup, habitats, utilities and landing equipment are not represented by that path.

Historical public-building stock is not populated as an opening municipal material inventory. Public service levels still follow the budget model rather than delivered assets. Many applications retain generic machinery families and provisional engineering generations. Construction rates, training, maintenance, energy, prices and transport need coordinated calibration before claiming the intended long-term disparity.

## Next evidence

The [ten-colonist support package](../industry/TenColonistSupportPackage.md) provides a first Draft survival-support bill: 44.675 tonnes before the lander, propellant, shielding or industrial production. Its solar site assumptions and unresolved deployment behavior are explicit. A separate industrial-outpost bill remains to be defined. Identify imported equipment, habitats, power, life support, transport, startup reserves, staffing and recurring supplies. These expose development choices before changing balance values.

A later focused comparison can measure colony development against the existing homeworld endowment, including bottlenecks and import dependence. Broad campaign equilibrium and long simulations require an explicit request. No such simulation was run for this note.
