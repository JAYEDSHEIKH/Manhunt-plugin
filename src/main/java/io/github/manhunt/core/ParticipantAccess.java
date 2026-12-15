package io.github.manhunt.core;

import io.github.manhunt.ManhuntPlugin;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * Resolves participant UUIDs to real players, with optional fallback resolvers
 * supplied by extensions.
 */
public final class ParticipantAccess {

    private record PlayerParticipant(Player player) implements Participant {
        @Override
        public UUID uuid() {
            return player.getUniqueId();
        }

        @Override
        public String displayName() {
            return player.getName();
        }

        @Override
        public Location location() {
            return player.getLocation();
        }

        @Override
        public World world() {
            return player.getWorld();
        }

        @Override
        public boolean valid() {
            return player.isOnline();
        }

        @Override
        public boolean alive() {
            return !player.isDead() && player.getHealth() > 0;
        }

        @Override
        public void damage(double amount) {
            player.damage(amount);
        }

        @Override
        public boolean isPlayer() {
            return true;
        }
    }

    private final ManhuntPlugin plugin;
    private final List<Function<UUID, Participant>> fallbackResolvers = new ArrayList<>();

    public ParticipantAccess(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    /** Adds a non-player participant resolver (used by optional extensions). */
    public void addFallbackResolver(Function<UUID, Participant> resolver) {
        fallbackResolvers.add(resolver);
    }

    public Participant resolve(UUID id) {
        Player player = plugin.getServer().getPlayer(id);
        if (player != null && player.isOnline()) {
            return new PlayerParticipant(player);
        }
        for (Function<UUID, Participant> resolver : fallbackResolvers) {
            Participant participant = resolver.apply(id);
            if (participant != null) {
                return participant;
            }
        }
        return null;
    }

    /** Every assigned participant that currently exists. */
    public List<Participant> all() {
        List<Participant> result = new ArrayList<>();
        for (UUID id : plugin.game().session().roles().keySet()) {
            Participant participant = resolve(id);
            if (participant != null && participant.valid()) {
                result.add(participant);
            }
        }
        return result;
    }

    public List<Participant> inWorld(World world) {
        List<Participant> result = new ArrayList<>();
        for (Participant participant : all()) {
            if (participant.world().equals(world)) {
                result.add(participant);
            }
        }
        return result;
    }

    /** Living, non-eliminated runners. */
    public List<Participant> runners() {
        List<Participant> result = new ArrayList<>();
        HuntSession session = plugin.game().session();
        for (Participant participant : all()) {
            if (session.roleOf(participant.uuid()) == Role.RUNNER
                    && !session.eliminatedRunners().contains(participant.uuid())
                    && participant.alive()) {
                result.add(participant);
            }
        }
        return result;
    }

    /** Valid hunters. */
    public List<Participant> hunters() {
        List<Participant> result = new ArrayList<>();
        HuntSession session = plugin.game().session();
        for (Participant participant : all()) {
            if (session.roleOf(participant.uuid()) == Role.HUNTER) {
                result.add(participant);
            }
        }
        return result;
    }

    /** Can currently take part in zones and other active-hunt effects. */
    public boolean isActive(UUID id) {
        HuntSession session = plugin.game().session();
        if (session.roleOf(id) == null || session.eliminatedRunners().contains(id)) {
            return false;
        }
        Participant participant = resolve(id);
        if (participant == null || !participant.valid() || !participant.alive()) {
            return false;
        }
        Player player = plugin.getServer().getPlayer(id);
        if (player != null) {
            GameMode mode = player.getGameMode();
            return mode != GameMode.SPECTATOR && mode != GameMode.CREATIVE;
        }
        return true;
    }
}
