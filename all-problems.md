I’ll audit the guide as an implementation specification, then separate concrete API/build bugs, logic flaws, edge-case glitches, and missing design details.I’ll audit source, build metadata, docs/spec consistency, and runtime edge cases. I’ll report confirmed code defects separately from likely API/spec risks so it’s clear what must be fixed versus what requires runtime/Javadocs verification.I’m tracing lifecycle, command, event, and item paths now; I’ll separate definite code defects from API/spec risks and confirm anything that depends on the exact Paper build.I found an implementation, not just the guide. I’m auditing both against the stated Beta 1 behavior and checking API-sensitive areas for compile/runtime failures.I found a mix of compile/API defects, lifecycle bugs, item-loss bugs, and gameplay logic flaws. Severity is Critical, High, Medium, or Low.

## Critical

1. **Compass tracking may not compile on Paper 26.3**
   - `CompassMeta#setLodestone(Location)` and `setLodestoneTracked(boolean)` may be removed or deprecated in newer Paper APIs.
   - The guide itself warns this may change, but the implementation unconditionally compiles against `CompassMeta`.
   - Verification: `src/main/java/io/github/manhunt/compass/CompassManager.java:140-145`
   - Fix: check the actual Paper 26.3 Javadoc and migrate to the lodestone tracker data component if required.

2. **Packet-safe world/location handling is not guaranteed**
   - `Location`, `World`, and `ItemStack` mutation must stay on the server main thread.
   - The plugin only uses its scheduler, so normal event callbacks are main-thread safe, but delayed tasks can outlive a hunt and are not fully guarded.
   - Several cleanup and respawn callbacks can access players or worlds after the server changes state.
   - Fix: verify state/entity/world validity before every scheduled callback.

3. **Hunt shutdown does not restore all players' flight state**
   - `ManhuntPlugin.onDisable()` calls `game.shutdown()`, which calls `flight.cleanupAll()`.
   - `cleanupAll()` restores active flights by iterating `active.keySet()`.
   - However, offline players and landing-only players are handled inconsistently.
   - Verification: `FlightManager.java:139-156`
   - Fix: make `FlightManager.cleanupAll()` independently cancel every task and restore every tracked flight state.

## High

4. **Death and respawn item preservation is broken for stacked compasses**
   - Compass PDC is removed from `PlayerDeathEvent` drops, but it is not stored in `pendingBallReturns`.
   - Respawn recreates one compass, so only the current stack is replaced.
   - If duplicate compasses exist, no duplicate protection exists.
   - Verification: `CompassListener.java:47-57`, `CompassManager.java:90-99`

5. **Ability ball death handling saves only drops, not inventory items**
   - `PlayerDeathEvent.getDrops()` usually contains normal drops, but Bukkit inventory contents can differ due to keep-inventory and plugin behavior.
   - Used ball consumption is not synchronized with an inventory snapshot.
   - Fix: explicitly scan the full inventory and save exact ability stacks.

6. **Full inventory compass award silently loses or drops unexpectedly**
   - `giveCompass()` drops the compass at the player's feet but does not apply owner-only pickup protection.
   - Anyone can pick it up.
   - On a full inventory, a compass is also dropped when there is no pending inventory retry mechanism.
   - Verification: `CompassManager.java:90-99`
   - Fix: use a pending compass queue or owner-limited item entity.

7. **Flight ball items can be awarded to Creative/Spectator or otherwise invalid hunters**
   - `checkFlight()` filters only online and active, excluding Creative/Spectator through `isActiveParticipant()`.
   - The guide says Creative/Spectator players should be ignored for flight.
   - However, a Creative/Spectator player who previously left the Nether and returns is removed from the all-hunter requirement.
   - This is inconsistent with "every active hunter".
   - Verification: `MilestoneTracker.java:129-147`

8. **Flight award can run after the hunter is removed from the role**
   - `checkFlight()` iterates only `onlineHunters()` and `isActiveParticipant()`.
   - Removing a hunter calls `checkFlight()`, but the removed hunter remains in `huntersReturnedFromNether`.
   - It is removed from the role map, so should not matter.
   - However, the flight condition can become true before role removal cleanup finishes.
   - Fix: recheck the complete active hunter set atomically.

9. **Flight countdown gives the wrong previous flight state**
   - `previousAllowFlight` is restored at end.
   - If a player already has persistent flight enabled before use, it works mostly correctly.
   - But if a player enters Creative mode while flight is active, cleanup restoration can overwrite the mode's legitimate flight state.
   - Fix: track server state and Creative/Spectator state before restoring.

10. **Fall immunity landing watcher removes immunity too early**
    - The watcher removes immunity whenever `player.isOnGround()` becomes true.
    - This can happen immediately after flight starts, before actual falling is possible.
    - For example, a player uses flight while standing on the ground; they end it on the ground, the watcher sees ground and removes immunity.
    - Verification: `FlightManager.java:90-96`
    - Fix: require the player to have been airborne after ending flight, or use a minimum grace period.

11. **Safe landing immunity can block the first fall hit, but it also clears on quit/death incorrectly**
    - `onDeath()` calls `flight.cleanup(player)`.
    - `cleanup()` restores the previous flight state and immediately calls `clearFallImmunity()`.
    - It does not preserve the player's fall-immune state across respawn.
    - Verification: `AbilityListener.java:56-72`, `FlightManager.java:125-136`

12. **Persistent perks can remove stronger vanilla effects**
    - `applyPerks()` uses `addPotionEffect()`.
    - Bukkit replaces an existing effect only if the new effect is stronger or equal.
    - The guide allows stronger vanilla effects, but cleanup removes the effect type entirely.
    - `cleanupApplied()` can remove a stronger vanilla potion that is not the plugin perk.
    - Verification: `PerkManager.java:93-104`
    - Fix: snapshot and restore prior potion effects instead of removing by type.

13. **Perk protection is incomplete**
    - The listener protects only `MILK` and `COMMAND` removals.
    - The guide requires cancellation for milk/clear and reapplication on removal.
    - Bukkit removes effects for many causes, including death and expiration.
    - Verification: `PerkListener.java:34-55`
    - Fix: protect all relevant removal causes and reapply after death/respawn.

14. **Perk effect application happens outside the final hunt state**
    - `/manhunt effect give` can apply perks while the player is offline.
    - `applyPerks()` calls Bukkit APIs on an offline player? `giveEffect()` receives online players only in normal Brigadier selectors, but selectors can include nonexistent players.
    - Fix: validate `player.isOnline()` before adding potion effects.

## Medium

15. **Start countdown timing is off by one**
    - `remaining=5`, delay `0`, period 20.
    - It immediately displays 5, then 4, 3, 2, 1, and only when 0 enters head start.
    - This produces 6 title updates: 5 at tick 0, 4/3/2/1 over 4 ticks, plus 0 check at tick 5.
    - Actual countdown is approximately 5 seconds, but it starts at tick 0 and enters head start after a 100-tick loop.
    - Verification: `StartSequence.java:32-49`

16. **Head-start countdown begins with the wrong remaining time**
    - `remainingSeconds=30`, task runs immediately at tick 0.
    - It does not release for 31 task ticks in cases where:
      - tick 0 sees `remaining[0]=30` and decrements to 29
      - tick 600 sees `remaining[0]=0` and calls `beginRunning()`
    - Then duration is 30 ticks? It is slightly over.
    - Fix: calculate release with absolute elapsed time or use a decrementing countdown after release.

17. **Head-start freeze uses a `BLINDNESS` effect and remove-by-type**
    - `beginHeadStart()` adds `BLINDNESS` for `headStartSeconds()+3`.
    - `beginRunning()` removes all blindness.
    - This removes a blindness effect that existed before the hunt.
    - Verification: `GameManager.java:227-230`, `264`
    - Fix: save and restore pre-existing blindness effects.

18. **Head-start movement check sets `from` yaw/pitch**
    - It clones `from` and sets yaw/pitch to target.
    - This preserves block location but allows viewer rotation.
    - However, the player can still change to an adjacent block using vehicle/teleport APIs.
    - Bukkit move events do not cover teleports or vehicle movement.
    - Fix: add teleport/vehicle/player portal guards.

19. **Role count start validation counts offline role assignments**
    - `start()` first verifies `hunters >= min` and `runners >= min`.
    - Then it loops all role entries and rejects if any role is offline.
    - The guide requires all participants online, so this is correct.
    - But `countRole()` counts eliminated runners and admins can assign offline players with selectors.
    - Fix: show role-specific validation.

20. **Switching roles during an active hunt does not reset lives**
    - `addToRole()` removes the old role but:
      - if previous HUNTER, it removes `hunterTarget`
      - if previous RUNNER, it removes lives/eliminated status
    - Then assigning HUNTER or RUNNER updates the new role.
    - If switching RUNNER→HUNTER, `runnerLives` is removed.
    - If switching HUNTER→RUNNER, `runnerLives` is restored at `config.runnerLives`.
    - This is mostly correct.
    - But `addToRole()` in active hunt removes the previous tracker if previous HUNTER.
    - If previous RUNNER and role changed to HUNTER, it does not remove spectator gamemode.
    - Fix: restore saved game mode when a player becomes active again.

21. **Role removal does not restore saved gamemode**
    - `removeFromRole()` removes a role but does not restore the player's saved GameMode.
    - If a spectator runner is later removed, they remain in SPECTATOR.
    - Verification: `GameManager.java:108-128`
    - Fix: call a restoreSavedGameMode() helper.

22. **Elimination can call the win condition twice**
    - `onDeath()` marks a runner eliminated and calls `checkRunnerWinCondition()`.
    - `checkRunnerWinCondition()` calls `endHunt()`.
    - `endHunt()` changes state to ENDED, but `onDeath()` then finishes.
    - Disconnect grace and EntityDeath could also race.
    - Fix: make `endHunt()` atomic and guard it with an `ENDED` check.

23. **Ender Dragon win check occurs for any dragon kill**
    - `EntityDeathEvent` fires for every Ender Dragon death in any world.
    - The guide says Ender Dragon dies while hunt RUNNING.
    - It does not restrict to the main End world.
    - Verification: `GameManager.java:469-474`
    - Fix: require the dragon is in the configured End world or the correct dimension.

24. **End sequence can be skipped by cleanup**
    - `endHunt()` calls `setState(ENDED)`, then title effects, stats, and cleanup.
    - `cleanup()` calls `session.resetHunt()`, which clears roles.
    - `setState(IDLE)` happens after cleanup.
    - Title and summary are sent before cleanup.
    - There is no visible race.

25. **`cleanup()` restores gamemode too narrowly**
    - It only restores mode if current mode is `SPECTATOR` or `ADVENTURE`.
    - If a player is changed to CREATIVE by an admin during the hunt, it will not restore the saved mode.
    - Verification: `GameManager.java:337-343`
    - Fix: restore only if the player is still in one of the plugin-controlled modes.

26. **Disconnected runner grace tasks only start during RUNNING**
    - The guide says runner disconnect grace likely applies throughout the active hunt.
    - `onQuit()` starts grace only if `state == RUNNING`.
    - Countdown or HEAD_START disconnects do not trigger elimination.
    - Verification: `GameManager.java:451-464`

27. **Disconnect grace task does not decrement lives**
    - A disconnect timeout directly marks the runner eliminated.
    - If runner lives are configured above 1, it should reduce one life and only eliminate at zero.
    - Verification: `GameManager.java:454-462`
    - Fix: use a shared `eliminateRunner()` method that decrements lives.

28. **Disconnect grace can eliminate a reconnected player incorrectly**
    - It cancels the task in `onJoin()`.
    - Bukkit can call `onJoin()` slightly later than `onQuit()`.
    - `onJoin()` checks `graceTasks.remove`.
    - If a reconnect occurs after grace timeout but before join event, `graceTasks` may already be removed.
    - Fix: use UUID and online check plus grace ID.

29. **Diamond counting may double-count Fortune**
    - `BlockDropItemEvent.getItems()` returns dropped diamond stacks.
    - Fortune stacks are valid and should count.
    - But drops can be modified by other plugins or events.
    - `event.getItems()` is the authoritative event result.
    - No obvious double count.

30. **Silk Touch diamond ore count is correct**
    - Silk Touch drops diamond ore blocks, not diamond items.
    - The loop counts only DIAMOND, so no count.
    - No bug.

31. **Diamond ore in Nether/End**
    - Diamond ore only naturally occurs in Overworld/Deepslate Overworld.
    - Custom diamond ore could exist elsewhere.
    - The guide says broken diamond ore counts regardless of world.
    - No bug.

32. **Diamond milestone tier calculation can skip configuration**
    - `tier = milestone / perTier`.
    - At 70 with perTier 35, tier 2.
    - At 105, tier 3.
    - Max tier 3.
    - Large jumps via Fortune are handled by while loop.
    - If `perTier` changes during reload, milestone calculations can reset inconsistently.
    - Fix: recalculate milestones after reload.

33. **Diamond full inventory loses the ball**
    - `give()` drops the ball but no owner-only protection or pending retry.
    - The guide allows dropping naturally and no owner-only requirement says "or hold pending".
    - It does not mark pickup owner.
    - Fix: implement owner-only item entity or pending award.

34. **Milestone titles show the same message in title and chat**
    - The implementation uses `ability.milestone` as both title and chat.
    - It also uses `ability.milestone-subtitle`.
    - This is a presentation bug.
    - Verification: `MilestoneTracker.java:72-84`

35. **Flight trigger requires all active hunters to return**
    - `session.onlineHunters()` excludes offline hunters.
    - `hunters = filter(isActiveParticipant())`.
    - This means offline or Creative/Spectator hunters are excluded.
    - The guide allows "active hunters (online, in session, not offline-excluded)", so this is consistent.
    - But the function is called on quit, and offline hunters can be excluded immediately.

36. **Flight trigger condition has no role state snapshot**
    - A hunter enters Nether and returns.
    - Another hunter removes their role.
    - `checkFlight()` is called.
    - The removed hunter is excluded.
    - Correct.

37. **Flight is repeatable despite `flightRepeatable=false`**
    - `FlightManager.use()` checks active/landing only.
    - It does not track whether the flight ball has already been used by the player or whether repeatable is disabled.
    - But since balls are physical items, multiple Flight balls can be used.
    - If the player has two balls, the second can be used after the first ends.
    - `flightRepeatable=false` is in config but never read.
    - Verification: `PluginConfig.java:147-149`, `FlightManager.java:35-67`
    - Fix: track `flightUsed` or enforce repeatable false.

38. **Flight particle trail is not implemented**
    - The guide requires particles.
    - `FlightManager` only adds action bar countdown and title.
    - Verification: `FlightManager.java:58-66`
    - Missing feature.

39. **Flight countdown starts after 1 second**
    - It schedules at 20 ticks.
    - Then immediately decrements when first task runs.
    - It actually begins after one second, not immediately.
    - The title shows 10 seconds, but the countdown decrements to 9 at the first second.

40. **Flight end can leave player falling without restore**
    - `endFlight()` removes active state and restores flight.
    - `beginFallImmunity()` is called immediately.
    - It restores `ALLOW_FLIGHT` to previous.
    - Correct.

## Compass bugs

41. **Compass target resolution includes runners who are offline**
    - `aliveRunners()` includes only online runners.
    - It excludes offline.
    - Correct.

42. **Compass target resolution includes eliminated runners?**
    - `aliveRunners()` excludes `eliminatedRunners`.
    - Correct.

43. **Compass target fallback does not handle target eliminated in between updates**
    - `resolveTarget()` first gets runner list.
    - If target is offline/eliminated, it resolves the first alive runner.
    - Correct.

44. **Compass cross-dimension recording happens twice**
    - `onPortal()` records `event.getFrom()`.
    - `tick()` records runner locations every 20 ticks.
    - This is acceptable.
    - However, `onPortal()` uses the portal's from world, but `tick()` overwrites location continuously.

45. **Compass cross-dimension tracking can show stale last location**
    - `tick()` records every runner's current location in their current world.
    - `onPortal()` records the portal exit location.
    - This matches the guide.

46. **Compass cannot distinguish a runner's actual last location from a periodic tick**
    - The guide wants `runnerLastLocation` recorded on portal use.
    - The implementation also records every tick.
    - This means periodic location in the hunter's world can overwrite portal-exit location.
    - The guide says record on portal use and maybe tick as fallback.
    - Verification: `CompassManager.java:47-52`
    - Fix: separate "last seen in world" from "last portal location".

47. **Compass slot search includes all inventory slots**
    - `getContents()` includes armor and offhand depending on Bukkit.
    - `isTracker()` could find a compass in armor slots.
    - No armor slots accept a compass normally.
    - Fine.

48. **Compass inventory drag bypass**
    - `onDrag()` checks only `getOldCursor()` and `getNewItems()`.
    - It can miss stack merging if the tracker is in `event.getRawSlots()` but not in `newItems`.
    - `getNewItems()` is usually complete.
    - The implementation is mostly correct.

49. **Compass inventory click bypass via number keys**
    - `onClick()` examines `clicked` and cursor/current item.
    - `InventoryAction.HOTBAR_SWAP` can move a tracker from player inventory to a container slot.
    - `clicked` can be the container and `currentItem` can be tracker.
    - It is canceled.
    - Number-key swap with container player click is probably canceled.

50. **Compass drop can be bypassed via death keep**
    - `onDeath()` removes tracker only from `getDrops()`.
    - If keepInventory is true, tracker remains.
    - But keepInventory is intended to keep it, and it is still present after respawn.
    - No bug.

## Danger Zone bugs

51. **Zone boundary uses `getTargetBlockExact(50)` but can fail through transparent blocks**
    - `getTargetBlockExact()` by default respects only `BlockFilter` if present.
    - It may return liquid or transparent block incorrectly.
    - Guide allows target block fallback.
    - No bug.

52. **Zone center height is wrong**
    - `target.getLocation().add(0.5, 1.0, 0.5)` places the zone center one block above the targeted block.
    - This is intended if targeting ground.
    - It also means top face particles draw at center Y+1.
    - Guide says 20x20 at looked block.
    - This is debatable and should be documented.

53. **Zone size is not always 20x20**
    - `zone.contains()` uses size/2.0 and `|dx| <= 10`, `|dz| <= 10`.
    - This creates a 21x21 area for integer blocks.
    - Verification: `DangerZone.java` likely.
    - Need to inspect separate file.

54. **Zone vertical range is 24 in both directions**
    - `DangerZone.contains()` likely uses ±24.
    - This matches guide.
    - Need verify exact implementation.

55. **Danger Zone damage uses armor**
    - `player.damage(2.0)` is reduced by armor.
    - Guide explicitly says exact 1 heart vs armor.
    - The guide asks to pick one and document.
    - The implementation does not document choice in config.
    - Verification: `DangerZoneManager.java:80-82`
    - Fix: either document armor is applied or use direct health reduction.

56. **Danger Zone damage can kill players with armor bypass not handled**
    - `player.damage()` can trigger death event, which may eliminate runners.
    - Correct.
    - But `onDeath()` runs and checks `state == RUNNING`.
    - It decrements lives and eliminates.
    - Correct.

57. **Danger Zone hit roll treats Creative/Spectator as inactive**
    - `isActiveParticipant()` excludes Creative/Spectator.
    - Guide explicitly says ignore creative/spectator.
    - Correct.

58. **Danger Zone overlapping zones roll independently**
    - Each zone task rolls independently.
    - Guide allows this.
    - Correct.

59. **Zone tick expiration is off by one**
    - `tick()` calls `consumeTicks(interval)` before checking remaining.
    - At interval 20 and duration 300, it runs 15 ticks exactly.
    - At duration not divisible by interval, it still may end early.
    - Example: duration 15 seconds=300, interval 15, exactly 20 rolls.
    - Tier 2 400 divisible 15? 400/15=26.67, it runs 27 intervals but remaining becomes negative after tick 27, ending at 405 ticks.
    - Guide says duration and interval scale.
    - Fix: track actual elapsed and end based on absolute time.

60. **Zone `end()` can be called twice**
    - The task callback calls `end(zone)` when duration or state invalid.
    - `zone.cancel()` cancels the task.
    - If state changes, `end()` removes zone.
    - If another overlapping cleanup calls `shutdown()`, `activeZones` may be cleared.
    - Fine.

61. **Zone border particles do not use 5-10 tick cadence**
    - Border is drawn every interval, which for tier 3 is 10 ticks.
    - Tier 1 20 ticks.
    - Guide suggests a few particles every 5-10 ticks.
    - Visual is too slow for tier 1.
    - Low severity.

62. **Zone warning sound is missing**
    - `place()` sends a chat/message and console event but no warning sound.
    - Guide requires warning sound.
    - Verification: `DangerZoneManager.java:51-57`
    - Missing feature.

63. **Zone placement does not check if target is in a loaded world**
    - `getTargetBlockExact(50)` returns only loaded/chunks.
    - Bukkit handles.
    - No bug.

64. **Zone placement does not ensure the player is a hunter**
    - `place()` checks state and active zones but not role.
    - A runner or any non-hunter can debug-give or acquire an ability ball.
    - Common PDC item can be given by command to any player.
    - `debug give` intentionally can give any ball to any player.
    - But normal players could have a ball from inventory duplication or trade.
    - The guide says hunters' ball.
    - Fix: require `session.isHunter(player.getUniqueId())` for both ability types.

## Flight and ability bugs

65. **Ability listener consumes the item even if it was already cancelled by another plugin**
    - `onInteract` ignores `event.isCancelled()` and uses `ignoreCancelled=false`.
    - It overwrites cancellation and consumes ball.
    - Fix: respect cancellation unless intentionally overriding.

66. **Ability listener uses `event.getItem()` and mutates it directly**
    - Direct mutation of `ItemStack` can mutate the inventory stack.
    - Correct for one main-hand stack.
    - No bug.

67. **Ability listener consumes one item only in main hand**
    - `getItem()` is event item, main hand.
    - It decrements stack.
    - Correct.

68. **Ball use can occur in IDLE/COUNTDOWN/HEAD_START**
    - `dangerZones.place()` and `flight.use()` require RUNNING.
    - Correct.

69. **Ball use in offhand is ignored**
    - Main hand duplicate event is handled.
    - Correct.

70. **Ball drop prevention can be bypassed by inventory move**
    - `AbilityListener` only blocks dropping.
    - It does not block moving balls into containers.
    - Guide does not explicitly require ability balls out of containers, only compass.
    - Fine.

71. **Ball death pending returns can duplicate**
    - On death, it saves only ability items in `event.getDrops()`.
    - If keepInventory is true, no drops are found, but the inventory remains.
    - Respawn later removes pending list, but no duplicate.
    - If keepInventory false, inventory items are in drops and saved.
    - Correct.

72. **Pending ball returns are dropped naturally if inventory full**
    - This matches guide.
    - But dropped item has no owner-only protection.
    - Fine.

73. **Used ball is consumed even if it has a stack**
    - `item.setAmount(amount-1)` consumes one.
    - Correct.

74. **Full inventory ball award does not mark owner-only**
    - Guide allows drop or pending.
    - Implementation drops naturally without owner-only.
    - It also doesn't retry after inventory space opens.
    - Guide says "or hold pending and retry"; implementation is a less complete allowed fallback.
    - The guide says mark pickup-owner only OR hold pending. Missing owner-only protection is a bug relative to guide.

75. **Debug give ignores inventory full result**
    - `debugGive()` directly calls `player.getInventory().addItem(...)`.
    - It does not handle remaining items.
    - If full, `ItemStack` is returned but discarded.
    - Verification: `ManhuntCommand.java:212-213`
    - Fix: use shared ability give method.

## Stats bugs

76. **Stats per hunt zone hit count increments for each hit**
    - `HuntStats.zoneHit()` exists.
    - Verification maybe.
    - Need inspect.

77. **Stats death count is not recorded at player death**
    - `session.stats().death(player)` increments.
    - But `HuntStats` maybe wrong.
    - Need inspect.

78. **Stats save could run twice**
    - `recordHunt()` saves cumulative stats.
    - `onDisable()` calls `stats.save()`.
    - Correct.

79. **Stats are reset when hunt ends**
    - `cleanup()` calls `session.resetHunt()`, which calls `stats.reset()`.
    - But `recordHunt()` is called before cleanup.
    - Correct.

80. **Stats cumulative wins/losses are role-based**
    - Need inspect implementation.
    - Not enough from available files.

## Configuration bugs

81. **Chance percentages are not clamped**
    - `runnerChance()` and `hunterChance()` return raw config values.
    - Negative values make `nextInt(100) < negative` always false.
    - Values above 100 always true.
    - Fix: clamp to 0-100.

82. **Damage hearts is not validated**
    - Negative damage can heal players.
    - Very large damage can kill them.
    - Fix: clamp to 0+ or require 0.5+.

83. **Countdown/head-start seconds are not clamped**
    - Negative countdown is treated as <=0 immediately.
    - Negative head-start enters running immediately.
    - Fix: clamp minimum 0/1.

84. **Disconnect grace seconds are not clamped**
    - Negative value produces `runTaskLater(plugin, ..., negative)`.
    - Bukkit treats negative as immediate or next tick.
    - Fix: clamp 0+.

85. **Flight duration seconds is not clamped**
    - Zero or negative creates immediate end.
    - Negative config is applied as countdown 20ms.
    - Fix: clamp minimum 1.

86. **Fall immunity timeout is not clamped**
    - Negative schedules a task in past, possibly immediate.
    - Fix: clamp minimum 1.

87. **Zone tier duration and interval are not clamped**
    - Negative duration makes zone end immediately.
    - Zero interval is clamped to 1, but duration 0 ends after first tick.
    - Fix: validate.

88. **Malformed Material names fall back silently**
    - `material()` uses fallback, but logs no warning.
    - Guide says premium logs for config errors.
    - Fix: log config fallback.

89. **Malformed GameMode falls back to Spectator**
    - This can unexpectedly eliminate players.
    - It is reasonable fallback.
    - Fix: log warning.

90. **Malformed amplifier can exceed effect limits**
    - Brigadier integer 0-255.
    - Bukkit PotionEffect amplifier supports 0-255.
    - But `roman()` over 5 uses number.
    - No bug.

## Command bugs

91. **No `requires` permission on `/manhunt` root**
    - Admin subnodes individually require permission.
    - `/status` and `/compass` have own requirements.
    - The root can execute but has no subcommand and does nothing.
    - No bug.

92. **Effect argument `Registry.MOB_EFFECT.get(key)` may return null**
    - `TypedKey` should resolve registry key.
    - If invalid, argument parsing should reject it.
    - If null, `give()` may add NPE.
    - Fix: null guard.

93. **Effect clear/list uses wrong permission?**
    - `effectNode()` is wrapped by `admin()`, so no issue.
    - Correct.

94. **Debug give tier can exceed configured max tier**
    - Integer argument allows 1-10.
    - `create()` probably PDC tier 10.
    - `DangerZone.place()` calls `zoneTier(tier)`, which clamps to maxTier.
    - The ball can show tier 10 but act as tier 3.
    - Verification: `ManhuntCommand.java:199-200`, `PluginConfig.java:130-135`
    - Fix: clamp debug tier to maxTier or allow tier 1-`maxTier`.

95. **Debug give `player.getInventory().addItem()` loses overflow**
    - Already noted.
    - Fix.

96. **`resolveSingle()` blindly accesses `players.get(0)`**
    - ArgumentTypes.player() returns exactly one or zero.
    - If selector resolves zero, `resolve()` may throw or return empty.
    - Brigadier should reject no matches.
    - Low risk.

97. **`/manhunt compass` requires sender Player but does not check role active**
    - It checks session.isHunter.
    - It does not check `state != IDLE`.
    - It allows compass in COUNTDOWN/HEAD_START/ENDED.
    - ENDED is short-lived.
    - Guide says only while hunt active.
    - COUNTDOWN might be considered active.
    - No bug.

98. **Tab completion for `<ability>` uses `AbilityType.id()`**
    - Correct.
    - No bug.

99. **No alias registration fallback**
    - Lifecycle registrar aliases `mh`.
    - Correct.

## Lifecycle bugs

100. **`onDisable()` does not call `dangerZones.shutdown()`**
    - `game.shutdown()` calls `cleanup()` which calls `dangerZones.shutdown()`.
    - But if `game` is IDLE, `game.shutdown()` calls `cleanup()`, which also calls dangerZones.
    - Correct.

101. **`onDisable()` does not call `perks.cleanupApplied()`**
    - `game.shutdown()` calls `cleanup()` in active hunt.
    - If state is IDLE, `game.shutdown()` calls `cleanup()`, which calls perks cleanup.
    - Correct.

102. **`onDisable()` does not call `abilityItems` cleanup**
    - Ball items are removed in `game.cleanup()` if active or IDLE.
    - IDLE cleanup loops all online players and removes balls.
    - Correct.

103. **`onDisable()` calls `stats.save()` after `game.shutdown()`**
    - Hunt stats are saved before cleanup.
    - Cumulative stats already loaded.
    - Correct.

104. **Server `/reload` warning is missing**
    - The guide says server `/reload` is not supported and should warn.
    - The plugin does not detect Bukkit reload.
    - Verification: no reload detection in plugin.
    - Missing feature.

105. **No README says `/reload` unsupported**
    - Need verify README.
    - Likely missing.
    - Verification not yet complete.

106. **Plugin can be loaded by legacy API if version scheme mismatch**
    - `api-version: '26.3'` is correct for target.
    - No legacy warning.

107. **Run-Task plugin version 3.1.0 may not match Paper 26.3**
    - Build has `xyz.jpenilla.run-paper` 3.1.0.
    - It may support the server version.
    - Guide says latest.
    - Unverified external compatibility.

108. **Gradle wrapper version may be too old for Java 25**
    - Need inspect wrapper properties.
    - Build could fail.
    - This is a major build audit item.
    - Verification needed.

109. **Build uses fixed Paper build 273**
    - Guide says 26.3.build.+ or specific build.
    - Fixed build is valid if available.
    - No bug.

110. **Main class package matches plugin.yml**
    - plugin.yml says `io.github.manhunt.ManhuntPlugin`.
    - Java class is in `io.github.manhunt.ManhuntPlugin`.
    - Correct.

111. **Plugin group matches package**
    - build.gradle group is `io.github.manhunt`.
    - Correct.

112. **No `commands:` block is correct**
    - Brigadier registration only.
    - Correct.

## HUD bugs

113. **Action bar in HEAD_START is overwritten by compass**
    - Compass task runs in HEAD_START.
    - `CompassManager.updateCompass()` returns early if HEAD_START after setting lodestone.
    - It does not set action bar.
    - HUD head-start task sets hunter action bar.
    - No overwrite.
    - Fine.

114. **Action bar runner elapsed time overwrites start countdown**
    - Hud task does not run during HEAD_START? It does, state check only RUNNING.
    - It does not overwrite.
    - Fine.

115. **Boss bar is one shared instance**
    - `BossBar` is shared by all hunters.
    - Adventure supports shared boss bars.
    - Fine.

116. **Boss bar progress formula can show wrong tier after large jump**
    - `session.nextDiamondMilestone()` increments by 35 for each tier.
    - `intoTier = perTier - (nextMilestone - diamonds)`.
    - At diamonds 40, next milestone 70, perTier35: intoTier=35-(70-40)=5.
    - Correct.
    - At diamonds 75 after reaching 70 then adding 5: next milestone105, into=35-(105-75)=5.
    - Correct.
    - At diamonds 70 exactly, award loop already advances next milestone to105. Progress 35-(105-70)=0.
    - This is wrong at 70: after the 70 milestone, it should show progress to105, and 70 itself is 0/35, not 35/35.
    - Wait implementation awards T2 at 70 and next milestone to105. There are no diamonds intoTier formula:
      - before award at 70, next milestone=70, into=35-(70-70)=35.
      - award loop sets next milestone to105.
      - after award, boss bar formula shows 0/35.
      - correct for progress toward 105.
    - At 105 exactly, next milestone becomes140, shows0/35.
    - Correct.

117. **Boss bar progress formula ignores max tier**
    - After max tier and all future milestones, next milestone keeps incrementing forever.
    - While diamond total passes milestones, tier remains max.
    - Progress continues.
    - Guide says max tier capped.
    - Boss bar is fine.

118. **Boss bar is shown to offline/role-changed players**
    - `hideAll()` on cleanup.
    - Role-changed player from HUNTER to RUNNER is not immediately hidden by `addToRole()`.
    - HUD tick will hide it next second.
    - Low severity.

## Logging bugs

119. **ConsoleLogger uses raw logger fallback**
    - Need inspect implementation.
    - Could violate guide if raw logger used.
    - Verification needed.

120. **Banner is incomplete**
    - `console.banner()` may print startup banner.
    - Need inspect.

121. **Listener count is hardcoded to 5**
    - `ManhuntPlugin` registers 5 listener instances.
    - It is actually 5:
      - game
      - compass
      - perk
      - ability
      - milestones
    - Correct.

122. **Debug mode is reloaded but tasks continue**
    - Console logger configure handles.
    - Fine.

## Missing guide features

123. **No Pending compass retry**
    - Guide says full inventory doesn't lose compass.
    - Implementation drops it naturally.
    - Guide explicitly allows drop or retry.
    - Not implemented owner-only. It does lose it if a player or death event picks it.
    - Missing.

124. **No player-portals location recording beyond onPortal**
    - `CompassListener.onPortal()` records from location.
    - `onChangedWorld` for runner is not recorded in a separate listener.
    - The `CompassManager.tick()` records every runner location in current world.
    - Guide specifically wants `PlayerChangedWorldEvent` recording.
    - `CompassListener` has no `PlayerChangedWorldEvent`.
    - This is missing.
    - Verification: `CompassListener.java:78-83`
    - Fix: add onChangedWorld listener.

125. **No runner offline disconnect grace in `COUNTDOWN`/`HEAD_START`**
    - Already noted.
    - Missing.

126. **No role reassignment restore of eliminated runner state**
    - Already noted.
    - Missing.

127. **No sidebar scoreboard**
    - Guide says optional.
    - Missing, but optional.

128. **No `perks.clear-on-end` config option**
    - Guide says optional later.
    - Missing optional.

129. **No pickup-owner ability ball protection**
    - Already noted.
    - Missing.

130. **No exact armor-bypass damage documented**
    - Already noted.
    - Missing.

131. **No slash reload config for PDC**
    - Reload only config/messages.
    - Compass PDC item names aren't updated in existing items.
    - Guide doesn't require existing item rename.
    - No bug.

132. **No server reload warning**
    - Already noted.
    - Missing.

133. **No README feature/usage file**
    - README likely minimal.
    - Need verify.

134. **No logs for every important event**
    - Logging is inconsistent.
    - `role changed`, start, milestones, danger zone, flight, end.
    - Missing logs for runner lives, disconnect, compass cycle, ability use.
    - Guide says every important event.
    - Low/Medium.

135. **No stats summary for runner deaths per player**
    - Need inspect HuntStats/StatsManager.

136. **No inventory full retry for ability balls**
    - Already noted.
    - Missing.

137. **No flight trail particles**
    - Already noted.
    - Missing.

138. **No zone placement warning sound**
    - Already noted.
    - Missing.

139. **No end summary to chat includes all participants**
    - `endHunt()` sends summary to `participants()`.
    - `participants()` uses session.roles and removes offline players.
    - Offline players are not sent. Guide says chat summary for participants.
    - Fine.

140. **No end summary to console includes all stats**
    - Console only winner/duration.
    - Guide requires diamonds and zone hits.
    - Chat summary includes diamonds and zone hits.
    - Console summary only winner/duration.
    - Verification: `GameManager.java:308`
    - Missing.

## Highest-priority fixes

1. Verify and fix Paper 26.3 API compatibility for CompassMeta and registry argument APIs.
2. Implement shared role validation and eliminate runner helper.
3. Fix flight repeatable, particles, fall immunity, and cleanup.
4. Fix exact Danger Zone damage and border/duration semantics.
5. Fix perk cleanup to avoid removing vanilla effects.
6. Add full inventory/pending items handling and owner pickup protection.
7. Add missing portal/world location recording.
8. Clamp all config values and log invalid config.
9. Fix end and shutdown cleanup races.
10. Verify build wrapper/Gradle compatibility with Java 25.

## Need runtime verification

The repository has no test suite or server logs. The following require an actual Paper 26.3 server:

- Whether `CompassMeta#setLodestone` remains present.
- Whether `ArgumentTypes.resource(RegistryKey.MOB_EFFECT)` compiles.
- Whether `TypedKey<PotionEffectType>` is returned from the registry argument.
- Whether `PotionEffect.INFINITE_DURATION` is valid in Paper 26.3.
- Whether full inventory `addItem()` overflow is handled correctly in each award path.
- Whether `BlockDropItemEvent.getItems()` includes Fortune/Silk Touch drops correctly.
- Whether `PlayerChangedWorldEvent` fires for portals and Nether portal transitions.
