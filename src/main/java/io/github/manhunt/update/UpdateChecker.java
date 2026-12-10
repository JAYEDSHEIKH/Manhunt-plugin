package io.github.manhunt.update;

import io.github.manhunt.BuildInfo;
import io.github.manhunt.ManhuntPlugin;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Asynchronous update check. Does nothing until an update source is configured
 * in {@link BuildInfo} and {@code updates.check} is enabled.
 */
public final class UpdateChecker implements Listener {

    private static final Pattern NUMBER = Pattern.compile("\\d+");
    private static final Pattern JSON_VERSION =
            Pattern.compile("\"(?:latest[_ ]?version|version)\"\\s*:\\s*\"([^\"]+)\"");

    private final ManhuntPlugin plugin;
    private final AtomicReference<String> latest = new AtomicReference<>();
    private final Set<UUID> notified = new HashSet<>();
    private HttpClient client;
    private boolean started;

    public UpdateChecker(ManhuntPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (started) {
            return;
        }
        if (!plugin.config().updatesCheck()) {
            plugin.console().debug("Update check disabled (updates.check=false).");
            return;
        }
        if (BuildInfo.UPDATE_SOURCE.isBlank()) {
            plugin.console().debug("Update check skipped: no update source configured.");
            return;
        }
        started = true;
        try {
            client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(BuildInfo.UPDATE_SOURCE))
                    .timeout(Duration.ofSeconds(5))
                    .header("User-Agent", "Manhunt/" + current())
                    .GET()
                    .build();
            client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .thenAccept(response -> {
                        if (response.statusCode() != 200) {
                            plugin.console().debug("Update check returned HTTP " + response.statusCode());
                            return;
                        }
                        String version = parse(response.body());
                        if (version == null || version.isBlank()) {
                            return;
                        }
                        latest.set(version.strip());
                        plugin.console().debug("Update check: latest " + latest.get() + ", current " + current());
                        if (plugin.isEnabled()) {
                            plugin.getServer().getScheduler().runTask(plugin, this::notifyOnline);
                        }
                    })
                    .exceptionally(ex -> {
                        plugin.console().debug("Update check failed: " + ex.getMessage());
                        return null;
                    });
        } catch (RuntimeException ex) {
            plugin.console().debug("Update check could not start: " + ex.getMessage());
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        notify(event.getPlayer());
    }

    private void notifyOnline() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            notify(player);
        }
    }

    private void notify(Player player) {
        String latestVersion = latest.get();
        if (latestVersion == null || !isNewer(latestVersion, current())) {
            return;
        }
        if (!player.isOnline() || !player.hasPermission("manhunt.admin.settings")) {
            return;
        }
        if (!notified.add(player.getUniqueId())) {
            return;
        }
        plugin.messages().send(player, "update.available",
                Placeholder.unparsed("latest", latestVersion),
                Placeholder.unparsed("current", current()));
    }

    public String current() {
        return plugin.getPluginMeta().getVersion();
    }

    public String latest() {
        return latest.get();
    }

    private static String parse(String body) {
        Matcher matcher = JSON_VERSION.matcher(body);
        if (matcher.find()) {
            return matcher.group(1);
        }
        for (String line : body.split("\\R")) {
            if (!line.isBlank()) {
                return line.strip();
            }
        }
        return null;
    }

    private static boolean isNewer(String candidate, String installed) {
        int[] a = numbers(candidate);
        int[] b = numbers(installed);
        for (int i = 0; i < Math.min(a.length, b.length); i++) {
            if (a[i] != b[i]) {
                return a[i] > b[i];
            }
        }
        return a.length > b.length;
    }

    private static int[] numbers(String version) {
        Matcher matcher = NUMBER.matcher(version);
        List<Integer> values = new ArrayList<>();
        while (matcher.find()) {
            try {
                values.add(Integer.parseInt(matcher.group()));
            } catch (NumberFormatException ex) {
                values.add(0);
            }
        }
        return values.stream().mapToInt(Integer::intValue).toArray();
    }

    public void shutdown() {
        if (client != null) {
            client.close();
            client = null;
        }
        started = false;
    }
}
