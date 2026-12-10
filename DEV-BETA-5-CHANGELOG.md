# Manhunt — Dev Beta 5 Changes

_Version `dev-beta-5` · 10 December 2026_

Implemented **dev-beta-5**. Nothing was pushed.

## Files changed

**New**
- `hook/LuckPermsHook.java`
- `gui/`: `Menu`, `MenuHolder`, `Button`, `GuiClick`, `PagedMenu`, `ConfirmMenu`, `MenuManager`, `MenuListener`, `GuiConfig`, `GuiExtension`, `Menus`
- `admin/`: `AdminActions`, `Setting`
- `debug/DebugGuiExtension.java`
- `util/ConfigSaver.java`

**Modified**
- `ManhuntPlugin.java`, `ManhuntCommand.java`, `GameManager.java`, `messages.yml`, `plugin.yml`, `build.gradle.kts`, `README.md`, `Keys.java`

## Command → permission node

| Command | Node |
|---|---|
| `hunter/runner add/remove`, `list` | `manhunt.admin.roles` |
| `start`, `stop` | `manhunt.admin.hunt` |
| `effect give/clear/list` | `manhunt.admin.effects` |
| `reload` | `manhunt.admin.settings` |
| `/manhunt menu open` / bare `/manhunt` | `manhunt.admin.gui` (fallback status view) |
| `status` | `manhunt.status` |
| `debug ...` | `manhunt.debug` |
| `compass` | hunter-only, no permission |

`manhunt.admin` is default-op with children `admin.gui`, `admin.hunt`, `admin.roles`, `admin.items`, `admin.effects`, `admin.settings`, `debug`.

## LuckPerms

- `softdepend: [LuckPerms]`, `compileOnly net.luckperms:api:5.4`.
- All LP code is isolated in `LuckPermsHook`, instantiated only when LuckPerms is present.
- Context calculator supplies `manhunt:state` (`idle/countdown/headstart/running/ended`) and `manhunt:role` (`hunter/runner/none`).
- Startup logs hook status; verified it logs “LuckPerms not found” cleanly on the test server.

## TODO(remove-debug) map (40 total)

| File | Count |
|---|---|
| ManhuntPlugin.java | 10 |
| GameManager.java | 6 |
| ManhuntCommand.java | 3 |
| CompassManager.java | 3 |
| ParticipantAccess.java | 3 |
| DangerZoneManager.java | 2 |
| FlightManager.java | 2 |
| PerkManager.java | 2 |
| StatsManager.java | 2 |
| MilestoneTracker.java | 1 |
| HuntSession.java | 1 |
| DummyManager.java | 1 |
| HudManager.java | 1 |
| StartSequence.java | 1 |
| Keys.java | 1 |
| PluginConfig.java | 1 |

## Verification

- `./gradlew build`: passes, zero warnings.
- Paper 26.3 boots with `manhunt-dev-beta-5.jar`; `gui.yml` is generated; `manhunt status` reports debug enabled/permission; no LuckPerms errors.

## Manual GUI test checklist (needs a client)

- `/manhunt` opens Main for `manhunt.admin.gui`; a player without it gets the status/help view.
- Every menu opens/closes; back/close work; filler renders.
- Clicks, drags, shift-clicks, number-key swaps and double-click collect are cancelled in both inventories; no menu item reaches a player inventory.
- Losing `manhunt.admin.gui` mid-session closes the menu on the next click/refresh.
- Hunt Control live state/timer/counts refresh every second; start/stop/force-win/reset and confirmations work.
- Players & Roles: head click cycles role, shift-click removes, bulk all-hunters.
- Items: target selection, compass, Danger Zone tier selector, flight, kit.
- Effects: player → effect page → amplifier; clear works.
- Settings: +/- (shift ×10), booleans/enums cycle, Save preserves `config.yml` comments, Reload, Reset confirmation.
- Debug button appears only when debug is enabled and `manhunt.debug` is held; its buttons dispatch the same debug commands.
- Click cooldown and configured sounds.
- Audit lines appear in console for each admin action.

Not tested headless: all GUI interactions, LuckPerms context evaluation with a real LP install, and comment-preserving save against a live edited config.
