package net.dvmn2.dsitplugin.storage;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Level;

import net.dvmn2.dsitplugin.DSitSettings;
import net.dvmn2.dsitplugin.api.ToggleType;
import net.dvmn2.dsitplugin.util.AtomicFiles;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Personal switches. Only deviations from the configured default are stored, so a player who never touched a
 * switch costs nothing. Reads and writes happen on the main thread; the file is written asynchronously.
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
    private boolean dirty;
    private BukkitTask task;

    public ToggleStore(Plugin plugin, Supplier<DSitSettings> settings) {
        this.plugin = plugin;
        this.settings = settings;
        this.file = new File(plugin.getDataFolder(), FILE_NAME);
        for (ToggleType type : ToggleType.values()) {
            exceptions.put(type, new HashSet<>());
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
            writeBytes(serialize());
            dirty = false;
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
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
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

    private void saveIfDirty() {
        if (!dirty) {
            return;
        }
        dirty = false;
        byte[] bytes = serialize();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> writeBytes(bytes));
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

    private void writeBytes(byte[] bytes) {
        synchronized (writeLock) {
            try {
                AtomicFiles.write(file.toPath(), bytes);
            } catch (IOException ex) {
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
