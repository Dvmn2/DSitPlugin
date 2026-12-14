package net.dvmn2.dsitplugin.listener;

import net.dvmn2.dsitplugin.CrawlManager;
import net.dvmn2.dsitplugin.DSitSettings;
import net.dvmn2.dsitplugin.GrabManager;
import net.dvmn2.dsitplugin.Lang;
import net.dvmn2.dsitplugin.OperationGuard;
import net.dvmn2.dsitplugin.Permissions;
import net.dvmn2.dsitplugin.PlayerSitManager;
import net.dvmn2.dsitplugin.PluginKeys;
import net.dvmn2.dsitplugin.SitManager;
import net.dvmn2.dsitplugin.api.StopReason;
import org.bukkit.GameMode;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.EntitiesLoadEvent;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/** Events that end every seat, stack link or crawl of a player: quit, death, damage, teleport, game mode, commands. */
public final class SessionListener implements Listener {

    private final Supplier<DSitSettings> settings;
    private final PluginKeys keys;
    private final OperationGuard guard;
    private final SitManager sit;
    private final PlayerSitManager playerSit;
    private final CrawlManager crawl;
    private final GrabManager grabs;

    public SessionListener(Supplier<DSitSettings> settings, PluginKeys keys, OperationGuard guard, SitManager sit,
                           PlayerSitManager playerSit, CrawlManager crawl, GrabManager grabs) {
        this.settings = settings;
        this.keys = keys;
        this.guard = guard;
        this.sit = sit;
        this.playerSit = playerSit;
        this.crawl = crawl;
        this.grabs = grabs;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        releaseAll(player, StopReason.DISCONNECT);
        crawl.forget(player.getUniqueId());
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        sit.stopFor(entity, StopReason.DEATH, false);
        if (entity instanceof Player player) {
            playerSit.stopAll(player, StopReason.DEATH);
            crawl.stop(player, StopReason.DEATH);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        if (guard.isActive(player.getUniqueId())) {
            return;
        }
        releaseAll(player, StopReason.TELEPORT);
    }

    @EventHandler(ignoreCancelled = true)
    public void onGameModeChange(PlayerGameModeChangeEvent event) {
        if (event.getNewGameMode() == GameMode.SPECTATOR) {
            playerSit.stopAll(event.getPlayer(), StopReason.GAMEMODE_CHANGE);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Entity entity = event.getEntity();
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL && entity.getVehicle() != null
                && keys.roleOf(entity.getVehicle()) == PluginKeys.Role.SPACER) {
            event.setCancelled(true);
            return;
        }
        if (!settings.get().getUp().onDamage() || event.getDamage() <= 0.0
                || !(entity instanceof LivingEntity living)) {
            return;
        }
        sit.stopFor(living, StopReason.DAMAGE, true);
        if (living instanceof Player player) {
            crawl.stop(player, StopReason.DAMAGE);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission(Permissions.BYPASS_COMMAND)
                || !(sit.hasSeat(player.getUniqueId()) || playerSit.isInStack(player.getUniqueId()))) {
            return;
        }
        if (settings.get().commandBlacklist().contains(commandName(event.getMessage()))) {
            event.setCancelled(true);
            Lang.send(player, Lang.Key.ERROR_COMMAND_BLOCKED);
        }
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        List<Entity> entities = event.getEntities();
        for (Entity entity : entities) {
            sit.removeIfOrphan(entity);
            playerSit.removeIfOrphan(entity);
            grabs.removeIfOrphan(entity);
        }
    }

    private void releaseAll(Player player, StopReason reason) {
        sit.stopFor(player, reason, true);
        playerSit.stopAll(player, reason);
        crawl.stop(player, reason);
    }

    /** Extracts the lower-case command label without the slash and without a namespace prefix. */
    static String commandName(String message) {
        String text = message.startsWith("/") ? message.substring(1) : message;
        int space = text.indexOf(' ');
        String label = space < 0 ? text : text.substring(0, space);
        int colon = label.lastIndexOf(':');
        if (colon >= 0) {
            label = label.substring(colon + 1);
        }
        return label.toLowerCase(Locale.ROOT);
    }
}
