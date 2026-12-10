The latest code is on `beta-2`; `main` points to the same commit. I reviewed the Beta 2 implementation and `all-problems.md`. No fixes should be assumed complete unless the code confirms them.

## Critical findings

1. **Danger Zone exact health modification is inconsistent with armor**
   - `player.damage(...)` is subject to armor.
   - The guide requires either armor damage or documented exact-health damage.
   - The config does not document the selected behavior.
   - Location: `src/main/java/io/github/manhunt/ability/DangerZoneManager.java`

2. **Perks can remove stronger vanilla effects**
   - Hunt cleanup removes every effect type tracked by the plugin.
   - A vanilla or stronger potion effect of the same type is removed too.
   - Location: `src/main/java/io/github/manhunt/perk/PerkManager.java`

3. **Perk removal protection is incomplete**
   - The listener protects only `MILK` and `COMMAND` removals.
   - Death/expiry or other Bukkit removal causes are not fully re-applied.
   - Location: `src/main/java/io/github/manhunt/perk/PerkListener.java`

## High-priority findings

4. **Ability balls can be used by non-hunters**
   - Zone and flight methods check only `RUNNING`.
   - They do not verify that the player is an active hunter.
   - Locations:
     - `src/main/java/io/github/manhunt/ability/DangerZoneManager.java`
     - `src/main/java/io/github/manhunt/ability/FlightManager.java`

5. **Flight repeatability configuration is ignored**
   - `abilities.flight.repeatable: false` is never checked.
   - Players can use multiple physical flight balls.
   - Location: `src/main/java/io/github/manhunt/ability/FlightManager.java`

6. **Flight fall immunity can end immediately**
   - The ground watcher removes immunity whenever `isOnGround()` becomes true.
   - A player using flight while grounded may lose immunity before falling.
   - Location: `src/main/java/io/github/manhunt/ability/FlightManager.java`

7. **Flight particles are missing**
   - The countdown and title are implemented.
   - The required particle trail is absent.
   - Location: `src/main/java/io/github/manhunt/ability/FlightManager.java`

8. **Runner disconnection bypasses lives**
   - Grace timeout directly marks the runner eliminated.
   - It does not reduce `runnerLives` first.
   - Location: `src/main/java/io/github/manhunt/core/GameManager.java`

9. **Disconnection grace does not cover all active states**
   - It starts only during `RUNNING`.
   - Countdown or head-start disconnects receive no elimination grace.
   - Location: `src/main/java/io/github/manhunt/core/GameManager.java`

10. **Role changes do not restore saved game modes**
   - Switching a runner to hunter or removing an eliminated runner may leave them in `SPECTATOR`.
   - Location: `src/main/java/io/github/manhunt/core/GameManager.java`

11. **Compass cross-dimension location handling is potentially incorrect**
   - Portal location and periodic tick location share the same last-location map.
   - Periodic ticks can overwrite the portal exit location.
   - Location: `src/main/java/io/github/manhunt/compass/CompassManager.java`

12. **Missing explicit runner `PlayerChangedWorldEvent` handling**
   - `CompassListener` handles `PlayerPortalEvent`.
   - It does not separately record the `PlayerChangedWorldEvent` source location.
   - Location: `src/main/java/io/github/manhunt/compass/CompassListener.java`

## Medium-priority findings

13. **Danger Zone does not play a warning sound**
14. **Danger Zone duration may overshoot the configured duration**
15. **Zone size is possibly 21×21 instead of 20×21-style matching**
16. **Ender Dragon kill is not restricted to the End**
17. **Changed damage/hearts can be negative or invalid**
18. **Chance percentages are not clamped to 0–100**
19. **Flight duration and fall-immunity timeout are not validated**
20. **Countdown and head-start timers run one tick differently than their configured seconds**
21. **Head-start blindness removes pre-existing blindness**
22. **Role-removal cleanup does not restore saved mode**
23. **Hunt cleanup restores only `SPECTATOR` and `ADVENTURE` modes**
24. **Ability drops lack owner/pending retry handling**
25. **Compass inventory-full fallback drops without owner protection**
26. **Debug tier can exceed the configured maximum**
27. **Debug give discards full-inventory overflow**
28. **Server `/reload` warning is absent**
29. **Reload does not update existing compass names**
30. **Console summary omits diamonds and zone hits**
31. **Flight trail and warning effects remain incomplete**

## Branch/build verification still needed

- Verify `CompassMeta#setLodestone(...)` against Paper 26.3/Javadoc.
- Verify `ArgumentTypes.resource(RegistryKey.MOB_EFFECT)` compilation and runtime registry behavior.
- Verify the Gradle wrapper version supports Java 25.
- Verify the Beta 2 JAR loads without legacy-plugin or lifecycle errors.
- Verify portal and world-change events against a real Paper 26.3 server.

The repository still lacks runtime test evidence, so some findings are compile/API uncertainties while others are confirmed from source control flow.
