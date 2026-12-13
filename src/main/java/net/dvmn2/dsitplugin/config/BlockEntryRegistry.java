package net.dvmn2.dsitplugin.config;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.block.data.BlockData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Immutable index of block entries parsed from a config list.
 *
 * <pre>
 * entry := name [ ";" bonus ] [ "[" state "]" ]   or   name [ "[" state "]" ] [ ";" bonus ]
 * name  := material | "namespace:material" | "#tag" | "#namespace:tag"
 * </pre>
 * An entry without a state matches every state of the material; an entry with a state matches blocks whose listed
 * properties are equal. The bonus is a seat height addition in blocks, -2.0..2.0. Lookups are main-thread only.
 */
public final class BlockEntryRegistry {

    /** Largest absolute seat height bonus accepted in a config entry, blocks. */
    public static final double MAX_BONUS_BLOCKS = 2.0;

    private final Map<Material, Double> byMaterial;
    private final Map<Material, List<StateEntry>> byState;

    private BlockEntryRegistry(Map<Material, Double> byMaterial, Map<Material, List<StateEntry>> byState) {
        this.byMaterial = byMaterial;
        this.byState = byState;
    }

    /**
     * Parses config entries. Invalid entries are skipped with a warning that names the config path.
     *
     * @param entries raw config strings
     * @param path    config path used in warnings
     * @param log     logger for warnings
     */
    public static BlockEntryRegistry parse(List<String> entries, String path, Logger log) {
        Map<Material, Double> byMaterial = new EnumMap<>(Material.class);
        Map<Material, List<StateEntry>> byState = new EnumMap<>(Material.class);
        for (String raw : entries) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            Parsed parsed = Parsed.of(raw.trim(), path, log);
            if (parsed == null) {
                continue;
            }
            for (Material material : resolve(parsed.name(), raw, path, log)) {
                add(byMaterial, byState, material, parsed, raw, path, log);
            }
        }
        Map<Material, List<StateEntry>> frozen = new HashMap<>();
        byState.forEach((material, list) -> frozen.put(material, List.copyOf(list)));
        return new BlockEntryRegistry(Map.copyOf(byMaterial), Map.copyOf(frozen));
    }

    /** Returns true if the block data matches any entry. */
    public boolean matches(BlockData data) {
        Material material = data.getMaterial();
        if (byMaterial.containsKey(material)) {
            return true;
        }
        List<StateEntry> list = byState.get(material);
        if (list == null) {
            return false;
        }
        for (StateEntry entry : list) {
            if (entry.pattern().matches(data)) {
                return true;
            }
        }
        return false;
    }

    /** Returns the seat height bonus for the block data: first matching state entry, then material entry, else 0. */
    public double bonus(BlockData data) {
        Material material = data.getMaterial();
        List<StateEntry> list = byState.get(material);
        if (list != null) {
            for (StateEntry entry : list) {
                if (entry.pattern().matches(data)) {
                    return entry.bonus();
                }
            }
        }
        return byMaterial.getOrDefault(material, 0.0);
    }

    private static void add(Map<Material, Double> byMaterial, Map<Material, List<StateEntry>> byState,
                            Material material, Parsed parsed, String raw, String path, Logger log) {
        if (parsed.state() == null) {
            byMaterial.put(material, parsed.bonus());
            return;
        }
        try {
            BlockData pattern = material.createBlockData("[" + parsed.state() + "]");
            byState.computeIfAbsent(material, key -> new ArrayList<>()).add(new StateEntry(pattern, parsed.bonus()));
        } catch (IllegalArgumentException ex) {
            log.warning(path + ": state of '" + raw + "' is not valid for "
                    + material.getKey() + "; skipping this material");
        }
    }

    private static List<Material> resolve(String name, String raw, String path, Logger log) {
        if (name.startsWith("#")) {
            NamespacedKey key = NamespacedKey.fromString(name.substring(1).toLowerCase(Locale.ROOT));
            Tag<Material> tag = key == null ? null : Bukkit.getTag(Tag.REGISTRY_BLOCKS, key, Material.class);
            if (tag == null) {
                log.warning(path + ": unknown block tag in '" + raw + "'; skipping");
                return List.of();
            }
            return List.copyOf(tag.getValues());
        }
        Material material = Material.matchMaterial(name);
        if (material == null || !material.isBlock()) {
            log.warning(path + ": unknown block in '" + raw + "'; skipping");
            return List.of();
        }
        return List.of(material);
    }

    private record StateEntry(BlockData pattern, double bonus) {
    }

    private record Parsed(String name, @Nullable String state, double bonus) {

        static @Nullable Parsed of(String raw, String path, Logger log) {
            String text = raw;
            String state = null;
            int open = text.indexOf('[');
            if (open >= 0) {
                int close = text.lastIndexOf(']');
                if (close < open) {
                    log.warning(path + ": unclosed state in '" + raw + "'; skipping");
                    return null;
                }
                state = text.substring(open + 1, close);
                text = text.substring(0, open) + text.substring(close + 1);
            }
            double bonus = 0.0;
            int semicolon = text.indexOf(';');
            if (semicolon >= 0) {
                try {
                    bonus = Double.parseDouble(text.substring(semicolon + 1).trim());
                } catch (NumberFormatException ex) {
                    log.warning(path + ": bonus of '" + raw + "' is not a number; skipping");
                    return null;
                }
                if (!Double.isFinite(bonus) || Math.abs(bonus) > MAX_BONUS_BLOCKS) {
                    log.warning(path + ": bonus of '" + raw + "' must be within -" + MAX_BONUS_BLOCKS + ".."
                            + MAX_BONUS_BLOCKS + "; skipping");
                    return null;
                }
                text = text.substring(0, semicolon);
            }
            String name = text.trim();
            if (name.isEmpty()) {
                log.warning(path + ": entry '" + raw + "' has no block name; skipping");
                return null;
            }
            return new Parsed(name, state, bonus);
        }
    }
}
