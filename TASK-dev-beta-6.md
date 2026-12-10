Task: dev-beta-6, the "premium polish" pack. Gameplay stays unchanged.
Keep the existing rules (listeners delegate to managers, tasks cleaned in shutdown(), text in language files via MiniMessage, ConsoleLogger only, config values clamped). Debug code stays in io.github.manhunt.debug with TODO(remove-debug) hooks.

0. LuckPerms fix
- When a player's role or the hunt state changes, signal a context update for the affected players through the LuckPerms context manager, inside LuckPermsHook only, so rules using manhunt:role and manhunt:state apply immediately. Confirm it is a no-op without LuckPerms.

1. Config safety
- Add config-version to config.yml, gui.yml and the language files.
- On load, merge missing keys from the bundled defaults without overwriting user values. Before changing a file, write a timestamped copy to plugins/Manhunt/backups/. Log which keys were added.

2. Multi-language
- Move messages.yml to lang/en.yml. If an old messages.yml exists, migrate it with a backup so customizations survive.
- Add a language: key in config. Missing keys fall back to en. Reload covers it.
- Ship only en. Do not machine-translate.

3. PlaceholderAPI (soft dependency, isolated like LuckPermsHook)
- Expansion identifier manhunt, persistent.
- Placeholders: %manhunt_state%, %manhunt_role%, %manhunt_target%, %manhunt_distance%, %manhunt_timer%, %manhunt_diamonds%, %manhunt_diamonds_next%, %manhunt_hunters%, %manhunt_runners_alive%, %manhunt_wins%, %manhunt_deaths%.
- Dummies never appear in per-player placeholders. Look up the current PlaceholderAPI dependency version yourself.

4. Events and read-only API
- Custom events (follow Paper's custom-events guide): HuntStartEvent, HuntEndEvent (winner), RunnerEliminatedEvent, AbilityAwardEvent, AbilityUseEvent (cancellable).
- Add a small read-only ManhuntApi (state, roles, timer) registered in the ServicesManager.
- Document everything in the README.

5. /manhunt doctor (node manhunt.admin.doctor, add as a child of manhunt.admin)
- Print versions (plugin, server, Java) and hook status (LuckPerms, PlaceholderAPI).
- Run config validation (flag out-of-range or unknown values) and show counts of active tasks, menus, zones, dummies, and the debug flag.
- doctor dump writes plugins/Manhunt/doctor-<timestamp>.txt with the same info and no secrets.
- Add a Doctor button to the GUI Help/Info menu.

6. Update checker and bStats (built but inactive until I provide IDs)
- Keep BuildInfo constants for the bStats plugin ID and the update source. If unset, skip silently with a debug-level log.
- Update check: config updates.check (default false), async Java HttpClient with timeouts, never on the main thread. Notify players with manhunt.admin.settings on join.
- bStats: config metrics.enabled (default true), shaded and relocated into io.github.manhunt.libs. Look up current versions yourself.

7. Help and polish
- Add a paged, clickable /manhunt help generated from one command registry (no debug entries).
- Add configurable feedback sounds for success and deny on command results. Add a links: section in config (docs, support) for the Help/Info menu.
- Docs: README sections for permissions table, LuckPerms contexts with an example rule, config reference, placeholders, events, FAQ. Add CHANGELOG.md.

Deliverables
- Version dev-beta-6, zero compile warnings, boot Paper 26.3, console-test what is possible (doctor, help, config merge with a deleted key, language fallback, migration from an old messages.yml).
- Report: files changed, new nodes, placeholder list, event list, TODO(remove-debug) map, and what could not be tested.
- Do not push, commit credentials, or store any token in the repo.

Environment: Paper 26.3, Java 25, Gradle wrapper in /root/manhunt-plugin, package io.github.manhunt. Build with ./gradlew build. The installed Gradle wrapper is 9.9.3. Network is available.
