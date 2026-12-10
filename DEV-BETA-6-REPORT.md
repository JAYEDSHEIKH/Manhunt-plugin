# Manhunt — Dev Beta 6 Report

_Version `dev-beta-6` · 10 December 2026_

Premium polish pack; gameplay unchanged. Build passes with zero warnings.

## Added
- **Config safety**: `config-version` in config/gui/language files, missing-key merge from bundled defaults, timestamped backups in `plugins/Manhunt/backups/`, added keys logged.
- **Multi-language**: `lang/en.yml` (migrated from `messages.yml` with backup), `language:` config key, missing keys fall back to `en`.
- **PlaceholderAPI** (soft dependency, isolated hook): persistent `manhunt` expansion.
- **Events/API**: `HuntStartEvent`, `HuntEndEvent`, `RunnerEliminatedEvent`, `AbilityAwardEvent`, cancellable `AbilityUseEvent`; read-only `ManhuntApi` in the ServicesManager.
- **`/manhunt doctor`** (`manhunt.admin.doctor`): versions, hook status, config validation, task/menu/zone/dummy/debug counts, `doctor dump` file; Doctor button in GUI Help.
- **Update checker + bStats**: `updates.check` (default false), async HTTP check, join notification for `manhunt.admin.settings`; `metrics.enabled` (default true), bStats shaded and relocated to `io.github.manhunt.libs`. IDs are unset in `BuildInfo`, so both skip silently.
- **Help/polish**: paged clickable `/manhunt help` from one command registry (no debug entries), configurable success/deny sounds, `links:` config section, README docs and `CHANGELOG.md`.

## Placeholders
`%manhunt_state%`, `%manhunt_role%`, `%manhunt_target%`, `%manhunt_distance%`, `%manhunt_timer%`, `%manhunt_diamonds%`, `%manhunt_diamonds_next%`, `%manhunt_hunters%`, `%manhunt_runners_alive%`, `%manhunt_wins%`, `%manhunt_deaths%`

## Events
`HuntStartEvent`, `HuntEndEvent`, `RunnerEliminatedEvent`, `AbilityAwardEvent`, `AbilityUseEvent`

## New permission
`manhunt.admin.doctor` (child of `manhunt.admin`)

## TODO(remove-debug)
43 hooks across 18 files.

## Verified
Clean build; Paper 26.3 boot; config merge with a deleted key + backup; old `messages.yml` migration preserving customizations; language fallback; `doctor` and `doctor dump`; paged `help`; reload; PlaceholderAPI expansion parsing; LuckPerms hook registration.

## Not verified
In-game GUI interactions, live LuckPerms context recalculation, real update/bStats traffic, and gameplay-time dummy/ability event behavior.
