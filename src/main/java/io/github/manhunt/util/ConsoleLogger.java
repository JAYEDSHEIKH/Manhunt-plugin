package io.github.manhunt.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;

/** Consistent, colored console output. No System.out, no raw logger calls. */
public final class ConsoleLogger {

    private static final String WIDTH = "══════════════════════════════════════";

    private final ComponentLogger logger;
    private boolean debug;
    private boolean fancy;

    public ConsoleLogger(ComponentLogger logger) {
        this.logger = logger;
    }

    public void configure(boolean debug, boolean fancy) {
        this.debug = debug;
        this.fancy = fancy;
    }

    public void banner(String version) {
        String minecraft = org.bukkit.Bukkit.getMinecraftVersion();
        String java = javaMajor();
        if (fancy) {
            logger.info(Component.text("╔" + WIDTH + "╗", NamedTextColor.DARK_GRAY));
            logger.info(Component.text("║  ", NamedTextColor.DARK_GRAY)
                    .append(Component.text("Manhunt", NamedTextColor.GOLD, TextDecoration.BOLD))
                    .append(Component.text("  v" + version, NamedTextColor.WHITE)));
            logger.info(Component.text("║  ", NamedTextColor.DARK_GRAY)
                    .append(Component.text("Paper " + minecraft + " · Java " + java, NamedTextColor.GRAY)));
            logger.info(Component.text("╚" + WIDTH + "╝", NamedTextColor.DARK_GRAY));
        } else {
            logger.info(Component.text("+--------------------------------------+", NamedTextColor.DARK_GRAY));
            logger.info(Component.text("|  Manhunt  v" + version, NamedTextColor.GOLD));
            logger.info(Component.text("|  Paper " + minecraft + " / Java " + java, NamedTextColor.GRAY));
            logger.info(Component.text("+--------------------------------------+", NamedTextColor.DARK_GRAY));
        }
    }

    private static String javaMajor() {
        String version = System.getProperty("java.version", "?");
        int dot = version.indexOf('.');
        return dot > 0 ? version.substring(0, dot) : version;
    }

    public void info(String message) {
        logger.info(prefix("▸", NamedTextColor.AQUA).append(Component.text(message, NamedTextColor.GRAY)));
    }

    public void success(String message) {
        logger.info(prefix("✔", NamedTextColor.GREEN).append(Component.text(message, NamedTextColor.GRAY)));
    }

    public void warn(String message) {
        logger.warn(prefix("!", NamedTextColor.YELLOW).append(Component.text(message, NamedTextColor.YELLOW)));
    }

    public void error(String message) {
        logger.error(prefix("✖", NamedTextColor.RED).append(Component.text(message, NamedTextColor.RED)));
    }

    public void debug(String message) {
        if (!debug) {
            return;
        }
        logger.info(prefix("·", NamedTextColor.DARK_GRAY).append(Component.text(message, NamedTextColor.DARK_GRAY)));
    }

    public void milestone(String message) {
        logger.info(prefix("★", NamedTextColor.GOLD).append(Component.text(message, NamedTextColor.GOLD)));
    }

    public void event(String message) {
        logger.info(prefix("⚡", NamedTextColor.LIGHT_PURPLE).append(Component.text(message, NamedTextColor.GRAY)));
    }

    private Component prefix(String symbol, NamedTextColor color) {
        String shown = fancy ? symbol : ascii(symbol);
        return Component.text(shown + " ", color);
    }

    private static String ascii(String symbol) {
        return switch (symbol) {
            case "▸" -> ">";
            case "✔" -> "+";
            case "✖" -> "x";
            case "★" -> "*";
            case "⚡" -> "!";
            default -> "-";
        };
    }
}
