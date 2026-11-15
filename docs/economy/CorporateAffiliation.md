# Corporate affiliation

## Current behavior

Corporations normally affiliate with an empire, and many economic systems use that affiliation to resolve corporate investment, pricing, taxes, market access, logistics, research ownership and sensor sharing. A null or blank `Corporation.empireId` is recognized as independence by the diplomatic and investment paths described below, but broader economic processing still assumes affiliation in places.

Typed relations, proposals, pacts and war records distinguish corporate participants from empires. Independent corporations are visible in the diplomacy view. A landless corporation with no operating assets survives a normal daily tick, and current-format saves preserve its independent affiliation and typed diplomatic state.

## Intended direction

Corporations may remain affiliated with an empire or may operate independently of every empire. An independent corporation is a sovereign actor even when it controls no territory. It may enter the full treaty and war system, and some independent corporations may resort to piracy against selected nations. This extends both the corporation ownership model and the diplomacy participant model; it is not solved by adding a separate corporation list to the UI.

## Implementation boundary

Before adding independent corporations with operating assets or production to campaign data, update economic paths to handle an independent owner without borrowing an empire treasury, tax account, market permissions, technology pool or research workforce. For now, automatic investment and player-requested asset investment are rejected for independent corporations because the current gates use the controlling empire's territory and technology. Independent corporations are not charged an empire corporate tax and have no municipal recipient for such tax. Treat the other empire-provided capabilities as unavailable unless a separate rule grants them.

Diplomatic relations, proposals, pacts and war declarations identify participant types as well as IDs so an empire ID cannot collide with a corporation ID. Relation changes, treaty proposal and acceptance commands and formal war start and end commands support independent corporations. Affiliated corporations are not separate diplomatic actors. Empire-versus-empire declarations retain the existing justification, civilian penalty and corporate trust calculations. A war involving an independent corporation is recorded and changes the diplomatic tier, but corporation-specific reputation or domestic penalties are not modeled.

Piracy remains separate from formal diplomacy and does not automatically change a relation to `TOTAL_WAR`. A pirate base can identify an independent corporation as its sponsor, store target empire IDs and configure a daily extortion limit. A positive limit triggers at most one raid per day, rotating through eligible target companies with active freight routes; a zero limit disables automatic raids. Each raid uses the existing 20% reserve cap and never takes more than the configured limit. The espionage view displays sponsor, target and limit values from the current snapshot. Player-issued extortion commands remain available independently of the automatic limit.

Pirate bases can be loaded from scenario data and extort only after a targeted corporation has an active freight route with an assigned freighter. The contemporary Sol fixture starts without independent spacefaring corporations or pirate bases; they should enter a campaign only after its technology and infrastructure make space operations plausible. The fixture itself is not currently selectable in the game menu.

## Affected areas

The current dependency audit found direct empire lookups in corporate investment, supply pricing, profit taxation, market demand, economic ownership, household settlement, factory development, research knowledge, ship operations and logistics. `DiplomacyView` lists independent corporations and stages typed treaty and war commands, but UI presentation does not make their economic systems independent. Do not add independent corporations with operating assets until those economic dependencies are addressed.
