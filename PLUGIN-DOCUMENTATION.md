# Manhunt Plugin — Complete Documentation

_A Manhunt mini-game for PaperMC 26.1–26.3 · Java 25 · Version dev-beta-6_

## What this plugin does

Manhunt is a hunter-vs-runner game. Runners try to beat the game (kill the Ender Dragon); hunters try to stop them. The plugin runs the whole match: roles, countdown, head start, compass tracking, win conditions, HUD, stats, perks, ability items, and an admin control center.

## Requirements

- PaperMC **26.1, 26.2 or 26.3**
- **Java 25**
- Optional: **LuckPerms** (contexts), **PlaceholderAPI** (placeholders), **SpinToWin** (integration)

## Installation

1. Put `26.3/manhunt-dev-beta-6.jar` in `plugins/`.
2. Start the server once. It creates `plugins/Manhunt/config.yml`, `gui.yml` and `lang/en.yml`.
3. Edit `config.yml` (or use the admin GUI), then `/manhunt reload` or restart.
4. Assign roles with `/manhunt hunter add <player>` and `/manhunt runner add <player>`, then `/manhunt start`.

## Core gameplay

- **Roles:** `HUNTER` and `RUNNER`. A player has one role at a time.
- **Hunt lifecycle:** `IDLE → COUNTDOWN → HEAD_START → RUNNING → ENDED → IDLE`.
- **Head start:** hunters are frozen (movement lock + blindness) while runners move.
- **Win conditions:** runners win when the Ender Dragon dies in the End; hunters win when every runner is eliminated; `/manhunt stop` ends with no winner.
- **Runner lives:** configurable (`runners.lives`). At zero the runner is eliminated and set to the configured game mode.
- **Disconnect grace:** a disconnected runner has a grace timer before elimination.
- **Hunt state is in memory:** a server restart ends the hunt.

## Commands

`/manhunt` (alias `/mh`)

| Command | Permission |
|---|---|
| `/manhunt` or `/manhunt menu open` | `manhunt.admin.gui` (falls back to status/help view) |
| `/manhunt hunter add/remove <players>` | `manhunt.admin.roles` |
| `/manhunt runner add/remove <players>` | `manhunt.admin.roles` |
| `/manhunt list` | `manhunt.admin.roles` |
| `/manhunt start`, `/manhunt stop` | `manhunt.admin.hunt` |
| `/manhunt effect give/clear/list ...` | `manhunt.admin.effects` |
| `/manhunt reload` | `manhunt.admin.settings` |
| `/manhunt status` | `manhunt.status` |
| `/manhunt compass` | hunters (role check) |
| `/manhunt help` | `manhunt.status` |
| `/manhunt doctor [dump]` | `manhunt.admin.doctor` |
| `/manhunt debug ...` | `manhunt.debug` |

## Permissions

| Node | Default | Grants |
|---|---|---|
| `manhunt.admin` | op | Everything below |
| `manhunt.admin.gui` | false | Admin GUI |
| `manhunt.admin.hunt` | false | Start/stop/reset |
| `manhunt.admin.roles` | false | Role management |
| `manhunt.admin.items` | false | Ability/item giving |
| `manhunt.admin.effects` | false | Perk management |
| `manhunt.admin.settings` | false | Config editing |
| `manhunt.admin.doctor` | false | Diagnostics |
| `manhunt.debug` | op | Developer commands |
| `manhunt.status` | true | Status/help |

No custom permission system is used: everything calls `hasPermission`, so LuckPerms (or any permissions plugin) supplies the nodes.

## Admin GUI

Open with `/manhunt` or `/manhunt menu open` (needs `manhunt.admin.gui`). The custom inventory GUI includes:

- **Hunt Control** — start, stop (confirm), force win (confirm), reset, live state/timer/role counts.
- **Players & Roles** — paged player heads; click cycles none → hunter → runner, shift-click removes, bulk "all online as hunters".
- **Items & Abilities** — target player, then compass, Danger Zone ball (tier selector), Flight ball or kit.
- **Effects** — target player, effect page, amplifier; list and clear.
- **Settings** — edit config values live (+/-, shift = ×10, toggle booleans, cycle enums), Save, Reload, Reset to default (confirm). Values are clamped; `config.yml` comments are preserved on save.
- **Stats** — cumulative stats from `stats.yml`.
- **Debug** (only when enabled and permitted) — scenarios, dummies, verify, state, zone simulation, stats, logging, and the debug enable toggle. Registered through a GUI extension hook so debug can be removed without touching the GUI core.
- **Help / Info** and **Doctor**.

All GUI clicks are protected: clicks, drags, shift-clicks, number-key swaps and double-click collects are cancelled in both inventories. Menu items are PDC-tagged and stripped if they ever reach a player inventory. Menus re-check permissions on open and on every click.

## Hunter compass

- PDC-tagged compass, never identified by name.
- Points at the current runner target (lodestone tracking without a lodestone block).
- Right-click cycles between living runners.
- Works across dimensions using last-seen and portal-exit locations.
- Re-given after death/respawn/join; cannot be dropped or stored in containers (including Ender Chests).
- Dummies can be compass targets.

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
- `stats.yml`: hunts played, wins/losses per role, deaths, diamonds, zone hits, last hunt.

## Placeholders (PlaceholderAPI)

Expansion identifier: `manhunt` (persistent).

`%manhunt_state%`, `%manhunt_role%`, `%manhunt_target%`, `%manhunt_distance%`, `%manhunt_timer%`, `%manhunt_diamonds%`, `%manhunt_diamonds_next%`, `%manhunt_hunters%`, `%manhunt_runners_alive%`, `%manhunt_wins%`, `%manhunt_deaths%`

Dummies never appear in per-player placeholders.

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
config-version: <int>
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
debug:
  commands-enabled: false
updates:
  check: false
metrics:
  enabled: true
links:
  docs: <url>
  support: <url>
```

Every numeric value is clamped to a safe range. Invalid materials, game modes, NaN damage and out-of-range chances log a warning and fall back to defaults.

`config-version` is stored in `config.yml`, `gui.yml` and language files. On load, missing keys are merged from bundled defaults without overwriting user values; a timestamped backup is written to `plugins/Manhunt/backups/` before changes and added keys are logged.

`gui.yml` controls GUI titles, filler material, button materials/names and click sounds. Defaults live in code and are merged on load, so deleting a key restores its default.

`lang/en.yml` holds every player-facing string in MiniMessage format (prefix, hunt, roles, compass, perks, abilities, debug, GUI, verify, usage text).

## Multi-language

Messages live in `lang/en.yml` (MiniMessage). Set `language:` in `config.yml`. Missing keys fall back to English. Only English is shipped. Old `messages.yml` files are migrated with a backup.

## Updates, bStats and integrations

- **Update checker:** `updates.check` (default false); async HTTP check, never on the main thread; notifies players with `manhunt.admin.settings` on join. Inactive until an update source is set in `BuildInfo`.
- **bStats:** `metrics.enabled` (default true), shaded and relocated under `io.github.manhunt.libs`. Inactive until a plugin ID is provided.
- **SpinToWin:** optional integration hook.

## Diagnostics

`/manhunt doctor` prints plugin/server/Java versions, hook status, config validation warnings and counts of tasks, open menus, zones, dummies and the debug flag. `doctor dump` writes `plugins/Manhunt/doctor-<timestamp>.txt` with no secrets.

## Debug suite (temporary, `manhunt.debug`)

Enable with `debug.commands-enabled: true` (runtime-checked; `/manhunt reload` applies it). `/manhunt debug` or `/manhunt debug help [group]` opens the clickable help menu (groups: Scenarios, Game, Items, Checks, Tools, Tips). `/manhunt debug menu` opens the debug GUI.

**Full command tree**

```
/manhunt debug menu
/manhunt debug help [scenarios|game|items|checks|tools|tips]

/manhunt debug scenario runner [count]
/manhunt debug scenario hunter [count]
/manhunt debug scenario portal
/manhunt debug scenario diamonds
/manhunt debug scenario flight
/manhunt debug scenario stop

/manhunt debug dummy spawn <hunter|runner> [count]
/manhunt debug dummy tp <n|all> <overworld|nether|end|here>
/manhunt debug dummy list
/manhunt debug dummy clear

/manhunt debug give <danger_zone|flight|compass|kit> <players> [tier]

/manhunt debug state
/manhunt debug start
/manhunt debug win <runners|hunters>
/manhunt debug reset

/manhunt debug zone [tier] [here|<x> <y> <z>]
/manhunt debug zone clear
/manhunt debug zone-sim <runs>

/manhunt debug verify
/manhunt debug verify auto <on|off>

/manhunt debug stats <dump|reset>
/manhunt debug logs debug <on|off>
/manhunt debug flight <player> [seconds]
/manhunt debug compass info <hunter>
```

**What each group does**

- **Scenarios** set up a complete test in one command: roles are assigned, dummies spawn 12–20 blocks away, in-memory overrides are applied (3s countdown, 5s head start, 3 diamonds/tier), the hunt starts, and a “check this” list is printed. `scenario stop` clears dummies, overrides and hunt state.
- **Game** covers `start` (skips countdown/head start and minimum counts), `win runners|hunters` (real end sequence), `reset` (hard cleanup) and `state` (roles, targets, diamonds, milestone, Nether flags, zones, fall immunity, perks, dummies).
- **Items** covers `give` (balls, compass, or a kit), `zone` placement by tier and location, `zone clear`, `zone-sim` (rolls the configured hit chances), and `flight`.
- **Checks** covers `verify` (compass counts, leftovers while IDLE, assigned perks active) and `verify auto on|off` (runs 2 ticks after respawn, world change or role change).
- **Tools** covers `stats dump|reset`, `logs debug on|off`, and `compass info <hunter>`.
- **Tips** lists useful vanilla commands such as `/execute in minecraft:the_nether run tp @s ~ ~ ~` and `/kill`.

Debug code lives in `io.github.manhunt.debug`; hooks outside it are marked `// TODO(remove-debug)`. Dummies are PDC-tagged zombies removed on scenario stop, hunt reset, plugin disable and orphan cleanup.

## Custom enchant design

`ENCHANTS.md` contains the planned custom enchant list for swords, armor and tools, with levels and per-item slot mapping. It is a design document; these enchants are not implemented in the current build.

## Build from source

```bash
./gradlew build
```

The jar is written to `build/libs/`. Requires JDK 25.

## FAQ / troubleshooting

- **Debug commands missing:** set `debug.commands-enabled: true`, run `/manhunt reload`, and make sure you have `manhunt.debug`. They are subcommands of `/manhunt`, so they do not appear in the `/` list.
- **GUI does not open:** check `manhunt.admin.gui`; without it `/manhunt` opens the status/help view.
- **Compass missing:** it is re-given on respawn/join; use `/manhunt compass` while a hunt is active.
- **Perks not active:** they only apply during an active hunt.
- **Hunted state after restart:** hunt state is in memory, so restart ends it.
- **Server `/reload`:** unsupported; use a full restart. `/manhunt reload` only reloads this plugin.
- **Placeholder not resolving:** install PlaceholderAPI; the `manhunt` expansion registers automatically.

## Project layout

```
src/main/java/io/github/manhunt/
├─ ManhuntPlugin.java
├─ core/        game state, session, roles, participant access
├─ command/     Brigadier commands and help registry
├─ compass/     tracker
├─ perk/        persistent effects
├─ ability/     balls, zones, flight, milestones
├─ debug/       temporary developer suite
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
