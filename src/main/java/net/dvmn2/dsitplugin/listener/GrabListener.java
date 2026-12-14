package net.dvmn2.dsitplugin.listener;

import net.dvmn2.dsitplugin.GrabManager;
import net.dvmn2.dsitplugin.OperationGuard;
import net.dvmn2.dsitplugin.api.event.PoseStopEvent;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerTeleportEvent;

/** Ends a grab when the seat of the player ends, and keeps a grabbed player from being teleported away. */
public final class GrabListener implements Listener {

    private final GrabManager grabs;
    private final OperationGuard guard;

    public GrabListener(GrabManager grabs, OperationGuard guard) {
        this.grabs = grabs;
        this.guard = guard;
    }

    @EventHandler
    public void onPoseStop(PoseStopEvent event) {
        if (event.getSeat().getEntity() instanceof Player player) {
            grabs.onSeatStopped(player, event.getReason());
        }
    }

    /**
     * A grabbed player is held by the anchor, so a foreign teleport is refused. It runs first, at LOWEST, so that
     * {@link SessionListener} (which ignores cancelled events) never sees it.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        if (grabs.isGrabbed(player.getUniqueId()) && !guard.isActive(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }
}
