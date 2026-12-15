package io.github.manhunt.hook;

import java.util.List;
import org.bukkit.entity.Player;

/**
 * Optional SpinToWin integration boundary. {@link SpinToWinHook} implements it and is
 * only loaded when SpinToWin is installed; the rest of the plugin talks to this interface
 * so no SpinToWin class is touched on servers without it.
 */
public interface SpinIntegration {

    /** True when the SpinToWin hook is active. */
    boolean isHooked();

    /** Opens a SpinToWin UI for the player. {@code ui} may be null for the default UI. */
    void openSpin(Player player, String ui);

    /** Names of the installed {@code ui/*.yml} configs. */
    List<String> uiNames();
}
