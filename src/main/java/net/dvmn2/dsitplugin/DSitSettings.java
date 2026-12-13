package net.dvmn2.dsitplugin;

import net.dvmn2.dsitplugin.config.BlockEntryRegistry;
import org.bukkit.configuration.ConfigurationSection;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;

/** Immutable snapshot of {@code config.yml}. Safe to share between threads; block lookups are main thread only. */
public record DSitSettings(
        String language,
        boolean placeholderApi,
        GetUp getUp,
        boolean allowUnsafeLocations,
        boolean allowMultiplePerBlock,
        boolean centerOnBlock,
        boolean showHints,
        Sit sit,
        PlayerSit playerSit,
        Crawl crawl,
        Pose pose,
        Set<String> worldBlacklist,
        Set<String> worldWhitelist,
        BlockEntryRegistry materialBlacklist,
        Set<String> commandBlacklist) {

    private static final String ROOT = "settings.";
    private static final List<String> DEFAULT_SIT_MATERIALS = List.of(
            "#stairs", "#slabs", "#wool_carpets", "moss_carpet", "pale_moss_carpet", "snow");
    private static final List<String> DEFAULT_COMMAND_BLACKLIST = List.of("skin", "nick");
    private static final String DEFAULT_LANGUAGE = "auto";
    private static final double MAX_DISTANCE_BLOCKS = 64.0;
    private static final int MAX_STACK = 64;
    private static final int MIN_DOUBLE_SNEAK_WINDOW_MS = 50;
    private static final int MAX_DOUBLE_SNEAK_WINDOW_MS = 5000;
    private static final int MAX_PITCH_DEGREES = 90;
    private static final int DEFAULT_DOUBLE_SNEAK_PITCH_DEGREES = 75;
    private static final int DEFAULT_DOUBLE_SNEAK_WINDOW_MS = 400;

    /** Conditions that make a seated entity get up. */
    public record GetUp(boolean onDamage, boolean onSneak, boolean returnToOrigin, boolean onBlockBreak) {
    }

    /** Sitting on blocks. */
    public record Sit(BlockEntryRegistry materials, boolean bottomPartOnly, boolean emptyHandOnly,
                      double maxDistanceBlocks, boolean defaultEnabled) {
    }

    /** Sitting on players. */
    public record PlayerSit(boolean allowPlayers, boolean allowNpcs, int maxStack, boolean sneakEjects,
                            boolean returnToBottom, boolean emptyHandOnly, double maxDistanceBlocks,
                            boolean defaultEnabled, boolean disableWhileGliding) {
    }

    /** Crawling. */
    public record Crawl(boolean getUpOnSneak, boolean corridor, boolean doubleSneak,
                        int doubleSneakPitchDegrees, int doubleSneakWindowMs, boolean defaultEnabled,
                        boolean debugShowCeiling) {
    }

    /** Poses. */
    public record Pose(boolean allowInteraction, boolean resetRest, boolean snoringSounds,
                       boolean snoringNightOnly, boolean skipNight, boolean spinNausea) {
    }

    /** Reads the snapshot; invalid values produce a warning and fall back to the default. */
    public static DSitSettings parse(ConfigurationSection config, Logger log) {
        return new DSitSettings(
                parseLanguage(config, log),
                config.getBoolean(ROOT + "integrations.placeholderapi", true),
                parseGetUp(config),
                config.getBoolean(ROOT + "allow-unsafe-locations", false),
                config.getBoolean(ROOT + "allow-multiple-per-block", false),
                config.getBoolean(ROOT + "center-on-block", true),
                config.getBoolean(ROOT + "show-hints", true),
                parseSit(config, log),
                parsePlayerSit(config, log),
                parseCrawl(config, log),
                parsePose(config),
                Set.copyOf(config.getStringList(ROOT + "world-blacklist")),
                Set.copyOf(config.getStringList(ROOT + "world-whitelist")),
                BlockEntryRegistry.parse(config.getStringList(ROOT + "material-blacklist"),
                        ROOT + "material-blacklist", log),
                parseCommandBlacklist(config));
    }

    private static String parseLanguage(ConfigurationSection config, Logger log) {
        String value = config.getString(ROOT + "language", DEFAULT_LANGUAGE).toLowerCase(Locale.ROOT);
        if (!value.equals("ru") && !value.equals("en") && !value.equals("auto")) {
            log.warning(ROOT + "language must be ru, en or auto, got '" + value + "'; using " + DEFAULT_LANGUAGE);
            return DEFAULT_LANGUAGE;
        }
        return value;
    }

    private static GetUp parseGetUp(ConfigurationSection config) {
        String p = ROOT + "get-up.";
        return new GetUp(
                config.getBoolean(p + "on-damage", false),
                config.getBoolean(p + "on-sneak", true),
                config.getBoolean(p + "return-to-origin", false),
                config.getBoolean(p + "on-block-break", true));
    }

    private static Sit parseSit(ConfigurationSection config, Logger log) {
        String p = ROOT + "sit.";
        List<String> materials = config.contains(p + "materials")
                ? config.getStringList(p + "materials") : DEFAULT_SIT_MATERIALS;
        return new Sit(
                BlockEntryRegistry.parse(materials, p + "materials", log),
                config.getBoolean(p + "bottom-part-only", true),
                config.getBoolean(p + "empty-hand-only", true),
                readDouble(config, p + "max-distance-blocks", 0.0, 0.0, MAX_DISTANCE_BLOCKS, log),
                config.getBoolean(p + "default-enabled", true));
    }

    private static PlayerSit parsePlayerSit(ConfigurationSection config, Logger log) {
        String p = ROOT + "playersit.";
        return new PlayerSit(
                config.getBoolean(p + "allow-players", true),
                config.getBoolean(p + "allow-npcs", true),
                readInt(config, p + "max-stack", 0, 0, MAX_STACK, log),
                config.getBoolean(p + "sneak-ejects", true),
                config.getBoolean(p + "return-to-bottom", false),
                config.getBoolean(p + "empty-hand-only", true),
                readDouble(config, p + "max-distance-blocks", 0.0, 0.0, MAX_DISTANCE_BLOCKS, log),
                config.getBoolean(p + "default-enabled", true),
                config.getBoolean(p + "disable-while-gliding", false));
    }

    private static Crawl parseCrawl(ConfigurationSection config, Logger log) {
        String p = ROOT + "crawl.";
        return new Crawl(
                config.getBoolean(p + "get-up-on-sneak", true),
                config.getBoolean(p + "corridor", true),
                config.getBoolean(p + "double-sneak", false),
                readInt(config, p + "double-sneak-pitch-degrees", DEFAULT_DOUBLE_SNEAK_PITCH_DEGREES, 0,
                        MAX_PITCH_DEGREES, log),
                readInt(config, p + "double-sneak-window-ms", DEFAULT_DOUBLE_SNEAK_WINDOW_MS,
                        MIN_DOUBLE_SNEAK_WINDOW_MS, MAX_DOUBLE_SNEAK_WINDOW_MS, log),
                config.getBoolean(p + "default-enabled", true),
                config.getBoolean(p + "debug-show-ceiling", false));
    }

    private static Pose parsePose(ConfigurationSection config) {
        String p = ROOT + "pose.";
        return new Pose(
                config.getBoolean(p + "allow-interaction", false),
                config.getBoolean(p + "reset-rest", true),
                config.getBoolean(p + "snoring-sounds", false),
                config.getBoolean(p + "snoring-night-only", true),
                config.getBoolean(p + "skip-night", true),
                config.getBoolean(p + "spin-nausea", false));
    }

    private static Set<String> parseCommandBlacklist(ConfigurationSection config) {
        List<String> raw = config.contains(ROOT + "command-blacklist")
                ? config.getStringList(ROOT + "command-blacklist") : DEFAULT_COMMAND_BLACKLIST;
        Set<String> result = new HashSet<>();
        for (String command : raw) {
            if (command != null && !command.isBlank()) {
                result.add(command.trim().toLowerCase(Locale.ROOT));
            }
        }
        return Set.copyOf(result);
    }

    private static double readDouble(ConfigurationSection config, String path, double def, double min, double max,
                                     Logger log) {
        double value = config.getDouble(path, def);
        if (Double.isNaN(value) || value < min || value > max) {
            log.warning(path + " must be in " + min + ".." + max + ", got " + value + "; using " + def);
            return def;
        }
        return value;
    }

    private static int readInt(ConfigurationSection config, String path, int def, int min, int max, Logger log) {
        int value = config.getInt(path, def);
        if (value < min || value > max) {
            log.warning(path + " must be in " + min + ".." + max + ", got " + value + "; using " + def);
            return def;
        }
        return value;
    }
}
