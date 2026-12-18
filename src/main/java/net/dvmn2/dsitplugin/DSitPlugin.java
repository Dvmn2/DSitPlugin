package net.dvmn2.dsitplugin;

import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.dvmn2.dsitplugin.api.DSitApi;
import net.dvmn2.dsitplugin.api.event.DSitLoadedEvent;
import net.dvmn2.dsitplugin.api.event.DSitReloadEvent;
import net.dvmn2.dsitplugin.command.DSitCommand;
import net.dvmn2.dsitplugin.listener.BlockChangeListener;
import net.dvmn2.dsitplugin.listener.CrawlListener;
import net.dvmn2.dsitplugin.listener.GrabListener;
import net.dvmn2.dsitplugin.listener.PlayerSitListener;
import net.dvmn2.dsitplugin.listener.PoseListener;
import net.dvmn2.dsitplugin.listener.SessionListener;
import net.dvmn2.dsitplugin.listener.SitListener;
import net.dvmn2.dsitplugin.packet.PacketTwinFactory;
import net.dvmn2.dsitplugin.packet.ShulkerCeiling;
import net.dvmn2.dsitplugin.storage.ToggleStore;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** DSit: sitting on blocks, sitting on players, poses, crawling and grabbing players. */
public final class DSitPlugin extends JavaPlugin {

    private static final String PLACEHOLDER_API = "PlaceholderAPI";
    private static final String PACKET_EVENTS = "packetevents";

    private volatile DSitSettings settings;
    private ToggleStore toggles;
    private SitManager sit;
    private PlayerSitManager playerSit;
    private CrawlManager crawl;
    private GrabManager grab;
    private PoseEffects poseEffects;
    private @Nullable Runnable placeholderCleanup;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadSettings();

        PluginKeys keys = new PluginKeys(this);
        OperationGuard guard = new OperationGuard();
        WorldRules worldRules = new WorldRules(this::settings);
        createManagers(keys, guard, worldRules);
        registerListeners(keys, guard, worldRules);
        registerCommands();
        getServer().getServicesManager().register(DSitApi.class,
                new DSitApiImpl(sit, playerSit, crawl, grab, toggles, poseEffects), this, ServicePriority.Normal);

        toggles.start();
        sit.start();
        playerSit.start();
        grab.start();
        refreshPlaceholders();
        getServer().getPluginManager().callEvent(new DSitLoadedEvent());
        getLogger().info("DSit " + getPluginMeta().getVersion() + " enabled");
    }

    @Override
    public void onDisable() {
        if (placeholderCleanup != null) {
            placeholderCleanup.run();
            placeholderCleanup = null;
        }
        if (grab != null) {
            grab.shutdown();
        }
        if (playerSit != null) {
            playerSit.shutdown();
        }
        if (sit != null) {
            sit.shutdown();
        }
        if (crawl != null) {
            crawl.shutdown();
        }
        if (poseEffects != null) {
            poseEffects.close();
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

    /** Returns true if poses can be shown, that is, PacketEvents is installed. */
    public boolean arePosesAvailable() {
        return poseEffects != null && poseEffects.isAvailable();
    }

    /** Returns the current configuration snapshot. */
    public DSitSettings settings() {
        return settings;
    }

    private void createManagers(PluginKeys keys, OperationGuard guard, WorldRules worldRules) {
        toggles = new ToggleStore(this, this::settings);
        SitRules rules = new SitRules(this::settings, worldRules);
        SeatFactory factory = new SeatFactory(keys);
        boolean packetEvents = getServer().getPluginManager().isPluginEnabled(PACKET_EVENTS);
        if (!packetEvents) {
            getLogger().warning("PacketEvents is not installed: poses are unavailable and crawling uses "
                    + "barrier blocks");
        }
        TwinFactory twins = packetEvents ? PacketTwinFactory.of(this) : null;
        CeilingRenderer ceiling = packetEvents ? ShulkerCeiling.create(this::settings) : new BarrierCeiling();
        poseEffects = new PoseEffects(this, this::settings, twins);
        crawl = new CrawlManager(this, this::settings, toggles, worldRules, ceiling);
        sit = new SitManager(this, this::settings, keys, factory, guard, toggles, rules, poseEffects,
                crawl::isCrawling);
        playerSit = new PlayerSitManager(this, this::settings, keys, factory, guard, sit);
        grab = new GrabManager(this, keys, guard, factory, sit, playerSit, crawl, poseEffects);
    }

    private void registerListeners(PluginKeys keys, OperationGuard guard, WorldRules worldRules) {
        PluginManager pluginManager = getServer().getPluginManager();
        pluginManager.registerEvents(new SitListener(this::settings, keys, guard, sit, playerSit), this);
        pluginManager.registerEvents(new PlayerSitListener(this::settings, toggles, worldRules, playerSit, crawl),
                this);
        pluginManager.registerEvents(new CrawlListener(this::settings, crawl), this);
        pluginManager.registerEvents(new PoseListener(this::settings, sit), this);
        pluginManager.registerEvents(new BlockChangeListener(sit), this);
        pluginManager.registerEvents(new GrabListener(grab, guard), this);
        pluginManager.registerEvents(new SessionListener(this::settings, keys, guard, sit, playerSit, crawl, grab),
                this);
    }

    private void registerCommands() {
        DSitCommand command = new DSitCommand(this, this::settings, sit, crawl, grab, toggles);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            Commands registrar = event.registrar();
            registrar.register(command.createSit(), "Sit down or get up", List.of("sit"));
            registrar.register(command.createLay(), "Lie down", List.of("lay", "layback"));
            registrar.register(command.createLegsUp(), "Lie down with the legs up", List.of("legsup"));
            registrar.register(command.createBellyflop(), "Lie face down", List.of("bellyflop"));
            registrar.register(command.createSpin(), "Spin", List.of("spin"));
            registrar.register(command.createCrawl(), "Start or stop crawling", List.of("crawl"));
            registrar.register(command.createGrab(), "Hold players in a pose at an anchor", List.of("grab"));
        });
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
