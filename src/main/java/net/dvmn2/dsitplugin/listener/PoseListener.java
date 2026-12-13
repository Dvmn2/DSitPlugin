package net.dvmn2.dsitplugin.listener;

import net.dvmn2.dsitplugin.DSitSettings;
import net.dvmn2.dsitplugin.SitManager;
import net.dvmn2.dsitplugin.model.PoseState;
import net.dvmn2.dsitplugin.model.SitSeat;
import org.bukkit.GameMode;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/** Restrictions on a posing player, and the animations that are mirrored on the twin. */
public final class PoseListener implements Listener {

    private final Supplier<DSitSettings> settings;
    private final SitManager sit;

    public PoseListener(Supplier<DSitSettings> settings, SitManager sit) {
        this.settings = settings;
        this.sit = sit;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (isPosing(event.getPlayer()) && !settings.get().pose().allowInteraction()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (event instanceof PlayerInteractAtEntityEvent) {
            return;
        }
        if (isPosing(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInteractAtEntity(PlayerInteractAtEntityEvent event) {
        if (isPosing(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player && isPosing(player)
                && !settings.get().pose().allowInteraction()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        Projectile projectile = event.getEntity();
        if (projectile.getShooter() instanceof Player player && isPosing(player)
                && !settings.get().pose().allowInteraction()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        // The client sees its own equipment as empty during a pose; a creative click would desynchronise it.
        if (event.getWhoClicked() instanceof Player player && player.getGameMode() == GameMode.CREATIVE
                && isPosing(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.CREATIVE && isPosing(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamageTaken(EntityDamageEvent event) {
        Entity entity = event.getEntity();
        if (event.getDamage() > 0.0 && entity instanceof Player player) {
            PoseState state = stateOf(player);
            if (state != null) {
                state.getTwin().showDamage();
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwing(PlayerAnimationEvent event) {
        PoseState state = stateOf(event.getPlayer());
        if (state != null) {
            state.getTwin().showSwing(event.getAnimationType() != PlayerAnimationType.OFF_ARM_SWING);
        }
    }

    private boolean isPosing(Player player) {
        return stateOf(player) != null;
    }

    private @Nullable PoseState stateOf(Player player) {
        SitSeat seat = sit.getSeat(player);
        return seat == null ? null : seat.getPoseState();
    }
}
