package net.dvmn2.dsitplugin.listener;

import java.util.function.Supplier;

import net.dvmn2.dsitplugin.DSitSettings;
import net.dvmn2.dsitplugin.OperationGuard;
import net.dvmn2.dsitplugin.Permissions;
import net.dvmn2.dsitplugin.PlayerSitManager;
import net.dvmn2.dsitplugin.PluginKeys;
import net.dvmn2.dsitplugin.SitManager;
import net.dvmn2.dsitplugin.api.SitResult;
import net.dvmn2.dsitplugin.api.StopReason;
import net.dvmn2.dsitplugin.model.SitSeat;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Right clicks on blocks, clicks on seat entities, and mounting and dismounting of seat entities. */
public final class SitListener implements Listener {

    private final Supplier<DSitSettings> settings;
    private final PluginKeys keys;
    private final OperationGuard guard;
    private final SitManager sit;
    private final PlayerSitManager playerSit;

    public SitListener(Supplier<DSitSettings> settings, PluginKeys keys, OperationGuard guard, SitManager sit,
                       PlayerSitManager playerSit) {
        this.settings = settings;
        this.keys = keys;
        this.guard = guard;
        this.sit = sit;
        this.playerSit = playerSit;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || block == null || event.getBlockFace() != BlockFace.UP) {
            return;
        }
        Player player = event.getPlayer();
        if (player.isSneaking() || !player.hasPermission(Permissions.SIT_CLICK)
                || (settings.get().sit().emptyHandOnly() && !player.getInventory().getItemInMainHand().isEmpty())) {
            return;
        }
        Location point = event.getInteractionPoint();
        SitResult result = sit.sitFromClick(player, block, point == null ? null : point.toVector());
        if (result == SitResult.SUCCESS) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (event instanceof PlayerInteractAtEntityEvent) {
            return;
        }
        if (keys.isMarked(event.getRightClicked())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInteractAtEntity(PlayerInteractAtEntityEvent event) {
        if (keys.isMarked(event.getRightClicked())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMount(EntityMountEvent event) {
        Entity vehicle = event.getMount();
        if (keys.isMarked(vehicle) && !isOurOperation(event.getEntity())) {
            // Only the plugin itself may put somebody on a seat or a spacer.
            event.setCancelled(true);
            return;
        }
        if (!(event.getEntity() instanceof LivingEntity living) || isOurOperation(living)) {
            return;
        }
        if (!sit.stopFor(living, StopReason.SWITCH, false)) {
            event.setCancelled(true);
            return;
        }
        if (living instanceof Player player && !playerSit.getOff(player, StopReason.SWITCH)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof LivingEntity living) || isOurOperation(living)) {
            return;
        }
        PluginKeys.Role role = keys.roleOf(event.getDismounted());
        if (role == PluginKeys.Role.SEAT) {
            onSeatDismount(event, living);
        } else if (role == PluginKeys.Role.SPACER && living instanceof Player player) {
            onSpacerDismount(event, player);
        }
    }

    private void onSeatDismount(EntityDismountEvent event, LivingEntity living) {
        SitSeat seat = sit.getSeat(living);
        if (seat == null) {
            return;
        }
        if (!event.isCancellable()) {
            sit.stop(seat, StopReason.PLUGIN, true);
            return;
        }
        // Handle the dismount ourselves so the teleport never runs inside a vanilla dismount.
        event.setCancelled(true);
        if (!isSneakDismount(living)) {
            sit.stop(seat, StopReason.PLUGIN, true);
        } else if (settings.get().getUp().onSneak()) {
            sit.stop(seat, StopReason.GET_UP, true);
        }
    }

    private void onSpacerDismount(EntityDismountEvent event, Player player) {
        if (!playerSit.isRider(player.getUniqueId())) {
            return;
        }
        if (!event.isCancellable()) {
            playerSit.getOff(player, StopReason.PLUGIN);
            return;
        }
        event.setCancelled(true);
        if (!isSneakDismount(player)) {
            playerSit.getOff(player, StopReason.PLUGIN);
        } else if (settings.get().getUp().onSneak()) {
            playerSit.getOff(player, StopReason.GET_UP);
        }
    }

    /** A cancellable dismount of a sneaking player is the player pressing sneak; others come from commands or plugins. */
    private boolean isSneakDismount(LivingEntity living) {
        return living instanceof Player player && player.isSneaking();
    }

    private boolean isOurOperation(Entity entity) {
        return guard.isActive(entity.getUniqueId());
    }
}
