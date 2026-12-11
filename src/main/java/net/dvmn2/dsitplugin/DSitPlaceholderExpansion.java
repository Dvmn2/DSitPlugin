package net.dvmn2.dsitplugin;

import java.util.Locale;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import net.dvmn2.dsitplugin.api.ToggleType;
import net.dvmn2.dsitplugin.storage.ToggleStore;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;

/**
 * PlaceholderAPI expansion {@code dsit}: sitting, crawling, toggle, playertoggle, crawltoggle.
 * This class is only loaded when PlaceholderAPI is present.
 */
final class DSitPlaceholderExpansion extends PlaceholderExpansion {

    private final Plugin plugin;
    private final SitManager sit;
    private final CrawlManager crawl;
    private final ToggleStore toggles;

    private DSitPlaceholderExpansion(Plugin plugin, SitManager sit, CrawlManager crawl, ToggleStore toggles) {
        this.plugin = plugin;
        this.sit = sit;
        this.crawl = crawl;
        this.toggles = toggles;
    }

    /**
     * Registers the expansion.
     *
     * @return an action that unregisters it
     */
    static Runnable register(Plugin plugin, SitManager sit, CrawlManager crawl, ToggleStore toggles) {
        DSitPlaceholderExpansion expansion = new DSitPlaceholderExpansion(plugin, sit, crawl, toggles);
        expansion.register();
        return expansion::unregister;
    }

    @Override
    public String getIdentifier() {
        return "dsit";
    }

    @Override
    public String getAuthor() {
        return String.join(", ", plugin.getPluginMeta().getAuthors());
    }

    @Override
    public String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onRequest(OfflinePlayer player, String params) {
        if (player == null) {
            return null;
        }
        var id = player.getUniqueId();
        return switch (params.toLowerCase(Locale.ROOT)) {
            case "sitting" -> Boolean.toString(sit.isSitting(id));
            case "crawling" -> Boolean.toString(crawl.isCrawling(id));
            case "toggle" -> Boolean.toString(toggles.get(ToggleType.SIT, id));
            case "playertoggle" -> Boolean.toString(toggles.get(ToggleType.PLAYER_SIT, id));
            case "crawltoggle" -> Boolean.toString(toggles.get(ToggleType.CRAWL, id));
            default -> null;
        };
    }
}
