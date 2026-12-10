# Manhunt Plugin — Full Project Report

> Note: this report describes the **Beta 3** release. The current `dev-beta-3` branch additionally contains temporary developer commands under `/manhunt debug` (permission `manhunt.debug`, disabled by default with `debug.commands-enabled`).

_Last updated: 10 December 2026 · Version 0.1.0-beta.3_

## 1. Overview

| | |
|---|---|
| Project | Manhunt (Minecraft "hunter vs runner" mini-game) |
| Platform | **PaperMC 26.3** |
| Java | **Java 25** (toolchain) |
| Build | Gradle 9.9.3 (Kotlin DSL) + wrapper, `run-paper` 3.1.0 |
| Paper API | `io.papermc.paper:paper-api:26.3.build.273-stable` |
| Current version | **0.1.0-beta.3** |
| Package | `io.github.manhunt` |
| Repository | `github.com/JAYEDSHEIKH/Manhunt-plugin` |

The plugin implements a complete Manhunt round: hunters chase runners, runners try to kill the Ender Dragon, and hunters win if every runner is eliminated. It includes hunter compasses, persistent perks, a head start, HUD, stats, and two "ability ball" items.

## 2. Code size and layout

- **26 Java files**, ~**3,500 lines** of Java
- **3 resources**: `plugin.yml`, `config.yml`, `messages.yml`
- Entry point: `io.github.manhunt.ManhuntPlugin` (wiring only)

```
src/main/java/io/github/manhunt/
├─ ManhuntPlugin.java        entry point / dependency wiring
├─ core/                     GameManager, GameState, HuntSession, Role
├─ command/                  ManhuntCommand (Brigadier tree)
├─ compass/                  CompassManager, CompassListener
├─ perk/                     Perk, PerkManager, PerkListener
├─ ability/                  AbilityType, AbilityItems, AbilityListener,
│                            MilestoneTracker, DangerZone, DangerZoneManager,
│                            FlightManager
├─ ui/                       HudManager, StartSequence
├─ stats/                    HuntStats, StatsManager
└─ util/                     ConsoleLogger, Keys, Messages, PluginConfig
```

Design rules followed: the main class only wires; managers own their tasks and clean up in `shutdown()`; listeners delegate to managers; the main class is not named `Main`.

## 3. Implemented features

### Hunt lifecycle
- State machine: `IDLE → COUNTDOWN → HEAD_START → RUNNING → ENDED → IDLE`
- `/manhunt start` validates minimum hunters/runners and that every assigned player is online
- Countdown titles + bell sounds, role-aware "THE HUNT BEGINS" title, dragon growl, particle ring
- Head start with hunter movement freeze (block-position lock, rotation allowed), blindness, countdown action bar, "RELEASED" title
- `/manhunt stop` ends with no winner and cleans up
- All state transitions are logged

### Roles
- `HUNTER` / `RUNNER`, one role per player (assigning one removes the other)
- Add/remove/list commands, offline-name display, role changes during a hunt logged as warnings
- Saved game modes restored on role change, removal, elimination and shutdown

### Hunter compass
- PDC-tagged compass (`manhunt:tracker`), never identified by name
- Lodestone aiming via `CompassMeta` (`setLodestone`, `setLodestoneTracked(false)`)
- Right-click cycles between living runners; distance and dimension in the action bar
- Cross-dimension support: portal-exit locations plus periodic last-seen locations per world
- Exactly one compass enforced; duplicates removed
- Re-given after death/respawn/join; removed from death drops; cannot be dropped or moved into containers (including number-key and drag paths)
- Owner-limited drops when the inventory is full

### Persistent perks
- Admin-assigned infinite potion effects (`/manhunt effect give/clear/list`)
- Applied at hunt start, respawn, join and role change
- Pre-existing vanilla effects are snapshotted and restored on cleanup
- Milk and command removal blocked; other removals reapplied next tick
- Only plugin-applied effects are removed at hunt end

### Ability balls
- PDC-tagged items (`manhunt:ability`, `manhunt:tier`), glint, name and lore
- Right-click main-hand use; off-hand duplicate ignored; respects `useItemInHand() == DENY`
- Hunter-only use enforced in both the listener and the ability managers
- Survive death (unused balls returned on respawn), cannot be dropped, owner-limited drops on full inventory

**Danger Zone** (`HEART_OF_THE_SEA`)
- 20×20 area (strict bounds), ±24 vertical range, placed where the player looks (fallback: player location)
- Tiered duration and strike interval, max active zones
- Per-interval hit roll per player: 10% runners / 20% hunters by default
- `strikeLightningEffect` visuals + `Player#damage` (armor reduces; documented)
- Border particles every 5 ticks, corner columns, warning sound, exact-duration end task
- Awarded at team diamond milestones (35/70/105…), capped at max tier

**Flight** (`FEATHER`)
- 10 seconds of flight, action-bar countdown, particle trail, title
- Repeatable config enforced per hunt
- Restores previous flight state (leaves Creative/Spectator alone)
- Safe landing immunity with airborne check, grace period and timeout
- Awarded once after every active hunter has visited and returned from the Nether

### HUD
- Action bar: hunter target/distance/dimension, head-start countdown, runner elapsed time
- Boss bar: diamond progress toward the next ball (hunters only)
- Hidden on role change and cleanup

### Stats
- Per hunt: duration, winner, deaths per player, diamonds, zone hits
- Cumulative `stats.yml`: hunts played, wins/losses per role, deaths, diamonds, zone hits, last hunt
- Saved at hunt end and on disable

### Logging
- Single `ConsoleLogger` over Paper's `ComponentLogger`
- Levels: info, success, warn, error, debug, milestone, event
- Fancy box-drawing mode with ASCII fallback (`logging.fancy`)
- Startup banner and structured runtime messages

## 4. Configuration

`config.yml` groups: `hunt`, `runners`, `compass`, `effects`, `abilities.danger-zone`, `abilities.flight`, `logging`, `stats`. All numeric values are clamped to safe ranges; invalid materials and game modes log warnings and fall back.

`messages.yml` contains every player-facing string in MiniMessage format, including a gradient prefix. Nothing is hard-coded in Java.

## 5. Commands and permissions

`/manhunt` (alias `/mh`)

| Command | Permission |
|---|---|
| `hunter add/remove <players>` | `manhunt.admin` |
| `runner add/remove <players>` | `manhunt.admin` |
| `list` | `manhunt.admin` |
| `start`, `stop` | `manhunt.admin` |
| `effect give <players> <effect> [amplifier]` | `manhunt.admin` |
| `effect clear <players> [effect]` | `manhunt.admin` |
| `effect list [player]` | `manhunt.admin` |
| `debug give <ability> <player> [tier]` | `manhunt.admin` |
| `reload` | `manhunt.admin` |
| `compass` | hunters |
| `status` | `manhunt.status` (default true) |

Commands are registered through the Paper lifecycle API (`LifecycleEvents.COMMANDS`) with Brigadier; no `commands:` block in `plugin.yml`.

## 6. Build and run

```bash
./gradlew build       # jar in build/libs/
./gradlew runServer   # Paper 26.3 test server
```

Test-server tip: `online-mode=false` to join with two clients for hunter/runner testing.

## 7. Verification performed

| Check | Result |
|---|---|
| Compile against Paper 26.3 build 273 | Pass, zero warnings |
| Gradle wrapper on Java 25 | Pass (Gradle 9.9.3) |
| Boot real Paper 26.3 server | Pass, plugin enables, no legacy warning |
| `/manhunt status`, `start`, `stop`, `reload` from console | Pass, expected output |
| `CompassMeta`, `ArgumentTypes.players/resource`, `PotionEffect.INFINITE_DURATION` | Verified against the actual API jar |
| Multi-client gameplay (compass, portals, zones, flight, perks) | **Not tested** — no automated suite or clients |

## 8. Release history

| Branch | Commit | Content |
|---|---|---|
| `beta-1` | `225be6d` | Original project push, jar `0.1.0-beta.1` |
| `beta-2` | `59c95b1` | First audit fixes, jar `0.1.0-beta.2` |
| `beta-3` / `main` | `5844146` | Remaining audit fixes, jar `0.1.0-beta.3` |

Each release keeps its jar in the `26.3/` folder. Beta 3 also addressed the second audit file (`new-all-problems.md`): ability role checks, compass name refresh on reload, and a separate 5-tick zone-border task.

## 9. Known limitations / backlog

- Hunt state is **in memory**; a server restart ends a hunt.
- Server `/reload` is unsupported (detected and logged); use a full restart. `/manhunt reload` only reloads this plugin.
- No sidebar scoreboard (optional in the guide).
- No `perks.clear-on-end` option (optional).
- Vehicle movement is not blocked during head start (teleports are).
- Multi-client behaviors (portal tracking, zone hit rates, flight landing, perk persistence across death/relog) still need a playtest.
- No automated tests.

## 10. Security note

A GitHub personal access token was shared in plain text during the push workflow. It is not stored in the repository or remote config, but it should be **revoked and rotated** on GitHub.
