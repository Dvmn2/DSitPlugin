package net.dvmn2.dsitplugin;

import java.util.List;

import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.dvmn2.dsitplugin.api.DSitApi;
import net.dvmn2.dsitplugin.api.event.DSitLoadedEvent;
import net.dvmn2.dsitplugin.api.event.DSitReloadEvent;
import net.dvmn2.dsitplugin.command.DSitCommand;
import net.dvmn2.dsitplugin.listener.BlockChangeListener;
import net.dvmn2.dsitplugin.listener.CrawlListener;
import net.dvmn2.dsitplugin.listener.PlayerSitListener;
import net.dvmn2.dsitplugin.listener.SessionListener;
import net.dvmn2.dsitplugin.listener.SitListener;
import net.dvmn2.dsitplugin.storage.ToggleStore;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

/** DSit: sitting on blocks, sitting on players and crawling. */
public final class DSitPlugin extends JavaPlugin {

    private static final String PLACEHOLDER_API = "PlaceholderAPI";

    private volatile DSitSettings settings;
    private ToggleStore toggles;
    private SitManager sit;
    private PlayerSitManager playerSit;
    private CrawlManager crawl;
    private @Nullable Runnable placeholderCleanup;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadSettings();

        PluginKeys keys = new PluginKeys(this);
        OperationGuard guard = new OperationGuard();
        WorldRules worldRules = new WorldRules(this::settings);
        toggles = new ToggleStore(this, this::settings);
        SitRules rules = new SitRules(this::settings, worldRules);
        SeatFactory factory = new SeatFactory(keys);
        crawl = new CrawlManager(this, this::settings, toggles, worldRules);
        sit = new SitManager(this, this::settings, keys, factory, guard, toggles, rules,
                player -> crawl.isCrawling(player));
        playerSit = new PlayerSitManager(this, this::settings, keys, factory, guard, sit);

        var pluginManager = getServer().getPluginManager();
        pluginManager.registerEvents(new SitListener(this::settings, keys, guard, sit, playerSit), this);
        pluginManager.registerEvents(new PlayerSitListener(this::settings, toggles, worldRules, playerSit, crawl),
                this);
        pluginManager.registerEvents(new CrawlListener(this::settings, crawl), this);
        pluginManager.registerEvents(new BlockChangeListener(sit), this);
        pluginManager.registerEvents(new SessionListener(this::settings, keys, guard, sit, playerSit, crawl), this);

        DSitCommand command = new DSitCommand(this, this::settings, sit, crawl, toggles);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            Commands registrar = event.registrar();
            registrar.register(command.createSit(), "Sit down or get up", List.of("sit"));
            registrar.register(command.createCrawl(), "Start or stop crawling", List.of("crawl"));
        });

        getServer().getServicesManager().register(DSitApi.class,
                new DSitApiImpl(sit, playerSit, crawl, toggles), this, ServicePriority.Normal);

        toggles.start();
        sit.start();
        playerSit.start();
        refreshPlaceholders();
        pluginManager.callEvent(new DSitLoadedEvent());
        getLogger().info("DSit " + getPluginMeta().getVersion() + " enabled");
    }

    @Override
    public void onDisable() {
        if (placeholderCleanup != null) {
            placeholderCleanup.run();
            placeholderCleanup = null;
        }
        if (crawl != null) {
            crawl.shutdown();
        }
        if (playerSit != null) {
            playerSit.shutdown();
        }
        if (sit != null) {
            sit.shutdown();
        }
        if (toggles != null) {
            toggles.shutdown();
        }
    }

    /**
     * Reloads {@code config.yml} without touching active seats, stacks or crawls.
     *
     * @return false if another plugin cancelled the reload
     */
    public boolean reloadAll() {
        DSitReloadEvent event = new DSitReloadEvent();
        getServer().getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            return false;
        }
        reloadSettings();
        refreshPlaceholders();
        getServer().getPluginManager().callEvent(new DSitLoadedEvent());
        return true;
    }

    /** Returns the current configuration snapshot. */
    public DSitSettings settings() {
        return settings;
    }

    private void reloadSettings() {
        reloadConfig();
        settings = DSitSettings.parse(getConfig(), getLogger());
        Lang.setLanguage(settings.language());
    }

    private void refreshPlaceholders() {
        if (placeholderCleanup != null) {
            placeholderCleanup.run();
            placeholderCleanup = null;
        }
        if (settings.placeholderApi() && getServer().getPluginManager().isPluginEnabled(PLACEHOLDER_API)) {
            placeholderCleanup = DSitPlaceholderExpansion.register(this, sit, crawl, toggles);
        }
    }
}
