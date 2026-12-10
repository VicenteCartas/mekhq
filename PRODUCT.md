# Product

<!-- impeccable:product-schema 1 -->

## Platform

desktop

MekHQ 2 is a desktop-only Java application. Its UI runs in MegaMek 2's single native libGDX window (`GpuHost`
scenes), not in a browser and not on mobile.

## Users

- **Primary today:** veteran MekHQ players who already know how to run a long BattleTech mercenary or house
  campaign: managing the TO&E, personnel, repairs, finances and contracts, and fighting the battles in MegaMek.
- **Growth audience:** BattleTech players who know the universe, the factions and the tabletop or video games, but have
  never played MekHQ, or bounced off it. They should be able to start a campaign and understand what they are doing
  without first learning MekHQ's options and tables.

## Product Purpose

MekHQ is a campaign manager for BattleTech: it runs a unit's life between battles (people, units, repairs, money,
contracts and travel across the Inner Sphere) and hands battles to MegaMek. MekHQ 2 rebuilds the whole UI on MegaMek
2's libGDX kit so that running a campaign feels like playing a game rather than operating a database front end.

Success: more people play MekHQ, because a BattleTech player can found a company and reach their first contract
through screens that feel like a game, while veterans lose none of the depth.

## Positioning

The only campaign layer for BattleTech that is wired directly to MegaMek's battles and to the full BattleTech universe
data (systems, factions, eras and borders over time, units, ranks). MekHQ 2 shows that universe as a place: a 3D
command post with a holotable, a 3D star map with borders that change over time, and a 3D TO&E, instead of tabs and
tables.

## Operating Context

- Long campaigns played over many sessions; a day advances at a time; battles go to MegaMek 2 and come back.
- The experimental entry point on the start screen ("HQ (Experimental)") opens the command post hub
  (`mekhq.gui.gdx.hub.CampaignHub`) with the star map, war table, TO&E and transmissions.
- Starting a campaign currently runs `DataLoadingDialog`: a preset picker, the campaign options tree, then
  initialization into an empty campaign. MekHQ 2 replaces it with a game-like setup flow (see the open decisions below).

## Capabilities and Constraints

- **No Swing in the end state.** MekHQ 2 removes all Swing, as MegaMek 2 did. Swing screens may only be bridges
  while a screen is being ported.
- **Desktop only.**
- **Visual source:** MegaMek 2's design tokens (`megamek/resources/megamek/client/ui/design/design-tokens.json`) and
  its libGDX UI kit. Missing generic widgets go into MegaMek's kit so both apps share them.
- **More game than MegaMek 2.** MegaMek 2's start screen feels like a game, but its lobby still feels like an app.
  MekHQ 2 keeps the game feeling in every step, including setup, management and option screens.
- Every campaign option stays reachable, but behind good defaults: presets and essential choices first, tuning under
  Customize, rare and experimental options under a collapsed Advanced section.
- **Decided setup flow (new campaign):** a "starting point" sequence on the 3D star map, then founding the company:
  1. When: choose an era on the timeline; the map shows that date's borders. Presets that pin a date become featured
     starting points.
  2. Who: choose a realm on the map, or Mercenary or Pirate.
  3. Where: choose the home system, with suggested systems highlighted (faction capital, hiring halls, mercenary
     capital).
  4. Identity: company name, camouflage and insignia.
  5. Rules: ruleset presets as cards; Customize for the full options; Advanced collapsed.
  6. Founding force (new; the old flow starts with no people or units).
  7. Arrival: an orbital drop into the hub at the home system, where the first transmissions play.
- **Open decision:** whether the founding-force step is in the first version of the setup flow or comes later.

## Brand Commitments

- No official BattleTech product logo anywhere. Faction names and faction emblems are allowed.
- MekHQ's own name and the MegaMek project's identity stay.

## Evidence on Hand

- Universe data: `MekHQ/data/universe` (systems in `canon_systems.zip`, factions, eras, ranks).
- Faction emblems: drawn by `mekhq.gui.gdx.hub.FactionEmblems`.
- 3D assets: `MekHQ/data/models` (`hq/holotable.glb`, board, buildings, effects and units).
- Existing hub pieces to build on: `StarMapView`, `TimeScrubber`, `BorderHistory`, `TerritoryField`, `OrbitalDrop`,
  `TransmissionView`, `ToeView`, `WarTableView`.
- Campaign presets: `CampaignPreset` (title, description, date, faction, planet, rank system, GM mode, game and
  campaign options, skills and abilities).
- Port plan: `docs/libgdx-ui-port-plan.md`.
- No player research, testimonials or usage metrics exist; do not invent them.

## Product Principles

1. **Play, don't configure.** Each step is a decision a commander makes in the world (when, who, where, what force),
   not a form field.
2. **Good defaults first.** Every screen works without changes; depth lives behind Customize and Advanced.
3. **Show the universe.** Prefer the star map, the holotable and the force itself to lists and tables.
4. **Veterans lose nothing.** Every option and capability stays reachable, and fast paths exist for experts.
5. **One kit, two apps.** Build on MegaMek 2's tokens and libGDX kit, and push generic pieces back into it.
