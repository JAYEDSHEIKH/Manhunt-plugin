package io.github.manhunt.api;

import io.github.manhunt.core.GameState;
import io.github.manhunt.core.Role;
import java.util.Map;
import java.util.UUID;

/**
 * Read-only view of the current hunt, registered in Bukkit's ServicesManager.
 * Obtain it with {@code getServer().getServicesManager().load(ManhuntApi.class)}.
 */
public interface ManhuntApi {

    /** Current state machine value. */
    GameState state();

    /** True during countdown, head start and running. */
    boolean isHuntActive();

    /** Role of a participant, or {@code null} when the player has no role. */
    Role roleOf(UUID playerId);

    /** Snapshot of every assigned role. */
    Map<UUID, Role> roles();

    /** Milliseconds since the hunt started, or 0 while idle. */
    long elapsedMillis();

    /** Elapsed hunt time as {@code mm:ss}. */
    String formattedTimer();

    /** Diamonds mined by hunters during this hunt. */
    int diamondsMined();

    /** Diamond count of the next milestone. */
    int nextDiamondMilestone();

    /** Assigned hunters (debug dummies included while they exist). */
    int hunters();

    /** Runners that have not been eliminated yet (debug dummies included while they exist). */
    int runnersAlive();
}
