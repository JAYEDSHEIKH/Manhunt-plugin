# Dev Beta 6 — GUI/Debug Fix Report

Build: `./gradlew build` passes with zero compile warnings. Nothing was pushed until this report.

## Fixed
- Added player-only `/manhunt debug menu` (permission `manhunt.debug`).
- `Menu.render()` no longer clears buttons added by menu factories; added a `content(...)` build hook and preserved paging on refresh.
- GUI extensions now contribute after the viewer is assigned, so the Debug entry actually appears.
- Debug entry visible to `manhunt.debug` holders even when debug commands are disabled; enable toggle persists.
- `MenuManager` stores menus after opening and only removes the matching menu on close.
- Full-inventory ability awards use owner-bound drops and fire `AbilityAwardEvent` only on success.
- `AbilityListener` respects `isCancelled()` before `AbilityUseEvent` or ability use.
- Debug flight checks the result before reporting success.

## Files
`gui/Menu.java`, `gui/Menus.java`, `gui/MenuManager.java`, `debug/DebugGuiExtension.java`, `debug/DebugCommands.java`, `ManhuntPlugin.java`, `admin/AdminActions.java`, `ability/AbilityListener.java`, `lang/en.yml`.

In-game GUI interaction still needs a client to verify.
