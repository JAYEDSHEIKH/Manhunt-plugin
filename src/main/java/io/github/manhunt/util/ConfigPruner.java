package io.github.manhunt.util;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Removes obsolete keys or whole sections from a YAML file while keeping the
 * rest of the file (including comments) byte-for-byte intact. A timestamped
 * backup is written before the file changes.
 */
public final class ConfigPruner {

    private record Frame(String key, int indent) {
    }

    private ConfigPruner() {
    }

    /**
     * @param sections section paths to remove together with their children
     * @param keys     scalar paths to remove
     * @return true when the file changed
     */
    public static boolean remove(File file, List<String> sections, List<String> keys,
                                 File backupDir) throws IOException {
        if (!file.exists()) {
            return false;
        }
        List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
        List<String> output = new ArrayList<>();
        Deque<Frame> stack = new ArrayDeque<>();
        boolean changed = false;
        for (String line : lines) {
            String trimmed = line.stripLeading();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                output.add(line);
                continue;
            }
            int indent = line.length() - trimmed.length();
            while (!stack.isEmpty() && indent <= stack.peek().indent()) {
                stack.pop();
            }
            int colon = trimmed.indexOf(':');
            if (colon < 0) {
                output.add(line);
                continue;
            }
            String key = trimmed.substring(0, colon).trim();
            String rest = trimmed.substring(colon + 1).strip();
            boolean section = rest.isEmpty() || rest.startsWith("#");
            String path = path(stack, key);

            boolean drop = keys.contains(path) || inSection(path, sections);
            if (drop) {
                changed = true;
            } else {
                output.add(line);
            }
            if (section) {
                stack.push(new Frame(key, indent));
            }
        }
        if (changed) {
            ConfigMerger.backup(file, backupDir);
            Files.write(file.toPath(), output, StandardCharsets.UTF_8);
        }
        return changed;
    }

    private static boolean inSection(String path, List<String> sections) {
        for (String section : sections) {
            if (path.equals(section) || path.startsWith(section + ".")) {
                return true;
            }
        }
        return false;
    }

    private static String path(Deque<Frame> stack, String key) {
        StringBuilder builder = new StringBuilder();
        List<Frame> frames = new ArrayList<>(stack);
        for (int i = frames.size() - 1; i >= 0; i--) {
            builder.append(frames.get(i).key()).append('.');
        }
        return builder.append(key).toString();
    }
}
