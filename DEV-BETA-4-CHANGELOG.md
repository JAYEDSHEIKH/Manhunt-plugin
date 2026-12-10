# Manhunt — Dev Beta 4 Changes

_Version `dev-beta-4` · 10 December 2026_

This release reworks the temporary developer test suite. Normal gameplay behaviour is unchanged.

## Debug suite access

- `/manhunt debug` (alias `/mh debug`) is **always registered**, gated by the `manhunt.debug` permission (default: op).
- `debug.commands-enabled` is now checked **at execution time**, not at registration:
  - Default remains `false`.
  - Changing it and running `/manhunt reload` applies it without a restart.
  - When disabled, every command replies with a message naming the config key.
- The `debug` subtree is a subcommand of `/manhunt`, so it appears after `/manhunt ` + Tab, not in the `/` list.

## Clickable help menu

- `/manhunt debug` and `/manhunt debug help [group]`.
- Groups: **Scenarios, Game, Items, Checks, Tools, Tips**.
- Each entry shows the command and a one-line description; hover shows usage.
- Clicking suggests the command, or runs it when it takes no arguments.
- Group headers are clickable to open that group.
- Text and click/hover markup live in `messages.yml`; console receives a plain-text version.

## Dummy participants (zombie stand-ins)

New participant seam (`core/Participant`, `core/ParticipantAccess`) resolves a UUID to a real player or a debug dummy. Real players behave exactly as before.

Dummies are zombies with:
- custom names (`Hunter-Bot-N`, `Runner-Bot-N`),
- glowing team colour (red hunters, green runners),
- no daylight burning and persistence,
- PDC tag `manhunt:dummy = HUNTER|RUNNER`,
- removal on scenario stop, hunt reset, plugin disable, and orphan cleanup at startup/chunk load.

Behaviour:
- **Dummy hunters**: AI off until the head start ends, then they target real runners and retarget periodically. They count toward minimums, win conditions, and zone rolls (hunter chance). They get no compass, balls, perks, HUD, diamond awards, and are excluded from the Nether flight rule.
- **Dummy runners**: AI always off. They count as runners for compass targets (live, last-known, cross-dimension), zone rolls (runner chance), and go through the same elimination path on death (no disconnect grace).
- Minimums remain 1 hunter / 1 runner; dummies count toward them.

Commands:
```
/manhunt debug dummy spawn <hunter|runner> [count]
/manhunt debug dummy tp <n|all> <overworld|nether|end|here>
/manhunt debug dummy list
/manhunt debug dummy clear
```
`dummy tp` records last-seen/portal locations through the same code used by real runners.

## Scenario commands

Each scenario assigns roles, spawns dummies 12–20 blocks away on safe ground, applies **in-memory** overrides (countdown 3s, head start 5s, diamonds-per-tier 3), starts the hunt, and prints a “check this” list. Overrides are never written to `config.yml`. A player sender is required; console gets a friendly message.

```
/manhunt debug scenario runner [count]
/manhunt debug scenario hunter [count]
/manhunt debug scenario portal
/manhunt debug scenario diamonds
/manhunt debug scenario flight
/manhunt debug scenario stop
```

`scenario stop` clears dummies and overrides and returns the plugin to IDLE.

## Command changes

**Kept / upgraded**
```
/manhunt debug give <ability|compass|kit> <players> [tier]
/manhunt debug state
/manhunt debug start
/manhunt debug win <runners|hunters>
/manhunt debug reset
/manhunt debug zone [tier] [here|<x> <y> <z>]
/manhunt debug zone clear
/manhunt debug zone-sim <runs>
/manhunt debug stats <dump|reset>
/manhunt debug logs debug <on|off>
```

**Replaced**
- `cleanup-check` → `verify` + `verify auto <on|off>`.
  - `verify` prints PASS/FAIL for: compass counts, leftovers while IDLE (balls, effects, boss bars, flight, zones, dummies), and assigned perks active during a hunt.
  - `verify auto on` runs the check 2 ticks after respawn, world change, and role change, printing one PASS line or the failures.

**Removed**
```
nether
perks reapply
compass strip
logs test
fx start
diamonds <add|set>
```

## Internal changes

- Runner last-seen and portal-exit locations are now UUID-based, shared by real players and dummies.
- Compass targeting uses the participant seam instead of `Player`-only runner lists.
- Danger Zone hit rolls iterate all active participants and use the participant’s location, alive state and damage method.
- Runner elimination is shared through `GameManager.eliminateRunner(UUID, name, reason)`.
- Start validation checks roles through the seam instead of assuming a `Player` is online.
- All debug code remains in `io.github.manhunt.debug`; hooks outside it are marked `// TODO(remove-debug)` (39 hooks across 16 files).

## Verification

- Clean `./gradlew clean build` with zero warnings.
- Paper 26.3 server boots with the Dev Beta 4 jar.
- Console-tested: help menu, runtime enable/disable via `/manhunt reload`, dummy spawn/list/teleport/clear, `verify`, `verify auto on`, `start` with dummies, usage lines on failures, `zone-sim`, `state`.

Not testable headless: in-game clickable menu and tab completion, scenarios (need a player sender), dummy AI targeting, dummy death/elimination, zone hits on dummies, verify auto triggers, HUD/boss-bar/flight cleanup with players, perk persistence, Ender Chest blocking, and non-op permission visibility.
