package io.github.manhunt.util;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Merges missing keys from a bundled defaults file into a user file without
 * overwriting user values. The original file is backed up before any change and
 * comments stay untouched because the merge works on lines, not on the parsed tree.
 */
public final class ConfigMerger {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    /** Added keys (with a version note when config-version changed), skipped keys and the backup. */
    public record Result(List<String> addedKeys, List<String> skippedKeys, File backup) {

        public boolean changed() {
            return !addedKeys.isEmpty();
        }
    }

    private record Entry(int index, String path, int indent, boolean section) {
    }

    private record Frame(String key, int indent) {
    }

    private ConfigMerger() {
    }

    public static Result merge(File file, YamlConfiguration user, ConfigurationSection defaults,
                               String versionKey, int bundledVersion, File backupDir) throws IOException {
        List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
        List<String> added = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        boolean changed = false;

        int currentVersion = user.getInt(versionKey, -1);
        if (currentVersion < 0) {
            List<String> merged = insertLeaf(lines, versionKey, bundledVersion);
            if (merged == null) {
                skipped.add(versionKey);
            } else {
                lines = merged;
                added.add(versionKey);
                changed = true;
            }
        } else if (currentVersion != bundledVersion) {
            int index = findScalar(lines, versionKey);
            if (index >= 0) {
                String original = lines.get(index);
                int indent = original.length() - original.stripLeading().length();
                String key = versionKey.substring(versionKey.lastIndexOf('.') + 1);
                lines.set(index, " ".repeat(indent) + key + ": " + bundledVersion);
                added.add(versionKey + " (" + currentVersion + " -> " + bundledVersion + ")");
                changed = true;
            }
        }

        List<String> keys = new ArrayList<>(defaults.getKeys(true));
        keys.sort(Comparator.comparingInt(ConfigMerger::depth));
        for (String key : keys) {
            if (key.equals(versionKey) || defaults.isConfigurationSection(key) || user.contains(key)) {
                continue;
            }
            List<String> merged = insertLeaf(lines, key, defaults.get(key));
            if (merged == null) {
                skipped.add(key);
                continue;
            }
            lines = merged;
            added.add(key);
            changed = true;
        }

        File backup = null;
        if (changed) {
            backup = backup(file, backupDir);
            Files.write(file.toPath(), lines, StandardCharsets.UTF_8);
        }
        return new Result(List.copyOf(added), List.copyOf(skipped), backup);
    }

    /** Copies a file into the backup directory with a timestamped name. */
    public static File backup(File file, File backupDir) throws IOException {
        Files.createDirectories(backupDir.toPath());
        String stamp = LocalDateTime.now().format(STAMP);
        String name = file.getName();
        int dot = name.lastIndexOf('.');
        String base = dot < 0 ? name : name.substring(0, dot);
        String extension = dot < 0 ? "" : name.substring(dot);
        File backup = new File(backupDir, base + "-" + stamp + extension);
        int counter = 1;
        while (backup.exists()) {
            backup = new File(backupDir, base + "-" + stamp + "-" + counter++ + extension);
        }
        Files.copy(file.toPath(), backup.toPath(), StandardCopyOption.COPY_ATTRIBUTES);
        return backup;
    }

    private static List<String> insertLeaf(List<String> lines, String path, Object value) {
        int dot = path.lastIndexOf('.');
        String parent = dot < 0 ? "" : path.substring(0, dot);
        String key = path.substring(dot + 1);
        List<String> withParent = ensureSection(lines, parent);
        if (withParent == null) {
            return null;
        }
        List<Entry> entries = parse(withParent);
        int indent = childIndent(entries, parent);
        int after = lastIndexInSubtree(entries, parent, withParent.size());
        List<String> copy = new ArrayList<>(withParent);
        copy.add(after + 1, " ".repeat(indent) + key + ": " + ConfigSaver.format(value));
        return copy;
    }

    private static List<String> ensureSection(List<String> lines, String path) {
        if (path.isEmpty()) {
            return lines;
        }
        List<Entry> entries = parse(lines);
        Entry existing = findExact(entries, path);
        if (existing != null) {
            return existing.section() ? lines : null;
        }
        int dot = path.lastIndexOf('.');
        String parent = dot < 0 ? "" : path.substring(0, dot);
        String key = path.substring(dot + 1);
        List<String> withParent = ensureSection(lines, parent);
        if (withParent == null) {
            return null;
        }
        entries = parse(withParent);
        int indent = childIndent(entries, parent);
        int after = lastIndexInSubtree(entries, parent, withParent.size());
        List<String> copy = new ArrayList<>(withParent);
        copy.add(after + 1, " ".repeat(indent) + key + ":");
        return copy;
    }

    private static int childIndent(List<Entry> entries, String parent) {
        int best = Integer.MAX_VALUE;
        for (Entry entry : entries) {
            if (!parent.isEmpty() && entry.path().startsWith(parent + ".")) {
                best = Math.min(best, entry.indent());
            }
        }
        if (best != Integer.MAX_VALUE) {
            return best;
        }
        Entry section = findExact(entries, parent);
        return section == null ? 0 : section.indent() + 2;
    }

    private static int lastIndexInSubtree(List<Entry> entries, String parent, int lineCount) {
        if (parent.isEmpty()) {
            return lineCount - 1;
        }
        int last = -1;
        for (Entry entry : entries) {
            if (entry.path().equals(parent) || entry.path().startsWith(parent + ".")) {
                last = Math.max(last, entry.index());
            }
        }
        return last;
    }

    private static int findScalar(List<String> lines, String path) {
        for (Entry entry : parse(lines)) {
            if (entry.path().equals(path) && !entry.section()) {
                return entry.index();
            }
        }
        return -1;
    }

    private static Entry findExact(List<Entry> entries, String path) {
        for (Entry entry : entries) {
            if (entry.path().equals(path)) {
                return entry;
            }
        }
        return null;
    }

    private static List<Entry> parse(List<String> lines) {
        List<Entry> entries = new ArrayList<>();
        Deque<Frame> stack = new ArrayDeque<>();
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            String trimmed = line.stripLeading();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            int indent = line.length() - trimmed.length();
            while (!stack.isEmpty() && indent <= stack.peek().indent()) {
                stack.pop();
            }
            int colon = trimmed.indexOf(':');
            if (colon < 0) {
                continue;
            }
            String key = trimmed.substring(0, colon).trim();
            String rest = trimmed.substring(colon + 1).strip();
            boolean section = rest.isEmpty() || rest.startsWith("#");
            StringBuilder path = new StringBuilder();
            List<Frame> frames = new ArrayList<>(stack);
            for (int frame = frames.size() - 1; frame >= 0; frame--) {
                path.append(frames.get(frame).key()).append('.');
            }
            path.append(key);
            entries.add(new Entry(index, path.toString(), indent, section));
            if (section) {
                stack.push(new Frame(key, indent));
            }
        }
        return entries;
    }

    private static int depth(String path) {
        int depth = 1;
        for (int i = 0; i < path.length(); i++) {
            if (path.charAt(i) == '.') {
                depth++;
            }
        }
        return depth;
    }
}
