# Manhunt Plugin — Dev Beta 3 Project Report

_Last updated: 10 December 2026 · Version `dev-beta-3` · Commit `e492017`_

## 1. Overview

| | |
|---|---|
| Project | Manhunt (Minecraft hunter vs runner mini-game) |
| Platform | **PaperMC 26.3** |
| Java | **Java 25** |
| Build | Gradle 9.9.3 (Kotlin DSL) + wrapper, `run-paper` 3.1.0 |
| Paper API | `io.papermc.paper:paper-api:26.3.build.273-stable` |
| Current version | **`dev-beta-3`** |
| Package | `io.github.manhunt` |
| Repository | `github.com/JAYEDSHEIKH/Manhunt-plugin` |

The plugin runs a complete Manhunt round: hunters chase runners, runners try to kill the Ender Dragon, and hunters win when every runner is eliminated. It includes hunter compasses, persistent perks, a head start, HUD, stats, two ability balls, and a temporary developer command suite.

## 2. Code size

- **27 Java files**, ~**4,270 lines** of Java
- **3 resources**: `plugin.yml`, `config.yml`, `messages.yml`
- **24 `TODO(remove-debug)` hooks** for removing the developer commands later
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
├─ debug/                    DebugCommands (temporary developer suite)
├─ ui/                       HudManager, StartSequence
├─ stats/                    HuntStats, StatsManager
└─ util/                     ConsoleLogger, Keys, Messages, PluginConfig
```

## 3. Release state

| Branch | Commit | Content |
|---|---|---|
| `beta-1` | `225be6d` | Original project push |
| `beta-2` | `59c95b1` | First audit fixes |
| `beta-3` | `83482b4` | Second audit fixes + project report |
| `dev-beta-3` / `main` | `e492017` | Developer command suite + Dev Beta 3 audit fixes |

The current jar is `26.3/manhunt-dev-beta-3.jar` on `dev-beta-3` and `main`.

## 4. Core features

### Hunt lifecycle
- `IDLE → COUNTDOWN → HEAD_START → RUNNING → ENDED → IDLE`
- Start validation, countdown titles/sounds, role-aware start title, particle ring
- Head start with hunter movement freeze (block lock, rotation allowed), blindness, countdown action bar, release title
- `/manhunt stop` ends with no winner and cleans up
- All transitions logged through `ConsoleLogger`

### Roles
- `HUNTER` / `RUNNER`, one role per player
- Add/remove/list commands; role changes during a hunt warn
- Saved game modes restored on role change, removal, elimination and shutdown

### Hunter compass
- PDC-tagged compass (`manhunt:tracker`), never identified by name
- Lodestone aiming via `CompassMeta`
- Right-click cycles living runners; distance/dimension in the action bar
- Cross-dimension tracking with separate portal-exit and last-seen locations
- Exactly one compass enforced; owner-limited drops when inventory is full
- Re-given after death/respawn/join; removed from drops; cannot be dropped or stored in containers (including Ender Chests)
- Repeated-drop loop from the safety check fixed with an awaiting-pickup guard

### Persistent perks
- Admin-assigned infinite effects (`/manhunt effect give/clear/list`)
- Applied only during an active hunt (countdown/head start/running)
- Pre-existing vanilla effects snapshotted and restored
- Milk/command removal blocked; other removals reapplied next tick with hunt-state recheck
- Cleanup removes only plugin-managed effects

### Ability balls
- PDC-tagged items with glint, name and lore
- Main-hand right-click; off-hand duplicate ignored; respects `useItemInHand() == DENY`
- Hunter-only use; survive death (unused balls returned); cannot be dropped
- Owner-limited drops on full inventory

**Danger Zone** (`HEART_OF_THE_SEA`)
- True 20×20 area, ±24 vertical range, tiered duration/interval, max active zones
- Per-interval hit roll (10% runner / 20% hunter by default), lightning effect + damage
- Border particles every 5 ticks, warning sound, exact-duration end task
- Awarded at team diamond milestones, capped at max tier

**Flight** (`FEATHER`)
- 10 seconds of flight, action-bar countdown, particle trail
- Repeatability enforced per hunt
- Creative/Spectator flight state preserved
- Safe landing immunity with airborne check, grace period and timeout
- Awarded after every active hunter has visited and returned from the Nether

### HUD and stats
- Action bar for hunter target info, head-start countdown, runner elapsed time
- Boss bar for diamond progress (hunters)
- Per-hunt and cumulative `stats.yml` including per-role wins/losses

## 5. Developer debug commands (temporary)

Gate: `debug.commands-enabled: true` in `config.yml` **and a full restart**. Permission: `manhunt.debug` (default op), separate from `manhunt.admin`. They live under `/manhunt debug` (`/mh debug`) and do not appear in the `/` list.

```
give <ability> <players> [tier]      start                    win <runners|hunters>
reset                               state                    diamonds <add|set> <n>
nether <player|all> <visited|returned>
zone [tier] [here|<x> <y> <z>]        zone clear               zone-sim <runs>
flight <player> [seconds]            compass info <hunter>    compass strip <player>
perks reapply <player>              cleanup-check            fx start [player]
logs test                           logs debug <on|off>      stats <dump|reset>
```

Notable safeguards:
- Diamond debug values capped at `max-tier × diamonds-per-tier`.
- Debug zones require `RUNNING`.
- Success messages only when a state transition actually happened.
- A debug-tree registration failure can never break `/manhunt`.
- `/manhunt status` reports debug-enabled and your `manhunt.debug` permission.

### Removal map
All debug code lives in `io.github.manhunt.debug`. The 24 hooks marked `// TODO(remove-debug)` are in:

`ManhuntPlugin` (4), `ManhuntCommand` (3), `PluginConfig` (1), `GameManager` (1), `HuntSession` (1), `MilestoneTracker` (1), `DangerZoneManager` (2), `FlightManager` (2), `CompassManager` (3), `PerkManager` (2), `HudManager` (1), `StartSequence` (1), `StatsManager` (2).

Removal is: delete the debug package, revert those hooks, remove the config key, permission and message section.

## 6. Configuration

`config.yml` groups: `hunt`, `runners`, `compass`, `effects`, `abilities.danger-zone`, `abilities.flight`, `logging`, `stats`, `debug`.

All numeric values are clamped; invalid materials, game modes, NaN damage and out-of-range chances log a warning and fall back. `messages.yml` holds every player-facing string in MiniMessage format.

## 7. Commands and permissions

| Command | Permission |
|---|---|
| `/manhunt hunter/runner add/remove`, `list`, `start`, `stop`, `effect ...`, `reload` | `manhunt.admin` |
| `/manhunt compass` | hunters |
| `/manhunt status` | `manhunt.status` (default true) |
| `/manhunt debug ...` | `manhunt.debug` (default op, temporary) |

Commands are registered through `LifecycleEvents.COMMANDS` with Brigadier.

## 8. Verification

| Check | Result |
|---|---|
| `./gradlew clean build` | Pass, zero warnings |
| Boot Paper 26.3 with `manhunt-dev-beta-3.jar` | Pass, no legacy/lifecycle errors |
| Debug subtree enabled/disabled | Pass (disabled → "Incorrect argument") |
| Console debug commands | `state`, `zone-sim`, `cleanup-check`, `stats`, `zone`, `diamonds`, `start`, `win`, `reset`, `logs`, `fx` tested |
| Diamond cap | Pass (1,000,000 → 105) |
| Zone outside a hunt | Rejected with the correct message |
| Duplicate `start` / `win` in IDLE | Correctly reported as no-op |
| Multi-client gameplay | **Not tested** — no client in the build environment |

## 9. Known limitations / backlog

- Hunt state is in memory; a restart ends a hunt.
- Server `/reload` is unsupported (detected and logged); `/manhunt reload` only reloads config/messages.
- `debug` requires config + restart + permission; it is intentionally absent from the `/` list.
- No sidebar scoreboard or `perks.clear-on-end` (both optional).
- Vehicle movement is not blocked during head start (teleports are).
- Multi-client behaviors still need a playtest: portal tracking, Ender Chest blocking, compass drop loop, perk persistence across death/relog, zone hit rates, flight landing.

## 10. Security note

A GitHub personal access token was shared in plain text during earlier push workflows. It is not stored in the repository, but it should be revoked and rotated on GitHub.
