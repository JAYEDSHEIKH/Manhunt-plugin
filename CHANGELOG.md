# Changelog

## dev-beta-6 - premium polish

Gameplay is unchanged. This release focuses on configuration safety, integrations,
diagnostics and documentation.

### Added
- Multi-language support: `lang/en.yml`, `language` config key, English fallback for
  missing keys, and automatic migration of an old `messages.yml` (with a backup).
- Config safety: `config-version` in `config.yml`, `gui.yml` and language files; missing
  keys are merged from bundled defaults without overwriting user values; timestamped
  backups in `plugins/Manhunt/backups/`; added keys are logged.
- PlaceholderAPI expansion `manhunt` (persistent) with state, role, target, distance,
  timer, diamonds, next milestone, hunter/runner counts, wins and deaths.
- Read-only `ManhuntApi` registered in the ServicesManager.
- Custom events: `HuntStartEvent`, `HuntEndEvent`, `RunnerEliminatedEvent`,
  `AbilityAwardEvent` and cancellable `AbilityUseEvent`.
- `/manhunt doctor` and `doctor dump`, plus a Doctor button in the GUI Help/Info menu.
- Paged, clickable `/manhunt help` generated from a single command registry.
- Configurable success/deny feedback sounds and `links.docs` / `links.support`.
- Update-check and bStats scaffolding (inactive until IDs are provided in `BuildInfo`).
- Full README documentation: permissions, LuckPerms contexts, config reference,
  placeholders, events/API and FAQ.

### Changed
- `messages.yml` moved to `lang/en.yml`.
- Version bumped to `dev-beta-6`.
- bStats is shaded and relocated into `io.github.manhunt.libs`.

### Fixed
- LuckPerms contexts are now signalled immediately when a role or the hunt state
  changes, so context-based rules apply without a cache delay.

## Earlier betas

- dev-beta-5: admin GUI, settings editor, LuckPerms contexts, config comment saver.
- dev-beta-4: runtime hardening and cleanup.
- dev-beta-3: compass, perks, abilities and HUD.
