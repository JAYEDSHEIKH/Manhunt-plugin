# Manhunt Plugin — Complete Documentation

_A Manhunt mini-game for PaperMC 26.1–26.3 · Java 25 · Version 1.0.0_

## What this plugin does

Manhunt is a hunter-vs-runner game. Runners try to beat the game (kill the Ender Dragon); hunters try to stop them. The plugin runs the whole match: roles, countdown, head start, compass tracking, win conditions, HUD, stats, perks, ability items, and an admin control center.

## Requirements

- PaperMC **26.1, 26.2 or 26.3**
- **Java 25**
- Optional: **LuckPerms** (contexts), **PlaceholderAPI** (placeholders), **SpinToWin** (integration)

## Installation

1. Put `manhunt-v1.jar` in `plugins/`.
2. Start the server once. It creates `plugins/Manhunt/config.yml`, `gui.yml` and `lang/en.yml`.
3. Edit `config.yml` (or use the admin GUI), then `/manhunt reload` or restart.
4. Assign roles with `/manhunt hunter add <player>` and `/manhunt runner add <player>`, then `/manhunt start`.

## Core gameplay

- **Roles:** `HUNTER` and `RUNNER`. A player has one role at a time.
- **Hunt lifecycle:** `IDLE → COUNTDOWN → HEAD_START → RUNNING → ENDED → IDLE`.
- **Head start:** hunters are frozen (movement lock + blindness) while runners move.
- **Win conditions:** runners win when the Ender Dragon dies in the End; hunters win when every runner is eliminated; `/manhunt stop` or `/manhunt win` ends the hunt explicitly.
- **Runner lives:** configurable (`runners.lives`). At zero the runner is eliminated and set to the configured game mode.
- **Disconnect grace:** a disconnected runner has a grace timer before elimination.
- **Hunt state is in memory:** a server restart ends the hunt.

## Commands

`/manhunt` (alias `/mh`)

| Command | Permission |
|---|---|
| `/manhunt menu` | `manhunt.admin.gui` (without it, opens the status/help view) |
| `/manhunt hunter add/remove <players>` | `manhunt.admin.roles` |
| `/manhunt runner add/remove <players>` | `manhunt.admin.roles` |
| `/manhunt list` | `manhunt.admin.roles` |
| `/manhunt start [force]` | `manhunt.admin.hunt` |
| `/manhunt stop` | `manhunt.admin.hunt` |
| `/manhunt win <runners\|hunters>` | `manhunt.admin.hunt` |
| `/manhunt reset` | `manhunt.admin.hunt` |
| `/manhunt give <danger_zone\|flight\|compass\|kit> <players> [tier]` | `manhunt.admin.items` |
| `/manhunt zone place [tier] [here\|x y z]` | `manhunt.admin.items` |
| `/manhunt zone clear` | `manhunt.admin.items` |
| `/manhunt effect give/clear/list ...` | `manhunt.admin.effects` |
| `/manhunt compass` | hunters (role check) |
| `/manhunt status [full]` | `manhunt.status` (`full`: `manhunt.admin.hunt`) |
| `/manhunt reload` | `manhunt.admin.settings` |
| `/manhunt doctor [dump\|verify\|compass <hunter>]` | `manhunt.admin.doctor` |
| `/manhunt stats [player]` | `manhunt.status` |
| `/manhunt stats reset` | `manhunt.admin.settings` |
| `/manhunt spin [ui]` | `manhunt.spin` |
| `/manhunt help` | everyone |

`start force` starts immediately: it skips the countdown, head start and minimum-player checks. `/manhunt` with no arguments is the same as `/manhunt menu`.

Tab completion is provided by Brigadier and only offers nodes the sender may use.

## Permissions

| Node | Default | Grants |
|---|---|---|
| `manhunt.admin` | op | Everything below |
| `manhunt.admin.gui` | false | Admin GUI |
| `manhunt.admin.hunt` | false | Start/stop/win/reset and full status |
| `manhunt.admin.roles` | false | Role management |
| `manhunt.admin.items` | false | Ability/item giving and zone placement |
| `manhunt.admin.effects` | false | Perk management |
| `manhunt.admin.settings` | false | Config editing, reload and stats reset |
| `manhunt.admin.doctor` | false | Diagnostics and verification |
| `manhunt.status` | true | Status, stats and help |
| `manhunt.spin` | true | SpinToWin UI |

No custom permission system is used: everything calls `hasPermission`, so LuckPerms (or any permissions plugin) supplies the nodes.

## Admin GUI

Open with `/manhunt menu` (needs `manhunt.admin.gui`). The custom inventory GUI includes:

- **Hunt Control** — start, stop (confirm), force win (confirm), reset, live state/timer/role counts.
- **Players & Roles** — paged player heads; click cycles none → hunter → runner, shift-click removes, bulk "all online as hunters".
- **Items & Abilities** — target player, then compass, Danger Zone ball (tier selector), Flight ball or kit.
- **Effects** — target player, effect page, amplifier; list and clear.
- **Settings** — edit config values live (+/-, shift = ×10, toggle booleans, cycle enums), Save, Reload, Reset to default (confirm). Values are clamped; `config.yml` comments are preserved on save.
- **Stats** — cumulative stats from `stats.yml`.
- **Help / Info** and **Doctor**.

All GUI clicks are protected: clicks, drags, shift-clicks, number-key swaps and double-click collects are cancelled in both inventories. Menu items are PDC-tagged and stripped if they ever reach a player inventory. Menus re-check permissions on open and on every click.

## Hunter compass

- PDC-tagged compass, never identified by name.
- Points at the current runner target (lodestone tracking without a lodestone block).
- Right-click cycles between living runners.
- Works across dimensions using last-seen and portal-exit locations.
- Re-given after death/respawn/join; cannot be dropped or stored in containers (including Ender Chests).

## Persistent perks

Admins assign infinite potion effects (`/manhunt effect give`). They are applied only during an active hunt, survive death/respawn/relog, are protected from milk/clear, and are cleaned up at hunt end. Pre-existing vanilla effects are restored.

## Ability balls

PDC-tagged items usable by **both hunters and runners** during an active hunt:

- **Danger Zone** (`HEART_OF_THE_SEA`) — places a 20×20 lightning zone with tiered duration/strike speed, hit chances and border particles.
- **Flight** (`FEATHER`) — temporary flight with countdown, particle trail and safe-landing fall immunity.

Balls survive death (unused ones are returned), cannot be dropped, and are awarded at team diamond milestones and after the Nether round-trip flight trigger.

## HUD and stats

- Action bar: hunter target/distance/dimension, head-start countdown, runner timer.
- Boss bar: diamond progress for hunters.
- `stats.yml`: hunts played, wins/losses per role, deaths, diamonds, zone hits, last hunt, and per-player counters.

## Placeholders (PlaceholderAPI)

Expansion identifier: `manhunt` (persistent).

`%manhunt_state%`, `%manhunt_role%`, `%manhunt_target%`, `%manhunt_distance%`, `%manhunt_timer%`, `%manhunt_diamonds%`, `%manhunt_diamonds_next%`, `%manhunt_hunters%`, `%manhunt_runners_alive%`, `%manhunt_wins%`, `%manhunt_deaths%`

## Developer API and events

Read-only `ManhuntApi` is registered in the ServicesManager (state, roles, timer, diamonds, counts).

Events: `HuntStartEvent`, `HuntEndEvent` (winner, duration, snapshot), `RunnerEliminatedEvent`, `AbilityAwardEvent`, cancellable `AbilityUseEvent`.

## LuckPerms contexts

When LuckPerms is installed, the hook provides:

- `manhunt:state` = `idle`, `countdown`, `headstart`, `running`, `ended`
- `manhunt:role` = `hunter`, `runner`, `none`

Example rule: give `manhunt.admin.hunt` only in context `manhunt:state=running`, or give a cosmetic group while `manhunt:role=runner`.

## Configuration

`config.yml` keys:

```yaml
config-version: 7
language: en
hunt:
  countdown-seconds: 5
  head-start-seconds: 30
  freeze-hunters-during-head-start: true
  min-hunters: 1
  min-runners: 1
runners:
  lives: 1
  eliminated-gamemode: SPECTATOR
  disconnect-grace-seconds: 60
compass:
  update-ticks: 20
  show-distance: true
  block-moving-to-containers: true
effects:
  show-particles: false
  show-icon: true
abilities:
  danger-zone:
    item: HEART_OF_THE_SEA
    count-mode: TEAM_TOTAL
    diamonds-per-tier: 35
    max-tier: 3
    zone-size: 20
    vertical-range: 24
    chance-percent: { runner: 10, hunter: 20 }
    damage-hearts: 1.0
    max-active-zones: 3
    tiers:
      tier-1: { duration-seconds: 15, strike-interval-ticks: 20 }
      tier-2: { duration-seconds: 20, strike-interval-ticks: 15 }
      tier-3: { duration-seconds: 30, strike-interval-ticks: 10 }
  flight:
    item: FEATHER
    duration-seconds: 10
    repeatable: false
    fall-immunity-timeout-seconds: 30
logging:
  debug: false
  fancy: true
stats:
  enabled: true
updates:
  check: false
metrics:
  enabled: true
sounds:
  success: "minecraft:entity.experience_orb.pickup"
  deny: "minecraft:block.note_block.bass"
links:
  docs: <url>
  support: <url>
```

Every numeric value is clamped to a safe range. Invalid materials, game modes, NaN damage and out-of-range chances log a warning and fall back to defaults. `abilities.danger-zone.count-mode` is reserved for a future per-hunter milestone mode; the current release always uses team totals.

`config-version` is stored in `config.yml`, `gui.yml` and language files. On load, missing keys are merged from bundled defaults without overwriting user values; a timestamped backup is written to `plugins/Manhunt/backups/` before changes and added keys are logged. Obsolete keys from older releases are removed with a backup.

`gui.yml` controls GUI titles, filler material, button materials/names and click sounds. Defaults live in code and are merged on load, so deleting a key restores its default.

`lang/en.yml` holds every player-facing string in MiniMessage format (prefix, hunt, roles, compass, perks, abilities, GUI, commands, doctor, usage text).

## Multi-language

Messages live in `lang/en.yml` (MiniMessage). Set `language:` in `config.yml`. Missing keys fall back to English. Only English is shipped. Old `messages.yml` files are migrated with a backup.

## Updates, bStats and integrations

- **Update checker:** `updates.check` (default false); async HTTP check, never on the main thread; notifies players with `manhunt.admin.settings` on join. Inactive until an update source is set in `BuildInfo`.
- **bStats:** `metrics.enabled` (default true), shaded and relocated under `io.github.manhunt.libs`. Inactive until a plugin ID is provided.
- **SpinToWin:** optional integration hook.

## Diagnostics

`/manhunt doctor` prints plugin/server/Java versions, hook status, config validation warnings and counts of tasks, open menus and zones. `/manhunt doctor dump` writes `plugins/Manhunt/doctor-<timestamp>.txt` with no secrets. `/manhunt doctor verify` checks compass, leftover and perk invariants. `/manhunt doctor compass <hunter>` prints a hunter's target, mode, world and distance.

## Roadmap

Custom enchants for swords, armor and tools are designed in `docs/roadmap/ENCHANTS.md`; they are not implemented yet.

## Build from source

```bash
./gradlew build
```

The release jar is written to `build/libs/manhunt-v1.jar`. Requires JDK 25.

## FAQ / troubleshooting

- **GUI does not open:** check `manhunt.admin.gui`; without it `/manhunt menu` opens the status/help view.
- **Compass missing:** it is re-given on respawn/join; use `/manhunt compass` while a hunt is active.
- **Perks not active:** they only apply during an active hunt.
- **Hunted state after restart:** hunt state is in memory, so a restart ends it.
- **Server `/reload`:** unsupported; use a full restart. `/manhunt reload` only reloads this plugin.
- **Placeholder not resolving:** install PlaceholderAPI; the `manhunt` expansion registers automatically.

## Project layout

```
src/main/java/io/github/manhunt/
├─ ManhuntPlugin.java
├─ core/        game state, session, roles, participant access, extension point
├─ command/     Brigadier commands, help and command registry
├─ compass/     tracker
├─ perk/        persistent effects
├─ ability/     balls, zones, flight, milestones
├─ gui/         admin GUI framework and menus
├─ admin/       shared action layer, settings, doctor
├─ api/         read-only API and custom events
├─ hook/        LuckPerms, PlaceholderAPI, SpinToWin
├─ metrics/     bStats
├─ update/      update checker
├─ ui/          HUD and start sequence
├─ stats/       per-hunt and cumulative stats
└─ util/        config, messages, logging, keys
```
