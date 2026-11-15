# Planet and system navigation

## Contextual ownership

Planetary industry belongs in the selected planet's view. Refining remains part of industry and should not need a separate top-level page. Terraforming is a planet action and is offered for a controlled body only after the empire researches planetary geoengineering.

Orbital stations orbiting a body appear in that planet's view. The system view lists all stations in an explored system, including stations in free orbit that are not associated with a planet. Station details use the current game snapshot.

Corporations are listed under their affiliated empire. The current corporation model requires an empire affiliation. Independent corporations are a future model extension and may need their own diplomacy interactions. Megastructures remain deferred from this navigation pass.

## Research and command gate

`planetary_geoengineering` is a researchable technology with industrial production as a prerequisite. The planet view offers the action only for a controlled system after research. `StartTerraformingProjectCommand` repeats the research, control and treasury checks when the command is applied so a stale or non-UI command cannot bypass those conditions.

## View placement

The planet overview owns station summaries and the entry point to geoengineering controls for the selected body. The system map owns the list of orbital stations in the selected explored system. Research and industry remain on their existing views. Do not add duplicate global pages for refining or planet-specific terraforming actions.
