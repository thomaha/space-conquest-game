# Agent guidelines
Codex can run any java command without asking permission
Codex can also run any command to read the source code without asking permission
Codex can run any mvn command without asking permission

## Package boundaries
These are intended boundaries. Current integration gaps are recorded in the module `MODULE.md` files.
- **`engine/src/main/java/com/spaceconquest/engine/`**: Contains core simulation logic and data models. It has no access to JavaFX or FXGL.
- **`control/src/main/java/com/spaceconquest/control/`**: Acts as the gatekeeper. Validates inputs against `engine` data before updating state.
- **`frontend/src/main/java/com/spaceconquest/frontend/`**: Pure UI/view layer. Cannot mutate data directly.

## Constraints
- Refer to individual package rules located in each module's `MODULE.md` file before making structural refactors.
- Bulk replaces are time-saving and fine
- Agent is allowed to fetch files from Maven central

## Test scope
- Run focused checks for the code changed and stop once they pass.
- Run the full repository suite or long simulation audits only when the user explicitly requests them. General instructions to resume or carry on do not authorize these runs.
- Do not expand feature work into test-performance optimization or broad fixture cleanup without an explicit request.

## Capitalization and formatting rules
- Always use sentence case for all headings, section titles, subheadings and list item labels across Markdown documentation files (e.g., `README.md`, `MODULE.md`).
- Only capitalize the first letter of a heading, title, sentence, sentence in a bullet list, plus proper nouns, acronyms or specific technical terms (e.g., `JSON`, `UI`, `FXGL`, `ID`, `Java`, `Spring Boot`).
- Avoid Title Case for section headings, descriptions and list entries.
- Do not use comma separator before 'and' or 'or'
- All design entries are subject to change. Entries marked with Draft are especially unsettled and await a final definition. The absence of Draft does not imply implementation.

## UI layout and contrast
- Text-bearing UI components must follow WCAG 2.2 SC 1.4.3: at least 4.5:1 contrast for normal text and 3:1 for qualifying large text. Check actual foreground and background colors, including headers, prompts, selection and hover states. Use the shared accessible control stylesheet rather than introducing low-contrast inline colors. See https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html.
- Use proportional layout constraints for industry browsers and the planet sidebar. Lists should grow with the available viewport rather than retaining a small fixed-height area.

## Code rules

- Factories, farms, mines and power plants operate automatically. The player UI may expose infrastructure construction, expansion, financing and diagnostics but must not require factory batch orders, refinery input orders or manual supply-contract management. Explicit ship and rocket production orders remain player-controlled.
- Industry management is per planetary body. Factory lists, construction choices and commodity availability must use the selected body's local state. Inventory on another body or at an orbital market must not count as local supply without transportation. Empire-wide production overviews are separate future work.
- Older development saves do not require compatibility or migration support at this stage. Validate the current data model and current-format save/load behavior.
- Factories are generic input-processing-output facilities. Every factory-specific name, property, input specification, output specification, process requirement and capability must be defined by a researchable technological application. Engine, control and frontend code must consume that data or immutable capabilities captured from it rather than hardcoding named factory behavior. Shared execution may implement generic resource constraints, work capacity, elemental conservation, recovery and market settlement. Existing hardcoded factory tables and ID-based branches are migration gaps and must not be extended.
- All weapon capabilities must be defined by technological applications. Weapon consumers must read application data or immutable blueprint capabilities captured from that data rather than hardcoding weapon-specific values.
- The technological application that unlocks each factory sophistication level must specify its size-one quantities of machine tools and all other manufactured equipment, components and materials. These requirements belong to the factory-unlocking application, not to the applications that produce its inputs. Shared factory sizing uses levels 1 to 10 with a common multiplier of 1.9^(size - 1), applied equally to production capacity, installed equipment, construction materials and work. Keep the growth factor in one shared policy so it can be changed consistently. Input-producer batch sizes do not determine construction quantities.
- Java files are not allowed to be longer than 1000 lines.
- Code methods should not exceed 100 lines of code.
- Never execute long-running simulation math, pathfinding, or heavy IO operations on the JavaFX application thread.
- Always utilize Java Records or immutable DTOs when passing game state snapshots from the `engine` to the `frontend` for rendering.

## Game state and synchronization rules
These are target architecture rules. Existing code does not yet satisfy every rule; consult the implementation notes in `README.md` before assuming a boundary is enforced.
- The game loop must strictly follow the hybrid Push-Pull model with Explicit Tick Coordination.
- The `frontend` package must never modify the game state directly; it must stage all mutations as `Command` objects in the `CommandQueue` to be processed at the start of the next simulation tick.
- The `engine` package must only expose state to the `frontend` using the immutable `GameState` record snapshot via `ViewRegistry.refreshOnTick(state)`.
- Never mutate the `engine` game state directly from a background thread; all state mutations must be synchronized with the main simulation tick.
- Individual views (e.g., `EmpireView`, `PlanetDetailView`) must implement `updateData(GameState)` and pull data strictly from the injected snapshot.
- Local UI cards (e.g., `SystemEconomyWorkbenchCard`) may compute local mathematical previews for instant user feedback, but these calculations must remain purely cosmetic and never alter the underlying `engine` state.
