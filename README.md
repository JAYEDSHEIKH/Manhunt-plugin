# Manhunt (Dev Beta 3)

A Manhunt plugin for **PaperMC 26.3** (Java 25): hunter compasses, persistent perks,
head start, win conditions, a live HUD, stats, and two "ability balls" (Danger Zone and Flight).

## Build

```bash
./gradlew build          # or: gradle build
```

The plugin jar is written to `build/libs/`.

## Run a test server

```bash
./gradlew runServer
```

Set `online-mode=false` on the test server only so you can join with two clients.

## Commands

`/manhunt` (alias `/mh`)

| Command | Permission |
|---------|------------|
| `hunter add/remove <players>` | `manhunt.admin` |
| `runner add/remove <players>` | `manhunt.admin` |
| `list` | `manhunt.admin` |
| `start` / `stop` | `manhunt.admin` |
| `effect give <players> <effect> [amplifier]` | `manhunt.admin` |
| `effect clear <players> [effect]` | `manhunt.admin` |
| `effect list [player]` | `manhunt.admin` |
| `reload` | `manhunt.admin` |
| `compass` | hunters |
| `status` | `manhunt.status` |

### Developer debug commands (temporary)

Enable them with `debug.commands-enabled: true` in `config.yml` and **restart** the server. They require `manhunt.debug` (default: op), separate from `manhunt.admin`. They live under `/manhunt debug` (or `/mh debug`) and are not shown in the `/` command list.

`give`, `start`, `win`, `reset`, `state`, `diamonds`, `nether`, `zone`, `zone-sim`, `flight`, `compass info/strip`, `perks reapply`, `cleanup-check`, `fx start`, `logs test/debug`, `stats dump/reset`.

## Configuration

- `config.yml` - hunt timing, lives, compass, abilities, logging, stats.
- `messages.yml` - every player-facing string, in MiniMessage format.

## Notes and decisions

- **Server `/reload` is not supported.** Use a full restart. `/manhunt reload` only reloads this plugin's config and messages.
- Hunt state is **in memory only** for Dev Beta 3; a server restart ends the hunt.
- Danger Zone damage uses `Player#damage(...)`, so **armor reduces it**. Change `abilities.danger-zone.damage-hearts` to tune it.
- Diamond milestones count **mined ore** only (Fortune bonus counts, Silk Touch and chest loot do not). The pool is team-wide by default (`count-mode: TEAM_TOTAL`).
- Runners keep their assigned roles between hunts; per-hunt data (lives, targets, zones, diamonds) resets at the start and end of each hunt.
- Ability balls and the compass survive death (unused ones are returned on respawn) and cannot be dropped.
