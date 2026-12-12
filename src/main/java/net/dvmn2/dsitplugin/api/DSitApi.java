package net.dvmn2.dsitplugin.api;

import java.util.List;
import java.util.UUID;

import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

/**
 * API for other plugins. Obtain with:
 * <pre>
 * DSitApi api = Bukkit.getServicesManager().load(DSitApi.class);
 * </pre>
 * All methods MUST be called from the server main thread. API calls do not check permissions, worlds,
 * toggles or distances; the only filter is the cancellable "pre" events.
 */
public interface DSitApi {

    // ---------- Sit ----------

    /** Returns true if the entity sits on a block (not in a pose). */
    boolean isSitting(LivingEntity entity);

    /** Returns the seat of the entity, or null if it does not sit on a block. */
    @Nullable Seat getSeat(LivingEntity entity);

    /** Returns the seats on a block; the list is a copy. */
    List<Seat> getSeats(Block block);

    /**
     * Seats an entity on a block.
     *
     * @return SUCCESS, CANCELLED (a pre event was cancelled) or FAILED (the seat could not be created)
     */
    SitResult sit(LivingEntity entity, Block block, SeatOptions options);

    /**
     * Moves the seat of an entity to another block of the same world.
     *
     * @return true if the seat was moved
     */
    boolean moveSeat(LivingEntity entity, Block newBlock);

    /**
     * Removes the seat of an entity.
     *
     * @param teleport true to move the entity to the stand-up position
     * @return false only if a listener cancelled the stop
     */
    boolean stopSit(LivingEntity entity, boolean teleport);

    // ---------- Poses ----------

    /** Returns true if the player is in a pose. */
    boolean isPosing(Player player);

    /** Returns the pose of the player, or null. */
    @Nullable PoseType getPoseType(Player player);

    /**
     * Puts a player into a pose on a block. Poses are seats, so {@link #getSeat}, {@link #moveSeat} and
     * {@link #stopSit} work on them too.
     *
     * @return SUCCESS, CANCELLED or FAILED (including: PacketEvents is not installed)
     */
    SitResult pose(Player player, Block block, PoseType type, SeatOptions options);

    /** Returns true if poses can be shown, that is, PacketEvents is installed. */
    boolean arePosesAvailable();

    // ---------- PlayerSit ----------

    /** Returns true if the player sits on another player. */
    boolean isSittingOnPlayer(Player player);

    /** Returns true if at least one player sits on the given player. */
    boolean hasPlayerPassengers(Player player);

    /** Seats a rider on the top of the stack the target belongs to. */
    PlayerSitResult sitOnPlayer(Player rider, Player target);

    /**
     * Removes the player from every stack link, both as a rider and as a base.
     *
     * @return false only if a listener cancelled the stop
     */
    boolean stopPlayerSit(Player player);

    // ---------- Crawl ----------

    /** Returns true if the player crawls. */
    boolean isCrawling(Player player);

    /** Starts crawling with the COMMAND method. */
    CrawlResult startCrawl(Player player);

    /**
     * Stops crawling.
     *
     * @return false only if a listener cancelled the stop
     */
    boolean stopCrawl(Player player);

    // ---------- Toggles ----------

    /** Returns the current value of a personal switch. */
    boolean getToggle(UUID player, ToggleType type);

    /** Sets a personal switch. */
    void setToggle(UUID player, ToggleType type, boolean value);
}
