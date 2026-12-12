package net.dvmn2.dsitplugin;

import java.util.List;
import java.util.UUID;

import net.dvmn2.dsitplugin.api.CrawlMethod;
import net.dvmn2.dsitplugin.api.CrawlResult;
import net.dvmn2.dsitplugin.api.DSitApi;
import net.dvmn2.dsitplugin.api.PlayerSitResult;
import net.dvmn2.dsitplugin.api.PoseType;
import net.dvmn2.dsitplugin.api.Seat;
import net.dvmn2.dsitplugin.api.SeatOptions;
import net.dvmn2.dsitplugin.api.SitResult;
import net.dvmn2.dsitplugin.api.StopReason;
import net.dvmn2.dsitplugin.api.ToggleType;
import net.dvmn2.dsitplugin.model.SitSeat;
import net.dvmn2.dsitplugin.storage.ToggleStore;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

/** Implementation of {@link DSitApi}, registered in the services manager. */
final class DSitApiImpl implements DSitApi {

    private final SitManager sit;
    private final PlayerSitManager playerSit;
    private final CrawlManager crawl;
    private final ToggleStore toggles;
    private final PoseEffects poseEffects;

    DSitApiImpl(SitManager sit, PlayerSitManager playerSit, CrawlManager crawl, ToggleStore toggles,
                PoseEffects poseEffects) {
        this.sit = sit;
        this.playerSit = playerSit;
        this.crawl = crawl;
        this.toggles = toggles;
        this.poseEffects = poseEffects;
    }

    @Override
    public boolean isSitting(LivingEntity entity) {
        return sit.isSitting(entity.getUniqueId());
    }

    @Override
    public @Nullable Seat getSeat(LivingEntity entity) {
        return sit.getSeat(entity);
    }

    @Override
    public List<Seat> getSeats(Block block) {
        return List.copyOf(sit.getSeats(block));
    }

    @Override
    public SitResult sit(LivingEntity entity, Block block, SeatOptions options) {
        return sit.sit(entity, block, options, SitManager.SitContext.NONE);
    }

    @Override
    public boolean moveSeat(LivingEntity entity, Block newBlock) {
        SitSeat seat = sit.getSeat(entity);
        return seat != null && sit.moveSeat(seat, newBlock);
    }

    @Override
    public boolean stopSit(LivingEntity entity, boolean teleport) {
        return sit.stopFor(entity, StopReason.PLUGIN, teleport);
    }

    @Override
    public boolean isPosing(Player player) {
        return sit.isPosing(player.getUniqueId());
    }

    @Override
    public @Nullable PoseType getPoseType(Player player) {
        SitSeat seat = sit.getSeat(player);
        return seat == null ? null : seat.getPoseType();
    }

    @Override
    public SitResult pose(Player player, Block block, PoseType type, SeatOptions options) {
        return sit.sit(player, block, options, SitManager.SitContext.ofPose(type));
    }

    @Override
    public boolean arePosesAvailable() {
        return poseEffects.isAvailable();
    }

    @Override
    public boolean isSittingOnPlayer(Player player) {
        return playerSit.isRider(player.getUniqueId());
    }

    @Override
    public boolean hasPlayerPassengers(Player player) {
        return playerSit.hasRiders(player.getUniqueId());
    }

    @Override
    public PlayerSitResult sitOnPlayer(Player rider, Player target) {
        return playerSit.sitOnPlayer(rider, target);
    }

    @Override
    public boolean stopPlayerSit(Player player) {
        return playerSit.stopAll(player, StopReason.PLUGIN);
    }

    @Override
    public boolean isCrawling(Player player) {
        return crawl.isCrawling(player);
    }

    @Override
    public CrawlResult startCrawl(Player player) {
        return crawl.start(player, CrawlMethod.COMMAND);
    }

    @Override
    public boolean stopCrawl(Player player) {
        return crawl.stop(player, StopReason.PLUGIN);
    }

    @Override
    public boolean getToggle(UUID player, ToggleType type) {
        return toggles.get(type, player);
    }

    @Override
    public void setToggle(UUID player, ToggleType type, boolean value) {
        toggles.set(type, player, value);
    }
}
