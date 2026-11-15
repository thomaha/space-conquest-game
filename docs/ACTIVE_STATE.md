# Active Task State
- **Last Goal:** check that space ships and orbitals are displayed well on the galaxy view

## Approved Plan:
1. **Trace the galaxy-view render path** for stations and fleets: confirm which saved position, parent body, and orbital state each marker uses, and identify any missing or stale data.
2. **Check representative views**—surface/orbit stations, moving ships, and multiple objects at one site—for clear placement, visibility, and overlap; compare displayed locations with the simulation’s saved geometry.
3. **Make one focused display correction and add regression tests** for those cases, including reload and movement. Keep rendering changes separate from station-placement or travel rules unless a demonstrated mismatch requires a fix.