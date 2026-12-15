# SpinToWin hook (Manhunt)

Manhunt registers itself into SpinToWin's public hook registry when SpinToWin is
installed. The integration is optional: without SpinToWin nothing is created and
Manhunt starts normally (`SpinToWin not found - spin hook disabled.`).

## How SpinToWin's hook system works

SpinToWin keeps two registries in `cn.myrealm.spintowin.manager.HookManager`:

- **Item hooks** - `AbstractItemHook` (`getHookItemByID`, `getIDByItemStack`).
  Used by reward item building and by `hook` prices.
- **Economy hooks** - `AbstractEconomyHook` (`getEconomy`, `takeEconomy`,
  `giveEconomy`, `isEnabled`). Used by `economy` prices.

A hook is a plain class that wraps another plugin's API, registered only when that
plugin is enabled. In a SpinToWin UI config an item hook is referenced with:

```yaml
hook-plugin: <PluginName>
hook-item: <id>
```

and an economy hook with `economy-plugin: <PluginName>`.

## What Manhunt registers

`io.github.manhunt.hook.SpinToWinHook` extends `AbstractItemHook` with the plugin
name **`Manhunt`** and registers it via `HookManager.registerNewItemHook`. The
SpinToWin-specific code is isolated in that class; the rest of Manhunt only sees
`SpinIntegration`.

Supported `hook-item` ids:

| id | Item | Notes |
|----|------|-------|
| `compass` / `tracker` | Runner Tracker | same item as `/mh give compass <players>` |
| `danger_zone` / `danger-zone` | Danger Zone Ball | optional `;;tier`, e.g. `danger_zone;;3` |
| `flight` | Flight Ball | optional `;;tier` is accepted but unused |

`kit` is intentionally not a hook id: it is several items at once (compass +
every ability ball), while an item hook returns a single `ItemStack`. Configure
the compass and the balls as separate rewards instead.

The reverse lookup (`getIDByItemStack`) reads Manhunt's persistent-data keys, so
the same items can also be used as a `hook` price:

```yaml
# reward: give a tier 3 Danger Zone Ball
rewards:
  1:
    hook-plugin: Manhunt
    hook-item: danger_zone;;3
    amount: 1
    chance: 20

# price: require 1 Runner Tracker
prices:
  1:
    hook-plugin: Manhunt
    hook-item: compass
    amount: 1
    apply: [1,2,3]
```

## /manhunt spin

`/manhunt spin [ui]` opens a SpinToWin UI for the sender. `ui` is optional and
tab-completes from `plugins/SpinToWin/ui/*.yml`; without it the `example` UI (or
the first available one) is used. Permission: `manhunt.spin` (default: true).
Console cannot run it.

`/manhunt doctor` reports the hook as `SpinToWin: hooked`, `not installed` or
`failed`.

## Building

`build.gradle.kts` expects a SpinToWin jar at `libs/SpinToWin.jar` (compile-only).
That jar is not committed to this repository; drop your SpinToWin build there
before running `./gradlew build`.
