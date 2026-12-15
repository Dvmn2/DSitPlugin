package net.dvmn2.dsitplugin.api.event;

import net.dvmn2.dsitplugin.api.PoseType;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.Nullable;

/** Fired after a player was grabbed. */
public final class GrabEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final @Nullable PoseType pose;
    private final Interaction anchor;

    public GrabEvent(Player player, @Nullable PoseType pose, Interaction anchor) {
        this.player = player;
        this.pose = pose;
        this.anchor = anchor;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    /** Returns the grabbed player. */
    public Player getPlayer() {
        return player;
    }

    /** Returns the pose the player is held in, or null if the player is held sitting. */
    public @Nullable PoseType getPose() {
        return pose;
    }

    /** Returns the anchor the player follows. Removing it releases the player. */
    public Interaction getAnchor() {
        return anchor;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
