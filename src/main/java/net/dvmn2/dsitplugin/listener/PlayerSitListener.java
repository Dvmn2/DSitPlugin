package net.dvmn2.dsitplugin.listener;

import net.dvmn2.dsitplugin.CrawlManager;
import net.dvmn2.dsitplugin.DSitSettings;
import net.dvmn2.dsitplugin.Permissions;
import net.dvmn2.dsitplugin.PlayerSitManager;
import net.dvmn2.dsitplugin.WorldRules;
import net.dvmn2.dsitplugin.api.PlayerSitResult;
import net.dvmn2.dsitplugin.api.StopReason;
import net.dvmn2.dsitplugin.api.ToggleType;
import net.dvmn2.dsitplugin.api.event.PoseEvent;
import net.dvmn2.dsitplugin.api.event.SitEvent;
import net.dvmn2.dsitplugin.storage.ToggleStore;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.function.Supplier;

/** Clicking on players to sit on them, and sneaking to throw riders off. */
public final class PlayerSitListener implements Listener {

    private final Supplier<DSitSettings> settings;
    private final ToggleStore toggles;
    private final WorldRules worldRules;
    private final PlayerSitManager playerSit;
    private final CrawlManager crawl;

    public PlayerSitListener(Supplier<DSitSettings> settings, ToggleStore toggles, WorldRules worldRules,
                             PlayerSitManager playerSit, CrawlManager crawl) {
        this.settings = settings;
        this.toggles = toggles;
        this.worldRules = worldRules;
        this.playerSit = playerSit;
        this.crawl = crawl;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (event instanceof PlayerInteractAtEntityEvent || event.getHand() != EquipmentSlot.HAND
                || !(event.getRightClicked() instanceof Player target)) {
            return;
        }
        Player rider = event.getPlayer();
        if (PlayerSitManager.isInVehicleChain(rider, target)) {
            // Clicking the player you ride must not trigger anything else.
            event.setCancelled(true);
            return;
        }
        if (canSitOn(rider, target) && playerSit.sitOnPlayer(rider, target) == PlayerSitResult.SUCCESS) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onToggleSneak(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        if (!event.isSneaking() || !settings.get().playerSit().sneakEjects() || player.isGliding()
                || player.getVehicle() != null || playerSit.isProtected(player.getUniqueId())
                || !playerSit.hasRiders(player.getUniqueId())) {
            return;
        }
        playerSit.eject(player, StopReason.KICKED);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSit(SitEvent event) {
        // Sitting on a block while riding a player leaves the stack.
        if (event.getSeat().getEntity() instanceof Player player) {
            playerSit.getOff(player, StopReason.SWITCH);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPose(PoseEvent event) {
        // Lying down while riding a player leaves the stack.
        if (event.getSeat().getEntity() instanceof Player player) {
            playerSit.getOff(player, StopReason.SWITCH);
        }
    }

    private boolean canSitOn(Player rider, Player target) {
        DSitSettings.PlayerSit config = settings.get().playerSit();
        if ((!config.allowPlayers() && !config.allowNpcs()) || !rider.hasPermission(Permissions.PLAYERSIT)
                || !worldRules.isAllowed(rider)) {
            return false;
        }
        if (config.emptyHandOnly() && !rider.getInventory().getItemInMainHand().isEmpty()) {
            return false;
        }
        if (!rider.isValid() || rider.isSneaking() || rider.getGameMode() == GameMode.SPECTATOR
                || (config.disableWhileGliding() && rider.isGliding()) || crawl.isCrawling(rider)) {
            return false;
        }
        Player top = playerSit.topOf(target);
        if (top == null || !rider.canSee(top) || !isSeatable(top, config) || !isSeatable(target, config)) {
            return false;
        }
        if (!toggles.get(ToggleType.PLAYER_SIT, rider.getUniqueId())
                || !toggles.get(ToggleType.PLAYER_SIT, top.getUniqueId())) {
            return false;
        }
        if (!isWithinDistance(rider, target, config.maxDistanceBlocks())
                || PlayerSitManager.isInVehicleChain(target, rider)) {
            return false;
        }
        int limit = config.maxStack();
        return limit <= 0 || playerSit.countStack(target) + playerSit.countRiders(rider) < limit;
    }

    private boolean isSeatable(Player candidate, DSitSettings.PlayerSit config) {
        boolean real = candidate.equals(Bukkit.getPlayer(candidate.getUniqueId()));
        return real ? config.allowPlayers() : config.allowNpcs();
    }

    private boolean isWithinDistance(Player rider, Entity target, double maxBlocks) {
        if (maxBlocks <= 0.0) {
            return true;
        }
        double half = rider.getHeight() / 2.0;
        double targetHalf = target.getHeight() / 2.0;
        Location a = rider.getLocation().add(0.0, half, 0.0);
        Location b = target.getLocation().add(0.0, targetHalf, 0.0);
        return a.getWorld().equals(b.getWorld()) && a.distanceSquared(b) <= maxBlocks * maxBlocks;
    }
}
