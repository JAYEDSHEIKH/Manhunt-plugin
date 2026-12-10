package io.github.manhunt.api;

import io.github.manhunt.ManhuntPlugin;
import io.github.manhunt.core.GameState;
import io.github.manhunt.core.HuntSession;
import io.github.manhunt.core.Role;
import io.github.manhunt.ui.HudManager;
import java.util.Map;
import java.util.UUID;

/** Default read-only API backed by the live game session. */
public final class ManhuntApiImpl implements ManhuntApi {

    private final ManhuntPlugin plugin;

    public ManhuntApiImpl(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public GameState state() {
        return plugin.game().state();
    }

    @Override
    public boolean isHuntActive() {
        return plugin.game().isHuntActive();
    }

    @Override
    public Role roleOf(UUID playerId) {
        return plugin.game().session().roleOf(playerId);
    }

    @Override
    public Map<UUID, Role> roles() {
        return Map.copyOf(plugin.game().session().roles());
    }

    @Override
    public long elapsedMillis() {
        HuntSession session = plugin.game().session();
        return session.startedAtMillis() == 0 ? 0 : System.currentTimeMillis() - session.startedAtMillis();
    }

    @Override
    public String formattedTimer() {
        return HudManager.formatDuration(elapsedMillis());
    }

    @Override
    public int diamondsMined() {
        return plugin.game().session().diamondsMined();
    }

    @Override
    public int nextDiamondMilestone() {
        return plugin.game().session().nextDiamondMilestone();
    }

    @Override
    public int hunters() {
        return plugin.game().countRole(Role.HUNTER);
    }

    @Override
    public int runnersAlive() {
        HuntSession session = plugin.game().session();
        int count = 0;
        for (Map.Entry<UUID, Role> entry : session.roles().entrySet()) {
            if (entry.getValue() == Role.RUNNER && !session.eliminatedRunners().contains(entry.getKey())) {
                count++;
            }
        }
        return count;
    }
}
