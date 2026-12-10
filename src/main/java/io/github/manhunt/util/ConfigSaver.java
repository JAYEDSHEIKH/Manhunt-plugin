package io.github.manhunt.util;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.FileConfiguration;

/** Writes scalar values into config.yml while keeping comments and structure. */
public final class ConfigSaver {

    private record Frame(String key, int indent) {
    }

    public static void save(File file, FileConfiguration config, Iterable<String> paths) throws IOException {
        List<String> lines = Files.readAllLines(file.toPath());
        Deque<Frame> stack = new ArrayDeque<>();
        List<String> output = new ArrayList<>();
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
            String rest = trimmed.substring(colon + 1);
            String valuePart = rest;
            String comment = "";
            int hash = rest.indexOf(" #");
            if (hash >= 0) {
                valuePart = rest.substring(0, hash);
                comment = rest.substring(hash);
            }
            if (valuePart.isBlank() && comment.isEmpty()) {
                stack.push(new Frame(key, indent));
                output.add(line);
                continue;
            }
            List<String> path = new ArrayList<>();
            for (Frame frame : stack) {
                path.add(0, frame.key());
            }
            path.add(key);
            String joined = String.join(".", path);
            boolean replaced = false;
            for (String target : paths) {
                if (target.equals(joined)) {
                    Object value = config.get(target);
                    output.add(" ".repeat(indent) + key + ": " + format(value) + comment);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) {
                output.add(line);
            }
        }
        Files.write(file.toPath(), output);
    }

    public static String format(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Boolean || value instanceof Number) {
            return String.valueOf(value);
        }
        if (value instanceof java.util.List<?> list) {
            StringBuilder builder = new StringBuilder("[");
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) {
                    builder.append(", ");
                }
                builder.append(format(list.get(i)));
            }
            return builder.append(']').toString();
        }
        String text = String.valueOf(value);
        if (text.isEmpty() || text.matches(".*[:#\\[\\]{},&*!|>'\"%@`].*")
                || text.startsWith(" ") || text.endsWith(" ")
                || text.equalsIgnoreCase("true") || text.equalsIgnoreCase("false")
                || text.equalsIgnoreCase("null") || text.matches("[-+]?\\d+(\\.\\d+)?")) {
            return "'" + text.replace("'", "''") + "'";
        }
        return text;
    }
}
