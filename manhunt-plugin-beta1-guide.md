# Manhunt Plugin: Beta 1 Build Guide (PaperMC only)

Last updated: 9 Dec 2026. This guide combines our feature plan with research from the official PaperMC docs, so you can build Beta 1 from start to finish.

**How to read this guide**

- Sections 1–3 cover what we're building and the environment.
- Sections 4–9 are the design: structure, config, commands, and each feature in detail.
- Sections 10–14 cover edge cases, logging, testing, build order, and open questions.
- Code blocks are **skeletons**. Check method names against the Paper Javadoc (https://jd.papermc.io/paper) before relying on them.

---

## 1. Beta 1 scope

Beta 1 is exactly the plan below. Everything else (more abilities, polish, extra modes) is **deliberately postponed** and will be decided after Beta 1 is playable.

| # | Feature | Summary |
|---|---------|---------|
| 1 | Commands | Start/stop the hunt; assign hunters and runners |
| 2 | Premium console logs | Consistent, colored, structured logs for every important event |
| 3 | Start effects | Particles, title, and sound for everyone in the hunt when it starts |
| 4 | Hunter compass | Always present; re-given after death; points at the runner |
| 5 | Persistent player effects | Admin-assigned potion effects that survive death/respawn |
| 6 | Head start | Hunters are held back for a few seconds while runners move |
| 7 | Win conditions | Runners win on Ender Dragon kill; hunters win when all runners are eliminated |
| 8 | Multiple runners | Hunters cycle targets with the compass and see distance |
| 9 | Live HUD | Action bar and boss bar info |
| 10 | Config + stats | `config.yml`, `messages.yml`, simple win/loss/death stats |
| 11 | **Danger Zone ball** | Hunters' diamond milestone creates a 20×20 lightning zone |
| 12 | **Flight ball** | After all hunters visit the Nether and return, they get 10 seconds of flight |

**Not in Beta 1:** any additional abilities, runner-side abilities, GUIs, database storage, Folia support, or proxy support.

---

## 2. Research summary (PaperMC docs, December 2026)

These points come from the official docs at https://docs.papermc.io/paper/dev.

- **Version scheme changed.** Paper now uses `26.x` versions (for example `26.3`). Versions up to `1.21.11` used the old format. Don't write `1.21` in new build files.
- **Java 25** is required for Paper `26.1` and newer.
- **Dependency:** `io.papermc.paper:paper-api:26.3.build.+` from `https://repo.papermc.io/repository/maven-public/`. A specific build looks like `26.3.build.25-stable`.
- **Gradle with Kotlin DSL** is what the Paper team uses and documents. Maven works but is discouraged.
- **`plugin.yml`** needs `name`, `version`, `main`. Set `api-version: '26.3'`, because without it the plugin loads as a *legacy* plugin and logs a warning. The `prefix` field replaces the plugin name in log lines.
- **Commands** are registered with Brigadier through the lifecycle manager (`LifecycleEvents.COMMANDS`). Using `getLifecycleManager()` in `onEnable` works with a normal `plugin.yml`.
- **Paper plugins** (`paper-plugin.yml`) are marked *experimental*. Beta 1 uses plain `plugin.yml`.
- **Scheduler:** `BukkitScheduler` is for non-Folia servers (our target). There are 20 ticks per second. A delay of `0` means "next tick". Async tasks must **not** touch world state.
- **Persistent Data Container (PDC):** use it to tag custom items. On 1.21.4+, `ItemStack#editPersistentDataContainer(...)` is the edit method, and `ItemStack.of(Material)` creates stacks. PDC data is **not** copied when an item becomes a block or moves between holders.
- **Compass tracking:** `CompassMeta#setLodestone(Location)` plus `setLodestoneTracked(false)` makes a compass point at a location without a lodestone block. The compass only works within the lodestone location's dimension (vanilla behavior).
- **Run-Task** (jpenilla) is a Gradle plugin that downloads and starts a Paper server for testing.
- Helpful doc pages: Command API, Component API, Event API, Particles, PDC, Scheduling, Plugin configuration.

**Verify yourself before coding:** particle enum names (many were renamed in 1.20.5), `ArgumentTypes` method names, and the `DamageSource` API. Check the Javadoc for each.

---

## 3. Environment setup

**Tools**

- JDK 25
- IntelliJ IDEA (the Minecraft Development plugin can scaffold the project)
- Gradle wrapper
- A local test server on the same Paper version

**`build.gradle.kts`**

```kotlin
plugins {
    java
    id("xyz.jpenilla.run-paper") version "<latest from plugins.gradle.org>"
}

group = "io.github.yourname"   // change this
version = "0.1.0-beta.1"

repositories {
    maven("https://repo.papermc.io/repository/maven-public/") { name = "papermc" }
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.3.build.+")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

tasks {
    processResources {
        filesMatching("plugin.yml") { expand("version" to project.version) }
    }
    runServer {
        minecraftVersion("26.3")
    }
    withType<JavaCompile> { options.encoding = "UTF-8" }
}
```

**`src/main/resources/plugin.yml`**

```yaml
name: Manhunt
version: '${version}'
main: io.github.yourname.manhunt.ManhuntPlugin
api-version: '26.3'
description: Manhunt with hunter compasses, perks, and ability balls
authors: [YourName]
prefix: Manhunt

permissions:
  manhunt.admin:
    description: Control hunts, roles, effects, and debug tools
    default: op
  manhunt.status:
    description: View hunt status
    default: true
```

No `commands:` block is needed because commands are registered through Brigadier in code.

---

## 4. Project structure

```
manhunt/
├─ build.gradle.kts
├─ settings.gradle.kts
└─ src/main/
   ├─ java/io/github/yourname/manhunt/
   │  ├─ ManhuntPlugin.java          // entry point, wiring only
   │  ├─ core/
   │  │  ├─ GameManager.java         // state machine + lifecycle
   │  │  ├─ GameState.java           // IDLE, COUNTDOWN, HEAD_START, RUNNING, ENDED
   │  │  ├─ HuntSession.java         // all per-hunt data
   │  │  └─ Role.java                // HUNTER, RUNNER
   │  ├─ command/
   │  │  └─ ManhuntCommand.java      // Brigadier tree
   │  ├─ compass/
   │  │  ├─ CompassManager.java      // build, update, re-give
   │  │  └─ CompassListener.java     // respawn, drop, click, interact
   │  ├─ perk/
   │  │  ├─ PerkManager.java         // persistent effects
   │  │  └─ PerkListener.java
   │  ├─ ability/
   │  │  ├─ AbilityType.java         // DANGER_ZONE, FLIGHT
   │  │  ├─ AbilityItems.java        // create/identify balls via PDC
   │  │  ├─ AbilityListener.java     // right-click use, death keep, drops
   │  │  ├─ MilestoneTracker.java    // diamonds + Nether round trip
   │  │  ├─ DangerZoneManager.java
   │  │  └─ FlightManager.java
   │  ├─ ui/
   │  │  ├─ HudManager.java          // action bar + boss bar
   │  │  └─ StartSequence.java       // countdown, titles, particles, sounds
   │  ├─ stats/StatsManager.java
   │  └─ util/
   │     ├─ ConsoleLogger.java
   │     ├─ Keys.java                // NamespacedKey constants
   │     ├─ Messages.java            // MiniMessage from messages.yml
   │     └─ PluginConfig.java        // typed config wrapper
   └─ resources/
      ├─ plugin.yml
      ├─ config.yml
      └─ messages.yml
```

**Rules**

- `ManhuntPlugin` only wires things together.
- Each manager owns its own tasks and cleans them in a `shutdown()` method.
- Listeners contain no game logic. They call manager methods.
- Never name the main class `Main`.

---

## 5. Core model

**Enums**

```java
public enum Role { HUNTER, RUNNER }
public enum GameState { IDLE, COUNTDOWN, HEAD_START, RUNNING, ENDED }
```

**`HuntSession`** holds everything that resets between hunts:

| Field | Purpose |
|-------|---------|
| `Map<UUID, Role> roles` | Who is a hunter or runner |
| `Map<UUID, UUID> hunterTarget` | Which runner each hunter tracks |
| `Map<UUID, Map<NamespacedKey/WorldKey, Location>> runnerLastLocation` | Runner's last known location per dimension (for compass) |
| `Map<UUID, Integer> runnerLives` | Remaining lives |
| `Set<UUID> eliminatedRunners` | Runners already out |
| `int diamondsMined` | Team diamond pool |
| `int nextDiamondMilestone` | Next threshold (35, 70, 105…) |
| `Set<UUID> huntersVisitedNether` / `huntersReturnedFromNether` | Flight trigger tracking |
| `boolean flightAwarded` | Prevents repeat award |
| `Map<UUID, List<ItemStack>> pendingBallReturns` | Unused balls to give back after respawn |
| `Set<UUID> fallImmune` | Players protected from fall damage after flight |
| `List<DangerZone> activeZones` | Live zones |
| `long startedAtMillis` | Timer |
| stats counters | Deaths, zone hits, etc. |

**Perks** (assigned effects) are stored **outside** the session so admins can set them before the hunt: `Map<UUID, List<Perk>>` in `PerkManager`, where `Perk = (PotionEffectType type, int amplifier)`.

**State transitions**

```
IDLE ──/manhunt start──▶ COUNTDOWN ──▶ HEAD_START ──▶ RUNNING ──▶ ENDED ──▶ IDLE
  ▲                                                                │
  └──────────────── /manhunt stop (from any state) ────────────────┘
```

Every transition goes through `GameManager.setState(...)`, which logs the change.

---

## 6. Configuration

**`config.yml`**

```yaml
hunt:
  countdown-seconds: 5
  head-start-seconds: 30
  freeze-hunters-during-head-start: true
  min-hunters: 1
  min-runners: 1

runners:
  lives: 1
  eliminated-gamemode: SPECTATOR
  disconnect-grace-seconds: 60

compass:
  update-ticks: 20
  item-name: "<gold><bold>Runner Tracker"
  show-distance: true
  block-moving-to-containers: true

effects:
  show-particles: false
  show-icon: true

abilities:
  danger-zone:
    item: HEART_OF_THE_SEA
    count-mode: TEAM_TOTAL        # TEAM_TOTAL (default) or PER_HUNTER (later)
    diamonds-per-tier: 35
    max-tier: 3
    zone-size: 20                 # blocks, square
    vertical-range: 24
    chance-percent:
      runner: 10
      hunter: 20
    damage-hearts: 1.0
    max-active-zones: 3
    tiers:
      tier-1: { duration-seconds: 15, strike-interval-ticks: 20 }
      tier-2: { duration-seconds: 20, strike-interval-ticks: 15 }
      tier-3: { duration-seconds: 30, strike-interval-ticks: 10 }
  flight:
    item: FEATHER
    duration-seconds: 10
    repeatable: false
    fall-immunity-timeout-seconds: 30

logging:
  debug: false
  fancy: true                     # box-drawing + symbols; false = plain ASCII

stats:
  enabled: true
```

**`messages.yml`** holds every player-facing string in **MiniMessage** format. Never hard-code messages in Java. Load with `saveResource("messages.yml", false)` and `YamlConfiguration`, and support `/manhunt reload`.

**Defaults note:** the tier values (15/20/30 seconds) are suggestions. Tune them in testing.

---

## 7. Commands and permissions

All commands live under `/manhunt` (alias `/mh`). Admin commands require `manhunt.admin`.

| Command | Action |
|---------|--------|
| `/manhunt hunter add <players>` | Mark players as hunters |
| `/manhunt hunter remove <players>` | Remove from hunters |
| `/manhunt runner add <players>` | Mark players as runners |
| `/manhunt runner remove <players>` | Remove from runners |
| `/manhunt list` | Show hunters and runners |
| `/manhunt start` | Validate and begin the countdown |
| `/manhunt stop` | End the hunt with no winner and clean up |
| `/manhunt effect give <players> <effect> [amplifier]` | Add a persistent perk |
| `/manhunt effect clear <players> [effect]` | Remove perks |
| `/manhunt effect list [player]` | Show perks |
| `/manhunt compass` | Re-give your compass (hunters, while a hunt is active) |
| `/manhunt status` | State, timer, diamonds, roles (`manhunt.status`) |
| `/manhunt reload` | Reload config and messages |
| `/manhunt debug give <ability> <player> [tier]` | Testing helper: give a ball |

**Validation rules**

- A player has one role. Adding to one role removes the other.
- Role changes during a running hunt are allowed for admins but should log a warning.
- `start` requires the configured minimum hunters and runners, all online, and state `IDLE`.

**Registration skeleton** (inside `onEnable`):

```java
this.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
    LiteralCommandNode<CommandSourceStack> root = Commands.literal("manhunt")
        .requires(src -> src.getSender().hasPermission("manhunt.admin"))
        .then(Commands.literal("hunter")
            .then(Commands.literal("add")
                .then(Commands.argument("players", ArgumentTypes.players())
                    .executes(ctx -> {
                        List<Player> players = ctx.getArgument("players", PlayerSelectorArgumentResolver.class)
                            .resolve(ctx.getSource());
                        game.addToRole(players, Role.HUNTER, ctx.getSource().getSender());
                        return Command.SINGLE_SUCCESS;
                    }))))
        // ...runner, effect, start, stop, etc.
        .build();

    event.registrar().register(root, "Manhunt control", List.of("mh"));
});
```

Use the Registry argument type for the `<effect>` argument so tab-complete lists potion effects (see the Command API → Arguments → Registry docs page).

---

## 8. Feature specifications

### 8.1 Hunt lifecycle and start sequence

1. `/manhunt start` validates, then enters **COUNTDOWN** (default 5 seconds).
2. Each second shows a title with the number and a tick sound to all participants.
3. At zero:
   - Show a large title **"THE HUNT BEGINS"** with a subtitle (role-aware: "Hunt them down" / "Run").
   - Play a dramatic sound (for example a dragon growl or a bell).
   - Spawn particles in a ring or spiral around each participant for about 2 seconds, using a repeating task that stops itself.
   - Apply perks and give hunters their compass.
4. Enter **HEAD_START** for `head-start-seconds`. Hunters show a countdown on the action bar and are frozen (see below). Runners are free.
5. Hunters are released with a title "RELEASED". State becomes **RUNNING**.

**Freezing hunters:** cancel `PlayerMoveEvent` when block X/Y/Z changes (allow head rotation), plus a Blindness effect for the visual. Remove the blindness at release. Don't use Slowness 255, which still allows jumping.

**Scheduling:** use one repeating `BukkitRunnable` per phase and cancel it when the phase ends. Store tasks in the manager so `shutdown()` can cancel them.

### 8.2 Hunter compass

**Item**

- `Material.COMPASS`, display name from config, tagged in PDC (`manhunt:tracker = true`).
- Always identify it via PDC, never by name.

**Target selection**

- Each hunter has `hunterTarget`. Default is the first runner.
- Right-click (main hand only) **cycles** to the next alive runner when there are 2 or more, and **refreshes** immediately.

**Update task** (every `compass.update-ticks`, default 20) for each online hunter:

1. Find the runner target; skip if eliminated or offline (fall back to another alive runner).
2. If the runner is in the **same world** as the hunter, aim at the runner's current location.
3. Otherwise aim at `runnerLastLocation` for the **hunter's current world** (the spot where the runner left it, recorded on portal use). If none exists, show "No signal" on the action bar and leave the compass unchanged.
4. Apply to the tracker item:

```java
ItemStack stack = inv.getItem(slot);
stack.editMeta(CompassMeta.class, meta -> {
    meta.setLodestone(targetLocation);
    meta.setLodestoneTracked(false);   // do not require a lodestone block
});
inv.setItem(slot, stack);
```

5. Action bar: `Tracking: <name> | 142 m | Overworld` (distance only when in the same world).

**Recording last locations:** on `PlayerPortalEvent` and `PlayerChangedWorldEvent`, if the player is a runner, store the location they left (`event.getFrom()`) under the world they left.

**Always have a compass**

- `PlayerDeathEvent`: remove tracker items from `getDrops()`.
- `PlayerRespawnEvent`: schedule `ensureCompass(player)` **1 tick later** (use `runTaskLater`, delay 1).
- Also ensure on join, on start, and in a safety check every 5 seconds (only gives one if none exists).
- `PlayerDropItemEvent`: cancel if the item is the tracker.
- `InventoryClickEvent` / `InventoryDragEvent`: when `block-moving-to-containers` is on, cancel moving the tracker into non-player inventories.

**If CompassMeta is deprecated** in the current API, switch to the lodestone tracker data component (see the Data components docs page).

### 8.3 Persistent player effects (perks)

**Goal:** an admin gives a player an effect once, and it stays for the whole hunt, including after death and respawn.

**Storage:** `PerkManager` keeps `Map<UUID, List<Perk>>`. Perks can be set before or during a hunt.

**Applying**

- Use infinite duration: `new PotionEffect(type, PotionEffect.INFINITE_DURATION, amplifier, ambient, particles, icon)`.
- Apply on: hunt start, **respawn (1–2 ticks after `PlayerRespawnEvent`)**, join, and role assignment during a running hunt.
- Vanilla clears effects on death, so the respawn hook is essential.

**Protecting them**

- Listen to `EntityPotionEffectEvent`. If the effect is removed by milk or cleared and a perk exists for that type, cancel the removal (or reapply next tick).
- A perk replaced by a stronger vanilla effect of the same type is acceptable. Log it at debug level.

**Cleanup:** at hunt end, remove only the effects the plugin applied (track them), leaving other effects alone. Keep the stored perk list unless an admin clears it (config option `perks.clear-on-end` can be added later).

### 8.4 Milestone tracking

**Diamonds (Danger Zone trigger)**

- Listen to `BlockDropItemEvent`. If the broken block is `DIAMOND_ORE` or `DEEPSLATE_DIAMOND_ORE`, the player is a hunter, and the hunt is RUNNING, add the number of `DIAMOND` items dropped to `diamondsMined`.
- This counts **mined** diamonds (including Fortune bonus), so dropping or trading diamonds can't cheat the total. Silk Touch yields no diamonds and doesn't count.
- When `diamondsMined >= nextDiamondMilestone`, award a Danger Zone ball of tier `n` (where `n = milestone / 35`, capped at `max-tier`) to **every active hunter**, then raise `nextDiamondMilestone` by 35. Handle large jumps with a loop.
- Show progress on a boss bar for hunters: `Diamonds 21 / 35`. Broadcast each award with a title and sound.

**Nether round trip (Flight trigger)**

- On `PlayerChangedWorldEvent` for a hunter:
  - Arriving in a world with `Environment.NETHER` → add to `huntersVisitedNether`.
  - Leaving the Nether into `Environment.NORMAL` while in `huntersVisitedNether` → add to `huntersReturnedFromNether`.
- When **every active hunter** (online, in the session, not offline-excluded) is in `huntersReturnedFromNether` and `flightAwarded == false`, give each a Flight ball and set `flightAwarded = true`.
- If a hunter leaves or is removed, recheck the condition.

### 8.5 Ability ball items

**Common rules**

- Tag in PDC: `manhunt:ability = "danger_zone" | "flight"` and `manhunt:tier = <int>`.
- Base materials come from config. Pick items with **no vanilla right-click behavior** so nothing else triggers (defaults: `HEART_OF_THE_SEA`, `FEATHER`).
- Give them a glint, a clear name, and lore describing the effect and tier.
- **Use handling:** `PlayerInteractEvent`, action `RIGHT_CLICK_AIR` or `RIGHT_CLICK_BLOCK`, hand `HAND` only (ignore the off-hand duplicate event). Cancel the event, run the ability, consume one item.
- **Death:** strip balls from drops, store them in `pendingBallReturns`, and give them back on respawn (same pattern as the compass). Used balls are not returned.
- Cancel dropping balls (`PlayerDropItemEvent`).
- If inventory is full when awarded, drop the item at the player's feet and mark it pickup-owner only (or hold it in `pendingBallReturns` and retry).

### 8.6 Danger Zone ball

**What it does:** places a 20×20 block square where lightning randomly strikes players inside.

**Placement**

- Center = block the player is looking at (`player.getTargetBlockExact(50)`), falling back to the player's location.
- Enforce `max-active-zones`.

**Zone area check:** `|dx| <= size/2`, `|dz| <= size/2`, `|dy| <= vertical-range`, same world.

**Tier effects (from config):** duration and strike interval scale with the tier. The zone size and hit chances stay constant.

**Tick logic** (a repeating task, one per zone, period = `strike-interval-ticks`):

```java
for (Player p : zone.world().getPlayers()) {
    if (!isActiveParticipant(p) || !zone.contains(p.getLocation())) continue;
    int chance = (role(p) == Role.RUNNER) ? cfg.runnerChance() : cfg.hunterChance(); // 10 / 20
    if (ThreadLocalRandom.current().nextInt(100) < chance) {
        p.getWorld().strikeLightningEffect(p.getLocation()); // visual + sound, no fire
        p.damage(cfg.damageHearts() * 2.0);                  // 1 heart = 2 HP
        session.stats().zoneHit(p);
    }
}
```

**Notes**

- Use `strikeLightningEffect` for the visual and apply damage yourself so the damage amount is exact and no fires start.
- **Roll once per player per interval.** At the default 20-tick interval that is once per second.
- **Visuals:** draw the border at ground level with a few particles every 5–10 ticks (keep the count low), plus vertical columns at the four corners. Play a warning sound when placed.
- **Cleanup:** cancel the task when the duration ends, the hunt ends, or the plugin disables.
- **Balance reminder:** with 10% for runners and 20% for hunters, the zone hurts hunters more often than runners. That is how we specced it; confirm it's intended after playtesting.

**Damage decision for implementation:** `player.damage(...)` is reduced by armor. If "exactly 1 heart" must ignore armor, apply the damage by reducing health directly (and handle the 0-health case). Pick one and document it in config.

### 8.7 Flight ball

**Use**

1. Remember the player's previous `getAllowFlight()` value.
2. `setAllowFlight(true)`, `setFlying(true)`.
3. Show a countdown on the action bar and a light particle trail for `duration-seconds` (default 10).
4. At the end: `setFlying(false)`, restore `setAllowFlight(previous)`, add the player to `fallImmune`.

**Safe landing**

- While in `fallImmune`, cancel `EntityDamageEvent` with cause `FALL`.
- Remove the player from `fallImmune` when they land (a 1–2 tick check on `isOnGround()`), after the first cancelled fall hit, or after `fall-immunity-timeout-seconds` as a safety net.

**Cleanup:** on death, quit, hunt end, or plugin disable, restore flight state and clear `fallImmune`.

**Rules:** only usable while RUNNING. Only one flight at a time per player.

### 8.8 Win conditions and end sequence

| Condition | Result |
|-----------|--------|
| Ender Dragon dies (`EntityDeathEvent`, `EntityType.ENDER_DRAGON`) while RUNNING | **Runners win** |
| All runners eliminated | **Hunters win** |
| `/manhunt stop` | No winner |

**Runner elimination**

- On runner death, reduce lives (`runners.lives`, default 1). At 0, mark eliminated and set the configured game mode (`SPECTATOR`).
- On runner disconnect, start a grace timer (`disconnect-grace-seconds`). If they don't return, treat them as eliminated and log it.

**End sequence**

1. State → ENDED.
2. Big title with the winner, celebratory particles, sound.
3. Print a summary to console and chat (duration, winner, diamonds, zone hits, deaths).
4. Save stats.
5. Cleanup: remove compasses and balls, remove tracked effects, cancel all tasks and zones, restore flight state, hide boss bars, restore game modes.
6. State → IDLE.

### 8.9 HUD

- **Action bar (hunters):** target name, distance, dimension; during head start, the release countdown.
- **Action bar (runners):** elapsed time (simple), or the head-start remaining.
- **Boss bar (hunters):** diamond progress toward the next ball.
- **Sidebar scoreboard:** optional if time allows. Leave it for after the main features work.

Use Adventure: `player.sendActionBar(Component)`, `BossBar.bossBar(...)`, `player.showBossBar(...)`. Update once per second, not every tick.

### 8.10 Stats

- Per hunt: duration, winner, deaths per player, diamonds mined, zone hits.
- Cumulative in `plugins/Manhunt/stats.yml`: hunts played, wins and losses per role, deaths.
- Write once at hunt end (small file, safe to do on the main thread for Beta 1).

---

## 9. Event map

| Event | Used for |
|-------|----------|
| `PlayerJoinEvent` / `PlayerQuitEvent` | Re-apply perks and compass; runner disconnect grace; cleanup |
| `PlayerDeathEvent` | Strip compass/balls from drops; runner elimination; stats |
| `PlayerRespawnEvent` | Re-give compass and balls; reapply perks (1–2 tick delay) |
| `PlayerMoveEvent` | Freeze hunters during head start (block change only) |
| `PlayerInteractEvent` | Compass cycle/refresh; ball use |
| `PlayerDropItemEvent` | Block dropping compass and balls |
| `InventoryClickEvent` / `InventoryDragEvent` | Keep tracker out of containers |
| `PlayerPortalEvent` / `PlayerChangedWorldEvent` | Runner last locations; Nether round trip tracking |
| `BlockDropItemEvent` | Diamond counting |
| `EntityDeathEvent` | Ender Dragon kill |
| `EntityPotionEffectEvent` | Protect perks from milk/clears |
| `EntityDamageEvent` | Fall immunity after flight |

Register listeners in `onEnable` with `getServer().getPluginManager().registerEvents(...)`. Use `ignoreCancelled = true` where it makes sense and keep handlers short.

---

## 10. Edge cases checklist

- A hunter or runner leaves and rejoins mid-hunt: restore role, perks, compass, boss bar.
- All runners offline during RUNNING: grace timers run; if every runner expires, hunters win.
- A runner enters the End or Nether while hunters are in a different dimension: compass uses last known location for the hunter's dimension; shows "No signal" if none.
- A hunter dies while flying or inside a zone: cleanup flight state and keep balls via `pendingBallReturns`.
- Server `/reload`: not supported. Say so in the README and log a warning if detected. Use a full restart.
- Plugin disabled or server stopping mid-hunt: `shutdown()` cancels tasks, removes plugin items and effects, restores flight and game modes.
- Players with full inventories: don't lose compasses or balls (drop or retry).
- Creative/spectator players in a hunt: ignore for zones, flight, and diamond counting.
- Multiple Danger Zones overlapping: each rolls independently, so overlapping gives extra chances. Document or cap with `max-active-zones`.
- Hunt state is **in memory only** for Beta 1. A server restart ends the hunt.

---

## 11. Console logging ("premium" style)

**Rules**

- One `ConsoleLogger` class wrapping `getComponentLogger()`. No `System.out`, no raw `getLogger().info`.
- Levels: `INFO`, `SUCCESS`, `WARN`, `ERROR`, `DEBUG` (only when `logging.debug` is true).
- Consistent symbols and colors. Fall back to plain ASCII when `logging.fancy` is false.
- Log **state changes and decisions**, not spam. Never log per-tick actions at INFO.

**Startup banner (example)**

```
╔══════════════════════════════════════╗
║  Manhunt  v0.1.0-beta.1              ║
║  Paper 26.3 · Java 25                ║
╚══════════════════════════════════════╝
 ✔ Config loaded         (config.yml, messages.yml)
 ✔ Commands registered   (/manhunt, /mh)
 ✔ Listeners registered  (12)
 ✔ Ready
```

**Runtime examples**

```
[Manhunt] ▸ Role set: Steve → RUNNER
[Manhunt] ▸ Perk added: Alex ← SPEED II (infinite)
[Manhunt] ▸ State: IDLE → COUNTDOWN (2 hunters, 1 runner)
[Manhunt] ▸ Hunt started. Head start: 30s
[Manhunt] ★ Milestone: 35/35 diamonds → Danger Zone T1 given to 2 hunters
[Manhunt] ⚡ Danger Zone T1 placed by Alex at world (120, 64, -88)
[Manhunt] ✈ Flight ball awarded to 2 hunters (Nether round trip complete)
[Manhunt] ✔ Hunt ended. Winner: RUNNERS · 18m 42s
```

**Shutdown:** log "Cleaning up active hunt" if one is running, then "Disabled".

---

## 12. Testing plan

**Setup:** `./gradlew runServer` (Run-Task) starts a Paper test server. Set `online-mode=false` on the **test** server only, so you can join with two clients to test hunter and runner at once.

**Test checklist**

- [ ] Plugin loads with no warnings (api-version set, no legacy message)
- [ ] `/manhunt` tab-complete and permission checks work
- [ ] Assign hunter/runner; switching roles removes the old one
- [ ] `start` blocked with too few players; works with valid setup
- [ ] Countdown, start title, particles, and sound show for all participants
- [ ] Head start freezes hunters but allows looking around; release works
- [ ] Compass given at start; points at the runner; updates as the runner moves
- [ ] Hunter dies → new compass on respawn; old one not dropped
- [ ] Compass can't be dropped; can't be stored in a chest
- [ ] Multiple runners: right-click cycles targets
- [ ] Runner goes through the Nether portal: compass points to the portal location while the runner is in another dimension
- [ ] Perk survives death, respawn, relog, and milk bucket
- [ ] Mining diamond ore increments the team total; silk touch and chest diamonds do not
- [ ] Reaching 35 gives every hunter a Danger Zone ball; 70 gives tier 2
- [ ] Zone: border visible, hit rates roughly 10% (runner) and 20% (hunter) over many rolls, damage is 1 heart, no fires, ends on time
- [ ] Ball survives death (unused); used ball is consumed
- [ ] All hunters go to the Nether and back → flight balls appear once
- [ ] Flight lasts 10 seconds, then no fall damage on landing
- [ ] Ender Dragon death → runners win; all runners dead → hunters win
- [ ] `/manhunt stop` cleans everything (items, effects, bossbars, tasks)
- [ ] Server stop mid-hunt leaves no leftover plugin items or effects
- [ ] Console output matches the logging style; debug mode toggles correctly

**Tip:** use `/manhunt debug give` to test balls without mining 35 diamonds, and set low values (diamonds per tier 3, head start 5s) in a test config.

---

## 13. Build order (milestones)

| Phase | Deliverable | Done when |
|-------|-------------|-----------|
| 0 | Project skeleton, `ConsoleLogger`, config and messages loading | Plugin enables, banner prints |
| 1 | Roles, `GameManager` state machine, command tree | Roles assignable; state changes logged |
| 2 | Start sequence, head start, freeze | Countdown, titles, particles, release work |
| 3 | Compass system | Compass tracks, survives death, handles dimensions |
| 4 | Perks | Effects persist through death/respawn/relog |
| 5 | Win conditions and end cleanup | Full hunt can be played start to finish |
| 6 | Diamond milestones and Danger Zone | Balls award by tier; zone works as specced |
| 7 | Nether round trip and Flight ball | Flight awarded once; safe landing |
| 8 | HUD, stats, polish | Action bar, boss bar, stats file |
| 9 | Full test pass | Checklist above passes; tag `0.1.0-beta.1` |

**Definition of done for Beta 1:** a group can play a complete hunt using only the features in section 1, with no leftover items, effects, or tasks afterward.

---

## 14. Assumptions and open questions

**Assumptions made in this guide** (change them in config or tell me and I'll update the plan):

1. **Diamond pool is team-wide**: 35 diamonds mined by all hunters combined per tier. Your first message mentioned 24 diamonds, so this needs your confirmation. `count-mode` is in config so `PER_HUNTER` can be added later.
2. **Only mined ore counts** (not chest loot, trading, or pickups).
3. **Runners have one life** by default, and hunting ends when all runners are out.
4. **Zone placement** is where the player is looking, not on the player.
5. **Tier values** (duration 15/20/30 s, strike speed) are starting points for playtesting.
6. **Ball base items** (Heart of the Sea, Feather) are placeholders; change them freely.
7. Target is **Paper 26.3 with Java 25**. Check https://papermc.io/downloads/paper for the newest build before you start.

**Open questions**

- Should the hunt auto-end if runners and hunters are never both online?
- Should a hunter's death during head start respawn them frozen?
- Should perks be cleared when the hunt ends, or stay until an admin clears them?

---

## 15. Reference links

- Paper dev docs: https://docs.papermc.io/paper/dev
- Project setup: https://docs.papermc.io/paper/dev/project-setup/
- plugin.yml: https://docs.papermc.io/paper/dev/plugin-yml/
- Command API registration: https://docs.papermc.io/paper/dev/command-api/basics/registration/
- Scheduling: https://docs.papermc.io/paper/dev/scheduler/
- PDC: https://docs.papermc.io/paper/dev/pdc/
- Particles: https://docs.papermc.io/paper/dev/particles/
- Plugin configuration: https://docs.papermc.io/paper/dev/plugin-configurations/
- Paper Javadoc: https://jd.papermc.io/paper
- Run-Task Gradle plugin: https://github.com/jpenilla/run-task
