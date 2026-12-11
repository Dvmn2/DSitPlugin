package net.dvmn2.dsitplugin.listener;

import java.util.function.Supplier;

import net.dvmn2.dsitplugin.CrawlManager;
import net.dvmn2.dsitplugin.DSitSettings;
import net.dvmn2.dsitplugin.api.StopReason;
import net.dvmn2.dsitplugin.model.CrawlState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityToggleSwimEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;

/** Sneaking, movement and swimming-state events of crawling players. */
public final class CrawlListener implements Listener {

    private final Supplier<DSitSettings> settings;
    private final CrawlManager crawl;

    public CrawlListener(Supplier<DSitSettings> settings, CrawlManager crawl) {
        this.settings = settings;
        this.crawl = crawl;
    }

    @EventHandler(ignoreCancelled = true)
    public void onToggleSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) {
            return;
        }
        Player player = event.getPlayer();
        CrawlState state = crawl.stateOf(player);
        if (state == null) {
            crawl.onSneakPressed(player);
            return;
        }
        // The press that started the crawl does not count: the state is armed one tick later.
        if (state.isArmed() && settings.get().crawl().getUpOnSneak()) {
            crawl.stop(player, StopReason.GET_UP);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event.hasChangedPosition() && crawl.isCrawling(event.getPlayer())) {
            crawl.onMove(event.getPlayer(), event.getTo());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onToggleSwim(EntityToggleSwimEvent event) {
        // The server clears the swimming flag every tick on dry land; keep it while crawling.
        // Events that turn swimming ON must pass, otherwise setSwimming(true) in CrawlManager is cancelled too.
        if (!event.isSwimming() && event.getEntity() instanceof Player player && crawl.isCrawling(player)) {
            event.setCancelled(true);
        }
    }
}
