# Changelog

## 1.0.0 - first production release

First clean production release. Gameplay is unchanged.

### Commands
- New Brigadier command tree under `/manhunt` (alias `/mh`):
  `give`, `zone place|clear`, `reset`, `win`, `start [force]`, `status [full]`,
  `doctor [dump|verify|compass <hunter>]`, `stats [player]` and `stats reset`.
- `menu` replaces `menu open`.
- `help` is grouped (Hunt, Players, Items, Effects, Admin) and permission-filtered.
- Commands and the admin GUI share the same `AdminActions` layer.

### Cleanup
- Test tooling (scenarios, dummies, zone simulation, automatic verify and the debug
  GUI) moved out of the release jar into a separate source set built with `-Pdev`.
- Removed the `manhunt.debug` permission, the `debug.commands-enabled` setting, debug
  language keys, the Debug GUI menu and every debug hook in production code. Existing
  `config.yml` and `lang/en.yml` files are migrated with a backup.
- `logging.debug` remains as normal console verbosity.

### Release
- Version `1.0.0`; the release jar is `manhunt-v1.jar`.
- Documentation rewritten for the production command set; custom enchant design moved
  to `docs/roadmap/ENCHANTS.md`.
- Verified loading on Paper 26.3 with LuckPerms and PlaceholderAPI present and SpinToWin
  absent.

## Unreleased
- Ability balls can now be used by hunters and runners in Creative mode (Spectator and eliminated players are still blocked). Danger Zone hit rolls still exclude Creative players.
