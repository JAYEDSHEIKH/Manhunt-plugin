package io.github.manhunt.core;

import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.World;

/** A hunt participant: a real player or an extension-provided entity. */
public interface Participant {

    UUID uuid();

    String displayName();

    Location location();

    World world();

    /** Still present in the world (online for players). */
    boolean valid();

    /** Not dead and has health left. */
    boolean alive();

    void damage(double amount);

    boolean isPlayer();
}
