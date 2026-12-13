package net.dvmn2.dsitplugin.storage;

import net.dvmn2.dsitplugin.DSitSettings;
import net.dvmn2.dsitplugin.api.ToggleType;
import net.dvmn2.dsitplugin.util.AtomicFiles;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Personal switches. Only deviations from the configured default are stored, so a player who never touched a
 * switch costs nothing. Changes happen on the main thread and the file is written asynchronously;
 * {@link #get} is safe from any thread (PlaceholderAPI).
 */
public final class ToggleStore {

    private static final String FILE_NAME = "toggles.yml";
    private static final int FORMAT_VERSION = 1;
    private static final long SAVE_INTERVAL_TICKS = 600L;

    private final Plugin plugin;
    private final Supplier<DSitSettings> settings;
    private final File file;
    private final Map<ToggleType, Set<UUID>> exceptions = new EnumMap<>(ToggleType.class);
    private final Object writeLock = new Object();
    private volatile boolean dirty;
    private long nextSequence;
    private long lastWrittenSequence;
    private @Nullable BukkitTask task;

    public ToggleStore(Plugin plugin, Supplier<DSitSettings> settings) {
        this.plugin = plugin;
        this.settings = settings;
        this.file = new File(plugin.getDataFolder(), FILE_NAME);
        for (ToggleType type : ToggleType.values()) {
            exceptions.put(type, ConcurrentHashMap.newKeySet());
        }
    }

    /** Loads the file and starts the periodic save task. */
    public void start() {
        load();
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::saveIfDirty,
                SAVE_INTERVAL_TICKS, SAVE_INTERVAL_TICKS);
    }

    /** Stops the periodic task and writes the file synchronously. */
    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        if (dirty) {
            dirty = false;
            writeBytes(++nextSequence, serialize());
        }
    }

    /** Returns the effective value of a switch. */
    public boolean get(ToggleType type, UUID player) {
        boolean deviates = exceptions.get(type).contains(player);
        return defaultOf(type) != deviates;
    }

    /** Sets a switch. */
    public void set(ToggleType type, UUID player, boolean value) {
        boolean changed = value == defaultOf(type)
                ? exceptions.get(type).remove(player)
                : exceptions.get(type).add(player);
        if (changed) {
            dirty = true;
        }
    }

    private boolean defaultOf(ToggleType type) {
        DSitSettings current = settings.get();
        return switch (type) {
            case SIT -> current.sit().defaultEnabled();
            case PLAYER_SIT -> current.playerSit().defaultEnabled();
            case CRAWL -> current.crawl().defaultEnabled();
        };
    }

    private void load() {
        if (!file.isFile()) {
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException ex) {
            quarantine(ex);
            return;
        }
        if (yaml.getInt("version", FORMAT_VERSION) > FORMAT_VERSION) {
            plugin.getLogger().warning(FILE_NAME + " was written by a newer version; unknown data will be dropped");
        }
        for (ToggleType type : ToggleType.values()) {
            for (String raw : yaml.getStringList(keyOf(type))) {
                try {
                    exceptions.get(type).add(UUID.fromString(raw));
                } catch (IllegalArgumentException ex) {
                    plugin.getLogger().warning(FILE_NAME + ": '" + raw + "' is not a UUID; skipping");
                }
            }
        }
    }

    /** Moves an unreadable file aside, so the next save does not destroy it. */
    private void quarantine(Exception cause) {
        Path backup = file.toPath().resolveSibling(FILE_NAME + ".corrupt");
        try {
            Files.move(file.toPath(), backup, StandardCopyOption.REPLACE_EXISTING);
            plugin.getLogger().log(Level.SEVERE, FILE_NAME + " is unreadable; moved to " + backup.getFileName()
                    + " and starting empty", cause);
        } catch (IOException moveFailure) {
            plugin.getLogger().log(Level.SEVERE, FILE_NAME + " is unreadable and could not be moved aside; "
                    + "it will be overwritten", cause);
        }
    }

    private void saveIfDirty() {
        if (!dirty) {
            return;
        }
        dirty = false;
        long sequence = ++nextSequence;
        byte[] bytes = serialize();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> writeBytes(sequence, bytes));
    }

    private byte[] serialize() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("version", FORMAT_VERSION);
        for (ToggleType type : ToggleType.values()) {
            List<String> ids = new ArrayList<>();
            for (UUID id : exceptions.get(type)) {
                ids.add(id.toString());
            }
            yaml.set(keyOf(type), ids);
        }
        return yaml.saveToString().getBytes(StandardCharsets.UTF_8);
    }

    /** Writes a snapshot unless a newer one was already written; a failed write is retried with the next save. */
    private void writeBytes(long sequence, byte[] bytes) {
        synchronized (writeLock) {
            if (sequence < lastWrittenSequence) {
                return;
            }
            try {
                AtomicFiles.write(file.toPath(), bytes);
                lastWrittenSequence = sequence;
            } catch (IOException ex) {
                dirty = true;
                plugin.getLogger().log(Level.SEVERE, "Could not write " + FILE_NAME, ex);
            }
        }
    }

    private static String keyOf(ToggleType type) {
        return switch (type) {
            case SIT -> "sit";
            case PLAYER_SIT -> "playersit";
            case CRAWL -> "crawl";
        };
    }
}
